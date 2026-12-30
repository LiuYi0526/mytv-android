package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.runtime.staticCompositionLocalOf
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ScrollBarAdapter
import top.yukonga.miuix.kmp.basic.ScrollBarDefaults
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalMobileScrollEndHaptic = staticCompositionLocalOf { false }

/** Pair with overscrollEffect = null so only Miuix handles the rebound. */
@Composable
internal fun Modifier.mobileOverScroll(): Modifier =
    then(if (LocalMobileScrollEndHaptic.current) Modifier.scrollEndHaptic() else Modifier)
        .overScrollVertical()

/** Attach to the viewport, before verticalScroll. Insets exclude overlapping bars from the track. */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
internal fun Modifier.mobileScrollBar(
    state: ScrollableState,
    bottomInset: Dp = 0.dp,
    topInset: Dp = 0.dp,
    interactive: Boolean = true,
): Modifier = verticalScrollBar(
    adapter = rememberCurrentScrollBarAdapter(state),
    trackPadding = PaddingValues(top = topInset + 4.dp, bottom = bottomInset + 4.dp),
    colors = ScrollBarDefaults.scrollBarColors(thumbColor = MiuixTheme.colorScheme.onSurface.copy(alpha = .4f)),
    interactive = interactive,
)

// Miuix 0.9.5-rc06 keeps the original adapter when it reuses a scrollbar node.
// Follow the active group/filter for both drawing and thumb drags without recreating the list.
@OptIn(ExperimentalScrollBarApi::class)
@Composable
private fun rememberCurrentScrollBarAdapter(state: ScrollableState): ScrollBarAdapter {
    val current by rememberUpdatedState(rememberScrollBarAdapter(state))
    return remember {
        object : ScrollBarAdapter {
            override val scrollOffset get() = current.scrollOffset
            override val contentSize get() = current.contentSize
            override val viewportSize get() = current.viewportSize
            override suspend fun scrollTo(scrollOffset: Double) = current.scrollTo(scrollOffset)
        }
    }
}

@Composable
internal fun Modifier.mobileSheetScrollBar(
    state: ScrollableState,
    headerPadding: PaddingValues,
    interactive: Boolean = true,
): Modifier {
    val insets = mobileSheetContentPadding(headerPadding, extraBottom = 0.dp)
    return mobileScrollBar(
        state = state,
        topInset = insets.calculateTopPadding(),
        bottomInset = insets.calculateBottomPadding(),
        interactive = interactive,
    )
}

@Composable
internal fun Modifier.mobileSheetScroll(state: ScrollState, headerPadding: PaddingValues): Modifier =
    mobileSheetScrollBar(state, headerPadding, interactive = false)
        .mobileOverScroll().verticalScroll(state, overscrollEffect = null)
        .mobileSheetScrollPadding(headerPadding)

@Composable
internal fun Modifier.mobileReadingScroll(): Modifier {
    val state = rememberScrollState()
    return mobileScrollBar(state, interactive = false)
        .mobileOverScroll().verticalScroll(state, overscrollEffect = null).padding(end = 8.dp)
}
