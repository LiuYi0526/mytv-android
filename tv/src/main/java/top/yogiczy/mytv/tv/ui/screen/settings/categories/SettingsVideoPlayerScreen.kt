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
import top.yogiczy.mytv.core.util.utils.humanizeMs
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsHeadersItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsSeekStepItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsUserAgentItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.subtitleTranslationItems
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerDisplayMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

@Composable
fun SettingsVideoPlayerScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    autoOpenCorePicker: Boolean = false,
    onAutoOpenCorePickerConsumed: () -> Unit = {},
    onBackPressed: () -> Unit = {},
) {
    val context = LocalContext.current
    val subtitleTranslation = remember(context) { SubtitleTranslationSettings.get(context) }
    val offlineSubtitleModel = remember(context) { OfflineSubtitleModel.get(context) }
    val coreOptions = remember {
        Configs.VideoPlayerCore.entries.map { core ->
            SettingsPickerOption(
                value = core,
                label = core.label,
                supportingText = when (core) {
                    Configs.VideoPlayerCore.MEDIA3 -> "支持全部功能"
                    Configs.VideoPlayerCore.IJK -> "部分功能可能无法正常使用，仅支持armeabi-v7a、arm64-v8a"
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
    val timeoutOptions = remember {
        listOf(3, 5, 10, 15, 20, 25, 30, 60).map { sec ->
            val ms = sec.toLong() * 1000
            SettingsPickerOption(value = ms, label = ms.humanizeMs())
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
            val currentTimeout = settingsViewModel.videoPlayerLoadTimeout
            SettingsOptionPickerItem(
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
            SettingsUserAgentItem(
                value = settingsViewModel.videoPlayerUserAgent,
                onChange = { settingsViewModel.videoPlayerUserAgent = it },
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
            SettingsHeadersItem(
                value = settingsViewModel.videoPlayerHeaders,
                onChange = { settingsViewModel.videoPlayerHeaders = it },
            )
        }
        subtitleTranslationItems(subtitleTranslation, offlineSubtitleModel)
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsVideoPlayerScreenPreview() {
    MyTvTheme {
        SettingsVideoPlayerScreen(
            settingsViewModel = SettingsViewModel().apply {
                videoPlayerUserAgent =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36"
                videoPlayerHeaders = "Accept: "
            }
        )
    }
}
