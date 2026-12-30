package top.yogiczy.mytv.tv.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.BuildConfig
import top.yogiczy.mytv.tv.ui.mobile.MobileSettingsTab
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.update.UpdateViewModel
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileSettingsTabTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val bottomPadding = 88.dp
    private var opened = ""

    @Before fun prepare() {
        SP.init(object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) =
                context.getSharedPreferences("mobile-settings-tab-test", Context.MODE_PRIVATE)
        })
        SP.clear()
    }

    @After fun cleanup() {
        SP.clear()
        SP.init(context)
    }

    private fun show(dark: Boolean) {
        val settings = SettingsViewModel().apply {
            iptvSourceCurrent = IptvSource("超长订阅源名称".repeat(6), "https://example.invalid/live.m3u")
            epgSourceCurrent = EpgSource("超长节目单名称".repeat(6), "https://example.invalid/epg.xml")
        }
        compose.setContent {
            val update = remember { UpdateViewModel() }
            MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
                Scaffold {
                    MobileSettingsTab(
                        channelGroupList = ChannelGroupList(),
                        settingsViewModel = settings,
                        updateViewModel = update,
                        bottomContentPadding = bottomPadding,
                        onOpenSourceSettings = { opened = "channels" },
                        onOpenEpgSources = { opened = "epg" },
                        onCheckUpdate = { opened = "update" },
                        onReload = {},
                    )
                }
            }
        }
    }

    @Test fun darkSettingsShowsVersionAndBothSourceLinks() {
        show(dark = true)
        val version = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val bar = compose.onNodeWithTag("mobileSettingsTopBar")
        val expanded = bar.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val list = compose.onNode(hasScrollToIndexAction())
        list.performTouchInput { swipeUp(durationMillis = 600) }
        compose.waitForIdle()
        val collapsed = bar.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(collapsed.height < expanded.height)
        // Miuix keeps both title sizes composed during the transition.
        for (label in listOf("设置", version)) {
            assertTrue(compose.onAllNodesWithText(label).fetchSemanticsNodes().any {
                val bounds = it.boundsInRoot
                !bounds.isEmpty && collapsed.contains(bounds.center) &&
                    kotlin.math.abs(bounds.center.x - collapsed.center.x) < 2f
            })
        }
        // Start below the pinned bar, which overlaps the list on compact displays.
        list.performTouchInput { swipeDown(startY = height * .25f) }
        compose.waitForIdle()
        assertEquals(expanded.height, bar.fetchSemanticsNode().boundsInRoot.height, 1f)
        list.performScrollToNode(hasText("节目单来源管理"))
        compose.onNodeWithText("订阅源管理").assertIsDisplayed().performClick()
        assertEquals("channels", opened)
        compose.onNodeWithText("节目单来源管理").assertIsDisplayed().performClick()
        assertEquals("epg", opened)
    }

    @Test fun lightSettingsLastRowClearsFloatingNavigation() {
        show(dark = false)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("GitHub 镜像源"))
        list.performTouchInput { swipeUp() }
        compose.waitForIdle()
        val bottom = list.fetchSemanticsNode().boundsInRoot.bottom
        val last = compose.onNodeWithText("GitHub 镜像源").assertIsDisplayed().fetchSemanticsNode()
        assertTrue(last.boundsInRoot.bottom <= bottom - with(compose.density) { bottomPadding.toPx() })
        compose.onNodeWithText("检查更新").assertIsDisplayed().performClick()
        assertEquals("update", opened)
    }

    @Test fun playbackLabelSheetShowsStatusAndBadgeSwitches() {
        show(dark = true)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("播放标签与状态"))
        compose.onNodeWithText("播放标签与状态").assertIsDisplayed().performClick()
        compose.onNodeWithText("显示回看与时移标识").assertIsDisplayed()
    }

    @Test fun cloudSyncSubPageOpensWithProviderAndAutoPull() {
        show(dark = true)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("云同步"))
        compose.onNodeWithText("云同步").assertIsDisplayed().performClick()
        compose.onNodeWithText("云同步服务商").assertIsDisplayed()
        compose.onNodeWithText("启动时自动拉取").assertIsDisplayed()
    }

    @Test fun favoriteStartupSplitSeekStepsAndDebugSubPageAreAccessible() {
        show(dark = true)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("启用频道收藏"))
        compose.onNodeWithText("启用频道收藏").assertIsDisplayed()
        list.performScrollToNode(hasText("打开直接进入直播"))
        compose.onNodeWithText("打开直接进入直播").assertIsDisplayed()
        list.performScrollToNode(hasText("快退步长"))
        compose.onNodeWithText("快退步长").assertIsDisplayed()
        compose.onNodeWithText("快进步长").assertIsDisplayed()
        list.performScrollToNode(hasText("调试选项"))
        compose.onNodeWithText("调试选项").assertIsDisplayed().performClick()
        compose.onNodeWithText("显示 FPS 帧率浮窗").assertIsDisplayed()
        compose.onNodeWithText("显示实时播放参数").assertIsDisplayed()
    }

    @Test fun themeSubPageHostsDarkModeMonetAndPredictiveBack() {
        show(dark = true)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("主题设置"))
        compose.onNodeWithText("主题设置").assertIsDisplayed().performClick()
        compose.onNodeWithText("浅色模式").assertIsDisplayed()
        compose.onNodeWithText("深色模式").assertIsDisplayed()
        // The settings list underneath can also show “跟随系统” as the theme summary.
        val themeList = hasScrollToIndexAction() and hasAnyDescendant(hasText("浅色模式"))
        compose.onNode(hasText("跟随系统") and hasAnyAncestor(themeList)).assertIsDisplayed()
        compose.onNodeWithText("Monet 动态取色").assertIsDisplayed()
        val subList = compose.onAllNodes(hasScrollToIndexAction())[1]
        subList.performScrollToNode(hasText("预测性返回"))
        compose.onNodeWithText("滚动触底震动反馈").assertIsDisplayed()
        compose.onNodeWithText("预测性返回").assertIsDisplayed()
    }
}
