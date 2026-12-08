package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.main.components.PlaybackStatus
import top.yogiczy.mytv.tv.ui.screensold.main.components.PlaybackStatusBadge
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

class PlaybackStatusBadgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun badgeFollowsPlaybackStatusAndVisibility() {
        val status = mutableStateOf<PlaybackStatus?>(null)
        val visible = mutableStateOf(true)
        compose.setContent {
            MyTvTheme {
                Box(Modifier.fillMaxSize()) {
                    PlaybackStatusBadge(status.value, visible.value, Modifier.align(Alignment.BottomStart))
                }
            }
        }

        compose.onNodeWithText("回看").assertDoesNotExist()
        compose.onNodeWithText("时移").assertDoesNotExist()

        compose.runOnIdle { status.value = PlaybackStatus.REPLAY }
        compose.onNodeWithText("回看").assertIsDisplayed()
        compose.runOnIdle { status.value = PlaybackStatus.TIMESHIFT }
        compose.onNodeWithText("回看").assertDoesNotExist()
        compose.onNodeWithText("时移").assertIsDisplayed()

        compose.runOnIdle { visible.value = false }
        compose.onNodeWithText("时移").assertDoesNotExist()
        compose.runOnIdle {
            visible.value = true
            status.value = null
        }
        compose.onNodeWithText("时移").assertDoesNotExist()
    }
}
