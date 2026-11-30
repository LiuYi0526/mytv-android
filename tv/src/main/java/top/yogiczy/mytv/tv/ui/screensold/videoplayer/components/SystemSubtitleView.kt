package top.yogiczy.mytv.tv.ui.screensold.videoplayer.components

import android.content.Context
import android.view.View
import android.view.accessibility.CaptioningManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView

@OptIn(UnstableApi::class)
internal fun createSystemSubtitleView(context: Context): SubtitleView {
    val subtitleView = SubtitleView(context)
    val captioning = context.getSystemService(CaptioningManager::class.java) ?: return subtitleView

    fun applyPreferences() {
        // Embedded text colors, backgrounds and sizes would otherwise override the system style.
        subtitleView.setApplyEmbeddedStyles(!captioning.isEnabled)
        subtitleView.setUserDefaultStyle()
        subtitleView.setUserDefaultTextSize()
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
