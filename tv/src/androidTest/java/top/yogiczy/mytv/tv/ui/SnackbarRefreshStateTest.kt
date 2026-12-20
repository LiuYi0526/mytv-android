package top.yogiczy.mytv.tv.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.material.SnackbarData
import top.yogiczy.mytv.tv.ui.material.SnackbarUI
import top.yogiczy.mytv.tv.ui.material.SnackbarUIState
import top.yogiczy.mytv.tv.ui.mobile.MobileSnackbarUI
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class SnackbarRefreshStateTest {
    private fun withState(block: suspend (SnackbarUIState) -> Unit) = runBlocking(Dispatchers.Main) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try { block(SnackbarUIState(scope)) } finally { scope.cancel() }
    }

    @Test fun refreshStaysPastNormalDurationThenCompletionDisappears() = withState { state ->
        state.show("正在刷新订阅源", SnackbarData(id = "refresh", duration = Long.MAX_VALUE, leadingLoading = true))
        delay(SnackbarData.DEFAULT_DURATION + 100)
        assertTrue(state.visible)
        assertTrue(state.currentData.leadingLoading)
        state.show("订阅源刷新完成", SnackbarData(id = "refresh", duration = 80))
        assertTrue(state.visible)
        assertEquals("订阅源刷新完成", state.currentData.text)
        assertFalse(state.currentData.leadingLoading)
        delay(150)
        assertFalse(state.visible)
    }

    @Test fun cancellationDuringEnterAnimationDoesNotLeaveALoadingMessage() = withState { state ->
        state.show("之前的提示", SnackbarData(id = "before", duration = Long.MAX_VALUE))
        state.show("正在刷新订阅源", SnackbarData(id = "refresh", duration = Long.MAX_VALUE))
        state.dismiss("refresh")
        delay(400)
        assertFalse(state.visible)
    }

    @Test fun cancellingAnOldRefreshDoesNotDismissTheNewMessage() = withState { state ->
        state.show("旧刷新", SnackbarData(id = "old", duration = Long.MAX_VALUE))
        state.show("新刷新", SnackbarData(id = "new", duration = Long.MAX_VALUE))
        state.dismiss("old")
        delay(400)
        assertTrue(state.visible)
        assertEquals("新刷新", state.currentData.text)
        state.dismiss("new")
        assertFalse(state.visible)
    }

    @Test fun completionSupersedesALoadingMessageStillWaitingToAppear() = withState { state ->
        state.show("之前的提示", SnackbarData(id = "before", duration = Long.MAX_VALUE))
        state.show("正在刷新订阅源", SnackbarData(id = "refresh", duration = Long.MAX_VALUE))
        state.show("订阅源刷新失败，继续使用缓存", SnackbarData(id = "refresh", duration = 1_000))
        delay(400)
        assertTrue(state.visible)
        assertEquals("订阅源刷新失败，继续使用缓存", state.currentData.text)
        assertFalse(state.currentData.leadingLoading)
    }

    @Test fun oldHideTimerCannotDismissALongerLivedReplacement() = withState { state ->
        state.show("短提示", SnackbarData(id = "refresh", duration = 50))
        delay(10)
        state.show("正在刷新订阅源", SnackbarData(id = "refresh", duration = Long.MAX_VALUE))
        delay(120)
        assertTrue(state.visible)
        assertEquals("正在刷新订阅源", state.currentData.text)
    }

    @Test fun stackedRefreshesKeepArrivalOrderAndCompleteIndependently() = withState { state ->
        val subscription = SnackbarData(id = "subscription", duration = Long.MAX_VALUE, leadingLoading = true, stacked = true)
        val epg = subscription.copy(id = "epg")

        state.show("正在刷新节目单", epg)
        state.show("正在刷新订阅源", subscription)
        assertEquals(listOf("epg", "subscription"), state.stackedMessages.map { it.id })
        state.dismiss("epg")
        assertEquals(listOf("subscription"), state.stackedMessages.map { it.id })

        state.show("正在刷新节目单", epg)
        state.show("订阅源刷新完成", subscription.copy(duration = 80, leadingLoading = false))
        assertEquals(listOf("订阅源刷新完成", "正在刷新节目单"), state.stackedMessages.map { it.text })
        assertFalse(state.stackedMessages.first().leadingLoading)
        delay(150)
        assertEquals(listOf("epg"), state.stackedMessages.map { it.id })
        state.dismiss("epg")
        assertTrue(state.stackedMessages.isEmpty())
    }

    @Test fun ordinaryMessagesCannotReplaceOrDismissTheRefreshStack() = withState { state ->
        state.show("正在刷新订阅源", SnackbarData(id = "subscription", duration = Long.MAX_VALUE, stacked = true))
        state.show("普通提示", SnackbarData(id = "ordinary", duration = 80))
        assertTrue(state.visible)
        assertEquals(listOf("subscription"), state.stackedMessages.map { it.id })

        delay(150)
        assertFalse(state.visible)
        assertEquals(listOf("subscription"), state.stackedMessages.map { it.id })
    }
}

class SnackbarStackLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLaterRefreshAppearsBelowTheEarlierRefresh() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val state = SnackbarUIState(scope)
        val epg = SnackbarData(id = "epg", duration = Long.MAX_VALUE, leadingLoading = true, stacked = true)
        val subscription = epg.copy(id = "subscription")
        try {
            compose.setContent { MyTvTheme { SnackbarUI(state = state) } }
            compose.runOnIdle { state.show("正在刷新节目单", epg) }
            val epgNode = compose.onNodeWithText("正在刷新节目单")
            val original = epgNode.fetchSemanticsNode().boundsInRoot

            compose.runOnIdle { state.show("正在刷新订阅源", subscription) }
            val subscriptionNode = compose.onNodeWithText("正在刷新订阅源")
            assertTrue(epgNode.fetchSemanticsNode().boundsInRoot.bottom < subscriptionNode.fetchSemanticsNode().boundsInRoot.top)

            compose.runOnIdle { state.dismiss("subscription") }
            subscriptionNode.assertDoesNotExist()
            assertEquals(original.bottom, epgNode.fetchSemanticsNode().boundsInRoot.bottom, 1f)
        } finally {
            scope.cancel()
        }
    }

    @Test fun mobileSnackbarFloatsAtTopAwayFromBottomNavigationBar() {
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val state = SnackbarUIState(scope)
        val refresh = SnackbarData(id = "subscription", duration = Long.MAX_VALUE, leadingLoading = true, stacked = true)
        try {
            compose.setContent {
                MiuixTheme(colors = lightColorScheme()) {
                    MobileSnackbarUI(darkTheme = false, state = state)
                }
            }
            compose.runOnIdle { state.show("正在刷新订阅源: IPTV", refresh) }
            val capsuleBounds = compose.onNodeWithText("正在刷新订阅源: IPTV").fetchSemanticsNode().boundsInRoot
            val rootHeight = compose.activity.window.decorView.height.toFloat()
            assertTrue(
                "Mobile snackbar capsule must float near the top ($capsuleBounds, rootHeight=$rootHeight)",
                capsuleBounds.bottom < rootHeight * 0.35f,
            )
        } finally {
            scope.cancel()
        }
    }
}
