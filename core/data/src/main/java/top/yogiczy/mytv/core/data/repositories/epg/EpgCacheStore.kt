package top.yogiczy.mytv.core.data.repositories.epg

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.time.measureTime
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceCacheInfo
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.Logger

/** Stream the existing v3 cache format without allocating a whole-guide string. */
@OptIn(ExperimentalSerializationApi::class)
class EpgCacheStore(
    private val file: File,
    private val json: Json = Globals.json,
    projectionPath: File = File(file.path + ".projection"),
) {
    private val atomicFile = AtomicFile(file)
    private val validationFile = AtomicFile(File(file.path + ".validation"))
    private val projectionFile = AtomicFile(projectionPath)
    private val access = synchronized(caches) { caches.getOrPut(file.absolutePath) { Access() } }

    class CachedGuide internal constructor(
        val guide: EpgList,
        val expired: Boolean,
        val hasHttpValidator: Boolean,
        internal val path: String,
        internal val stamp: GuideStamp,
        internal val generation: Long,
    )

    @Serializable
    internal data class GuideStamp(val modified: Long, val bytes: Long)

    @Serializable
    private data class Validation(val stamp: GuideStamp, val checkedAt: Long, val validators: EpgValidators)

    @Serializable
    private data class Projection(val stamp: GuideStamp, val selectionKey: String, val guide: EpgList)

    private class Access {
        val mutex = Mutex()
        var generation = 0L
        var pendingProjection: Projection? = null
        var projectionJob: Job? = null
    }

    internal suspend fun readInfo(xmlCache: File): EpgSourceCacheInfo? = withContext(Dispatchers.IO) {
        val stamp = fileStamp()
        val info = EpgSourceCacheInfo.read(file, xmlCache) ?: return@withContext null
        // Read the committed files so the list can show the cache during a refresh.
        val validation = readValidation(stamp) { validationFile.baseFile.inputStream() }
            ?.takeIf { stamp.modified == info.updatedAt && stamp == fileStamp() }
        info.copy(httpValidator = validation?.validators?.httpValidator)
    }

    suspend fun readCached(
        refreshHour: Int,
        selectionKey: String? = null,
        retention: EpgHistoryRetention? = null,
        committedGuide: CachedGuide? = null,
        select: (EpgList) -> EpgList,
    ): CachedGuide? = access.mutex.withLock {
        withContext(Dispatchers.IO) {
            val stamp = guideStamp() ?: return@withContext null
            val validation = readValidation(stamp)
            val checkedAt = validation?.checkedAt ?: stamp.modified
            val fresh = committedGuide?.takeIf { it.matches(stamp) }?.guide
            val selected = readSelection(stamp, selectionKey, select, fresh) ?: return@withContext null
            CachedGuide(
                guide = retention?.trim(selected) ?: selected,
                expired = EpgCachePolicy.isExpired(checkedAt, refreshHour),
                hasHttpValidator = validation?.validators?.hasHttpValidator == true,
                path = file.absolutePath,
                stamp = stamp,
                generation = access.generation,
            )
        }
    }

    suspend fun getOrRefresh(
        refreshHour: Int = 0,
        forceRefresh: Boolean = false,
        onProgress: (EpgUpdateProgress) -> Unit = {},
        refresh: suspend () -> EpgList,
    ): EpgList = revalidate(refreshHour, forceRefresh, onProgress) { _, _ -> EpgRefreshResult.Updated(refresh()) }.guide

    internal suspend fun revalidate(
        refreshHour: Int,
        forceRefresh: Boolean,
        onProgress: (EpgUpdateProgress) -> Unit,
        displayed: CachedGuide? = null,
        checkHttpOnStartup: Boolean = false,
        selectionKey: String? = null,
        select: (EpgList) -> EpgList = { it },
        retention: EpgHistoryRetention? = null,
        refresh: suspend (EpgValidators?, () -> Unit) -> EpgRefreshResult,
    ): CachedGuide = access.mutex.withLock {
        withContext(Dispatchers.IO) {
            val stamp = if (forceRefresh) null else guideStamp()
            val validation = stamp?.let(::readValidation)
            val alreadyLoaded = displayed?.takeIf { stamp != null && it.matches(stamp) }
            var validators = validation?.validators
            val checkNow = checkHttpOnStartup && validators?.hasHttpValidator == true
            if (stamp != null && !checkNow && !EpgCachePolicy.isExpired(validation?.checkedAt ?: stamp.modified, refreshHour)) {
                onProgress(EpgUpdateProgress(EpgUpdateProgress.Stage.LOADING))
                val cached = alreadyLoaded?.guide
                    ?: readSelection(stamp, selectionKey, select)
                if (cached != null) return@withContext cachedGuide(retention?.trim(cached) ?: cached, stamp, validators)
                validators = null
            }
            if (validators?.hasHttpValidator == false) {
                // MTIME alone can miss a change, so periodically fetch a full guide.
                val age = System.currentTimeMillis() - requireNotNull(stamp).modified
                if (age !in 0 until TimeUnit.DAYS.toMillis(7)) validators = null
            }

            var history = emptyList<Epg>()
            var previousSummary = "无"
            fun collectHistory() {
                if (retention == null) return
                val previous = readGuide(forMerge = true) ?: return
                previousSummary = retention.summary(previous)
                history = retention.historyFrom(previous)
            }

            var result = refresh(validators, ::collectHistory)
            if (result == EpgRefreshResult.Unchanged && validation != null && validators != null) {
                val cached = alreadyLoaded?.guide ?: readSelection(stamp, selectionKey, select)
                if (cached != null) {
                    currentCoroutineContext().ensureActive()
                    writeValidation(validation.copy(checkedAt = System.currentTimeMillis()))
                    return@withContext cachedGuide(retention?.trim(cached) ?: cached, stamp, validators)
                }
                // A validator without a readable guide cannot fulfill the request.
                result = refresh(null, ::collectHistory)
            }
            check(result is EpgRefreshResult.Updated) { "节目单未返回可用内容" }
            check(result.guide.hasProgrammes()) { "获取节目单为空" }
            val (fresh, mergeDuration) = measureTimedValue {
                retention?.merge(result.guide, history) ?: result.guide
            }
            log.d("合并历史节目", duration = mergeDuration)
            onProgress(EpgUpdateProgress(EpgUpdateProgress.Stage.SAVING))
            currentCoroutineContext().ensureActive()
            val output = atomicFile.startWrite()
            try {
                val encoding = measureTime {
                    val buffered = output.buffered(WRITE_BUFFER_SIZE)
                    json.encodeToStream(fresh, buffered)
                    buffered.flush()
                }
                currentCoroutineContext().ensureActive()
                val commit = measureTime {
                    // Invalidate the old validators and projection before replacing their guide.
                    validationFile.delete()
                    invalidateProjection()
                    // AtomicFile closes the stream after syncing it.
                    atomicFile.finishWrite(output)
                }
                log.d("主缓存编码写入 ${encoding.inWholeMicroseconds} µs，同步提交 ${commit.inWholeMicroseconds} µs")
            } catch (failure: Throwable) {
                atomicFile.failWrite(output)
                throw failure
            }
            val updatedStamp = checkNotNull(guideStamp()) { "保存节目单缓存失败" }
            if (result.validators?.canValidate == true) {
                writeValidation(Validation(updatedStamp, System.currentTimeMillis(), result.validators))
            }
            if (retention != null) {
                log.i(
                    "历史节目合并 [${file.name}] 保留 ${retention.dayCount} 天，旧缓存 $previousSummary，" +
                        "可参与合并 ${retention.summary(history)}，新下载 ${retention.summary(result.guide)}，" +
                        "已写入 ${retention.summary(fresh)}",
                )
            }
            val selected = checkNotNull(readSelection(updatedStamp, selectionKey, select, fresh))
            cachedGuide(selected, updatedStamp, result.validators)
        }
    }

    suspend fun clear() = clear {}

    internal suspend fun clear(removeXml: () -> Unit) = access.mutex.withLock {
        withContext(Dispatchers.IO) {
            validationFile.delete()
            invalidateProjection()
            atomicFile.delete()
            removeXml()
        }
    }

    private fun guideStamp(): GuideStamp? = try {
        // openRead also recovers an interrupted AtomicFile write.
        atomicFile.openRead().use { fileStamp() }
    } catch (_: IOException) {
        null
    }

    private fun fileStamp() = GuideStamp(file.lastModified(), file.length())

    private fun CachedGuide.matches(currentStamp: GuideStamp) =
        path == file.absolutePath && stamp == currentStamp && generation == access.generation

    private fun cachedGuide(guide: EpgList, stamp: GuideStamp, validators: EpgValidators?) = CachedGuide(
        guide, expired = false, hasHttpValidator = validators?.hasHttpValidator == true,
        path = file.absolutePath, stamp = stamp, generation = access.generation,
    )

    private fun readSelection(
        stamp: GuideStamp,
        selectionKey: String?,
        select: (EpgList) -> EpgList,
        fresh: EpgList? = null,
    ): EpgList? {
        if (selectionKey != null && fresh == null) {
            val pending = access.pendingProjection
            if (pending?.stamp == stamp && pending.selectionKey == selectionKey) return pending.guide
            readProjection(stamp, selectionKey)?.let { return it }
        }
        val guide = fresh ?: readGuide() ?: return null
        val selected = select(guide)
        if (selectionKey != null) queueProjection(Projection(stamp, selectionKey, selected))
        return selected
    }

    private fun invalidateProjection() {
        access.generation++
        access.projectionJob?.cancel()
        access.pendingProjection = null
        projectionFile.delete()
    }

    private fun readValidation(stamp: GuideStamp, openRead: () -> InputStream = validationFile::openRead): Validation? = try {
        openRead().use { json.decodeFromStream<Validation>(it) }
            .takeIf { it.stamp == stamp && it.validators.canValidate }
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }

    private fun writeValidation(validation: Validation) {
        val output = try {
            validationFile.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            json.encodeToStream(validation, output)
            validationFile.finishWrite(output)
        } catch (_: IOException) {
            validationFile.failWrite(output)
        }
    }

    private fun readProjection(stamp: GuideStamp, selectionKey: String): EpgList? = try {
        projectionFile.openRead().buffered().use { json.decodeFromStream<Projection>(it) }
            .takeIf { it.stamp == stamp && it.selectionKey == selectionKey }
            ?.guide
    } catch (_: IOException) {
        null
    } catch (_: SerializationException) {
        null
    }

    private fun queueProjection(projection: Projection) {
        access.projectionJob?.cancel()
        access.pendingProjection = projection
        val generation = access.generation
        access.projectionJob = projectionScope.launch {
            try {
                // Encode and sync a separate file without holding up cache readers.
                val directory = checkNotNull(projectionFile.baseFile.parentFile)
                directory.mkdirs()
                val pending = File.createTempFile("epg-projection-", ".tmp", directory)
                try {
                    val writing = measureTime {
                        pending.outputStream().use { output ->
                            val buffered = output.buffered(WRITE_BUFFER_SIZE)
                            json.encodeToStream(projection, buffered)
                            buffered.flush()
                            output.fd.sync()
                        }
                    }
                    access.mutex.withLock {
                        if (access.generation == generation && access.pendingProjection === projection) {
                            // The temp file shares the target directory, so rename replaces it atomically.
                            synchronized(projectionCommitLock) {
                                if (file.isFile && fileStamp() == projection.stamp) {
                                    if (!pending.renameTo(projectionFile.baseFile)) {
                                        throw IOException("替换筛选节目单缓存失败")
                                    }
                                    log.d("筛选缓存编码写入并同步 ${writing.inWholeMicroseconds} µs")
                                }
                            }
                        }
                    }
                } finally {
                    pending.delete()
                }
            } catch (failure: IOException) {
                log.w("写入筛选节目单缓存失败", failure)
            } catch (failure: SerializationException) {
                log.w("编码筛选节目单缓存失败", failure)
            } finally {
                access.mutex.withLock {
                    if (access.pendingProjection === projection) access.pendingProjection = null
                }
            }
        }
    }

    private fun readGuide(forMerge: Boolean = false): EpgList? = try {
        val guide = atomicFile.openRead().buffered().use { json.decodeFromStream<EpgList>(it) }
        if (guide.hasProgrammes()) guide else {
            log.w("节目单主缓存没有节目 [${file.name}]")
            null
        }
    } catch (e: IOException) {
        if (e is FileNotFoundException && !file.exists() && !File(file.path + ".bak").exists()) {
            if (forMerge) log.i("未找到旧节目单主缓存 [${file.name}]")
        } else {
            log.w("读取节目单主缓存失败 [${file.name}] ${e.javaClass.simpleName}")
            // Do not overwrite possibly recoverable history on transient storage failures.
            if (forMerge) throw e
        }
        null
    } catch (e: SerializationException) {
        // Decoder messages can contain guide content. A fresh valid guide can repair a corrupt cache.
        log.w("节目单主缓存解析失败 [${file.name}] ${e.javaClass.simpleName}，${file.length()} 字节")
        null
    }

    private fun EpgList.hasProgrammes() = any { it.programmeList.isNotEmpty() }

    companion object {
        private const val WRITE_BUFFER_SIZE = 64 * 1024
        private val log = Logger.create("EpgCacheStore")
        private val caches = mutableMapOf<String, Access>()
        @OptIn(ExperimentalCoroutinesApi::class)
        private val projectionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        private val projectionCommitLock = Any()

        internal suspend fun clearDirectories(vararg directories: File) = withContext(Dispatchers.IO) {
            synchronized(projectionCommitLock) { directories.forEach { it.deleteRecursively() } }
        }
    }
}
