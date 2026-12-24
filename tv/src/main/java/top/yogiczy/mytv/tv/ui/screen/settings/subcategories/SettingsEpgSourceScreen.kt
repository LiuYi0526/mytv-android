package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCacheInfo
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.epg.EpgUpdateProgress
import top.yogiczy.mytv.core.util.utils.humanizeBytes
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.material.Tag
import top.yogiczy.mytv.tv.ui.material.TagDefaults
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScaffoldHeaderBtn
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsCategoryTitle
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSplitRightHeader
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsEpgSourceScreen(
    modifier: Modifier = Modifier,
    currentEpgSourceProvider: () -> EpgSource = { EpgSource() },
    epgSourceListProvider: () -> EpgSourceList = { EpgSourceList() },
    onSave: (EpgSource?, EpgSource) -> Unit = { _, _ -> },
    onSetCurrent: (EpgSource) -> Unit = {},
    onDelete: (EpgSource) -> Unit = {},
    onClearCache: (EpgSource) -> Unit = {},
    updateProgressProvider: (EpgSource) -> EpgUpdateProgress? = { null },
    onUpdate: (EpgSource) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val sources = epgSourceListProvider()
    val inSplitPane = LocalSettingsSplitPane.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current
    var selectedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val selected = sources.firstOrNull { it.url == selectedUrl }
    val showingDetail = adding || selected != null
    val detailBack = {
        adding = false
        selectedUrl = null
    }
    if (inSplitPane) {
        val activeStepBack = if (showingDetail) detailBack else onBackPressed
        SideEffect {
            subPageBackRegistrar?.invoke(activeStepBack)
        }
        DisposableEffect(subPageBackRegistrar) {
            onDispose {
                subPageBackRegistrar?.invoke(null)
            }
        }
    }

    if (showingDetail) {
        val detailTitle = if (selected == null) "节目单 / 添加节目单" else "节目单 / 编辑节目单"
        CompositionLocalProvider(
            LocalSettingsCategoryTitle provides if (inSplitPane) detailTitle else null,
        ) {
            if (inSplitPane) {
                BackHandler(onBack = detailBack)
            }
            key(adding, selectedUrl) {
                SettingsEpgSourceDetailScreen(
                    original = selected,
                    sources = sources,
                    isDefault = selected?.url == currentEpgSourceProvider().url,
                    onSave = { updated ->
                        onSave(selected, updated)
                        adding = false
                        selectedUrl = null
                    },
                    onSetDefault = { selected?.let(onSetCurrent) },
                    onDelete = {
                        selected?.let(onDelete)
                        selectedUrl = null
                    },
                    onClearCache = { selected?.let(onClearCache) },
                    updateProgress = selected?.let(updateProgressProvider),
                    onUpdate = { selected?.let(onUpdate) },
                    onBackPressed = detailBack,
                )
            }
        }
        return
    }

    val padding = rememberChildPadding()
    val updatingSources = sources.filter { updateProgressProvider(it) != null }
    var cacheInfo by remember { mutableStateOf<Map<EpgSource, EpgSourceCacheInfo?>>(emptyMap()) }
    LaunchedEffect(sources, updatingSources) {
        for (source in sources) {
            if (source in updatingSources) continue
            cacheInfo = cacheInfo + (source to EpgRepository(source).getCachedInfo())
        }
    }

    val entryFocusRequester = remember { FocusRequester() }
    val addBtnFocusRequester = remember { FocusRequester() }

    val headerAction: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sources.isNotEmpty()) {
                val refreshingAll = updatingSources.isNotEmpty()
                AppScaffoldHeaderBtn(
                    title = if (refreshingAll) "刷新中" else "刷新全部",
                    imageVector = Icons.Outlined.Refresh,
                    onSelect = {
                        if (!refreshingAll) {
                            sources.forEach(onUpdate)
                        }
                    },
                )
            }
            AppScaffoldHeaderBtn(
                modifier = Modifier.ifElse(sources.isEmpty(), Modifier.focusRequester(addBtnFocusRequester)),
                title = "添加节目单",
                imageVector = Icons.Outlined.Add,
                onSelect = { adding = true },
            )
        }
    }

    val listContent: LazyListScope.() -> Unit = {
        if (sources.isEmpty()) {
            item { Text("暂无节目单，请选择右上角“添加节目单”", Modifier.padding(16.dp)) }
        }
        val targetFocusIdx = lastIndex.coerceIn(0, (sources.size - 1).coerceAtLeast(0))
        itemsIndexed(sources, key = { _, source -> source.url }) { index, source ->
            val isDefault = source.url == currentEpgSourceProvider().url
            val info = cacheInfo[source]
            ListItem(
                modifier = Modifier
                    .ifElse(
                        index == targetFocusIdx,
                        if (inSplitPane) Modifier.focusRequester(entryFocusRequester) else Modifier.focusOnLaunched(),
                    )
                    .handleKeyEvents(onSelect = {
                        lastIndex = index
                        selectedUrl = source.url
                    }),
                selected = false,
                onClick = {},
                shape = ListItemDefaults.shape(shape = RoundedCornerShape(12.dp)),
                scale = ListItemDefaults.scale(focusedScale = if (inSplitPane) 1.01f else 1.02f),
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (inSplitPane) 0.06f else 0.1f),
                    focusedContainerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    focusedContentColor = MaterialTheme.colorScheme.surface,
                ),
                leadingContent = { Text("#${index + 1}") },
                headlineContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(source.name, Modifier.weight(1f, fill = false))
                        info?.httpValidator?.let { validator ->
                            val contentColor = LocalContentColor.current
                            Tag(
                                text = validator.label,
                                colors = TagDefaults.colors(
                                    containerColor = contentColor.copy(alpha = 0.1f),
                                    contentColor = contentColor,
                                ),
                            )
                        }
                    }
                },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(source.url, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val statistics = remember(info, cacheInfo.containsKey(source)) {
                            when {
                                !cacheInfo.containsKey(source) -> "正在读取缓存…"
                                info == null -> "暂无缓存统计，请先加载节目单"
                                else -> "频道：${info.channelCount} | 缓存：${info.cacheBytes.humanizeBytes()} | 更新：" +
                                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(info.updatedAt))
                            }
                        }
                        Text(
                            statistics,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalContentColor.current.copy(alpha = 0.7f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isDefault) {
                            Text("默认")
                            Icon(Icons.Default.CheckCircle, "默认节目单", Modifier.size(18.dp))
                        }
                        Icon(Icons.Default.ChevronRight, "编辑节目单")
                    }
                },
            )
        }
    }

    if (inSplitPane) {
        val focusOptimize = settingsVM.uiFocusOptimize
        val activeEntryRequester = if (sources.isEmpty()) addBtnFocusRequester else entryFocusRequester
        SideEffect {
            enterRegistrar?.invoke { activeEntryRequester.saveRequestFocus() }
        }
        DisposableEffect(enterRegistrar) {
            onDispose { enterRegistrar?.invoke(null) }
        }
        LaunchedEffect(sources.isEmpty(), lastIndex, focusOptimize) {
            if (focusOptimize) {
                activeEntryRequester.saveRequestFocus()
            }
        }
        BackHandler(onBack = onBackPressed)

        Column(modifier = modifier.fillMaxSize()) {
            SettingsSplitRightHeader(
                title = "节目单 / 节目单管理",
                headerExtra = headerAction,
            )
            PaddedLazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 8.dp,
                    top = 6.dp,
                    end = padding.end,
                    bottom = padding.bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = listContent,
            )
        }
        return
    }

    AppScreen(
        modifier = modifier,
        header = { Text("节目单") },
        canBack = true,
        onBackPressed = onBackPressed,
        headerExtra = headerAction,
    ) {
        PaddedLazyColumn(
            contentPadding = padding.copy(top = 10.dp).paddingValues,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = listContent,
        )
    }
}
