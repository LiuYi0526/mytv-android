package top.yogiczy.mytv.tv.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.LocalPopupState
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.material.PopupManager
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsEpgScreen
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

class EpgHistorySettingsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun defaultsToSevenDaysAndPersistsSelectionInSettingsAndBackups() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val preferences = SP.getInstance(instrumentation.context)
        val key = "EPG_PAST_DAYS"
        val original = preferences.all[key] as? Int
        SP.init(instrumentation.context)
        preferences.edit().remove(key).apply()
        try {
            val settings = SettingsViewModel()
            assertEquals(7, settings.epgPastDays)
            Configs.fromPartial(Globals.json.decodeFromString<Configs.Partial>("{}"))
            assertEquals(7, Configs.epgPastDays)
            compose.setContent {
                MyTvTheme {
                    CompositionLocalProvider(
                        LocalPopupManager provides remember { PopupManager() },
                        LocalPopupState provides remember { mutableStateListOf() },
                    ) {
                        PopupHandleableApplication { SettingsEpgScreen(settingsViewModel = settings) }
                    }
                }
            }

            compose.onNodeWithText("7 天").assertIsDisplayed()
            compose.onNodeWithText("保存往期节目单天数").performTouchInput { click() }
            compose.onNodeWithText("8 天").performTouchInput { click() }
            compose.onNodeWithText("8 天").assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(8, SettingsViewModel().epgPastDays)
                assertEquals(8, Configs.toPartial().epgPastDays)
            }
        } finally {
            preferences.edit().apply {
                if (original == null) remove(key) else putInt(key, original)
            }.apply()
            SP.init(instrumentation.targetContext)
        }
    }
}
