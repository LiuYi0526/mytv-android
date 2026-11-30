package top.yogiczy.mytv.core.data.media

import okio.ByteString.Companion.decodeHex
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.nio.ByteBuffer

class CbcsSampleDecryptorTest {
    private val key = "2b7e151628aed2a6abf7158809cf4f3c".decodeHex().toByteArray()
    private val iv = "000102030405060708090a0b0c0d0e0f".decodeHex().toByteArray()
    // The first two blocks of the NIST SP 800-38A AES-CBC example.
    private val firstCipher = "7649abac8119b246cee98e9b12e9197d".decodeHex().toByteArray()
    private val secondCipher = "5086cb9b507219ee95db113a917678b2".decodeHex().toByteArray()
    private val firstClear = "6bc1bee22e409f96e93d7e117393172a".decodeHex().toByteArray()
    private val secondClear = "ae2d8a571e03ac9c9eb76fac45af8e51".decodeHex().toByteArray()

    @Test fun fullSampleDecryptsAlignedBlocksAndLeavesPartialTailClear() {
        val header = byteArrayOf(16) + iv
        val tail = byteArrayOf(1, 2, 3)
        val sample = header + firstCipher + secondCipher + tail
        CbcsSampleDecryptor().decrypt(sample, header.size, sample.size, key, 0, 0)
        assertArrayEquals(header + firstClear + secondClear + tail, sample)
    }

    @Test fun skipsPatternBlocksAndRestartsTheIvForEachSubsample() {
        val unchanged = ByteArray(16) { 5 }
        val header = ByteBuffer.allocate(31)
            .put(0x90.toByte()).put(iv)
            .putShort(2)
            .putShort(1).putInt(48)
            .putShort(1).putInt(16)
            .array()
        val prefix = byteArrayOf(9)
        val sample = header + prefix + firstCipher + unchanged + secondCipher + prefix + firstCipher
        CbcsSampleDecryptor().decrypt(sample, header.size, sample.size, key, 1, 1)
        assertArrayEquals(header + prefix + firstClear + unchanged + secondClear + prefix + firstClear, sample)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedSubsampleTable() {
        val header = byteArrayOf(0x90.toByte()) + iv + byteArrayOf(0, 1, 0, 0)
        val sample = header + firstCipher
        CbcsSampleDecryptor().decrypt(sample, header.size, sample.size, key, 1, 9)
    }
}
