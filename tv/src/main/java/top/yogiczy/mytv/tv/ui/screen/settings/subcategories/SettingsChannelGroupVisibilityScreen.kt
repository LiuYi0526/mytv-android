package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.tv.ui.material.PaddedLazyVerticalGrid
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsRightPaneEnterRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSplitRightHeader
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.ifElse
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
fun SettingsChannelGroupVisibilityScreen(
    modifier: Modifier = Modifier,
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    channelGroupNameHiddenListProvider: () -> List<String> = { listOf() },
    onChannelGroupNameHiddenListChange: (List<String>) -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val childPadding = rememberChildPadding()
    val inSplitPane = LocalSettingsSplitPane.current
    val enterRegistrar = LocalSettingsRightPaneEnterRegistrar.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current
    val groups = channelGroupListProvider()
    val firstFocusRequester = remember { FocusRequester() }

    val gridContent: LazyGridScope.() -> Unit = {
        itemsIndexed(groups, key = { index, group -> "$index:${group.name}" }) { index, group ->
            ChannelGroupVisibilityItem(
                modifier = Modifier.ifElse(index == 0, Modifier.focusRequester(firstFocusRequester)),
                inSplitPane = inSplitPane,
                channelGroupProvider = { group },
                visibilityProvider = {
                    !channelGroupNameHiddenListProvider().contains(group.name)
                },
                onVisibilityToggle = {
                    if (channelGroupNameHiddenListProvider().contains(group.name)) {
                        onChannelGroupNameHiddenListChange(
                            channelGroupNameHiddenListProvider() - group.name
                        )
                    } else {
                        onChannelGroupNameHiddenListChange(
                            channelGroupNameHiddenListProvider() + group.name
                        )
                    }
                },
            )
        }
    }

    if (inSplitPane) {
        val focusOptimize = settingsVM.uiFocusOptimize
        SideEffect {
            enterRegistrar?.invoke { firstFocusRequester.saveRequestFocus() }
            subPageBackRegistrar?.invoke(onBackPressed)
        }
        DisposableEffect(enterRegistrar, subPageBackRegistrar) {
            onDispose {
                enterRegistrar?.invoke(null)
                subPageBackRegistrar?.invoke(null)
            }
        }
        LaunchedEffect(groups.isEmpty(), focusOptimize) {
            if (focusOptimize && groups.isNotEmpty()) {
                firstFocusRequester.saveRequestFocus()
            }
        }
        BackHandler(onBack = onBackPressed)

        Column(modifier = modifier.fillMaxSize()) {
            SettingsSplitRightHeader(title = "订阅源 / 频道分组管理")
            if (groups.isEmpty()) {
                Text(
                    "当前订阅源暂无频道分组",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                )
            } else {
                PaddedLazyVerticalGrid(
                    modifier = Modifier.weight(1f),
                    columns = GridCells.Fixed(3),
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
        }
        return
    }

    AppScreen(
        modifier = modifier.padding(top = 10.dp),
        header = { Text("设置 / 订阅源 / 频道分组管理") },
        canBack = true,
        onBackPressed = onBackPressed,
    ) {
        PaddedLazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = childPadding.copy(top = 10.dp).paddingValues,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = gridContent,
        )
    }
}

@Composable
private fun ChannelGroupVisibilityItem(
    modifier: Modifier = Modifier,
    inSplitPane: Boolean = false,
    channelGroupProvider: () -> ChannelGroup = { ChannelGroup() },
    visibilityProvider: () -> Boolean = { false },
    onVisibilityToggle: () -> Unit = {},
) {
    val group = channelGroupProvider()
    val visibility = visibilityProvider()

    var isFocused by remember { mutableStateOf(false) }

    ListItem(
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .handleKeyEvents(onSelect = onVisibilityToggle),
        headlineContent = {
            Text(
                group.name,
                maxLines = 1,
                modifier = Modifier.ifElse(isFocused, Modifier.basicMarquee()),
            )
        },
        supportingContent = { Text("共${group.channelList.size}个频道") },
        trailingContent = {
            if (!visibility) {
                Icon(
                    Icons.Default.VisibilityOff,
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

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsChannelGroupVisibilityScreenPreview() {
    MyTvTheme {
        SettingsChannelGroupVisibilityScreen(
            channelGroupListProvider = { ChannelGroupList.EXAMPLE },
            channelGroupNameHiddenListProvider = { listOf(ChannelGroupList.EXAMPLE.first().name) },
        )
    }
}
