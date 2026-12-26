package top.yogiczy.mytv.tv.ui.screen.channels.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.utils.LogoBackdropPalette
import kotlin.math.roundToInt

private const val MAX_CROPPED_LOGO_DIMENSION = 384

private val logoRequestCache = LruCache<String, ImageRequest>(512)

internal fun Channel.resolveLogo(overrideSourceLogo: Boolean, provider: String): String? =
    if (!overrideSourceLogo && !logo.isNullOrBlank()) logo else provider
        .replace("{name}", epgName)
        .replace("{name|lowercase}", epgName.lowercase())
        .replace("{name|uppercase}", epgName.uppercase())

internal fun channelLogoRequest(context: Context, logo: String?): ImageRequest {
    val appContext = context.applicationContext ?: context
    if (!logo.isNullOrBlank() && appContext === context.applicationContext) {
        logoRequestCache.get(logo)?.let { return it }
    }
    return ImageRequest.Builder(appContext)
        .data(logo)
        // Trim at source resolution, then let the image view fit the cropped logo to its bounds.
        .size(Size.ORIGINAL)
        .allowHardware(false)
        .transformations(if (logo.isNullOrBlank()) TrimTransparentLogo else PrewarmLogoTransformation(logo))
        .build()
        .also { req ->
            if (!logo.isNullOrBlank() && appContext === context.applicationContext) {
                logoRequestCache.put(logo, req)
            }
        }
}

private class PrewarmLogoTransformation(
    private val logoKey: String,
) : Transformation() {
    override val cacheKey: String = TrimTransparentLogo.cacheKey

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val result = TrimTransparentLogo.transform(input, size)
        LogoBackdropPalette.prewarmFromBitmap(logoKey, result)
        return result
    }
}

internal object TrimTransparentLogo : Transformation() {
    override val cacheKey = "top.yogiczy.mytv.TrimTransparentLogo.v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        if (width <= 0 || height <= 0) return input

        if (!input.hasAlpha()) {
            return downscaleIfOversized(input)
        }

        val row = IntArray(width)
        var top = -1
        var left = width
        var right = -1

        // 1. Scan downward from top until the first non-transparent row.
        for (y in 0 until height) {
            input.getPixels(row, 0, width, 0, y, width, 1)
            var firstX = -1
            for (x in 0 until width) {
                if (row[x] ushr 24 != 0) {
                    firstX = x
                    break
                }
            }
            if (firstX >= 0) {
                top = y
                left = firstX
                for (x in width - 1 downTo firstX) {
                    if (row[x] ushr 24 != 0) {
                        right = x
                        break
                    }
                }
                break
            }
        }
        if (top < 0) return input

        // 2. Scan upward from bottom until the last non-transparent row.
        var bottom = top
        for (y in height - 1 downTo top + 1) {
            input.getPixels(row, 0, width, 0, y, width, 1)
            var firstX = -1
            for (x in 0 until width) {
                if (row[x] ushr 24 != 0) {
                    firstX = x
                    break
                }
            }
            if (firstX >= 0) {
                bottom = y
                if (firstX < left) left = firstX
                for (x in width - 1 downTo maxOf(firstX, right + 1)) {
                    if (row[x] ushr 24 != 0) {
                        right = x
                        break
                    }
                }
                break
            }
        }

        // 3. Only inspect remaining outer [0, left) and (right, width) margins for middle rows.
        for (y in top + 1 until bottom) {
            if (left == 0 && right == width - 1) break
            if (left > 0) {
                input.getPixels(row, 0, width, 0, y, left, 1)
                for (x in 0 until left) {
                    if (row[x] ushr 24 != 0) {
                        left = x
                        break
                    }
                }
            }
            if (right < width - 1) {
                val tailCount = width - 1 - right
                input.getPixels(row, right + 1, width, right + 1, y, tailCount, 1)
                for (x in width - 1 downTo right + 1) {
                    if (row[x] ushr 24 != 0) {
                        right = x
                        break
                    }
                }
            }
        }

        // Keep 5% of the shorter content edge as breathing room wherever the source allows it.
        val padding = (minOf(right - left + 1, bottom - top + 1) / 20).coerceAtLeast(1)
        val cropLeft = (left - padding).coerceAtLeast(0)
        val cropTop = (top - padding).coerceAtLeast(0)
        val cropRight = (right + padding + 1).coerceAtMost(width)
        val cropBottom = (bottom + padding + 1).coerceAtMost(height)
        val cropped = if (cropLeft == 0 && cropTop == 0 && cropRight == width && cropBottom == height) {
            input
        } else {
            Bitmap.createBitmap(input, cropLeft, cropTop, cropRight - cropLeft, cropBottom - cropTop)
        }
        return downscaleIfOversized(cropped)
    }

    private fun downscaleIfOversized(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_CROPPED_LOGO_DIMENSION) return bitmap
        val scale = MAX_CROPPED_LOGO_DIMENSION.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
