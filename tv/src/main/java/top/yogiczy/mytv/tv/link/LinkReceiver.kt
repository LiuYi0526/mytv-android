package top.yogiczy.mytv.tv.link

import android.content.Context
import android.os.Build
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.net.*
import java.util.UUID
import java.util.concurrent.Semaphore

internal class Approval(val name: String, val code: String) {
    val answer = CompletableDeferred<Boolean>()
}

internal class LinkReceiver(private val context: Context) {
    val endpoint = MutableStateFlow<Target?>(null)
    val pending = MutableStateFlow<Approval?>(null)
    val connected = MutableStateFlow<String?>(null)
    val authorized = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    private val record = context.credential("paired")
    @Volatile private var known = ""
    @Volatile private var session: Socket? = null
    @Volatile var allowPair = false
    private val identity by lazy { ReceiverIdentity() }

    fun disconnect() {
        session?.let { runCatching { it.close() } }
        session = null
        connected.value = null
        pending.value?.answer?.complete(false)
    }

    fun forget() {
        disconnect()
        known = ""
        record.delete()
        authorized.value = false
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        known = runCatching { record.readText() }.getOrDefault("")
        authorized.value = known.isNotBlank()
    }

    suspend fun listen(host: String, remote: TvRemote, tune: (JSONObject) -> String) = coroutineScope {
        error.value = null
        try {
            val (server, target) = withContext(Dispatchers.IO) {
                val pin = identity.pin
                val listener = ServerSocket(0, 4, InetAddress.getByName(host)).apply { soTimeout = 800 }
                listener to Target(host, listener.localPort, "流光 TV · " + Build.MODEL.take(24), pin)
            }
            server.use {
                val unregister = runCatching { advertise(context, target) }.getOrNull()
                endpoint.value = target
                val slots = Semaphore(3)
                val clients = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
                try {
                    withContext(Dispatchers.IO) {
                        try {
                            while (isActive) {
                                val raw = try { server.accept() } catch (_: SocketTimeoutException) { continue }
                                if (!raw.inetAddress.isSiteLocalAddress || !slots.tryAcquire()) {
                                    raw.close()
                                    continue
                                }
                                clients.add(raw)
                                launch {
                                    try {
                                        raw.use { identity.accept(raw).use { socket -> serve(socket, remote, tune) } }
                                    } catch (cancel: CancellationException) {
                                        throw cancel
                                    } catch (_: Exception) {
                                        // An incomplete handshake or a lost phone affects only its connection.
                                    } finally {
                                        clients.remove(raw)
                                        slots.release()
                                    }
                                }
                            }
                        } finally {
                            clients.forEach { runCatching { it.close() } }
                        }
                    }
                } finally {
                    unregister?.invoke()
                    if (endpoint.compareAndSet(target, null)) disconnect()
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            error.value = "连接服务启动失败，请检查网络后重新进入"
        }
    }

    private suspend fun serve(socket: Socket, remote: TvRemote, tune: (JSONObject) -> String) {
        val hello = socket.readMessage()
        val key = hello.getString("key").also { require(it.matches(Regex("[a-f0-9]{64}"))) }.toByteArray().digest()
        val name = hello.getString("device").filterNot { it.isISOControl() }.take(32)
        val nonce = UUID.randomUUID().toString()
        if (key != known || hello.optBoolean("pair")) {
            val approval = Approval(name, checkCode(identity.pin, nonce))
            if (!allowPair || !pending.compareAndSet(null, approval)) {
                socket.sendMessage(JSONObject().put("status", "closed"))
                return
            }
            try {
                socket.sendMessage(JSONObject().put("status", "verify").put("nonce", nonce))
                val allowed = withTimeoutOrNull(45000) { approval.answer.await() } == true
                if (!allowed || !allowPair) {
                    socket.sendMessage(JSONObject().put("status", "denied"))
                    return
                }
                socket.soTimeout = 45000
                socket.sendMessage(JSONObject().put("status", "confirm"))
                if (socket.readMessage().optString("op") != "confirm") return
                withContext(Dispatchers.Main) {
                    if (!allowPair || pending.value !== approval) return@withContext
                    record.writeText(key)
                    known = key
                    authorized.value = true
                }
            } finally {
                pending.compareAndSet(approval, null)
            }
        }
        withContext(Dispatchers.Main) {
            require(known == key)
            disconnect()
            session = socket
            connected.value = name
        }
        try {
            socket.sendMessage(JSONObject().put("status", "ok").put("name", Build.MODEL).put("version", 2))
            socket.soTimeout = 18000
            while (currentCoroutineContext().isActive && session === socket) {
                val msg = socket.readMessage()
                val reply = withContext(Dispatchers.Main) {
                    if (session !== socket || known != key) return@withContext null
                    when (msg.optString("op")) {
                        "ping", "remote" -> remote.reply(msg)
                        "live", "temporary", "replay" -> JSONObject().put("status", tune(msg))
                        else -> null
                    }
                } ?: break
                socket.sendMessage(reply)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                if (session === socket) disconnect()
            }
        }
    }
}
