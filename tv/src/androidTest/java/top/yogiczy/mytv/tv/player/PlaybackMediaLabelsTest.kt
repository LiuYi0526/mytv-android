package top.yogiczy.mytv.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackLabelKind
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoScanType
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.playbackLabels
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toVideoTransferLabel

@OptIn(UnstableApi::class)
class PlaybackMediaLabelsTest {
    @Test fun usesKnownScanTypeAndShowsFramesInsteadOfFields() {
        val video = VideoPlayer.Metadata.Video(width = 1920, height = 1080, frameRate = 50f)
        val stats = VideoPlayer.RealtimeStats(videoScanType = VideoScanType.INTERLACED,
            videoFrameRate = 25f, videoFieldRate = 50f)
        assertEquals(listOf("1080i", "25FPS"), video.playbackLabels(stats))
        assertEquals(listOf("2160p", "50FPS"), video.copy(width = 3840, height = 2160)
            .playbackLabels(VideoPlayer.RealtimeStats(videoScanType = VideoScanType.PROGRESSIVE)))
        assertEquals(listOf("1920×1080", "50FPS"), video.playbackLabels(VideoPlayer.RealtimeStats()))
    }

    @Test fun distinguishesHdrFormatsWithoutAssumingBt2020IsHdr() {
        val bt2020 = VideoPlayer.Metadata.Video.Color(space = "BT.2020")
        val video = VideoPlayer.Metadata.Video(color = bt2020)
        assertEquals(emptyList<String>(), video.playbackLabels(VideoPlayer.RealtimeStats()))
        val pq = video.copy(color = bt2020.copy(transfer = C.COLOR_TRANSFER_ST2084.toVideoTransferLabel()))
        assertEquals(listOf("HDR"), pq.playbackLabels(VideoPlayer.RealtimeStats()))
        assertEquals(listOf("HDR10"), pq.playbackLabels(VideoPlayer.RealtimeStats(videoHasHdrStaticMetadata = true)))
        assertEquals(listOf("HDR10"), pq.copy(color = pq.color?.copy(hasHdrStaticMetadata = true))
            .playbackLabels(VideoPlayer.RealtimeStats()))
        assertEquals(listOf("HDR10+"), pq.playbackLabels(VideoPlayer.RealtimeStats(videoHasHdr10Plus = true)))
        assertEquals(listOf("HLG"), pq.playbackLabels(VideoPlayer.RealtimeStats(videoPreferredColorTransfer = C.COLOR_TRANSFER_HLG)))
        assertEquals(listOf("Dolby Vision", "H.265"), pq.copy(mimeType = MimeTypes.VIDEO_DOLBY_VISION, codecs = "dvhe.08.06")
            .playbackLabels(VideoPlayer.RealtimeStats(videoHasHdr10Plus = true)))
    }

    @Test fun identifiesDolbyAudioWithoutDuplicatingUnderlyingCodecLabel() {
        val audio = VideoPlayer.Metadata.Audio(channels = 6)
        val formats = mapOf(
            MimeTypes.AUDIO_AC3 to ("AC-3" to "Dolby Digital"),
            MimeTypes.AUDIO_E_AC3 to ("E-AC-3" to "Dolby Digital+"),
            MimeTypes.AUDIO_TRUEHD to ("TrueHD" to "Dolby TrueHD"),
            MimeTypes.AUDIO_E_AC3_JOC to ("E-AC-3" to "Dolby Atmos"),
        )
        formats.forEach { (mimeType, pair) ->
            val (codec, dolby) = pair
            assertEquals(listOf("5.1", dolby), audio.copy(mimeType = mimeType).playbackLabels())
            assertEquals(
                listOf("5.1", codec),
                audio.copy(mimeType = mimeType).playbackLabels(setOf(PlaybackLabelKind.DOLBY)),
            )
            assertEquals(
                listOf("5.1"),
                audio.copy(mimeType = mimeType).playbackLabels(setOf(PlaybackLabelKind.DOLBY, PlaybackLabelKind.AUDIO_CODEC)),
            )
        }
        assertEquals(listOf("7.1.4"), audio.copy(channels = 12).playbackLabels())
    }

    @Test fun displaysExactAv3aBedLayoutBadgeAndRetainsAv3aLabel() {
        val av3aMixed = VideoPlayer.Metadata.Audio(
            channels = 12,
            channelsLabel = "菁彩声 5.1.4",
            channelsBadgeLabel = "5.1.4",
            channelsDetailLabel = "5.1.4 + 2对象",
            mimeType = "audio/av3a",
        )
        assertEquals(listOf("5.1.4", "AV3A"), av3aMixed.playbackLabels())
    }

    @Test fun recognizesCodecNamesFromMedia3AndIjk() {
        val stats = VideoPlayer.RealtimeStats()
        assertEquals(listOf("H.264"), VideoPlayer.Metadata.Video(mimeType = MimeTypes.VIDEO_H264).playbackLabels(stats))
        assertEquals(listOf("H.265"), VideoPlayer.Metadata.Video(mimeType = "hevc").playbackLabels(stats))
        assertEquals(listOf("AV1"), VideoPlayer.Metadata.Video(mimeType = MimeTypes.VIDEO_AV1).playbackLabels(stats))
        assertEquals(listOf("AAC"), VideoPlayer.Metadata.Audio(mimeType = MimeTypes.AUDIO_AAC).playbackLabels())
        assertEquals(listOf("AAC"), VideoPlayer.Metadata.Audio(mimeType = "aac").playbackLabels())
        assertEquals(listOf("AV3A"), VideoPlayer.Metadata.Audio(mimeType = "audio/av3a").playbackLabels())
        assertEquals(emptyList<String>(), VideoPlayer.Metadata.Audio(mimeType = "audio/x-unknown").playbackLabels())
    }

    @Test fun filtersEachLabelKindIndependently() {
        val stats = VideoPlayer.RealtimeStats(
            videoScanType = VideoScanType.PROGRESSIVE,
            videoPreferredColorTransfer = C.COLOR_TRANSFER_HLG,
        )
        val video = VideoPlayer.Metadata.Video(height = 2160, frameRate = 50f, mimeType = MimeTypes.VIDEO_H265)
        val nonDolbyAudio = VideoPlayer.Metadata.Audio(channels = 2, mimeType = MimeTypes.AUDIO_AAC)
        val labels = mapOf(
            PlaybackLabelKind.RESOLUTION to "2160p",
            PlaybackLabelKind.FRAME_RATE to "50FPS",
            PlaybackLabelKind.HDR to "HLG",
            PlaybackLabelKind.VIDEO_CODEC to "H.265",
            PlaybackLabelKind.CHANNELS to "2.0",
            PlaybackLabelKind.AUDIO_CODEC to "AAC",
        )
        val allLabels = video.playbackLabels(stats) + nonDolbyAudio.playbackLabels()
        for ((kind, label) in labels) {
            val hidden = setOf(kind)
            assertEquals(allLabels - label, video.playbackLabels(stats, hidden) + nonDolbyAudio.playbackLabels(hidden))
        }
        val dolbyAudio = VideoPlayer.Metadata.Audio(channels = 6, mimeType = MimeTypes.AUDIO_E_AC3_JOC)
        assertEquals(listOf("5.1", "Dolby Atmos"), dolbyAudio.playbackLabels())
        assertEquals(listOf("5.1", "Dolby Atmos"), dolbyAudio.playbackLabels(setOf(PlaybackLabelKind.AUDIO_CODEC)))
        assertEquals(listOf("5.1", "E-AC-3"), dolbyAudio.playbackLabels(setOf(PlaybackLabelKind.DOLBY)))
        val dolbyVideo = video.copy(mimeType = MimeTypes.VIDEO_DOLBY_VISION, codecs = "dvhe.08.06")
        val dolbyLabels = dolbyVideo.playbackLabels(stats)
        assertEquals(dolbyLabels, dolbyVideo.playbackLabels(stats, setOf(PlaybackLabelKind.HDR)))
        assertEquals(dolbyLabels - "Dolby Vision", dolbyVideo.playbackLabels(stats, setOf(PlaybackLabelKind.DOLBY)))
    }
}
