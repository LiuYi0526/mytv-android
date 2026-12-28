package top.yogiczy.mytv.tv.ui.screensold.videoplayercontroller

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.Icon
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeRecent
import top.yogiczy.mytv.core.data.media.PlaybackSeekSteps
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.live.channels.components.LiveChannelsChannelInfo
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayercontroller.components.VideoPlayerControllerBtn
import top.yogiczy.mytv.tv.ui.screensold.videoplayercontroller.components.VideoPlayerControllerPositionCtrl
import top.yogiczy.mytv.tv.ui.screensold.videoplayercontroller.components.VideoPlayerControllerStateCtrl
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.backHandler
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunchedSaveable
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
fun VideoPlayerControllerScreen(
    modifier: Modifier = Modifier,
    seekSteps: PlaybackSeekSteps = PlaybackSeekSteps.DEFAULT,
    isVideoPlayerPlayingProvider: () -> Boolean = { false },
    isVideoPlayerBufferingProvider: () -> Boolean = { false },
    videoPlayerCurrentPositionProvider: () -> Long = { 0L },
    videoPlayerDurationProvider: () -> Pair<Long, Long> = { 0L to 0L },
    videoPlayerPositionIsAbsoluteProvider: () -> Boolean = { false },
    videoPlayerSeekEnabledProvider: () -> Boolean = { true },
    videoPlayerAvailableUntilProvider: () -> Long? = { null },
    videoPlayerAvailableFromProvider: () -> Long? = { null },
    videoPlayerProgrammeRangeAt: (Long) -> Pair<Long, Long>? = { null },
    channelProvider: () -> Channel = { Channel() },
    channelLineIdxProvider: () -> Int = { 0 },
    recentEpgProgrammeProvider: () -> EpgProgrammeRecent? = { null },
    currentPlaybackEpgProgrammeProvider: () -> EpgProgramme? = { null },
    previousProgrammeProvider: () -> EpgProgramme? = { null },
    nextProgrammeProvider: () -> EpgProgramme? = { null },
    canStartProgramme: (EpgProgramme) -> Boolean = { false },
    onProgrammePlayback: (EpgProgramme) -> Unit = {},
    playerMetadataProvider: () -> VideoPlayer.Metadata = { VideoPlayer.Metadata() },
    videoPlayer: VideoPlayer? = null,
    showChannelLogo: Boolean = true,
    onVideoPlayerPlay: () -> Unit = {},
    onVideoPlayerPause: () -> Unit = {},
    onVideoPlayerSeekTo: (Long) -> Unit = {},
    canReturnToLive: Boolean = currentPlaybackEpgProgrammeProvider() != null,
    onReturnToLive: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val duration = videoPlayerDurationProvider()
    val hasProgress = duration.second > duration.first && videoPlayerSeekEnabledProvider()
    val position = videoPlayerCurrentPositionProvider()
    val programme = currentPlaybackEpgProgrammeProvider() ?: recentEpgProgrammeProvider()?.now
    val previous = previousProgrammeProvider()
    val next = nextProgrammeProvider()
    val padding = rememberChildPadding()
    val progressFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    var previousFocused by remember { mutableStateOf(false) }
    var nextFocused by remember { mutableStateOf(false) }

    fun playAdjacentProgramme(
        target: EpgProgramme?,
        buttonFocused: Boolean,
        adjacentProgrammeProvider: () -> EpgProgramme?,
    ) {
        if (target == null || !canStartProgramme(target)) return
        onProgrammePlayback(target)
        // The switch updates the programme before the focused button is recomposed.
        if (buttonFocused && adjacentProgrammeProvider()?.let(canStartProgramme) != true) {
            playPauseFocus.saveRequestFocus()
        }
    }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(modifier.fillMaxSize().backHandler { onClose() }.clickableNoIndication { onClose() }) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.72f), Color.Black.copy(0.94f))))
                    .clickableNoIndication { }
                    .padding(start = padding.start, end = padding.end, top = 32.dp, bottom = padding.bottom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiveChannelsChannelInfo(
                    channelProvider = channelProvider,
                    channelLineIdxProvider = channelLineIdxProvider,
                    recentEpgProgrammeProvider = recentEpgProgrammeProvider,
                    currentPlaybackEpgProgrammeProvider = currentPlaybackEpgProgrammeProvider,
                    playerMetadataProvider = playerMetadataProvider,
                    videoPlayer = videoPlayer,
                    showChannelLogo = showChannelLogo,
                    showProgrammeDescription = true,
                    showNetSpeed = false,
                )
                VideoPlayerControllerPositionCtrl(
                    modifier = Modifier.fillMaxWidth().focusRequester(progressFocus),
                    mediaKey = channelProvider() to channelLineIdxProvider(),
                    seekSteps = seekSteps,
                    currentPositionProvider = { position },
                    durationProvider = videoPlayerDurationProvider,
                    positionIsAbsoluteProvider = videoPlayerPositionIsAbsoluteProvider,
                    seekEnabledProvider = videoPlayerSeekEnabledProvider,
                    availableUntilProvider = videoPlayerAvailableUntilProvider,
                    availableFromProvider = videoPlayerAvailableFromProvider,
                    programmeRangeAt = videoPlayerProgrammeRangeAt,
                    onSeekTo = onVideoPlayerSeekTo,
                    toolbar = { positionLabel, adjust, cancelPreview ->
                        PlaybackControllerFooter(
                            positionLabel = positionLabel,
                            transport = {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VideoPlayerControllerBtn(
                                        modifier = Modifier
                                            .onFocusChanged { previousFocused = it.isFocused }
                                            .semantics { contentDescription = "上一节目" },
                                        imageVector = Icons.Default.SkipPrevious,
                                        enabled = previous?.let(canStartProgramme) == true,
                                        onSelect = {
                                            cancelPreview()
                                            playAdjacentProgramme(previous, previousFocused, previousProgrammeProvider)
                                        },
                                    )
                                    PlaybackSeekButton(
                                        deltaMs = -seekSteps.buttonRewindSeconds * 1_000L,
                                        enabled = hasProgress,
                                        onSeekBy = adjust,
                                    )
                                    VideoPlayerControllerStateCtrl(
                                        modifier = Modifier.focusRequester(playPauseFocus).focusOnLaunchedSaveable(),
                                        isPlayingProvider = isVideoPlayerPlayingProvider,
                                        isBufferingProvider = isVideoPlayerBufferingProvider,
                                        onPlay = onVideoPlayerPlay,
                                        onPause = onVideoPlayerPause,
                                    )
                                    PlaybackSeekButton(
                                        deltaMs = seekSteps.buttonForwardSeconds * 1_000L,
                                        enabled = hasProgress,
                                        onSeekBy = adjust,
                                    )
                                    VideoPlayerControllerBtn(
                                        modifier = Modifier
                                            .onFocusChanged { nextFocused = it.isFocused }
                                            .semantics { contentDescription = "下一节目" },
                                        imageVector = Icons.Default.SkipNext,
                                        enabled = next?.let(canStartProgramme) == true,
                                        onSelect = {
                                            cancelPreview()
                                            playAdjacentProgramme(next, nextFocused, nextProgrammeProvider)
                                        },
                                    )
                                }
                            },
                            tools = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VideoPlayerControllerBtn(
                                        modifier = Modifier.size(80.dp, 40.dp).semantics { contentDescription = "从头观看" },
                                        enabled = programme?.let(canStartProgramme) == true,
                                        onSelect = {
                                            cancelPreview()
                                            if (programme != null && canStartProgramme(programme)) {
                                                progressFocus.requestFocus()
                                                onProgrammePlayback(programme)
                                            }
                                        },
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                                            Text("从头", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    VideoPlayerControllerBtn(
                                        modifier = Modifier.size(80.dp, 40.dp).semantics { contentDescription = "回到直播" },
                                        enabled = canReturnToLive,
                                        onSelect = { cancelPreview(); onReturnToLive() },
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.LiveTv, contentDescription = null, modifier = Modifier.size(20.dp))
                                            Text("直播", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaybackSeekButton(deltaMs: Long, enabled: Boolean, onSeekBy: (Long) -> Unit) {
    val rewind = deltaMs < 0
    val step = kotlin.math.abs(deltaMs)
    val label = step.humanizeMs()
    VideoPlayerControllerBtn(
        modifier = Modifier.semantics { contentDescription = (if (rewind) "后退" else "前进") + label },
        enabled = enabled,
        onSelect = { onSeekBy(deltaMs) },
    ) {
        if (step == 10_000L) {
            Icon(if (rewind) Icons.Default.Replay10 else Icons.Default.Forward10, contentDescription = null)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (rewind) Icons.Default.FastRewind else Icons.Default.FastForward, null, Modifier.size(16.dp))
                Text(label, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlaybackControllerFooter(
    positionLabel: String,
    transport: @Composable () -> Unit,
    tools: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        val availableWidth = maxWidth
        if (availableWidth < 760.dp) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (availableWidth < 500.dp) {
                    Text(positionLabel, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { transport() }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { tools() }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(positionLabel, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        tools()
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { transport() }
                }
            }
        } else {
            Box(Modifier.fillMaxWidth()) {
                Text(positionLabel, Modifier.align(Alignment.CenterStart).widthIn(max = 180.dp),
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Box(Modifier.align(Alignment.Center)) { transport() }
                Box(Modifier.align(Alignment.CenterEnd)) { tools() }
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun VideoPlayerControllerScreenPreview() {
    MyTvTheme {
        VideoPlayerControllerScreen(
            channelProvider = { Channel.EXAMPLE },
            recentEpgProgrammeProvider = { EpgProgrammeRecent.EXAMPLE },
            videoPlayerCurrentPositionProvider = { System.currentTimeMillis() },
            videoPlayerPositionIsAbsoluteProvider = { true },
            videoPlayerDurationProvider = { System.currentTimeMillis() - 600_000 to System.currentTimeMillis() + 600_000 },
        )
    }
}
