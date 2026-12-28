package top.yogiczy.mytv.tv.ui.screensold.channelline.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineDetails
import top.yogiczy.mytv.tv.ui.screensold.channelline.withCachedDvr
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import kotlin.math.max

@Composable
fun ChannelLineItemList(
    modifier: Modifier = Modifier,
    source: IptvSource = IptvSource(),
    player: VideoPlayerState? = null,
    lineListProvider: () -> ChannelLineList = { ChannelLineList() },
    currentLineProvider: () -> ChannelLine = { ChannelLine() },
    onSelected: (ChannelLine) -> Unit = {},
    onUserAction: () -> Unit = {},
) {
    val lineList = lineListProvider()
    val records by LinePlaybackCache.shared.records.collectAsState()
    var detailsIndex by remember(lineList, source) { mutableIntStateOf(-1) }
    val active by rememberUpdatedState(onUserAction)
    val requesters = remember(lineList) { lineList.map { FocusRequester() } }
    var origin by remember(lineList, source) { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(detailsIndex) {
        if (detailsIndex < 0 && origin != null) {
            // Wait for the popup's focus scope to detach before returning to its row.
            withFrameNanos { }
            origin?.saveRequestFocus()
            origin = null
        }
        if (detailsIndex >= 0) {
            while (true) {
                active()
                delay(1000)
            }
        }
    }

    val listState = rememberLazyListState(max(0, lineList.indexOf(currentLineProvider()) - 2))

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
        itemsIndexed(lineList) { index, line ->
            val snapshot = records[remember(source, line) { source.lineCacheKey(line) }]
            ChannelLineItem(
                modifier = Modifier.focusRequester(requesters[index]),
                badges = snapshot?.badges.orEmpty(),
                onDetails = {
                    origin = requesters[index]
                    detailsIndex = index
                },
                lineProvider = { line.withCachedDvr(snapshot) },
                lineIdxProvider = { index },
                isSelectedProvider = { line == currentLineProvider() },
                onSelected = { onSelected(line) },
            )
        }
    }

    lineList.getOrNull(detailsIndex)?.let { line ->
        val key = remember(source, line) { source.lineCacheKey(line) }
        val current = player?.takeIf { line == currentLineProvider() && it.activeLineKey == key }
        LineDetailsPopup(
            groups = { reveal -> lineDetails(line, detailsIndex, source, records[key], current?.metadata, reveal) },
            onClose = {
                detailsIndex = -1
                active()
            },
        )
    }
}

@Preview
@Composable
private fun ChannelLineItemListPreview() {
    MyTvTheme {
        ChannelLineItemList(
            lineListProvider = { Channel.EXAMPLE.lineList },
            currentLineProvider = { Channel.EXAMPLE.lineList.first() },
        )
    }
}
