package top.yogiczy.mytv.core.data.utils

import android.content.res.Configuration
import android.os.Build
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLayoutModeTest {

    @Test
    fun autoModeSelectsMobilePortraitOnlyOnApi24PlusTouchNonTvDevices() {
        // Normal phone (API 34, UI_MODE_TYPE_NORMAL, no leanback, touchscreen)
        assertTrue(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
            )
        )

        // Android TV (UI_MODE_TYPE_TELEVISION) stays on TV landscape
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                uiMode = Configuration.UI_MODE_TYPE_TELEVISION,
                hasLeanback = true,
                hasTouchscreen = false,
            )
        )

        // TV box declaring Leanback even with emulated touch stays on TV landscape
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.R,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = true,
                hasTouchscreen = true,
            )
        )

        // Non-touch HDMI stick without Leanback stays on TV landscape
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.R,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = false,
            )
        )
    }

    @Test
    fun explicitModesOverrideAutoExceptBelowApi24() {
        // Phone user explicitly picks TV landscape
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.TV_LANDSCAPE,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
            )
        )

        // API 24+ box forced into mobile portrait
        assertTrue(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.MOBILE_PORTRAIT,
                sdkInt = Build.VERSION_CODES.N,
                uiMode = Configuration.UI_MODE_TYPE_TELEVISION,
                hasLeanback = true,
                hasTouchscreen = false,
            )
        )

        // API 23 (Android 6.0) never loads Miuix even if MOBILE_PORTRAIT is stored
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.MOBILE_PORTRAIT,
                sdkInt = Build.VERSION_CODES.M,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
            )
        )
    }

    @Test
    fun fromValueAndCycleAndJsonRoundTripAreStable() {
        assertEquals(UiLayoutMode.AUTO, UiLayoutMode.fromValue(0))
        assertEquals(UiLayoutMode.TV_LANDSCAPE, UiLayoutMode.fromValue(1))
        assertEquals(UiLayoutMode.MOBILE_PORTRAIT, UiLayoutMode.fromValue(2))
        assertEquals(UiLayoutMode.AUTO, UiLayoutMode.fromValue(99))

        assertEquals(UiLayoutMode.TV_LANDSCAPE, UiLayoutMode.AUTO.next())
        assertEquals(UiLayoutMode.MOBILE_PORTRAIT, UiLayoutMode.TV_LANDSCAPE.next())
        assertEquals(UiLayoutMode.AUTO, UiLayoutMode.MOBILE_PORTRAIT.next())

        val encoded = Json.encodeToString(UiLayoutMode.MOBILE_PORTRAIT)
        assertEquals(UiLayoutMode.MOBILE_PORTRAIT, Json.decodeFromString<UiLayoutMode>(encoded))
    }
}
