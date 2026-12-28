package top.yogiczy.mytv.tv.ui.screensold.epg.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgMatchDetails
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme.Companion.isLive
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.tv.ui.screensold.components.awaitPanelDirection
import top.yogiczy.mytv.tv.ui.screensold.components.focusVisibleItem
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunchedSaveable
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpgProgrammeItemList(
    modifier: Modifier = Modifier,
    epgProgrammeListProvider: () -> EpgProgrammeList = { EpgProgrammeList() },
    isLoading: Boolean = false,
    epgProgrammeReserveListProvider: () -> EpgProgrammeReserveList = { EpgProgrammeReserveList() },
    playbackLineProvider: () -> ChannelLine? = { null },
    currentPlaybackProvider: () -> EpgProgramme? = { null },
    onPlayback: (EpgProgramme) -> Unit = {},
    onLive: () -> Unit = {},
    onReserve: (EpgProgramme) -> Unit = {},
    focusOnInitialProgramme: Boolean = true,
    awaitDirection: Boolean = false,
    onUserAction: () -> Unit = {},
    focusRequestKey: Int = 0,
    matchDetailsProvider: (() -> EpgMatchDetails)? = null,
) {
    val epgProgrammeList = epgProgrammeListProvider()
    val line = playbackLineProvider()
    val now by produceState(System.currentTimeMillis(), line) {
        do {
            value = System.currentTimeMillis()
            kotlinx.coroutines.delay(5_000)
        } while (line?.catchupWindowSeconds != null)
    }
    var handledFocusRequest by remember { mutableIntStateOf(0) }
    if (epgProgrammeList.isEmpty()) {
        // Consume the request on an empty date so it cannot steal focus after a refresh.
        LaunchedEffect(focusRequestKey) { handledFocusRequest = focusRequestKey }
        // YYKM uses an empty-state view, never a fake programme with replay/reserve actions.
        val emptyFocusRequester = remember { FocusRequester() }
        Box(
            modifier = Modifier.awaitPanelDirection(awaitDirection) {
                emptyFocusRequester.saveRequestFocus().getOrDefault(false)
            }.then(modifier).fillMaxHeight().fillMaxWidth()
                .focusRequester(emptyFocusRequester)
                .ifElse(focusOnInitialProgramme, Modifier.focusOnLaunchedSaveable())
                .focusable(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                if (isLoading) EpgDisplaySchedule.LOADING_TITLE else "暂无节目单",
                Modifier.padding(vertical = 20.dp),
            )
        }
        return
    }
    val initialIndex = remember(epgProgrammeList) {
        val playbackIndex = epgProgrammeList.indexOf(currentPlaybackProvider())
        if (playbackIndex >= 0) playbackIndex
        else epgProgrammeList.indexOfFirst { it.isLive() }.coerceAtLeast(0)
    }
    val itemFocusRequesterList = remember(epgProgrammeList) {
        List(epgProgrammeList.size) { FocusRequester() }
    }
    var detailsProgramme by remember { mutableStateOf<EpgProgramme?>(null) }
    var detailsOrigin by remember { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(detailsProgramme) {
        if (detailsProgramme == null && detailsOrigin != null) {
            // Let the popup dispose its focus scope before restoring the row.
            withFrameNanos { }
            detailsOrigin?.saveRequestFocus()
            detailsOrigin = null
        }
    }

    val listState = remember(epgProgrammeList) { LazyListState(initialIndex) }
    var initiallyPositioned by remember(listState) { mutableStateOf(false) }
    val shouldFocusInitial by rememberUpdatedState(focusOnInitialProgramme)
    LaunchedEffect(listState) {
        val layout = snapshotFlow { listState.layoutInfo }.first { info ->
            info.viewportEndOffset > info.viewportStartOffset &&
                info.visibleItemsInfo.any { it.index == initialIndex }
        }
        val item = layout.visibleItemsInfo.first { it.index == initialIndex }
        val centeredOffset = (layout.viewportStartOffset + layout.viewportEndOffset - item.size) / 2f
        listState.scrollBy(item.offset - centeredOffset)
        // Position before revealing/focusing, so entry does not animate twice.
        // Date browsing only positions the list; it must keep focus in the date rail.
        withFrameNanos { }
        initiallyPositioned = true
        if (shouldFocusInitial) itemFocusRequesterList[initialIndex].saveRequestFocus()
    }
    LaunchedEffect(focusRequestKey, listState) {
        if (focusRequestKey == handledFocusRequest) return@LaunchedEffect
        handledFocusRequest = focusRequestKey

        // Only the playing channel supplies a replay. Other guides follow their own live row.
        val playback = currentPlaybackProvider()
        val targetIndex = if (playback == null) {
            epgProgrammeList.indexOfFirst { it.isLive() }
        } else {
            epgProgrammeList.indexOfFirst { it.startAt == playback.startAt && it.endAt == playback.endAt }
        }.coerceAtLeast(0)

        if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
            listState.scrollToItem(targetIndex)
            withFrameNanos { }
        }
        itemFocusRequesterList[targetIndex].saveRequestFocus()
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { _ -> onUserAction() }
    }

    Column(
        modifier = Modifier.awaitPanelDirection(awaitDirection) {
            listState.focusVisibleItem(initialIndex, itemFocusRequesterList)
        }.then(modifier).fillMaxHeight(),
    ) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides CenteredProgrammeScrollSpec) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .drawWithContent { if (initiallyPositioned) drawContent() },
                state = listState,
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    epgProgrammeList,
                    key = { _, programme -> programme.hashCode() },
                ) { index, programme ->
                    EpgProgrammeItem(
                        modifier = Modifier.focusRequester(itemFocusRequesterList[index]),
                        epgProgrammeProvider = { programme },
                        playbackLine = line,
                        now = if (line?.catchupWindowSeconds != null) now else System.currentTimeMillis(),
                        isPlaybackProvider = { currentPlaybackProvider() == programme },
                        hasReservedProvider = { epgProgrammeReserveListProvider().any { it.test(programme) } },
                        onPlayback = { onPlayback(programme) },
                        onLive = onLive,
                        onReserve = { onReserve(programme) },
                        onDetails = {
                            onUserAction()
                            detailsOrigin = itemFocusRequesterList[index]
                            detailsProgramme = programme
                        },
                        // Only the chosen initial programme may request focus. The live
                        // row must not compete with a programme currently being replayed.
                        focusOnLive = false,
                        highlightLive = currentPlaybackProvider() == null,
                    )
                }
            }
        }
        Text(
            if (matchDetailsProvider == null) "长按确认 / 触摸长按查看节目详情" else "长按确认查看节目与匹配详情",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = LocalContentColor.current.copy(alpha = 0.6f),
            maxLines = 1,
        )
    }
    EpgProgrammeDetailsPopup(
        programme = detailsProgramme,
        matchDetailsProvider = matchDetailsProvider,
        onDismissRequest = {
            detailsProgramme = null
            onUserAction()
        },
        onUserAction = onUserAction,
    )
}

@OptIn(ExperimentalFoundationApi::class)
private object CenteredProgrammeScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - (containerSize - size.coerceAtMost(containerSize)) / 2f
}

@Preview
@Composable
private fun EpgProgrammeItemListPreview() {
    MyTvTheme {
        EpgProgrammeItemList(
            epgProgrammeListProvider = { EpgProgrammeList(Epg.example(Channel.EXAMPLE).programmeList) }
        )
    }
}
