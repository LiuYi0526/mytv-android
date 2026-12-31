package top.yogiczy.mytv.tv.link

import kotlinx.coroutines.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import org.xml.sax.InputSource
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import java.io.StringReader
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.Proxy
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

private const val RENDERER = "urn:schemas-upnp-org:device:MediaRenderer:"
private const val TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:"
private const val MAX_XML = 256L * 1024

// Never follow a device-supplied redirect or send the control request through a system proxy.
private val dlnaClient by lazy {
    OkHttpClient.Builder().proxy(Proxy.NO_PROXY).followRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(4, TimeUnit.SECONDS).build()
}

private fun HttpUrl.sameDevice(host: String) =
    this.host == host && username.isEmpty() && password.isEmpty() && fragment == null

internal fun descriptionLocation(response: String, host: String): HttpUrl? {
    val lines = response.lineSequence()
    if (!lines.first().startsWith("HTTP/1.1 200", ignoreCase = true)) return null
    val location = lines.firstOrNull { it.substringBefore(':').trim().equals("location", true) }
        ?.substringAfter(':')?.trim()?.toHttpUrlOrNull() ?: return null
    return location.takeIf { it.sameDevice(host) }
}

private fun Element.children(name: String) = sequence {
    var child = firstChild
    while (child != null) {
        if (child is Element && child.localName == name) yield(child)
        child = child.nextSibling
    }
}

private fun Element.value(name: String) = children(name).firstOrNull()?.textContent?.trim().orEmpty()

internal fun parseRenderer(location: HttpUrl, xml: String): DlnaRenderer? {
    // Parse the checked characters directly. No DTDs, entities from external files or network lookups.
    if (xml.length > MAX_XML || xml.contains("<!DOCTYPE", true)) return null
    val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
    parser.setEntityResolver { _, _ -> throw IllegalArgumentException("External entity") }
    val root = parser.parse(InputSource(StringReader(xml))).documentElement
    val base = root.value("URLBase").ifEmpty { location.toString() }.toHttpUrlOrNull()
        ?.takeIf { it.sameDevice(location.host) } ?: return null
    val devices = root.getElementsByTagNameNS("*", "device")
    for (index in 0 until devices.length) {
        val device = devices.item(index) as Element
        if (!device.value("deviceType").startsWith(RENDERER)) continue
        val services = device.children("serviceList").firstOrNull() ?: continue
        for (service in services.children("service")) {
            val type = service.value("serviceType")
            if (!type.startsWith(TRANSPORT) || type.removePrefix(TRANSPORT) !in listOf("1", "2", "3")) continue
            val path = service.value("controlURL")
            if (path.isBlank()) continue
            val control = base.resolve(path)?.takeIf { it.sameDevice(location.host) } ?: continue
            val name = device.value("friendlyName").filterNot(Char::isISOControl).take(64)
            return DlnaRenderer(name.ifBlank { "DLNA 电视" }, control, type)
        }
    }
    return null
}

internal fun ChannelLine.dlnaUrl(): String? {
    val line = resolveHttpOptions()
    if (!line.licenseKey.isNullOrBlank() || !line.licenseType.isNullOrBlank() ||
        !line.sampleAesKey.isNullOrBlank() || !line.sampleAesIv.isNullOrBlank() ||
        line.httpRequestHeaders().isNotEmpty() || !line.httpUserAgent.isNullOrBlank()) return null
    val url = line.displayUrl.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.host == "localhost" ||
        url.host.startsWith("127.") || url.host in setOf("0.0.0.0", "::1", "::") ||
        url.host.startsWith("169.254.")) return null
    return url.toString()
}

internal enum class TransportAction { SetAVTransportURI, Play, Pause, Stop }

private fun executeTransport(request: Request) {
    dlnaClient.newCall(request).execute().use { check(it.isSuccessful) }
}

internal data class DlnaRenderer(val name: String, val control: HttpUrl, val service: String) {
    internal fun envelope(action: TransportAction, url: String? = null): String {
        val args = when (action) {
            TransportAction.SetAVTransportURI -> {
                val escaped = requireNotNull(url).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                "<CurrentURI>$escaped</CurrentURI><CurrentURIMetaData></CurrentURIMetaData>"
            }
            TransportAction.Play -> "<Speed>1</Speed>"
            else -> ""
        }
        return """<?xml version="1.0" encoding="utf-8"?>
            |<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
            |<s:Body><u:$action xmlns:u="$service"><InstanceID>0</InstanceID>$args</u:$action></s:Body>
            |</s:Envelope>""".trimMargin()
    }

    suspend fun send(action: TransportAction, url: String? = null, execute: (Request) -> Unit = ::executeTransport) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(control)
            .header("SOAPACTION", "\"$service#$action\"")
            .post(envelope(action, url).toRequestBody("text/xml; charset=utf-8".toMediaType())).build()
        execute(request)
    }

    suspend fun cast(line: ChannelLine, execute: (Request) -> Unit = ::executeTransport) {
        send(TransportAction.SetAVTransportURI, requireNotNull(line.dlnaUrl()), execute)
        send(TransportAction.Play, execute = execute)
    }
}

private fun describe(location: HttpUrl): DlnaRenderer? {
    val request = Request.Builder().url(location).build()
    return dlnaClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful || response.body.contentLength() > MAX_XML) return null
        val source = response.body.source()
        if (source.request(MAX_XML + 1)) return null
        parseRenderer(location, source.readUtf8().removePrefix("\uFEFF"))
    }
}

/** Explicit one-shot MediaRenderer discovery. Only unicast replies to our M-SEARCH are read. */
internal suspend fun discoverRenderers(): List<DlnaRenderer> = withContext(Dispatchers.IO) {
    val locations = mutableSetOf<HttpUrl>()
    val address = InetAddress.getByName("239.255.255.250")
    val search = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
        "MAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ${RENDERER}1\r\n\r\n").toByteArray()
    MulticastSocket().use { socket ->
        socket.timeToLive = 1
        socket.soTimeout = 300
        val packet = DatagramPacket(search, search.size, address, 1900)
        val buffer = ByteArray(8192)
        val started = System.nanoTime()
        socket.send(packet)
        var repeated = false
        while (isActive && locations.size < 16 && System.nanoTime() - started < 3_000_000_000L) {
            if (!repeated && System.nanoTime() - started > 600_000_000L) {
                socket.send(packet)
                repeated = true
            }
            val response = DatagramPacket(buffer, buffer.size)
            try { socket.receive(response) } catch (_: SocketTimeoutException) { continue }
            if (!response.address.isSiteLocalAddress) continue
            val host = response.address.hostAddress ?: continue
            descriptionLocation(String(buffer, 0, response.length, Charsets.US_ASCII), host)?.let(locations::add)
        }
    }
    locations.map { location ->
        async { runCatching { describe(location) }.getOrNull() }
    }.awaitAll().filterNotNull().distinctBy { it.control }
}
