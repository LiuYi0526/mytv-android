package top.yogiczy.mytv.core.data.repositories.epg

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList

class EpgHistoryRetentionTest {
    private fun time(value: String) = Instant.parse(value).toEpochMilli()

    private fun programme(title: String, start: String, end: String) = EpgProgramme(time(start), time(end), title)

    private fun channel(id: String, vararg programmes: EpgProgramme) =
        Epg(channelId = id, programmeList = EpgProgrammeList(programmes.toList()))

    @Test fun keepsMissingPastEntriesAndLetsNewScheduleCorrectOverlappingTimes() {
        val retention = EpgHistoryRetention(7, time("2026-12-03T12:00:00Z"), ZoneId.of("UTC"))
        val removedFromFeed = programme("Five days ago", "2026-11-28T07:00:00Z", "2026-11-28T08:00:00Z")
        val incorrectTime = programme("Old listing", "2026-12-02T08:00:00Z", "2026-12-02T09:00:00Z")
        val corrected = programme("Corrected", "2026-12-02T08:30:00Z", "2026-12-02T09:30:00Z")
        val staleFuture = programme("Stale future", "2026-12-04T08:00:00Z", "2026-12-04T09:00:00Z")
        val expired = programme("Expired", "2026-11-25T23:00:00Z", "2026-11-26T00:00:00Z")
        val old = EpgList(listOf(channel("one", expired, removedFromFeed, incorrectTime, staleFuture)))
        val fresh = EpgList(listOf(channel("one", corrected)))

        assertEquals(listOf(removedFromFeed, corrected), retention.merge(fresh, retention.historyFrom(old)).single().programmeList.value)
    }

    @Test fun zeroDaysStillShowsProgrammeThatContinuesAfterMidnight() {
        val retention = EpgHistoryRetention(0, time("2026-12-03T00:30:00Z"), ZoneId.of("UTC"))
        val ended = programme("Yesterday", "2026-12-02T22:00:00Z", "2026-12-02T23:00:00Z")
        val live = programme("Continues into today", "2026-12-02T23:00:00Z", "2026-12-03T01:00:00Z")
        val guide = EpgList(listOf(channel("one", ended, live)))
        assertEquals(listOf(live), retention.trim(guide).single().programmeList.value)
    }

    @Test fun cutoffUsesLocalMidnightAcrossDaylightSavingChange() {
        val retention = EpgHistoryRetention(1, time("2026-03-09T05:00:00Z"), ZoneId.of("America/New_York"))
        val expired = programme("Saturday", "2026-03-08T03:00:00Z", "2026-03-08T04:00:00Z")
        val retained = programme("Sunday", "2026-03-08T05:00:00Z", "2026-03-08T06:00:00Z")
        val guide = EpgList(listOf(channel("one", expired, retained)))
        assertEquals(listOf(retained), retention.trim(guide).single().programmeList.value)
    }
}
