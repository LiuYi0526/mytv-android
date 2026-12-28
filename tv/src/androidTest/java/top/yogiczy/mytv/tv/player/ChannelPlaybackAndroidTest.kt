package top.yogiczy.mytv.tv.player

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.repositories.iptv.parser.IptvParser.ChannelItem.Companion.toChannelGroupList
import top.yogiczy.mytv.core.data.repositories.iptv.parser.M3uIptvParser
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import java.util.TimeZone

/** Exercise Android's ICU regex engine, which is stricter than the desktop JDK. */
@RunWith(AndroidJUnit4::class)
class ChannelPlaybackAndroidTest {
    private val start = 1767225600000L
    private val end = start + 1800000L

    @Test fun groupedLinesRetainSeparateWindowsAndTemplates() = kotlinx.coroutines.runBlocking {
        val items = M3uIptvParser().parse("""
            #EXTM3U catchup="append" catchup-source="?s={b:10}&e={e:10}" catchup-days="7" timeshift-source="?s={b:10}"
            #EXTINF:-1 catchup-time="10800",Sports
            https://example.test/a
            #EXTINF:-1 timeshift-source="?from={b:10}",Sports
            https://example.test/b
        """.trimIndent())
        val lines = items.toChannelGroupList().first().channelList.first().lineList
        assertEquals(listOf(10800L, 604800L), lines.map { it.catchupWindowSeconds })
        assertEquals(listOf("?s={b:10}", "?from={b:10}"), lines.map { it.timeshiftSource })
    }

    @Test fun checkingReplayAvailabilityDoesNotCrashOnAndroid() {
        assertFalse(ChannelPlayback.isSupported(ChannelLine("https://example.test/live")))
        assertTrue(ChannelPlayback.isSupported(ChannelLine("https://example.test/PLTV/1")))
    }

    @Test fun defaultAndAppendTemplatesExpandOnAndroid() {
        val line = ChannelLine("https://example.test/PLTV/1?token=a%2Bb==", catchup = "default",
            catchupSource = "https://archive.test/{b:10}?end=\${(e)10}")
        assertEquals("https://archive.test/1767225600?end=1767227400",
            ChannelPlayback.playbackUrl(line, start, end))
        assertEquals("https://example.test/TVOD/1?token=a%2Bb==&playseek=20260101080000-20260101083000",
            ChannelPlayback.playbackUrl(line.copy(catchup = null, catchupSource = null), start, end,
                timeZone = TimeZone.getTimeZone("Asia/Shanghai")))
        assertEquals("https://example.test/TVOD/1?token=a%2Bb==&b=1767225600&e=1767227400",
            ChannelPlayback.playbackUrl(line.copy(catchup = "append", catchupSource = "?b={b:10}&e=\${(e)10}"), start, end))
    }
}
