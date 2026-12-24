package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsHeadersItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsUserAgentItem
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

@Composable
fun SettingsNetworkScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    onBackPressed: () -> Unit = {},
) {
    val timeoutOptions = remember {
        listOf(3, 5, 10, 15, 20, 25, 30, 60).map { sec ->
            val ms = sec.toLong() * 1000
            SettingsPickerOption(value = ms, label = ms.humanizeMs())
        }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 网络") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            val currentTimeout = settingsViewModel.videoPlayerLoadTimeout
            SettingsOptionPickerItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                title = "加载超时",
                supportingContent = "影响超时换源、断线重连",
                valueText = currentTimeout.humanizeMs(),
                options = timeoutOptions,
                isSelected = { it == currentTimeout },
                onSelected = { settingsViewModel.videoPlayerLoadTimeout = it },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "线路测速",
                supportingContent = "打开线路列表时自动探测各线路的响应延迟。",
                trailingContent = { Switch(settingsViewModel.videoPlayerLineProbeEnabled, null) },
                onSelect = {
                    settingsViewModel.videoPlayerLineProbeEnabled = !settingsViewModel.videoPlayerLineProbeEnabled
                },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "RTSP 强制 TCP",
                supportingContent = "Media3 内核：关闭时优先使用 UDP，无数据时尝试 TCP；下次播放生效。",
                trailingContent = { Switch(settingsViewModel.videoPlayerRtspTcp, null) },
                onSelect = { settingsViewModel.videoPlayerRtspTcp = !settingsViewModel.videoPlayerRtspTcp },
            )
        }

        item {
            SettingsUserAgentItem(
                value = settingsViewModel.videoPlayerUserAgent,
                onChange = { settingsViewModel.videoPlayerUserAgent = it },
            )
        }

        item {
            SettingsHeadersItem(
                value = settingsViewModel.videoPlayerHeaders,
                onChange = { settingsViewModel.videoPlayerHeaders = it },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "订阅源请求次数",
                supportingContent = "每次刷新仅请求一次，失败时继续使用已有缓存",
                trailingContent = "1",
                locK = true,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "节目单请求重试次数",
                supportingContent = "影响节目单数据获取",
                trailingContent = Constants.NETWORK_RETRY_COUNT.toString(),
                locK = true,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "节目单请求重试间隔时间",
                supportingContent = "影响节目单数据获取",
                trailingContent = Constants.NETWORK_RETRY_INTERVAL.humanizeMs(),
                locK = true,
            )
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsNetworkScreenPreview() {
    MyTvTheme {
        SettingsNetworkScreen()
    }
}
