package top.yogiczy.mytv.tv.player

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.audiotracks.components.AudioTrackItemList
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.VideoPlayerMetadata
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.Audio
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

class AudioTrackMenuTest {
    @Test fun hidesUnavailableFieldsAndKeepsTheOriginalMime() {
        val audio = Audio(channels = -1, mimeType = "audio/mp4a-latm", bitrate = 96000, language = "aaa")
        assertEquals("AAC · 96 Kbps · aaa", audio.shortLabel)
        assertEquals("audio/mp4a-latm", audio.mimeType)
        assertEquals("音轨 2", Audio(index = 1, channels = 0, language = "und", bitrate = -1).shortLabel)
        assertEquals("AV3A", Audio(channelsLabel = "菁彩声 5.1", mimeType = "audio/av3a").shortLabel)
    }

    @Test fun selectedAndUnselectedTracksUseTheSameFields() {
        val audio = Audio(mimeType = "audio/mp4a-latm", bitrate = 96000, language = "aaa")
        for (channels in listOf(null, -1, 0, 1, 2, 6, 8)) {
            assertEquals("AAC · 96 Kbps · aaa", audio.copy(channels = channels, isSelected = true).shortLabel)
            assertEquals("AAC · 96 Kbps · aaa", audio.copy(channels = channels, isSelected = false).shortLabel)
        }
    }

    @Test fun namesDolbyDtsAndMpegVariants() {
        mapOf(
            "ac3" to "AC-3", "eac3" to "E-AC-3", "eac3-joc" to "E-AC-3",
            "true-hd" to "TrueHD", "vnd.dts.hd" to "DTS-HD", "opus" to "Opus",
            "mpeg" to "MPEG 音频", "mpeg-L2" to "MP2", "mp3" to "MP3",
        ).forEach { (type, expected) -> assertEquals(expected, Audio(mimeType = "audio/$type").shortLabel) }
    }

    @Test fun showsOnlyAvailableFields() {
        assertEquals("AAC", Audio(mimeType = "audio/aac", channels = 2).shortLabel)
        assertEquals("96 Kbps · 英语", Audio(bitrate = 96000, language = "en").shortLabel)
    }

    @Test fun fallsBackToTrackNumberWhenOnlyChannelsAreKnown() {
        assertEquals("音轨 3", Audio(index = 2, channels = 2, channelsLabel = "立体声").shortLabel)
    }
}

class AudioTrackMenuUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tvShowsFriendlyTrackNamesAndRawPlaybackInfo() {
        val selected = Audio(index = 0, isSelected = true, channels = 2, language = "aaa",
            mimeType = "audio/mp4a-latm", bitrate = 96000)
        val other = selected.copy(index = 1, isSelected = false, channels = -1, language = "bbb")
        compose.setContent {
            MyTvTheme {
                Column {
                    VideoPlayerMetadata(metadataProvider = { VideoPlayer.Metadata(audio = selected) })
                    AudioTrackItemList(trackListProvider = { listOf(selected, other) })
                }
            }
        }
        compose.onNodeWithText("AAC · 96 Kbps · aaa", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("声道数: 2", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("AAC · 96 Kbps · bbb", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("编码: audio/mp4a-latm", useUnmergedTree = true).assertIsDisplayed()
    }
}
