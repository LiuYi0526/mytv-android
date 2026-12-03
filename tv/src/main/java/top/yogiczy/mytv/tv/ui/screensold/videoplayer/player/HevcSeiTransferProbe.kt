package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.NalUnitUtil
import java.nio.ByteBuffer

/** Reads preferred transfer characteristics for the diagnostics overlay. */
@OptIn(UnstableApi::class)
internal class HevcSeiTransferProbe(initializationData: List<ByteArray>) {
    private var samplesRemaining = 64
    var preferredTransfer: Int? = initializationData.firstNotNullOfOrNull { readRegion(it, 0, it.size) }
        private set

    fun readSample(data: ByteBuffer, start: Int, length: Int, keyFrame: Boolean) {
        if (length <= 0 || (!keyFrame && (samplesRemaining == 0 || preferredTransfer != null))) return
        if (samplesRemaining > 0) samplesRemaining--

        val regionSize = minOf(length, MAX_REGION_BYTES)
        val transfer = readRegion(data, start, regionSize)
            ?: if (regionSize < length) readRegion(data, start + length - regionSize, regionSize) else null
        if (transfer != null) preferredTransfer = transfer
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
        while (prefix + 5 < end) {
            val header = prefix + 3
            NalUnitUtil.clearPrefixFlags(prefixFlags)
            prefix = NalUnitUtil.findNalUnit(data, header + 2, end, prefixFlags)
            val unitType = (data[header].toInt() and 0x7e) shr 1
            val layerId = ((data[header].toInt() and 1) shl 5) or ((data[header + 1].toInt() and 0xf8) shr 3)
            if (layerId == 0 && (unitType == NalUnitUtil.H265_NAL_UNIT_TYPE_PREFIX_SEI ||
                    unitType == NalUnitUtil.H265_NAL_UNIT_TYPE_SUFFIX_SEI)
            ) {
                readSei(data, header + 2, prefix)?.let { return it }
            }
        }
        return null
    }

    private fun readSei(data: ByteArray, start: Int, end: Int): Int? {
        val rbsp = data.copyOfRange(start, end)
        val input = ParsableByteArray(rbsp, NalUnitUtil.unescapeStream(rbsp, rbsp.size))
        while (input.bytesLeft() > 1) {
            val type = input.readSeiNumber() ?: break
            val size = input.readSeiNumber() ?: break
            if (size > input.bytesLeft()) break
            if (type == ALTERNATIVE_TRANSFER_CHARACTERISTICS && size == 1) {
                val transfer = ColorInfo.isoTransferCharacteristicsToColorTransfer(input.readUnsignedByte())
                if (transfer != Format.NO_VALUE) return transfer
            } else input.skipBytes(size)
        }
        return null
    }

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
        const val ALTERNATIVE_TRANSFER_CHARACTERISTICS = 147
        const val MAX_REGION_BYTES = 16 * 1024
    }
}
