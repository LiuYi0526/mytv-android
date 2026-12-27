package top.yogiczy.mytv.tv.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.ui.utils.Configs.VideoPlayerCore
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import java.io.IOException
import java.util.Locale

internal suspend fun ComponentStore.loadIjk() = load { dir ->
    IjkMediaPlayer.loadLibrariesOnce { name ->
        val library = System.mapLibraryName(name)
        check(library in component.libraries)
        System.load(dir.resolve(library).absolutePath)
    }
}

private fun Long.mb() = String.format(Locale.ROOT, "%.2f MB", this / 1_000_000.0)

// Sharing the store also serializes installation and cleanup across settings hosts.
private val ijkStore by lazy {
    ijkComponent.processAbi()?.let { ComponentStore(Globals.noBackupDir.resolve("components"), ijkComponent, it) }
}

internal class PlayerComponents(
    private val scope: CoroutineScope,
    private val store: ComponentStore? = ijkStore,
    private val install: suspend (ComponentStore, (Int) -> Unit) -> Unit,
    private val save: (VideoPlayerCore) -> Unit,
) {
    private val spec = store?.component ?: ijkComponent
    private val abi = store?.abi
    private val size = spec.packages[abi]?.length?.mb()
    private var local by mutableStateOf<LocalComponent?>(null)
    private var operation by mutableStateOf<String?>(null)
    private var error by mutableStateOf<String?>(null)
    private var switching by mutableStateOf(false)
    private var confirmRemoval by mutableStateOf(false)
    private var restoring = false
    // TV settings re-read preferences every second. Only reconcile an actual preference change.
    private var observedPreference: VideoPlayerCore? = null
    private var revision = 0
    var core by mutableStateOf(VideoPlayerCore.MEDIA3)
        private set
    var visible by mutableStateOf(false)
        private set

    private val installed get() = local?.valid == true
    val title get() = when {
        confirmRemoval -> "删除 IJK 播放组件？"
        switching && !installed -> "下载 IJK 播放组件"
        switching -> "切换至 IJK"
        else -> "组件管理"
    }
    private val action get() = when {
        local == null -> "下载"
        local?.version != spec.version -> "更新"
        !installed -> "重新下载"
        else -> "删除"
    }
    val status get() = operation ?: when {
        abi == null -> "当前设备不支持"
        installed -> "已安装 · ${local?.bytes?.mb()}"
        local != null -> "待$action · $size"
        else -> "未安装 · $size"
    }
    val summary get() = "${spec.title} · $status"
    val message get() = when {
        abi == null -> "当前设备没有可用的 IJK 组件，请使用 Media3。"
        confirmRemoval -> "将释放 ${local?.bytes?.mb()} 存储空间。" +
            if (core == VideoPlayerCore.IJK) "当前播放器会切换至 Media3。" else "再次使用时需要重新下载。"
        else -> buildString {
            if (!switching) append("${spec.title}  ")
            append("v${spec.version} · $abi\n$status")
            if (local != null && !installed) append("\n本地版本 ${local?.version}")
            if (switching && !installed && operation == null) append("\n完成后自动切换至 IJK，部分播放功能可能不可用。")
            error?.let { append("\n$it") }
        }
    }
    val confirmText get() = when {
        abi == null || operation != null -> null
        confirmRemoval -> "确认删除"
        switching && installed -> "重试切换"
        switching -> "${action}并切换"
        else -> action
    }
    val dismissText get() = when {
        operation != null -> "后台继续"
        switching || confirmRemoval -> "取消"
        else -> "关闭"
    }

    fun manage() {
        if (operation == null) {
            switching = false
            confirmRemoval = false
            error = null
        }
        visible = true
    }

    fun dismiss() {
        if (confirmRemoval) {
            confirmRemoval = false
            return
        }
        visible = false
        if (operation == null) {
            switching = false
            if (restoring) commit(VideoPlayerCore.MEDIA3)
        }
    }

    private fun commit(value: VideoPlayerCore) {
        observedPreference = value
        switching = false
        core = value
        restoring = false
        save(value)
    }

    fun select(value: VideoPlayerCore) {
        if (value == VideoPlayerCore.MEDIA3) {
            commit(value)
        } else if (core != value) {
            switching = true
            error = null
            confirmRemoval = false
            if (operation != null) visible = true
            else if (installed) activate()
            else visible = true
        }
    }

    fun restore(value: VideoPlayerCore) {
        if (operation != null || value == observedPreference) return
        observedPreference = value
        restoring = value == VideoPlayerCore.IJK
        switching = restoring
        if (!restoring) core = value
        if (store == null) {
            if (restoring) visible = true
            return
        }
        run("正在检查") {
            inspectLocal()
            if (switching) {
                if (installed) activateNow() else visible = true
            }
        }
    }

    fun confirm() {
        if (operation != null || store == null) return
        when {
            confirmRemoval -> {
                confirmRemoval = false
                run("正在删除") {
                    withContext(Dispatchers.IO) { store.remove() }
                    local = null
                    if (core == VideoPlayerCore.IJK) commit(VideoPlayerCore.MEDIA3)
                    visible = false
                }
            }
            installed && switching -> activate()
            installed -> confirmRemoval = true
            else -> run("正在下载 0%") {
                val token = revision
                install(store) { percent ->
                    scope.launch {
                        if (revision == token) operation = if (percent == 100) "正在校验" else "正在下载 $percent%"
                    }
                }
                inspectLocal()
                if (switching) activateNow()
            }
        }
    }

    private suspend fun inspectLocal() {
        local = withContext(Dispatchers.IO) { store?.inspect() }
    }

    private fun activate() = run("正在加载") { activateNow() }

    private suspend fun activateNow() {
        operation = "正在加载"
        withContext(Dispatchers.IO) { checkNotNull(store).loadIjk() }
        if (switching) {
            if (restoring) {
                restoring = false
                switching = false
                core = VideoPlayerCore.IJK
            } else commit(VideoPlayerCore.IJK)
            visible = false
        }
    }

    private fun run(label: String, block: suspend () -> Unit) {
        operation = label
        error = null
        revision++
        scope.launch {
            try {
                block()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Throwable) {
                if (failure !is Exception && failure !is LinkageError) throw failure
                android.util.Log.w("PlayerComponents", "IJK operation failed", failure)
                error = when (failure) {
                    is ComponentException -> failure.message
                    is LinkageError -> "当前设备无法加载该组件，请使用 Media3"
                    else -> "组件操作失败，请检查存储空间或重新下载"
                }
                if (failure is IOException && installed && switching) local = local?.copy(valid = false)
                visible = true
            } finally {
                revision++
                operation = null
            }
        }
    }
}
