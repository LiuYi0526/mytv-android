package top.yogiczy.mytv.tv.ui.screensold.videoplayer.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import top.yogiczy.mytv.core.util.utils.humanizeBitrate
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.displayVideoFrameRate
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.toVideoTransferLabel
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import java.text.NumberFormat

@Composable
internal fun VideoPlayerMetadata(
    modifier: Modifier = Modifier,
    metadataProvider: () -> VideoPlayer.Metadata = { VideoPlayer.Metadata() },
    statsProvider: () -> VideoPlayer.RealtimeStats = { VideoPlayer.RealtimeStats() },
) {
    val metadata = metadataProvider()
    val scrollState = rememberScrollState()
    val details = playbackMetadataDetails(metadata, statsProvider)

    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.bodySmall,
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints(modifier.widthIn(max = 720.dp)) {
            val hasMedia = details.video.isNotEmpty() || details.audio.isNotEmpty()
            val hasNetwork = metadata.originalAddress != null || metadata.additionalHeaders.isNotEmpty()
            val panel = Modifier
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    MaterialTheme.shapes.medium,
                )
                .padding(10.dp)
                .verticalScroll(scrollState, enabled = scrollState.maxValue > 0)
            val spacing = Arrangement.spacedBy(10.dp)
            if (hasMedia && hasNetwork && maxWidth >= 560.dp * LocalDensity.current.fontScale) {
                // Keep the column boundary stable as the bitrate changes every second.
                val mediaWidth = maxWidth * .4f
                Row(panel, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.width(mediaWidth), verticalArrangement = spacing) {
                        PlaybackMediaSections(details)
                    }
                    Column(Modifier.weight(1f, fill = false), verticalArrangement = spacing) {
                        PlaybackNetworkSections(metadata)
                    }
                }
            } else {
                Column(panel, verticalArrangement = spacing) {
                    PlaybackMediaSections(details)
                    PlaybackNetworkSections(metadata)
                }
            }
        }
    }
}

@Composable
private fun PlaybackMediaSections(details: PlaybackMetadataDetails) {
    PlaybackMetadataTextSection("视频", details.video)
    PlaybackMetadataTextSection("音频", details.audio)
}

@Composable
private fun PlaybackNetworkSections(metadata: VideoPlayer.Metadata) {
    metadata.originalAddress?.let { original ->
        PlaybackAddressText("原地址", original)
        metadata.redirectedAddress?.let { PlaybackAddressText("跳转后地址", it) }
    }
    PlaybackMetadataTextSection("请求头", metadata.additionalHeaders.toList())
}

internal data class PlaybackMetadataDetails(
    val video: List<Pair<String, String>>,
    val audio: List<Pair<String, String>>,
    val stats: VideoPlayer.RealtimeStats,
)

@Composable
internal fun playbackMetadataDetails(
    metadata: VideoPlayer.Metadata,
    statsProvider: () -> VideoPlayer.RealtimeStats,
): PlaybackMetadataDetails {
    val currentStatsProvider by rememberUpdatedState(statsProvider)
    val stats by produceState(VideoPlayer.RealtimeStats()) {
        while (true) {
            value = currentStatsProvider()
            delay(1_000)
        }
    }

    val video = metadata.video?.let { video ->
        buildList {
            video.width?.let { add("分辨率" to "${it}x${video.height}") }
            add("扫描方式" to (stats.videoScanType?.label ?: "未知"))
            val transfer = stats.videoPreferredColorTransfer?.toVideoTransferLabel()
            val color = if (transfer != null) {
                (video.color ?: VideoPlayer.Metadata.Video.Color()).copy(transfer = transfer)
            } else video.color
            add("颜色空间" to (color?.description ?: "未知"))
            video.color?.bitDepthDescription?.let { add("位深" to it) }
            val fieldRate = stats.videoFieldRate?.let { "（${it.formatRate()} 场/秒）" }.orEmpty()
            add("帧率" to "${stats.displayVideoFrameRate(video.frameRate).displayFrameRate()}$fieldRate")
            add("码率" to stats.videoBitrate.displayBitrate())
            video.mimeType?.let { add("编码" to it) }
            video.decoder?.let { add("解码器" to it) }
            stats.memory?.let {
                add("Java 堆" to it.heapText)
                add("缓冲在用/目标" to it.bufferText)
            }
        }
    }.orEmpty()
    val audio = metadata.audio?.let { audio ->
        buildList {
            audio.channels?.takeIf { it > 0 }?.let { count ->
                val detail = audio.channelsDetailLabel?.takeIf { it.isNotBlank() }
                add("声道数" to if (detail != null) "$count ($detail)" else count.toString())
            }
            audio.sampleRate?.let { add("采样率" to "$it Hz") }
            add("比特率" to stats.audioBitrate.displayBitrate())
            audio.mimeType?.let { add("编码" to it) }
            audio.decoder?.let { add("解码器" to it) }
        }
    }.orEmpty()
    return PlaybackMetadataDetails(video, audio, stats)
}

@Composable
private fun PlaybackMetadataTextSection(title: String, entries: List<Pair<String, String>>) {
    if (entries.isEmpty()) return
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.padding(start = 10.dp)) {
            entries.forEach { (label, value) -> Text("$label: $value") }
        }
    }
}

@Composable
private fun PlaybackAddressText(label: String, address: String) {
    Column {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(address, modifier = Modifier.padding(start = 10.dp))
    }
}

private fun Int?.displayBitrate(): String = this?.takeIf { it > 0 }?.humanizeBitrate() ?: "未知"

private fun Float?.displayFrameRate(): String {
    val frameRate = this?.takeIf { it.isFinite() && it > 0 } ?: return "未知"
    return "${frameRate.formatRate()} fps"
}

private fun Float.formatRate(): String = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(this)

@Preview
@Composable
private fun VideoMetadataPreview() {
    MyTvTheme {
        VideoPlayerMetadata(
            statsProvider = { VideoPlayer.RealtimeStats(videoBitrate = 10605096, audioBitrate = 256 * 1024) },
            metadataProvider = {
                VideoPlayer.Metadata(
                    video = VideoPlayer.Metadata.Video(
                        width = 1920,
                        height = 1080,
                        color = VideoPlayer.Metadata.Video.Color("BT.2020", "有限范围", "HLG", 10, 10),
                        mimeType = "video/hevc",
                        decoder = "c2.goldfish.h264.decoder",
                    ),

                    audio = VideoPlayer.Metadata.Audio(
                        channels = 2,
                        sampleRate = 32000,
                        mimeType = "audio/mp4a-latm",
                    ),
                )
            }
        )
    }
}
