package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.graphics.luminance
import kotlin.math.roundToInt

private val OuterCapsuleShape = RoundedCornerShape(percent = 50)
private val InnerPillShape = RoundedCornerShape(percent = 50)

@Composable
internal fun MobileGlassNavigationBar(
    items: List<NavigationItem>,
    selected: Int,
    backdropLayer: GraphicsLayer?,
    blurEnabled: Boolean,
    backdropOriginInRoot: Offset,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val darkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    var barOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var barWidthPx by remember { mutableStateOf(0) }
    var barHeightPx by remember { mutableStateOf(0) }

    val supportsRealtimeBlur = blurEnabled && backdropLayer != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurRadiusPx = with(density) { 26.dp.toPx() }
    val blurOverscanDp = 32.dp
    val blurOverscanPx = with(density) { blurOverscanDp.toPx() }

    val animatedIndex by animateFloatAsState(
        targetValue = selected.coerceIn(0, items.lastIndex).toFloat(),
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "glassNavIndicator",
    )

    val glassOverlayBrush = remember(darkTheme, supportsRealtimeBlur) {
        if (darkTheme) {
            val topAlpha = if (supportsRealtimeBlur) 0.56f else 1f
            val bottomAlpha = if (supportsRealtimeBlur) 0.66f else 1f
            Brush.verticalGradient(
                listOf(
                    Color(0xFF2A2D35).copy(alpha = topAlpha),
                    Color(0xFF1A1C22).copy(alpha = bottomAlpha),
                ),
            )
        } else {
            val topAlpha = if (supportsRealtimeBlur) 0.66f else 1f
            val bottomAlpha = if (supportsRealtimeBlur) 0.76f else 1f
            Brush.verticalGradient(
                listOf(
                    Color(0xFFFFFFFF).copy(alpha = topAlpha),
                    Color(0xFFEEF1F6).copy(alpha = bottomAlpha),
                ),
            )
        }
    }

    val glassBorderBrush = remember(darkTheme) {
        if (darkTheme) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.14f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    Color.Black.copy(alpha = 0.07f),
                    Color.Black.copy(alpha = 0.10f),
                ),
            )
        }
    }

    val activePillColor = if (darkTheme) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    val selectedContentColor = if (darkTheme) Color.White else Color(0xFF111318)
    val unselectedContentColor = if (darkTheme) {
        Color.White.copy(alpha = 0.72f)
    } else {
        Color(0xFF111318).copy(alpha = 0.64f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 26.dp)
            .padding(bottom = 4.dp)
            .height(60.dp)
            .onGloballyPositioned { coords ->
                barOriginInRoot = coords.positionInRoot()
                barWidthPx = coords.size.width
                barHeightPx = coords.size.height
            }
            .clip(OuterCapsuleShape)
            .border(width = 0.8.dp, brush = glassBorderBrush, shape = OuterCapsuleShape),
    ) {
        // Real-time GPU blurred backdrop (Android 12+ / HyperOS)
        if (supportsRealtimeBlur && barWidthPx > 0 && barHeightPx > 0) {
            val overscanWidthDp = with(density) { barWidthPx.toDp() + blurOverscanDp * 2 }
            val overscanHeightDp = with(density) { barHeightPx.toDp() + blurOverscanDp * 2 }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(overscanWidthDp, overscanHeightDp)
                    .graphicsLayer {
                        renderEffect = BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp)
                    }
                    .drawWithContent {
                        val dx = backdropOriginInRoot.x - barOriginInRoot.x + blurOverscanPx
                        val dy = backdropOriginInRoot.y - barOriginInRoot.y + blurOverscanPx
                        translate(left = dx, top = dy) {
                            drawLayer(backdropLayer)
                        }
                    },
            )
        }

        // Translucent frosted glass tint layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glassOverlayBrush),
        )

        // Sliding inner highlight pill + evenly spaced items
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            val itemWidth = maxWidth / items.size
            val indicatorOffsetPx = with(density) { (itemWidth * animatedIndex).toPx().roundToInt() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorOffsetPx, 0) }
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(InnerPillShape)
                    .background(activePillColor),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == selected
                    val contentColor = if (isSelected) selectedContentColor else unselectedContentColor
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(InnerPillShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onClick(index) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
