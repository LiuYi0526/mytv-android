package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCatalog
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceEdit
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.tv.ui.material.*
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.components.LAN_SERVER_UNAVAILABLE
import top.yogiczy.mytv.tv.ui.screen.components.Qrcode
import top.yogiczy.mytv.tv.ui.screen.components.rememberLanServerUrl
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsCategoryTitle
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSplitRightHeader
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsTextEditor
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
fun SettingsIptvSourceDetailScreen(
    original: IptvSource?,
    sources: List<IptvSource>,
    epgSources: List<EpgSource>,
    defaultEpgSource: EpgSource,
    isCurrent: Boolean,
    isArchived: Boolean = false,
    onSave: (IptvSource) -> Unit,
    onSetCurrent: () -> Unit,
    onUpdate: suspend () -> Unit,
    onArchive: () -> Unit = {},
    onRestore: () -> Unit = {},
    onClearCache: suspend () -> Unit = {},
    onDelete: () -> Unit,
    onBackPressed: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(original?.url.orEmpty()) }
    var epg by rememberSaveable { mutableStateOf(original?.epgUrls?.joinToString("\n").orEmpty()) }
    var epgManuallyEdited by rememberSaveable { mutableStateOf(false) }
    var detectingEpg by remember { mutableStateOf(false) }
    var detectionMessage by remember { mutableStateOf("填写订阅链接后自动识别节目单") }
    var deleting by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val popupManager = LocalPopupManager.current
    val deleteFocus = remember { FocusRequester() }

    LaunchedEffect(url) {
        if (original != null) return@LaunchedEffect
        if (!epgManuallyEdited) epg = ""
        detectionMessage = "填写订阅链接后自动识别节目单"
        if (url.isBlank()) return@LaunchedEffect
        val source = runCatching {
            IptvSourceEdit.prepare(IptvSource(), name.ifBlank { "订阅源" }, url, "", emptyList())
        }.getOrNull() ?: return@LaunchedEffect
        detectingEpg = true
        detectionMessage = "正在识别节目单…"
        try {
            val detected = IptvRepository(source).withDetectedEpgUrls(Configs.iptvSourceCacheTime).epgUrls
            // A response for this URL may finish after the user has supplied their own guides.
            if (!epgManuallyEdited) epg = detected.joinToString("\n")
            detectionMessage = if (detected.isEmpty()) "未识别到节目单，可手动填写或直接添加"
                else "已自动识别 ${detected.size} 个节目单链接"
        } finally {
            detectingEpg = false
        }
    }

    fun save() {
        if (detectingEpg && epg.isBlank()) {
            Snackbar.show("正在识别节目单，请稍候")
            return
        }
        val updated = try {
            IptvSourceEdit.prepare(original ?: IptvSource(), name, url, epg, sources.filter { it != original })
        } catch (ex: Exception) {
            Snackbar.show(ex.message ?: "请检查输入内容", type = SnackbarType.ERROR)
            return
        }
        onSave(updated)
    }

    SourceDetailLayout(
        adding = original == null,
        showBackButton = sources.isNotEmpty(),
        headerExtra = null,
        onBackPressed = onBackPressed,
    ) { firstFocus ->
        item {
            SourceEditField(
                modifier = Modifier.focusRequester(firstFocus).focusOnLaunched(),
                title = "订阅源名称", value = name, hint = "请输入名称",
                compact = original == null,
                description = "用于区分不同订阅源的名称，请勿重复。",
                onChange = { name = it },
            )
        }
        item {
            SourceEditField(
                title = "订阅源链接", value = url, hint = "请输入订阅源链接",
                compact = original == null,
                description = "订阅源的链接地址，支持网络链接或本地文件路径。",
                uri = true, allowPaste = true, onChange = { url = it },
            )
        }
        item {
            SourceEpgField(
                epgUrls = epg.lineSequence().filter { it.isNotBlank() }.toList(),
                sources = EpgSourceCatalog.register(epgSources, epg.lines(), "${name.ifBlank { "订阅源" }} 节目单"),
                defaultSource = defaultEpgSource,
                compact = original == null,
                onChange = { epgManuallyEdited = true; epg = it.joinToString("\n") },
            )
        }
        if (original == null) item {
            Text(
                if (epgManuallyEdited) "使用所选节目单；未指定时使用默认节目单" else detectionMessage,
                modifier = Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall,
            )
        }
        item { Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))) }
        item { SettingsListItem(headlineContent = if (original == null) "添加订阅源" else "编辑订阅源", supportingContent = "保存以上修改", onSelect = ::save) }
        if (original != null) {
            if (isArchived) {
                item {
                    SettingsListItem(
                        headlineContent = "恢复订阅源",
                        supportingContent = "重新启用此订阅源并参与刷新",
                        onSelect = onRestore,
                    )
                }
            } else {
                item {
                    SettingsListItem(
                        headlineContent = if (updating) "更新中…" else "更新订阅源",
                        supportingContent = "重新获取已保存订阅源的频道列表",
                        onSelect = {
                            if (!updating) {
                                updating = true
                                scope.launch {
                                    try {
                                        onUpdate()
                                        Snackbar.show("订阅源已更新")
                                    } catch (ex: CancellationException) {
                                        throw ex
                                    } catch (ex: Exception) {
                                        Snackbar.show("更新失败：${ex.message ?: "请稍后重试"}", type = SnackbarType.ERROR)
                                    } finally {
                                        updating = false
                                    }
                                }
                            }
                        },
                    )
                }
                if (!isCurrent) item {
                    SettingsListItem(headlineContent = "设为当前订阅源", onSelect = onSetCurrent)
                }
                item {
                    SettingsListItem(
                        headlineContent = "归档订阅源",
                        supportingContent = "保留订阅配置与缓存，暂停自动刷新",
                        onSelect = onArchive,
                    )
                }
            }
            item {
                SettingsListItem(
                    headlineContent = if (clearingCache) "清除缓存中…" else "清除订阅源缓存",
                    supportingContent = "清除本地频道列表缓存，保留订阅源配置",
                    onSelect = {
                        if (!clearingCache) {
                            clearingCache = true
                            scope.launch {
                                try {
                                    onClearCache()
                                    Snackbar.show("订阅源缓存已清除")
                                } finally {
                                    clearingCache = false
                                }
                            }
                        }
                    },
                )
            }
            item {
                SettingsListItem(
                    modifier = Modifier.focusRequester(deleteFocus), headlineContent = "删除订阅源",
                    onSelect = { popupManager.push(deleteFocus, true); deleting = true },
                )
            }
        }
    }
    SimplePopup(visibleProvider = { deleting }, onDismissRequest = { deleting = false }) {
        Drawer(modifier = Modifier.width(440.dp), position = DrawerPosition.Center, header = { Text("删除订阅源") }, onDismissRequest = { deleting = false }) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("确定删除“${original?.name}”吗？" + if (isCurrent) "删除后将切换到其他可用订阅源。" else "")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SourceDialogButton("取消", onClick = { deleting = false }, modifier = Modifier.focusOnLaunched())
                    SourceDialogButton("删除", onClick = { deleting = false; onDelete() })
                }
            }
        }
    }
}

@Composable
internal fun SourceDetailLayout(
    adding: Boolean,
    headerExtra: @Composable (() -> Unit)?,
    onBackPressed: () -> Unit,
    showBackButton: Boolean = true,
    addTitle: String = "添加订阅源",
    editTitle: String = "订阅源",
    qrUrlSuffix: String = "",
    qrDescription: String = "使用手机扫码配置订阅源",
    content: LazyListScope.(FocusRequester) -> Unit,
) {
    if (!adding) {
        SettingsCategoryScreen(header = { Text(editTitle) }, headerExtra = headerExtra,
            onBackPressed = onBackPressed, content = content)
        return
    }
    val padding = rememberChildPadding()
    val inSplitPane = LocalSettingsSplitPane.current
    val categoryTitle = LocalSettingsCategoryTitle.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val firstFocus = remember { FocusRequester() }
    val qrUrl = rememberLanServerUrl()?.plus(qrUrlSuffix)

    val addBody: @Composable (PaddingValues) -> Unit = { bodyPadding ->
        Row(
            Modifier.fillMaxSize().padding(bodyPadding),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            BoxWithConstraints(Modifier.weight(if (inSplitPane) 0.38f else 0.42f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val qrSize = minOf(maxWidth - 16.dp, maxHeight - 100.dp, if (inSplitPane) 200.dp else 250.dp).coerceAtLeast(64.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("扫码添加", style = MaterialTheme.typography.titleMedium)
                    if (qrUrl == null) {
                        Text(LAN_SERVER_UNAVAILABLE, textAlign = TextAlign.Center)
                    } else {
                        Qrcode(Modifier.size(qrSize), text = qrUrl)
                        Text(qrDescription, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Text(qrUrl, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
            Column(Modifier.weight(if (inSplitPane) 0.62f else 0.58f).fillMaxHeight()) {
                Text("手动配置", Modifier.padding(start = 12.dp, bottom = 10.dp), style = MaterialTheme.typography.titleMedium)
                PaddedLazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { content(firstFocus) }
            }
        }
    }

    if (inSplitPane) {
        SideEffect {
            enterRegistrar?.invoke { firstFocus.saveRequestFocus() }
        }
        DisposableEffect(enterRegistrar) {
            onDispose { enterRegistrar?.invoke(null) }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            SettingsSplitRightHeader(
                title = categoryTitle ?: addTitle,
                headerExtra = headerExtra,
            )
            Box(modifier = Modifier.weight(1f)) {
                addBody(PaddingValues(start = 8.dp, top = 4.dp, end = padding.end, bottom = padding.bottom))
            }
        }
        return
    }

    AppScreen(header = { Text(addTitle) }, canBack = showBackButton, onBackPressed = onBackPressed) {
        addBody(padding.copy(top = 10.dp).paddingValues)
    }
}

@Composable
internal fun SourceEditField(
    modifier: Modifier = Modifier,
    title: String, value: String, hint: String, description: String,
    multiline: Boolean = false, uri: Boolean = false,
    allowPaste: Boolean = false,
    compact: Boolean = false,
    onChange: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val popupManager = LocalPopupManager.current
    val open = { popupManager.push(focus, true); visible = true }
    if (compact) ListItem(
        modifier = modifier.focusRequester(focus).handleKeyEvents(onSelect = open),
        selected = false, onClick = {},
        shape = ListItemDefaults.shape(shape = RoundedCornerShape(12.dp)),
        scale = ListItemDefaults.scale(focusedScale = 1.01f),
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
            focusedContainerColor = MaterialTheme.colorScheme.onSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContentColor = MaterialTheme.colorScheme.surface,
        ),
        headlineContent = { Text(title) },
        supportingContent = { Text(value.ifBlank { hint }, maxLines = if (multiline) 2 else 1, overflow = TextOverflow.Ellipsis) },
    ) else SettingsListItem(
        modifier = modifier.focusRequester(focus), headlineContent = title, supportingContent = description,
        trailingContent = {
            Text(
                text = value.ifBlank { hint }, modifier = Modifier.widthIn(max = 410.dp),
                maxLines = if (multiline) 2 else 1, overflow = TextOverflow.Ellipsis,
                color = LocalContentColor.current.copy(alpha = if (value.isBlank()) 0.5f else 1f),
            )
        },
        trailingIcon = Icons.Default.ChevronRight, onSelect = open,
    )
    SimplePopup(visibleProvider = { visible }, onDismissRequest = { visible = false }) {
        SettingsTextEditor(
            title = title,
            initial = value,
            multiline = multiline,
            uri = uri,
            allowPaste = allowPaste,
            onDismiss = { visible = false },
            onConfirm = { onChange(it); visible = false },
        )
    }
}

@Composable
internal fun SourceDialogButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.handleKeyEvents(onSelect = onClick)) { Text(text) }
}
