package top.yogiczy.mytv.tv.ui.screensold.channelline

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelSubtitleSelection
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.ui.utils.Configs

internal fun IptvSource.lineCacheKey(line: ChannelLine): String {
    // The same endpoint can serve different manifests for different request options.
    val request = line.resolveHttpOptions()
    return ChannelSubtitleSelection.lineId(buildString {
        append(url).append('\u0000').append(request.displayUrl)
        append('\u0000').append(request.manifestType.orEmpty())
        append('\u0000').append(request.httpUserAgent.orEmpty())
        request.httpRequestHeaders().toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (name, value) ->
            append('\u0000').append(name.lowercase()).append('=').append(value)
        }
    })
}

// Only derived technical labels are serializable. Never persist a playlist, URL, header or license.
@Serializable
internal data class LineSnapshot(
    val at: Long,
    val format: String?,
    val encryption: String?,
    val best: List<String>,
    val played: String?,
    val mode: String?,
    val video: List<String>,
    val audio: List<String>,
    val subtitles: List<String>,
    val dvrSeconds: Long? = null,
) {
    val badges: List<String>
        get() = when {
            best.isEmpty() -> emptyList()
            video.size > 1 -> listOf("最高 ${best.first()}") + best.drop(1) + "${video.size} 视轨"
            else -> best
        }
}

internal fun ChannelLine.withCachedDvr(snapshot: LineSnapshot?): ChannelLine {
    if (Configs.videoPlayerCore != Configs.VideoPlayerCore.MEDIA3)
        return if (ChannelPlayback.isNative(this)) copy(catchupWindowSeconds = 0) else this
    return ChannelPlayback.withDvr(this, Configs.videoPlayerAutoDvr, cachedSeconds = snapshot?.dvrSeconds)
}

internal class LinePlaybackCache(private val path: File) {
    private val data = MutableStateFlow<Map<String, LineSnapshot>>(emptyMap())
    val records = data.asStateFlow()
    private val file = AtomicFile(path)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    init {
        io.launch {
            data.value = runCatching {
                Globals.json.decodeFromString<Map<String, LineSnapshot>>(file.readFully().decodeToString())
            }.getOrDefault(emptyMap())
        }
    }

    fun record(key: String, snapshot: LineSnapshot) = io.launch {
        val next = data.value.toMutableMap()
        next[key] = snapshot
        if (next.size > 256) next.remove(next.minBy { it.value.at }.key)
        data.value = next
        val stream = runCatching { file.startWrite() }.getOrNull() ?: return@launch
        try {
            stream.write(Globals.json.encodeToString(next).encodeToByteArray())
            file.finishWrite(stream)
        } catch (_: Exception) {
            file.failWrite(stream)
        }
    }

    fun clear() = io.launch {
        data.value = emptyMap()
        file.delete()
    }

    companion object {
        val shared by lazy { LinePlaybackCache(File(Globals.cacheDir, "line-tracks-v1.json")) }
    }
}
