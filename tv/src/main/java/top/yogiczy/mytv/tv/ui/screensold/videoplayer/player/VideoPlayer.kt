package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import top.yogiczy.mytv.core.data.entities.channel.SubtitleTrackKey

import android.view.SurfaceView
import android.view.TextureView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.media.PlaybackRange
import top.yogiczy.mytv.core.util.utils.humanizeBitrate
import top.yogiczy.mytv.core.util.utils.humanizeLanguage
import top.yogiczy.mytv.tv.ui.utils.Configs
import kotlin.math.roundToInt

abstract class VideoPlayer(
    private val coroutineScope: CoroutineScope,
) {
    protected var metadata = Metadata()

    open fun initialize() {
        clearAllListeners()
    }

    open fun release() {
        clearAllListeners()
    }

    abstract fun prepare(line: ChannelLine)

    open fun prepare(line: ChannelLine, playbackRange: PlaybackRange?) = prepare(line)

    abstract fun play()

    abstract fun pause()

    /** Position callbacks and seekTo share this time base: UTC milliseconds or media-relative milliseconds. */
    open val positionIsAbsolute: Boolean get() = false

    /** Whether the current loaded media window can represent this target without a new URL. */
    open fun canSeekTo(position: Long): Boolean = true

    abstract fun seekTo(position: Long)

    abstract fun setVolume(volume: Float)

    abstract fun getVolume(): Float

    open fun setSoftwareDecodePreferred(preferred: Boolean) {}

    internal data class RealtimeStats(
        val videoBitrate: Int? = null,
        val audioBitrate: Int? = null,
        val videoFrameRate: Float? = null,
        val videoScanType: VideoScanType? = null,
        val videoFieldRate: Float? = null,
        val videoPreferredColorTransfer: Int? = null,
        val videoHasHdrStaticMetadata: Boolean = false,
        val videoHasHdr10Plus: Boolean = false,
        val memory: PlaybackMemory? = null,
    )

    internal open fun realtimeStats(): RealtimeStats = RealtimeStats()

    internal open fun lineSnapshot() = trackSnapshot(
        metadata.video, metadata.audio, emptyList(), emptyList(), metadata.subtitleTracks, realtimeStats(), null,
    )

    open fun stop() {
        cancelPlaybackMonitoring()
        currentPosition = 0L
    }

    protected fun cancelPlaybackMonitoring() {
        loadTimeoutJob?.cancel()
        interruptJob?.cancel()
    }

    abstract fun selectVideoTrack(track: Metadata.Video?)

    open fun setAdaptiveVideoTrackSelection(adaptive: Boolean) {}

    abstract fun selectAudioTrack(track: Metadata.Audio?)

    abstract fun selectSubtitleTrack(track: Metadata.Subtitle?)

    abstract fun setVideoSurfaceView(surfaceView: SurfaceView)

    abstract fun setVideoTextureView(textureView: TextureView)

    private var loadTimeoutJob: Job? = null
    private var interruptJob: Job? = null
    private var currentPosition = 0L
    private var isPlaying = false

    private val onResolutionListeners = mutableListOf<(width: Int, height: Int) -> Unit>()
    private val onErrorListeners = mutableListOf<(error: PlaybackException?) -> Unit>()
    private val onReadyListeners = mutableListOf<() -> Unit>()
    private val onBufferingListeners = mutableListOf<(buffering: Boolean) -> Unit>()
    private val onPreparedListeners = mutableListOf<() -> Unit>()
    private val onFirstFrameListeners = mutableListOf<() -> Unit>()
    private val onIsPlayingChanged = mutableListOf<(isPlaying: Boolean) -> Unit>()
    private val onDurationChanged = mutableListOf<(duration: Long) -> Unit>()
    private val onCurrentPositionChanged = mutableListOf<(position: Long) -> Unit>()
    private val onMetadataListeners = mutableListOf<(metadata: Metadata) -> Unit>()
    private val onInterruptListeners = mutableListOf<() -> Unit>()
    private val onPlaybackWindowEndedListeners = mutableListOf<(Long) -> Unit>()

    fun onPlaybackWindowEnded(listener: (Long) -> Unit) { onPlaybackWindowEndedListeners.add(listener) }
    protected fun triggerPlaybackWindowEnded(position: Long) {
        onPlaybackWindowEndedListeners.forEach { it(position) }
    }

    private fun clearAllListeners() {
        onResolutionListeners.clear()
        onErrorListeners.clear()
        onReadyListeners.clear()
        onBufferingListeners.clear()
        onPreparedListeners.clear()
        onFirstFrameListeners.clear()
        onIsPlayingChanged.clear()
        onDurationChanged.clear()
        onCurrentPositionChanged.clear()
        onMetadataListeners.clear()
        onInterruptListeners.clear()
        onPlaybackWindowEndedListeners.clear()
    }

    protected fun triggerResolution(width: Int, height: Int) {
        onResolutionListeners.forEach { it(width, height) }
    }

    protected fun triggerError(error: PlaybackException?) {
        onErrorListeners.forEach { it(error) }
        if (error != PlaybackException.LOAD_TIMEOUT) {
            loadTimeoutJob?.cancel()
            loadTimeoutJob = null
        }
    }

    protected fun triggerReady() {
        onReadyListeners.forEach { it() }
        loadTimeoutJob?.cancel()
    }

    protected fun triggerBuffering(buffering: Boolean) {
        onBufferingListeners.forEach { it(buffering) }
    }

    protected fun triggerPrepared() {
        onPreparedListeners.forEach { it() }
        loadTimeoutJob?.cancel()
        loadTimeoutJob = coroutineScope.launch {
            delay(Configs.videoPlayerLoadTimeout)
            triggerError(PlaybackException.LOAD_TIMEOUT)
        }
        interruptJob?.cancel()
        interruptJob = null
        metadata = Metadata()
    }

    protected fun triggerIsPlayingChanged(isPlaying: Boolean) {
        this.isPlaying = isPlaying
        if (!isPlaying) interruptJob?.cancel()
        onIsPlayingChanged.forEach { it(isPlaying) }
    }

    protected fun triggerFirstFrame() {
        onFirstFrameListeners.forEach { it() }
    }

    protected fun triggerDuration(duration: Long) {
        onDurationChanged.forEach { it(duration) }
    }

    protected fun triggerMetadata(metadata: Metadata) {
        onMetadataListeners.forEach { it(metadata) }
    }

    protected fun triggerCurrentPosition(position: Long) {
        if (currentPosition != position) {
            interruptJob?.cancel()
            if (isPlaying) {
                interruptJob = coroutineScope.launch {
                    delay(Configs.videoPlayerLoadTimeout)
                    onInterruptListeners.forEach { it() }
                }
            }
        }
        currentPosition = position
        onCurrentPositionChanged.forEach { it(position) }
    }

    fun onResolution(listener: (width: Int, height: Int) -> Unit) {
        onResolutionListeners.add(listener)
    }

    fun onError(listener: (error: PlaybackException?) -> Unit) {
        onErrorListeners.add(listener)
    }

    fun onReady(listener: () -> Unit) {
        onReadyListeners.add(listener)
    }

    fun onBuffering(listener: (buffering: Boolean) -> Unit) {
        onBufferingListeners.add(listener)
    }

    fun onPrepared(listener: () -> Unit) {
        onPreparedListeners.add(listener)
    }

    fun onFirstFrame(listener: () -> Unit) {
        onFirstFrameListeners.add(listener)
    }

    fun onIsPlayingChanged(listener: (isPlaying: Boolean) -> Unit) {
        onIsPlayingChanged.add(listener)
    }

    fun onDurationChanged(listener: (duration: Long) -> Unit) {
        onDurationChanged.add(listener)
    }

    fun onCurrentPositionChanged(listener: (position: Long) -> Unit) {
        onCurrentPositionChanged.add(listener)
    }

    fun onMetadata(listener: (metadata: Metadata) -> Unit) {
        onMetadataListeners.add(listener)
    }

    fun onInterrupt(listener: () -> Unit) {
        onInterruptListeners.add(listener)
    }

    data class PlaybackException(val errorCodeName: String, val errorCode: Int, val details: String? = null) :
        Exception(errorCodeName) {
        val displayMessage: String
            get() = listOfNotNull("$errorCodeName($errorCode)", details?.takeIf { it.isNotBlank() }).joinToString("\n")

        companion object {
            val UNSUPPORTED_TYPE = PlaybackException("ERROR_UNSUPPORTED_TYPE", 10002)
            val LOAD_TIMEOUT = PlaybackException("ERROR_LOAD_TIMEOUT", 10003)
            val PLAYBACK_UNAVAILABLE = PlaybackException("回看内容已超出可用窗口", 10004)

            fun fromCause(errorCodeName: String, errorCode: Int, error: Throwable): PlaybackException {
                val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
                val causes = mutableListOf<String>()
                var current: Throwable? = error
                // Guard against cycles and unusually deep exception chains. Keep only text, not the throwable graph.
                while (current != null && seen.size < 16 && seen.add(current)) {
                    val message = current.message?.trim()?.takeIf { it.isNotBlank() }
                    if (message != null) causes += "${current.javaClass.simpleName}: ${message.take(1500)}"
                    current = current.cause
                }
                val details = causes.asReversed().distinct().take(3).joinToString("\n")
                    .take(2000).takeIf { it.isNotBlank() }
                    ?: error.javaClass.simpleName
                return PlaybackException(errorCodeName, errorCode, details)
            }
        }
    }

    /** 元数据 */
    data class Metadata(
        val video: Video? = null,
        val audio: Audio? = null,
        val subtitle: Subtitle? = null,
        val videoTracks: List<Video> = emptyList(),
        val audioTracks: List<Audio> = emptyList(),
        val subtitleTracks: List<Subtitle> = emptyList(),
        val videoTrackMode: VideoTrackMode = VideoTrackMode.HIGHEST,
        val supportsAdaptiveVideo: Boolean = false,
        val originalAddress: String? = null,
        val redirectedAddress: String? = null,
        val additionalHeaders: Map<String, String> = emptyMap(),
    ) {
        enum class VideoTrackMode { HIGHEST, ADAPTIVE, FIXED, DISABLED }

        data class Video(
            val index: Int? = null,
            val isSelected: Boolean? = null,
            val width: Int? = null,
            val height: Int? = null,
            val color: Color? = null,
            val frameRate: Float? = null,
            val bitrate: Int? = null,
            val mimeType: String? = null,
            val decoder: String? = null,
            val codecs: String? = null,
        ) {
            data class Color(
                val space: String? = null,
                val range: String? = null,
                val transfer: String? = null,
                val lumaBitDepth: Int? = null,
                val chromaBitDepth: Int? = null,
                val hasHdrStaticMetadata: Boolean = false,
            ) {
                val description: String?
                    get() = listOfNotNull(space, range, transfer).joinToString(" · ").ifEmpty { null }

                val bitDepthDescription: String?
                    get() = if (lumaBitDepth != null && lumaBitDepth == chromaBitDepth) {
                        "$lumaBitDepth bit"
                    } else {
                        listOfNotNull(
                            lumaBitDepth?.let { "亮度 $it bit" },
                            chromaBitDepth?.let { "色度 $it bit" },
                        ).joinToString(" · ").ifEmpty { null }
                    }
            }

            override fun equals(other: Any?): Boolean {
                if (other !is Video) return false

                return width == other.width && height == other.height && color == other.color &&
                    frameRate == other.frameRate && bitrate == other.bitrate &&
                    mimeType == other.mimeType && codecs == other.codecs
            }

            override fun hashCode(): Int {
                var result = width ?: 0
                result = 31 * result + (height ?: 0)
                result = 31 * result + (color?.hashCode() ?: 0)
                result = 31 * result + (frameRate?.hashCode() ?: 0)
                result = 31 * result + (bitrate ?: 0)
                result = 31 * result + (mimeType?.hashCode() ?: 0)
                result = 31 * result + (codecs?.hashCode() ?: 0)
                return result
            }

            val shortLabel: String
                get() = listOfNotNull(
                    "${width.toString()}x${height.toString()}",
                    mimeType?.substringAfter("/"),
                    frameRate?.takeIf { it > 0 }?.let { "${it.roundToInt()}fps" },
                    bitrate?.takeIf { nnBitrate -> nnBitrate > 0 }?.humanizeBitrate()
                ).joinToString(", ")
        }

        data class Audio(
            val index: Int? = null,
            val isSelected: Boolean? = null,
            val channels: Int? = null,
            val channelsLabel: String? = null,
            val channelsBadgeLabel: String? = null,
            val channelsDetailLabel: String? = null,
            val sampleRate: Int? = null,
            val bitrate: Int? = null,
            val mimeType: String? = null,
            val language: String? = null,
            val decoder: String? = null,
        ) {
            override fun equals(other: Any?): Boolean {
                if (other !is Audio) return false

                return channels == other.channels &&
                    channelsBadgeLabel == other.channelsBadgeLabel &&
                    channelsDetailLabel == other.channelsDetailLabel &&
                    sampleRate == other.sampleRate &&
                    bitrate == other.bitrate &&
                    mimeType == other.mimeType &&
                    language == other.language
            }

            override fun hashCode(): Int {
                var result = channels ?: 0
                result = 31 * result + (channelsBadgeLabel?.hashCode() ?: 0)
                result = 31 * result + (channelsDetailLabel?.hashCode() ?: 0)
                result = 31 * result + (sampleRate ?: 0)
                result = 31 * result + (bitrate ?: 0)
                result = 31 * result + (mimeType?.hashCode() ?: 0)
                result = 31 * result + (language?.hashCode() ?: 0)
                return result
            }

            val shortLabel: String
                get() = listOfNotNull(
                    audioTrackCodecLabel(),
                    bitrate?.takeIf { it > 0 }?.humanizeBitrate(unitSeparator = " "),
                    language?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }?.humanizeLanguage(),
                ).joinToString(" · ").ifBlank { index?.let { "音轨 ${it + 1}" }.orEmpty() }
        }

        data class Subtitle(
            val index: Int? = null,
            val isSelected: Boolean? = null,
            val bitrate: Int? = null,
            val mimeType: String? = null,
            val language: String? = null,
            val label: String? = null,
            val selectionKey: SubtitleTrackKey? = null,
            val isDefault: Boolean = false,
        ) {
            val shortLabel: String
                get() = listOfNotNull(
                    label?.takeIf { it.isNotBlank() },
                    language?.humanizeLanguage(),
                ).joinToString(", ")
        }
    }
}
