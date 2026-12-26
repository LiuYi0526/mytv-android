package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.mobile.MobileGlassBottomSheet
import top.yogiczy.mytv.tv.ui.mobile.mobileScrollBar
import top.yogiczy.mytv.tv.ui.mobile.mobileSheetScroll
import top.yukonga.miuix.kmp.basic.Scaffold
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

    @Test fun sheetKeepsScrollbarOutsideCardsAndAlignsPinnedSearch() {
        val state = ScrollState(0)
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    MobileGlassBottomSheet(
                        show = true,
                        title = "播放信息",
                        onDismissRequest = {},
                        headerBottomContent = {
                            Box(Modifier.fillMaxWidth().height(40.dp).testTag("search"))
                        },
                    ) { padding ->
                        Box(
                            Modifier.fillMaxWidth().height(260.dp).testTag("viewport")
                                .mobileSheetScroll(state, padding),
                        ) {
                            Box(Modifier.fillMaxWidth().height(900.dp).testTag("card"))
                        }
                    }
                }
            }
        }
        val viewport = compose.onNodeWithTag("viewport").getUnclippedBoundsInRoot()
        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val search = compose.onNodeWithTag("search").getUnclippedBoundsInRoot()
        assertTrue(card.left - viewport.left >= 11.dp && viewport.right - card.right >= 11.dp)
        assertTrue(search.left == card.left && search.right == card.right)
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
