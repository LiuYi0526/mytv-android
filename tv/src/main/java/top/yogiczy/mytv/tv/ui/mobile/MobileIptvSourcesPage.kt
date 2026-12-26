package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceCacheInfo
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Owned by MobileApp so returning to the channel list doesn't cancel a batch.
internal class MobileSourceRefresh(private val scope: CoroutineScope) {
    var active by mutableStateOf<IptvSource?>(null)
        private set
    var progress by mutableStateOf("")
        private set
    var fraction by mutableFloatStateOf(0f)
        private set
    private val revisions = mutableStateMapOf<IptvSource, Int>()
    private val failures = mutableStateMapOf<IptvSource, String>()

    private var pendingSelection by mutableStateOf<IptvSource?>(null)

    fun consumePendingSelection(source: IptvSource): Boolean {
        val pending = pendingSelection == source
        pendingSelection = null
        return pending
    }

    fun save(
        settings: SettingsViewModel,
        old: IptvSource?,
        updated: IptvSource,
        refreshNow: Boolean,
        onAddressChanged: () -> Unit,
        onRefreshed: () -> Unit,
    ) {
        if (active != null || old != null && old !in settings.iptvSourceList) return
        val current = settings.saveIptvSource(old, updated)
        settings.refresh()
        if (current) {
            if (old?.url != updated.url) onAddressChanged()
            pendingSelection = updated
        }
        if (refreshNow) {
            refresh(listOf(updated), settings, onRefreshed)
        } else {
            Snackbar.show("订阅源已保存")
        }
    }

    fun revision(source: IptvSource) = revisions[source] ?: 0
    fun failure(source: IptvSource) = failures[source]

    fun refresh(sources: List<IptvSource>, settings: SettingsViewModel, onReload: () -> Unit) {
        if (active != null || sources.isEmpty()) return
        scope.launch {
            var failed = 0
            var refreshedCurrent: IptvSource? = null
            try {
                sources.forEachIndexed { index, source ->
                    active = source
                    progress = "正在刷新 ${index + 1}/${sources.size}"
                    fraction = (index + 1f) / sources.size
                    failures.remove(source)
                    try {
                        withContext(Dispatchers.IO) { IptvRepository(source).getChannelGroupList(0) }
                        revisions[source] = revision(source) + 1
                        if (source == settings.iptvSourceCurrent) refreshedCurrent = source
                    } catch (e: Exception) {
                        ensureActive()
                        failed++
                        failures[source] = refreshError(source, e)
                    }
                }
            } finally {
                active = null
                fraction = 0f
                progress = ""
            }
            if (refreshedCurrent == settings.iptvSourceCurrent) {
                pendingSelection = null
                onReload()
            }
            if (failed == 0) {
                Snackbar.show("已刷新 ${sources.size} 个订阅源")
            } else {
                Snackbar.show("刷新成功 ${sources.size - failed} 个，失败 $failed 个", type = SnackbarType.ERROR)
            }
        }
    }

    fun clear(source: IptvSource) {
        if (active != null) return
        scope.launch {
            active = source
            progress = "正在清除缓存"
            try {
                withContext(Dispatchers.IO) { IptvRepository(source).clearCache() }
                failures.remove(source)
                revisions[source] = revision(source) + 1
                Snackbar.show("已清除订阅源缓存")
            } catch (e: Exception) {
                ensureActive()
                Snackbar.show("清除缓存失败", type = SnackbarType.ERROR)
            } finally {
                active = null
                progress = ""
            }
        }
    }
}

// Exception messages may contain the complete subscription URL, including access tokens.
private fun refreshError(source: IptvSource, error: Exception): String {
    val reason = when (generateSequence<Throwable>(error) { it.cause }.last()) {
        is SocketTimeoutException -> "连接超时"
        is UnknownHostException -> "域名解析失败"
        is ConnectException -> "无法连接服务器"
        is FileNotFoundException -> "找不到文件"
        else -> when {
            source.isLocal -> "请检查文件和格式"
            error.message == "订阅源没有可用频道" -> "没有可用频道"
            error.message == "订阅源内容为空" -> "订阅源内容为空"
            error.message?.startsWith("未知直播源格式") == true -> "不支持的订阅源格式"
            else -> "请检查链接或网络"
        }
    }
    return "刷新失败 · $reason"
}

private data class SourceStats(val revision: Int, val info: IptvSourceCacheInfo?)

private enum class SourceAction(val label: String) {
    Refresh("刷新"), Edit("编辑"), Archive("归档"), Restore("恢复"), Copy("复制链接"), Clear("清除缓存"), Delete("删除"),
}

@Composable
internal fun MobileIptvSourcesPage(
    settingsViewModel: SettingsViewModel,
    refresh: MobileSourceRefresh,
    onReload: () -> Unit,
    onRefreshed: () -> Unit,
    onAddressChanged: () -> Unit,
    onBack: () -> Unit,
) {
    val sources = settingsViewModel.iptvSourceList
    val current = settingsViewModel.iptvSourceCurrent
    val busy = refresh.active != null
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<IptvSource?>(null) }
    val statistics = remember { mutableStateMapOf<IptvSource, SourceStats>() }
    var menuOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<SourceAction?>(null) }
    var archived by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    val activeListState = rememberLazyListState()
    val archivedListState = rememberLazyListState()
    fun backOrFinish() {
        when {
            sorting -> sorting = false
            archived -> archived = false
            else -> onBack()
        }
    }
    val back = rememberMobileBackPreview(
        enabled = !editing && confirm == null && !menuOpen,
        previewEnabled = !sorting && !archived,
        onBack = ::backOrFinish,
    )
    val colors = MiuixTheme.colorScheme
    val backdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settingsViewModel.uiMobileBlurEnabled) {
        rememberLayerBackdrop(backgroundColor = colors.background)
    } else null
    val scene = remember(backdrop) { backdrop?.let(::MobileGlassScene) }

    fun select(source: IptvSource) {
        val needsReload = refresh.consumePendingSelection(source)
        if (source == current) {
            if (needsReload) onReload()
            return
        }
        settingsViewModel.iptvSourceCurrent = source
        settingsViewModel.iptvChannelGroupHiddenList = emptySet()
        settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
        onReload()
    }

    fun item(source: IptvSource) = SourceItem(source, source.name, source.url, "当前".takeIf { source == current })

    fun restore(source: IptvSource) {
        if (busy || source !in sources.archived) return
        settingsViewModel.iptvSourceList = sources.restore(source)
        if (sources.isEmpty()) select(source)
        if (sources.archived.size == 1) archived = false
        Snackbar.show("已恢复订阅源：${source.name}")
    }

    CompositionLocalProvider(LocalMobileGlassScene provides scene) {
        Box(Modifier.fillMaxSize().mobileBackPreview(back).pointerInput(Unit) { /* Block taps through to tabs. */ }) {
            Column(
                Modifier.fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(colors.background)
                    .statusBarsPadding(),
            ) {
                SourcePageHeader(
                    title = if (sorting) "订阅源排序" else "订阅源管理",
                    sorting = sorting, busy = busy, canRefresh = !busy && sources.isNotEmpty(),
                    addLabel = "添加订阅源", showActions = !archived, onBack = ::backOrFinish,
                    onRefresh = { refresh.refresh(sources, settingsViewModel, onRefreshed) },
                    onAdd = { target = null; editing = true },
                )
                if (sorting) {
                    Text(
                        "拖动右侧手柄或点击箭头调整顺序", fontSize = 14.sp, color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                    SourceOrderList(sources.map(::item)) { settingsViewModel.iptvSourceList = sources.copy(value = it) }
                } else {
                    SourceFilters(
                        labels = listOf("启用中 ${sources.size}", "已归档 ${sources.archived.size}"),
                        secondary = archived, onSelect = { archived = it },
                        sortable = !busy && sources.size > 1, onSort = { sorting = true },
                    )
                    if (archived || busy) {
                        Text(
                            if (archived) "保留配置和缓存，暂停自动刷新" else "${refresh.progress} · ${refresh.active?.name.orEmpty()}",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (archived) colors.onSurfaceVariantSummary else colors.primary,
                            fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                        )
                        if (!archived && refresh.fraction > 0f) {
                            Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)
                                .fillMaxWidth().height(3.dp).background(colors.primary.copy(alpha = 0.12f))) {
                                Box(Modifier.fillMaxWidth(refresh.fraction).height(3.dp).background(colors.primary))
                            }
                        }
                    }
                    val visible = if (archived) sources.archived else sources.value
                    if (visible.isEmpty()) {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(if (archived) "暂无归档" else "还没有启用的订阅源", color = colors.onSurfaceVariantSummary)
                            if (!archived) {
                                TextButton(
                                    text = "添加订阅源",
                                    onClick = { target = null; editing = true },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                            }
                        }
                    } else {
                        val listState = if (archived) archivedListState else activeListState
                        val padding = sourceListContentPadding()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().mobileScrollBar(listState, padding.calculateBottomPadding()),
                            contentPadding = padding,
                        ) {
                            itemsIndexed(visible, key = { _, source -> source.name }) { index, source ->
                                val revision = refresh.revision(source)
                                LaunchedEffect(source, revision) {
                                    if (statistics[source]?.revision != revision) {
                                        val info = try {
                                            IptvRepository(source).getCachedInfo()
                                        } catch (e: Exception) {
                                            ensureActive()
                                            null
                                        }
                                        statistics[source] = SourceStats(revision, info)
                                    }
                                }
                                val stats = statistics[source]
                                val info = stats?.info
                                SourceRow(
                                    modifier = Modifier.animateItem().sourceGroupRow(index, visible.size),
                                    source = item(source),
                                    enabled = !busy,
                                    archived = archived,
                                    description = when {
                                        info != null -> "${info.channelCount} 频道 · ${info.groupCount} 分组"
                                        stats == null -> "正在读取…"
                                        stats.revision > 0 -> "缓存已清除"
                                        else -> "尚未刷新"
                                    },
                                    updatedAt = info?.updatedAt,
                                    showRefresh = stats != null && info == null,
                                    activity = if (source == refresh.active) {
                                        if (refresh.fraction > 0f) "正在刷新…" else "正在清除…"
                                    } else null,
                                    failure = refresh.failure(source),
                                    onSelect = {
                                        if (source == current) { target = source; menuOpen = true }
                                        else { select(source); onBack() }
                                    },
                                    onRestore = { restore(source) },
                                    onRefresh = { refresh.refresh(listOf(source), settingsViewModel, onRefreshed) },
                                    onMenu = { target = source; menuOpen = true },
                                )
                            }
                        }
                    }
                }
            }
            target?.let { source ->
                val info = statistics[source]?.info
                SourceActionsSheet(
                    show = menuOpen, source = item(source),
                    addressLabel = if (source.isLocal) "本地路径" else "订阅链接",
                    cacheBytes = info?.cacheBytes, updatedAt = info?.updatedAt,
                    actions = if (archived) {
                        listOf(SourceAction.Restore, SourceAction.Copy, SourceAction.Clear, SourceAction.Delete)
                    } else SourceAction.entries.filterNot { it == SourceAction.Restore },
                    actionLabel = { if (it == SourceAction.Delete) "删除订阅源" else it.label },
                    destructive = SourceAction.Delete,
                    onDismiss = { menuOpen = false },
                    onAction = { action ->
                        if (menuOpen && !busy && source in (if (archived) sources.archived else sources.value)) {
                            menuOpen = false
                            when (action) {
                                SourceAction.Refresh -> refresh.refresh(listOf(source), settingsViewModel, onRefreshed)
                                SourceAction.Edit -> editing = true
                                SourceAction.Restore -> restore(source)
                                SourceAction.Copy -> scope.launch { clipboard.copySourceUrl("订阅源链接", source.url) }
                                SourceAction.Archive, SourceAction.Clear, SourceAction.Delete -> confirm = action
                            }
                        }
                    },
                )
            }

            MobileIptvSourceEditor(
                show = editing,
                editingSource = target,
                settingsViewModel = settingsViewModel,
                onSave = { updated, refreshNow ->
                    if (editing) {
                        editing = false
                        refresh.save(settingsViewModel, target, updated, refreshNow, onAddressChanged, onRefreshed)
                    }
                },
                onDismiss = { editing = false },
            )
            val name = target?.name.orEmpty()
            val fallback = sources.firstOrNull { it != target }
            MobileGlassDialog(
                show = confirm != null,
                title = when (confirm) {
                    SourceAction.Archive -> "归档订阅源"
                    SourceAction.Delete -> "删除订阅源"
                    else -> "清除缓存"
                },
                summary = when (confirm) {
                    SourceAction.Archive -> "归档“$name”后保留配置和缓存，暂停刷新。" + when {
                        target != current -> ""
                        fallback != null -> "将切换到“${fallback.name}”。"
                        else -> "归档后将没有启用的订阅源。"
                    }
                    SourceAction.Delete -> "确定要删除“$name”吗？"
                    else -> "清除“$name”的频道缓存？订阅源配置将保留。"
                },
                onDismissRequest = { confirm = null },
            ) {
                MobileDialogButtonRow(
                    dismissText = "取消",
                    onDismiss = { confirm = null },
                    confirmText = if (confirm == SourceAction.Clear) "清除" else confirm?.label.orEmpty(),
                    onConfirm = {
                        val source = target
                        val action = confirm ?: return@MobileDialogButtonRow
                        confirm = null
                        if (source == null || source !in sources.all || busy) return@MobileDialogButtonRow
                        if (action == SourceAction.Clear) {
                            refresh.clear(source)
                        } else {
                            val remaining = if (action == SourceAction.Archive) sources.archive(source) else sources.remove(source)
                            settingsViewModel.iptvSourceList = remaining
                            if (source == current) select(remaining.firstOrNull() ?: IptvSource())
                            if (remaining.archived.isEmpty()) archived = false
                            Snackbar.show("已${action.label}订阅源：${source.name}")
                        }
                    },
                )
            }
        }
    }
}
