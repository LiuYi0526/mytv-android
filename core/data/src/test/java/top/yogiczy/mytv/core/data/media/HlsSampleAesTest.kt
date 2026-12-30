package top.yogiczy.mytv.core.data.media

import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okio.ByteString.Companion.decodeHex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.repositories.iptv.parser.M3uIptvParser
import top.yogiczy.mytv.core.data.utils.Globals

class HlsSampleAesTest {
    private val keyHex = "fc146771a9b096fc4cb57ffe769861be"
    private val ivHex = "00112233445566778899aabbccddeeff"
    private val keyBytes = keyHex.decodeHex().toByteArray()
    private val ivBytes = ivHex.decodeHex().toByteArray()

    @Test
    fun m3uParserReadsSampleAesPropertiesPerEntryWithoutLeaking() = runBlocking {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 group-title="4K;港澳",翡翠台 4K
            #KODIPROP:hls.sample_aes.key=$keyHex
            #KODIPROP:hls.sample_aes.iv=
            https://example.com/juhd.m3u8
            #EXTINF:-1 group-title="港澳",明珠台
            #KODIPROP:charmingreel.hls.sample_aes.key="0x$keyHex"
            #KODIPROP:charmingreel.hls.sample_aes.iv='0x$ivHex'
            https://example.com/pearl.m3u8
            #EXTINF:-1 group-title="港澳",普通频道
            https://example.com/plain.m3u8
        """.trimIndent()

        val items = M3uIptvParser().parse(m3u)
        assertEquals(4, items.size)

        val juhd4k = items.first { it.groupName == "4K" && it.name == "翡翠台 4K" }
        assertEquals(keyHex, juhd4k.sampleAesKey)
        assertNull(juhd4k.sampleAesIv)

        val juhdHk = items.first { it.groupName == "港澳" && it.name == "翡翠台 4K" }
        assertEquals(keyHex, juhdHk.sampleAesKey)
        assertNull(juhdHk.sampleAesIv)

        val pearl = items.first { it.groupName == "港澳" && it.name == "明珠台" }
        assertEquals("0x$keyHex", pearl.sampleAesKey)
        assertEquals("0x$ivHex", pearl.sampleAesIv)

        val plain = items.first { it.groupName == "港澳" && it.name == "普通频道" }
        assertNull(plain.sampleAesKey)
        assertNull(plain.sampleAesIv)

        // Old cached JSON without sampleAesKey/sampleAesIv deserializes cleanly; new fields round-trip.
        val legacyLine = Globals.json.decodeFromString<ChannelLine>("""{"url":"https://example.com/old.m3u8"}""")
        assertNull(legacyLine.sampleAesKey)
        assertNull(legacyLine.sampleAesIv)
        val newLine = ChannelLine(url = pearl.url, sampleAesKey = pearl.sampleAesKey, sampleAesIv = pearl.sampleAesIv)
        assertEquals(newLine, Globals.json.decodeFromString<ChannelLine>(Globals.json.encodeToString(newLine)))
    }

    @Test
    fun parsesHexPrefixedHexAndBase64KeyAndIv() {
        val b64Key = Base64.getEncoder().encodeToString(keyBytes)
        val b64UrlIv = Base64.getUrlEncoder().withoutPadding().encodeToString(ivBytes)

        val c1 = HlsSampleAesConfig.fromLine(keyHex, null)!!
        assertArrayEquals(keyBytes, c1.key)
        assertNull(c1.explicitIv)

        val c2 = HlsSampleAesConfig.fromLine("0x$keyHex", "0x1a2b")!!
        assertArrayEquals(keyBytes, c2.key)
        assertArrayEquals("00000000000000000000000000001a2b".decodeHex().toByteArray(), c2.explicitIv)

        val c3 = HlsSampleAesConfig.fromLine(b64Key, b64UrlIv)!!
        assertArrayEquals(keyBytes, c3.key)
        assertArrayEquals(ivBytes, c3.explicitIv)
    }

    @Test
    fun resolvesPlaylistIvForFairPlayIdentityAndClearSegments() {
        val manifest = """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:42
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:4,
            bumper.ts
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://ott_JUHD_hevc",KEYFORMAT="com.apple.streamingkeydelivery",KEYFORMATVERSIONS="1"
            #EXTINF:4,
            fp0.ts
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://ott_JUHD_hevc",KEYFORMAT="com.apple.streamingkeydelivery",IV=0x$ivHex
            #EXTINF:4,
            fp1.ts
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="https://key.example/k.key"
            #EXTINF:4,
            id0.ts
        """.trimIndent()

        val configNoIv = HlsSampleAesConfig(keyBytes, explicitIv = null)
        val parsed = HlsSampleAesPlaylistKeys.parse(
            baseUri = "https://cdn.example/live/",
            manifestText = manifest,
            config = configNoIv,
            resolveUri = { base, ref -> base + ref },
        )

        val bumper = parsed.segmentKeys.getValue("https://cdn.example/live/bumper.ts")
        assertFalse(bumper.encrypted)

        val fp0 = parsed.segmentKeys.getValue("https://cdn.example/live/fp0.ts")
        assertTrue(fp0.encrypted)
        assertArrayEquals(HlsSampleAesConfig.sequenceIv(43L), fp0.iv)

        val fp1 = parsed.segmentKeys.getValue("https://cdn.example/live/fp1.ts")
        assertTrue(fp1.encrypted)
        assertArrayEquals(ivBytes, fp1.iv)

        // Sequence moved: bumper=42, fp0=43, fp1=44, id0=45.
        val id0 = parsed.segmentKeys.getValue("https://cdn.example/live/id0.ts")
        assertTrue(id0.encrypted)
        assertArrayEquals(HlsSampleAesConfig.sequenceIv(45L), id0.iv)

        // Explicit #KODIPROP:hls.sample_aes.iv overrides manifest IV.
        val explicitIv = "fedcba9876543210fedcba9876543210".decodeHex().toByteArray()
        val parsedOverride = HlsSampleAesPlaylistKeys.parse(
            baseUri = "https://cdn.example/live/",
            manifestText = manifest,
            config = HlsSampleAesConfig(keyBytes, explicitIv = explicitIv),
            resolveUri = { base, ref -> base + ref },
        )
        assertArrayEquals(
            explicitIv,
            parsedOverride.segmentKeys.getValue("https://cdn.example/live/fp0.ts").iv,
        )
        assertArrayEquals(
            explicitIv,
            parsedOverride.segmentKeys.getValue("https://cdn.example/live/fp1.ts").iv,
        )
    }

    @Test
    fun decryptsH264AndHevcVideoNalsWithDoubleScepAndExactSkipBoundary() {
        val decryptor = HlsSampleAesDecryptor()

        // Include 00 00 03 in the clear leader/body AND force 00 00 01 inside ciphertext before outer SCEP.
        fun verifyVideoRoundTrip(isHevc: Boolean, nalHeaderBytes: ByteArray, tailRemainder: Int) {
            val bodyLen = 32 + 160 * 2 + tailRemainder - nalHeaderBytes.size
            val originalNal = ByteArray(nalHeaderBytes.size + bodyLen)
            nalHeaderBytes.copyInto(originalNal, 0)
            for (i in nalHeaderBytes.size until originalNal.size) {
                originalNal[i] = ((i * 37 + 11) and 0xFF).toByte()
            }
            // Plant an existing encoder SCEP sequence in the clear leader so double-SCEP turns it into 00 00 03 03 01.
            originalNal[10] = 0x00
            originalNal[11] = 0x00
            originalNal[12] = 0x03
            originalNal[13] = 0x01

            val working = originalNal.copyOf()
            val cipher = Cipher.getInstance("AES/CBC/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
            var pos = 32
            val packedPlain = ByteArrayOutputStream()
            while (working.size - pos > 16) {
                packedPlain.write(working, pos, 16)
                pos += 160
            }
            val encryptedPacked = cipher.doFinal(packedPlain.toByteArray())
            pos = 32
            var encPos = 0
            while (working.size - pos > 16) {
                encryptedPacked.copyInto(working, pos, encPos, encPos + 16)
                pos += 160
                encPos += 16
            }
            val wireNal = applyOneScepLayer(working)

            val buffer = ByteArray(4 + wireNal.size + 8)
            buffer[3] = 1
            wireNal.copyInto(buffer, 4)
            val decryptedLen = decryptor.decryptVideoNal(buffer, 4, wireNal.size, isHevc, keyBytes, ivBytes)
            assertEquals(originalNal.size, decryptedLen)
            assertArrayEquals(originalNal, buffer.copyOfRange(4, 4 + decryptedLen))
        }

        // H.264 IDR (type 5), including exact 16-byte tail (must stay unencrypted per Apple spec > 16 rule!).
        verifyVideoRoundTrip(isHevc = false, nalHeaderBytes = byteArrayOf(0x65), tailRemainder = 16)
        verifyVideoRoundTrip(isHevc = false, nalHeaderBytes = byteArrayOf(0x41), tailRemainder = 17)

        // HEVC IDR_W_RADL (type 19 -> byte0 = (19 << 1) = 0x26, byte1 = 0x01) and TRAIL_R (type 1 -> 0x02, 0x01).
        verifyVideoRoundTrip(isHevc = true, nalHeaderBytes = byteArrayOf(0x26, 0x01), tailRemainder = 16)
        verifyVideoRoundTrip(isHevc = true, nalHeaderBytes = byteArrayOf(0x02, 0x01), tailRemainder = 45)

        // HEVC SPS (type 33 -> byte0 = (33 << 1) = 0x42) > 48 bytes must NOT be modified.
        val sps = ByteArray(80) { (it + 1).toByte() }.also {
            it[0] = 0x42
            it[1] = 0x01
        }
        val spsCopy = sps.copyOf()
        assertEquals(sps.size, decryptor.decryptVideoNal(spsCopy, 0, spsCopy.size, true, keyBytes, ivBytes))
        assertArrayEquals(sps, spsCopy)
    }

    @Test
    fun decryptsAdtsEac3AndPackedAudioSegments() {
        val decryptor = HlsSampleAesDecryptor()

        // Build a 71-byte ADTS frame: 7-byte ADTS header + 16-byte clear leader + 3*16 encrypted + 0..15 tail -> 7 + 16 + 32 + 5 = 60 bytes.
        val frameLen = 60
        val clearAdts = ByteArray(frameLen) { (it * 13 + 7).toByte() }
        clearAdts[0] = 0xFF.toByte()
        clearAdts[1] = 0xF1.toByte() // no CRC (7-byte header)
        clearAdts[2] = 0x50.toByte()
        clearAdts[3] = ((frameLen ushr 11) and 0x03).toByte()
        clearAdts[4] = ((frameLen ushr 3) and 0xFF).toByte()
        clearAdts[5] = (((frameLen and 0x07) shl 5) or 0x1F).toByte()
        clearAdts[6] = 0xFC.toByte()

        val encryptedAdts = clearAdts.copyOf()
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        cipher.doFinal(encryptedAdts, 7 + 16, 32, encryptedAdts, 7 + 16)

        // Build an ID3v2.4 tag with PRIV "com.apple.streaming.audioDescription\0zaac..."
        val privPayload = "com.apple.streaming.audioDescription\u0000zaac\u0000\u0000\u0001\u0002\u0012\u0010"
            .toByteArray(Charsets.ISO_8859_1)
        val frameSize = privPayload.size
        val id3Body = ByteArrayOutputStream().apply {
            write("PRIV".toByteArray(Charsets.ISO_8859_1))
            write(byteArrayOf(0, 0, ((frameSize ushr 7) and 0x7F).toByte(), (frameSize and 0x7F).toByte()))
            write(byteArrayOf(0, 0))
            write(privPayload)
        }.toByteArray()
        val id3Header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            4, 0, 0,
            0, 0, ((id3Body.size ushr 7) and 0x7F).toByte(), (id3Body.size and 0x7F).toByte(),
        )
        val packedSegment = id3Header + id3Body + encryptedAdts
        val decryptedSegment = decryptor.decryptPackedAudioSegmentIfNeeded(packedSegment, keyBytes, ivBytes)
        assertArrayEquals(id3Header + id3Body + clearAdts, decryptedSegment)
    }

    private fun applyOneScepLayer(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(input.size + 16)
        var zeros = 0
        for (b in input) {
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
