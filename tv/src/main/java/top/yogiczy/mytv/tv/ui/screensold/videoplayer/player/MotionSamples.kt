package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.SeekableMuxerOutput
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

/** A short, bounded history of clear access units in decoder order. Never write on the player thread. */
@OptIn(UnstableApi::class)
internal class MotionSamples {
    private data class Sample(val pts: Long, val key: Boolean, val bytes: ByteArray)

    private var format: Format? = null
    private val samples = ArrayDeque<Sample>()
    private var bytes = 0
    private var endUs = 0L
    private var transfer: Int? = null
    private val limit = minOf(32L shl 20, Runtime.getRuntime().maxMemory() / 10)
    private var invalid = false

    @Synchronized fun reset() {
        if (targetUs != null) invalid = true
        samples.clear()
        bytes = 0
        endUs = 0
        format = null
    }

    private var targetUs: Long? = null

    @Synchronized fun append(source: Format?, input: DecoderInputBuffer, start: Int, length: Int, preferred: Int?) {
        if (invalid || (targetUs != null && ready())) return
        if (input.isEncrypted || source == null || source.drmInitData != null ||
            source.cryptoType != C.CRYPTO_TYPE_NONE || source.initializationData.isEmpty() ||
            (source.sampleMimeType != MimeTypes.VIDEO_H264 && source.sampleMimeType != MimeTypes.VIDEO_H265)
        ) {
            reset()
            return
        }
        val data = input.data ?: return
        val pts = input.timeUs
        if (format != source || pts < endUs - 1_000_000 || pts > endUs + 1_000_000) reset()
        if (invalid || length !in 1..limit || start < 0 || length > data.position() - start) return
        if (targetUs != null && bytes + length > limit) {
            reset()
            return
        }
        if (samples.isEmpty() && !input.isKeyFrame) return
        format = source
        transfer = preferred
        endUs = maxOf(endUs, pts)
        samples.addLast(Sample(pts, input.isKeyFrame, ByteArray(length).also {
            data.duplicate().apply { position(start) }.get(it)
        }))
        bytes += length
        while (samples.isNotEmpty() && (bytes > limit || endUs - samples.first().pts > 4_000_000)) {
            do {
                bytes -= samples.removeFirst().bytes.size
            } while (samples.isNotEmpty() && !samples.first().key)
        }
    }

    @Synchronized fun mark(positionUs: Long?): Boolean {
        if (invalid || samples.isEmpty()) return false
        val now = positionUs?.takeIf { abs(it - endUs) < 1_000_000L } ?: endUs
        val start = samples.filter { it.key && now - it.pts in 0..2_300_000L }
            .minByOrNull { abs(now - it.pts - 1_500_000) } ?: return false
        while (samples.first() !== start) bytes -= samples.removeFirst().bytes.size
        targetUs = now
        return true
    }

    @Synchronized fun ready(): Boolean = invalid || samples.isEmpty() || endUs - samples.first().pts >= 3_000_000

    /** Snapshot before muxing, so a slow filesystem cannot block Media3. */
    fun write(file: File): Long {
        val clip: List<Sample>
        val cover: Long
        val trackFormat: Format
        synchronized(this) {
            check(!invalid && samples.isNotEmpty())
            val first = samples.first().pts
            clip = samples.takeWhile { it.pts - first < 3_000_000 }
            cover = checkNotNull(targetUs) - first
            check(cover in 0..2_300_000 && clip.size > 1 && clip.maxOf { it.pts } - first >= 2_700_000)
            val source = checkNotNull(format)
            val preferred = transfer
            trackFormat = if (preferred == C.COLOR_TRANSFER_HLG || preferred == C.COLOR_TRANSFER_ST2084) {
                val color = source.colorInfo?.buildUpon() ?: androidx.media3.common.ColorInfo.Builder()
                source.buildUpon().setColorInfo(
                    color.setColorTransfer(preferred).setColorSpace(C.COLOR_SPACE_BT2020).build()
                ).build()
            } else source
        }
        // Keep decoder order, including B frames and the SEI, and let Media3 convert Annex B to MP4.
        Mp4Muxer.Builder(SeekableMuxerOutput.of(file.path)).setSampleBatchingEnabled(false).build().use { muxer ->
            val track = muxer.addTrack(trackFormat)
            val buffer = ByteBuffer.allocateDirect(clip.maxOf { it.bytes.size })
            for (sample in clip) {
                val pts = sample.pts - clip.first().pts
                if (pts < 0) continue // Leading pictures in open GOPs.
                buffer.clear()
                buffer.put(sample.bytes)
                buffer.flip()
                val flags = if (sample.key) C.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(track, buffer, BufferInfo(pts, sample.bytes.size, flags))
            }
        }
        return cover
    }
}
