package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.repositories.epg.EpgHistoryRetention
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

@Composable
fun SettingsEpgScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    toEpgSourceScreen: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val thresholdOptions = remember {
        (0..<13).map { hour ->
            SettingsPickerOption(value = hour, label = "${hour}:00")
        }
    }
    val historyOptions = remember {
        EpgHistoryRetention.DAYS.map { SettingsPickerOption(value = it, label = historyDaysLabel(it)) }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 节目单") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            SettingsListItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                headlineContent = "节目单启用",
                supportingContent = "首次加载时可能会较为缓慢",
                trailingContent = { Switch(settingsViewModel.epgEnable, null) },
                onSelect = { settingsViewModel.epgEnable = !settingsViewModel.epgEnable },
            )
        }

        item {
            val currentEpgSource = settingsViewModel.epgSourceCurrent

            SettingsListItem(
                headlineContent = "节目单管理",
                supportingContent = "添加、编辑节目单或设置默认节目单；订阅源可单独选择",
                trailingContent = { Text("默认：${currentEpgSource.name.ifBlank { "未设置" }}") },
                onSelect = toEpgSourceScreen,
                link = true,
            )
        }

        item {
            val epgRefreshTimeThreshold = settingsViewModel.epgRefreshTimeThreshold

            SettingsOptionPickerItem(
                title = "刷新时间阈值",
                supportingContent = "支持条件请求的来源在每次冷启动时检查，其余每天 ${epgRefreshTimeThreshold}:00 后检查",
                valueText = "${epgRefreshTimeThreshold}:00",
                options = thresholdOptions,
                isSelected = { it == epgRefreshTimeThreshold },
                onSelected = { settingsViewModel.epgRefreshTimeThreshold = it },
            )
        }

        item {
            val pastDays = settingsViewModel.epgPastDays
            SettingsOptionPickerItem(
                title = "保存往期节目单天数",
                supportingContent = "保留已获取的历史节目单，方便查找和回看。",
                valueText = historyDaysLabel(pastDays),
                options = historyOptions,
                isSelected = { it == pastDays },
                onSelected = { settingsViewModel.epgPastDays = it },
            )
        }
    }
}

private fun historyDaysLabel(days: Int) = if (days == 0) "仅今天" else "$days 天"

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsEpgScreenPreview() {
    MyTvTheme {
        SettingsEpgScreen()
    }
}
