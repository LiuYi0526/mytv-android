package top.yogiczy.mytv.core.data.entities.channel

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource

class ChannelSubtitleSelectionTest {
    private val source = IptvSource(name = "News", url = "https://example.test/news.m3u")
    private val channel = Channel(name = "BBC World News", groupName = "Global", lineList = ChannelLineList(listOf(
        ChannelLine("https://example.test/live-a"), ChannelLine("https://example.test/live-b"),
    )))

    @Test
    fun storesTrackAndOffSeparatelyFromAutomaticAcrossRestart() {
        val available = ChannelList(listOf(channel))
        val track = ChannelSubtitleSelection(SubtitleTrackKey(language = "und", mimeType = "application/cea-608", service = 1))
        val json = Json
        val selected = ChannelSubtitleSelectionList().remember(source, channel, available, track)
        val restored = json.decodeFromString<ChannelSubtitleSelectionList>(
            json.encodeToString(ChannelSubtitleSelectionList.serializer(), selected),
        )
        assertEquals(track, restored.selection(source, channel, available))

        val off = ChannelSubtitleSelection()
        val closed = restored.remember(source, channel, available, off)
        val reopened = json.decodeFromString<ChannelSubtitleSelectionList>(
            json.encodeToString(ChannelSubtitleSelectionList.serializer(), closed),
        )
        assertEquals(off, reopened.selection(source, channel, available))
        assertNull(reopened.remember(source, channel, available, null).selection(source, channel, available))
    }

    @Test
    fun scopesMemoryToTheSubscriptionAndGroupAndSurvivesLineChanges() {
        val track = ChannelSubtitleSelection(SubtitleTrackKey(language = "en"))
        val saved = ChannelSubtitleSelectionList().remember(source, channel, ChannelList(listOf(channel)), track)
        val newLine = channel.copy(lineList = ChannelLineList(listOf(ChannelLine("https://example.test/updated"))))
        val duplicate = newLine.copy(lineList = ChannelLineList(listOf(ChannelLine("https://example.test/duplicate"))))
        val differentGroup = newLine.copy(groupName = "UK")
        val renamed = source.copy(name = "World News")
        assertEquals(track, saved.selection(source, newLine, ChannelList(listOf(newLine))))
        assertNull(saved.selection(source, newLine, ChannelList(listOf(newLine, duplicate))))
        assertNull(saved.selection(source, differentGroup, ChannelList(listOf(differentGroup))))
        assertNull(saved.selection(source.copy(url = "https://example.test/other.m3u"), channel, ChannelList(listOf(channel))))
        assertEquals(track, saved.updateSource(source, renamed).selection(renamed, channel, ChannelList(listOf(channel))))
    }

    @Test
    fun recoversAReorderedTrackAndDoesNotAssumeIdsAreSharedAcrossLines() {
        val saved = SubtitleTrackKey(id = "one", language = "en", label = "English CC", mimeType = "text/vtt")
        val tracks = listOf(
            saved.copy(language = "fr", label = "French"),
            saved.copy(id = "two", language = "eng", mimeType = "application/ttml+xml"),
        )
        assertEquals(1, saved.findIn(tracks, sameLine = false))
        assertNull(saved.findIn(listOf(saved.copy(id = "two", label = "English commentary")), sameLine = false))
        assertNull(saved.findIn(listOf(saved.copy(id = "two"), saved.copy(id = "three")), sameLine = false))
        assertEquals(1, saved.findIn(listOf(saved.copy(id = "two"), saved), sameLine = true))
    }

    @Test
    fun matchesAnUnlabelledBroadcastCaptionByServiceAndKeepsForcedTracksSeparate() {
        val saved = SubtitleTrackKey(language = "und", mimeType = "application/cea-608", service = 1)
        val tracks = listOf(saved.copy(service = 2), saved.copy(forced = true), saved)
        assertEquals(2, saved.findIn(tracks, sameLine = false))
        assertNull(saved.findIn(tracks.dropLast(1), sameLine = true))
        val unmarked = saved.copy(service = null)
        assertNull(unmarked.findIn(listOf(unmarked), sameLine = false))
    }
}
