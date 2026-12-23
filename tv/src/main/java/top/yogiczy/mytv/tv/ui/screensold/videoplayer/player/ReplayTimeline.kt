package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.source.ForwardingTimeline
import top.yogiczy.mytv.core.data.media.PlaybackRange

/** Media3 can replace an explicit zero with the live default when the placeholder is resolved.
 * Set the archive default before the first period (and therefore its first chunk) is created. */
@OptIn(UnstableApi::class)
internal class ReplayTimeline(timeline: Timeline, private val range: PlaybackRange) : ForwardingTimeline(timeline) {
    override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window {
        super.getWindow(windowIndex, window, defaultPositionProjectionUs)
        if (windowIndex == 0 && !window.isPlaceholder) {
            val position = range.windowPosition(
                range.sourceStartAt,
                window.windowStartTimeMs.takeUnless { it == C.TIME_UNSET },
                window.durationMs.takeUnless { it == C.TIME_UNSET },
            )
            if (position != null) window.defaultPositionUs = Util.msToUs(position)
        }
        return window
    }
}

private const val PROGRAM_DATE_TIME = "#EXT-X-PROGRAM-DATE-TIME:"

/** Integer EXTINF durations can accumulate minutes of error. Only trust the final segment's
 * wall clock when every segment is dated and the recording really reaches the EPG boundary. */
@OptIn(UnstableApi::class)
internal fun PlaybackRange.continuationAt(
    actualEnd: Long, tags: List<String>, segmentCount: Int, lastDurationMs: Long,
): Long {
    if (sourceStartAt >= endAt || segmentCount == 0 || lastDurationMs <= 0) return actualEnd
    if (tags.count { it.startsWith(PROGRAM_DATE_TIME) } != segmentCount) return actualEnd
    val timestamp = tags.last { it.startsWith(PROGRAM_DATE_TIME) }.removePrefix(PROGRAM_DATE_TIME)
    val lastStart = runCatching { Util.parseXsDateTime(timestamp) }.getOrNull() ?: return actualEnd
    // The final EXTINF can itself be truncated to whole seconds.
    return if (lastStart < endAt && lastStart + lastDurationMs >= endAt - 1_000L) endAt else actualEnd
}
