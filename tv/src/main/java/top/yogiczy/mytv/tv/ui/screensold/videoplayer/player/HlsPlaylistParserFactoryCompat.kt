package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.DefaultHlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParserFactory
import androidx.media3.exoplayer.hls.playlist.HlsRedundantGroup
import androidx.media3.exoplayer.upstream.ParsingLoadable
import java.io.BufferedInputStream

/** Adapts HLS manifests before Media3's playlist tracker consumes them. */
@OptIn(UnstableApi::class)
internal class HlsPlaylistParserFactoryCompat(
    private val inlineCbcsEnabled: Boolean = false,
) : HlsPlaylistParserFactory {
    private val delegate = DefaultHlsPlaylistParserFactory()

    override fun createPlaylistParser() = withCompatibility(delegate.createPlaylistParser())

    override fun createPlaylistParser(multivariantPlaylist: HlsMultivariantPlaylist,
        previousMediaPlaylist: HlsMediaPlaylist?) =
        withCompatibility(delegate.createPlaylistParser(multivariantPlaylist, previousMediaPlaylist))

    private fun withCompatibility(parser: ParsingLoadable.Parser<HlsPlaylist>) =
        ParsingLoadable.Parser<HlsPlaylist> { uri, input ->
            val buffered = BufferedInputStream(input)
            buffered.mark(3)
            if (buffered.read() != 0xEF || buffered.read() != 0xBB || buffered.read() != 0xBF) buffered.reset()
            when (val playlist = parser.parse(uri, buffered)) {
                is HlsMultivariantPlaylist -> withUsableContentSteering(playlist)
                is HlsMediaPlaylist -> if (inlineCbcsEnabled) playlist.withInlineCbcs() else playlist
                else -> playlist
            }
        }

    private fun withUsableContentSteering(playlist: HlsMultivariantPlaylist): HlsMultivariantPlaylist {
        if (playlist.contentSteeringInfo == null || playlist.variants.isEmpty()) return playlist
        try {
            validateRedundantGroups(playlist)
            return playlist
        } catch (steeringError: ParserException) {
            // Retry static playlist URLs with every variant, rendition and session key intact.
            val staticPlaylist = HlsMultivariantPlaylist(
                playlist.baseUri,
                playlist.tags,
                playlist.variants,
                playlist.videos,
                playlist.audios,
                playlist.subtitles,
                playlist.closedCaptions,
                playlist.muxedAudioFormat,
                playlist.muxedCaptionFormats,
                playlist.hasIndependentSegments,
                playlist.variableDefinitions,
                playlist.sessionKeyDrmInitData,
                /* contentSteeringInfo = */ null,
            )
            try {
                validateRedundantGroups(staticPlaylist)
            } catch (_: ParserException) {
                throw steeringError
            }
            return staticPlaylist
        }
    }

    private fun validateRedundantGroups(playlist: HlsMultivariantPlaylist) {
        val groups = HlsRedundantGroup.Factory(playlist)
        groups.createVariantRedundantGroupList()
        groups.createRenditionRedundantGroupList(HlsRedundantGroup.VIDEO_RENDITION)
        groups.createRenditionRedundantGroupList(HlsRedundantGroup.AUDIO_RENDITION)
        groups.createRenditionRedundantGroupList(HlsRedundantGroup.SUBTITLE_RENDITION)
    }
}

@OptIn(UnstableApi::class)
private fun HlsMediaPlaylist.withInlineCbcs(): HlsMediaPlaylist {
    val updatedSegments = segments.map { segment ->
        val inline = segment.usesFmp4Cbcs()
        val parts = segment.parts.map { it.withInlineCbcs() }
        if (!inline && parts == segment.parts) return@map segment
        HlsMediaPlaylist.Segment(
            segment.url,
            segment.initializationSegment,
            segment.title,
            segment.durationUs,
            segment.relativeDiscontinuitySequence,
            segment.relativeStartTimeUs,
            segment.drmInitData.takeUnless { inline },
            segment.fullSegmentEncryptionKeyUri,
            segment.encryptionIV,
            segment.byteRangeOffset,
            segment.byteRangeLength,
            segment.hasGapTag,
            parts,
        )
    }
    val updatedTrailingParts = trailingParts.map { it.withInlineCbcs() }
    if (updatedSegments == segments && updatedTrailingParts == trailingParts) return this
    val rawStartOffset = if (startOffsetUs == C.TIME_UNSET || hasPositiveStartOffset) startOffsetUs
        else startOffsetUs - durationUs
    return HlsMediaPlaylist(
        playlistType,
        baseUri,
        tags,
        rawStartOffset,
        preciseStart,
        startTimeUs,
        hasDiscontinuitySequence,
        discontinuitySequence,
        mediaSequence,
        version,
        targetDurationUs,
        partTargetDurationUs,
        hasIndependentSegments,
        hasEndTag,
        hasProgramDateTime,
        protectionSchemes,
        updatedSegments,
        updatedTrailingParts,
        serverControl,
        renditionReports,
        interstitials,
        lastSeenInitSegment,
    )
}

// Media3 would otherwise re-apply the playlist's DRM data after the fMP4 extractor
// marks the samples it decrypts with the configured inline keys as clear.
@OptIn(UnstableApi::class)
private fun HlsMediaPlaylist.SegmentBase.usesFmp4Cbcs() =
    initializationSegment != null && drmInitData?.schemeType == C.CENC_TYPE_cbcs

@OptIn(UnstableApi::class)
private fun HlsMediaPlaylist.Part.withInlineCbcs(): HlsMediaPlaylist.Part {
    if (!usesFmp4Cbcs()) return this
    return HlsMediaPlaylist.Part(
        url,
        initializationSegment,
        durationUs,
        relativeDiscontinuitySequence,
        relativeStartTimeUs,
        /* drmInitData = */ null,
        fullSegmentEncryptionKeyUri,
        encryptionIV,
        byteRangeOffset,
        byteRangeLength,
        hasGapTag,
        isIndependent,
        isPreload,
    )
}
