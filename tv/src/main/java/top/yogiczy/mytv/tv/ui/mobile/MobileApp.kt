package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource.Companion.needExternalStoragePermission
import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ChannelPlaybackControls
import top.yogiczy.mytv.tv.LocalPictureInPictureHost
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.material.SnackbarUI
import top.yogiczy.mytv.tv.ui.rememberDoubleBackPressedExitState
import top.yogiczy.mytv.tv.ui.screen.channels.components.resolveLogo
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.main.MainViewModel
import top.yogiczy.mytv.tv.ui.screen.main.mainVM
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yogiczy.mytv.tv.ui.screen.update.updateVM
import top.yogiczy.mytv.tv.ui.screensold.main.components.rememberMainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.rememberVideoPlayerState
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.rememberReadExternalStoragePermission
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

@RequiresApi(Build.VERSION_CODES.N)
@Composable
fun MobileApp(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    updateViewModel: UpdateViewModel = updateVM,
    mainViewModel: MainViewModel = mainVM,
    isFullscreen: Boolean = false,
    onFullscreenChange: (Boolean) -> Unit = {},
    onAutoRotateAllowedChange: (Boolean) -> Unit = {},
    onStatusBarDarkBackgroundChange: (Boolean) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val darkTheme = isSystemInDarkTheme()
    val coroutineScope = rememberCoroutineScope()
    val uiState by mainViewModel.uiState.collectAsState()
    val pictureInPictureHost = LocalPictureInPictureHost.current
    val inPictureInPicture = pictureInPictureHost?.playbackInPictureInPicture == true
    val doubleBackExitState = rememberDoubleBackPressedExitState()

    mainViewModel.needRefresh = { settingsViewModel.refresh() }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val browseState = rememberSaveableStateHolder()
    var openSourceSheetTrigger by remember { mutableIntStateOf(0) }
    var startupUpdateChecked by rememberSaveable { mutableStateOf(false) }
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
    val epgList = (uiState as? MainUiState.Ready)?.epgList ?: EpgList()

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
    }

    fun checkUpdate(quiet: Boolean = true) {
        coroutineScope.launch {
            if (!quiet) Snackbar.show("正在检查更新...", leadingLoading = true, duration = 5000)
            if (quiet) delay(3000)
            updateViewModel.checkUpdate(
                BuildConfig.VERSION_NAME,
                settingsViewModel.updateChannel,
                settingsViewModel.updateGitHubSource,
                settingsViewModel.preferredUpdateMirrors(),
            )
            if (!quiet) {
                when {
                    updateViewModel.checkError != null -> Snackbar.show(
                        "检查更新失败，请检查网络连接",
                        type = SnackbarType.ERROR,
                    )
                    updateViewModel.isUpdateAvailable -> Snackbar.show("发现新版本: v${updateViewModel.latestRelease.version}")
                    else -> Snackbar.show("当前已是最新版本")
                }
            } else if (updateViewModel.isUpdateAvailable &&
                settingsViewModel.appLastLatestVersion != updateViewModel.latestRelease.version
            ) {
                settingsViewModel.appLastLatestVersion = updateViewModel.latestRelease.version
                Snackbar.show("发现新版本: v${updateViewModel.latestRelease.version}")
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

    BackHandler(enabled = !playerOpen && !inPictureInPicture) {
        when {
            selectedTab != 0 -> selectedTab = 0
            doubleBackExitState.allowExit -> onBackPressed()
            else -> {
                doubleBackExitState.backPress()
                Snackbar.show("再按一次退出")
            }
        }
    }

    val navItems = remember {
        listOf(
            NavigationItem("频道", Icons.Outlined.LiveTv),
            NavigationItem("收藏", Icons.Outlined.StarBorder),
            NavigationItem("节目单", Icons.Outlined.CalendarViewDay),
            NavigationItem("设置", Icons.Outlined.Settings),
        )
    }

    val backdropLayer = rememberGraphicsLayer()
    var backdropOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val navBarSystemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomFloatingBarPadding = navBarSystemBottom + 68.dp

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L - (nowMillis % 1_000L))
            nowMillis = System.currentTimeMillis()
        }
    }

    MiuixTheme(colors = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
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

                            fun openPlayer(channel: Channel, programme: EpgProgramme? = null) {
                                if (channel.lineList.isEmpty()) return
                                mainContentState.changeCurrentChannel(channel, playbackEpgProgramme = programme, forceReload = true)
                                playerOpen = true
                            }

                            fun closePlayer() {
                                mainContentState.stopPlayback()
                                playerOpen = false
                                onFullscreenChange(false)
                            }

                            BackHandler(enabled = playerOpen && !inPictureInPicture) {
                                when {
                                    isFullscreen && isPlayerScreenLocked -> {
                                        revealLockTrigger++
                                        Snackbar.show("已锁定全屏，点击左侧锁图标解锁")
                                    }
                                    isFullscreen -> onFullscreenChange(false)
                                    else -> closePlayer()
                                }
                            }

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
                                        val currentLine = mainContentState.currentChannel.lineList
                                            .getOrNull(mainContentState.currentChannelLineIdx)
                                        val tl = PlaybackControllerTimeline.resolve(
                                            position = videoPlayerState.currentPosition,
                                            duration = videoPlayerState.duration,
                                            nativeAbsolute = videoPlayerState.positionIsAbsolute,
                                            replay = mainContentState.currentPlaybackEpgProgramme,
                                            live = live,
                                            supportsReplay = currentLine?.let(ChannelPlayback::isSupported) == true,
                                            now = at,
                                        )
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

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (isFullscreen || inPictureInPicture) Color.Black
                                        else MiuixTheme.colorScheme.background,
                                    ),
                            ) {
                                if (playerOpen || inPictureInPicture) {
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
                                        nowMillis = nowMillis,
                                        onToggleFavorite = { toggleFavorite(mainContentState.currentChannel) },
                                        onToggleFullscreen = onFullscreenChange,
                                        onToggleScreenLock = { isPlayerScreenLocked = !isPlayerScreenLocked },
                                        onBack = ::closePlayer,
                                    )
                                } else {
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
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .onGloballyPositioned { coords ->
                                                backdropOriginInRoot = coords.positionInRoot()
                                            }
                                            .drawWithContent {
                                                backdropLayer.record {
                                                    this@drawWithContent.drawContent()
                                                }
                                                drawLayer(backdropLayer)
                                            },
                                    ) {
                                        browseState.SaveableStateProvider(selectedTab) {
                                            when (selectedTab) {
                                                0 -> MobileChannelsTab(
                                                    uiState = uiState,
                                                    filteredChannelGroupList = filteredChannelGroupList,
                                                    recentChannels = recentChannels,
                                                    epgList = epgList,
                                                    currentChannel = Channel.EMPTY,
                                                    favoriteChannels = orderedFavorites,
                                                    settingsViewModel = settingsViewModel,
                                                    nowMillis = nowMillis,
                                                    bottomContentPadding = bottomFloatingBarPadding,
                                                    onSelectChannel = { ch -> openPlayer(ch) },
                                                    onToggleFavorite = ::toggleFavorite,
                                                    onOpenSourceSettings = {
                                                        selectedTab = 3
                                                        openSourceSheetTrigger++
                                                    },
                                                    onReload = ::reloadAll,
                                                )

                                                1 -> MobileFavoritesTab(
                                                    orderedFavorites = orderedFavorites,
                                                    allChannels = filteredChannelGroupList.channelList,
                                                    epgList = epgList,
                                                    currentChannel = Channel.EMPTY,
                                                    settingsViewModel = settingsViewModel,
                                                    nowMillis = nowMillis,
                                                    bottomContentPadding = bottomFloatingBarPadding,
                                                    onSelectChannel = { ch -> openPlayer(ch) },
                                                    onToggleFavorite = ::toggleFavorite,
                                                    onClearFavorites = {
                                                        settingsViewModel.iptvChannelFavoriteList = ChannelFavoriteList()
                                                        Snackbar.show("已清空所有收藏")
                                                    },
                                                )

                                                2 -> MobileEpgTab(
                                                    allChannels = filteredChannelGroupList.channelList,
                                                    currentChannel = mainContentState.currentChannel,
                                                    currentPlaybackProgramme = null,
                                                    epgList = epgList,
                                                    reserveList = settingsViewModel.epgChannelReserveList,
                                                    settingsViewModel = settingsViewModel,
                                                    nowMillis = nowMillis,
                                                    bottomContentPadding = bottomFloatingBarPadding,
                                                    onPlayLiveChannel = { ch ->
                                                        openPlayer(ch)
                                                    },
                                                    onPlayCatchup = { ch, prog ->
                                                        openPlayer(ch, prog)
                                                    },
                                                    onToggleReserve = { ch, prog ->
                                                        mainContentState.reverseEpgProgrammeOrNot(ch, prog)
                                                    },
                                                )

                                                else -> MobileSettingsTab(
                                                    channelGroupList = channelGroupList,
                                                    settingsViewModel = settingsViewModel,
                                                    updateViewModel = updateViewModel,
                                                    externalOpenSourceTrigger = openSourceSheetTrigger,
                                                    bottomContentPadding = bottomFloatingBarPadding,
                                                    onReload = ::reloadAll,
                                                    onCheckUpdate = { checkUpdate(quiet = false) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (settingsViewModel.appAgreementAgreed && !playerOpen && !isFullscreen && !inPictureInPicture) {
                    MobileGlassNavigationBar(
                        items = navItems,
                        selected = selectedTab,
                        backdropLayer = backdropLayer,
                        backdropOriginInRoot = backdropOriginInRoot,
                        onClick = { selectedTab = it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                if (!inPictureInPicture) {
                    MyTvTheme {
                        SnackbarUI()
                    }
                }
            }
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
                    .verticalScroll(rememberScrollState()),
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "退出应用",
                onClick = onDisagree,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onAgree,
                modifier = Modifier.weight(1f),
            ) {
                Text("同意并继续", color = Color.White)
            }
        }
    }
}
