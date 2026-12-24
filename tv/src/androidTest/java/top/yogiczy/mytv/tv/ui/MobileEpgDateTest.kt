package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.mobile.MobileEpgDateRow
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileEpgDateTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 31)
    private val selected = mutableStateOf(today)
    private val width = mutableStateOf(369)
    private val scale = mutableStateOf(1f)
    private val dates = mutableStateOf((-7L..7L).map { today.plusDays(it) })

    private fun showRow() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, scale.value)) {
                MiuixTheme(colors = lightColorScheme()) {
                    Box(Modifier.width(width.value.dp)) {
                        MobileEpgDateRow(dates.value, selected.value, today) { selected.value = it }
                    }
                }
            }
        }
    }

    private fun visibleTiles() = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().let { nodes ->
        // Read all positions on the UI thread in the same frame, excluding prefetched items.
        compose.runOnIdle {
            nodes.filter { it.layoutInfo.isPlaced && it.boundsInRoot.width > 0 }
                .map { Tile(it.id, it.size.width, it.boundsInRoot) }
                .sortedBy { it.boundsInRoot.left }
        }
    }

    private data class Tile(val id: Int, val width: Int, val boundsInRoot: androidx.compose.ui.geometry.Rect)

    private fun checkRow(count: Int, activeIndex: Int): Int {
        val tiles = visibleTiles()
        assertEquals(tiles.toString(), count, tiles.size)
        val tileWidth = tiles.first().width
        tiles.forEach { tile ->
            assertEquals(tileWidth, tile.width)
            assertEquals(tiles.toString(), tileWidth.toFloat(), tile.boundsInRoot.width, 1f)
        }
        val active = compose.onNodeWithContentDescription(
            "${selected.value.monthValue}月${selected.value.dayOfMonth}日，", substring = true,
        ).assertIsSelected().fetchSemanticsNode()
        assertEquals(tiles[activeIndex].id, active.id)
        return tileWidth
    }

    @Test fun fitsOddNumberOfWholeTilesAtDifferentWidthsAndFontScales() {
        showRow()
        checkRow(7, 3)
        compose.runOnIdle { width.value = 320 }
        checkRow(5, 2)
        compose.runOnIdle { width.value = 480 }
        checkRow(9, 4)
        compose.runOnIdle {
            width.value = 369
            scale.value = 1.5f
        }
        checkRow(5, 2)
    }

    @Test fun weekdaysCrossMonthBoundaryAndTapsRecenterUntilTheEnds() {
        showRow()
        compose.onNodeWithContentDescription("12月31日，今日").assertIsSelected()
        compose.onNodeWithContentDescription("12月30日，周三").assertIsDisplayed()
        compose.onNodeWithContentDescription("1月1日，周五").performClick()
        checkRow(7, 3)
        compose.runOnIdle { selected.value = dates.value.last() }
        checkRow(7, 6)
        compose.runOnIdle { selected.value = dates.value.first() }
        checkRow(7, 0)
    }

    @Test fun shortGuideKeepsTileWidthAndTomorrowIsVisibleAtEnd() {
        showRow()
        val width = checkRow(7, 3)
        compose.runOnIdle { dates.value = dates.value.take(9) }
        checkRow(7, 5)
        compose.onNodeWithContentDescription("1月1日，周五").assertIsDisplayed()
        compose.runOnIdle { dates.value = dates.value.takeLast(3) }
        assertEquals(width, checkRow(3, 1))
    }

    @Test fun manualScrollingDoesNotChangeSelectionOrSnapBackToToday() {
        showRow()
        compose.onNodeWithContentDescription("12月31日，今日").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(today, selected.value)
        val tiles = visibleTiles()
        assertEquals(tiles.joinToString { it.boundsInRoot.toString() }, 7, tiles.size)
        assertTrue(tiles.all { it.boundsInRoot.width >= it.width - 1 })
        compose.onNodeWithContentDescription("1月4日，周一").assertIsDisplayed()
    }
}
