package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class PlaybackLoadControlTest {
    @Test fun budgetStopsLoadingWithoutBlockingRebufferAndReleasesSpareBlocks() {
        val control = PlaybackLoadControl()
        val id = PlayerId.UNSET
        val timeline = SinglePeriodTimeline(
            C.TIME_UNSET, false, true, false, null, MediaItem.fromUri("https://example.invalid/test.m3u8"),
        )
        val period = MediaPeriodId(timeline.getUidOfPeriod(0))
        fun params(us: Long) = LoadControl.Parameters(
            id, timeline, period, 0L, us, 1f, true, true, C.TIME_UNSET, C.TIME_UNSET,
        )
        fun sample() = control.sample(0, 500, 2_000_000, null, null, null, null)
        control.onPrepared(id)
        try {
            assertTrue(control.shouldContinueLoading(params(500_000)))
            assertFalse(control.shouldStartPlayback(params(500_000)))
            assertFalse(control.shouldContinueLoading(params(15_000_000)))
            val allocator = control.getAllocator(id)
            val count = sample().target / allocator.individualAllocationLength + 2
            val blocks = List(count) { allocator.allocate() }
            assertFalse(control.shouldContinueLoading(params(500_000)))
            assertTrue(control.shouldStartPlayback(params(500_000)))
            blocks.forEach { allocator.release(it) }
            val trimmed = sample()
            assertTrue(trimmed.active == 0 && trimmed.spare <= trimmed.target)
            assertTrue(control.shouldContinueLoading(params(500_000)))
        } finally {
            control.onReleased(id)
        }
    }
}
