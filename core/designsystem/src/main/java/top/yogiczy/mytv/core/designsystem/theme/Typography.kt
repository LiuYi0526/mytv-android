package top.yogiczy.mytv.core.designsystem.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import top.yogiczy.mytv.core.designsystem.R

const val TABULAR_FIGURES_FEATURE = "tnum"

val HarmonyOSSans = FontFamily(
    Font(R.font.harmonyos_sans_black, FontWeight.Black),
    Font(R.font.harmonyos_sans_bold, FontWeight.Bold),
    Font(R.font.harmonyos_sans_light, FontWeight.Light),
    Font(R.font.harmonyos_sans_medium, FontWeight.Medium),
    Font(R.font.harmonyos_sans_regular, FontWeight.Normal),
    Font(R.font.harmonyos_sans_thin, FontWeight.Thin),
)

fun mergeFontFeatureSettings(
    existing: String?,
    feature: String = TABULAR_FIGURES_FEATURE,
): String {
    val normalizedFeature = feature.trim()
    if (normalizedFeature.isEmpty()) return existing?.trim().orEmpty()
    val current = existing?.trim().orEmpty()
    if (current.isEmpty()) return normalizedFeature
    val tokens = current.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.any { it.equals(normalizedFeature, ignoreCase = true) }) {
        return tokens.joinToString(", ")
    }
    return (tokens + normalizedFeature).joinToString(", ")
}

fun TextStyle.withTabularFigures(): TextStyle {
    val merged = mergeFontFeatureSettings(fontFeatureSettings, TABULAR_FIGURES_FEATURE)
    return if (fontFeatureSettings == merged) this else copy(fontFeatureSettings = merged)
}
