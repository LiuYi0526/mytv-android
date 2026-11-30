package top.yogiczy.mytv.tv.ui.screen.channels.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.tv.ui.material.LazyRow
import top.yogiczy.mytv.tv.ui.material.itemsIndexed
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.ifElse

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ChannelsChannelGroupList(
    modifier: Modifier = Modifier,
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    currentChannelGroupProvider: () -> ChannelGroup = { ChannelGroup() },
    selectOnFocus: Boolean = false,
    focusSelectedOnEntry: Boolean = false,
    state: LazyListState = rememberLazyListState(),
    selectedGroupFocusRequester: FocusRequester? = null,
    onChannelGroupSelected: (ChannelGroup) -> Unit = {},
) {
    val channelGroupList = channelGroupListProvider()
    val currentChannelGroup = currentChannelGroupProvider()
    val childPadding = rememberChildPadding()

    if (channelGroupList.size <= 1) return

    var isBrowsingHorizontally by remember { mutableStateOf(false) }
    var horizontalFocusIndex by remember { mutableIntStateOf(-1) }
    val defaultScrollSpec = LocalBringIntoViewSpec.current
    val groupScrollSpec = remember(defaultScrollSpec) {
        object : BringIntoViewSpec by defaultScrollSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                // Horizontal navigation scrolls by index. Returning to a visible group keeps its position.
                if (horizontalFocusIndex >= 0 || (offset < containerSize && offset + size > 0f)) return 0f
                return defaultScrollSpec.calculateScrollDistance(offset, size, containerSize)
            }
        }
    }

    LaunchedEffect(state, horizontalFocusIndex) {
        val index = horizontalFocusIndex
        if (index !in channelGroupList.indices) return@LaunchedEffect

        // Group chips have different widths. Put the preceding chip at the start of the row.
        state.animateScrollToItem((index - 1).coerceAtLeast(0))
        val layout = state.layoutInfo
        val focusedItem = layout.visibleItemsInfo.firstOrNull { it.index == index }
        if (focusedItem == null) {
            state.scrollToItem(index)
        } else {
            val overflow = focusedItem.offset + focusedItem.size -
                (layout.viewportEndOffset - layout.afterContentPadding)
            if (overflow > 0) state.animateScrollBy(overflow.toFloat())
        }
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides groupScrollSpec) {
            LazyRow(
                modifier = Modifier
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            isBrowsingHorizontally = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                        }
                        false
                    }
                    .onFocusChanged {
                        if (!it.hasFocus) {
                            isBrowsingHorizontally = false
                            horizontalFocusIndex = -1
                        }
                    },
                state = state,
                contentPadding = PaddingValues(start = childPadding.start, end = childPadding.end),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                preservePaddingOnFocus = true,
                // An explicit request for the selected group takes precedence over the row's focus history.
                restoreFocus = selectedGroupFocusRequester == null,
            ) { runtime ->
                itemsIndexed(channelGroupList, runtime) { itemModifier, index, channelGroup ->
                    val isSelected = channelGroup == currentChannelGroup
                    ChannelsChannelGroupItem(
                        modifier = itemModifier
                            .onFocusChanged {
                                if (it.isFocused && isBrowsingHorizontally) horizontalFocusIndex = index
                            }
                            .then(
                                if (isSelected && selectedGroupFocusRequester != null)
                                    Modifier.focusRequester(selectedGroupFocusRequester)
                                else Modifier
                            )
                            .ifElse(isSelected && focusSelectedOnEntry, Modifier.focusOnLaunched()),
                        channelGroupProvider = { channelGroup },
                        isSelectedProvider = { isSelected },
                        selectOnFocus = selectOnFocus,
                        onChannelGroupSelected = { onChannelGroupSelected(channelGroup) },
                    )
                }
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun ChannelsChannelGroupListPreview() {
    MyTvTheme {
        ChannelsChannelGroupList(channelGroupListProvider = { ChannelGroupList.EXAMPLE },
            currentChannelGroupProvider = { ChannelGroupList.EXAMPLE.first() })
    }
}
