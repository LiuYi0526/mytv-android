package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.mobile.MobileGlassNavigationBar
import top.yogiczy.mytv.tv.ui.mobile.MobileSheetOptionRow
import top.yogiczy.mytv.tv.ui.mobile.mobileOverScroll
import top.yogiczy.mytv.tv.ui.mobile.mobileScrollBar
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileMiuixPolishTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectingRadioRowUpdatesSelectionOnce() {
        val selected = mutableStateOf(0)
        var clicks = 0
        compose.setContent {
            MiuixTheme {
                Column {
                    repeat(2) { index ->
                        MobileSheetOptionRow("选项 $index", selected.value == index) {
                            selected.value = index
                            clicks++
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("选项 0").assertIsSelected()
        compose.onNodeWithText("选项 1").performClick().assertIsSelected()
        compose.onNodeWithText("选项 0").assertIsNotSelected()
        assertEquals(1, clicks)
    }

    @Test fun legacyNavigationFollowsAppThemeWithoutBackdrop() {
        val dark = mutableStateOf(true)
        val blur = mutableStateOf(false)
        var selected = -1
        compose.setContent {
            MiuixTheme(colors = if (dark.value) darkColorScheme() else lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.Magenta).testTag("screen")) {
                    MobileGlassNavigationBar(
                        items = listOf(NavigationItem("设置", Icons.Outlined.Settings)),
                        selected = 0,
                        backdropLayer = null,
                        blurEnabled = blur.value,
                        backdropOriginInRoot = Offset.Zero,
                        onClick = { selected = it },
                        modifier = Modifier.testTag("nav"),
                    )
                }
            }
        }
        fun luminance(): Float {
            val bounds = compose.onNodeWithTag("nav").getUnclippedBoundsInRoot()
            val pixels = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
            val x = with(compose.density) { ((bounds.left + bounds.right) / 2).toPx().toInt() }
            // Away from the icon and border, within the capsule.
            val y = with(compose.density) { (bounds.top + 8.dp).toPx().toInt() }
            return pixels[x, y].luminance()
        }
        assertTrue(luminance() < .15f)
        compose.runOnIdle { dark.value = false }
        assertTrue(luminance() > .65f)
        compose.runOnIdle { blur.value = true }
        // Unsupported/missing backdrop keeps an opaque, readable fallback.
        assertTrue(luminance() > .65f)
        compose.onNodeWithText("设置").performClick()
        assertEquals(0, selected)
    }

    @Test fun reboundReturnsToTopAndListStillScrolls() {
        lateinit var state: androidx.compose.foundation.lazy.LazyListState
        compose.setContent {
            MiuixTheme {
                state = rememberLazyListState()
                LazyColumn(
                    state = state,
                    overscrollEffect = null,
                    modifier = Modifier.width(260.dp).height(320.dp).testTag("list")
                        .mobileScrollBar(state).mobileOverScroll(),
                ) {
                    items(40) { Text("频道 $it", Modifier.height(60.dp)) }
                }
            }
        }
        val initial = compose.onNodeWithText("频道 0").getUnclippedBoundsInRoot()
        compose.onNodeWithTag("list").performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertEquals(initial.top.value, compose.onNodeWithText("频道 0").getUnclippedBoundsInRoot().top.value, 1f)
        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0)
    }
}
