package top.yogiczy.mytv.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toVideoColor

@OptIn(UnstableApi::class)
class VideoColorMetadataTest {
    @Test
    fun preservesBitDepthWhenColorParametersAreMissing() {
        val color = ColorInfo.Builder().setLumaBitdepth(10).setChromaBitdepth(10).build().toVideoColor()
        assertNull(color.description)
        assertEquals("10 bit", color.bitDepthDescription)
    }

    @Test
    fun displaysReportedColorParametersAndDifferentBitDepths() {
        val color = ColorInfo.Builder()
            .setColorSpace(C.COLOR_SPACE_BT2020)
            .setColorRange(C.COLOR_RANGE_LIMITED)
            .setColorTransfer(C.COLOR_TRANSFER_HLG)
            .setLumaBitdepth(10)
            .setChromaBitdepth(8)
            .build().toVideoColor()
        assertEquals("BT.2020 · 有限范围 · HLG", color.description)
        assertEquals("亮度 10 bit · 色度 8 bit", color.bitDepthDescription)
    }

    @Test
    fun leavesUnreportedRangeAndChromaBitDepthOutOfLabels() {
        val color = ColorInfo.Builder()
            .setColorTransfer(C.COLOR_TRANSFER_ST2084)
            .setLumaBitdepth(10)
            .build().toVideoColor()
        assertEquals("PQ", color.description)
        assertEquals("亮度 10 bit", color.bitDepthDescription)
    }

    @Test
    fun formatsSdrColorParametersWithConciseTransferLabel() {
        val color = ColorInfo.Builder()
            .setColorSpace(C.COLOR_SPACE_BT709)
            .setColorRange(C.COLOR_RANGE_LIMITED)
            .setColorTransfer(C.COLOR_TRANSFER_SDR)
            .setLumaBitdepth(8)
            .setChromaBitdepth(8)
            .build().toVideoColor()
        assertEquals("BT.709 · 有限范围 · SDR", color.description)
        assertEquals("8 bit", color.bitDepthDescription)
    }
}
