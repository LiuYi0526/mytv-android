package top.yogiczy.mytv.tv.ui.screen.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.FocusReturnScope
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveFocusRestorer
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

internal val LocalSettingsSplitPane = compositionLocalOf { false }
internal val LocalSettingsCategoryTitle = compositionLocalOf<String?> { null }
internal val LocalSettingsAutoRestoreOnEntry = compositionLocalOf { false }
internal val LocalSettingsRightPaneEnterRegistrar = compositionLocalOf<(((() -> Unit)?) -> Unit)?> { null }
internal val LocalSettingsSubPageBackRegistrar = compositionLocalOf<(((() -> Unit)?) -> Unit)?> { null }

@Composable
internal fun SettingsSplitRightHeader(
    title: String? = null,
    headerFallback: (@Composable () -> Unit)? = null,
    headerExtra: (@Composable () -> Unit)? = null,
) {
    val childPadding = rememberChildPadding()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = childPadding.end, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.titleLarge,
            ) {
                if (title != null) {
                    Text(title, maxLines = 1)
                } else {
                    headerFallback?.invoke()
                }
            }
        }
        headerExtra?.invoke()
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsCategoryScreen(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    headerExtra: @Composable (() -> Unit)? = null,
    onBackPressed: () -> Unit = {},
    content: LazyListScope.(FocusRequester) -> Unit,
) {
    val childPadding = rememberChildPadding()
    val inSplitPane = LocalSettingsSplitPane.current
    val categoryTitle = LocalSettingsCategoryTitle.current
    val autoRestoreOnEntry = LocalSettingsAutoRestoreOnEntry.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current

    if (inSplitPane) {
        FocusReturnScope(autoRestoreOnEntry = autoRestoreOnEntry) { focus ->
            val firstItemFocusRequester = remember { FocusRequester() }
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val focusOptimize = settingsVM.uiFocusOptimize

            SideEffect {
                enterRegistrar?.invoke {
                    if (focusOptimize && focus.requestSavedFocus()) return@invoke
                    if (firstItemFocusRequester.saveRequestFocus().getOrDefault(false)) return@invoke
                    scope.launch {
                        listState.scrollToItem(0)
                        withFrameNanos { }
                        firstItemFocusRequester.saveRequestFocus()
                    }
                }
            }
            DisposableEffect(enterRegistrar) {
                onDispose {
                    enterRegistrar?.invoke(null)
                }
            }

            Column(modifier = modifier.fillMaxSize()) {
                SettingsSplitRightHeader(
                    title = categoryTitle,
                    headerFallback = header,
                    headerExtra = headerExtra,
                )

                PaddedLazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .ifElse(
                            settingsVM.uiFocusOptimize && !focus.restoring,
                            Modifier.saveFocusRestorer {
                                if (listState.firstVisibleItemIndex == 0) firstItemFocusRequester
                                else FocusRequester.Default
                            },
                        ),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 4.dp,
                        top = 4.dp,
                        end = childPadding.end,
                        bottom = childPadding.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    content(firstItemFocusRequester)
                }
            }
        }
        return
    }

    FocusReturnScope { focus ->
        AppScreen(
            modifier = modifier
                .padding(top = 10.dp)
                .then(if (focus.target.isEmpty()) Modifier.focusOnLaunched() else Modifier),
            header = header,
            headerExtra = headerExtra,
            canBack = true,
            onBackPressed = onBackPressed,
        ) {
            val firstItemFocusRequester = remember { FocusRequester() }
            val listState = rememberLazyListState()

            PaddedLazyColumn(
                modifier = Modifier.ifElse(
                    settingsVM.uiFocusOptimize && !focus.restoring,
                    Modifier.saveFocusRestorer {
                        if (listState.firstVisibleItemIndex == 0) firstItemFocusRequester
                        else FocusRequester.Default
                    },
                ),
                state = listState,
                contentPadding = childPadding.copy(top = 10.dp).paddingValues,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                content(firstItemFocusRequester)
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsCategoryScreenPreview() {
    MyTvTheme {
        SettingsCategoryScreen {}
    }
}
