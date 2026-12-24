package top.yogiczy.mytv.core.data.entities.channel

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource

class ChannelMediaTracksTest {
    private val source = IptvSource(name = "News", url = "https://example.test/news")
    private val channel = Channel(name = "TV", lineList = ChannelLineList(listOf(ChannelLine("https://example.test/live"))))
    private val channels = ChannelList(listOf(channel))
    private val audio = AudioTrackKey("en", null, "audio/aac", 0, 2, 48000, 128000, "a")
    private val video = VideoTrackKey(1280, 720, "video/avc", 0, 25f, 3, 1000000)

    @Test fun audioUsesLanguageAndCharacteristicsInsteadOfTrackOrder() {
        assertEquals(1, audio.findIn(listOf(audio.copy(language = "ja"), audio.copy(language = "eng", lineId = "b"))))
        assertNull(audio.findIn(listOf(audio, audio)))
        val unlabeled = audio.copy(language = "und")
        assertNull(unlabeled.findIn(listOf(unlabeled.copy(lineId = "b"))))
        assertEquals(0, unlabeled.findIn(listOf(unlabeled)))
    }

    @Test fun videoRequiresAnUnambiguousSupportedFormat() {
        val other = video.copy(bitrate = 2000000)
        assertEquals(1, video.findIn(listOf(other, video)))
        assertEquals(0, video.findIn(listOf(other)))
        assertNull(video.findIn(listOf(other, other)))
        assertNull(video.findIn(listOf(video.copy(transfer = 6), video.copy(height = 480))))
    }

    @Test fun subtitleAndAudioVideoMemoriesSurviveIndependentChangesAndRestart() {
        val off = ChannelSubtitleSelection()
        val old = ChannelSubtitleSelectionList().remember(source, channel, channels, off)
        val oldJson = Json.encodeToString(old)
        assertFalse(oldJson.contains("media"))
        val media = ChannelMediaTracks(audio, video)
        val updated = Json.decodeFromString<ChannelSubtitleSelectionList>(oldJson)
            .rememberMedia(source, channel, channels, media)
        val restored = Json.decodeFromString<ChannelSubtitleSelectionList>(Json.encodeToString(updated))
        assertEquals(off, restored.selection(source, channel, channels))
        assertNull(restored.find(source.copy(url = "https://other.test"), channel, channels))
        val cleared = restored.remember(source, channel, channels, null)
        assertEquals(media, cleared.find(source, channel, channels)?.media)
        val adaptive = cleared.rememberMedia(source, channel, channels, ChannelMediaTracks(audio, adaptive = true))
        assertTrue(adaptive.find(source, channel, channels)!!.media.adaptive)
        assertNull(adaptive.rememberMedia(source, channel, channels, ChannelMediaTracks()).find(source, channel, channels))
    }
}
