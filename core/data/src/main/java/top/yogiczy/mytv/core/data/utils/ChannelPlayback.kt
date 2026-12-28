package top.yogiczy.mytv.core.data.utils

import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.NativeDvrWindow
import top.yogiczy.mytv.core.data.media.PlaybackRange
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** YYKM-compatible catchup rules, shared by the EPG and player. Times are milliseconds. */
object ChannelPlayback {
    private data class Options(val type: String, val source: String)
    // Android's ICU regex engine requires the literal closing brace to be escaped too.
    private val placeholder = Regex("""\$?\{([^}]+)\}""")
    private val automaticSource = "?playseek=\${(b)yyyyMMddHHmmss}-\${(e)yyyyMMddHHmmss}"

    fun isNative(line: ChannelLine) = line.catchup.equals("native", ignoreCase = true)

    fun mayDetectDvr(line: ChannelLine): Boolean =
        line.catchup.isNullOrBlank() && line.catchupSource.isNullOrBlank() &&
            line.timeshiftSource.isNullOrBlank() && line.catchupWindowSeconds != 0L && !isSupported(line)

    /** Project runtime capability onto a line without changing the playlist or its stored selection. */
    fun withDvr(
        line: ChannelLine, auto: Boolean, window: NativeDvrWindow? = null,
        cachedSeconds: Long? = null, inspected: Boolean = false,
    ): ChannelLine {
        val explicit = isNative(line)
        if (line.catchupWindowSeconds == 0L || !explicit && (!auto || !mayDetectDvr(line))) return line
        val seconds = window?.seconds ?: cachedSeconds.takeUnless { inspected }
        if (seconds == null && !inspected) return line
        val minimumSeconds = if (explicit) 1L else 300L
        if (seconds == null || seconds < minimumSeconds) {
            return if (explicit) line.copy(catchupWindowSeconds = 0) else line
        }
        return line.copy(catchup = "native", dvrWindow = window,
            catchupWindowSeconds = minOf(line.catchupWindowSeconds ?: seconds, seconds))
    }

    private fun options(line: ChannelLine, timeshift: Boolean = false): Options? {
        if (line.catchupWindowSeconds == 0L) return null
        if (isNative(line)) return Options("native", line.playableUrl)
        val type = line.catchup?.trim()?.lowercase(Locale.ROOT)
        val source = line.catchupSource?.trim()
        // Explicitly disabled/unsupported rules must not advertise a non-working replay button.
        if (type != null && type !in setOf("default", "append", "")) return null
        if (timeshift) line.timeshiftSource?.trim()?.takeIf { it.isNotEmpty() }?.let {
            val mode = when {
                it.startsWith("?") || it.startsWith("&") -> "append"
                it.contains("://") -> "default"
                else -> type?.ifEmpty { null } ?: "append"
            }
            return Options(mode, it)
        }
        if (!type.isNullOrEmpty() && !source.isNullOrEmpty()) return Options(type, source)
        return if (listOf("pltv", "tvod").any { line.playableUrl.contains(it, true) }) {
            Options("append", automaticSource)
        } else null
    }

    fun isSupported(line: ChannelLine): Boolean = options(line) != null
    fun supportsTimeshift(line: ChannelLine): Boolean = options(line, timeshift = true) != null

    // Leave room for whole-second URL timestamps, request latency and the sliding server window.
    fun earliestSeek(line: ChannelLine, now: Long): Long? =
        line.catchupWindowSeconds?.takeIf { it > 0 }?.let {
            val window = it * 1000L
            maxOf(now - window, line.dvrWindow?.startAt ?: Long.MIN_VALUE) + minOf(5_000L, window / 10)
        }

    enum class Availability { NONE, PARTIAL, FULL }

    fun availability(line: ChannelLine?, start: Long, end: Long, now: Long): Availability {
        if (line == null || end <= start || start >= now) return Availability.NONE
        if (line.dvrWindow?.let { start >= it.endAt } == true) return Availability.NONE
        if (end <= now && !isSupported(line) || end > now && !supportsTimeshift(line)) return Availability.NONE
        val earliest = earliestSeek(line, now) ?: return Availability.FULL
        return when {
            end <= earliest -> Availability.NONE
            start < earliest -> Availability.PARTIAL
            else -> Availability.FULL
        }
    }

    data class ReloadRequest(val line: ChannelLine, val range: PlaybackRange)

    /** Finished programmes have a finite archive. An in-progress programme can only run up to now. */
    fun reloadRequest(
        originalLine: ChannelLine,
        programme: PlaybackRange,
        targetAt: Long,
        now: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        continuous: Boolean = false,
        hasProgrammeEnd: Boolean = true,
        fromLive: Boolean = false,
    ): ReloadRequest? {
        if (now < programme.startAt) return null
        val earliest = earliestSeek(originalLine, now) ?: programme.startAt
        val target = targetAt.coerceAtLeast(earliest).coerceIn(programme.startAt, if (continuous) now else minOf(programme.endAt, now))
        if (hasProgrammeEnd && targetAt < programme.endAt && target >= programme.endAt) return null
        if ((!continuous && target >= programme.endAt) || target >= now) return null
        // A continuous seek may already be beyond the supplied programme.
        val requestEnd = if (hasProgrammeEnd && target < programme.endAt) minOf(programme.endAt, now) else now
        val url = playbackUrl(originalLine, target, requestEnd, now, timeZone,
            timeshift = fromLive || !hasProgrammeEnd || programme.endAt > now || target >= programme.endAt) ?: return null
        return ReloadRequest(originalLine.resolveHttpOptions().copy(url = url), PlaybackRange(programme.startAt, programme.endAt, target, continuous))
    }

    /** Returns null on malformed templates, without changing the live line or its DRM/UA. */
    fun playbackUrl(
        line: ChannelLine,
        startAt: Long,
        endAt: Long,
        now: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        timeshift: Boolean = false,
    ): String? = runCatching {
        require(endAt > startAt)
        val options = options(line, timeshift) ?: return null
        if (options.type == "native") return line.playableUrl
        val source = placeholder.replace(options.source) { match ->
            expandTime(match.groupValues[1], startAt, endAt, now, timeZone) ?: match.value
        }
        require(!placeholder.containsMatchIn(source))
        var result = when (options.type) {
            "default" -> source
            "append" -> appendQuery(line.playableUrl, source)
            else -> return null
        }
        if (line.pltv2tvod) result = result.replace("PLTV", "TVOD", ignoreCase = true)
        require(URI(result).isAbsolute && !placeholder.containsMatchIn(result))
        result
    }.getOrNull()

    private fun expandTime(
        token: String, startAt: Long, endAt: Long, now: Long, localZone: TimeZone,
    ): String? {
        val parts = token.removePrefix("(").split(':', ')', '|')
        val selector = parts[0]
        val time = when (selector) {
            "b", "start", "utc" -> startAt
            "e", "end", "utcend" -> endAt
            "now", "lutc" -> now
            "duration" -> endAt - startAt
            else -> return null
        }
        val format = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: when (selector) {
            "b", "e" -> "timestamp"
            "duration" -> "duration"
            else -> "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        }
        when (format.lowercase(Locale.ROOT)) {
            "timestamp", "13" -> return time.toString()
            "timestampseconds", "10", "duration" -> return (time / 1000).toString()
        }
        val zoneId = if (selector in setOf("utc", "utcend", "lutc")) "UTC" else parts.getOrNull(2)
        val zone = zoneId?.let {
            require(it.equals("utc", true) || it in TimeZone.getAvailableIDs())
            TimeZone.getTimeZone(it)
        } ?: localZone
        // YYKM also accepts Y/m/d/H/M/S shorthand alongside Java date patterns.
        val pattern = if (listOf("yyyy", "MM", "dd", "HH", "mm", "ss").any { it in format }) format
        else buildString {
            format.forEach { append(when (it) {
                'Y' -> "yyyy"; 'm' -> "MM"; 'd' -> "dd"
                'H' -> "HH"; 'M' -> "mm"; 'S' -> "ss"
                else -> it.toString()
            }) }
        }
        return SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = zone }.format(Date(time))
    }

    private fun appendQuery(url: String, source: String): String {
        // Decode then encode each value once, preserving signed live URL parameters and fragments.
        val query = source.removePrefix("?").removePrefix("&").substringBefore('#')
        val parameters = query.split('&').filter { it.isNotEmpty() }.distinctBy { it.substringBefore('=') }
            .joinToString("&") { part ->
                fun encode(value: String) = URLEncoder.encode(URLDecoder.decode(value, "UTF-8"), "UTF-8")
                    .replace("+", "%20").replace("%7E", "~").replace("*", "%2A")
                encode(part.substringBefore('=')) + "=" + encode(part.substringAfter('=', ""))
            }
        if (parameters.isEmpty()) return url
        val base = url.substringBefore('#')
        val fragment = if ('#' in url) "#${url.substringAfter('#')}" else ""
        val separator = when {
            '?' !in base -> "?"
            base.endsWith('?') || base.endsWith('&') -> ""
            else -> "&"
        }
        return base + separator + parameters + fragment
    }
}
