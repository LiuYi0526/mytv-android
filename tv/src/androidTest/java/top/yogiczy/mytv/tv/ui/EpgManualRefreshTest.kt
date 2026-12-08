package top.yogiczy.mytv.tv.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.tv.material3.Text
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.LocalPopupState
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.material.PopupManager
import top.yogiczy.mytv.tv.ui.material.SnackbarUI
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.main.MainViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.subcategories.SettingsEpgSourceScreen
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

class EpgManualRefreshTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun updatingFromSettingsContinuesAfterReturningHome() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        MockWebServer().use { server ->
            server.start()
            val source = EpgSource("手动刷新测试源", server.url("/guide.xml").toString())
            val sources = EpgSourceList(listOf(source))
            val repository = EpgRepository(source)
            val playlist = File.createTempFile("epg-manual-", ".m3u", Globals.fileDir).apply {
                writeText("#EXTM3U\n#EXTINF:-1 tvg-id=\"test\",Test channel\nhttps://example.test/live.m3u8\n")
            }
            val subscription = IptvSource("Manual refresh", playlist.path, true, epgUrls = listOf(source.url))
            val releaseUpdate = CountDownLatch(1)
            var model: MainViewModel? = null
            try {
                val now = ZonedDateTime.now()
                val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.ROOT)
                val start = now.minusMinutes(10).format(formatter)
                val stop = now.plusMinutes(10).format(formatter)
                fun guide(title: String) = """
                    <tv>
                      <channel id="test"><display-name>Test channel</display-name></channel>
                      <programme channel="test" start="$start" stop="$stop"><title>$title</title></programme>
                    </tv>
                """.trimIndent()
                server.enqueue(MockResponse().setBody(guide("旧节目")))
                runBlocking { repository.getEpgList(forceRefresh = true) }
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        return if (releaseUpdate.await(8, TimeUnit.SECONDS)) {
                            MockResponse().setBody(guide("新节目"))
                        } else {
                            MockResponse().setResponseCode(503)
                        }
                    }
                }
                lateinit var viewModel: MainViewModel
                instrumentation.runOnMainSync {
                    SP.init(instrumentation.context)
                    Configs.cloudSyncAutoPull = false
                    Configs.iptvChannelFavoriteList = ChannelFavoriteList()
                    Configs.iptvSimilarChannelMerge = false
                    Configs.iptvSourceList = IptvSourceList(listOf(subscription))
                    Configs.iptvSourceCurrent = subscription
                    Configs.epgEnable = true
                    Configs.epgSourceList = sources
                    Configs.epgSourceCurrent = source
                    Configs.epgRefreshTimeThreshold = 0
                    Configs.epgPastDays = 7
                    viewModel = MainViewModel().also { model = it }
                }
                fun title(state: MainUiState) = (state as? MainUiState.Ready)
                    ?.epgList?.singleOrNull()?.programmeList?.singleOrNull()?.title
                val showSettings = mutableStateOf(true)
                compose.setContent {
                    val progress by viewModel.manualEpgProgress.collectAsState()
                    val state by viewModel.uiState.collectAsState()
                    MyTvTheme {
                        CompositionLocalProvider(
                            LocalPopupManager provides remember { PopupManager() },
                            LocalPopupState provides remember { mutableStateListOf() },
                        ) {
                            PopupHandleableApplication {
                                Box {
                                    if (showSettings.value) {
                                        SettingsEpgSourceScreen(
                                            currentEpgSourceProvider = { source },
                                            epgSourceListProvider = { sources },
                                            updateProgressProvider = { progress[it.url] },
                                            onUpdate = viewModel::updateEpgSource,
                                            onBackPressed = { showSettings.value = false },
                                        )
                                    } else {
                                        Text("首页 · ${title(state)}")
                                    }
                                    SnackbarUI()
                                }
                            }
                        }
                    }
                }
                compose.waitUntil(10_000) { title(viewModel.uiState.value) == "旧节目" }
                compose.onNodeWithText(source.name).performTouchInput { click() }
                compose.onNodeWithText("更新节目单").performScrollTo().performTouchInput { click() }
                compose.waitUntil(5_000) {
                    server.requestCount == 2 && source.url in viewModel.manualEpgProgress.value
                }
                repeat(2) { compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() } }
                compose.onNodeWithText("首页 · 旧节目").assertIsDisplayed()
                compose.onNodeWithText("正在刷新节目单：${source.name}", substring = true).assertIsDisplayed()
                releaseUpdate.countDown()
                compose.waitUntil(12_000) {
                    compose.onAllNodesWithText("首页 · 新节目").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("节目单已更新：${source.name}").assertIsDisplayed()
                assertEquals(2, server.requestCount)
            } finally {
                releaseUpdate.countDown()
                val scope = model?.viewModelScope
                instrumentation.runOnMainSync { scope?.cancel() }
                runBlocking {
                    scope?.coroutineContext?.get(Job)?.join()
                    repository.clearCache()
                    IptvRepository(subscription).clearCache()
                }
                instrumentation.runOnMainSync { SP.init(instrumentation.targetContext) }
                playlist.delete()
            }
        }
    }
}
