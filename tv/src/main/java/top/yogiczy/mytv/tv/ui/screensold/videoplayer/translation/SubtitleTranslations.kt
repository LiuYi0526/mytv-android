package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

import android.util.LruCache
import com.github.houbb.opencc4j.util.ZhConverterUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.network.ChatSubtitleTranslator
import top.yogiczy.mytv.core.data.network.GoogleSubtitleTranslator

/** Requests and their cache live for the playback UI's translation session, on its main scope. */
internal class SubtitleTranslations(
    private val scope: CoroutineScope,
    config: SubtitleTranslationConfig,
    language: String?,
    offlineTranslator: OfflineSubtitleTranslator? = null,
) {
    data class Result(val text: String, val needsGoogleAttribution: Boolean = false)

    private val usesMlKit = config.provider == SubtitleTranslationProvider.ML_KIT
    private val convertChinese: ((String) -> String)? = when (config.targetLanguage) {
        SIMPLIFIED_CHINESE -> ZhConverterUtil::toSimple
        TRADITIONAL_CHINESE -> ZhConverterUtil::toTraditional
        else -> null
    }
    private val sourceLanguage = config.resolveSourceLanguage(language)
    private val chineseTrack = convertChinese != null && sourceLanguage?.substringBefore('-') in setOf("zh", "cmn", "yue")
    private val unknownLanguage = convertChinese != null && sourceLanguage == null
    private val translator: (suspend (String) -> String?)? = when (config.provider) {
        SubtitleTranslationProvider.CHAT -> if (config.hasChatCredentials) {
            ChatSubtitleTranslator(config.address, config.apiKey, config.model, sourceLanguage, config.targetLanguage)::translate
        } else null
        SubtitleTranslationProvider.GOOGLE -> GoogleSubtitleTranslator(sourceLanguage, config.targetLanguage)::translate
        SubtitleTranslationProvider.ML_KIT -> offlineTranslator?.let { it::translate }
    }
    private val cache = LruCache<String, Result>(128)
    private val pending = mutableMapOf<String, Deferred<Result?>>()

    fun cached(text: String): Result? = cache.get(text)

    suspend fun translate(text: String): Result? {
        while (true) {
            cached(text)?.let { return it }
            // Awaiting callers can disappear with a cue while the shared job finishes and caches.
            pending[text]?.let { return it.await() }
            if (pending.size < 4) break
            select<Unit> {
                pending.values.forEach { request -> request.onJoin { } }
            }
        }

        return startTranslation(text).await()
    }

    fun prefetch(texts: List<String>) {
        if (translator == null && !chineseTrack && !unknownLanguage) return
        for (text in texts) {
            // Leave capacity for subtitles already on screen.
            if (pending.size >= 2) return
            if (cached(text) == null && text !in pending) startTranslation(text)
        }
    }

    private fun startTranslation(text: String): Deferred<Result?> {
        val request = scope.async(start = CoroutineStart.LAZY) {
            try {
                val local = withContext(Dispatchers.Default) { convertOriginalChinese(text) }
                val translated = local?.let { Result(it) } ?: translator?.invoke(text)?.let { output ->
                    val rendered = if (usesMlKit && convertChinese != null) {
                        withContext(Dispatchers.Default) { convertChinese.invoke(output) }
                    } else output
                    Result(rendered, needsGoogleAttribution = usesMlKit)
                }
                translated?.let { cache.put(text, it) }
                translated
            } finally {
                pending.remove(text)
            }
        }
        pending[text] = request
        request.start()
        return request
    }

    private fun convertOriginalChinese(text: String): String? {
        if (!chineseTrack && !unknownLanguage) return null
        var hasHan = false
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            if (codePoint in 0x3400..0x4DBF || codePoint in 0x4E00..0x9FFF ||
                codePoint in 0xF900..0xFAFF || codePoint in 0x20000..0x2FA1F ||
                codePoint in 0x30000..0x323AF
            ) {
                hasHan = true
            } else if (!chineseTrack && Character.isLetter(codePoint)) {
                return null
            }
            index += Character.charCount(codePoint)
        }
        if (!hasHan) return null
        return convertChinese?.invoke(text)?.takeIf { chineseTrack || it != text }
    }
}
