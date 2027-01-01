package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackMemoryTest {
    private val mib = 1024 * 1024
    private val budget = PlaybackBudget(192L * mib)

    @Test fun constrainedTvAndLargeHeaps() {
        assertEquals(32 * mib, budget.ceiling)
        assertEquals(96 * mib, PlaybackBudget(2L shl 30).ceiling)
        assertEquals(16 * mib, budget.target(0, 0, null, null))
        assertEquals(8 * mib, budget.target(0, 0, 3_000_000, null))
        assertEquals(32 * mib, budget.target(0, 0, 80_000_000, null))
    }

    @Test fun bitrateChangesAndTemporaryGaps() {
        val hd = budget.target(0, 0, 8_000_000, 192_000)
        val uhd = budget.target(0, 0, 20_000_000, 192_000)
        assertTrue(uhd > hd)
        assertEquals(uhd, budget.target(0, 0, null, null))
        val settling = budget.target(0, 0, 8_000_000, 192_000)
        assertTrue(settling in (hd + 1) until uhd)
    }

    @Test fun onlyNonAllocatorGrowthReducesHeadroom() {
        fun target(used: Int, pool: Int) =
            budget.target(used.toLong() * mib, pool.toLong() * mib, 45_000_000, null)
        assertEquals(target(110, 0), target(142, 32))
        assertTrue(target(170, 32) < 32 * mib)
        assertEquals(4 * mib, target(191, 32))
        assertEquals(32 * mib, target(110, 0))
    }

    @Test fun extremeAndMissingRatesStayBounded() {
        assertEquals(16 * mib, budget.target(0, 0, -1, 0))
        assertEquals(32 * mib, budget.target(0, 0, Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(4 * mib, budget.target(192L * mib, 0, Int.MAX_VALUE, Int.MAX_VALUE))
    }

    private fun point(second: Int) = PlaybackMemory(
        second * 1000L, (100L + second) * mib, 192L * mib, 12 * mib,
        2 * mib, 16 * mib, 3123, 8_000_000, 1920, 1080, "test.decoder",
    )

    @Test fun reportIncludesAllocatorAndMediaAndEvictsOldReadings() {
        val history = PlaybackHistory()
        repeat(60) { history.record(point(it)) }
        val text = history.record(point(60))
        assertTrue(text.contains("160/192 MiB，剩余 32 MiB"))
        assertTrue(text.contains("12/16 MiB，空闲池 2 MiB，3123 ms"))
        assertTrue(text.contains("1920×1080 · 8000 kbps · test.decoder"))
        assertTrue(text.contains("30s 130/12"))
        assertFalse(text.contains("100/12"))
        assertTrue(text.length < 512)
        assertFalse(history.record(point(91)).contains("最近采样"))
    }

    @Test fun missingTrackInfoAndLongDecoderName() {
        val sample = point(0).copy(width = null, height = null, decoder = null, bitrate = null)
        assertTrue(sample.summary().contains("码率未知"))
        assertTrue(sample.copy(decoder = "x".repeat(10000)).summary().length < 300)
    }
}
