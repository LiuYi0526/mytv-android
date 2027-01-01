package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

private const val MIB = 1024 * 1024

/** One budget per playback. All inputs are bytes except the bitrates (bits/s). */
internal class PlaybackBudget(private val heap: Long) {
    val ceiling = (heap / 6).coerceIn(4L * MIB, 96L * MIB).toInt()
    private var rate = 0L

    fun target(used: Long, pool: Long, videoBps: Int?, audioBps: Int?): Int {
        if (videoBps != null && videoBps > 0) {
            val next = videoBps.toLong() + (audioBps?.takeIf { it > 0 } ?: 256_000)
            // Grow promptly after a quality change, decay more slowly for variable bitrate.
            rate = if (next >= rate) next else (3 * rate + next) / 4
        }
        // Ten seconds of compressed media, plus margin for other tracks and segment boundaries.
        val desired = if (rate == 0L) 16L * MIB else maxOf(8L * MIB, rate * 10 / 8 + 2L * MIB)
        // Both active and spare allocator blocks already count towards used heap.
        val nonPool = (used - pool).coerceAtLeast(0)
        val available = heap - nonPool - heap / 5
        return minOf(desired, available, ceiling.toLong()).coerceAtLeast(4L * MIB).toInt()
    }
}

internal data class PlaybackMemory(
    val timeMs: Long,
    val used: Long,
    val heap: Long,
    val active: Int,
    val spare: Int,
    val target: Int,
    val bufferedMs: Long,
    val bitrate: Int?,
    val width: Int?,
    val height: Int?,
    val decoder: String?,
) {
    val heapText get() = "${used / MIB}/${heap / MIB} MiB，剩余 ${(heap - used) / MIB} MiB"
    val bufferText get() = "${active / MIB}/${target / MIB} MiB，空闲池 ${spare / MIB} MiB，${bufferedMs} ms"

    fun summary() = buildString {
        append("Java 堆 ").append(heapText).append("\nMedia3 在用/目标 ").append(bufferText)
        append("\n").append(width ?: "?").append('×').append(height ?: "?")
        append(" · ").append(bitrate?.let { "${it / 1000} kbps" } ?: "码率未知")
        append(" · ").append(decoder?.take(96) ?: "解码器未知")
    }
}

/** Preformat while healthy. The crash thread never queries the player or walks its buffers. */
internal class PlaybackHistory {
    private val samples = ArrayDeque<PlaybackMemory>()

    fun record(sample: PlaybackMemory): String {
        while (samples.isNotEmpty() &&
            (samples.size >= 31 || sample.timeMs - samples.first().timeMs > 30_000)
        ) samples.removeFirst()
        samples.addLast(sample)
        return buildString {
            append(sample.summary())
            if (sample.timeMs - samples.first().timeMs >= 4_000) {
                append("\n最近采样（秒前 · 已用堆/在用缓冲 MiB）\n")
                var previous: Long? = null
                for (point in samples) {
                    if (point !== sample && sample.timeMs - point.timeMs < 4_000) continue
                    if (previous != null && point.timeMs - previous < 4_000) continue
                    if (previous != null) append("   ")
                    append((sample.timeMs - point.timeMs) / 1000).append("s ")
                    append(point.used / MIB).append('/').append(point.active / MIB)
                    previous = point.timeMs
                }
            }
        }
    }
}

internal object PlaybackCrashReport {
    // Publish only immutable text, never a player, context, stream address or request headers.
    @Volatile var latest: String? = null
}
