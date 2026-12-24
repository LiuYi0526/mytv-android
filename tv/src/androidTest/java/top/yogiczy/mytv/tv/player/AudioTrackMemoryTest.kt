package top.yogiczy.mytv.tv.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelMediaTracks
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer

@OptIn(UnstableApi::class)
class AudioTrackMemoryTest {
    @Test fun reopensTheSelectedAudioWhenTrackOrderChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val files = listOf(8000, 16000).map { rate ->
            val bytes = rate * 8 * 2
            val wav = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
            wav.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
            wav.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            wav.put("data".toByteArray()).putInt(bytes)
            File.createTempFile("audio-memory", ".wav", context.cacheDir).apply { writeBytes(wav.array()) }
        }
        val line = ChannelLine(Uri.fromFile(files.first()).toString())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var player: Media3VideoPlayer? = null
        fun open(order: List<File>, memory: ChannelMediaTracks, expected: Int? = null): List<VideoPlayer.Metadata.Audio> {
            val result = LinkedBlockingQueue<List<VideoPlayer.Metadata.Audio>>()
            val delegate = DefaultMediaSourceFactory(context)
            val factory = object : MediaSource.Factory by delegate {
                override fun createMediaSource(mediaItem: MediaItem) = MergingMediaSource(*order.map {
                    delegate.createMediaSource(MediaItem.fromUri(Uri.fromFile(it)))
                }.toTypedArray())
            }
            instrumentation.runOnMainSync {
                player?.release()
                player = Media3VideoPlayer(context, scope, factory).apply {
                    initialize()
                    setVolume(0f)
                    onMetadata {
                        val tracks = it.audioTracks
                        if (tracks.size == 2 && tracks.any { t -> t.isSelected == true && (expected == null || t.sampleRate == expected) })
                            result.offer(tracks)
                    }
                    prepare(line, null, null, "line-a", memory)
                }
            }
            return checkNotNull(result.poll(10, TimeUnit.SECONDS)) { "Audio did not select $expected" }
        }
        try {
            val alternate = open(files, ChannelMediaTracks()).single { it.isSelected == false }
            var memory = ChannelMediaTracks()
            instrumentation.runOnMainSync {
                player!!.selectAudioTrack(alternate)
                memory = player!!.mediaTracks
            }
            assertEquals(alternate.sampleRate, memory.audio?.sampleRate)
            val reopened = open(files.reversed(), memory, alternate.sampleRate)
            assertEquals(alternate.sampleRate, reopened.single { it.isSelected == true }.sampleRate)
        } finally {
            instrumentation.runOnMainSync { player?.release(); scope.cancel() }
            files.forEach { it.delete() }
        }
    }
}
