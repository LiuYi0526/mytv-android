package top.yogiczy.mytv.tv.ui

import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.tv.link.forReplay
import top.yogiczy.mytv.tv.link.replayRequest
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.tv.link.Target
import top.yogiczy.mytv.tv.link.match
import top.yogiczy.mytv.tv.link.request
import top.yogiczy.mytv.tv.link.temporaryRequest
import top.yogiczy.mytv.tv.link.temporaryTune

class LinkChannelTest {
    private val line = ChannelLine("https://example.org/live.m3u8?session=example", httpUserAgent = "sample")
    private val channel = Channel(name = "新闻", groupName = "地方", lineList = ChannelLineList(listOf(line)))

    @Test fun replayChoosesAvailableLineAndRejectsExpiredOrFutureProgramme() {
        val replay = line.copy(url = "https://example.org/tvod/news", catchupWindowSeconds = 3600L)
        val station = channel.copy(lineList = ChannelLineList(listOf(line, replay)))
        val now = 1_800_000_000_000L
        val programme = EpgProgramme(now - 4200000L, now - 1800000L, "部分回看")
        val request = station.replayRequest(0, programme)
        assertFalse(request.toString().contains("https:"))
        val tune = request.match(listOf(station))!!
        assertEquals(1, tune.forReplay(request, now) { it }?.line)
        assertNull(tune.forReplay(request, now + 7200000L) { it })
        assertNull(tune.forReplay(request, now - 7200000L) { it })
    }

    @Test fun localMatchDoesNotSendAddressAndFindsReorderedLine() {
        val message = channel.request(null)
        assertFalse(message.toString().contains("session"))
        val local = channel.copy(lineList = ChannelLineList(listOf(ChannelLine("https://example.net/live"), line)))
        val result = requireNotNull(message.match(listOf(local)))
        assertSame(local, result.channel)
        assertEquals(1, result.line)
        assertFalse(result.temporary)
    }

    @Test fun ambiguousNameDoesNotTuneWrongChannel() {
        val local = channel.copy(lineList = ChannelLineList(listOf(ChannelLine("https://example.com/live"))))
        assertNull(channel.request(null).match(listOf(local, local.copy(index = 4))))
        assertNull(channel.request(null).match(listOf(local.copy(groupName = "其他"))))
    }

    @Test fun temporaryPlaybackCarriesOnlySelectedLineAndAllowedHeaders() {
        val source = channel.copy(lineList = ChannelLineList(listOf(ChannelLine("file:///test"),
            line.copy(httpHeaders = mapOf("Cookie" to "private")))))
        val request = requireNotNull(source.temporaryRequest(1))
        assertFalse(request.toString().contains("private"))
        val tune = requireNotNull(request.temporaryTune())
        assertTrue(tune.temporary)
        assertEquals(line.url, tune.channel.lineList.single().url)
        assertEquals("sample", tune.channel.lineList.single().httpUserAgent)
        assertNull(source.temporaryRequest(0))
    }

    @Test fun scanOnlyAcceptsLocalTvAddresses() {
        val target = Target("192.168.1.8", 4321, "TV", "a".repeat(64))
        assertEquals(target, Target.parse(target.qr, "TV"))
        for (bad in listOf("127.0.0.1:80", "8.8.8.8:443", "192.168.1.8:65536", "liuguang://tv/192.168.1.8:1/short")) {
            assertTrue(runCatching { Target.parse(bad) }.isFailure)
        }
    }
}
