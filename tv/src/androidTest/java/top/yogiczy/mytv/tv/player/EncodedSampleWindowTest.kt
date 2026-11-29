package top.yogiczy.mytv.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.EncodedSampleWindow

class EncodedSampleWindowTest {
    @Test
    fun usesMediaTimeAndUpdatesWithNewSamples() {
        val window = EncodedSampleWindow()
        window.add(25_000, 0) { 100 }
        window.add(25_000, 1_000_000) { 100 }
        assertNull(window.reading(100))

        window.add(75_000, 2_000_000) { 100 }
        assertEquals(200_000, window.reading(100)?.bitsPerSecond)
        // Decoders may consume frames out of presentation order.
        window.add(75_000, 2_100_000) { 500 }
        window.add(75_000, 2_050_000) { 500 }
        window.add(75_000, 4_000_000) { 500 }
        assertEquals(900_000, window.reading(500)?.bitsPerSecond)
        assertNull(window.reading(6_500))
    }

    @Test
    fun discontinuityAndResetDiscardThePreviousReading() {
        val window = EncodedSampleWindow()
        for (timestampUs in listOf(0L, 1_000_000L, 2_000_000L)) {
            window.add(64_000, timestampUs) { 100 }
        }
        assertEquals(512_000, window.reading(100)?.bitsPerSecond)

        window.add(32_000, 30_000_000) { 200 }
        assertNull(window.reading(200))
        window.add(32_000, 31_000_000) { 300 }
        window.add(32_000, 32_000_000) { 300 }
        assertEquals(256_000, window.reading(300)?.bitsPerSecond)

        window.reset()
        assertNull(window.reading(300))
    }

    @Test
    fun measuresFixedAndFractionalFrameRatesFromMediaTimestamps() {
        val window = EncodedSampleWindow()
        for (frame in 0..50) window.add(4_000, frame * 40_000L) { 100 }
        assertEquals(25f, requireNotNull(window.reading(100)).samplesPerSecond, 0.001f)

        window.reset()
        for (frame in 0..60) window.add(4_000, frame * 1_001_000_000L / 30_000L) { 200 }
        assertEquals(29.97f, requireNotNull(window.reading(200)).samplesPerSecond, 0.001f)
    }
}
