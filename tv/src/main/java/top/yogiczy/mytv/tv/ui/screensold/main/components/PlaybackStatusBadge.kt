package top.yogiczy.mytv.tv.ui.screensold.main.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import kotlinx.coroutines.delay
import top.yogiczy.mytv.tv.ui.rememberChildPadding

@Composable
internal fun PlaybackStatusBadge(
    status: PlaybackStatus?,
    visible: Boolean,
    modifier: Modifier = Modifier,
    surfaceSize: IntSize = IntSize.Zero,
    mobile: Boolean = false,
) {
    val padding = rememberChildPadding()
    val start = if (mobile) 14.dp else padding.start
    val bottom = if (mobile) 12.dp else padding.bottom
    Crossfade(
        targetState = status.takeIf { visible },
        animationSpec = tween(180),
        label = "PlaybackStatus",
        modifier = modifier.layout { measurable, constraints ->
            val badge = measurable.measure(constraints)
            val gap = 6.dp.roundToPx()
            val x = badgeInset(constraints.maxWidth, surfaceSize.width, badge.width, start.roundToPx(), gap)
            val y = badgeInset(constraints.maxHeight, surfaceSize.height, badge.height, bottom.roundToPx(), gap)
            layout(badge.width + x, badge.height + y) { badge.placeRelative(x, 0) }
        },
    ) { current ->
        if (current == null) return@Crossfade
        val opacity = remember { Animatable(0.8f) }
        LaunchedEffect(current) {
            delay(3_000)
            opacity.animateTo(0.65f, tween(350))
        }
        val icon = when (current) {
            PlaybackStatus.REPLAY -> Icons.Outlined.Replay
            PlaybackStatus.TIMESHIFT -> Icons.Outlined.Schedule
        }
        val shadowColor = Color.Black.copy(alpha = 0.7f)
        val pixel = with(LocalDensity.current) { 1.dp.toPx() }
        Row(
            modifier = Modifier.graphicsLayer { alpha = opacity.value },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(if (mobile) 16.dp else 19.dp)) {
                Icon(icon, null, Modifier.offset(y = 1.dp), tint = shadowColor)
                Icon(icon, null, tint = Color.White)
            }
            BasicText(
                text = current.label,
                style = TextStyle(
                    color = Color.White,
                    fontSize = if (mobile) 13.sp else 16.sp,
                    lineHeight = if (mobile) 18.sp else 22.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = Shadow(shadowColor, Offset(0f, pixel), 2 * pixel),
                ),
            )
        }
    }
}

// 黑边能完整容纳角标时优先利用黑边，否则让图标和文字一起落在画面内。
private fun badgeInset(viewport: Int, surface: Int, badge: Int, inset: Int, gap: Int): Int {
    val bar = if (surface > 0) ((viewport - surface) / 2).coerceAtLeast(0) else 0
    val offset = if (bar >= badge + 2 * gap) minOf(inset, (bar - badge) / 2) else bar + inset
    return offset.coerceIn(0, viewport - badge)
}
