package top.yogiczy.mytv.tv.link

import android.content.Context
import android.os.Build
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import java.net.Socket
import java.util.UUID
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.tv.ui.material.Snackbar

internal class LinkSender(private val app: Context, private val scope: CoroutineScope) {
    val dlna = DlnaSession(scope)
    var player by mutableStateOf<JSONObject?>(null)
        private set
    // A connection never changes the local playback destination without an explicit opt-in.
    var remoteMode by mutableStateOf(false)
    val controlsTv get() = remoteMode && tv != null
    var visible by mutableStateOf(false)
    var tv by mutableStateOf<Target?>(null)
        private set
    var message by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var code by mutableStateOf("")
        private set
    var current by mutableStateOf<Channel?>(null)
        private set
    var temporary by mutableStateOf<JSONObject?>(null)
        private set
    var programme by mutableStateOf<EpgProgramme?>(null)
        private set
    private var version = 1
    var line by mutableStateOf<Int?>(null)
        private set
    private var job: Job? = null
    private var raw: Socket? = null
    private var peer: Socket? = null
    private val lock = Mutex()
    private var confirm = CompletableDeferred<Unit>()

    fun open(channel: Channel? = null, index: Int? = null, replay: EpgProgramme? = null) {
        programme = replay
        current = channel
        line = index
        temporary = null
        message = ""
        visible = true
    }

    fun closeSheet() {
        if (tv == null && dlna.selected == null) disconnect()
        visible = false
        temporary = null
        current = null
    }

    fun disconnect() {
        remoteMode = false
        dlna.clear()
        job?.cancel()
        raw?.let { socket -> runCatching { socket.close() } }
        raw = null
        peer = null
        player = null
        busy = false
        code = ""
        tv = null
        temporary = null
        message = ""
    }

    fun confirmPairing() {
        confirm.complete(Unit)
        message = "请在电视上选择允许"
        code = ""
    }

    fun connect(target: Target) {
        disconnect()
        busy = true
        message = "正在连接 ${target.name}…"
        val socket = Socket()
        raw = socket
        confirm = CompletableDeferred()
        val approved = confirm
        job = scope.launch {
            try {
                val (secure, pin) = withContext(Dispatchers.IO) { target.connect(socket) }
                val paired = app.credential("approved-$pin")
                val first = !paired.exists()
                var response = withContext(Dispatchers.IO) {
                    val file = app.credential(pin)
                    val key = if (file.exists()) file.readText() else UUID.randomUUID().toString()
                        .toByteArray().digest().also { file.writeText(it) }
                    secure.sendMessage(JSONObject().put("device", Build.MODEL).put("key", key).put("pair", first))
                    secure.readMessage()
                }
                if (response.optString("status") == "verify") {
                    code = checkCode(pin, response.getString("nonce"))
                    message = "请核对电视上的数字，并在电视上允许推送和播放控制"
                    response = withContext(Dispatchers.IO) {
                        secure.soTimeout = 50000
                        val reply = secure.readMessage()
                        if (reply.optString("status") == "confirm") {
                            withTimeout(45000) { approved.await() }
                            secure.sendMessage(JSONObject().put("op", "confirm"))
                            secure.readMessage()
                        } else reply
                    }
                }
                when (response.optString("status")) {
                    "ok" -> {
                        check(!first || approved.isCompleted)
                        if (first) paired.createNewFile()
                    }
                    "closed" -> { message = "请打开电视首页的「推送」页面再连接"; return@launch }
                    else -> { message = "电视拒绝了连接或等待超时"; return@launch }
                }
                secure.soTimeout = 8000
                version = response.optInt("version", 1)
                peer = secure
                tv = target.copy(name = response.getString("name"), pin = pin)
                busy = false
                message = ""
                while (isActive) {
                    check(exchange(secure, JSONObject().put("op", "ping")) == "ok")
                    delay(if (visible) 1000L else 3000L)
                }
            } catch (e: Exception) {
                if (raw === socket) {
                    message = if (tv != null) "电视连接已断开" else "连接失败或已超时，请检查电视和局域网"
                    if (!visible) Snackbar.show(message)
                }
            } finally {
                runCatching { socket.close() }
                if (raw === socket) {
                    raw = null
                    peer = null
                    player = null
                    remoteMode = false
                    tv = null
                    busy = false
                    code = ""
                    temporary = null
                }
            }
        }
    }

    private suspend fun exchange(socket: Socket, data: JSONObject) = lock.withLock {
        val reply = withContext(Dispatchers.IO) {
            socket.sendMessage(data)
            socket.readMessage()
        }
        if (peer === socket && (reply.has("player") || data.optString("op") == "ping")) {
            player = reply.optJSONObject("player")
        }
        reply.getString("status")
    }

    fun control(action: String, value: Long = 0, revision: Int = player?.optInt("revision") ?: 0) {
        val socket = peer ?: return
        if (player == null || busy) return
        val command = JSONObject().put("op", "remote").put("action", action)
            .put("value", value).put("revision", revision)
        scope.launch {
            try {
                val status = exchange(socket, command)
                if (peer === socket) message = when (status) {
                    "ok" -> ""
                    "stale" -> "电视播放内容已变化，请重新选择"
                    "idle" -> "请先在电视上打开播放页"
                    else -> "当前播放不支持这项操作"
                }
            } catch (_: Exception) {
                if (peer === socket) {
                    disconnect()
                    message = "电视连接已断开"
                }
            }
        }
    }

    fun archive(channel: Channel, programme: EpgProgramme, now: Long, index: Int?): RemoteArchive? {
        if (tv == null || version < 2) return null
        val playing = player?.takeIf { it.optString("channel") == channel.name }
        val name = playing?.optJSONArray("lines")?.optString(playing.optInt("line", -1))
        return channel.remoteArchive(programme, now, name, index)
    }

    fun play(channel: Channel, index: Int? = null, replay: EpgProgramme? = null, onAccepted: () -> Unit = {}) {
        val socket = peer ?: return
        if (busy) return
        if (replay != null && version < 2) {
            Snackbar.show("请先更新电视端以支持回看")
            return
        }
        val request = if (replay != null) {
            val selected = archive(channel, replay, System.currentTimeMillis(), index)
            channel.replayRequest(selected?.index ?: index, replay)
        } else temporary?.takeIf { current === channel && line == index } ?: channel.request(index)
        temporary = null
        busy = true
        scope.launch {
            try {
                val result = exchange(socket, request)
                if (peer !== socket) return@launch
                when (result) {
                    "ok" -> {
                        closeSheet()
                        onAccepted()
                        Snackbar.show("已推送到电视 · ${channel.name}")
                    }
                    "missing", "unavailable" -> if (replay != null) {
                        message = if (result == "missing") "电视没有匹配频道，无法推送回看" else "电视没有可用的回看线路或节目已过期"
                        if (!visible) Snackbar.show(message)
                    } else {
                        open(channel, index)
                        temporary = channel.temporaryRequest(index)
                        message = if (temporary != null) "电视没有匹配频道。临时发送本条直播地址及必要请求头？链接可能含私密参数。"
                            else "电视没有匹配频道，该线路不支持临时推送。"
                    }
                    else -> {
                        message = "电视暂时无法接收，请返回电视首页重试"
                        if (!visible) Snackbar.show(message)
                    }
                }
            } catch (_: Exception) {
                if (peer === socket) {
                    disconnect()
                    message = "推送中断，请重新连接电视"
                    if (!visible) Snackbar.show(message)
                }
            } finally {
                if (peer === socket) busy = false
            }
        }
    }

    fun castCurrent(index: Int, onAccepted: () -> Unit) {
        val channel = current ?: return
        dlna.cast(channel, index) {
            closeSheet()
            onAccepted()
        }
    }

    fun push(channel: Channel, index: Int? = null, replay: EpgProgramme? = null) {
        if (tv != null) play(channel, index, replay)
        else open(channel, index, replay)
    }

    fun sendCurrent(onAccepted: () -> Unit) {
        current?.let { play(it, line, programme, onAccepted) }
    }
}
