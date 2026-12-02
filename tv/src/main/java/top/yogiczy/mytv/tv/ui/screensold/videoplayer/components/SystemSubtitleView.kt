package top.yogiczy.mytv.tv.ui.screensold.videoplayer.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.accessibility.CaptioningManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import top.yogiczy.mytv.tv.R
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitlePresentation
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
internal class PlaybackSubtitleView(context: Context) : FrameLayout(context) {
    private val subtitles = createSystemSubtitleView(context, ::requestLayout)
    private var presentation: SubtitlePresentation? = null
    private var probe: Bitmap? = null
    private var probePixels = IntArray(0)
    private val attribution = ImageView(context).apply {
        adjustViewBounds = true
        setImageResource(R.drawable.google_translate_attribution)
        contentDescription = "Powered by Google Translate"
        setBackgroundColor(Color.argb(179, 0, 0, 0))
        setPadding(dp(5), dp(2), dp(5), dp(2))
        visibility = GONE
    }

    init {
        addView(subtitles, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(attribution, LayoutParams(LayoutParams.WRAP_CONTENT, dp(18), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            .apply { bottomMargin = dp(4) })
    }

    fun setPresentation(presentation: SubtitlePresentation) {
        if (this.presentation == presentation) return
        this.presentation = presentation
        attribution.visibility = if (presentation.needsGoogleAttribution) VISIBLE else GONE
        subtitles.setCues(presentation.cues)
        if (presentation.needsGoogleAttribution) {
            requestLayout()
        } else {
            subtitles.translationY = 0f
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        subtitles.translationY = if (attribution.visibility == VISIBLE) -attributionOverlap().toFloat() else 0f
    }

    private fun attributionOverlap(): Int {
        val left = attribution.left.coerceAtLeast(0)
        val top = (attribution.top - dp(3)).coerceAtLeast(0)
        val width = attribution.right.coerceAtMost(subtitles.width) - left
        val height = subtitles.height - top
        val badgeHeight = attribution.bottom.coerceAtMost(subtitles.height) - top
        if (width <= 0 || badgeHeight <= 0) return 0
        val region = probe?.takeIf { it.width == width && it.height == height } ?: run {
            probe?.recycle()
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                probe = it
                probePixels = IntArray(width * height)
            }
        }
        // Draw in the untouched viewport so the offset preserves Media3's original layout and font size.
        region.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(region)
        canvas.translate(-left.toFloat(), -top.toFloat())
        subtitles.draw(canvas)
        region.getPixels(probePixels, 0, width, 0, 0, width, height)
        if ((0 until width * badgeHeight).none { Color.alpha(probePixels[it]) != 0 }) return 0
        val lastPixel = probePixels.indexOfLast { Color.alpha(it) != 0 }
        return lastPixel / width + 1
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
}

@OptIn(UnstableApi::class)
internal fun createSystemSubtitleView(context: Context, onPreferencesChanged: () -> Unit = {}): SubtitleView {
    val subtitleView = SubtitleView(context)
    val captioning = context.getSystemService(CaptioningManager::class.java) ?: return subtitleView

    fun applyPreferences() {
        // Embedded text colors, backgrounds and sizes would otherwise override the system style.
        subtitleView.setApplyEmbeddedStyles(!captioning.isEnabled)
        subtitleView.setUserDefaultStyle()
        subtitleView.setUserDefaultTextSize()
        onPreferencesChanged()
    }

    val changeListener = object : CaptioningManager.CaptioningChangeListener() {
        override fun onEnabledChanged(enabled: Boolean) = applyPreferences()
        override fun onUserStyleChanged(userStyle: CaptioningManager.CaptionStyle) = applyPreferences()
        override fun onFontScaleChanged(fontScale: Float) = applyPreferences()
    }
    subtitleView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) {
            captioning.addCaptioningChangeListener(changeListener)
            applyPreferences()
        }

        override fun onViewDetachedFromWindow(view: View) {
            captioning.removeCaptioningChangeListener(changeListener)
        }
    })
    applyPreferences()
    return subtitleView
}
