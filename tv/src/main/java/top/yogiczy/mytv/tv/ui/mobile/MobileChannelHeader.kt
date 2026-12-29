package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceCacheInfo
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.utils.MobileChannelViewMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

@Composable
internal fun MobileChannelScaffold(
    sourceName: String,
    count: Int,
    sourceAnchor: GlassPopupAnchor,
    mode: MobileChannelViewMode,
    onModeChange: (MobileChannelViewMode) -> Unit,
    onOpenSources: () -> Unit,
    searching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onCancel: () -> Unit,
    showGroups: Boolean,
    groups: @Composable () -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val background = colors.background
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val toolbar = with(LocalDensity.current) { maxOf(52.dp, 39.sp.toDp() + 8.dp) }
    val chips = with(LocalDensity.current) { maxOf(44.dp, 19.sp.toDp() + 20.dp) }
    val top = status + toolbar + if (showGroups) chips else 0.dp
    // Record only the scrolling content. The parent backdrop includes this bar and feeds overlays.
    val backdrop = if (LocalMobileGlassScene.current != null) {
        rememberLayerBackdrop(backgroundColor = background)
    } else null

    Box(Modifier.fillMaxSize()) {
        Box(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            content(top)
        }
        if (backdrop != null) {
            val gradient = remember { ProgressiveBlur.Top.copy(startFraction = 0.78f, curve = 0.6f) }
            val scrim = remember(background) {
                Brush.verticalGradient(
                    0f to background.copy(alpha = 0.86f),
                    0.76f to background.copy(alpha = 0.72f),
                    0.9f to background.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                )
            }
            Box(
                Modifier.fillMaxWidth().height(top + 10.dp)
                    .progressiveTextureBlur(
                        backdrop = backdrop, shape = RectangleShape, gradient = gradient, blurRadius = 32f,
                    ).background(scrim),
            )
        }
        Column(
            Modifier.fillMaxWidth().testTag("mobileChannelTopBar")
                .background(if (backdrop == null) background else Color.Transparent)
                // Own the gaps between controls so taps cannot activate a card under the glass.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                }
                .padding(top = status),
        ) {
            Crossfade(
                targetState = searching,
                modifier = Modifier.fillMaxWidth().height(toolbar).padding(horizontal = 12.dp),
                label = "channelSearch",
            ) { expanded ->
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    if (expanded) {
                        val focus = remember { FocusRequester() }
                        val keyboard = LocalSoftwareKeyboardController.current
                        MobileSearchField(
                            query = query, onQueryChange = onQueryChange,
                            label = "搜索频道或当前节目",
                            modifier = Modifier.weight(1f).focusRequester(focus),
                        )
                        Text(
                            "取消", color = colors.primary, fontSize = 15.sp,
                            modifier = Modifier.clickable { keyboard?.hide(); onCancel() }
                                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        )
                        LaunchedEffect(Unit) {
                            focus.requestFocus()
                            keyboard?.show()
                        }
                    } else {
                        val haptic = LocalHapticFeedback.current
                        val sourceInteraction = remember { MutableInteractionSource() }
                        val sourcePressed by sourceInteraction.collectIsPressedAsState()
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(Modifier.glassPopupAnchor(sourceAnchor, cornerRadius = 12.dp)) {
                                Column(
                                    modifier = Modifier
                                        .glassPopupAnchorContent(sourceAnchor)
                                        .graphicsLayer { alpha = if (sourcePressed) 0.6f else 1f }
                                        .clickable(
                                            interactionSource = sourceInteraction,
                                            indication = null,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                onOpenSources()
                                            },
                                        )
                                        .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                ) {
                                    MobileChannelSourceTitle(sourceName = sourceName, count = count)
                                }
                            }
                        }
                        IconButton(onClick = onSearch, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Rounded.Search, "搜索频道", modifier = Modifier.size(24.dp))
                        }
                        MobileViewModeToggle(mode, onModeChange)
                    }
                }
            }
            if (showGroups) Box(Modifier.height(chips), contentAlignment = Alignment.CenterStart) {
                groups()
            }
        }
    }
}

@Composable
private fun MobileChannelSourceTitle(
    sourceName: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = sourceName.ifBlank { "选择订阅源" },
                fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Rounded.KeyboardArrowDown, "切换订阅源", modifier = Modifier.size(19.dp))
        }
        Text(
            "$count 个频道", color = colors.onSurfaceVariantSummary,
            fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1,
        )
    }
}

@Composable
internal fun MobileChannelSourcePopup(
    show: Boolean,
    anchor: GlassPopupAnchor,
    sourceName: String,
    count: Int,
    sources: IptvSourceList,
    current: IptvSource,
    refresh: MobileSourceRefresh,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    onSelect: (IptvSource) -> Unit,
) {
    val scene = LocalMobileGlassScene.current
    val haptic = LocalHapticFeedback.current
    val mounted = remember { mutableStateOf(false) }
    val latestShow by rememberUpdatedState(show)
    if (show && !mounted.value) {
        mounted.value = true
    }
    if (!mounted.value) return

    if (scene != null) {
        DisposableEffect(scene) {
            scene.openOverlays++
            onDispose { scene.openOverlays-- }
        }
    }

    val maxPopupHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.56f).coerceIn(260.dp, 420.dp)
    PopupLayout(
        visible = mounted,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableWindowDim = false,
        enableBackHandler = false,
    ) {
        var innerShow by remember { mutableStateOf(false) }
        LaunchedEffect(show) {
            if (show) {
                innerShow = true
            } else if (innerShow) {
                innerShow = false
            } else {
                mounted.value = false
            }
        }
        val stats = remember(sources) { mutableStateMapOf<IptvSource, IptvSourceCacheInfo?>() }
        val colors = MiuixTheme.colorScheme
        Box(Modifier.fillMaxSize()) {
            GlassTransformPopup(
                show = innerShow,
                onDismissRequest = onDismiss,
                anchor = anchor,
                backdrop = scene?.backdrop,
                anchorContent = {
                    MobileChannelSourceTitle(
                        sourceName = sourceName,
                        count = count,
                        modifier = Modifier.padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    )
                },
                sizing = GlassPopupSizing(
                    minWidth = 228.dp,
                    maxWidth = 300.dp,
                    maxHeight = maxPopupHeight,
                ),
                gap = 6.dp,
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                DisposableEffect(Unit) {
                    onDispose {
                        if (!latestShow) mounted.value = false
                    }
                }
                if (sources.isEmpty()) {
                    Text(
                        text = "暂无启用的订阅源",
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                } else {
                    sources.value.forEach { source ->
                        val revision = refresh.revision(source)
                        LaunchedEffect(source, revision) {
                            stats[source] = source.cachedMobileStats()
                        }
                        val info = stats[source]
                        val selected = current == source
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = innerShow && refresh.active == null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onDismiss()
                                    onSelect(source)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = source.name,
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (selected) colors.primary else colors.onSurface,
                                )
                                Text(
                                    text = when {
                                        source == refresh.active -> refresh.progress
                                        info != null -> "${info.channelCount} 频道 · ${info.groupCount} 分组"
                                        source in stats -> "暂无缓存"
                                        else -> "正在读取…"
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = colors.onSurfaceVariantSummary,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "当前订阅源",
                                    modifier = Modifier.size(20.dp),
                                    tint = colors.primary,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .height(0.5.dp)
                        .background(colors.outline.copy(alpha = 0.28f)),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = innerShow) {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            mounted.value = false
                            innerShow = false
                            onDismiss()
                            onManage()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.primary,
                    )
                    Text(
                        text = "订阅源管理",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.primary,
                    )
                }
            }
        }
    }
}
