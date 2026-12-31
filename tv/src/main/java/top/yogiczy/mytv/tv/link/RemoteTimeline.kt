package top.yogiczy.mytv.tv.link

import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.utils.ChannelPlayback

// A live playlist without timestamps can report a short, relative segment window.
// Offer the programme clock only if the receiver can reload this line by wall time.
internal fun PlaybackControllerTimeline.forRemoteLive(
    live: EpgProgramme?, line: ChannelLine, now: Long,
): PlaybackControllerTimeline {
    if (absolute || live == null || now !in live.startAt until live.endAt ||
        !ChannelPlayback.supportsTimeshift(line)) return this
    return PlaybackControllerTimeline.resolve(
        position = position, duration = 0L, nativeAbsolute = false, replay = null,
        live = live, supportsReplay = true, now = now, earliestSeek = ChannelPlayback.earliestSeek(line, now),
    )
}

/** The TV owns the clock. Recheck the available window when the phone releases the slider. */
internal fun PlaybackControllerTimeline.seekWindow(now: Long): LongRange? {
    if (!seekEnabled) return null
    val minimum = maxOf(range.first, earliestSeek ?: range.first)
    val maximum = if (absolute) minOf(now, range.second) else range.second
    return (minimum..maximum).takeIf { minimum < maximum }
}

internal fun PlaybackControllerTimeline.remoteSeek(target: Long, now: Long): Long? {
    if (target !in range.first..range.second) return null
    return seekWindow(now)?.let { target.coerceIn(it) }
}

internal data class RemoteArchive(val index: Int, val availability: ChannelPlayback.Availability)

// The sender's default live line may not have an archive. A named TV line can be
// in a different position in the phone's playlist. The receiver still verifies the request.
internal fun Channel.remoteArchive(
    programme: EpgProgramme, now: Long, tvLineName: String?, preferredIndex: Int? = null,
): RemoteArchive? {
    if (programme.endAt > now) return null
    val current = tvLineName?.takeIf { it.isNotBlank() }?.let { name ->
        lineList.indexOfFirst { it.name == name }.takeIf { it >= 0 }
    }
    var partial: RemoteArchive? = null
    for (index in (listOfNotNull(current, preferredIndex) + lineList.indices).distinct()) {
        val status = ChannelPlayback.availability(lineList.getOrNull(index), programme.startAt, programme.endAt, now)
        when (status) {
            ChannelPlayback.Availability.FULL -> return RemoteArchive(index, status)
            ChannelPlayback.Availability.PARTIAL -> if (partial == null) partial = RemoteArchive(index, status)
            ChannelPlayback.Availability.NONE -> Unit
        }
    }
    return partial
}
