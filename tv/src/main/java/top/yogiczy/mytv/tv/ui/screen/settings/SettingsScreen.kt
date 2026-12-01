package top.yogiczy.mytv.tv.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCatalog
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsAboutScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsAppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsCloudSyncScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsControlScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsDebugScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsEpgScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsIptvScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsLogScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsNetworkScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsPermissionsScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsThemeScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsUiScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsUpdateScreen
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsVideoPlayerScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsAutoRestoreOnEntry
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsCategoryTitle
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsChannelGroupVisibilityScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsCloudSyncProviderScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsControlKeyActionsScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsEpgRefreshTimeThresholdScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsEpgSourceScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsIptvHybridModeScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsIptvSourceCacheTimeScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsIptvSourceScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsUiDensityScaleRatioScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsUiFontScaleRatioScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsUiScreenAutoCloseScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsUiTimeShowModeScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsUpdateChannelScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsVideoPlayerCoreScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsVideoPlayerDisplayModeScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsVideoPlayerLoadTimeoutScreen
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsVideoPlayerRenderModeScreen
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.navigateSingleTop
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

object SettingsScreen {
    const val START_DESTINATION = "startDestination"
}

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    startDestinationProvider: () -> String? = { null },
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    latestVersionProvider: () -> String = { "" },
    settingsViewModel: SettingsViewModel = settingsVM,
    toUpdateScreen: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onReload: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        while (true) {
            settingsViewModel.refresh()
            delay(1000)
        }
    }

    val rawStartDestination = remember { startDestinationProvider() }
    val initialInlineSubCategory = remember(rawStartDestination) {
        when (rawStartDestination) {
            SettingsSubCategories.IPTV_SOURCE.name -> SettingsSubCategories.IPTV_SOURCE
            SettingsSubCategories.CHANNEL_GROUP_VISIBILITY.name -> SettingsSubCategories.CHANNEL_GROUP_VISIBILITY
            SettingsSubCategories.EPG_SOURCE.name -> SettingsSubCategories.EPG_SOURCE
            SettingsSubCategories.UI_TIME_SHOW_MODE.name -> SettingsSubCategories.UI_TIME_SHOW_MODE
            SettingsSubCategories.CONTROL_KEY_ACTIONS.name -> SettingsSubCategories.CONTROL_KEY_ACTIONS
            else -> null
        }
    }
    val initialAutoOpenCorePicker = remember(rawStartDestination) {
        rawStartDestination == SettingsSubCategories.VIDEO_PLAYER_CORE.name
    }
    val initialCategory = remember(rawStartDestination, initialInlineSubCategory, initialAutoOpenCorePicker) {
        when {
            initialInlineSubCategory == SettingsSubCategories.IPTV_SOURCE ||
                initialInlineSubCategory == SettingsSubCategories.CHANNEL_GROUP_VISIBILITY -> SettingsCategories.IPTV
            initialInlineSubCategory == SettingsSubCategories.EPG_SOURCE -> SettingsCategories.EPG
            initialInlineSubCategory == SettingsSubCategories.UI_TIME_SHOW_MODE -> SettingsCategories.UI
            initialInlineSubCategory == SettingsSubCategories.CONTROL_KEY_ACTIONS -> SettingsCategories.CONTROL
            initialAutoOpenCorePicker -> SettingsCategories.VIDEO_PLAYER
            else -> SettingsCategories.entries.firstOrNull { it.name == rawStartDestination }
                ?: SettingsCategories.APP
        }
    }
    val navStartDestination = remember(rawStartDestination, initialInlineSubCategory, initialAutoOpenCorePicker) {
        if (initialInlineSubCategory == null &&
            !initialAutoOpenCorePicker &&
            rawStartDestination != null &&
            SettingsSubCategories.entries.any { it.name == rawStartDestination }
        ) {
            rawStartDestination
        } else {
            "categories"
        }
    }
    var returningFromSubcategory by rememberSaveable { mutableStateOf(false) }

    fun saveIptvSource(old: IptvSource?, updated: IptvSource) {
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
        Snackbar.show("订阅源已保存")
        settingsViewModel.refresh()
    }

    fun setCurrentIptvSource(source: IptvSource) {
        settingsViewModel.iptvSourceCurrent = source
        settingsViewModel.iptvChannelGroupHiddenList = emptySet()
        settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
        onReload()
    }

    fun deleteIptvSource(source: IptvSource) {
        settingsViewModel.iptvSourceList = IptvSourceList(settingsViewModel.iptvSourceList - source)
        if (settingsViewModel.iptvSourceCurrent == source) {
            settingsViewModel.iptvSourceCurrent =
                settingsViewModel.iptvSourceList.firstOrNull() ?: IptvSource()
            settingsViewModel.iptvChannelGroupHiddenList = emptySet()
            settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
            onReload()
        }
    }

    suspend fun updateIptvSource(source: IptvSource) {
        IptvRepository(source).getChannelGroupList(0)
        if (source == settingsViewModel.iptvSourceCurrent) onReload()
    }

    SettingsNavigation { navController ->

        fun navigateBack() {
            navController.popSettingsOrExit(onBackPressed)
        }

        fun openSubCategory(subCategory: SettingsSubCategories) {
            returningFromSubcategory = true
            navController.navigateSingleTop(subCategory.name)
        }

        AppScreen(modifier = modifier, onBackPressed = onBackPressed) {
            NavHost(
                navController = navController,
                startDestination = navStartDestination,
                builder = {
                    composable(route = "categories") {
                        SettingsSplitScreen(
                            initialCategory = initialCategory,
                            initialInlineSubCategory = initialInlineSubCategory,
                            initialAutoOpenCorePicker = initialAutoOpenCorePicker,
                            returningFromSubcategory = returningFromSubcategory,
                            onConsumeReturningFromSubcategory = { returningFromSubcategory = false },
                            channelGroupListProvider = channelGroupListProvider,
                            latestVersionProvider = latestVersionProvider,
                            settingsViewModel = settingsViewModel,
                            onSaveIptvSource = ::saveIptvSource,
                            onSetCurrentIptvSource = ::setCurrentIptvSource,
                            onDeleteIptvSource = ::deleteIptvSource,
                            onUpdateIptvSource = ::updateIptvSource,
                            toUpdateScreen = toUpdateScreen,
                            onCheckUpdate = onCheckUpdate,
                            onReload = onReload,
                            onBackPressed = onBackPressed,
                        )
                    }

                    composable(SettingsSubCategories.CONTROL_KEY_ACTIONS.name) {
                        SettingsControlKeyActionsScreen(
                            settingsViewModel = settingsViewModel,
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.IPTV_SOURCE.name) {
                        SettingsIptvSourceScreen(
                            currentIptvSourceProvider = { settingsViewModel.iptvSourceCurrent },
                            iptvSourceListProvider = { settingsViewModel.iptvSourceList },
                            epgSourcesProvider = { settingsViewModel.epgSourceList },
                            defaultEpgSourceProvider = { settingsViewModel.epgSourceCurrent },
                            onSave = { old, updated ->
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
                                Snackbar.show("订阅源已保存")
                                settingsViewModel.refresh()
                            },
                            onSetCurrent = {
                                settingsViewModel.iptvSourceCurrent = it
                                settingsViewModel.iptvChannelGroupHiddenList = emptySet()
                                settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
                                onReload()
                            },
                            onDelete = {
                                settingsViewModel.iptvSourceList =
                                    IptvSourceList(settingsViewModel.iptvSourceList - it)
                                if (settingsViewModel.iptvSourceCurrent == it) {
                                    settingsViewModel.iptvSourceCurrent =
                                        settingsViewModel.iptvSourceList.firstOrNull() ?: IptvSource()
                                    settingsViewModel.iptvChannelGroupHiddenList = emptySet()
                                    settingsViewModel.iptvChannelLastPlay = Channel.EMPTY
                                    onReload()
                                }
                            },
                            onUpdate = {
                                IptvRepository(it).getChannelGroupList(0)
                                if (it == settingsViewModel.iptvSourceCurrent) onReload()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.IPTV_SOURCE_CACHE_TIME.name) {
                        SettingsIptvSourceCacheTimeScreen(
                            cacheTimeProvider = { settingsViewModel.iptvSourceCacheTime },
                            onCacheTimeChanged = {
                                settingsViewModel.iptvSourceCacheTime = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.CHANNEL_GROUP_VISIBILITY.name) {
                        var hasChanged by remember { mutableStateOf(false) }
                        SettingsChannelGroupVisibilityScreen(
                            channelGroupListProvider = channelGroupListProvider,
                            channelGroupNameHiddenListProvider = {
                                settingsViewModel.iptvChannelGroupHiddenList.toList()
                            },
                            onChannelGroupNameHiddenListChange = {
                                settingsViewModel.iptvChannelGroupHiddenList = it.toSet()
                                hasChanged = true
                            },
                            onBackPressed = {
                                if (hasChanged) onReload()
                                else navigateBack()
                            },
                        )
                    }

                    composable(SettingsSubCategories.IPTV_HYBRID_MODE.name) {
                        SettingsIptvHybridModeScreen(
                            hybridModeProvider = { settingsViewModel.iptvHybridMode },
                            onHybridModeChanged = {
                                settingsViewModel.iptvHybridMode = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.EPG_SOURCE.name) {
                        SettingsEpgSourceScreen(
                            currentEpgSourceProvider = { settingsViewModel.epgSourceCurrent },
                            epgSourceListProvider = { settingsViewModel.epgSourceList },
                            onUpdate = { source, progress ->
                                EpgRepository(source).getEpgList(forceRefresh = true, onProgress = progress)
                                val activeSources = EpgSourceCatalog.resolve(
                                    settingsViewModel.iptvSourceCurrent,
                                    settingsViewModel.epgSourceList,
                                    settingsViewModel.epgSourceCurrent,
                                )
                                if (Configs.epgEnable && activeSources.any { it.url == source.url }) onReload()
                            },
                            onSave = { old, updated ->
                                settingsViewModel.saveEpgSource(old, updated)
                                Snackbar.show("节目单已保存")
                                if (old != null) onReload()
                            },
                            onSetCurrent = {
                                settingsViewModel.epgSourceCurrent = it
                                Snackbar.show("已设为默认节目单")
                                onReload()
                            },
                            onDelete = {
                                settingsViewModel.deleteEpgSource(it)
                                Snackbar.show("节目单已删除")
                                onReload()
                            },
                            onClearCache = {
                                coroutineScope.launch {
                                    EpgRepository(it).clearCache()
                                    Snackbar.show("缓存已清除")
                                }
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.EPG_REFRESH_TIME_THRESHOLD.name) {
                        SettingsEpgRefreshTimeThresholdScreen(
                            timeThresholdProvider = { settingsViewModel.epgRefreshTimeThreshold },
                            onTimeThresholdChanged = { settingsViewModel.epgRefreshTimeThreshold = it },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.UI_TIME_SHOW_MODE.name) {
                        SettingsUiTimeShowModeScreen(
                            timeShowModeProvider = { settingsViewModel.uiTimeShowMode },
                            showSeconds = settingsViewModel.uiTimeShowSeconds,
                            onShowSecondsChanged = { settingsViewModel.uiTimeShowSeconds = it },
                            onTimeShowModeChanged = {
                                settingsViewModel.uiTimeShowMode = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.UI_SCREEN_AUTO_CLOSE_DELAY.name) {
                        SettingsUiScreenAutoCloseScreen(
                            delayProvider = { settingsViewModel.uiScreenAutoCloseDelay },
                            onDelayChanged = {
                                settingsViewModel.uiScreenAutoCloseDelay = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.UI_DENSITY_SCALE_RATIO.name) {
                        SettingsUiDensityScaleRatioScreen(
                            scaleRatioProvider = { settingsViewModel.uiDensityScaleRatio },
                            onScaleRatioChanged = { settingsViewModel.uiDensityScaleRatio = it },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.UI_FONT_SCALE_RATIO.name) {
                        SettingsUiFontScaleRatioScreen(
                            scaleRatioProvider = { settingsViewModel.uiFontScaleRatio },
                            onScaleRatioChanged = { settingsViewModel.uiFontScaleRatio = it },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.VIDEO_PLAYER_CORE.name) {
                        SettingsVideoPlayerCoreScreen(
                            coreProvider = { settingsViewModel.videoPlayerCore },
                            onCoreChanged = {
                                settingsViewModel.videoPlayerCore = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.VIDEO_PLAYER_RENDER_MODE.name) {
                        SettingsVideoPlayerRenderModeScreen(
                            renderModeProvider = { settingsViewModel.videoPlayerRenderMode },
                            onRenderModeChanged = {
                                settingsViewModel.videoPlayerRenderMode = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.VIDEO_PLAYER_DISPLAY_MODE.name) {
                        SettingsVideoPlayerDisplayModeScreen(
                            displayModeProvider = { settingsViewModel.videoPlayerDisplayMode },
                            onDisplayModeChanged = {
                                settingsViewModel.videoPlayerDisplayMode = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.VIDEO_PLAYER_LOAD_TIMEOUT.name) {
                        SettingsVideoPlayerLoadTimeoutScreen(
                            timeoutProvider = { settingsViewModel.videoPlayerLoadTimeout },
                            onTimeoutChanged = {
                                settingsViewModel.videoPlayerLoadTimeout = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.UPDATE_CHANNEL.name) {
                        SettingsUpdateChannelScreen(
                            updateChannelProvider = { settingsViewModel.updateChannel },
                            onUpdateChannelChanged = {
                                settingsViewModel.updateChannel = it
                                navigateBack()
                                onCheckUpdate()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }

                    composable(SettingsSubCategories.CLOUD_SYNC_PROVIDER.name) {
                        SettingsCloudSyncProviderScreen(
                            providerProvider = { settingsViewModel.cloudSyncProvider },
                            onProviderChanged = {
                                settingsViewModel.cloudSyncProvider = it
                                navigateBack()
                            },
                            onBackPressed = { navigateBack() },
                        )
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SettingsSplitScreen(
    modifier: Modifier = Modifier,
    initialCategory: SettingsCategories = SettingsCategories.APP,
    initialInlineSubCategory: SettingsSubCategories? = null,
    initialAutoOpenCorePicker: Boolean = false,
    returningFromSubcategory: Boolean = false,
    onConsumeReturningFromSubcategory: () -> Unit = {},
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    latestVersionProvider: () -> String = { "" },
    settingsViewModel: SettingsViewModel = settingsVM,
    onSaveIptvSource: (IptvSource?, IptvSource) -> Unit = { _, _ -> },
    onSetCurrentIptvSource: (IptvSource) -> Unit = {},
    onDeleteIptvSource: (IptvSource) -> Unit = {},
    onUpdateIptvSource: suspend (IptvSource) -> Unit = {},
    toUpdateScreen: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onReload: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    var selectedCategoryName by rememberSaveable { mutableStateOf(initialCategory.name) }
    val selectedCategory = SettingsCategories.entries.firstOrNull { it.name == selectedCategoryName }
        ?: SettingsCategories.APP
    var inlineSubCategoryName by rememberSaveable { mutableStateOf(initialInlineSubCategory?.name) }
    var exitSettingsOnInlineBack by rememberSaveable { mutableStateOf(initialInlineSubCategory != null) }
    var autoOpenCorePicker by rememberSaveable { mutableStateOf(initialAutoOpenCorePicker) }
    var channelGroupVisibilityDirty by rememberSaveable { mutableStateOf(false) }
    val inlineSubCategory = SettingsSubCategories.entries.firstOrNull { it.name == inlineSubCategoryName }
    val rootCategoryStateHolder = rememberSaveableStateHolder()
    val sidebarListState = rememberLazyListState()
    val categoryRequesters = remember {
        SettingsCategories.entries.associateWith { FocusRequester() }
    }
    val backFocusRequester = remember { FocusRequester() }
    var backButtonHasFocus by remember { mutableStateOf(false) }
    var rightPaneEnterAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var rightPaneHasFocus by remember { mutableStateOf(false) }
    var restoreRightPaneOnSubPageExit by remember { mutableStateOf(false) }
    var subPageBackHandler by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(inlineSubCategoryName, selectedCategoryName) {
        if (inlineSubCategoryName == null && restoreRightPaneOnSubPageExit) {
            withFrameNanos { }
            restoreRightPaneOnSubPageExit = false
        }
    }

    val exitSettings = {
        if (channelGroupVisibilityDirty) {
            channelGroupVisibilityDirty = false
            onReload()
        } else {
            onBackPressed()
        }
    }

    fun focusSelectedSidebarItem(): Boolean {
        val requester = categoryRequesters[selectedCategory] ?: return false
        if (requester.saveRequestFocus().getOrDefault(false)) return true
        val index = SettingsCategories.entries.indexOf(selectedCategory).coerceAtLeast(0)
        scope.launch {
            sidebarListState.scrollToItem(index)
            withFrameNanos { }
            requester.saveRequestFocus()
        }
        return true
    }

    LaunchedEffect(Unit) {
        if (returningFromSubcategory) {
            onConsumeReturningFromSubcategory()
        } else if (initialInlineSubCategory != null) {
            val index = SettingsCategories.entries.indexOf(selectedCategory).coerceAtLeast(0)
            if (index > 0) sidebarListState.scrollToItem(index)
        } else if (settingsViewModel.uiFocusOptimize) {
            val index = SettingsCategories.entries.indexOf(selectedCategory).coerceAtLeast(0)
            if (index > 0) sidebarListState.scrollToItem(index)
            withFrameNanos { }
            categoryRequesters[selectedCategory]?.saveRequestFocus()
        }
    }

    AppScreen(
        modifier = modifier.padding(top = 10.dp),
        header = { Text("设置") },
        canBack = true,
        focusBackOnEntry = false,
        backButtonModifier = Modifier
            .focusRequester(backFocusRequester)
            .onFocusChanged { backButtonHasFocus = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    focusSelectedSidebarItem()
                } else {
                    false
                }
            },
        onBackPressed = {
            val stepBack = if (inlineSubCategory != null) subPageBackHandler else null
            if (stepBack != null) {
                stepBack()
            } else {
                exitSettings()
            }
        },
    ) {
        BackHandler(enabled = rightPaneHasFocus && inlineSubCategory == null) {
            focusSelectedSidebarItem()
        }

        Row(modifier = Modifier.fillMaxSize()) {
            SettingsSidebar(
                selectedCategory = selectedCategory,
                otherAreaHasFocus = rightPaneHasFocus || backButtonHasFocus,
                categoryRequesters = categoryRequesters,
                listState = sidebarListState,
                onSelectCategory = { category ->
                    if (selectedCategoryName != category.name) {
                        selectedCategoryName = category.name
                        inlineSubCategoryName = null
                        exitSettingsOnInlineBack = false
                        restoreRightPaneOnSubPageExit = false
                    }
                },
                onEnterRightPane = {
                    rightPaneEnterAction?.invoke()
                },
                onMoveUpFromFirst = {
                    backFocusRequester.saveRequestFocus().getOrDefault(false)
                },
            )

            Spacer(modifier = Modifier.width(16.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { rightPaneHasFocus = it.hasFocus }
                    .focusProperties {
                        exit = { direction ->
                            if (direction == FocusDirection.Left) {
                                val targetIndex = SettingsCategories.entries.indexOf(selectedCategory)
                                val visible = sidebarListState.layoutInfo.visibleItemsInfo.any {
                                    it.index == targetIndex
                                }
                                val requester = categoryRequesters[selectedCategory]
                                if (visible && requester != null) {
                                    requester
                                } else {
                                    focusSelectedSidebarItem()
                                    FocusRequester.Cancel
                                }
                            } else {
                                FocusRequester.Default
                            }
                        }
                    }
                    .focusGroup(),
            ) {
                CompositionLocalProvider(
                    LocalSettingsSplitPane provides true,
                    LocalSettingsCategoryTitle provides selectedCategory.title,
                    LocalSettingsAutoRestoreOnEntry provides restoreRightPaneOnSubPageExit,
                    LocalSettingsRightPaneEnterRegistrar provides { rightPaneEnterAction = it },
                    LocalSettingsSubPageBackRegistrar provides { subPageBackHandler = it },
                ) {
                    val exitInlineSubPage = {
                        if (exitSettingsOnInlineBack) {
                            exitSettings()
                        } else {
                            restoreRightPaneOnSubPageExit = true
                            inlineSubCategoryName = null
                        }
                    }

                    when (inlineSubCategory) {
                        SettingsSubCategories.IPTV_SOURCE -> {
                            SettingsIptvSourceScreen(
                                currentIptvSourceProvider = { settingsViewModel.iptvSourceCurrent },
                                iptvSourceListProvider = { settingsViewModel.iptvSourceList },
                                epgSourcesProvider = { settingsViewModel.epgSourceList },
                                defaultEpgSourceProvider = { settingsViewModel.epgSourceCurrent },
                                onSave = onSaveIptvSource,
                                onSetCurrent = onSetCurrentIptvSource,
                                onDelete = onDeleteIptvSource,
                                onUpdate = onUpdateIptvSource,
                                onBackPressed = exitInlineSubPage,
                            )
                        }

                        SettingsSubCategories.CHANNEL_GROUP_VISIBILITY -> {
                            SettingsChannelGroupVisibilityScreen(
                                channelGroupListProvider = channelGroupListProvider,
                                channelGroupNameHiddenListProvider = {
                                    settingsViewModel.iptvChannelGroupHiddenList.toList()
                                },
                                onChannelGroupNameHiddenListChange = {
                                    settingsViewModel.iptvChannelGroupHiddenList = it.toSet()
                                    channelGroupVisibilityDirty = true
                                },
                                onBackPressed = exitInlineSubPage,
                            )
                        }

                        SettingsSubCategories.EPG_SOURCE -> {
                            SettingsEpgSourceScreen(
                                currentEpgSourceProvider = { settingsViewModel.epgSourceCurrent },
                                epgSourceListProvider = { settingsViewModel.epgSourceList },
                                onUpdate = { source, progress ->
                                    EpgRepository(source).getEpgList(forceRefresh = true, onProgress = progress)
                                    val activeSources = EpgSourceCatalog.resolve(
                                        settingsViewModel.iptvSourceCurrent,
                                        settingsViewModel.epgSourceList,
                                        settingsViewModel.epgSourceCurrent,
                                    )
                                    if (Configs.epgEnable && activeSources.any { it.url == source.url }) onReload()
                                },
                                onSave = { old, updated ->
                                    settingsViewModel.saveEpgSource(old, updated)
                                    Snackbar.show("节目单已保存")
                                    if (old != null) onReload()
                                },
                                onSetCurrent = {
                                    settingsViewModel.epgSourceCurrent = it
                                    Snackbar.show("已设为默认节目单")
                                    onReload()
                                },
                                onDelete = {
                                    settingsViewModel.deleteEpgSource(it)
                                    Snackbar.show("节目单已删除")
                                    onReload()
                                },
                                onClearCache = {
                                    coroutineScope.launch {
                                        EpgRepository(it).clearCache()
                                        Snackbar.show("缓存已清除")
                                    }
                                },
                                onBackPressed = exitInlineSubPage,
                            )
                        }

                        SettingsSubCategories.UI_TIME_SHOW_MODE -> {
                            SettingsUiTimeShowModeScreen(
                                timeShowModeProvider = { settingsViewModel.uiTimeShowMode },
                                showSeconds = settingsViewModel.uiTimeShowSeconds,
                                onShowSecondsChanged = { settingsViewModel.uiTimeShowSeconds = it },
                                onTimeShowModeChanged = { settingsViewModel.uiTimeShowMode = it },
                                onBackPressed = exitInlineSubPage,
                            )
                        }

                        SettingsSubCategories.CONTROL_KEY_ACTIONS -> {
                            SettingsControlKeyActionsScreen(
                                settingsViewModel = settingsViewModel,
                                onBackPressed = exitInlineSubPage,
                            )
                        }

                        else -> {
                            rootCategoryStateHolder.SaveableStateProvider("root/${selectedCategory.name}") {
                                key(selectedCategory) {
                                    when (selectedCategory) {
                                        SettingsCategories.APP -> SettingsAppScreen(
                                            settingsViewModel = settingsViewModel,
                                            onReload = onReload,
                                        )

                                        SettingsCategories.IPTV -> SettingsIptvScreen(
                                            channelGroupListProvider = channelGroupListProvider,
                                            settingsViewModel = settingsViewModel,
                                            toIptvSourceScreen = {
                                                exitSettingsOnInlineBack = false
                                                inlineSubCategoryName = SettingsSubCategories.IPTV_SOURCE.name
                                            },
                                            toChannelGroupVisibilityScreen = {
                                                exitSettingsOnInlineBack = false
                                                inlineSubCategoryName =
                                                    SettingsSubCategories.CHANNEL_GROUP_VISIBILITY.name
                                            },
                                        )

                                        SettingsCategories.EPG -> SettingsEpgScreen(
                                            settingsViewModel = settingsViewModel,
                                            toEpgSourceScreen = {
                                                exitSettingsOnInlineBack = false
                                                inlineSubCategoryName = SettingsSubCategories.EPG_SOURCE.name
                                            },
                                        )

                                        SettingsCategories.UI -> SettingsUiScreen(
                                            settingsViewModel = settingsViewModel,
                                            toUiTimeShowModeScreen = {
                                                exitSettingsOnInlineBack = false
                                                inlineSubCategoryName = SettingsSubCategories.UI_TIME_SHOW_MODE.name
                                            },
                                        )

                                        SettingsCategories.CONTROL -> SettingsControlScreen(
                                            settingsViewModel = settingsViewModel,
                                            toControlKeyActionsScreen = {
                                                exitSettingsOnInlineBack = false
                                                inlineSubCategoryName =
                                                    SettingsSubCategories.CONTROL_KEY_ACTIONS.name
                                            },
                                        )

                                        SettingsCategories.VIDEO_PLAYER -> SettingsVideoPlayerScreen(
                                            settingsViewModel = settingsViewModel,
                                            autoOpenCorePicker = autoOpenCorePicker,
                                            onAutoOpenCorePickerConsumed = { autoOpenCorePicker = false },
                                        )

                                        SettingsCategories.UPDATE -> SettingsUpdateScreen(
                                            settingsViewModel = settingsViewModel,
                                            onCheckUpdate = onCheckUpdate,
                                        )

                                        SettingsCategories.NETWORK -> SettingsNetworkScreen()

                                        SettingsCategories.THEME -> SettingsThemeScreen(
                                            settingsViewModel = settingsViewModel,
                                        )

                                        SettingsCategories.CLOUD_SYNC -> SettingsCloudSyncScreen(
                                            settingsViewModel = settingsViewModel,
                                            onReload = onReload,
                                        )

                                        SettingsCategories.DEBUG -> SettingsDebugScreen(
                                            settingsViewModel = settingsViewModel,
                                        )

                                        SettingsCategories.LOG -> SettingsLogScreen()

                                        SettingsCategories.PERMISSIONS -> SettingsPermissionsScreen()

                                        SettingsCategories.ABOUT -> SettingsAboutScreen(
                                            latestVersionProvider = latestVersionProvider,
                                            toUpdateScreen = toUpdateScreen,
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
}
