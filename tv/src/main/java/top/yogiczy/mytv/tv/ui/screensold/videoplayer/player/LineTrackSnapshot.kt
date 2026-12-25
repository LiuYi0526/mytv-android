package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import top.yogiczy.mytv.core.util.utils.humanizeBitrate
import top.yogiczy.mytv.core.util.utils.humanizeLanguage
import top.yogiczy.mytv.tv.ui.screensold.channelline.LineSnapshot
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.RealtimeStats

internal data class PlayableVideo(val video: Metadata.Video, val default: Boolean = false)
internal data class PlayableAudio(val audio: Metadata.Audio, val default: Boolean = false)

private fun Int?.rate() = this?.takeIf { it > 0 }?.humanizeBitrate()
private fun String?.languageName() = this?.takeIf {
    it != "und" && it.matches(Regex("[a-zA-Z]{2,3}([-_][a-zA-Z0-9]{2,8})*"))
}?.humanizeLanguage()
private fun Metadata.Video.valid() = (width ?: 0) > 0 && (height ?: 0) > 0
private fun String?.codec() = this?.substringAfter('/')?.takeIf { it.matches(Regex("[a-zA-Z0-9.+_-]{1,48}")) }
private fun List<String>.description() = filter { it.isNotBlank() }.distinct().joinToString(" · ")

internal fun trackSnapshot(
    actual: Metadata.Video?,
    audio: Metadata.Audio?,
    videos: List<PlayableVideo>,
    audios: List<PlayableAudio>,
    subtitles: List<Metadata.Subtitle>,
    stats: RealtimeStats,
    mode: Metadata.VideoTrackMode?,
    format: String? = null,
    encryption: String? = null,
): LineSnapshot? {
    val playing = actual?.takeIf { it.valid() }
    val catalog = videos.ifEmpty { listOfNotNull(playing?.let { PlayableVideo(it) }) }
    val sound = audios.ifEmpty { listOfNotNull(audio?.let { PlayableAudio(it) }) }
    if (catalog.isEmpty() && sound.isEmpty()) return null

    // Adaptive selections can include several renditions. Probe data describes only the decoder input.
    val sameSize = catalog.filter { it.video.width == playing?.width && it.video.height == playing?.height }
    val active = sameSize.singleOrNull() ?: sameSize.singleOrNull {
        it.video.bitrate == playing?.bitrate && it.video.mimeType == playing?.mimeType
    } ?: catalog.singleOrNull()?.takeIf { !it.video.valid() && playing != null }
    fun PlayableVideo.labels(): List<String> {
        if (this !== active || playing == null) return video.playbackLabels(RealtimeStats())
        return playing.copy(
            color = playing.color ?: video.color,
            frameRate = playing.frameRate?.takeIf { it > 0 } ?: video.frameRate,
            mimeType = playing.mimeType ?: video.mimeType,
        ).playbackLabels(stats)
    }
    val ordered = catalog.sortedWith(compareByDescending<PlayableVideo> {
        val v = if (it === active && playing != null) playing else it.video
        if (v.valid()) v.width!!.toLong() * v.height!! else 0L
    }.thenByDescending { it.video.frameRate }.thenByDescending { it.video.bitrate })
    val best = ordered.firstOrNull()?.labels().orEmpty().ifEmpty { playing?.playbackLabels(stats).orEmpty() }
    val videoRows = ordered.map {
        val labels = it.labels()
        (labels + listOfNotNull(it.video.bitrate.rate(), "默认".takeIf { _ -> it.default })).description()
            .ifEmpty { "规格未知" }
    }
    val audioRows = sound.map { track ->
        val a = track.audio
        val labels = a.playbackLabels()
        (listOfNotNull(a.language.languageName()) + labels + listOfNotNull(
            a.mimeType.codec().takeIf { labels.isEmpty() },
            a.sampleRate?.takeIf { it > 0 }?.let { "$it Hz" }, a.bitrate.rate(),
            "默认".takeIf { track.default },
        )).description().ifEmpty { "规格未知" }
    }
    val textRows = subtitles.map { sub ->
        listOfNotNull(sub.language.languageName(), (sub.selectionKey?.mimeType ?: sub.mimeType).codec(),
            "默认".takeIf { sub.isDefault }).description().ifEmpty { "规格未知" }
    }
    return LineSnapshot(
        at = System.currentTimeMillis(), format = format, encryption = encryption, best = best,
        played = playing?.playbackLabels(stats)?.description()?.ifBlank { null },
        mode = if (catalog.size < 2) null else when (mode) {
            Metadata.VideoTrackMode.ADAPTIVE -> "自动（随网速）"
            Metadata.VideoTrackMode.FIXED -> "手动选择"
            Metadata.VideoTrackMode.HIGHEST -> "最高画质"
            else -> null
        },
        video = videoRows, audio = audioRows, subtitles = textRows,
    )
}
