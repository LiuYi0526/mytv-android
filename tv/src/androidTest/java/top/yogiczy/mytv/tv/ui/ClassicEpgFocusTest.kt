package top.yogiczy.mytv.tv.ui

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import top.yogiczy.mytv.tv.ui.material.PopupContent
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.screensold.classicchannel.ClassicChannelScreen
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Uses the real channel -> EPG transition, including its focus exit handler. */
@OptIn(ExperimentalTestApi::class)
class ClassicEpgFocusTest {
    @get:Rule val compose = createComposeRule()

    private val current = Channel(name = "Focus channel", epgName = "Focus channel", index = 0)
    private val channels = ChannelList(listOf(current))
    private val group = ChannelGroup("Focus group", channels)
    private val now = System.currentTimeMillis()
    private val live = EpgProgramme(now - 60_000, now + 1_800_000, "Current live programme")
    private val next = EpgProgramme(live.endAt, live.endAt + 1_800_000, "Next programme")
    private val yesterday = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
    }.timeInMillis
    private val replay = EpgProgramme(yesterday, yesterday + 1_800_000, "Replayed programme")
    private var revision by mutableIntStateOf(0)
    private var visible by mutableStateOf(true)
    private var guideProgrammes by mutableStateOf<List<EpgProgramme>?>(null)
    private var playbackCount = 0
    private var reserveCount = 0
    private var selectedLiveChannel: Channel? = null

    private fun showScreen(
        programmes: List<EpgProgramme>?, playback: EpgProgramme? = null, withPopupHost: Boolean = false,
        viewportWidth: Dp = 960.dp,
        guideChannel: Channel = current,
    ) {
        guideProgrammes = programmes
        val guideGroup = if (guideChannel == current) group
            else ChannelGroup(group.name, ChannelList(listOf(current, guideChannel)))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    val panelContent: @Composable () -> Unit = {
                        Box(Modifier.width(viewportWidth).height(540.dp)) {
                            PopupContent(visibleProvider = { visible }, onDismissRequest = { visible = false }) {
                                ClassicChannelScreen(
                                    channelGroupListProvider = { ChannelGroupList(listOf(guideGroup)) },
                                    currentChannelProvider = { current },
                                    // Metadata changes recompose the EPG without changing its rows.
                                    epgListProvider = {
                                        EpgList(guideProgrammes?.let {
                                            listOf(Epg(listOf(guideChannel.epgName), logo = "revision:$revision",
                                                programmeList = EpgProgrammeList(it)))
                                        }.orEmpty())
                                    },
                                    currentPlaybackEpgProgrammeProvider = { playback },
                                    playbackLineProvider = { ChannelLine("https://example.test/PLTV/1") },
                                    onEpgProgrammePlayback = { _, _ -> playbackCount++ },
                                    onChannelSelected = { selectedLiveChannel = it },
                                    onEpgProgrammeReserve = { _, _ -> reserveCount++ },
                                    onClose = { visible = false },
                                )
                            }
                        }
                    }
                    if (withPopupHost) PopupHandleableApplication { panelContent() }
                    else panelContent()
                }
            }
        }
        focusChannels()
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun focusChannels() {
        // The default panel opens directly on channels; the group name is a header.
        awaitFocused(current.name)
    }

    private fun label(programme: EpgProgramme) = programme.title

    private fun isTextFocused(text: String): Boolean {
        // The channel's name is also displayed in the non-focusable info panel.
        val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.any { node ->
            val focusTarget = generateSequence(node) { it.parent }
                .firstOrNull { it.config.contains(SemanticsProperties.Focused) }
            node.boundsInRoot.width > 0 && node.boundsInRoot.height > 0 &&
                focusTarget?.config?.getOrNull(SemanticsProperties.Focused) == true
        }
    }

    private fun awaitFocused(text: String) {
        try {
            compose.waitUntil(5_000) { isTextFocused(text) }
        } catch (failure: Throwable) {
            val focused = compose.onAllNodes(isFocused(), useUnmergedTree = true)
                .fetchSemanticsNodes().joinToString { "${it.boundsInRoot}: ${it.config}" }
            throw AssertionError("Expected focus on '$text'; focused nodes: $focused", failure)
        }
    }

    private fun currentPlaceholderRow(): SemanticsMatcher {
        val hourStart = Calendar.getInstance().apply { set(Calendar.MINUTE, 0) }.time
        val hour = SimpleDateFormat("HH:mm", Locale.getDefault()).format(hourStart)
        return hasText(EpgDisplaySchedule.UNKNOWN_TITLE) and hasText(hour)
    }

    private fun awaitCurrentPlaceholderFocus() {
        compose.waitUntil(5_000) {
            compose.onAllNodes(currentPlaceholderRow() and isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dayLabel(at: Long) = SimpleDateFormat("MM-dd", Locale.getDefault()).format(at)

    private fun focusDate(label: String) {
        compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused) and hasAnyChild(hasText(label)),
            useUnmergedTree = true,
        ).performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        awaitFocused(label)
    }

    @Test fun directionalPanelsSlideDuringOpeningAndClosing() {
        showScreen(listOf(live, next))

        fun channelsHeaderX() = compose.onAllNodesWithText(group.name, useUnmergedTree = true)
            .fetchSemanticsNodes().maxOf { it.boundsInRoot.left }
        fun guideHeaderX() = compose.onAllNodesWithText(current.name, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f }
            .minBy { it.top }.left

        val channelsX = channelsHeaderX()
        compose.mainClock.autoAdvance = false
        press(Key.DirectionLeft)
        compose.mainClock.advanceTimeBy(128)
        val groupsOpeningX = channelsHeaderX()
        compose.mainClock.advanceTimeBy(400)
        val groupsOpenX = channelsHeaderX()
        assertTrue("Channel panel should slide right as groups open",
            groupsOpeningX > channelsX && groupsOpeningX < groupsOpenX)

        press(Key.DirectionLeft)
        compose.mainClock.advanceTimeBy(128)
        val groupsClosingX = channelsHeaderX()
        assertTrue("Channel panel should slide back as groups close",
            groupsClosingX > channelsX && groupsClosingX < groupsOpenX)
        compose.mainClock.advanceTimeBy(400)
        assertTrue("Focus should return to the current channel", isTextFocused(current.name))

        press(Key.DirectionRight)
        compose.mainClock.advanceTimeBy(128)
        val guideOpeningX = guideHeaderX()
        compose.mainClock.advanceTimeBy(400)
        val guideOpenX = guideHeaderX()
        assertTrue("The programme guide should slide left on entry", guideOpeningX > guideOpenX)
        assertTrue("Focus should reach the live programme", isTextFocused(live.title))

        press(Key.DirectionLeft)
        compose.mainClock.advanceTimeBy(128)
        assertTrue("The programme guide should remain visible and slide right on exit",
            guideHeaderX() > guideOpenX)
        compose.mainClock.advanceTimeBy(400)
        assertTrue("Focus should return to the current channel", isTextFocused(current.name))
    }

    @Test fun menuOpensChannelDetailsAndBackRestoresChannel() {
        showScreen(listOf(live, next), withPopupHost = true)
        press(Key.Menu)
        awaitFocused("观看直播")
        press(Key.Back)
        focusChannels()
        press(Key.H)
        awaitFocused("观看直播")
        press(Key.Back)
        focusChannels()
        assertTrue(selectedLiveChannel == null)
    }

    @Test fun enteringFromChannelsFocusesLiveProgramme() {
        val earlier = List(12) { index ->
            val start = now - (13 - index) * 1_800_000L
            EpgProgramme(start, start + 1_800_000, "Earlier programme $index")
        }
        showScreen(earlier + live + next)
        press(Key.DirectionRight)
        awaitFocused(label(live))

        press(Key.DirectionDown)
        awaitFocused(label(next))
        compose.runOnIdle { revision++ }
        compose.waitForIdle()
        assertTrue("Recomposition must not steal focus back to the live row", isTextFocused(label(next)))

        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        compose.runOnIdle { visible = true }
        focusChannels()
        press(Key.DirectionRight)
        awaitFocused(label(live))
    }

    @Test fun enteringDuringReplaySelectsTheReplayedProgrammeAndItsDay() {
        showScreen(listOf(replay, live, next), playback = replay)
        press(Key.DirectionRight)
        awaitFocused(label(replay))
    }

    @Test fun returningFromDatesFocusesTheLiveProgrammeInsteadOfThePreviouslyFocusedRow() {
        showScreen(listOf(replay, live, next))
        press(Key.DirectionRight)
        awaitFocused(label(live))
        press(Key.DirectionDown)
        awaitFocused(label(next))
        press(Key.DirectionRight)
        focusDate(dayLabel(live.startAt))

        press(Key.DirectionLeft)
        awaitFocused(label(live))
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
    }

    @Test fun returningToTodayOnAnotherChannelFocusesItsLiveProgramme() {
        checkOtherChannelDateFocus(playback = null)
    }

    @Test fun returningToTodayOnAnotherChannelIgnoresThePlayingChannelsReplay() {
        checkOtherChannelDateFocus(playback = replay)
    }

    private fun checkOtherChannelDateFocus(playback: EpgProgramme?) {
        val other = Channel(name = "Other channel", epgName = "Other channel", index = 1)
        val midnight = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val otherLive = live.copy(startAt = maxOf(live.startAt, midnight + 1), title = "Other channel live")
        val first = EpgProgramme(midnight, otherLive.startAt, "First programme today")
        showScreen(listOf(replay, first, otherLive, next), playback = playback, guideChannel = other)

        press(Key.DirectionDown)
        awaitFocused(other.name)
        press(Key.DirectionRight)
        awaitFocused(label(otherLive))
        press(Key.DirectionRight)
        focusDate(dayLabel(yesterday))
        press(Key.DirectionDown)
        awaitFocused(dayLabel(now))
        press(Key.DirectionLeft)
        awaitFocused(label(otherLive))
        assertEquals(null, selectedLiveChannel)
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
    }

    @Test fun returningFromDatesDuringReplayUsesThatProgrammeOrTheFirstProgrammeOfAnotherDay() {
        val todayStart = Calendar.getInstance().apply {
            timeInMillis = live.startAt
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val firstToday = EpgProgramme(todayStart, minOf(todayStart + 1_800_000, live.startAt), "First programme today")
        showScreen(listOf(replay, firstToday, live, next), playback = replay)
        press(Key.DirectionRight)
        awaitFocused(label(replay))

        press(Key.DirectionRight)
        focusDate(dayLabel(live.startAt))
        press(Key.DirectionLeft)
        awaitFocused(label(firstToday))

        press(Key.DirectionRight)
        focusDate(dayLabel(replay.startAt))
        press(Key.DirectionLeft)
        awaitFocused(label(replay))
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
    }

    @Test fun confirmingLiveProgrammeDuringReplaySelectsTheChannelLive() {
        val earlier = live.copy(startAt = now - 1_860_000, endAt = live.startAt, title = "Earlier replay")
        showScreen(listOf(earlier, live.copy(description = "Live synopsis"), next), playback = earlier,
            withPopupHost = true)
        press(Key.DirectionRight)
        awaitFocused(label(earlier))
        press(Key.DirectionDown)
        awaitFocused(label(live))
        press(Key.Enter)
        assertEquals(current, selectedLiveChannel)
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
        compose.onNodeWithText("节目详情").assertDoesNotExist()
    }

    @Test fun unknownReplayFallsBackToTheLiveProgramme() {
        showScreen(listOf(live, next), playback = replay)
        press(Key.DirectionRight)
        awaitFocused(label(live))
    }

    @Test fun historicalOnlyGuideOpensOnTodayAndKeepsYesterdaysProgramme() {
        val dayStart = Calendar.getInstance().apply {
            timeInMillis = yesterday
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val historical = replay.copy(startAt = dayStart, endAt = dayStart + 1_800_000)
        showScreen(listOf(historical))
        press(Key.DirectionRight)
        awaitCurrentPlaceholderFocus()
        compose.onNodeWithText(label(historical)).assertDoesNotExist()

        // Entering the date rail restores today. Navigate within it with the remote
        // instead of asking Compose to focus a different date during group entry.
        press(Key.DirectionRight)
        focusDate(dayLabel(now))
        press(Key.DirectionUp)
        awaitFocused(dayLabel(historical.startAt))
        compose.onNodeWithText(label(historical)).assertIsDisplayed()
    }

    @Test fun unmatchedGuideOpensOnCurrentHourAndCanReturnToChannels() {
        showScreen(null)
        press(Key.DirectionRight)
        awaitCurrentPlaceholderFocus()
        press(Key.Enter)
        assertEquals(current, selectedLiveChannel)
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
        press(Key.DirectionLeft)
        focusChannels()
        press(Key.DirectionRight)
        awaitCurrentPlaceholderFocus()
        compose.onNode(currentPlaceholderRow()).performTouchInput {
            swipe(Offset(width * .1f, centerY), Offset(width * .9f, centerY), 150)
        }
        focusChannels()
        compose.onNode(currentPlaceholderRow()).assertDoesNotExist()
    }

    @Test fun emptyGuideUpdatesBetweenCurrentHourPlaceholderAndLiveProgramme() {
        showScreen(emptyList())
        press(Key.DirectionRight)
        awaitCurrentPlaceholderFocus()
        compose.runOnIdle { guideProgrammes = listOf(live, next) }
        awaitFocused(label(live))
        compose.runOnIdle { guideProgrammes = emptyList() }
        awaitCurrentPlaceholderFocus()
        compose.onNodeWithText(label(live)).assertDoesNotExist()
        compose.onNodeWithText(label(next)).assertDoesNotExist()
        press(Key.DirectionLeft)
        focusChannels()
    }

    @Test fun refreshRemovingADateOutsideThePlaceholderWindowFocusesLiveProgramme() {
        val olderStart = Calendar.getInstance().apply {
            timeInMillis = replay.startAt
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
        val olderReplay = replay.copy(startAt = olderStart, endAt = olderStart + 1_800_000)
        showScreen(listOf(olderReplay), playback = olderReplay)
        press(Key.DirectionRight)
        awaitFocused(label(olderReplay))
        compose.onNodeWithText(dayLabel(olderStart)).assertIsDisplayed()

        compose.runOnIdle { guideProgrammes = listOf(live, next) }
        awaitFocused(label(live))
        compose.onNodeWithText(label(olderReplay)).assertDoesNotExist()
        compose.onNodeWithText(dayLabel(olderStart)).assertDoesNotExist()
    }

    @Test fun dateColumnRemainsFullyVisibleWhenProgrammeListTakesFocus() {
        showScreen(listOf(replay, live, next))
        press(Key.DirectionRight)
        awaitFocused(label(live))
        assertDateFitsOnOneLine()
    }

    @Test fun movingDateFocusChangesGuideWithoutConfirmOrStealingFocus() {
        val tomorrowAtNoon = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        val tomorrow = EpgProgramme(tomorrowAtNoon, tomorrowAtNoon + 1_800_000L, "Tomorrow programme")
        showScreen(listOf(replay, live, next, tomorrow))
        press(Key.DirectionRight)
        awaitFocused(label(live))
        val todayLabel = dayLabel(live.startAt)
        val tomorrowLabel = dayLabel(tomorrow.startAt)
        focusDate(todayLabel)
        repeat(2) {
            press(Key.DirectionDown)
            awaitFocused(tomorrowLabel)
            compose.onNodeWithText(label(tomorrow)).assertIsDisplayed()
            compose.onNodeWithText(label(next)).assertDoesNotExist()
            press(Key.DirectionUp)
            awaitFocused(todayLabel)
            compose.onNodeWithText(label(next)).assertIsDisplayed()
            compose.onNodeWithText(label(tomorrow)).assertDoesNotExist()
        }
        // Touch uses the same selection callback and must still switch dates.
        compose.onNodeWithText(tomorrowLabel).performTouchInput { click() }
        compose.onNodeWithText(label(tomorrow)).assertIsDisplayed()
        assertEquals(0, playbackCount)
        assertEquals(0, reserveCount)
    }

    @Test fun narrowViewportDoesNotSqueezeTheDateColumnAndCanReturnToChannels() {
        showScreen(listOf(replay, live, next), viewportWidth = 720.dp)
        press(Key.DirectionRight)
        awaitFocused(label(live))
        assertDateFitsOnOneLine()
        press(Key.DirectionLeft)
        focusChannels()
        press(Key.DirectionRight)
        awaitFocused(label(live))
        assertDateFitsOnOneLine()
    }

    private fun assertDateFitsOnOneLine() {
        val date = dayLabel(live.startAt)
        val node = compose.onNodeWithText(date, useUnmergedTree = true)
        node.assertIsDisplayed()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("Date must not wrap into multiple lines", 1, layouts.single().lineCount)
        assertTrue("Date must fit without overflow", !layouts.single().hasVisualOverflow)
        assertTrue("Date column must not be clipped after widening the guide",
            node.fetchSemanticsNode().boundsInRoot.width >= layouts.single().size.width - 1f)
    }

    @Test fun openingAndClosingDetailsKeepsTheGuidePositionAndWidth() {
        try {
            showScreen(listOf(live.copy(description = "Programme synopsis for details."), next), withPopupHost = true)
            press(Key.DirectionRight)
            awaitFocused(label(live))
            fun rowBounds() = compose.onAllNodesWithText(label(live), useUnmergedTree = true)
                .fetchSemanticsNodes().first { node ->
                    generateSequence(node) { it.parent }
                        .any { it.config.contains(SemanticsActions.OnLongClick) }
                }.boundsInRoot
            val before = rowBounds()
            fun assertStable() {
                val after = rowBounds()
                assertEquals("Guide must not move sideways", before.left, after.left, 1f)
                assertEquals("Guide must not change width", before.width, after.width, 1f)
                assertEquals("Selected programme must not move vertically", before.top, after.top, 1f)
            }

            compose.onNode(hasText(label(live)) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
                .performTouchInput { longClick() }
            compose.onNodeWithText("节目详情").assertIsDisplayed()
            assertStable()
            compose.onNodeWithText("关闭详情").performTouchInput { click() }
            awaitFocused(label(live))
            assertStable()

            press(Key.L) // Existing long-select key binding.
            compose.onNodeWithText("节目详情").assertIsDisplayed()
            assertStable()
            press(Key.Back)
            awaitFocused(label(live))
            assertStable()
            assertEquals(0, playbackCount)
            assertEquals(0, reserveCount)
            press(Key.DirectionLeft)
            focusChannels()
        } catch (failure: Throwable) {
            // Some devices remove the test task before the runner can report
            // the assertion. Keep the original failure visible in logcat.
            Log.e("EpgPanelRegression", "Guide/details integration failed", failure)
            throw failure
        }
    }
}
