package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCacheInfo
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCatalog
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.epg.EpgUpdateProgress
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.utils.label
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Keep the queue in MobileApp so leaving this page does not cancel queued downloads.
internal class MobileEpgRefresh(
    private val scope: CoroutineScope,
    val progress: StateFlow<Map<String, EpgUpdateProgress>>,
    private val update: (EpgSource) -> Unit,
) {
    var active by mutableStateOf<EpgSource?>(null)
        private set
    var status by mutableStateOf("")
        private set
    private val revisions = mutableStateMapOf<EpgSource, Int>()

    fun revision(source: EpgSource) = revisions[source] ?: 0

    fun refresh(sources: List<EpgSource>) {
        if (active != null || sources.isEmpty() || progress.value.isNotEmpty()) return
        scope.launch {
            try {
                sources.forEachIndexed { index, source ->
                    active = source
                    status = "正在刷新 ${index + 1}/${sources.size} · ${source.name}"
                    // MainViewModel registers the URL synchronously and removes it in finally.
                    update(source)
                    progress.first { source.url !in it }
                    revisions[source] = revision(source) + 1
                }
            } finally {
                active = null
                status = ""
            }
        }
    }

    fun clear(source: EpgSource) {
        if (active != null || progress.value.isNotEmpty()) return
        scope.launch {
            active = source
            status = "正在清除缓存 · ${source.name}"
            try {
                withContext(Dispatchers.IO) { EpgRepository(source).clearCache() }
                revisions[source] = revision(source) + 1
                Snackbar.show("节目单缓存已清除")
            } catch (e: Exception) {
                ensureActive()
                Snackbar.show("清除节目单缓存失败", type = SnackbarType.ERROR)
            } finally {
                active = null
                status = ""
            }
        }
    }
}

private data class GuideStats(val revision: Int, val info: EpgSourceCacheInfo?)

private enum class GuideAction(val label: String) {
    Default("设为默认"), Refresh("刷新"), Edit("编辑"), Copy("复制链接"), Clear("清除缓存"), Delete("删除节目单来源"),
}

@Composable
internal fun MobileEpgSourcesPage(
    settings: SettingsViewModel,
    refresh: MobileEpgRefresh,
    onReload: () -> Unit,
    onBack: () -> Unit,
) {
    val sources = settings.epgSourceList.value
    val current = settings.epgSourceCurrent
    val subscriptions = settings.iptvSourceList
    val bindings = remember(subscriptions) {
        subscriptions.all.flatMap { it.epgUrls.distinct() }.groupingBy { it }.eachCount()
    }
    val linked = remember(sources, bindings) { sources.filter { it.url in bindings } }
    val progress by refresh.progress.collectAsState()
    val busy = refresh.active != null || progress.isNotEmpty()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var target by remember { mutableStateOf<EpgSource?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<GuideAction?>(null) }
    var sorting by remember { mutableStateOf(false) }
    var linkedOnly by remember { mutableStateOf(false) }
    val visible = if (linkedOnly) linked else sources
    val allList = rememberLazyListState()
    val linkedList = rememberLazyListState()
    val statistics = remember { mutableStateMapOf<EpgSource, GuideStats>() }

    fun backOrFinish() {
        when {
            sorting -> sorting = false
            linkedOnly -> linkedOnly = false
            else -> onBack()
        }
    }
    fun item(source: EpgSource, validatorLabel: String? = null) = SourceItem(
        data = source,
        name = source.name,
        url = source.url,
        badge = "默认".takeIf { source.url == current.url },
        secondaryBadge = validatorLabel,
    )
    fun select(source: EpgSource) {
        settings.epgSourceCurrent = source
        Snackbar.show("已设为默认节目单：${source.name}")
        onReload()
        onBack()
    }
    val back = rememberMobileBackPreview(
        enabled = !editing && !menuOpen && confirm == null,
        previewEnabled = !sorting && !linkedOnly,
        onBack = ::backOrFinish,
    )
    val colors = MiuixTheme.colorScheme
    val backdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.uiMobileBlurEnabled) {
        rememberLayerBackdrop(backgroundColor = colors.background)
    } else null
    val scene = remember(backdrop) { backdrop?.let(::MobileGlassScene) }

    CompositionLocalProvider(LocalMobileGlassScene provides scene) {
        Box(Modifier.fillMaxSize().mobileBackPreview(back).pointerInput(Unit) { /* Block taps through to tabs. */ }) {
            Column(
                Modifier.fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(colors.background)
                    .statusBarsPadding(),
            ) {
                SourcePageHeader(
                    title = if (sorting) "节目单来源排序" else "节目单来源管理",
                    sorting = sorting, busy = busy, canRefresh = !busy && sources.isNotEmpty(),
                    addLabel = "添加节目单来源", onBack = ::backOrFinish,
                    onRefresh = { refresh.refresh(sources) },
                    onAdd = { target = null; editing = true },
                    showActions = !linkedOnly,
                )
                if (sorting) {
                    Text(
                        "拖动右侧手柄或点击箭头调整顺序", fontSize = 14.sp, color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    SourceOrderList(sources.map(::item)) { settings.epgSourceList = EpgSourceList(it) }
                } else {
                    SourceFilters(
                        labels = listOf("全部 ${sources.size}", "已关联 ${linked.size}"),
                        secondary = linkedOnly, onSelect = { linkedOnly = it },
                        sortable = !busy && sources.size > 1, onSort = { sorting = true },
                    )
                    Text(
                        if (busy) refresh.status.ifBlank { "正在刷新节目单…" }
                        else if (linkedOnly) "这里显示订阅源中指定的节目单，包含已归档的订阅源"
                        else "未单独关联节目单的订阅源使用默认来源",
                        color = if (busy) colors.primary else colors.onSurfaceVariantSummary,
                        fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                    )
                    if (visible.isEmpty()) {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(if (linkedOnly) "暂无关联的节目单" else "还没有节目单来源", color = colors.onSurfaceVariantSummary)
                            if (!linkedOnly) {
                                TextButton(
                                    text = "添加节目单来源",
                                    onClick = { target = null; editing = true },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                            }
                        }
                    } else {
                        val listState = if (linkedOnly) linkedList else allList
                        val padding = sourceListContentPadding()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().mobileScrollBar(listState, padding.calculateBottomPadding()),
                            contentPadding = padding,
                        ) {
                            itemsIndexed(visible, key = { _, source -> source.url }) { index, source ->
                                val updating = progress[source.url]
                                val revision = refresh.revision(source)
                                LaunchedEffect(source, revision, updating != null) {
                                    if (updating == null && statistics[source]?.revision != revision) {
                                        val info = try {
                                            withContext(Dispatchers.IO) { EpgRepository(source).getCachedInfo() }
                                        } catch (e: Exception) {
                                            ensureActive()
                                            null
                                        }
                                        statistics[source] = GuideStats(revision, info)
                                    }
                                }
                                val info = statistics[source]?.info
                                val count = bindings[source.url] ?: 0
                                val summary = when {
                                    info != null -> "${info.channelCount} 频道"
                                    source !in statistics -> "正在读取…"
                                    else -> "暂无缓存"
                                }
                                fun openMenu() {
                                    target = source
                                    menuOpen = true
                                }
                                SourceRow(
                                    modifier = Modifier.animateItem().sourceGroupRow(index, visible.size),
                                    source = item(source, info?.httpValidator?.label), enabled = !busy,
                                    description = if (count == 0) summary else "$summary · 关联 $count 个订阅源",
                                    updatedAt = info?.updatedAt,
                                    activity = updating?.label() ?: if (refresh.active == source) "处理中…" else null,
                                    showRefresh = source in statistics && info == null,
                                    onSelect = { if (source.url == current.url) openMenu() else select(source) },
                                    onRefresh = { refresh.refresh(listOf(source)) },
                                    onMenu = ::openMenu,
                                )
                            }
                        }
                    }
                }
            }
            target?.let { source ->
                val info = statistics[source]?.info
                val count = bindings[source.url] ?: 0
                val extraDetails = buildList {
                    add("关联订阅源" to "$count 个")
                    info?.httpValidator?.let { add("校验方式" to it.label) }
                }
                SourceActionsSheet(
                    show = menuOpen, source = item(source, info?.httpValidator?.label),
                    addressLabel = "节目单链接", cacheBytes = info?.cacheBytes, updatedAt = info?.updatedAt,
                    extraDetails = extraDetails,
                    actions = GuideAction.entries.filterNot { it == GuideAction.Default && source.url == current.url },
                    actionLabel = { it.label }, destructive = GuideAction.Delete,
                    onDismiss = { menuOpen = false },
                    onAction = { action ->
                        if (menuOpen && !busy && source in sources) {
                            menuOpen = false
                            when (action) {
                                GuideAction.Default -> select(source)
                                GuideAction.Refresh -> refresh.refresh(listOf(source))
                                GuideAction.Edit -> editing = true
                                GuideAction.Copy -> scope.launch { clipboard.copySourceUrl("节目单链接", source.url) }
                                GuideAction.Delete, GuideAction.Clear -> confirm = action
                            }
                        }
                    },
                )
                val deleting = confirm == GuideAction.Delete
                MobileGlassDialog(
                    show = confirm != null,
                    title = if (deleting) "删除节目单来源" else "清除缓存",
                    summary = if (deleting) buildString {
                        append("确定要删除“${source.name}”吗？")
                        if (count > 0) append("将解除 $count 个订阅源与它的关联。")
                        if (source.url == current.url) {
                            val next = sources.firstOrNull { it.url != current.url }
                            append(if (next == null) "删除后将没有默认节目单。" else "默认节目单将改为“${next.name}”。")
                        }
                    } else "清除“${source.name}”的节目单缓存？来源和订阅关联将保留。",
                    onDismissRequest = { confirm = null },
                ) {
                    MobileDialogButtonRow(
                        dismissText = "取消",
                        onDismiss = { confirm = null },
                        confirmText = if (deleting) "删除" else "清除",
                        onConfirm = {
                            if (confirm == null || busy || source !in sources) return@MobileDialogButtonRow
                            confirm = null
                            if (deleting) {
                                settings.deleteEpgSource(source)
                                statistics.remove(source)
                                if (linked.size == 1) linkedOnly = false
                                onReload()
                                Snackbar.show("已删除节目单：${source.name}")
                            } else refresh.clear(source)
                        },
                    )
                }
            }
            SourceEditorSheet(
                show = editing,
                title = if (target == null) "添加节目单来源" else "编辑节目单来源",
                onDismiss = { editing = false },
            ) { padding ->
                val old = target
                val name = remember(old) { TextFieldState(old?.name.orEmpty()) }
                val url = remember(old) { TextFieldState(old?.url.orEmpty()) }
                var validation by remember(name.text, url.text) { mutableStateOf<String?>(null) }
                SourceEditorForm(
                    headerPadding = padding, editName = name, editUrl = url,
                    nameLabel = "节目单名称", nameHint = "例如 央视节目单",
                    urlLabel = "XMLTV 链接（XML 或 XML.GZ）", urlHint = "https://example.com/epg.xml.gz",
                    validation = validation, onDismiss = { editing = false },
                    onSave = save@{ refreshNow ->
                        if (!editing || busy || old != null && old !in sources) return@save
                        val updated = try {
                            val checked = EpgSourceCatalog.prepare(
                                name.text.toString(), url.text.toString(), sources.filter { it != old },
                            )
                            settings.saveEpgSource(old, checked)
                            checked
                        } catch (e: IllegalArgumentException) {
                            validation = e.message ?: "请检查节目单名称和链接"
                            return@save
                        }
                        editing = false
                        if (refreshNow) refresh.refresh(listOf(updated)) else Snackbar.show("节目单来源已保存")
                    },
                ) {
                    val count = bindings[old?.url] ?: 0
                    if (count > 0) {
                        Text(
                            "修改链接后，关联的 $count 个订阅源会同步使用新地址。",
                            fontSize = 13.sp, color = colors.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
