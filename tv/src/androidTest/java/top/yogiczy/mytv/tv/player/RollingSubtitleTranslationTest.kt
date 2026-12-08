package top.yogiczy.mytv.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.RollingSubtitleBuffer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.RollingSubtitlePresentation
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslations

@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class RollingSubtitleTranslationTest {
    @Test
    fun batchesSentencesAcrossTheRollUpAndDoesNotRepeatTheOldLine() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("Previous line.\nWe are l", 0)
        buffer.update("Previous line.\nWe are li", 150)
        buffer.update("Previous line.\nWe are liv", 300)
        buffer.update("Previous line.\nWe are live", 450)
        assertTrue(buffer.isRolling)

        assertEquals("We are live.", buffer.update("We are live.\nN", 600)?.segment)
        assertNull(buffer.update("We are live.\nN", 650))
        assertEquals("Next story!", buffer.update("We are live.\nNext story!", 750)?.segment)
        assertNull(buffer.deadline)
    }

    @Test
    fun leavesIndependentCuesAloneAndBoundsContinuousCaptionsAtAWordBoundary() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("A short line.", 0)
        buffer.update("Another line.", 150)
        buffer.update("And a third.", 300)
        assertFalse(buffer.isRolling)
        assertNull(buffer.deadline)

        buffer.update("Welcome t", 600)
        buffer.update("Welcome to", 750)
        buffer.update("Welcome to t", 900)
        buffer.update("Welcome to th", 1050)
        buffer.update("Welcome to the international", 2050)
        buffer.update("Welcome to the international broadcast", 3300)
        buffer.update("Welcome to the international broadcast in Bei", 4200)
        assertNull(buffer.advance(4650))
        buffer.update("Welcome to the international broadcast in Beijing", 5300)
        buffer.update("Welcome to the international broadcast in Beijing tom", 6450)
        buffer.update("Welcome to the international broadcast in Beijing tomorrow", 7420)
        assertEquals("Welcome to the international broadcast", buffer.advance(7550)?.segment)
        assertEquals("in Beijing tomorrow.", buffer.update("Welcome to the international broadcast in Beijing tomorrow. N", 7670)?.segment)
    }

    @Test
    fun waitsForContinuationAcrossPauseAndRewrappedRows() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("Old line.\nThe price i", 0)
        buffer.update("Old line.\nThe price is", 150)
        buffer.update("Old line.\nThe price is f", 300)
        buffer.update("Old line.\nThe price is fa", 450)
        assertNull(buffer.update("Old line. The price\nis falling", 1300))
        assertNull(buffer.advance(2600))
        assertNull(buffer.update("is falling\nafter the central bank", 2750))
        assertNull(buffer.update("is falling\nafter the central bank announced", 3950))
        assertNull(buffer.advance(4250))
        assertEquals("The price is falling after the central bank announced its decision.",
            buffer.update("after the central bank announced its decision.\nN", 4850)?.segment)
    }

    @Test
    fun doesNotTranslateAnUnfinishedConjunctionJustBecausePlaybackPauses() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("sabot", 0)
        buffer.update("sabota", 150)
        buffer.update("sabotag", 300)
        buffer.update("sabotage or", 450)
        assertTrue(buffer.isRolling)
        assertNull(buffer.deadline)
        assertNull(buffer.advance(4400))
        assertEquals("sabotage or other disruptions.", buffer.update("sabotage or other disruptions. N", 4500)?.segment)
    }

    @Test
    fun usesAClauseBoundaryOnlyOnceThereIsEnoughFollowingText() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("The headlines cont", 0)
        buffer.update("The headlines conti", 150)
        buffer.update("The headlines continu", 300)
        buffer.update("The headlines continue", 450)
        buffer.update("The headlines continue today,", 1900)
        buffer.update("The headlines continue today, and the", 3350)
        assertNull(buffer.advance(4050))
        buffer.update("The headlines continue today, and the details are emerging", 4200)
        assertEquals("The headlines continue today,", buffer.advance(4200)?.segment)
    }

    @Test
    fun keepsShortPausesAndAbbreviationsInsideTheSentence() {
        val buffer = RollingSubtitleBuffer()
        buffer.update("We fe", 0)
        buffer.update("We fee", 150)
        buffer.update("We feel", 300)
        buffer.update("We feel w", 450)
        assertTrue(buffer.isRolling)
        assertNull(buffer.advance(1450))
        assertNull(buffer.update("We feel we should ask Dr. S", 1500))
        assertEquals("We feel we should ask Dr. Smith.", buffer.update("We feel we should ask Dr. Smith. N", 1650)?.segment)
    }

    @Test
    fun advancesTranslationAtomicallyWithTheSameAnchorAndIgnoresResultsAfterClear() {
        val rolling = RollingSubtitlePresentation(SubtitleTranslationMode.BILINGUAL)
        val original = Cue.Builder().setText("We are l").setLine(-5f, Cue.LINE_TYPE_NUMBER).build()
        fun update(text: String, now: Long) {
            rolling.update(original.buildUpon().setText(text).build(), now)
        }
        rolling.update(original, 0)
        update("We are li", 150)
        update("We are liv", 300)
        update("We are live", 450)
        update("We are live. N", 600)
        val first = checkNotNull(rolling.requests.value)
        val beforeTranslation = checkNotNull(rolling.presentation)
        assertFalse(beforeTranslation.needsGoogleAttribution)
        val translated = SubtitleTranslations.Result("正在直播。", needsGoogleAttribution = true)
        rolling.complete(first, translated, 700)
        val displayed = checkNotNull(rolling.presentation)
        assertEquals("We are live.\n正在直播。", displayed.cues.single().text.toString())
        assertTrue(displayed.needsGoogleAttribution)
        assertEquals(beforeTranslation.cues.single().line, displayed.cues.single().line)
        assertEquals(original.line, displayed.cues.single().line, 0f)
        assertEquals(original.lineType, displayed.cues.single().lineType)
        assertEquals(original.lineAnchor, displayed.cues.single().lineAnchor)

        update("We are live. Next story!", 800)
        val second = checkNotNull(rolling.requests.value)
        assertEquals("Next story!", second.text)
        assertEquals(displayed, rolling.presentation)
        assertEquals(650L, rolling.remainingDisplayTime(second, 800))
        assertEquals(0L, rolling.remainingDisplayTime(second, 1450))
        rolling.update(null, 900)
        rolling.advance(1100)
        assertEquals(displayed, rolling.presentation)
        rolling.advance(1750)
        rolling.complete(second, translated, 1800)
        assertTrue(checkNotNull(rolling.presentation).cues.isEmpty())
    }

    @Test
    fun defaultsOnForExistingSettingsAndPersistsAnExplicitOffValue() {
        assertTrue(Json.decodeFromString<SubtitleTranslationConfig>("{}").translateRollingBySentence)
        val disabled = SubtitleTranslationConfig(translateRollingBySentence = false)
        val saved = Json.encodeToString(SubtitleTranslationConfig.serializer(), disabled)
        assertEquals(disabled, Json.decodeFromString<SubtitleTranslationConfig>(saved))
    }
}
