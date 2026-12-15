package top.yogiczy.mytv.core.data.repositories.epg

import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.IdentityHashMap
import java.util.TreeSet
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.candidates
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.channelKey
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.utils.Globals

/**
 * 轻量级启动热快照：仅保留首屏高频频道（收藏、最近观看、上次播放及前序频道）的近期节目，
 * 使冷启动在完整直播源与全量节目单反序列化完成前即可立即渲染真实节目信息。
 */
@OptIn(ExperimentalSerializationApi::class)
object EpgStartupSnapshotStore {
    private const val SNAPSHOT_FILE_NAME = "epg_startup_snapshot.v1.json"
    private val PAST_WINDOW_MS = TimeUnit.HOURS.toMillis(24)
    private val FUTURE_WINDOW_MS = TimeUnit.HOURS.toMillis(72)
    private val SAFETY_MARGIN_MS = TimeUnit.HOURS.toMillis(1)
    private val mutex = Mutex()

    @Serializable
    internal data class SourceStamp(
        val cacheFileName: String,
        val exists: Boolean,
        val modified: Long = 0L,
        val bytes: Long = 0L,
    )

    @Serializable
    internal data class HotGuideResult(
        val guide: EpgList,
        val windowEndAt: Long,
        val trimmedFuture: Boolean,
    )

    @Serializable
    private data class Snapshot(
        val iptvSourceUrl: String,
        val sources: List<SourceStamp>,
        val windowEndAt: Long,
        val trimmedFuture: Boolean,
        val guide: EpgList,
        val knownMissing: Set<String> = emptySet(),
    )

    fun selectionKey(channels: Iterable<Channel>): String {
        val entries = TreeSet<String>()
        for (channel in channels) {
            entries.add(channelKey(channel))
        }
        val digest = MessageDigest.getInstance("SHA-256")
        // Older projections discarded duplicate names.
        digest.update(2.toByte())
        for (entry in entries) {
            digest.update(entry.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun buildHotGuide(
        guide: EpgList,
        priorityChannels: Iterable<Channel>,
        now: Long = System.currentTimeMillis(),
    ): HotGuideResult {
        val windowStart = now - PAST_WINDOW_MS
        val windowEnd = now + FUTURE_WINDOW_MS
        val matched = Collections.newSetFromMap(IdentityHashMap<Epg, Boolean>())
        val missing = mutableSetOf<String>()
        for (channel in priorityChannels) {
            val options = guide.candidates(channel)
            if (options.isEmpty() && !guide.isInitializing) missing.add(channelKey(channel))
            matched.addAll(options)
        }
        var trimmedFuture = false
        val trimmed = buildList {
            for (epg in guide) {
                if (epg !in matched) continue
                val programmes = epg.programmeList.filter { programme ->
                    if (programme.startAt >= windowEnd) trimmedFuture = true
                    programme.endAt > windowStart && programme.startAt < windowEnd
                }
                if (programmes.isNotEmpty()) {
                    add(
                        if (programmes.size == epg.programmeList.size) epg
                        else epg.copy(programmeList = EpgProgrammeList(programmes))
                    )
                } else {
                    add(epg.copy(programmeList = EpgProgrammeList()))
                }
            }
        }
        return HotGuideResult(
            guide = EpgList(trimmed, knownMissing = missing),
            windowEndAt = windowEnd,
            trimmedFuture = trimmedFuture,
        )
    }

    suspend fun readIfValid(
        iptvSourceUrl: String,
        sources: List<EpgSource>,
        cacheDir: File = Globals.cacheDir,
        json: Json = Globals.json,
        now: Long = System.currentTimeMillis(),
    ): EpgList? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (iptvSourceUrl.isBlank() || sources.isEmpty()) return@withContext null
            val currentStamps = sources.map { sourceStamp(cacheDir, it) }
            if (currentStamps.none { it.exists }) return@withContext null
            val snapshotFile = AtomicFile(File(File(cacheDir, "epg_source_cache"), SNAPSHOT_FILE_NAME))
            val snapshot = try {
                snapshotFile.openRead().buffered().use { json.decodeFromStream<Snapshot>(it) }
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            } ?: return@withContext null

            if (snapshot.iptvSourceUrl != iptvSourceUrl) return@withContext null
            if (snapshot.sources != currentStamps) return@withContext null
            if (snapshot.guide.isEmpty() && snapshot.knownMissing.isEmpty()) return@withContext null
            if (snapshot.trimmedFuture && now >= snapshot.windowEndAt - SAFETY_MARGIN_MS) {
                return@withContext null
            }
            snapshot.guide.copy(knownMissing = snapshot.knownMissing)
        }
    }

    suspend fun write(
        iptvSourceUrl: String,
        sources: List<EpgSource>,
        guide: EpgList,
        priorityChannels: Iterable<Channel>,
        cacheDir: File = Globals.cacheDir,
        json: Json = Globals.json,
        now: Long = System.currentTimeMillis(),
    ) = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (iptvSourceUrl.isBlank() || sources.isEmpty()) return@withContext
            val stamps = sources.map { sourceStamp(cacheDir, it) }
            if (stamps.none { it.exists }) return@withContext
            val hot = buildHotGuide(guide, priorityChannels, now)
            val dir = File(cacheDir, "epg_source_cache")
            val snapshotFile = AtomicFile(File(dir, SNAPSHOT_FILE_NAME))
            if (hot.guide.isEmpty() && hot.guide.knownMissing.isEmpty()) {
                snapshotFile.delete()
                return@withContext
            }
            dir.mkdirs()
            val payload = Snapshot(
                iptvSourceUrl = iptvSourceUrl,
                sources = stamps,
                windowEndAt = hot.windowEndAt,
                trimmedFuture = hot.trimmedFuture,
                guide = hot.guide,
                knownMissing = hot.guide.knownMissing,
            )
            val output = try {
                snapshotFile.startWrite()
            } catch (_: IOException) {
                return@withContext
            }
            try {
                json.encodeToStream(payload, output)
                snapshotFile.finishWrite(output)
            } catch (_: Throwable) {
                snapshotFile.failWrite(output)
            }
        }
    }

    private fun sourceStamp(cacheDir: File, source: EpgSource): SourceStamp {
        val relative = source.cacheFileName(EpgRepository.PARSED_CACHE_EXTENSION)
        val file = File(cacheDir, relative)
        val atomic = AtomicFile(file)
        return try {
            atomic.openRead().use {
                SourceStamp(
                    cacheFileName = relative,
                    exists = true,
                    modified = file.lastModified(),
                    bytes = file.length(),
                )
            }
        } catch (_: IOException) {
            SourceStamp(cacheFileName = relative, exists = false)
        }
    }
}
