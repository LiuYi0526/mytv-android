package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.tv.ui.material.CircularProgressIndicator
import top.yogiczy.mytv.tv.ui.material.SnackbarData
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.material.SnackbarUIState
import top.yogiczy.mytv.tv.ui.material.rememberSnackbarUIState
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val CapsuleShape = RoundedCornerShape(22.dp)

@Composable
internal fun MobileSnackbarUI(
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
    state: SnackbarUIState = rememberSnackbarUIState(),
) {
    val currentData by rememberUpdatedState(state.currentData)
    val visible by rememberUpdatedState(state.visible)
    if (state.isSuppressed) return

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.stackedMessages.forEach { data ->
                key(data.id) {
                    MobileSnackbarCapsule(data = data, darkTheme = darkTheme)
                }
            }
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { -it / 2 },
                    animationSpec = tween(durationMillis = 220),
                ) + fadeIn(animationSpec = tween(durationMillis = 180)),
                exit = slideOutVertically(
                    targetOffsetY = { -it / 2 },
                    animationSpec = tween(durationMillis = 180),
                ) + fadeOut(animationSpec = tween(durationMillis = 140)),
            ) {
                MobileSnackbarCapsule(data = currentData, darkTheme = darkTheme)
            }
        }
    }
}

@Composable
private fun MobileSnackbarCapsule(
    data: SnackbarData,
    darkTheme: Boolean,
) {
    val primary = MiuixTheme.colorScheme.primary
    val isError = data.type == SnackbarType.ERROR

    val containerColor = when {
        isError && darkTheme -> Color(0xF23E1B1E)
        isError -> Color(0xFAFFF1F1)
        darkTheme -> Color(0xF225272C)
        else -> Color(0xFAFFFFFF)
    }
    val contentColor = when {
        isError && darkTheme -> Color(0xFFFFB4AB)
        isError -> Color(0xFFC62828)
        else -> MiuixTheme.colorScheme.onSurface
    }
    val accentColor = when {
        isError -> contentColor
        else -> primary
    }
    val borderColor = when {
        isError -> accentColor.copy(alpha = 0.28f)
        darkTheme -> Color.White.copy(alpha = 0.12f)
        else -> Color.Black.copy(alpha = 0.08f)
    }

    Box(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .shadow(
                elevation = 10.dp,
                shape = CapsuleShape,
                ambientColor = Color.Black.copy(alpha = if (darkTheme) 0.36f else 0.14f),
                spotColor = Color.Black.copy(alpha = if (darkTheme) 0.42f else 0.18f),
            )
            .clip(CapsuleShape)
            .background(containerColor, CapsuleShape)
            .border(width = 0.6.dp, color = borderColor, shape = CapsuleShape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MobileSnackbarIndicator(
                show = data.showLeadingIcon,
                loading = data.leadingLoading,
                icon = if (isError) Icons.Rounded.ErrorOutline else data.leadingIcon,
                tint = accentColor,
            )

            Text(
                text = data.text,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            MobileSnackbarIndicator(
                show = data.showTrailingIcon,
                loading = data.trailingLoading,
                icon = data.trailingIcon,
                tint = accentColor,
            )
        }
    }
}

@Composable
private fun MobileSnackbarIndicator(
    show: Boolean,
    loading: Boolean,
    icon: ImageVector = Icons.Rounded.Info,
    tint: Color,
) {
    if (!show && !loading) return
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(15.dp),
            color = tint,
            trackColor = tint.copy(alpha = 0.2f),
            strokeWidth = 2.dp,
        )
    } else {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = tint,
        )
    }
}
