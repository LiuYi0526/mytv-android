package top.yogiczy.mytv.tv.player

import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import okio.ByteString.Companion.decodeHex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.media.HlsSampleAesConfig
import top.yogiczy.mytv.core.data.media.HlsSampleAesSegmentKey
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.HlsPlaylistParserFactoryCompat
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.SampleAesPayloadReaderFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.SampleAesSession

@RunWith(AndroidJUnit4::class)
@OptIn(UnstableApi::class)
class SampleAesTsTest {
    private val key = "fc146771a9b096fc4cb57ffe769861be".decodeHex().toByteArray()
    private val iv = "00112233445566778899aabbccddeeff".decodeHex().toByteArray()
    private val hevcParams = Base64.decode(
        "AAABQAEMAf//AiAAAAMAsAAAAwAAAwCZGNAkAAAAAUIBAQIgAAADALAAAAMAAAMAmaAB4CACHE2NGNkkbK8BahIgEj+AAAH0gAB1MDCT8YiAALcbAAFuNiAAAAABRAHAck+HZAA=",
        Base64.DEFAULT,
    )

    private class Track : TrackOutput {
        val formats = mutableListOf<Format>()
        val samples = mutableListOf<ByteArray>()
        private val data = ByteArrayOutputStream()
        override fun format(format: Format) { formats += format }
        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            val buf = ByteArray(length)
            val r = input.read(buf, 0, length)
            if (r > 0) data.write(buf, 0, r)
            return r
        }
        override fun sampleData(buffer: ParsableByteArray, length: Int, sampleDataPart: Int) {
            data.write(buffer.data, buffer.position, length)
            buffer.skipBytes(length)
        }
        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            val all = data.toByteArray()
            val end = all.size - offset
            samples += all.copyOfRange(end - size, end)
            data.reset()
            data.write(all, end, offset)
        }
    }

    private class Output : ExtractorOutput {
        val tracks = mutableMapOf<Int, Track>()
        override fun track(id: Int, type: Int): TrackOutput = tracks.getOrPut(type) { Track() }
        override fun endTracks() = Unit
        override fun seekMap(seekMap: SeekMap) = Unit
    }

    @Test
    fun decryptsFragmentedPesHevcAndAdtsElementaryStreamsAcrossTinyChunks() {
        val session = SampleAesSession(HlsSampleAesConfig(key, iv))
        session.setThreadSegmentKey(HlsSampleAesSegmentKey(encrypted = true, iv = iv))
        try {
            val factory = SampleAesPayloadReaderFactory(
                session = session,
                captionFormats = emptyList(),
                overrideCaptionDescriptors = false,
                delegate = DefaultTsPayloadReaderFactory(),
            )

            // 1. Verify HEVC PES reader across 1, 13, and 184-byte TS packet payload chunks.
            val clearIdrBody = ByteArray(240) { ((it * 29 + 3) and 0xFF).toByte() }.also {
                it[0] = (19 shl 1).toByte()
                it[1] = 0x01
                it[2] = 0x80.toByte()
                it[12] = 0x00
                it[13] = 0x00
                it[14] = 0x03
                it[15] = 0x01
            }
            val encryptedIdrBody = encryptVideoNal(clearIdrBody)
            val aud = byteArrayOf(0, 0, 0, 1, (35 shl 1).toByte(), 1, 0x50)
            val clearStream = hevcParams + aud + byteArrayOf(0, 0, 0, 1) + clearIdrBody + aud
            val encryptedStream = hevcParams + aud + byteArrayOf(0, 0, 0, 1) + encryptedIdrBody + aud

            val clearOut = runPesPayload(
                DefaultTsPayloadReaderFactory().createPayloadReader(
                    TsExtractor.TS_STREAM_TYPE_H265,
                    TsPayloadReader.EsInfo(0x24, null, 0, null, ByteArray(0)),
                )!!,
                clearStream,
                4096,
            )
            val zhvcDesc = byteArrayOf(0x0F, 4, 'z'.code.toByte(), 'h'.code.toByte(), 'v'.code.toByte(), 'c'.code.toByte())
            for ((streamType, desc) in listOf(
                TsExtractor.TS_STREAM_TYPE_H265 to zhvcDesc,
                0xDB to zhvcDesc,
                0xDC to ByteArray(0),
            )) {
                for (chunkSize in listOf(1, 13, 184)) {
                    val decOut = runPesPayload(
                        factory.createPayloadReader(
                            streamType,
                            TsPayloadReader.EsInfo(streamType, null, 0, null, desc),
                        )!!,
                        encryptedStream,
                        chunkSize,
                    )
                    val video = decOut.tracks.getValue(C.TRACK_TYPE_VIDEO)
                    assertEquals(MimeTypes.VIDEO_H265, video.formats.single().sampleMimeType)
                    assertEquals(3840, video.formats.single().width)
                    assertEquals(1, video.samples.size)
                    assertArrayEquals(
                        clearOut.tracks.getValue(C.TRACK_TYPE_VIDEO).samples.single(),
                        video.samples.single(),
                    )
                }
            }

            // Plain 0x24 HEVC without SAMPLE-AES PMT descriptor stays clear even when playlist declares SAMPLE-AES (audio-only encryption).
            val passthroughOut = runPesPayload(
                factory.createPayloadReader(
                    TsExtractor.TS_STREAM_TYPE_H265,
                    TsPayloadReader.EsInfo(0x24, null, 0, null, ByteArray(0)),
                )!!,
                clearStream,
                4096,
            )
            assertArrayEquals(
                clearOut.tracks.getValue(C.TRACK_TYPE_VIDEO).samples.single(),
                passthroughOut.tracks.getValue(C.TRACK_TYPE_VIDEO).samples.single(),
            )
            val frameLen = 64
            val clearAdts = ByteArray(frameLen) { ((it * 17 + 5) and 0xFF).toByte() }.also {
                it[0] = 0xFF.toByte()
                it[1] = 0xF1.toByte()
                it[2] = 0x50.toByte()
                it[3] = (((2 shl 6) or ((frameLen ushr 11) and 0x03)) and 0xFF).toByte()
                it[4] = ((frameLen ushr 3) and 0xFF).toByte()
                it[5] = (((frameLen and 0x07) shl 5) or 0x1F).toByte()
                it[6] = 0xFC.toByte()
            }
            val encryptedAdts = clearAdts.copyOf().also { buf ->
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                cipher.doFinal(buf, 7 + 16, 32, buf, 7 + 16)
            }
            val aacdDesc = byteArrayOf(0x0F, 4, 'a'.code.toByte(), 'a'.code.toByte(), 'c'.code.toByte(), 'd'.code.toByte())
            val adtsOut = runPesPayload(
                factory.createPayloadReader(0xCF, TsPayloadReader.EsInfo(0xCF, "chi", 0, null, aacdDesc))!!,
                encryptedAdts + encryptedAdts,
                7,
            )
            val audio = adtsOut.tracks.getValue(C.TRACK_TYPE_AUDIO)
            assertEquals(MimeTypes.AUDIO_AAC, audio.formats.single().sampleMimeType)
            assertEquals(2, audio.samples.size)
            assertArrayEquals(clearAdts.copyOfRange(7, frameLen), audio.samples[0])
            assertArrayEquals(clearAdts.copyOfRange(7, frameLen), audio.samples[1])
        } finally {
            session.setThreadSegmentKey(null)
        }
    }

    @Test
    fun recordsFairPlaySegmentKeysAndStripsMultiDrmCbcsMetadataForSampleAesSession() {
        val session = SampleAesSession(HlsSampleAesConfig(key, explicitIv = null))
        val manifest = """
            #EXTM3U
            #EXT-X-VERSION:5
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:100
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://ott_JUHD_hevc",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
            #EXT-X-KEY:METHOD=SAMPLE-AES,KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",URI="data:text/plain;base64,AAAA"
            #EXTINF:6.0,
            seg100.ts
        """.trimIndent() + "\n"
        val parsed = HlsPlaylistParserFactoryCompat(
            inlineCbcsEnabled = true,
            sampleAesSession = session,
        ).createPlaylistParser().parse(
            Uri.parse("https://example.invalid/live/index.m3u8"),
            manifest.byteInputStream(),
        ) as HlsMediaPlaylist

        assertNull(parsed.protectionSchemes)
        assertNull(parsed.segments.single().drmInitData)
        val segKey = session.resolveSegmentKey(Uri.parse("https://example.invalid/live/seg100.ts"))
        assertTrue(segKey.encrypted)
        assertArrayEquals(HlsSampleAesConfig.sequenceIv(100L), segKey.iv)
    }

    private fun runPesPayload(reader: TsPayloadReader, elementaryPayload: ByteArray, chunkSize: Int): Output {
        val output = Output()
        reader.init(TimestampAdjuster(0), output, TsPayloadReader.TrackIdGenerator(0, 1))
        val pesHeader = byteArrayOf(
            0x00, 0x00, 0x01, 0xE0.toByte(),
            0x00, 0x00, // unbounded PES packet length
            0x84.toByte(), 0x80.toByte(), 0x05,
            0x21, 0x00, 0x01, 0x00, 0x01,
        )
        val fullPes = pesHeader + elementaryPayload
        var first = true
        fullPes.asList().chunked(chunkSize).forEach { chunk ->
            val flags = if (first) TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR else 0
            first = false
            reader.consume(ParsableByteArray(chunk.toByteArray()), flags)
        }
        reader.consume(ParsableByteArray(), TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR)
        return output
    }

    private fun encryptVideoNal(clearNal: ByteArray): ByteArray {
        val working = clearNal.copyOf()
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val packed = ByteArrayOutputStream()
        var pos = 32
        while (working.size - pos > 16) {
            packed.write(working, pos, 16)
            pos += 160
        }
        val enc = cipher.doFinal(packed.toByteArray())
        pos = 32
        var encPos = 0
        while (working.size - pos > 16) {
            enc.copyInto(working, pos, encPos, encPos + 16)
            pos += 160
            encPos += 16
        }
        val out = ByteArrayOutputStream(working.size + 16)
        var zeros = 0
        for (b in working) {
            val v = b.toInt() and 0xFF
            if (zeros == 2 && v <= 3) {
                out.write(3)
                zeros = 0
            }
            out.write(v)
            zeros = if (v == 0) zeros + 1 else 0
        }
        return out.toByteArray()
    }
}
