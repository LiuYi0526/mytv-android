package top.yogiczy.mytv.core.designsystem.theme

import androidx.compose.ui.text.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TabularTypographyTest {

    @Test
    fun mergeFontFeatureSettings_addsTnumAndPreservesExistingFeatures() {
        assertEquals("tnum", mergeFontFeatureSettings(null))
        assertEquals("tnum", mergeFontFeatureSettings("   "))
        assertEquals("tnum", mergeFontFeatureSettings("tnum"))
        assertEquals("TNUM", mergeFontFeatureSettings("TNUM"))
        assertEquals("liga, tnum", mergeFontFeatureSettings("liga"))
        assertEquals("liga, calt, tnum", mergeFontFeatureSettings("liga, calt, tnum"))
    }

    @Test
    fun withTabularFigures_enablesTnumAndIsIdempotent() {
        val plain = TextStyle()
        val tabular = plain.withTabularFigures()
        assertEquals(TABULAR_FIGURES_FEATURE, tabular.fontFeatureSettings)
        assertSame(tabular, tabular.withTabularFigures())
    }
}
