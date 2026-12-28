package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceEdit
import top.yogiczy.mytv.core.data.media.PlaybackSeekSteps
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.Logger
import top.yogiczy.mytv.core.data.utils.UiLayoutMode
import top.yogiczy.mytv.core.util.utils.FsUtil
import top.yogiczy.mytv.core.util.utils.humanizeBytes
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screen.Screens
import top.yogiczy.mytv.tv.ui.screen.components.LAN_SERVER_UNAVAILABLE
import top.yogiczy.mytv.tv.ui.screen.components.Qrcode
import top.yogiczy.mytv.tv.ui.screen.components.rememberLanServerUrl
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackLabelKind
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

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
internal fun MobileSettingValue(value: String) {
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
    listState: LazyListState,
    barState: TopAppBarState,
    bottomContentPadding: Dp,
    blurEnabled: Boolean,
    scrollEndHaptic: Boolean,
    content: LazyListScope.() -> Unit,
) {
    val scroll = MiuixScrollBehavior(state = barState)
    val version = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    // Only record the list. The navigation backdrop also contains the top bar itself.
    val backdrop = if (blurEnabled && isRuntimeShaderSupported()) {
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
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .mobileScrollBar(
                        state = listState,
                        topInset = innerPadding.calculateTopPadding(),
                        bottomInset = innerPadding.calculateBottomPadding() + bottomContentPadding,
                    )
                    .then(if (scrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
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
    onOpenSourceSettings: () -> Unit,
    bottomContentPadding: Dp = 0.dp,
    isActiveTab: Boolean = true,
    onReload: () -> Unit,
    onOpenEpgSources: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenSubPage: ((MobileSettingsSubPage) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    barState: TopAppBarState = rememberTopAppBarState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val parentScene = LocalMobileGlassScene.current
    val fallbackBackdrop = if (
        parentScene == null &&
        settingsViewModel.uiMobileBlurEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
        rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    } else null
    val effectiveScene = if (settingsViewModel.uiMobileBlurEnabled) {
        parentScene ?: remember(fallbackBackdrop) { fallbackBackdrop?.let(::MobileGlassScene) }
    } else null
    var localSubPage by rememberSaveable { mutableStateOf<MobileSettingsSubPage?>(null) }
    val openSubPage: (MobileSettingsSubPage) -> Unit = { page ->
        if (onOpenSubPage != null) onOpenSubPage(page) else localSubPage = page
    }

    val showGroupSheet = remember { mutableStateOf(false) }
    val showPlaybackLabelsSheet = remember { mutableStateOf(false) }
    val showLanDialog = remember { mutableStateOf(false) }
    val showMirrorSheet = remember { mutableStateOf(false) }
    val showClearCacheDialog = remember { mutableStateOf(false) }

    val lanUrl = rememberLanServerUrl()
    val translationSettings = remember(context) { SubtitleTranslationSettings.get(context) }

    var totalCacheBytes by remember { mutableLongStateOf(0L) }
    var cacheSizeInitialized by remember { mutableStateOf(false) }
    var cacheRefreshRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(isActiveTab, cacheRefreshRevision) {
        if (!isActiveTab) return@LaunchedEffect
        if (cacheSizeInitialized && cacheRefreshRevision == 0) {
            // Let the tab transition render cleanly before re-statting cache directories.
            delay(160)
        }
        runCatching {
            combine(
                FsUtil.getDirSizeFlow(Globals.cacheDir),
                FsUtil.getDirSizeFlow(IptvSource.cacheDir),
                FsUtil.getDirSizeFlow(EpgSource.guideDir),
            ) { temporary, channels, guides ->
                temporary + channels + guides
            }.collect { sum ->
                if (totalCacheBytes != sum) totalCacheBytes = sum
                cacheSizeInitialized = true
            }
        }
    }

    CompositionLocalProvider(LocalMobileGlassScene provides effectiveScene) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (fallbackBackdrop != null) Modifier.layerBackdrop(fallbackBackdrop) else Modifier),
    ) {
        SettingsScaffold(
            listState = listState,
            barState = barState,
            bottomContentPadding = bottomContentPadding,
            blurEnabled = settingsViewModel.uiMobileBlurEnabled,
            scrollEndHaptic = settingsViewModel.uiMobileScrollEndHaptic,
        ) {
            settingsGroup("界面与显示") {
                val layoutModes = UiLayoutMode.entries
                MobileGlassDropdown(
                    title = "界面模式",
                    items = layoutModes.map { it.label },
                    selectedIndex = layoutModes.indexOf(settingsViewModel.uiLayoutMode).coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        settingsViewModel.uiLayoutMode = layoutModes[idx]
                    },
                )
                val themeSummary = buildString {
                    append(settingsViewModel.uiMobileDarkMode.shortLabel)
                    if (settingsViewModel.uiMobileMonetEnabled) append(" · Monet")
                }
                ArrowPreference(
                    title = "主题设置",
                    summary = "深浅色模式、Monet 动态取色与外观交互",
                    endActions = { MobileSettingValue(themeSummary) },
                    onClick = { openSubPage(MobileSettingsSubPage.THEME) },
                )
                SwitchPreference(
                    title = "启用频道收藏",
                    checked = settingsViewModel.iptvChannelFavoriteEnable,
                    onCheckedChange = { settingsViewModel.iptvChannelFavoriteEnable = it },
                )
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
                val labelKinds = PlaybackLabelKind.entries
                val enabledLabelCount = labelKinds.size - settingsViewModel.uiHiddenPlaybackLabels.size
                ArrowPreference(
                    title = "播放标签与状态",
                    endActions = { MobileSettingValue("已开启 $enabledLabelCount 项") },
                    onClick = { showPlaybackLabelsSheet.value = true },
                )
            }

            settingsGroup("订阅源与节目单") {
                ArrowPreference(
                    title = "订阅源管理",
                    endActions = { MobileSettingValue(settingsViewModel.iptvSourceCurrent.name.ifBlank { "未配置" }) },
                    onClick = onOpenSourceSettings,
                )
                ArrowPreference(
                    title = "节目单来源管理",
                    endActions = { MobileSettingValue(settingsViewModel.epgSourceCurrent.name.ifBlank { "未配置" }) },
                    onClick = onOpenEpgSources,
                )
                SwitchPreference(
                    title = "启用节目单 (EPG)",
                    checked = settingsViewModel.epgEnable,
                    onCheckedChange = {
                        settingsViewModel.epgEnable = it
                        onReload()
                    },
                )
                ArrowPreference(
                    title = "频道分组显示",
                    endActions = {
                        val hidden = settingsViewModel.iptvChannelGroupHiddenList.size
                        MobileSettingValue(if (hidden == 0) "全部 ${channelGroupList.size} 个" else "已隐藏 $hidden 个")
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
                ArrowPreference(
                    title = "重新加载订阅与节目单",
                    onClick = onReload,
                )
                ArrowPreference(
                    title = "高级来源设置",
                    summary = "缓存策略、台标覆盖、混合模式与节目单保留天数",
                    onClick = { openSubPage(MobileSettingsSubPage.SOURCE_ADVANCED) },
                )
            }

            settingsGroup("播放与控制") {
                val cores = Configs.VideoPlayerCore.entries
                MobileGlassDropdown(
                    title = "播放内核",
                    items = cores.map { it.label },
                    selectedIndex = cores.indexOf(settingsViewModel.videoPlayerCore).coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        settingsViewModel.videoPlayerCore = cores[idx]
                    },
                )
                ArrowPreference(
                    title = "组件管理",
                    summary = settingsViewModel.playerComponents.summary,
                    onClick = settingsViewModel.playerComponents::manage,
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
                    title = "打开直接进入直播",
                    summary = "启动应用后自动续播上次观看的频道",
                    checked = settingsViewModel.appStartupScreen == Screens.Live.name,
                    onCheckedChange = { enabled ->
                        settingsViewModel.appStartupScreen =
                            if (enabled) Screens.Live.name else Screens.Dashboard.name
                    },
                )
                SwitchPreference(
                    title = "返回桌面自动进入画中画",
                    checked = settingsViewModel.appPipEnable,
                    onCheckedChange = { settingsViewModel.appPipEnable = it },
                )

                val stepOptions = PlaybackSeekSteps.optionsSeconds
                val stepLabels = stepOptions.map { sec ->
                    if (sec >= 60 && sec % 60 == 0) "${sec / 60} 分钟" else "$sec 秒"
                }
                val currentSteps = settingsViewModel.videoPlayerSeekSteps
                MobileGlassDropdown(
                    title = "快退步长",
                    items = stepLabels,
                    selectedIndex = stepOptions.indexOf(currentSteps.buttonRewindSeconds).coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        val sec = stepOptions[idx]
                        settingsViewModel.videoPlayerSeekSteps = currentSteps.copy(
                            buttonRewindSeconds = sec,
                        ).validated()
                    },
                )
                MobileGlassDropdown(
                    title = "快进步长",
                    items = stepLabels,
                    selectedIndex = stepOptions.indexOf(currentSteps.buttonForwardSeconds).coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        val sec = stepOptions[idx]
                        settingsViewModel.videoPlayerSeekSteps = currentSteps.copy(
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
                    title = "自动识别原生时移",
                    summary = "Media3 自动识别至少 5 分钟的直播回看窗口，优先使用订阅中的回看规则",
                    checked = settingsViewModel.videoPlayerAutoDvr,
                    onCheckedChange = { settingsViewModel.videoPlayerAutoDvr = it },
                )
                SwitchPreference(
                    title = "回看定位优先重载地址",
                    summary = "回看或时移时向服务器重新请求播放区间",
                    checked = settingsViewModel.videoPlayerPlaybackReload,
                    onCheckedChange = { settingsViewModel.videoPlayerPlaybackReload = it },
                )
                SwitchPreference(
                    title = "换台列表首尾循环",
                    checked = settingsViewModel.iptvChannelChangeListLoop,
                    onCheckedChange = { settingsViewModel.iptvChannelChangeListLoop = it },
                )
                ArrowPreference(
                    title = "字幕翻译",
                    endActions = { MobileSettingValue(translationSettings.config.provider.title) },
                    onClick = { openSubPage(MobileSettingsSubPage.SUBTITLE_TRANSLATION) },
                )
                ArrowPreference(
                    title = "高级解码与网络",
                    summary = "渲染视图、音频软解、线路测速、超时与自定义请求头",
                    onClick = { openSubPage(MobileSettingsSubPage.PLAYER_NETWORK) },
                )
            }

            settingsGroup("同步与跨端配置") {
                ArrowPreference(
                    title = "云同步",
                    summary = if (settingsViewModel.cloudSyncAutoPull) "已开启启动自动拉取" else "管理服务商参数、拉取或推送配置",
                    endActions = { MobileSettingValue(settingsViewModel.cloudSyncProvider.label) },
                    onClick = { openSubPage(MobileSettingsSubPage.CLOUD_SYNC) },
                )
                ArrowPreference(
                    title = "局域网网页配置",
                    endActions = { MobileSettingValue(lanUrl?.removePrefix("http://")?.trimEnd('/') ?: "暂无地址") },
                    onClick = { showLanDialog.value = true },
                )
            }

            settingsGroup("系统与维护") {
                ArrowPreference(
                    title = "清除全部缓存",
                    endActions = { MobileSettingValue("约 ${totalCacheBytes.humanizeBytes()}") },
                    onClick = { showClearCacheDialog.value = true },
                )
                ArrowPreference(
                    title = "运行日志",
                    endActions = {
                        val count = Logger.history.size
                        MobileSettingValue(if (count == 0) "暂无" else "$count 条")
                    },
                    onClick = { openSubPage(MobileSettingsSubPage.LOGS) },
                )
                ArrowPreference(
                    title = "调试选项",
                    summary = "帧率监控浮窗与播放器实时参数叠加",
                    onClick = { openSubPage(MobileSettingsSubPage.DEBUG) },
                )
                ArrowPreference(
                    title = "权限与重置",
                    summary = "应用内安装权限、存储权限与恢复初始化",
                    onClick = { openSubPage(MobileSettingsSubPage.PERMISSIONS_RESET) },
                )
            }

            settingsGroup("更新与关于") {
                val latestVer = updateViewModel.latestRelease.version
                ArrowPreference(
                    title = "检查更新",
                    summary = if (updateViewModel.checkedChannel == settingsViewModel.updateChannel &&
                        updateViewModel.isUpdateAvailable && latestVer.isNotBlank()
                    ) {
                        "发现新版本 v$latestVer"
                    } else {
                        null
                    },
                    onClick = onCheckUpdate,
                )
                ArrowPreference(
                    title = "关于流光 TV",
                    summary = "更新日志、设备信息与开源反馈",
                    onClick = { openSubPage(MobileSettingsSubPage.ABOUT) },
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
                    endActions = { MobileSettingValue(settingsViewModel.updateGitHubSource.mobileLabel) },
                    onClick = { showMirrorSheet.value = true },
                )
            }
        }

        AnimatedVisibility(
            visible = localSubPage != null,
            enter = slideInHorizontally(tween(240)) { it },
            exit = slideOutHorizontally(tween(200)) { it },
        ) {
            localSubPage?.let { activePage ->
                MobileSettingsSubPageHost(
                    page = activePage,
                    settingsViewModel = settingsViewModel,
                    onReload = onReload,
                    onBack = { localSubPage = null },
                )
            }
        }
    }

    MobilePlaybackLabelsSheet(
        show = showPlaybackLabelsSheet,
        settingsViewModel = settingsViewModel,
    )

    MobileChannelGroupVisibilitySheet(
        show = showGroupSheet,
        channelGroupList = channelGroupList,
        settingsViewModel = settingsViewModel,
        onReload = onReload,
    )

    MobileLanConfigDialog(
        show = showLanDialog,
        lanUrl = lanUrl,
    )

    MobileGitHubMirrorSheet(
        show = showMirrorSheet,
        settingsViewModel = settingsViewModel,
    )

    MobileGlassDialog(
        show = showClearCacheDialog.value,
        title = "清除全部缓存",
        summary = "将清除所有订阅源、节目单、台标缓存及线路可用性记录（约 ${totalCacheBytes.humanizeBytes()}），是否继续？",
        onDismissRequest = { showClearCacheDialog.value = false },
    ) {
        MobileDialogButtonRow(
            dismissText = "取消",
            onDismiss = { showClearCacheDialog.value = false },
            confirmText = "确认清除",
            onConfirm = {
                showClearCacheDialog.value = false
                settingsViewModel.iptvChannelLinePlayableHostList = emptySet()
                settingsViewModel.iptvChannelLinePlayableUrlList = emptySet()
                scope.launch {
                    top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache.shared.clear()
                    IptvRepository.clearAllCache()
                    EpgRepository.clearAllCache()
                    cacheRefreshRevision++
                    Snackbar.show("缓存已清除")
                    onReload()
                }
            },
        )
    }
    }
}

@Composable
private fun MobilePlaybackLabelsSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    settingsViewModel: SettingsViewModel,
) {
    val scrollState = rememberScrollState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    MobileGlassBottomSheet(
        show = show.value,
        title = "播放标签与状态",
        scrollOffset = { scrollState.value.toFloat() },
        onDismissRequest = { show.value = false },
    ) { headerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .mobileSheetScroll(scrollState, headerPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    title = "显示回看与时移标识",
                    summary = "播放控件收起时在左下角显示回看或时移角标",
                    checked = settingsViewModel.uiShowPlaybackStatus,
                    onCheckedChange = { settingsViewModel.uiShowPlaybackStatus = it },
                )
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                PlaybackLabelKind.entries.forEach { kind ->
                    val hidden = settingsViewModel.uiHiddenPlaybackLabels
                    SwitchPreference(
                        title = kind.title,
                        checked = kind !in hidden,
                        onCheckedChange = { enabled ->
                            settingsViewModel.uiHiddenPlaybackLabels =
                                if (enabled) hidden - kind else hidden + kind
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MobileIptvSourceEditor(
    show: Boolean,
    editingSource: IptvSource?,
    settingsViewModel: SettingsViewModel,
    onSave: (IptvSource, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    SourceEditorSheet(
        show = show,
        title = if (editingSource == null) "添加订阅源" else "编辑订阅源",
        onDismiss = onDismiss,
    ) { headerPadding ->
        val colors = MiuixTheme.colorScheme
        val scope = rememberCoroutineScope()
        val editName = remember(editingSource) { TextFieldState(editingSource?.name.orEmpty()) }
        val editUrl = remember(editingSource) { TextFieldState(editingSource?.url.orEmpty()) }
        val editEpg = remember(editingSource) { TextFieldState(editingSource?.epgUrls?.joinToString("\n").orEmpty()) }
        var detectingEpg by remember { mutableStateOf(false) }
        var validation by remember(editName.text, editUrl.text, editEpg.text) { mutableStateOf<String?>(null) }
        fun save(refresh: Boolean) {
            if (!show || detectingEpg) return
            val updated = try {
                val sources = settingsViewModel.iptvSourceList
                require(sources.archived.none { it.name == editName.text.toString().trim() }) {
                    "同名订阅源已归档，请先恢复或换个名称"
                }
                IptvSourceEdit.prepare(
                    original = editingSource ?: IptvSource(),
                    name = editName.text.toString(),
                    url = editUrl.text.toString(),
                    epgText = editEpg.text.toString(),
                    others = sources.filter { it != editingSource },
                )
            } catch (ex: Exception) {
                validation = ex.message ?: "请检查输入内容"
                return
            }
            onSave(updated, refresh)
        }

        fun detectEpg() {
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
        }

        SourceEditorForm(
            headerPadding = headerPadding, editName = editName, editUrl = editUrl,
            nameLabel = "订阅源名称", nameHint = "例如 家庭 IPTV",
            urlLabel = "订阅链接或本地路径", urlHint = "https://example.com/live.m3u",
            validation = validation, onDismiss = onDismiss, onSave = ::save, enabled = !detectingEpg,
        ) { group ->
            Spacer(Modifier.height(14.dp))
            Column(group) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("关联节目单", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("可选", modifier = Modifier.weight(1f).padding(start = 6.dp),
                        color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
                    val canDetect = !detectingEpg && editUrl.text.isNotBlank()
                    Text(
                        if (detectingEpg) "识别中…" else "从 M3U 识别",
                        color = if (canDetect) colors.primary else colors.onSurfaceVariantSummary,
                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = canDetect, onClick = ::detectEpg)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                SourceEditorField(
                    state = editEpg, label = null, hint = "输入节目单链接，每行一个",
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 4),
                    keyboardType = KeyboardType.Uri,
                    enabled = !detectingEpg,
                )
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
    val listState = rememberLazyListState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f

    MobileGlassBottomSheet(
        show = show.value,
        title = "频道分组显示",
        scrollOffset = listState::sheetScrollOffset,
        onDismissRequest = {
            show.value = false
            if (dirty) {
                dirty = false
                onReload()
            }
        },
    ) { headerPadding ->
        if (channelGroupList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .mobileSheetScrollPadding(headerPadding)
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("当前没有可管理的频道分组", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .mobileSheetScrollBar(listState, headerPadding),
                contentPadding = mobileSheetContentPadding(headerPadding),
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
            MobileDialogButtonRow(
                dismissText = "关闭",
                onDismiss = { show.value = false },
                confirmText = if (lanUrl != null) "复制链接" else null,
                onConfirm = if (lanUrl != null) {
                    {
                        clipboard.setText(AnnotatedString(lanUrl))
                        Snackbar.show("已复制局域网配置地址")
                        show.value = false
                    }
                } else null,
            )
        }
    }
}

@Composable
internal fun MobileTextEditDialog(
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassTextField(
                state = draft,
                modifier = Modifier.fillMaxWidth(),
                label = if (multiline) "每行输入一个 键: 值" else "请输入内容",
                useLabelAsPlaceholder = true,
                lineLimits = if (multiline) TextFieldLineLimits.MultiLine(maxHeightInLines = 5)
                else TextFieldLineLimits.SingleLine,
            )
            MobileDialogButtonRow(
                dismissText = "取消",
                onDismiss = { show.value = false },
                confirmText = "保存",
                onConfirm = {
                    val value = draft.text.toString()
                    val err = validate(value)
                    if (err != null) {
                        errorText = err
                    } else {
                        onSave(value)
                        show.value = false
                    }
                },
            )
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
    val listState = rememberLazyListState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.75f
    val colors = MiuixTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f

    val testableCount = remember { GitHubUpdateSource.entries.count { it != GitHubUpdateSource.AUTO } }
    val fastestSource = remember(latencies, testing) {
        if (testing || latencies.isEmpty()) null
        else {
            val reachable = latencies.entries.mapNotNull { (src, ms) -> ms?.let { src to it } }
            (reachable.filter { !it.first.manifestOnly }.minByOrNull { it.second }
                ?: reachable.minByOrNull { it.second })?.first
        }
    }
    val orderedSources = remember(latencies, testing) {
        val rest = GitHubUpdateSource.entries.filter { it != GitHubUpdateSource.AUTO }
        if (!testing && latencies.isNotEmpty()) {
            listOf(GitHubUpdateSource.AUTO) + rest.sortedWith(
                compareBy<GitHubUpdateSource> { latencies[it] == null }
                    .thenBy { latencies[it] ?: Long.MAX_VALUE }
                    .thenBy { it.manifestOnly }
            )
        } else {
            GitHubUpdateSource.entries
        }
    }

    MobileGlassBottomSheet(
        show = show.value,
        title = "GitHub 镜像源",
        scrollOffset = listState::sheetScrollOffset,
        onDismissRequest = { show.value = false },
    ) { headerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .mobileSheetScrollBar(listState, headerPadding),
            contentPadding = mobileSheetContentPadding(headerPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "mirror-speed-test-action") {
                val buttonLabel = when {
                    testing -> "正在测速 (${latencies.size}/$testableCount)…"
                    latencies.isNotEmpty() -> "重新测试各镜像耗时"
                    else -> "测试各镜像耗时"
                }
                GlassDialogButton(
                    onClick = settingsViewModel::testUpdateSources,
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth(),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(
                        text = buttonLabel,
                        style = MiuixTheme.textStyles.button,
                        maxLines = 1,
                    )
                }
            }

            item(key = "mirror-sources-card") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    orderedSources.forEachIndexed { index, source ->
                        val isCurrent = source == selected
                        val isFastest = source == fastestSource
                        val measured = latencies[source]
                        val hasResult = source in latencies
                        val subtitle = when {
                            source == GitHubUpdateSource.AUTO -> "优先直连，失败后按测速结果自动切换镜像"
                            source == GitHubUpdateSource.DIRECT -> "直连 GitHub 官方源"
                            source.manifestOnly -> "仅加速更新清单，安装包仍走直连"
                            else -> "支持更新清单与安装包加速"
                        }
                        val statusText = when {
                            source == GitHubUpdateSource.AUTO -> null
                            hasResult -> measured?.let { "$it ms" } ?: "不可用"
                            testing -> "测速中…"
                            else -> null
                        }
                        val statusColor = when {
                            measured != null && measured < 450L -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
                            measured != null && measured <= 1200L -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
                            measured != null -> colors.onSurfaceVariantActions
                            hasResult -> if (dark) Color(0xFFFFB4AB) else Color(0xFFC62828)
                            testing -> colors.primary
                            else -> colors.onSurfaceVariantSummary
                        }

                        Row(
                            modifier = Modifier
                                .sourceGroupRow(index, orderedSources.size)
                                .clickable {
                                    settingsViewModel.selectUpdateGitHubSource(source)
                                    show.value = false
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = source.mobileLabel,
                                        fontSize = 15.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) colors.primary else colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isCurrent) {
                                        MobileMiniBadge(text = "当前", highlight = true)
                                    }
                                    if (isFastest) {
                                        MobileMiniBadge(text = "最快", highlight = true)
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    fontSize = 12.sp,
                                    color = colors.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (statusText != null) {
                                Text(
                                    text = statusText,
                                    fontSize = 13.sp,
                                    fontWeight = if (measured != null && measured < 450L) FontWeight.SemiBold else FontWeight.Medium,
                                    color = statusColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
