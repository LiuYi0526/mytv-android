package top.yogiczy.mytv.core.data.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MobilePlayerGestureMathTest {

    @Test
    fun classifySensorDegreesUsesDeadbandHysteresis() {
        assertEquals(DeviceTilt.PORTRAIT, classifySensorDegrees(0, null))
        assertEquals(DeviceTilt.PORTRAIT, classifySensorDegrees(350, null))
        assertEquals(DeviceTilt.LANDSCAPE, classifySensorDegrees(90, DeviceTilt.PORTRAIT))
        assertEquals(DeviceTilt.LANDSCAPE, classifySensorDegrees(270, DeviceTilt.PORTRAIT))
        assertEquals(DeviceTilt.PORTRAIT, classifySensorDegrees(45, DeviceTilt.PORTRAIT))
        assertEquals(DeviceTilt.LANDSCAPE, classifySensorDegrees(45, DeviceTilt.LANDSCAPE))
        assertEquals(DeviceTilt.LANDSCAPE, classifySensorDegrees(180, DeviceTilt.LANDSCAPE))
        assertEquals(DeviceTilt.PORTRAIT, classifySensorDegrees(-1, DeviceTilt.PORTRAIT))
    }

    @Test
    fun resolveAutoFullscreenRespectsManualOverrideAndTransitions() {
        assertNull(
            resolveAutoFullscreenTarget(
                previousTilt = DeviceTilt.PORTRAIT,
                newTilt = DeviceTilt.PORTRAIT,
                currentFullscreen = true,
                autoRotateAllowed = true,
            )
        )
        assertEquals(
            true,
            resolveAutoFullscreenTarget(
                previousTilt = DeviceTilt.PORTRAIT,
                newTilt = DeviceTilt.LANDSCAPE,
                currentFullscreen = false,
                autoRotateAllowed = true,
            )
        )
        assertEquals(
            false,
            resolveAutoFullscreenTarget(
                previousTilt = DeviceTilt.LANDSCAPE,
                newTilt = DeviceTilt.PORTRAIT,
                currentFullscreen = true,
                autoRotateAllowed = true,
            )
        )
        assertNull(
            resolveAutoFullscreenTarget(
                previousTilt = DeviceTilt.PORTRAIT,
                newTilt = DeviceTilt.LANDSCAPE,
                currentFullscreen = false,
                autoRotateAllowed = false,
            )
        )
    }

    @Test
    fun gestureSafeZoneAndAxisLockGateHorizontalSwipeByOption() {
        assertFalse(isInGestureSafeZone(x = 10f, y = 200f, width = 1080f, height = 608f, edgeInsetPx = 48f))
        assertTrue(isInGestureSafeZone(x = 120f, y = 200f, width = 1080f, height = 608f, edgeInsetPx = 48f))

        assertEquals(
            PlayerDragAxis.VERTICAL_BRIGHTNESS,
            lockPlayerDragAxis(startX = 200f, width = 1000f, totalDx = 4f, totalDy = -40f, touchSlop = 16f, seekEnabled = false),
        )
        assertEquals(
            PlayerDragAxis.VERTICAL_VOLUME,
            lockPlayerDragAxis(startX = 800f, width = 1000f, totalDx = 4f, totalDy = 40f, touchSlop = 16f, seekEnabled = false),
        )
        // Default OFF: horizontal swipe returns null to avoid accidental seeking
        assertNull(
            lockPlayerDragAxis(startX = 500f, width = 1000f, totalDx = 80f, totalDy = 5f, touchSlop = 16f, seekEnabled = false),
        )
        // Option ON + seekable stream: horizontal swipe locks onto seek
        assertEquals(
            PlayerDragAxis.HORIZONTAL_SEEK,
            lockPlayerDragAxis(startX = 500f, width = 1000f, totalDx = 80f, totalDy = 5f, touchSlop = 16f, seekEnabled = true),
        )
    }

    @Test
    fun verticalLevelAndHorizontalSeekClampProperly() {
        val brighter = computeVerticalLevelFraction(
            startFraction = 0.5f,
            totalDyPx = -180f,
            containerHeightPx = 500f,
            minFraction = 0.01f,
            maxFraction = 1f,
        )
        assertEquals(1.0f, brighter, 0.001f)

        val dimmer = computeVerticalLevelFraction(
            startFraction = 0.2f,
            totalDyPx = 360f,
            containerHeightPx = 500f,
            minFraction = 0.01f,
            maxFraction = 1f,
        )
        assertEquals(0.01f, dimmer, 0.001f)

        val seekTarget = computeHorizontalSeekTargetMs(
            startPositionMs = 60_000L,
            totalDxPx = 500f,
            containerWidthPx = 1_000f,
            rangeStartMs = 0L,
            maxSeekableEndMs = 3_600_000L,
        )
        assertEquals(150_000L, seekTarget)
    }
}
