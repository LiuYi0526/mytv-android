package top.yogiczy.mytv.core.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

class GoogleSubtitleTranslator internal constructor(
    endpoint: HttpUrl,
    sourceLanguage: String? = null,
    targetLanguage: String = "zh",
) {
    constructor(sourceLanguage: String? = null, targetLanguage: String = "zh") : this(
        "https://translate.googleapis.com/translate_a/single".toHttpUrl(), sourceLanguage, targetLanguage,
    )

    private val url = endpoint.newBuilder()
        .addQueryParameter("client", "gtx")
        .addQueryParameter("sl", sourceLanguage?.let(::googleLanguageCode) ?: "auto")
        .addQueryParameter("tl", googleLanguageCode(if (targetLanguage == "zh") "zh-Hans" else targetLanguage))
        .addQueryParameter("dt", "t")
        .build()

    suspend fun translate(text: String): String? {
        if (!SubtitleTranslationHttp.canTranslate(text)) return null
        val request = Request.Builder()
            .url(url)
            .post(FormBody.Builder().add("q", text).build())
            .build()

        return SubtitleTranslationHttp.translate(request) { response ->
            val result = Json.parseToJsonElement(response) as? JsonArray
            val sentences = result?.firstOrNull() as? JsonArray ?: return@translate null
            buildString {
                for (sentence in sentences) {
                    val translation = (sentence as? JsonArray)?.firstOrNull() as? JsonPrimitive
                    if (translation?.isString == true) append(translation.content)
                }
            }
        }
    }

    private fun googleLanguageCode(tag: String): String = when (tag) {
        "zh-Hans" -> "zh-CN"
        "zh-Hant" -> "zh-TW"
        else -> tag
    }
}
