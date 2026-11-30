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
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.createSystemSubtitleView

@OptIn(UnstableApi::class)
class SystemSubtitleStyleTest {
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
