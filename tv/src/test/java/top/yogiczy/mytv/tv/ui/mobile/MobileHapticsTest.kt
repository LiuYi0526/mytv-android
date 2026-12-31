package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

class MobileHapticsTest {
    private val events = mutableListOf<HapticFeedbackType>()
    private val output = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events.add(hapticFeedbackType)
        }
    }

    @Test
    fun settingAppliesToExistingHandlers() {
        var enabled = true
        val actions = MobileHaptics { output.takeIf { enabled } }
        actions.tick()
        enabled = false
        actions.tick()
        actions.confirm()
        actions.DragEdges().update(true, false)
        enabled = true
        actions.confirm()
        assertEquals(listOf(HapticFeedbackType.ContextClick, HapticFeedbackType.Confirm), events)
    }

    @Test
    fun edgeTriggersOnlyOnEntryAndResetsForNextGesture() {
        val actions = MobileHaptics { output }
        val drag = actions.DragEdges()
        drag.update(false, false)
        repeat(5) { drag.update(false, true) }
        assertEquals(1, events.size)
        drag.update(false, false)
        drag.update(false, true)
        drag.update(true, false)
        actions.DragEdges().update(true, false)
        assertEquals(List(4) { HapticFeedbackType.GestureThresholdActivate }, events)
    }
}
