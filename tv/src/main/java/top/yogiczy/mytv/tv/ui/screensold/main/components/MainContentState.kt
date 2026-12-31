package top.yogiczy.mytv.tv.ui.screensold.main.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelFirstOrNull
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelGroupIdx
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelIdx
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelLastOrNull
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelMediaTracks
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.core.data.entities.channel.ChannelSubtitleSelection
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserve
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.media.PlaybackRange
import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline
import top.yogiczy.mytv.core.data.media.PlaybackContinuation
import top.yogiczy.mytv.core.data.media.PlaybackProgrammeNavigation
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.Loggable
import top.yogiczy.mytv.core.util.utils.urlHost
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.rememberVideoPlayerState
import kotlin.math.max
import kotlin.math.min

private const val LIVE_EDGE_SNAP_MS = 5_000L

internal enum class PlaybackStatus(val label: String) {
    REPLAY("回看"),
    TIMESHIFT("时移"),
}

@Stable
class MainContentState(
    private val coroutineScope: CoroutineScope,
    private val videoPlayerState: VideoPlayerState,
    private val channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    private val favoriteChannelListProvider: () -> ChannelList = { ChannelList() },
    private val settingsViewModel: SettingsViewModel,
    private val epgListProvider: () -> EpgList = { EpgList() },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    playOnInit: Boolean = true,
    private val cachedDvrSeconds: (String) -> Long? = { LinePlaybackCache.shared.records.value[it]?.dvrSeconds },
) : Loggable("MainContentState") {
    // Channel equality describes stream content, while selection also has a group/index.
    private var _currentChannel by mutableStateOf(Channel(), referentialEqualityPolicy())
    val currentChannel get() = _currentChannel

    private var _currentChannelLineIdx by mutableIntStateOf(0)
    val currentChannelLineIdx get() = _currentChannelLineIdx

    val currentChannelLine get() = _currentChannel.lineList[_currentChannelLineIdx]
    val currentPlaybackLine get() = playbackLine(currentChannelLine)

    private fun playbackLine(line: ChannelLine): ChannelLine {
        val media = videoPlayerState.instance as? Media3VideoPlayer
            ?: return if (ChannelPlayback.isNative(line)) line.copy(catchupWindowSeconds = 0) else line
        val auto = settingsViewModel.videoPlayerAutoDvr
        if (!ChannelPlayback.isNative(line) && (!auto || !ChannelPlayback.mayDetectDvr(line))) return line
        val active = currentChannel.lineList.getOrNull(currentChannelLineIdx) == line &&
            videoPlayerState.activeLineKey != null && videoPlayerState.tracksReady
        return if (active) ChannelPlayback.withDvr(line, auto, media.dvrWindow, inspected = true)
        else ChannelPlayback.withDvr(line, auto, cachedSeconds = cachedDvrSeconds(
            settingsViewModel.iptvSourceCurrent.lineCacheKey(line)))
    }

    internal fun playbackTimeline(live: EpgProgramme?, now: Long): PlaybackControllerTimeline {
        val line = currentChannel.lineList.getOrNull(currentChannelLineIdx)?.let(::playbackLine)
        val earliest = line?.let { ChannelPlayback.earliestSeek(it, now) }
        val timeline = PlaybackControllerTimeline.resolve(
            videoPlayerState.currentPosition, videoPlayerState.duration, videoPlayerState.positionIsAbsolute,
            currentPlaybackEpgProgramme, live, line?.let(ChannelPlayback::supportsTimeshift) == true, now, earliest,
        )
        if (!timeline.absolute || line == null) return timeline
        if (line.catchup.equals("none", true) || line.catchupWindowSeconds == 0L ||
            !settingsViewModel.videoPlayerAutoDvr && ChannelPlayback.mayDetectDvr(line)) {
            return timeline.copy(seekEnabled = false)
        }
        if (line.dvrWindow != null && earliest != null && timeline.range.second <= timeline.range.first) {
            return timeline.copy(range = earliest to now)
        }
        return timeline
    }

    private var _currentPlaybackEpgProgramme by mutableStateOf<EpgProgramme?>(null)
    val currentPlaybackEpgProgramme get() = _currentPlaybackEpgProgramme
    internal var playbackStatus by mutableStateOf<PlaybackStatus?>(null)
        private set
    private var playbackSessionStartAt: Long? = null
    private var continuationJob: Job? = null
    private var playbackGeneration = 0L
    private var playbackRequestId = 0L
    private var evaluatedEndRequestId: Long? = null
    private val continuation = PlaybackContinuation()

    private var _tempChannelScreenHideJob: Job? = null

    private var _isTempChannelScreenVisible by mutableStateOf(false)
    var isTempChannelScreenVisible
        get() = _isTempChannelScreenVisible
        set(value) {
            _isTempChannelScreenVisible = value
        }

    private var _isChannelScreenVisible by mutableStateOf(false)
    var isChannelScreenVisible
        get() = _isChannelScreenVisible
        set(value) {
            _isChannelScreenVisible = value
        }

    private var _isVideoPlayerControllerScreenVisible by mutableStateOf(false)
    var isVideoPlayerControllerScreenVisible
        get() = _isVideoPlayerControllerScreenVisible
        set(value) {
            _isVideoPlayerControllerScreenVisible = value
        }

    private var _isQuickOpScreenVisible by mutableStateOf(false)
    var isQuickOpScreenVisible
        get() = _isQuickOpScreenVisible
        set(value) {
            _isQuickOpScreenVisible = value
        }

    private var _isEpgScreenVisible by mutableStateOf(false)
    var isEpgScreenVisible
        get() = _isEpgScreenVisible
        set(value) {
            _isEpgScreenVisible = value
        }

    private var _isChannelLineScreenVisible by mutableStateOf(false)
    var isChannelLineScreenVisible
        get() = _isChannelLineScreenVisible
        set(value) {
            _isChannelLineScreenVisible = value
        }

    private var _isVideoPlayerDisplayModeScreenVisible by mutableStateOf(false)
    var isVideoPlayerDisplayModeScreenVisible
        get() = _isVideoPlayerDisplayModeScreenVisible
        set(value) {
            _isVideoPlayerDisplayModeScreenVisible = value
        }

    private var _isVideoTracksScreenVisible by mutableStateOf(false)
    var isVideoTracksScreenVisible
        get() = _isVideoTracksScreenVisible
        set(value) {
            _isVideoTracksScreenVisible = value
        }

    private var _isAudioTracksScreenVisible by mutableStateOf(false)
    var isAudioTracksScreenVisible
        get() = _isAudioTracksScreenVisible
        set(value) {
            _isAudioTracksScreenVisible = value
        }

    private var _isSubtitleTracksScreenVisible by mutableStateOf(false)
    var isSubtitleTracksScreenVisible
        get() = _isSubtitleTracksScreenVisible
        set(value) {
            _isSubtitleTracksScreenVisible = value
        }

    private var temporaryChannel: Channel? = null

    internal fun playFromPhone(channel: Channel, line: Int?, temporary: Boolean, programme: EpgProgramme? = null) {
        temporaryChannel = channel.takeIf { temporary }
        changeCurrentChannel(channel, line, programme, forceReload = true)
    }

    init {
        if (playOnInit) {
            val channelGroupList = channelGroupListProvider()
            val lastPlayed = settingsViewModel.iptvChannelLastPlay
            // Resume with current playlist metadata, including a changed subscription UA.
            val currentVersion = channelGroupList.channelList.resolveChannel(lastPlayed)
            changeCurrentChannel(currentVersion ?: lastPlayed.isEmptyOrElse {
                channelGroupList.channelFirstOrNull() ?: Channel.EMPTY
            })
        }

        videoPlayerState.onReady {
            if (currentChannel === temporaryChannel) return@onReady
            settingsViewModel.recordChannelWatch(currentChannel)
            settingsViewModel.iptvChannelLinePlayableUrlList += currentChannelLine.url
            settingsViewModel.iptvChannelLinePlayableHostList += currentChannelLine.url.urlHost()
        }

        videoPlayerState.onError {
            if (_currentPlaybackEpgProgramme != null) return@onError

            settingsViewModel.iptvChannelLinePlayableUrlList -= currentChannelLine.url
            settingsViewModel.iptvChannelLinePlayableHostList -= currentChannelLine.url.urlHost()

            if (_currentChannelLineIdx < _currentChannel.lineList.size - 1) {
                changeCurrentChannel(_currentChannel, _currentChannelLineIdx + 1)
            }
        }

        videoPlayerState.onInterrupt {
            if (_currentPlaybackEpgProgramme != null) {
                reloadPlaybackAt(videoPlayerState.currentPosition, videoPlayerState.playRequested)
                return@onInterrupt
            }
            changeCurrentChannel(
                _currentChannel,
                _currentChannelLineIdx,
                _currentPlaybackEpgProgramme
            )
        }

        videoPlayerState.onPosition { position ->
            if (_currentPlaybackEpgProgramme != null)
                _currentPlaybackEpgProgramme = programmeAt(position, _currentPlaybackEpgProgramme)
        }
        videoPlayerState.onPlaybackWindowEnded { position -> scheduleContinuation(position) }

        videoPlayerState.onIsBuffering { isBuffering ->
            if (isBuffering) {
                _isTempChannelScreenVisible = true
            } else {
                _tempChannelScreenHideJob?.cancel()
                _tempChannelScreenHideJob = coroutineScope.launch {
                    val name = _currentChannel.name
                    val lineIdx = _currentChannelLineIdx
                    delay(Constants.UI_TEMP_CHANNEL_SCREEN_SHOW_DURATION)
                    if (name == _currentChannel.name && lineIdx == _currentChannelLineIdx) {
                        _isTempChannelScreenVisible = false
                    }
                }
            }
        }
    }

    private fun getPrevFavoriteChannel(): Channel? {
        if (!settingsViewModel.iptvChannelFavoriteListVisible) return null

        val channelGroupList = channelGroupListProvider()
        val favoriteChannelList = favoriteChannelListProvider()

        if (_currentChannel !in favoriteChannelList) return null

        val currentIdx = favoriteChannelList.indexOf(_currentChannel)

        return favoriteChannelList.getOrElse(currentIdx - 1) {
            if (settingsViewModel.iptvChannelChangeListLoop) favoriteChannelList.lastOrNull()
            else channelGroupList.channelLastOrNull()
        }
    }

    private fun getNextFavoriteChannel(): Channel? {
        if (!settingsViewModel.iptvChannelFavoriteListVisible) return null

        val channelGroupList = channelGroupListProvider()
        val favoriteChannelList = favoriteChannelListProvider()

        if (_currentChannel !in favoriteChannelList) return null

        val currentIdx = favoriteChannelList.indexOf(_currentChannel)

        return favoriteChannelList.getOrElse(currentIdx + 1) {
            if (settingsViewModel.iptvChannelChangeListLoop) favoriteChannelList.firstOrNull()
            else channelGroupList.channelFirstOrNull()
        }
    }

    private fun getPrevChannel(): Channel {
        return getPrevFavoriteChannel() ?: run {
            val channelGroupList = channelGroupListProvider()
            return if (settingsViewModel.iptvChannelChangeListLoop) {
                val group =
                    channelGroupList.getOrElse(channelGroupList.channelGroupIdx(_currentChannel)) { channelGroupList.first() }
                val currentIdx = group.channelList.indexOf(_currentChannel)
                group.channelList.getOrElse(currentIdx - 1) { group.channelList.last() }
            } else {
                val currentIdx = channelGroupList.channelIdx(_currentChannel)
                channelGroupList.channelList.getOrElse(currentIdx - 1) {
                    channelGroupList.channelLastOrNull() ?: Channel()
                }
            }
        }
    }

    private fun getNextChannel(): Channel {
        return getNextFavoriteChannel() ?: run {
            val channelGroupList = channelGroupListProvider()
            return if (settingsViewModel.iptvChannelChangeListLoop) {
                val group =
                    channelGroupList.getOrElse(channelGroupList.channelGroupIdx(_currentChannel)) { channelGroupList.first() }
                val currentIdx = group.channelList.indexOf(_currentChannel)
                group.channelList.getOrElse(currentIdx + 1) { group.channelList.first() }
            } else {
                val currentIdx = channelGroupList.channelIdx(_currentChannel)
                channelGroupList.channelList.getOrElse(currentIdx + 1) {
                    channelGroupList.channelFirstOrNull() ?: Channel()
                }
            }
        }
    }

    private fun getLineIdx(lineList: ChannelLineList, lineIdx: Int? = null): Int {
        if (lineList.isEmpty()) return 0
        val idx = if (lineIdx == null) {
            val idx = lineList.indexOfFirst { line ->
                settingsViewModel.iptvChannelLinePlayableUrlList.contains(line.url)
            }

            if (idx < 0) {
                lineList.indexOfFirst { line ->
                    settingsViewModel.iptvChannelLinePlayableHostList.contains(line.url.urlHost())
                }
            } else idx
        } else (lineIdx + lineList.size) % lineList.size

        return max(0, min(idx, lineList.size - 1))
    }

    fun changeCurrentChannel(
        channel: Channel,
        lineIdx: Int? = null,
        playbackEpgProgramme: EpgProgramme? = null,
        forceReload: Boolean = false,
    ) {
        val selectedLineIdx = getLineIdx(channel.lineList, lineIdx)
        val rawLine = channel.lineList.getOrNull(selectedLineIdx) ?: return
        val selectedLine = playbackLine(rawLine)
        val playbackRequest = if (playbackEpgProgramme != null) {
            playbackEpgProgramme.archiveRequest(selectedLine, playbackEpgProgramme.startAt)
                ?: run {
                    val expired = ChannelPlayback.earliestSeek(selectedLine, nowProvider())?.let { playbackEpgProgramme.endAt <= it } == true
                    Snackbar.show(if (expired) "节目已超出回看时长" else "无法生成回看地址，请检查直播源的回看配置")
                    return
                }
        } else null
        val url = playbackRequest?.line?.url ?: selectedLine.playableUrl

        if (channel !== temporaryChannel) settingsViewModel.iptvChannelLastPlay = channel
        if (settingsViewModel.iptvChannelFavoriteListVisible &&
            (!settingsViewModel.iptvChannelFavoriteEnable || channel !in favoriteChannelListProvider())
        ) {
            settingsViewModel.iptvChannelFavoriteListVisible = false
        }

        val media = videoPlayerState.instance as? Media3VideoPlayer
        val target = playbackRequest?.range?.sourceStartAt
        if (!forceReload && media != null && channel == currentChannel && selectedLineIdx == currentChannelLineIdx &&
            selectedLine.dvrWindow != null && videoPlayerState.error == null &&
            (target != null && media.canSeekTo(target) || target == null && playbackStatus != null)) {
            cancelContinuation()
            _currentChannel = channel
            _currentPlaybackEpgProgramme = playbackEpgProgramme
            playbackSessionStartAt = playbackEpgProgramme?.startAt
            playbackStatus = playbackEpgProgramme?.let {
                if (it.endAt <= nowProvider()) PlaybackStatus.REPLAY else PlaybackStatus.TIMESHIFT
            }
            if (target == null) media.seekToLiveEdge() else {
                videoPlayerState.seekTo(target)
                if (target > playbackRequest.range.startAt) showPartialStart(target)
            }
            if (!videoPlayerState.playRequested) videoPlayerState.play()
            return
        }

        val positionChanged = channel.groupName != _currentChannel.groupName || channel.index != _currentChannel.index
        // Reuse the stream for another occurrence, but retain the existing
        // explicit reselect/reload behavior when the selected position is unchanged.
        if (!forceReload && channel == _currentChannel && selectedLineIdx == _currentChannelLineIdx &&
            playbackEpgProgramme == _currentPlaybackEpgProgramme &&
            (playbackEpgProgramme != null || playbackStatus == null) &&
            (lineIdx == _currentChannelLineIdx || positionChanged)) {
            _currentChannel = channel
            restoreDisplayMode()
            if (positionChanged) {
                val entry = currentTrackEntry()
                (videoPlayerState.instance as? Media3VideoPlayer)?.restoreMediaTracks(entry?.media ?: ChannelMediaTracks())
                videoPlayerState.restoreSubtitleSelection(entry?.selection)
                settingsViewModel.recordChannelWatch(channel)
            }
            return
        }

        if (channel == _currentChannel && lineIdx != _currentChannelLineIdx) {
            settingsViewModel.iptvChannelLinePlayableUrlList -= currentChannelLine.url
            settingsViewModel.iptvChannelLinePlayableHostList -= currentChannelLine.url.urlHost()
        }

        cancelContinuation()
        playbackSessionStartAt = playbackEpgProgramme?.startAt
        _isTempChannelScreenVisible = true

        _currentChannel = channel
        _currentChannelLineIdx = selectedLineIdx

        _currentPlaybackEpgProgramme = playbackEpgProgramme
        playbackStatus = playbackEpgProgramme?.let {
            if (it.endAt <= nowProvider()) PlaybackStatus.REPLAY else PlaybackStatus.TIMESHIFT
        }

        val line = playbackRequest?.line ?: currentChannelLine.resolveHttpOptions().copy(url = url)

        if (channel !== temporaryChannel) log.d("播放${_currentChannel.name}（${_currentChannelLineIdx + 1}/${_currentChannel.lineList.size}）: $line")

        if (line.url.startsWith("webview://")) {
            videoPlayerState.metadata = VideoPlayer.Metadata()
            videoPlayerState.stop()
        } else {
            playbackRequestId++
            prepareCurrentChannel(line, playbackRequest?.range)
            playbackRequest?.range?.let { range ->
                if (range.sourceStartAt > range.startAt) showPartialStart(range.sourceStartAt)
            }
        }
        restoreDisplayMode()
    }

    private fun restoreDisplayMode() {
        videoPlayerState.displayMode = settingsViewModel.channelDisplayMode(
            currentChannel, channelGroupListProvider().channelList)
    }

    private fun prepareCurrentChannel(line: ChannelLine, playbackRange: PlaybackRange?) {
        val entry = currentTrackEntry()
        videoPlayerState.prepare(
            line, playbackRange, entry?.selection, ChannelSubtitleSelection.lineId(currentChannelLine.url),
            entry?.media ?: ChannelMediaTracks(),
            lineCacheKey = settingsViewModel.iptvSourceCurrent.lineCacheKey(currentChannelLine),
        )
    }

    private fun currentTrackEntry() = Configs.channelSubtitleSelections.find(
        settingsViewModel.iptvSourceCurrent, currentChannel, channelGroupListProvider().channelList,
    )

    private fun rememberMediaTracks() {
        val player = videoPlayerState.instance as? Media3VideoPlayer ?: return
        Configs.channelSubtitleSelections = Configs.channelSubtitleSelections.rememberMedia(
            settingsViewModel.iptvSourceCurrent, currentChannel, channelGroupListProvider().channelList, player.mediaTracks,
        )
    }

    internal fun selectAudioTrack(track: VideoPlayer.Metadata.Audio?) {
        videoPlayerState.selectAudioTrack(track)
        rememberMediaTracks()
    }

    internal fun selectVideoTrack(track: VideoPlayer.Metadata.Video?) {
        videoPlayerState.selectVideoTrack(track)
        rememberMediaTracks()
    }

    internal fun selectAdaptiveVideo() {
        videoPlayerState.setAdaptiveVideoTrackSelection(true)
        rememberMediaTracks()
    }

    internal fun selectSubtitleTrack(track: VideoPlayer.Metadata.Subtitle?) {
        val selection = videoPlayerState.selectSubtitleTrack(track) ?: return
        Configs.channelSubtitleSelections = Configs.channelSubtitleSelections.remember(
            settingsViewModel.iptvSourceCurrent, currentChannel, channelGroupListProvider().channelList, selection,
        )
    }

    fun playProgrammeFromStart(programme: EpgProgramme) {
        if (!PlaybackProgrammeNavigation.canStart(programme, currentPlaybackLine, nowProvider())) return
        val current = currentPlaybackEpgProgramme
        if (current != null && current.startAt == programme.startAt && current.endAt == programme.endAt) {
            // Reselecting the same programme normally reuses playback; restart must really seek.
            seekTo(programme.startAt, programme)
        } else {
            changeCurrentChannel(currentChannel, currentChannelLineIdx, programme)
        }
    }

    private fun showPartialStart(startAt: Long) {
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(startAt))
        Snackbar.show("受回看时长限制，已从 $time 开始播放")
    }

    fun seekTo(position: Long, liveProgramme: EpgProgramme? = null, absoluteTarget: Boolean = videoPlayerState.positionIsAbsolute) {
        val earliest = if (absoluteTarget) ChannelPlayback.earliestSeek(currentPlaybackLine, nowProvider()) else null
        if (earliest != null && position < earliest) {
            if (earliest - position > 1_000L) showPartialStart(earliest)
            seekAvailable(earliest, liveProgramme, true)
        } else seekAvailable(position, liveProgramme, absoluteTarget)
    }

    private fun seekAvailable(position: Long, liveProgramme: EpgProgramme?, absoluteTarget: Boolean) {
        cancelContinuation()
        val line = currentPlaybackLine
        val window = line.dvrWindow
        // A live manifest may trail wall time. Seek to its default rather than past its last segment.
        if (absoluteTarget && (position >= nowProvider() - LIVE_EDGE_SNAP_MS ||
                window != null && position >= window.endAt)) {
            val shouldPlay = videoPlayerState.playRequested
            val displayMode = videoPlayerState.displayMode
            changeCurrentChannel(currentChannel, currentChannelLineIdx, forceReload = window == null)
            videoPlayerState.displayMode = displayMode
            if (!shouldPlay) videoPlayerState.pause()
            return
        }
        // An EPG clock is a wall-clock target, even when the live engine exposes no timeline.
        // Never pass that timestamp to a relative seekTo (including when URL reload fails).
        if (absoluteTarget && !videoPlayerState.positionIsAbsolute) {
            if (!reloadPlaybackAt(position, videoPlayerState.playRequested, currentPlaybackEpgProgramme ?: liveProgramme))
                Snackbar.show("当前播放窗口无法定位，且频道未提供可用的回看地址")
            return
        }
        if (absoluteTarget && window != null) {
            if (window.contains(position) && videoPlayerState.instance.canSeekTo(position)) {
                _currentPlaybackEpgProgramme = programmeAt(position, currentPlaybackEpgProgramme ?: liveProgramme)
                if (playbackSessionStartAt == null) playbackSessionStartAt = _currentPlaybackEpgProgramme?.startAt
                seekInCurrentStream(position, true)
            } else Snackbar.show("当前播放窗口无法定位")
            return
        }
        val startingTimeshift = currentPlaybackEpgProgramme == null && videoPlayerState.positionIsAbsolute &&
            position < nowProvider() - 1_000 && ChannelPlayback.supportsTimeshift(line)
        val canSeek = videoPlayerState.instance.canSeekTo(position)
        if (!videoPlayerState.positionIsAbsolute ||
            (!settingsViewModel.videoPlayerPlaybackReload && canSeek && !startingTimeshift)) {
            seekInCurrentStream(position, absoluteTarget && canSeek)
            return
        }
        if (!reloadPlaybackAt(position, videoPlayerState.playRequested,
                currentPlaybackEpgProgramme ?: liveProgramme)) {
            if (canSeek) seekInCurrentStream(position, absoluteTarget)
            else Snackbar.show("当前播放窗口无法定位，且频道未提供可用的回看地址")
        }
    }

    private fun seekInCurrentStream(position: Long, absoluteTarget: Boolean) {
        videoPlayerState.seekTo(position)
        if (absoluteTarget && playbackStatus == null) playbackStatus = PlaybackStatus.TIMESHIFT
    }

    internal fun programmeAt(position: Long, fallback: EpgProgramme?): EpgProgramme {
        if (fallback != null && fallback.title != "时移播放" && position >= fallback.startAt && position < fallback.endAt)
            return fallback
        epgListProvider().displayGuide(currentChannel, position).programmeList.firstOrNull {
            position >= it.startAt && position < it.endAt
        }?.let { return it }
        val start = playbackSessionStartAt ?: minOf(fallback?.startAt ?: position, position)
        return EpgProgramme(start, maxOf(start + 1, position + 1, nowProvider()), "时移播放")
    }

    private fun EpgProgramme.archiveRequest(line: ChannelLine, position: Long, fromLive: Boolean = false) =
        ChannelPlayback.reloadRequest(line, PlaybackRange(startAt, endAt), position,
            now = nowProvider(), continuous = true, fromLive = fromLive,
            hasProgrammeEnd = title != "时移播放" && !EpgDisplaySchedule.isPlaceholderTitle(title))

    private fun reloadPlaybackAt(position: Long, shouldPlay: Boolean, fallback: EpgProgramme? = currentPlaybackEpgProgramme): Boolean {
        val programme = programmeAt(position, fallback)
        val request = programme.archiveRequest(currentPlaybackLine, position, fromLive = playbackStatus != PlaybackStatus.REPLAY)
            ?: return false
        val displayMode = videoPlayerState.displayMode
        if (playbackSessionStartAt == null) playbackSessionStartAt = programme.startAt
        _currentPlaybackEpgProgramme = programme
        if (playbackStatus == null) playbackStatus = PlaybackStatus.TIMESHIFT
        playbackRequestId++
        prepareCurrentChannel(request.line, request.range)
        videoPlayerState.displayMode = displayMode
        if (!shouldPlay) videoPlayerState.pause()
        return true
    }

    private fun cancelContinuation() {
        playbackGeneration++
        continuationJob?.cancel()
        continuationJob = null
        continuation.reset()
        evaluatedEndRequestId = null
    }

    private fun scheduleContinuation(position: Long) {
        if (_currentPlaybackEpgProgramme == null || !videoPlayerState.playRequested) return
        continuationJob?.cancel()
        if (evaluatedEndRequestId != playbackRequestId && !continuation.accept(position)) {
            continuation.reset()
            videoPlayerState.pause()
            Snackbar.show("暂时没有新的录像内容，请稍后继续播放")
            return
        }
        evaluatedEndRequestId = playbackRequestId
        val generation = playbackGeneration
        continuationJob = coroutineScope.launch {
            // Do not replace the media source inside a native completion callback.
            yield()
            while (generation == playbackGeneration && videoPlayerState.playRequested) {
                val wait = continuation.waitMs(position, nowProvider())
                if (wait > 0) { delay(minOf(wait, 1_000)); continue }
                if (!reloadPlaybackAt(position, true)) {
                    videoPlayerState.pause()
                    Snackbar.show("无法续接录像，请检查频道的回看配置")
                }
                return@launch
            }
        }
    }

    fun changeDisplayMode(mode: VideoPlayerDisplayMode) {
        settingsViewModel.rememberChannelDisplayMode(currentChannel, channelGroupListProvider().channelList, mode)
        videoPlayerState.displayMode = mode
    }

    fun followGlobalDisplayMode() {
        settingsViewModel.rememberChannelDisplayMode(currentChannel, channelGroupListProvider().channelList, null)
        restoreDisplayMode()
    }

    fun changeCurrentChannelToPrev() {
        changeCurrentChannel(getPrevChannel())
    }

    fun changeCurrentChannelToNext() {
        changeCurrentChannel(getNextChannel())
    }

    fun stopPlayback() {
        cancelContinuation()
        videoPlayerState.stop()
    }

    fun reverseEpgProgrammeOrNot(channel: Channel, programme: EpgProgramme) {
        val reverse = settingsViewModel.epgChannelReserveList.firstOrNull {
            it.test(channel, programme)
        }

        if (reverse != null) {
            settingsViewModel.epgChannelReserveList =
                EpgProgrammeReserveList(settingsViewModel.epgChannelReserveList - reverse)
            Snackbar.show("取消预约：${reverse.channel} - ${reverse.programme}")
        } else {
            val newReserve = EpgProgrammeReserve(
                channel = channel.name,
                programme = programme.title,
                startAt = programme.startAt,
                endAt = programme.endAt,
            )

            settingsViewModel.epgChannelReserveList =
                EpgProgrammeReserveList(settingsViewModel.epgChannelReserveList + newReserve)
            Snackbar.show("已预约：${channel.name} - ${programme.title}")
        }
    }

    fun preferredLine(channel: Channel): ChannelLine? =
        channel.lineList.getOrNull(getLineIdx(channel.lineList))?.let(::playbackLine)
}

@Composable
fun rememberMainContentState(
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
    videoPlayerState: VideoPlayerState = rememberVideoPlayerState(),
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    favoriteChannelListProvider: () -> ChannelList = { ChannelList() },
    settingsViewModel: SettingsViewModel = settingsVM,
    epgListProvider: () -> EpgList = { EpgList() },
    playOnInit: Boolean = true,
): MainContentState {
    val favoriteChannelListProviderUpdated by rememberUpdatedState(favoriteChannelListProvider)
    val epgListProviderUpdated by rememberUpdatedState(epgListProvider)

    val cached = LinePlaybackCache.shared.records.collectAsState()
    return remember(settingsVM.videoPlayerCore) {
        MainContentState(
            coroutineScope = coroutineScope,
            videoPlayerState = videoPlayerState,
            channelGroupListProvider = channelGroupListProvider,
            favoriteChannelListProvider = favoriteChannelListProviderUpdated,
            settingsViewModel = settingsViewModel,
            epgListProvider = { epgListProviderUpdated() },
            playOnInit = playOnInit,
            cachedDvrSeconds = { cached.value[it]?.dvrSeconds },
        )
    }
}
