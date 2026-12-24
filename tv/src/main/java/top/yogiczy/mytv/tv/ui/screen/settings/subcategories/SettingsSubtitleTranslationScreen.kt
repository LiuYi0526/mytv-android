package top.yogiczy.mytv.tv.ui.screen.settings.subcategories

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsCategoryTitle
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSplitPane
import top.yogiczy.mytv.tv.ui.screen.settings.components.LocalSettingsSubPageBackRegistrar
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.subtitleTranslationItems
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings

@Composable
fun SettingsSubtitleTranslationScreen(
    modifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
) {
    val context = LocalContext.current
    val subtitleTranslation = remember(context) { SubtitleTranslationSettings.get(context) }
    val offlineSubtitleModel = remember(context) { OfflineSubtitleModel.get(context) }
    val inSplitPane = LocalSettingsSplitPane.current
    val subPageBackRegistrar = LocalSettingsSubPageBackRegistrar.current

    if (inSplitPane) {
        SideEffect {
            subPageBackRegistrar?.invoke(onBackPressed)
        }
        DisposableEffect(subPageBackRegistrar) {
            onDispose {
                subPageBackRegistrar?.invoke(null)
            }
        }
        BackHandler(onBack = onBackPressed)
    }

    CompositionLocalProvider(
        LocalSettingsCategoryTitle provides if (inSplitPane) "播放器 / 字幕翻译" else null,
    ) {
        SettingsCategoryScreen(
            modifier = modifier,
            header = { Text("设置 / 播放器 / 字幕翻译") },
            onBackPressed = onBackPressed,
        ) { firstItemFocusRequester ->
            subtitleTranslationItems(
                settings = subtitleTranslation,
                offlineModel = offlineSubtitleModel,
                firstItemFocusRequester = firstItemFocusRequester,
            )
        }
    }
}
