package top.yogiczy.mytv.tv.ui.mobile

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.timing.TimingCloseTimer
import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.utils.ChannelUtil
import top.yogiczy.mytv.core.data.utils.PlayerDragAxis
import top.yogiczy.mytv.core.data.utils.computeHorizontalSeekTargetMs
import top.yogiczy.mytv.core.data.utils.computeVerticalLevelFraction
import top.yogiczy.mytv.core.data.utils.isInGestureSafeZone
import top.yogiczy.mytv.core.data.utils.lockPlayerDragAxis
import top.yogiczy.mytv.tv.ui.material.Visibility
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.timingclose.LocalTimingCloseViewModel
import top.yogiczy.mytv.tv.ui.screensold.channelline.components.LineProbeStatus
import top.yogiczy.mytv.tv.ui.screensold.channelline.components.rememberProbeStatus
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerScreen
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.webview.WebViewScreen
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperBottomSheet
import top.yukonga.miuix.kmp.extra.SuperDropdown
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val CLOCK_SECOND_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss", Locale.CHINA)

@Composable
internal fun MobilePlayerSection(
    videoPlayerState: VideoPlayerState,
    mainContentState: MainContentState,
    allChannels: ChannelList,
    epgList: EpgList,
    settingsViewModel: SettingsViewModel,
    isFavorite: Boolean?,
    isFullscreen: Boolean,
    isScreenLocked: Boolean = false,
    revealLockTrigger: Int = 0,
    inPictureInPicture: Boolean,
    compact: Boolean,
    nowMillis: Long,
    onToggleFavorite: () -> Unit,
    onToggleFullscreen: (Boolean) -> Unit,
    onToggleScreenLock: () -> Unit = {},
    onExitCompact: () -> Unit,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var hideCompactVideo by rememberSaveable { mutableStateOf(false) }
    val showLineSheet = remember { mutableStateOf(false) }
    val showMoreSheet = remember { mutableStateOf(false) }
    val showQuickChannelSheet = remember { mutableStateOf(false) }
    val density = LocalDensity.current
    // Keep compact SurfaceView height above 1/4 of 1088px (scale > 0.25) so Qualcomm DPU
    // does not activate 2x vertical scanline decimation (V_DECIMATE), which flickers on 1080i PAFF.
    val compactVideoHeight = remember(density) {
        maxOf(92.dp, with(density) { 296.toDp() })
    }
    val compactVideoWidth = compactVideoHeight * (16f / 9f)

    val channel = mainContentState.currentChannel
    val currentLine = remember(channel, mainContentState.currentChannelLineIdx) {
        channel.lineList.getOrNull(mainContentState.currentChannelLineIdx)
    }
    val liveProgramme = remember(epgList, channel, nowMillis / 15_000L) {
        EpgDisplaySchedule.recent(
            epgList.displayGuide(channel, nowMillis).programmeList,
            nowMillis,
        ).now
    }
    val activeProgramme = mainContentState.currentPlaybackEpgProgramme ?: liveProgramme
    val timeline = PlaybackControllerTimeline.resolve(
        position = videoPlayerState.currentPosition,
        duration = videoPlayerState.duration,
        nativeAbsolute = videoPlayerState.positionIsAbsolute,
        replay = mainContentState.currentPlaybackEpgProgramme,
        live = liveProgramme,
        supportsReplay = currentLine?.let(ChannelPlayback::isSupported) == true,
        now = nowMillis,
    )

    val anySheetOpen = showLineSheet.value || showMoreSheet.value || showQuickChannelSheet.value
    LaunchedEffect(
        controlsVisible,
        interactionTick,
        videoPlayerState.isPlaying,
        videoPlayerState.error,
        anySheetOpen,
        compact,
        inPictureInPicture,
    ) {
        if (controlsVisible && videoPlayerState.isPlaying && videoPlayerState.error == null &&
            !anySheetOpen && !compact && !inPictureInPicture
        ) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    if (!inPictureInPicture && !isFullscreen && !compact) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .statusBarsPadding(),
        )
    }

    // Keep Row -> Box -> VideoPlayerScreen at the exact same Compose slot across
    // normal 16:9 portrait, compact strip, fullscreen landscape, and PiP so neither
    // Media3 nor IJK ever tears down or loses its bound SurfaceView / TextureView.
    Row(
        modifier = when {
            inPictureInPicture || isFullscreen -> Modifier.fillMaxSize().background(Color.Black)
            compact -> Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surface)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
            else -> Modifier.fillMaxWidth().background(Color.Black)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = when {
                inPictureInPicture || isFullscreen -> Modifier.fillMaxSize()
                compact && hideCompactVideo -> Modifier
                    .size(width = 52.dp, height = 36.dp)
                    .clickable(onClick = onExitCompact)
                compact -> Modifier
                    .size(width = compactVideoWidth, height = compactVideoHeight)
                    .background(Color.Black)
                    .clickable(onClick = onExitCompact)
                else -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            },
        ) {
            VideoPlayerScreen(
                state = videoPlayerState,
                surfaceVisible = true,
                showMetadataProvider = {
                    !inPictureInPicture && !compact && settingsViewModel.debugShowVideoPlayerMetadata
                },
            )

            // When compact video is hidden, draw an opaque surface + logo in VRI over the
            // SurfaceView underlay so SurfaceFlinger occludes the video plane while keeping
            // the SurfaceHolder bound and alive for instant 0ms resume.
            if (compact && hideCompactVideo && !inPictureInPicture && !isFullscreen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    MobileChannelLogo(
                        channel = channel,
                        overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                        logoProvider = settingsViewModel.iptvChannelLogoProvider,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Visibility({ currentLine?.url?.startsWith("webview://") == true }) {
                WebViewScreen(
                    urlProvider = { currentLine?.url.orEmpty() },
                    onVideoResolutionChanged = { width, height ->
                        videoPlayerState.metadata = videoPlayerState.metadata.copy(
                            video = (videoPlayerState.metadata.video ?: VideoPlayer.Metadata.Video()).copy(
                                width = width,
                                height = height,
                            ),
                        )
                        mainContentState.isTempChannelScreenVisible = false
                    },
                )
            }

            if (!inPictureInPicture && !compact) {
                MobilePlayerTouchOverlay(
                    visible = !isScreenLocked && (controlsVisible || videoPlayerState.error != null),
                    channel = channel,
                    lineIndex = mainContentState.currentChannelLineIdx,
                    activeProgramme = activeProgramme,
                    liveProgramme = liveProgramme,
                    isReplayMode = mainContentState.currentPlaybackEpgProgramme != null,
                    timeline = timeline,
                    videoPlayerState = videoPlayerState,
                    settingsViewModel = settingsViewModel,
                    isFavorite = isFavorite,
                    isFullscreen = isFullscreen,
                    isScreenLocked = isScreenLocked && isFullscreen,
                    revealLockTrigger = revealLockTrigger,
                    nowMillis = nowMillis,
                    onToggleControls = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                    onShowControls = {
                        controlsVisible = true
                        interactionTick++
                    },
                    onHideControls = {
                        controlsVisible = false
                    },
                    onUserInteract = { interactionTick++ },
                    onExitFullscreen = { onToggleFullscreen(false) },
                    onToggleScreenLock = onToggleScreenLock,
                    onToggleFavorite = onToggleFavorite,
                    onOpenLineSheet = {
                        interactionTick++
                        showLineSheet.value = true
                    },
                    onOpenMoreSheet = {
                        interactionTick++
                        showMoreSheet.value = true
                    },
                    onOpenChannelSheet = {
                        interactionTick++
                        showQuickChannelSheet.value = true
                    },
                    onTogglePlayPause = {
                        interactionTick++
                        if (videoPlayerState.playRequested) videoPlayerState.pause() else videoPlayerState.play()
                    },
                    onStepBySeconds = { deltaSeconds ->
                        interactionTick++
                        val basePos = timeline.position
                        val target = (basePos + deltaSeconds * 1_000L).let { raw ->
                            if (timeline.absolute) raw.coerceAtMost(nowMillis)
                            else raw.coerceIn(0L, timeline.range.second.coerceAtLeast(0L))
                        }
                        mainContentState.seekTo(
                            position = target,
                            liveProgramme = liveProgramme,
                            absoluteTarget = timeline.absolute,
                        )
                    },
                    onSeekTo = { target ->
                        interactionTick++
                        mainContentState.seekTo(
                            position = target,
                            liveProgramme = liveProgramme,
                            absoluteTarget = timeline.absolute,
                        )
                    },
                    onReturnToLive = {
                        interactionTick++
                        mainContentState.changeCurrentChannel(
                            channel = channel,
                            lineIdx = mainContentState.currentChannelLineIdx,
                            playbackEpgProgramme = null,
                            forceReload = true,
                        )
                    },
                    onRetryCurrent = {
                        interactionTick++
                        mainContentState.changeCurrentChannel(
                            channel = channel,
                            lineIdx = mainContentState.currentChannelLineIdx,
                            playbackEpgProgramme = mainContentState.currentPlaybackEpgProgramme,
                            forceReload = true,
                        )
                    },
                    onPrevChannel = {
                        interactionTick++
                        mainContentState.changeCurrentChannelToPrev()
                    },
                    onNextChannel = {
                        interactionTick++
                        mainContentState.changeCurrentChannelToNext()
                    },
                    onToggleFullscreen = {
                        interactionTick++
                        onToggleFullscreen(!isFullscreen)
                    },
                )
            }
        }

        if (compact && !inPictureInPicture && !isFullscreen) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onExitCompact)
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = channel.name.ifBlank { "未选择频道" },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = activeProgramme?.title?.takeIf { it.isNotBlank() } ?: "点击返回直播画面",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (videoPlayerState.playRequested) videoPlayerState.pause() else videoPlayerState.play()
                        },
                    ) {
                        Icon(
                            imageVector = if (videoPlayerState.playRequested) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (videoPlayerState.playRequested) "暂停" else "播放",
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = mainContentState::changeCurrentChannelToNext) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "下一频道",
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { hideCompactVideo = !hideCompactVideo }) {
                        Icon(
                            imageVector = if (hideCompactVideo) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (hideCompactVideo) "显示小窗画面" else "仅保留声音与台标",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    MobileLineSelectSheet(
        show = showLineSheet,
        channel = channel,
        currentLineIdx = mainContentState.currentChannelLineIdx,
        probeEnabled = settingsViewModel.videoPlayerLineProbeEnabled,
        onSelectLine = { idx ->
            showLineSheet.value = false
            mainContentState.changeCurrentChannel(channel, idx)
        },
    )

    MobilePlayerMoreSheet(
        show = showMoreSheet,
        videoPlayerState = videoPlayerState,
        mainContentState = mainContentState,
        settingsViewModel = settingsViewModel,
    )

    MobileChannelPickerSheet(
        show = showQuickChannelSheet,
        allChannels = allChannels,
        selectedChannel = channel,
        onSelect = { picked ->
            showQuickChannelSheet.value = false
            mainContentState.changeCurrentChannel(picked)
        },
    )
}

private sealed interface PlayerGestureHud {
    data class Brightness(val fraction: Float) : PlayerGestureHud
    data class Volume(val fraction: Float) : PlayerGestureHud
    data class Seek(val targetMs: Long, val deltaSeconds: Int, val absolute: Boolean) : PlayerGestureHud
    data class Status(val icon: ImageVector, val label: String, val seq: Int) : PlayerGestureHud
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun readCurrentBrightnessFraction(activity: Activity?): Float {
    val attr = activity?.window?.attributes?.screenBrightness ?: -1f
    if (attr in 0.01f..1f) return attr
    val sys = activity?.contentResolver?.let { resolver ->
        runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrNull()
    } ?: 128
    return (sys / 255f).coerceIn(0.01f, 1f)
}

private fun applyWindowBrightness(activity: Activity?, fraction: Float) {
    val win = activity?.window ?: return
    val lp = win.attributes
    lp.screenBrightness = fraction.coerceIn(0.01f, 1f)
    win.attributes = lp
}

@Composable
private fun MobilePlayerTouchOverlay(
    visible: Boolean,
    channel: Channel,
    lineIndex: Int,
    activeProgramme: EpgProgramme?,
    liveProgramme: EpgProgramme?,
    isReplayMode: Boolean,
    timeline: PlaybackControllerTimeline,
    videoPlayerState: VideoPlayerState,
    settingsViewModel: SettingsViewModel,
    isFavorite: Boolean?,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    revealLockTrigger: Int,
    nowMillis: Long,
    onToggleControls: () -> Unit,
    onShowControls: () -> Unit,
    onHideControls: () -> Unit,
    onUserInteract: () -> Unit,
    onExitFullscreen: () -> Unit,
    onToggleScreenLock: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenLineSheet: () -> Unit,
    onOpenMoreSheet: () -> Unit,
    onOpenChannelSheet: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepBySeconds: (Int) -> Unit,
    onSeekTo: (Long) -> Unit,
    onReturnToLive: () -> Unit,
    onRetryCurrent: () -> Unit,
    onPrevChannel: () -> Unit,
    onNextChannel: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val edgeInsetPx = with(density) { 24.dp.toPx() }

    var gestureHud by remember { mutableStateOf<PlayerGestureHud?>(null) }
    var statusSeq by remember { mutableIntStateOf(0) }
    var lockButtonVisible by remember { mutableStateOf(false) }
    var lockRevealTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isScreenLocked) {
        if (isScreenLocked) {
            lockButtonVisible = true
            lockRevealTick++
        } else {
            lockButtonVisible = false
        }
    }

    LaunchedEffect(revealLockTrigger) {
        if (revealLockTrigger > 0 && isScreenLocked) {
            lockButtonVisible = true
            lockRevealTick++
        }
    }

    LaunchedEffect(isScreenLocked, lockButtonVisible, lockRevealTick) {
        if (isScreenLocked && lockButtonVisible) {
            delay(3_000L)
            lockButtonVisible = false
        }
    }

    LaunchedEffect(gestureHud) {
        if (gestureHud is PlayerGestureHud.Status) {
            delay(800L)
            if (gestureHud is PlayerGestureHud.Status) {
                gestureHud = null
            }
        }
    }

    val currentLocked by rememberUpdatedState(isScreenLocked)
    val currentHorizontalSwipeSeek by rememberUpdatedState(settingsViewModel.videoPlayerHorizontalSwipeSeek)
    val currentTimeline by rememberUpdatedState(timeline)
    val currentNowMillis by rememberUpdatedState(nowMillis)
    val currentPlayRequested by rememberUpdatedState(videoPlayerState.playRequested)
    val currentOnToggleControls by rememberUpdatedState(onToggleControls)
    val currentOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
    val currentOnSeekTo by rememberUpdatedState(onSeekTo)
    val currentOnUserInteract by rememberUpdatedState(onUserInteract)

    val cutoutHorizontalModifier = if (isFullscreen) {
        Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Background gesture surface: sits underneath interactive controls so Slider/IconButtons
        // consume their own touches without leaking, while open video regions handle single-tap,
        // double-tap, left-side brightness drag, right-side volume drag, and horizontal seek drag.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(edgeInsetPx) {
                    awaitEachGesture {
                        val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                        val down = firstEvent.changes.firstOrNull { it.changedToDown() }
                            ?: return@awaitEachGesture
                        if (down.isConsumed || currentLocked) return@awaitEachGesture

                        val widthPx = size.width.toFloat()
                        val heightPx = size.height.toFloat()
                        if (!isInGestureSafeZone(down.position.x, down.position.y, widthPx, heightPx, edgeInsetPx)) {
                            return@awaitEachGesture
                        }

                        val pointerId = down.id
                        val startPos = down.position
                        val touchSlop = viewConfiguration.touchSlop
                        var lockedAxis: PlayerDragAxis? = null
                        var startBrightness = 0.5f
                        var startVolume = 0.5f
                        var maxMusicVolume = 15
                        var startSeekPositionMs = 0L
                        var rangeStartMs = 0L
                        var maxSeekEndMs = 0L
                        var seekAbsolute = false
                        var lastSeekTargetMs = 0L
                        var pointerUpCleanly = false

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                pointerUpCleanly = !change.isConsumed
                                break
                            }
                            if (change.isConsumed && lockedAxis == null) break

                            val totalDx = change.position.x - startPos.x
                            val totalDy = change.position.y - startPos.y

                            if (lockedAxis == null) {
                                val tl = currentTimeline
                                val canSeek = currentHorizontalSwipeSeek &&
                                    tl.seekEnabled &&
                                    tl.range.second > tl.range.first
                                val candidate = lockPlayerDragAxis(
                                    startX = startPos.x,
                                    width = widthPx,
                                    totalDx = totalDx,
                                    totalDy = totalDy,
                                    touchSlop = touchSlop,
                                    seekEnabled = canSeek,
                                )
                                if (candidate != null) {
                                    lockedAxis = candidate
                                    when (candidate) {
                                        PlayerDragAxis.VERTICAL_BRIGHTNESS -> {
                                            startBrightness = readCurrentBrightnessFraction(activity)
                                        }
                                        PlayerDragAxis.VERTICAL_VOLUME -> {
                                            maxMusicVolume = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15)
                                                .coerceAtLeast(1)
                                            val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                            startVolume = (curVol.toFloat() / maxMusicVolume.toFloat()).coerceIn(0f, 1f)
                                        }
                                        PlayerDragAxis.HORIZONTAL_SEEK -> {
                                            rangeStartMs = tl.range.first
                                            maxSeekEndMs = if (tl.absolute) {
                                                minOf(currentNowMillis, tl.range.second).coerceAtLeast(rangeStartMs)
                                            } else {
                                                tl.range.second
                                            }
                                            seekAbsolute = tl.absolute
                                            startSeekPositionMs = tl.position.coerceIn(rangeStartMs, maxSeekEndMs)
                                            lastSeekTargetMs = startSeekPositionMs
                                        }
                                    }
                                }
                            }

                            when (lockedAxis) {
                                PlayerDragAxis.VERTICAL_BRIGHTNESS -> {
                                    change.consume()
                                    currentOnUserInteract()
                                    val level = computeVerticalLevelFraction(startBrightness, totalDy, heightPx, 0.01f, 1f)
                                    applyWindowBrightness(activity, level)
                                    gestureHud = PlayerGestureHud.Brightness(level)
                                }
                                PlayerDragAxis.VERTICAL_VOLUME -> {
                                    change.consume()
                                    currentOnUserInteract()
                                    val level = computeVerticalLevelFraction(startVolume, totalDy, heightPx, 0f, 1f)
                                    val targetVol = (level * maxMusicVolume).roundToInt().coerceIn(0, maxMusicVolume)
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    gestureHud = PlayerGestureHud.Volume(level)
                                }
                                PlayerDragAxis.HORIZONTAL_SEEK -> {
                                    change.consume()
                                    currentOnUserInteract()
                                    val targetMs = computeHorizontalSeekTargetMs(
                                        startPositionMs = startSeekPositionMs,
                                        totalDxPx = totalDx,
                                        containerWidthPx = widthPx,
                                        rangeStartMs = rangeStartMs,
                                        maxSeekableEndMs = maxSeekEndMs,
                                    )
                                    lastSeekTargetMs = targetMs
                                    val deltaSec = ((targetMs - startSeekPositionMs) / 1_000L).toInt()
                                    gestureHud = PlayerGestureHud.Seek(targetMs, deltaSec, seekAbsolute)
                                }
                                null -> Unit
                            }
                        }

                        if (lockedAxis == PlayerDragAxis.HORIZONTAL_SEEK && pointerUpCleanly) {
                            currentOnSeekTo(lastSeekTargetMs)
                        }
                        if (lockedAxis != null) {
                            gestureHud = null
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (currentLocked) {
                                lockButtonVisible = !lockButtonVisible
                                if (lockButtonVisible) lockRevealTick++
                            } else {
                                currentOnToggleControls()
                            }
                        },
                        onDoubleTap = {
                            if (currentLocked) {
                                lockButtonVisible = true
                                lockRevealTick++
                                statusSeq++
                                gestureHud = PlayerGestureHud.Status(Icons.Rounded.Lock, "屏幕已锁定", statusSeq)
                            } else {
                                val willPause = currentPlayRequested
                                currentOnTogglePlayPause()
                                statusSeq++
                                gestureHud = PlayerGestureHud.Status(
                                    icon = if (willPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    label = if (willPause) "已暂停" else "继续播放",
                                    seq = statusSeq,
                                )
                            }
                        },
                    )
                },
        )

        if (videoPlayerState.isBuffering && !visible && videoPlayerState.error == null) {
            InfiniteProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
                size = 32.dp,
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f)),
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                            ),
                        )
                        .then(cutoutHorizontalModifier)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isFullscreen) {
                        IconButton(onClick = onExitFullscreen) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "退出全屏",
                                tint = Color.White,
                            )
                        }
                    }

                    Text(
                        text = channel.name.ifBlank { "流光 TV" },
                        fontSize = if (isFullscreen) 16.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    val isBehindLive = timeline.absolute && timeline.position < nowMillis - 12_000L
                    PlayerPillTag(
                        text = when {
                            isReplayMode -> "回看"
                            isBehindLive -> "时移"
                            else -> "直播"
                        },
                        accent = isReplayMode || isBehindLive,
                    )

                    val videoMeta = videoPlayerState.metadata.video
                    if (videoMeta?.height != null && videoMeta.height > 0) {
                        val fpsText = videoMeta.frameRate?.takeIf { it > 0f }?.let { " ${it.roundToInt()}fps" }.orEmpty()
                        PlayerPillTag(text = "${videoMeta.height}P$fpsText")
                    }

                    if (channel.lineList.size > 1) {
                        PlayerPillTag(
                            text = "线路 ${lineIndex + 1}/${channel.lineList.size}",
                            onClick = onOpenLineSheet,
                        )
                    }

                    if (isFavorite != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "收藏",
                                tint = if (isFavorite) Color(0xFFFFC107) else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    IconButton(onClick = onOpenMoreSheet) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "更多选项",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Center controls or Error actions
                if (videoPlayerState.error != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 52.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PlayerPillTag(
                            text = "重试当前线路",
                            accent = true,
                            onClick = onRetryCurrent,
                        )
                        if (channel.lineList.size > 1) {
                            PlayerPillTag(
                                text = "切换其他线路",
                                onClick = onOpenLineSheet,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        val seekSteps = settingsViewModel.videoPlayerSeekSteps
                        if (timeline.seekEnabled && timeline.range.second > timeline.range.first) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable { onStepBySeconds(-seekSteps.buttonRewindSeconds) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = "快退",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (videoPlayerState.isBuffering) {
                                InfiniteProgressIndicator(
                                    color = Color.White,
                                    size = 24.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (videoPlayerState.playRequested) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (videoPlayerState.playRequested) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        if (timeline.seekEnabled && timeline.range.second > timeline.range.first) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable { onStepBySeconds(seekSteps.buttonForwardSeconds) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = "快进",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                        )
                        .then(cutoutHorizontalModifier)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    val (rangeStart, rangeEnd) = timeline.range
                    if (rangeEnd > rangeStart) {
                        var dragging by remember(rangeStart, rangeEnd) { mutableStateOf(false) }
                        var dragFraction by remember(rangeStart, rangeEnd) { mutableFloatStateOf(0f) }
                        val maxSeekableEnd = if (timeline.absolute) {
                            minOf(nowMillis, rangeEnd).coerceAtLeast(rangeStart)
                        } else {
                            rangeEnd
                        }
                        val totalSpan = (rangeEnd - rangeStart).coerceAtLeast(1L)
                        val maxFraction = ((maxSeekableEnd - rangeStart).toFloat() / totalSpan.toFloat())
                            .coerceIn(0f, 1f)
                        val currentFraction = if (dragging) {
                            dragFraction
                        } else {
                            ((timeline.position.coerceIn(rangeStart, maxSeekableEnd) - rangeStart).toFloat() / totalSpan.toFloat())
                                .coerceIn(0f, 1f)
                        }
                        val previewPosition = rangeStart + (currentFraction * totalSpan).roundToLong()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = formatTimelinePoint(previewPosition, timeline.absolute),
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f),
                            )
                            Slider(
                                value = currentFraction,
                                onValueChange = { fraction: Float ->
                                    if (timeline.seekEnabled) {
                                        onUserInteract()
                                        dragging = true
                                        dragFraction = fraction.coerceIn(0f, maxFraction)
                                    }
                                },
                                onValueChangeFinished = {
                                    if (dragging && timeline.seekEnabled) {
                                        val commitTarget = (rangeStart + (dragFraction * totalSpan).roundToLong())
                                            .coerceIn(rangeStart, maxSeekableEnd)
                                        dragging = false
                                        onSeekTo(commitTarget)
                                    }
                                },
                                enabled = timeline.seekEnabled,
                                height = 10.dp,
                                modifier = Modifier.weight(1f),
                            )
                            val showReturnLive = isReplayMode ||
                                (timeline.absolute && timeline.position < nowMillis - 8_000L)
                            if (showReturnLive) {
                                PlayerPillTag(
                                    text = "回直播",
                                    accent = true,
                                    onClick = onReturnToLive,
                                )
                            } else {
                                Text(
                                    text = formatTimelinePoint(rangeEnd, timeline.absolute),
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.75f),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = onPrevChannel) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "上一台",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(onClick = onNextChannel) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "下一台",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = activeProgramme?.title?.takeIf {
                                it.isNotBlank() && it != EpgDisplaySchedule.UNKNOWN_TITLE
                            } ?: liveProgramme?.title.orEmpty(),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isFullscreen) {
                            PlayerPillTag(
                                text = "选台",
                                onClick = onOpenChannelSheet,
                            )
                        }
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isFullscreen) "退出全屏" else "全屏播放",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen touch-lock toggle button (left middle, avoids camera cutout)
        if (isFullscreen) {
            AnimatedVisibility(
                visible = if (isScreenLocked) lockButtonVisible else visible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .then(cutoutHorizontalModifier)
                    .padding(start = 14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isScreenLocked) MiuixTheme.colorScheme.primary.copy(alpha = 0.88f)
                            else Color.Black.copy(alpha = 0.52f),
                        )
                        .clickable {
                            val locking = !isScreenLocked
                            onToggleScreenLock()
                            statusSeq++
                            if (locking) {
                                onHideControls()
                                gestureHud = PlayerGestureHud.Status(Icons.Rounded.Lock, "已锁定屏幕", statusSeq)
                            } else {
                                onShowControls()
                                gestureHud = PlayerGestureHud.Status(Icons.Rounded.LockOpen, "已解锁屏幕", statusSeq)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isScreenLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isScreenLocked) "解锁屏幕" else "锁定屏幕",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Floating HUD for brightness, volume, horizontal seek, and double-tap/lock feedback
        val hud = gestureHud
        if (hud != null) {
            PlayerGestureHudCard(
                hud = hud,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFullscreen) 44.dp else 20.dp),
            )
        }
    }
}

@Composable
private fun PlayerGestureHudCard(
    hud: PlayerGestureHud,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (hud) {
            is PlayerGestureHud.Brightness -> {
                val pct = (hud.fraction * 100f).roundToInt().coerceIn(1, 100)
                val icon = when {
                    hud.fraction < 0.34f -> Icons.Rounded.BrightnessLow
                    hud.fraction < 0.68f -> Icons.Rounded.BrightnessMedium
                    else -> Icons.Rounded.BrightnessHigh
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "亮度 $pct%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
                LinearProgressIndicator(
                    progress = hud.fraction.coerceIn(0f, 1f),
                    modifier = Modifier.width(116.dp),
                    height = 4.dp,
                )
            }

            is PlayerGestureHud.Volume -> {
                val pct = (hud.fraction * 100f).roundToInt().coerceIn(0, 100)
                val muted = pct == 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (muted) "静音" else "音量 $pct%",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
                LinearProgressIndicator(
                    progress = hud.fraction.coerceIn(0f, 1f),
                    modifier = Modifier.width(116.dp),
                    height = 4.dp,
                )
            }

            is PlayerGestureHud.Seek -> {
                val deltaText = if (hud.deltaSeconds >= 0) "+${hud.deltaSeconds}秒" else "${hud.deltaSeconds}秒"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (hud.deltaSeconds >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${formatTimelinePoint(hud.targetMs, hud.absolute)} ($deltaText)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }

            is PlayerGestureHud.Status -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = hud.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = hud.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerPillTag(
    text: String,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val modifier = Modifier
        .clip(RoundedCornerShape(12.dp))
        .background(
            if (accent) MiuixTheme.colorScheme.primary.copy(alpha = 0.9f)
            else Color.White.copy(alpha = 0.2f),
        )
        .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
        .padding(horizontal = 8.dp, vertical = 3.dp)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun MobileLineSelectSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    channel: Channel,
    currentLineIdx: Int,
    probeEnabled: Boolean,
    onSelectLine: (Int) -> Unit,
) {
    SuperBottomSheet(
        show = show,
        title = "切换线路 (${channel.lineList.size})",
        onDismissRequest = { show.value = false },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(
                items = channel.lineList,
                key = { idx, line -> "$idx-${line.url}" },
            ) { idx, line ->
                val isSelected = idx == currentLineIdx
                val probe = if (probeEnabled && show.value) rememberProbeStatus(line) else null

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    onClick = { onSelectLine(idx) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = line.name?.takeIf { it.isNotBlank() } ?: "线路 ${idx + 1}",
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (line.url.startsWith("webview://")) {
                                    MobileMiniBadge(text = "混合 ${ChannelUtil.getHybridWebViewUrlProvider(line.url)}")
                                } else {
                                    if (ChannelPlayback.isSupported(line)) {
                                        MobileMiniBadge(text = "回放", highlight = true)
                                    }
                                    when (probe) {
                                        is LineProbeStatus.Measured -> MobileMiniBadge(
                                            text = "${probe.millis} ms",
                                            highlight = probe.millis < 500,
                                        )
                                        LineProbeStatus.Unsupported -> MobileMiniBadge(text = "暂不支持测速")
                                        is LineProbeStatus.Failed -> MobileMiniBadge(text = probe.label)
                                        null -> Unit
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = line.url,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected) {
                            MobileMiniBadge(text = "当前", highlight = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobilePlayerMoreSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    videoPlayerState: VideoPlayerState,
    mainContentState: MainContentState,
    settingsViewModel: SettingsViewModel,
) {
    val timingCloseViewModel = LocalTimingCloseViewModel.current
    val timingStatus by timingCloseViewModel.status.collectAsState()

    SuperBottomSheet(
        show = show,
        title = "播放设置",
        onDismissRequest = { show.value = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                val decodeItems = listOf("硬解优先", "软解优先")
                SuperDropdown(
                    title = "解码优先策略",
                    summary = "当前会话内保持，切换播放内核后继续沿用",
                    items = decodeItems,
                    selectedIndex = if (videoPlayerState.preferSoftwareDecode) 1 else 0,
                    onSelectedIndexChange = { idx ->
                        videoPlayerState.preferSoftwareDecode = (idx == 1)
                    },
                )

                val displayModes = VideoPlayerDisplayMode.entries
                val displayItems = displayModes.map { it.label } + "跟随全局默认"
                val currentModeIdx = displayModes.indexOf(videoPlayerState.displayMode).coerceAtLeast(0)
                SuperDropdown(
                    title = "本频道画面比例",
                    items = displayItems,
                    selectedIndex = currentModeIdx,
                    onSelectedIndexChange = { idx ->
                        if (idx in displayModes.indices) {
                            mainContentState.changeDisplayMode(displayModes[idx])
                        } else {
                            mainContentState.followGlobalDisplayMode()
                        }
                    },
                )

                val timerMinutesOptions = listOf(0) + TimingCloseTimer.PRESET_MINUTES
                val timerLabels = timerMinutesOptions.map { mins ->
                    if (mins == 0) "不开启" else "$mins 分钟"
                }
                val selectedTimerIdx = timerMinutesOptions.indexOf(timingStatus.selectedMinutes).coerceAtLeast(0)
                SuperDropdown(
                    title = "定时关闭",
                    summary = if (timingStatus.isActive) "剩余约 ${timingStatus.remainingMinutes} 分钟后退出" else "到点后自动停止播放并关闭应用",
                    items = timerLabels,
                    selectedIndex = selectedTimerIdx,
                    onSelectedIndexChange = { idx ->
                        timingCloseViewModel.selectMinutes(timerMinutesOptions[idx])
                    },
                )

                SuperSwitch(
                    title = "左右滑动调节进度",
                    summary = "默认关闭以防误触；开启后在回看／时移频道可横滑预览跳转",
                    checked = settingsViewModel.videoPlayerHorizontalSwipeSeek,
                    onCheckedChange = { settingsViewModel.videoPlayerHorizontalSwipeSeek = it },
                )

                SuperSwitch(
                    title = "显示实时播放参数",
                    summary = "在画面左上角叠加分辨率、码率、帧率与解码器信息",
                    checked = settingsViewModel.debugShowVideoPlayerMetadata,
                    onCheckedChange = { settingsViewModel.debugShowVideoPlayerMetadata = it },
                )
            }

            val meta = videoPlayerState.metadata
            if (meta.audioTracks.isNotEmpty() || meta.videoTracks.isNotEmpty() || meta.subtitleTracks.isNotEmpty()) {
                SmallTitle(text = "媒体轨道切换")
                Card(modifier = Modifier.fillMaxWidth()) {
                    if (meta.audioTracks.isNotEmpty()) {
                        val labels = meta.audioTracks.mapIndexed { i, t ->
                            t.shortLabel.ifBlank { "音轨 ${i + 1}" }
                        }
                        val selectedIdx = meta.audioTracks.indexOfFirst { it.isSelected == true }.coerceAtLeast(0)
                        SuperDropdown(
                            title = "音轨 (${meta.audioTracks.size})",
                            items = labels,
                            selectedIndex = selectedIdx,
                            onSelectedIndexChange = { idx ->
                                meta.audioTracks.getOrNull(idx)?.let(videoPlayerState::selectAudioTrack)
                            },
                        )
                    }

                    if (meta.videoTracks.isNotEmpty()) {
                        val labels = meta.videoTracks.mapIndexed { i, t ->
                            t.shortLabel.ifBlank { "视轨 ${i + 1}" }
                        }
                        val selectedIdx = meta.videoTracks.indexOfFirst { it.isSelected == true }.coerceAtLeast(0)
                        SuperDropdown(
                            title = "视轨 (${meta.videoTracks.size})",
                            items = labels,
                            selectedIndex = selectedIdx,
                            onSelectedIndexChange = { idx ->
                                meta.videoTracks.getOrNull(idx)?.let(videoPlayerState::selectVideoTrack)
                            },
                        )
                    }

                    if (meta.subtitleTracks.isNotEmpty()) {
                        val labels = listOf("关闭字幕") + meta.subtitleTracks.mapIndexed { i, t ->
                            t.shortLabel.ifBlank { "字幕 ${i + 1}" }
                        }
                        val activeSubIdx = meta.subtitleTracks.indexOfFirst { it.isSelected == true }
                        SuperDropdown(
                            title = "字幕 (${meta.subtitleTracks.size})",
                            items = labels,
                            selectedIndex = if (activeSubIdx >= 0) activeSubIdx + 1 else 0,
                            onSelectedIndexChange = { idx ->
                                if (idx == 0) videoPlayerState.selectSubtitleTrack(null)
                                else meta.subtitleTracks.getOrNull(idx - 1)?.let(videoPlayerState::selectSubtitleTrack)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimelinePoint(valueMs: Long, absolute: Boolean): String {
    if (absolute) {
        return Instant.ofEpochMilli(valueMs)
            .atZone(ZoneId.systemDefault())
            .format(CLOCK_SECOND_FORMATTER)
    }
    val totalSeconds = (valueMs.coerceAtLeast(0L)) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
