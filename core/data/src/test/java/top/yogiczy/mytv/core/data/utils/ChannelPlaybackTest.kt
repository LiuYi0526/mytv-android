package top.yogiczy.mytv.core.data.utils

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.NativeDvrWindow
import java.util.TimeZone
import top.yogiczy.mytv.core.data.media.PlaybackRange

class ChannelPlaybackTest {
    private val start = 1767225600000L // 2026-01-01T00:00:00Z
    private val end = start + 1800000L
    private val zone = TimeZone.getTimeZone("Asia/Shanghai")

    @Test fun dvrDiscoveryRequiresFiveMinutesAndHonoursManualRules() {
        val live = ChannelLine("https://example.test/live")
        val window = NativeDvrWindow(start, end)
        fun auto(line: ChannelLine) = ChannelPlayback.withDvr(line, true, window)
        assertTrue(ChannelPlayback.isNative(auto(live)))
        assertEquals(live, ChannelPlayback.withDvr(live, false, window))
        assertEquals(live, ChannelPlayback.withDvr(live, true, cachedSeconds = 299))
        assertTrue(ChannelPlayback.isNative(ChannelPlayback.withDvr(live, true, cachedSeconds = 300)))
        assertEquals(live, ChannelPlayback.withDvr(live, true, cachedSeconds = 301, inspected = true))
        for (line in listOf(live.copy(catchup = "none"), live.copy(catchupWindowSeconds = 0),
            live.copy(catchup = "append", catchupSource = "?start={b:10}"),
            live.copy(timeshiftSource = "?from={b:10}"), live.copy(url = "https://example.test/PLTV/a"))) {
            assertEquals(line, auto(line))
        }
    }

    @Test fun nativeUsesOriginalUrlAndBoundsBothReplayAndTimeshift() {
        val live = ChannelLine("https://example.test/PLTV/1?x=2", catchup = "native",
            catchupWindowSeconds = 600, catchupSource = "?playseek={b:10}", timeshiftSource = "?t={b:10}")
        val line = ChannelPlayback.withDvr(live, false, NativeDvrWindow(start, end))
        assertEquals(600L, line.catchupWindowSeconds)
        assertEquals(end - 595_000, ChannelPlayback.earliestSeek(line, end))
        assertEquals(ChannelPlayback.Availability.PARTIAL, ChannelPlayback.availability(line, start, end, end))
        assertEquals(live.url, ChannelPlayback.playbackUrl(line, start, end))
        assertEquals(live.url, ChannelPlayback.playbackUrl(line, start, end, timeshift = true))
        assertEquals(1800L, ChannelPlayback.withDvr(live.copy(catchupWindowSeconds = 3600), false,
            NativeDvrWindow(start, end)).catchupWindowSeconds)
        assertFalse(ChannelPlayback.isSupported(ChannelPlayback.withDvr(live, true, inspected = true)))
    }

    private fun url(line: ChannelLine) = ChannelPlayback.playbackUrl(line, start, end, end + 1000, zone)

    @Test fun reloadRegeneratesPlayseekFromLiveLineWithoutLosingMetadataOrProgrammeRange() {
        val line = ChannelLine("http://example.test/PLTV/1.m3u8?token=a%2Bb==\$备用",
            httpUserAgent = "custom-UA", manifestType = "hls", licenseType = "clearkey", licenseKey = "key")
        val now = end + 600_000
        val request = requireNotNull(ChannelPlayback.reloadRequest(line, PlaybackRange(start, end), start + 600_000, now, zone))
        assertEquals("http://example.test/TVOD/1.m3u8?token=a%2Bb==&playseek=20260101081000-20260101083000", request.line.url)
        assertEquals(line.copy(url = request.line.url), request.line)
        assertEquals(start, request.range.startAt)
        assertEquals(start + 600_000, request.range.sourceStartAt)
        assertEquals(end, request.range.endAt)
        assertEquals(end - start, request.range.durationMs)
        val again = requireNotNull(ChannelPlayback.reloadRequest(line, request.range, start + 300_000, now + 60_000, zone))
        assertEquals(1, Regex("playseek=").findAll(again.line.url).count())
        assertTrue(again.line.url.contains("playseek=20260101080500-20260101083000"))
    }

    @Test fun reloadUsesExplicitTemplateAndRejectsUnavailableHistory() {
        val line = ChannelLine("https://example.test/live", catchup = "append", catchupSource = "?b={b:10}&e={e:10}", pltv2tvod = false)
        val range = PlaybackRange(start, end)
        assertTrue(ChannelPlayback.reloadRequest(line, range, start + 60_000, end, zone)!!.line.url.contains("b=1767225660"))
        assertNull(ChannelPlayback.reloadRequest(line.copy(catchup = "none"), range, start + 60_000, end, zone))
        assertNull(ChannelPlayback.reloadRequest(line, range, end, end, zone))
        assertNull(ChannelPlayback.reloadRequest(line, range, start, start - 1, zone))
        assertNull(ChannelPlayback.reloadRequest(line, range, start + 120_000, start + 60_000, zone))
    }

    @Test fun reloadHonoursProgrammeEndAndKeepsWallClockSeparate() {
        val now = end + 600_000
        val range = PlaybackRange(start, end)
        val target = start + 600_000
        val full = ChannelLine("http://example.test/PLTV/live", catchup = "default", pltv2tvod = false,
            catchupSource = "https://archive.test/{b:10}/{e:10}?duration={duration}&now={now:10}")
        val request = requireNotNull(ChannelPlayback.reloadRequest(full, range, target, now, zone))
        assertEquals("https://archive.test/1767226200/1767227400?duration=1200&now=1767228000", request.line.url)
        assertEquals(end, request.range.endAt)
        val append = full.copy(catchup = "append", catchupSource = "?startTime={b:10}&stopTime={e:10}&fixed=keep")
        assertEquals("http://example.test/PLTV/live?startTime=1767226200&stopTime=1767227400&fixed=keep",
            ChannelPlayback.reloadRequest(append, range, target, now, zone)!!.line.url)
        assertFalse(request.line.url.contains("playseek"))
    }

    @Test fun continuousRequestsBoundFinishedProgrammesButNeverRequestFutureVideo() {
        val line = ChannelLine("https://example.test/PLTV/1.m3u8")
        fun request(now: Long) = requireNotNull(ChannelPlayback.reloadRequest(
            line, PlaybackRange(start, end), start, now, zone, continuous = true))
        assertTrue(request(end + 600_000).line.url.endsWith("20260101080000-20260101083000"))
        assertTrue(request(end - 600_000).line.url.endsWith("20260101080000-20260101082000"))
        assertTrue(request(end).range.continuous)
        val withoutGuide = requireNotNull(ChannelPlayback.reloadRequest(line, PlaybackRange(start, end),
            start, end + 600_000, zone, continuous = true, hasProgrammeEnd = false))
        assertTrue(withoutGuide.line.url.endsWith("20260101080000-20260101084000"))
    }

    @Test fun continuousRequestsCanStartAfterTheOriginalProgrammeAndUseTheSameM3uTemplate() {
        val line = ChannelLine("https://example.test/live", catchup = "append", catchupSource = "?start={b:10}&end={e:10}")
        val now = end + 600_000
        val request = requireNotNull(ChannelPlayback.reloadRequest(line, PlaybackRange(start, end), end + 60_000, now, zone, continuous = true))
        assertTrue(request.range.continuous)
        assertEquals(end + 60_000, request.range.sourceStartAt)
        assertEquals("https://example.test/live?start=1767227460&end=1767228000", request.line.url)
    }

    @Test fun explicitRulesSupportOrdinaryLiveUrls() {
        val line = ChannelLine("https://example.test/live.mpd", catchup = "default",
            catchupSource = "https://example.test/archive?b=\${(b)10}&e={e:timestampseconds}&d={duration}")
        assertTrue(ChannelPlayback.isSupported(line))
        assertEquals("https://example.test/archive?b=1767225600&e=1767227400&d=1800", url(line))
        assertFalse(ChannelPlayback.isSupported(ChannelLine(line.url)))
        assertNull(url(ChannelLine(line.url)))
    }

    @Test fun appendKeepsSignedParametersAndFragmentAndEncodesOnce() {
        val line = ChannelLine("https://example.test/live?token=a%2Bb==#keep", catchup = "append",
            catchupSource = "?seek=\${(b)yyyyMMddHHmmss}-\${(e)yyyyMMddHHmmss}&name=A%20B&eq=a=b==")
        assertEquals("https://example.test/live?token=a%2Bb==&seek=20260101080000-20260101083000&name=A%20B&eq=a%3Db%3D%3D#keep", url(line))
        assertEquals("https://example.test/live?seek=1767225600000",
            url(line.copy(url = "https://example.test/live", catchupSource = "seek={b}")))
    }

    @Test fun automaticPltvReplayKeepsLineNameOutOfUrl() {
        val line = ChannelLine("http://example.test/PLTV/1.m3u8?token=one\$线路1")
        assertTrue(ChannelPlayback.isSupported(line))
        assertEquals("http://example.test/TVOD/1.m3u8?token=one&playseek=20260101080000-20260101083000", url(line))
        assertTrue(ChannelPlayback.isSupported(line.copy(url = "http://example.test/TVOD/1")))
        assertTrue(url(line.copy(pltv2tvod = false))!!.contains("/PLTV/"))
    }

    @Test fun pltvReplacementUsesUppercaseAndKeepsExistingTvodSpelling() {
        for (path in listOf("PLTV", "pltv", "PlTv")) {
            val line = ChannelLine("http://example.test/$path/1")
            assertTrue(url(line)!!.startsWith("http://example.test/TVOD/1?"))
            assertTrue(url(line.copy(pltv2tvod = false))!!.startsWith("http://example.test/$path/1?"))
        }
        for (path in listOf("TVOD", "tvod")) {
            assertTrue(url(ChannelLine("http://example.test/$path/1"))!!
                .startsWith("http://example.test/$path/1?"))
        }
    }

    @Test fun explicitRuleTakesPriorityOverPltvFallback() {
        val line = ChannelLine("https://example.test/PLTV/1", catchup = "default",
            catchupSource = "https://archive.test/PLTV/1/{b:10}")
        assertEquals("https://archive.test/TVOD/1/1767225600", url(line))
        assertEquals("https://archive.test/PLTV/1/1767225600", url(line.copy(pltv2tvod = false)))
        assertFalse(ChannelPlayback.isSupported(line.copy(catchup = "none")))
        assertFalse(ChannelPlayback.isSupported(line.copy(catchup = "shift")))
        assertFalse(ChannelPlayback.isSupported(line.copy(url = "https://example.test/live", catchupSource = "")))
    }

    @Test fun yykmTimeAliasesFormatsAndZones() {
        val line = ChannelLine("http://example.test/live", catchup = "default", catchupSource =
            "http://example.test/{b}/{e}/{start:YmdHMS|UTC}/{end:yyyyMMddHHmmss|Asia/Shanghai}/{now:13}/{lutc:10}")
        assertEquals("http://example.test/1767225600000/1767227400000/20260101000000/20260101083000/1767227401000/1767227401", url(line))
        assertEquals("http://example.test/2026-01-01T00:00:00.000Z/2026-01-01T00:30:00.000Z",
            url(line.copy(catchupSource = "http://example.test/{utc}/{utcend}")))
    }

    @Test fun invalidTemplateFailsWithoutChangingLiveLine() {
        val line = ChannelLine("http://example.test/live", catchup = "append", catchupSource = "?start={unknown}")
        assertNull(url(line))
        assertNull(url(line.copy(catchupSource = "?start={b:yyyyMMdd|Invalid/Zone}")))
        assertNull(url(line.copy(catchup = "default", catchupSource = "not an absolute URL")))
        assertNull(ChannelPlayback.playbackUrl(line, end, start))
        assertEquals("http://example.test/live", line.playableUrl)
    }

    @Test fun partialWindowKeepsEpgTimesButRequestsOnlyAvailablePart() {
        val line = ChannelLine("https://example.test/live", catchup = "append",
            catchupSource = "?start={b:10}&end={e:10}", catchupWindowSeconds = 10800)
        val now = start + 190 * 60_000L // 07:30–08:00, now 10:40
        val range = PlaybackRange(start, end)
        assertEquals(ChannelPlayback.Availability.PARTIAL, ChannelPlayback.availability(line, start, end, now))
        val request = requireNotNull(ChannelPlayback.reloadRequest(line, range, start, now, continuous = true))
        assertEquals(start, request.range.startAt)
        assertEquals(end, request.range.endAt)
        assertEquals(start + 605_000, request.range.sourceStartAt)
        assertEquals("https://example.test/live?start=1767226205&end=1767227400", request.line.url)
        assertNull(ChannelPlayback.reloadRequest(line, range, start, end + 10_800_000, continuous = true))
        assertEquals(ChannelPlayback.Availability.NONE, ChannelPlayback.availability(line, start, end, end + 10_800_000))
        assertEquals(ChannelPlayback.Availability.FULL, ChannelPlayback.availability(line, start, end, now - 660_000))
        assertFalse(ChannelPlayback.isSupported(line.copy(catchupWindowSeconds = 0L)))
    }

    @Test fun timeshiftTemplateIsIndependentAndFallsBackWhenMissing() {
        val line = ChannelLine("https://example.test/live?q=1", catchup = "append",
            catchupSource = "?b={b:10}&e={e:10}", timeshiftSource = "?start={b:10}", httpUserAgent = "test")
        val range = PlaybackRange(start, end)
        fun request(source: ChannelLine, at: Long, fromLive: Boolean = false) =
            requireNotNull(ChannelPlayback.reloadRequest(source, range, start, at, fromLive = fromLive)).line
        assertEquals("https://example.test/live?q=1&b=1767225600&e=1767227400", request(line, end).url)
        val shifted = request(line, start + 30_000)
        assertEquals("https://example.test/live?q=1&start=1767225600", shifted.url)
        assertEquals("test", shifted.httpUserAgent)
        assertEquals(shifted.url, request(line, end + 60_000, true).url)
        assertEquals("https://alt.test/1767225600", request(line.copy(timeshiftSource = "https://alt.test/{b:10}"), end - 1).url)
        assertTrue(request(line.copy(timeshiftSource = null), start + 30_000).url.endsWith("&e=1767225630"))
        assertFalse(ChannelPlayback.supportsTimeshift(line.copy(catchup = "none")))
    }

    @Test fun metadataSurvivesSerializationAndPlaybackCopy() {
        val old = Json.decodeFromString<ChannelLine>("""{"url":"http://example.test/PLTV/1"}""")
        assertTrue(ChannelPlayback.isSupported(old))
        val line = old.copy(httpUserAgent = "player", manifestType = "mpd", licenseType = "com.widevine.alpha",
            licenseKey = "https://license.test", catchup = "append", catchupSource = "?b={b}", pltv2tvod = false,
            catchupWindowSeconds = 10800L, timeshiftSource = "?start={b:10}")
        val restored = Json.decodeFromString<ChannelLine>(Json.encodeToString(line))
        assertEquals(line, restored)
        val playback = restored.copy(url = url(restored)!!)
        assertEquals(line.httpUserAgent, playback.httpUserAgent)
        assertEquals(line.manifestType, playback.manifestType)
        assertEquals(line.licenseType, playback.licenseType)
        assertEquals(line.licenseKey, playback.licenseKey)
    }
}
