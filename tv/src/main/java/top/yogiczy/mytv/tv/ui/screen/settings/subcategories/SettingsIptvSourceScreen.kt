package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceCacheInfo
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.util.utils.humanizeBytes
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.material.Snackbar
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
fun SettingsIptvSourceScreen(
    modifier: Modifier = Modifier,
    currentIptvSourceProvider: () -> IptvSource = { IptvSource() },
    iptvSourceListProvider: () -> IptvSourceList = { IptvSourceList() },
    epgSourcesProvider: () -> List<EpgSource> = { emptyList() },
    defaultEpgSourceProvider: () -> EpgSource = { EpgSource() },
    onSave: (IptvSource?, IptvSource) -> Unit = { _, _ -> },
    onSetCurrent: (IptvSource) -> Unit = {},
    onArchive: (IptvSource) -> Unit = {},
    onRestore: (IptvSource) -> Unit = {},
    onClearCache: suspend (IptvSource) -> Unit = {},
    onDelete: (IptvSource) -> Unit = {},
    onUpdate: suspend (IptvSource) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val sources = iptvSourceListProvider()
    val allEntries = remember(sources) { sources.value + sources.archived }
    val inSplitPane = LocalSettingsSplitPane.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current
    var selectedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val selected = allEntries.firstOrNull { it.url == selectedUrl && it.name == selectedName }
    val selectedArchived = selected != null && selected in sources.archived
    val showingDetail = allEntries.isEmpty() || adding || selected != null
    val detailBack = {
        if (allEntries.isEmpty()) onBackPressed()
        else {
            adding = false
            selectedUrl = null
            selectedName = null
        }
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
        val detailTitle = if (selected == null) "订阅源 / 添加订阅源" else "订阅源 / 编辑订阅源"
        CompositionLocalProvider(
            LocalSettingsCategoryTitle provides if (inSplitPane) detailTitle else null,
        ) {
            if (inSplitPane) {
                BackHandler(onBack = detailBack)
            }
            key(adding, selectedUrl, selectedName) {
                SettingsIptvSourceDetailScreen(
                    original = selected,
                    sources = sources.all,
                    epgSources = epgSourcesProvider(),
                    defaultEpgSource = defaultEpgSourceProvider(),
                    isCurrent = !selectedArchived && selected == currentIptvSourceProvider(),
                    isArchived = selectedArchived,
                    onSave = { updated ->
                        onSave(selected, updated)
                        adding = false
                        selectedUrl = null
                        selectedName = null
                    },
                    onSetCurrent = { selected?.let(onSetCurrent) },
                    onUpdate = { selected?.let { onUpdate(it) } },
                    onArchive = {
                        selected?.let(onArchive)
                        selectedUrl = null
                        selectedName = null
                    },
                    onRestore = {
                        selected?.let(onRestore)
                        selectedUrl = null
                        selectedName = null
                    },
                    onClearCache = { selected?.let { onClearCache(it) } },
                    onDelete = {
                        selected?.let(onDelete)
                        selectedUrl = null
                        selectedName = null
                    },
                    onBackPressed = detailBack,
                )
            }
        }
        return
    }

    val padding = rememberChildPadding()
    var cacheInfo by remember { mutableStateOf<Map<IptvSource, IptvSourceCacheInfo?>>(emptyMap()) }
    LaunchedEffect(sources) {
        for (source in allEntries) {
            cacheInfo = cacheInfo + (source to IptvRepository(source).getCachedInfo())
        }
    }

    val entryFocusRequester = remember { FocusRequester() }
    val addBtnFocusRequester = remember { FocusRequester() }

    val headerActions: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppScaffoldHeaderBtn(
                title = if (refreshing) "刷新中" else "刷新全部",
                imageVector = Icons.Outlined.Refresh,
                onSelect = {
                    if (!refreshing) scope.launch {
                        refreshing = true
                        var failures = 0
                        try {
                            for (source in sources.toList()) {
                                try {
                                    val repository = IptvRepository(source)
                                    repository.getChannelGroupList(0)
                                    cacheInfo = cacheInfo + (source to repository.getCachedInfo())
                                } catch (ex: CancellationException) {
                                    throw ex
                                } catch (_: Exception) {
                                    failures++
                                }
                            }
                            Snackbar.show(if (failures == 0) "订阅源已刷新" else "刷新完成，${failures}个订阅源失败")
                        } finally {
                            refreshing = false
                        }
                    }
                },
            )
            AppScaffoldHeaderBtn(
                modifier = Modifier.ifElse(allEntries.isEmpty(), Modifier.focusRequester(addBtnFocusRequester)),
                title = "添加订阅源",
                imageVector = Icons.Outlined.Add,
                onSelect = { adding = true },
            )
        }
    }

    val listContent: LazyListScope.() -> Unit = {
        if (sources.isEmpty() && sources.archived.isEmpty()) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("暂无订阅源")
                    Text("选择右上角“添加订阅源”，扫码或手动配置。")
                }
            }
        }
        val targetFocusIdx = lastIndex.coerceIn(0, (allEntries.size - 1).coerceAtLeast(0))
        itemsIndexed(allEntries, key = { _, source -> source.name + "\n" + source.url }) { index, source ->
            val isArchived = index >= sources.size
            val open = {
                lastIndex = index
                selectedUrl = source.url
                selectedName = source.name
            }
            ListItem(
                modifier = Modifier
                    .ifElse(
                        index == targetFocusIdx,
                        if (inSplitPane) Modifier.focusRequester(entryFocusRequester) else Modifier.focusOnLaunched(),
                    )
                    .handleKeyEvents(onSelect = open),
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(source.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(8.dp))
                        Tag(
                            if (source.isLocal) "本地" else "远程",
                            colors = TagDefaults.colors(
                                containerColor = LocalContentColor.current.copy(alpha = 0.1f),
                            ),
                        )
                        if (isArchived) {
                            Spacer(Modifier.width(6.dp))
                            Tag(
                                "已归档",
                                colors = TagDefaults.colors(
                                    containerColor = LocalContentColor.current.copy(alpha = 0.1f),
                                ),
                            )
                        }
                    }
                },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(source.url, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val info = cacheInfo[source]
                        val statistics = remember(info, cacheInfo.containsKey(source), isArchived) {
                            when {
                                !cacheInfo.containsKey(source) -> "正在读取缓存…"
                                info == null -> if (isArchived) "已归档 · 暂无缓存" else "暂无缓存统计，请更新订阅源"
                                else -> "分组：${info.groupCount}，频道：${info.channelCount} | 缓存：${info.cacheBytes.humanizeBytes()} | 更新：" +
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
                        if (!isArchived && source == currentIptvSourceProvider()) {
                            Icon(Icons.Default.CheckCircle, "当前订阅源", Modifier.size(18.dp))
                        }
                        Icon(Icons.Default.ChevronRight, "查看订阅源")
                    }
                },
            )
        }
    }

    if (inSplitPane) {
        val focusOptimize = settingsVM.uiFocusOptimize
        val activeEntryRequester = if (allEntries.isEmpty()) addBtnFocusRequester else entryFocusRequester
        SideEffect {
            enterRegistrar?.invoke { activeEntryRequester.saveRequestFocus() }
        }
        DisposableEffect(enterRegistrar) {
            onDispose { enterRegistrar?.invoke(null) }
        }
        LaunchedEffect(allEntries.isEmpty(), lastIndex, focusOptimize) {
            if (focusOptimize) {
                activeEntryRequester.saveRequestFocus()
            }
        }
        BackHandler(onBack = onBackPressed)

        Column(modifier = modifier.fillMaxSize()) {
            SettingsSplitRightHeader(
                title = "订阅源 / 订阅源管理",
                headerExtra = headerActions,
            )
            PaddedLazyColumn(
                modifier = Modifier.weight(1f),
                state = listState,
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
        header = { Text("订阅源") },
        headerExtra = headerActions,
        canBack = true,
        onBackPressed = onBackPressed,
    ) {
        PaddedLazyColumn(
            state = listState,
            contentPadding = padding.copy(top = 10.dp).paddingValues,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = listContent,
        )
    }
}
