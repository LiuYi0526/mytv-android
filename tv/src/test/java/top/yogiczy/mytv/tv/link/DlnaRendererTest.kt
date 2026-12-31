package top.yogiczy.mytv.tv.link

import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine

class DlnaRendererTest {
    private val host = "192.168.0.2"
    private val location = "http://$host:9191/dir/root.xml".toHttpUrl()
    private val xml = """
        <root xmlns="urn:schemas-upnp-org:device-1-0">
            <device>
                <deviceType>urn:schemas-upnp-org:device:MediaRenderer:2</deviceType>
                <friendlyName>客厅 &amp; TV</friendlyName>
                <serviceList><service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>control/av</controlURL>
                </service></serviceList>
            </device>
        </root>""".trimIndent()

    @Test fun acceptsOnlyReplyFromDescriptionHost() {
        val reply = "HTTP/1.1 200 OK\r\nLoCaTion: $location\r\n\r\n"
        assertEquals(location, descriptionLocation(reply, host))
        assertNull(descriptionLocation(reply, "192.168.0.3"))
        assertNull(descriptionLocation(reply.replace("200", "400"), host))
    }

    @Test fun resolvesRelativeControlAndUrlBase() {
        val renderer = parseRenderer(location, xml)!!
        assertEquals("客厅 & TV", renderer.name)
        assertEquals("/dir/control/av", renderer.control.encodedPath)
        val base = xml.replace("<device>", "<URLBase>http://$host:9001/</URLBase><device>")
        assertEquals("http://$host:9001/control/av", parseRenderer(location, base)?.control.toString())
    }

    @Test fun rejectsForeignEndpointsAndDocumentTypes() {
        for (target in listOf("//example.org/av", "http://127.0.0.1/av", "file:///test")) {
            assertNull(parseRenderer(location, xml.replace("control/av", target)))
        }
        assertNull(parseRenderer(location, "<!DOCTYPE root>$xml"))
        assertNull(parseRenderer(location, xml.replace("MediaRenderer", "MediaServer")))
        assertNull(parseRenderer(location, xml.replace("AVTransport", "RenderingControl")))
    }

    @Test fun filtersUnsupportedLinesAndStripsLabel() {
        val line = ChannelLine("https://example.org/live?first=1&second=2\$主线")
        assertEquals("https://example.org/live?first=1&second=2", line.dlnaUrl())
        assertNull(line.copy(httpUserAgent = "sample").dlnaUrl())
        assertNull(line.copy(httpHeaders = mapOf("X-Custom" to "sample")).dlnaUrl())
        assertNull(line.copy(licenseType = "protected").dlnaUrl())
        assertNull(line.copy(url = "file:///test").dlnaUrl())
        assertNull(line.copy(url = "http://user@example.org/").dlnaUrl())
    }

    @Test fun soapUsesEscapedStreamAndInstanceZero() {
        val renderer = parseRenderer(location, xml)!!
        val set = renderer.envelope(TransportAction.SetAVTransportURI, "https://example.org/?a=1&b=2")
        assertTrue(set.contains("?a=1&amp;b=2</CurrentURI>"))
        assertTrue(set.contains("<InstanceID>0</InstanceID>"))
        assertTrue(renderer.envelope(TransportAction.Play).contains("<Speed>1</Speed>"))
        assertFalse(renderer.envelope(TransportAction.Stop).contains("CurrentURI"))
    }

    @Test fun playFollowsSuccessfulSetOnly() = runBlocking {
        val renderer = parseRenderer(location, xml)!!
        val sent = mutableListOf<String>()
        var code = 200
        // Synthetic responses only, no LAN traffic.
        val execute: (Request) -> Unit = { request ->
            assertEquals(renderer.control, request.url)
            assertEquals("POST", request.method)
            sent.add(request.header("SOAPACTION")!!)
            check(code == 200)
        }
        val line = ChannelLine("https://example.org/live")
        renderer.cast(line, execute)
        assertEquals(listOf("\"${renderer.service}#SetAVTransportURI\"", "\"${renderer.service}#Play\""), sent)
        sent.clear()
        code = 500
        assertTrue(runCatching { renderer.cast(line, execute) }.isFailure)
        assertEquals(1, sent.size)
    }
}
