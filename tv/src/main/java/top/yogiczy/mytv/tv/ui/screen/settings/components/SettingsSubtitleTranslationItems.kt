package top.yogiczy.mytv.tv.ui.screen.settings.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.google.mlkit.nl.translate.TranslateLanguage
import top.yogiczy.mytv.core.data.network.ChatSubtitleTranslator
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SIMPLIFIED_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationProvider
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationSettings
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.TRADITIONAL_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.offlineLanguages
import java.text.Collator
import java.util.Locale

private const val FOLLOW_SUBTITLE_TRACK = "跟随字幕轨"
private val subtitleLanguageOptions by lazy {
    val common = listOf("zh", "en", "ja", "ko")
    val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
    val additional = TranslateLanguage.getAllLanguages()
        .filterNot { it in common }
        .sortedWith(compareBy(collator, ::subtitleLanguageName))
    (common + additional).map { SettingsPickerOption(it, subtitleLanguageName(it)) }
}
private val targetLanguageOptions by lazy {
    subtitleLanguageOptions.flatMap { option ->
        if (option.value == SIMPLIFIED_CHINESE) {
            listOf(option.copy(label = "中文简体"), SettingsPickerOption(TRADITIONAL_CHINESE, "中文繁体"))
        } else listOf(option)
    }
}

private fun subtitleLanguageName(tag: String): String =
    Locale.forLanguageTag(tag).getDisplayLanguage(Locale.SIMPLIFIED_CHINESE)

internal fun LazyListScope.subtitleTranslationItems(
    settings: SubtitleTranslationSettings,
    offlineModel: OfflineSubtitleModel?,
    firstItemFocusRequester: FocusRequester? = null,
) {
    fun save(config: SubtitleTranslationConfig) {
        runCatching { settings.save(config) }.onFailure { Snackbar.show("无法保存字幕翻译设置") }
    }

    item {
        val provider = settings.config.provider
        SettingsOptionPickerItem(
            modifier = if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
            title = "字幕翻译服务",
            supportingContent = if (provider == SubtitleTranslationProvider.ML_KIT) {
                "语言模型就绪后，字幕在本机翻译。"
            } else "字幕会发送给所选服务。中文简繁转换优先在本机完成。",
            valueText = provider.title,
            options = SubtitleTranslationProvider.entries
                .filter { it != SubtitleTranslationProvider.ML_KIT || offlineModel != null }
                .map { SettingsPickerOption(it, it.title) },
            columns = GridCells.Fixed(2),
            isSelected = { it == provider },
            onSelected = { save(settings.config.copy(provider = it)) },
        )
    }
    item(key = "subtitle-source-language") {
        val source = settings.config.sourceLanguage.orEmpty()
        val offline = settings.config.provider == SubtitleTranslationProvider.ML_KIT
        SettingsOptionPickerItem(
            title = "源语言",
            supportingContent = if (offline) "跟随字幕轨时，未标注语言的字幕按英语处理。"
                else "跟随字幕轨时，未标注语言的字幕由翻译服务自动识别。",
            valueText = if (source.isEmpty()) FOLLOW_SUBTITLE_TRACK else subtitleLanguageName(source),
            options = listOf(SettingsPickerOption("", FOLLOW_SUBTITLE_TRACK)) + subtitleLanguageOptions,
            columns = GridCells.Fixed(3),
            isSelected = { it == source },
            onSelected = { tag -> save(settings.config.copy(sourceLanguage = tag.ifEmpty { null })) },
        )
    }
    item(key = "subtitle-target-language") {
        val target = settings.config.targetLanguage
        SettingsOptionPickerItem(
            title = "目标语言",
            valueText = targetLanguageOptions.firstOrNull { it.value == target }?.label ?: subtitleLanguageName(target),
            options = targetLanguageOptions,
            columns = GridCells.Fixed(3),
            isSelected = { it == target },
            onSelected = { tag -> save(settings.config.copy(targetLanguage = tag)) },
        )
    }
    item {
        val enabled = settings.config.translateRollingBySentence
        SettingsListItem(
            headlineContent = "滚动字幕按句翻译",
            supportingContent = "开启字幕翻译时，合并逐字更新的字幕，新译文就绪后整段替换。",
            trailingContent = { Switch(enabled, null) },
            onSelect = { save(settings.config.copy(translateRollingBySentence = !enabled)) },
        )
    }
    if (settings.config.provider == SubtitleTranslationProvider.ML_KIT && offlineModel != null) {
        item(key = "offline-subtitle-models") {
            val languages = settings.config.offlineLanguages(null)
            LaunchedEffect(offlineModel, languages) { languages?.let(offlineModel::refresh) }
            val status = languages?.let(offlineModel::status)
            val canDownload = status == OfflineSubtitleModel.Status.NOT_DOWNLOADED ||
                status == OfflineSubtitleModel.Status.FAILED
            SettingsListItem(
                headlineContent = "离线语言模型",
                supportingContent = when {
                    status == null -> "请选择受支持的语言。"
                    status == OfflineSubtitleModel.Status.FAILED -> "下载或检查失败，请连接 Wi-Fi 后重试。"
                    settings.config.sourceLanguage == null -> "播放时按字幕轨语言通过 Wi-Fi 补齐模型。"
                    else -> "模型通过 Wi-Fi 下载，下载期间显示原字幕。"
                },
                trailingContent = {
                    Text(when (status) {
                        null -> "不可用"
                        OfflineSubtitleModel.Status.CHECKING -> "检查中"
                        OfflineSubtitleModel.Status.NOT_DOWNLOADED -> "下载"
                        OfflineSubtitleModel.Status.DOWNLOADING -> "下载中"
                        OfflineSubtitleModel.Status.READY -> if (languages?.models.isNullOrEmpty()) "无需下载" else "已就绪"
                        OfflineSubtitleModel.Status.FAILED -> "重试"
                    })
                },
                onSelect = if (canDownload && languages != null) ({ offlineModel.download(languages) }) else null,
            )
        }
        item {
            SettingsListItem(
                headlineContent = "Google 翻译署名",
                supportingContent = "离线译文由 Google 自动生成。Google 对译文的准确性、可靠性、适销性、特定用途适用性和不侵权均不作明示或默示保证。",
            )
        }
    }
    if (settings.config.provider != SubtitleTranslationProvider.CHAT) return

    item {
        SettingsRequestTextItem(
            title = "字幕翻译 API 地址",
            value = settings.config.address,
            description = "大模型字幕翻译使用的兼容接口。",
            editorDescription = "填写兼容接口的基础地址（如 https://example.com/v1）或完整的 /chat/completions 地址。",
            uri = true,
            allowRemoteConfig = false,
            validationError = { value ->
                if (value.isBlank() || ChatSubtitleTranslator.isValidAddress(value)) null else "请输入有效的 HTTP 或 HTTPS 地址"
            },
            onChange = { save(settings.config.copy(address = it.trim())) },
        )
    }
    item {
        SettingsRequestTextItem(
            title = "字幕翻译 API 密钥",
            value = settings.config.apiKey,
            description = "保存在本机。",
            editorDescription = "输入服务提供方的 API 密钥，留空可清除。",
            secret = true,
            allowRemoteConfig = false,
            validationError = { value ->
                if (value.isBlank() || ChatSubtitleTranslator.isValidKey(value.trim())) null else "密钥中不能包含空格或换行"
            },
            onChange = { save(settings.config.copy(apiKey = it.trim())) },
        )
    }
    item {
        SettingsRequestTextItem(
            title = "字幕翻译模型",
            value = settings.config.model,
            description = "填写服务提供方给出的模型 ID。",
            editorDescription = "保存后，在播放快捷工具栏的「字幕」里选择「仅译文」或「双语」。",
            allowRemoteConfig = false,
            onChange = { save(settings.config.copy(model = it.trim())) },
        )
    }
}
