package top.yogiczy.mytv.tv.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavorite
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.utils.MobileChannelViewMode
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.mobile.MobileChannelText
import top.yogiczy.mytv.tv.ui.mobile.MobileChannelsTab
import top.yogiczy.mytv.tv.ui.mobile.MobileFavoritesTab
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MobileChannelBrowseTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun prepare() {
        SP.init(object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) =
                context.getSharedPreferences("channel-browse-test", Context.MODE_PRIVATE)
        })
        SP.clear()
    }

    @After fun cleanup() {
        SP.clear()
        SP.init(context)
    }

    @Test fun listRestoresOffsetAndResetsOnlyForNewGroup() = verifyReturn(MobileChannelViewMode.LIST)

    @Test fun gridRestoresOffsetAndResetsOnlyForNewGroup() = verifyReturn(MobileChannelViewMode.GRID)

    private fun verifyReturn(mode: MobileChannelViewMode) {
        val channels = ChannelList(List(80) { Channel(index = it, name = "测试频道$it", groupName = "新闻") })
        val groups = ChannelGroupList(listOf(ChannelGroup("新闻", channels)))
        val settings = SettingsViewModel().apply {
            uiShowChannelLogo = false
            uiMobileChannelViewMode = mode
        }
        val playerOpen = mutableStateOf(false)
        val recent = mutableStateOf(ChannelList())
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    val holder = rememberSaveableStateHolder()
                    if (!playerOpen.value) holder.SaveableStateProvider(0) {
                        MobileChannelsTab(
                            MainUiState.Ready(groups, groups), groups, recent.value,
                            EpgList(), Channel.EMPTY, ChannelFavoriteList(), settings, 0L,
                            onSelectChannel = {
                                playerOpen.value = true
                                recent.value = ChannelList(listOf(it))
                            },
                            onToggleFavorite = {}, onOpenSourceSettings = {}, onReload = {},
                        )
                    }
                }
            }
        }
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        list.performScrollToIndex(30)
        list.performTouchInput { swipe(center, center - Offset(0f, 60f), durationMillis = 600) }
        val target = compose.onNodeWithText("测试频道32", useUnmergedTree = true)
        val top = target.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithText("测试频道32").performClick()
        compose.runOnIdle { assertTrue(playerOpen.value) }
        target.assertDoesNotExist()
        compose.runOnIdle { playerOpen.value = false }
        assertEquals(top, target.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithText("新闻 (80)").performClick()
        compose.onNodeWithText("测试频道0").assertIsDisplayed()

        // Reveal the new group's thumb, then drag it down. A normal downward swipe stays at the top.
        compose.mainClock.autoAdvance = false
        try {
            list.performTouchInput {
                swipe(center, center - Offset(0f, 24.dp.toPx()), durationMillis = 400)
            }
            compose.mainClock.advanceTimeBy(160)
            list.performTouchInput {
                val x = width - 5.dp.toPx()
                swipe(Offset(x, 22.dp.toPx()), Offset(x, height * 0.6f), durationMillis = 350)
            }
            compose.mainClock.advanceTimeBy(400)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("测试频道0").assertIsNotDisplayed()
    }

    @Test fun favoritesKeepNumberAndLastPlayedWithoutLineBadges() {
        val line = ChannelLine("http://[2001:db8::1]/index.m3u8", catchup = "append", catchupSource = "?start={utc}")
        val channel = Channel(name = "国际赛事直播", index = 1966,
            lineList = ChannelLineList(listOf(line, ChannelLine("https://example.invalid/backup"))))
        val favorites = ChannelFavoriteList(listOf(ChannelFavorite(channel, "本地", "体育")))
        val settings = SettingsViewModel().apply {
            uiMobileChannelViewMode = MobileChannelViewMode.LIST
            iptvChannelFavoriteEnable = true
            iptvChannelLastPlay = channel
            uiShowChannelLogo = false
        }
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    MobileFavoritesTab(favorites, ChannelList(listOf(channel)), EpgList(), Channel.EMPTY,
                        settings, 0L, onSelectChannel = {}, onToggleFavorite = {}, onClearFavorites = {})
                }
            }
        }
        compose.onNodeWithText(channel.name).assertIsDisplayed()
        compose.onNodeWithText("1967").assertIsDisplayed()
        val last = compose.onNodeWithText("上次", useUnmergedTree = true).assertIsDisplayed()
        val name = compose.onNodeWithText(channel.name, useUnmergedTree = true)
        assertTrue(last.fetchSemanticsNode().boundsInRoot.right <= name.fetchSemanticsNode().boundsInRoot.left)
        for (label in listOf("IPv6", "2线", "回看", EpgDisplaySchedule.UNKNOWN_TITLE)) {
            compose.onNodeWithText(label, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun usesSecondLineForMissingGuideAndTruncatesAfterTwoLines() {
        val title = "国际乒联混合团体世界杯决赛"
        compose.setContent {
            MiuixTheme(colors = lightColorScheme()) {
                Column(Modifier.width(156.dp)) {
                    MobileChannelText(title, null, false, 0L, false)
                    MobileChannelText(title + "直播", EpgProgramme(0, 100, "体育新闻"), true, 50L, false)
                    MobileChannelText(title.repeat(3), EpgProgramme(0, 100, EpgDisplaySchedule.UNKNOWN_TITLE), true, 50L, false)
                    MobileChannelText(title + "实况", EpgProgramme(0, 100, EpgDisplaySchedule.LOADING_TITLE), true, 50L, true)
                }
            }
        }
        fun layout(text: String): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
            return results.single()
        }
        assertEquals(2, layout(title).lineCount)
        assertEquals(1, layout(title + "直播").lineCount)
        compose.onNodeWithText("体育新闻").assertIsDisplayed()
        val veryLong = layout(title.repeat(3))
        assertEquals(2, veryLong.lineCount)
        assertTrue(veryLong.isLineEllipsized(1))
        assertEquals(2, layout(title + "实况").lineCount)
        compose.onNodeWithText(EpgDisplaySchedule.UNKNOWN_TITLE).assertDoesNotExist()
        compose.onNodeWithText(EpgDisplaySchedule.LOADING_TITLE).assertDoesNotExist()
    }
}
