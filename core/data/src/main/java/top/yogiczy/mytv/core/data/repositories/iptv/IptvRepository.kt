package top.yogiczy.mytv.core.data.repositories.iptv

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceCacheInfo
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceUrl
import top.yogiczy.mytv.core.data.repositories.iptv.parser.DefaultIptvParser
import top.yogiczy.mytv.core.data.repositories.iptv.parser.IptvParser
import top.yogiczy.mytv.core.data.repositories.iptv.parser.IptvParser.ChannelItem.Companion.toChannelGroupList
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.Logger
import kotlin.time.measureTimedValue

/**
 * 直播源数据获取
 */
class IptvRepository(private val source: IptvSource) {

    private val log = Logger.create("IptvRepository")
    private val sourceUrl = IptvSourceUrl.parse(source.url)
    private val rawRepository = IptvRawRepository(source.copy(url = sourceUrl.requestUrl))
    private val parsedFile = IptvSource.persistentCache(source.cacheFileName(PARSED_CACHE_EXTENSION))
    private val parsedCache = AtomicFile(parsedFile)
    private val legacyParsedFile = IptvSource.persistentCache(source.cacheFileName("v4.json"))
    private val legacyParsedCache = AtomicFile(legacyParsedFile)
    private val cacheLock = synchronized(cacheLocks) { cacheLocks.getOrPut(parsedFile.absolutePath) { Mutex() } }

    suspend fun getCachedInfo(): IptvSourceCacheInfo? = withContext(Dispatchers.IO) {
        IptvSourceCacheInfo.read(
            if (parsedFile.isFile) parsedFile else legacyParsedFile,
            if (source.isLocal) null else rawRepository.cachedFile,
        )
    }

    private fun isExpired(lastModified: Long, cacheTime: Long): Boolean {
        if (!parsedFile.isFile || parsedFile.length() == 0L) return true
        val rawModified = rawRepository.lastModified()
        // Parsing a prefetched playlist must not extend the freshness of its downloaded data.
        val downloadedAt = if (rawModified > 0) minOf(lastModified, rawModified) else lastModified
        val timeout = System.currentTimeMillis() - downloadedAt >=
            (if (source.isLocal) Long.MAX_VALUE else cacheTime)
        val rawChanged = lastModified < rawModified

        return timeout || rawChanged
    }

    private suspend fun refresh(
        cacheTime: Long,
        transform: suspend ((List<IptvParser.ChannelItem>) -> List<IptvParser.ChannelItem>) = { it -> it },
    ): String = rawRepository.readValidated(cacheTime) { raw ->
        val parser = IptvParser.instances.first { it.isSupport(sourceUrl.requestUrl, raw) }
        check(parser !is DefaultIptvParser) { "未知直播源格式，请使用 M3U 或 TXT" }

        log.d("开始解析直播源（${source.name}）...")
        measureTimedValue {
            val list = parser.parse(raw)
            Globals.json.encodeToString(withContext(Dispatchers.Default) {
                runCatching { transform(list) }
                    .getOrDefault(list)
                    .toChannelGroupList()
                    .also { groups -> check(groups.any { it.channelList.isNotEmpty() }) { "订阅源没有可用频道" } }
            })
        }.let {
            log.i("解析直播源（${source.name}）完成", null, it.duration)
            it.value
        }
    }

    private suspend fun transform(channelList: List<IptvParser.ChannelItem>): List<IptvParser.ChannelItem> =
        withContext(Dispatchers.IO) {
            if (source.transformJs.isNullOrBlank()) return@withContext channelList

            val context = org.mozilla.javascript.Context.enter()
            context.optimizationLevel = -1
            val result = runCatching {
                val scope = context.initStandardObjects()
                context.evaluateString(
                    scope, """
                    (function() {
                        var channelList = ${Globals.json.encodeToString(channelList)};
                        ${source.transformJs}
                        return JSON.stringify(main(channelList));
                    })();
                    """.trimIndent(), "JavaScript", 1, null
                ) as String
            }
            org.mozilla.javascript.Context.exit()

            if (result.isFailure) {
                log.e("转换直播源（${source.name}）错误: ${result.exceptionOrNull()}")
            }

            if (result.isSuccess) Globals.json.decodeFromString(result.getOrNull()!!)
            else channelList
        }

    /**
     * 获取直播源分组列表
     */
    suspend fun getChannelGroupList(cacheTime: Long): ChannelGroupList {
        try {
            if (!isExpired(parsedFile.lastModified(), cacheTime)) {
                readCachedChannelGroupList(parsedCache)?.let { return it }
            }

            val json = refresh(cacheTime) { transform(it) }

            val (groupList, duration) = measureTimedValue {
                Globals.json.decodeFromString<ChannelGroupList>(json)
            }
            // Validate the new result before replacing the last readable channel cache.
            withContext(Dispatchers.IO) {
                cacheLock.withLock {
                    currentCoroutineContext().ensureActive()
                    val output = parsedCache.startWrite()
                    try {
                        output.write(json.toByteArray(Charsets.UTF_8))
                        currentCoroutineContext().ensureActive()
                        parsedCache.finishWrite(output)
                    } catch (failure: Throwable) {
                        parsedCache.failWrite(output)
                        throw failure
                    }
                }
            }
            log.i("加载直播源（${source.name}）：${groupList.size}个分组，${groupList.sumOf { it.channelList.size }}个频道: $duration")
            return sourceUrl.applyTo(groupList)
        } catch (ex: Exception) {
            log.e("加载直播源（${source.name}）失败", ex)
            throw ex
        }
    }

    /** Readable data can still be displayed after its refresh deadline. Never downloads. */
    suspend fun getCachedChannelGroupList(): ChannelGroupList? =
        readCachedChannelGroupList(parsedCache) ?: readCachedChannelGroupList(legacyParsedCache)

    private suspend fun readCachedChannelGroupList(cache: AtomicFile): ChannelGroupList? = withContext(Dispatchers.IO) {
        try {
            val json = cacheLock.withLock { cache.openRead().bufferedReader().use { it.readText() } }
            if (json.isBlank()) null else sourceUrl.applyTo(Globals.json.decodeFromString<ChannelGroupList>(json))
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            null
        }
    }

    /** Emit old data first; a failed refresh leaves that emission available to the caller. */
    fun observeChannelGroupList(
        cacheTime: Long,
        onRefresh: () -> Unit = {},
    ): Flow<ChannelGroupList> = flow {
        val current = readCachedChannelGroupList(parsedCache)
        // Keep old channels visible during the parser upgrade, without treating them as reparsed.
        val cached = current ?: readCachedChannelGroupList(legacyParsedCache)
        if (cached != null) emit(cached)
        if (current == null || isExpired(parsedFile.lastModified(), cacheTime)) {
            onRefresh()
            emit(getChannelGroupList(cacheTime))
        }
    }

    suspend fun getEpgUrl(): String? = getEpgUrls().firstOrNull()

    suspend fun getEpgUrls(cacheTime: Long = Long.MAX_VALUE): List<String> {
        return try {
            val sourceData = rawRepository.getRaw(cacheTime)
            val parser = IptvParser.instances.first { it.isSupport(sourceUrl.requestUrl, sourceData) }
            parser.getEpgUrls(sourceData)
        } catch (ex: CancellationException) {
            throw ex
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            emptyList()
        }
    }

    /** Guide discovery is optional: an unavailable playlist must not prevent adding a source. */
    suspend fun withDetectedEpgUrls(cacheTime: Long = Long.MAX_VALUE): IptvSource {
        if (source.epgUrls.isNotEmpty()) return source
        val detected = withTimeoutOrNull(10_000) { getEpgUrls(cacheTime) }.orEmpty()
        return source.copy(epgUrls = detected)
    }

    suspend fun clearCache() {
        rawRepository.clearCache()
        withContext(Dispatchers.IO) {
            cacheLock.withLock {
                parsedCache.delete()
                legacyParsedCache.delete()
            }
        }
    }

    companion object {
        private const val PARSED_CACHE_EXTENSION = "v5.json"
        private val cacheLocks = mutableMapOf<String, Mutex>()
        suspend fun clearAllCache() = withContext(Dispatchers.IO) {
            IptvSource.oldCacheDir.deleteRecursively()
            IptvSource.cacheDir.deleteRecursively()
        }
    }
}
