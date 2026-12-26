package top.yogiczy.mytv.tv.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screen.settings.components.extractClipDataEditorText
import top.yogiczy.mytv.tv.ui.screen.settings.components.normalizeClipboardEditorText

class SettingsTextEditorClipboardTest {
    @Test
    fun singleLineNormalizationTrimsWhitespaceAndPreservesUrlParameters() {
        assertEquals(
            "https://example.com/tv.m3u#sp;sha1=time-interval://6h;vp-ua=okHttp/Mod-2",
            normalizeClipboardEditorText(
                "  https://example.com/tv.m3u#sp;sha1=time-interval://6h;vp-ua=okHttp/Mod-2 \r\n",
                multiline = false,
            ),
        )
        assertEquals(
            "https://example.com/a.m3u https://example.com/b.m3u",
            normalizeClipboardEditorText(
                "https://example.com/a.m3u\r\nhttps://example.com/b.m3u",
                multiline = false,
            ),
        )
        assertNull(normalizeClipboardEditorText("  \r\n\t ", multiline = false))
        assertNull(normalizeClipboardEditorText(null, multiline = false))
    }

    @Test
    fun extractClipDataReadsPlainTextAndUriItemsSafely() {
        val plain = ClipData.newPlainText("url", "  http://192.168.1.2:8080/live.m3u\n")
        assertEquals(
            "http://192.168.1.2:8080/live.m3u",
            extractClipDataEditorText(plain, multiline = false),
        )

        val uriClip = ClipData.newRawUri("uri", Uri.parse("https://example.com/playlist.m3u8"))
        assertEquals(
            "https://example.com/playlist.m3u8",
            extractClipDataEditorText(uriClip, multiline = false),
        )

        val mixedClip = ClipData.newIntent("intent", Intent(Intent.ACTION_VIEW)).apply {
            addItem(ClipData.Item("  /storage/emulated/0/Download/tv.txt  "))
        }
        assertEquals(
            "/storage/emulated/0/Download/tv.txt",
            extractClipDataEditorText(mixedClip, multiline = false),
        )
    }
}
