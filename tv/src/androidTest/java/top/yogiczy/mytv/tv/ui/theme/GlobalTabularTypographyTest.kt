package top.yogiczy.mytv.tv.ui.theme

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.designsystem.theme.TABULAR_FIGURES_FEATURE
import top.yogiczy.mytv.tv.ui.mobile.tabularMiuixTextStyles

@RunWith(AndroidJUnit4::class)
class GlobalTabularTypographyTest {

    @Test
    fun tvTypography_allSlotsEnableTabularFigures() {
        val slots = listOf(
            "displayLarge" to Typography.displayLarge,
            "displayMedium" to Typography.displayMedium,
            "displaySmall" to Typography.displaySmall,
            "headlineLarge" to Typography.headlineLarge,
            "headlineMedium" to Typography.headlineMedium,
            "headlineSmall" to Typography.headlineSmall,
            "titleLarge" to Typography.titleLarge,
            "titleMedium" to Typography.titleMedium,
            "titleSmall" to Typography.titleSmall,
            "labelLarge" to Typography.labelLarge,
            "labelMedium" to Typography.labelMedium,
            "labelSmall" to Typography.labelSmall,
            "bodyLarge" to Typography.bodyLarge,
            "bodyMedium" to Typography.bodyMedium,
            "bodySmall" to Typography.bodySmall,
        )
        for ((name, style) in slots) {
            assertEquals("$name should enable tnum", TABULAR_FIGURES_FEATURE, style.fontFeatureSettings)
        }
    }

    @Test
    fun mobileMiuixTextStyles_allFourteenSlotsEnableTabularFigures() {
        val styles = tabularMiuixTextStyles()
        val slots = listOf(
            "main" to styles.main,
            "paragraph" to styles.paragraph,
            "body1" to styles.body1,
            "body2" to styles.body2,
            "button" to styles.button,
            "footnote1" to styles.footnote1,
            "footnote2" to styles.footnote2,
            "headline1" to styles.headline1,
            "headline2" to styles.headline2,
            "subtitle" to styles.subtitle,
            "title1" to styles.title1,
            "title2" to styles.title2,
            "title3" to styles.title3,
            "title4" to styles.title4,
        )
        for ((name, style) in slots) {
            assertTrue(
                "$name should contain tnum (got ${style.fontFeatureSettings})",
                style.fontFeatureSettings?.contains(TABULAR_FIGURES_FEATURE) == true,
            )
        }
    }
}
