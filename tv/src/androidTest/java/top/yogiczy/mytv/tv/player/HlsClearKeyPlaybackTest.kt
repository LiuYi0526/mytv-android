package top.yogiczy.mytv.tv.player

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class HlsClearKeyPlaybackTest {
    @Test
    fun encryptedFmp4PlaysWithClearKey() {
        val url = InstrumentationRegistry.getArguments().getString("hlsClearKeyUrl")
        assumeNotNull(url)
        // Public Shaka Angel One ClearKey fixture remuxed into an HLS playlist.
        verifyPlayback(requireNotNull(url),
            """{"feedf00deedeadbeeff0baadf00dd00d":"00112233445566778899aabbccddeeff"}""")
    }

    @Test
    fun cbcsFmp4RendersVideoAndPlaysAudioWithSeparateKeys() {
        val url = InstrumentationRegistry.getArguments().getString("hlsClearKeyCbcsUrl")
        assumeNotNull(url)
        verifyPlayback(
            requireNotNull(url),
            """{"00112233445566778899aabbccddeeff":"231b8aa234d685ce11787bd2f569c9a1","102132435465768798a9bacbdcedfe0f":"7a0fc59a4efb3b63e9adba5a1fe17b27"}""",
            requireVideo = true,
        )
    }

    private fun verifyPlayback(url: String, license: String, requireVideo: Boolean = false) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val advanced = CountDownLatch(1)
        val firstFrame = CountDownLatch(if (requireVideo) 1 else 0)
        val error = AtomicReference<VideoPlayer.PlaybackException>()
        var player: Media3VideoPlayer? = null
        var texture: SurfaceTexture? = null
        var surface: Surface? = null
        var exo: ExoPlayer? = null

        try {
            instrumentation.runOnMainSync {
                SP.init(instrumentation.context)
                val engine = Media3VideoPlayer(instrumentation.targetContext, scope)
                player = engine
                engine.initialize()
                engine.setVolume(0f)
                if (requireVideo) {
                    texture = SurfaceTexture(0)
                    surface = Surface(texture)
                    val field = Media3VideoPlayer::class.java.getDeclaredField("videoPlayer").apply { isAccessible = true }
                    exo = (field.get(engine) as ExoPlayer).also { it.setVideoSurface(surface) }
                    engine.onFirstFrame { firstFrame.countDown() }
                }
                engine.onCurrentPositionChanged { if (it >= 1_000) advanced.countDown() }
                engine.onError {
                    if (it != null) {
                        error.set(it)
                        advanced.countDown()
                        firstFrame.countDown()
                    }
                }
                engine.prepare(ChannelLine(
                    url = url,
                    licenseType = "org.w3.clearkey",
                    licenseKey = license,
                ))
            }
            assertTrue("Encrypted HLS playback did not advance", advanced.await(20, TimeUnit.SECONDS))
            assertTrue("Encrypted HLS video did not render", firstFrame.await(5, TimeUnit.SECONDS))
            assertNull("Encrypted HLS playback failed: ${error.get()?.displayMessage}", error.get())
            if (requireVideo) instrumentation.runOnMainSync {
                assertTrue("Encrypted HLS audio track was not selected", exo?.audioFormat != null)
            }
        } finally {
            instrumentation.runOnMainSync {
                player?.release()
                surface?.release()
                texture?.release()
                scope.cancel()
                SP.init(instrumentation.targetContext)
            }
        }
    }
}
