package top.yogiczy.mytv.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelSubtitleSelection
import top.yogiczy.mytv.core.data.entities.channel.SubtitleTrackKey
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@OptIn(UnstableApi::class)
class SubtitleDefaultSelectionTest {
    @Test
    fun marksThePreferredChineseTrackEvenWhileSubtitlesAreManuallyOff() {
        val tracks = discover(
            listOf("en" to C.SELECTION_FLAG_DEFAULT, "zh" to 0),
            ChannelSubtitleSelection(),
        ) { it.none { track -> track.isSelected == true } }
        assertEquals("zh", tracks.single { it.isDefault }.language)
    }

    @Test
    fun leavesTheDefaultOnOffWhenAnUnmarkedEnglishTrackIsManuallySelected() {
        val tracks = discover(
            listOf("en" to 0),
            ChannelSubtitleSelection(SubtitleTrackKey(language = "en")),
        ) { it.single().isSelected == true }
        assertTrue(tracks.none { it.isDefault })
    }

    private fun discover(
        catalog: List<Pair<String, Int>>,
        selection: ChannelSubtitleSelection,
        ready: (List<VideoPlayer.Metadata.Subtitle>) -> Boolean,
    ): List<VideoPlayer.Metadata.Subtitle> {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val audio = File.createTempFile("subtitle-default-", ".wav", context.cacheDir)
        val subtitle = File.createTempFile("subtitle-default-", ".vtt", context.cacheDir)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var player: Media3VideoPlayer? = null
        try {
            val audioBytes = 8_000 * 8 * 2
            val wave = ByteBuffer.allocate(44 + audioBytes).order(ByteOrder.LITTLE_ENDIAN)
            wave.put("RIFF".toByteArray()).putInt(36 + audioBytes).put("WAVEfmt ".toByteArray())
            wave.putInt(16).putShort(1).putShort(1).putInt(8_000).putInt(16_000).putShort(2).putShort(16)
            wave.put("data".toByteArray()).putInt(audioBytes)
            audio.writeBytes(wave.array())
            subtitle.writeText("WEBVTT\n\n00:00:00.000 --> 00:00:05.000\nSubtitle\n")
            val delegate = DefaultMediaSourceFactory(context)
            val source = object : MediaSource.Factory by delegate {
                override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                    val tracks = catalog.map { (language, flags) ->
                        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subtitle))
                            .setMimeType(MimeTypes.TEXT_VTT).setLanguage(language).setSelectionFlags(flags).build()
                    }
                    return delegate.createMediaSource(mediaItem.buildUpon().setSubtitleConfigurations(tracks).build())
                }
            }
            val result = LinkedBlockingQueue<List<VideoPlayer.Metadata.Subtitle>>()
            instrumentation.runOnMainSync {
                player = Media3VideoPlayer(context, scope, source).apply {
                    initialize()
                    setVolume(0f)
                    onMetadata { metadata ->
                        val tracks = metadata.subtitleTracks
                        if (tracks.size == catalog.size && ready(tracks)) result.offer(tracks)
                    }
                    prepare(ChannelLine(Uri.fromFile(audio).toString()), null, selection, null)
                }
            }
            return checkNotNull(result.poll(12, TimeUnit.SECONDS)) { "Subtitle tracks did not become ready" }
        } finally {
            instrumentation.runOnMainSync {
                player?.release()
                scope.cancel()
            }
            audio.delete()
            subtitle.delete()
        }
    }
}
