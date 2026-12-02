package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.mutableStateMapOf
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine

internal class OfflineSubtitleModel private constructor(private val context: Context) {
    enum class Status {
        CHECKING, NOT_DOWNLOADED, DOWNLOADING, READY, FAILED,
    }

    private val manager by lazy {
        MlKit.initialize(context)
        RemoteModelManager.getInstance()
    }
    private val statuses = mutableStateMapOf<String, Status>()

    fun status(languages: OfflineSubtitleLanguages): Status {
        val states = languages.models.map { statuses[it] ?: Status.CHECKING }
        return when {
            Status.DOWNLOADING in states -> Status.DOWNLOADING
            Status.CHECKING in states -> Status.CHECKING
            Status.FAILED in states -> Status.FAILED
            Status.NOT_DOWNLOADED in states -> Status.NOT_DOWNLOADED
            else -> Status.READY
        }
    }

    fun refresh(languages: OfflineSubtitleLanguages) {
        for (tag in languages.models) {
            if (busyOrReady(tag)) continue
            statuses[tag] = Status.CHECKING
            try {
                manager.isModelDownloaded(TranslateRemoteModel.Builder(tag).build()).addOnCompleteListener { task ->
                    statuses[tag] = when {
                        !task.isSuccessful -> Status.FAILED
                        task.result == true -> Status.READY
                        else -> Status.NOT_DOWNLOADED
                    }
                }
            } catch (_: RuntimeException) {
                statuses[tag] = Status.FAILED
            }
        }
    }

    fun download(languages: OfflineSubtitleLanguages) {
        val wifi = DownloadConditions.Builder().requireWifi().build()
        for (tag in languages.models) {
            if (busyOrReady(tag)) continue
            statuses[tag] = Status.DOWNLOADING
            try {
                manager.download(TranslateRemoteModel.Builder(tag).build(), wifi).addOnCompleteListener { task ->
                    statuses[tag] = if (task.isSuccessful) Status.READY else Status.FAILED
                }
            } catch (_: RuntimeException) {
                statuses[tag] = Status.FAILED
            }
        }
    }

    private fun busyOrReady(tag: String): Boolean = when (statuses[tag]) {
        Status.CHECKING, Status.DOWNLOADING, Status.READY -> true
        else -> false
    }

    fun openTranslator(languages: OfflineSubtitleLanguages): OfflineSubtitleTranslator? {
        if (languages.source == languages.target || status(languages) != Status.READY) return null
        return try {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(languages.source)
                .setTargetLanguage(languages.target)
                .build()
            OfflineSubtitleTranslator(Translation.getClient(options))
        } catch (_: RuntimeException) {
            null
        }
    }

    companion object {
        private var instance: OfflineSubtitleModel? = null

        @Synchronized
        fun get(context: Context): OfflineSubtitleModel? {
            val features = context.packageManager
            val deviceMode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
            if (deviceMode == Configuration.UI_MODE_TYPE_TELEVISION ||
                deviceMode == Configuration.UI_MODE_TYPE_CAR ||
                features.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                features.hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                features.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) ||
                features.hasSystemFeature(PackageManager.FEATURE_WATCH) ||
                features.hasSystemFeature(PackageManager.FEATURE_EMBEDDED) ||
                !features.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
            ) return null
            return instance ?: OfflineSubtitleModel(context.applicationContext).also { instance = it }
        }
    }
}

internal class OfflineSubtitleTranslator(private val client: Translator) : AutoCloseable {
    suspend fun translate(text: String): String? {
        if (text.length > 2_000 || !letters.containsMatchIn(text)) return null
        return suspendCancellableCoroutine { continuation ->
            client.translate(text).addOnCompleteListener { task ->
                if (continuation.isActive) {
                    val result = if (task.isSuccessful) task.result?.trim()?.takeIf(String::isNotEmpty) else null
                    continuation.resumeWith(Result.success(result))
                }
            }
        }
    }

    override fun close() = client.close()

    private companion object {
        val letters = Regex("\\p{L}")
    }
}

internal data class OfflineSubtitleLanguages(val source: String, val target: String) {
    val models: List<String>
        get() = if (source == target) emptyList() else listOf(source, target).filterNot { it == TranslateLanguage.ENGLISH }
}

internal fun SubtitleTranslationConfig.offlineLanguages(trackLanguage: String?): OfflineSubtitleLanguages? {
    val sourceTag = resolveSourceLanguage(trackLanguage)?.substringBefore('-') ?: TranslateLanguage.ENGLISH
    val source = TranslateLanguage.fromLanguageTag(sourceTag) ?: return null
    val target = TranslateLanguage.fromLanguageTag(targetLanguage.substringBefore('-')) ?: return null
    return OfflineSubtitleLanguages(source, target)
}
