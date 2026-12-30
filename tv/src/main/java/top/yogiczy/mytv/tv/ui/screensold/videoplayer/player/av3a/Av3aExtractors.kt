package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.av3a

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.hls.BundledHlsMediaChunkExtractor
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsExtractorFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.ElementaryStreamReader
import androidx.media3.extractor.ts.PesReader
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import top.yogiczy.mytv.core.data.media.Av3aHeader
import top.yogiczy.mytv.core.data.media.Av3aStreamParser
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.ClearKeyCbcsExtractor
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.SampleAesPayloadReaderFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.SampleAesSession
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.dolby.DolbyVisionPayloadReaderFactory
import java.io.EOFException
import java.util.UUID

/** Adds AV3A and signalled Dolby Vision; all other stream types use Media3 defaults. */
@OptIn(UnstableApi::class)
class Av3aPayloadReaderFactory(
    private val delegate: TsPayloadReader.Factory = DolbyVisionPayloadReaderFactory(),
) : TsPayloadReader.Factory by delegate {
    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? =
        if (streamType == 0xd5) PesReader(Av3aReader(esInfo.language, esInfo.roleFlags))
        else delegate.createPayloadReader(streamType, esInfo)
}

@OptIn(UnstableApi::class)
private class Av3aReader(private val language: String?, private val roleFlags: Int) : ElementaryStreamReader {
    private lateinit var output: TrackOutput
    private lateinit var formatId: String
    private var format: Format? = null
    private val parser = Av3aStreamParser { header, bytes, timeUs ->
        val nextFormat = Format.Builder()
            .setId(formatId).setSampleMimeType(Av3aHeader.MIME_TYPE)
            .setSampleRate(header.sampleRate).setChannelCount(header.channelCount)
            .setAverageBitrate(header.bitrate).setPeakBitrate(header.bitrate)
            .setCustomData(header)
            .setLanguage(language).setRoleFlags(roleFlags).setMaxInputSize(65536).build()
        if (nextFormat != format) {
            output.format(nextFormat)
            format = nextFormat
        }
        if (timeUs != null) {
            output.sampleData(ParsableByteArray(bytes), bytes.size)
            output.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, bytes.size, 0, null)
        }
    }

    override fun createTracks(output: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) {
        idGenerator.generateNewId()
        formatId = idGenerator.formatId
        this.output = output.track(idGenerator.trackId, C.TRACK_TYPE_AUDIO)
    }

    override fun seek() = parser.seek()
    override fun packetStarted(pesTimeUs: Long, flags: Int) =
        parser.packetStarted(pesTimeUs.takeUnless { it == C.TIME_UNSET })
    override fun endOfInputReached() = Unit
    override fun consume(data: ParsableByteArray) {
        parser.consume(data.data, data.position, data.bytesLeft())
        data.setPosition(data.limit())
    }
}

@OptIn(UnstableApi::class)
class Av3aExtractorsFactory : ExtractorsFactory {
    private val delegate = DefaultExtractorsFactory()
    override fun createExtractors(): Array<Extractor> = replaceTs(delegate.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        replaceTs(delegate.createExtractors(uri, responseHeaders))

    private fun replaceTs(extractors: Array<Extractor>): Array<Extractor> = extractors.map {
        if (it.underlyingImplementation is TsExtractor) {
            TsExtractor(TsExtractor.MODE_SINGLE_PMT, 0,
                DefaultSubtitleParserFactory(), TimestampAdjuster(0), Av3aPayloadReaderFactory(),
                TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        } else it
    }.toTypedArray()
}

@OptIn(UnstableApi::class)
class Av3aHlsExtractorFactory private constructor(
    private val delegate: DefaultHlsExtractorFactory,
    private val clearKeys: Map<UUID, ByteArray>,
    internal val sampleAesSession: SampleAesSession?,
) : HlsExtractorFactory by delegate {
    constructor(
        delegate: DefaultHlsExtractorFactory = DefaultHlsExtractorFactory(),
        clearKeys: Map<UUID, ByteArray> = emptyMap(),
    ) : this(delegate, clearKeys, null)

    internal constructor(
        clearKeys: Map<UUID, ByteArray>,
        sampleAesSession: SampleAesSession?,
    ) : this(DefaultHlsExtractorFactory(), clearKeys, sampleAesSession)
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var parseSubtitlesDuringExtraction = true

    init {
        // HlsMediaSource configures its original factory before setExtractorFactory replaces it.
        // Match the source's default: TextRenderer expects parsed cues, not raw WebVTT samples.
        delegate.setSubtitleParserFactory(subtitleParserFactory)
        delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
    }

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): Av3aHlsExtractorFactory {
        this.subtitleParserFactory = subtitleParserFactory
        delegate.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    // Explicitly forward this Java default method; interface delegation can retain the raw format.
    override fun getOutputTextFormat(sourceFormat: Format): Format = delegate.getOutputTextFormat(sourceFormat)

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction: Boolean): Av3aHlsExtractorFactory {
        this.parseSubtitlesDuringExtraction = parseSubtitlesDuringExtraction
        delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        return this
    }

    override fun createExtractor(
        uri: Uri, format: Format, muxedCaptionFormats: List<Format>?,
        timestampAdjuster: TimestampAdjuster, responseHeaders: Map<String, List<String>>,
        sniffingExtractorInput: ExtractorInput, playerId: PlayerId,
    ): BundledHlsMediaChunkExtractor {
        var flags = DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
        if (muxedCaptionFormats != null) flags = flags or DefaultTsPayloadReaderFactory.FLAG_OVERRIDE_CAPTION_DESCRIPTORS
        val captions = muxedCaptionFormats ?: listOf(
            Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_CEA608).build()
        )
        if (!format.codecs.isNullOrEmpty() && sampleAesSession == null) {
            if (!MimeTypes.containsCodecsCorrespondingToMimeType(format.codecs, MimeTypes.AUDIO_AAC)) {
                flags = flags or DefaultTsPayloadReaderFactory.FLAG_IGNORE_AAC_STREAM
            }
            if (!MimeTypes.containsCodecsCorrespondingToMimeType(format.codecs, MimeTypes.VIDEO_H264)) {
                flags = flags or DefaultTsPayloadReaderFactory.FLAG_IGNORE_H264_STREAM
            }
        }
        val basePayloadFactory = Av3aPayloadReaderFactory(
            DolbyVisionPayloadReaderFactory(
                DefaultTsPayloadReaderFactory(flags, captions),
                captions,
                muxedCaptionFormats != null,
            ),
        )
        val payloadFactory: TsPayloadReader.Factory = if (sampleAesSession != null) {
            SampleAesPayloadReaderFactory(
                session = sampleAesSession,
                captionFormats = captions,
                overrideCaptionDescriptors = muxedCaptionFormats != null,
                delegate = basePayloadFactory,
            )
        } else {
            basePayloadFactory
        }
        val ts = TsExtractor(
            TsExtractor.MODE_HLS,
            if (parseSubtitlesDuringExtraction) 0 else TsExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA,
            subtitleParserFactory,
            timestampAdjuster,
            payloadFactory,
            TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES,
        )
        sniffingExtractorInput.resetPeekPosition()
        val isTs = try {
            ts.sniff(sniffingExtractorInput)
        } catch (_: EOFException) {
            false
        } finally {
            sniffingExtractorInput.resetPeekPosition()
        }
        if (isTs) return BundledHlsMediaChunkExtractor(ts, format, timestampAdjuster)
        if (clearKeys.isNotEmpty() || sampleAesSession != null) {
            var mp4Flags = FragmentedMp4Extractor.FLAG_ENABLE_EMSG_TRACK or
                FragmentedMp4Extractor.codecsToParseWithinGopSampleDependenciesAsFlags(
                    C.VIDEO_CODEC_FLAG_H264 or C.VIDEO_CODEC_FLAG_H265,
                )
            if (!parseSubtitlesDuringExtraction) mp4Flags = mp4Flags or FragmentedMp4Extractor.FLAG_EMIT_RAW_SUBTITLE_DATA
            val mp4 = ClearKeyCbcsExtractor(
                if (parseSubtitlesDuringExtraction) subtitleParserFactory else SubtitleParser.Factory.UNSUPPORTED,
                mp4Flags,
                timestampAdjuster,
                muxedCaptionFormats.orEmpty(),
                clearKeys,
                fallbackKey = sampleAesSession?.config?.key,
                explicitIv = sampleAesSession?.config?.explicitIv,
                fallbackIvProvider = sampleAesSession?.let { s -> { s.activeSegmentKey().iv } },
            )
            val isMp4 = try {
                mp4.sniff(sniffingExtractorInput)
            } catch (_: EOFException) {
                false
            } finally {
                sniffingExtractorInput.resetPeekPosition()
            }
            if (isMp4) return BundledHlsMediaChunkExtractor(mp4, format, timestampAdjuster)
        }
        return delegate.createExtractor(uri, format, muxedCaptionFormats, timestampAdjuster,
            responseHeaders, sniffingExtractorInput, playerId)
    }
}
