package top.yogiczy.mytv.tv.player

import android.graphics.SurfaceTexture
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.VideoTrackMode
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Optional device check. Pass abrUrl for a two-variant HLS source with a /rate?kbps= control endpoint. */
@RunWith(AndroidJUnit4::class)
@OptIn(UnstableApi::class)
class HlsAdaptiveVideoPlaybackTest {
    @Test fun highestAdaptiveAndFixedModesUseTheExpectedVideoFormats() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val url = InstrumentationRegistry.getArguments().getString("abrUrl")
        assumeTrue("Pass the local HLS fixture with abrUrl", !url.isNullOrBlank())
        val source = URI(url!!)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val metadata = AtomicReference(VideoPlayer.Metadata())
        val error = AtomicReference<VideoPlayer.PlaybackException>()
        val decodedWidth = AtomicInteger()
        val sourceWidths = mutableListOf<Int>()
        lateinit var player: Media3VideoPlayer
        lateinit var exo: ExoPlayer
        var playerToRelease: Media3VideoPlayer? = null
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)

        fun setRate(kbps: Int) {
            source.resolve("/rate?kbps=$kbps").toURL().openConnection().apply {
                connectTimeout = 3_000
                readTimeout = 3_000
            }.getInputStream().use { it.readBytes() }
        }

        fun awaitDecoded(width: Int, phase: String, timeoutMs: Long = 50_000) {
            val end = System.nanoTime() + timeoutMs * 1_000_000
            while (decodedWidth.get() != width && error.get() == null && System.nanoTime() < end) {
                Thread.sleep(100)
            }
            assertNull("Playback failed during $phase", error.get())
            assertEquals("Decoded width during $phase", width, decodedWidth.get())
            Log.i("HlsAdaptiveVideoTest", "$phase decoded width $width")
        }

        try {
            setRate(20_000)
            instrumentation.runOnMainSync {
                SP.init(instrumentation.context)
                player = Media3VideoPlayer(instrumentation.targetContext, scope)
                playerToRelease = player
                player.initialize()
                player.onMetadata { metadata.set(it) }
                player.onError { error.set(it) }
                val field = Media3VideoPlayer::class.java.getDeclaredField("videoPlayer").apply { isAccessible = true }
                exo = field.get(player) as ExoPlayer
                exo.setVideoSurface(surface)
                exo.addAnalyticsListener(object : AnalyticsListener {
                    override fun onVideoInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: Format,
                        decoderReuseEvaluation: DecoderReuseEvaluation?,
                    ) {
                        decodedWidth.set(format.width)
                        sourceWidths.add(format.width)
                    }
                })
                player.prepare(ChannelLine(url = source.toString()))
            }

            awaitDecoded(854, "default highest", timeoutMs = 20_000)
            assertEquals(VideoTrackMode.HIGHEST, metadata.get().videoTrackMode)
            assertTrue(metadata.get().supportsAdaptiveVideo)
            instrumentation.runOnMainSync {
                player.setAdaptiveVideoTrackSelection(true)
                assertFalse(exo.trackSelectionParameters.forceHighestSupportedBitrate)
            }
            Thread.sleep(2_000)
            awaitDecoded(854, "adaptive before limiting throughput")
            setRate(550)
            awaitDecoded(320, "limited to 550 kbps")
            assertEquals(VideoTrackMode.ADAPTIVE, metadata.get().videoTrackMode)

            setRate(20_000)
            awaitDecoded(854, "restored to 20 Mbps")
            instrumentation.runOnMainSync {
                player.selectVideoTrack(metadata.get().videoTracks.single { it.width == 320 })
                val override = exo.trackSelectionParameters.overrides.values.single {
                    it.mediaTrackGroup.type == C.TRACK_TYPE_VIDEO
                }
                assertEquals(1, override.trackIndices.size)
                assertEquals(VideoTrackMode.FIXED, metadata.get().videoTrackMode)
            }
            awaitDecoded(320, "manual low at full speed")
            var manualStart = 0
            var manualPosition = 0L
            instrumentation.runOnMainSync {
                manualStart = sourceWidths.size
                manualPosition = exo.currentPosition
            }
            Thread.sleep(5_000)
            instrumentation.runOnMainSync {
                assertTrue(sourceWidths.drop(manualStart).all { it == 320 })
                assertTrue("Playback stalled while the low track was locked", exo.currentPosition > manualPosition)
                player.setAdaptiveVideoTrackSelection(true)
                assertTrue(exo.trackSelectionParameters.overrides.keys.none { it.type == C.TRACK_TYPE_VIDEO })
            }
            awaitDecoded(854, "back to adaptive after manual lock")
            instrumentation.runOnMainSync {
                player.setAdaptiveVideoTrackSelection(false)
                assertTrue(exo.trackSelectionParameters.forceHighestSupportedBitrate)
                assertEquals(VideoTrackMode.HIGHEST, metadata.get().videoTrackMode)
                player.selectVideoTrack(metadata.get().videoTracks.single { it.width == 320 })
                val fixed = player.mediaTracks
                player.setAdaptiveVideoTrackSelection(true)
                val adaptive = player.mediaTracks
                assertTrue(adaptive.adaptive)
                assertNull(adaptive.video)
                decodedWidth.set(0)
                player.prepare(ChannelLine(url), null, null, null, fixed)
            }
            awaitDecoded(320, "remembered fixed track", 15_000)
            assertEquals(VideoTrackMode.FIXED, metadata.get().videoTrackMode)
            instrumentation.runOnMainSync {
                player.setAdaptiveVideoTrackSelection(true)
                decodedWidth.set(0)
                player.prepare(ChannelLine(url), null, null, null, player.mediaTracks)
            }
            awaitDecoded(854, "remembered adaptive policy", 15_000)
            assertEquals(VideoTrackMode.ADAPTIVE, metadata.get().videoTrackMode)
            instrumentation.runOnMainSync {
                decodedWidth.set(0)
                player.prepare(ChannelLine(url))
            }
            awaitDecoded(854, "unrelated channel", 15_000)
            assertEquals(VideoTrackMode.HIGHEST, metadata.get().videoTrackMode)
        } finally {
            instrumentation.runOnMainSync {
                playerToRelease?.release()
                scope.cancel()
                SP.init(instrumentation.targetContext)
            }
            surface.release()
            texture.release()
        }
    }
}
