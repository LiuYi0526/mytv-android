package top.yogiczy.mytv.tv.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.tv.ui.material.PopupContent
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.mobile.MobilePlaybackLines
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineDetails
import top.yogiczy.mytv.tv.ui.screensold.channelline.components.ChannelLineItemList
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlayableVideo
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.trackSnapshot
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import java.io.File

@OptIn(ExperimentalTestApi::class)
class LineDetailsTest {
    @get:Rule val compose = createComposeRule()
    private val source = IptvSource(name = "本地样本", url = "https://example.invalid/test")
    private val first = ChannelLine("file:///first.ts", name = "当前线路")
    private val line = ChannelLine(
        url = "file:///demo.m3u8\$备用线路", licenseType = "org.w3.clearkey", licenseKey = "test-only",
    )
    private val lines = ChannelLineList(listOf(first, line))
    private var selected = -1

    @Test fun mobileLongPressOpensSheetWithoutSwitching() {
        compose.setContent {
            MiuixTheme(colors = darkColorScheme()) {
                Scaffold {
                    MobilePlaybackLines(source, null, Channel(lineList = lines), 0, false, { selected = it })
                }
            }
        }
        compose.onNodeWithText("备用线路").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("线路名称").assertIsDisplayed()
        compose.onNodeWithText("test-only").assertDoesNotExist()
        compose.onNodeWithText("显示密钥").performScrollTo().performClick()
        compose.onNodeWithText("test-only").assertExists()
        assertEquals(-1, selected)
    }

    @Test fun tvLongSelectRestoresOriginAfterClosing() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1.5f)) {
                MyTvTheme {
                    PopupHandleableApplication {
                        PopupContent(visibleProvider = { true }) {
                            ChannelLineItemList(source = source, lineListProvider = { lines },
                                currentLineProvider = { first }, onSelected = { selected = lines.indexOf(it) })
                        }
                    }
                }
            }
        }
        fun press(key: Key) {
            compose.onRoot().performKeyInput { pressKey(key) }
            compose.waitForIdle()
        }
        press(Key.DirectionDown)
        press(Key.L)
        compose.onNodeWithText("线路详情").assertIsDisplayed()
        assertEquals(-1, selected)
        press(Key.DirectionDown)
        press(Key.Back)
        compose.onNodeWithText("线路详情").assertDoesNotExist()
        compose.waitUntil(3000) {
            compose.onAllNodes(hasText("备用线路") and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
        press(Key.Enter)
        assertEquals(1, selected)
    }

    @Test fun optionsBelongToTheChosenLineAndSecretsAreMasked() {
        val request = line.copy(url = "https://example.invalid/demo.m3u8?q=one\$备用|User-Agent=TestUA",
            httpReferrer = "https://example.invalid/page", httpHeaders = mapOf("Cookie" to "private"))
        val rows = lineDetails(request, 1, source, null, null).flatMap { it.rows }.toMap()
        assertEquals("HLS", rows["流媒体格式"])
        assertEquals("https://example.invalid/demo.m3u8?q=one", rows["原始地址"])
        assertEquals("TestUA", rows["User-Agent"])
        assertEquals(request.httpReferrer, rows["Referer"])
        assertEquals("••••", rows["Cookie"])
        assertEquals("••••••••", rows["license_key"])
        assertFalse(rows.containsKey("最高规格"))
        assertNotEquals(source.lineCacheKey(line), source.copy(url = "other").lineCacheKey(line))
        assertNotEquals(source.lineCacheKey(request), source.lineCacheKey(request.copy(httpReferrer = "another")))
        assertEquals(source.lineCacheKey(request), source.lineCacheKey(request.copy(name = "改名")))
    }

    @Test fun cacheSurvivesReopenAndKeepsPeakSeparateFromActual() {
        val low = VideoPlayer.Metadata.Video(width = 1280, height = 720, mimeType = "video/avc")
        val high = low.copy(width = 3840, height = 2160, mimeType = "video/hevc", frameRate = 50f)
        val snapshot = checkNotNull(trackSnapshot(low, null, listOf(PlayableVideo(low), PlayableVideo(high)),
            emptyList(), emptyList(), VideoPlayer.RealtimeStats(), VideoPlayer.Metadata.VideoTrackMode.ADAPTIVE))
        assertTrue(snapshot.badges.any { "2160" in it })
        assertTrue(snapshot.played!!.contains("720"))
        assertEquals("2 视轨", snapshot.badges.last())
        assertEquals("自动（随网速）", snapshot.mode)
        val key = source.lineCacheKey(line)
        val file = File.createTempFile("test-lines", ".json", InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        try {
            runBlocking {
                LinePlaybackCache(file).record(key, snapshot).join()
                val disk = file.readText()
                assertFalse(disk.contains("demo.m3u8") || disk.contains("test-only"))
                val restored = LinePlaybackCache(file)
                assertEquals(snapshot, withTimeout(5000) { restored.records.first { key in it } }[key])
                restored.clear().join()
                assertTrue(restored.records.value.isEmpty())
                assertFalse(file.exists())
            }
        } finally {
            file.delete()
        }
    }
}

/** Optional second instrumentation process, following LineCatalogPlaybackTest. */
@OptIn(ExperimentalTestApi::class)
class RestoredLineCatalogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bothListsShowPersistedPeakWithoutStartingAPlayer() {
        val url = InstrumentationRegistry.getArguments().getString("catalogFromDisk")
        org.junit.Assume.assumeTrue(!url.isNullOrBlank())
        val fixture = IptvSource(url = "fixture")
        val local = ChannelLineList(listOf(ChannelLine(url!!, name = "双档测试")))
        var mobile by mutableStateOf(true)
        compose.setContent {
            if (mobile) {
                MiuixTheme(colors = darkColorScheme()) {
                    Scaffold {
                        MobilePlaybackLines(fixture, null, Channel(lineList = local), 0, false, {})
                    }
                }
            } else {
                MyTvTheme {
                    PopupHandleableApplication {
                        PopupContent(visibleProvider = { true }) {
                            ChannelLineItemList(source = fixture, lineListProvider = { local },
                                currentLineProvider = { local.first() })
                        }
                    }
                }
            }
        }
        val peak = hasText("480", substring = true) and hasText("2 视轨", substring = true)
        compose.waitUntil(5000) { compose.onAllNodes(peak).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(peak).assertIsDisplayed()
        compose.runOnIdle { mobile = false }
        compose.onNode(peak).assertIsDisplayed()
        compose.onRoot().performKeyInput { pressKey(Key.L) }
        compose.onNodeWithText("最高规格").assertExists()
        compose.onNodeWithText("上次实播").assertExists()
        compose.onNodeWithText("手动选择").assertExists()
    }
}
