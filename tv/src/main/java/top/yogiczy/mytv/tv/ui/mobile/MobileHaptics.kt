package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

// Only gate app actions. Keep system long presses and Miuix scroll feedback independent.
internal class MobileHaptics(private val feedback: () -> HapticFeedback?) {
    fun tick() = perform(HapticFeedbackType.ContextClick)
    fun confirm() = perform(HapticFeedbackType.Confirm)
    /** One instance per gesture, shared only by its locked brightness or volume axis. */
    inner class DragEdges {
        private var previous = 0

        fun update(atMinimum: Boolean, atMaximum: Boolean) {
            val edge = when {
                atMinimum -> -1
                atMaximum -> 1
                else -> 0
            }
            if (edge != 0 && edge != previous) perform(HapticFeedbackType.GestureThresholdActivate)
            previous = edge
        }
    }

    private fun perform(type: HapticFeedbackType) {
        feedback()?.performHapticFeedback(type)
    }
}

internal val LocalMobileHaptics = staticCompositionLocalOf { MobileHaptics { null } }

@Composable
internal fun rememberMobileHaptics(enabled: Boolean): MobileHaptics {
    // Long-lived pointerInput blocks must see changes without restarting a drag.
    val feedback = rememberUpdatedState(LocalHapticFeedback.current.takeIf { enabled })
    return remember { MobileHaptics { feedback.value } }
}
