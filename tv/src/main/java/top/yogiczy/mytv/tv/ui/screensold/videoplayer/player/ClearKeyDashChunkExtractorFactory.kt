package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.chunk.BundledChunkExtractor
import androidx.media3.exoplayer.source.chunk.ChunkExtractor
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import java.util.UUID

@OptIn(UnstableApi::class)
internal class ClearKeyDashChunkExtractorFactory(private val keys: Map<UUID, ByteArray>) : ChunkExtractor.Factory {
    private val delegate = BundledChunkExtractor.Factory()
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var parseSubtitlesDuringExtraction = false
    private var gopDependencyCodecs = C.VIDEO_CODEC_FLAG_H264 or C.VIDEO_CODEC_FLAG_H265

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory) = apply {
        subtitleParserFactory = factory
        delegate.setSubtitleParserFactory(factory)
    }

    override fun experimentalParseSubtitlesDuringExtraction(enabled: Boolean) = apply {
        parseSubtitlesDuringExtraction = enabled
        delegate.experimentalParseSubtitlesDuringExtraction(enabled)
    }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecs: Int) = apply {
        gopDependencyCodecs = codecs
        delegate.experimentalSetCodecsToParseWithinGopSampleDependencies(codecs)
    }

    override fun getOutputTextFormat(sourceFormat: Format): Format = delegate.getOutputTextFormat(sourceFormat)

    override fun createProgressiveMediaExtractor(
        primaryTrackType: Int,
        representationFormat: Format,
        enableEventMessageTrack: Boolean,
        closedCaptionFormats: MutableList<Format>,
        playerEmsgTrackOutput: TrackOutput?,
        playerId: PlayerId,
    ): ChunkExtractor? {
        if (representationFormat.customData !== InlineClearKeyCbcsTrack) {
            return delegate.createProgressiveMediaExtractor(primaryTrackType, representationFormat,
                enableEventMessageTrack, closedCaptionFormats, playerEmsgTrackOutput, playerId)
        }

        var flags = FragmentedMp4Extractor.codecsToParseWithinGopSampleDependenciesAsFlags(gopDependencyCodecs)
        if (enableEventMessageTrack) flags = flags or FragmentedMp4Extractor.FLAG_ENABLE_EMSG_TRACK
        if (!parseSubtitlesDuringExtraction) flags = flags or FragmentedMp4Extractor.FLAG_EMIT_RAW_SUBTITLE_DATA
        val extractor = ClearKeyCbcsExtractor(
            subtitleParserFactory, flags, null, closedCaptionFormats, keys, playerEmsgTrackOutput,
        )
        return BundledChunkExtractor(extractor, primaryTrackType, representationFormat)
    }
}
