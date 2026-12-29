package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.MotionSamples
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.SampleStatsMediaSource

private const val DURATION_MS = 3000L
private const val FRAME_MS = 1000L / PHOTO_FPS
private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

internal suspend fun View.copyVideoFrame(bitmap: Bitmap): Boolean = when (this) {
    is SurfaceView -> holder.surface.isValid && withTimeoutOrNull(1500) {
        suspendCancellableCoroutine { continuation ->
            PixelCopy.request(this@copyVideoFrame, bitmap, { continuation.resume(it == PixelCopy.SUCCESS) }, mainHandler)
        }
    } == true
    is TextureView -> isAvailable && getBitmap(bitmap) === bitmap
    else -> false
}

private fun VideoPlayerState.photoSize(view: View, longest: Int): IntSize {
    val video = metadata.video
    val width = video?.width?.takeIf { it > 0 } ?: view.width
    val height = video?.height?.takeIf { it > 0 } ?: view.height
    require(width > 0 && height > 0)
    val maxPixels = longest * longest * 9f / 16
    val scale = minOf(1f, longest.toFloat() / maxOf(width, height), sqrt(maxPixels / width / height))
    return IntSize((width * scale).roundToInt(), (height * scale).roundToInt())
}

private class FrameSampler(val size: IntSize) {
    private val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
    private val rgb = IntArray(size.width * size.height)

    suspend fun sample(view: View, timeMs: Long, cover: Bitmap? = null): MotionFrame {
        if (cover != null) {
            val bounds = android.graphics.Rect(0, 0, size.width, size.height)
            android.graphics.Canvas(bitmap).drawBitmap(cover, null, bounds, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        } else {
            check(view.copyVideoFrame(bitmap))
        }
        return withContext(Dispatchers.Default) { MotionFrame.from(bitmap, timeMs, rgb) }
    }
}

internal class PlaybackCapture(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: VideoPlayerState,
) {
    var motion by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    val title get() = if (motion) "实况照片" else "普通截图"
    var foreground = false
    var requestStorage: () -> Unit = {}
    private val history = ArrayDeque<MotionFrame>()
    private var historyGeneration = -1
    private var historySize = IntSize.Zero
    private var armedSource: SampleStatsMediaSource? = null
    private var recording: MotionSamples? = null

    fun toggle() {
        if (busy) return
        motion = !motion
        Snackbar.show("已切换到$title")
    }

    private fun coverLimit(needsRawFrames: Boolean): Int {
        val heap = Runtime.getRuntime()
        val freeMiB = (heap.maxMemory() - heap.totalMemory() + heap.freeMemory()) shr 20
        // On API 26+ bitmap pixels are allocated outside the Java heap. Check system pressure
        // separately from the space required for encoded samples or the YUV fallback.
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        val reserve = when {
            needsRawFrames -> 128
            Build.VERSION.SDK_INT < 26 -> 96
            else -> 48
        }
        return if (!memory.lowMemory && memory.availMem - memory.threshold >= (192L shl 20) &&
            freeMiB >= reserve
        ) 3840 else 1920
    }

    private fun videoSize(view: View): IntSize {
        // Leave room for the decoder and the full resolution cover on low-memory devices.
        val heap = Runtime.getRuntime()
        val freeMiB = (heap.maxMemory() - heap.totalMemory() + heap.freeMemory()) shr 20
        val maxEdge = when {
            freeMiB >= 128 -> 1280
            freeMiB >= 80 -> 960
            else -> 640
        }
        val size = player.photoSize(view, maxEdge)
        return IntSize((size.width / 2) * 2, (size.height / 2) * 2)
    }

    suspend fun preRoll() {
        val view = player.captureView ?: return
        val generation = player.captureGeneration
        try {
            val source = (player.instance as? Media3VideoPlayer)?.motionSource
            if (source != null) {
                val ring = MotionSamples()
                armedSource = source
                source.motionSamples = ring
                try {
                    kotlinx.coroutines.awaitCancellation()
                } finally {
                    if (source.motionSamples === ring && recording !== ring) source.motionSamples = null
                    if (armedSource === source) armedSource = null
                }
            }
            val sampler = FrameSampler(videoSize(view))
            historyGeneration = generation
            historySize = sampler.size
            while (player.captureView === view && player.captureGeneration == generation && !busy) {
                val start = SystemClock.elapsedRealtime()
                val frame = sampler.sample(view, start)
                history.addLast(frame)
                while (start - history.first().timeMs > DURATION_MS / 2) history.removeFirst()
                delay((FRAME_MS - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(1))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // An unavailable surface can still become ready by the time the shutter is pressed.
        } finally {
            history.clear()
        }
    }

    fun shoot() {
        if (busy) return
        val view = player.captureView
        if (!foreground || view == null) return Snackbar.show("当前画面无法截图")
        if (motion && !player.isPlaying) return Snackbar.show("请先播放视频，再拍摄实况照片")
        if (Build.VERSION.SDK_INT < 29 &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestStorage()
            return
        }

        val generation = player.captureGeneration
        val shutter = SystemClock.elapsedRealtime()
        val motionSize = if (motion) videoSize(view) else null
        val frames = if (motionSize == historySize && generation == historyGeneration) {
            history.filter { shutter - it.timeMs in (FRAME_MS / 2)..(DURATION_MS / 2) }.toMutableList()
        } else mutableListOf()
        val media3 = player.instance as? Media3VideoPlayer
        val source = armedSource?.takeIf { it === media3?.motionSource && motion }
        val original = source?.motionSamples?.takeIf { it.mark(media3?.motionPositionUs()) }
        recording = original
        busy = true
        scope.launch {
            try {
                val size = player.photoSize(view, coverLimit(motion && original == null))
                val cover = player.photoCover(view, size)
                check(player.captureGeneration == generation && player.captureView === view)
                if (motionSize == null) {
                    withContext(Dispatchers.IO) { savePlaybackPhoto(context, cover.photoJpeg()) }
                    Snackbar.show("截图已保存至相册")
                    return@launch
                }
                Snackbar.show("正在拍摄实况照片…")
                if (original != null) {
                    val deadline = SystemClock.elapsedRealtime() + 3800
                    while (!original.ready() && SystemClock.elapsedRealtime() < deadline &&
                        foreground && player.isPlaying && player.captureGeneration == generation
                    ) {
                        delay(30)
                    }
                    if (!foreground || !player.isPlaying || player.captureGeneration != generation ||
                        player.captureView !== view || media3?.motionSource !== source
                    ) {
                        Snackbar.show("播放已中断，未保存实况照片")
                        return@launch
                    }
                    val ready = original.ready()
                    if (source.motionSamples === original) source.motionSamples = null
                    if (ready) {
                        val saved = withContext(Dispatchers.IO) {
                            val file = File.createTempFile("capture-original-", ".mp4", context.cacheDir)
                            try {
                                val timestamp = try {
                                    original.write(file)
                                } catch (e: Exception) {
                                    Log.w("PlaybackCapture", "Original video unavailable", e)
                                    return@withContext false
                                }
                                savePlaybackPhoto(context, cover.photoJpeg(), file, timestamp)
                                true
                            } finally {
                                file.delete()
                            }
                        }
                        if (saved) {
                            Snackbar.show("实况照片已保存至相册")
                            return@launch
                        }
                    }
                    withContext(Dispatchers.IO) { savePlaybackPhoto(context, cover.photoJpeg()) }
                    Snackbar.show("未能获取完整视频，已保存普通截图")
                    return@launch
                }
                val sampler = FrameSampler(motionSize)
                frames.add(sampler.sample(view, shutter, cover))
                while (true) {
                    val next = frames.last().timeMs + FRAME_MS
                    if (next >= frames.first().timeMs + DURATION_MS) break
                    delay((next - SystemClock.elapsedRealtime()).coerceAtLeast(1))
                    if (!foreground || !player.isPlaying || player.captureGeneration != generation ||
                        player.captureView !== view
                    ) {
                        Snackbar.show("播放已中断，未保存实况照片")
                        return@launch
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (now >= frames.first().timeMs + DURATION_MS) break
                    frames.add(sampler.sample(view, now))
                }
                if (player.captureGeneration != generation || !foreground || player.captureView !== view) {
                    Snackbar.show("播放已中断，未保存实况照片")
                    return@launch
                }
                val coverUs = (shutter - frames.first().timeMs) * 1000
                val savedMotion = withContext(Dispatchers.IO) {
                    val video = File.createTempFile("capture-", ".mp4", context.cacheDir)
                    try {
                        val encoded = try {
                            encodeMotionVideo(video, frames, sampler.size.width, sampler.size.height)
                            true
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            Log.w("PlaybackCapture", "Motion encoder unavailable", error)
                            false
                        }
                        savePlaybackPhoto(context, cover.photoJpeg(), video.takeIf { encoded }, coverUs)
                        encoded
                    } finally {
                        video.delete()
                    }
                }
                Snackbar.show(if (savedMotion) "实况照片已保存至相册" else "实况编码失败，已保存普通截图")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                Log.w("PlaybackCapture", "Could not capture video frame", error)
                Snackbar.show("未能保存$title，请检查播放状态和存储空间")
            } finally {
                if (source != null && source.motionSamples === original) source.motionSamples = null
                recording = null
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberPlaybackCapture(
    player: VideoPlayerState,
    controlsVisible: Boolean,
    enabled: Boolean,
): PlaybackCapture {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val capture = remember(player, context) { PlaybackCapture(context, scope, player) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = enabled && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    capture.foreground = foreground
    if (Build.VERSION.SDK_INT < 29) {
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) capture.shoot() else Snackbar.show("保存截图需要相册写入权限")
        }
        capture.requestStorage = { permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
    }
    val armed = foreground && controlsVisible && capture.motion && !capture.busy &&
        player.isPlaying && player.captureView != null
    LaunchedEffect(capture, armed, player.captureGeneration) {
        if (armed) capture.preRoll()
    }
    return capture
}
