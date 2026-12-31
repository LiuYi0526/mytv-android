package top.yogiczy.mytv.tv.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelHistoryList
import top.yogiczy.mytv.core.data.entities.channel.ChannelDisplayModeList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.repositories.git.GitRepository
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.tv.sync.CloudSyncProvider
import top.yogiczy.mytv.tv.components.PlayerComponents
import top.yogiczy.mytv.tv.components.download
import top.yogiczy.mytv.tv.ui.screen.Screens
import top.yogiczy.mytv.tv.ui.screen.components.AppThemeDef
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackLabelKind
import top.yogiczy.mytv.core.data.media.PlaybackSeekSteps
import top.yogiczy.mytv.core.data.utils.MobileChannelViewMode
import top.yogiczy.mytv.core.data.utils.UiLayoutMode
import top.yogiczy.mytv.tv.ui.utils.Configs

class SettingsViewModel : ViewModel() {
    private var _controlKeyActions by mutableStateOf<Map<String, String>>(emptyMap())
    var controlKeyActions: Map<String, String>
        get() = _controlKeyActions
        set(value) {
            Configs.controlKeyActions = value
            _controlKeyActions = Configs.controlKeyActions
        }

    private var _appBootLaunch by mutableStateOf(false)
    var appBootLaunch: Boolean
        get() = _appBootLaunch
        set(value) {
            _appBootLaunch = value
            Configs.appBootLaunch = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _appPipEnable by mutableStateOf(false)
    var appPipEnable: Boolean
        get() = _appPipEnable
        set(value) {
            _appPipEnable = value
            Configs.appPipEnable = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _appLastLatestVersion by mutableStateOf("")
    var appLastLatestVersion: String
        get() = _appLastLatestVersion
        set(value) {
            _appLastLatestVersion = value
            Configs.appLastLatestVersion = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _appAgreementAgreed by mutableStateOf(false)
    var appAgreementAgreed: Boolean
        get() = _appAgreementAgreed
        set(value) {
            _appAgreementAgreed = value
            Configs.appAgreementAgreed = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _appStartupScreen by mutableStateOf(Screens.Dashboard.name)
    var appStartupScreen: String
        get() = _appStartupScreen
        set(value) {
            _appStartupScreen = value
            Configs.appStartupScreen = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _debugDeveloperMode by mutableStateOf(false)
    var debugDeveloperMode: Boolean
        get() = _debugDeveloperMode
        set(value) {
            _debugDeveloperMode = value
            Configs.debugDeveloperMode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _debugShowFps by mutableStateOf(false)
    var debugShowFps: Boolean
        get() = _debugShowFps
        set(value) {
            _debugShowFps = value
            Configs.debugShowFps = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _debugShowVideoPlayerMetadata by mutableStateOf(false)
    var debugShowVideoPlayerMetadata: Boolean
        get() = _debugShowVideoPlayerMetadata
        set(value) {
            _debugShowVideoPlayerMetadata = value
            Configs.debugShowVideoPlayerMetadata = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _debugShowLayoutGrids by mutableStateOf(false)
    var debugShowLayoutGrids: Boolean
        get() = _debugShowLayoutGrids
        set(value) {
            _debugShowLayoutGrids = value
            Configs.debugShowLayoutGrids = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvSourceCacheTime by mutableLongStateOf(0)
    var iptvSourceCacheTime: Long
        get() = _iptvSourceCacheTime
        set(value) {
            _iptvSourceCacheTime = value
            Configs.iptvSourceCacheTime = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvSourceCurrent by mutableStateOf(IptvSource())
    var iptvSourceCurrent: IptvSource
        get() = _iptvSourceCurrent
        set(value) {
            _iptvSourceCurrent = value
            Configs.iptvSourceCurrent = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvSourceList by mutableStateOf(IptvSourceList())
    var iptvSourceList: IptvSourceList
        get() = _iptvSourceList
        set(value) {
            _iptvSourceList = value
            Configs.iptvSourceList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelGroupHiddenList by mutableStateOf(emptySet<String>())
    var iptvChannelGroupHiddenList: Set<String>
        get() = _iptvChannelGroupHiddenList
        set(value) {
            _iptvChannelGroupHiddenList = value
            Configs.iptvChannelGroupHiddenList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvHybridMode by mutableStateOf(Configs.IptvHybridMode.DISABLE)
    var iptvHybridMode: Configs.IptvHybridMode
        get() = _iptvHybridMode
        set(value) {
            _iptvHybridMode = value
            Configs.iptvHybridMode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvSimilarChannelMerge by mutableStateOf(false)
    var iptvSimilarChannelMerge: Boolean
        get() = _iptvSimilarChannelMerge
        set(value) {
            _iptvSimilarChannelMerge = value
            Configs.iptvSimilarChannelMerge = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelLogoProvider by mutableStateOf("")
    var iptvChannelLogoProvider: String
        get() = _iptvChannelLogoProvider
        set(value) {
            _iptvChannelLogoProvider = value
            Configs.iptvChannelLogoProvider = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelLogoOverride by mutableStateOf(false)
    var iptvChannelLogoOverride: Boolean
        get() = _iptvChannelLogoOverride
        set(value) {
            _iptvChannelLogoOverride = value
            Configs.iptvChannelLogoOverride = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelFavoriteEnable by mutableStateOf(false)
    var iptvChannelFavoriteEnable: Boolean
        get() = _iptvChannelFavoriteEnable
        set(value) {
            _iptvChannelFavoriteEnable = value
            Configs.iptvChannelFavoriteEnable = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelFavoriteListVisible by mutableStateOf(false)
    var iptvChannelFavoriteListVisible: Boolean
        get() = _iptvChannelFavoriteListVisible
        set(value) {
            _iptvChannelFavoriteListVisible = value
            Configs.iptvChannelFavoriteListVisible = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelFavoriteList by mutableStateOf(ChannelFavoriteList())
    var iptvChannelFavoriteList: ChannelFavoriteList
        get() = _iptvChannelFavoriteList
        set(value) {
            _iptvChannelFavoriteList = value
            Configs.iptvChannelFavoriteList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelLastPlay by mutableStateOf(Channel.EMPTY, referentialEqualityPolicy())
    var iptvChannelHistory by mutableStateOf(ChannelHistoryList(), referentialEqualityPolicy())
        private set

    /** Persist the edit without fetching channels. Callers decide when to reload the current source. */
    fun saveIptvSource(old: IptvSource?, updated: IptvSource): Boolean {
        Configs.registerEpgUrls(updated.epgUrls, "${updated.name} 节目单")
        val wasEmpty = iptvSourceList.isEmpty()
        iptvSourceList = iptvSourceList.save(old, updated)
        if (old != null) {
            iptvChannelFavoriteList = ChannelFavoriteList(
                iptvChannelFavoriteList.map {
                    if (it.iptvSourceName == old.name) it.copy(iptvSourceName = updated.name) else it
                }
            )
            updateHistorySource(old, updated)
        }
        val isCurrent = old == iptvSourceCurrent || wasEmpty
        if (isCurrent) {
            iptvSourceCurrent = updated
            if (old?.url != updated.url) {
                iptvChannelGroupHiddenList = emptySet()
                iptvChannelLastPlay = Channel.EMPTY
            }
        }
        return isCurrent
    }

    fun updateHistorySource(old: IptvSource, updated: IptvSource) {
        iptvChannelHistory = Configs.iptvChannelHistory.updateSource(old, updated)
        Configs.iptvChannelHistory = iptvChannelHistory
        channelDisplayModes = channelDisplayModes.updateSource(old, updated)
        Configs.videoPlayerChannelDisplayModes = channelDisplayModes
        Configs.channelSubtitleSelections = Configs.channelSubtitleSelections.updateSource(old, updated)
    }

    fun recordChannelWatch(channel: Channel) {
        iptvChannelHistory = Configs.iptvChannelHistory.record(Configs.iptvSourceCurrent, channel)
        Configs.iptvChannelHistory = iptvChannelHistory
    }
    var iptvChannelLastPlay: Channel
        get() = _iptvChannelLastPlay
        set(value) {
            _iptvChannelLastPlay = value
            Configs.iptvChannelLastPlay = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelLinePlayableHostList by mutableStateOf(emptySet<String>())
    var iptvChannelLinePlayableHostList: Set<String>
        get() = _iptvChannelLinePlayableHostList
        set(value) {
            _iptvChannelLinePlayableHostList = value
            Configs.iptvChannelLinePlayableHostList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelLinePlayableUrlList by mutableStateOf(emptySet<String>())
    var iptvChannelLinePlayableUrlList: Set<String>
        get() = _iptvChannelLinePlayableUrlList
        set(value) {
            _iptvChannelLinePlayableUrlList = value
            Configs.iptvChannelLinePlayableUrlList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelChangeFlip by mutableStateOf(false)
    var iptvChannelChangeFlip: Boolean
        get() = _iptvChannelChangeFlip
        set(value) {
            _iptvChannelChangeFlip = value
            Configs.iptvChannelChangeFlip = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelNoSelectEnable by mutableStateOf(false)
    var iptvChannelNoSelectEnable: Boolean
        get() = _iptvChannelNoSelectEnable
        set(value) {
            _iptvChannelNoSelectEnable = value
            Configs.iptvChannelNoSelectEnable = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _iptvChannelChangeListLoop by mutableStateOf(false)
    var iptvChannelChangeListLoop: Boolean
        get() = _iptvChannelChangeListLoop
        set(value) {
            _iptvChannelChangeListLoop = value
            Configs.iptvChannelChangeListLoop = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _epgEnable by mutableStateOf(false)
    var epgEnable: Boolean
        get() = _epgEnable
        set(value) {
            _epgEnable = value
            Configs.epgEnable = value
            afterSetWhenCloudSyncAutoPull()
        }

    fun saveEpgSource(old: EpgSource?, updated: EpgSource) {
        Configs.saveEpgSource(old, updated)
        refresh()
        afterSetWhenCloudSyncAutoPull()
    }

    fun deleteEpgSource(source: EpgSource) {
        Configs.deleteEpgSource(source)
        refresh()
        afterSetWhenCloudSyncAutoPull()
    }

    private var _epgSourceCurrent by mutableStateOf(EpgSource())
    var epgSourceCurrent: EpgSource
        get() = _epgSourceCurrent
        set(value) {
            _epgSourceCurrent = value
            Configs.epgSourceCurrent = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _epgSourceList by mutableStateOf(EpgSourceList())
    var epgSourceList: EpgSourceList
        get() = _epgSourceList
        set(value) {
            _epgSourceList = value
            Configs.epgSourceList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _epgRefreshTimeThreshold by mutableIntStateOf(0)
    var epgRefreshTimeThreshold: Int
        get() = _epgRefreshTimeThreshold
        set(value) {
            _epgRefreshTimeThreshold = value
            Configs.epgRefreshTimeThreshold = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _epgPastDays by mutableIntStateOf(Configs.epgPastDays)
    var epgPastDays: Int
        get() = _epgPastDays
        set(value) {
            Configs.epgPastDays = value
            _epgPastDays = Configs.epgPastDays
            afterSetWhenCloudSyncAutoPull()
        }

    private var _epgChannelReserveList by mutableStateOf(EpgProgrammeReserveList())
    var epgChannelReserveList: EpgProgrammeReserveList
        get() = _epgChannelReserveList
        set(value) {
            _epgChannelReserveList = value
            Configs.epgChannelReserveList = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiShowEpgProgrammeProgress by mutableStateOf(false)
    var uiShowEpgProgrammeProgress: Boolean
        get() = _uiShowEpgProgrammeProgress
        set(value) {
            _uiShowEpgProgrammeProgress = value
            Configs.uiShowEpgProgrammeProgress = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiShowEpgProgrammePermanentProgress by mutableStateOf(false)
    var uiShowEpgProgrammePermanentProgress: Boolean
        get() = _uiShowEpgProgrammePermanentProgress
        set(value) {
            _uiShowEpgProgrammePermanentProgress = value
            Configs.uiShowEpgProgrammePermanentProgress = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiShowChannelLogo by mutableStateOf(true)
    var uiShowChannelLogo: Boolean
        get() = _uiShowChannelLogo
        set(value) {
            _uiShowChannelLogo = value
            Configs.uiShowChannelLogo = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiHiddenPlaybackLabels by mutableStateOf(emptySet<PlaybackLabelKind>())
    internal var uiHiddenPlaybackLabels: Set<PlaybackLabelKind>
        get() = _uiHiddenPlaybackLabels
        set(value) {
            _uiHiddenPlaybackLabels = value
            Configs.uiHiddenPlaybackLabels = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiShowChannelPreview by mutableStateOf(false)
    var uiShowChannelPreview: Boolean
        get() = _uiShowChannelPreview
        set(value) {
            _uiShowChannelPreview = value
            Configs.uiShowChannelPreview = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiUseClassicPanelScreen by mutableStateOf(true)
    var uiUseClassicPanelScreen: Boolean
        get() = _uiUseClassicPanelScreen
        set(value) {
            _uiUseClassicPanelScreen = value
            Configs.uiUseClassicPanelScreen = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiDensityScaleRatio by mutableFloatStateOf(0f)
    var uiDensityScaleRatio: Float
        get() = _uiDensityScaleRatio
        set(value) {
            _uiDensityScaleRatio = value
            Configs.uiDensityScaleRatio = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiFontScaleRatio by mutableFloatStateOf(1f)
    var uiFontScaleRatio: Float
        get() = _uiFontScaleRatio
        set(value) {
            _uiFontScaleRatio = value
            Configs.uiFontScaleRatio = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiTimeShowMode by mutableStateOf(Configs.UiTimeShowMode.HIDDEN)
    var uiTimeShowMode: Configs.UiTimeShowMode
        get() = _uiTimeShowMode
        set(value) {
            _uiTimeShowMode = value
            Configs.uiTimeShowMode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiTimeShowSeconds by mutableStateOf(true)
    var uiTimeShowSeconds: Boolean
        get() = _uiTimeShowSeconds
        set(value) {
            _uiTimeShowSeconds = value
            Configs.uiTimeShowSeconds = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiShowPlaybackStatus by mutableStateOf(true)
    var uiShowPlaybackStatus: Boolean
        get() = _uiShowPlaybackStatus
        set(value) {
            _uiShowPlaybackStatus = value
            Configs.uiShowPlaybackStatus = value
        }

    private var _uiFocusOptimize by mutableStateOf(false)
    var uiFocusOptimize: Boolean
        get() = _uiFocusOptimize
        set(value) {
            _uiFocusOptimize = value
            Configs.uiFocusOptimize = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiScreenAutoCloseDelay by mutableLongStateOf(0)
    var uiScreenAutoCloseDelay: Long
        get() = _uiScreenAutoCloseDelay
        set(value) {
            _uiScreenAutoCloseDelay = value
            Configs.uiScreenAutoCloseDelay = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _uiLayoutMode by mutableStateOf(UiLayoutMode.AUTO)
    var uiLayoutMode: UiLayoutMode
        get() = _uiLayoutMode
        set(value) {
            _uiLayoutMode = value
            Configs.uiLayoutMode = value
        }

    private var _uiMobilePredictiveBack by mutableStateOf(true)
    var uiMobilePredictiveBack: Boolean
        get() = _uiMobilePredictiveBack
        set(value) {
            _uiMobilePredictiveBack = value
            Configs.uiMobilePredictiveBack = value
        }

    private var _uiMobileDarkMode by mutableStateOf(Configs.MobileDarkMode.SYSTEM)
    var uiMobileDarkMode: Configs.MobileDarkMode
        get() = _uiMobileDarkMode
        set(value) {
            _uiMobileDarkMode = value
            Configs.uiMobileDarkMode = value
        }

    private var _uiMobileMonetEnabled by mutableStateOf(false)
    var uiMobileMonetEnabled: Boolean
        get() = _uiMobileMonetEnabled
        set(value) {
            _uiMobileMonetEnabled = value
            Configs.uiMobileMonetEnabled = value
        }

    private var _uiMobileMonetKeyColor by mutableIntStateOf(0)
    var uiMobileMonetKeyColor: Int
        get() = _uiMobileMonetKeyColor
        set(value) {
            _uiMobileMonetKeyColor = value
            Configs.uiMobileMonetKeyColor = value
        }

    private var _uiMobileMonetPaletteStyle by mutableStateOf("TonalSpot")
    var uiMobileMonetPaletteStyle: String
        get() = _uiMobileMonetPaletteStyle
        set(value) {
            _uiMobileMonetPaletteStyle = value
            Configs.uiMobileMonetPaletteStyle = value
        }

    private var _uiMobileMonetColorSpec by mutableStateOf("Spec2021")
    var uiMobileMonetColorSpec: String
        get() = _uiMobileMonetColorSpec
        set(value) {
            _uiMobileMonetColorSpec = value
            Configs.uiMobileMonetColorSpec = value
        }

    private var _uiMobileSquircleEnabled by mutableStateOf(true)
    var uiMobileSquircleEnabled: Boolean
        get() = _uiMobileSquircleEnabled
        set(value) {
            _uiMobileSquircleEnabled = value
            Configs.uiMobileSquircleEnabled = value
        }

    private var _uiMobileBlurEnabled by mutableStateOf(true)
    var uiMobileBlurEnabled: Boolean
        get() = _uiMobileBlurEnabled
        set(value) {
            _uiMobileBlurEnabled = value
            Configs.uiMobileBlurEnabled = value
        }

    private var _uiMobileActionHaptic by mutableStateOf(true)
    var uiMobileActionHaptic: Boolean
        get() = _uiMobileActionHaptic
        set(value) {
            _uiMobileActionHaptic = value
            Configs.uiMobileActionHaptic = value
        }

    private var _uiMobileScrollEndHaptic by mutableStateOf(true)
    var uiMobileScrollEndHaptic: Boolean
        get() = _uiMobileScrollEndHaptic
        set(value) {
            _uiMobileScrollEndHaptic = value
            Configs.uiMobileScrollEndHaptic = value
        }

    private var _uiMobileChannelViewMode by mutableStateOf(MobileChannelViewMode.LIST)
    var uiMobileChannelViewMode: MobileChannelViewMode
        get() = _uiMobileChannelViewMode
        set(value) {
            _uiMobileChannelViewMode = value
            Configs.uiMobileChannelViewMode = value
        }

    private var _uiMobileRecentGroups by mutableStateOf<List<String>>(emptyList())
    var uiMobileRecentGroups: List<String>
        get() = _uiMobileRecentGroups
        set(value) {
            _uiMobileRecentGroups = value
            Configs.uiMobileRecentGroups = value
        }

    private var _updateForceRemind by mutableStateOf(false)
    var updateForceRemind: Boolean
        get() = _updateForceRemind
        set(value) {
            _updateForceRemind = value
            Configs.updateForceRemind = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _updateChannel by mutableStateOf("")
    var updateChannel: String
        get() = _updateChannel
        set(value) {
            if (_updateChannel == value) return
            _updateChannel = value
            Configs.updateChannel = value
            updateSourceLatencies = emptyMap()
            afterSetWhenCloudSyncAutoPull()
        }

    var updateGitHubSource by mutableStateOf(GitHubUpdateSource.DIRECT)
        private set

    fun selectUpdateGitHubSource(value: GitHubUpdateSource) {
        Configs.updateGitHubSource = value
        updateGitHubSource = value
    }

    var updateSourceLatencies by mutableStateOf<Map<GitHubUpdateSource, Long?>>(emptyMap())
        private set
    var testingUpdateSources by mutableStateOf(false)
        private set

    fun preferredUpdateMirrors(): List<GitHubUpdateSource> = updateSourceLatencies.entries
        .mapNotNull { (source, latency) -> latency?.let { source to it } }
        .filter { (source, _) -> source.host.isNotEmpty() }
        .sortedBy { (_, latency) -> latency }
        .map { (source, _) -> source }

    fun testUpdateSources() {
        if (testingUpdateSources) return
        testingUpdateSources = true
        updateSourceLatencies = emptyMap()
        viewModelScope.launch {
            try {
                val manifest = Constants.GIT_RELEASE_LATEST_URL[updateChannel]
                    ?: Constants.GIT_RELEASE_LATEST_URL.getValue("stable")
                GitRepository().measureUpdateSources(manifest) { source, latency ->
                    updateSourceLatencies = updateSourceLatencies + (source to latency)
                }
            } finally {
                testingUpdateSources = false
            }
        }
    }

    internal val playerComponents = PlayerComponents(
        scope = viewModelScope,
        install = { store, progress ->
            val source = updateGitHubSource
            val mirrors = preferredUpdateMirrors()
            withContext(Dispatchers.IO) { store.download(source, mirrors, progress) }
        },
    ) { core ->
        Configs.videoPlayerCore = core
        afterSetWhenCloudSyncAutoPull()
    }

    var videoPlayerCore: Configs.VideoPlayerCore
        get() = playerComponents.core
        set(value) = playerComponents.select(value)

    private var _videoPlayerRenderMode by mutableStateOf(Configs.VideoPlayerRenderMode.SURFACE_VIEW)
    var videoPlayerRenderMode: Configs.VideoPlayerRenderMode
        get() = _videoPlayerRenderMode
        set(value) {
            _videoPlayerRenderMode = value
            Configs.videoPlayerRenderMode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerUserAgent by mutableStateOf("")
    var videoPlayerUserAgent: String
        get() = _videoPlayerUserAgent
        set(value) {
            Configs.videoPlayerUserAgent = value
            _videoPlayerUserAgent = Configs.videoPlayerUserAgent
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerHeaders by mutableStateOf("")
    var videoPlayerHeaders: String
        get() = _videoPlayerHeaders
        set(value) {
            _videoPlayerHeaders = value
            Configs.videoPlayerHeaders = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerRtspTcp by mutableStateOf(false)
    private var _videoPlayerAutoDvr by mutableStateOf(true)
    var videoPlayerAutoDvr: Boolean
        get() = _videoPlayerAutoDvr
        set(value) {
            _videoPlayerAutoDvr = value
            Configs.videoPlayerAutoDvr = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerPlaybackReload by mutableStateOf(false)
    var videoPlayerPlaybackReload: Boolean
        get() = _videoPlayerPlaybackReload
        set(value) {
            _videoPlayerPlaybackReload = value
            Configs.videoPlayerPlaybackReload = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerSeekSteps by mutableStateOf(PlaybackSeekSteps.DEFAULT)
    var videoPlayerSeekSteps: PlaybackSeekSteps
        get() = _videoPlayerSeekSteps
        set(value) {
            _videoPlayerSeekSteps = value.validated()
            Configs.videoPlayerSeekSteps = _videoPlayerSeekSteps
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerHorizontalSwipeSeek by mutableStateOf(false)
    var videoPlayerHorizontalSwipeSeek: Boolean
        get() = _videoPlayerHorizontalSwipeSeek
        set(value) {
            _videoPlayerHorizontalSwipeSeek = value
            Configs.videoPlayerHorizontalSwipeSeek = value
            afterSetWhenCloudSyncAutoPull()
        }

    var videoPlayerRtspTcp: Boolean
        get() = _videoPlayerRtspTcp
        set(value) {
            _videoPlayerRtspTcp = value
            Configs.videoPlayerRtspTcp = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerLineProbeEnabled by mutableStateOf(true)
    var videoPlayerLineProbeEnabled: Boolean
        get() = _videoPlayerLineProbeEnabled
        set(value) {
            _videoPlayerLineProbeEnabled = value
            Configs.videoPlayerLineProbeEnabled = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerLoadTimeout by mutableLongStateOf(0)
    var videoPlayerLoadTimeout: Long
        get() = _videoPlayerLoadTimeout
        set(value) {
            _videoPlayerLoadTimeout = value
            Configs.videoPlayerLoadTimeout = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var channelDisplayModes by mutableStateOf(ChannelDisplayModeList())

    fun channelDisplayMode(channel: Channel, available: ChannelList): VideoPlayerDisplayMode {
        val saved = channelDisplayModes.mode(iptvSourceCurrent, channel, available)
        return VideoPlayerDisplayMode.entries.firstOrNull { it.value == saved } ?: videoPlayerDisplayMode
    }

    fun rememberChannelDisplayMode(channel: Channel, available: ChannelList, mode: VideoPlayerDisplayMode?) {
        channelDisplayModes = channelDisplayModes.remember(iptvSourceCurrent, channel, available, mode?.value)
        Configs.videoPlayerChannelDisplayModes = channelDisplayModes
    }

    private var _videoPlayerDisplayMode by mutableStateOf(VideoPlayerDisplayMode.ORIGINAL)
    var videoPlayerDisplayMode: VideoPlayerDisplayMode
        get() = _videoPlayerDisplayMode
        set(value) {
            _videoPlayerDisplayMode = value
            Configs.videoPlayerDisplayMode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerForceAudioSoftDecode by mutableStateOf(false)
    var videoPlayerForceAudioSoftDecode: Boolean
        get() = _videoPlayerForceAudioSoftDecode
        set(value) {
            _videoPlayerForceAudioSoftDecode = value
            Configs.videoPlayerForceAudioSoftDecode = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _videoPlayerStopPreviousMediaItem by mutableStateOf(false)
    var videoPlayerStopPreviousMediaItem: Boolean
        get() = _videoPlayerStopPreviousMediaItem
        set(value) {
            _videoPlayerStopPreviousMediaItem = value
            Configs.videoPlayerStopPreviousMediaItem = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _themeAppCurrent by mutableStateOf<AppThemeDef?>(null)
    var themeAppCurrent: AppThemeDef?
        get() = _themeAppCurrent
        set(value) {
            _themeAppCurrent = value
            Configs.themeAppCurrent = value
            afterSetWhenCloudSyncAutoPull()
        }

    private var _cloudSyncAutoPull by mutableStateOf(false)
    var cloudSyncAutoPull: Boolean
        get() = _cloudSyncAutoPull
        set(value) {
            _cloudSyncAutoPull = value
            Configs.cloudSyncAutoPull = value
        }

    private var _cloudSyncProvider by mutableStateOf(CloudSyncProvider.GITHUB_GIST)
    var cloudSyncProvider: CloudSyncProvider
        get() = _cloudSyncProvider
        set(value) {
            _cloudSyncProvider = value
            Configs.cloudSyncProvider = value
        }

    private var _cloudSyncGithubGistId by mutableStateOf("")
    var cloudSyncGithubGistId: String
        get() = _cloudSyncGithubGistId
        set(value) {
            _cloudSyncGithubGistId = value
            Configs.cloudSyncGithubGistId = value
        }

    private var _cloudSyncGithubGistToken by mutableStateOf("")
    var cloudSyncGithubGistToken: String
        get() = _cloudSyncGithubGistToken
        set(value) {
            _cloudSyncGithubGistToken = value
            Configs.cloudSyncGithubGistToken = value
        }

    private var _cloudSyncGiteeGistId by mutableStateOf("")
    var cloudSyncGiteeGistId: String
        get() = _cloudSyncGiteeGistId
        set(value) {
            _cloudSyncGiteeGistId = value
            Configs.cloudSyncGiteeGistId = value
        }

    private var _cloudSyncGiteeGistToken by mutableStateOf("")
    var cloudSyncGiteeGistToken: String
        get() = _cloudSyncGiteeGistToken
        set(value) {
            _cloudSyncGiteeGistToken = value
            Configs.cloudSyncGiteeGistToken = value
        }

    private var _cloudSyncNetworkUrl by mutableStateOf("")
    var cloudSyncNetworkUrl: String
        get() = _cloudSyncNetworkUrl
        set(value) {
            _cloudSyncNetworkUrl = value
            Configs.cloudSyncNetworkUrl = value
        }

    private var _cloudSyncLocalFilePath by mutableStateOf("")
    var cloudSyncLocalFilePath: String
        get() = _cloudSyncLocalFilePath
        set(value) {
            _cloudSyncLocalFilePath = value
            Configs.cloudSyncLocalFilePath = value
        }

    private var _cloudSyncWebDavUrl by mutableStateOf("")
    var cloudSyncWebDavUrl: String
        get() = _cloudSyncWebDavUrl
        set(value) {
            _cloudSyncWebDavUrl = value
            Configs.cloudSyncWebDavUrl = value
        }

    private var _cloudSyncWebDavUsername by mutableStateOf("")
    var cloudSyncWebDavUsername: String
        get() = _cloudSyncWebDavUsername
        set(value) {
            _cloudSyncWebDavUsername = value
            Configs.cloudSyncWebDavUsername = value
        }

    private var _cloudSyncWebDavPassword by mutableStateOf("")
    var cloudSyncWebDavPassword: String
        get() = _cloudSyncWebDavPassword
        set(value) {
            _cloudSyncWebDavPassword = value
            Configs.cloudSyncWebDavPassword = value
        }

    private fun afterSetWhenCloudSyncAutoPull() {
        // if (_cloudSyncAutoPull) Snackbar.show("云同步：自动拉取已启用")
    }

    init {
        runCatching { refresh() }

        // 删除过期的预约
        _epgChannelReserveList = EpgProgrammeReserveList(
            _epgChannelReserveList.filter {
                System.currentTimeMillis() < it.startAt + 60 * 1000
            }
        )
    }

    fun refresh() {
        Configs.reconcileEpgCatalog()
        _controlKeyActions = Configs.controlKeyActions
        _appBootLaunch = Configs.appBootLaunch
        _appPipEnable = Configs.appPipEnable
        _appLastLatestVersion = Configs.appLastLatestVersion
        _appAgreementAgreed = Configs.appAgreementAgreed
        _appStartupScreen = Configs.appStartupScreen
        _debugDeveloperMode = Configs.debugDeveloperMode
        _debugShowFps = Configs.debugShowFps
        _debugShowVideoPlayerMetadata = Configs.debugShowVideoPlayerMetadata
        _debugShowLayoutGrids = Configs.debugShowLayoutGrids
        _iptvSourceCacheTime = Configs.iptvSourceCacheTime
        _iptvSourceCurrent = Configs.iptvSourceCurrent
        _iptvSourceList = Configs.iptvSourceList
        _iptvChannelGroupHiddenList = Configs.iptvChannelGroupHiddenList
        _iptvHybridMode = Configs.iptvHybridMode
        _iptvSimilarChannelMerge = Configs.iptvSimilarChannelMerge
        _iptvChannelLogoProvider = Configs.iptvChannelLogoProvider
        _iptvChannelLogoOverride = Configs.iptvChannelLogoOverride
        _iptvChannelFavoriteEnable = Configs.iptvChannelFavoriteEnable
        _iptvChannelFavoriteListVisible = Configs.iptvChannelFavoriteListVisible
        _iptvChannelFavoriteList = Configs.iptvChannelFavoriteList
        _iptvChannelLastPlay = Configs.iptvChannelLastPlay
        iptvChannelHistory = Configs.iptvChannelHistory
        _iptvChannelLinePlayableHostList = Configs.iptvChannelLinePlayableHostList
        _iptvChannelLinePlayableUrlList = Configs.iptvChannelLinePlayableUrlList
        _iptvChannelChangeFlip = Configs.iptvChannelChangeFlip
        _iptvChannelNoSelectEnable = Configs.iptvChannelNoSelectEnable
        _iptvChannelChangeListLoop = Configs.iptvChannelChangeListLoop
        _epgEnable = Configs.epgEnable
        _epgSourceCurrent = Configs.epgSourceCurrent
        _epgSourceList = Configs.epgSourceList
        _epgRefreshTimeThreshold = Configs.epgRefreshTimeThreshold
        _epgPastDays = Configs.epgPastDays
        _epgChannelReserveList = Configs.epgChannelReserveList
        _uiShowEpgProgrammeProgress = Configs.uiShowEpgProgrammeProgress
        _uiShowEpgProgrammePermanentProgress = Configs.uiShowEpgProgrammePermanentProgress
        _uiShowChannelLogo = Configs.uiShowChannelLogo
        _uiHiddenPlaybackLabels = Configs.uiHiddenPlaybackLabels
        _uiShowChannelPreview = Configs.uiShowChannelPreview
        _uiUseClassicPanelScreen = Configs.uiUseClassicPanelScreen
        _uiDensityScaleRatio = Configs.uiDensityScaleRatio
        _uiFontScaleRatio = Configs.uiFontScaleRatio
        _uiTimeShowMode = Configs.uiTimeShowMode
        _uiTimeShowSeconds = Configs.uiTimeShowSeconds
        _uiShowPlaybackStatus = Configs.uiShowPlaybackStatus
        _uiFocusOptimize = Configs.uiFocusOptimize
        _uiScreenAutoCloseDelay = Configs.uiScreenAutoCloseDelay
        _uiLayoutMode = Configs.uiLayoutMode
        _uiMobilePredictiveBack = Configs.uiMobilePredictiveBack
        _uiMobileDarkMode = Configs.uiMobileDarkMode
        _uiMobileMonetEnabled = Configs.uiMobileMonetEnabled
        _uiMobileMonetKeyColor = Configs.uiMobileMonetKeyColor
        _uiMobileMonetPaletteStyle = Configs.uiMobileMonetPaletteStyle
        _uiMobileMonetColorSpec = Configs.uiMobileMonetColorSpec
        _uiMobileSquircleEnabled = Configs.uiMobileSquircleEnabled
        _uiMobileBlurEnabled = Configs.uiMobileBlurEnabled
        _uiMobileActionHaptic = Configs.uiMobileActionHaptic
        _uiMobileScrollEndHaptic = Configs.uiMobileScrollEndHaptic
        _uiMobileChannelViewMode = Configs.uiMobileChannelViewMode
        _uiMobileRecentGroups = Configs.uiMobileRecentGroups
        _updateForceRemind = Configs.updateForceRemind
        _updateChannel = Configs.updateChannel
        updateGitHubSource = Configs.updateGitHubSource
        playerComponents.restore(Configs.videoPlayerCore)
        _videoPlayerRenderMode = Configs.videoPlayerRenderMode
        _videoPlayerUserAgent = Configs.videoPlayerUserAgent
        _videoPlayerHeaders = Configs.videoPlayerHeaders
        _videoPlayerLoadTimeout = Configs.videoPlayerLoadTimeout
        _videoPlayerRtspTcp = Configs.videoPlayerRtspTcp
        _videoPlayerLineProbeEnabled = Configs.videoPlayerLineProbeEnabled
        _videoPlayerAutoDvr = Configs.videoPlayerAutoDvr
        _videoPlayerPlaybackReload = Configs.videoPlayerPlaybackReload
        _videoPlayerSeekSteps = Configs.videoPlayerSeekSteps
        _videoPlayerHorizontalSwipeSeek = Configs.videoPlayerHorizontalSwipeSeek
        _videoPlayerDisplayMode = Configs.videoPlayerDisplayMode
        channelDisplayModes = Configs.videoPlayerChannelDisplayModes
        _videoPlayerForceAudioSoftDecode = Configs.videoPlayerForceAudioSoftDecode
        _videoPlayerStopPreviousMediaItem = Configs.videoPlayerStopPreviousMediaItem
        _themeAppCurrent = Configs.themeAppCurrent
        _cloudSyncAutoPull = Configs.cloudSyncAutoPull
        _cloudSyncProvider = Configs.cloudSyncProvider
        _cloudSyncGithubGistId = Configs.cloudSyncGithubGistId
        _cloudSyncGithubGistToken = Configs.cloudSyncGithubGistToken
        _cloudSyncGiteeGistId = Configs.cloudSyncGiteeGistId
        _cloudSyncGiteeGistToken = Configs.cloudSyncGiteeGistToken
        _cloudSyncNetworkUrl = Configs.cloudSyncNetworkUrl
        _cloudSyncLocalFilePath = Configs.cloudSyncLocalFilePath
        _cloudSyncWebDavUrl = Configs.cloudSyncWebDavUrl
        _cloudSyncWebDavUsername = Configs.cloudSyncWebDavUsername
        _cloudSyncWebDavPassword = Configs.cloudSyncWebDavPassword
    }

    override fun onCleared() {
        if (instance === this) instance = null
        super.onCleared()
    }

    companion object {
        var instance: SettingsViewModel? = null
    }
}

val settingsVM: SettingsViewModel
    @Composable get() = SettingsViewModel.instance ?: viewModel<SettingsViewModel>().also {
        SettingsViewModel.instance = it
    }
