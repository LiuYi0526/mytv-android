package top.yogiczy.mytv.tv.ui.screensold.videotracks.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.VideoTrackMode
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

@Composable
fun VideoTrackItemList(
    modifier: Modifier = Modifier,
    metadataProvider: () -> VideoPlayer.Metadata = { VideoPlayer.Metadata() },
    onAdaptiveSelected: () -> Unit = {},
    onSelected: (VideoPlayer.Metadata.Video?) -> Unit = {},
    onUserAction: () -> Unit = {},
) {
    val metadata = metadataProvider()
    val trackList = metadata.videoTracks
    val mode = metadata.videoTrackMode
    val isAdaptive = mode == VideoTrackMode.ADAPTIVE
    val showAdaptive = metadata.supportsAdaptiveVideo || isAdaptive
    val selectedTrackIndex = if (isAdaptive || mode == VideoTrackMode.DISABLED) -1
        else trackList.indexOfFirst { it.isSelected == true }
    val trackStart = if (showAdaptive) 2 else 1
    val firstVisibleIndex = (trackStart + selectedTrackIndex - 2).coerceAtLeast(0)
    val listState = rememberLazyListState(firstVisibleIndex)

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { _ -> onUserAction() }
    }

    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            VideoTrackItem(
                label = "关闭",
                isSelected = !isAdaptive && selectedTrackIndex < 0,
                onSelected = { onSelected(null) },
            )
        }
        if (showAdaptive) item {
            VideoTrackItem(
                label = "自动（随网速）",
                isSelected = isAdaptive,
                onSelected = onAdaptiveSelected,
            )
        }

        itemsIndexed(trackList) { index, track ->
            VideoTrackItem(
                label = track.shortLabel,
                isSelected = index == selectedTrackIndex,
                onSelected = { onSelected(track) },
            )
        }
    }
}

@Preview
@Composable
private fun VideoTrackItemListPreview() {
    MyTvTheme {
        VideoTrackItemList(
            metadataProvider = {
                VideoPlayer.Metadata(videoTracks = listOf(
                    VideoPlayer.Metadata.Video(
                        width = 1920,
                        height = 1080,
                        bitrate = 5_000_000,
                    ),
                    VideoPlayer.Metadata.Video(
                        width = 1280,
                        height = 720,
                        bitrate = 1_000_000,
                        isSelected = true,
                    )
                ), supportsAdaptiveVideo = true)
            },
        )
    }
}
