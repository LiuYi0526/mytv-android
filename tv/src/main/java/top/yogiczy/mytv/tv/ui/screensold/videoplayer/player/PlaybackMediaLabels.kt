package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

internal enum class PlaybackLabelKind(val title: String) {
    RESOLUTION("分辨率"),
    FRAME_RATE("帧率"),
    HDR("HDR"),
    DOLBY("杜比"),
    VIDEO_CODEC("视频编码"),
    AUDIO_CODEC("音频编码"),
    CHANNELS("声道"),
}

@OptIn(UnstableApi::class)
internal fun VideoPlayer.Metadata.Video.playbackLabels(
    stats: VideoPlayer.RealtimeStats,
    hidden: Set<PlaybackLabelKind> = emptySet(),
): List<String> = buildList {
    if (PlaybackLabelKind.RESOLUTION !in hidden) {
        height?.takeIf { it > 0 }?.let { height ->
            val suffix = when (stats.videoScanType) {
                VideoScanType.INTERLACED -> "i"
                VideoScanType.PROGRESSIVE -> "p"
                null -> null
            }
            if (suffix != null) add("$height$suffix")
            else add(width?.takeIf { it > 0 }?.let { "${it}×$height" } ?: "${height}线")
        }
    }

    if (mimeType == MimeTypes.VIDEO_DOLBY_VISION || mimeType == "dolby-vision") {
        if (PlaybackLabelKind.DOLBY !in hidden) add("Dolby Vision")
    } else if (PlaybackLabelKind.HDR !in hidden) {
        hdrLabel(stats)?.let { add(it) }
    }
    if (PlaybackLabelKind.FRAME_RATE !in hidden) {
        stats.displayVideoFrameRate(frameRate)?.let { add("${it.roundToInt()}FPS") }
    }
    if (PlaybackLabelKind.VIDEO_CODEC !in hidden) videoCodecLabel()?.let { add(it) }
}

@OptIn(UnstableApi::class)
private fun VideoPlayer.Metadata.Video.hdrLabel(stats: VideoPlayer.RealtimeStats): String? {
    val transfer = stats.videoPreferredColorTransfer?.toVideoTransferLabel() ?: color?.transfer
    return when {
        stats.videoHasHdr10Plus -> "HDR10+"
        transfer == C.COLOR_TRANSFER_HLG.toVideoTransferLabel() -> "HLG"
        transfer == C.COLOR_TRANSFER_ST2084.toVideoTransferLabel() -> {
            if (color?.hasHdrStaticMetadata == true || stats.videoHasHdrStaticMetadata) "HDR10" else "HDR"
        }
        else -> null
    }
}

private fun VideoPlayer.Metadata.Video.videoCodecLabel(): String? = when (mimeType.codecSubtype()) {
    "avc", "h264" -> "H.264"
    "hevc", "h265" -> "H.265"
    "av01", "av1" -> "AV1"
    "x-vnd.on2.vp9", "vp9" -> "VP9"
    "x-vnd.on2.vp8", "vp8" -> "VP8"
    "mpeg2", "mpeg2video" -> "MPEG-2"
    "mp4v-es", "mpeg4" -> "MPEG-4"
    "3gpp", "h263" -> "H.263"
    "wvc1", "vc1" -> "VC-1"
    "mjpeg" -> "MJPEG"
    "dolby-vision" -> when (codecs?.substringBefore('.')?.lowercase()) {
        "dvhe", "dvh1" -> "H.265"
        "dvav", "dva1" -> "H.264"
        "dav1" -> "AV1"
        else -> null
    }
    else -> null
}

internal fun VideoPlayer.RealtimeStats.displayVideoFrameRate(reported: Float?): Float? {
    val rate = if (videoFieldRate != null) videoFrameRate
    else reported?.takeIf { it.isFinite() && it > 0 } ?: videoFrameRate
    return rate?.takeIf { it.isFinite() && it > 0 }
}

internal fun VideoPlayer.Metadata.Audio.playbackLabels(
    hidden: Set<PlaybackLabelKind> = emptySet(),
): List<String> = buildList {
    if (PlaybackLabelKind.CHANNELS !in hidden) {
        val badge = channelsBadgeLabel?.takeIf { it.isNotBlank() }
            ?: channels?.takeIf { it > 0 }?.toAudioChannelBadgeLabel()
            ?: channelsLabel?.takeIf { it.isNotBlank() && it != "菁彩声" }
        badge?.let { add(it) }
    }

    val codec = mimeType.codecSubtype()
    val codecLabel = audioCodecName(codec)
    val dolbyLabel = when (codec) {
        "ac3" -> "Dolby Digital"
        "eac3" -> "Dolby Digital+"
        "true-hd", "truehd" -> "Dolby TrueHD"
        "eac3-joc" -> "Dolby Atmos"
        else -> null
    }
    val showDolby = dolbyLabel != null && PlaybackLabelKind.DOLBY !in hidden
    if (PlaybackLabelKind.AUDIO_CODEC !in hidden && !showDolby) codecLabel?.let { add(it) }
    if (PlaybackLabelKind.DOLBY !in hidden && dolbyLabel != null) add(dolbyLabel)
}

internal fun VideoPlayer.Metadata.Audio.audioTrackCodecLabel(): String? {
    val codec = mimeType.codecSubtype()
    return when (codec) {
        "mpeg" -> "MPEG 音频"
        else -> audioCodecName(codec) ?: mimeType?.substringAfter('/')?.takeIf { it.isNotBlank() }
    }
}

private fun audioCodecName(codec: String?): String? =
    when (codec) {
        "mp4a-latm", "aac", "aac_latm" -> "AAC"
        "av3a" -> "AV3A"
        "ac3" -> "AC-3"
        "eac3", "eac3-joc" -> "E-AC-3"
        "ac4" -> "AC-4"
        "true-hd", "truehd" -> "TrueHD"
        "vnd.dts", "dts" -> "DTS"
        "vnd.dts.hd" -> "DTS-HD"
        "vnd.dts.hd;profile=lbr" -> "DTS Express"
        "vnd.dts.uhd;profile=p2" -> "DTS:X"
        "mpeg", "mpeg-l3", "mp3" -> "MP3"
        "mpeg-l1", "mp1" -> "MP1"
        "mpeg-l2", "mp2" -> "MP2"
        "opus" -> "Opus"
        "vorbis" -> "Vorbis"
        "flac" -> "FLAC"
        "alac" -> "ALAC"
        "raw" -> "PCM"
        "mha1", "mhm1" -> "MPEG-H"
        else -> if (codec?.startsWith("pcm_") == true) "PCM" else null
    }

internal fun Int.toAudioChannelBadgeLabel(): String = when (this) {
    1 -> "1.0"
    2 -> "2.0"
    3 -> "2.1"
    4 -> "4.0"
    5 -> "5.0"
    6 -> "5.1"
    7 -> "6.1"
    8 -> "7.1"
    10 -> "7.1.2"
    12 -> "7.1.4"
    24 -> "22.2"
    else -> "${this}声道"
}

private fun String?.codecSubtype(): String? = this?.trim()?.substringAfter('/')?.lowercase()
