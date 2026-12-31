package top.yogiczy.mytv.tv.link

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.*
import java.net.*
import java.security.*
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.*
import org.json.JSONObject

internal const val SERVICE = "_liuguang._tcp."
internal const val PREFIX = "liuguang://tv/"
private const val ALIAS = "liuguang.tv.link.tls.v1"
internal fun ByteArray.digest() = MessageDigest.getInstance("SHA-256").digest(this)
    .joinToString("") { "%02x".format(it) }

internal data class Target(val host: String, val port: Int, val name: String, val pin: String = "") {
    val address get() = "$host:$port"
    val qr get() = "$PREFIX$address/$pin"

    companion object {
        fun parse(value: String, name: String = ""): Target {
            val qr = value.startsWith(PREFIX)
            val address = value.removePrefix(PREFIX).substringBefore('/')
            val host = address.substringBefore(':')
            require(host.split('.').size == 4 && host.split('.').all { it.toIntOrNull() in 0..255 && it.toInt().toString() == it })
            require(InetAddress.getByName(host).isSiteLocalAddress)
            val port = address.substringAfter(':').toInt()
            require(port in 1..65535)
            val pin = if (qr) value.substringAfterLast('/') else ""
            require(if (qr) pin.matches(Regex("[a-f0-9]{64}")) else '/' !in value)
            return Target(host, port, name.ifBlank { host }, pin)
        }
    }
}

// The public certificate is a discovery hint. Only QR-pinned or explicitly confirmed
// identities receive a saved credential. Never change the process-wide TLS defaults.
internal class ReceiverIdentity {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    init {
        if (!store.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance("EC", "AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setCertificateNotAfter(Date(System.currentTimeMillis() + 315360000000L))
                    // Conscrypt signs the digest already computed by the TLS stack.
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_NONE)
                    .build())
                generateKeyPair()
            }
        }
    }
    val cert = store.getCertificate(ALIAS) as X509Certificate
    val pin = cert.encoded.digest()
    private val tls = SSLContext.getInstance("TLS").apply {
        val keys = object : X509ExtendedKeyManager() {
            override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?) =
                ALIAS.takeIf { type == "EC" }
            override fun getCertificateChain(alias: String?) = arrayOf(cert)
            override fun getPrivateKey(alias: String?) = store.getKey(ALIAS, null) as PrivateKey
            override fun getServerAliases(type: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
            override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
            override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        }
        init(arrayOf(keys), null, null)
    }
    fun accept(raw: Socket): SSLSocket {
        raw.soTimeout = 8000
        val bytes = cert.encoded
        DataOutputStream(raw.getOutputStream()).apply { writeInt(bytes.size); write(bytes); flush() }
        return tls.wrap(raw, false)
    }
}

private fun SSLContext.wrap(raw: Socket, client: Boolean): SSLSocket =
    (socketFactory.createSocket(raw, raw.inetAddress.hostAddress, raw.port, true) as SSLSocket).apply {
        useClientMode = client
        enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
        soTimeout = 8000
        startHandshake()
    }

internal fun Target.connect(raw: Socket): Pair<SSLSocket, String> {
    raw.connect(InetSocketAddress(host, port), 4000)
    raw.soTimeout = 5000
    val bytes = DataInputStream(raw.getInputStream()).run {
        ByteArray(readInt().also { require(it in 1..8192) }).also { readFully(it) }
    }
    val fingerprint = bytes.digest()
    require(pin.isEmpty() || pin == fingerprint)
    val cert = CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate
    cert.checkValidity()
    val trust = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null, null)
        setCertificateEntry("tv", cert)
    }
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trust) }
    val socket = SSLContext.getInstance("TLS").apply { init(null, factory.trustManagers, null) }.wrap(raw, true)
    require(socket.session.peerCertificates.first().encoded.contentEquals(bytes))
    return socket to fingerprint
}

internal fun Socket.sendMessage(data: JSONObject) {
    val bytes = data.toString().toByteArray()
    require(bytes.size <= 65536)
    DataOutputStream(getOutputStream()).apply { writeInt(bytes.size); write(bytes); flush() }
}

internal fun Socket.readMessage(): JSONObject = DataInputStream(getInputStream()).run {
    val size = readInt()
    require(size in 1..65536)
    JSONObject(String(ByteArray(size).also { readFully(it) }, Charsets.UTF_8))
}

internal fun Context.credential(id: String) = File(noBackupFilesDir, "lg-link-$id")
internal fun checkCode(pin: String, nonce: String) =
    ((pin + nonce).toByteArray().digest().take(8).toLong(16) % 1000000).toString().padStart(6, '0')
