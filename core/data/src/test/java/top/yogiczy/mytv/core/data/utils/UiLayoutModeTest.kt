package top.yogiczy.mytv.core.data.utils

import android.content.res.Configuration
import android.os.Build
import android.view.KeyEvent
import android.view.Surface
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

    @Test
    fun nonLeanbackAospTvBoxesAndTabletsStayOnTvLandscapeWhileRotatedPhonesStayMobile() {
        // Real smartphone held horizontally at launch (2670x1200 at ROTATION_90 -> natural 1200x2670)
        val (phoneNatW, phoneNatH) = UiLayoutMode.resolveNaturalScreenSize(2670, 1200, Surface.ROTATION_90)
        assertEquals(1200 to 2670, phoneNatW to phoneNatH)
        assertTrue(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
                hasAccelerometer = true,
                smallestScreenWidthDp = 369,
                naturalScreenWidthPx = phoneNatW,
                naturalScreenHeightPx = phoneNatH,
            )
        )

        // Non-Leanback AOSP TV box with touchscreen permission XML (1920x1080 natural landscape at ROTATION_0)
        val (boxNatW, boxNatH) = UiLayoutMode.resolveNaturalScreenSize(1920, 1080, Surface.ROTATION_0)
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.R,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
                hasAccelerometer = true,
                smallestScreenWidthDp = 540,
                naturalScreenWidthPx = boxNatW,
                naturalScreenHeightPx = boxNatH,
            )
        )

        // Box lacking accelerometer sensor even if resolution were portrait
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.R,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
                hasAccelerometer = false,
                smallestScreenWidthDp = 360,
                naturalScreenWidthPx = 1080,
                naturalScreenHeightPx = 1920,
            )
        )

        // Box declaring HDMI-CEC or television hardware feature without Leanback
        assertTrue(UiLayoutMode.hasTvOrLargeScreenSystemFeature { it == "android.hardware.hdmi.cec" })
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.R,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
                hasTvOrLargeScreenFeature = true,
                hasAccelerometer = true,
                smallestScreenWidthDp = 360,
                naturalScreenWidthPx = 1080,
                naturalScreenHeightPx = 1920,
            )
        )

        // Large-screen tablet (sw >= 600dp) defaults to landscape layout
        assertFalse(
            UiLayoutMode.resolveUseMobilePortrait(
                mode = UiLayoutMode.AUTO,
                sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
                uiMode = Configuration.UI_MODE_TYPE_NORMAL,
                hasLeanback = false,
                hasTouchscreen = true,
                hasAccelerometer = true,
                smallestScreenWidthDp = 720,
                naturalScreenWidthPx = 1600,
                naturalScreenHeightPx = 2560,
            )
        )
    }

    @Test
    fun remoteEscapeKeysMatchDpadAndMenuWithoutFalseTriggeringOnPhoneButtons() {
        for (key in listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_CHANNEL_DOWN,
        )) {
            assertTrue("Expected trigger key: $key", UiLayoutMode.isRemoteEscapeTriggerKey(key))
        }

        for (nonTrigger in listOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        )) {
            assertFalse("Must not false-trigger on phone/IME key: $nonTrigger", UiLayoutMode.isRemoteEscapeTriggerKey(nonTrigger))
        }

        assertTrue(UiLayoutMode.isRemoteConfirmKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(UiLayoutMode.isRemoteConfirmKey(KeyEvent.KEYCODE_ENTER))
        assertTrue(UiLayoutMode.isRemoteDismissKey(KeyEvent.KEYCODE_BACK))
        assertTrue(UiLayoutMode.isRemoteDismissKey(KeyEvent.KEYCODE_ESCAPE))
    }
}
