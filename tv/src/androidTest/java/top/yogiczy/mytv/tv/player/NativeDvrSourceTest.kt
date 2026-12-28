package top.yogiczy.mytv.tv.player

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import top.yogiczy.mytv.core.data.entities.channel.*
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.main.components.PlaybackStatus
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer

/** Supply a live, clocked DVR URL with at least 35 minutes of history. Never store it in user preferences. */
@RunWith(AndroidJUnit4::class)
class NativeDvrSourceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) {
        val task = java.util.concurrent.FutureTask { block() }
        instrumentation.runOnMainSync(task)
        task.get()
    }

    @Test fun optionalNativeDvrSeeksWithoutReopening() {
        val url = InstrumentationRegistry.getArguments().getString("dvrLiveUrl")
        assumeTrue(!url.isNullOrBlank())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val channel = Channel(name = "DVR", groupName = "DVR",
            lineList = ChannelLineList(listOf(ChannelLine(requireNotNull(url)))))
        val groups = ChannelGroupList(listOf(ChannelGroup("DVR", ChannelList(listOf(channel)))))
        lateinit var media: Media3VideoPlayer
        lateinit var player: VideoPlayerState
        lateinit var state: MainContentState
        lateinit var settings: SettingsViewModel
        val sourceField = Media3VideoPlayer::class.java.getDeclaredField("statsSource").apply { isAccessible = true }
        fun report(message: String) = instrumentation.sendStatus(0, android.os.Bundle().apply {
            putString("stream", message + "\n")
        })
        fun awaitPosition(stage: String, target: Long? = null) {
            var first = 0L
            var last = 0L
            var error: String? = null
            repeat(160) {
                Thread.sleep(200)
                main {
                    error = player.error
                    if (player.isPlaying && player.tracksReady) last = player.currentPosition
                }
                assertNull(stage, error)
                val delta = last - (target ?: System.currentTimeMillis())
                if (delta in (if (target == null) -90_000L..3_000L else -10_000L..25_000L)) {
                    if (first == 0L) first = last
                    if (last - first >= 2500) {
                        report("DVR $stage deltaMs=$delta advancedMs=${last - first}")
                        return
                    }
                }
            }
            fail("$stage timed out, position=$last target=$target")
        }
        var firstFrame = false
        val texture = SurfaceTexture(false)
        val surface = Surface(texture)
        val started = System.currentTimeMillis()
        val prefs = SP.getInstance(instrumentation.context)
        try {
            main {
                prefs.edit().clear().commit()
                SP.init(instrumentation.context)
                settings = SettingsViewModel()
                media = Media3VideoPlayer(instrumentation.targetContext, scope)
                player = VideoPlayerState(media)
                player.initialize()
                val field = Media3VideoPlayer::class.java.getDeclaredField("videoPlayer").apply { isAccessible = true }
                (field.get(media) as ExoPlayer).apply {
                    addListener(object : androidx.media3.common.Player.Listener {
                        override fun onRenderedFirstFrame() { firstFrame = true }
                    })
                    setVideoSurface(surface)
                }
                media.setVolume(0f)
                state = MainContentState(scope, player, { groups }, settingsViewModel = settings, playOnInit = false)
                state.changeCurrentChannel(channel, 0)
            }
            awaitPosition("live")
            val now = System.currentTimeMillis()
            val target = now - 1_800_000
            val programme = EpgProgramme(target, target + 600_000, "DVR programme")
            lateinit var source: Any
            main {
                source = requireNotNull(sourceField.get(media))
                val window = requireNotNull(media.dvrWindow)
                report("DVR windowSeconds=${window.seconds} lagMs=${now-window.endAt}")
                assertTrue(firstFrame)
                val cached = requireNotNull(LinePlaybackCache.shared.records.value[player.activeLineKey])
                assertTrue(cached.at >= started)
                assertTrue(requireNotNull(cached.dvrSeconds) >= 2100)
                report("DVR cachedSeconds=${cached.dvrSeconds} firstFrame=$firstFrame")
                assertTrue(ChannelPlayback.isNative(state.currentPlaybackLine))
                settings.videoPlayerAutoDvr = false
                assertFalse(ChannelPlayback.isNative(state.currentPlaybackLine))
                settings.videoPlayerAutoDvr = true
                state.changeCurrentChannel(channel, 0, programme)
                assertEquals(PlaybackStatus.REPLAY, state.playbackStatus)
            }
            awaitPosition("replay", target)
            main {
                assertSame(source, sourceField.get(media))
                state.changeCurrentChannel(channel, 0)
                assertNull(state.playbackStatus)
            }
            awaitPosition("return")
            main {
                state.seekTo(target + 300_000, programme, true)
                assertEquals(PlaybackStatus.TIMESHIFT, state.playbackStatus)
            }
            awaitPosition("timeshift", target + 300_000)
            main {
                assertSame(source, sourceField.get(media))
                val explicit = channel.copy(lineList = ChannelLineList(listOf(
                    channel.lineList.first().copy(catchup = "native", catchupWindowSeconds = 3600))))
                settings.videoPlayerAutoDvr = false
                state.changeCurrentChannel(explicit, 0, programme, forceReload = true)
            }
            awaitPosition("explicit-cold", target)
            main {
                assertEquals(3600L, state.currentPlaybackLine.catchupWindowSeconds)
                source = requireNotNull(sourceField.get(media))
                state.changeCurrentChannel(state.currentChannel, 0)
            }
            awaitPosition("explicit-return")
            main { assertSame(source, sourceField.get(media)) }
        } finally {
            main {
                scope.cancel()
                try {
                    player.stop()
                    player.release()
                } finally {
                    surface.release()
                    texture.release()
                }
                prefs.edit().clear().commit()
                SP.init(instrumentation.targetContext)
            }
        }
    }
}
