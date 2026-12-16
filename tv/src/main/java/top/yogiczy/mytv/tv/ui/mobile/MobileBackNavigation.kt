package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

@Composable
internal fun MobileBackNavigation(predictive: Boolean, content: @Composable () -> Unit) {
    val systemDispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    val forwardProgress by rememberUpdatedState(predictive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    val owner = remember(systemDispatcher) {
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    }
    DisposableEffect(systemDispatcher, owner) {
        // Keep ordinary Back events and modal priority when the preview is switched off.
        val input = MobileBackInput()
        owner.navigationEventDispatcher.addInput(input)
        val bridge = object : NavigationEventHandler<NavigationEventInfo>(
            initialInfo = NavigationEventInfo.None,
            isBackEnabled = true,
            isForwardEnabled = false,
        ) {
            private var forwarding = false

            override fun onBackStarted(event: NavigationEvent) {
                forwarding = forwardProgress && event.swipeEdge != NavigationEvent.EDGE_NONE
                if (forwarding) input.start(event)
            }

            override fun onBackProgressed(event: NavigationEvent) {
                if (forwarding) input.progress(event)
            }

            override fun onBackCancelled() {
                if (forwarding) input.cancel()
                forwarding = false
            }

            override fun onBackCompleted() {
                forwarding = false
                input.complete()
            }
        }
        systemDispatcher.addHandler(bridge)
        onDispose {
            bridge.remove()
            owner.navigationEventDispatcher.dispose()
        }
    }

    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner, content = content)
}

private class MobileBackInput : NavigationEventInput() {
    fun start(event: NavigationEvent) = dispatchOnBackStarted(event)
    fun progress(event: NavigationEvent) = dispatchOnBackProgressed(event)
    fun cancel() = dispatchOnBackCancelled()
    fun complete() = dispatchOnBackCompleted()
}

internal data class MobileBackPreview(val progress: State<Float>, val fromRight: Boolean)

@Composable
internal fun rememberMobileBackPreview(
    enabled: Boolean,
    previewEnabled: Boolean = true,
    onBack: () -> Unit,
): MobileBackPreview {
    val navigation = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(navigation, isBackEnabled = enabled, onBackCompleted = onBack)
    val event = (navigation.transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent
    var edge by remember { mutableIntStateOf(NavigationEvent.EDGE_LEFT) }
    if (event != null) SideEffect { edge = event.swipeEdge }
    val preview = event?.takeIf { enabled && previewEnabled }
    val progress = animateFloatAsState(
        targetValue = preview?.progress?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = if (!enabled || preview != null) snap() else tween(160),
        label = "mobileBackPreview",
    )
    return MobileBackPreview(progress, (event?.swipeEdge ?: edge) == NavigationEvent.EDGE_RIGHT)
}

internal fun Modifier.mobileBackPreview(preview: MobileBackPreview): Modifier = graphicsLayer {
    val progress = preview.progress.value
    val scale = 1f - 0.13f * progress
    scaleX = scale
    scaleY = scale
    translationX = 30.dp.toPx() * progress * if (preview.fromRight) -1f else 1f
    clip = progress > 0f
    shape = RoundedCornerShape((24f * progress).dp)
}
