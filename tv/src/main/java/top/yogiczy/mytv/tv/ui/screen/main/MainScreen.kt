package top.yogiczy.mytv.tv.ui.screen.main

import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import top.yogiczy.mytv.tv.link.*
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.utlis.observeLanAddress
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavorite
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.chanelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.rememberDoubleBackPressedExitState
import top.yogiczy.mytv.tv.ui.screen.Screens
import top.yogiczy.mytv.tv.ui.screen.agreement.AgreementScreen
import top.yogiczy.mytv.tv.ui.screen.channels.ChannelsScreen
import top.yogiczy.mytv.tv.ui.screen.dashboard.DashboardScreen
import top.yogiczy.mytv.tv.ui.screen.favorites.FavoritesScreen
import top.yogiczy.mytv.tv.ui.screen.loading.LoadingScreen
import top.yogiczy.mytv.tv.ui.screen.multiview.MultiViewScreen
import top.yogiczy.mytv.tv.ui.screen.push.PushScreen
import top.yogiczy.mytv.tv.ui.screen.search.SearchScreen
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsCategories
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsScreen
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsSubCategories
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screen.update.UpdateAvailablePopup
import top.yogiczy.mytv.tv.ui.screen.update.UpdateHistoryScreen
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yogiczy.mytv.tv.ui.screen.update.updateVM
import top.yogiczy.mytv.tv.ui.utils.navigateSingleTop

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    updateViewModel: UpdateViewModel = updateVM,
    mainViewModel: MainViewModel = mainVM,
    onBackPressed: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val uiState by mainViewModel.uiState.collectAsState()

    mainViewModel.needRefresh = { settingsViewModel.refresh() }

    val channelGroupListProvider = {
        (uiState as? MainUiState.Ready)?.channelGroupList ?: ChannelGroupList()
    }
    val filteredChannelGroupListProvider = {
        (uiState as? MainUiState.Ready)?.filteredChannelGroupList ?: ChannelGroupList()
    }
    val epgListProvider = { uiState.epgList }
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

    val navController = rememberNavController()
    val startDestination = remember {
        initialMainDestination(
            settingsViewModel.appAgreementAgreed,
            settingsViewModel.iptvSourceList.isNotEmpty(),
            settingsViewModel.appStartupScreen,
            settingsViewModel.cloudSyncAutoPull,
        )
    }
    var pendingDestination by rememberSaveable { mutableStateOf<String?>(null) }
    var startupUpdateChecked by rememberSaveable { mutableStateOf(false) }
    var appliedEpgPastDays by remember { mutableIntStateOf(settingsViewModel.epgPastDays) }
    var showUpdatePopup by remember { mutableStateOf(false) }
    var manualUpdateChecking by remember { mutableStateOf(false) }

    // The home page can render saved favorites and navigation before channels finish loading.
    // Playback and channel-dependent pages still need the fully prepared channel list.
    fun navigateWithChannels(destination: String) {
        if (uiState is MainUiState.Ready) {
            navController.navigateSingleTop(destination)
        } else {
            pendingDestination = destination
            navController.navigateSingleTop(Screens.Loading())
        }
    }

    fun onChannelSelected(channel: Channel, clearFavoriteMode: Boolean = true) {
        if (clearFavoriteMode) {
            settingsViewModel.iptvChannelFavoriteListVisible = false
        }
        settingsViewModel.iptvChannelLastPlay = channel
        navigateWithChannels(Screens.Live())
    }

    fun onChannelFavoriteToggle(channel: Channel) {
        if (!settingsViewModel.iptvChannelFavoriteEnable) return


        if (settingsViewModel.iptvChannelFavoriteList.any { it.channel == channel }) {
            settingsViewModel.iptvChannelFavoriteList =
                ChannelFavoriteList(settingsViewModel.iptvChannelFavoriteList.filter {
                    it.channel != channel
                })

            Snackbar.show("取消收藏：${channel.name}")
        } else {
            if (uiState !is MainUiState.Ready) return
            val groupName = filteredChannelGroupListProvider().chanelGroup(channel).name
            val playlistPosition = channelGroupListProvider().channelsWithGroups()
                .indexOfFirst { (group, listedChannel) -> group == groupName && listedChannel.name == channel.name }
                .takeIf { it >= 0 }
            val favoriteChannel = ChannelFavorite(
                channel = channel,
                iptvSourceName = settingsViewModel.iptvSourceCurrent.name,
                groupName = groupName,
                playlistPosition = playlistPosition,
            )

            settingsViewModel.iptvChannelFavoriteList =
                ChannelFavoriteList(settingsViewModel.iptvChannelFavoriteList + favoriteChannel)

            Snackbar.show("已收藏：${channel.name}")
        }
    }

    fun onChannelFavoriteClear() {
        if (!settingsViewModel.iptvChannelFavoriteEnable) return

        settingsViewModel.iptvChannelFavoriteList = ChannelFavoriteList()
        Snackbar.show("已清空所有收藏")
    }

    fun checkUpdate(quiet: Boolean = true) {
        if (manualUpdateChecking || showUpdatePopup) return
        val origin = navController.currentBackStackEntry
        val messageId = "updateCheck"
        if (!quiet) {
            manualUpdateChecking = true
            Snackbar.show("正在检查更新…", leadingLoading = true, duration = Long.MAX_VALUE, id = messageId)
        }
        coroutineScope.launch {
            if (quiet) {
                delay(3000)
                if (manualUpdateChecking || showUpdatePopup) return@launch
            }
            try {
                updateViewModel.checkUpdate(
                    BuildConfig.VERSION_NAME,
                    settingsViewModel.updateChannel,
                    settingsViewModel.updateGitHubSource,
                    settingsViewModel.preferredUpdateMirrors(),
                )
            } finally {
                if (!quiet) {
                    Snackbar.dismiss(messageId)
                    manualUpdateChecking = false
                }
            }
            if (!quiet) {
                when {
                    updateViewModel.checkError != null -> Snackbar.show(
                        "检查更新失败，请检查网络连接", type = SnackbarType.ERROR, id = messageId,
                    )
                    !updateViewModel.isUpdateAvailable -> Snackbar.show("当前已是最新版本", id = messageId)
                    navController.currentBackStackEntry == origin -> showUpdatePopup = true
                    else -> Snackbar.show("发现新版本 v${updateViewModel.latestRelease.version}", id = messageId)
                }
                return@launch
            }
            if (manualUpdateChecking) return@launch
            if (!updateViewModel.isUpdateAvailable) return@launch
            if (settingsViewModel.appLastLatestVersion == updateViewModel.latestRelease.version) return@launch

            settingsViewModel.appLastLatestVersion = updateViewModel.latestRelease.version
            if (settingsViewModel.updateForceRemind) {
                showUpdatePopup = true
            } else {
                Snackbar.show("发现新版本 v${updateViewModel.latestRelease.version}")
            }
        }
    }

    fun reload() {
        pendingDestination = null
        settingsViewModel.refresh()
        mainViewModel.init()
        if (settingsViewModel.iptvSourceList.isNotEmpty() &&
            settingsViewModel.appStartupScreen == Screens.Dashboard()) {
            navController.navigate(Screens.Dashboard()) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
            return
        }
        navController.navigateUp()
        navController.navigateSingleTop(Screens.Loading())
    }

    LaunchedEffect(
        orderedFavorites,
        settingsViewModel.iptvChannelHistory,
        settingsViewModel.iptvChannelLastPlay,
    ) {
        mainViewModel.scheduleStartupSnapshotRefresh()
    }

    LaunchedEffect(uiState is MainUiState.Ready, settingsViewModel.appAgreementAgreed) {
        if (uiState is MainUiState.Ready && settingsViewModel.appAgreementAgreed && !startupUpdateChecked) {
            startupUpdateChecked = true
            checkUpdate()
        }
    }

    LaunchedEffect(settingsViewModel.updateChannel) {
        if (updateViewModel.checkedChannel.isNotEmpty() &&
            updateViewModel.checkedChannel != settingsViewModel.updateChannel
        ) {
            showUpdatePopup = false
            updateViewModel.clearCheckedRelease()
        }
    }

    LaunchedEffect(settingsViewModel.epgPastDays) {
        val days = settingsViewModel.epgPastDays
        if (days != appliedEpgPastDays) {
            appliedEpgPastDays = days
            mainViewModel.refreshEpgRetention()
        }
    }

    val app = LocalContext.current.applicationContext
    val remote = remember { TvRemote() }
    val receiver = remember(app) { LinkReceiver(app) }
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val pairing = route == Screens.Push()
    val paired by receiver.authorized.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateFlow.collectAsState()
    val enabled = settingsViewModel.appAgreementAgreed && (pairing || paired) && phase == Lifecycle.State.RESUMED
    var pushed by remember { mutableStateOf<Tune?>(null, referentialEqualityPolicy()) }
    val currentGroups by rememberUpdatedState(filteredChannelGroupListProvider)
    SideEffect { receiver.allowPair = pairing && enabled }
    LaunchedEffect(receiver) { receiver.load() }
    LaunchedEffect(route) { if (route != Screens.Live()) pushed = null }
    if (enabled) {
        val address by remember(app) { observeLanAddress(app) }.collectAsState(initial = null)
        LaunchedEffect(address) {
            val host = address ?: return@LaunchedEffect
            receiver.listen(host, remote) { request ->
                if (lifecycle.currentState != Lifecycle.State.RESUMED ||
                    navController.currentDestination?.route !in listOf(Screens.Live(), Screens.Dashboard(),
                        Screens.Push(), Screens.Channels(), Screens.Search(), Screens.Favorites())) return@listen "busy"
                val temporary = request.optString("op") == "temporary"
                val tune = if (temporary) request.temporaryTune() else request.match(currentGroups().channelList)
                if (tune == null) return@listen if (temporary) "unsupported" else "missing"
                pushed = if (request.optString("op") == "replay") {
                    tune.forReplay(request, System.currentTimeMillis()) { line ->
                        if (settingsViewModel.videoPlayerCore != top.yogiczy.mytv.tv.ui.utils.Configs.VideoPlayerCore.MEDIA3) {
                            if (ChannelPlayback.isNative(line)) line.copy(catchupWindowSeconds = 0) else line
                        } else {
                            val key = settingsViewModel.iptvSourceCurrent.lineCacheKey(line)
                            ChannelPlayback.withDvr(line, settingsViewModel.videoPlayerAutoDvr,
                                cachedSeconds = LinePlaybackCache.shared.records.value[key]?.dvrSeconds)
                        }
                    } ?: return@listen "unavailable"
                } else tune
                if (navController.currentDestination?.route != Screens.Live()) {
                    if (navController.currentDestination?.route == Screens.Push()) navController.popBackStack()
                    navController.navigate(Screens.Live()) { launchSingleTop = true }
                }
                "ok"
            }
        }
    }

    NavHost(
        modifier = modifier,
        navController = navController,
        startDestination = startDestination,
        enterTransition = { mainEnterTransition() },
        exitTransition = { mainExitTransition() },
        popEnterTransition = { livePopEnterTransition() },
        popExitTransition = { livePopExitTransition() },
        builder = {
            composable(Screens.Agreement()) {
                AgreementScreen(
                    onAgree = {
                        settingsViewModel.appAgreementAgreed = true
                        navController.navigateSingleTop(Screens.Loading())
                    },
                    onDisagree = onBackPressed,
                    onTouchTested = { settingsViewModel.uiFocusOptimize = false },
                )
            }

            composable(Screens.Loading()) {
                LoadingScreen(
                    mainUiState = uiState,
                    toDashboardScreen = {
                        val pending = pendingDestination
                        val destination = if (settingsViewModel.iptvSourceList.isEmpty()) {
                            Screens.Settings.withArgs(SettingsSubCategories.IPTV_SOURCE)
                        } else pending ?: settingsViewModel.appStartupScreen
                        pendingDestination = null
                        navController.navigate(destination) {
                            // An early home-page click must retain Home in the back stack.
                            // Normal startup/reload must discard Agreement and Loading.
                            if (pending != null) popUpTo(Screens.Loading()) { inclusive = true }
                            else popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    toSettingsScreen = { navController.navigateSingleTop(Screens.Settings()) },
                    onBackPressed = {
                        if (pendingDestination != null) {
                            pendingDestination = null
                            navController.popBackStack()
                        } else onBackPressed()
                    },
                )
            }

            composable(Screens.Dashboard()) {
                DashboardScreen(
                    recentChannelsProvider = {
                        settingsViewModel.iptvChannelHistory.channels(
                            settingsViewModel.iptvSourceCurrent, filteredChannelGroupListProvider().channelList,
                        )
                    },
                    toSettingsScreen = { navController.navigateSingleTop(Screens.Settings()) },
                    currentIptvSourceProvider = { settingsViewModel.iptvSourceCurrent },
                    channelFavoriteListProvider = { orderedFavorites },
                    onChannelSelected = { onChannelSelected(it) },
                    epgListProvider = epgListProvider,
                    toLiveScreen = { navigateWithChannels(Screens.Live()) },
                    toChannelsScreen = { navigateWithChannels(Screens.Channels()) },
                    toFavoritesScreen = { navigateWithChannels(Screens.Favorites()) },
                    toSearchScreen = { navigateWithChannels(Screens.Search()) },
                    toMultiViewScreen = { navigateWithChannels(Screens.MultiView()) },
                    toPushScreen = { navController.navigateSingleTop(Screens.Push()) },
                    toSettingsIptvSourceScreen = {
                        navController.navigateSingleTop(
                            Screens.Settings.withArgs(SettingsSubCategories.IPTV_SOURCE)
                        )
                    },
                    onReload = { mainViewModel.init(forceSubscriptionRefresh = true) },
                    onBackPressed = onBackPressed,
                )
            }

            composable(Screens.Live()) { backStackEntry ->
                val doubleBackPressedExitState = rememberDoubleBackPressedExitState()
                val currentBackStackEntry by navController.currentBackStackEntryAsState()

                key(settingsViewModel.videoPlayerCore) {
                    top.yogiczy.mytv.tv.ui.screensold.main.components.MainContent(
                        pushRequest = pushed,
                        remote = remote,
                        videoSurfaceVisible = transition.targetState != EnterExitState.PostExit,
                        isPlaybackDestination = {
                            currentBackStackEntry === backStackEntry &&
                                navController.currentBackStackEntry === backStackEntry
                        },
                        filteredChannelGroupListProvider = filteredChannelGroupListProvider,
                        favoriteChannelListProvider = favoriteChannelListProvider,
                        epgListProvider = epgListProvider,
                        onChannelFavoriteToggle = { onChannelFavoriteToggle(it) },
                        toSettingsScreen = {
                            if (it != null) {
                                navController.navigateSingleTop(Screens.Settings.withArgs(it))
                            } else {
                                navController.navigateSingleTop(Screens.Settings())
                            }
                        },
                        toDashboardScreen  ={
                            navController.navigateSingleTop(Screens.Dashboard())
                        },
                        onBackPressed = {
                            if (settingsViewModel.appStartupScreen == Screens.Live.name) {
                                onBackPressed()
                            } else {
                                if (doubleBackPressedExitState.allowExit) {
                                    navController.navigateUp()
                                } else {
                                    doubleBackPressedExitState.backPress()
                                    Snackbar.show("再按一次退出直播")
                                }
                            }
                        },
                    )
                }
            }

            composable(Screens.Channels()) {
                ChannelsScreen(
                    channelGroupListProvider = filteredChannelGroupListProvider,
                    onChannelSelected = { onChannelSelected(it) },
                    onChannelFavoriteToggle = { onChannelFavoriteToggle(it) },
                    epgListProvider = epgListProvider,
                    onBackPressed = { navController.navigateUp() },
                    allowTwoLineName = true,
                )
            }

            composable(Screens.Favorites()) {
                FavoritesScreen(
                    channelFavoriteListProvider = { orderedFavorites },
                    onChannelSelected = { onChannelSelected(it, clearFavoriteMode = false) },
                    onChannelFavoriteToggle = { onChannelFavoriteToggle(it) },
                    onChannelFavoriteClear = { onChannelFavoriteClear() },
                    epgListProvider = epgListProvider,
                    onBackPressed = { navController.navigateUp() },
                )
            }

            composable(Screens.Search()) {
                SearchScreen(
                    channelGroupListProvider = filteredChannelGroupListProvider,
                    onChannelSelected = { onChannelSelected(it) },
                    onChannelFavoriteToggle = { onChannelFavoriteToggle(it) },
                    epgListProvider = epgListProvider,
                    onBackPressed = { navController.navigateUp() },
                )
            }

            composable(Screens.Push()) {
                PushScreen(
                    receiver = receiver,
                    onBackPressed = { navController.navigateUp() },
                )
            }

            composable(
                Screens.Settings(),
                arguments = listOf(
                    navArgument(SettingsScreen.START_DESTINATION) { type = NavType.StringType }
                ),
            ) { backStackEntry ->
                val manualEpgProgress by mainViewModel.manualEpgProgress.collectAsState()
                SettingsScreen(
                    startDestinationProvider = {
                        val startDestination =
                            backStackEntry.arguments?.getString(SettingsScreen.START_DESTINATION)

                        if (startDestination == "{${SettingsScreen.START_DESTINATION}}") null
                        else startDestination
                    },
                    channelGroupListProvider = channelGroupListProvider,
                    latestVersionProvider = {
                        updateViewModel.latestRelease.version
                            .takeIf { updateViewModel.checkedChannel == settingsViewModel.updateChannel }
                            .orEmpty()
                    },
                    toUpdateScreen = { checkUpdate(quiet = false) },
                    toUpdateHistory = { navController.navigateSingleTop(Screens.UpdateHistory()) },
                    epgUpdateProgressProvider = { manualEpgProgress[it.url] },
                    onUpdateEpgSource = mainViewModel::updateEpgSource,
                    onReload = { reload() },
                    onBackPressed = {
                        // At the root, navigateUp() may relaunch the graph's start destination.
                        // Keep this page in place while the app handles its exit confirmation.
                        if (navController.previousBackStackEntry == null) onBackPressed()
                        else navController.popBackStack()
                    },
                )
            }

            composable(Screens.About()) {
                val manualEpgProgress by mainViewModel.manualEpgProgress.collectAsState()
                SettingsScreen(
                    startDestinationProvider = { SettingsCategories.ABOUT.name },
                    latestVersionProvider = {
                        updateViewModel.latestRelease.version
                            .takeIf { updateViewModel.checkedChannel == settingsViewModel.updateChannel }
                            .orEmpty()
                    },
                    toUpdateScreen = { checkUpdate(quiet = false) },
                    toUpdateHistory = { navController.navigateSingleTop(Screens.UpdateHistory()) },
                    epgUpdateProgressProvider = { manualEpgProgress[it.url] },
                    onUpdateEpgSource = mainViewModel::updateEpgSource,
                    onBackPressed = { navController.navigateUp() },
                )
            }

            composable(Screens.Update()) {
                LaunchedEffect(Unit) {
                    if (!navController.popBackStack()) {
                        navController.navigateSingleTop(Screens.Settings.withArgs(SettingsCategories.ABOUT))
                    }
                    checkUpdate(quiet = false)
                }
            }

            composable(Screens.UpdateHistory()) {
                UpdateHistoryScreen(
                    onBackPressed = { navController.navigateUp() },
                )
            }

            composable(Screens.MultiView()) {
                MultiViewScreen(
                    channelGroupListProvider = filteredChannelGroupListProvider,
                    epgListProvider = epgListProvider,
                    onBackPressed = { navController.navigateUp() },
                )
            }
        },
    )

    if (showUpdatePopup) UpdateAvailablePopup(updateViewModel) { showUpdatePopup = false }
}
