package top.yogiczy.mytv.tv.player

import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoScanProbe
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoScanType
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@OptIn(UnstableApi::class)
class VideoScanMetadataTest {
    @Test fun avcFrameOnlyConfigurationIsProgressive() {
        val probe = requireNotNull(probe(MimeTypes.VIDEO_H264, "6742001ef40a0fc8"))
        assertEquals(VideoScanType.PROGRESSIVE, probe.scanType)
        assertFalse(probe.singleFieldSamples)
    }

    @Test fun avcFieldCapableConfigurationNeedsAnActualFieldPicture() {
        val probe = fieldCapableAvc()
        assertNull(probe.scanType)

        val frame = annexB("65b80106ff")
        probe.readSample(ByteBuffer.wrap(frame), 0, frame.size, true)
        assertNull(probe.scanType)

        val field = annexB("65b80506ff")
        val data = ByteBuffer.allocateDirect(4 + field.size).putInt(0x12345678).put(field)
        probe.readSample(data, 4, field.size, true)
        assertEquals(VideoScanType.INTERLACED, probe.scanType)
        assertEquals(4 + field.size, data.position())
        assertFalse(probe.singleFieldSamples)
    }

    @Test fun avcDistinguishesSplitFieldsFromACompletePairInOneSample() {
        val top = annexB("65b80506ff")
        val bottom = annexB("61e01889ff")
        val split = fieldCapableAvc()
        split.readSample(ByteBuffer.wrap(top), 0, top.size, true)
        assertFalse(split.singleFieldSamples)
        split.readSample(ByteBuffer.wrap(bottom), 0, bottom.size, false)
        assertTrue(split.singleFieldSamples)

        val paired = fieldCapableAvc()
        val bothFields = top + ByteArray(12_000) { 0x55 } + bottom
        paired.readSample(ByteBuffer.wrap(bothFields), 0, bothFields.size, true)
        paired.readSample(ByteBuffer.wrap(top), 0, top.size, true)
        paired.readSample(ByteBuffer.wrap(bottom), 0, bottom.size, false)
        assertEquals(VideoScanType.INTERLACED, paired.scanType)
        assertFalse(paired.singleFieldSamples)
    }

    @Test fun hevcRequiresAnUnambiguousSourceFlag() {
        fun hevc(constraint: String) = requireNotNull(probe(MimeTypes.VIDEO_H265,
            "420101022000000300${constraint}0000030000030099a001e020021c4d8d18d9246caf016a1220123f800001f4800075303093f1888000b71b00016e3620"))

        assertEquals(VideoScanType.PROGRESSIVE, hevc("b0").scanType)
        assertEquals(VideoScanType.INTERLACED, hevc("60").scanType)
        assertNull(hevc("f0").scanType)
        assertNull(hevc("30").scanType)
    }

    @Test fun mpeg2ReadsTheSequenceExtensionAndIgnoresShortOrUnsupportedHeaders() {
        assertEquals(VideoScanType.PROGRESSIVE, probe(MimeTypes.VIDEO_MPEG2, "b5148a0001")?.scanType)
        val interlaced = requireNotNull(probe(MimeTypes.VIDEO_MPEG2, "b514820001"))
        assertNull(interlaced.scanType)
        val fieldPicture = annexB("b58ffff1000010")
        interlaced.readSample(ByteBuffer.wrap(fieldPicture), 0, fieldPicture.size, true)
        assertEquals(VideoScanType.INTERLACED, interlaced.scanType)
        assertNull(probe(MimeTypes.VIDEO_MPEG2, "b514")?.scanType)
        assertNull(probe(MimeTypes.VIDEO_H264, "67")?.scanType)
        assertNull(probe(MimeTypes.VIDEO_VP9, "00"))
    }

    @Test fun capturedInterlacedTsReportsItsScanTypeDuringPlaybackAndWhilePaused() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val fixture = context.cacheDir.resolve("video-scan-interlaced-fixture.ts")
        assumeTrue("Copy an interlaced TS fixture into the debug cache to run this playback check", fixture.isFile)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val firstFrame = CountDownLatch(1)
        val failure = AtomicReference<VideoPlayer.PlaybackException>()
        val texture = SurfaceTexture(0)
        val surface = Surface(texture)
        var player: Media3VideoPlayer? = null
        try {
            instrumentation.runOnMainSync {
                val engine = Media3VideoPlayer(context, scope).also { player = it }
                engine.initialize()
                val exo = Media3VideoPlayer::class.java.getDeclaredField("videoPlayer").apply { isAccessible = true }
                    .get(engine) as ExoPlayer
                exo.setVideoSurface(surface)
                engine.onFirstFrame { firstFrame.countDown() }
                engine.onError { if (it != null) { failure.set(it); firstFrame.countDown() } }
                engine.prepare(ChannelLine(Uri.fromFile(fixture).toString()))
            }
            assertTrue("The sample did not render a frame", firstFrame.await(15, TimeUnit.SECONDS))
            assertNull("Media3 rejected the sample", failure.get())
            var stats = VideoPlayer.RealtimeStats()
            val deadline = SystemClock.elapsedRealtime() + 8_000
            do {
                instrumentation.runOnMainSync { stats = checkNotNull(player).realtimeStats() }
                if (stats.videoFieldRate != null) break
                SystemClock.sleep(50)
            } while (SystemClock.elapsedRealtime() < deadline)
            assertEquals(VideoScanType.INTERLACED, stats.videoScanType)
            assertEquals(50f, stats.videoFieldRate ?: Float.NaN, 0.1f)
            assertEquals(25f, stats.videoFrameRate ?: Float.NaN, 0.05f)
            instrumentation.runOnMainSync {
                val engine = checkNotNull(player)
                assertEquals(VideoScanType.INTERLACED, engine.realtimeStats().videoScanType)
                engine.pause()
                assertEquals(VideoScanType.INTERLACED, engine.realtimeStats().videoScanType)
            }
        } finally {
            instrumentation.runOnMainSync { player?.release() }
            scope.cancel()
            surface.release()
            texture.release()
        }
    }

    private fun fieldCapableAvc(): VideoScanProbe = requireNotNull(probe(MimeTypes.VIDEO_H264,
        "67640028ac2b403c0223ef011000003e80000c350e00000301e84800003d0906ef2e0f8e1750", "68ee3cb0"))

    private fun probe(mimeType: String, vararg nalUnits: String): VideoScanProbe? = VideoScanProbe.from(
        Format.Builder().setSampleMimeType(mimeType).setInitializationData(nalUnits.map(::annexB)).build(),
    )

    private fun annexB(hex: String): ByteArray {
        require(hex.length % 2 == 0)
        return byteArrayOf(0, 0, 0, 1) + hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
