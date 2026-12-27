package top.yogiczy.mytv.tv.components

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private val componentClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()
}

internal suspend fun ComponentStore.download(
    source: GitHubUpdateSource,
    preferred: List<GitHubUpdateSource>,
    progress: (Int) -> Unit,
) = install { file ->
    val assets = source.urls(component.assetUrl(abi), preferred)
    val archives = component.archiveUrls
    val urls = if (source.host.isNotEmpty() && !source.manifestOnly) assets + archives else archives + assets
    val pack = component.packages.getValue(abi)
    var failedValidation = false
    for (url in urls) {
        currentCoroutineContext().ensureActive()
        try {
            progress(0)
            pack.fetch(url, url in archives, file, progress)
            if (pack.accepts(file)) return@install
            failedValidation = true
        } catch (_: IOException) {
            // Retry via the next origin without changing the active installation.
        }
    }
    throw ComponentException(if (failedValidation) "下载文件校验失败" else "组件下载失败，请检查网络和可用空间")
}

private suspend fun ComponentPackage.fetch(
    url: String,
    useRange: Boolean,
    file: File,
    progress: (Int) -> Unit,
) {
    val request = Request.Builder().url(url).header("Accept-Encoding", "identity").apply {
        if (useRange) header("Range", "bytes=$offset-${offset + length - 1}")
    }.build()
    componentClient.newCall(request).execute().use { response ->
        if (response.code != (if (useRange) 206 else 200)) throw IOException("HTTP ${response.code}")
        val input = response.body.byteStream()
        val buffer = ByteArray(65536)
        file.outputStream().use { out ->
            var total = 0L
            var last = 0
            while (total < length) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), length - total).toInt())
                if (n == -1) throw IOException("组件下载不完整")
                out.write(buffer, 0, n)
                total += n
                val percent = (total * 100 / length).toInt()
                if (percent != last) progress(percent)
                last = percent
            }
            if (input.read() != -1) throw IOException("组件大小不匹配")
        }
    }
}
