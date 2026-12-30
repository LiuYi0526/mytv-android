package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MobileBackButton(
    onClick: () -> Unit,
    label: String = "返回",
    glassHeader: Boolean = false,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    frameProgress: () -> Float = { 0f },
) {
    val glyph: @Composable () -> Unit = {
        Icon(MiuixBackChevronIcon, label, modifier = Modifier.size(24.dp), tint = tint)
    }
    if (glassHeader) {
        GlassIconButton(onClick = onClick) { glyph() }
    } else {
        // Keep the fallback frame in the draw phase, including when blur is disabled.
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(44.dp).drawBehind {
                val progress = frameProgress().coerceIn(0f, 1f)
                if (progress > 0f) {
                    val stroke = 0.8.dp.toPx()
                    drawCircle(tint.copy(alpha = 0.09f * progress))
                    drawCircle(tint.copy(alpha = 0.12f * progress), size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
                }
            },
        ) { glyph() }
    }
}

private val MiuixBackChevronIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MiuixBackChevron",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        autoMirror = true,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(16f, 3f)
            lineTo(7f, 12f)
            lineTo(16f, 21f)
        }
    }.build()
}
