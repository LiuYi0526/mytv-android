package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import java.io.DataOutputStream
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val PHOTO_FPS = 15

/** Planar YUV keeps the short history bounded and avoids retaining full-size bitmaps. */
internal class MotionFrame(val timeMs: Long, val pixels: ByteArray) {
    companion object {
        fun from(bitmap: Bitmap, timeMs: Long, rgb: IntArray): MotionFrame {
            val width = bitmap.width
            val height = bitmap.height
            val size = width * height
            bitmap.getPixels(rgb, 0, width, 0, 0, width, height)
            val data = ByteArray(size * 3 / 2)
            var u = size
            var v = size + size / 4
            // Limited-range BT.601, one chroma sample per 2x2 block.
            for (row in 0 until height) {
                for (col in 0 until width) {
                    val i = row * width + col
                    val pixel = rgb[i]
                    val r = pixel shr 16 and 255
                    val g = pixel shr 8 and 255
                    val b = pixel and 255
                    data[i] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
                    if ((row or col) and 1 == 0) {
                        data[u++] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte()
                        data[v++] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte()
                    }
                }
            }
            return MotionFrame(timeMs, data)
        }
    }

    fun copyTo(image: Image, width: Int, height: Int) {
        var offset = 0
        image.planes.forEachIndexed { index, plane ->
            val cols = if (index == 0) width else width / 2
            val rows = if (index == 0) height else height / 2
            val dest = plane.buffer
            val stride = plane.pixelStride
            val start = dest.position()
            for (row in 0 until rows) {
                val base = start + plane.rowStride * row
                if (stride == 1) {
                    dest.position(base)
                    dest.put(pixels, offset, cols)
                    offset += cols
                } else {
                    for (col in 0 until cols) dest.put(base + col * stride, pixels[offset++])
                }
            }
        }
    }
}

internal suspend fun encodeMotionVideo(file: File, frames: List<MotionFrame>, width: Int, height: Int) {
    require(frames.size >= 2)
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, width * height * 5)
        setInteger(MediaFormat.KEY_FRAME_RATE, PHOTO_FPS)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_NTSC)
        setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            var next = 0
            var track = -1
            var samples = 0
            val info = MediaCodec.BufferInfo()
            val deadline = SystemClock.elapsedRealtime() + 10_000
            while (true) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() < deadline) { "Encoder timed out" }
                if (next <= frames.size) {
                    val slot = codec.dequeueInputBuffer(5_000)
                    if (slot >= 0) {
                        if (next == frames.size) {
                            codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            val frame = frames[next]
                            val image = checkNotNull(codec.getInputImage(slot))
                            frame.copyTo(image, width, height)
                            val pts = (frame.timeMs - frames.first().timeMs) * 1000
                            codec.queueInputBuffer(slot, 0, width * height * 3 / 2, pts, 0)
                        }
                        next++
                    }
                }
                val slot = codec.dequeueOutputBuffer(info, if (next > frames.size) 10_000L else 0L)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                } else if (slot >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(slot)), info)
                        samples++
                    }
                    codec.releaseOutputBuffer(slot, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            check(samples >= 2)
            muxer.stop()
        } finally {
            muxer.release()
        }
    } finally {
        codec.release()
    }
}

/** Android Motion Photo 1.0. Keep the JPEG independently readable and the MP4 contiguous at EOF. */
internal fun writeMotionPhoto(out: OutputStream, jpeg: ByteArray, video: File, coverUs: Long) {
    require(jpeg[0] == 0xff.toByte() && jpeg[1] == 0xd8.toByte() && video.length() > 0)
    val header = MotionHeader(jpeg)
    val xml = """
        <x:xmpmeta xmlns:x="adobe:ns:meta/">
          <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
            <rdf:Description rdf:about="" xmlns:Camera="http://ns.google.com/photos/1.0/camera/"
                xmlns:Container="http://ns.google.com/photos/1.0/container/"
                xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                ${header.hdrVersion}Camera:MotionPhoto="1" Camera:MotionPhotoVersion="1" Camera:MotionPhotoPresentationTimestampUs="$coverUs">
              <Container:Directory><rdf:Seq>
                <rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary"/></rdf:li>
                ${header.gainItem}<rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="${video.length()}"/></rdf:li>
              </rdf:Seq></Container:Directory>
            </rdf:Description>
          </rdf:RDF>
        </x:xmpmeta>
    """.trimIndent()
    val packet = ("http://ns.adobe.com/xap/1.0/\u0000" + xml).toByteArray()
    val data = DataOutputStream(out)
    header.updateIndex(packet.size + 4)
    data.write(jpeg, 0, header.start)
    data.writeShort(0xffe1)
    data.writeShort(packet.size + 2)
    data.write(packet)
    data.write(jpeg, header.end, jpeg.size - header.end)
    video.inputStream().use { it.copyTo(out) }
}
