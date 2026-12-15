package top.yogiczy.mytv.core.data.entities.epg

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.Epg.Companion.recentProgramme
import java.util.Locale

/**
 * 频道节目单列表
 */
@Serializable
@Immutable
data class EpgList(
    val value: List<Epg> = emptyList(),
    @Transient
    val isInitializing: Boolean = false,
    @Transient
    val knownMissing: Set<String> = emptySet(),
    @Transient
    val awaitingSnapshot: Boolean = false,
) : List<Epg> by value {
    // Indexes belong to this immutable guide, so a refresh/source switch cannot reuse old matches.
    private val byId by lazy {
        buildMap {
            value.forEach { epg -> epg.channelId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
                if (!containsKey(id)) put(id, epg)
            } }
        }
    }

    private val byName by lazy {
        buildMap<String, MutableList<Epg>> {
            value.forEach { epg -> epg.channelList.forEach { name ->
                val normalized = name.trim().lowercase(Locale.ROOT)
                if (normalized.isNotEmpty()) {
                    val entries = getOrPut(normalized) { mutableListOf() }
                    if (entries.lastOrNull() !== epg) entries.add(epg)
                }
            } }
        }
    }

    companion object {
        fun EpgList.recentProgramme(channel: Channel, playback: EpgProgramme? = null): EpgProgrammeRecent? {
            if (playback != null) return EpgProgrammeRecent(
                now = playback,
                next = displayGuide(channel, playback.startAt).programmeList.asSequence()
                    .filter { it.startAt >= playback.endAt && it.endAt > it.startAt }
                    .minByOrNull { it.startAt },
            )
            if (awaitingSnapshot) return null
            if (isInitializing && match(channel) == null && channelKey(channel) !in knownMissing) {
                return EpgProgrammeRecent(now = EpgDisplaySchedule.LOADING_PROGRAMME)
            }
            return displayGuide(channel).recentProgramme()
        }

        fun EpgList.displayGuide(channel: Channel, at: Long = System.currentTimeMillis()): Epg {
            val actual = match(channel, at)
            if (actual != null) return actual.displayGuide(at)
            return Epg(
                channelList = listOf(channel.epgName.ifBlank { channel.name }),
                programmeList = EpgDisplaySchedule.hourly(at),
            )
        }

        fun EpgList.displayGuideOrLoading(channel: Channel, at: Long = System.currentTimeMillis()): Epg {
            val actual = match(channel, at)
            if (actual != null) return actual.displayGuide(at)
            if (isInitializing && channelKey(channel) !in knownMissing) {
                return Epg(
                    channelList = listOf(channel.epgName.ifBlank { channel.name }),
                    programmeList = EpgProgrammeList(),
                    isLoading = true,
                )
            }
            return displayGuide(channel, at)
        }

        internal fun channelKey(channel: Channel): String = listOf(
            channel.epgId.trim(), channel.epgName.trim().lowercase(Locale.ROOT),
            channel.standardName.trim().lowercase(Locale.ROOT), channel.name.trim().lowercase(Locale.ROOT),
        ).joinToString("\u0000")

        // Projections must retain all namesakes: the best match can change at midnight.
        internal fun EpgList.candidates(channel: Channel): List<Epg> {
            if (isEmpty()) return emptyList()

            channel.epgId.trim().takeIf { it.isNotEmpty() }?.let { id ->
                byId[id]?.let { return listOf(it) }
                // Older cached EPG data may have ids only in channelList.
                byName[id.lowercase(Locale.ROOT)]?.let { return it }
            }
            for (name in listOf(channel.epgName, channel.standardName, channel.name)) {
                byName[name.trim().lowercase(Locale.ROOT)]?.let { return it }
            }
            return emptyList()
        }

        fun EpgList.match(channel: Channel, at: Long = System.currentTimeMillis()): Epg? {
            val options = candidates(channel)
            if (options.size <= 1) return options.firstOrNull()
            return options.firstOrNull { guide ->
                guide.programmeList.any { it.startAt <= at && at < it.endAt }
            } ?: options.first()
        }

        fun EpgList.selectChannels(channels: Iterable<Channel>): EpgList {
            val selected = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Epg, Boolean>())
            channels.forEach { selected.addAll(candidates(it)) }
            return EpgList(filter { it in selected })
        }

        fun example(channelList: ChannelList): EpgList {
            return EpgList(channelList.map(Epg.Companion::example))
        }

        private val semaphore = Semaphore(1)
        suspend fun <T> action(action: () -> T): T {
            return semaphore.withPermit {
                withContext(Dispatchers.Default) { action() }
            }
        }
    }
}
