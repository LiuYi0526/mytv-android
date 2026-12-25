package top.yogiczy.mytv.tv.ui.screen.settings.categories

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.utils.UiLayoutMode
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.PaddedLazyColumn
import top.yogiczy.mytv.tv.ui.material.SimplePopup
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackLabelKind
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus
import java.text.DecimalFormat
import kotlin.math.abs

@Composable
fun SettingsUiScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    toUiThemeScreen: () -> Unit = {},
    toUiTimeShowModeScreen: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val autoCloseOptions = remember {
        (listOf(5, 10, 15, 20, 25, 30).map { it.toLong() * 1000 } + Long.MAX_VALUE).map { ms ->
            SettingsPickerOption(
                value = ms,
                label = if (ms == Long.MAX_VALUE) "不关闭" else ms.humanizeMs(),
            )
        }
    }
    val densityScaleOptions = remember {
        val format = DecimalFormat("#.#")
        (listOf(0f) + (5..20).map { it * 0.1f }).map { ratio ->
            SettingsPickerOption(
                value = ratio,
                label = if (ratio == 0f) "自适应" else "×${format.format(ratio)}",
            )
        }
    }
    val fontScaleOptions = remember {
        val format = DecimalFormat("#.#")
        (5..20).map { it * 0.1f }.map { ratio ->
            SettingsPickerOption(
                value = ratio,
                label = "×${format.format(ratio)}",
            )
        }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 界面") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        val showLayoutMode = Build.VERSION.SDK_INT >= UiLayoutMode.MIN_MIUIX_SDK_INT
        if (showLayoutMode) {
            item {
                val layoutMode = settingsViewModel.uiLayoutMode

                SettingsListItem(
                    modifier = Modifier.focusRequester(firstItemFocusRequester),
                    headlineContent = "界面模式",
                    supportingContent = "自动识别电视／手机，或固定使用横屏电视／竖屏手机界面",
                    trailingContent = layoutMode.label,
                    onSelect = {
                        settingsViewModel.uiLayoutMode = layoutMode.next()
                    },
                )
            }
        }

        item {
            val currentThemeName = settingsViewModel.themeAppCurrent?.name ?: "默认"

            SettingsListItem(
                modifier = if (!showLayoutMode) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                headlineContent = "应用主题",
                trailingContent = { Text(currentThemeName) },
                onSelect = toUiThemeScreen,
                link = true,
            )
        }

        item {
            val showProgress = settingsViewModel.uiShowEpgProgrammeProgress

            SettingsListItem(
                headlineContent = "节目进度",
                supportingContent = "在频道底部显示当前节目进度条",
                trailingContent = { Switch(showProgress, null) },
                onSelect = {
                    settingsViewModel.uiShowEpgProgrammeProgress = !showProgress
                },
            )
        }

        item {
            val showProgress = settingsViewModel.uiShowEpgProgrammePermanentProgress

            SettingsListItem(
                headlineContent = "常驻节目进度",
                supportingContent = "在播放器底部显示当前节目进度条",
                trailingContent = {
                    Switch(showProgress, null)
                },
                onSelect = {
                    settingsViewModel.uiShowEpgProgrammePermanentProgress = !showProgress
                },
            )
        }

        item {
            val showChannelLogo = settingsViewModel.uiShowChannelLogo

            SettingsListItem(
                headlineContent = "台标显示",
                trailingContent = {
                    Switch(showChannelLogo, null)
                },
                onSelect = {
                    settingsViewModel.uiShowChannelLogo = !showChannelLogo
                },
            )
        }

        item { PlaybackLabelSettingsItem(settingsViewModel) }

        item {
            val showChannelPreview = settingsViewModel.uiShowChannelPreview

            SettingsListItem(
                headlineContent = "频道预览",
                trailingContent = {
                    Switch(showChannelPreview, null)
                },
                onSelect = {
                    settingsViewModel.uiShowChannelPreview = !showChannelPreview
                },
            )
        }

        item {
            val useClassicPanelScreen = settingsViewModel.uiUseClassicPanelScreen

            SettingsListItem(
                headlineContent = "经典选台界面",
                supportingContent = "将选台界面替换为经典三段式结构",
                trailingContent = {
                    Switch(useClassicPanelScreen, null)
                },
                onSelect = {
                    settingsViewModel.uiUseClassicPanelScreen = !useClassicPanelScreen
                },
            )
        }

        item {
            val timeShowMode = settingsViewModel.uiTimeShowMode

            SettingsListItem(
                headlineContent = "时间显示",
                trailingContent = { Text(timeShowMode.label) },
                onSelect = toUiTimeShowModeScreen,
                link = true,
            )
        }

        item {
            val showPlaybackStatus = settingsViewModel.uiShowPlaybackStatus
            SettingsListItem(
                headlineContent = "显示回看与时移标识",
                supportingContent = "全屏播放时在左下角显示回看或时移状态",
                trailingContent = { Switch(showPlaybackStatus, null) },
                onSelect = { settingsViewModel.uiShowPlaybackStatus = !showPlaybackStatus },
            )
        }

        item {
            val delay = settingsViewModel.uiScreenAutoCloseDelay

            SettingsOptionPickerItem(
                title = "超时自动关闭界面",
                valueText = when (delay) {
                    Long.MAX_VALUE -> "不关闭"
                    else -> delay.humanizeMs()
                },
                options = autoCloseOptions,
                isSelected = { it == delay },
                onSelected = { settingsViewModel.uiScreenAutoCloseDelay = it },
            )
        }

        item {
            val scaleRatio = settingsViewModel.uiDensityScaleRatio

            SettingsOptionPickerItem(
                title = "界面整体缩放比例",
                valueText = when (scaleRatio) {
                    0f -> "自适应"
                    else -> "×${DecimalFormat("#.#").format(scaleRatio)}"
                },
                options = densityScaleOptions,
                isSelected = { abs(it - scaleRatio) < 0.01f },
                onSelected = { settingsViewModel.uiDensityScaleRatio = it },
            )
        }

        item {
            val scaleRatio = settingsViewModel.uiFontScaleRatio

            SettingsOptionPickerItem(
                title = "界面字体缩放比例",
                valueText = "×${DecimalFormat("#.#").format(scaleRatio)}",
                options = fontScaleOptions,
                isSelected = { abs(it - scaleRatio) < 0.01f },
                onSelected = { settingsViewModel.uiFontScaleRatio = it },
            )
        }

        item {
            val focusOptimize = settingsViewModel.uiFocusOptimize

            SettingsListItem(
                headlineContent = "焦点优化",
                supportingContent = "开启后记住列表焦点，触摸打开选台或节目单时也会自动聚焦",
                trailingContent = {
                    Switch(focusOptimize, null)
                },
                onSelect = {
                    settingsViewModel.uiFocusOptimize = !focusOptimize
                },
            )
        }
    }
}

@Composable
private fun PlaybackLabelSettingsItem(settingsViewModel: SettingsViewModel) {
    var visible by remember { mutableStateOf(false) }
    var wasVisible by remember { mutableStateOf(false) }
    val returnFocus = remember { FocusRequester() }
    val popupManager = LocalPopupManager.current
    val kinds = PlaybackLabelKind.entries
    LaunchedEffect(visible) {
        if (visible) {
            wasVisible = true
        } else if (wasVisible) {
            withFrameNanos { }
            returnFocus.saveRequestFocus()
            wasVisible = false
        }
    }

    SettingsListItem(
        modifier = Modifier.focusRequester(returnFocus),
        headlineContent = "播放标签",
        trailingContent = { Text("已开启 ${kinds.size - settingsViewModel.uiHiddenPlaybackLabels.size} 项") },
        trailingIcon = Icons.Default.ChevronRight,
        onSelect = {
            popupManager.push(returnFocus, emitter = true)
            visible = true
        },
    )
    SimplePopup(visibleProvider = { visible }, onDismissRequest = { visible = false }) {
        Drawer(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            position = DrawerPosition.Center,
            header = { Text("播放标签") },
            onDismissRequest = { visible = false },
        ) {
            PaddedLazyColumn(
                modifier = Modifier.heightIn(max = 336.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(kinds, key = { _, kind -> kind.name }) { index, kind ->
                    val hidden = settingsViewModel.uiHiddenPlaybackLabels
                    SettingsListItem(
                        modifier = if (index == 0) Modifier.focusOnLaunched() else Modifier,
                        headlineContent = kind.title,
                        trailingContent = { Switch(kind !in hidden, null) },
                        onSelect = {
                            settingsViewModel.uiHiddenPlaybackLabels =
                                if (kind in hidden) hidden - kind else hidden + kind
                        },
                    )
                }
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsUiScreenPreview() {
    MyTvTheme {
        SettingsUiScreen()
    }
}
