package top.yogiczy.mytv.core.data.entities.channel

import java.util.Locale
import kotlinx.serialization.Serializable

/** Only user actions change these values. An ABR rendition is never a fixed choice. */
@Serializable
data class ChannelMediaTracks(
    val audio: AudioTrackKey? = null,
    val video: VideoTrackKey? = null,
    val adaptive: Boolean = false,
)

@Serializable
data class AudioTrackKey(
    val language: String?,
    val label: String?,
    val mimeType: String?,
    val roles: Int,
    val channels: Int,
    val sampleRate: Int,
    val bitrate: Int,
    val lineId: String?,
) {
    fun findIn(tracks: List<AudioTrackKey>): Int? {
        val lang = language.normalizedLanguage()
        val name = label?.trim()?.takeIf { it.isNotEmpty() }
        val candidates = tracks.withIndex().filter { (_, other) ->
            roles == other.roles && lang == other.language.normalizedLanguage() &&
                (name == null || name.equals(other.label?.trim(), ignoreCase = true)) &&
                (lang != null || name != null || (lineId != null && lineId == other.lineId)) &&
                (channels <= 0 || channels == other.channels) &&
                (mimeType == null || mimeType == other.mimeType)
        }
        return candidates.singleOrNull()?.index ?: candidates.singleOrNull {
            it.value.sampleRate == sampleRate && it.value.bitrate == bitrate
        }?.index
    }
}

@Serializable
data class VideoTrackKey(
    val width: Int,
    val height: Int,
    val mimeType: String?,
    val roles: Int,
    val frameRate: Float,
    val transfer: Int?,
    val bitrate: Int,
) {
    fun findIn(tracks: List<VideoTrackKey>): Int? {
        if (width <= 0 || height <= 0) return null
        val candidates = tracks.withIndex().filter { (_, other) ->
            width == other.width && height == other.height && mimeType == other.mimeType &&
                roles == other.roles && transfer == other.transfer &&
                (frameRate <= 0 || other.frameRate <= 0 || kotlin.math.abs(frameRate - other.frameRate) < 0.1f)
        }
        return candidates.singleOrNull()?.index ?: candidates.singleOrNull {
            bitrate > 0 && bitrate == it.value.bitrate
        }?.index
    }
}

internal fun String?.normalizedLanguage(): String? {
    val tag = this?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() && it != "und" }
        ?: return null
    val base = tag.substringBefore('-')
    val language = runCatching { Locale.forLanguageTag(base).isO3Language }.getOrDefault(base)
    return language.ifEmpty { base } + tag.removePrefix(base)
}
