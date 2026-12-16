package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

internal class MobileGlassScene(val backdrop: Backdrop) {
    var openOverlays by mutableIntStateOf(0)
}

internal val LocalMobileGlassScene = staticCompositionLocalOf<MobileGlassScene?> { null }

@Composable
internal fun MobileGlassBottomSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    progressiveBlur: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val scene = LocalMobileGlassScene.current
    var keepBackdrop by remember { mutableStateOf(false) }
    if (show && scene != null) {
        SideEffect { keepBackdrop = true }
    }
    if ((show || keepBackdrop) && scene != null) {
        DisposableEffect(scene) {
            scene.openOverlays++
            onDispose { scene.openOverlays-- }
        }
    }
    GlassBottomSheet(
        show = show,
        title = title,
        backdrop = scene?.backdrop,
        progressiveBlur = progressiveBlur && scene != null,
        onDismissRequest = onDismissRequest,
        onDismissFinished = { keepBackdrop = false },
    ) { padding ->
        CompositionLocalProvider(LocalMobileGlassScene provides scene) {
            content(padding)
        }
    }
}

@Composable
internal fun MobileGlassDialog(
    show: Boolean,
    title: String,
    summary: String,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    GlassDialog(
        show = show,
        title = title,
        summary = summary,
        backdrop = LocalMobileGlassScene.current?.backdrop,
        onDismissRequest = onDismissRequest,
        content = content,
    )
}

@Composable
internal fun MobileGlassDropdown(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    summary: String? = null,
    onSelectedIndexChange: (Int) -> Unit,
) {
    val anchor = rememberGlassPopupAnchor()
    val backdrop = LocalMobileGlassScene.current?.backdrop
    val hapticFeedback = LocalHapticFeedback.current
    val mounted = remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var pendingSelection by remember { mutableStateOf<Int?>(null) }
    val select by rememberUpdatedState(onSelectedIndexChange)
    val enabled = items.isNotEmpty()
    val selectedValue = items.getOrNull(selectedIndex)
    val colors = MiuixTheme.colorScheme
    val actionColor = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant

    LaunchedEffect(enabled) {
        if (!enabled) expanded = false
    }
    // A selection can replace the player or the entire screen. Apply it after the popup closes.
    LaunchedEffect(mounted.value, pendingSelection) {
        if (!mounted.value) {
            val index = pendingSelection
            pendingSelection = null
            if (index != null && index in items.indices) select(index)
        }
    }

    BasicComponent(
        title = title,
        summary = summary,
        endActions = {
            Box(Modifier.glassPopupAnchor(anchor, cornerRadius = 12.dp)) {
                MobileDropdownValue(
                    value = selectedValue,
                    color = actionColor,
                    modifier = Modifier.glassPopupAnchorContent(anchor),
                )
            }
        },
        onClick = {
            if (!mounted.value && pendingSelection == null) {
                mounted.value = true
                expanded = true
                hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
            }
        },
        role = Role.DropdownList,
        enabled = enabled,
        holdDownState = mounted.value,
    )

    if (mounted.value) {
        PopupLayout(
            visible = mounted,
            enterTransition = EnterTransition.None,
            exitTransition = ExitTransition.None,
            enableWindowDim = false,
            enableBackHandler = false,
        ) {
            var show by remember { mutableStateOf(false) }
            LaunchedEffect(expanded) {
                if (expanded) {
                    show = true
                } else if (show) {
                    show = false
                } else {
                    mounted.value = false
                }
            }
            Box(Modifier.fillMaxSize()) {
                GlassTransformPopup(
                    show = show,
                    onDismissRequest = { expanded = false },
                    anchor = anchor,
                    backdrop = backdrop,
                    anchorContent = { MobileDropdownValue(selectedValue, actionColor) },
                    gap = 4.dp,
                ) {
                    DisposableEffect(Unit) {
                        onDispose { if (!expanded) mounted.value = false }
                    }
                    items.forEachIndexed { index, item ->
                        GlassPopupItem(
                            text = item,
                            selected = selectedIndex == index,
                            enabled = expanded,
                            onClick = {
                                if (expanded) {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                                    pendingSelection = index
                                    expanded = false
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileDropdownValue(value: String?, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (!value.isNullOrEmpty()) {
            Text(
                text = value,
                modifier = Modifier.padding(end = 8.dp).weight(1f, fill = false),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = color,
                textAlign = TextAlign.End,
            )
        }
        DropdownArrowEndAction(actionColor = color)
    }
}
