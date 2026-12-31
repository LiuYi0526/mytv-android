package top.yogiczy.mytv.tv.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screen.push.ReceiverButton
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

@OptIn(ExperimentalTestApi::class)
class LinkButtonTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun bothDecisionsSupportTapAndRemote() {
        val answers = mutableListOf<Boolean>()
        compose.setContent {
            MyTvTheme {
                Row {
                    ReceiverButton("拒绝") { answers.add(false) }
                    ReceiverButton("允许") { answers.add(true) }
                }
            }
        }
        compose.onNodeWithText("拒绝").performTouchInput { click() }
        compose.onNodeWithText("允许").performTouchInput { click() }
        compose.onNodeWithText("拒绝").requestFocus()
        compose.onRoot().performKeyInput {
            pressKey(Key.DirectionCenter)
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionCenter)
        }
        compose.runOnIdle { assertEquals(listOf(false, true, false, true), answers) }
    }
}
