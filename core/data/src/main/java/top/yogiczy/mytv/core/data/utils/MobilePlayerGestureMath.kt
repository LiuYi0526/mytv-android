package top.yogiczy.mytv.core.data.utils

import kotlin.math.abs
import kotlin.math.roundToLong

enum class DeviceTilt {
    PORTRAIT,
    LANDSCAPE,
}

enum class PlayerDragAxis {
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME,
    HORIZONTAL_SEEK,
}

/**
 * Maps raw [android.view.OrientationEventListener] degrees (`0..359`, or `-1` when unknown)
 * into [DeviceTilt] with deadband hysteresis so diagonal holding never flickers.
 */
fun classifySensorDegrees(degrees: Int, previous: DeviceTilt? = null): DeviceTilt? {
    if (degrees < 0) return previous
    val normalized = ((degrees % 360) + 360) % 360
    return when {
        normalized <= 25 || normalized >= 335 -> DeviceTilt.PORTRAIT
        normalized in 65..115 || normalized in 245..295 -> DeviceTilt.LANDSCAPE
        else -> previous
    }
}

/**
 * Decides whether physical device rotation should switch fullscreen state.
 *
 * Reacting only on [DeviceTilt] transitions ensures manual fullscreen/exit button taps
 * are never immediately reverted while holding the phone in the same posture, yet tilting
 * into the opposite posture and back still transitions naturally.
 */
fun resolveAutoFullscreenTarget(
    previousTilt: DeviceTilt?,
    newTilt: DeviceTilt?,
    currentFullscreen: Boolean,
    autoRotateAllowed: Boolean,
): Boolean? {
    if (!autoRotateAllowed || newTilt == null) return null
    if (previousTilt == null) {
        return if (newTilt == DeviceTilt.LANDSCAPE && !currentFullscreen) true else null
    }
    if (previousTilt == newTilt) return null
    return when (newTilt) {
        DeviceTilt.LANDSCAPE -> if (!currentFullscreen) true else null
        DeviceTilt.PORTRAIT -> if (currentFullscreen) false else null
    }
}

/**
 * Excludes outer system gesture zones (back-swipe on left/right, status/home gesture on top/bottom)
 * so system navigation swipes do not accidentally change brightness, volume, or seek position.
 */
fun isInGestureSafeZone(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    edgeInsetPx: Float,
): Boolean {
    if (width <= edgeInsetPx * 2f || height <= edgeInsetPx * 2f) return false
    return x >= edgeInsetPx &&
        x <= width - edgeInsetPx &&
        y >= edgeInsetPx &&
        y <= height - edgeInsetPx
}

fun lockPlayerDragAxis(
    startX: Float,
    width: Float,
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float,
    seekEnabled: Boolean,
): PlayerDragAxis? {
    val absDx = abs(totalDx)
    val absDy = abs(totalDy)
    if (absDx <= touchSlop && absDy <= touchSlop) return null
    return when {
        absDx > absDy * 1.15f -> if (seekEnabled) PlayerDragAxis.HORIZONTAL_SEEK else null
        absDy > absDx * 1.15f -> {
            if (startX < width * 0.5f) PlayerDragAxis.VERTICAL_BRIGHTNESS
            else PlayerDragAxis.VERTICAL_VOLUME
        }
        else -> null
    }
}

fun computeVerticalLevelFraction(
    startFraction: Float,
    totalDyPx: Float,
    containerHeightPx: Float,
    minFraction: Float = 0f,
    maxFraction: Float = 1f,
): Float {
    val effectiveSpan = (containerHeightPx * 0.72f).coerceAtLeast(1f)
    val delta = -totalDyPx / effectiveSpan
    return (startFraction + delta).coerceIn(minFraction, maxFraction)
}

fun computeHorizontalSeekTargetMs(
    startPositionMs: Long,
    totalDxPx: Float,
    containerWidthPx: Float,
    rangeStartMs: Long,
    maxSeekableEndMs: Long,
): Long {
    if (maxSeekableEndMs <= rangeStartMs) return rangeStartMs
    val fullRangeMs = (maxSeekableEndMs - rangeStartMs).coerceAtLeast(1L)
    val fullSwipeSpanMs = minOf(fullRangeMs, 180_000L).coerceAtLeast(minOf(fullRangeMs, 30_000L))
    val deltaMs = ((totalDxPx / containerWidthPx.coerceAtLeast(1f)) * fullSwipeSpanMs.toFloat()).roundToLong()
    return (startPositionMs + deltaMs).coerceIn(rangeStartMs, maxSeekableEndMs)
}
