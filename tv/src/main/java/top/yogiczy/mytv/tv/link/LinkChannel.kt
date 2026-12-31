package top.yogiczy.mytv.tv.link

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.media.PlaybackRange
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList

internal class Tune(val channel: Channel, val line: Int?, val temporary: Boolean, val programme: EpgProgramme? = null)

internal fun Channel.request(index: Int?) = JSONObject().apply {
    put("op", "live")
    put("name", name)
    put("group", groupName)
    put("epg", epgId)
    val line = lineList.getOrNull(index ?: 0)
    put("source", line?.displayUrl?.toByteArray()?.digest())
}

internal fun JSONObject.match(channels: List<Channel>): Tune? {
    val name = getString("name")
    val id = optString("epg")
    val group = optString("group")
    val hash = optString("source")
    val candidates = channels.filter { it.name == name && it.lineList.isNotEmpty() &&
        (it.epgId.isBlank() || id.isBlank() || it.epgId == id) }
    val grouped = candidates.filter { it.groupName == group }.ifEmpty { candidates }
    val exact = grouped.mapNotNull { ch ->
        val index = ch.lineList.indexOfFirst { it.displayUrl.toByteArray().digest() == hash }
        if (index < 0) null else Tune(ch, index, false)
    }
    if (exact.isNotEmpty()) return exact.first()
    val unique = grouped.singleOrNull() ?: return null
    if (unique.groupName != group && (id.isBlank() || id != unique.epgId)) return null
    return Tune(unique, null, false)
}

// Only the live URL and basic playback headers may travel. Never transfer a playlist,
// arbitrary headers, local file paths, embedded browser actions or license data.
internal fun Channel.temporaryRequest(index: Int?): JSONObject? {
    val line = lineList.getOrNull(index ?: 0)?.resolveHttpOptions() ?: return null
    if (!line.licenseType.isNullOrBlank() || !line.licenseKey.isNullOrBlank() ||
        !line.sampleAesKey.isNullOrBlank()) return null
    return request(index).apply {
        put("op", "temporary")
        put("url", line.displayUrl)
        put("ua", line.httpUserAgent)
        put("referer", line.httpReferrer)
        put("origin", line.httpOrigin)
    }.takeIf { it.temporaryTune() != null }
}

internal fun JSONObject.temporaryTune(): Tune? {
    val url = optString("url")
    val parsed = url.toHttpUrlOrNull() ?: return null
    if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty() || '|' in url ||
        parsed.host == "localhost" || parsed.host.startsWith("127.") ||
        parsed.host in listOf("::1", "::", "0.0.0.0") || parsed.host.startsWith("169.254.")) return null
    if (listOf("name", "ua", "origin", "referer", "url").any { key ->
            optString(key).any { it.isISOControl() }
        }) return null
    val name = optString("name").take(120).ifBlank { return null }
    fun header(key: String) = optString(key).takeIf { it.isNotBlank() && it.length <= 2048 }
    val line = ChannelLine(parsed.toString(), httpUserAgent = header("ua"),
        httpReferrer = header("referer"), httpOrigin = header("origin"))
    return Tune(Channel(name = name, lineList = ChannelLineList(listOf(line))), 0, true)
}

// Replay is a distinct operation so a legacy TV cannot silently start live playback.
internal fun Channel.replayRequest(index: Int?, programme: EpgProgramme) = request(index)
    .put("op", "replay").put("start", programme.startAt).put("end", programme.endAt)
    .put("title", programme.title.take(160))

internal fun Tune.forReplay(
    request: JSONObject, now: Long, resolve: (ChannelLine) -> ChannelLine,
): Tune? {
    return resolveReplay(request.optLong("start"), request.optLong("end"), request.optString("title"), now, resolve)
}

internal fun Tune.resolveReplay(
    start: Long, end: Long, title: String, now: Long, resolve: (ChannelLine) -> ChannelLine,
): Tune? {
    if (temporary || start <= 0 || start >= now || end <= start || end - start > 7 * 86400000L) return null
    val programme = EpgProgramme(start, end, title.take(160))
    val candidates = (listOfNotNull(line) + channel.lineList.indices).distinct()
    val playable = candidates.firstOrNull { i ->
        val target = resolve(channel.lineList[i])
        ChannelPlayback.reloadRequest(target, PlaybackRange(start, end), start, now, continuous = true) != null
    } ?: return null
    return Tune(channel, playable, false, programme)
}
