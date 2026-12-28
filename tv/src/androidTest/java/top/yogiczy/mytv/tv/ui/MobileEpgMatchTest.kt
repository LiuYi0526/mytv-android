package top.yogiczy.mytv.tv.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.entities.epg.*
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.mobile.LocalMobileGlassScene
import top.yogiczy.mytv.tv.ui.mobile.LocalPlaybackSheetHeight
import top.yogiczy.mytv.tv.ui.mobile.MobileEpgTab
import top.yogiczy.mytv.tv.ui.mobile.MobileGlassScene
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileEpgMatchTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun prepare() {
        SP.init(object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) =
                context.getSharedPreferences("epg-match-test", Context.MODE_PRIVATE)
        })
        SP.clear()
    }

    @After fun cleanup() {
        SP.clear()
        SP.init(context)
    }

    @Test fun partialCatchupUsesSelectedLineAndPreservesProgramme() = verifyPartialProgramme(false)

    @Test fun detectedDvrOverridesUnconfiguredPlayerLine() = verifyPartialProgramme(true)

    private fun verifyPartialProgramme(native: Boolean) {
        val now = java.time.LocalDate.now().atTime(10, 40).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val partial = EpgProgramme(now - 190 * 60_000, now - 160 * 60_000, "07:30节目", "部分节目简介")
        val line = if (native) ChannelLine("https://example.test/live2")
            else ChannelLine("https://example.test/PLTV/2", catchupWindowSeconds = 10800)
        val detected = if (native) top.yogiczy.mytv.core.data.utils.ChannelPlayback.withDvr(
            line, auto = true, cachedSeconds = 10800) else null
        val channel = Channel(name = "News", epgId = "tv1",
            lineList = ChannelLineList(listOf(ChannelLine("https://example.test/live"), line)))
        val settings = SettingsViewModel().apply { epgEnable = true }
        val guide = EpgList(listOf(Epg(channelId = "tv1", channelList = listOf("News"),
            programmeList = EpgProgrammeList(listOf(
                EpgProgramme(now - 220 * 60_000, partial.startAt, "过期节目"),
                partial, EpgProgramme(partial.endAt, now - 60_000, "完整节目"),
                EpgProgramme(now - 60_000, now + 60_000, "当前节目"),
            )))), sources = listOf(GuideSource("Guide", 1, GuideStatus.CACHE)))
        var played: EpgProgramme? = null
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    MobileEpgTab(ChannelList(listOf(channel)), channel, null, guide, EpgProgrammeReserveList(),
                        settings, now, playerLineIndex = 1, playerLine = detected, onPlayLiveChannel = {},
                        onPlayCatchup = { _, programme -> played = programme }, onToggleReserve = { _, _ -> })
                }
            }
        }
        compose.onNodeWithText("回看").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("过期节目").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(played == null) }
        compose.onNodeWithText("部分回看").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(partial.title).performClick()
        compose.runOnIdle { assertTrue(played == partial) }
    }

    private fun renderGuide(
        id: String,
        epgName: String,
        name: String,
        heightBelowVideo: Dp? = null,
        glass: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        val channel = Channel(name = name, epgId = id, epgName = epgName)
        val settings = SettingsViewModel().apply { epgEnable = true }
        val guide = EpgList(listOf(Epg(channelId = "tv1", channelList = listOf("News"),
            programmeList = EpgProgrammeList(listOf(EpgProgramme(now - 10000, now + 60000, "Newsroom",
                description = "A long news bulletin. ".repeat(80)))))),
            sources = listOf(GuideSource("Guide", 1, GuideStatus.CACHE)))
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    val backdrop = if (glass) rememberLayerBackdrop(onDrawUnderlay = { drawRect(Color.White) }) else null
                    val scene = remember(backdrop) { backdrop?.let(::MobileGlassScene) }
                    CompositionLocalProvider(
                        LocalPlaybackSheetHeight provides heightBelowVideo,
                        LocalMobileGlassScene provides scene,
                    ) {
                        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
                            MobileEpgTab(ChannelList(listOf(channel)), channel, null, guide, EpgProgrammeReserveList(),
                                settings, now, playerLineIndex = 0, onPlayLiveChannel = {}, onPlayCatchup = { _, _ -> },
                                onToggleReserve = { _, _ -> })
                        }
                    }
                }
            }
        }
    }

    private fun verifyLongProgramme(glass: Boolean) {
        val available = 320.dp
        renderGuide("tv1", "", "Channel", available, glass)
        compose.onNodeWithText("Newsroom").performTouchInput { longClick() }
        val title = compose.onNodeWithText("节目详情")
        title.assertIsDisplayed()
        val videoBottom = compose.onRoot().getUnclippedBoundsInRoot().bottom - available
        assertTrue(title.getUnclippedBoundsInRoot().top >= videoBottom)
        compose.onNodeWithText("观看直播").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("关闭").assertIsDisplayed().performClick()
        title.assertDoesNotExist()
    }

    @Test fun longProgrammeStaysBelowVideoWithGlass() = verifyLongProgramme(true)

    @Test fun longProgrammeStaysBelowVideoWithSolidHeader() = verifyLongProgramme(false)

    private fun show(id: String, epgName: String = "", name: String = "Channel") {
        renderGuide(id, epgName, name)
        compose.onNodeWithText("匹配详情").assertIsDisplayed().performClick()
        compose.waitUntil(5000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("节目单匹配详情")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun identifiesTheMatchingFieldAndSource() {
        show("tv1", "unused")
        compose.onNodeWithText("已通过 tvg-id 匹配").assertIsDisplayed()
        compose.onNodeWithText("tv1").assertIsDisplayed()
        compose.onNodeWithText("News").assertIsDisplayed()
        compose.onNodeWithText("Guide").performScrollTo().assertIsDisplayed()
        for (text in listOf("未命中 ID", "未命中名称", "覆盖时间", "正在播出", "匹配依据")) {
            compose.onNodeWithText(text).assertDoesNotExist()
        }
    }

    @Test fun fallbackToTvgNameShowsOnlyTheMissedId() {
        show("wrong", "News")
        compose.onNodeWithText("已通过 tvg-name 匹配").assertIsDisplayed()
        compose.onNodeWithText("未命中 ID").assertIsDisplayed()
        compose.onNodeWithText("wrong").assertIsDisplayed()
        compose.onNodeWithText("未命中名称").assertDoesNotExist()
        compose.onNodeWithText("tv1").assertIsDisplayed()
        compose.onNodeWithText("News").assertIsDisplayed()
    }

    @Test fun fallbackToChannelNameShowsBothMisses() {
        show("wrong", "obsolete", "News")
        compose.onNodeWithText("已通过频道名匹配").assertIsDisplayed()
        compose.onNodeWithText("wrong").assertIsDisplayed()
        compose.onNodeWithText("obsolete").assertIsDisplayed()
        compose.onNodeWithText("tv1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Guide").performScrollTo().assertIsDisplayed()
    }

    @Test fun anUnmatchedChannelStillHasDetails() {
        show("other")
        compose.onNodeWithText("未匹配").assertIsDisplayed()
        compose.onNodeWithText("未设置").assertIsDisplayed()
        compose.onNodeWithText("匹配 ID").assertDoesNotExist()
        compose.onNodeWithText("other").assertIsDisplayed()
    }
}
