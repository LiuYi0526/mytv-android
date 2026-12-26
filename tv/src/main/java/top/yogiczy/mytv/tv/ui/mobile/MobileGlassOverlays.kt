package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassBottomSheetDefaults
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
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

// Null outside inline playback. A small or not-yet-measured space needs an opaque sheet.
internal val LocalPlaybackSheetHeight = compositionLocalOf<Dp?> { null }

internal fun LazyListState.sheetScrollOffset(): Float =
    if (firstVisibleItemIndex > 0) 1000f else firstVisibleItemScrollOffset.toFloat()

internal fun LazyGridState.sheetScrollOffset(): Float =
    if (firstVisibleItemIndex > 0) 1000f else firstVisibleItemScrollOffset.toFloat()

@Composable
internal fun mobileSheetContentPadding(
    headerPadding: PaddingValues,
    extraTop: Dp = 0.dp,
    extraBottom: Dp = 16.dp,
): PaddingValues {
    val hasBackdrop = LocalMobileGlassScene.current != null
    val navBottom = if (hasBackdrop) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    return headerPadding + PaddingValues(top = extraTop, bottom = navBottom + extraBottom)
}

@Composable
internal fun Modifier.mobileSheetScrollPadding(
    headerPadding: PaddingValues,
    extraBottom: Dp = 16.dp,
): Modifier {
    val hasBackdrop = LocalMobileGlassScene.current != null
    return this
        .padding(headerPadding)
        .then(if (hasBackdrop) Modifier.navigationBarsPadding() else Modifier)
        .padding(bottom = extraBottom)
}

@Composable
internal fun MobileDialogButtonRow(
    dismissText: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissEnabled: Boolean = true,
    confirmEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassDialogButton(
            onClick = onDismiss,
            enabled = dismissEnabled,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = dismissText,
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
            )
        }
        if (confirmText != null && onConfirm != null) {
            GlassDialogButton(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
            ) {
                Text(
                    text = confirmText,
                    style = MiuixTheme.textStyles.button,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun MobileGlassBottomSheet(
    show: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    progressiveBlur: Boolean = true,
    headerBottomContent: @Composable () -> Unit = {},
    scrollOffset: (() -> Float)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val available = LocalPlaybackSheetHeight.current
    val limit = available?.takeIf { it >= 240.dp }
    val scene = LocalMobileGlassScene.current.takeIf { available == null || limit != null }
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
    // Keep the scrollbar viewport full width. Only the pinned controls and scrolling
    // content share the sheet inset, so the thumb stays outside the cards.
    val contentInset = PaddingValues(horizontal = GlassBottomSheetDefaults.InsideMargin.width)
    GlassBottomSheet(
        show = show,
        title = title,
        // Constrain the panel including the handle, header and system insets, not just its body.
        modifier = if (limit != null) Modifier.heightIn(max = limit) else Modifier,
        backdrop = scene?.backdrop,
        insideMargin = DpSize.Zero,
        progressiveBlur = progressiveBlur && scene != null,
        headerBottomContent = {
            Box(Modifier.padding(contentInset)) { headerBottomContent() }
        },
        scrollOffset = scrollOffset,
        onDismissRequest = onDismissRequest,
        onDismissFinished = { keepBackdrop = false },
    ) { padding ->
        CompositionLocalProvider(
            LocalMobileGlassScene provides scene,
            LocalPlaybackSheetHeight provides available,
        ) {
            content(padding + contentInset)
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
    enabled: Boolean = true,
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
    val isEnabled = enabled && items.isNotEmpty()
    val selectedValue = items.getOrNull(selectedIndex)
    val colors = MiuixTheme.colorScheme
    val actionColor = if (isEnabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant

    LaunchedEffect(isEnabled) {
        if (!isEnabled) expanded = false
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
        enabled = isEnabled,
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
