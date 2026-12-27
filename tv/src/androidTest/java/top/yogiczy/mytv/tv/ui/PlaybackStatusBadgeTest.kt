package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.main.components.PlaybackStatus
import top.yogiczy.mytv.tv.ui.screensold.main.components.PlaybackStatusBadge
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

class PlaybackStatusBadgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun badgeStaysWithinOneRegionOnMobileAndTv() {
        val width = mutableStateOf(710)
        val mobile = mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.size(890.dp, 400.dp).testTag("player")) {
                    PlaybackStatusBadge(
                        PlaybackStatus.TIMESHIFT, true, Modifier.align(Alignment.BottomStart),
                        surfaceSize = IntSize(width.value, 400), mobile = mobile.value,
                    )
                }
            }
        }
        for (phone in listOf(true, false)) {
            compose.runOnIdle { mobile.value = phone }
            val left = compose.onNodeWithTag("player").fetchSemanticsNode().boundsInRoot.left
            fun label() = compose.onNodeWithText("时移").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            compose.runOnIdle { width.value = 710 }
            assertTrue(label().right - left <= 90)
            compose.runOnIdle { width.value = 830 }
            val iconAndGap = if (phone) 19 else 22
            assertTrue(label().left - left - iconAndGap >= 30)
            compose.runOnIdle { width.value = 890 }
            assertTrue(label().left - left - iconAndGap in 1f..40f)
        }
    }

    @Test fun dimsAfterThreeSecondsAndRestartsOnStatusChange() {
        val status = mutableStateOf(PlaybackStatus.REPLAY)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                PlaybackStatusBadge(status.value, true, Modifier.align(Alignment.BottomStart), mobile = true)
            }
        }
        fun checkBrightness(range: ClosedFloatingPointRange<Float>) {
            val pixels = compose.onNodeWithText(status.value.label).captureToImage().toPixelMap()
            val peak = (0 until pixels.width).maxOf { x ->
                (0 until pixels.height).maxOf { y -> pixels[x, y].red }
            }
            assertTrue("Peak brightness $peak outside $range", peak in range)
        }
        compose.mainClock.advanceTimeBy(2_900)
        checkBrightness(0.76f..0.84f)
        compose.mainClock.advanceTimeBy(600)
        checkBrightness(0.61f..0.69f)
        compose.runOnIdle { status.value = PlaybackStatus.TIMESHIFT }
        compose.mainClock.advanceTimeBy(400)
        checkBrightness(0.76f..0.84f)
    }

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
