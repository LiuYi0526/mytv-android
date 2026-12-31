package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.tv.material3.LocalTextStyle as TvLocalTextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.designsystem.theme.withTabularFigures
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavorite
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.chanelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelFirstOrNull
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelGroupIdx
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource.Companion.needExternalStoragePermission
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.util.utils.ApkInstaller
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ChannelPlaybackControls
import top.yogiczy.mytv.tv.LocalPictureInPictureHost
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.material.SuppressGlobalSnackbar
import top.yogiczy.mytv.tv.ui.rememberDoubleBackPressedExitState
import top.yogiczy.mytv.tv.ui.screen.Screens
import top.yogiczy.mytv.tv.ui.screen.channels.components.resolveLogo
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.main.MainViewModel
import top.yogiczy.mytv.tv.ui.screen.main.mainVM
import top.yogiczy.mytv.tv.ui.screen.monitor.rememberMonitorFpsState
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yogiczy.mytv.tv.ui.screen.update.updateVM
import top.yogiczy.mytv.tv.ui.screensold.main.components.rememberMainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.rememberVideoPlayerState
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.rememberCanRequestPackageInstallsPermission
import top.yogiczy.mytv.tv.ui.utils.rememberReadExternalStoragePermission
import java.io.File
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

@RequiresApi(Build.VERSION_CODES.N)
@Composable
fun MobileApp(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    updateViewModel: UpdateViewModel = updateVM,
    mainViewModel: MainViewModel = mainVM,
    isFullscreen: Boolean = false,
    showRemoteTvPrompt: Boolean = false,
    onConfirmSwitchToTv: () -> Unit = {},
    onDismissRemoteTvPrompt: () -> Unit = {},
    onFullscreenChange: (Boolean) -> Unit = {},
    onAutoRotateAllowedChange: (Boolean) -> Unit = {},
    onStatusBarDarkBackgroundChange: (Boolean) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settingsViewModel.uiMobileDarkMode) {
        Configs.MobileDarkMode.LIGHT -> false
        Configs.MobileDarkMode.DARK -> true
        Configs.MobileDarkMode.SYSTEM -> systemDark
    }
    val coroutineScope = rememberCoroutineScope()
    val linkContext = LocalContext.current.applicationContext
    val sender = remember { top.yogiczy.mytv.tv.link.LinkSender(linkContext, coroutineScope) }
    val haptics = rememberMobileHaptics(settingsViewModel.uiMobileActionHaptic)
    LaunchedEffect(sender.tv) {
        if (sender.tv != null) haptics.confirm()
    }
    DisposableEffect(sender) { onDispose { sender.disconnect() } }
    val uiState by mainViewModel.uiState.collectAsState()
    val pictureInPictureHost = LocalPictureInPictureHost.current
    val inPictureInPicture = pictureInPictureHost?.playbackInPictureInPicture == true
    val doubleBackExitState = rememberDoubleBackPressedExitState()

    mainViewModel.needRefresh = { settingsViewModel.refresh() }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var startupLivePending by rememberSaveable {
        mutableStateOf(settingsViewModel.appStartupScreen == Screens.Live.name)
    }
    val browseState = rememberSaveableStateHolder()
    // Switching playback components recreates the player subtree, including the settings tab.
    val settingsListState = rememberLazyListState()
    val settingsBarState = rememberTopAppBarState()
    var sourcesOpen by rememberSaveable { mutableStateOf(false) }
    var epgSourcesOpen by rememberSaveable { mutableStateOf(false) }
    var settingsSubPage by rememberSaveable { mutableStateOf<MobileSettingsSubPage?>(null) }
    val epgRefresh = remember(coroutineScope, mainViewModel) {
        MobileEpgRefresh(coroutineScope, mainViewModel.manualEpgProgress, mainViewModel::updateEpgSource)
    }
    val sourceRefresh = remember(coroutineScope) { MobileSourceRefresh(coroutineScope) }
    var startupUpdateChecked by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var manualUpdateChecking by remember { mutableStateOf(false) }
    var isPlayerScreenLocked by rememberSaveable { mutableStateOf(false) }
    var revealLockTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(isFullscreen) {
        if (!isFullscreen) isPlayerScreenLocked = false
    }

    val autoRotateAllowed = settingsViewModel.appAgreementAgreed &&
        !inPictureInPicture &&
        playerOpen &&
        !isPlayerScreenLocked
    LaunchedEffect(autoRotateAllowed) {
        onAutoRotateAllowedChange(autoRotateAllowed)
    }

    LaunchedEffect(isFullscreen, darkTheme) {
        onStatusBarDarkBackgroundChange(isFullscreen || darkTheme)
    }

    if (settingsViewModel.iptvSourceCurrent.needExternalStoragePermission()) {
        val (hasPermission, requestPermission) = rememberReadExternalStoragePermission()
        LaunchedEffect(Unit) { if (!hasPermission) requestPermission() }
    }

    val channelGroupList = (uiState as? MainUiState.Ready)?.channelGroupList ?: ChannelGroupList()
    val filteredChannelGroupList = (uiState as? MainUiState.Ready)?.filteredChannelGroupList ?: ChannelGroupList()
    val epgList = uiState.epgList

    val orderedFavorites by remember(settingsViewModel) {
        derivedStateOf {
            settingsViewModel.iptvChannelFavoriteList.inSubscriptionOrder(
                settingsViewModel.iptvSourceList.map { it.name },
            )
        }
    }
    val favoriteChannelListProvider = {
        ChannelList(orderedFavorites.map { it.channel.copy(index = -1) })
    }

    fun toggleFavorite(channel: Channel) {
        if (!settingsViewModel.iptvChannelFavoriteEnable || channel == Channel.EMPTY) return
        if (settingsViewModel.iptvChannelFavoriteList.any { it.channel == channel }) {
            settingsViewModel.iptvChannelFavoriteList = ChannelFavoriteList(
                settingsViewModel.iptvChannelFavoriteList.filter { it.channel != channel }
            )
            Snackbar.show("取消收藏：${channel.name}")
        } else {
            if (uiState !is MainUiState.Ready) return
            val groupName = filteredChannelGroupList.chanelGroup(channel).name
            val playlistPosition = channelGroupList.channelsWithGroups()
                .indexOfFirst { (group, listed) -> group == groupName && listed.name == channel.name }
                .takeIf { it >= 0 }
            val fav = ChannelFavorite(
                channel = channel,
                iptvSourceName = settingsViewModel.iptvSourceCurrent.name,
                groupName = groupName,
                playlistPosition = playlistPosition,
            )
            settingsViewModel.iptvChannelFavoriteList =
                ChannelFavoriteList(settingsViewModel.iptvChannelFavoriteList + fav)
            Snackbar.show("已收藏：${channel.name}")
        }
        haptics.tick()
    }

    fun checkUpdate(quiet: Boolean = true) {
        if (manualUpdateChecking || showUpdateDialog) return
        val messageId = "mobileUpdateCheck"
        if (!quiet) {
            manualUpdateChecking = true
            Snackbar.show("正在检查更新…", leadingLoading = true, duration = Long.MAX_VALUE, id = messageId)
        }
        coroutineScope.launch {
            if (quiet) {
                delay(3000)
                if (manualUpdateChecking || showUpdateDialog) return@launch
            }
            val channel = settingsViewModel.updateChannel
            try {
                updateViewModel.checkUpdate(
                    BuildConfig.VERSION_NAME,
                    channel,
                    settingsViewModel.updateGitHubSource,
                    settingsViewModel.preferredUpdateMirrors(),
                )
            } finally {
                if (!quiet) {
                    Snackbar.dismiss(messageId)
                    manualUpdateChecking = false
                }
            }
            if (settingsViewModel.updateChannel != channel) return@launch
            if (!quiet) {
                when {
                    updateViewModel.checkError != null -> Snackbar.show(
                        "检查更新失败，请检查网络连接或切换镜像源",
                        type = SnackbarType.ERROR,
                        id = messageId,
                    )
                    updateViewModel.isUpdateAvailable -> showUpdateDialog = true
                    else -> Snackbar.show("当前已是最新版本", id = messageId)
                }
                return@launch
            }
            if (manualUpdateChecking) return@launch
            if (updateViewModel.isUpdateAvailable &&
                settingsViewModel.appLastLatestVersion != updateViewModel.latestRelease.version
            ) {
                settingsViewModel.appLastLatestVersion = updateViewModel.latestRelease.version
                if (settingsViewModel.updateForceRemind && !playerOpen) {
                    showUpdateDialog = true
                } else {
                    Snackbar.show("发现新版本: v${updateViewModel.latestRelease.version}")
                }
            }
        }
    }

    fun reloadAll() {
        settingsViewModel.refresh()
        mainViewModel.init()
    }

    LaunchedEffect(uiState is MainUiState.Ready, settingsViewModel.appAgreementAgreed) {
        if (uiState is MainUiState.Ready && settingsViewModel.appAgreementAgreed && !startupUpdateChecked) {
            startupUpdateChecked = true
            checkUpdate(quiet = true)
        }
    }

    LaunchedEffect(settingsViewModel.updateChannel) {
        if (updateViewModel.checkedChannel.isNotEmpty() &&
            updateViewModel.checkedChannel != settingsViewModel.updateChannel
        ) {
            showUpdateDialog = false
            updateViewModel.clearCheckedRelease()
        }
    }

    val tabBackPreview = rememberMobileBackPreview(
        enabled = !playerOpen && !sourcesOpen && !epgSourcesOpen && settingsSubPage == null && !inPictureInPicture && selectedTab != 0,
        onBack = { selectedTab = 0 },
    )
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = !playerOpen && !sourcesOpen && !epgSourcesOpen && settingsSubPage == null && !inPictureInPicture && selectedTab == 0,
        onBackCompleted = {
            if (doubleBackExitState.allowExit) {
                onBackPressed()
            } else {
                doubleBackExitState.backPress()
                Snackbar.show("再按一次退出")
            }
        },
    )

    val navItems = remember {
        listOf(
            NavigationItem("频道", Icons.Outlined.LiveTv),
            NavigationItem("收藏", Icons.Rounded.StarBorder),
            NavigationItem("节目单", Icons.Outlined.CalendarViewDay),
            NavigationItem("设置", Icons.Outlined.Settings),
        )
    }

    val legacyBackdropLayer = if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S until Build.VERSION_CODES.TIRAMISU && settingsViewModel.uiMobileBlurEnabled) {
        rememberGraphicsLayer()
    } else {
        null
    }
    var backdropOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val navBarSystemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomFloatingBarPadding = navBarSystemBottom + 68.dp

    // Browse tabs only need 15s EPG ticks; keep the 1Hz clock isolated to active playback so
    // MobileApp never recomposes the root browse tree every second.
    var browseNowMillis by remember {
        mutableLongStateOf((System.currentTimeMillis() / 15_000L) * 15_000L)
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            delay(15_000L - (now % 15_000L))
            browseNowMillis = (System.currentTimeMillis() / 15_000L) * 15_000L
        }
    }

    val tabularTextStyles = remember { tabularMiuixTextStyles() }
    val colorSchemeMode = remember(settingsViewModel.uiMobileDarkMode, settingsViewModel.uiMobileMonetEnabled) {
        if (settingsViewModel.uiMobileMonetEnabled) {
            when (settingsViewModel.uiMobileDarkMode) {
                Configs.MobileDarkMode.SYSTEM -> ColorSchemeMode.MonetSystem
                Configs.MobileDarkMode.LIGHT -> ColorSchemeMode.MonetLight
                Configs.MobileDarkMode.DARK -> ColorSchemeMode.MonetDark
            }
        } else {
            when (settingsViewModel.uiMobileDarkMode) {
                Configs.MobileDarkMode.SYSTEM -> ColorSchemeMode.System
                Configs.MobileDarkMode.LIGHT -> ColorSchemeMode.Light
                Configs.MobileDarkMode.DARK -> ColorSchemeMode.Dark
            }
        }
    }
    val supportsSystemMonet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val rawKeyColor = settingsViewModel.uiMobileMonetKeyColor
    val resolvedKeyColor = when {
        !settingsViewModel.uiMobileMonetEnabled -> null
        rawKeyColor != 0 -> Color(rawKeyColor)
        supportsSystemMonet -> null
        else -> Color(0xFF3482FF)
    }
    val resolvedPaletteStyle = remember(settingsViewModel.uiMobileMonetPaletteStyle) {
        ThemePaletteStyle.entries.firstOrNull { it.name == settingsViewModel.uiMobileMonetPaletteStyle }
            ?: ThemePaletteStyle.TonalSpot
    }
    val resolvedColorSpec = remember(settingsViewModel.uiMobileMonetColorSpec) {
        ThemeColorSpec.entries.firstOrNull { it.name == settingsViewModel.uiMobileMonetColorSpec }
            ?: ThemeColorSpec.Spec2021
    }
    val themeController = remember(colorSchemeMode, resolvedKeyColor, resolvedPaletteStyle, resolvedColorSpec) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = resolvedKeyColor,
            colorSpec = resolvedColorSpec,
            paletteStyle = resolvedPaletteStyle,
        )
    }

    MiuixTheme(
        controller = themeController,
        textStyles = tabularTextStyles,
    ) {
        val supportsGlassNav = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val blurActive = supportsGlassNav && settingsViewModel.uiMobileBlurEnabled && isRuntimeShaderSupported()
        val navigationBackdrop = if (blurActive) {
            rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.background)
        } else {
            null
        }
        val glassScene = remember(navigationBackdrop) { navigationBackdrop?.let(::MobileGlassScene) }
        CompositionLocalProvider(
            TvLocalTextStyle provides TvLocalTextStyle.current.withTabularFigures(),
            LocalSquircleEnabled provides settingsViewModel.uiMobileSquircleEnabled,
            LocalMobileHaptics provides haptics,
            LocalMobileScrollEndHaptic provides settingsViewModel.uiMobileScrollEndHaptic,
            LocalMobileGlassScene provides glassScene,
            LocalLinkSender provides sender,
        ) {
        Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                if (!settingsViewModel.appAgreementAgreed) {
                    MobileAgreementContent(
                        onAgree = {
                            settingsViewModel.appAgreementAgreed = true
                            settingsViewModel.uiFocusOptimize = false
                        },
                        onDisagree = onBackPressed,
                    )
                } else {
                    PopupHandleableApplication {
                        key(settingsViewModel.videoPlayerCore) {
                            val currentGroups by rememberUpdatedState(filteredChannelGroupList)
                            val currentEpg by rememberUpdatedState(epgList)
                            val currentToggleFav by rememberUpdatedState(::toggleFavorite)

                            val videoPlayerState = rememberVideoPlayerState(
                                defaultDisplayModeProvider = { settingsViewModel.videoPlayerDisplayMode },
                                pauseInBackground = pictureInPictureHost == null,
                            )
                            val mainContentState = rememberMainContentState(
                                videoPlayerState = videoPlayerState,
                                channelGroupListProvider = { currentGroups },
                                favoriteChannelListProvider = favoriteChannelListProvider,
                                settingsViewModel = settingsViewModel,
                                epgListProvider = { currentEpg },
                                playOnInit = playerOpen,
                            )

                            LaunchedEffect(playerOpen, filteredChannelGroupList) {
                                if (playerOpen && mainContentState.currentChannel == Channel.EMPTY &&
                                    filteredChannelGroupList.isNotEmpty()
                                ) {
                                    val lastPlayed = settingsViewModel.iptvChannelLastPlay
                                    val target = filteredChannelGroupList.channelList.firstOrNull { it == lastPlayed }
                                        ?: filteredChannelGroupList.channelFirstOrNull()
                                    if (target != null && target != Channel.EMPTY) {
                                        mainContentState.changeCurrentChannel(target)
                                    }
                                }
                            }

                            fun openPlayer(channel: Channel, programme: EpgProgramme? = null, lineIdx: Int? = null) {
                                if (channel.lineList.isEmpty()) return
                                mainContentState.changeCurrentChannel(
                                    channel,
                                    lineIdx = lineIdx,
                                    playbackEpgProgramme = programme,
                                    forceReload = true,
                                )
                                playerOpen = true
                            }

                            LaunchedEffect(startupLivePending, uiState is MainUiState.Ready, settingsViewModel.appAgreementAgreed) {
                                if (startupLivePending && settingsViewModel.appAgreementAgreed && uiState is MainUiState.Ready) {
                                    startupLivePending = false
                                    if (!playerOpen && filteredChannelGroupList.isNotEmpty()) {
                                        val lastPlayed = settingsViewModel.iptvChannelLastPlay
                                        val target = filteredChannelGroupList.channelList.firstOrNull { it == lastPlayed }
                                            ?: filteredChannelGroupList.channelFirstOrNull()
                                        if (target != null && target != Channel.EMPTY) {
                                            openPlayer(target)
                                        }
                                    }
                                }
                            }

                            fun closePlayer() {
                                mainContentState.stopPlayback()
                                playerOpen = false
                                onFullscreenChange(false)
                            }

                            if (!playerOpen && !inPictureInPicture) {
                                MobileTvLinkSheet(sender, filteredChannelGroupList.channelList, settingsViewModel)
                            }
                            fun selectLive(channel: Channel) {
                                if (sender.controlsTv) sender.play(channel) else openPlayer(channel)
                            }
                            fun selectLiveLine(channel: Channel, lineIdx: Int) {
                                if (sender.controlsTv) sender.play(channel, lineIdx) else openPlayer(channel, lineIdx = lineIdx)
                            }
                            fun selectCatchup(channel: Channel, prog: EpgProgramme) {
                                if (sender.controlsTv) sender.play(channel, replay = prog) else openPlayer(channel, prog)
                            }

                            val playerBackPreview = rememberMobileBackPreview(
                                enabled = playerOpen && !inPictureInPicture,
                                previewEnabled = !isPlayerScreenLocked,
                                onBack = {
                                    when {
                                        isFullscreen && isPlayerScreenLocked -> {
                                            revealLockTrigger++
                                            Snackbar.show("已锁定全屏，点击左侧锁图标解锁")
                                        }
                                        isFullscreen -> onFullscreenChange(false)
                                        else -> closePlayer()
                                    }
                                },
                            )

                            val isCurrentFavorite by remember(mainContentState, settingsViewModel) {
                                derivedStateOf {
                                    val ch = mainContentState.currentChannel
                                    when {
                                        !settingsViewModel.iptvChannelFavoriteEnable || ch == Channel.EMPTY -> null
                                        settingsViewModel.iptvChannelFavoriteList.any { it.channel == ch } -> true
                                        currentGroups.channelGroupIdx(ch) >= 0 -> false
                                        else -> null
                                    }
                                }
                            }

                            DisposableEffect(pictureInPictureHost, mainContentState, videoPlayerState, settingsViewModel) {
                                val controls = ChannelPlaybackControls(
                                    player = videoPlayerState,
                                    isCurrentDestination = { playerOpen && mainContentState.currentChannel != Channel.EMPTY },
                                    channelName = { mainContentState.currentChannel.name },
                                    programmeTimelineAt = { at ->
                                        val live = EpgDisplaySchedule.recent(
                                            currentEpg.displayGuide(mainContentState.currentChannel, at).programmeList,
                                            at,
                                        ).now
                                        val active = (mainContentState.currentPlaybackEpgProgramme ?: live)?.takeIf {
                                            it.title.isNotBlank() && it.title != EpgDisplaySchedule.UNKNOWN_TITLE
                                        }
                                        val tl = mainContentState.playbackTimeline(live, at)
                                        active to tl
                                    },
                                    logoUrls = {
                                        val ch = mainContentState.currentChannel
                                        if (settingsViewModel.uiShowChannelLogo && ch != Channel.EMPTY) {
                                            val preferred = ch.resolveLogo(
                                                settingsViewModel.iptvChannelLogoOverride,
                                                settingsViewModel.iptvChannelLogoProvider,
                                            )
                                            listOfNotNull(preferred, ch.logo).filter(String::isNotBlank).distinct()
                                        } else emptyList()
                                    },
                                    previousChannel = mainContentState::changeCurrentChannelToPrev,
                                    nextChannel = mainContentState::changeCurrentChannelToNext,
                                    isFavorite = { isCurrentFavorite },
                                    toggleFavorite = { currentToggleFav(mainContentState.currentChannel) },
                                    stopPlayback = {
                                        mainContentState.stopPlayback()
                                        if (pictureInPictureHost?.playbackInPictureInPicture == true) {
                                            pictureInPictureHost.finish()
                                        }
                                    },
                                )
                                pictureInPictureHost?.channelPlaybackControls = controls
                                onDispose {
                                    if (pictureInPictureHost?.channelPlaybackControls === controls) {
                                        pictureInPictureHost.channelPlaybackControls = null
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        when {
                                            isFullscreen || inPictureInPicture -> Color.Black
                                            selectedTab == navItems.lastIndex -> MiuixTheme.colorScheme.surface
                                            else -> MiuixTheme.colorScheme.background
                                        },
                                    ),
                            ) {
                                val previewingBrowse = !isFullscreen && playerBackPreview.progress.value > 0f
                                if (!inPictureInPicture && (!playerOpen || previewingBrowse)) {
                                    Box(Modifier.fillMaxSize()) {
                                        val recentChannels = remember(
                                            settingsViewModel.iptvChannelHistory,
                                            settingsViewModel.iptvSourceCurrent,
                                            filteredChannelGroupList,
                                        ) {
                                            ChannelList(
                                                settingsViewModel.iptvChannelHistory.channels(
                                                    settingsViewModel.iptvSourceCurrent,
                                                    filteredChannelGroupList.channelList,
                                                )
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (navigationBackdrop != null) {
                                                        Modifier.layerBackdrop(navigationBackdrop)
                                                    } else if (legacyBackdropLayer != null) {
                                                        Modifier.onGloballyPositioned { coords ->
                                                            backdropOriginInRoot = coords.positionInRoot()
                                                        }.drawWithContent {
                                                            legacyBackdropLayer.record {
                                                                this@drawWithContent.drawContent()
                                                            }
                                                            drawLayer(legacyBackdropLayer)
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                        ) {
                                            var visitedTabMask by remember { mutableIntStateOf(1 shl selectedTab) }
                                            if ((visitedTabMask and (1 shl selectedTab)) == 0) {
                                                visitedTabMask = visitedTabMask or (1 shl selectedTab)
                                            }
                                            val tabBackProgress = if (selectedTab != 0) tabBackPreview.progress.value else 0f
                                            if (tabBackProgress > 0f && (visitedTabMask and 1) == 0) {
                                                visitedTabMask = visitedTabMask or 1
                                            }

                                            Box(modifier = Modifier.fillMaxSize()) {
                                                if (visitedTabMask != (1 shl selectedTab)) {
                                                    // Prevent touches on non-interactive whitespace of the active tab from falling through to cached tabs below.
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .zIndex(0.75f)
                                                            .pointerInput(Unit) {
                                                                awaitPointerEventScope {
                                                                    while (true) {
                                                                        val event = awaitPointerEvent()
                                                                        event.changes.forEach { it.consume() }
                                                                    }
                                                                }
                                                            },
                                                    )
                                                }

                                                for (tabIndex in navItems.indices) {
                                                    if ((visitedTabMask and (1 shl tabIndex)) == 0) continue
                                                    key(tabIndex) {
                                                        val isSelected = selectedTab == tabIndex
                                                        val isBackTarget = tabIndex == 0 && selectedTab != 0 && tabBackProgress > 0f
                                                        val tabVisible = isSelected || isBackTarget
                                                        val tabZIndex = when {
                                                            isSelected -> 1f
                                                            isBackTarget -> 0.5f
                                                            else -> 0f
                                                        }
                                                        val tabBgColor = if (tabIndex == navItems.lastIndex) {
                                                            MiuixTheme.colorScheme.surface
                                                        } else {
                                                            MiuixTheme.colorScheme.background
                                                        }
                                                        val insets = if (tabIndex == 0 || tabIndex == navItems.lastIndex) {
                                                            // Channel and settings headers draw behind the status bar.
                                                            Modifier
                                                        } else {
                                                            Modifier.statusBarsPadding()
                                                        }

                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .zIndex(tabZIndex)
                                                                .graphicsLayer {
                                                                    alpha = when {
                                                                        isSelected -> 1f - tabBackProgress
                                                                        isBackTarget -> 1f
                                                                        else -> 0f
                                                                    }
                                                                }
                                                                .drawWithContent {
                                                                    if (tabVisible) drawContent()
                                                                }
                                                                .then(
                                                                    if (tabVisible) Modifier.background(tabBgColor) else Modifier,
                                                                )
                                                                .then(
                                                                    if (!isSelected) Modifier.clearAndSetSemantics {} else Modifier,
                                                                )
                                                                .then(insets),
                                                        ) {
                                                            browseState.SaveableStateProvider(tabIndex) {
                                                                when (tabIndex) {
                                                                    0 -> MobileChannelsTab(
                                                                        uiState = uiState,
                                                                        filteredChannelGroupList = filteredChannelGroupList,
                                                                        recentChannels = recentChannels,
                                                                        epgList = epgList,
                                                                        currentChannel = Channel.EMPTY,
                                                                        favoriteChannels = orderedFavorites,
                                                                        settingsViewModel = settingsViewModel,
                                                                        nowMillis = browseNowMillis,
                                                                        bottomContentPadding = bottomFloatingBarPadding,
                                                                        onSelectChannel = ::selectLive,
                                                                        onSelectChannelLine = ::selectLiveLine,
                                                                        onPlayCatchup = ::selectCatchup,
                                                                        onToggleReserve = mainContentState::reverseEpgProgrammeOrNot,
                                                                        preferredLine = mainContentState::preferredLine,
                                                                        onToggleFavorite = ::toggleFavorite,
                                                                        onOpenSourceSettings = { sourcesOpen = true },
                                                                        sourceRefresh = sourceRefresh,
                                                                        active = isSelected && !sourcesOpen && !playerOpen,
                                                                        onSourceChanged = mainViewModel::clearChannelsForSourceChange,
                                                                        onReload = ::reloadAll,
                                                                    )

                                                                    1 -> MobileFavoritesTab(
                                                                        orderedFavorites = orderedFavorites,
                                                                        allChannels = filteredChannelGroupList.channelList,
                                                                        epgList = epgList,
                                                                        currentChannel = Channel.EMPTY,
                                                                        settingsViewModel = settingsViewModel,
                                                                        nowMillis = browseNowMillis,
                                                                        bottomContentPadding = bottomFloatingBarPadding,
                                                                        onSelectChannel = ::selectLive,
                                                                        onSelectChannelLine = ::selectLiveLine,
                                                                        onPlayCatchup = ::selectCatchup,
                                                                        onToggleReserve = mainContentState::reverseEpgProgrammeOrNot,
                                                                        preferredLine = mainContentState::preferredLine,
                                                                        onToggleFavorite = ::toggleFavorite,
                                                                        onClearFavorites = {
                                                                            settingsViewModel.iptvChannelFavoriteList = ChannelFavoriteList()
                                                                            Snackbar.show("已清空所有收藏")
                                                                        },
                                                                    )

                                                                    2 -> MobileEpgTab(
                                                                        preferredLine = mainContentState::preferredLine,
                                                                        allChannels = filteredChannelGroupList.channelList,
                                                                        currentChannel = mainContentState.currentChannel,
                                                                        currentPlaybackProgramme = null,
                                                                        epgList = epgList,
                                                                        reserveList = settingsViewModel.epgChannelReserveList,
                                                                        settingsViewModel = settingsViewModel,
                                                                        nowMillis = browseNowMillis,
                                                                        bottomContentPadding = bottomFloatingBarPadding,
                                                                        onPlayLiveChannel = { ch ->
                                                                            selectLive(ch)
                                                                        },
                                                                        onPlayCatchup = ::selectCatchup,
                                                                        onToggleReserve = { ch, prog ->
                                                                            mainContentState.reverseEpgProgrammeOrNot(ch, prog)
                                                                        },
                                                                    )

                                                                    else -> MobileSettingsTab(
                                                                        listState = settingsListState,
                                                                        barState = settingsBarState,
                                                                        channelGroupList = channelGroupList,
                                                                        settingsViewModel = settingsViewModel,
                                                                        updateViewModel = updateViewModel,
                                                                        onOpenSourceSettings = { sourcesOpen = true },
                                                                        bottomContentPadding = bottomFloatingBarPadding,
                                                                        isActiveTab = isSelected,
                                                                        onReload = ::reloadAll,
                                                                        onOpenEpgSources = { epgSourcesOpen = true },
                                                                        onCheckUpdate = { checkUpdate(quiet = false) },
                                                                        onOpenSubPage = { settingsSubPage = it },
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (supportsGlassNav) {
                                            val glassItems = remember(navItems) {
                                                navItems.map { GlassNavigationItem(icon = it.icon, label = it.label) }
                                            }
                                            GlassNavigationBar(
                                                items = glassItems,
                                                selectedIndex = selectedTab,
                                                onSelect = { selectedTab = it },
                                                backdrop = navigationBackdrop,
                                                modifier = Modifier.align(Alignment.BottomCenter)
                                                    .navigationBarsPadding()
                                                    .padding(horizontal = 26.dp)
                                                    .padding(bottom = 4.dp),
                                                defaultWindowInsetsPadding = false,
                                                height = 60.dp,
                                            )
                                        } else {
                                            MobileGlassNavigationBar(
                                                items = navItems,
                                                selected = selectedTab,
                                                backdropLayer = legacyBackdropLayer,
                                                blurEnabled = settingsViewModel.uiMobileBlurEnabled,
                                                backdropOriginInRoot = backdropOriginInRoot,
                                                onClick = { selectedTab = it },
                                                modifier = Modifier.align(Alignment.BottomCenter),
                                            )
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = settingsSubPage != null && !inPictureInPicture && !playerOpen,
                                    enter = slideInHorizontally(tween(240)) { it },
                                    exit = slideOutHorizontally(tween(200)) { it },
                                ) {
                                    var retainedSubPage by remember { mutableStateOf(settingsSubPage) }
                                    if (settingsSubPage != null) retainedSubPage = settingsSubPage
                                    retainedSubPage?.let { activeSubPage ->
                                        MobileSettingsSubPageHost(
                                            page = activeSubPage,
                                            settingsViewModel = settingsViewModel,
                                            onReload = ::reloadAll,
                                            onBack = { settingsSubPage = null },
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = epgSourcesOpen && !inPictureInPicture && !playerOpen,
                                    enter = slideInHorizontally(tween(240)) { it },
                                    exit = slideOutHorizontally(tween(200)) { it },
                                ) {
                                    MobileEpgSourcesPage(
                                        settings = settingsViewModel,
                                        refresh = epgRefresh,
                                        onReload = ::reloadAll,
                                        onBack = { epgSourcesOpen = false },
                                    )
                                }
                                AnimatedVisibility(
                                    visible = sourcesOpen && !inPictureInPicture && !playerOpen,
                                    enter = slideInHorizontally(tween(240)) { it },
                                    exit = slideOutHorizontally(tween(200)) { it },
                                ) {
                                    MobileIptvSourcesPage(
                                        settingsViewModel = settingsViewModel,
                                        refresh = sourceRefresh,
                                        onReload = ::reloadAll,
                                        onRefreshed = { mainViewModel.init(reuseFreshCache = true) },
                                        onAddressChanged = mainViewModel::clearChannelsForSourceChange,
                                        onBack = { sourcesOpen = false },
                                    )
                                }
                                if (playerOpen || inPictureInPicture) {
                                    var playbackNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
                                    LaunchedEffect(Unit) {
                                        while (true) {
                                            val current = System.currentTimeMillis()
                                            delay(1_000L - (current % 1_000L))
                                            playbackNowMillis = System.currentTimeMillis()
                                        }
                                    }
                                    Box(Modifier.fillMaxSize().mobileBackPreview(playerBackPreview)) {
                                        MobilePlaybackScreen(
                                            videoPlayerState = videoPlayerState,
                                            mainContentState = mainContentState,
                                            channelGroups = filteredChannelGroupList,
                                            epgList = epgList,
                                            settingsViewModel = settingsViewModel,
                                            isFavorite = isCurrentFavorite,
                                            isFullscreen = isFullscreen,
                                            isScreenLocked = isPlayerScreenLocked,
                                            revealLockTrigger = revealLockTrigger,
                                            inPictureInPicture = inPictureInPicture,
                                            nowMillis = playbackNowMillis,
                                            onToggleFavorite = { toggleFavorite(mainContentState.currentChannel) },
                                            onToggleChannelFavorite = ::toggleFavorite,
                                            onToggleFullscreen = onFullscreenChange,
                                            onToggleScreenLock = {
                                                isPlayerScreenLocked = !isPlayerScreenLocked
                                                haptics.confirm()
                                            },
                                            onBack = ::closePlayer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!inPictureInPicture) {
                    val components = settingsViewModel.playerComponents
                    MobileGlassDialog(
                        show = components.visible,
                        title = components.title,
                        summary = components.message,
                        onDismissRequest = components::dismiss,
                    ) {
                        MobileDialogButtonRow(
                            dismissText = components.dismissText,
                            onDismiss = components::dismiss,
                            confirmText = components.confirmText,
                            onConfirm = components::confirm,
                        )
                    }
                    MobileRemoteEscapeDialog(
                        show = showRemoteTvPrompt,
                        onConfirmSwitchToTv = onConfirmSwitchToTv,
                        onDismiss = onDismissRemoteTvPrompt,
                    )
                    MobileUpdateAvailableDialog(
                        show = showUpdateDialog && updateViewModel.isUpdateAvailable,
                        updateViewModel = updateViewModel,
                        onDismiss = { showUpdateDialog = false },
                    )
                }
            }
        }
        if (!inPictureInPicture) {
            if (settingsViewModel.debugShowFps) {
                MobileFpsMonitorOverlay(
                    isFullscreen = isFullscreen,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
            MobileSnackbarUI(darkTheme = darkTheme || isFullscreen)
        }
        }
        }
    }
}

@Composable
private fun MobileFpsMonitorOverlay(
    isFullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = rememberMonitorFpsState()
    Column(
        modifier = modifier
            .then(if (isFullscreen) Modifier.padding(top = 12.dp, end = 16.dp) else Modifier.statusBarsPadding().padding(top = 52.dp, end = 12.dp))
            .width(104.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "FPS ${state.current}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        ) {
            val fpsList = state.history
            if (fpsList.isEmpty()) return@Canvas
            val barSpacing = 1.5.dp.toPx()
            val barWidth = ((size.width - (fpsList.size - 1) * barSpacing) / fpsList.size).coerceAtLeast(1f)
            for (i in fpsList.indices) {
                val fps = fpsList[i]
                val barHeight = (fps.coerceIn(0, 120) / 120f) * size.height
                val x = i * (barWidth + barSpacing)
                val y = size.height - barHeight
                val barColor = when {
                    fps <= 30 -> Color(0xFFF44336)
                    fps <= 50 -> Color(0xFFFFCA28)
                    else -> Color(0xFF29B6F6)
                }
                drawRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                )
            }
        }
    }
}

@Composable
private fun MobileRemoteEscapeDialog(
    show: Boolean,
    onConfirmSwitchToTv: () -> Unit,
    onDismiss: () -> Unit,
) {
    SuppressGlobalSnackbar(active = show)

    MobileGlassDialog(
        show = show,
        title = "检测到遥控器操作",
        summary = "当前为手机竖屏触控界面。再按遥控器【确定】键可立即切换为电视横屏界面，按【返回】键保持竖屏。",
        onDismissRequest = onDismiss,
    ) {
        MobileDialogButtonRow(
            dismissText = "保持竖屏",
            onDismiss = onDismiss,
            confirmText = "切换电视横屏",
            onConfirm = onConfirmSwitchToTv,
        )
    }
}

@Composable
private fun MobileUpdateAvailableDialog(
    show: Boolean,
    updateViewModel: UpdateViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingInstall by remember { mutableStateOf<File?>(null) }
    var downloadFailed by remember(show, updateViewModel.latestRelease.version) { mutableStateOf(false) }
    val (_, requestPermission) = rememberCanRequestPackageInstallsPermission { granted ->
        val file = pendingInstall ?: return@rememberCanRequestPackageInstallsPermission
        pendingInstall = null
        if (granted) {
            onDismiss()
            runCatching {
                check(file.isFile)
                ApkInstaller.installApk(context, file.path)
            }.onFailure { Snackbar.show("无法打开更新安装界面", type = SnackbarType.ERROR) }
        }
    }
    val release = updateViewModel.latestRelease
    val busy = updateViewModel.isUpdating || pendingInstall != null
    val verifying = updateViewModel.isVerifyingUpdate || pendingInstall != null
    val progress = updateViewModel.downloadProgress

    SuppressGlobalSnackbar(active = show)

    MobileGlassDialog(
        show = show,
        title = "发现新版本 v${release.version}",
        summary = if (downloadFailed) {
            updateViewModel.downloadError?.takeIf { it.isNotBlank() }
                ?: "下载安装包或校验失败，请重试或切换 GitHub 镜像源。"
        } else {
            "下载完成后将自动校验 SHA-256 并调起系统安装"
        },
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (release.description.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .mobileReadingScroll()
                        .padding(12.dp),
                ) {
                    Text(
                        text = release.description,
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
            if (busy) {
                val pct = (progress ?: if (verifying) 100 else 0).coerceIn(0, 100)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (verifying) "正在校验安装包…" else "正在下载更新包…",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pct / 100f)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary),
                        )
                    }
                }
            }
            val btnLabel = when {
                !busy -> "立即更新"
                verifying -> "正在校验…"
                progress != null -> "下载中 ${progress.coerceIn(0, 100)}%"
                else -> "下载校验中…"
            }
            MobileDialogButtonRow(
                dismissText = "稍后",
                onDismiss = { if (!busy) onDismiss() },
                dismissEnabled = !busy,
                confirmText = btnLabel,
                confirmEnabled = !busy,
                onConfirm = {
                    scope.launch {
                        if (busy) return@launch
                        downloadFailed = false
                        val file = updateViewModel.downloadVerifiedUpdate(context)
                        if (file == null) {
                            downloadFailed = true
                        } else {
                            pendingInstall = file
                            requestPermission()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun MobileAgreementContent(
    modifier: Modifier = Modifier,
    onAgree: () -> Unit,
    onDisagree: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SmallTopAppBar(title = "使用须知")
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            insideMargin = PaddingValues(18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .mobileReadingScroll(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "欢迎使用 ${Constants.APP_TITLE}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                val messages = listOf(
                    "请在使用前仔细阅读以下内容：",
                    "1. 本软件为开源软件，仅供学习交流使用，禁止用于任何商业用途。",
                    "2. 本软件不提供任何直播内容，所有直播内容均来自网络。",
                    "3. 本软件完全基于您个人意愿使用，您应该对自己的使用行为和所有结果承担全部责任。",
                    "4. 如果本软件存在侵犯您的合法权益的情况，请及时与作者联系，作者将会及时删除有关内容。",
                    "如您继续使用本软件即代表您已完全理解并同意上述内容。",
                )
                messages.forEach { line ->
                    Text(
                        text = line,
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        MobileDialogButtonRow(
            dismissText = "退出应用",
            onDismiss = onDisagree,
            confirmText = "同意并继续",
            onConfirm = onAgree,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        )
    }
}
