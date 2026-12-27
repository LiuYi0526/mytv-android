package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.text.Cue
import com.google.common.collect.ImmutableList
import top.yogiczy.mytv.tv.ui.material.Visibility
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.VideoPlayerError
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.VideoPlayerMetadata
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.PlaybackSubtitleView
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitlePresentation
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.translatedSubtitleCues
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.tooling.PreviewWithLayoutGrids
import top.yogiczy.mytv.tv.ui.utils.Configs

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    modifier: Modifier = Modifier,
    state: VideoPlayerState = rememberVideoPlayerState(),
    surfaceVisible: Boolean = true,
    showMetadataProvider: () -> Boolean = { false },
    subtitleTranslationMode: SubtitleTranslationMode = SubtitleTranslationMode.OFF,
    metadataTopInset: Dp = 0.dp,
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        val displayModeModifier = when (state.displayMode) {
            VideoPlayerDisplayMode.ORIGINAL -> Modifier.aspectRatio(state.aspectRatio)
            VideoPlayerDisplayMode.FILL -> Modifier.fillMaxSize()
            VideoPlayerDisplayMode.CROP -> Modifier
                .fillMaxWidth()
                .aspectRatio(state.aspectRatio)

            VideoPlayerDisplayMode.FOUR_THREE -> Modifier.aspectRatio(4f / 3)
            VideoPlayerDisplayMode.SIXTEEN_NINE -> Modifier.aspectRatio(16f / 9)
            VideoPlayerDisplayMode.WIDE -> Modifier.aspectRatio(2.35f / 1)
        }

        val surfaceModifier = Modifier
            .align(Alignment.Center)
            .onSizeChanged { state.surfaceSize = it }
            .then(displayModeModifier)
        when (settingsVM.videoPlayerRenderMode) {
            Configs.VideoPlayerRenderMode.SURFACE_VIEW -> {
                AndroidView(
                    modifier = surfaceModifier,
                    factory = { SurfaceView(context) },
                    update = {
                        // SurfaceView does not follow the Compose destination's alpha.
                        // Hide it at exit start instead of waiting for route disposal.
                        it.visibility = if (surfaceVisible) View.VISIBLE else View.INVISIBLE
                        if (surfaceVisible) state.setVideoSurfaceView(it)
                    },
                )
            }

            Configs.VideoPlayerRenderMode.TEXTURE_VIEW -> {
                AndroidView(
                    modifier = surfaceModifier,
                    factory = { TextureView(context) },
                    update = {
                        it.visibility = if (surfaceVisible) View.VISIBLE else View.INVISIBLE
                        if (surfaceVisible) state.setVideoTextureView(it)
                    },
                )
            }
        }

        val player = state.instance
        if (player is Media3VideoPlayer) {
            var cues by remember(player) { mutableStateOf(ImmutableList.of<Cue>()) }
            var revision by remember(player) { mutableIntStateOf(player.subtitleRevision) }
            DisposableEffect(player) {
                val unsubscribe = player.onCues {
                    cues = it
                    revision = player.subtitleRevision
                }
                onDispose { unsubscribe() }
            }
            val visibleCues = if (surfaceVisible && subtitleTranslationMode != SubtitleTranslationMode.OFF) {
                val settings = remember(context) { SubtitleTranslationSettings.get(context) }
                val language = state.metadata.subtitleTracks.firstOrNull { it.isSelected == true }?.language
                translatedSubtitleCues(cues, revision, subtitleTranslationMode, settings.config, language, player)
            } else SubtitlePresentation(cues)
            AndroidView(
                modifier = Modifier.align(Alignment.Center).then(displayModeModifier).clipToBounds(),
                factory = ::PlaybackSubtitleView,
                update = {
                    it.visibility = if (surfaceVisible) View.VISIBLE else View.INVISIBLE
                    it.setPresentation(visibleCues)
                },
            )
        }
    }

    VideoPlayerScreenCover(
        showMetadataProvider = showMetadataProvider,
        metadataTopInset = metadataTopInset,
        metadataProvider = state::metadata,
        statsProvider = state.instance::realtimeStats,
        errorProvider = state::error,
    )
}

@Composable
private fun VideoPlayerScreenCover(
    modifier: Modifier = Modifier,
    showMetadataProvider: () -> Boolean = { false },
    metadataTopInset: Dp = 0.dp,
    metadataProvider: () -> VideoPlayer.Metadata = { VideoPlayer.Metadata() },
    statsProvider: () -> VideoPlayer.RealtimeStats = { VideoPlayer.RealtimeStats() },
    errorProvider: () -> String? = { null },
) {
    val childPadding = rememberChildPadding()

    Box(modifier = modifier.fillMaxSize()) {
        Visibility(showMetadataProvider) {
            VideoPlayerMetadata(
                modifier = Modifier.padding(
                    start = childPadding.start,
                    top = childPadding.top + metadataTopInset,
                    end = childPadding.end,
                    bottom = childPadding.bottom,
                ),
                metadataProvider = metadataProvider,
                statsProvider = statsProvider,
            )
        }

        VideoPlayerError(
            modifier = Modifier.align(Alignment.Center),
            errorProvider = errorProvider,
        )
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun VideoPlayerScreenCoverPreview() {
    MyTvTheme {
        PreviewWithLayoutGrids {
            VideoPlayerScreenCover(
                showMetadataProvider = { true },
                metadataProvider = {
                    VideoPlayer.Metadata(
                        video = VideoPlayer.Metadata.Video(
                            width = 1920,
                            height = 1080,
                            color = VideoPlayer.Metadata.Video.Color("BT.2020", "有限范围", "HLG", 10, 10),
                            bitrate = 10605096,
                            mimeType = "video/hevc",
                            decoder = "c2.goldfish.h264.decoder",
                        ),

                        audio = VideoPlayer.Metadata.Audio(
                            channels = 2,
                            sampleRate = 32000,
                            bitrate = 256 * 1024,
                            mimeType = "audio/mp4a-latm",
                        ),
                    )
                },
                errorProvider = { "ERROR_CODE_BEHIND_LIVE_WINDOW" },
            )
        }
    }
}
