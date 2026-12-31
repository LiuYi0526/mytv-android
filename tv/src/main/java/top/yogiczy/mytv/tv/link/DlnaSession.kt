package top.yogiczy.mytv.tv.link

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.tv.ui.material.Snackbar

internal class DlnaSession(private val scope: CoroutineScope) {
    var devices by mutableStateOf(emptyList<DlnaRenderer>())
        private set
    var selected by mutableStateOf<DlnaRenderer?>(null)
        private set
    var message by mutableStateOf("")
        private set
    var lastChannel by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var generation = 0

    fun clear() {
        generation++
        job?.cancel()
        devices = emptyList()
        lastChannel = ""
        selected = null
        message = ""
        busy = false
    }

    private fun runTask(loading: String, failure: String, task: suspend () -> Unit) {
        if (busy) return
        val id = ++generation
        message = loading
        busy = true
        job = scope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (id == generation) message = failure
            } finally {
                if (id == generation) busy = false
            }
        }
    }

    fun search() {
        clear()
        runTask("正在查找 DLNA 电视…", "查找失败，请检查局域网和投屏权限") {
            devices = discoverRenderers()
            message = if (devices.isEmpty()) "未发现 DLNA 电视，请开启电视的投屏功能" else "请选择你信任的 DLNA 电视"
        }
    }

    fun select(device: DlnaRenderer) {
        if (device !in devices || busy) return
        selected = device
        message = ""
    }

    fun cast(channel: Channel, index: Int, onAccepted: () -> Unit) {
        val target = selected ?: return
        val line = channel.lineList.getOrNull(index) ?: return
        runTask("正在发送直播地址…", "电视未接受投屏，请确认电视在线且支持此线路") {
            target.cast(line)
            lastChannel = channel.name
            message = ""
            Snackbar.show("已发送到 ${target.name} · ${channel.name}")
            onAccepted()
        }
    }

    fun control(action: TransportAction) {
        val target = selected ?: return
        if (lastChannel.isBlank() || action == TransportAction.SetAVTransportURI) return
        runTask("正在发送…", "设备不支持此操作或已离线") {
            target.send(action)
            if (action == TransportAction.Stop) lastChannel = ""
            message = ""
        }
    }
}
