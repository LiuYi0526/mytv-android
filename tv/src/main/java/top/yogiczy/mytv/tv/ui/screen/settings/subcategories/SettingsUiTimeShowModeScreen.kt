package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.tv.ui.material.PaddedLazyVerticalGrid
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSplitRightHeader
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
fun SettingsUiTimeShowModeScreen(
    modifier: Modifier = Modifier,
    timeShowModeProvider: () -> Configs.UiTimeShowMode = { Configs.UiTimeShowMode.HIDDEN },
    onTimeShowModeChanged: (Configs.UiTimeShowMode) -> Unit = {},
    showSeconds: Boolean = true,
    onShowSecondsChanged: (Boolean) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val currentTimeShowMode = timeShowModeProvider()
    val timeShowRangeSeconds = Constants.UI_TIME_SCREEN_SHOW_DURATION / 1000
    val childPadding = rememberChildPadding()
    val inSplitPane = LocalSettingsSplitPane.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current
    val entryFocusRequester = remember { FocusRequester() }
    val modes = Configs.UiTimeShowMode.entries
    val initialFocusIndex = modes.indexOf(currentTimeShowMode).coerceAtLeast(0)

    val gridContent: LazyGridScope.() -> Unit = {
        itemsIndexed(modes, key = { _, mode -> mode.name }) { index, mode ->
            ListItem(
                modifier = Modifier
                    .ifElse(index == initialFocusIndex, Modifier.focusRequester(entryFocusRequester))
                    .handleKeyEvents(onSelect = { onTimeShowModeChanged(mode) }),
                headlineContent = { Text(mode.label) },
                supportingContent = {
                    Text(
                        when (mode) {
                            Configs.UiTimeShowMode.HIDDEN -> "不显示时间"
                            Configs.UiTimeShowMode.ALWAYS -> "总是显示时间"
                            Configs.UiTimeShowMode.EVERY_HOUR -> "整点前后${timeShowRangeSeconds}s显示时间"
                            Configs.UiTimeShowMode.HALF_HOUR -> "半点前后${timeShowRangeSeconds}s显示时间"
                        }
                    )
                },
                trailingContent = {
                    if (currentTimeShowMode == mode) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                        )
                    }
                },
                shape = ListItemDefaults.shape(shape = RoundedCornerShape(12.dp)),
                scale = ListItemDefaults.scale(focusedScale = if (inSplitPane) 1.01f else 1.02f),
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.onSurface.copy(if (inSplitPane) 0.06f else 0.1f),
                    focusedContainerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    focusedContentColor = MaterialTheme.colorScheme.surface,
                ),
                selected = false,
                onClick = {},
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SettingsListItem(
                headlineContent = "显示秒",
                supportingContent = if (showSeconds) "12:34:56" else "12:34",
                trailingContent = { Switch(checked = showSeconds, onCheckedChange = null) },
                onSelect = { onShowSecondsChanged(!showSeconds) },
            )
        }
    }

    if (inSplitPane) {
        val focusOptimize = settingsVM.uiFocusOptimize
        SideEffect {
            enterRegistrar?.invoke { entryFocusRequester.saveRequestFocus() }
            subPageBackRegistrar?.invoke(onBackPressed)
        }
        DisposableEffect(enterRegistrar, subPageBackRegistrar) {
            onDispose {
                enterRegistrar?.invoke(null)
                subPageBackRegistrar?.invoke(null)
            }
        }
        LaunchedEffect(focusOptimize) {
            if (focusOptimize) {
                entryFocusRequester.saveRequestFocus()
            }
        }
        BackHandler(onBack = onBackPressed)

        Column(modifier = modifier.fillMaxSize()) {
            SettingsSplitRightHeader(title = "界面 / 时间显示")
            PaddedLazyVerticalGrid(
                modifier = Modifier.weight(1f),
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(
                    start = 8.dp,
                    top = 6.dp,
                    end = childPadding.end,
                    bottom = childPadding.bottom,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = gridContent,
            )
        }
        return
    }

    AppScreen(
        modifier = modifier.padding(top = 1.dp),
        header = { Text("设置 / 界面 / 时间显示") },
        canBack = true,
        onBackPressed = onBackPressed,
    ) {
        PaddedLazyVerticalGrid(
            modifier = Modifier,
            columns = GridCells.Fixed(4),
            contentPadding = childPadding.copy(top = 10.dp).paddingValues,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = gridContent,
        )
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsUiTimeShowModeScreenPreview() {
    MyTvTheme {
        SettingsUiTimeShowModeScreen()
    }
}
