package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

@OptIn(UnstableApi::class)
@Composable
internal fun rollingSubtitlePresentation(
    cues: List<Cue>,
    revision: Int,
    mode: SubtitleTranslationMode,
    session: SubtitleTranslations,
): SubtitlePresentation? {
    val rolling = remember(revision, mode, session) {
        RollingSubtitlePresentation(mode)
    }
    val cue = cues.singleOrNull()?.takeIf { it.text != null && it.verticalType == Cue.TYPE_UNSET }
    LaunchedEffect(rolling, cues) {
        if (cue == null && cues.isNotEmpty()) {
            rolling.reset()
            return@LaunchedEffect
        }
        rolling.update(cue, SystemClock.uptimeMillis())
        while (true) {
            val deadline = rolling.deadline ?: break
            delay((deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L))
            rolling.advance(SystemClock.uptimeMillis())
        }
    }
    LaunchedEffect(rolling) {
        rolling.requests.filterNotNull().collect { request ->
            val translated = session.translate(request.text)
            if (translated != null) delay(rolling.remainingDisplayTime(request, SystemClock.uptimeMillis()))
            rolling.complete(request, translated, SystemClock.uptimeMillis())
        }
    }
    return if (cue == null && cues.isNotEmpty()) null else rolling.presentation
}

@OptIn(UnstableApi::class)
internal class RollingSubtitlePresentation(
    private val mode: SubtitleTranslationMode,
) {
    data class Request(val id: Long, val epoch: Long, val text: String)

    private val buffer = RollingSubtitleBuffer()
    private var template: Cue? = null
    private var epoch = 0L
    private var nextId = 0L
    private var displayedAt = 0L
    private var displayedSegment = false
    private var displayedTranslation = false
    // Keep one translation in flight and the most recent pending segment if the service falls behind.
    val requests = MutableStateFlow<Request?>(null)
    val deadline get() = buffer.deadline
    var presentation by mutableStateOf<SubtitlePresentation?>(null)
        private set

    fun update(cue: Cue?, now: Long) {
        val change = buffer.update(cue?.text?.toString(), now)
        if (!buffer.isRolling) return
        if (change?.clear == true) clearOutput()
        if (template == null && cue?.text?.isNotBlank() == true) {
            template = cue
            display(cue.text.toString(), null, now)
        }
        change?.segment?.let { submit(it, now) }
    }

    fun advance(now: Long) {
        val change = buffer.advance(now) ?: return
        if (change.clear) clearOutput()
        change.segment?.let { submit(it, now) }
    }

    fun reset() {
        if (!buffer.isRolling) {
            buffer.reset()
            return
        }
        buffer.reset()
        clearOutput()
        presentation = null
    }

    fun complete(request: Request, translated: SubtitleTranslations.Result?, now: Long) {
        if (request.epoch != epoch) return
        if (translated != null || now - displayedAt >= 4_000) display(request.text, translated, now)
    }

    fun remainingDisplayTime(request: Request, now: Long): Long =
        if (request.epoch == epoch && displayedTranslation) (displayedAt + 750L - now).coerceAtLeast(0L) else 0L

    private fun submit(text: String, now: Long) {
        if (!displayedSegment) {
            display(text, null, now)
            displayedSegment = true
        }
        requests.value = Request(++nextId, epoch, text)
    }

    private fun clearOutput() {
        epoch++
        requests.value = null
        template = null
        displayedSegment = false
        displayedTranslation = false
        presentation = SubtitlePresentation(emptyList())
    }

    private fun display(original: String, result: SubtitleTranslations.Result?, now: Long) {
        val cue = template ?: return
        val translation = result?.text?.takeUnless { it == original }
        val text = when {
            translation == null -> original
            mode == SubtitleTranslationMode.BILINGUAL -> "$original\n$translation"
            else -> translation
        }
        presentation = SubtitlePresentation(
            cues = listOf(cue.buildUpon().setText(text).build()),
            needsGoogleAttribution = translation != null && result?.needsGoogleAttribution == true,
        )
        displayedAt = now
        displayedTranslation = translation != null
    }
}
