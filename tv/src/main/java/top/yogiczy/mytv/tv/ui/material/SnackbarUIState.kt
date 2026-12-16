package top.yogiczy.mytv.tv.ui.material

import androidx.compose.animation.core.AnimationConstants
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Stable
class SnackbarUIState(
    private val coroutineScope: CoroutineScope,
) {
    private var _visible by mutableStateOf(false)
    val visible get() = _visible

    private var _currentData by mutableStateOf(SnackbarData(text = ""))
    val currentData get() = _currentData

    private var _suppressedCount by mutableIntStateOf(0)
    val isSuppressed: Boolean get() = _suppressedCount > 0

    fun pushSuppression() {
        _suppressedCount++
    }

    fun popSuppression() {
        _suppressedCount = (_suppressedCount - 1).coerceAtLeast(0)
    }

    private var messageJob: Job? = null
    private var pendingId: String? = null
    private val _stackedMessages = mutableStateListOf<SnackbarData>()
    val stackedMessages: List<SnackbarData> get() = _stackedMessages
    private val stackedTimers = mutableMapOf<String, Job>()

    fun show(text: String, data: SnackbarData = SnackbarData()) {
        // Callers also include IO jobs; serialize ownership and animations on the UI scope.
        coroutineScope.launch {
            if (data.stacked) {
                showStacked(data.copy(text = text))
                return@launch
            }
            messageJob?.cancel()
            pendingId = data.id
            messageJob = launch {
                if (_visible && _currentData.id != data.id) {
                    _visible = false
                    delay(AnimationConstants.DefaultDurationMillis.toLong())
                }

                _currentData = data.copy(text = text)
                _visible = true
                if (data.duration != Long.MAX_VALUE) {
                    delay(data.duration.coerceAtLeast(0))
                    _visible = false
                }
            }
        }
    }

    private fun showStacked(data: SnackbarData) {
        stackedTimers.remove(data.id)?.cancel()
        val index = _stackedMessages.indexOfFirst { it.id == data.id }
        if (data.duration <= 0) {
            if (index >= 0) _stackedMessages.removeAt(index)
            return
        }
        if (index >= 0) _stackedMessages[index] = data
        else _stackedMessages.add(data)
        if (data.duration != Long.MAX_VALUE) {
            stackedTimers[data.id] = coroutineScope.launch {
                delay(data.duration)
                stackedTimers.remove(data.id)
                _stackedMessages.removeAll { it.id == data.id }
            }
        }
    }

    /** Only the owner of this message can dismiss it, including a pending animation. */
    fun dismiss(id: String) {
        coroutineScope.launch {
            stackedTimers.remove(id)?.cancel()
            _stackedMessages.removeAll { it.id == id }
            if (pendingId != id) return@launch
            messageJob?.cancel()
            pendingId = null
            _visible = false
        }
    }

    companion object {
        // TODO 这种方法可能违反了 Compose 的规则
        lateinit var I: SnackbarUIState

        fun isInitialized() = ::I.isInitialized
    }
}

@Composable
fun rememberSnackbarUIState(): SnackbarUIState {
    val coroutineScope = rememberCoroutineScope()

    return remember { SnackbarUIState(coroutineScope) }.also {
        SnackbarUIState.I = it
    }
}

@Composable
fun SuppressGlobalSnackbar(active: Boolean = true) {
    DisposableEffect(active) {
        if (active && SnackbarUIState.isInitialized()) {
            val state = SnackbarUIState.I
            state.pushSuppression()
            onDispose { state.popSuppression() }
        } else {
            onDispose { }
        }
    }
}

data class SnackbarData(
    val text: String = "",
    val showLeadingIcon: Boolean = true,
    val leadingIcon: ImageVector = Icons.Outlined.Info,
    val leadingLoading: Boolean = false,
    val showTrailingIcon: Boolean = false,
    val trailingIcon: ImageVector = Icons.Outlined.Info,
    val trailingLoading: Boolean = false,
    val type: SnackbarType = SnackbarType.DEFAULT,
    val duration: Long = DEFAULT_DURATION,
    val id: String = UUID.randomUUID().toString(),
    val stacked: Boolean = false,
) {
    companion object {
        const val DEFAULT_DURATION = 2300L
    }
}

enum class SnackbarType {
    DEFAULT, PRIMARY, SECONDARY, TERTIARY, ERROR
}

data class SnackbarColorData(
    val containerColors: Color,
    val contentColor: Color,
    val iconContainerColors: Color,
)

object Snackbar {
    fun dismiss(id: String) {
        if (SnackbarUIState.isInitialized()) SnackbarUIState.I.dismiss(id)
    }

    fun show(text: String, data: SnackbarData) {
        if (!SnackbarUIState.isInitialized()) return

        SnackbarUIState.I.show(text, data)
    }

    fun show(
        text: String,
        showLeadingIcon: Boolean = true,
        leadingIcon: ImageVector = Icons.Outlined.Info,
        leadingLoading: Boolean = false,
        showTrailingIcon: Boolean = false,
        trailingIcon: ImageVector = Icons.Outlined.Info,
        trailingLoading: Boolean = false,
        type: SnackbarType = SnackbarType.DEFAULT,
        duration: Long = 2300,
        id: String = UUID.randomUUID().toString(),
        stacked: Boolean = false,
    ) {
        if (!SnackbarUIState.isInitialized()) return

        SnackbarUIState.I.show(
            text = text,
            data = SnackbarData(
                showLeadingIcon = showLeadingIcon,
                leadingIcon = leadingIcon,
                leadingLoading = leadingLoading,
                showTrailingIcon = showTrailingIcon,
                trailingIcon = trailingIcon,
                trailingLoading = trailingLoading,
                type = type,
                duration = duration,
                id = id,
                stacked = stacked,
            )
        )
    }
}
