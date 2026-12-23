package top.yogiczy.mytv.core.data.repositories.epg

import java.time.Instant
import java.time.ZoneId
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList

/** Retain complete local dates. An ongoing programme survives a midnight boundary. */
class EpgHistoryRetention(
    days: Int,
    private val now: Long = System.currentTimeMillis(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    internal val dayCount = days.coerceIn(DAYS)
    private val cutoff = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        .minusDays(dayCount.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()

    // Schedules are sorted. Report local start dates without traversing every programme again.
    internal fun summary(channels: List<Epg>): String {
        var first = Long.MAX_VALUE
        var last = Long.MIN_VALUE
        var count = 0
        for (epg in channels) {
            val programmes = epg.programmeList
            if (programmes.isEmpty()) continue
            count += programmes.size
            first = minOf(first, programmes.first().startAt)
            last = maxOf(last, programmes.last().startAt)
        }
        if (count == 0) return "0 条"
        fun date(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        return "$count 条 (${date(first)} 至 ${date(last)})"
    }

    fun trim(guide: EpgList): EpgList {
        var changed = false
        val channels = guide.map { epg ->
            val programmes = epg.programmeList
            if (programmes.none { it.endAt <= cutoff }) epg
            else epg.withProgrammes(programmes.filter { it.endAt > cutoff }).also { changed = true }
        }
        return if (changed) guide.copy(value = channels) else guide
    }

    internal fun historyFrom(guide: EpgList): List<Epg> = guide.mapNotNull { epg ->
        if (epg.channelId.isNullOrBlank()) return@mapNotNull null
        val retained = epg.programmeList.filter { it.endAt > cutoff }
        if (retained.isEmpty()) null else epg.withProgrammes(retained)
    }

    internal fun merge(fresh: EpgList, history: List<Epg>): EpgList {
        val current = trim(fresh)
        if (history.isEmpty()) return current
        val previousById = history.associateBy { it.channelId }.toMutableMap()
        val merged = current.map { epg ->
            val previous = previousById.remove(epg.channelId) ?: return@map epg
            val latest = epg.programmeList
            // A temporarily empty XMLTV channel can still have a valid cached schedule.
            if (latest.isEmpty()) return@map epg.copy(programmeList = previous.programmeList)
            // XMLTV entries and retained entries are already ordered by start time.
            var firstCandidate = 0
            val missing = previous.programmeList.filter { old ->
                if (old.endAt > now) return@filter false
                while (firstCandidate < latest.size && latest[firstCandidate].endAt <= old.startAt) {
                    firstCandidate++
                }
                firstCandidate == latest.size || latest[firstCandidate].startAt >= old.endAt
            }
            if (missing.isEmpty()) epg else epg.withProgrammes((latest + missing).sortedBy { it.startAt })
        }
        return current.copy(value = merged + previousById.values)
    }

    private fun Epg.withProgrammes(programmes: List<EpgProgramme>) = copy(programmeList = EpgProgrammeList(programmes))

    companion object {
        const val DEFAULT_DAYS = 7
        val DAYS = 0..30
    }
}
