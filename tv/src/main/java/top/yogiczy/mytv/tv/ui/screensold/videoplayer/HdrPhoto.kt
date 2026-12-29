package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.graphics.Rect
import android.os.Build
import android.util.Half
import android.util.Log
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toVideoTransferLabel

internal suspend fun VideoPlayerState.photoCover(view: View, size: IntSize): Bitmap {
    val transfer = instance.realtimeStats().videoPreferredColorTransfer?.toVideoTransferLabel()
        ?: metadata.video?.color?.transfer
    if (Build.VERSION.SDK_INT >= 34 && (transfer == "HLG" || transfer == "PQ")) {
        try {
            hdrCover(view, size, transfer == "HLG")?.let { return it }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Log.w("PlaybackCapture", "HDR readback unavailable", error)
        }
    }
    val cover = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    check(view.copyVideoFrame(cover))
    return cover
}

@RequiresApi(34)
private suspend fun hdrCover(view: View, size: IntSize, hlg: Boolean): Bitmap? {
    val space = ColorSpace.get(if (hlg) ColorSpace.Named.BT2020_HLG else ColorSpace.Named.BT2020_PQ)
    val hdr = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.RGBA_F16, false, space)
    if (!view.copyVideoFrame(hdr)) return null
    return try {
        withContext(Dispatchers.Default) { hdr.toUltraHdr(hlg) }
    } finally {
        hdr.recycle()
    }
}

// Linear light, relative to the 203 nit HDR reference white. HLG uses a 1000 nit reference display.
private fun light(signal: Double, hlg: Boolean): Double {
    if (hlg) {
        val scene = if (signal <= 0.5) signal * signal / 3.0
            else (exp((signal - 0.55991073) / 0.17883277) + 0.28466892) / 12.0
        return scene.pow(1.2) * 1000.0 / 203
    }
    val n = signal.pow(32.0 / 2523)
    return ((n - 0.8359375).coerceAtLeast(0.0) / (18.8515625 - 18.6875 * n))
        .pow(16384.0 / 2610) * 10000.0 / 203
}

@RequiresApi(34)
internal fun Bitmap.toUltraHdr(hlg: Boolean): Bitmap? {
    // Read small strips so 4K does not require a second full FP16 buffer.
    val rows = 32
    val strip = Bitmap.createBitmap(width, rows, Bitmap.Config.RGBA_F16, false, checkNotNull(colorSpace))
    val canvas = Canvas(strip)
    val bytes = ByteBuffer.allocate(strip.byteCount).order(ByteOrder.nativeOrder())
    val raw = bytes.asShortBuffer()
    val linear = FloatArray(0x3c01) { light(Half.toFloat(it.toShort()).toDouble(), hlg).toFloat() }
    val srgb = IntArray(4096) {
        val x = it / 4095.0
        ((if (x <= 0.0031308) x * 12.92 else 1.055 * x.pow(1 / 2.4) - 0.055) * 255).roundToInt()
    }
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val colors = IntArray(width * rows)
    val map = Bitmap.createBitmap((width + 1) / 2, (height + 1) / 2, Bitmap.Config.ALPHA_8)
    val gains = ByteBuffer.allocate(map.byteCount)
    val gainLut = IntArray(8193) { (255 * ln((it / 1024.0).coerceAtLeast(1.0)) / ln(8.0)).roundToInt() }
    var peak = 0f
    for (top in 0 until height step rows) {
        val count = minOf(rows, height - top)
        canvas.drawBitmap(this, Rect(0, top, width, top + count), Rect(0, 0, width, count), null)
        bytes.rewind()
        strip.copyPixelsToBuffer(bytes)
        for (y in 0 until count) {
            for (x in 0 until width) {
                val index = y * width + x
                val start = y * strip.rowBytes / 2 + x * 4
                val r = linear[raw.get(start).toInt().coerceIn(0, 0x3c00)]
                val g = linear[raw.get(start + 1).toInt().coerceIn(0, 0x3c00)]
                val b = linear[raw.get(start + 2).toInt().coerceIn(0, 0x3c00)]
                peak = maxOf(peak, maxOf(r, g, b))
                // BT.2020 -> sRGB primaries. Soft shoulder above 60% grey, preserving hue.
                val red = 1.66049f * r - 0.58764f * g - 0.07285f * b
                val green = -0.12455f * r + 1.1329f * g - 0.00835f * b
                val blue = -0.01815f * r - 0.10058f * g + 1.11873f * b
                val high = maxOf(red, green, blue)
                val gain = if (high <= 0.6f) 1f else high / (1f - 0.16f / (high - 0.2f))
                val scale = 4095f / gain
                colors[index] = (0xff shl 24) or
                    (srgb[(red * scale).toInt().coerceIn(0, 4095)] shl 16) or
                    (srgb[(green * scale).toInt().coerceIn(0, 4095)] shl 8) or
                    srgb[(blue * scale).toInt().coerceIn(0, 4095)]
                val pos = ((top + y) / 2) * map.rowBytes + x / 2
                val logGain = gainLut[(gain * 1024).toInt().coerceAtMost(8192)]
                gains.put(pos, ((gains.get(pos).toInt() and 255) + (logGain + 2) / 4).coerceAtMost(255).toByte())
            }
        }
        out.setPixels(colors, 0, width, 0, top, width, count)
    }
    strip.recycle()
    if (peak <= 1.025f) {
        out.recycle()
        map.recycle()
        return null
    }
    map.copyPixelsFromBuffer(gains)
    out.gainmap = Gainmap(map).apply {
        setRatioMax(8f, 8f, 8f)
        setDisplayRatioForFullHdr(8f)
        setEpsilonSdr(0f, 0f, 0f)
        setEpsilonHdr(0f, 0f, 0f)
    }
    return out
}
