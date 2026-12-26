package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.mobile.mobileScrollBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileScrollBarTest {
    @get:Rule val compose = createComposeRule()

    @Test fun draggingVisibleThumbAdvancesThroughContent() {
        assertTrue(dragAtRightEdge(interactive = true) > 0.3f)
    }

    @Test fun indicatorLeavesRightEdgeSwipesToContent() {
        assertTrue(dragAtRightEdge(interactive = false) < 0.01f)
    }

    private fun dragAtRightEdge(interactive: Boolean): Float {
        val state = ScrollState(0)
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Box(
                    Modifier.width(220.dp).height(260.dp).testTag("scroll")
                        .mobileScrollBar(state, topInset = 40.dp, bottomInset = 20.dp, interactive = interactive)
                        .verticalScroll(state),
                ) {
                    Spacer(Modifier.height(2600.dp))
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            // Reveal the thumb and drag down before it fades. A normal downward swipe goes back to the top.
            compose.runOnIdle { state.dispatchRawDelta(32f) }
            compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithTag("scroll").performTouchInput {
                val x = width - 5.dp.toPx()
                swipe(Offset(x, 55.dp.toPx()), Offset(x, 165.dp.toPx()), durationMillis = 300)
            }
            compose.mainClock.advanceTimeBy(400)
            return compose.runOnIdle { state.value.toFloat() / state.maxValue }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
