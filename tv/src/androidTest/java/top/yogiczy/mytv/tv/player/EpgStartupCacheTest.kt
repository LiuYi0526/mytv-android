package top.yogiczy.mytv.tv.player

import android.util.AtomicFile
import android.util.Log
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.Deflater
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.recentProgramme
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgCacheStore
import top.yogiczy.mytv.core.data.repositories.epg.EpgParser
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.epg.EpgStartupSnapshotStore
import top.yogiczy.mytv.core.data.repositories.epg.EpgUpdateProgress
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.Logger
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.material.SnackbarData
import top.yogiczy.mytv.tv.ui.material.SnackbarUIState
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.main.MainViewModel
import top.yogiczy.mytv.tv.ui.utils.Configs

@RunWith(AndroidJUnit4::class)
class EpgStartupCacheTest {
    @Test fun compactOffsetDatesMatchTheLegacyFormatAndOnlyDisorderedSchedulesNeedReordering() = runBlocking {
        val xml = """
            <tv>
              <programme channel="ordered" start="20240229080000 +0800"><title>First</title></programme>
              <programme channel="mixed" start="20240229020000Z" stop="20240229030000Z"><title>Later</title></programme>
              <programme channel="ordered" start="20240229090000 +08:00" stop="20240229100000 +0800"><title>Second</title></programme>
              <programme channel="mixed" start="20240229080000 +08:00" stop="20240229090000 +0800"><title>Earlier</title></programme>
              <programme channel="mixed" start="20240230080000 +0800" stop="20240301090000 +0800"><title>Invalid</title></programme>
            </tv>
        """.trimIndent()
        val guide = EpgParser.fromXml(xml.byteInputStream())
        val ordered = guide.first { it.channelId == "ordered" }.programmeList
        val mixed = guide.first { it.channelId == "mixed" }.programmeList
        assertEquals(listOf("First", "Second"), ordered.map { it.title })
        assertEquals(listOf("Earlier", "Later"), mixed.map { it.title })
        assertEquals(ordered[0].startAt, mixed[0].startAt)
        assertEquals(ordered[1].startAt, ordered[0].endAt)
        assertEquals(mixed[1].startAt, ordered[1].endAt)
    }

    @Test fun startupShowsRefreshNoticeOnlyAfterDownloadBeginsAndDismissesItOnCompletion() = runBlocking {
        withRefreshSnackbar { snackbar ->
            GuideServer("").use { server ->
                server.setReply(xml("New guide").toByteArray(), headers = mapOf("ETag" to "\"v2\""))
                server.holdBody()
                startup(server) { model, _, jobs ->
                    withTimeout(10_000) { server.requested.await() }
                    assertEquals("Old guide", model.uiState.value.title())
                    withContext(Dispatchers.Main) {
                        assertTrue(snackbar.stackedMessages.isEmpty())
                        snackbar.show("正在刷新订阅源", SnackbarData(id = "subscription", duration = Long.MAX_VALUE, stacked = true))
                    }

                    server.respond()
                    withTimeout(5_000) {
                        while (!withContext(Dispatchers.Main) { snackbar.stackedMessages.size == 2 }) delay(10)
                    }
                    withContext(Dispatchers.Main) {
                        val (subscription, epg) = snackbar.stackedMessages
                        assertEquals("subscription", subscription.id)
                        assertTrue(epg.text.startsWith("正在刷新节目单："))
                        assertTrue(epg.leadingLoading)
                    }
                    assertEquals("Old guide", model.uiState.value.title())

                    server.sendBody()
                    withTimeout(10_000) { jobs.joinAll() }
                    assertEquals("New guide", model.uiState.value.title())
                    withContext(Dispatchers.Main) {
                        assertEquals(listOf("subscription"), snackbar.stackedMessages.map { it.id })
                    }
                }
            }
        }
    }

    @Test fun legacyGuideAndValidationMigrateWithoutRewritingOrDownloading() = runBlocking {
        withValidatedGuide { server, repository, cache, raw ->
            server.setReply(xml("Legacy").toByteArray(), headers = mapOf("ETag" to "\"legacy\""))
            repository.refreshGuide()
            val bytes = cache.readBytes()
            val modified = cache.lastModified()
            val legacy = File(EpgSource.cacheDir, cache.name)
            assertTrue(cache.renameTo(legacy))
            assertTrue(validationFile(cache).renameTo(validationFile(legacy)))

            val reopened = EpgRepository(server.source)
            val cached = requireNotNull(reopened.getCachedGuide(0) { it })
            assertEquals("Legacy", cached.guide.title())
            assertTrue(cached.hasHttpValidator)
            assertFalse(legacy.exists())
            assertFalse(validationFile(legacy).exists())
            assertEquals(modified, cache.lastModified())
            assertArrayEquals(bytes, cache.readBytes())
            assertEquals(1, server.requests.get())
            assertTrue(raw.isFile)
            server.setReply(status = 304)
            assertEquals("Legacy", reopened.getEpgList(displayed = cached, checkHttpOnStartup = true).title())
            assertEquals("\"legacy\"", server.lastRequest["if-none-match"])
        }
    }

    @Test fun legacyAtomicBackupSurvivesTemporaryFileEvictionAndMergesHistory() = runBlocking {
        withValidatedGuide { server, repository, cache, raw ->
            val history = programmeXml("Previous", today.minusDays(2))
            server.setReply(xml("Old", history).toByteArray())
            repository.refreshGuide()
            val legacy = File(EpgSource.cacheDir, cache.name)
            assertTrue(cache.renameTo(File(legacy.path + ".bak")))
            legacy.writeText("{")
            val migrated = EpgRepository(server.source)
            val before = requireNotNull(migrated.getCachedGuide(0, selectionKey = "test") { it })
            assertEquals(2, before.guide.single().programmeList.size)
            withTimeout(5_000) { while (!projectionFile(cache).isFile) delay(10) }
            assertTrue(projectionFile(cache).delete())
            assertTrue(raw.delete())
            assertFalse(legacy.exists())
            assertFalse(File(legacy.path + ".bak").exists())
            val reopened = EpgRepository(server.source)
            assertEquals(before.guide, requireNotNull(reopened.getCachedGuide(0) { it }).guide)
            server.setReply(xml("New").toByteArray())
            val merged = reopened.refreshGuide().guide.single()
            assertEquals(listOf("Previous", "New"), merged.programmeList.map { it.title })
            val diagnostic = Logger.history.last { it.message.startsWith("历史节目合并 [${cache.name}]") }.message
            assertTrue(diagnostic, diagnostic.contains("旧缓存 2 条"))
            assertTrue(diagnostic, diagnostic.contains("新下载 1 条"))
            assertTrue(diagnostic, diagnostic.contains("已写入 2 条 (${today.minusDays(2)} 至 $today)"))
            assertFalse(diagnostic.contains(server.url))
            legacy.writeText("stale")
            reopened.clearCache()
            assertFalse(cache.exists())
            assertFalse(legacy.exists())
            assertNull(EpgRepository(server.source).getCachedGuide(0) { it })
        }
    }

    @Test fun corruptHistoryLogsFailureWithoutExposingContentAndRecovers() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            cache.writeText("broken-private-content")
            server.setReply(xml("Repaired").toByteArray())
            assertEquals("Repaired", repository.refreshGuide().guide.title())
            val failure = Logger.history.last { it.message.startsWith("节目单主缓存解析失败 [${cache.name}]") }
            assertFalse(failure.message.contains("broken-private-content"))
            assertNull(failure.cause)
            assertEquals("Repaired", requireNotNull(repository.getCachedGuide(0) { it }).guide.title())
        }
    }

    @Test fun rollingThreeDayXmlRetainsSevenPreviousDaysAfterReopening() = runBlocking {
        withValidatedGuide { server, repository, _, _ ->
            fun guide(day: LocalDate) = buildString {
                append("""<tv><channel id="i-cable_110"><display-name>110 直播新聞台 *</display-name></channel>""")
                for (offset in -1L..1L) {
                    val date = day.plusDays(offset)
                    for (hour in 0..20 step 4) {
                        val start = xmlTime(date, hour)
                        val stop = if (hour == 20) xmlTime(date.plusDays(1), 0) else xmlTime(date, hour + 4)
                        append("""<programme channel="i-cable_110" start="$start" stop="$stop"><title>$date-$hour</title></programme>""")
                    }
                }
                append("</tv>")
            }
            for (daysAgo in 7L downTo 0L) {
                server.setReply(guide(today.minusDays(daysAgo)).toByteArray())
                repository.refreshGuide()
            }
            val reopened = EpgRepository(server.source)
            val cached = requireNotNull(reopened.getCachedGuide(0) { it }).guide.single()
            val expected = (-7L..1L).flatMap { day ->
                (0..20 step 4).map { hour -> "${today.plusDays(day)}-$hour" }
            }
            assertEquals(expected, cached.programmeList.map { it.title })
        }
    }

    @Test fun updatedXmlRetainsMissingHistoryAcrossCacheReadsAndRevalidation() = runBlocking {
        withValidatedGuide { server, repository, _, _ ->
            val historical = programmeXml("Five days ago", today.minusDays(5))
            val expired = programmeXml("Eight days ago", today.minusDays(8))
            val olderRevision = programmeXml("Old revision", today.minusDays(2))
            server.setReply(xml("Old guide", expired + historical + olderRevision).toByteArray(), headers = mapOf("ETag" to "\"v1\""))
            val previous = repository.getEpgList()
            assertEquals(listOf("Five days ago", "Old revision", "Old guide"), previous.single().programmeList.map { it.title })

            val corrected = programmeXml("Corrected revision", today.minusDays(2))
            server.setReply(xml("New guide", corrected).toByteArray(), headers = mapOf("ETag" to "\"v2\""))
            val refreshed = repository.getEpgList(forceRefresh = true)
            val expected = listOf("Five days ago", "Corrected revision", "New guide")
            assertEquals(expected, refreshed.single().programmeList.map { it.title })

            val reopened = EpgRepository(server.source)
            val cached = requireNotNull(reopened.getCachedGuide(0) { it })
            assertEquals(expected, cached.guide.single().programmeList.map { it.title })

            server.setReply(status = 304)
            val unchanged = reopened.getEpgList(displayed = cached, checkHttpOnStartup = true)
            assertEquals(expected, unchanged.single().programmeList.map { it.title })
            assertEquals("\"v2\"", server.lastRequest["if-none-match"])

            val shorter = EpgRepository(server.source, pastDays = 1).getCachedGuide(0) { it }
            assertEquals("New guide", requireNotNull(shorter).guide.title())
        }
    }

    @Test fun recordsGzippedGuideRefreshStageDurations() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            val channels = 1_000
            val programmesPerChannel = 120
            val firstStart = today.minusDays(1).atStartOfDay(ZoneId.systemDefault())
            val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.ROOT)
            val times = List(programmesPerChannel + 1) { firstStart.plusMinutes(it * 30L).format(formatter) }
            val output = ByteArrayOutputStream()
            GZIPOutputStream(output).bufferedWriter().use { writer ->
                writer.write("<tv>")
                repeat(channels) { channel ->
                    writer.write("<channel id=\"c$channel\"><display-name>Channel $channel</display-name></channel>")
                    repeat(programmesPerChannel) { programme ->
                        writer.write(
                            "<programme channel=\"c$channel\" start=\"${times[programme]}\" stop=\"${times[programme + 1]}\">" +
                                "<title>Programme $programme</title><desc>Schedule description for channel $channel.</desc></programme>",
                        )
                    }
                }
                writer.write("</tv>")
            }
            val body = output.toByteArray()
            server.setReply(body)
            val expectedCount = channels * programmesPerChannel
            assertEquals(expectedCount, repository.getEpgList(forceRefresh = true).sumOf { it.programmeList.size })

            val marks = mutableMapOf<EpgUpdateProgress.Stage, Long>()
            val refreshed = repository.refreshGuide(
                onProgress = { marks.putIfAbsent(it.stage, System.nanoTime()) },
            )
            assertEquals(expectedCount, refreshed.guide.sumOf { it.programmeList.size })
            fun select(guide: EpgList) = EpgList(guide.take(20))
            val reading = System.nanoTime()
            val selected = requireNotNull(repository.getCachedGuide(0, select = ::select))
            val selectedAt = System.nanoTime()
            assertEquals(20 * programmesPerChannel, selected.guide.sumOf { it.programmeList.size })
            val fromMemory = requireNotNull(repository.getCachedGuide(0, committedGuide = refreshed, select = ::select))
            val selectedFromMemoryAt = System.nanoTime()
            assertEquals(selected.guide, fromMemory.guide)
            val (preparing, downloading, parsing, saving, complete) = listOf(
                EpgUpdateProgress.Stage.PREPARING,
                EpgUpdateProgress.Stage.DOWNLOADING,
                EpgUpdateProgress.Stage.PARSING,
                EpgUpdateProgress.Stage.SAVING,
                EpgUpdateProgress.Stage.COMPLETE,
            ).map(marks::getValue)
            fun millis(start: Long, end: Long) = TimeUnit.NANOSECONDS.toMillis(end - start)
            Log.i(
                "EpgRefreshTiming",
                "programmes=$expectedCount gzipBytes=${body.size} connectMs=${millis(preparing, downloading)} " +
                    "downloadMs=${millis(downloading, parsing)} parseAndMergeMs=${millis(parsing, saving)} " +
                    "saveMs=${millis(saving, complete)} totalMs=${millis(preparing, complete)} " +
                    "readAndSelectMs=${millis(reading, selectedAt)} " +
                    "inMemorySelectMs=${millis(selectedAt, selectedFromMemoryAt)}",
            )
            compareAtomicWrites(cache, refreshed.guide)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun compareAtomicWrites(cache: File, guide: EpgList) {
        val file = File(cache.path + ".write-timing")
        val atomic = AtomicFile(file)
        fun checksum(input: File): ByteArray {
            val digest = MessageDigest.getInstance("SHA-256")
            input.inputStream().use { stream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest()
        }
        val expected = checksum(cache)

        fun sample(buffered: Boolean, round: Int) {
            val output = atomic.startWrite()
            val start = System.nanoTime()
            val commitStart: Long
            val committed: Long
            try {
                // Compare the previous direct stream and the new buffered stream on the same file.
                val sink = if (buffered) output.buffered(64 * 1024) else output
                Globals.json.encodeToStream(guide, sink)
                if (buffered) sink.flush()
                commitStart = System.nanoTime()
                atomic.finishWrite(output)
                committed = System.nanoTime()
            } catch (failure: Throwable) {
                atomic.failWrite(output)
                throw failure
            }
            assertArrayEquals(expected, checksum(file))
            if (round > 0) {
                Log.i(
                    "EpgAtomicWriteTiming",
                    "round=$round buffered=$buffered bytes=${file.length()} " +
                        "encodeWriteUs=${TimeUnit.NANOSECONDS.toMicros(commitStart - start)} " +
                        "syncCommitUs=${TimeUnit.NANOSECONDS.toMicros(committed - commitStart)}",
                )
            }
        }
        try {
            cache.copyTo(file)
            sample(buffered = false, round = 0)
            sample(buffered = true, round = 0)
            // Alternate the first writer in each timed pair.
            for (round in 1..4) {
                val bufferedFirst = round % 2 == 0
                sample(bufferedFirst, round)
                sample(!bufferedFirst, round)
            }
        } finally {
            atomic.delete()
        }
    }

    @Test fun expiredGuideAppearsBeforeDownloadCompletesAndIsReplacedOnSuccess() = runBlocking {
        GuideServer(xml("New guide")).use { server ->
            startup(server) { model, cache, jobs ->
                withTimeout(10_000) { server.requested.await() }
                assertEquals("Old guide", model.uiState.value.title())
                val oldModified = cache.lastModified()

                server.respond()
                withTimeout(15_000) { jobs.joinAll() }

                assertEquals("New guide", model.uiState.value.title())
                assertTrue(cache.lastModified() > oldModified)
                assertEquals("New guide", EpgCacheStore(cache).getOrRefresh {
                    error("Expected the new cache")
                }.single().programmeList.single().title)
                assertEquals(1, server.requests.get())
            }
        }
    }

    @Test fun httpFailureRetainsExpiredGuide() = runBlocking {
        verifyFailedRefresh(503, "Unavailable")
    }

    @Test fun emptyDownloadedGuideRetainsExpiredGuide() = runBlocking {
        verifyFailedRefresh(200, """<tv><channel id="test"><display-name>Test channel</display-name></channel></tv>""")
    }

    @Test fun freshGuideDoesNotTriggerDownload() = runBlocking {
        GuideServer(xml("Unexpected guide")).use { server ->
            startup(server, expired = false) { model, _, jobs ->
                withTimeout(10_000) { jobs.joinAll() }
                assertEquals("Old guide", model.uiState.value.title())
                assertEquals(0, server.requests.get())
            }
        }
    }

    @Test fun freshEtagGuideChecksAtStartupAndSurvivesChannelReload() = runBlocking {
        GuideServer("").use { server ->
            startup(server, expired = false, prepareCache = { repository ->
                server.setReply(xml("Old guide").toByteArray(), headers = mapOf("ETag" to "\"v1\""))
                server.respond()
                repository.getEpgList()
                server.holdResponse()
                server.setReply(xml("New guide").toByteArray(), headers = mapOf("ETag" to "\"v2\""))
            }) { model, _, _ ->
                withTimeout(10_000) { while (server.requests.get() < 2) delay(10) }
                val previous = model.uiState.value as MainUiState.Ready
                assertEquals("Old guide", previous.title())
                assertEquals("\"v1\"", server.lastRequest["if-none-match"])

                withContext(Dispatchers.Main) { model.init() }
                withTimeout(10_000) {
                    model.uiState.first { it is MainUiState.Ready && it.channelGroupList !== previous.channelGroupList }
                }
                server.respond()
                withTimeout(10_000) { model.uiState.first { it.title() == "New guide" } }
                assertEquals(2, server.requests.get())
            }
        }
    }

    @Test fun freshLastModifiedGuideChecksAtStartupAndKeepsCacheOn304() = runBlocking {
        withRefreshSnackbar { snackbar ->
            GuideServer("").use { server ->
                startup(server, expired = false, prepareCache = { repository ->
                    server.setReply(xml("Old guide").toByteArray(), headers = mapOf("Last-Modified" to lastModified))
                    server.respond()
                    repository.getEpgList()
                    server.setReply(status = 304)
                }) { model, _, jobs ->
                    withTimeout(10_000) { jobs.joinAll() }
                    assertEquals("Old guide", model.uiState.value.title())
                    assertEquals(2, server.requests.get())
                    assertEquals(lastModified, server.lastRequest["if-modified-since"])
                    withContext(Dispatchers.Main) {
                        assertFalse(snackbar.visible)
                        assertTrue(snackbar.stackedMessages.isEmpty())
                        assertEquals("", snackbar.currentData.text)
                    }
                }
            }
        }
    }

    @Test fun failedStartupCheckKeepsOldGuideAndDoesNotRepeatOnReload() = runBlocking {
        GuideServer("").use { server ->
            startup(server, prepareCache = { repository ->
                server.setReply(xml("Old guide").toByteArray(), headers = mapOf("ETag" to "\"v1\""))
                server.respond()
                repository.getEpgList()
                server.setReply("Unavailable".toByteArray(), status = 503)
            }) { model, _, jobs ->
                withTimeout(10_000) { jobs.joinAll() }
                assertEquals("Old guide", model.uiState.value.title())
                val reload = withContext(Dispatchers.Main) {
                    model.init()
                    model.viewModelScope.coroutineContext[Job]!!.children.toList()
                }
                withTimeout(10_000) { reload.joinAll() }
                assertEquals("Old guide", model.uiState.value.title())
                assertEquals(2, server.requests.get())
            }
        }
    }

    @Test fun freshGzipMtimeGuideWaitsForItsScheduledRefresh() = runBlocking {
        GuideServer("").use { server ->
            startup(server, expired = false, prepareCache = { repository ->
                server.setReply(gzip("Old guide", 10))
                server.respond()
                repository.getEpgList()
                server.setReply(gzip("New guide", 11))
            }) { model, _, jobs ->
                withTimeout(10_000) { jobs.joinAll() }
                assertEquals("Old guide", model.uiState.value.title())
                assertEquals(1, server.requests.get())
            }
        }
    }

    @Test fun firstLoadWaitsForDownloadWhenThereIsNoCache() = runBlocking {
        GuideServer(xml("New guide")).use { server ->
            startup(server, seedCache = false) { model, cache, jobs ->
                withTimeout(10_000) { server.requested.await() }
                assertNull(model.uiState.value.title())
                assertTrue(model.uiState.value.epgList.isInitializing)
                val channel = (model.uiState.value as MainUiState.Ready).channelGroupList.channelList.single()
                assertEquals(
                    EpgDisplaySchedule.LOADING_TITLE,
                    model.uiState.value.epgList.recentProgramme(channel)?.now?.title,
                )
                server.respond()
                withTimeout(15_000) { jobs.joinAll() }
                assertFalse(model.uiState.value.epgList.isInitializing)
                assertEquals("New guide", model.uiState.value.title())
                assertTrue(cache.isFile)
            }
        }
    }

    @Test fun failedFirstLoadSettlesFromLoadingTitleToUnknown() = runBlocking {
        val emptyXml = """<tv><channel id="test"><display-name>Test channel</display-name></channel></tv>"""
        GuideServer(emptyXml).use { server ->
            startup(server, seedCache = false) { model, _, jobs ->
                withTimeout(10_000) { server.requested.await() }
                val channel = (model.uiState.value as MainUiState.Ready).channelGroupList.channelList.single()
                assertEquals(
                    EpgDisplaySchedule.LOADING_TITLE,
                    model.uiState.value.epgList.recentProgramme(channel)?.now?.title,
                )
                server.respond()
                withTimeout(15_000) { jobs.joinAll() }
                assertFalse(model.uiState.value.epgList.isInitializing)
                assertEquals(
                    EpgDisplaySchedule.UNKNOWN_TITLE,
                    model.uiState.value.epgList.recentProgramme(channel)?.now?.title,
                )
            }
        }
    }

    @Test fun lowerPriorityCacheAppearsWhilePrimarySourceDownloads() = runBlocking {
        GuideServer(xml("Primary guide")).use { primary ->
            GuideServer(xml("Unexpected download")).use { fallback ->
                startup(primary, seedCache = false, fallback = fallback) { model, _, jobs ->
                    withTimeout(10_000) { primary.requested.await() }
                    assertEquals("Fallback guide", model.uiState.value.title())
                    primary.respond()
                    withTimeout(15_000) { jobs.joinAll() }
                    assertEquals("Primary guide", model.uiState.value.title())
                    assertEquals(0, fallback.requests.get())
                }
            }
        }
    }

    @Test fun etagTakesPriorityAnd304ReusesTheDisplayedGuide() = runBlocking {
        withValidatedGuide { server, repository, cache, raw ->
            server.setReply(xml("Old guide").toByteArray(), headers = mapOf("ETag" to "\"v1\"", "Last-Modified" to lastModified))
            repository.getEpgList()
            expireValidation(cache)
            val cached = requireNotNull(repository.getCachedGuide(0) { it })
            assertTrue(cached.expired)
            val updatedAt = cache.lastModified()
            val rawUpdatedAt = raw.lastModified()

            server.setReply(status = 304)
            val stages = mutableListOf<EpgUpdateProgress.Stage>()
            val guide = EpgRepository(server.source).getEpgList(
                displayed = cached,
                onProgress = { stages += it.stage },
                select = { error("The displayed guide should be reused") },
            )

            assertSame(cached.guide, guide)
            assertEquals("\"v1\"", server.lastRequest["if-none-match"])
            assertNull(server.lastRequest["if-modified-since"])
            assertEquals(updatedAt, cache.lastModified())
            assertEquals(rawUpdatedAt, raw.lastModified())
            assertFalse(EpgUpdateProgress.Stage.DOWNLOADING in stages)
            assertFalse(EpgUpdateProgress.Stage.PARSING in stages)
            assertFalse(requireNotNull(repository.getCachedGuide(0) { it }).expired)
            assertEquals("Old guide", repository.getEpgList().title())
            assertEquals(2, server.requests.get())
        }
    }

    @Test fun changedResponseIsParsedOnceAndFailedParseKeepsPreviousValidators() = runBlocking {
        withValidatedGuide { server, repository, cache, raw ->
            server.setReply(xml("Old guide").toByteArray(), headers = mapOf("ETag" to "\"v1\""))
            repository.getEpgList()
            expireValidation(cache)
            val oldGuide = cache.readBytes()
            val oldXml = raw.readBytes()

            server.setReply("<tv>".toByteArray(), headers = mapOf("ETag" to "\"broken\""))
            assertNotNull(runCatching { repository.getEpgList() }.exceptionOrNull())
            assertArrayEquals(oldGuide, cache.readBytes())
            assertArrayEquals(oldXml, raw.readBytes())
            assertEquals("\"v1\"", server.lastRequest["if-none-match"])

            server.setReply(xml("New guide").toByteArray(), headers = mapOf("ETag" to "\"v2\""))
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals("\"v1\"", server.lastRequest["if-none-match"])
            assertEquals(3, server.requests.get())

            expireValidation(cache)
            server.setReply(status = 304)
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals("\"v2\"", server.lastRequest["if-none-match"])
        }
    }

    @Test fun lastModifiedIsUsedWhenEtagIsMissing() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            server.setReply(gzip("Old guide", 10), headers = mapOf("Last-Modified" to lastModified))
            assertEquals("Old guide", repository.getEpgList().title())
            expireValidation(cache)
            server.setReply(status = 304)
            assertEquals("Old guide", repository.getEpgList().title())
            assertEquals(lastModified, server.lastRequest["if-modified-since"])
            assertNull(server.lastRequest["if-none-match"])
            expireValidation(cache)
            server.setReply(gzip("New guide", 10), headers = mapOf("Last-Modified" to lastModified))
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals(3, server.requests.get())
        }
    }

    @Test fun gzipMtimeFallbackSkipsAnUnchangedBodyAndReadsChangedResponseOnce() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            server.setReply(gzip("Old guide", 10))
            repository.getEpgList()
            expireValidation(cache)
            val cached = requireNotNull(repository.getCachedGuide(0) { it })
            assertSame(cached.guide, repository.getEpgList(displayed = cached))
            assertNull(server.lastRequest["if-none-match"])
            assertNull(server.lastRequest["if-modified-since"])
            assertNull(server.lastRequest["range"])
            assertEquals(2, server.requests.get())

            expireValidation(cache)
            server.setReply(gzip("New guide", 11))
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals(3, server.requests.get())
        }
    }

    @Test fun zeroGzipMtimeDownloadsAGuideWithoutUsingAValidator() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            server.setReply(gzip("Old guide", 0))
            repository.getEpgList()
            assertFalse(validationFile(cache).exists())
            assertTrue(cache.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)))
            server.setReply(gzip("New guide", 0))
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals(2, server.requests.get())
        }
    }

    @Test fun gzipMtimeRechecksContentAfterSevenDays() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            server.setReply(gzip("Old guide", 10))
            repository.getEpgList()
            assertEquals(gzip("Old guide", 10).size, gzip("New guide", 10).size)
            expireValidation(cache, downloadedDaysAgo = 8)
            server.setReply(gzip("New guide", 10))
            assertEquals("New guide", repository.getEpgList().title())
            assertEquals(2, server.requests.get())
        }
    }

    @Test fun manualRefreshAndClearedCacheDoNotSendOldValidators() = runBlocking {
        withValidatedGuide { server, repository, cache, raw ->
            server.setReply(xml("Old guide").toByteArray(), headers = mapOf("ETag" to "\"v1\""))
            repository.getEpgList()
            server.setReply(xml("New guide").toByteArray(), headers = mapOf("ETag" to "\"v2\""))
            assertEquals("New guide", repository.getEpgList(forceRefresh = true).title())
            assertNull(server.lastRequest["if-none-match"])
            repository.clearCache()
            assertFalse(cache.exists())
            assertFalse(raw.exists())
            assertFalse(validationFile(cache).exists())
            assertFalse(projectionFile(cache).exists())
            assertEquals("New guide", repository.getEpgList().title())
            assertNull(server.lastRequest["if-none-match"])
            assertEquals(3, server.requests.get())
        }
    }

    @Test fun projectionCacheReusesSelectedGuideUntilChannelSetOrGuideChanges() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            val twoChannelsXml = """
                <tv>
                  <channel id="test"><display-name>Test channel</display-name></channel>
                  <channel id="other"><display-name>Other channel</display-name></channel>
                  <programme channel="test" start="${xmlTime(today, 9)}" stop="${xmlTime(today, 10)}">
                    <title>Primary show</title>
                  </programme>
                  <programme channel="other" start="${xmlTime(today, 9)}" stop="${xmlTime(today, 10)}">
                    <title>Other show</title>
                  </programme>
                </tv>
            """.trimIndent()
            server.setReply(twoChannelsXml.toByteArray(), headers = mapOf("ETag" to "\"v1\""))
            val testChannel = Channel(name = "Test channel", epgId = "test")
            val otherChannel = Channel(name = "Other channel", epgId = "other")
            val keyOne = EpgStartupSnapshotStore.selectionKey(listOf(testChannel))
            val keyBoth = EpgStartupSnapshotStore.selectionKey(listOf(testChannel, otherChannel))

            val initial = repository.getEpgList(
                selectionKey = keyOne,
                select = { guide -> EpgList(guide.filter { it.channelId == "test" }) },
            )
            assertEquals(listOf("Primary show"), initial.map { it.programmeList.single().title })
            withTimeout(5_000) { while (!projectionFile(cache).isFile) delay(10) }

            val fromProjection = requireNotNull(
                repository.getCachedGuide(0, selectionKey = keyOne) {
                    error("Expected projection cache to bypass full guide select")
                }
            )
            assertEquals(listOf("Primary show"), fromProjection.guide.map { it.programmeList.single().title })

            val expanded = requireNotNull(
                repository.getCachedGuide(0, selectionKey = keyBoth) { guide -> guide }
            )
            assertEquals(2, expanded.guide.size)
        }
    }

    @Test fun manualRefreshProjectsTheCommittedGuideInMemoryAndIgnoresItOnceSuperseded() = runBlocking {
        withValidatedGuide { server, repository, cache, _ ->
            server.setReply(xml("First guide").toByteArray())
            val committed = repository.refreshGuide()
            assertTrue(cache.isFile)

            val selected = requireNotNull(
                repository.getCachedGuide(0, selectionKey = "first-selection", committedGuide = committed) { guide ->
                    assertSame(committed.guide, guide)
                    guide
                }
            )
            assertEquals("First guide", selected.guide.title())

            server.setReply(xml("Later guide").toByteArray())
            repository.refreshGuide()
            val latest = requireNotNull(
                repository.getCachedGuide(0, selectionKey = "latest-selection", committedGuide = committed) { it }
            )
            assertEquals("Later guide", latest.guide.title())
            withTimeout(5_000) { while (!projectionFile(cache).isFile) delay(10) }
            assertEquals(
                "Later guide",
                repository.getCachedGuide(0, selectionKey = "latest-selection") {
                    error("Expected only the latest projection")
                }?.guide?.title(),
            )
        }
    }

    @Test fun startupSnapshotWritesOnPublishAndInvalidatesWhenSourceCacheClears() = runBlocking {
        val fmt = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US)
        val now = System.currentTimeMillis()
        val liveGuideXml = """
            <tv>
              <channel id="test"><display-name>Test channel</display-name></channel>
              <programme channel="test" start="${fmt.format(java.util.Date(now - 1_800_000L))}" stop="${fmt.format(java.util.Date(now + 1_800_000L))}">
                <title>Live guide</title>
              </programme>
            </tv>
        """.trimIndent()
        GuideServer(liveGuideXml).use { server ->
            startup(
                server,
                expired = false,
                prepareCache = { repository ->
                    server.setReply(liveGuideXml.toByteArray(), headers = mapOf("ETag" to "\"v1\""))
                    server.respond()
                    repository.getEpgList()
                    server.setReply(status = 304)
                },
            ) { model, _, jobs ->
                withTimeout(10_000) { jobs.joinAll() }
                assertEquals("Live guide", model.uiState.value.title())

                val iptvUrl = Configs.iptvSourceCurrent.url
                val sources = Configs.epgSourceList.toList()
                val snapshot = EpgStartupSnapshotStore.readIfValid(
                    iptvSourceUrl = iptvUrl,
                    sources = sources,
                )
                assertNotNull(snapshot)
                assertEquals("Live guide", snapshot!!.title())

                val missing = Channel(name = "No listings", epgId = "missing")
                EpgStartupSnapshotStore.write(iptvUrl, sources, model.uiState.value.epgList, listOf(missing))
                val emptySnapshot = requireNotNull(EpgStartupSnapshotStore.readIfValid(iptvUrl, sources))
                    .copy(isInitializing = true)
                assertEquals(EpgDisplaySchedule.UNKNOWN_TITLE, emptySnapshot.recentProgramme(missing)?.now?.title)
                assertEquals(EpgDisplaySchedule.LOADING_TITLE,
                    emptySnapshot.recentProgramme(missing.copy(epgId = "another"))?.now?.title)

                EpgRepository(sources.first()).clearCache()
                assertNull(
                    EpgStartupSnapshotStore.readIfValid(
                        iptvSourceUrl = iptvUrl,
                        sources = sources,
                    )
                )
            }
        }
    }

    private suspend fun withValidatedGuide(
        test: suspend (GuideServer, EpgRepository, File, File) -> Unit,
    ) {
        GuideServer("").use { server ->
            val source = server.source
            val repository = EpgRepository(source)
            val cache = File(Globals.noBackupDir, source.cacheFileName("v3.json"))
            val raw = File(Globals.cacheDir, source.cacheFileName("xml"))
            server.respond()
            try {
                test(server, repository, cache, raw)
            } finally {
                repository.clearCache()
            }
        }
    }

    private val lastModified = "Wed, 25 Nov 2026 04:00:00 GMT"

    private fun EpgList.title() = single().programmeList.single().title

    private fun validationFile(cache: File) = File(cache.path + ".validation")

    private fun projectionFile(cache: File) = File(EpgSource.cacheDir, cache.name + ".projection")

    private fun expireValidation(cache: File, downloadedDaysAgo: Long? = null) {
        val file = validationFile(cache)
        val data = Globals.json.parseToJsonElement(file.readText()).jsonObject
        if (downloadedDaysAgo != null) {
            assertTrue(cache.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(downloadedDaysAgo)))
        }
        file.writeText(buildJsonObject {
            data.forEach { (key, value) -> put(key, value) }
            put("checkedAt", JsonPrimitive(0L))
            if (downloadedDaysAgo != null) {
                put("stamp", buildJsonObject {
                    put("modified", JsonPrimitive(cache.lastModified()))
                    put("bytes", JsonPrimitive(cache.length()))
                })
            }
        }.toString())
    }

    private fun gzip(title: String, mtime: Int): ByteArray {
        val output = ByteArrayOutputStream()
        // Keep equal-length XML fixtures equal in size across device zlib versions.
        object : GZIPOutputStream(output) {
            init { def.setLevel(Deflater.NO_COMPRESSION) }
        }.use { it.write(xml(title).toByteArray()) }
        return output.toByteArray().apply {
            for (offset in 0..3) this[4 + offset] = (mtime ushr (8 * offset)).toByte()
        }
    }

    private suspend fun withRefreshSnackbar(block: suspend (SnackbarUIState) -> Unit) {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val state = SnackbarUIState(scope)
        val previous = withContext(Dispatchers.Main) {
            (if (SnackbarUIState.isInitialized()) SnackbarUIState.I else null).also {
                SnackbarUIState.I = state
            }
        }
        try {
            block(state)
        } finally {
            withContext(Dispatchers.Main) {
                if (previous != null) SnackbarUIState.I = previous
                scope.cancel()
            }
        }
    }

    private suspend fun verifyFailedRefresh(status: Int, body: String) {
        GuideServer(body, status).use { server ->
            startup(server) { model, cache, jobs ->
                withTimeout(10_000) { server.requested.await() }
                assertEquals("Old guide", model.uiState.value.title())
                val oldModified = cache.lastModified()
                val oldBytes = cache.readBytes()

                server.respond()
                withTimeout(15_000) { jobs.joinAll() }

                assertEquals("Old guide", model.uiState.value.title())
                assertEquals(oldModified, cache.lastModified())
                assertArrayEquals(oldBytes, cache.readBytes())
                assertEquals(1, server.requests.get())
            }
        }
    }

    private suspend fun startup(
        server: GuideServer,
        expired: Boolean = true,
        seedCache: Boolean = true,
        fallback: GuideServer? = null,
        prepareCache: (suspend (EpgRepository) -> Unit)? = null,
        verify: suspend (MainViewModel, File, List<Job>) -> Unit,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val suffix = UUID.randomUUID().toString()
        val source = EpgSource("EPG startup $suffix", server.url)
        val fallbackSource = fallback?.let { EpgSource("EPG fallback $suffix", it.url) }
        val sources = listOfNotNull(source, fallbackSource)
        val repositories = sources.map { EpgRepository(it) }
        val cache = File(Globals.noBackupDir, source.cacheFileName("v3.json"))
        val playlist = File.createTempFile("epg-startup-", ".m3u", Globals.fileDir).apply {
            writeText("#EXTM3U\n#EXTINF:-1 tvg-id=\"test\",Test channel\nhttps://example.test/live.m3u8\n")
        }
        val subscription = IptvSource("EPG startup $suffix", playlist.path, true, epgUrls = sources.map { it.url })
        var model: MainViewModel? = null
        try {
            if (seedCache) {
                if (prepareCache != null) prepareCache(repositories.first())
                else EpgCacheStore(cache).getOrRefresh { EpgParser.fromXml(xml("Old guide").byteInputStream()) }
                if (expired) {
                    if (validationFile(cache).isFile) expireValidation(cache)
                    else assertTrue(cache.setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)))
                }
            }
            if (fallbackSource != null) {
                val fallbackCache = File(Globals.noBackupDir, fallbackSource.cacheFileName("v3.json"))
                EpgCacheStore(fallbackCache).getOrRefresh { EpgParser.fromXml(xml("Fallback guide").byteInputStream()) }
            }
            val (viewModel, jobs) = withContext(Dispatchers.Main) {
                SP.init(instrumentation.context)
                Configs.cloudSyncAutoPull = false
                Configs.iptvChannelFavoriteList = ChannelFavoriteList()
                Configs.iptvSimilarChannelMerge = false
                Configs.iptvSourceList = IptvSourceList(listOf(subscription))
                Configs.iptvSourceCurrent = subscription
                Configs.epgEnable = true
                Configs.epgSourceList = EpgSourceList(sources)
                Configs.epgSourceCurrent = source
                Configs.epgRefreshTimeThreshold = 0
                Configs.epgPastDays = 7
                val vm = MainViewModel().also { model = it }
                vm to vm.viewModelScope.coroutineContext[Job]!!.children.toList()
            }
            withTimeout(10_000) { viewModel.uiState.first { it is MainUiState.Ready } }
            verify(viewModel, cache, jobs)
        } finally {
            server.respond()
            server.sendBody()
            val scope = model?.viewModelScope
            withContext(Dispatchers.Main) { scope?.cancel() }
            scope?.coroutineContext?.get(Job)?.join()
            withContext(Dispatchers.Main) { SP.init(instrumentation.targetContext) }
            repositories.forEach { it.clearCache() }
            IptvRepository(subscription).clearCache()
            playlist.delete()
        }
    }

    private fun MainUiState.title(): String? {
        val ready = this as? MainUiState.Ready ?: return null
        val channel = ready.channelGroupList.channelList.singleOrNull() ?: return null
        return ready.epgList.match(channel)?.programmeList?.singleOrNull()?.title
    }

    private val today = LocalDate.now()

    private fun xmlTime(day: LocalDate, hour: Int): String = day.atTime(hour, 0).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.ROOT))

    private fun programmeXml(title: String, day: LocalDate) = """
          <programme channel="test" start="${xmlTime(day, 9)}" stop="${xmlTime(day, 10)}">
            <title>$title</title>
          </programme>
    """.trimIndent()

    private fun xml(title: String, history: String = "") = """
        <tv>
          <channel id="test"><display-name>Test channel</display-name></channel>
          ${programmeXml(title, today)}
          $history
        </tv>
    """.trimIndent()

    private class GuideServer(body: String, status: Int = 200) : Closeable {
        private data class Reply(val bytes: ByteArray, val status: Int, val headers: Map<String, String>)
        private val reply = AtomicReference(Reply(body.toByteArray(), status, emptyMap()))
        private val received = CopyOnWriteArrayList<Map<String, String>>()
        private val socket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        private val gate = AtomicReference(CountDownLatch(1))
        @Volatile private var bodyGate = CountDownLatch(0)
        val url = "http://127.0.0.1:${socket.localPort}/guide.xml"
        val source = EpgSource("EPG validation ${UUID.randomUUID()}", url)
        val requests = AtomicInteger()
        val requested = CompletableDeferred<Unit>()
        val lastRequest: Map<String, String> get() = received.last()
        private val worker = thread(isDaemon = true, name = "EpgStartupCacheTest") {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { client ->
                        val input = client.getInputStream().bufferedReader()
                        input.readLine()
                        val headers = buildMap {
                            while (true) {
                                val header = input.readLine()?.takeIf { it.isNotEmpty() } ?: break
                                put(header.substringBefore(':').lowercase(), header.substringAfter(':').trim())
                            }
                        }
                        val responseGate = gate.get()
                        received.add(headers)
                        requests.incrementAndGet()
                        requested.complete(Unit)
                        if (!responseGate.await(10, TimeUnit.SECONDS)) return@use
                        val current = reply.get()
                        client.getOutputStream().apply {
                            write(buildString {
                                append("HTTP/1.1 ${current.status} Test\r\nContent-Length: ${current.bytes.size}\r\nConnection: close\r\n")
                                current.headers.forEach { (name, value) -> append("$name: $value\r\n") }
                                append("\r\n")
                            }.toByteArray())
                            flush()
                            if (!bodyGate.await(10, TimeUnit.SECONDS)) return@use
                            write(current.bytes)
                            flush()
                        }
                    }
                } catch (_: java.io.IOException) { }
            }
        }

        fun setReply(body: ByteArray = byteArrayOf(), status: Int = 200, headers: Map<String, String> = emptyMap()) {
            reply.set(Reply(body, status, headers))
        }

        fun holdResponse() {
            gate.set(CountDownLatch(1))
        }

        fun respond() = gate.get().countDown()

        fun holdBody() { bodyGate = CountDownLatch(1) }
        fun sendBody() = bodyGate.countDown()

        override fun close() {
            respond()
            sendBody()
            socket.close()
            worker.join(2_000)
        }
    }
}
