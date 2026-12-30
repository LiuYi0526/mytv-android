package top.yogiczy.mytv.tv.ui.screensold.channelline

import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.util.utils.toHeaders
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toDiagnosticAddress
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.withDiagnosticHeaders
import top.yogiczy.mytv.tv.ui.utils.Configs

internal data class LineDetailGroup(
    val title: String,
    val rows: List<Pair<String, String>>,
    val addresses: Boolean = false,
)

internal fun isRedactedLineSecret(label: String): Boolean =
    label == "license_key" || label == "hls.sample_aes.key" || label == "hls.sample_aes.iv"

internal fun lineDetails(
    line: ChannelLine,
    index: Int,
    source: IptvSource,
    snapshot: LineSnapshot?,
    current: VideoPlayer.Metadata?,
    showLicense: Boolean = false,
): List<LineDetailGroup> = buildList {
    val request = line.resolveHttpOptions()
    val uri = Uri.parse(line.displayUrl)
    val protocol = snapshot?.format ?: when (line.manifestType?.lowercase() ?: uri.lastPathSegment?.substringAfterLast('.')?.lowercase()) {
        "hls", "m3u8" -> "HLS"
        "dash", "mpd" -> "DASH"
        "ts" -> "MPEG-TS"
        else -> line.manifestType ?: uri.scheme?.uppercase()
    }
    add(LineDetailGroup("基本信息", buildList {
        add("线路名称" to (line.name?.takeIf { it.isNotBlank() } ?: "线路 ${index + 1}"))
        if (source.name.isNotBlank()) add("订阅来源" to source.name)
        if (!protocol.isNullOrBlank()) add("流媒体格式" to protocol)
        val playback = line.withCachedDvr(snapshot)
        val supported = ChannelPlayback.isSupported(playback)
        add("支持回看" to if (supported) "是" else "否")
        if (supported && ChannelPlayback.isNative(playback)) add("回看方式" to "原生 DVR")
        playback.catchupWindowSeconds?.takeIf { supported && it > 0 }?.let {
            add("回看时长" to when {
                it % 86400 == 0L -> "${it / 86400} 天"
                it % 3600 == 0L -> "${it / 3600} 小时"
                it % 60 == 0L -> "${it / 60} 分钟"
                else -> "$it 秒"
            })
        }
        snapshot?.let {
            if (it.best.isNotEmpty()) add("最高规格" to it.best.joinToString(" · "))
            it.played?.let { value -> add("上次实播" to value) }
            it.mode?.let { value -> add("画质选择" to value) }
            add("上次播放" to SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(it.at)))
        }
    }))
    add(LineDetailGroup("播放地址", buildList {
        add("原始地址" to if (uri.isHierarchical) uri.toDiagnosticAddress() else line.displayUrl)
        current?.redirectedAddress?.takeIf { it != line.displayUrl }?.let { add("跳转后地址" to it) }
        line.catchupSource?.takeIf { it.isNotBlank() }?.let { add("回看地址模板" to it) }
        line.timeshiftSource?.takeIf { it.isNotBlank() }?.let { add("时移地址模板" to it) }
    }, addresses = true))
    val http = uri.scheme.equals("http", true) || uri.scheme.equals("https", true)
    val headers = request.httpRequestHeaders(if (http) Configs.videoPlayerHeaders.toHeaders() else emptyMap())
    val agent = request.httpUserAgent ?: if (http) Configs.videoPlayerUserAgent else null
    val safe = emptyMap<String, String>().withDiagnosticHeaders(headers)
        .withDiagnosticHeaders(if (agent.isNullOrBlank()) emptyMap() else mapOf("User-Agent" to agent))
        .withDiagnosticHeaders(current?.additionalHeaders.orEmpty())
    if (safe.isNotEmpty()) add(LineDetailGroup("请求头", safe.toList()))
    val drm = buildList {
        line.licenseType?.takeIf { it.isNotBlank() }?.let { add("license_type" to it) }
        line.licenseKey?.takeIf { it.isNotBlank() }?.let { add("license_key" to if (showLicense) it else "••••••••") }
        line.sampleAesKey?.takeIf { it.isNotBlank() }?.let {
            add("hls.sample_aes.key" to if (showLicense) it else "••••••••")
        }
        line.sampleAesIv?.takeIf { it.isNotBlank() }?.let {
            add("hls.sample_aes.iv" to if (showLicense) it else "••••••••")
        }
        snapshot?.encryption?.let { add("加密方式" to it) }
    }
    if (drm.isNotEmpty()) add(LineDetailGroup("DRM 信息", drm))
    fun tracks(name: String, values: List<String>) {
        if (values.isNotEmpty()) add(LineDetailGroup("$name（${values.size}）",
            values.mapIndexed { i, value -> "#${i + 1}" to value }))
    }
    if (snapshot != null) {
        tracks("视轨", snapshot.video)
        tracks("音轨", snapshot.audio)
        tracks("字幕", snapshot.subtitles)
    }
}
