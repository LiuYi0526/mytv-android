package top.yogiczy.mytv.tv.ui.screen.settings.categories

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
import androidx.compose.ui.tooling.preview.Preview
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.util.utils.compareVersion
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.screen.components.QrcodePopup
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme

@Composable
fun SettingsAboutScreen(
    modifier: Modifier = Modifier,
    latestVersionProvider: () -> String = { "" },
    toUpdateScreen: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val popupManager = LocalPopupManager.current

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 关于") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            SettingsListItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                headlineContent = "应用标识",
                trailingContent = listOf(
                    BuildConfig.APPLICATION_ID,
                    BuildConfig.FLAVOR,
                    BuildConfig.BUILD_TYPE,
                    "${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE})",
                ).joinToString("_"),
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
                headlineContent = "设备名称",
                trailingContent = Globals.deviceName,
            )
        }

        item {
            var visible by remember { mutableStateOf(false) }
            val rowFocus = remember { FocusRequester() }

            SettingsListItem(
                modifier = Modifier.focusRequester(rowFocus),
                headlineContent = "设备ID",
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
            SettingsListItem(
                headlineContent = "项目来源",
                supportingContent = "基于天光云影 3.3.10 开发，保留原作者及第三方开源许可。",
            )
        }

        item {
            val currentVersion = BuildConfig.VERSION_NAME
            val latestVersion = latestVersionProvider().ifBlank { currentVersion }
            val statusText = if (latestVersion.compareVersion(currentVersion) > 0) {
                "新版本: $latestVersion"
            } else {
                "无更新"
            }

            SettingsListItem(
                headlineContent = "检查更新",
                trailingContent = statusText,
                link = true,
                onSelect = toUpdateScreen,
            )
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsAboutScreenPreview() {
    MyTvTheme {
        SettingsAboutScreen(latestVersionProvider = { "9.0.0" })
    }
}
