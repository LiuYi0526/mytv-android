package top.yogiczy.mytv.core.data.media

import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme

/** The controller's clock can differ from the engine's relative media position. */
data class PlaybackControllerTimeline(
    val position: Long,
    val range: Pair<Long, Long>,
    val absolute: Boolean,
    val epgFallback: Boolean = false,
    val seekEnabled: Boolean = true,
    // Keep the EPG range stable while the earliest seekable instant advances.
    val earliestSeek: Long? = null,
) {
    data class Progress(val elapsedMs: Long, val durationMs: Long)

    fun progressAt(now: Long): Progress? {
        val (start, end) = range
        if (end <= start) return null
        val availableEnd = if (absolute) minOf(now, end).coerceAtLeast(start) else end
        return Progress(position.coerceIn(start, availableEnd) - start, end - start)
    }

    companion object {
        fun resolve(
            position: Long,
            duration: Long,
            nativeAbsolute: Boolean,
            replay: EpgProgramme?,
            live: EpgProgramme?,
            supportsReplay: Boolean,
            now: Long,
            earliestSeek: Long? = null,
        ): PlaybackControllerTimeline {
            val programme = replay ?: live
            if (nativeAbsolute) return PlaybackControllerTimeline(
                position, (programme?.startAt ?: 0L) to (programme?.endAt ?: 0L), true,
                seekEnabled = earliestSeek == null || programme == null || earliestSeek < programme.endAt,
                earliestSeek = earliestSeek,
            )
            if (replay == null && duration <= 0L && live != null &&
                now >= live.startAt && now < live.endAt) {
                return PlaybackControllerTimeline(
                    now, live.startAt to live.endAt, true,
                    epgFallback = true, seekEnabled = supportsReplay, earliestSeek = earliestSeek,
                )
            }
            return PlaybackControllerTimeline(position, 0L to duration.coerceAtLeast(0L), false)
        }
    }
}
