package top.yogiczy.mytv.core.data.media

import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.decodeHex

data class HlsSampleAesConfig(
    val key: ByteArray,
    val explicitIv: ByteArray? = null,
) {
    init {
        require(key.size == BLOCK_SIZE) { "HLS SAMPLE-AES key must be 16 bytes" }
        require(explicitIv == null || explicitIv.size == BLOCK_SIZE) { "HLS SAMPLE-AES IV must be 16 bytes" }
    }

    companion object {
        private const val BLOCK_SIZE = 16
        private val HEX_32 = Regex("[0-9a-fA-F]{32}")
        private val HEX_UP_TO_32 = Regex("[0-9a-fA-F]{1,32}")

        fun fromLine(rawKey: String?, rawIv: String?): HlsSampleAesConfig? {
            val cleanKey = rawKey?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim().orEmpty()
            val cleanIv = rawIv?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim().orEmpty()
            if (cleanKey.isEmpty() && cleanIv.isEmpty()) return null
            require(cleanKey.isNotEmpty()) { "HLS SAMPLE-AES requires hls.sample_aes.key" }
            val key = parseKey(cleanKey)
            val iv = if (cleanIv.isEmpty()) null else parseIv(cleanIv)
            return HlsSampleAesConfig(key, iv)
        }

        fun parseKey(raw: String): ByteArray {
            val value = raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
            val strippedHex = if (value.startsWith("0x", ignoreCase = true)) value.substring(2) else null
            if (strippedHex != null && HEX_32.matches(strippedHex)) {
                return strippedHex.lowercase().decodeHex().toByteArray()
            }
            if (HEX_32.matches(value)) {
                return value.lowercase().decodeHex().toByteArray()
            }
            val b64 = value.decodeBase64()
            if (b64 != null && b64.size == BLOCK_SIZE) {
                return b64.toByteArray()
            }
            throw IllegalArgumentException("HLS SAMPLE-AES key must be 32 hex chars or 16-byte Base64")
        }

        fun parseIv(raw: String): ByteArray {
            val value = raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
            if (value.startsWith("0x", ignoreCase = true)) {
                val hex = value.substring(2)
                require(HEX_UP_TO_32.matches(hex)) { "Invalid HLS SAMPLE-AES hex IV" }
                return hex.padStart(32, '0').lowercase().decodeHex().toByteArray()
            }
            if (HEX_32.matches(value)) {
                return value.lowercase().decodeHex().toByteArray()
            }
            val b64 = value.decodeBase64()
            if (b64 != null && b64.size == BLOCK_SIZE) {
                return b64.toByteArray()
            }
            if (HEX_UP_TO_32.matches(value)) {
                return value.padStart(32, '0').lowercase().decodeHex().toByteArray()
            }
            throw IllegalArgumentException("HLS SAMPLE-AES IV must be 128-bit hex or 16-byte Base64")
        }

        fun sequenceIv(mediaSequence: Long): ByteArray =
            ByteBuffer.allocate(BLOCK_SIZE).putLong(8, mediaSequence).array()
    }
}

data class HlsSampleAesSegmentKey(
    val encrypted: Boolean,
    val iv: ByteArray?,
)

object HlsSampleAesPlaylistKeys {
    private val ATTR_METHOD = Regex("""(?:^|,)METHOD=([A-Z0-9-]+)""", RegexOption.IGNORE_CASE)
    private val ATTR_IV = Regex("""(?:^|,)IV=(0x[0-9a-fA-F]{1,32}|"[^"]+")""", RegexOption.IGNORE_CASE)
    private val ATTR_KEYFORMAT = Regex("""(?:^|,)KEYFORMAT="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val ATTR_URI = Regex("""(?:^|,)URI="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val TAG_MEDIA_SEQ = Regex("""^#EXT-X-MEDIA-SEQUENCE:(\d+)""", RegexOption.IGNORE_CASE)

    data class ParsedPlaylistKeys(
        val sessionKey: HlsSampleAesSegmentKey? = null,
        val segmentKeys: Map<String, HlsSampleAesSegmentKey> = emptyMap(),
    )

    fun parse(
        baseUri: String,
        manifestText: String,
        config: HlsSampleAesConfig,
        defaultSessionKey: HlsSampleAesSegmentKey? = null,
        resolveUri: (base: String, ref: String) -> String,
    ): ParsedPlaylistKeys {
        var mediaSequence = 0L
        var activeMethod: String? = null
        var activeTagIv: ByteArray? = null
        var sessionKey: HlsSampleAesSegmentKey? = null
        val segments = LinkedHashMap<String, HlsSampleAesSegmentKey>()

        fun currentSegmentKey(sequence: Long): HlsSampleAesSegmentKey? {
            val method = activeMethod ?: return defaultSessionKey
            if (method.equals("NONE", ignoreCase = true)) {
                return HlsSampleAesSegmentKey(encrypted = false, iv = null)
            }
            if (!method.equals("SAMPLE-AES", ignoreCase = true)) {
                return HlsSampleAesSegmentKey(encrypted = false, iv = null)
            }
            val resolvedIv = config.explicitIv
                ?: activeTagIv
                ?: HlsSampleAesConfig.sequenceIv(sequence)
            return HlsSampleAesSegmentKey(encrypted = true, iv = resolvedIv)
        }

        manifestText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) return@forEach
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSequence = TAG_MEDIA_SEQ.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                }

                line.startsWith("#EXT-X-SESSION-KEY:", ignoreCase = true) -> {
                    val attrs = line.substringAfter(':')
                    val method = ATTR_METHOD.find(attrs)?.groupValues?.get(1)
                    if (method.equals("SAMPLE-AES", ignoreCase = true)) {
                        val tagIv = ATTR_IV.find(attrs)?.groupValues?.get(1)?.let {
                            runCatching { HlsSampleAesConfig.parseIv(it) }.getOrNull()
                        }
                        val iv = config.explicitIv ?: tagIv ?: ByteArray(16)
                        sessionKey = HlsSampleAesSegmentKey(encrypted = true, iv = iv)
                    }
                }

                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val attrs = line.substringAfter(':')
                    activeMethod = ATTR_METHOD.find(attrs)?.groupValues?.get(1)
                    activeTagIv = ATTR_IV.find(attrs)?.groupValues?.get(1)?.let {
                        runCatching { HlsSampleAesConfig.parseIv(it) }.getOrNull()
                    }
                }

                line.startsWith("#EXT-X-PART:", ignoreCase = true) ||
                    line.startsWith("#EXT-X-PRELOAD-HINT:", ignoreCase = true) -> {
                    val partUri = ATTR_URI.find(line.substringAfter(':'))?.groupValues?.get(1)
                    val segKey = currentSegmentKey(mediaSequence)
                    if (!partUri.isNullOrBlank() && segKey != null) {
                        segments[resolveUri(baseUri, partUri)] = segKey
                    }
                }

                !line.startsWith("#") -> {
                    val segKey = currentSegmentKey(mediaSequence)
                    if (segKey != null) {
                        segments[resolveUri(baseUri, line)] = segKey
                    }
                    mediaSequence++
                }
            }
        }
        return ParsedPlaylistKeys(sessionKey = sessionKey, segmentKeys = segments)
    }
}

/**
 * Decrypts HLS SAMPLE-AES elementary video NAL units and audio frames (Apple MPEG-2 Stream
 * Encryption Format for HTTP Live Streaming).
 */
class HlsSampleAesDecryptor {
    private val cipher = Cipher.getInstance("AES/CBC/NoPadding")
    private var scratch = ByteArray(0)

    fun decryptVideoNal(
        data: ByteArray,
        offset: Int,
        length: Int,
        isHevc: Boolean,
        key: ByteArray,
        iv: ByteArray,
    ): Int {
        if (!isEncryptedVideoNal(data, offset, length, isHevc)) return length
        val unescapedLength = removeOneScepLayer(data, offset, length)
        if (unescapedLength <= VIDEO_MIN_ENCRYPTED_NAL_SIZE) return unescapedLength

        val end = offset + unescapedLength
        var blockCount = 0
        var probe = offset + VIDEO_CLEAR_LEADER_BYTES
        while (end - probe > BLOCK_SIZE) {
            blockCount++
            probe += VIDEO_STRIDE_BYTES
        }
        if (blockCount == 0) return unescapedLength

        val packedBytes = blockCount * BLOCK_SIZE
        if (scratch.size < packedBytes) scratch = ByteArray(packedBytes)

        var pos = offset + VIDEO_CLEAR_LEADER_BYTES
        var packedOffset = 0
        repeat(blockCount) {
            data.copyInto(scratch, packedOffset, pos, pos + BLOCK_SIZE)
            pos += VIDEO_STRIDE_BYTES
            packedOffset += BLOCK_SIZE
        }

        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        cipher.doFinal(scratch, 0, packedBytes, scratch, 0)

        pos = offset + VIDEO_CLEAR_LEADER_BYTES
        packedOffset = 0
        repeat(blockCount) {
            scratch.copyInto(data, pos, packedOffset, packedOffset + BLOCK_SIZE)
            pos += VIDEO_STRIDE_BYTES
            packedOffset += BLOCK_SIZE
        }
        return unescapedLength
    }

    fun decryptAudioPayload(
        data: ByteArray,
        start: Int,
        size: Int,
        key: ByteArray,
        iv: ByteArray,
    ) {
        if (size < AUDIO_CLEAR_LEADER_BYTES + BLOCK_SIZE) return
        val encryptedBlocks = (size - AUDIO_CLEAR_LEADER_BYTES) / BLOCK_SIZE
        if (encryptedBlocks <= 0) return
        val encryptedBytes = encryptedBlocks * BLOCK_SIZE
        val encryptedStart = start + AUDIO_CLEAR_LEADER_BYTES
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        cipher.doFinal(data, encryptedStart, encryptedBytes, data, encryptedStart)
    }

    fun decryptPackedAudioSegmentIfNeeded(
        bytes: ByteArray,
        key: ByteArray,
        iv: ByteArray,
    ): ByteArray {
        val (payloadOffset, kind) = parsePackedAudioId3Prefix(bytes) ?: return bytes
        val copy = bytes.copyOf()
        var pos = payloadOffset
        while (pos < copy.size) {
            val step = when (kind) {
                PackedAudioKind.ADTS -> {
                    val info = adtsFrameInfo(copy, pos, copy.size) ?: break
                    if (pos + info.frameLength > copy.size) break
                    decryptAudioPayload(
                        copy,
                        pos + info.headerLength,
                        info.frameLength - info.headerLength,
                        key,
                        iv,
                    )
                    info.frameLength
                }

                PackedAudioKind.AC3_OR_EAC3 -> {
                    val frameLen = ac3OrEac3FrameLength(copy, pos, copy.size) ?: break
                    if (pos + frameLen > copy.size) break
                    decryptAudioPayload(copy, pos, frameLen, key, iv)
                    frameLen
                }
            }
            if (step <= 0) break
            pos += step
        }
        return copy
    }

    data class AdtsFrameInfo(val headerLength: Int, val frameLength: Int)

    enum class PackedAudioKind { ADTS, AC3_OR_EAC3 }

    companion object {
        private const val BLOCK_SIZE = 16
        private const val VIDEO_CLEAR_LEADER_BYTES = 32
        private const val VIDEO_MIN_ENCRYPTED_NAL_SIZE = 48
        private const val VIDEO_STRIDE_BYTES = 160 // 16 encrypted + 144 clear (1:9 pattern)
        private const val AUDIO_CLEAR_LEADER_BYTES = 16
        private const val APPLE_AUDIO_DESC_OWNER = "com.apple.streaming.audioDescription"

        // ATSC A/52 Table 5.18: 2-byte word counts indexed by [frmsizcod][fscod].
        private val AC3_FRAME_SIZE_WORDS = arrayOf(
            intArrayOf(64, 69, 96), intArrayOf(64, 70, 96),
            intArrayOf(80, 87, 120), intArrayOf(80, 88, 120),
            intArrayOf(96, 104, 144), intArrayOf(96, 105, 144),
            intArrayOf(112, 121, 168), intArrayOf(112, 122, 168),
            intArrayOf(128, 139, 192), intArrayOf(128, 140, 192),
            intArrayOf(160, 174, 240), intArrayOf(160, 175, 240),
            intArrayOf(192, 208, 288), intArrayOf(192, 209, 288),
            intArrayOf(224, 243, 336), intArrayOf(224, 244, 336),
            intArrayOf(256, 278, 384), intArrayOf(256, 279, 384),
            intArrayOf(320, 348, 480), intArrayOf(320, 349, 480),
            intArrayOf(384, 417, 576), intArrayOf(384, 418, 576),
            intArrayOf(448, 487, 672), intArrayOf(448, 488, 672),
            intArrayOf(512, 557, 768), intArrayOf(512, 558, 768),
            intArrayOf(640, 696, 960), intArrayOf(640, 697, 960),
            intArrayOf(768, 835, 1152), intArrayOf(768, 836, 1152),
            intArrayOf(896, 975, 1344), intArrayOf(896, 976, 1344),
            intArrayOf(1024, 1114, 1536), intArrayOf(1024, 1115, 1536),
            intArrayOf(1152, 1253, 1728), intArrayOf(1152, 1254, 1728),
            intArrayOf(1280, 1393, 1920), intArrayOf(1280, 1394, 1920),
        )

        fun isEncryptedVideoNal(data: ByteArray, offset: Int, length: Int, isHevc: Boolean): Boolean {
            if (length <= VIDEO_MIN_ENCRYPTED_NAL_SIZE) return false
            return if (isHevc) {
                val nalType = (data[offset].toInt() ushr 1) and 0x3F
                nalType in 0..31
            } else {
                val nalType = data[offset].toInt() and 0x1F
                nalType == 1 || nalType == 5
            }
        }

        internal fun removeOneScepLayer(data: ByteArray, offset: Int, length: Int): Int {
            var read = offset
            var write = offset
            val end = offset + length
            while (read < end) {
                if (end - read >= 3 &&
                    data[read] == 0.toByte() &&
                    data[read + 1] == 0.toByte() &&
                    data[read + 2] == 3.toByte() &&
                    (end - read == 3 || (data[read + 3].toInt() and 0xFF) <= 3)
                ) {
                    data[write] = 0
                    data[write + 1] = 0
                    read += 3
                    write += 2
                } else {
                    data[write] = data[read]
                    read++
                    write++
                }
            }
            return write - offset
        }

        fun adtsFrameInfo(data: ByteArray, offset: Int, limit: Int): AdtsFrameInfo? {
            if (limit - offset < 7) return null
            if ((data[offset].toInt() and 0xFF) != 0xFF || (data[offset + 1].toInt() and 0xF6) != 0xF0) {
                return null
            }
            val hasCrc = (data[offset + 1].toInt() and 0x01) == 0
            val headerLen = if (hasCrc) 9 else 7
            if (limit - offset < headerLen) return null
            val frameLen = ((data[offset + 3].toInt() and 0x03) shl 11) or
                ((data[offset + 4].toInt() and 0xFF) shl 3) or
                ((data[offset + 5].toInt() and 0xE0) ushr 5)
            if (frameLen < headerLen) return null
            return AdtsFrameInfo(headerLen, frameLen)
        }

        fun ac3OrEac3FrameLength(data: ByteArray, offset: Int, limit: Int): Int? {
            if (limit - offset < 6) return null
            if ((data[offset].toInt() and 0xFF) != 0x0B || (data[offset + 1].toInt() and 0xFF) != 0x77) {
                return null
            }
            val bsid = (data[offset + 5].toInt() and 0xF8) ushr 3
            return if (bsid > 10) {
                if (bsid > 16) return null
                val words = (((data[offset + 2].toInt() and 0x07) shl 8) or (data[offset + 3].toInt() and 0xFF)) + 1
                words * 2
            } else {
                val fscod = (data[offset + 4].toInt() and 0xC0) ushr 6
                val frmsizcod = data[offset + 4].toInt() and 0x3F
                if (fscod >= 3 || frmsizcod >= AC3_FRAME_SIZE_WORDS.size) return null
                AC3_FRAME_SIZE_WORDS[frmsizcod][fscod] * 2
            }
        }

        internal fun parsePackedAudioId3Prefix(bytes: ByteArray): Pair<Int, PackedAudioKind>? {
            var pos = 0
            var detected: PackedAudioKind? = null
            while (pos + 10 <= bytes.size &&
                bytes[pos] == 'I'.code.toByte() &&
                bytes[pos + 1] == 'D'.code.toByte() &&
                bytes[pos + 2] == '3'.code.toByte()
            ) {
                val versionMajor = bytes[pos + 3].toInt() and 0xFF
                val flags = bytes[pos + 5].toInt() and 0xFF
                val tagBodySize = synchsafeInt(bytes, pos + 6) ?: break
                val footerSize = if (flags and 0x10 != 0) 10 else 0
                val tagEnd = pos + 10 + tagBodySize + footerSize
                if (tagEnd > bytes.size) break

                var framePos = pos + 10
                if (flags and 0x40 != 0 && framePos + 4 <= tagEnd) {
                    val extSize = if (versionMajor >= 4) synchsafeInt(bytes, framePos) ?: 0
                    else ByteBuffer.wrap(bytes, framePos, 4).int
                    framePos += if (versionMajor >= 4) extSize else 4 + extSize
                }
                val bodyLimit = pos + 10 + tagBodySize
                while (framePos + 10 <= bodyLimit) {
                    if (bytes[framePos] == 0.toByte()) break
                    val id = String(bytes, framePos, 4, Charsets.ISO_8859_1)
                    val frameSize = if (versionMajor >= 4) {
                        synchsafeInt(bytes, framePos + 4) ?: break
                    } else {
                        ByteBuffer.wrap(bytes, framePos + 4, 4).int
                    }
                    if (frameSize < 0 || framePos + 10 + frameSize > bodyLimit) break
                    if (id == "PRIV") {
                        val payloadStart = framePos + 10
                        val payloadEnd = payloadStart + frameSize
                        var zeroIdx = payloadStart
                        while (zeroIdx < payloadEnd && bytes[zeroIdx] != 0.toByte()) zeroIdx++
                        if (zeroIdx < payloadEnd) {
                            val owner = String(bytes, payloadStart, zeroIdx - payloadStart, Charsets.ISO_8859_1)
                            val privStart = zeroIdx + 1
                            if (owner == APPLE_AUDIO_DESC_OWNER && payloadEnd - privStart >= 4) {
                                when (String(bytes, privStart, 4, Charsets.ISO_8859_1)) {
                                    "zaac", "zach", "zacp" -> detected = PackedAudioKind.ADTS
                                    "zac3", "zec3" -> detected = PackedAudioKind.AC3_OR_EAC3
                                }
                            }
                        }
                    }
                    framePos += 10 + frameSize
                }
                pos = tagEnd
            }
            return detected?.let { pos to it }
        }

        private fun synchsafeInt(bytes: ByteArray, offset: Int): Int? {
            if (offset + 4 > bytes.size) return null
            val b0 = bytes[offset].toInt() and 0xFF
            val b1 = bytes[offset + 1].toInt() and 0xFF
            val b2 = bytes[offset + 2].toInt() and 0xFF
            val b3 = bytes[offset + 3].toInt() and 0xFF
            if ((b0 or b1 or b2 or b3) and 0x80 != 0) return null
            return (b0 shl 21) or (b1 shl 14) or (b2 shl 7) or b3
        }
    }
}
