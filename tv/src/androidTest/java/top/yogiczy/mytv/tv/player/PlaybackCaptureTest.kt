package top.yogiczy.mytv.tv.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorSpace
import android.os.Build
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.toUltraHdr
import org.junit.Assume.assumeTrue
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.decoder.DecoderInputBuffer
import java.nio.ByteBuffer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.MotionSamples
import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.MotionFrame
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.copyVideoFrame
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.encodeMotionVideo
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.photoJpeg
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.writeMotionPhoto

class PlaybackCaptureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun ultraHdrGainMapSurvivesMotionPhotoPackaging() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val clip = File.createTempFile("motion", ".mp4", dir)
        try {
            clip.writeBytes(ByteArray(80))
            for (hlg in listOf(true, false)) {
                val space = ColorSpace.get(if (hlg) ColorSpace.Named.BT2020_HLG else ColorSpace.Named.BT2020_PQ)
                val source = Bitmap.createBitmap(128, 64, Bitmap.Config.RGBA_F16, false, space)
                source.eraseColor(Color.pack(0.2f, 0.2f, 0.2f, 1f, space))
                assertTrue(source.toUltraHdr(hlg) == null)
                source.eraseColor(Color.pack(0.90f, 0.90f, 0.90f, 1f, space))
                val jpeg = checkNotNull(source.toUltraHdr(hlg)).photoJpeg()
                assertTrue("Base JPEG", BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size).hasGainmap())
                val bytes = java.io.ByteArrayOutputStream().also { writeMotionPhoto(it, jpeg, clip, 0) }.toByteArray()
                val text = String(bytes, Charsets.ISO_8859_1)
                val gain = text.indexOf("Item:Semantic=\"GainMap\"")
                assertTrue(gain >= 0 && gain < text.indexOf("Item:Semantic=\"MotionPhoto\""))
                assertTrue("Motion JPEG", BitmapFactory.decodeByteArray(bytes, 0, bytes.size).hasGainmap())
            }
        } finally {
            clip.delete()
        }
    }

    @Test fun originalSamplesKeepTheirResolutionTimingAndFrameOrder() = runBlocking {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val input = File.createTempFile("capture-source", ".mp4", dir)
        val output = File.createTempFile("capture-clip", ".mp4", dir)
        val extractor = MediaExtractor()
        try {
            val frame = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
            val rgb = IntArray(frame.width * frame.height)
            val sequence = List(49) { i ->
                frame.eraseColor(if (i < 24) Color.RED else Color.BLUE)
                MotionFrame.from(frame, i * 1000L / 15, rgb)
            }
            encodeMotionVideo(input, sequence, frame.width, frame.height)
            extractor.setDataSource(input.path)
            extractor.selectTrack(0)
            val config = extractor.getTrackFormat(0)
            val source = Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264)
                .setWidth(frame.width).setHeight(frame.height)
                .setInitializationData(listOf("csd-0", "csd-1").mapNotNull { key ->
                    config.getByteBuffer(key)?.let { data -> ByteArray(data.remaining()).also { data.get(it) } }
                }).build()
            val ring = MotionSamples()
            val bytes = ByteBuffer.allocate(128 * 1024)
            val sample = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
            var marked = false
            do {
                bytes.clear()
                val size = extractor.readSampleData(bytes, 0)
                if (size <= 0) break
                bytes.position(size)
                sample.data = bytes
                sample.timeUs = extractor.sampleTime
                sample.setFlags(if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) C.BUFFER_FLAG_KEY_FRAME else 0)
                ring.append(source, sample, 0, size, null)
                assertEquals(size, bytes.position())
                if (!marked && sample.timeUs >= 1_500_000) {
                    marked = ring.mark(1_500_000)
                    assertTrue(marked)
                }
            } while (extractor.advance())
            assertTrue(ring.ready())
            assertEquals(1_500_000L, ring.write(output))
            val video = MediaMetadataRetriever()
            try {
                video.setDataSource(output.path)
                assertEquals("320", video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
                assertTrue(Color.red(video.getFrameAtTime(100_000, MediaMetadataRetriever.OPTION_CLOSEST)!!.getPixel(20, 20)) > 180)
                assertTrue(Color.blue(video.getFrameAtTime(2_500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!.getPixel(20, 20)) > 180)
            } finally {
                video.release()
            }
            ring.reset()
            assertTrue(!ring.mark(null))
        } finally {
            extractor.release()
            input.delete()
            output.delete()
        }
    }

    @Test fun surfaceFrameExcludesThePlayerOverlay() {
        lateinit var view: SurfaceView
        compose.setContent {
            AndroidView(factory = { SurfaceView(it).also { v -> view = v } }, modifier = Modifier.size(120.dp))
            androidx.compose.foundation.Canvas(Modifier.size(120.dp)) {
                drawRect(androidx.compose.ui.graphics.Color.Blue)
            }
        }
        compose.waitUntil(3000) { view.holder.surface.isValid }
        val holder = view.holder
        val frame = holder.lockCanvas()
        frame.drawColor(Color.RED)
        holder.unlockCanvasAndPost(frame)
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        assertTrue(runBlocking(Dispatchers.Main) { view.copyVideoFrame(bitmap) })
        val pixel = bitmap.getPixel(40, 40)
        assertTrue(Color.red(pixel) > 200 && Color.blue(pixel) < 50)
    }

    @Test fun textureFrameCanBeSavedAsStandaloneJpeg() {
        lateinit var view: TextureView
        compose.setContent {
            AndroidView(factory = { TextureView(it).also { v -> view = v } }, modifier = Modifier.size(120.dp))
        }
        compose.waitUntil(3000) { view.isAvailable }
        compose.runOnIdle {
            val frame = requireNotNull(view.lockCanvas())
            frame.drawColor(Color.GREEN)
            view.unlockCanvasAndPost(frame)
        }
        val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        compose.waitUntil(3000) {
            runBlocking(Dispatchers.Main) { view.copyVideoFrame(bitmap) } && Color.green(bitmap.getPixel(20, 20)) > 200
        }
        val bytes = bitmap.photoJpeg()
        val still = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(160, still.width)
        assertTrue(Color.green(still.getPixel(20, 20)) > 200)
    }

    @Test fun motionJpegHasPlayableVideoAndMatchingCoverTimestamp() = runBlocking {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val video = File.createTempFile("motion", ".mp4", dir)
        val photo = File.createTempFile("motion", "_MP.jpg", dir)
        try {
            val bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            val rgb = IntArray(bitmap.width * bitmap.height)
            val frames = List(45) { i ->
                bitmap.eraseColor(if (i < 22) Color.RED else Color.BLUE)
                MotionFrame.from(bitmap, 1000L + i * 1000 / 15, rgb)
            }
            encodeMotionVideo(video, frames, bitmap.width, bitmap.height)
            val jpeg = bitmap.photoJpeg()
            val coverUs = 1_466_000L
            photo.outputStream().use { writeMotionPhoto(it, jpeg, video, coverUs) }
            val still = BitmapFactory.decodeFile(photo.path)
            assertTrue(Color.blue(still.getPixel(10, 10)) > 200)
            val xmp = photo.inputStream().use { stream ->
                val header = ByteArray(1600)
                stream.read(header)
                String(header, Charsets.ISO_8859_1)
            }
            assertTrue(xmp.contains("Camera:MotionPhotoPresentationTimestampUs=\"$coverUs\""))
            assertTrue(xmp.contains("Item:Length=\"${video.length()}\""))
            FileInputStream(photo).use { input ->
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(input.fd, photo.length() - video.length(), video.length())
                    val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                    assertTrue("Duration was $duration", duration in 2850..3150)
                    val before = reader.getFrameAtTime(100_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
                    val after = reader.getFrameAtTime(2_500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
                    assertTrue(Color.red(before.getPixel(10, 10)) > 180)
                    assertTrue(Color.blue(after.getPixel(10, 10)) > 180)
                } finally {
                    reader.release()
                }
            }
        } finally {
            video.delete()
            photo.delete()
        }
    }
}
