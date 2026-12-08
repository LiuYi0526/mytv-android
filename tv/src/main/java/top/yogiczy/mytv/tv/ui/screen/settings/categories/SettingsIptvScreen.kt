package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.utils.ChannelAlias
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.ui.material.Tag
import top.yogiczy.mytv.tv.ui.material.TagDefaults
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

@Composable
fun SettingsIptvScreen(
    modifier: Modifier = Modifier,
    channelGroupListProvider: () -> ChannelGroupList = { ChannelGroupList() },
    settingsViewModel: SettingsViewModel = settingsVM,
    toIptvSourceScreen: () -> Unit = {},
    toChannelGroupVisibilityScreen: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val cacheTimeOptions = remember {
        val values = (0..<24).map { it * 1000L * 60 * 60 } +
            (1..15).map { it * 1000L * 60 * 60 * 24 } +
            Long.MAX_VALUE
        values.map { ms ->
            SettingsPickerOption(
                value = ms,
                label = when (ms) {
                    0L -> "不缓存"
                    Long.MAX_VALUE -> "永久"
                    else -> ms.humanizeMs()
                },
            )
        }
    }
    val hybridModeOptions = remember {
        Configs.IptvHybridMode.entries.map { mode ->
            SettingsPickerOption(
                value = mode,
                label = mode.label,
                supportingText = when (mode) {
                    Configs.IptvHybridMode.DISABLE -> "不启用混合线路"
                    Configs.IptvHybridMode.IPTV_FIRST -> "优先尝试播放订阅源中线路，若所有订阅源线路不可用，则尝试混合线路"
                    Configs.IptvHybridMode.HYBRID_FIRST -> "优先尝试播放混合线路，若混合线路不可用，则播放订阅源中线路"
                },
            )
        }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 订阅源") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            val currentIptvSource = settingsViewModel.iptvSourceCurrent

            SettingsListItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                headlineContent = "订阅源",
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (currentIptvSource.url.isNotBlank()) Tag(
                            if (currentIptvSource.isLocal) "本地" else "远程",
                            colors = TagDefaults.colors(
                                containerColor = LocalContentColor.current.copy(0.1f)
                            ),
                        )
                        Text(if (currentIptvSource.url.isBlank()) "尚未添加订阅源" else currentIptvSource.name)
                    }
                },
                onSelect = toIptvSourceScreen,
                link = true,
            )
        }

        item {
            val cacheTime = settingsViewModel.iptvSourceCacheTime

            SettingsOptionPickerItem(
                title = "订阅源缓存时间",
                valueText = when (cacheTime) {
                    0L -> "不缓存"
                    Long.MAX_VALUE -> "永久"
                    else -> cacheTime.humanizeMs()
                },
                options = cacheTimeOptions,
                isSelected = { it == cacheTime },
                onSelected = { settingsViewModel.iptvSourceCacheTime = it },
            )
        }

        item {
            val allCount = channelGroupListProvider().size
            val hiddenCount = settingsViewModel.iptvChannelGroupHiddenList.size

            SettingsListItem(
                headlineContent = "频道分组管理",
                trailingContent = {
                    if (hiddenCount == 0) {
                        Text("共${allCount}个分组")
                    } else {
                        Text("共${allCount}个分组，已隐藏${hiddenCount}个分组")
                    }
                },
                onSelect = toChannelGroupVisibilityScreen,
                link = true,
            )
        }

        item {
            val alias = ChannelAlias.aliasMap

            SettingsListItem(
                headlineContent = "频道别名",
                trailingContent = {
                    Text("共${alias.size}个频道，${alias.values.sumOf { it.size }}个别名")
                },
                remoteConfig = true,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "相似频道合并",
                supportingContent = "相同频道别名将进行合并",
                trailingContent = {
                    Switch(settingsViewModel.iptvSimilarChannelMerge, null)
                },
                onSelect = {
                    settingsViewModel.iptvSimilarChannelMerge =
                        !settingsViewModel.iptvSimilarChannelMerge
                },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "频道图标提供",
                trailingContent = settingsViewModel.iptvChannelLogoProvider,
                remoteConfig = true,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "频道图标覆盖",
                supportingContent = "使用频道图标提供覆盖订阅源中定义的频道图标",
                trailingContent = {
                    Switch(settingsViewModel.iptvChannelLogoOverride, null)
                },
                onSelect = {
                    settingsViewModel.iptvChannelLogoOverride =
                        !settingsViewModel.iptvChannelLogoOverride
                },
            )
        }

        item {
            val hybridMode = settingsViewModel.iptvHybridMode

            SettingsOptionPickerItem(
                title = "混合模式",
                valueText = hybridMode.label,
                options = hybridModeOptions,
                isSelected = { it == hybridMode },
                columns = GridCells.Fixed(1),
                onSelected = { settingsViewModel.iptvHybridMode = it },
            )
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsIptvScreenPreview() {
    MyTvTheme {
        SettingsIptvScreen()
    }
}
