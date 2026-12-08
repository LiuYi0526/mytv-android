package top.yogiczy.mytv.core.data.repositories.epg

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import top.yogiczy.mytv.core.data.entities.epg.Epg
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeList
import java.io.InputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone

/** Streaming XMLTV reader. Tag readers always consume their complete element. */
internal class XmltvParser(
    private val parser: XmlPullParser,
    private val normalizeName: (String) -> String = { it },
) {
    private data class ChannelItem(val id: String, val names: List<String>, val icon: String?)
    private data class ProgrammeItem(
        val channel: String, val start: Long, val stop: Long?, val title: String,
        val description: String?,
    )

    private class Schedule {
        val programmes = mutableListOf<ProgrammeItem>()
        var needsSort = false
            private set

        fun add(programme: ProgrammeItem) {
            if (programme.start < (programmes.lastOrNull()?.start ?: Long.MIN_VALUE)) needsSort = true
            programmes.add(programme)
        }
    }

    internal data class Timing(
        val scanNanos: Long,
        val textNanos: Long,
        val timestampNanos: Long,
        val buildNanos: Long,
        val channelsNeedingSort: Int,
        val channelsWithProgrammes: Int,
    )

    private class Measurements {
        var textNanos = 0L
        var timestampNanos = 0L
    }

    private val timestamps = TimestampParser()

    fun parse(input: InputStream, onTiming: ((Timing) -> Unit)? = null): EpgList {
        val measurements = onTiming?.let { Measurements() }
        val startedAt = if (measurements != null) System.nanoTime() else 0L
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        // Let the XML parser detect the declaration/BOM instead of forcing UTF-8.
        parser.setInput(input, null)
        parser.nextTag()
        if (parser.name != "tv") throw XmlPullParserException("Expected XMLTV <tv> root")
        val rootDepth = parser.depth
        val channels = linkedMapOf<String, ChannelItem>()
        val programmes = linkedMapOf<String, Schedule>()

        while (true) {
            nextInElement()
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == rootDepth) break
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "channel" -> readChannel(measurements)?.let { channels[it.id] = it }
                "programme" -> readProgramme(measurements)?.let { programmes.getOrPut(it.channel, ::Schedule).add(it) }
                else -> skipElement()
            }
        }
        // Validate the rest of the document (including a truncated root/trailing garbage).
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> throw XmlPullParserException("Multiple XML root elements")
                XmlPullParser.TEXT -> if (parser.text.isNotBlank()) throw XmlPullParserException("Text after XMLTV root")
            }
        }

        val buildStartedAt = if (measurements != null) System.nanoTime() else 0L
        programmes.keys.forEach { id -> channels.getOrPut(id) { ChannelItem(id, emptyList(), null) } }
        val guide = EpgList(channels.values.map { channel ->
            val channelSchedule = programmes[channel.id]
            if (channelSchedule?.needsSort == true) channelSchedule.programmes.sortBy { it.start }
            val sorted = channelSchedule?.programmes.orEmpty()
            val schedule = sorted.mapIndexedNotNull { index, programme ->
                val stop = programme.stop ?: sorted.getOrNull(index + 1)?.start ?: return@mapIndexedNotNull null
                if (stop <= programme.start) return@mapIndexedNotNull null
                EpgProgramme(programme.start, stop, programme.title, programme.description)
            }.distinct()
            Epg(
                channelId = channel.id,
                channelList = (listOf(channel.id) + channel.names.flatMap { listOf(it, normalizeName(it)) })
                    .map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
                logo = channel.icon,
                programmeList = EpgProgrammeList(schedule),
            )
        })
        if (measurements != null) {
            val buildNanos = System.nanoTime() - buildStartedAt
            onTiming(Timing(
                scanNanos = buildStartedAt - startedAt - measurements.textNanos - measurements.timestampNanos,
                textNanos = measurements.textNanos,
                timestampNanos = measurements.timestampNanos,
                buildNanos = buildNanos,
                channelsNeedingSort = programmes.count { it.value.needsSort },
                channelsWithProgrammes = programmes.size,
            ))
        }
        return guide
    }

    private fun readChannel(measurements: Measurements?): ChannelItem? {
        val id = parser.getAttributeValue(null, "id")?.trim().orEmpty()
        val names = mutableListOf<String>()
        var icon: String? = null
        val depth = parser.depth
        while (true) {
            nextInElement()
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == depth) break
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "display-name" -> readText(measurements).takeIf { it.isNotBlank() }?.let { names.add(it) }
                "icon" -> {
                    icon = parser.getAttributeValue(null, "src")?.trim()?.takeIf { it.isNotEmpty() } ?: icon
                    skipElement()
                }
                else -> skipElement()
            }
        }
        return id.takeIf { it.isNotEmpty() }?.let { ChannelItem(it, names, icon) }
    }

    private fun readProgramme(measurements: Measurements?): ProgrammeItem? {
        val channel = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
        val rawStart = parser.getAttributeValue(null, "start")
        val rawStop = parser.getAttributeValue(null, "stop")?.trim()?.takeIf { it.isNotEmpty() }
        val startedAt = if (measurements != null) System.nanoTime() else 0L
        val start = timestamps.parse(rawStart)
        val stop = timestamps.parse(rawStop)
        if (measurements != null) measurements.timestampNanos += System.nanoTime() - startedAt
        var title: String? = null
        var description: String? = null
        val depth = parser.depth
        while (true) {
            nextInElement()
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == depth) break
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "title" -> {
                    val text = readText(measurements)
                    if (title == null && text.isNotBlank()) title = text
                }
                "desc" -> {
                    val text = readText(measurements)
                    if (description == null && text.isNotBlank()) description = text
                }
                else -> skipElement()
            }
        }
        if (channel.isEmpty() || start == null || title == null) return null
        if (rawStop != null && (stop == null || stop <= start)) return null
        return ProgrammeItem(channel, start, stop, title, description?.takeUnless { it == title })
    }

    private fun readText(measurements: Measurements?): String {
        val startedAt = if (measurements != null) System.nanoTime() else 0L
        val depth = parser.depth
        val text = StringBuilder()
        while (true) {
            nextInElement()
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == depth) break
            if (parser.eventType == XmlPullParser.TEXT) text.append(parser.text)
        }
        val result = text.toString().trim()
        if (measurements != null) measurements.textNanos += System.nanoTime() - startedAt
        return result
    }

    private fun skipElement() {
        val depth = parser.depth
        while (true) {
            nextInElement()
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == depth) break
        }
    }

    private fun nextInElement(): Int {
        val event = parser.next()
        if (event == XmlPullParser.END_DOCUMENT) throw XmlPullParserException("Unexpected end of XMLTV element")
        return event
    }

    internal class TimestampParser {
        // Each XML reader owns its formatters. SimpleDateFormat is mutable.
        private val formatters = HashMap<Pair<Int, String>, SimpleDateFormat>()
        private val parsedTimes = object : LinkedHashMap<String, Long>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
                size > MAX_PARSED_TIMES
        }

        fun parse(value: String?): Long? {
            val text = value?.trim() ?: return null
            return parsedTimes[text] ?: (parseUtcPlusEight(text) ?: parseUncached(text))?.also { parsedTimes[text] = it }
        }

        private fun parseUtcPlusEight(text: String): Long? {
            if (text.length != 20 || text[14] != ' ' || !text.regionMatches(15, "+0800", 0, 5)) return null
            val year = text.decimalAt(0, 4)
            // Match the legacy formatter's calendar outside the modern Gregorian period.
            if (year < 1583) return null
            val month = text.decimalAt(4, 2)
            val day = text.decimalAt(6, 2)
            val hour = text.decimalAt(8, 2)
            val minute = text.decimalAt(10, 2)
            val second = text.decimalAt(12, 2)
            if (month < 0 || day < 0 || hour < 0 || minute < 0 || second < 0) return null
            return try {
                LocalDateTime.of(year, month, day, hour, minute, second).toEpochSecond(UTC_PLUS_EIGHT) * 1_000
            } catch (_: DateTimeException) {
                null
            }
        }

        private fun String.decimalAt(start: Int, length: Int): Int {
            var value = 0
            for (index in start until start + length) {
                val digit = this[index] - '0'
                if (digit !in 0..9) return -1
                value = value * 10 + digit
            }
            return value
        }

        private fun parseUncached(text: String): Long? {
            val match = timestamp.matchEntire(text) ?: return null
            val digits = match.groupValues[1]
            val zone = match.groupValues[2].takeIf { it.startsWith('+') || it.startsWith('-') }.orEmpty()
            val key = digits.length to zone
            val formatter = formatters[key] ?: createFormatter(digits.length, zone)?.also {
                if (formatters.size < 32) formatters[key] = it
            } ?: return null
            val position = ParsePosition(0)
            return formatter.parse(digits, position)?.takeIf { position.index == digits.length }?.time
        }

        private fun createFormatter(length: Int, zone: String): SimpleDateFormat? {
            val timeZone = if (zone.isNotEmpty()) {
                val offset = zone.substring(1).replace(":", "")
                val hours = offset.take(2).toInt()
                val minutes = offset.takeLast(2).toInt()
                if (hours > 23 || minutes > 59) return null
                SimpleTimeZone((hours * 60 + minutes) * 60_000 * if (zone[0] == '-') -1 else 1, "XMLTV")
            } else TimeZone.getTimeZone("UTC")
            return SimpleDateFormat(DATE_PATTERN.take(length), Locale.ROOT).apply {
                isLenient = false
                this.timeZone = timeZone
            }
        }

        private companion object {
            val timestamp = Regex("^(\\d{4}(?:\\d{2}){0,5})(?:\\s*(Z|UTC|GMT|[+-]\\d{2}:?\\d{2}))?$", RegexOption.IGNORE_CASE)
            const val DATE_PATTERN = "yyyyMMddHHmmss"
            const val MAX_PARSED_TIMES = 4_096
            val UTC_PLUS_EIGHT: ZoneOffset = ZoneOffset.ofHours(8)
        }
    }
}
