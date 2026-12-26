package top.yogiczy.mytv.core.data.entities.epg

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.currentProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.recentProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide

class EpgListMatchTest {
    private fun guide(id: String, name: String) = Epg(channelId = id, channelList = listOf(id, name))

    @Test fun replayInfoUsesTheFollowingBroadcastRatherThanTheLiveClock() {
        val channel = Channel(name = "Channel")
        val past = EpgProgramme(10, 20, "Replay")
        val following = EpgProgramme(20, 30, "Next after replay")
        val list = EpgList(listOf(Epg(channelList = listOf(channel.name),
            programmeList = EpgProgrammeList(listOf(past, following)))))
        assertEquals(EpgProgrammeRecent(past, following), list.recentProgramme(channel, past))
    }

    @Test fun replayNextHandlesMidnightAndRepeatedTitles() {
        val channel = Channel(name = "Channel")
        val midnight = 86_400_000L
        val past = EpgProgramme(midnight - 1_800_000, midnight, "News")
        val following = EpgProgramme(midnight, midnight + 1_800_000, "News")
        val list = EpgList(listOf(Epg(channelList = listOf(channel.name),
            programmeList = EpgProgrammeList(listOf(past, following)))))
        assertEquals(following, list.recentProgramme(channel, past)?.next)
    }

    @Test fun replayNextSelectsEarliestValidBroadcastAcrossGapsAndUnsortedInput() {
        val channel = Channel(name = "Channel")
        val past = EpgProgramme(10, 20, "Replay")
        val following = EpgProgramme(25, 30, "Following")
        val list = EpgList(listOf(Epg(channelList = listOf(channel.name), programmeList = EpgProgrammeList(listOf(
            EpgProgramme(40, 50, "Later"), EpgProgramme(15, 25, "Overlap"),
            EpgProgramme(20, 20, "Invalid"), following,
        )))))
        assertEquals(following, list.recentProgramme(channel, past)?.next)
    }

    @Test fun missingGuidePreservesReplayAndUsesHourlyUnknownNext() {
        val past = EpgProgramme(10, 20, "Replay")
        val channel = Channel(name = "Missing")
        val recent = EpgList().recentProgramme(channel, past)
        assertEquals(past, recent?.now)
        assertEquals("无信息", recent?.next?.title)
        assertTrue(recent!!.next!!.startAt >= past.endAt)
        assertTrue(EpgList().displayGuide(channel).programmeList.all { it.title == "无信息" })
    }

    @Test fun lastBroadcastIsFollowedByUnknownInformation() {
        val channel = Channel(name = "Channel")
        val past = EpgProgramme(10, 20, "Replay")
        val list = EpgList(listOf(Epg(channelList = listOf(channel.name), programmeList = EpgProgrammeList(listOf(past)))))
        val recent = list.recentProgramme(channel, past)!!
        assertEquals(past, recent.now)
        assertEquals("无信息", recent.next!!.title)
        assertEquals(past.endAt, recent.next!!.startAt)
    }

    @Test
    fun tvgIdTakesPriorityOverConflictingDisplayNames() {
        val wrong = guide("one", "Same name")
        val expected = guide("two", "Different name")
        assertSame(expected, EpgList(listOf(wrong, expected)).match(Channel(name = "Same name", epgName = "Same name", epgId = "two")))
    }

    @Test
    fun supportsLegacyGuideDataAndFallsBackWhenAnIdIsUnknown() {
        val expected = Epg(channelList = listOf("opaque.id", "CCTV1"))
        val list = EpgList(listOf(expected))
        assertSame(expected, list.match(Channel(name = "Other", epgId = "opaque.id")))
        assertSame(expected, list.match(Channel(name = "Other", epgName = "cctv1", epgId = "unknown")))
    }

    @Test
    fun namesIgnoreCaseAndWhitespaceAndFallBackToStandardOrVisibleName() {
        val expected = guide("one", " CCTV1 ")
        val list = EpgList(listOf(expected))
        assertSame(expected, list.match(Channel(name = "Other", epgName = " cctv1 ")))
        assertSame(expected, list.match(Channel(name = "Other", standardName = "CCTV1")))
        assertSame(expected, list.match(Channel(name = "cctv1", epgName = "Missing", standardName = "Missing")))
    }

    @Test
    fun sourceSwitchAndRefreshNeverReuseAnOldMatch() {
        val channel = Channel(name = "CCTV1", epgName = "CCTV1")
        val old = guide("old-id", "CCTV1")
        val fresh = guide("fresh-id", "CCTV1")
        assertSame(old, EpgList(listOf(old)).match(channel))
        assertSame(fresh, EpgList(listOf(fresh)).match(channel))
        assertNull(EpgList().match(channel))
        assertSame(fresh, EpgList(listOf(fresh)).match(channel))
    }

    @Test
    fun sameNameWithDifferentIdsMatchesIndependently() {
        val first = guide("one", "Shared")
        val second = guide("two", "Shared")
        val list = EpgList(listOf(first, second))
        assertSame(first, list.match(Channel(name = "Shared", epgId = "one")))
        assertSame(second, list.match(Channel(name = "Shared", epgId = "two")))
    }

    @Test
    fun doesNotUseSubstringMatchesOrMatchEmptyNames() {
        val list = EpgList(listOf(guide("ten", "CCTV10"), Epg(channelList = listOf(""))))
        assertNull(list.match(Channel(name = "CCTV1")))
        assertNull(list.match(Channel()))
    }

    @Test
    fun guideIndexesAreNotSerializedAndOldConfigurationRemainsReadable() {
        val original = EpgList(listOf(guide("id", "Name")))
        original.match(Channel(name = "Name", epgId = "id"))
        val json = Json.encodeToString(original)
        assertFalse(json.contains("byId"))
        assertFalse(json.contains("byName"))
        assertEquals(original, Json.decodeFromString<EpgList>(json))
        assertEquals("", Json.decodeFromString<Channel>("""{"name":"Old channel"}""").epgId)
        assertNull(Json.decodeFromString<Epg>("""{"channelList":["Old channel"]}""").channelId)
    }

    @Test
    fun currentProgrammeResolvesActiveBroadcastAndReturnsNullForGapsOrMissingGuides() {
        val cctv1 = Channel(name = "CCTV-1 综合", epgName = "CCTV1")
        val p1 = EpgProgramme(1_000L, 2_000L, "早间新闻")
        val p2 = EpgProgramme(3_000L, 4_000L, "午间新闻")
        val guide = EpgList(
            listOf(
                Epg(
                    channelList = listOf("CCTV1"),
                    programmeList = EpgProgrammeList(listOf(p1, p2)),
                )
            )
        )

        assertEquals(p1, guide.currentProgramme(cctv1, 1_500L))
        assertNull("Gap between programmes should return null without building hourly schedule", guide.currentProgramme(cctv1, 2_500L))
        assertEquals(p2, guide.currentProgramme(cctv1, 3_000L))
        assertNull("Missing channel should return null immediately", guide.currentProgramme(Channel(name = "未知台"), 1_500L))
        assertNull("Empty EpgList should return null immediately", EpgList().currentProgramme(cctv1, 1_500L))
    }

    @Test
    fun currentProgrammeHandlesUnsortedOrOverlappingProgrammesConsistentlyWithFillGaps() {
        val ch = Channel(name = "体育台")
        val longer = EpgProgramme(1_000L, 4_000L, "赛事直播")
        val overlap = EpgProgramme(1_500L, 2_000L, "插播短讯")
        val later = EpgProgramme(4_000L, 5_000L, "赛后集锦")
        val guide = EpgList(
            listOf(
                Epg(
                    channelList = listOf("体育台"),
                    programmeList = EpgProgrammeList(listOf(later, overlap, longer)),
                )
            )
        )

        assertEquals(longer, guide.currentProgramme(ch, 1_200L))
        assertEquals(later, guide.currentProgramme(ch, 4_100L))
    }
}
