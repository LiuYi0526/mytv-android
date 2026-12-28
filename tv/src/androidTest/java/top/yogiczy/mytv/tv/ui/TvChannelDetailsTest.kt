package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.*
import top.yogiczy.mytv.core.data.entities.epg.*
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.screen.channels.ChannelsScreen
import top.yogiczy.mytv.tv.ui.screen.channels.components.ChannelsChannelItem
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.channel.components.ChannelItem
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched

@OptIn(ExperimentalTestApi::class)
class TvChannelDetailsTest {
    @get:Rule val compose = createComposeRule()
    private val channel = Channel(name = "测试新闻台", epgName = "测试新闻台", groupName = "新闻", index = 1,
        lineList = ChannelLineList((1..9).map {
            ChannelLine("https://example.test/live/$it.m3u8", name = "新闻线路 $it", catchup = "native")
        }))
    private val now = System.currentTimeMillis()
    private val guide = EpgList(listOf(Epg(listOf(channel.name), channelId = "news-hd", programmeList = EpgProgrammeList(listOf(
        EpgProgramme(now - 600000, now + 600000, "午间新闻"),
        EpgProgramme(now + 600000, now + 1200000, "环球视野"),
    )))))
    private var plays = 0

    private fun isolated(block: (SettingsViewModel) -> Unit) {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val old = SettingsViewModel.instance
        SP.init(instrument.context)
        val prefs = SP.getInstance(instrument.context)
        try {
            prefs.edit().clear().commit()
            Configs.uiShowChannelLogo = false
            val settings = SettingsViewModel()
            SettingsViewModel.instance = settings
            block(settings)
        } finally {
            SettingsViewModel.instance = old
            prefs.edit().clear().commit()
            SP.init(instrument.targetContext)
        }
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun focused(text: String) {
        compose.onNode(isFocused() and hasAnyDescendant(hasText(text)), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun allChannelsKeyboardMenuRestoresSecondCardAndShowsFavorite() = isolated { settings ->
        val other = channel.copy(name = "测试体育台", epgName = "测试体育台", index = 0)
        val groups = ChannelGroupList(listOf(ChannelGroup("新闻", ChannelList(listOf(other, channel)))))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    Box(Modifier.size(960.dp, 540.dp)) {
                        PopupHandleableApplication {
                            ChannelsScreen(channelGroupListProvider = { groups }, epgListProvider = { guide },
                                onChannelSelected = { plays++ },
                                onChannelFavoriteToggle = { target ->
                                    val favorites = settings.iptvChannelFavoriteList
                                    settings.iptvChannelFavoriteList = if (favorites.any { it.channel == target })
                                        ChannelFavoriteList()
                                    else ChannelFavoriteList(listOf(
                                        ChannelFavorite(target, settings.iptvSourceCurrent.name, target.groupName)))
                                })
                        }
                    }
                }
            }
        }
        focused(other.name)
        press(Key.DirectionRight)
        focused(channel.name)
        press(Key.L)
        compose.onNodeWithContentDescription("已收藏").assertIsDisplayed()
        assertEquals(channel, settings.iptvChannelFavoriteList.single().channel)
        press(Key.H)
        focused("观看直播")
        compose.onNodeWithText("频道详情").assertIsDisplayed()
        compose.onNodeWithText("环球视野").assertIsDisplayed()
        press(Key.Back)
        focused(channel.name)
        press(Key.L)
        compose.onNodeWithContentDescription("已收藏").assertDoesNotExist()
        assertEquals(0, plays)
    }

    @Test fun menuAndBackRestoreLineAndChannelWithoutTuning() = isolated { settings ->
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    Box(Modifier.size(960.dp, 540.dp)) {
                        PopupHandleableApplication {
                            ChannelsChannelItem(Modifier.testTag("channel-card").focusOnLaunched(), { channel }, { plays++ },
                                onChannelFavoriteToggle = {
                                    settings.iptvChannelFavoriteList = ChannelFavoriteList(listOf(
                                        ChannelFavorite(channel, settings.iptvSourceCurrent.name, "新闻")))
                                }, epgListProvider = { guide })
                        }
                    }
                }
            }
        }
        focused(channel.name)
        compose.onNodeWithContentDescription("已收藏").assertDoesNotExist()
        press(Key.L)
        val star = compose.onNodeWithContentDescription("已收藏").assertIsDisplayed().fetchSemanticsNode()
        val name = compose.onNodeWithText(channel.name).fetchSemanticsNode()
        val card = compose.onNodeWithTag("channel-card").fetchSemanticsNode().boundsInRoot
        assertEquals(20f, star.boundsInRoot.width, 0.5f)
        assertEquals(20f, star.boundsInRoot.height, 0.5f)
        assertEquals(6f, card.right - star.boundsInRoot.right, 0.5f)
        assertEquals(6f, star.boundsInRoot.top - card.top, 0.5f)
        assertTrue(star.boundsInRoot.left >= name.boundsInRoot.right)
        press(Key.Menu)
        focused("观看直播")
        compose.onNodeWithText("午间新闻").assertIsDisplayed()
        compose.onNodeWithText("环球视野").assertIsDisplayed()
        press(Key.DirectionDown)
        focused("节目单匹配")
        press(Key.Enter)
        compose.onNodeWithText("news-hd", substring = true).assertExists()
        press(Key.Enter)
        repeat(8) { press(Key.DirectionDown) }
        focused("新闻线路 8")
        press(Key.Enter)
        compose.onNodeWithText("线路详情").assertIsDisplayed()
        press(Key.Back)
        focused("新闻线路 8")
        press(Key.Back)
        focused(channel.name)
        assertEquals(0, plays)
        press(Key.Menu)
        press(Key.Enter)
        assertEquals(1, plays)
    }

    @Test fun liveCardUsesFavoriteSourceAndSkipsUnrelatedGuide() = isolated { settings ->
        val saved = channel.copy(index = -1)
        settings.iptvChannelFavoriteList = ChannelFavoriteList(listOf(ChannelFavorite(channel, "另一订阅", "收藏分组")))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    PopupHandleableApplication {
                        ChannelItem(Modifier.focusOnLaunched().size(124.dp, 103.dp), { saved },
                            showChannelLogoProvider = { true }, epgListProvider = { guide })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("已收藏").assertIsDisplayed()
        press(Key.H)
        compose.onNodeWithText("另一订阅 · 收藏分组").assertIsDisplayed()
        compose.onNodeWithText("午间新闻").assertDoesNotExist()
        press(Key.Back)
        focused(channel.name)
    }
}
