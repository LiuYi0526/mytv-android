package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.CodecSpecificDataUtil
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.UriUtil
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ts.Ac3Reader
import androidx.media3.extractor.ts.AdtsReader
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.DolbyVisionH265Reader
import androidx.media3.extractor.ts.ElementaryStreamReader
import androidx.media3.extractor.ts.H264Reader
import androidx.media3.extractor.ts.H265Reader
import androidx.media3.extractor.ts.PesReader
import androidx.media3.extractor.ts.SeiReader
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import java.io.ByteArrayOutputStream
import top.yogiczy.mytv.core.data.media.DolbyVisionTsConfig
import top.yogiczy.mytv.core.data.media.HlsSampleAesConfig
import top.yogiczy.mytv.core.data.media.HlsSampleAesDecryptor
import top.yogiczy.mytv.core.data.media.HlsSampleAesPlaylistKeys
import top.yogiczy.mytv.core.data.media.HlsSampleAesSegmentKey

internal class SampleAesSession(
    val config: HlsSampleAesConfig,
) {
    private val lock = Any()
    private val segmentKeys = object : LinkedHashMap<String, HlsSampleAesSegmentKey>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HlsSampleAesSegmentKey>?): Boolean =
            size > MAX_TRACKED_SEGMENTS
    }
    @Volatile
    private var defaultSessionKey: HlsSampleAesSegmentKey? = null
    private val threadSegmentKey = ThreadLocal<HlsSampleAesSegmentKey?>()

    fun recordPlaylist(baseUri: String, manifestText: String) {
        val currentDefault = defaultSessionKey
        val parsed = HlsSampleAesPlaylistKeys.parse(
            baseUri = baseUri,
            manifestText = manifestText,
            config = config,
            defaultSessionKey = currentDefault,
            resolveUri = { base, ref -> UriUtil.resolve(base, ref) },
        )
        synchronized(lock) {
            if (parsed.sessionKey != null) {
                defaultSessionKey = parsed.sessionKey
            }
            if (parsed.segmentKeys.isNotEmpty()) {
                segmentKeys.putAll(parsed.segmentKeys)
            }
        }
    }

    fun resolveSegmentKey(uri: Uri): HlsSampleAesSegmentKey {
        val keyString = uri.toString()
        synchronized(lock) {
            segmentKeys[keyString]?.let { return it }
        }
        return defaultSessionKey ?: HlsSampleAesSegmentKey(
            encrypted = true,
            iv = config.explicitIv ?: ByteArray(16),
        )
    }

    fun setThreadSegmentKey(segmentKey: HlsSampleAesSegmentKey?) {
        if (segmentKey == null) threadSegmentKey.remove() else threadSegmentKey.set(segmentKey)
    }

    fun activeSegmentKey(): HlsSampleAesSegmentKey =
        threadSegmentKey.get() ?: defaultSessionKey ?: HlsSampleAesSegmentKey(
            encrypted = true,
            iv = config.explicitIv ?: ByteArray(16),
        )

    companion object {
        private const val MAX_TRACKED_SEGMENTS = 32_768
    }
}

@OptIn(UnstableApi::class)
internal class SampleAesDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val session: SampleAesSession,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        SampleAesDataSource(upstreamFactory.createDataSource(), session)
}

@OptIn(UnstableApi::class)
private class SampleAesDataSource(
    private val upstream: DataSource,
    private val session: SampleAesSession,
) : DataSource {
    private var prefixBuffer: ByteArray? = null
    private var prefixPos = 0
    private var prefixLen = 0
    private var decryptedAudioBytes: ByteArray? = null
    private var decryptedAudioPos = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        prefixBuffer = null
        prefixPos = 0
        prefixLen = 0
        decryptedAudioBytes = null
        decryptedAudioPos = 0

        val segKey = session.resolveSegmentKey(dataSpec.uri)
        session.setThreadSegmentKey(segKey)
        val openedLength = upstream.open(dataSpec)

        val segIv = segKey.iv
        if (!segKey.encrypted || segIv == null) return openedLength
        val path = dataSpec.uri.lastPathSegment?.lowercase().orEmpty()
        if (path.endsWith(".m3u8") || path.endsWith(".m3u")) return openedLength

        val peek = ByteArray(10)
        var peeked = 0
        while (peeked < 3) {
            val r = upstream.read(peek, peeked, peek.size - peeked)
            if (r == C.RESULT_END_OF_INPUT) break
            if (r > 0) peeked += r
        }
        if (peeked >= 3 &&
            peek[0] == 'I'.code.toByte() &&
            peek[1] == 'D'.code.toByte() &&
            peek[2] == '3'.code.toByte() &&
            (openedLength == C.LENGTH_UNSET.toLong() || openedLength <= MAX_PACKED_AUDIO_SEGMENT_BYTES)
        ) {
            val out = ByteArrayOutputStream(if (openedLength > 0) openedLength.toInt() else 64 * 1024)
            out.write(peek, 0, peeked)
            val chunk = ByteArray(8192)
            var exceeded = false
            while (true) {
                val r = upstream.read(chunk, 0, chunk.size)
                if (r == C.RESULT_END_OF_INPUT) break
                if (r > 0) {
                    out.write(chunk, 0, r)
                    if (out.size() > MAX_PACKED_AUDIO_SEGMENT_BYTES) {
                        exceeded = true
                        break
                    }
                }
            }
            val raw = out.toByteArray()
            if (!exceeded) {
                val decrypted = HlsSampleAesDecryptor().decryptPackedAudioSegmentIfNeeded(
                    raw,
                    session.config.key,
                    segIv,
                )
                decryptedAudioBytes = decrypted
                decryptedAudioPos = 0
                return decrypted.size.toLong()
            } else {
                prefixBuffer = raw
                prefixPos = 0
                prefixLen = raw.size
                return openedLength
            }
        }

        if (peeked > 0) {
            prefixBuffer = peek
            prefixPos = 0
            prefixLen = peeked
        }
        return openedLength
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val audio = decryptedAudioBytes
        if (audio != null) {
            val remaining = audio.size - decryptedAudioPos
            if (remaining <= 0) return C.RESULT_END_OF_INPUT
            val toCopy = minOf(length, remaining)
            audio.copyInto(buffer, offset, decryptedAudioPos, decryptedAudioPos + toCopy)
            decryptedAudioPos += toCopy
            return toCopy
        }
        val prefix = prefixBuffer
        if (prefix != null) {
            val remaining = prefixLen - prefixPos
            if (remaining > 0) {
                val toCopy = minOf(length, remaining)
                prefix.copyInto(buffer, offset, prefixPos, prefixPos + toCopy)
                prefixPos += toCopy
                if (prefixPos >= prefixLen) {
                    prefixBuffer = null
                }
                return toCopy
            }
            prefixBuffer = null
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        prefixBuffer = null
        decryptedAudioBytes = null
        try {
            upstream.close()
        } finally {
            session.setThreadSegmentKey(null)
        }
    }

    companion object {
        private const val MAX_PACKED_AUDIO_SEGMENT_BYTES = 4 * 1024 * 1024
    }
}

@OptIn(UnstableApi::class)
internal class SampleAesPayloadReaderFactory(
    private val session: SampleAesSession,
    private val captionFormats: List<Format>,
    private val overrideCaptionDescriptors: Boolean,
    private val delegate: TsPayloadReader.Factory,
) : TsPayloadReader.Factory by delegate {

    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? {
        val indicators = parseFourCcDescriptors(esInfo.descriptorBytes)
        val dvConfig = DolbyVisionTsConfig.parse(esInfo.descriptorBytes)
        val isEncryptedHevc = indicators.any { it in ENCRYPTED_HEVC_APPLE_INDICATORS } ||
            streamType in DEDICATED_SAMPLE_AES_HEVC_TYPES ||
            (streamType in SHARED_PRIVATE_VIDEO_TYPES &&
                (indicators.any { it in GENERIC_HEVC_INDICATORS } || dvConfig != null))
        val isEncryptedH264 = !isEncryptedHevc &&
            (streamType == STREAM_TYPE_SAMPLE_AES_H264 || indicators.any { it in ENCRYPTED_AVC_INDICATORS })
        val isEncryptedAdts = streamType == STREAM_TYPE_SAMPLE_AES_ADTS ||
            indicators.any { it in ENCRYPTED_AAC_INDICATORS }
        val isEncryptedAc3 = streamType == STREAM_TYPE_SAMPLE_AES_AC3 ||
            indicators.any { it in ENCRYPTED_AC3_INDICATORS }
        val isEncryptedEac3 = streamType == STREAM_TYPE_SAMPLE_AES_EAC3 ||
            indicators.any { it in ENCRYPTED_EAC3_INDICATORS }

        return when {
            isEncryptedHevc -> {
                val sei = SeiReader(closedCaptions(esInfo.descriptorBytes), MimeTypes.VIDEO_MP2T)
                val inner = if (dvConfig != null) {
                    DolbyVisionH265Reader(sei, MimeTypes.VIDEO_MP2T, dvConfig.codecs)
                } else {
                    H265Reader(sei, MimeTypes.VIDEO_MP2T)
                }
                PesReader(SampleAesVideoElementaryReader(inner, isHevc = true, session = session))
            }

            isEncryptedH264 -> {
                val sei = SeiReader(closedCaptions(esInfo.descriptorBytes), MimeTypes.VIDEO_MP2T)
                val inner = H264Reader(sei, false, false, MimeTypes.VIDEO_MP2T)
                PesReader(SampleAesVideoElementaryReader(inner, isHevc = false, session = session))
            }

            isEncryptedAdts -> {
                val inner = AdtsReader(false, esInfo.language, esInfo.roleFlags, MimeTypes.VIDEO_MP2T)
                PesReader(SampleAesAudioElementaryReader(inner, HlsSampleAesDecryptor.PackedAudioKind.ADTS, session))
            }

            isEncryptedAc3 || isEncryptedEac3 -> {
                val inner = Ac3Reader(esInfo.language, esInfo.roleFlags, MimeTypes.VIDEO_MP2T)
                PesReader(
                    SampleAesAudioElementaryReader(
                        inner,
                        HlsSampleAesDecryptor.PackedAudioKind.AC3_OR_EAC3,
                        session,
                    ),
                )
            }

            else -> delegate.createPayloadReader(streamType, esInfo)
        }
    }

    private fun parseFourCcDescriptors(descriptors: ByteArray): Set<String> {
        if (descriptors.isEmpty()) return emptySet()
        val result = LinkedHashSet<String>(4)
        var offset = 0
        while (offset + 2 <= descriptors.size) {
            val tag = descriptors[offset].toInt() and 0xFF
            val len = descriptors[offset + 1].toInt() and 0xFF
            val start = offset + 2
            if (len > descriptors.size - start) break
            if ((tag == DESC_REGISTRATION || tag == DESC_PRIVATE_DATA_INDICATOR || tag >= 0x80) && len >= 4) {
                val fourCc = String(descriptors, start, 4, Charsets.ISO_8859_1)
                if (tag == DESC_REGISTRATION || tag == DESC_PRIVATE_DATA_INDICATOR || fourCc in KNOWN_SAMPLE_AES_FOURCCS) {
                    result.add(fourCc)
                }
                if (fourCc == "apad" && len >= 8) {
                    result.add(String(descriptors, start + 4, 4, Charsets.ISO_8859_1))
                }
            }
            offset = start + len
        }
        return result
    }

    private fun closedCaptions(descriptors: ByteArray): List<Format> {
        if (overrideCaptionDescriptors) return captionFormats
        fun byte(index: Int) = descriptors[index].toInt() and 0xff
        var formats = captionFormats
        var offset = 0
        while (offset + 2 <= descriptors.size) {
            val tag = byte(offset)
            val start = offset + 2
            val size = byte(offset + 1)
            if (size > descriptors.size - start) break
            if (tag == 0x86 && size >= 1) {
                val count = byte(start) and 31
                if (size < 1 + 6 * count) break
                formats = (0 until count).map { index ->
                    val pos = start + 1 + 6 * index
                    val digital = byte(pos + 3) and 0x80 != 0
                    val mime = if (digital) MimeTypes.APPLICATION_CEA708 else MimeTypes.APPLICATION_CEA608
                    Format.Builder().setSampleMimeType(mime)
                        .setLanguage(String(descriptors, pos, 3, Charsets.US_ASCII))
                        .setAccessibilityChannel(if (digital) byte(pos + 3) and 63 else 1)
                        .setInitializationData(
                            if (digital) CodecSpecificDataUtil.buildCea708InitializationData(byte(pos + 4) and 0x40 != 0)
                            else null,
                        )
                        .build()
                }
            }
            offset = start + size
        }
        return formats
    }

    companion object {
        private const val DESC_REGISTRATION = 0x05
        private const val DESC_PRIVATE_DATA_INDICATOR = 0x0F
        private const val STREAM_TYPE_SAMPLE_AES_AC3 = 0xC1
        private const val STREAM_TYPE_SAMPLE_AES_EAC3 = 0xC2
        private const val STREAM_TYPE_SAMPLE_AES_ADTS = 0xCF
        private const val STREAM_TYPE_SAMPLE_AES_H264 = 0xDB
        private val DEDICATED_SAMPLE_AES_HEVC_TYPES = setOf(0xC4, 0xDC, 0xE4)
        private val SHARED_PRIVATE_VIDEO_TYPES = setOf(0x06, STREAM_TYPE_SAMPLE_AES_H264)
        private val ENCRYPTED_AVC_INDICATORS = setOf("zavc", "qavc")
        private val ENCRYPTED_HEVC_APPLE_INDICATORS = setOf("zhvc", "qhvc")
        private val GENERIC_HEVC_INDICATORS = setOf("HEVC", "hvc1", "hev1")
        private val ENCRYPTED_AAC_INDICATORS = setOf("aacd", "zaac", "zach", "zacp")
        private val ENCRYPTED_AC3_INDICATORS = setOf("ac3d", "zac3")
        private val ENCRYPTED_EAC3_INDICATORS = setOf("ec3d", "zec3")
        private val KNOWN_SAMPLE_AES_FOURCCS =
            ENCRYPTED_AVC_INDICATORS + ENCRYPTED_HEVC_APPLE_INDICATORS + GENERIC_HEVC_INDICATORS +
                ENCRYPTED_AAC_INDICATORS + ENCRYPTED_AC3_INDICATORS + ENCRYPTED_EAC3_INDICATORS + "apad"
    }
}

@OptIn(UnstableApi::class)
private class SampleAesVideoElementaryReader(
    private val delegate: ElementaryStreamReader,
    private val isHevc: Boolean,
    private val session: SampleAesSession,
) : ElementaryStreamReader {
    private data class PesMark(var offset: Int, val timeUs: Long, val flags: Int)

    private val decryptor = HlsSampleAesDecryptor()
    private val outScratch = ParsableByteArray()
    private val pesMarks = ArrayDeque<PesMark>()
    private var buf = ByteArray(64 * 1024)
    private var size = 0
    private var scanPos = 0
    private var activeTimeUs = C.TIME_UNSET
    private var activeFlags = 0
    private var packetPendingDelivery = false

    override fun createTracks(extractorOutput: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) {
        delegate.createTracks(extractorOutput, idGenerator)
    }

    override fun seek() {
        size = 0
        scanPos = 0
        pesMarks.clear()
        activeTimeUs = C.TIME_UNSET
        activeFlags = 0
        packetPendingDelivery = false
        delegate.seek()
    }

    override fun packetStarted(pesTimeUs: Long, flags: Int) {
        val seg = session.activeSegmentKey()
        if (!seg.encrypted && size == 0) {
            delegate.packetStarted(pesTimeUs, flags)
            return
        }
        if (size == 0) {
            activeTimeUs = pesTimeUs
            activeFlags = flags
            packetPendingDelivery = true
        } else {
            pesMarks.addLast(PesMark(size, pesTimeUs, flags))
        }
    }

    override fun consume(data: ParsableByteArray) {
        val seg = session.activeSegmentKey()
        val shouldDecrypt = seg.encrypted && seg.iv != null
        if (!shouldDecrypt && size == 0) {
            delegate.consume(data)
            return
        }
        val incoming = data.bytesLeft()
        if (incoming <= 0) return
        ensureCapacity(size + incoming)
        data.readBytes(buf, size, incoming)
        size += incoming
        drainCompleteNals(shouldDecrypt, seg.iv)
    }

    override fun packetFinished() {
        val seg = session.activeSegmentKey()
        if (!seg.encrypted && size == 0) {
            delegate.packetFinished()
        }
    }

    override fun endOfInputReached() {
        if (size > 0) {
            val seg = session.activeSegmentKey()
            val shouldDecrypt = seg.encrypted && seg.iv != null
            flushSingleSpan(size, shouldDecrypt, seg.iv)
            size = 0
            scanPos = 0
            pesMarks.clear()
        }
        delegate.packetFinished()
        delegate.endOfInputReached()
    }

    private fun drainCompleteNals(shouldDecrypt: Boolean, iv: ByteArray?) {
        while (size > 0) {
            val firstStart = findStartCode(buf, 0, size)
            if (firstStart == null) {
                if (size > 3) {
                    val flushLen = size - 3
                    deliverBytes(buf, 0, flushLen)
                    shiftLeft(flushLen)
                }
                scanPos = size
                return
            }
            val (firstPos, firstPrefixLen) = firstStart
            if (firstPos > 0) {
                deliverBytes(buf, 0, firstPos)
                shiftLeft(firstPos)
            }

            val searchFrom = maxOf(firstPrefixLen, scanPos - 3)
            val nextStart = findStartCode(buf, searchFrom, size, minRecoil = firstPrefixLen)
            if (nextStart == null) {
                scanPos = size
                return
            }
            val (nextPos, nextPrefixLen) = nextStart
            flushSingleSpan(nextPos, shouldDecrypt, iv)
            advanceMarksOnDiscard(nextPos, nextPrefixLen)
            shiftLeftWithoutMarks(nextPos)
            scanPos = 0
        }
    }

    private fun flushSingleSpan(spanLen: Int, shouldDecrypt: Boolean, iv: ByteArray?) {
        if (spanLen <= 0) return
        val prefixLen = when {
            spanLen >= 4 && buf[0] == 0.toByte() && buf[1] == 0.toByte() && buf[2] == 0.toByte() && buf[3] == 1.toByte() -> 4
            spanLen >= 3 && buf[0] == 0.toByte() && buf[1] == 0.toByte() && buf[2] == 1.toByte() -> 3
            else -> 0
        }
        val totalOutLen = if (prefixLen > 0 && shouldDecrypt && iv != null && spanLen > prefixLen) {
            val newBodyLen = decryptor.decryptVideoNal(
                buf,
                prefixLen,
                spanLen - prefixLen,
                isHevc,
                session.config.key,
                iv,
            )
            prefixLen + newBodyLen
        } else {
            spanLen
        }
        deliverBytes(buf, 0, totalOutLen)
    }

    private fun deliverBytes(array: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        if (packetPendingDelivery) {
            delegate.packetStarted(activeTimeUs, activeFlags)
            packetPendingDelivery = false
            activeFlags = 0
        }
        outScratch.reset(array, offset + length)
        outScratch.setPosition(offset)
        delegate.consume(outScratch)
    }

    private fun shiftLeft(discarded: Int) {
        if (discarded <= 0) return
        advanceMarksOnDiscard(discarded, 0)
        shiftLeftWithoutMarks(discarded)
    }

    private fun advanceMarksOnDiscard(discarded: Int, nextStartCodeLen: Int) {
        while (pesMarks.isNotEmpty() && pesMarks.first().offset < discarded + nextStartCodeLen) {
            val mark = pesMarks.removeFirst()
            activeTimeUs = mark.timeUs
            activeFlags = activeFlags or mark.flags
            packetPendingDelivery = true
        }
        for (mark in pesMarks) {
            mark.offset -= discarded
        }
    }

    private fun shiftLeftWithoutMarks(discarded: Int) {
        val remaining = size - discarded
        if (remaining > 0) {
            buf.copyInto(buf, 0, discarded, size)
        }
        size = remaining.coerceAtLeast(0)
    }

    private fun findStartCode(
        array: ByteArray,
        from: Int,
        limit: Int,
        minRecoil: Int = 0,
    ): Pair<Int, Int>? {
        var i = from
        val end = limit - 3
        while (i <= end) {
            if (array[i + 2] > 1.toByte() || array[i + 2] < 0.toByte()) {
                i += 3
                continue
            }
            if (array[i] == 0.toByte() && array[i + 1] == 0.toByte() && array[i + 2] == 1.toByte()) {
                return if (i > minRecoil && array[i - 1] == 0.toByte()) {
                    (i - 1) to 4
                } else {
                    i to 3
                }
            }
            i++
        }
        return null
    }

    private fun ensureCapacity(needed: Int) {
        if (needed <= buf.size) return
        var cap = buf.size
        while (cap < needed) cap *= 2
        buf = buf.copyOf(cap)
    }
}

@OptIn(UnstableApi::class)
private class SampleAesAudioElementaryReader(
    private val delegate: ElementaryStreamReader,
    private val kind: HlsSampleAesDecryptor.PackedAudioKind,
    private val session: SampleAesSession,
) : ElementaryStreamReader {
    private data class PesMark(var offset: Int, val timeUs: Long, val flags: Int)

    private val decryptor = HlsSampleAesDecryptor()
    private val outScratch = ParsableByteArray()
    private val pesMarks = ArrayDeque<PesMark>()
    private var buf = ByteArray(16 * 1024)
    private var size = 0
    private var activeTimeUs = C.TIME_UNSET
    private var activeFlags = 0
    private var packetPendingDelivery = false

    override fun createTracks(extractorOutput: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) {
        delegate.createTracks(extractorOutput, idGenerator)
    }

    override fun seek() {
        size = 0
        pesMarks.clear()
        activeTimeUs = C.TIME_UNSET
        activeFlags = 0
        packetPendingDelivery = false
        delegate.seek()
    }

    override fun packetStarted(pesTimeUs: Long, flags: Int) {
        val seg = session.activeSegmentKey()
        if (!seg.encrypted && size == 0) {
            delegate.packetStarted(pesTimeUs, flags)
            return
        }
        if (size == 0) {
            activeTimeUs = pesTimeUs
            activeFlags = flags
            packetPendingDelivery = true
        } else {
            pesMarks.addLast(PesMark(size, pesTimeUs, flags))
        }
    }

    override fun consume(data: ParsableByteArray) {
        val seg = session.activeSegmentKey()
        val shouldDecrypt = seg.encrypted && seg.iv != null
        if (!shouldDecrypt && size == 0) {
            delegate.consume(data)
            return
        }
        val incoming = data.bytesLeft()
        if (incoming <= 0) return
        ensureCapacity(size + incoming)
        data.readBytes(buf, size, incoming)
        size += incoming
        drainFrames(shouldDecrypt, seg.iv)
    }

    override fun packetFinished() {
        val seg = session.activeSegmentKey()
        if (!seg.encrypted && size == 0) {
            delegate.packetFinished()
        }
    }

    override fun endOfInputReached() {
        if (size > 0) {
            deliverSpan(0, size)
            size = 0
            pesMarks.clear()
        }
        delegate.packetFinished()
        delegate.endOfInputReached()
    }

    private fun drainFrames(shouldDecrypt: Boolean, iv: ByteArray?) {
        var pos = 0
        while (pos < size) {
            consumeMarksUpTo(pos)
            when (kind) {
                HlsSampleAesDecryptor.PackedAudioKind.ADTS -> {
                    val sync = findAdtsSync(pos, size)
                    if (sync < 0) {
                        val keep = if ((buf[size - 1].toInt() and 0xFF) == 0xFF) 1 else 0
                        val flushEnd = size - keep
                        if (flushEnd > pos) {
                            deliverSpan(pos, flushEnd - pos)
                            pos = flushEnd
                        }
                        break
                    }
                    if (sync > pos) {
                        deliverSpan(pos, sync - pos)
                        pos = sync
                        consumeMarksUpTo(pos)
                    }
                    if (size - pos < 9 && size - pos < 7) break
                    val info = HlsSampleAesDecryptor.adtsFrameInfo(buf, pos, size)
                    if (info == null) {
                        if (size - pos < 9) break
                        deliverSpan(pos, 1)
                        pos += 1
                        continue
                    }
                    if (size - pos < info.frameLength) break
                    if (shouldDecrypt && iv != null) {
                        decryptor.decryptAudioPayload(
                            buf,
                            pos + info.headerLength,
                            info.frameLength - info.headerLength,
                            session.config.key,
                            iv,
                        )
                    }
                    deliverSpan(pos, info.frameLength)
                    pos += info.frameLength
                }

                HlsSampleAesDecryptor.PackedAudioKind.AC3_OR_EAC3 -> {
                    val sync = findAc3Sync(pos, size)
                    if (sync < 0) {
                        val keep = if ((buf[size - 1].toInt() and 0xFF) == 0x0B) 1 else 0
                        val flushEnd = size - keep
                        if (flushEnd > pos) {
                            deliverSpan(pos, flushEnd - pos)
                            pos = flushEnd
                        }
                        break
                    }
                    if (sync > pos) {
                        deliverSpan(pos, sync - pos)
                        pos = sync
                        consumeMarksUpTo(pos)
                    }
                    if (size - pos < 6) break
                    val frameLen = HlsSampleAesDecryptor.ac3OrEac3FrameLength(buf, pos, size)
                    if (frameLen == null) {
                        deliverSpan(pos, 1)
                        pos += 1
                        continue
                    }
                    if (size - pos < frameLen) break
                    if (shouldDecrypt && iv != null) {
                        decryptor.decryptAudioPayload(buf, pos, frameLen, session.config.key, iv)
                    }
                    deliverSpan(pos, frameLen)
                    pos += frameLen
                }
            }
        }
        if (pos > 0) {
            consumeMarksUpTo(pos)
            for (mark in pesMarks) {
                mark.offset -= pos
            }
            val remaining = size - pos
            if (remaining > 0) {
                buf.copyInto(buf, 0, pos, size)
            }
            size = remaining
        }
    }

    private fun consumeMarksUpTo(offset: Int) {
        while (pesMarks.isNotEmpty() && pesMarks.first().offset <= offset) {
            val mark = pesMarks.removeFirst()
            activeTimeUs = mark.timeUs
            activeFlags = activeFlags or mark.flags
            packetPendingDelivery = true
        }
    }

    private fun deliverSpan(offset: Int, length: Int) {
        if (length <= 0) return
        if (packetPendingDelivery) {
            delegate.packetStarted(activeTimeUs, activeFlags)
            packetPendingDelivery = false
            activeFlags = 0
        }
        outScratch.reset(buf, offset + length)
        outScratch.setPosition(offset)
        delegate.consume(outScratch)
    }

    private fun findAdtsSync(from: Int, limit: Int): Int {
        var i = from
        while (i + 1 < limit) {
            if ((buf[i].toInt() and 0xFF) == 0xFF && (buf[i + 1].toInt() and 0xF6) == 0xF0) {
                return i
            }
            i++
        }
        return -1
    }

    private fun findAc3Sync(from: Int, limit: Int): Int {
        var i = from
        while (i + 1 < limit) {
            if ((buf[i].toInt() and 0xFF) == 0x0B && (buf[i + 1].toInt() and 0xFF) == 0x77) {
                return i
            }
            i++
        }
        return -1
    }

    private fun ensureCapacity(needed: Int) {
        if (needed <= buf.size) return
        var cap = buf.size
        while (cap < needed) cap *= 2
        buf = buf.copyOf(cap)
    }
}
