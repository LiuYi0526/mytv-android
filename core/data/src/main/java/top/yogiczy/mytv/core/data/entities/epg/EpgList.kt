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
    @Transient
    val sources: List<GuideSource> = emptyList(),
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

    private val candidatesByChannel by lazy(LazyThreadSafetyMode.PUBLICATION) {
        java.util.Collections.synchronizedMap(java.util.IdentityHashMap<Channel, List<Epg>>())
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

        fun EpgList.currentProgramme(channel: Channel, at: Long = System.currentTimeMillis()): EpgProgramme? {
            if (awaitingSnapshot || isEmpty()) return null
            val actual = match(channel, at) ?: return null
            return actual.programmeAt(at)?.takeUnless { EpgDisplaySchedule.isPlaceholderTitle(it.title) }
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
            candidatesByChannel[channel]?.let { return it }
            return lookup(channel) { _, choices -> choices }.also { resolved ->
                candidatesByChannel[channel] = resolved
            }
        }

        // Diagnostics and playback must use exactly the same priority and tie breaker.
        internal inline fun <T> EpgList.lookup(
            channel: Channel, result: (MatchField?, List<Epg>) -> T,
        ): T {
            if (isNotEmpty()) {
                val id = channel.epgId.trim()
                if (id.isNotEmpty()) {
                    byId[id]?.let { return result(MatchField.ID, listOf(it)) }
                    byName[id.lowercase(Locale.ROOT)]?.let { return result(MatchField.ID_ALIAS, it) }
                }
                val epgName = channel.epgName.trim()
                val standard = channel.standardName.trim()
                val name = channel.name.trim()
                byName[epgName.lowercase(Locale.ROOT)]?.let { return result(MatchField.TVG_NAME, it) }
                byName[standard.lowercase(Locale.ROOT)]?.let {
                    return result(if (standard == name) MatchField.NAME else MatchField.STANDARD_NAME, it)
                }
                byName[name.lowercase(Locale.ROOT)]?.let { return result(MatchField.NAME, it) }
            }
            return result(null, emptyList())
        }

        fun EpgList.match(channel: Channel, at: Long = System.currentTimeMillis()): Epg? {
            return choose(candidates(channel), at)
        }

        internal fun choose(options: List<Epg>, at: Long): Epg? {
            if (options.size <= 1) return options.firstOrNull()
            return options.firstOrNull { guide ->
                guide.programmeList.any { it.startAt <= at && at < it.endAt }
            } ?: options.first()
        }

        fun EpgList.selectChannels(channels: Iterable<Channel>): EpgList {
            val selected = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Epg, Boolean>())
            channels.forEach { selected.addAll(candidates(it)) }
            if (sources.isEmpty()) return EpgList(filter { it in selected })
            val kept = ArrayList<Epg>(selected.size)
            var start = 0
            val projected = sources.map { source ->
                val before = kept.size
                value.subList(start, start + source.count).filterTo(kept) { it in selected }
                start += source.count
                source.copy(count = kept.size - before)
            }
            return EpgList(kept, sources = projected)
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
