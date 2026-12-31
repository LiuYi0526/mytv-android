package top.yogiczy.mytv.tv.link

import android.media.AudioManager
import android.view.KeyEvent
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState

/** Only the foreground player binds this endpoint. Never inject system input. */
internal class TvRemote {
    var player: RemotePlayer? = null

    fun reply(request: JSONObject): JSONObject {
        val poll = request.optString("op") == "ping"
        val reply = JSONObject()
        val active = player?.takeIf { it.active() }
        val status = when {
            active == null -> if (poll) "ok" else "idle"
            poll -> "ok"
            else -> runCatching { active.execute(request) }.getOrDefault("unsupported")
        }
        if (active != null && (poll || status == "ok")) {
            reply.put("player", active.snapshot())
        }
        return reply.put("status", status)
    }
}

private val playbackKeys = mapOf(
    "up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN,
    "left" to KeyEvent.KEYCODE_DPAD_LEFT, "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
    "ok" to KeyEvent.KEYCODE_DPAD_CENTER, "back" to KeyEvent.KEYCODE_BACK,
    "menu" to KeyEvent.KEYCODE_MENU,
)

internal class RemotePlayer(
    private val view: View,
    private val state: MainContentState,
    private val video: VideoPlayerState,
    val active: () -> Boolean,
    private val liveAt: (Long) -> EpgProgramme?,
    private val hasChannels: () -> Boolean,
) {
    private val audio = view.context.getSystemService(AudioManager::class.java)
    private val music = AudioManager.STREAM_MUSIC

    // Reject stale selections if the local viewer switches channels or the tracks change.
    private fun revision() = listOf(System.identityHashCode(state.currentChannel),
        state.currentChannelLineIdx, video.metadata.audioTracks, state.currentPlaybackEpgProgramme?.startAt).hashCode()

    private fun remoteTimeline(live: EpgProgramme?, now: Long) =
        state.playbackTimeline(live, now).let { timeline ->
            if (state.currentPlaybackEpgProgramme == null && state.currentChannelLineIdx in state.currentChannel.lineList.indices)
                timeline.forRemoteLive(live, state.currentPlaybackLine, now)
            else timeline
        }

    fun snapshot() = JSONObject().apply {
        val channel = state.currentChannel
        put("revision", revision())
        put("channel", channel.name.take(120))
        put("mode", state.playbackStatus?.label ?: "直播")
        put("playing", video.playRequested)
        put("state", when {
            video.error != null -> "播放失败"
            video.isBuffering -> "缓冲中"
            video.isPlaying -> "播放中"
            video.playRequested -> "准备中"
            else -> "已暂停"
        })
        put("line", state.currentChannelLineIdx)
        put("lines", JSONArray(channel.lineList.take(100).mapIndexed { i, line ->
            line.name?.take(48)?.takeUnless { it.isBlank() || "://" in it } ?: "线路 ${i + 1}"
        }))
        val tracks = video.metadata.audioTracks.take(64)
        put("audio", tracks.indexOfFirst { it.isSelected == true })
        put("tracks", JSONArray(tracks.mapIndexed { i, track ->
            track.shortLabel.take(60).ifBlank { "音轨 ${i + 1}" }
        }))
        if (audio != null && !audio.isVolumeFixed) {
            put("volume", audio.getStreamVolume(music))
            put("maxVolume", audio.getStreamMaxVolume(music))
            put("muted", audio.isStreamMute(music))
        }
        val now = System.currentTimeMillis()
        val live = liveAt(now)
        val timeline = remoteTimeline(live, now)
        val (start, end) = timeline.range
        if (end > start) {
            put("start", start)
            put("end", end)
            put("absolute", timeline.absolute)
            put("position", timeline.position.coerceIn(start, end))
            val window = timeline.seekWindow(now)
            put("min", window?.first)
            put("max", window?.last)
            put("seekable", window != null)
        }
        put("programme", (state.currentPlaybackEpgProgramme ?: live)?.title?.take(160))
    }

    fun execute(request: JSONObject): String {
        val command = request.optString("action")
        playbackKeys[command]?.let { code ->
            if (!view.hasWindowFocus()) return "idle"
            val event = KeyEvent(KeyEvent.ACTION_DOWN, code)
            view.rootView.dispatchKeyEvent(event)
            view.rootView.dispatchKeyEvent(KeyEvent.changeAction(event, KeyEvent.ACTION_UP))
            return "ok"
        }
        val index = request.optInt("value", -1)
        if (request.optInt("revision") != revision()) return "stale"
        when (command) {
            "live" -> state.changeCurrentChannel(state.currentChannel, state.currentChannelLineIdx)
            "seek" -> {
                val now = System.currentTimeMillis()
                val live = liveAt(now)
                val timeline = remoteTimeline(live, now)
                val target = timeline.remoteSeek(request.optLong("value", -1), now) ?: return "stale"
                state.seekTo(target, live, timeline.absolute)
            }
            "play" -> video.play()
            "pause" -> video.pause()
            "previous", "next" -> {
                if (!hasChannels()) return "unsupported"
                if (command == "previous") state.changeCurrentChannelToPrev() else state.changeCurrentChannelToNext()
            }
            "volume", "mute" -> {
                if (audio == null || audio.isVolumeFixed) return "unsupported"
                if (command == "mute") audio.adjustStreamVolume(music, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                else audio.setStreamVolume(music, index.coerceIn(0, audio.getStreamMaxVolume(music)), 0)
            }
            "line" -> {
                if (index !in state.currentChannel.lineList.indices) return "stale"
                state.changeCurrentChannel(state.currentChannel, index, state.currentPlaybackEpgProgramme)
                if (state.currentChannelLineIdx != index) return "unsupported"
            }
            "audio" -> state.selectAudioTrack(video.metadata.audioTracks.getOrNull(index) ?: return "stale")
            else -> return "unsupported"
        }
        return "ok"
    }
}
