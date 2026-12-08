package top.yogiczy.mytv.tv.player

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.translatedSubtitleCues
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@OptIn(UnstableApi::class)
class SubtitlePrefetchPlaybackTest {
    @get:Rule val compose = createComposeRule()

    @Test fun requestsTranslationBeforeCueAndShowsItOnSchedule() =
        checkPlayback(holdResponseUntilCue = false)

    @Test fun slowTranslationShowsOriginalAndUsesTheSameRequest() =
        checkPlayback(holdResponseUntilCue = true)

    private fun checkPlayback(holdResponseUntilCue: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val audio = File.createTempFile("subtitle-clock-", ".wav", context.cacheDir)
        val subtitle = File.createTempFile("subtitle-preview-", ".vtt", context.cacheDir)
        writeSilence(audio)
        subtitle.writeText("WEBVTT\n\n00:00:01.000 --> 00:00:06.000\nGood evening.\n")
        val mediaSourceFactory = DefaultMediaSourceFactory(context)
        val factory = object : MediaSource.Factory by mediaSourceFactory {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource =
                mediaSourceFactory.createMediaSource(mediaItem.buildUpon().setSubtitleConfigurations(listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subtitle))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("zh")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                )).build())
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val requestAt = AtomicLong()
        val cueAt = AtomicLong()
        val releaseResponse = CountDownLatch(if (holdResponseUntilCue) 1 else 0)
        val cues = mutableStateOf<List<Cue>>(emptyList())
        lateinit var player: Media3VideoPlayer
        var initialized = false
        try {
            MockWebServer().use { server ->
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        requestAt.compareAndSet(0, SystemClock.elapsedRealtime())
                        // Let the original cue appear before delivering the slow response.
                        releaseResponse.await(3, TimeUnit.SECONDS)
                        return MockResponse().setBody("""{"choices":[{"message":{"content":"晚上好。"}}]}""")
                    }
                }
                val config = SubtitleTranslationConfig(server.url("/v1").toString(), "test-key", "test-model")
                instrumentation.runOnMainSync {
                    player = Media3VideoPlayer(context, scope, factory)
                    player.initialize()
                    initialized = true
                    player.setVolume(0f)
                }
                compose.setContent {
                    DisposableEffect(player) {
                        val unsubscribe = player.onCues {
                            if (it.any { cue -> cue.text?.toString() == "Good evening." }) {
                                cueAt.compareAndSet(0, SystemClock.elapsedRealtime())
                            }
                            cues.value = it
                        }
                        onDispose { unsubscribe() }
                    }
                    val output = translatedSubtitleCues(
                        cues.value, 0, SubtitleTranslationMode.TRANSLATED, config, "en", player,
                    )
                    BasicText(output.cues.firstOrNull()?.text?.toString().orEmpty())
                }
                compose.runOnIdle { player.prepare(ChannelLine(Uri.fromFile(audio).toString())) }
                compose.waitUntil(8_000) { requestAt.get() != 0L }
                compose.onNodeWithText("晚上好。").assertDoesNotExist()
                if (holdResponseUntilCue) {
                    awaitText("Good evening.")
                    releaseResponse.countDown()
                }
                awaitText("晚上好。")
                val lead = cueAt.get() - requestAt.get()
                assertTrue("Request should start before Media3 displays the cue, lead was ${lead}ms", lead >= 100)
                assertEquals(1, server.requestCount)
            }
        } finally {
            instrumentation.runOnMainSync {
                if (initialized) player.release()
                scope.cancel()
            }
            subtitle.delete()
            audio.delete()
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(8_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun writeSilence(file: File) {
        val samples = 8_000 * 8 * 2
        val data = ByteBuffer.allocate(44 + samples).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples).put("WAVEfmt ".toByteArray())
        data.putInt(16).putShort(1).putShort(1).putInt(8_000).putInt(16_000).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(samples)
        file.writeBytes(data.array())
    }
}
