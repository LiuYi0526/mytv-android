package top.yogiczy.mytv.core.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object SubtitleTranslationHttp {
    // Subtitle text and provider credentials stay outside media request interceptors.
    private val client = OkHttpClient.Builder()
        .callTimeout(3, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    fun canTranslate(text: String): Boolean = text.isNotBlank() && text.length <= 2_000

    suspend fun translate(request: Request, decode: (String) -> String?): String? =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(request).await().use { response ->
                    if (!response.isSuccessful) return@use null
                    val source = response.body?.source() ?: return@use null
                    if (source.request(64 * 1024L + 1)) return@use null
                    decode(source.readUtf8())?.trim()?.takeIf { it.isNotEmpty() && it.length <= 4_000 }
                }
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}
