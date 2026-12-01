package top.yogiczy.mytv.tv.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal class ScreenFocusState(
    private val saved: MutableState<String>,
    initialTarget: String,
    private val autoRestore: Boolean = true,
) {
    private val requesters = mutableMapOf<String, FocusRequester>()

    var target by mutableStateOf(initialTarget)
        private set
    val currentKey get() = saved.value
    var restoring by mutableStateOf(initialTarget.isNotEmpty())
        private set
    var leaving by mutableStateOf(false)
        private set

    fun register(key: String, requester: FocusRequester) {
        requesters[key] = requester
    }

    fun unregister(key: String, requester: FocusRequester) {
        if (requesters[key] === requester) {
            requesters.remove(key)
        }
    }

    fun requestSavedFocus(): Boolean {
        val key = saved.value
        if (key.isEmpty()) return false
        val requester = requesters[key] ?: return false
        return requester.saveRequestFocus().getOrDefault(false)
    }

    fun selected(key: String) {
        leaving = true
        restore(key)
    }

    fun restore(key: String) {
        saved.value = key
        target = key
        restoring = key.isNotEmpty()
    }

    fun leave() {
        if (!autoRestore) return
        if (!leaving) target = saved.value
        leaving = true
        restoring = target.isNotEmpty()
    }

    fun enter() {
        leaving = false
    }

    fun focused(key: String) {
        if (!leaving && (!restoring || key == target)) {
            saved.value = key
            restoring = false
        }
    }
}

internal val LocalScreenFocus = staticCompositionLocalOf<ScreenFocusState?> { null }

@Composable
internal fun FocusReturnScope(
    defaultKey: String = "",
    keys: List<String>? = null,
    autoRestoreOnEntry: Boolean = true,
    content: @Composable (ScreenFocusState) -> Unit,
) {
    val state = rememberScreenFocus(defaultKey, keys, autoRestoreOnEntry)
    CompositionLocalProvider(LocalScreenFocus provides state) { content(state) }
}

@Composable
internal fun rememberScreenFocus(
    defaultKey: String = "",
    keys: List<String>? = null,
    autoRestoreOnEntry: Boolean = true,
): ScreenFocusState {
    val saved = rememberSaveable { mutableStateOf(defaultKey) }
    val state = remember {
        val target = if (autoRestoreOnEntry) {
            saved.value.takeIf { keys == null || it in keys }
                ?: keys?.firstOrNull { it.substringBefore('/') == saved.value.substringBefore('/') }
                ?: defaultKey
        } else {
            ""
        }
        ScreenFocusState(saved, target, autoRestore = autoRestoreOnEntry)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, state) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> state.leave()
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> state.enter()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return state
}

@Composable
internal fun Modifier.screenFocus(key: String): Modifier {
    val state = LocalScreenFocus.current ?: return this
    val requester = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    DisposableEffect(state, key, requester) {
        state.register(key, requester)
        onDispose { state.unregister(key, requester) }
    }
    LaunchedEffect(placed, windowFocused, state.restoring, state.leaving, state.target, key) {
        if (placed && windowFocused && state.restoring && !state.leaving && state.target == key) {
            // A retained page can already have focus, so no new focus event is guaranteed.
            if (requester.requestFocus()) state.focused(key)
        }
    }
    return this
        .focusRequester(requester)
        // During entry, Navigation may request default focus. Only the saved card may receive it.
        .focusProperties { canFocus = !state.restoring || state.target == key }
        .onFocusChanged { if (it.isFocused) state.focused(key) }
        .onGloballyPositioned { placed = true }
}
