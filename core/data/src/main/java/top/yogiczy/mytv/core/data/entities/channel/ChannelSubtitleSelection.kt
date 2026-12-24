package top.yogiczy.mytv.core.data.entities.channel

import kotlinx.serialization.Serializable
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceUrl
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class SubtitleTrackKey(
    val id: String? = null,
    val language: String? = null,
    val label: String? = null,
    val mimeType: String? = null,
    val roleFlags: Int = 0,
    val forced: Boolean = false,
    val service: Int? = null,
) {
    /** Match a supported track in the new catalog. An ambiguous match leaves selection to the player. */
    fun findIn(tracks: List<SubtitleTrackKey>, sameLine: Boolean): Int? {
        val language = language.normalizedLanguage()
        val label = label?.trim()?.lowercase(Locale.ROOT)?.takeIf(String::isNotEmpty)
        val compatible = tracks.withIndex().filter { (_, candidate) ->
            val candidateLanguage = candidate.language.normalizedLanguage()
            forced == candidate.forced && roleFlags == candidate.roleFlags &&
                (language == null || candidateLanguage == null || language == candidateLanguage) &&
                (service == null || candidate.service == null || service == candidate.service)
        }
        if (sameLine && !id.isNullOrBlank()) {
            compatible.singleOrNull { it.value.id == id && it.value.mimeType == mimeType }
                ?.let { return it.index }
        }

        val labelled = compatible.filter { (_, candidate) ->
            label != null && label == candidate.label?.trim()?.lowercase(Locale.ROOT)
        }
        if (labelled.isNotEmpty()) return labelled.singleOrNull()?.index
        val sameService = compatible.filter { (_, candidate) ->
            service != null && service == candidate.service && mimeType == candidate.mimeType
        }
        if (sameService.isNotEmpty()) return sameService.singleOrNull()?.index
        if (language != null) {
            return compatible.singleOrNull { (_, candidate) ->
                candidate.language.normalizedLanguage() == language && (label == null || candidate.label.isNullOrBlank())
            }?.index
        }
        if (!sameLine || label != null || service != null || mimeType == null) return null
        return compatible.singleOrNull { it.value.mimeType == mimeType && it.value.language.normalizedLanguage() == null }
            ?.index
    }

}

/** A stored entry with no track represents an explicit choice to turn subtitles off. */
@Serializable
data class ChannelSubtitleSelection(val track: SubtitleTrackKey? = null, val lineId: String? = null) {
    companion object {
        fun lineId(url: String): String = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

@Serializable
data class ChannelSubtitleSelectionList(private val value: List<Entry> = emptyList()) {
    @Serializable
    data class Entry(
        val sourceName: String,
        val sourceId: String,
        val channelName: String,
        val groupName: String,
        val lineIds: List<String>,
        val selection: ChannelSubtitleSelection? = null,
        val media: ChannelMediaTracks = ChannelMediaTracks(),
    )

    fun selection(source: IptvSource, channel: Channel, available: ChannelList): ChannelSubtitleSelection? =
        find(source, channel, available)?.selection

    fun remember(source: IptvSource, channel: Channel, available: ChannelList, selection: ChannelSubtitleSelection?)
        : ChannelSubtitleSelectionList = update(source, channel, available) { it.copy(selection = selection) }

    fun rememberMedia(source: IptvSource, channel: Channel, available: ChannelList, media: ChannelMediaTracks) =
        update(source, channel, available) { it.copy(media = media) }

    private fun update(
        source: IptvSource, channel: Channel, available: ChannelList, transform: (Entry) -> Entry,
    ): ChannelSubtitleSelectionList {
        if (channel.name.isBlank() || channel.lineList.none { it.url.isNotBlank() }) return this
        val previous = find(source, channel, available)
        val remaining = value.filterNot { it == previous }
        val next = transform(Entry(
            source.name, source.identity(), channel.name, channel.groupName, channel.lineIds(),
            previous?.selection, previous?.media ?: ChannelMediaTracks(),
        ))
        return ChannelSubtitleSelectionList(
            if (next.selection == null && next.media == ChannelMediaTracks()) remaining else remaining + next
        )
    }

    fun updateSource(old: IptvSource, updated: IptvSource): ChannelSubtitleSelectionList {
        val oldSourceId = old.identity()
        val newSourceId = updated.identity()
        return ChannelSubtitleSelectionList(value.mapNotNull {
            if (it.sourceName != old.name || it.sourceId != oldSourceId) it
            else if (oldSourceId != newSourceId) null
            else it.copy(sourceName = updated.name)
        })
    }

    fun find(source: IptvSource, channel: Channel, available: ChannelList): Entry? {
        val sourceId = source.identity()
        val candidates = value.filter {
            it.sourceName == source.name && it.sourceId == sourceId &&
                it.channelName == channel.name && it.groupName == channel.groupName
        }
        if (candidates.isEmpty()) return null
        val lineIds = channel.lineIds()
        return candidates.singleOrNull { it.lineIds == lineIds } ?: candidates.singleOrNull()?.takeIf {
            available.count { it.name == channel.name && it.groupName == channel.groupName } == 1
        }
    }

    private fun IptvSource.identity() = ChannelSubtitleSelection.lineId(IptvSourceUrl.parse(url).requestUrl)

    private fun Channel.lineIds() = lineList.map { ChannelSubtitleSelection.lineId(it.url) }.sorted()
}
