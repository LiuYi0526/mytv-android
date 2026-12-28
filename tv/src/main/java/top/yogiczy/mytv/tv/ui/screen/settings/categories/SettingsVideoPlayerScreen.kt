package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSeekStepItem
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

@Composable
fun SettingsVideoPlayerScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    autoOpenCorePicker: Boolean = false,
    onAutoOpenCorePickerConsumed: () -> Unit = {},
    toSubtitleTranslationScreen: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val context = LocalContext.current
    val subtitleTranslation = remember(context) { SubtitleTranslationSettings.get(context) }
    val coreOptions = remember {
        Configs.VideoPlayerCore.entries.map { core ->
            SettingsPickerOption(
                value = core,
                label = core.label,
                supportingText = when (core) {
                    Configs.VideoPlayerCore.MEDIA3 -> "支持全部功能"
                    Configs.VideoPlayerCore.IJK -> "部分功能可能无法正常使用"
                },
            )
        }
    }
    val renderModeOptions = remember {
        Configs.VideoPlayerRenderMode.entries.map { mode ->
            SettingsPickerOption(value = mode, label = mode.label)
        }
    }
    val displayModeOptions = remember {
        VideoPlayerDisplayMode.entries.map { mode ->
            SettingsPickerOption(value = mode, label = mode.label)
        }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 播放器") },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            val currentCore = settingsViewModel.videoPlayerCore
            SettingsOptionPickerItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                title = "内核",
                valueText = currentCore.label,
                options = coreOptions,
                isSelected = { it == currentCore },
                columns = GridCells.Fixed(1),
                initialOpen = autoOpenCorePicker,
                onInitialOpenConsumed = onAutoOpenCorePickerConsumed,
                onSelected = { settingsViewModel.videoPlayerCore = it },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "组件管理",
                supportingContent = settingsViewModel.playerComponents.summary,
                onSelect = settingsViewModel.playerComponents::manage,
            )
        }

        item {
            val currentRenderMode = settingsViewModel.videoPlayerRenderMode
            SettingsOptionPickerItem(
                title = "渲染方式",
                valueText = currentRenderMode.label,
                options = renderModeOptions,
                isSelected = { it == currentRenderMode },
                columns = GridCells.Fixed(2),
                onSelected = { settingsViewModel.videoPlayerRenderMode = it },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "强制音频软解",
                trailingContent = {
                    Switch(settingsViewModel.videoPlayerForceAudioSoftDecode, null)
                },
                onSelect = {
                    settingsViewModel.videoPlayerForceAudioSoftDecode =
                        !settingsViewModel.videoPlayerForceAudioSoftDecode
                },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "停止上一媒体项",
                trailingContent = {
                    Switch(settingsViewModel.videoPlayerStopPreviousMediaItem, null)
                },
                onSelect = {
                    settingsViewModel.videoPlayerStopPreviousMediaItem =
                        !settingsViewModel.videoPlayerStopPreviousMediaItem
                },
            )
        }

        item {
            val currentDisplayMode = settingsViewModel.videoPlayerDisplayMode
            SettingsOptionPickerItem(
                title = "全局显示模式",
                supportingContent = "未单独设置显示模式的频道使用此模式；播放时调整的比例会按频道记忆。",
                valueText = currentDisplayMode.label,
                options = displayModeOptions,
                isSelected = { it == currentDisplayMode },
                onSelected = { settingsViewModel.videoPlayerDisplayMode = it },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "自动识别原生时移",
                supportingContent = "Media3 自动识别至少 5 分钟的直播回看窗口，优先使用订阅中的回看规则。",
                trailingContent = { Switch(settingsViewModel.videoPlayerAutoDvr, null) },
                onSelect = { settingsViewModel.videoPlayerAutoDvr = !settingsViewModel.videoPlayerAutoDvr },
            )
        }
        item {
            SettingsListItem(
                headlineContent = "回放重载 URL 优先",
                supportingContent = "开启后，跳转回看进度时重新请求回看地址；关闭时优先在当前视频内跳转，超出可定位范围时尝试重载。",
                trailingContent = { Switch(settingsViewModel.videoPlayerPlaybackReload, null) },
                onSelect = { settingsViewModel.videoPlayerPlaybackReload = !settingsViewModel.videoPlayerPlaybackReload },
            )
        }

        item {
            SettingsSeekStepItem("进度条快退步长", settingsViewModel.videoPlayerSeekSteps.progressRewindSeconds) {
                settingsViewModel.videoPlayerSeekSteps = settingsViewModel.videoPlayerSeekSteps.copy(progressRewindSeconds = it)
            }
        }
        item {
            SettingsSeekStepItem("进度条快进步长", settingsViewModel.videoPlayerSeekSteps.progressForwardSeconds) {
                settingsViewModel.videoPlayerSeekSteps = settingsViewModel.videoPlayerSeekSteps.copy(progressForwardSeconds = it)
            }
        }
        item {
            SettingsSeekStepItem("快退按钮步长", settingsViewModel.videoPlayerSeekSteps.buttonRewindSeconds) {
                settingsViewModel.videoPlayerSeekSteps = settingsViewModel.videoPlayerSeekSteps.copy(buttonRewindSeconds = it)
            }
        }
        item {
            SettingsSeekStepItem("快进按钮步长", settingsViewModel.videoPlayerSeekSteps.buttonForwardSeconds) {
                settingsViewModel.videoPlayerSeekSteps = settingsViewModel.videoPlayerSeekSteps.copy(buttonForwardSeconds = it)
            }
        }

        item {
            SettingsListItem(
                headlineContent = "字幕翻译",
                supportingContent = "配置离线或大模型字幕翻译引擎、语言与模型",
                trailingContent = subtitleTranslation.config.provider.title,
                link = true,
                onSelect = toSubtitleTranslationScreen,
            )
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsVideoPlayerScreenPreview() {
    MyTvTheme {
        SettingsVideoPlayerScreen()
    }
}
