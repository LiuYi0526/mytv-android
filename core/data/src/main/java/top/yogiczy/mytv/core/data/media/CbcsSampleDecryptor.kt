package top.yogiczy.mytv.core.data.media

import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Decrypts a CBCS sample after the extractor has written its IV and subsample table. */
class CbcsSampleDecryptor {
    private val cipher = Cipher.getInstance("AES/CBC/NoPadding")
    private var scratch = ByteArray(0)

    fun decrypt(
        data: ByteArray,
        encryptionSize: Int,
        size: Int,
        key: ByteArray,
        encryptedBlocks: Int,
        clearBlocks: Int,
        overrideIv: ByteArray? = null,
        fallbackIv: ByteArray? = null,
    ) {
        require(encryptionSize in 1..size && size <= data.size) { "Invalid CBCS sample size" }
        require(encryptedBlocks in 0..15 && clearBlocks in 0..15 &&
            (encryptedBlocks > 0 || clearBlocks == 0)) { "Invalid CBCS block pattern" }
        val header = ByteBuffer.wrap(data, 0, encryptionSize)
        val signal = header.get().toInt() and 0xff
        val ivSize = signal and 0x7f
        val effectiveFallbackIv = overrideIv ?: fallbackIv
        require(
            (ivSize == 8 || ivSize == 16 || (ivSize == 0 && effectiveFallbackIv != null)) &&
                header.remaining() >= ivSize,
        ) { "Invalid CBCS IV" }
        val iv = ByteArray(BLOCK_SIZE)
        if (ivSize > 0) header.get(iv, 0, ivSize)
        if (overrideIv != null) {
            require(overrideIv.size == BLOCK_SIZE) { "Invalid CBCS override IV" }
            overrideIv.copyInto(iv, 0, 0, BLOCK_SIZE)
        } else if (ivSize == 0 && fallbackIv != null) {
            require(fallbackIv.size == BLOCK_SIZE) { "Invalid CBCS fallback IV" }
            fallbackIv.copyInto(iv, 0, 0, BLOCK_SIZE)
        }
        val keySpec = SecretKeySpec(key, "AES")
        val ivSpec = IvParameterSpec(iv)
        if (signal and 0x80 == 0) {
            require(!header.hasRemaining()) { "Invalid CBCS encryption header" }
            decryptRange(data, encryptionSize, size - encryptionSize, keySpec, ivSpec, encryptedBlocks, clearBlocks)
            return
        }

        require(header.remaining() >= 2) { "Missing CBCS subsample count" }
        val count = header.short.toInt() and 0xffff
        require(header.remaining() == count * 6) { "Invalid CBCS subsample table" }
        var position = encryptionSize
        repeat(count) {
            val clear = header.short.toInt() and 0xffff
            val protectedSize = header.int
            require(clear <= size - position && protectedSize in 0..(size - position - clear)) {
                "CBCS subsample exceeds the sample"
            }
            position += clear
            // CBC chaining starts from the sample IV for each protected subsample.
            decryptRange(data, position, protectedSize, keySpec, ivSpec, encryptedBlocks, clearBlocks)
            position += protectedSize
        }
        require(position == size) { "CBCS subsample sizes do not match the sample" }
    }

    private fun decryptRange(
        data: ByteArray,
        start: Int,
        size: Int,
        key: SecretKeySpec,
        iv: IvParameterSpec,
        encryptedBlocks: Int,
        clearBlocks: Int,
    ) {
        val blocks = size / BLOCK_SIZE
        if (blocks == 0) return // The final partial block is clear.
        cipher.init(Cipher.DECRYPT_MODE, key, iv)
        if (clearBlocks == 0) {
            // A zero pattern (0:0) also denotes full-block CBC.
            cipher.doFinal(data, start, blocks * BLOCK_SIZE, data, start)
            return
        }

        val groupSize = encryptedBlocks + clearBlocks
        val packedSize = (blocks / groupSize * encryptedBlocks + minOf(blocks % groupSize, encryptedBlocks)) * BLOCK_SIZE
        if (scratch.size < packedSize) scratch = ByteArray(packedSize)
        // Skipped blocks stay clear and do not advance the CBC chain.
        for (copyBack in listOf(false, true)) {
            var packedOffset = 0
            for (block in 0 until blocks step groupSize) {
                val bytes = minOf(blocks - block, encryptedBlocks) * BLOCK_SIZE
                val offset = start + block * BLOCK_SIZE
                if (copyBack) scratch.copyInto(data, offset, packedOffset, packedOffset + bytes)
                else data.copyInto(scratch, packedOffset, offset, offset + bytes)
                packedOffset += bytes
            }
            if (!copyBack) cipher.doFinal(scratch, 0, packedSize, scratch, 0)
        }
    }

    private companion object {
        const val BLOCK_SIZE = 16
    }
}
