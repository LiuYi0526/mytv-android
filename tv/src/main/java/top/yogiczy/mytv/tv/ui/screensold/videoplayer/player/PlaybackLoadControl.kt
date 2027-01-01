package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

/** Dedicated to one ExoPlayer. Media3 still handles speed, live offsets and rebuffering. */
@OptIn(UnstableApi::class)
internal class PlaybackLoadControl(
    private val pool: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
    private val runtime: Runtime = Runtime.getRuntime(),
) : DefaultLoadControl(
    pool,
    10_000, DEFAULT_MIN_BUFFER_FOR_LOCAL_PLAYBACK_MS,
    15_000, DEFAULT_MAX_BUFFER_FOR_LOCAL_PLAYBACK_MS,
    DEFAULT_BUFFER_FOR_PLAYBACK_MS, DEFAULT_BUFFER_FOR_PLAYBACK_FOR_LOCAL_PLAYBACK_MS,
    DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS, DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_FOR_LOCAL_PLAYBACK_MS,
    PlaybackBudget(runtime.maxMemory()).ceiling, false, false,
    DEFAULT_BACK_BUFFER_DURATION_MS, DEFAULT_RETAIN_BACK_BUFFER_FROM_KEYFRAME, emptyMap(),
) {
    private var budget = PlaybackBudget(runtime.maxMemory())
    @Volatile private var target = budget.target(heapUsed(), 0, null, null)

    private fun heapUsed() = runtime.totalMemory() - runtime.freeMemory()

    fun resetBudget() {
        budget = PlaybackBudget(runtime.maxMemory())
        updateTarget(heapUsed(), null, null)
    }

    // Called once a second on the application thread. DefaultAllocator synchronizes pool access.
    fun sample(
        timeMs: Long, bufferedMs: Long, videoBps: Int?, audioBps: Int?,
        width: Int?, height: Int?, decoder: String?,
    ): PlaybackMemory {
        val used = heapUsed()
        updateTarget(used, videoBps, audioBps)
        return PlaybackMemory(
            timeMs, used, runtime.maxMemory(), pool.totalBytesAllocated, pool.unusedBytesAllocated,
            target, bufferedMs, videoBps, width, height, decoder,
        )
    }

    private fun updateTarget(used: Long, video: Int?, audio: Int?) {
        val allocated = pool.totalBytesAllocated.toLong() + pool.unusedBytesAllocated
        target = budget.target(used, allocated, video, audio)
        // onTracksSelected may restore the static ceiling. Trim spare blocks also after
        // active blocks from an oversized segment have subsequently been released.
        pool.setTargetBufferSize(target)
        if (allocated > target && pool.unusedBytesAllocated > 0) pool.trim()
    }

    // Playback thread. A segment already in flight can exceed the target.
    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        pool.totalBytesAllocated < target && super.shouldContinueLoading(parameters)

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        super.shouldStartPlayback(parameters) ||
            (parameters.bufferedDurationUs > 0 && pool.totalBytesAllocated >= target)
}
