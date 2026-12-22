package top.yogiczy.mytv.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.HevcSeiTransferProbe
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.av3a.Av3aHlsExtractorFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.contiguousClearPrefixBytes
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toVideoTransferLabel
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
class HevcSeiTransferTest {
    @Test fun readsHlgAfterAnEscapedSeiMessageWithoutMovingTheSampleBuffer() {
        val sample = bytes(0, 0, 0, 1, 0x4e, 1, 5, 3, 0, 0, 3, 1, 147, 1, 18, 0x80)
        val data = ByteBuffer.allocateDirect(4 + sample.size).putInt(123).put(sample)
        val probe = HevcSeiTransferProbe(emptyList())
        probe.readSample(data, 4, sample.size, keyFrame = false)
        assertEquals(C.COLOR_TRANSFER_HLG, probe.preferredTransfer)
        assertEquals(4 + sample.size, data.position())
    }

    @Test fun findsSuffixSeiAfterALargePictureAndUpdatesThePreferredTransfer() {
        val hlg = bytes(0, 0, 1, 0x4e, 1, 147, 1, 18, 0x80)
        val suffixPq = bytes(0, 0, 1, 0x50, 1, 147, 1, 16, 0x80)
        val sample = bytes(0, 0, 1, 0x26, 1) + ByteArray(100_000) { 0x55 } + suffixPq
        val probe = HevcSeiTransferProbe(listOf(hlg))
        assertEquals(C.COLOR_TRANSFER_HLG, probe.preferredTransfer)
        probe.readSample(ByteBuffer.wrap(sample), 0, sample.size, keyFrame = true)
        assertEquals(C.COLOR_TRANSFER_ST2084, probe.preferredTransfer)
    }

    @Test fun ignoresTruncatedMessagesAndUnsupportedValues() {
        val truncated = bytes(0, 0, 1, 0x4e, 1, 147, 1)
        val unspecified = bytes(0, 0, 1, 0x4e, 1, 147, 1, 2, 0x80)
        val enhancementLayer = bytes(0, 0, 1, 0x4e, 9, 147, 1, 18, 0x80)
        assertNull(HevcSeiTransferProbe(listOf(truncated, unspecified, enhancementLayer)).preferredTransfer)
    }

    @Test fun findsStaticAndDynamicHdrMetadataAfterTheTransferMessage() {
        val sample = bytes(0, 0, 1, 0x4e, 1, 147, 1, 16,
            144, 4, 1, 2, 3, 4, 4, 8, 0xb5, 0, 0x3c, 0, 1, 4, 1, 0x40, 0x80)
        val probe = HevcSeiTransferProbe(emptyList())
        probe.readSample(ByteBuffer.wrap(sample), 0, sample.size, keyFrame = true)
        assertEquals(C.COLOR_TRANSFER_ST2084, probe.preferredTransfer)
        assertTrue(probe.hasHdrStaticMetadata)
        assertTrue(probe.hasHdr10Plus)
    }

    @Test fun ignoresNonHdr10PlusRegisteredData() {
        val userData = bytes(0, 0, 1, 0x4e, 1, 4, 8, 0xb5, 0, 0x31, 0, 1, 4, 1, 0x40, 0x80)
        assertFalse(HevcSeiTransferProbe(listOf(userData)).hasHdr10Plus)
    }

    @Test fun probesClearLeadingSubsamplesOfEncryptedFramesWithoutReadingCiphertext() {
        val aud = bytes(0, 0, 0, 1, 0x46, 1, 0x10)
        val seiHdr10Plus = bytes(0, 0, 0, 1, 0x4e, 1,
            144, 4, 1, 2, 3, 4, 4, 8, 0xb5, 0, 0x3c, 0, 1, 4, 1, 0x40, 0x80)
        val sliceHeaderClear = bytes(0, 0, 0, 1, 0x26, 1, 0xaf, 0x08)
        // Simulated ciphertext containing fake HLG SEI bytes that must NOT be read.
        val fakeCiphertext = bytes(0, 0, 0, 1, 0x4e, 1, 147, 1, 18, 0x80) + ByteArray(64) { 0x7a }
        val sample = aud + seiHdr10Plus + sliceHeaderClear + fakeCiphertext

        val clearPrefix = contiguousClearPrefixBytes(
            isEncrypted = true,
            totalBytes = sample.size,
            numSubSamples = 3,
            clearBytes = intArrayOf(aud.size, seiHdr10Plus.size, sliceHeaderClear.size),
            encryptedBytes = intArrayOf(0, 0, fakeCiphertext.size),
        )
        assertEquals(aud.size + seiHdr10Plus.size + sliceHeaderClear.size, clearPrefix)
        assertEquals(0, contiguousClearPrefixBytes(true, sample.size, 0, null, null))
        assertEquals(sample.size, contiguousClearPrefixBytes(false, sample.size, 0, null, null))

        val probe = HevcSeiTransferProbe(emptyList())
        probe.readSample(ByteBuffer.wrap(sample), 0, clearPrefix, keyFrame = true)
        assertTrue(probe.hasHdrStaticMetadata)
        assertTrue(probe.hasHdr10Plus)
        assertNull(probe.preferredTransfer)
    }

    @Test fun capturedTsExposesHlgViaSeiWithoutDecoding4k() {
        val fixture = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("hevc-sei-hlg-fixture.ts")
        assumeTrue("Copy a sample with alternative HEVC transfer characteristics into the debug cache", fixture.isFile)
        val track = VideoSamples()
        fixture.inputStream().buffered().use { file ->
            val input = DefaultExtractorInput(DataReader(file::read), 0, C.LENGTH_UNSET.toLong())
            val extractor = Av3aHlsExtractorFactory().createExtractor(Uri.parse("https://example.test/segment.ts"),
                Format.Builder().build(), null, TimestampAdjuster(0), emptyMap(), input, PlayerId.UNSET)
            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput =
                    if (type == C.TRACK_TYPE_VIDEO) track else DiscardingTrackOutput()
                override fun endTracks() = Unit
                override fun seekMap(seekMap: SeekMap) = Unit
            })
            while (track.preferredTransfer == null && extractor.read(input)) { /* Read up to the first matching sample. */ }
        }
        val format = requireNotNull(track.format)
        assertEquals(MimeTypes.VIDEO_H265, format.sampleMimeType)
        assertEquals(3840, format.width)
        assertEquals(2160, format.height)
        assertEquals(C.COLOR_SPACE_BT2020, format.colorInfo?.colorSpace)
        assertEquals(Format.NO_VALUE, format.colorInfo?.colorTransfer)
        assertEquals(C.COLOR_TRANSFER_HLG, track.preferredTransfer)
        assertEquals("HLG", track.preferredTransfer?.toVideoTransferLabel())
    }

    private class VideoSamples : TrackOutput {
        private val pending = ByteArrayOutputStream()
        private var probe: HevcSeiTransferProbe? = null
        var format: Format? = null
            private set
        val preferredTransfer get() = probe?.preferredTransfer

        override fun format(format: Format) {
            this.format = format
            probe = HevcSeiTransferProbe(format.initializationData)
        }

        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            val bytes = ByteArray(length)
            val count = input.read(bytes, 0, length)
            if (count > 0) pending.write(bytes, 0, count)
            return count
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            pending.write(data.data, data.position, length)
            data.skipBytes(length)
        }

        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            val data = pending.toByteArray()
            probe?.readSample(ByteBuffer.wrap(data), data.size - offset - size, size, flags and C.BUFFER_FLAG_KEY_FRAME != 0)
            pending.reset()
            pending.write(data, data.size - offset, offset)
        }
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
