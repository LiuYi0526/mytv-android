package top.yogiczy.mytv.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ParserException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsRedundantGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.HlsPlaylistParserFactoryCompat

@OptIn(UnstableApi::class)
class HlsPlaylistParserFactoryCompatTest {
    @Test fun fallsBackWhenQualityGroupsHaveDifferentPathways() {
        val parsed = parseMaster(master())
        assertNull(parsed.contentSteeringInfo)
        assertEquals(listOf(1080, 1080, 720), parsed.variants.map { it.format.height })
        assertEquals(listOf("a", "b", "a"), parsed.variants.map { it.pathwayId })
        assertEquals(2, parsed.audios.size)
        assertEquals(1, parsed.sessionKeyDrmInitData.size)
        assertEquals("media", parsed.variableDefinitions["directory"])

        val groups = HlsRedundantGroup.Factory(parsed)
        assertEquals(2, groups.createVariantRedundantGroupList().size)
        assertEquals(1, groups.createRenditionRedundantGroupList(HlsRedundantGroup.AUDIO_RENDITION).size)
    }

    @Test fun keepsSteeringForCompletePathwayGroups() {
        val parsed = parseMaster(master() + variant("b", 720))
        assertNotNull(parsed.contentSteeringInfo)
        assertEquals("a", parsed.contentSteeringInfo?.pathwayId)
        assertEquals(4, parsed.variants.size)
        assertEquals(2, parsed.audios.size)
    }

    @Test fun rejectsConflictingUrlsThatFailEvenWithoutSteering() {
        val conflicting = master() + variant("a", 720).replace("a/720.m3u8", "a/alternate720.m3u8")
        assertThrows(ParserException::class.java) { parseMaster(conflicting) }
    }

    @Test fun stillAcceptsMediaPlaylistWithUtf8Bom() {
        val playlist = parser.createPlaylistParser().parse(
            Uri.parse("https://example.invalid/video.m3u8"),
            "\uFEFF#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\nsegment.ts\n#EXT-X-ENDLIST\n"
                .byteInputStream(),
        ) as HlsMediaPlaylist
        assertEquals("segment.ts", playlist.segments.single().url)
    }

    @Test fun clearsCbcsPlaylistOverrideForInlineKeysEvenOnPartialSegments() {
        val playlist = parseMedia(steeredMedia(), inlineCbcsEnabled = true)
        val segment = playlist.segments.single()
        assertNull(segment.drmInitData)
        assertNull(segment.parts.single().drmInitData)
        assertNull(playlist.trailingParts.single().drmInitData)
        assertEquals("init.mp4", segment.initializationSegment?.url)
        assertEquals(C.CENC_TYPE_cbcs, playlist.protectionSchemes?.schemeType)
        assertEquals(3_000_000L, playlist.startOffsetUs)
        assertEquals(false, playlist.hasPositiveStartOffset)
    }

    @Test fun keepsPlaylistDrmForNonInlineLicensesCencAndTransportStreams() {
        val external = parseMedia(steeredMedia(), inlineCbcsEnabled = false)
        assertEquals(C.CENC_TYPE_cbcs, external.segments.single().drmInitData?.schemeType)
        val cenc = parseMedia(steeredMedia().replace("SAMPLE-AES", "SAMPLE-AES-CTR"), inlineCbcsEnabled = true)
        assertEquals(C.CENC_TYPE_cenc, cenc.segments.single().drmInitData?.schemeType)
        val transport = parseMedia(steeredMedia().lineSequence().filterNot { it.startsWith("#EXT-X-MAP:") }
            .joinToString("\n"), inlineCbcsEnabled = true)
        assertEquals(C.CENC_TYPE_cbcs, transport.segments.single().drmInitData?.schemeType)
    }

    private val parser = HlsPlaylistParserFactoryCompat()

    private fun parseMaster(text: String): HlsMultivariantPlaylist = parser.createPlaylistParser().parse(
        Uri.parse("https://example.invalid/index.m3u8"),
        text.byteInputStream(),
    ) as HlsMultivariantPlaylist

    private fun parseMedia(text: String, inlineCbcsEnabled: Boolean): HlsMediaPlaylist =
        HlsPlaylistParserFactoryCompat(inlineCbcsEnabled).createPlaylistParser().parse(
            Uri.parse("https://example.invalid/video.m3u8"),
            text.byteInputStream(),
        ) as HlsMediaPlaylist

    private fun steeredMedia() = """
        #EXTM3U
        #EXT-X-TARGETDURATION:4
        #EXT-X-PART-INF:PART-TARGET=1.0
        #EXT-X-START:TIME-OFFSET=-2
        #EXT-X-KEY:METHOD=SAMPLE-AES,KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",URI="data:text/plain;base64,AAAA"
        #EXT-X-MAP:URI="init.mp4"
        #EXT-X-PART:DURATION=1.0,URI="part0.m4s"
        #EXTINF:4,
        segment.m4s
        #EXT-X-PART:DURATION=1.0,URI="part1.m4s"
    """.trimIndent() + "\n"

    private fun master() = """
        #EXTM3U
        #EXT-X-INDEPENDENT-SEGMENTS
        #EXT-X-DEFINE:NAME="directory",VALUE="media"
        #EXT-X-CONTENT-STEERING:SERVER-URI="steering.json",PATHWAY-ID="a"
        #EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed",URI="data:text/plain;base64,AAAA"
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-a",NAME="English",LANGUAGE="en",STABLE-RENDITION-ID="english",URI="a/audio.m3u8"
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-b",NAME="English",LANGUAGE="en",STABLE-RENDITION-ID="english",URI="b/audio.m3u8"
    """.trimIndent() + "\n" + variant("a", 1080) + variant("b", 1080) + variant("a", 720)

    private fun variant(pathway: String, height: Int): String {
        val width = if (height == 1080) 1920 else 1280
        return "#EXT-X-STREAM-INF:BANDWIDTH=${height * 2000},RESOLUTION=${width}x$height," +
            "CODECS=\"avc1.640028,mp4a.40.2\",AUDIO=\"audio-$pathway\",STABLE-VARIANT-ID=\"$height\",PATHWAY-ID=\"$pathway\"\n" +
            "$pathway/$height.m3u8\n"
    }
}
