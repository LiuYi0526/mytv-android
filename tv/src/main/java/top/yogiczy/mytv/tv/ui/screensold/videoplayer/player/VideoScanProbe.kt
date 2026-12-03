package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.NalUnitUtil
import androidx.media3.container.ParsableNalUnitBitArray
import java.nio.ByteBuffer

internal enum class VideoScanType(val label: String) {
    PROGRESSIVE("逐行扫描"),
    INTERLACED("隔行扫描"),
}

/** Uses encoded headers, independently of whether the decoder outputs deinterlaced frames. */
@OptIn(UnstableApi::class)
internal class VideoScanProbe private constructor(format: Format) {
    private val mimeType = format.sampleMimeType
    private val avcSequences = mutableMapOf<Int, NalUnitUtil.SpsData>()
    private val avcPictures = mutableMapOf<Int, NalUnitUtil.PpsData>()
    private var samplesRemaining = 64
    var scanType: VideoScanType? = null
        private set

    init {
        for (data in format.initializationData) inspect(data, 0, data.size)
        if (scanType == null && avcSequences.isNotEmpty() && avcSequences.values.all { it.frameMbsOnlyFlag }) {
            scanType = VideoScanType.PROGRESSIVE
        }
    }

    fun readSample(data: ByteBuffer, start: Int, length: Int, keyFrame: Boolean) {
        if (scanType != null || length <= 0 || (samplesRemaining == 0 && !keyFrame)) return
        if (samplesRemaining > 0) samplesRemaining--
        val count = minOf(length, 8_192)
        if (data.hasArray()) {
            val offset = data.arrayOffset() + start
            inspect(data.array(), offset, offset + count)
        } else {
            val prefix = ByteArray(count)
            data.duplicate().apply { position(start); get(prefix) }
            inspect(prefix, 0, count)
        }
    }

    private fun inspect(data: ByteArray, start: Int, end: Int) {
        val prefixFlags = BooleanArray(3)
        var prefix = NalUnitUtil.findNalUnit(data, start, end, prefixFlags)
        while (scanType == null && prefix + 3 < end) {
            val offset = prefix + 3
            NalUnitUtil.clearPrefixFlags(prefixFlags)
            prefix = NalUnitUtil.findNalUnit(data, offset + 1, end, prefixFlags)
            try {
                scanType = when (mimeType) {
                    MimeTypes.VIDEO_H264 -> inspectAvc(data, offset, prefix)
                    MimeTypes.VIDEO_H265 -> inspectHevc(data, offset, prefix)
                    MimeTypes.VIDEO_MPEG2 -> inspectMpeg2(data, offset, prefix)
                    else -> null
                }
            } catch (_: RuntimeException) {
                // Initialization can be incomplete, and a sample prefix can end mid-header.
            }
        }
    }

    private fun inspectAvc(data: ByteArray, offset: Int, end: Int): VideoScanType? {
        when (data[offset].toInt() and 0x1f) {
            7 -> NalUnitUtil.parseSpsNalUnit(data, offset, end).let {
                if (it.seqParameterSetId in 0..31 && it.frameNumLength in 4..16) avcSequences[it.seqParameterSetId] = it
            }
            8 -> NalUnitUtil.parsePpsNalUnit(data, offset, end).let {
                if (it.picParameterSetId in 0..255 && it.seqParameterSetId in 0..31) avcPictures[it.picParameterSetId] = it
            }
            1, 2, 5 -> {
                val bits = ParsableNalUnitBitArray(data, offset + 1, end)
                if (!bits.canReadExpGolombCodedNum()) return null
                bits.readUnsignedExpGolombCodedInt() // first_mb_in_slice
                if (!bits.canReadExpGolombCodedNum()) return null
                bits.readUnsignedExpGolombCodedInt() // slice_type
                if (!bits.canReadExpGolombCodedNum()) return null
                val pps = avcPictures[bits.readUnsignedExpGolombCodedInt()] ?: return null
                val sps = avcSequences[pps.seqParameterSetId] ?: return null
                if (sps.frameMbsOnlyFlag) return VideoScanType.PROGRESSIVE
                val prefixLength = sps.frameNumLength + if (sps.separateColorPlaneFlag) 2 else 0
                if (!bits.canReadBits(prefixLength + 1)) return null
                bits.skipBits(prefixLength)
                if (bits.readBit()) return VideoScanType.INTERLACED // field_pic_flag
            }
        }
        return null
    }

    private fun inspectHevc(data: ByteArray, offset: Int, end: Int): VideoScanType? {
        if ((data[offset].toInt() and 0x7e) shr 1 != NalUnitUtil.H265_NAL_UNIT_TYPE_SPS) return null
        val flags = NalUnitUtil.parseH265SpsNalUnit(data, offset, end, null)
            .profileTierLevel?.constraintBytes?.firstOrNull() ?: return null
        // The two source flags can both be unset or both be set, so only exclusive flags classify.
        return when (flags and 0xc0) {
            0x80 -> VideoScanType.PROGRESSIVE
            0x40 -> VideoScanType.INTERLACED
            else -> null
        }
    }

    private fun inspectMpeg2(data: ByteArray, offset: Int, end: Int): VideoScanType? {
        if (end - offset < 3 || (data[offset].toInt() and 0xff) != 0xb5) return null
        return when (data[offset + 1].toInt() and 0xf0) {
            // A zero progressive_sequence flag allows both frame and field pictures.
            0x10 -> VideoScanType.PROGRESSIVE.takeIf { data[offset + 2].toInt() and 0x08 != 0 }
            0x80 -> {
                if (end - offset < 6) return null
                val pictureStructure = data[offset + 3].toInt() and 0x03
                val progressiveFrame = data[offset + 5].toInt() and 0x80 != 0
                VideoScanType.INTERLACED.takeIf { pictureStructure in 1..2 || (pictureStructure == 3 && !progressiveFrame) }
            }
            else -> null
        }
    }

    companion object {
        fun from(format: Format): VideoScanProbe? = when (format.sampleMimeType) {
            MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265, MimeTypes.VIDEO_MPEG2 -> VideoScanProbe(format)
            else -> null
        }
    }
}
