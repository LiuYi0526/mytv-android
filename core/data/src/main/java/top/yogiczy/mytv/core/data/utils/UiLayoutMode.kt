package top.yogiczy.mytv.core.data.utils

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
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

        fun fromValue(value: Int): UiLayoutMode =
            entries.firstOrNull { it.value == value } ?: AUTO

        fun resolveUseMobilePortrait(
            mode: UiLayoutMode,
            sdkInt: Int,
            uiMode: Int,
            hasLeanback: Boolean,
            hasTouchscreen: Boolean,
        ): Boolean {
            if (sdkInt < MIN_MIUIX_SDK_INT) return false
            return when (mode) {
                TV_LANDSCAPE -> false
                MOBILE_PORTRAIT -> true
                AUTO -> {
                    val isTelevision =
                        (uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
                    !isTelevision && !hasLeanback && hasTouchscreen
                }
            }
        }
    }
}

fun Context.shouldUseMobilePortrait(mode: UiLayoutMode): Boolean {
    val pm = packageManager
    return UiLayoutMode.resolveUseMobilePortrait(
        mode = mode,
        sdkInt = Build.VERSION.SDK_INT,
        uiMode = resources.configuration.uiMode,
        hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
        hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
    )
}
