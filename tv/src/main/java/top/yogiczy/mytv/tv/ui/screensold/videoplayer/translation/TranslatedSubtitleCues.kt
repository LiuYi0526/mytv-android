package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

import android.text.SpannableStringBuilder
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.launch
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer

@OptIn(UnstableApi::class)
internal data class SubtitlePresentation(
    val cues: List<Cue>,
    val needsGoogleAttribution: Boolean = false,
)

@OptIn(UnstableApi::class)
@Composable
internal fun translatedSubtitleCues(
    cues: List<Cue>,
    revision: Int,
    mode: SubtitleTranslationMode,
    config: SubtitleTranslationConfig,
    language: String? = null,
    player: Media3VideoPlayer? = null,
): SubtitlePresentation {
    if (mode == SubtitleTranslationMode.OFF) return SubtitlePresentation(cues)
    val context = LocalContext.current
    val languages = remember(config, language) {
        if (config.provider == SubtitleTranslationProvider.ML_KIT) config.offlineLanguages(language) else null
    }
    val model = remember(context, languages) { languages?.let { OfflineSubtitleModel.get(context) } }
    val status = if (model != null && languages != null) model.status(languages) else null
    LaunchedEffect(model, languages) {
        if (languages != null) model?.refresh(languages)
    }
    val hasText = cues.any { !it.text.isNullOrBlank() }
    LaunchedEffect(model, languages, status, hasText) {
        if (hasText && languages != null && status == OfflineSubtitleModel.Status.NOT_DOWNLOADED) {
            model?.download(languages)
        }
    }
    val offlineReady = status == OfflineSubtitleModel.Status.READY
    val scope = key(player, config, language, offlineReady) { rememberCoroutineScope() }
    val offline = remember(scope, model, languages) {
        if (offlineReady && languages != null) model?.openTranslator(languages) else null
    }
    if (offline != null) {
        DisposableEffect(offline) {
            onDispose { offline.close() }
        }
    }
    val session = remember(scope) { SubtitleTranslations(scope, config, language, offline) }
    val rolling = if (config.translateRollingBySentence) {
        rollingSubtitlePresentation(cues, revision, mode, session)
    } else null
    val prefetchIndividualCues by rememberUpdatedState(rolling == null)
    if (player != null) {
        DisposableEffect(player, session) {
            val unsubscribe = player.onSubtitlePreview { if (prefetchIndividualCues) session.prefetch(it) }
            onDispose { unsubscribe() }
        }
    }
    if (rolling != null) return rolling
    val texts = cues.mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }.distinct()
    if (texts.isEmpty()) return SubtitlePresentation(cues)

    var translations by remember(texts, revision, session) {
        mutableStateOf(texts.mapNotNull { text -> session.cached(text)?.let { text to it } }.toMap())
    }
    LaunchedEffect(texts, revision, session) {
        for (text in texts.filterNot { it in translations }.take(4)) {
            launch {
                val translated = session.translate(text) ?: return@launch
                translations = translations + (text to translated)
            }
        }
    }

    var needsGoogleAttribution = false
    val renderedCues = cues.map { cue ->
        val original = cue.text ?: return@map cue
        val translated = translations[original.toString()] ?: return@map cue
        if (translated.text == original.toString()) return@map cue
        needsGoogleAttribution = needsGoogleAttribution || translated.needsGoogleAttribution
        val rendered = if (mode == SubtitleTranslationMode.BILINGUAL) {
            SpannableStringBuilder(original).append('\n').append(translated.text)
        } else translated.text
        cue.buildUpon().setText(rendered).build()
    }
    return SubtitlePresentation(renderedCues, needsGoogleAttribution)
}
