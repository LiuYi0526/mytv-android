package top.yogiczy.mytv.tv.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.mobile.MobileIptvSourcesPage
import top.yogiczy.mytv.tv.ui.mobile.MobileSourceRefresh
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileSourceManagementTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val isolated = object : ContextWrapper(context) {
        override fun getSharedPreferences(name: String?, mode: Int) =
            context.getSharedPreferences("mobile-source-management-test", Context.MODE_PRIVATE)
    }
    private lateinit var settings: SettingsViewModel
    private lateinit var refresh: MobileSourceRefresh
    private lateinit var playlist: File
    private lateinit var first: IptvSource
    private lateinit var second: IptvSource
    private var switches = 0
    private var reloads = 0
    private var resets = 0

    @Before fun prepare() {
        SP.init(isolated)
        SP.clear()
        playlist = File.createTempFile("mobile-source", ".m3u", context.cacheDir)
        playlist.writeText("#EXTM3U\n#EXTINF:-1,测试台\nhttp://example.invalid/live.m3u8\n")
        first = IptvSource("测试甲", playlist.path, isLocal = true)
        second = IptvSource("测试乙", playlist.path, isLocal = true)
        settings = SettingsViewModel()
    }

    @After fun cleanup() {
        SP.clear()
        SP.init(context)
        runBlocking {
            IptvRepository(first).clearCache()
            IptvRepository(second).clearCache()
        }
        playlist.delete()
    }

    private fun show(sources: IptvSourceList = IptvSourceList(listOf(first, second))) {
        settings.iptvSourceList = sources
        settings.iptvSourceCurrent = sources.firstOrNull() ?: IptvSource()
        compose.setContent {
            val scope = rememberCoroutineScope()
            refresh = remember { MobileSourceRefresh(scope) }
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    MobileIptvSourcesPage(
                        settings, refresh,
                        onReload = { switches++ },
                        onRefreshed = { reloads++ },
                        onAddressChanged = { resets++ },
                        onBack = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun tap(label: String) {
        compose.waitUntil(5_000) { compose.onNodeWithText(label).isDisplayed() }
        compose.onNodeWithText(label).assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    private fun icon(label: String) {
        compose.onNodeWithContentDescription(label).performClick()
        compose.waitForIdle()
    }

    @Test fun filtersPinDuringScrollAndReturnAfterSorting() {
        show(IptvSourceList(List(30) { first.copy(name = "订阅 $it") }))
        val list = compose.onNode(hasScrollToIndexAction())
        val filter = compose.onNodeWithText("启用中 30")
        fun filterTop() = filter.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val expanded = filterTop()
        list.performTouchInput { swipeUp(durationMillis = 600) }
        compose.waitForIdle()
        val pinned = filterTop()
        assertTrue(pinned < expanded)
        list.performTouchInput { swipeUp(durationMillis = 600) }
        compose.waitForIdle()
        assertEquals(pinned, filterTop(), 1f)
        icon("排序")
        filter.assertDoesNotExist()
        compose.onNodeWithContentDescription("完成").assertIsDisplayed()
        icon("完成")
        assertEquals(pinned, filterTop(), 1f)
        tap("已归档 0")
        compose.onNodeWithText("暂无归档").assertIsDisplayed()
        compose.onNodeWithContentDescription("刷新全部").assertDoesNotExist()
        tap("启用中 30")
        compose.onNodeWithContentDescription("排序").assertIsDisplayed()
        list.performScrollToIndex(0)
        list.performTouchInput { swipeDown(startY = height * .35f) }
        compose.waitForIdle()
        assertEquals(expanded, filterTop(), 1f)
    }

    @Test fun listAndSortViewportReachGestureArea() {
        show()
        fun assertFullHeight() {
            val viewport = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot
            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
            assertEquals(root.bottom, viewport.bottom, 1f)
        }
        assertFullHeight()
        icon("排序")
        assertFullHeight()
        icon("完成")
        assertFullHeight()
    }

    @Test fun invalidEditShowsMessageAndCancelKeepsOriginal() {
        show()
        icon("测试甲 更多操作")
        tap("编辑")
        compose.onNodeWithText("关联节目单").assertIsDisplayed()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(second.name)
        tap("仅保存")
        compose.onNodeWithText("订阅源名称已存在，请使用其他名称").assertIsDisplayed()
        fields[0].performTextReplacement("未保存的名称")
        compose.onNodeWithText("订阅源名称已存在，请使用其他名称").assertDoesNotExist()
        tap("取消")
        assertEquals(listOf(first, second), Configs.iptvSourceList.value)
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(0, reloads)
    }

    @Test fun longLinkOpensInSheetWithoutSwitchingSources() {
        val url = "https://example.invalid/${"folder/".repeat(15)}live.m3u?format=tv"
        val remote = second.copy(url = url, isLocal = false)
        show(IptvSourceList(listOf(first, remote)))
        compose.onNodeWithText("启用中 2").assertIsDisplayed()
        compose.onNodeWithText(url).assertIsDisplayed()
        icon("测试乙 更多操作")
        compose.onNodeWithText("订阅链接").assertIsDisplayed()
        compose.onNodeWithText("复制链接").assertIsDisplayed()
        compose.onNodeWithText("清除缓存").assertIsDisplayed()
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(0, switches)
    }

    @Test fun dragHandleMovesSourceAndKeepsCurrent() {
        show()
        icon("排序")
        val firstHandle = compose.onNodeWithContentDescription("拖动排序测试甲")
        val secondHandle = compose.onNodeWithContentDescription("拖动排序测试乙")
        val distance = secondHandle.fetchSemanticsNode().boundsInRoot.top - firstHandle.fetchSemanticsNode().boundsInRoot.top
        firstHandle.performTouchInput { swipe(center, center + Offset(0f, distance), 500) }
        compose.waitForIdle()
        icon("完成")
        assertEquals(listOf(second, first), Configs.iptvSourceList.value)
        assertEquals(first, Configs.iptvSourceCurrent)
    }

    @Test fun retryRefreshesOnlyFailedSource() {
        val content = playlist.readText()
        playlist.delete()
        show(IptvSourceList(listOf(first)))
        tap("刷新")
        compose.waitUntil(10_000) { refresh.failure(first) != null }
        playlist.writeText(content)
        tap("重试")
        compose.waitUntil(10_000) { reloads == 1 }
        assertNull(refresh.failure(first))
        assertEquals(1, refresh.revision(first))
    }

    @Test fun oldListsAndArchiveRoundTrip() {
        val old = Globals.json.decodeFromString<IptvSourceList>("""{"value":[{"name":"旧源","url":"https://example.invalid"}]}""")
        assertTrue(old.archived.isEmpty())
        val archived = old.archive(old.single())
        settings.iptvSourceList = archived
        val restored = SettingsViewModel().iptvSourceList
        assertEquals(archived, restored)
        assertTrue(restored.isEmpty())
        assertEquals(old, restored.restore(old.single()))
        assertEquals(IptvSourceList(), restored.remove(old.single()))
    }

    @Test fun reorderPersistsAndKeepsCurrent() {
        show()
        icon("排序")
        compose.onNodeWithContentDescription("上移测试甲").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf(first, second), Configs.iptvSourceList.value)
        icon("上移测试乙")
        icon("完成")
        assertEquals(listOf(second, first), Configs.iptvSourceList.value)
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(0, switches)
    }

    @Test fun archiveCurrentThenRestoreWithoutSwitchingBack() {
        show()
        icon("测试甲 更多操作")
        tap("归档")
        tap("归档")
        assertEquals(second, Configs.iptvSourceCurrent)
        assertEquals(listOf(first), Configs.iptvSourceList.archived)
        tap("已归档 1")
        tap("恢复")
        assertEquals(listOf(second, first), Configs.iptvSourceList.value)
        assertEquals(second, Configs.iptvSourceCurrent)
        assertEquals(1, switches)
    }

    @Test fun saveOnlyThenRefreshCurrent() {
        show(IptvSourceList())
        icon("添加订阅源")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(first.name)
        fields[1].performTextReplacement(first.url)
        tap("仅保存")
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(1, resets)
        assertEquals(0, reloads)
        assertNull(refresh.active)
        assertNull(runBlocking { IptvRepository(first).getCachedInfo() })
        icon("测试甲 更多操作")
        tap("编辑")
        tap("保存并刷新")
        compose.waitUntil(10_000) { reloads == 1 }
        assertEquals(1, refresh.revision(first))
        assertEquals(1, runBlocking { IptvRepository(first).getCachedInfo()?.channelCount })
    }

    @Test fun refreshAllSkipsArchiveAndFailedSaveKeepsEdit() {
        show(IptvSourceList(listOf(first), archived = listOf(second)))
        val refreshButton = compose.onNodeWithContentDescription("刷新全部")
        val addButton = compose.onNodeWithContentDescription("添加订阅源")
        assertTrue(refreshButton.fetchSemanticsNode().boundsInRoot.right <= addButton.fetchSemanticsNode().boundsInRoot.left)
        refreshButton.performTouchInput { click() }
        compose.waitUntil(10_000) { reloads == 1 }
        assertEquals(0, refresh.revision(second))
        val missing = first.copy(url = playlist.path + ".missing")
        compose.runOnIdle {
            refresh.save(settings, first, missing, true, { resets++ }, { reloads++ })
        }
        compose.waitUntil(10_000) { refresh.failure(missing) != null }
        assertEquals(missing, Configs.iptvSourceCurrent)
        assertEquals(listOf(missing), Configs.iptvSourceList.value)
        assertEquals(listOf(second), Configs.iptvSourceList.archived)
        assertEquals(1, reloads)
        assertEquals(1, resets)
    }

    @Test fun archiveLastAndRestore() {
        show(IptvSourceList(listOf(first)))
        icon("测试甲 更多操作")
        tap("归档")
        tap("归档")
        assertEquals(IptvSource(), Configs.iptvSourceCurrent)
        assertTrue(Configs.iptvSourceList.isEmpty())
        tap("已归档 1")
        tap("恢复")
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(listOf(first), Configs.iptvSourceList.value)
        assertTrue(Configs.iptvSourceList.archived.isEmpty())
        assertEquals(2, switches)
    }

    @Test fun saveAndRefreshOnlyNewSource() {
        show(IptvSourceList(listOf(first)))
        icon("添加订阅源")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(second.name)
        fields[1].performTextReplacement(second.url)
        tap("保存并刷新")
        compose.waitUntil(10_000) { refresh.revision(second) == 1 }
        assertEquals(0, refresh.revision(first))
        assertEquals(first, Configs.iptvSourceCurrent)
        assertEquals(0, reloads)
        assertEquals(0, resets)
    }
}
