package top.yogiczy.mytv.tv.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.epg.EpgUpdateProgress
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.mobile.MobileEpgRefresh
import top.yogiczy.mytv.tv.ui.mobile.MobileEpgSourcesPage
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileEpgSourceManagementTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val isolated = object : ContextWrapper(context) {
        override fun getSharedPreferences(name: String?, mode: Int) =
            context.getSharedPreferences("mobile-epg-source-test", Context.MODE_PRIVATE)
    }
    private lateinit var settings: SettingsViewModel
    private val first = EpgSource("来源甲", "https://example.invalid/a.xml")
    private val second = EpgSource("来源乙", "https://example.invalid/b.xml.gz")
    private val bound = IptvSource("测试订阅", "https://example.invalid/live.m3u", epgUrls = listOf(first.url))
    private val progress = MutableStateFlow<Map<String, EpgUpdateProgress>>(emptyMap())
    private val requests = mutableListOf<EpgSource>()
    private var reloads = 0
    private var backs = 0
    private val open = mutableStateOf(true)

    @Before fun prepare() {
        SP.init(isolated)
        SP.clear()
        Configs.reconcileEpgCatalog()
        settings = SettingsViewModel()
        settings.epgSourceList = EpgSourceList(listOf(first, second))
        settings.epgSourceCurrent = first
        settings.iptvSourceList = IptvSourceList(listOf(bound))
        settings.iptvSourceCurrent = bound
    }

    @After fun cleanup() {
        SP.clear()
        SP.init(context)
    }

    private fun show() {
        compose.setContent {
            val scope = rememberCoroutineScope()
            val refresh = remember {
                MobileEpgRefresh(scope, progress) { source ->
                    requests.add(source)
                    progress.value = mapOf(source.url to EpgUpdateProgress())
                }
            }
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    if (open.value) {
                        MobileEpgSourcesPage(settings, refresh, onReload = { reloads++ }, onBack = {
                            backs++
                            open.value = false
                        })
                    }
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

    @Test fun listAndSortReachBottomAndKeepDefault() {
        show()
        fun assertFullHeight() {
            val viewport = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot
            assertEquals(compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom, viewport.bottom, 1f)
        }
        assertFullHeight()
        icon("排序")
        assertFullHeight()
        icon("上移来源乙")
        icon("完成")
        assertEquals(listOf(second, first), Configs.epgSourceList.value)
        assertEquals(first, Configs.epgSourceCurrent)
        assertEquals(0, reloads)
    }

    @Test fun linkedFilterAndDefaultSelectionKeepBinding() {
        show()
        tap("已关联 1")
        compose.onNodeWithText(first.url).assertIsDisplayed()
        compose.onNodeWithText(second.url).assertDoesNotExist()
        tap("全部 2")
        tap("来源乙")
        assertEquals(second, Configs.epgSourceCurrent)
        assertEquals(bound, Configs.iptvSourceCurrent)
        assertEquals(1, backs)
        assertEquals(1, reloads)
    }

    @Test fun editChecksDuplicateAndUpdatesBindingsWithoutDownload() {
        show()
        icon("来源甲 更多操作")
        tap("编辑")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[1].performTextReplacement(second.url)
        tap("仅保存")
        compose.onNodeWithText("节目单链接已存在，请直接选择已有节目单").assertIsDisplayed()
        val newUrl = "https://example.invalid/changed.xml"
        fields[1].performTextReplacement(newUrl)
        tap("仅保存")
        assertEquals(first.copy(url = newUrl), Configs.epgSourceCurrent)
        assertEquals(listOf(newUrl), Configs.iptvSourceCurrent.epgUrls)
        assertEquals(listOf(newUrl), Configs.iptvSourceList.first().epgUrls)
        assertTrue(requests.isEmpty())
        assertEquals(0, reloads)
    }

    @Test fun addAndRefreshOnlyNewSource() {
        show()
        icon("添加节目单来源")
        val extra = EpgSource("新来源", "https://example.invalid/new.xml.gz")
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement(extra.name)
        fields[1].performTextReplacement(extra.url)
        tap("保存并刷新")
        assertEquals(extra, Configs.epgSourceList.last())
        assertEquals(listOf(extra), requests)
        assertEquals(first, Configs.epgSourceCurrent)
        progress.value = emptyMap()
    }

    @Test fun deleteRequiresConfirmationAndRemovesBinding() {
        show()
        icon("来源甲 更多操作")
        tap("删除节目单来源")
        tap("取消")
        assertEquals(first, Configs.epgSourceCurrent)
        icon("来源甲 更多操作")
        tap("删除节目单来源")
        tap("删除")
        assertEquals(second, Configs.epgSourceCurrent)
        assertTrue(Configs.iptvSourceCurrent.epgUrls.isEmpty())
        assertEquals(1, reloads)
    }

    @Test fun batchRefreshWaitsForEachSourceAndContinuesAfterBack() {
        show()
        icon("刷新全部")
        assertEquals(listOf(first), requests)
        icon("返回")
        assertEquals(1, backs)
        compose.runOnIdle { progress.value = emptyMap() }
        compose.waitForIdle()
        assertEquals(listOf(first, second), requests)
        compose.runOnIdle { progress.value = emptyMap() }
        compose.waitForIdle()
        assertTrue(progress.value.isEmpty())
    }
}
