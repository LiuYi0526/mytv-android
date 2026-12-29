package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.extractor.text.CueDecoder
import top.yogiczy.mytv.core.data.media.PlaybackRange

@OptIn(UnstableApi::class)
internal class SampleStatsMediaSource(
    source: MediaSource,
    private val subtitlePreview: (SampleStatsMediaSource) -> ((List<String>) -> Unit)? = { null },
    private val replay: PlaybackRange? = null,
) : WrappingMediaSource(source) {
    override fun onChildSourceInfoRefreshed(newTimeline: Timeline) {
        refreshSourceInfo(if (replay == null) newTimeline else ReplayTimeline(newTimeline, replay))
    }

    @Volatile var motionSamples: MotionSamples? = null
    @Volatile private var video: MeasuringStream? = null
    @Volatile private var audio: MeasuringStream? = null

    fun stats(isPlaying: Boolean): VideoPlayer.RealtimeStats {
        val videoStream = video
        val scanType = videoStream?.scanType
        val colorTransfer = videoStream?.preferredColorTransfer
        val videoHasHdrStaticMetadata = videoStream?.hasHdrStaticMetadata == true
        val videoHasHdr10Plus = videoStream?.hasHdr10Plus == true
        val nowMs = SystemClock.elapsedRealtime()
        val videoReading = if (isPlaying) videoStream?.window?.reading(nowMs) else null
        val sampleRate = videoReading?.samplesPerSecond
        val fieldRate = sampleRate?.takeIf { videoStream?.singleFieldSamples == true }
        return VideoPlayer.RealtimeStats(
            videoBitrate = videoReading?.bitsPerSecond,
            audioBitrate = if (isPlaying) audio?.window?.reading(nowMs)?.bitsPerSecond else null,
            videoFrameRate = fieldRate?.div(2f) ?: sampleRate,
            videoScanType = scanType,
            videoFieldRate = fieldRate,
            videoPreferredColorTransfer = colorTransfer,
            videoHasHdrStaticMetadata = videoHasHdrStaticMetadata,
            videoHasHdr10Plus = videoHasHdr10Plus,
        )
    }

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        MeasuringPeriod(super.createPeriod(id, allocator, startPositionUs))

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        val period = mediaPeriod as MeasuringPeriod
        period.measuringStreams.forEach { it.detach() }
        super.releasePeriod(period.upstream)
    }

    private inner class MeasuringPeriod(val upstream: MediaPeriod) : MediaPeriod by upstream {
        var measuringStreams = emptyList<MeasuringStream>()
            private set

        override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) {
            upstream.prepare(object : MediaPeriod.Callback {
                override fun onPrepared(mediaPeriod: MediaPeriod) {
                    callback.onPrepared(this@MeasuringPeriod)
                }

                override fun onContinueLoadingRequested(source: MediaPeriod) {
                    callback.onContinueLoadingRequested(this@MeasuringPeriod)
                }
            }, positionUs)
        }

        override fun selectTracks(
            selections: Array<out ExoTrackSelection?>,
            mayRetainStreamFlags: BooleanArray,
            streams: Array<SampleStream?>,
            streamResetFlags: BooleanArray,
            positionUs: Long,
        ): Long {
            val childStreams = Array(streams.size) { index ->
                val stream = streams[index]
                (stream as? MeasuringStream)?.upstream ?: stream
            }
            val selectedPositionUs = upstream.selectTracks(
                selections, mayRetainStreamFlags, childStreams, streamResetFlags, positionUs,
            )
            for (index in streams.indices) {
                val old = streams[index] as? MeasuringStream
                val child = childStreams[index]
                val type = selections[index]?.trackGroup?.type
                streams[index] = when {
                    child == null || (type != C.TRACK_TYPE_VIDEO && type != C.TRACK_TYPE_AUDIO &&
                        type != C.TRACK_TYPE_TEXT) -> child
                    old != null && old.upstream === child && old.type == type -> old
                    else -> MeasuringStream(child, type)
                }
                if (old !== streams[index]) old?.detach()
                else if (streamResetFlags[index]) old?.window?.reset()
            }
            measuringStreams = streams.filterIsInstance<MeasuringStream>()
            return selectedPositionUs
        }

        override fun seekToUs(positionUs: Long): Long {
            motionSamples?.reset()
            measuringStreams.forEach { it.window.reset() }
            return upstream.seekToUs(positionUs)
        }

        override fun readDiscontinuity(): Long = upstream.readDiscontinuity().also { positionUs ->
            if (positionUs != C.TIME_UNSET) {
                motionSamples?.reset()
                measuringStreams.forEach { it.window.reset() }
            }
        }
    }

    private inner class MeasuringStream(val upstream: SampleStream, val type: Int) : SampleStream by upstream {
        val window = EncodedSampleWindow()
        private var format: Format? = null
        private var scanProbe: VideoScanProbe? = null
        private var transferProbe: HevcSeiTransferProbe? = null
        @Volatile var preferredColorTransfer: Int? = null
            private set
        @Volatile var hasHdrStaticMetadata = false
            private set
        @Volatile var hasHdr10Plus = false
            private set
        @Volatile var scanType: VideoScanType? = null
            private set
        @Volatile var singleFieldSamples = false
            private set
        private val cueDecoder = if (type == C.TRACK_TYPE_TEXT) CueDecoder() else null

        override fun readData(holder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
            // Some renderers append samples after codec initialization data already in the buffer.
            val before = buffer.data?.position() ?: 0
            val result = upstream.readData(holder, buffer, readFlags)
            if (result == C.RESULT_FORMAT_READ && format != holder.format) {
                window.reset()
                format = holder.format
                if (type == C.TRACK_TYPE_VIDEO) {
                    scanProbe = format?.let(VideoScanProbe::from)
                    transferProbe = format?.takeIf { it.sampleMimeType == MimeTypes.VIDEO_H265 }
                        ?.let { HevcSeiTransferProbe(it.initializationData) }
                    preferredColorTransfer = transferProbe?.preferredTransfer
                    hasHdrStaticMetadata = transferProbe?.hasHdrStaticMetadata == true
                    hasHdr10Plus = transferProbe?.hasHdr10Plus == true
                    scanType = scanProbe?.scanType
                    singleFieldSamples = false
                    video = this
                }
            } else if (result == C.RESULT_BUFFER_READ && !buffer.isEndOfStream &&
                (readFlags and (SampleStream.FLAG_PEEK or SampleStream.FLAG_OMIT_SAMPLE_DATA)) == 0
            ) {
                val bytes = (buffer.data?.position() ?: 0) - before
                if (type == C.TRACK_TYPE_TEXT) {
                    previewSubtitle(buffer, before, bytes)
                } else if (bytes > 0 && buffer.timeUs != C.TIME_UNSET) {
                    window.add(bytes, buffer.timeUs, SystemClock::elapsedRealtime)
                    if (type == C.TRACK_TYPE_VIDEO) {
                        val data = buffer.data
                        val clearBytes = contiguousClearPrefixBytes(
                            isEncrypted = buffer.isEncrypted,
                            totalBytes = bytes,
                            numSubSamples = buffer.cryptoInfo.numSubSamples,
                            clearBytes = buffer.cryptoInfo.numBytesOfClearData,
                            encryptedBytes = buffer.cryptoInfo.numBytesOfEncryptedData,
                        )
                        if (data != null && clearBytes > 0) {
                            scanProbe?.let { probe ->
                                probe.readSample(data, before, clearBytes, buffer.isKeyFrame)
                                scanType = probe.scanType
                                singleFieldSamples = probe.singleFieldSamples
                            }
                            transferProbe?.let { probe ->
                                probe.readSample(data, before, clearBytes, buffer.isKeyFrame)
                                preferredColorTransfer = probe.preferredTransfer
                                hasHdrStaticMetadata = probe.hasHdrStaticMetadata
                                hasHdr10Plus = probe.hasHdr10Plus
                            }
                        }
                        motionSamples?.append(format, buffer, before, bytes, preferredColorTransfer)
                        video = this
                    } else audio = this
                }
            }
            return result
        }

        private fun previewSubtitle(buffer: DecoderInputBuffer, start: Int, size: Int) {
            if (format?.sampleMimeType != MimeTypes.APPLICATION_MEDIA3_CUES ||
                buffer.isEncrypted || size !in 1..65_536
            ) return
            val listener = subtitlePreview(this@SampleStatsMediaSource) ?: return
            val data = buffer.data?.takeIf { it.hasArray() } ?: return
            // Media3 has read this sample ahead. Inspect its bytes without advancing the buffer.
            val sample = try {
                cueDecoder?.decode(buffer.timeUs, data.array(), data.arrayOffset() + start, size)
            } catch (_: RuntimeException) {
                return
            }
            val texts = sample?.cues?.mapNotNull { cue ->
                cue.text?.toString()?.takeIf { it.isNotBlank() }
            }.orEmpty()
            if (texts.isNotEmpty()) listener(texts)
        }

        override fun skipData(positionUs: Long): Int = upstream.skipData(positionUs).also { skipped ->
            if (skipped > 0) window.reset()
        }

        fun detach() {
            if (video === this) {
                motionSamples?.reset()
                video = null
            }
            if (audio === this) audio = null
        }
    }
}

/** Encoded bytes and samples per media second. Only the completed reading is shared with the UI. */
internal class EncodedSampleWindow {
    data class Reading(val bitsPerSecond: Int, val samplesPerSecond: Float, val measuredAtMs: Long)

    private var startUs: Long? = null
    private var latestTimestampUs = 0L
    private var byteCount = 0L
    private var sampleCount = 0
    @Volatile private var reading: Reading? = null

    fun add(bytes: Int, timestampUs: Long, clockMs: () -> Long) {
        val start = startUs
        if (start == null || timestampUs - latestTimestampUs > 2_000_000L ||
            latestTimestampUs - timestampUs > 1_000_000L
        ) {
            reset()
            startUs = timestampUs
            latestTimestampUs = timestampUs
        } else {
            latestTimestampUs = maxOf(latestTimestampUs, timestampUs)
            val durationUs = timestampUs - start
            if (durationUs >= 2_000_000L) {
                val bitrate = (byteCount * 8_000_000L / durationUs).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val sampleRate = sampleCount * 1_000_000f / durationUs
                reading = Reading(bitrate, sampleRate, clockMs())
                startUs = timestampUs
                byteCount = 0
                sampleCount = 0
            }
        }
        byteCount += bytes
        sampleCount++
    }

    fun reading(nowMs: Long): Reading? = reading?.takeIf { nowMs - it.measuredAtMs < 6_000L }

    fun reset() {
        startUs = null
        byteCount = 0
        sampleCount = 0
        reading = null
    }
}

internal fun contiguousClearPrefixBytes(
    isEncrypted: Boolean,
    totalBytes: Int,
    numSubSamples: Int,
    clearBytes: IntArray?,
    encryptedBytes: IntArray?,
): Int {
    if (totalBytes <= 0) return 0
    if (!isEncrypted) return totalBytes
    if (numSubSamples <= 0 || clearBytes == null || encryptedBytes == null) return 0
    val count = minOf(numSubSamples, clearBytes.size, encryptedBytes.size)
    var contiguousClear = 0
    for (i in 0 until count) {
        val clear = clearBytes[i]
        if (clear < 0) break
        contiguousClear += clear
        if (contiguousClear >= totalBytes) return totalBytes
        if (encryptedBytes[i] != 0) break
    }
    return contiguousClear.coerceIn(0, totalBytes)
}
