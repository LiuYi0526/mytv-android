package top.yogiczy.mytv.tv.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.accessibility.CaptioningManager
import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.PlaybackSubtitleView
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.createSystemSubtitleView
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitlePresentation

@OptIn(UnstableApi::class)
class SystemSubtitleStyleTest {
    @Test
    fun attributionOffsetsOnlyOverlappingCaptionsWithoutResizingThem() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val cue = Cue.Builder()
                .setText("Ladies and gentlemen, would you join us\nfor the next part of the evening?\n各位，欢迎一起参加今晚的下一项活动。")
                .setLine(1f, Cue.LINE_TYPE_FRACTION)
                .setLineAnchor(Cue.ANCHOR_TYPE_END)
                .build()
            val view = PlaybackSubtitleView(instrumentation.targetContext)
            val captions = view.getChildAt(0)
            val attribution = view.getChildAt(1)
            for ((width, height) in listOf(960 to 432, 2134 to 1200)) {
                view.setPresentation(SubtitlePresentation(listOf(cue), needsGoogleAttribution = true))
                render(view, width, height).recycle()
                assertEquals(View.VISIBLE, attribution.visibility)
                assertTrue(attribution.width > 0)
                assertEquals(height, captions.height)
                assertTrue("The caption should move above the attribution", captions.translationY < 0f)
                val original = render(captions, width, height)
                try {
                    val lastCaptionRow = (height - 1 downTo 0).first { y ->
                        (attribution.left until attribution.right).any { x ->
                            Color.alpha(original.getPixel(x, y)) != 0
                        }
                    }
                    assertTrue(lastCaptionRow >= attribution.top)
                    assertTrue(lastCaptionRow + captions.translationY < attribution.top)
                } finally {
                    original.recycle()
                }
                assertTrue(attribution.bottom <= height)

                val raisedCue = cue.buildUpon().setText("They are being paid for the videos.\n有人花钱请他们制作这些视频。")
                    .setLine(-5f, Cue.LINE_TYPE_NUMBER).build()
                view.setPresentation(SubtitlePresentation(listOf(raisedCue), needsGoogleAttribution = true))
                render(view, width, height).recycle()
                assertEquals(View.VISIBLE, attribution.visibility)
                assertEquals("Leave the original viewport when the badge fits", height, captions.height)
                assertEquals(0f, captions.translationY, 0f)

                view.setPresentation(SubtitlePresentation(listOf(cue), needsGoogleAttribution = true))
                render(view, width, height).recycle()
                assertTrue(captions.translationY < 0f)

                view.setPresentation(SubtitlePresentation(listOf(cue)))
                render(view, width, height).recycle()
                assertEquals(View.GONE, attribution.visibility)
                assertEquals(height, captions.height)
                assertEquals(0f, captions.translationY, 0f)
            }
        }
    }

    @Test
    fun rendersSystemStyleOrMedia3DefaultAtPhoneAndTvViewportSizes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val context = instrumentation.targetContext
        instrumentation.runOnMainSync {
            val captioning = requireNotNull(context.getSystemService(CaptioningManager::class.java))
            args.getString("expectedCaptioningEnabled")?.let { assertEquals(it.toBoolean(), captioning.isEnabled) }
            args.getString("expectedCaptionFontScale")?.let { assertEquals(it.toFloat(), captioning.fontScale, 0.001f) }
            args.getString("expectedCaptionForeground")?.let { assertEquals(it.toInt(), captioning.userStyle.foregroundColor) }
            args.getString("expectedCaptionBackground")?.let { assertEquals(it.toInt(), captioning.userStyle.backgroundColor) }

            val plainText = "Captions at the bottom"
            val styledText = SpannableString(plainText).apply {
                setSpan(ForegroundColorSpan(Color.RED), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(BackgroundColorSpan(Color.YELLOW), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val styled = Cue.Builder().setText(styledText).setTextSize(0.085f, Cue.TEXT_SIZE_TYPE_FRACTIONAL).build()
            val plain = Cue.Builder().setText(plainText).build()
            val image = Bitmap.createBitmap(24, 12, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            val bitmapCue = Cue.Builder().setBitmap(image).setSize(0.1f)
                .setLine(0.1f, Cue.LINE_TYPE_FRACTION).setPosition(0.2f).build()
            try {
                for ((width, height) in listOf(360 to 203, 960 to 540)) {
                    val actual = createSystemSubtitleView(context).apply { setCues(listOf(styled, bitmapCue)) }
                    val expected = SubtitleView(context).apply {
                        if (captioning.isEnabled) {
                            setStyle(CaptionStyleCompat.createFromCaptionStyle(captioning.userStyle))
                            setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * captioning.fontScale)
                        }
                        setCues(listOf(if (captioning.isEnabled) plain else styled, bitmapCue))
                    }
                    val actualFrame = render(actual, width, height)
                    val expectedFrame = render(expected, width, height)
                    try {
                        assertTrue("Caption rendering differed at ${width}x$height", actualFrame.sameAs(expectedFrame))
                    } finally {
                        actualFrame.recycle()
                        expectedFrame.recycle()
                    }
                }
            } finally {
                image.recycle()
            }
        }
    }

    private fun render(view: View, width: Int, height: Int): Bitmap {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }
}
