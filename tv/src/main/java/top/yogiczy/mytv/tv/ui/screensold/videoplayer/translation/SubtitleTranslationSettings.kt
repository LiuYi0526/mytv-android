package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.yogiczy.mytv.core.data.network.ChatSubtitleTranslator

internal const val SIMPLIFIED_CHINESE = "zh"
internal const val TRADITIONAL_CHINESE = "zh-Hant"

enum class SubtitleTranslationMode(val title: String) {
    OFF("关闭翻译"),
    TRANSLATED("仅译文"),
    BILINGUAL("双语"),
}

@Serializable
internal enum class SubtitleTranslationProvider(val title: String) {
    CHAT("大模型"),
    GOOGLE("Google 翻译"),
    ML_KIT("Google ML Kit 离线翻译"),
}

@Serializable
internal data class SubtitleTranslationConfig(
    val address: String = "",
    val apiKey: String = "",
    val model: String = "",
    val provider: SubtitleTranslationProvider = SubtitleTranslationProvider.CHAT,
    val translateRollingBySentence: Boolean = true,
    // Keep the existing on-disk keys so earlier selections carry over to every provider.
    @SerialName("offlineSourceLanguage") val sourceLanguage: String? = null,
    @SerialName("offlineTargetLanguage") val targetLanguage: String = SIMPLIFIED_CHINESE,
) {
    val hasChatCredentials: Boolean
        get() = ChatSubtitleTranslator.isValidAddress(address) &&
            ChatSubtitleTranslator.isValidKey(apiKey) && model.isNotBlank()

    override fun toString(): String = "SubtitleTranslationConfig"
}

@OptIn(UnstableApi::class)
internal fun SubtitleTranslationConfig.resolveSourceLanguage(trackLanguage: String?): String? {
    val tag = Util.normalizeLanguageCode((sourceLanguage ?: trackLanguage).orEmpty().trim())
    val base = tag.substringBefore('-')
    val variant = tag.substringAfter('-', "").substringBefore('-')
    // Map the relevant Media3 macrolanguage variants back to the providers' language codes.
    return when (base) {
        "", "und" -> null
        "ms" -> if (variant == "ind") "id" else "ms"
        "hbs" -> when (variant) {
            "bos" -> "bs"
            "hrv" -> "hr"
            "srp" -> "sr"
            else -> base
        }
        "zh" -> when (variant) {
            "hant", "tw", "hk", "mo" -> TRADITIONAL_CHINESE
            "hans", "cn", "sg" -> "zh-Hans"
            "yue" -> "yue"
            else -> base
        }
        else -> base
    }
}

/** Local-only credentials, outside application backup and the Configs import/export path. */
internal class SubtitleTranslationSettings private constructor(context: Context) {
    private val file = AtomicFile(context.noBackupFilesDir.resolve("subtitle-translation.json"))
    var config by mutableStateOf(runCatching {
        Json.decodeFromString<SubtitleTranslationConfig>(file.readFully().decodeToString())
    }.getOrDefault(SubtitleTranslationConfig()))
        private set

    fun save(value: SubtitleTranslationConfig) {
        val output = file.startWrite()
        try {
            output.write(Json.encodeToString(SubtitleTranslationConfig.serializer(), value).encodeToByteArray())
            file.finishWrite(output)
        } catch (exception: Exception) {
            file.failWrite(output)
            throw exception
        }
        config = value
    }

    companion object {
        private var instance: SubtitleTranslationSettings? = null

        @Synchronized
        fun get(context: Context): SubtitleTranslationSettings = instance ?: SubtitleTranslationSettings(
            context.applicationContext,
        ).also { instance = it }
    }
}
