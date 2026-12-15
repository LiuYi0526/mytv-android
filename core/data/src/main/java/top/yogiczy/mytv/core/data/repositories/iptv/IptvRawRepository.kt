package top.yogiczy.mytv.core.data.repositories.iptv

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceUrl
import top.yogiczy.mytv.core.data.network.HttpException
import top.yogiczy.mytv.core.data.network.request
import top.yogiczy.mytv.core.data.utils.Logger

/** Raw downloads belong to the request URL, independently of draft names and parser settings. */
internal class IptvRawRepository(
    private val source: IptvSource,
    private val download: suspend () -> String = { download(source) },
) {
    private val file = if (source.isLocal) File(source.url)
        else IptvSource.persistentCache(cacheFileName(source))
    private val legacyFile by lazy { IptvSource.persistentCache(source.cacheFileName("txt")) }
    private val mutex = synchronized(locks) { locks.getOrPut(file.absolutePath) { Mutex() } }

    val cachedFile: File get() = if (file.exists()) file else legacyFile

    fun lastModified() = file.lastModified()

    suspend fun getRaw(cacheTime: Long = 0): String = readValidated(cacheTime) { it }

    suspend fun <T> readValidated(cacheTime: Long, validate: suspend (String) -> T): T = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (source.isLocal) return@withContext validate(file.readText())
            file.parentFile!!.mkdirs()
            if (!file.exists() && legacyFile.isFile && legacyFile.length() > 0) {
                legacyFile.copyTo(file, overwrite = false)
                file.setLastModified(legacyFile.lastModified())
            }
            if (file.isFile && System.currentTimeMillis() - file.lastModified() < cacheTime) {
                val cached = file.readText()
                if (cached.isNotBlank()) return@withContext validate(cached)
            }
            val raw = download()
            check(raw.isNotBlank()) { "订阅源内容为空" }
            val result = validate(raw)
            val pending = File.createTempFile("playlist-", ".tmp", file.parentFile)
            try {
                pending.writeText(raw)
                currentCoroutineContext().ensureActive()
                check(pending.renameTo(file)) { "保存订阅源失败" }
            } finally {
                pending.delete()
            }
            result
        }
    }

    suspend fun clearCache() {
        if (source.isLocal) return
        mutex.withLock {
            withContext(Dispatchers.IO) {
                file.delete()
                legacyFile.delete()
            }
        }
    }

    companion object {
        private val locks = mutableMapOf<String, Mutex>()

        private fun cacheFileName(source: IptvSource): String {
            if (source.isLocal) return source.url
            val requestUrl = IptvSourceUrl.parse(source.url).requestUrl
            val digest = MessageDigest.getInstance("SHA-256").digest(requestUrl.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return "iptv_source_cache/iptv_raw_$digest.txt"
        }

        private suspend fun download(source: IptvSource): String {
            val log = Logger.create("IptvRawRepository")
            log.d("获取直播源（${source.name}）")
            try {
                return IptvSourceUrl.parse(source.url).requestUrl.request { body -> body.string() } ?: ""
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                log.e("获取直播源（${source.name}）失败", ex)
                throw HttpException("获取订阅源失败，请检查网络连接", ex)
            }
        }
    }
}
