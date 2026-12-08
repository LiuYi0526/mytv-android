package top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation

/** Detects roll-up snapshots and extracts the new text without repeating lines that scroll up. */
internal class RollingSubtitleBuffer {
    data class Change(val segment: String? = null, val clear: Boolean = false)

    var isRolling = false
        private set
    private var previous = ""
    private var lastChange = 0L
    private var consecutiveAppends = 0
    private var pending = ""
    private var pendingSince = 0L
    private var clearAt: Long? = null

    val deadline: Long?
        get() = clearAt ?: pending.takeIf(String::isNotBlank)?.let {
            val idleAt = idleDelay()?.let { lastChange + it }
            val batchAt = when {
                hasTrailingPeriod() -> null
                clauseEnd() > 0 -> pendingSince + clauseWaitMs
                wordBoundary() > 0 -> pendingSince + maxBatchMs
                else -> null
            }
            if (idleAt != null && batchAt != null) minOf(idleAt, batchAt) else idleAt ?: batchAt
        }

    fun reset() {
        isRolling = false
        clearText()
    }

    fun update(text: String?, now: Long): Change? {
        val lines = text.orEmpty().lineSequence().map(String::trim).filter(String::isNotEmpty)
            .joinToString("\n")
        val current = lines.replace('\n', ' ')
        if (current.isEmpty()) {
            if (!isRolling) clearText()
            else if (previous.isNotEmpty() && clearAt == null) clearAt = now + gapMs
            return null
        }

        // A non-empty cue may arrive on the same frame as the gap timer expires.
        val clear = clearAt?.let { now >= it } == true
        if (clear) clearText()
        clearAt = null
        if (lines == previous) return null

        val retained = retainedPrefix(current)
        val suffix = current.substring(retained)
        var segment: String? = null
        if (!isRolling) {
            val growsByFewCharacters = retained >= 4 && suffix.length in 1..12 && suffix.isNotBlank()
            consecutiveAppends = if (growsByFewCharacters && now - lastChange <= detectionIntervalMs) {
                consecutiveAppends + 1
            } else 0
            if (consecutiveAppends >= 3) {
                isRolling = true
                append(lines.substringAfter('\n').replace('\n', ' '), now)
            }
        } else if (retained == 0) {
            // A new block should never join the tail of an unrelated block.
            segment = take(if (hasUnfinishedTail()) batchBoundary() else pending.length, now)
            pending = ""
            append(current, now)
        } else if (suffix.isNotEmpty()) {
            append(suffix, now)
        }

        previous = lines
        if (suffix.isNotEmpty()) lastChange = now
        if (isRolling && segment == null) {
            val sentenceEnd = sentenceBoundary.findAll(pending).lastOrNull { boundary ->
                !boundary.value.startsWith('.') || !abbreviation.containsMatchIn(pending.substring(0, boundary.range.first))
            }?.range?.last?.plus(1) ?: 0
            if (sentenceEnd > 0) segment = take(sentenceEnd, now)
        }
        return if (clear || segment != null) Change(segment, clear) else null
    }

    fun advance(now: Long): Change? {
        if (deadline?.let { now >= it } != true) return null
        if (clearAt != null) {
            clearText()
            return Change(clear = true)
        }
        val idle = idleDelay()
        val end = if (idle != null && now - lastChange >= idle) pending.length else batchBoundary()
        return take(end, now)?.let { Change(segment = it) }
    }

    private fun append(text: String, now: Long) {
        if (pending.isEmpty()) pendingSince = now
        pending += text
    }

    private fun take(end: Int, now: Long): String? {
        val segment = pending.substring(0, end).trim()
        pending = pending.substring(end).trimStart()
        pendingSince = now
        return segment.takeIf(String::isNotEmpty)
    }

    private fun idleDelay(): Long? {
        if (hasTrailingPeriod()) return periodIdleMs
        if (hasUnfinishedTail()) return null
        return if (pending.length < minimumBatchChars) fragmentIdleMs else idleMs
    }

    private fun hasTrailingPeriod() = pending.endsWith('.') && !abbreviation.containsMatchIn(pending.dropLast(1))

    private fun hasUnfinishedTail() = pending.endsWith('.') && !hasTrailingPeriod() || continuationAtEnd.containsMatchIn(pending)

    private fun batchBoundary() = clauseEnd().takeIf { it > 0 } ?: wordBoundary()

    private fun clauseEnd(): Int = clauseBoundary.findAll(pending).lastOrNull {
        val end = it.range.last + 1
        end >= minimumBatchChars && pending.length - end >= minimumContinuationChars
    }?.range?.last?.plus(1) ?: 0

    private fun wordBoundary(): Int {
        // Keep a few words for the next segment and avoid ending on a word that leads into them.
        var space = pending.lastIndexOf(' ', pending.length - minimumContinuationChars)
        while (space >= minimumBatchChars) {
            if (!continuationAtEnd.containsMatchIn(pending.substring(0, space))) return space
            space = pending.lastIndexOf(' ', space - 1)
        }
        // Bound a stream with no usable breaks, such as long text without spaces.
        if (pending.length < maxUnbrokenChars) return 0
        return pending.lastIndexOf(' ').takeIf { it >= minimumBatchChars } ?: pending.length
    }

    private fun retainedPrefix(current: String): Int {
        val previousText = previous.replace('\n', ' ')
        var start = 0
        while (start < previousText.length) {
            val candidate = previousText.substring(start)
            if (current.startsWith(candidate)) return candidate.length
            val nextLine = previous.indexOf('\n', start)
            if (nextLine < 0) break
            start = nextLine + 1
        }
        return 0
    }

    private fun clearText() {
        previous = ""
        pending = ""
        clearAt = null
        consecutiveAppends = 0
    }

    companion object {
        private const val detectionIntervalMs = 480L
        private const val periodIdleMs = 800L
        private const val idleMs = 3_000L
        private const val fragmentIdleMs = 4_000L
        private const val clauseWaitMs = 3_600L
        private const val maxBatchMs = 6_500L
        private const val minimumBatchChars = 24
        private const val minimumContinuationChars = 14
        private const val maxUnbrokenChars = 120
        private const val gapMs = 850L
        // A period followed by another character could still be part of a word or a number.
        private val sentenceBoundary = Regex("""(?:[。！？]+|[.!?]+[”"’')]*(?=\s)|[!?]+$)""")
        private val abbreviation = Regex("""\b(?:[a-z]|mr|mrs|ms|dr|prof|st|sr|jr|vs|e\.g|i\.e)$""", RegexOption.IGNORE_CASE)
        private val clauseBoundary = Regex("""(?:[,;:](?=\s)|[，；：、])""")
        private val continuationAtEnd = Regex(
            """(?:^|\s)(?:a|an|the|and|or|but|to|of|in|on|at|by|for|from|with|as|than|that|because|if|is|are|was|were|will|would|can|could|has|have|had)$""",
            RegexOption.IGNORE_CASE,
        )
    }
}
