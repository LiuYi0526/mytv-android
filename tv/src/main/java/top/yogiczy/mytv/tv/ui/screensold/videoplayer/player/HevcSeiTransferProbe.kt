package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.NalUnitUtil
import java.nio.ByteBuffer

/** Reads transfer characteristics and HDR metadata from base-layer HEVC SEI messages. */
@OptIn(UnstableApi::class)
internal class HevcSeiTransferProbe(initializationData: List<ByteArray>) {
    private var samplesRemaining = 64
    var preferredTransfer: Int? = null
        private set
    var hasHdrStaticMetadata = false
        private set
    var hasHdr10Plus = false
        private set

    init {
        for (data in initializationData) {
            val transfer = readRegion(data, 0, data.size)
            if (preferredTransfer == null) preferredTransfer = transfer
        }
    }

    fun readSample(data: ByteBuffer, start: Int, length: Int, keyFrame: Boolean) {
        if (length <= 0 || (!keyFrame && samplesRemaining == 0)) return
        if (samplesRemaining > 0) samplesRemaining--

        val regionSize = minOf(length, MAX_REGION_BYTES)
        val prefixTransfer = readRegion(data, start, regionSize)
        val suffixTransfer = if (regionSize < length) {
            readRegion(data, start + length - regionSize, regionSize)
        } else null
        (prefixTransfer ?: suffixTransfer)?.let { preferredTransfer = it }
    }

    private fun readRegion(data: ByteBuffer, start: Int, length: Int): Int? {
        if (data.hasArray()) {
            val offset = data.arrayOffset() + start
            return readRegion(data.array(), offset, offset + length)
        }
        val bytes = ByteArray(length)
        data.duplicate().apply { position(start); get(bytes) }
        return readRegion(bytes, 0, length)
    }

    private fun readRegion(data: ByteArray, start: Int, end: Int): Int? {
        val prefixFlags = BooleanArray(3)
        var prefix = NalUnitUtil.findNalUnit(data, start, end, prefixFlags)
        var transfer: Int? = null
        while (prefix + 5 < end) {
            val header = prefix + 3
            NalUnitUtil.clearPrefixFlags(prefixFlags)
            prefix = NalUnitUtil.findNalUnit(data, header + 2, end, prefixFlags)
            val unitType = (data[header].toInt() and 0x7e) shr 1
            val layerId = ((data[header].toInt() and 1) shl 5) or ((data[header + 1].toInt() and 0xf8) shr 3)
            if (layerId == 0 && (unitType == NalUnitUtil.H265_NAL_UNIT_TYPE_PREFIX_SEI ||
                    unitType == NalUnitUtil.H265_NAL_UNIT_TYPE_SUFFIX_SEI)
            ) {
                val candidate = readSei(data, header + 2, prefix)
                if (transfer == null) transfer = candidate
            }
        }
        return transfer
    }

    private fun readSei(data: ByteArray, start: Int, end: Int): Int? {
        val rbsp = data.copyOfRange(start, end)
        val input = ParsableByteArray(rbsp, NalUnitUtil.unescapeStream(rbsp, rbsp.size))
        var transfer: Int? = null
        while (input.bytesLeft() > 1) {
            val type = input.readSeiNumber() ?: break
            val size = input.readSeiNumber() ?: break
            if (size > input.bytesLeft()) break
            val payloadStart = input.position
            when {
                type == ALTERNATIVE_TRANSFER_CHARACTERISTICS && size == 1 -> {
                    val candidate = ColorInfo.isoTransferCharacteristicsToColorTransfer(input.readUnsignedByte())
                    if (transfer == null && candidate != Format.NO_VALUE) transfer = candidate
                }
                type == MASTERING_DISPLAY_COLOR_VOLUME && size == 24 ||
                    type == CONTENT_LIGHT_LEVEL && size == 4 -> hasHdrStaticMetadata = true
                type == REGISTERED_USER_DATA && size > 7 -> {
                    if (input.isHdr10Plus()) hasHdr10Plus = true
                }
            }
            input.position = payloadStart + size
        }
        return transfer
    }

    private fun ParsableByteArray.isHdr10Plus(): Boolean =
        readUnsignedByte() == 0xb5 && readUnsignedShort() == 0x003c &&
            readUnsignedShort() == 0x0001 && readUnsignedByte() == 4 && readUnsignedByte() in 0..1

    private fun ParsableByteArray.readSeiNumber(): Int? {
        var value = 0
        while (bytesLeft() > 0) {
            val next = readUnsignedByte()
            value += next
            if (next != 0xff) return value
        }
        return null
    }

    private companion object {
        const val REGISTERED_USER_DATA = 4
        const val MASTERING_DISPLAY_COLOR_VOLUME = 137
        const val CONTENT_LIGHT_LEVEL = 144
        const val ALTERNATIVE_TRANSFER_CHARACTERISTICS = 147
        const val MAX_REGION_BYTES = 16 * 1024
    }
}
