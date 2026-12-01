package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.tv.ui.material.PopupContent
import top.yogiczy.mytv.tv.ui.screensold.classicchannel.ClassicChannelScreen
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import kotlin.math.abs

@OptIn(ExperimentalTestApi::class)
class ClassicChannelLongNameTest {
    @get:Rule val compose = createComposeRule()
    private val channels = ChannelList(List(20) {
        Channel(name = "[$it 摔跤世锦赛] 10月31日 19:30 世界摔跤锦标赛半决赛 男子自由式57、74、79、92公斤级", index = it)
    })
    private val current = channels[10]
    private val short = Channel(name = "CCTV-1", index = 20)
    private fun showScreen(
        entries: ChannelList = channels,
        programmeTitle: ((Channel) -> String)? = null,
    ) {
        val playing = entries[10]
        val groups = ChannelGroupList(listOf(
            ChannelGroup("热门比赛", entries), ChannelGroup("短名称", ChannelList(listOf(short))),
        ))
        val now = System.currentTimeMillis()
        val epgs = if (programmeTitle != null) EpgList(entries.map { channel ->
            Epg(listOf(channel.name), programmeList = EpgProgrammeList(listOf(
                EpgProgramme(now - 60_000, now + 3_600_000, programmeTitle(channel)),
            )))
        }) else EpgList()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    Box(Modifier.width(960.dp).height(540.dp)) {
                        PopupContent(visibleProvider = { true }) {
                            ClassicChannelScreen(
                                channelGroupListProvider = { groups },
                                currentChannelProvider = { playing },
                                epgListProvider = { epgs },
                            )
                        }
                    }
                }
            }
        }
        awaitFocus(playing.name)
    }

    private fun awaitFocus(name: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().any { node ->
            generateSequence(node) { it.parent }
                .firstOrNull { it.config.contains(SemanticsProperties.Focused) }
                ?.config?.getOrNull(SemanticsProperties.Focused) == true
        }
    }

    private fun textLayout(name: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    @Test fun longNamesWithoutCurrentProgrammeWrapAndRemainCentered() {
        showScreen()
        assertEquals(2, textLayout(current.name).lineCount)
        assertTrue(!textLayout(current.name).hasVisualOverflow)
        assertEquals(2, textLayout(channels[11].name).lineCount)
        compose.onNodeWithText(EpgDisplaySchedule.UNKNOWN_TITLE).assertDoesNotExist()
        val before = compose.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes()
            .minBy { it.boundsInRoot.width * it.boundsInRoot.height }.boundsInRoot.center.y
        press(Key.DirectionDown)
        awaitFocus(channels[11].name)
        assertEquals(2, textLayout(channels[11].name).lineCount)
        val after = compose.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes()
            .minBy { it.boundsInRoot.width * it.boundsInRoot.height }.boundsInRoot.center.y
        assertTrue("Wrapped rows must stay centered", abs(after - before) < 2f)
    }

    @Test fun longNameGroupWidensWithinLimitAndShortGroupReturnsToCompactWidth() {
        showScreen()
        val wide = compose.onNodeWithText("热门比赛").fetchSemanticsNode().boundsInRoot.width
        assertTrue("Long names need a wider bounded panel: $wide", wide > 500f && wide <= 608f)
        press(Key.DirectionLeft)
        awaitFocus("热门比赛")
        press(Key.DirectionDown)
        awaitFocus("短名称")
        press(Key.DirectionRight)
        awaitFocus(short.name)
        compose.onNodeWithText(EpgDisplaySchedule.UNKNOWN_TITLE).assertIsDisplayed()
        val compact = compose.onNodeWithText("短名称").fetchSemanticsNode().boundsInRoot.width
        assertTrue("Short group should not inherit the wide panel: $compact", compact <= 380f && compact < wide)
    }

    @Test fun onlyPlayingChannelScrollsWhenTheNameExceedsTwoLines() {
        val entries = ChannelList(channels.map { it.copy(name = "${it.name} ".repeat(3).trimEnd()) })
        val playingName = entries[10].name
        val nextName = entries[11].name
        showScreen(entries = entries)

        assertEquals(1, textLayout(playingName).lineCount)
        assertTrue("The marquee must lay out the full name", !textLayout(playingName).hasVisualOverflow)
        assertEquals(2, textLayout(nextName).lineCount)
        assertTrue(textLayout(nextName).hasVisualOverflow)

        press(Key.DirectionDown)
        awaitFocus(nextName)
        assertEquals(1, textLayout(playingName).lineCount)
        assertEquals(2, textLayout(nextName).lineCount)
    }

    @Test fun currentProgrammeKeepsTheNameToOneLine() {
        showScreen { "正在直播的比赛" }
        compose.waitUntil(5_000) { textLayout(current.name).lineCount == 1 }
        assertEquals(1, textLayout(channels[11].name).lineCount)
        assertTrue(compose.onAllNodesWithText("正在直播的比赛").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun longProgrammeTitleShowsEllipsisWhenUnfocused() {
        val longTitle = "戀戀不忘的我們 第13集 - 頂配顏值男女共赴浪漫約會 回顧精彩片段 本週節目重播 "
            .repeat(3).trimEnd()
        val nextChannel = channels[11]
        showScreen { if (it == nextChannel) longTitle else "正在直播的比赛" }

        val layout = textLayout(longTitle)
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))

        press(Key.DirectionDown)
        awaitFocus(nextChannel.name)
        assertTrue("The focused title must lay out the full text for marquee", !textLayout(longTitle).hasVisualOverflow)

        press(Key.DirectionUp)
        awaitFocus(current.name)
        assertTrue(textLayout(longTitle).isLineEllipsized(0))
    }
}
