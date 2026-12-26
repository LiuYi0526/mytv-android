package top.yogiczy.mytv.core.data.utils

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import java.util.Collections
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
enum class MobileChannelViewMode(val value: Int, val label: String) {
    LIST(0, "列表"),
    GRID(1, "宫格");

    fun toggle(): MobileChannelViewMode = when (this) {
        LIST -> GRID
        GRID -> LIST
    }

    companion object {
        fun fromValue(value: Int): MobileChannelViewMode =
            entries.firstOrNull { it.value == value } ?: LIST
    }
}

object MobileRecentGroups {
    const val MAX_RECENT_GROUPS = 6
    const val VIRTUAL_GROUP_ALL = "__all__"
    const val VIRTUAL_GROUP_RECENT = "__recent__"

    fun isRealGroup(groupKey: String): Boolean {
        val trimmed = groupKey.trim()
        return trimmed.isNotEmpty() &&
            trimmed != VIRTUAL_GROUP_ALL &&
            trimmed != VIRTUAL_GROUP_RECENT
    }

    fun record(
        current: List<String>,
        groupKey: String,
        maxSize: Int = MAX_RECENT_GROUPS,
    ): List<String> {
        val normalized = groupKey.trim()
        if (!isRealGroup(normalized) || maxSize <= 0) return current.take(maxSize.coerceAtLeast(0))
        val updated = ArrayList<String>(min(current.size + 1, maxSize))
        updated.add(normalized)
        for (item in current) {
            val existing = item.trim()
            if (isRealGroup(existing) && existing != normalized) {
                updated.add(existing)
                if (updated.size >= maxSize) break
            }
        }
        return updated
    }

    fun visibleRecent(
        recent: List<String>,
        availableGroups: ChannelGroupList,
    ): List<ChannelGroup> {
        if (recent.isEmpty() || availableGroups.isEmpty()) return emptyList()
        val byName = availableGroups.associateBy { it.name }
        return recent.mapNotNull { byName[it] }
    }

    fun filterGroups(
        groups: ChannelGroupList,
        query: String,
    ): List<ChannelGroup> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return groups
        return groups.filter { it.name.contains(trimmed, ignoreCase = true) }
    }
}

@Immutable
data class LogoBackdropColors(
    val startArgb: Int,
    val endArgb: Int,
    val isPredominantlyLightLogo: Boolean,
)

object LogoBackdropPalette {
    private const val MAX_SAMPLE_GRID = 24
    private const val HUE_BINS = 12
    private const val CACHE_LIMIT = 2048

    // Bump key prefix when palette rules change so in-process lookups never mix old entries.
    private fun buildCacheKey(cacheKey: String, darkTheme: Boolean): String =
        "v2|${if (darkTheme) "D" else "L"}|$cacheKey"

    private val cache: MutableMap<String, LogoBackdropColors> = Collections.synchronizedMap(
        object : LinkedHashMap<String, LogoBackdropColors>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LogoBackdropColors>?): Boolean =
                size > CACHE_LIMIT
        }
    )

    fun peekCached(
        cacheKey: String?,
        darkTheme: Boolean,
    ): LogoBackdropColors? {
        if (cacheKey.isNullOrBlank()) return null
        return cache[buildCacheKey(cacheKey, darkTheme)]
    }

    fun extractFromBitmap(
        cacheKey: String,
        bitmap: Bitmap,
        darkTheme: Boolean,
        fallbackSeed: String = cacheKey,
    ): LogoBackdropColors {
        val fullKey = buildCacheKey(cacheKey, darkTheme)
        cache[fullKey]?.let { return it }

        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return neutralPlaceholderColors(darkTheme)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            return neutralPlaceholderColors(darkTheme)
        }

        val samples = sampleBitmapPixels(bitmap)
        return analyzePixels(samples, darkTheme, fallbackSeed).also {
            cache[fullKey] = it
        }
    }

    fun prewarmFromBitmap(
        cacheKey: String?,
        bitmap: Bitmap,
    ) {
        if (cacheKey.isNullOrBlank()) return
        val darkKey = buildCacheKey(cacheKey, darkTheme = true)
        val lightKey = buildCacheKey(cacheKey, darkTheme = false)
        if (cache.containsKey(darkKey) && cache.containsKey(lightKey)) return
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) return
        val samples = sampleBitmapPixels(bitmap)
        if (!cache.containsKey(darkKey)) {
            cache[darkKey] = analyzePixels(samples, darkTheme = true)
        }
        if (!cache.containsKey(lightKey)) {
            cache[lightKey] = analyzePixels(samples, darkTheme = false)
        }
    }

    private fun sampleBitmapPixels(bitmap: Bitmap): IntArray {
        val w = bitmap.width
        val h = bitmap.height
        val cols = min(w, MAX_SAMPLE_GRID)
        val rows = min(h, MAX_SAMPLE_GRID)
        val out = IntArray(cols * rows)
        val rowBuffer = IntArray(w)
        var idx = 0
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
            bitmap.getPixels(rowBuffer, 0, w, 0, y, w, 1)
            for (cx in 0 until cols) {
                val x = ((cx + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
                out[idx++] = rowBuffer[x]
            }
        }
        return out
    }

    fun analyzePixels(
        pixels: IntArray,
        darkTheme: Boolean,
        @Suppress("UNUSED_PARAMETER") fallbackSeed: String = "",
    ): LogoBackdropColors {
        var visibleCount = 0
        var hasTransparency = false
        var totalOpacityWeight = 0f
        var lightAchromaticWeight = 0f

        val binWeights = FloatArray(HUE_BINS)
        val binCos = FloatArray(HUE_BINS)
        val binSin = FloatArray(HUE_BINS)
        val binSatSum = FloatArray(HUE_BINS)

        for (argb in pixels) {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 245) {
                hasTransparency = true
            }
            if (alpha < 32) continue
            visibleCount++

            val alphaFactor = alpha / 255f
            // Square alpha so opaque logo strokes dominate over faint drop-shadows and translucent pills.
            val opacityWeight = alphaFactor * alphaFactor
            totalOpacityWeight += opacityWeight

            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val delta = maxC - minC
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val lightness = (maxC + minC) * 0.5f
            val hsvSat = if (maxC < 1e-4f) 0f else delta / maxC

            if (lum >= 0.68f && (delta < 0.10f || hsvSat <= 0.22f)) {
                lightAchromaticWeight += opacityWeight
            }

            // Require true RGB chroma spread (delta >= 0.10f) so silver/white bevels with 2-5 bit noise aren't treated as colored hues.
            if (delta < 0.10f || hsvSat < 0.16f || lum < 0.07f || lum > 0.94f) continue

            val hslSat = (delta / (1f - abs(2f * lightness - 1f)).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            val rawHue = when (maxC) {
                r -> 60f * (((g - b) / delta) % 6f)
                g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
            val hue = ((rawHue % 360f) + 360f) % 360f
            val bin = ((hue / (360f / HUE_BINS)).toInt()) % HUE_BINS
            val midToneBoost = 1f - (abs(lightness - 0.5f) * 0.8f).coerceIn(0f, 0.5f)
            val weight = opacityWeight * (0.25f + hslSat * 1.75f) * midToneBoost

            val rad = Math.toRadians(hue.toDouble())
            binWeights[bin] += weight
            binCos[bin] += (cos(rad) * weight).toFloat()
            binSin[bin] += (sin(rad) * weight).toFloat()
            binSatSum[bin] += hslSat * weight
        }

        if (visibleCount == 0 || totalOpacityWeight <= 0f) {
            return neutralPlaceholderColors(darkTheme)
        }

        val isLightLogo = hasTransparency && (lightAchromaticWeight / totalOpacityWeight >= 0.45f)

        var bestBin = -1
        var bestClusterWeight = 0f
        for (i in 0 until HUE_BINS) {
            val prev = (i + HUE_BINS - 1) % HUE_BINS
            val next = (i + 1) % HUE_BINS
            val cluster = binWeights[i] + (binWeights[prev] + binWeights[next]) * 0.35f
            if (cluster > bestClusterWeight) {
                bestClusterWeight = cluster
                bestBin = i
            }
        }

        val totalChromaWeight = binWeights.sum()
        if (bestBin < 0 || totalChromaWeight < totalOpacityWeight * 0.08f) {
            return achromaticLogoBackdrop(darkTheme, isLightLogo)
        }

        val prev = (bestBin + HUE_BINS - 1) % HUE_BINS
        val next = (bestBin + 1) % HUE_BINS
        val sumW = binWeights[bestBin] + binWeights[prev] * 0.5f + binWeights[next] * 0.5f
        val sumCos = binCos[bestBin] + binCos[prev] * 0.5f + binCos[next] * 0.5f
        val sumSin = binSin[bestBin] + binSin[prev] * 0.5f + binSin[next] * 0.5f
        val sumSat = binSatSum[bestBin] + binSatSum[prev] * 0.5f + binSatSum[next] * 0.5f

        val meanHue = ((Math.toDegrees(atan2(sumSin.toDouble(), sumCos.toDouble())).toFloat() % 360f) + 360f) % 360f
        val meanSat = (sumSat / sumW.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)

        return synthesizeGradient(meanHue, meanSat, darkTheme, isLightLogo)
    }

    fun neutralPlaceholderColors(darkTheme: Boolean): LogoBackdropColors =
        achromaticLogoBackdrop(darkTheme = darkTheme, isLightLogo = false)

    /** Used only for text-only monogram cards when no logo image is available. */
    fun fallbackColors(
        seed: String,
        darkTheme: Boolean,
    ): LogoBackdropColors {
        val trimmed = seed.trim()
        if (trimmed.isEmpty()) {
            return neutralPlaceholderColors(darkTheme)
        }
        val hash = trimmed.fold(5381) { acc, ch -> ((acc shl 5) + acc) xor ch.code }
        val hue = ((hash and 0x7FFFFFFF) % 360).toFloat()
        return if (darkTheme) {
            LogoBackdropColors(
                startArgb = hslToArgb(hue, 0.20f, 0.21f),
                endArgb = hslToArgb((hue + 16f) % 360f, 0.18f, 0.14f),
                isPredominantlyLightLogo = false,
            )
        } else {
            LogoBackdropColors(
                startArgb = hslToArgb(hue, 0.24f, 0.92f),
                endArgb = hslToArgb((hue + 16f) % 360f, 0.20f, 0.86f),
                isPredominantlyLightLogo = false,
            )
        }
    }

    private fun achromaticLogoBackdrop(
        darkTheme: Boolean,
        isLightLogo: Boolean,
    ): LogoBackdropColors {
        if (isLightLogo) {
            return if (darkTheme) {
                LogoBackdropColors(
                    startArgb = 0xFF263040.toInt(),
                    endArgb = 0xFF19202C.toInt(),
                    isPredominantlyLightLogo = true,
                )
            } else {
                LogoBackdropColors(
                    startArgb = 0xFF425066.toInt(),
                    endArgb = 0xFF2E394B.toInt(),
                    isPredominantlyLightLogo = true,
                )
            }
        }
        return if (darkTheme) {
            LogoBackdropColors(0xFF232933.toInt(), 0xFF181D25.toInt(), false)
        } else {
            LogoBackdropColors(0xFFEDF1F7.toInt(), 0xFFE2E8F0.toInt(), false)
        }
    }

    private fun synthesizeGradient(
        hue: Float,
        saturation: Float,
        darkTheme: Boolean,
        isLightLogo: Boolean,
    ): LogoBackdropColors {
        val endHue = (hue + 14f) % 360f
        return when {
            darkTheme -> {
                val satStart = (saturation * 0.72f).coerceIn(0.30f, 0.56f)
                val satEnd = (satStart * 0.88f).coerceIn(0.24f, 0.48f)
                LogoBackdropColors(
                    startArgb = hslToArgb(hue, satStart, 0.25f),
                    endArgb = hslToArgb(endHue, satEnd, 0.16f),
                    isPredominantlyLightLogo = isLightLogo,
                )
            }

            isLightLogo -> {
                val satStart = (saturation * 0.65f).coerceIn(0.26f, 0.48f)
                val satEnd = (satStart * 0.88f).coerceIn(0.22f, 0.42f)
                LogoBackdropColors(
                    startArgb = hslToArgb(hue, satStart, 0.36f),
                    endArgb = hslToArgb(endHue, satEnd, 0.25f),
                    isPredominantlyLightLogo = true,
                )
            }

            else -> {
                val satStart = (saturation * 0.75f).coerceIn(0.26f, 0.54f)
                val satEnd = (satStart * 0.85f).coerceIn(0.20f, 0.46f)
                LogoBackdropColors(
                    startArgb = hslToArgb(hue, satStart, 0.91f),
                    endArgb = hslToArgb(endHue, satEnd, 0.84f),
                    isPredominantlyLightLogo = false,
                )
            }
        }
    }

    internal fun hslToArgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c * 0.5f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    internal fun relativeLuminance(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return sqrt(0.299f * r * r + 0.587f * g * g + 0.114f * b * b)
    }
}
