package top.yogiczy.mytv.core.data.utils

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Point
import android.os.Build
import android.view.KeyEvent
import android.view.Surface
import android.view.WindowManager
import kotlinx.serialization.Serializable

@Serializable
enum class UiLayoutMode(val value: Int, val label: String) {
    AUTO(0, "自动"),
    TV_LANDSCAPE(1, "电视横屏"),
    MOBILE_PORTRAIT(2, "手机竖屏");

    fun next(): UiLayoutMode = when (this) {
        AUTO -> TV_LANDSCAPE
        TV_LANDSCAPE -> MOBILE_PORTRAIT
        MOBILE_PORTRAIT -> AUTO
    }

    companion object {
        const val MIN_MIUIX_SDK_INT = Build.VERSION_CODES.N
        const val MAX_HANDSET_SMALLEST_WIDTH_DP = 600

        private val TV_OR_LARGE_SCREEN_FEATURES = listOf(
            "android.hardware.type.television",
            "android.hardware.hdmi.cec",
            "android.hardware.type.automotive",
            "android.hardware.type.pc",
        )

        fun fromValue(value: Int): UiLayoutMode =
            entries.firstOrNull { it.value == value } ?: AUTO

        fun resolveNaturalScreenSize(widthPx: Int, heightPx: Int, rotation: Int): Pair<Int, Int> {
            val rotatedQuarterTurn = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            return if (rotatedQuarterTurn) heightPx to widthPx else widthPx to heightPx
        }

        fun resolveUseMobilePortrait(
            mode: UiLayoutMode,
            sdkInt: Int,
            uiMode: Int,
            hasLeanback: Boolean,
            hasTouchscreen: Boolean,
            hasTvOrLargeScreenFeature: Boolean = false,
            hasAccelerometer: Boolean = true,
            smallestScreenWidthDp: Int = 0,
            naturalScreenWidthPx: Int = 0,
            naturalScreenHeightPx: Int = 0,
        ): Boolean {
            if (sdkInt < MIN_MIUIX_SDK_INT) return false
            return when (mode) {
                TV_LANDSCAPE -> false
                MOBILE_PORTRAIT -> true
                AUTO -> {
                    val uiModeType = uiMode and Configuration.UI_MODE_TYPE_MASK
                    val isNonHandsetUiMode = uiModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
                        uiModeType == Configuration.UI_MODE_TYPE_CAR ||
                        uiModeType == Configuration.UI_MODE_TYPE_DESK ||
                        uiModeType == Configuration.UI_MODE_TYPE_APPLIANCE ||
                        uiModeType == Configuration.UI_MODE_TYPE_WATCH ||
                        uiModeType == Configuration.UI_MODE_TYPE_VR_HEADSET
                    val isTabletOrLargeScreen = smallestScreenWidthDp >= MAX_HANDSET_SMALLEST_WIDTH_DP
                    val hasNaturalBounds = naturalScreenWidthPx > 0 && naturalScreenHeightPx > 0
                    val isNaturalLandscapeOrSquare =
                        hasNaturalBounds && naturalScreenWidthPx >= naturalScreenHeightPx

                    !isNonHandsetUiMode &&
                        !hasLeanback &&
                        !hasTvOrLargeScreenFeature &&
                        hasTouchscreen &&
                        hasAccelerometer &&
                        !isTabletOrLargeScreen &&
                        !isNaturalLandscapeOrSquare
                }
            }
        }

        internal fun hasTvOrLargeScreenSystemFeature(hasFeature: (String) -> Boolean): Boolean =
            TV_OR_LARGE_SCREEN_FEATURES.any(hasFeature)

        fun isRemoteEscapeTriggerKey(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_GUIDE,
            KeyEvent.KEYCODE_TV,
            KeyEvent.KEYCODE_INFO,
            KeyEvent.KEYCODE_PROG_RED,
            KeyEvent.KEYCODE_PROG_GREEN,
            KeyEvent.KEYCODE_PROG_YELLOW,
            KeyEvent.KEYCODE_PROG_BLUE -> true
            else -> false
        }

        fun isRemoteConfirmKey(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> true
            else -> false
        }

        fun isRemoteDismissKey(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE -> true
            else -> false
        }
    }
}

fun Context.shouldUseMobilePortrait(mode: UiLayoutMode): Boolean {
    val pm = packageManager
    @Suppress("DEPRECATION")
    val display = (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
    val realSize = Point()
    @Suppress("DEPRECATION")
    display?.getRealSize(realSize)
    val (naturalWidthPx, naturalHeightPx) = if (display != null && realSize.x > 0 && realSize.y > 0) {
        UiLayoutMode.resolveNaturalScreenSize(realSize.x, realSize.y, display.rotation)
    } else {
        val dm = resources.displayMetrics
        dm.widthPixels to dm.heightPixels
    }
    return UiLayoutMode.resolveUseMobilePortrait(
        mode = mode,
        sdkInt = Build.VERSION.SDK_INT,
        uiMode = resources.configuration.uiMode,
        hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature("android.software.leanback_only"),
        hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
        hasTvOrLargeScreenFeature = UiLayoutMode.hasTvOrLargeScreenSystemFeature(pm::hasSystemFeature),
        hasAccelerometer = pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER),
        smallestScreenWidthDp = resources.configuration.smallestScreenWidthDp,
        naturalScreenWidthPx = naturalWidthPx,
        naturalScreenHeightPx = naturalHeightPx,
    )
}
