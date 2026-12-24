package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceEdit
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.media.PlaybackSeekSteps
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.UiLayoutMode
import top.yogiczy.mytv.core.util.utils.headersValid
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.sync.CloudSync
import top.yogiczy.mytv.tv.sync.CloudSyncData
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screen.components.LAN_SERVER_UNAVAILABLE
import top.yogiczy.mytv.tv.ui.screen.components.Qrcode
import top.yogiczy.mytv.tv.ui.screen.components.rememberLanServerUrl
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

private fun LazyListScope.settingsGroup(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    item {
        if (title != null) {
            SmallTitle(
                text = title,
                modifier = Modifier.semantics { heading() },
                insideMargin = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
            )
        }
        Card(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SettingValue(value: String) {
    Text(
        value,
        modifier = Modifier.widthIn(max = 144.dp),
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SettingsScaffold(
    bottomContentPadding: Dp,
    content: LazyListScope.() -> Unit,
) {
    val scroll = MiuixScrollBehavior()
    val version = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    // Only record the list. The navigation backdrop also contains the top bar itself.
    val backdrop = if (isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    } else null

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val barModifier = Modifier.testTag("mobileSettingsTopBar").semantics { heading() }
            if (backdrop != null) {
                GlassTopAppBar(
                    modifier = barModifier,
                    title = "设置",
                    subtitle = version,
                    scrollBehavior = scroll,
                    backdrop = backdrop,
                    progressiveBlur = true,
                )
            } else {
                TopAppBar(modifier = barModifier, title = "设置", subtitle = version, scrollBehavior = scroll)
            }
        },
    ) { innerPadding ->
        Box(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(onOffsetChanged = { scroll.state.overscrollOffset = it })
                    .nestedScroll(scroll.nestedScrollConnection),
                overscrollEffect = null,
                contentPadding = innerPadding + PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = bottomContentPadding + 16.dp,
                ),
                content = content,
            )
        }
    }
}

@Composable
internal fun MobileSettingsTab(
    channelGroupList: ChannelGroupList,
    settingsViewModel: SettingsViewModel,
    updateViewModel: UpdateViewModel,
    externalOpenSourceTrigger: Int,
    bottomContentPadding: Dp = 0.dp,
    onReload: () -> Unit,
    onUpdateEpgSource: (EpgSource) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val showSourceSheet = remember { mutableStateOf(false) }
    val showGroupSheet = remember { mutableStateOf(false) }
    val showEpgSourceSheet = remember { mutableStateOf(false) }
    val showLanDialog = remember { mutableStateOf(false) }
    val showUaDialog = remember { mutableStateOf(false) }
    val showHeadersDialog = remember { mutableStateOf(false) }
    val showMirrorSheet = remember { mutableStateOf(false) }

    LaunchedEffect(externalOpenSourceTrigger) {
        if (externalOpenSourceTrigger > 0) {
            showSourceSheet.value = true
        }
    }

    val lanUrl = rememberLanServerUrl()

    SettingsScaffold(bottomContentPadding) {
        settingsGroup {
            val layoutModes = UiLayoutMode.entries
            MobileGlassDropdown(
                title = "界面模式",
                items = layoutModes.map { it.label },
                selectedIndex = layoutModes.indexOf(settingsViewModel.uiLayoutMode).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.uiLayoutMode = layoutModes[idx]
                },
            )
            val supportsPredictiveBack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            SwitchPreference(
                title = "预测性返回",
                summary = if (supportsPredictiveBack) null else "需要 Android 14 或更高版本",
                enabled = supportsPredictiveBack,
                checked = supportsPredictiveBack && settingsViewModel.uiMobilePredictiveBack,
                onCheckedChange = { settingsViewModel.uiMobilePredictiveBack = it },
            )
        }

        settingsGroup("频道与节目单") {
            SwitchPreference(
                title = "显示频道台标",
                checked = settingsViewModel.uiShowChannelLogo,
                onCheckedChange = { settingsViewModel.uiShowChannelLogo = it },
            )
            SwitchPreference(
                title = "显示节目单实时进度条",
                checked = settingsViewModel.uiShowEpgProgrammeProgress,
                onCheckedChange = { settingsViewModel.uiShowEpgProgrammeProgress = it },
            )
            ArrowPreference(
                title = "频道分组显示",
                endActions = {
                    val hidden = settingsViewModel.iptvChannelGroupHiddenList.size
                    SettingValue(if (hidden == 0) "全部 ${channelGroupList.size} 个" else "已隐藏 $hidden 个")
                },
                onClick = { showGroupSheet.value = true },
            )
            SwitchPreference(
                title = "合并相似频道",
                checked = settingsViewModel.iptvSimilarChannelMerge,
                onCheckedChange = {
                    settingsViewModel.iptvSimilarChannelMerge = it
                    onReload()
                },
            )
            SwitchPreference(
                title = "启用节目单 (EPG)",
                checked = settingsViewModel.epgEnable,
                onCheckedChange = {
                    settingsViewModel.epgEnable = it
                    onReload()
                },
            )
        }

        settingsGroup("来源管理") {
            ArrowPreference(
                title = "订阅源管理",
                endActions = { SettingValue(settingsViewModel.iptvSourceCurrent.name.ifBlank { "未配置" }) },
                onClick = { showSourceSheet.value = true },
            )
            ArrowPreference(
                title = "节目单来源管理",
                endActions = { SettingValue(settingsViewModel.epgSourceCurrent.name.ifBlank { "未配置" }) },
                onClick = { showEpgSourceSheet.value = true },
            )
            ArrowPreference(
                title = "重新加载订阅与节目单",
                onClick = onReload,
            )
            ArrowPreference(
                title = "局域网网页配置",
                endActions = { SettingValue(lanUrl?.removePrefix("http://")?.trimEnd('/') ?: "暂无地址") },
                onClick = { showLanDialog.value = true },
            )
        }

        settingsGroup("播放器") {
            val cores = Configs.VideoPlayerCore.entries
            MobileGlassDropdown(
                title = "播放内核",
                items = cores.map { it.label },
                selectedIndex = cores.indexOf(settingsViewModel.videoPlayerCore).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.videoPlayerCore = cores[idx]
                },
            )

            val renderModes = Configs.VideoPlayerRenderMode.entries
            MobileGlassDropdown(
                title = "视频渲染视图",
                items = renderModes.map { it.label },
                selectedIndex = renderModes.indexOf(settingsViewModel.videoPlayerRenderMode).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.videoPlayerRenderMode = renderModes[idx]
                },
            )

            val displayModes = VideoPlayerDisplayMode.entries
            MobileGlassDropdown(
                title = "默认画面比例",
                items = displayModes.map { it.label },
                selectedIndex = displayModes.indexOf(settingsViewModel.videoPlayerDisplayMode).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    settingsViewModel.videoPlayerDisplayMode = displayModes[idx]
                },
            )
            SwitchPreference(
                title = "返回桌面自动进入画中画",
                checked = settingsViewModel.appPipEnable,
                onCheckedChange = { settingsViewModel.appPipEnable = it },
            )
        }

        settingsGroup("播放控制") {
            val stepOptions = PlaybackSeekSteps.optionsSeconds
            val stepLabels = stepOptions.map { sec ->
                if (sec >= 60 && sec % 60 == 0) "${sec / 60} 分钟" else "$sec 秒"
            }
            val currentSteps = settingsViewModel.videoPlayerSeekSteps
            MobileGlassDropdown(
                title = "快退和快进步长",
                items = stepLabels,
                selectedIndex = stepOptions.indexOf(currentSteps.buttonForwardSeconds).coerceAtLeast(0),
                onSelectedIndexChange = { idx ->
                    val sec = stepOptions[idx]
                    settingsViewModel.videoPlayerSeekSteps = currentSteps.copy(
                        buttonRewindSeconds = sec,
                        buttonForwardSeconds = sec,
                    ).validated()
                },
            )

            SwitchPreference(
                title = "左右滑动调节进度",
                checked = settingsViewModel.videoPlayerHorizontalSwipeSeek,
                onCheckedChange = { settingsViewModel.videoPlayerHorizontalSwipeSeek = it },
            )
            SwitchPreference(
                title = "回看定位优先重载地址",
                summary = "回看或时移时向服务器重新请求播放区间",
                checked = settingsViewModel.videoPlayerPlaybackReload,
                onCheckedChange = { settingsViewModel.videoPlayerPlaybackReload = it },
            )
        }

        settingsGroup("网络与解码") {
            SwitchPreference(
                title = "多线路自动测速",
                checked = settingsViewModel.videoPlayerLineProbeEnabled,
                onCheckedChange = { settingsViewModel.videoPlayerLineProbeEnabled = it },
            )
            SwitchPreference(
                title = "RTSP 强制使用 TCP",
                checked = settingsViewModel.videoPlayerRtspTcp,
                onCheckedChange = { settingsViewModel.videoPlayerRtspTcp = it },
            )
            SwitchPreference(
                title = "强制音频软解",
                checked = settingsViewModel.videoPlayerForceAudioSoftDecode,
                onCheckedChange = { settingsViewModel.videoPlayerForceAudioSoftDecode = it },
            )
            ArrowPreference(
                title = "User-Agent",
                endActions = { SettingValue(if (settingsViewModel.videoPlayerUserAgent.isBlank()) "默认" else "自定义") },
                onClick = { showUaDialog.value = true },
            )
            ArrowPreference(
                title = "自定义请求头",
                endActions = { SettingValue(if (settingsViewModel.videoPlayerHeaders.isBlank()) "未设置" else "已设置") },
                onClick = { showHeadersDialog.value = true },
            )
        }

        settingsGroup("云同步") {
            ArrowPreference(
                title = "从云端拉取配置",
                summary = "保留本机界面模式",
                endActions = { SettingValue(settingsViewModel.cloudSyncProvider.label) },
                onClick = {
                    scope.launch {
                        try {
                            val data = CloudSync.pull()
                            if (data != CloudSyncData.EMPTY) {
                                data.apply()
                                settingsViewModel.refresh()
                                onReload()
                                Snackbar.show("云端配置拉取成功")
                            } else {
                                Snackbar.show("未获取到有效云端配置", type = SnackbarType.ERROR)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Snackbar.show("云同步拉取失败：${e.message ?: "请检查云同步参数"}", type = SnackbarType.ERROR)
                        }
                    }
                },
            )
            if (settingsViewModel.cloudSyncProvider.supportPush) {
                ArrowPreference(
                    title = "推送当前配置到云端",
                    summary = "上传脱敏后的配置至 ${settingsViewModel.cloudSyncProvider.label}",
                    onClick = {
                        scope.launch {
                            try {
                                val ok = CloudSync.push()
                                if (ok) Snackbar.show("配置已推送到云端")
                                else Snackbar.show("推送失败，请检查云同步令牌与地址", type = SnackbarType.ERROR)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Snackbar.show("推送失败：${e.message ?: "未知错误"}", type = SnackbarType.ERROR)
                            }
                        }
                    },
                )
            }
        }

        settingsGroup("版本更新") {
            val latestVer = updateViewModel.latestRelease.version
            ArrowPreference(
                title = "检查更新",
                summary = if (updateViewModel.checkedChannel == settingsViewModel.updateChannel &&
                    updateViewModel.isUpdateAvailable && latestVer.isNotBlank()) {
                    "发现新版本 v$latestVer"
                } else {
                    null
                },
                onClick = onCheckUpdate,
            )
            MobileGlassDropdown(
                title = "更新通道",
                items = listOf("稳定版", "测试版"),
                selectedIndex = if (settingsViewModel.updateChannel == "beta") 1 else 0,
                onSelectedIndexChange = { index ->
                    val channel = if (index == 1) "beta" else "stable"
                    if (settingsViewModel.updateChannel != channel) {
                        settingsViewModel.updateChannel = channel
                        updateViewModel.clearCheckedRelease()
                    }
                },
            )
            SwitchPreference(
                title = "新版本弹窗提醒",
                checked = settingsViewModel.updateForceRemind,
                onCheckedChange = { settingsViewModel.updateForceRemind = it },
            )
            ArrowPreference(
                title = "GitHub 镜像源",
                endActions = { SettingValue(settingsViewModel.updateGitHubSource.mobileLabel) },
                onClick = { showMirrorSheet.value = true },
            )
        }
    }

    MobileIptvSourcesSheet(
        show = showSourceSheet,
        settingsViewModel = settingsViewModel,
        onReload = onReload,
    )

    MobileChannelGroupVisibilitySheet(
        show = showGroupSheet,
        channelGroupList = channelGroupList,
        settingsViewModel = settingsViewModel,
        onReload = onReload,
    )

    MobileEpgSourcesSheet(
        show = showEpgSourceSheet,
        settingsViewModel = settingsViewModel,
        onUpdateEpgSource = onUpdateEpgSource,
        onReload = onReload,
    )

    MobileLanConfigDialog(
        show = showLanDialog,
        lanUrl = lanUrl,
    )

    MobileTextEditDialog(
        show = showUaDialog,
        title = "编辑 User-Agent",
        description = "留空保存将恢复默认 User-Agent；重新切台播放后生效。",
        initialValue = settingsViewModel.videoPlayerUserAgent,
        multiline = false,
        validate = { null },
        onSave = { raw ->
            settingsViewModel.videoPlayerUserAgent = raw.trim().ifBlank { Constants.VIDEO_PLAYER_USER_AGENT }
            Snackbar.show("User-Agent 已更新")
        },
    )

    MobileTextEditDialog(
        show = showHeadersDialog,
        title = "编辑自定义请求头",
        description = "每行一个“键: 值”，如 Referer: https://example.com/；留空可清空。",
        initialValue = settingsViewModel.videoPlayerHeaders,
        multiline = true,
        validate = { input ->
            if (input.trim().headersValid()) null else "格式有误，请每行按“键: 值”填写且不要留空行"
        },
        onSave = { raw ->
            settingsViewModel.videoPlayerHeaders = raw.trim()
            Snackbar.show("自定义请求头已更新")
        },
    )

    MobileGitHubMirrorSheet(
        show = showMirrorSheet,
        settingsViewModel = settingsViewModel,
    )
}

@Composable
private fun MobileIptvSourcesSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var editingSource by remember { mutableStateOf<IptvSource?>(null) }
    var isEditorOpen by remember { mutableStateOf(false) }
    var deletingSource by remember { mutableStateOf<IptvSource?>(null) }
    val showDeleteConfirm = remember { mutableStateOf(false) }

    val editName = remember { TextFieldState() }
    val editUrl = remember { TextFieldState() }
    val editEpg = remember { TextFieldState() }
    var detectingEpg by remember { mutableStateOf(false) }

    fun openEditor(source: IptvSource?) {
        editingSource = source
        editName.setTextAndPlaceCursorAtEnd(source?.name.orEmpty())
        editUrl.setTextAndPlaceCursorAtEnd(source?.url.orEmpty())
        editEpg.setTextAndPlaceCursorAtEnd(source?.epgUrls?.joinToString("\n").orEmpty())
        isEditorOpen = true
    }

    MobileGlassBottomSheet(
        show = show.value,
        title = if (isEditorOpen) {
            if (editingSource == null) "添加订阅源" else "编辑订阅源"
        } else {
            "订阅源管理 (${settingsViewModel.iptvSourceList.size})"
        },
        onDismissRequest = {
            if (isEditorOpen) isEditorOpen = false else show.value = false
        },
    ) {
        if (isEditorOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassTextField(
                    state = editName,
                    modifier = Modifier.fillMaxWidth(),
                    label = "订阅源名称（不可重复）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                GlassTextField(
                    state = editUrl,
                    modifier = Modifier.fillMaxWidth(),
                    label = "订阅源链接 (HTTP/HTTPS 或本地路径)",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                GlassTextField(
                    state = editEpg,
                    modifier = Modifier.fillMaxWidth(),
                    label = "关联节目单链接（可选，多行分隔）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        text = if (detectingEpg) "识别中…" else "从 M3U 识别节目单",
                        enabled = !detectingEpg && editUrl.text.isNotBlank(),
                        onClick = {
                            scope.launch {
                                val probe = runCatching {
                                    IptvSourceEdit.prepare(
                                        IptvSource(),
                                        editName.text.toString().ifBlank { "订阅源" },
                                        editUrl.text.toString(),
                                        "",
                                        emptyList(),
                                    )
                                }.getOrNull() ?: run {
                                    Snackbar.show("请先填写有效的订阅源链接", type = SnackbarType.ERROR)
                                    return@launch
                                }
                                detectingEpg = true
                                try {
                                    val detected = IptvRepository(probe)
                                        .withDetectedEpgUrls(Configs.iptvSourceCacheTime)
                                        .epgUrls
                                    if (detected.isNotEmpty()) {
                                        editEpg.setTextAndPlaceCursorAtEnd(detected.joinToString("\n"))
                                        Snackbar.show("已识别 ${detected.size} 个节目单链接")
                                    } else {
                                        Snackbar.show("未在订阅头中识别到节目单地址")
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Snackbar.show("识别失败：${e.message ?: "请检查网络"}", type = SnackbarType.ERROR)
                                } finally {
                                    detectingEpg = false
                                }
                            }
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        text = "返回列表",
                        onClick = { isEditorOpen = false },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val old = editingSource
                            val updated = try {
                                IptvSourceEdit.prepare(
                                    original = old ?: IptvSource(),
                                    name = editName.text.toString(),
                                    url = editUrl.text.toString(),
                                    epgText = editEpg.text.toString(),
                                    others = settingsViewModel.iptvSourceList.filter { it != old },
                                )
                            } catch (ex: Exception) {
                                Snackbar.show(ex.message ?: "请检查输入内容", type = SnackbarType.ERROR)
                                return@Button
                            }
                            Configs.registerEpgUrls(updated.epgUrls, "${updated.name} 节目单")
                            val wasEmpty = settingsViewModel.iptvSourceList.isEmpty()
                            settingsViewModel.iptvSourceList = IptvSourceList(
                                if (old == null) settingsViewModel.iptvSourceList + updated
                                else settingsViewModel.iptvSourceList.map { if (it == old) updated else it }
                            )
                            if (old != null) {
                                settingsViewModel.iptvChannelFavoriteList = ChannelFavoriteList(
                                    settingsViewModel.iptvChannelFavoriteList.map {
                                        if (it.iptvSourceName == old.name) it.copy(iptvSourceName = updated.name) else it
                                    }
                                )
                                settingsViewModel.updateHistorySource(old, updated)
                            }
                            if (old == settingsViewModel.iptvSourceCurrent || wasEmpty) {
                                settingsViewModel.iptvSourceCurrent = updated
                                if (old?.url != updated.url) {
                                    settingsViewModel.iptvChannelGroupHiddenList = emptySet()
                                    settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
                                }
                                onReload()
                            }
                            settingsViewModel.refresh()
                            isEditorOpen = false
                            Snackbar.show("订阅源已保存")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("保存")
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { openEditor(null) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("新增订阅源")
                }

                if (settingsViewModel.iptvSourceList.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("暂无已保存的订阅源", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = settingsViewModel.iptvSourceList,
                            key = { "${it.name}-${it.url}" },
                        ) { src ->
                            val isCurrent = src == settingsViewModel.iptvSourceCurrent
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                onClick = {
                                    if (!isCurrent) {
                                        settingsViewModel.iptvSourceCurrent = src
                                        settingsViewModel.iptvChannelGroupHiddenList = emptySet()
                                        settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
                                        onReload()
                                        show.value = false
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = src.name,
                                                fontSize = 15.sp,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (isCurrent) MobileMiniBadge(text = "当前", highlight = true)
                                        }
                                        Text(
                                            text = src.url,
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    IptvRepository(src).getChannelGroupList(0)
                                                    if (src == settingsViewModel.iptvSourceCurrent) onReload()
                                                    Snackbar.show("订阅源已刷新：${src.name}")
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    Snackbar.show("刷新失败：${e.message ?: "请稍后重试"}", type = SnackbarType.ERROR)
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "刷新",
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { openEditor(src) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "编辑",
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            deletingSource = src
                                            showDeleteConfirm.value = true
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    MobileGlassDialog(
        show = showDeleteConfirm.value,
        title = "删除订阅源",
        summary = "确定要删除“${deletingSource?.name.orEmpty()}”吗？",
        onDismissRequest = { showDeleteConfirm.value = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = { showDeleteConfirm.value = false },
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    val target = deletingSource
                    showDeleteConfirm.value = false
                    if (target != null) {
                        settingsViewModel.iptvSourceList =
                            IptvSourceList(settingsViewModel.iptvSourceList - target)
                        if (settingsViewModel.iptvSourceCurrent == target) {
                            settingsViewModel.iptvSourceCurrent =
                                settingsViewModel.iptvSourceList.firstOrNull() ?: IptvSource()
                            settingsViewModel.iptvChannelGroupHiddenList = emptySet()
                            settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
                            onReload()
                        }
                        Snackbar.show("已删除订阅源：${target.name}")
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("删除")
            }
        }
    }
}

@Composable
private fun MobileChannelGroupVisibilitySheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    channelGroupList: ChannelGroupList,
    settingsViewModel: SettingsViewModel,
    onReload: () -> Unit,
) {
    var dirty by remember { mutableStateOf(false) }

    MobileGlassBottomSheet(
        show = show.value,
        title = "频道分组显示",
        onDismissRequest = {
            show.value = false
            if (dirty) {
                dirty = false
                onReload()
            }
        },
    ) {
        if (channelGroupList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("当前没有可管理的频道分组", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(channelGroupList, key = { it.name }) { group ->
                    val visible = group.name !in settingsViewModel.iptvChannelGroupHiddenList
                    val toggleVisibility = {
                        val hidden = settingsViewModel.iptvChannelGroupHiddenList
                        settingsViewModel.iptvChannelGroupHiddenList =
                            if (group.name in hidden) hidden - group.name else hidden + group.name
                        dirty = true
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable(onClick = toggleVisibility)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${group.name} (${group.channelList.size})",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Checkbox(
                            state = ToggleableState(visible),
                            onClick = toggleVisibility,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileEpgSourcesSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    settingsViewModel: SettingsViewModel,
    onUpdateEpgSource: (EpgSource) -> Unit,
    onReload: () -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    val newName = remember { TextFieldState() }
    val newUrl = remember { TextFieldState() }

    MobileGlassBottomSheet(
        show = show.value,
        title = if (adding) "新增节目单来源" else "节目单来源 (${settingsViewModel.epgSourceList.size})",
        onDismissRequest = {
            if (adding) adding = false else show.value = false
        },
    ) {
        if (adding) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassTextField(
                    state = newName,
                    modifier = Modifier.fillMaxWidth(),
                    label = "节目单名称",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                GlassTextField(
                    state = newUrl,
                    modifier = Modifier.fillMaxWidth(),
                    label = "XML / XML.GZ 节目单链接",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = { adding = false },
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            try {
                                Configs.saveEpgSource(null, EpgSource(name = newName.text.toString(), url = newUrl.text.toString()))
                                settingsViewModel.refresh()
                                adding = false
                                newName.clearText()
                                newUrl.clearText()
                                onReload()
                                Snackbar.show("节目单已添加")
                            } catch (ex: Exception) {
                                Snackbar.show(ex.message ?: "请检查节目单名称与链接", type = SnackbarType.ERROR)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("添加")
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { adding = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("新增节目单")
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(settingsViewModel.epgSourceList, key = { it.url }) { src ->
                        val isDefault = src.url == settingsViewModel.epgSourceCurrent.url
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            onClick = {
                                settingsViewModel.epgSourceCurrent = src
                                Snackbar.show("已设为默认节目单：${src.name}")
                                onReload()
                                show.value = false
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = src.name,
                                            fontSize = 14.sp,
                                            fontWeight = if (isDefault) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isDefault) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isDefault) MobileMiniBadge(text = "默认", highlight = true)
                                    }
                                    Text(
                                        text = src.url,
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onUpdateEpgSource(src) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "刷新",
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        Configs.deleteEpgSource(src)
                                        settingsViewModel.refresh()
                                        onReload()
                                        Snackbar.show("已删除节目单：${src.name}")
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileLanConfigDialog(
    show: androidx.compose.runtime.MutableState<Boolean>,
    lanUrl: String?,
) {
    val clipboard = LocalClipboardManager.current

    MobileGlassDialog(
        show = show.value,
        title = "局域网网页配置",
        summary = lanUrl ?: LAN_SERVER_UNAVAILABLE,
        onDismissRequest = { show.value = false },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (lanUrl != null) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(10.dp),
                ) {
                    Qrcode(modifier = Modifier.fillMaxSize(), text = lanUrl)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "关闭",
                    onClick = { show.value = false },
                    modifier = Modifier.weight(1f),
                )
                if (lanUrl != null) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(lanUrl))
                            Snackbar.show("已复制局域网配置地址")
                            show.value = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("复制链接")
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileTextEditDialog(
    show: androidx.compose.runtime.MutableState<Boolean>,
    title: String,
    description: String,
    initialValue: String,
    multiline: Boolean,
    validate: (String) -> String?,
    onSave: (String) -> Unit,
) {
    val draft = remember(initialValue, show.value) { TextFieldState(initialValue) }
    var errorText by remember(draft, draft.text) { mutableStateOf<String?>(null) }

    MobileGlassDialog(
        show = show.value,
        title = title,
        summary = errorText ?: description,
        onDismissRequest = { show.value = false },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassTextField(
                state = draft,
                modifier = Modifier.fillMaxWidth(),
                label = if (multiline) "每行输入一个 键: 值" else "请输入内容",
                useLabelAsPlaceholder = true,
                lineLimits = if (multiline) TextFieldLineLimits.MultiLine(maxHeightInLines = 5)
                else TextFieldLineLimits.SingleLine,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = { show.value = false },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val value = draft.text.toString()
                        val err = validate(value)
                        if (err != null) {
                            errorText = err
                        } else {
                            onSave(value)
                            show.value = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存")
                }
            }
        }
    }
}

private val GitHubUpdateSource.mobileLabel: String
    get() = when (this) {
        GitHubUpdateSource.DIRECT -> "GitHub 直连"
        GitHubUpdateSource.AUTO -> "直连失败后用镜像"
        else -> host
    }

@Composable
private fun MobileGitHubMirrorSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    settingsViewModel: SettingsViewModel,
) {
    val selected = settingsViewModel.updateGitHubSource
    val latencies = settingsViewModel.updateSourceLatencies
    val testing = settingsViewModel.testingUpdateSources

    MobileGlassBottomSheet(
        show = show.value,
        title = "GitHub 镜像源",
        onDismissRequest = { show.value = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                enabled = !testing,
                onClick = settingsViewModel::testUpdateSources,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (testing) "正在测速…" else "测试各镜像耗时", color = Color.White)
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(GitHubUpdateSource.entries, key = { it.name }) { source ->
                    val isCurrent = source == selected
                    val status = when {
                        source == GitHubUpdateSource.AUTO -> "优先直连，失败自动切换最优镜像"
                        source in latencies -> latencies[source]?.let { "$it ms" } ?: "不可用"
                        testing -> "测速中…"
                        else -> null
                    }
                    val subtitle = listOfNotNull(status, "仅更新清单".takeIf { source.manifestOnly })
                        .joinToString(" · ")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        onClick = {
                            settingsViewModel.selectUpdateGitHubSource(source)
                            show.value = false
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = source.mobileLabel,
                                        fontSize = 14.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isCurrent) MobileMiniBadge(text = "当前", highlight = true)
                                }
                                if (subtitle.isNotEmpty()) {
                                    Text(
                                        text = subtitle,
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
