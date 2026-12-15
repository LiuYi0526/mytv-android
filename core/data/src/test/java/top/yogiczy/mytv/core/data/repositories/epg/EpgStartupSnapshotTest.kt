package top.yogiczy.mytv.core.data.repositories.epg

import java.util.concurrent.TimeUnit
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuideOrLoading
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.recentProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.selectChannels
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme.Companion.progress
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.core.data.utils.Globals

class EpgStartupSnapshotTest {
    @Test fun sameNameFallbackSurvivesProjectionAndSwitchesAtMidnightButExactIdWins() {
        val channel = Channel(name = "北京卫视4K", epgName = "北京卫视", epgId = "missing")
        fun slot(id: String, start: Long) = Epg(
            channelId = id, channelList = listOf("北京卫视"),
            programmeList = EpgProgrammeList(listOf(EpgProgramme(start, start + 100, id))),
        )
        val projected = EpgList(listOf(slot("43", 0), slot("other", 100))).selectChannels(listOf(channel))
        val hot = EpgStartupSnapshotStore.buildHotGuide(projected, listOf(channel), 90).guide
        assertEquals("43", hot.match(channel, 99)?.channelId)
        assertEquals("other", hot.match(channel, 100)?.channelId)
        assertEquals("43", hot.match(channel.copy(epgId = "43"), 100)?.channelId)
        assertEquals("43", hot.match(channel, 201)?.channelId)
    }

    @Test fun snapshotDistinguishesKnownEmptyAndMissingFromUnseenChannels() {
        val empty = Channel(name = "Declared", epgId = "empty")
        val missing = Channel(name = "Missing", epgId = "missing")
        assertNull(EpgList(isInitializing = true, awaitingSnapshot = true).recentProgramme(missing))
        val guide = EpgList(listOf(Epg(channelId = "empty")))
        val hot = EpgStartupSnapshotStore.buildHotGuide(guide, listOf(empty, missing)).guide
            .copy(isInitializing = true)
        for (channel in listOf(empty, missing)) {
            assertEquals(EpgDisplaySchedule.UNKNOWN_TITLE, hot.recentProgramme(channel)?.now?.title)
            assertFalse(hot.displayGuideOrLoading(channel).isLoading)
        }
        assertTrue(hot.displayGuideOrLoading(missing.copy(epgId = "other")).isLoading)
        assertTrue(EpgStartupSnapshotStore.buildHotGuide(
            guide.copy(isInitializing = true), listOf(missing),
        ).guide.knownMissing.isEmpty())
    }

    @Test fun selectionKeyIsOrderIndependentAndDetectsChannelChanges() {
        val ch1 = Channel(name = "CCTV-1 综合", standardName = "CCTV1", epgName = "CCTV1", epgId = "cctv1")
        val ch2 = Channel(name = "翡翠台", standardName = "翡翠台", epgName = "TVB翡翠台", epgId = "jade")
        val ch2CaseVariant = ch2.copy(epgName = "tvb翡翠台 ")

        assertEquals(
            EpgStartupSnapshotStore.selectionKey(listOf(ch1, ch2)),
            EpgStartupSnapshotStore.selectionKey(listOf(ch2CaseVariant, ch1)),
        )
        assertNotEquals(
            EpgStartupSnapshotStore.selectionKey(listOf(ch1)),
            EpgStartupSnapshotStore.selectionKey(listOf(ch1, ch2)),
        )
    }

    @Test fun buildHotGuideKeepsOnlyMatchedPriorityChannelsAndRecentWindow() {
        val now = 1_800_000_000_000L
        val hour = TimeUnit.HOURS.toMillis(1)
        val day = TimeUnit.DAYS.toMillis(1)

        val matchedEpg = Epg(
            channelId = "fav",
            channelList = listOf("Favorite Channel"),
            logo = "https://example.test/fav.png",
            programmeList = EpgProgrammeList(
                listOf(
                    EpgProgramme(now - 3 * day, now - 3 * day + hour, "Too old"),
                    EpgProgramme(now - hour, now + hour, "Current show"),
                    EpgProgramme(now + hour, now + 2 * hour, "Next show"),
                    EpgProgramme(now + 5 * day, now + 5 * day + hour, "Far future"),
                )
            ),
        )
        val unmatchedEpg = Epg(
            channelId = "other",
            channelList = listOf("Other Channel"),
            programmeList = EpgProgrammeList(
                listOf(EpgProgramme(now - hour, now + hour, "Unmatched show"))
            ),
        )

        val result = EpgStartupSnapshotStore.buildHotGuide(
            guide = EpgList(listOf(matchedEpg, unmatchedEpg)),
            priorityChannels = listOf(Channel(name = "Favorite Channel", epgId = "fav")),
            now = now,
        )

        assertTrue(result.trimmedFuture)
        assertEquals(1, result.guide.size)
        assertEquals(
            listOf("Current show", "Next show"),
            result.guide.single().programmeList.map { it.title },
        )
        assertEquals("https://example.test/fav.png", result.guide.single().logo)
    }

    @Test fun buildHotGuideMarksUntrimmedWhenGuideHasNoProgrammesBeyondWindow() {
        val now = 1_800_000_000_000L
        val hour = TimeUnit.HOURS.toMillis(1)
        val epg = Epg(
            channelId = "ch1",
            channelList = listOf("Ch1"),
            programmeList = EpgProgrammeList(
                listOf(EpgProgramme(now, now + hour, "Today show"))
            ),
        )

        val result = EpgStartupSnapshotStore.buildHotGuide(
            guide = EpgList(listOf(epg)),
            priorityChannels = listOf(Channel(name = "Ch1", epgId = "ch1")),
            now = now,
        )

        assertFalse(result.trimmedFuture)
        assertEquals(listOf("Today show"), result.guide.single().programmeList.map { it.title })
    }

    @Test fun initializingEpgListDistinguishesLoadingFromUnknownWithoutAffectingSerialization() {
        val now = System.currentTimeMillis()
        val matchedChannel = Channel(name = "CCTV-1", epgId = "cctv1")
        val unmatchedChannel = Channel(name = "地方台", epgId = "local")
        val matchedEpg = Epg(
            channelId = "cctv1",
            channelList = listOf("CCTV-1"),
            programmeList = EpgProgrammeList(
                listOf(EpgProgramme(now - 600_000L, now + 600_000L, "新闻联播"))
            ),
        )

        val initializing = EpgList(listOf(matchedEpg), isInitializing = true)
        assertEquals("新闻联播", initializing.recentProgramme(matchedChannel)?.now?.title)

        val loadingRecent = initializing.recentProgramme(unmatchedChannel)
        assertEquals(EpgDisplaySchedule.LOADING_TITLE, loadingRecent?.now?.title)
        assertNull(loadingRecent?.next)
        assertEquals(0f, loadingRecent!!.now!!.progress(now), 0.0001f)

        val loadingDisplay = initializing.displayGuideOrLoading(unmatchedChannel, now)
        assertTrue(loadingDisplay.isLoading)
        assertTrue(loadingDisplay.programmeList.isEmpty())

        val settled = initializing.copy(isInitializing = false)
        assertEquals(EpgDisplaySchedule.UNKNOWN_TITLE, settled.recentProgramme(unmatchedChannel)?.now?.title)
        val settledDisplay = settled.displayGuideOrLoading(unmatchedChannel, now)
        assertFalse(settledDisplay.isLoading)
        assertTrue(settledDisplay.programmeList.isNotEmpty())

        val encoded = Globals.json.encodeToString(initializing)
        assertFalse(encoded.contains("isInitializing"))
    }
}
