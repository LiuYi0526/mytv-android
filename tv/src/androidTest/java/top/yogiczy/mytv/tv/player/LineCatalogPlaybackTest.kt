package top.yogiczy.mytv.tv.player

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer

/** Same optional two-rendition fixture as HlsAdaptiveVideoPlaybackTest. */
@OptIn(UnstableApi::class)
class LineCatalogPlaybackTest {
    @Test fun lockingLowKeepsTheSupportedHighRenditionInTheCache() {
        val url = InstrumentationRegistry.getArguments().getString("abrUrl")
        assumeTrue(!url.isNullOrBlank())
        val line = ChannelLine(url!!)
        val key = IptvSource(url = "fixture").lineCacheKey(line)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        val start = System.currentTimeMillis()
        var state: VideoPlayerState? = null
        fun awaitHeight(height: Int) = runBlocking {
            withTimeout(20000) {
                LinePlaybackCache.shared.records.first { records ->
                    val record = records[key]
                    record != null && record.at >= start && record.played?.contains(height.toString()) == true
                }.getValue(key)
            }
        }
        try {
            instrumentation.runOnMainSync {
                SP.init(instrumentation.context)
                val player = Media3VideoPlayer(instrumentation.targetContext, scope)
                val session = VideoPlayerState(player)
                state = session
                session.initialize()
                val field = Media3VideoPlayer::class.java.getDeclaredField("videoPlayer").apply { isAccessible = true }
                (field.get(player) as ExoPlayer).setVideoSurface(surface)
                session.prepare(line, lineCacheKey = key)
            }
            val initial = awaitHeight(480)
            assertEquals(2, initial.video.size)
            assertEquals("HLS", initial.format)
            instrumentation.runOnMainSync {
                val session = checkNotNull(state)
                session.instance.selectVideoTrack(session.metadata.videoTracks.single { it.width == 320 })
            }
            val low = awaitHeight(180)
            assertTrue(low.best.any { "480" in it })
            assertEquals("手动选择", low.mode)
            assertEquals(2, low.video.size)
        } finally {
            instrumentation.runOnMainSync { state?.release() }
            scope.cancel()
            surface.release()
            texture.release()
        }
    }
}
