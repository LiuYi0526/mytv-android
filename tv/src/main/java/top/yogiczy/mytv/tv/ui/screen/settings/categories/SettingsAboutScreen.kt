package top.yogiczy.mytv.tv.ui.screen.settings.categories

import android.os.Build
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.tv.material3.Button
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.util.utils.compareVersion
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.screen.components.QrcodePopup
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents

@Composable
fun SettingsAboutScreen(
    modifier: Modifier = Modifier,
    latestVersionProvider: () -> String = { "" },
    settingsViewModel: SettingsViewModel = settingsVM,
    toUpdateScreen: () -> Unit = {},
    toUpdateHistory: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val popupManager = LocalPopupManager.current

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 关于") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            val latestVersion = latestVersionProvider()
            val statusText = when {
                latestVersion.isBlank() || latestVersion == "0.0.0" -> ""
                latestVersion.compareVersion(BuildConfig.VERSION_NAME) > 0 -> "新版本 $latestVersion"
                else -> "已是最新版本"
            }
            SettingsListItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                headlineContent = "检查更新",
                trailingContent = statusText,
                onSelect = toUpdateScreen,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "更新日志",
                link = true,
                onSelect = toUpdateHistory,
            )
        }

        item {
            val selected = settingsViewModel.updateGitHubSource
            val latencies = settingsViewModel.updateSourceLatencies
            val testing = settingsViewModel.testingUpdateSources
            SettingsOptionPickerItem(
                title = "GitHub 镜像源",
                supportingContent = "可测试更新清单的读取耗时。",
                valueText = selected.label,
                options = GitHubUpdateSource.entries.map { source ->
                    val status = when {
                        source == GitHubUpdateSource.AUTO -> null
                        source in latencies -> latencies[source]?.let { "$it ms" } ?: "不可用"
                        testing -> "测速中…"
                        else -> null
                    }
                    SettingsPickerOption(
                        source,
                        source.label,
                        listOfNotNull(status, "仅更新清单".takeIf { source.manifestOnly })
                            .joinToString(" · ").ifEmpty { null },
                    )
                },
                isSelected = { it == selected },
                columns = GridCells.Fixed(2),
                headerAction = {
                    val onTest = settingsViewModel::testUpdateSources
                    Button(onClick = onTest, modifier = Modifier.handleKeyEvents(onSelect = onTest)) {
                        Text(if (testing) "测速中" else "测速")
                    }
                },
                onSelected = settingsViewModel::selectUpdateGitHubSource,
            )
        }

        item {
            val channel = settingsViewModel.updateChannel
            val channelOptions = remember {
                listOf(
                    SettingsPickerOption("stable", "稳定版", "经过完整验证的正式发布版本"),
                    SettingsPickerOption("beta", "测试版", "主分支每次提交后自动构建的预览版本"),
                )
            }
            SettingsOptionPickerItem(
                title = "更新通道",
                supportingContent = if (channel == "beta") "接收主分支最新自动构建的测试版更新"
                else "仅接收正式发布的稳定版本更新",
                valueText = if (channel == "beta") "测试版" else "稳定版",
                options = channelOptions,
                isSelected = { it == channel },
                columns = GridCells.Fixed(2),
                onSelected = { settingsViewModel.updateChannel = it },
            )
        }

        item {
            val forceRemind = settingsViewModel.updateForceRemind
            SettingsListItem(
                headlineContent = "更新强提醒",
                supportingContent = if (forceRemind) "检测到新版本时会弹窗提醒"
                else "检测到新版本时仅消息提示",
                trailingContent = { Switch(forceRemind, null) },
                onSelect = { settingsViewModel.updateForceRemind = !forceRemind },
            )
        }

        item {
            val appIdentity = listOf(
                BuildConfig.APPLICATION_ID,
                BuildConfig.FLAVOR,
                BuildConfig.BUILD_TYPE,
                "${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})",
            ).joinToString("_")
            SettingsListItem(
                headlineContent = "应用标识",
                trailingContent = {
                    Text(
                        text = appIdentity,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "设备名称",
                trailingContent = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            )
        }

        item {
            val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "未知"
            SettingsListItem(
                headlineContent = "设备信息",
                trailingContent = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, ABI $primaryAbi)",
            )
        }

        item {
            var visible by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }

            SettingsListItem(
                modifier = Modifier.focusRequester(rowFocus),
                headlineContent = "设备标识",
                trailingContent = Globals.deviceId,
                trailingIcon = Icons.AutoMirrored.Default.OpenInNew,
                onSelect = {
                    popupManager.push(rowFocus, emitter = true)
                    visible = true
                },
            )

            QrcodePopup(
                visibleProvider = { visible },
                onDismissRequest = { visible = false },
                text = Globals.deviceId,
            )
        }

        item {
            var visible by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }

            SettingsListItem(
                modifier = Modifier.focusRequester(rowFocus),
                headlineContent = "代码仓库",
                trailingContent = Constants.APP_REPO,
                trailingIcon = Icons.AutoMirrored.Default.OpenInNew,
                onSelect = {
                    popupManager.push(rowFocus, emitter = true)
                    visible = true
                },
            )

            QrcodePopup(
                visibleProvider = { visible },
                onDismissRequest = { visible = false },
                text = Constants.APP_REPO,
                description = "扫码前往代码仓库",
            )
        }

        item {
            var visible by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }

            SettingsListItem(
                modifier = Modifier.focusRequester(rowFocus),
                headlineContent = "问题反馈",
                trailingContent = Constants.APP_ISSUES,
                trailingIcon = Icons.AutoMirrored.Default.OpenInNew,
                onSelect = {
                    popupManager.push(rowFocus, emitter = true)
                    visible = true
                },
            )

            QrcodePopup(
                visibleProvider = { visible },
                onDismissRequest = { visible = false },
                text = Constants.APP_ISSUES,
            )
        }

        item {
            SettingsListItem(
                headlineContent = "项目来源",
                supportingContent = "基于天光云影 3.3.10 开发，保留原作者及第三方开源许可。",
            )
        }

    }
}

private val GitHubUpdateSource.label: String
    get() = when (this) {
        GitHubUpdateSource.DIRECT -> "GitHub 直连"
        GitHubUpdateSource.AUTO -> "直连失败后用镜像"
        else -> host
    }

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsAboutScreenPreview() {
    MyTvTheme {
        SettingsAboutScreen(latestVersionProvider = { "9.0.0" })
    }
}
