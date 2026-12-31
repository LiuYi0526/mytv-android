package top.yogiczy.mytv.tv.link

import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline

class RemoteTimelineTest {
    private val now = 1_800_000_000_000L
    private val live = PlaybackControllerTimeline(now, (now - 60000) to (now + 60000), true, earliestSeek = now - 10000)

    @Test fun clampsToMovingDvrWindowAndNeverSeeksPastLive() {
        assertEquals(now - 10000, live.remoteSeek(now - 45000, now))
        assertEquals(now, live.remoteSeek(now + 45000, now))
        assertEquals(now - 1000, live.remoteSeek(now - 1000, now))
    }

    @Test fun phoneChoosesTvArchiveAcrossReorderedLines() {
        val unsupported = ChannelLine("https://example.org/live", catchup = "none")
        val first = ChannelLine("https://example.org/tvod/first", name = "一")
        val second = first.copy(name = "二", url = "https://example.org/tvod/second")
        val channel = Channel(lineList = ChannelLineList(listOf(unsupported, first, second)))
        val programme = EpgProgramme(now - 3600000, now - 600000)
        assertEquals(2, channel.remoteArchive(programme, now, "二", 0)?.index)
        assertEquals(1, channel.remoteArchive(programme, now, null, 0)?.index)
        assertNull(channel.remoteArchive(programme.copy(endAt = now + 60000), now, "一"))
    }

    @Test fun fullArchivePrecedesPartialAndExpiredIsSkipped() {
        val line = ChannelLine("https://example.org/tvod/test", name = "短", catchupWindowSeconds = 1800)
        val channel = Channel(lineList = ChannelLineList(listOf(line, line.copy(name = "长", catchupWindowSeconds = 7200))))
        val programme = EpgProgramme(now - 3600000, now - 600000)
        assertEquals(1, channel.remoteArchive(programme, now, "短")?.index)
        assertNull(channel.remoteArchive(programme, now + 8000000, "短"))
    }

    @Test fun rejectsStaleOrUnavailableSeeks() {
        assertNull(live.remoteSeek(0, now))
        assertNull(live.copy(seekEnabled = false).remoteSeek(now, now))
        assertNull(live.copy(earliestSeek = now).remoteSeek(now, now))
    }

    @Test fun shortLiveWindowUsesEpgForTemplateTimeshiftOnly() {
        val relative = PlaybackControllerTimeline(5000, 0L to 20000L, false)
        val current = EpgProgramme(now - 900000L, now + 900000L, "新闻")
        val line = ChannelLine("https://example.org/tvod/channel")
        val resolved = relative.forRemoteLive(current, line, now)
        assertTrue(resolved.absolute)
        assertEquals(now, resolved.position)
        assertEquals(now - 300000L, resolved.remoteSeek(now - 300000L, now))
        assertSame(relative, relative.forRemoteLive(current, line.copy(catchup = "none"), now))
        assertSame(relative, relative.forRemoteLive(null, line, now))
        assertSame(live, live.forRemoteLive(current, line, now))
    }

    @Test fun relativeSeekKeepsMediaClock() {
        val file = PlaybackControllerTimeline(1000L, 0L to 180000L, false)
        assertEquals(5000L, file.remoteSeek(5000L, now))
        assertNull(file.remoteSeek(now, now))
    }

    @Test fun fallbackToPartialReplayAndRejectExpiredProgramme() {
        val lines = ChannelLineList(listOf(ChannelLine("https://example.org/live"),
            ChannelLine("https://example.org/tvod/news", catchupWindowSeconds = 3600L)))
        val tune = Tune(Channel(name = "新闻", lineList = lines), 0, false)
        fun match(start: Long, end: Long) = tune.resolveReplay(start, end, "栏目", now) { it }
        assertEquals(1, match(now - 4200000, now - 1800000)?.line)
        assertNull(match(now - 7200000, now - 4200000))
        assertNull(match(now + 1000, now + 2000))
        assertNull(match(now - 3000, now - 4000))
    }

    @Test fun explicitLineWinsAndTemporaryCannotReplay() {
        val line = ChannelLine("https://example.org/tvod/news")
        val station = Channel(name = "新闻", lineList = ChannelLineList(listOf(line, line)))
        fun tune(temp: Boolean) = Tune(station, 1, temp).resolveReplay(now - 40000, now + 5000, "新闻", now) { it }
        assertEquals(1, tune(false)?.line)
        assertNull(tune(true))
    }
}
