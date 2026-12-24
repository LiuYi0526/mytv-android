package top.yogiczy.mytv.core.data.entities.epg

import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.selectChannels
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource

class EpgMatchDetailsTest {
    private val station = Channel(name = "Station", epgName = "News")
    private fun guide(id: String, at: Long, title: String = "Live") = Epg(
        channelId = id, channelList = listOf(id, "News"),
        programmeList = EpgProgrammeList(listOf(EpgProgramme(at, at + 100, title))),
    )
    private fun EpgList.report(channel: Channel = station) = matchDetails(channel, true, 150, ZoneOffset.UTC)
    private fun EpgMatchDetails.fields() = rows.associate { it.label to it.value }
    private fun EpgMatchDetails.missed() = rows.filter { it.missed }.map { it.value }

    @Test fun sourceFollowsTheLiveCandidateThroughFiltering() {
        val source = EpgSource(name = "Second", url = "https://user:private@test.invalid/secret?token=private")
        val list = EpgList(listOf(Epg(channelList = listOf("Other")), guide("early", 0), guide("now", 100)),
            sources = listOf(GuideSource("First", 2, GuideStatus.CACHE), GuideSource.from(source, 1, GuideStatus.READY)))
        val report = list.selectChannels(listOf(station)).report(station.copy(epgId = "wrong"))
        assertEquals("已通过 tvg-name 匹配", report.summary)
        assertEquals(listOf("wrong"), report.missed())
        assertEquals(mapOf("未命中 ID" to "wrong", "匹配 ID" to "now", "匹配名称" to "News",
            "节目单来源" to "Second", "节目数量" to "今日 1 个，共 1 个"), report.fields())
        val exact = list.report(station.copy(epgId = "early", epgName = "unused"))
        assertEquals("已通过 tvg-id 匹配", exact.summary)
        assertTrue(exact.missed().isEmpty())
        assertEquals("First", exact.fields()["节目单来源"])
        assertEquals(4, exact.rows.size)
    }

    @Test fun reportsOnlyFieldsThatWereTriedAndMissed() {
        val list = EpgList(listOf(guide("xml", 100)))
        val alias = list.report(station.copy(epgId = "news", epgName = "unused"))
        assertEquals("已通过 tvg-id 别名匹配", alias.summary)
        assertTrue(alias.missed().isEmpty())
        assertEquals("xml", alias.fields()["匹配 ID"])
        val standard = list.report(station.copy(epgId = "old", epgName = "bad", standardName = "News"))
        assertEquals("已通过标准频道名匹配", standard.summary)
        assertEquals(listOf("old", "bad"), standard.missed())
        val raw = list.report(Channel(name = "News", epgId = " ", epgName = "bad"))
        assertEquals("已通过频道名匹配", raw.summary)
        assertEquals(listOf("bad"), raw.missed())
        assertTrue(list.report(Channel(name = "News")).missed().isEmpty())
    }

    @Test fun unmatchedShowsOnlyOriginalFieldsAndSources() {
        val list = EpgList(listOf(guide("xml", 100)), sources = listOf(GuideSource("Guide", 1, GuideStatus.READY)))
        val report = list.report(Channel(name = "Station", epgId = "wrong"))
        assertEquals("未匹配", report.summary)
        assertEquals(mapOf("tvg-id" to "wrong", "tvg-name" to "未设置", "节目单来源" to "Guide"), report.fields())
        assertTrue(report.missed().isEmpty())
    }

    @Test fun distinguishesDisabledMissingAndFailed() {
        assertEquals("节目单已关闭", EpgList().matchDetails(station, false).summary)
        assertEquals("节目单加载中", EpgList(isInitializing = true).report().summary)
        val failed = EpgList(sources = listOf(GuideSource("First", 0, GuideStatus.FAILED)))
        assertEquals("节目单更新失败", failed.report().summary)
    }

    @Test fun placeholdersDoNotCountAndOvernightProgrammesBelongToTheStartDate() {
        val empty = EpgList(listOf(guide("a", 100, "无信息"))).report()
        assertEquals("今日 0 个，共 0 个", empty.fields()["节目数量"])
        val overnight = EpgList(listOf(guide("b", -50))).report()
        assertEquals("今日 0 个，共 1 个", overnight.fields()["节目数量"])
    }
}
