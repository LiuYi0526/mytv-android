package top.yogiczy.mytv.tv.ui.mobile

import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import top.yogiczy.mytv.core.util.utils.humanizeBytes
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yogiczy.mytv.tv.ui.material.CircularProgressIndicator
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Check
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun SourcePageScaffold(
    title: String,
    sortTitle: String,
    subtitle: String,
    labels: List<String>,
    secondary: Boolean,
    sorting: Boolean,
    busy: Boolean,
    count: Int,
    addLabel: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onSort: () -> Unit,
    onSelect: (Boolean) -> Unit,
    content: @Composable (PaddingValues, Modifier) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val scroll = MiuixScrollBehavior()
    // Record only the list for the header. Sheets use the backdrop of the entire page.
    val backdrop = if (LocalMobileGlassScene.current != null && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = colors.background)
    } else null
    val glass = backdrop != null
    val heading = if (sorting) sortTitle else title
    val summary = if (sorting) "拖动手柄或点击箭头调整顺序" else subtitle
    val back: @Composable () -> Unit = {
        MobileBackButton(onClick = onBack, glassHeader = glass) { scroll.state.collapsedFraction }
    }
    val actions: @Composable () -> Unit = {
        if (!secondary) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (count > 1) {
                    SourceBarButton(glass, "排序", Icons.Rounded.SwapVert, enabled = !busy, onClick = onSort)
                }
                if (busy) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp), color = colors.primary,
                            trackColor = colors.primary.copy(alpha = 0.2f), strokeWidth = 2.dp,
                        )
                    }
                } else {
                    SourceBarButton(glass, "刷新全部", Icons.Rounded.Refresh, enabled = count > 0, onClick = onRefresh)
                }
                SourceBarButton(glass, addLabel, Icons.Rounded.Add, enabled = !busy, primary = true, onClick = onAdd)
            }
        }
    }
    val done: @Composable () -> Unit = {
        SourceBarButton(glass, "完成", Icons.Rounded.Check, primary = true, onClick = onBack)
    }
    val filters: @Composable () -> Unit = {
        if (!sorting) {
            SourceFilters(labels, secondary, onSelect)
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val styles = MiuixTheme.textStyles
            val headerStyles = remember(styles.title3) {
                styles.copy(title3 = styles.title3.copy(fontSize = 18.sp))
            }
            MiuixTheme(colors = colors, textStyles = headerStyles) {
                if (backdrop != null) {
                    GlassTopAppBar(
                        title = heading, subtitle = summary,
                        backdrop = backdrop, progressiveBlur = true,
                        scrollBehavior = scroll, navigationIcon = back,
                        actions = { actions() },
                        showAlternateButtons = sorting,
                        alternateActions = { done() },
                        bottomContent = filters,
                    )
                } else {
                    TopAppBar(
                        title = heading, subtitle = summary, color = colors.background,
                        scrollBehavior = scroll, navigationIcon = back,
                        actions = { if (sorting) done() else actions() },
                        bottomContent = filters,
                    )
                }
            }
        },
    ) { insets ->
        Box(
            Modifier.fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            // The bar consumes a downward drag at the start of the list before rebound.
            val overscroll = if (sorting) Modifier else Modifier
                .then(if (LocalMobileScrollEndHaptic.current) Modifier.scrollEndHaptic() else Modifier)
                .overScrollVertical(onOffsetChanged = { scroll.state.overscrollOffset = it })
            content(insets, overscroll.nestedScroll(scroll.nestedScrollConnection))
        }
    }
}

@Composable
private fun SourceBarButton(
    glass: Boolean,
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val tint = when {
        !enabled -> colors.onSurfaceVariantSummary
        primary -> colors.primary
        else -> colors.onSurface
    }
    val glyph: @Composable () -> Unit = {
        Icon(icon, label, modifier = Modifier.size(if (glass) 28.dp else 24.dp), tint = tint)
    }
    if (glass && enabled) {
        GlassIconButton(onClick = onClick) { glyph() }
    } else {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp)) { glyph() }
    }
}

@Composable
private fun SourceFilters(labels: List<String>, secondary: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val strip = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        // Clip the visible backing layer as well as the glass track above it.
        Box(Modifier.matchParentSize().clip(CircleShape).layerBackdrop(strip).background(colors.background))
        GlassSegmentedTabRow(
            tabs = labels,
            selectedIndex = if (secondary) 1 else 0,
            onSelect = { onSelect(it == 1) },
            backdrop = strip, height = 42.dp, shadow = null,
            selectedContentColor = colors.primary,
            contentColor = colors.onSurfaceVariantSummary,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal data class SourceItem<T>(
    val data: T,
    val name: String,
    val url: String,
    val badge: String? = null,
    val secondaryBadge: String? = null,
)

@Composable
internal fun sourceListContentPadding(header: PaddingValues = PaddingValues(0.dp)): PaddingValues {
    // Keep the viewport edge-to-edge. Only the end of the list needs to clear the gesture bar.
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(start = 14.dp, end = 14.dp, top = header.calculateTopPadding() + 4.dp, bottom = navigation + 24.dp)
}

@Composable
internal fun <T> SourceOrderList(
    sources: List<SourceItem<T>>,
    onMove: (List<T>) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val state = rememberLazyListState()
    val haptics = LocalMobileHaptics.current
    var preview by remember(sources) { mutableStateOf(sources) }
    var dragging by remember { mutableStateOf<SourceItem<T>?>(null) }
    var dragTop by remember { mutableFloatStateOf(0f) }

    fun List<SourceItem<T>>.move(item: SourceItem<T>, offset: Int): List<SourceItem<T>> {
        val from = indexOf(item)
        if (from < 0 || from + offset !in indices) return this
        return toMutableList().apply { add(from + offset, removeAt(from)) }
    }

    fun moveBy(delta: Float) {
        val source = dragging ?: return
        dragTop += delta
        val items = state.layoutInfo.visibleItemsInfo
        val moving = items.firstOrNull { it.key == source.name } ?: return
        val center = dragTop + moving.size / 2
        val target = items.firstOrNull { center >= it.offset && center < it.offset + it.size } ?: return
        val offset = target.index - preview.indexOf(source)
        if (offset != 0) {
            preview = preview.move(source, offset)
            haptics.tick()
        }
    }

    LaunchedEffect(dragging) {
        if (dragging == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val layout = state.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == dragging?.name } ?: continue
            val overshoot = when {
                dragTop < layout.viewportStartOffset -> dragTop - layout.viewportStartOffset
                else -> (dragTop + item.size - layout.viewportEndOffset).coerceAtLeast(0f)
            }
            if (overshoot != 0f && state.scrollBy(overshoot * 0.15f) != 0f) moveBy(0f)
        }
    }

    val padding = sourceListContentPadding()
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().mobileScrollBar(
            state = state,
            bottomInset = padding.calculateBottomPadding(),
            interactive = false, // The trailing handle owns drag gestures while sorting.
        ),
        contentPadding = padding,
    ) {
        itemsIndexed(preview, key = { _, source -> source.name }) { index, source ->
            val moving = source == dragging
            val placement = if (moving) {
                Modifier.zIndex(1f).graphicsLayer {
                    val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == source.name }
                    translationY = item?.let { dragTop - it.offset } ?: 0f
                }
            } else Modifier.animateItem()
            Row(
                placement.sourceGroupRow(index, sources.size)
                    .background(if (moving) colors.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${index + 1}", color = colors.onSurfaceVariantSummary, fontSize = 14.sp)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SourceName(source)
                    SourceAddress(source)
                }
                for (offset in listOf(-1, 1)) {
                    val up = offset < 0
                    val canMove = dragging == null && index + offset in sources.indices
                    IconButton(onClick = {
                        onMove(sources.move(source, offset).map { it.data })
                        haptics.tick()
                    }, enabled = canMove, modifier = Modifier.size(44.dp)) {
                        Icon(
                            if (up) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            (if (up) "上移" else "下移") + source.name,
                            tint = if (canMove) colors.primary else colors.onSurface.copy(alpha = 0.25f),
                        )
                    }
                }
                Icon(
                    Icons.Rounded.Menu, "拖动排序${source.name}", tint = colors.onSurfaceVariantSummary,
                    modifier = Modifier.size(48.dp).pointerInput(source, sources) {
                        detectDragGestures(
                            onDragStart = start@{
                                val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == source.name }
                                    ?: return@start
                                dragTop = item.offset.toFloat()
                                dragging = source
                                haptics.confirm()
                            },
                            onDrag = { change, amount -> change.consume(); moveBy(amount.y) },
                            onDragCancel = { dragging = null; preview = sources },
                            onDragEnd = {
                                dragging = null
                                if (preview != sources) onMove(preview.map { it.data })
                            },
                        )
                    }.padding(12.dp),
                )
            }
        }
    }
}

@Composable
internal fun Modifier.sourceGroupRow(index: Int, count: Int): Modifier {
    val top = if (index == 0) 20.dp else 0.dp
    val bottom = if (index == count - 1) 20.dp else 0.dp
    val colors = MiuixTheme.colorScheme
    val divider = colors.onSurface.copy(alpha = 0.1f)
    return fillMaxWidth().squircleClip(top, top, bottom, bottom)
        .background(colors.surface)
        .drawBehind {
            if (index > 0) {
                val inset = 17.dp.toPx()
                drawLine(divider, Offset(inset, 0f), Offset(size.width - inset, 0f), 1.dp.toPx())
            }
        }
}

@Composable
private fun SourceName(source: SourceItem<*>) {
    val colors = MiuixTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            source.name, modifier = Modifier.weight(1f, fill = false),
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurface,
        )
        if (source.badge != null) {
            Text(
                source.badge, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.primary,
                modifier = Modifier.squircleSurface(colors.primary.copy(alpha = 0.12f), 6.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (source.secondaryBadge != null) {
            Text(
                source.secondaryBadge, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.squircleSurface(colors.onSurface.copy(alpha = 0.08f), 6.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun SourceAddress(source: SourceItem<*>) {
    Text(
        source.url, modifier = Modifier.fillMaxWidth(), fontSize = 14.sp,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.72f),
        maxLines = 1, softWrap = false, overflow = TextOverflow.MiddleEllipsis,
    )
}

private fun updatedLabel(time: Long): String {
    val now = Calendar.getInstance()
    if (now.timeInMillis - time in 0L until 60_000L) return "刚刚更新"
    now.set(Calendar.HOUR_OF_DAY, 0)
    now.set(Calendar.MINUTE, 0)
    now.set(Calendar.SECOND, 0)
    now.set(Calendar.MILLISECOND, 0)
    val today = now.timeInMillis
    now.add(Calendar.DAY_OF_YEAR, -1)
    val pattern = when {
        time >= today -> "今天 HH:mm"
        time >= now.timeInMillis -> "昨天 HH:mm"
        else -> "MM-dd HH:mm"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
}

@Composable
internal fun SourceRow(
    modifier: Modifier,
    source: SourceItem<*>,
    enabled: Boolean,
    description: String,
    updatedAt: Long?,
    activity: String?,
    failure: String? = null,
    archived: Boolean = false,
    showRefresh: Boolean = false,
    onSelect: () -> Unit,
    onRestore: () -> Unit = {},
    onRefresh: () -> Unit,
    onMenu: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val error = failure.takeUnless { archived || activity != null }
    val action = when {
        archived -> "恢复"
        !enabled -> null
        error != null -> "重试"
        showRefresh -> "刷新"
        else -> null
    }
    Box(modifier.then(if (archived) Modifier else Modifier.clickable(enabled = enabled, onClick = onSelect))) {
        Column(Modifier.padding(horizontal = 17.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().padding(end = 36.dp)) { SourceName(source) }
            SourceAddress(source)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    description,
                    fontSize = 13.sp, color = colors.onSurfaceVariantSummary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                val status = when {
                    activity != null -> activity
                    error != null -> error.removePrefix("刷新失败 · ")
                    updatedAt != null -> updatedLabel(updatedAt)
                    else -> ""
                }
                Text(
                    status, fontSize = 13.sp, maxLines = 1,
                    color = when {
                        activity != null -> colors.primary
                        error == null -> colors.onSurfaceVariantSummary
                        colors.background.luminance() < 0.5f -> Color(0xFFFFB4AB)
                        else -> Color(0xFFC62828)
                    },
                    modifier = if (action == null) Modifier else Modifier.padding(end = 46.dp),
                )
            }
        }
        IconButton(onClick = onMenu, enabled = enabled, modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
            Icon(
                Icons.Rounded.MoreVert, "${source.name} 更多操作", modifier = Modifier.rotate(90f),
                tint = colors.onSurfaceVariantSummary,
            )
        }
        if (action != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).clickable(enabled = enabled, onClick = if (archived) onRestore else onRefresh)
                    .padding(start = 12.dp, end = 17.dp, top = 12.dp, bottom = 14.dp),
            ) {
                Text(action, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = colors.primary)
            }
        }
    }
}

@Composable
internal fun <A> SourceActionsSheet(
    show: Boolean,
    source: SourceItem<*>,
    addressLabel: String,
    cacheBytes: Long?,
    updatedAt: Long?,
    actions: List<A>,
    actionLabel: (A) -> String,
    destructive: A,
    extraDetails: List<Pair<String, String>> = emptyList(),
    onDismiss: () -> Unit,
    onAction: (A) -> Unit,
) {
    val scrollState = rememberScrollState()
    MobileGlassBottomSheet(
        show = show,
        title = source.name,
        onDismissRequest = onDismiss,
        progressiveBlur = true,
        scrollOffset = { scrollState.value.toFloat() },
    ) { headerPadding ->
        val colors = MiuixTheme.colorScheme
        Column(
            Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
                .mobileSheetScroll(scrollState, headerPadding),
        ) {
            Column(Modifier.sourceGroupRow(0, 3 + extraDetails.size).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(addressLabel, color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
                Text(source.url, color = colors.onSurface, fontSize = 14.sp)
            }
            val details = extraDetails + listOf(
                "缓存" to (cacheBytes?.humanizeBytes() ?: "暂无缓存"),
                "最近更新" to (updatedAt?.let(::updatedLabel) ?: "—"),
            )
            details.forEachIndexed { index, (label, value) ->
                Row(
                    Modifier.sourceGroupRow(index + 1, details.size + 1).padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, fontSize = 15.sp)
                    Text(value, fontSize = 15.sp, color = colors.onSurfaceVariantSummary)
                }
            }
            Spacer(Modifier.height(14.dp))
            actions.forEachIndexed { index, action ->
                Text(
                    actionLabel(action),
                    fontSize = 16.sp,
                    color = when {
                        action != destructive -> colors.onSurface
                        colors.background.luminance() < 0.5f -> Color(0xFFFFB4AB)
                        else -> Color(0xFFC62828)
                    },
                    modifier = Modifier.sourceGroupRow(index, actions.size)
                        .clickable(enabled = show) { onAction(action) }.padding(horizontal = 16.dp, vertical = 15.dp),
                )
            }
        }
    }
}

@Composable
internal fun SourceEditorSheet(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    MobileGlassBottomSheet(
        show = show, title = title, onDismissRequest = onDismiss, progressiveBlur = true,
    ) { padding ->
        // GlassBottomSheet already applies IME insets. System panning would lift the editor twice.
        val window = LocalActivity.current?.window
        DisposableEffect(window, show) {
            val previous = window?.attributes?.softInputMode
            val mask = WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
            val rootMode = (window?.decorView?.layoutParams as? WindowManager.LayoutParams)?.softInputMode
            if (show && window != null && previous != null) {
                val adjustment = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                window.attributes = window.attributes.apply {
                    softInputMode = (previous and mask.inv()) or adjustment
                }
            }
            onDispose {
                if (show && window != null && previous != null) {
                    // ViewRoot keeps the last explicit adjustment when given UNSPECIFIED.
                    // Restore the host's effective mode first (a plain Compose root defaults to pan).
                    if (previous and mask == WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED) {
                        val adjustment = rootMode?.and(mask)?.takeIf { it != 0 }
                            ?: WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                        window.attributes = window.attributes.apply { softInputMode = previous or adjustment }
                    }
                    window.attributes = window.attributes.apply { softInputMode = previous }
                }
            }
        }
        content(padding)
    }
}

@Composable
internal fun SourceEditorForm(
    headerPadding: PaddingValues,
    editName: TextFieldState,
    editUrl: TextFieldState,
    nameLabel: String,
    nameHint: String,
    urlLabel: String,
    urlHint: String,
    validation: String?,
    onDismiss: () -> Unit,
    onSave: (Boolean) -> Unit,
    enabled: Boolean = true,
    extraContent: @Composable (Modifier) -> Unit = {},
) {
    val colors = MiuixTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.9f)
            .mobileSheetScroll(rememberScrollState(), headerPadding),
    ) {
        val group = Modifier.fillMaxWidth().squircleSurface(colors.surface, 20.dp)
        Column(group) {
            SourceEditorField(
                state = editName, label = nameLabel, hint = nameHint,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp)
                .background(colors.onSurface.copy(alpha = 0.09f)))
            SourceEditorField(
                state = editUrl, label = urlLabel, hint = urlHint,
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                keyboardType = KeyboardType.Uri,
                enabled = enabled,
            )
        }
        extraContent(group)
        validation?.let {
            Text(it, fontSize = 14.sp, color = colors.error, modifier = Modifier.padding(start = 12.dp, top = 10.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "取消", color = colors.onSurfaceVariantSummary, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onDismiss)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            )
            SourceSaveButton("仅保存", Modifier.weight(1f), primary = false, enabled = enabled) { onSave(false) }
            SourceSaveButton("保存并刷新", Modifier.weight(1.35f), primary = true, enabled = enabled) { onSave(true) }
        }
    }
}

@Composable
internal fun SourceEditorField(
    state: TextFieldState,
    label: String?,
    hint: String,
    lineLimits: TextFieldLineLimits,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
) {
    val colors = MiuixTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        state = state,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        textStyle = MiuixTheme.textStyles.body1.copy(color = colors.onSurface, fontSize = 16.sp, lineHeight = 22.sp),
        lineLimits = lineLimits,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            autoCorrectEnabled = false,
            imeAction = if (label == null) ImeAction.Default else ImeAction.Next,
        ),
        cursorBrush = SolidColor(colors.primary),
        decorator = { inner ->
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (label == null) 0.dp else 14.dp, bottom = 16.dp)) {
                if (label != null) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = if (focused) colors.primary else colors.onSurfaceVariantSummary)
                    Spacer(Modifier.height(6.dp))
                }
                Box(Modifier.fillMaxWidth()) {
                    if (state.text.isEmpty()) Text(hint, fontSize = 16.sp, color = colors.onSurface.copy(alpha = 0.44f))
                    inner()
                }
            }
        },
    )
}

@Composable
private fun SourceSaveButton(
    label: String,
    modifier: Modifier,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (primary && enabled) colors.primary else colors.onSurface.copy(alpha = 0.08f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp).padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> colors.onSurfaceVariantSummary
                primary -> Color.White
                else -> colors.onSurface
            })
    }
}


internal suspend fun Clipboard.copySourceUrl(label: String, url: String) {
    val clip = ClipData.newPlainText(label, url)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    setClipEntry(ClipEntry(clip))
    Snackbar.show("已复制$label")
}
