package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.util.Pair
import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.Label
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.dash.manifest.Descriptor
import androidx.media3.exoplayer.dash.manifest.Representation
import androidx.media3.extractor.mp4.PsshAtomUtil
import org.xmlpull.v1.XmlPullParser
import java.util.UUID

internal object InlineClearKeyCbcsTrack

/** Supplies missing initialization data and identifies DASH tracks handled by the inline CBCS extractor. */
@androidx.annotation.OptIn(UnstableApi::class)
internal class ClearKeyDashManifestParser(
    private val inlineCbcsEnabled: Boolean = false,
    private val keyIds: () -> List<UUID>,
) : DashManifestParser() {
    private val missingPssh by lazy {
        val ids = keyIds()
        require(ids.isNotEmpty()) { "ClearKey license contains no KIDs" }
        PsshAtomUtil.buildPsshAtom(C.COMMON_PSSH_UUID, ids.toTypedArray(), null)
    }

    override fun buildRepresentation(
        representationInfo: RepresentationInfo,
        label: String?,
        labels: MutableList<Label>,
        extraDrmSchemeType: String?,
        extraDrmSchemeDatas: ArrayList<DrmInitData.SchemeData>,
        extraInbandEventStreams: ArrayList<Descriptor>,
    ): Representation {
        val info = representationInfo
        val scheme = info.drmSchemeType ?: extraDrmSchemeType
        val format = info.format
        val mp4AudioOrVideo = when (format.containerMimeType) {
            MimeTypes.AUDIO_MP4, MimeTypes.VIDEO_MP4 -> true
            MimeTypes.APPLICATION_MP4 -> MimeTypes.isAudio(format.sampleMimeType) || MimeTypes.isVideo(format.sampleMimeType)
            else -> false
        }
        val inlineCbcs = inlineCbcsEnabled && scheme == C.CENC_TYPE_cbcs && mp4AudioOrVideo
        if (!inlineCbcs) {
            return super.buildRepresentation(info, label, labels, extraDrmSchemeType,
                extraDrmSchemeDatas, extraInbandEventStreams)
        }

        // The chunk extractor emits clear samples. Do not advertise platform DRM for these tracks.
        val clearTrack = RepresentationInfo(
            format.buildUpon().setCustomData(InlineClearKeyCbcsTrack).build(), info.baseUrls,
            info.segmentBase, null, arrayListOf(), info.inbandEventStreams,
            info.essentialProperties, info.supplementalProperties, info.revisionId,
        )
        return super.buildRepresentation(clearTrack, label, labels, null, arrayListOf(), extraInbandEventStreams)
    }
    override fun parseContentProtection(xpp: XmlPullParser): Pair<String?, DrmInitData.SchemeData?> {
        val scheme = xpp.getAttributeValue(null, "schemeIdUri")
        val parsed = super.parseContentProtection(xpp)
        val commonDeclaration = scheme.equals("urn:uuid:${C.COMMON_PSSH_UUID}", true)
        val cencWithoutKid = scheme.equals("urn:mpeg:dash:mp4protection:2011", true) && parsed.first == "cenc"
        if (parsed.second == null && (commonDeclaration || cencWithoutKid)) {
            // License lookup runs on the manifest loader thread, never during UI preparation.
            return Pair(parsed.first, DrmInitData.SchemeData(C.COMMON_PSSH_UUID, MimeTypes.VIDEO_MP4, missingPssh))
        }
        return parsed
    }
}
