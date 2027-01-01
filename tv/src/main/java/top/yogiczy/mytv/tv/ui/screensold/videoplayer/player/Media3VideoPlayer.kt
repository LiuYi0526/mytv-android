package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.exoplayer.dash.manifest.DashManifest
import top.yogiczy.mytv.core.data.entities.channel.NativeDvrWindow
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata as Media3Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import top.yogiczy.mytv.core.data.network.HttpRedirectHeaders
import top.yogiczy.mytv.core.data.network.HttpRedirectHeadersInterceptor
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.drm.ExoMediaDrm
import java.util.UUID
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.trackselection.MappingTrackSelector.MappedTrackInfo
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.extractor.metadata.id3.PrivFrame
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.AudioTrackKey
import top.yogiczy.mytv.core.data.entities.channel.ChannelMediaTracks
import top.yogiczy.mytv.core.data.entities.channel.VideoTrackKey
import top.yogiczy.mytv.core.data.entities.channel.ChannelSubtitleSelection
import top.yogiczy.mytv.core.data.entities.channel.SubtitleTrackKey
import top.yogiczy.mytv.core.data.media.ClearKeyLicense
import top.yogiczy.mytv.core.data.media.HlsSampleAesConfig
import top.yogiczy.mytv.core.data.media.PlaybackRange
import top.yogiczy.mytv.core.data.media.Av3aHeader
import top.yogiczy.mytv.core.data.media.arib.AribCaptionPacket
import top.yogiczy.mytv.core.data.network.ClearKeyLicenseFetcher
import top.yogiczy.mytv.core.data.network.HttpBasicAuth
import top.yogiczy.mytv.core.data.network.HttpBasicAuthInterceptor
import top.yogiczy.mytv.core.data.network.PlaybackCookieJar
import top.yogiczy.mytv.core.data.network.PlaybackCookieInterceptor
import top.yogiczy.mytv.core.data.network.TransparentGzipInterceptor
import top.yogiczy.mytv.core.data.network.TrustAllSSLSocketFactory
import top.yogiczy.mytv.core.util.utils.toHeaders
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.VideoTrackMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.mmt.MmtExtractorsFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.av3a.Av3aHlsExtractorFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.rtsp.RtspSourceFactory
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.arib.AribCaptionController
import java.util.concurrent.TimeUnit
import android.util.Pair as AndroidPair

@OptIn(UnstableApi::class)
class Media3VideoPlayer(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    private val mediaSourceFactory: MediaSource.Factory? = null,
    initialSoftwareDecodePreferred: Boolean = false,
) : VideoPlayer(coroutineScope) {

    private var softwareDecodePreferred = initialSoftwareDecodePreferred
    private var audioDecoderFallback = false
    private var videoDecoderFallback = false
    private lateinit var trackSelector: PlaybackTrackSelector
    private lateinit var loadControl: PlaybackLoadControl
    private var memoryJob: Job? = null
    private var memorySample: PlaybackMemory? = null
    private var memoryReport: String? = null
    private var videoPlayer = getPlayer()
    private var statsSource: SampleStatsMediaSource? = null
    internal val motionSource: SampleStatsMediaSource?
        get() = statsSource?.takeIf {
            val format = videoPlayer.videoFormat
            format != null &&
                format.drmInitData == null &&
                format.cryptoType == C.CRYPTO_TYPE_NONE &&
                format.initializationData.isNotEmpty() &&
                (format.sampleMimeType == MimeTypes.VIDEO_H264 || format.sampleMimeType == MimeTypes.VIDEO_H265)
        }

    internal fun motionPositionUs(): Long? {
        val timeline = videoPlayer.currentTimeline
        val index = videoPlayer.currentPeriodIndex
        if (index !in 0 until timeline.periodCount) return null
        return videoPlayer.currentPosition * 1000 - timeline.getPeriod(index, Timeline.Period()).positionInWindowUs
    }

    private var surfaceView: SurfaceView? = null
    private var textureView: TextureView? = null

    private var currentChannelLine = ChannelLine()
    private var lineFormat: String? = null
    private var playbackAddressRequestId = 0L
    private var playbackCookies = PlaybackCookieJar()
    private var redirectHeaders = HttpRedirectHeaders()
    private var initialHlsResponse = HlsInitialResponse()
    private val contentTypeAttempts = mutableMapOf<Int, Boolean>()
    private var updatePositionJob: Job? = null
    internal var dvrWindow by mutableStateOf<NativeDvrWindow?>(null)
        private set

    private fun updateDvrWindow() {
        val window = playbackWindow()
        val manifest = window?.manifest
        val start = window?.startAtOrNull()
        // Archive URLs, VOD, unclocked playlists and non-seekable windows cannot serve EPG seeks.
        dvrWindow = if (window != null && window.isLive && window.isDynamic && window.isSeekable &&
            !window.isPlaceholder && start != null && start > 0 && window.durationMs > 0 &&
            (manifest is DashManifest || manifest is HlsManifest && manifest.mediaPlaylist.hasProgramDateTime) &&
            (playbackRange == null || ChannelPlayback.isNative(currentChannelLine))) {
            NativeDvrWindow(start, start + window.durationMs)
        } else null
    }

    internal fun seekToLiveEdge() {
        videoPlayer.seekToDefaultPosition()
    }

    private var playbackRange: PlaybackRange? = null
    private var playbackPositionAt: Long? = null
    private var pendingPlaybackPositionAt: Long? = null
    private var playbackShouldPlay = true
    private var playbackEnded = false
    private var playbackUnavailable = false
    private var playbackRetryCount = 0

    private val onCuesListeners = mutableListOf<(ImmutableList<Cue>) -> Unit>()
    private var currentCues = ImmutableList.of<Cue>()
    @Volatile
    internal var subtitleRevision = 0
        private set
    @Volatile private var subtitlePreviewListener: ((List<String>) -> Unit)? = null
    private val subtitlePreviewHandler by lazy { Handler(Looper.getMainLooper()) }
    private var aribCaptions: AribCaptionController? = null
    internal var mediaTracks = ChannelMediaTracks()
        private set
    private var mediaCatalog: List<TrackGroup>? = null
    private var subtitleSelection: ChannelSubtitleSelection? = null
    private var subtitleLineId: String? = null
    private var subtitleTracksReady = false
    private var applyingSubtitleSelection = false
    private var manualSubtitleTrack: Metadata.Subtitle? = null

    private fun triggerCues(cues: ImmutableList<Cue>) {
        currentCues = cues
        onCuesListeners.forEach { it(cues) }
    }

    private fun clearCues() {
        subtitleRevision++
        triggerCues(ImmutableList.of())
    }

    fun onCues(listener: (ImmutableList<Cue>) -> Unit): () -> Unit {
        onCuesListeners.add(listener)
        listener(currentCues)
        return { onCuesListeners.remove(listener) }
    }

    internal fun onSubtitlePreview(listener: (List<String>) -> Unit): () -> Unit {
        subtitlePreviewListener = listener
        return { if (subtitlePreviewListener === listener) subtitlePreviewListener = null }
    }

    private fun subtitlePreviewFor(source: SampleStatsMediaSource): ((List<String>) -> Unit)? {
        val listener = subtitlePreviewListener ?: return null
        val revision = subtitleRevision
        return { texts ->
            subtitlePreviewHandler.post {
                if (statsSource === source && subtitleRevision == revision && subtitlePreviewListener === listener) {
                    listener(texts)
                }
            }
        }
    }

    private fun getPlayer(): ExoPlayer {
        MimeTypes.registerCustomMimeType(Av3aHeader.MIME_TYPE, "av3a", C.TRACK_TYPE_AUDIO)
        val renderersFactory =
            DefaultRenderersFactory(context)
                .setExtensionRendererMode(
                    if (softwareDecodePreferred || audioDecoderFallback || Configs.videoPlayerForceAudioSoftDecode)
                        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                )
                .setMediaCodecSelector { mimeType, secure, tunneling ->
                    val preferred = softwareDecodePreferred ||
                        (MimeTypes.isAudio(mimeType) && audioDecoderFallback) ||
                        (MimeTypes.isVideo(mimeType) && videoDecoderFallback)
                    val selector = if (preferred) MediaCodecSelector.PREFER_SOFTWARE else MediaCodecSelector.DEFAULT
                    selector.getDecoderInfos(mimeType, secure, tunneling)
                }
                .setEnableDecoderFallback(true)

        trackSelector = PlaybackTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setMaxVideoSize(Integer.MAX_VALUE, Integer.MAX_VALUE)
                .setForceHighestSupportedBitrate(true)
                .setPreferredTextLanguages("zh")
                .build()
        }

        loadControl = PlaybackLoadControl()
        return ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setRenderersFactory(renderersFactory)
            .setTrackSelector(trackSelector)
            .build()
            .apply { playWhenReady = true }
    }

    private class PlaybackTrackSelector(context: Context) : DefaultTrackSelector(context) {
        override fun selectAudioTrack(
            mappedTrackInfo: MappedTrackInfo,
            rendererFormatSupports: Array<Array<IntArray>>,
            mixedMimeTypeSupports: IntArray,
            params: Parameters,
        ): AndroidPair<ExoTrackSelection.Definition, Int>? = super.selectAudioTrack(
            mappedTrackInfo,
            rendererFormatSupports,
            mixedMimeTypeSupports,
            // The adaptive option is for video. Retain the existing default audio policy.
            params.buildUpon().setForceHighestSupportedBitrate(true).build(),
        )

        fun defaultSubtitle(audioLanguage: String?): ExoTrackSelection.Definition? {
            val mapped = currentMappedTrackInfo ?: return null
            val supports = Array<Array<IntArray>>(mapped.rendererCount) { renderer ->
                if (mapped.getRendererType(renderer) != C.TRACK_TYPE_TEXT) emptyArray()
                else {
                    val groups = mapped.getTrackGroups(renderer)
                    Array(groups.length) { group ->
                        IntArray(groups[group].length) { track -> mapped.getCapabilities(renderer, group, track) }
                    }
                }
            }
            // Query the same selector without applying the current text override or disabled state.
            return selectTextTrack(mapped, supports, parameters, audioLanguage)?.first
        }
    }

    private fun reInitPlayer() {
        stopMemorySampling()
        statsSource = null
        resetInitialHlsResponse()
        rememberPlaybackPosition()
        val hadSource = videoPlayer.mediaItemCount > 0
        val volume = videoPlayer.volume
        val selection = videoPlayer.trackSelectionParameters
        val seekPosition = videoPlayer.currentPosition.takeIf {
            playbackRange == null && videoPlayer.isCurrentMediaItemSeekable && !videoPlayer.isCurrentMediaItemLive
        }
        clearCues()
        videoPlayer.removeListener(playerListener)
        videoPlayer.removeAnalyticsListener(metadataListener)
        videoPlayer.removeAnalyticsListener(eventLogger)
        videoPlayer.stop()
        videoPlayer.release()

        videoPlayer = getPlayer()
        videoPlayer.volume = volume
        videoPlayer.trackSelectionParameters = selection

        videoPlayer.addListener(playerListener)
        videoPlayer.addAnalyticsListener(metadataListener)
        videoPlayer.addAnalyticsListener(eventLogger)

        surfaceView?.let { setVideoSurfaceView(it) }
        textureView?.let { setVideoTextureView(it) }
        if (hadSource) {
            prepare()
            seekPosition?.let { videoPlayer.seekTo(it) }
        }
    }

    override fun setSoftwareDecodePreferred(preferred: Boolean) {
        if (softwareDecodePreferred == preferred && !audioDecoderFallback && !videoDecoderFallback) return
        softwareDecodePreferred = preferred
        audioDecoderFallback = false
        videoDecoderFallback = false
        reInitPlayer()
    }

    private fun getDataSourceFactory(usePlaybackCookies: Boolean = true): DefaultDataSource.Factory {
        val authentication = HttpBasicAuth.parse(currentChannelLine.playableUrl)
        val userAgent = currentChannelLine.httpUserAgent ?: Configs.videoPlayerUserAgent
        val httpFactory: HttpDataSource.Factory = if (usePlaybackCookies || authentication != null) {
            // OkHttp removes Authorization on redirects to another origin. The interceptor also
            // limits inherited playlist credentials to segment/key URLs from the same origin.
            val clientBuilder = OkHttpClient.Builder()
                .addInterceptor(HttpBasicAuthInterceptor(authentication))
                .addInterceptor(TransparentGzipInterceptor())
                .connectTimeout(Configs.videoPlayerLoadTimeout, TimeUnit.MILLISECONDS)
                .readTimeout(Configs.videoPlayerLoadTimeout, TimeUnit.MILLISECONDS)
            if (usePlaybackCookies) {
                clientBuilder.addNetworkInterceptor(HttpRedirectHeadersInterceptor(redirectHeaders))
                clientBuilder.addNetworkInterceptor(PlaybackCookieInterceptor(playbackCookies))
            }
            if (authentication != null) clientBuilder.sslSocketFactory(
                    TrustAllSSLSocketFactory.sslSocketFactory,
                    TrustAllSSLSocketFactory.trustManager,
                )
                .hostnameVerifier { _, _ -> true }
            OkHttpDataSource.Factory(clientBuilder.build()).setUserAgent(userAgent)
        } else {
            DefaultHttpDataSource.Factory().apply {
                setUserAgent(userAgent)
                setConnectTimeoutMs(Configs.videoPlayerLoadTimeout.toInt())
                setReadTimeoutMs(Configs.videoPlayerLoadTimeout.toInt())
                setKeepPostFor302Redirects(true)
                setAllowCrossProtocolRedirects(true)
            }
        }
        httpFactory.setDefaultRequestProperties(currentChannelLine.httpRequestHeaders(Configs.videoPlayerHeaders.toHeaders()))
        return DefaultDataSource.Factory(
            context,
            httpFactory,
        )
    }

    private data class ClearKeyPlayback(
        val sessionManager: DefaultDrmSessionManager,
        val keyIds: () -> List<UUID>,
        val sampleKeys: Map<UUID, ByteArray>,
    )

    private fun createClearKeyPlayback(readSampleKeys: Boolean = false): ClearKeyPlayback? {
        val licenseKey = currentChannelLine.licenseKey
        val keyIds: () -> List<UUID>
        var sampleKeys = emptyMap<UUID, ByteArray>()
        val callback = try {
            val licenseUrl = ClearKeyLicense.remoteUrl(licenseKey)
            if (licenseUrl == null) {
                val response = ClearKeyLicense.response(licenseKey)
                if (readSampleKeys) sampleKeys = ClearKeyLicense.keyMaterial(response)
                keyIds = { ClearKeyLicense.keyIds(response) }
                LocalMediaDrmCallback(response)
            } else {
                val headers = currentChannelLine.httpRequestHeaders(Configs.videoPlayerHeaders.toHeaders()).toMutableMap()
                if (headers.keys.none { it.equals("User-Agent", true) }) {
                    headers["User-Agent"] = currentChannelLine.httpUserAgent ?: Configs.videoPlayerUserAgent
                }
                val client = OkHttpClient.Builder()
                    .addInterceptor(HttpBasicAuthInterceptor())
                    .connectTimeout(Configs.videoPlayerLoadTimeout, TimeUnit.MILLISECONDS)
                    .readTimeout(Configs.videoPlayerLoadTimeout, TimeUnit.MILLISECONDS)
                    .build()
                val fetcher = ClearKeyLicenseFetcher(client, headers)
                keyIds = {
                    ClearKeyLicense.keyIds(fetcher.load(licenseUrl,
                        """{"kids":[],"type":"temporary"}""".toByteArray(Charsets.UTF_8)))
                }
                // Keep provisioning independent of media cookies.
                val provisionCallback = HttpMediaDrmCallback(licenseUrl, getDataSourceFactory(false))
                object : MediaDrmCallback {
                    override fun executeProvisionRequest(uuid: UUID, request: ExoMediaDrm.ProvisionRequest) =
                        provisionCallback.executeProvisionRequest(uuid, request)

                    override fun executeKeyRequest(uuid: UUID, request: ExoMediaDrm.KeyRequest) =
                        MediaDrmCallback.Response(fetcher.load(licenseUrl, request.data))
                }
            }
        } catch (ex: IllegalArgumentException) {
            triggerError(PlaybackException.fromCause(
                "Invalid ClearKey license configuration",
                androidx.media3.common.PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
                ex,
            ))
            return null
        }
        val manager = DefaultDrmSessionManager.Builder()
            .setMultiSession(true)
            .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
            .build(callback)
        return ClearKeyPlayback(manager, keyIds, sampleKeys)
    }

    private fun getMediaSource(contentType: Int, uri: Uri, onEntryResponse: (Uri) -> Unit): MediaSource? {
        val mediaItem = MediaItem.fromUri(uri)
        mediaSourceFactory?.let { return it.createMediaSource(mediaItem) }

        val manifestType = Media3ContentType.normalize(currentChannelLine.manifestType)
        val forceMmt = manifestType == "mmt" || manifestType == "custom"

        val dataSourceFactory = getDataSourceFactory()
        return when (contentType) {
            C.CONTENT_TYPE_HLS -> {
                val sampleAes = try {
                    HlsSampleAesConfig.fromLine(
                        currentChannelLine.sampleAesKey,
                        currentChannelLine.sampleAesIv,
                    )?.let(::SampleAesSession)
                } catch (ex: IllegalArgumentException) {
                    triggerError(PlaybackException.fromCause(
                        "Invalid HLS SAMPLE-AES configuration",
                        androidx.media3.common.PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
                        ex,
                    ))
                    return null
                }
                val clearKey = if (ClearKeyLicense.isSupported(currentChannelLine.licenseType))
                    createClearKeyPlayback(readSampleKeys = true) ?: return null
                else null
                val observedHlsFactory = initialHlsResponse.replayingFactory(dataSourceFactory)
                    .observePlaybackEntry(uri, onEntryResponse)
                val hlsDataSourceFactory = if (sampleAes != null) {
                    SampleAesDataSourceFactory(observedHlsFactory, sampleAes)
                } else {
                    observedHlsFactory
                }
                val factory = HlsMediaSource.Factory(hlsDataSourceFactory)
                    .setPlaylistParserFactory(HlsPlaylistParserFactoryCompat(
                        inlineCbcsEnabled = !clearKey?.sampleKeys.isNullOrEmpty() || sampleAes != null,
                        sampleAesSession = sampleAes,
                    ))
                    .setExtractorFactory(Av3aHlsExtractorFactory(
                        clearKeys = clearKey?.sampleKeys.orEmpty(),
                        sampleAesSession = sampleAes,
                    ))
                    // Some playlists omit AV3A from CODECS; discover all tracks from the TS PMT.
                    .setAllowChunklessPreparation(false)
                if (clearKey != null) {
                    // The fMP4 extractor supplies the real Common PSSH from the init segment.
                    factory.setDrmSessionManagerProvider { clearKey.sessionManager }
                }
                factory.createMediaSource(mediaItem)
            }

            C.CONTENT_TYPE_DASH -> {
                val clearKey = if (ClearKeyLicense.isSupported(currentChannelLine.licenseType))
                    createClearKeyPlayback(readSampleKeys = true) ?: return null
                else null
                val sampleKeys = clearKey?.sampleKeys.orEmpty()
                val observedFactory = dataSourceFactory.observePlaybackEntry(uri, onEntryResponse)
                val factory = if (sampleKeys.isEmpty()) DashMediaSource.Factory(observedFactory)
                    else DashMediaSource.Factory(
                        DefaultDashChunkSource.Factory(ClearKeyDashChunkExtractorFactory(sampleKeys), observedFactory, 1),
                        observedFactory,
                    )
                factory.setSubtitleParserFactory(DashSubtitleParserFactory())
                var dashMediaItem = mediaItem
                if (clearKey != null) {
                    factory.setManifestParser(ClearKeyDashManifestParser(sampleKeys.isNotEmpty(), clearKey.keyIds))
                    factory.setDrmSessionManagerProvider { clearKey.sessionManager }
                } else if (WidevineDrm.isSupported(currentChannelLine.licenseType)) {
                    val headers = currentChannelLine.httpRequestHeaders(Configs.videoPlayerHeaders.toHeaders())
                    val configuration = try {
                        WidevineDrm.configuration(currentChannelLine.licenseKey, headers)
                    } catch (ex: IllegalArgumentException) {
                        triggerError(PlaybackException.fromCause("Invalid Widevine license URL",
                            androidx.media3.common.PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR, ex))
                        return null
                    }
                    dashMediaItem = mediaItem.buildUpon().setDrmConfiguration(configuration).build()
                    factory.setDrmSessionManagerProvider(WidevineDrm.sessionManagerProvider(
                        currentChannelLine.httpUserAgent ?: Configs.videoPlayerUserAgent,
                        headers, Configs.videoPlayerLoadTimeout))
                }
                factory.createMediaSource(dashMediaItem)
            }

            C.CONTENT_TYPE_RTSP -> {
                RtspSourceFactory.create(uri,
                    currentChannelLine.httpUserAgent ?: Configs.videoPlayerUserAgent,
                    Configs.videoPlayerLoadTimeout, Configs.videoPlayerRtspTcp)
            }

            C.CONTENT_TYPE_OTHER -> {
                val factory = if (Media3ContentType.explicit(currentChannelLine.manifestType) == null)
                    initialHlsResponse.detectingFactory(dataSourceFactory) else dataSourceFactory
                ProgressiveMediaSource.Factory(factory.observePlaybackEntry(uri, onEntryResponse), MmtExtractorsFactory(forceMmt))
                    .createMediaSource(mediaItem)
            }

            else -> {
                triggerError(PlaybackException.UNSUPPORTED_TYPE)
                null
            }
        }
    }

    private fun prepare(contentType: Int? = null) {
        stopMemorySampling()
        loadControl.resetBudget()
        subtitleTracksReady = false
        mediaCatalog = null
        manualSubtitleTrack = null
        aribCaptions?.reset()
        applySubtitleTrack(null, disabled = subtitleSelection?.let { it.track == null } == true)
        updatePositionJob?.cancel()
        updatePositionJob = null
        val playableUrl = currentChannelLine.playableUrl
        val uri = Uri.parse(HttpBasicAuth.parse(playableUrl)?.url?.toString() ?: playableUrl)
        val resolvedContentType = Media3ContentType.resolve(
            uri,
            currentChannelLine.manifestType,
            contentType ?: C.CONTENT_TYPE_HLS.takeIf { !currentChannelLine.sampleAesKey.isNullOrBlank() },
        )
        lineFormat = when (resolvedContentType) {
            C.CONTENT_TYPE_HLS -> "HLS"
            C.CONTENT_TYPE_DASH -> "DASH"
            C.CONTENT_TYPE_RTSP -> "RTSP"
            C.CONTENT_TYPE_SS -> "SmoothStreaming"
            else -> null
        }
        val addressRequestId = ++playbackAddressRequestId
        val entryHttpUrl = uri.toString().substringBefore('#').toHttpUrlOrNull()
        val userAgent = currentChannelLine.httpUserAgent ?: Configs.videoPlayerUserAgent
        val entryHeaders = if (resolvedContentType == C.CONTENT_TYPE_RTSP && uri.scheme.equals("rtsp", true)) {
            mapOf("User-Agent" to userAgent)
        } else currentChannelLine.diagnosticHeaders(
            currentChannelLine.httpRequestHeaders(Configs.videoPlayerHeaders.toHeaders()),
            userAgent,
        )
        val sessionHeaders = redirectHeaders
        val mediaSource = getMediaSource(resolvedContentType, uri) { responseUri ->
            val responseHttpUrl = responseUri.toString().substringBefore('#').toHttpUrlOrNull()
            val redirectedAddress = responseUri.takeIf {
                entryHttpUrl != null && responseHttpUrl != null && responseHttpUrl != entryHttpUrl
            }?.toDiagnosticAddress()
            val additionalHeaders = entryHeaders.withDiagnosticHeaders(
                responseHttpUrl?.let(sessionHeaders::headersFor).orEmpty(),
            )
            coroutineScope.launch(Dispatchers.Main.immediate) {
                if (addressRequestId != playbackAddressRequestId) return@launch
                if (metadata.redirectedAddress != redirectedAddress || metadata.additionalHeaders != additionalHeaders) {
                    metadata = metadata.copy(redirectedAddress = redirectedAddress, additionalHeaders = additionalHeaders)
                    triggerMetadata(metadata)
                }
            }
        }?.let {
            // The live default must remain intact for returning from native DVR to live.
            SampleStatsMediaSource(it, ::subtitlePreviewFor, playbackRange.takeUnless { ChannelPlayback.isNative(currentChannelLine) })
        }
        statsSource = mediaSource

        if (mediaSource != null) {
            contentTypeAttempts[resolvedContentType] = true
            triggerPrepared()
        }
        metadata = metadata.copy(
            originalAddress = uri.toDiagnosticAddress().ifEmpty { null },
            redirectedAddress = null,
            additionalHeaders = entryHeaders,
        )
        triggerMetadata(metadata)

        if (mediaSource != null) {
            if (playbackRange != null) {
                pendingPlaybackPositionAt = playbackPositionAt ?: playbackRange!!.sourceStartAt
                videoPlayer.playWhenReady = false
                if (ChannelPlayback.isNative(currentChannelLine)) videoPlayer.setMediaSource(mediaSource)
                else videoPlayer.setMediaSource(mediaSource, 0L)
            } else {
                videoPlayer.setMediaSource(mediaSource)
            }
            subtitleTracksReady = true
            videoPlayer.prepare()
            startMemorySampling()
            if (playbackRange == null) videoPlayer.playWhenReady = playbackShouldPlay
        }
    }

    private fun playbackWindow(): Timeline.Window? {
        val timeline = videoPlayer.currentTimeline
        if (timeline.isEmpty) return null
        return timeline.getWindow(videoPlayer.currentMediaItemIndex, Timeline.Window())
            .takeUnless { it.isPlaceholder }
    }

    private fun Timeline.Window.startAtOrNull(): Long? =
        windowStartTimeMs.takeUnless { it == C.TIME_UNSET }

    private fun applyPendingPlaybackPosition() {
        val range = playbackRange ?: return
        val target = pendingPlaybackPositionAt ?: return
        val window = playbackWindow() ?: return
        val native = ChannelPlayback.isNative(currentChannelLine)
        val position = if (native) {
            dvrWindow?.takeIf { it.contains(target) }?.let { target - it.startAt }
        } else range.windowPosition(target, window.startAtOrNull(),
            window.durationMs.takeIf { it != C.TIME_UNSET })
        if (position == null || (!window.isSeekable && position > 0)) {
            playbackUnavailable = true
            pendingPlaybackPositionAt = null
            videoPlayer.pause()
            cancelPlaybackMonitoring()
            triggerBuffering(false)
            triggerError(PlaybackException.PLAYBACK_UNAVAILABLE)
            return
        }
        pendingPlaybackPositionAt = null
        if (native) playbackRange = null // From here all seeks use the live manifest clock.
        playbackPositionAt = range.absolutePosition(position, window.startAtOrNull())
        if (videoPlayer.currentPosition != position) videoPlayer.seekTo(position)
        videoPlayer.playWhenReady = playbackShouldPlay
    }

    private fun rememberPlaybackPosition() {
        val range = playbackRange ?: return
        if (pendingPlaybackPositionAt != null || playbackEnded || playbackUnavailable) return
        playbackWindow()?.let {
            playbackPositionAt = range.absolutePosition(videoPlayer.currentPosition, it.startAtOrNull())
        }
    }

    private fun retryPlayback(error: androidx.media3.common.PlaybackException) {
        if (playbackUnavailable || playbackEnded) return
        if (++playbackRetryCount > 2) {
            videoPlayer.pause()
            cancelPlaybackMonitoring()
            triggerBuffering(false)
            triggerError(PlaybackException.fromCause(
                error.errorCodeName.replace("ERROR_CODE", "MEDIA3_ERROR"), error.errorCode, error))
            return
        }
        // Reload the stable source URL (including playseek), then resume its saved UTC position.
        // This also allows an authenticated redirect to obtain a fresh destination URL.
        prepare()
    }

    private fun finishPlayback(at: Long? = null) {
        val range = playbackRange ?: return
        val end = (at ?: range.endAt).coerceIn(range.startAt, range.endAt)
        playbackEnded = true
        playbackShouldPlay = false
        playbackPositionAt = end
        videoPlayer.pause()
        triggerCurrentPosition(end)
        triggerBuffering(false)
        cancelPlaybackMonitoring()
    }

    private val playerListener = object : Player.Listener {
        override fun onMetadata(metadata: Media3Metadata) {
            for (index in 0 until metadata.length()) {
                val frame = metadata[index] as? PrivFrame ?: continue
                if (frame.owner != AribCaptionPacket.OWNER) continue
                val controller = aribCaptions ?: AribCaptionController(
                    positionMs = { videoPlayer.currentPosition },
                    onTracksChanged = { updateSubtitleMetadata() },
                    onCues = { triggerCues(ImmutableList.copyOf(it)) },
                ).also { aribCaptions = it }
                controller.consume(frame.owner, frame.privateData)
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                clearCues()
                aribCaptions?.reset(keepSelection = true)
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            triggerResolution(videoSize.width, videoSize.height)
        }

        override fun onPlayerError(ex: androidx.media3.common.PlaybackException) {
            if (playbackRange != null && ex.errorCode in setOf(
                    androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                    androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                )) {
                retryPlayback(ex)
                return
            }
            when (ex.errorCode) {
                // 如果是直播加载位置错误，尝试重新播放
                androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> {
                    videoPlayer.seekToDefaultPosition()
                    videoPlayer.prepare()
                }

                // 当解析容器不支持时，尝试使用其他解析容器
                androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> {
                    // An explicit hint must not be retried indefinitely as the same source
                    // while recording another fallback type as attempted.
                    if (Media3ContentType.explicit(currentChannelLine.manifestType) != null) {
                        triggerError(PlaybackException.fromCause("ERROR_UNSUPPORTED_TYPE", 10002, ex))
                        return
                    }
                    videoPlayer.currentMediaItem?.localConfiguration?.uri?.let {
                        if (contentTypeAttempts[C.CONTENT_TYPE_HLS] != true) {
                            prepare(C.CONTENT_TYPE_HLS)
                        } else if (contentTypeAttempts[C.CONTENT_TYPE_DASH] != true) {
                            prepare(C.CONTENT_TYPE_DASH)
                        } else if (contentTypeAttempts[C.CONTENT_TYPE_RTSP] != true) {
                            prepare(C.CONTENT_TYPE_RTSP)
                        } else if (contentTypeAttempts[C.CONTENT_TYPE_OTHER] != true) {
                            prepare(C.CONTENT_TYPE_OTHER)
                        } else {
                            triggerError(PlaybackException.fromCause("ERROR_UNSUPPORTED_TYPE", 10002, ex))
                        }
                    }
                }

                androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED -> {
                    val mimeType = (ex as? ExoPlaybackException)?.rendererFormat?.sampleMimeType
                    val audio = mimeType != null && MimeTypes.isAudio(mimeType)
                    val video = mimeType != null && MimeTypes.isVideo(mimeType)
                    if ((!audio && !video) || softwareDecodePreferred ||
                        (audio && audioDecoderFallback) || (video && videoDecoderFallback)) {
                        triggerError(
                            PlaybackException.fromCause(
                                ex.errorCodeName.replace("ERROR_CODE", "MEDIA3_ERROR"),
                                ex.errorCode, ex
                            )
                        )
                    } else {
                        if (audio) audioDecoderFallback = true
                        if (video) videoDecoderFallback = true
                        reInitPlayer()
                    }
                }

                else -> {
                    triggerError(
                        PlaybackException.fromCause(
                            ex.errorCodeName.replace("ERROR_CODE", "MEDIA3_ERROR"),
                            ex.errorCode, ex
                        )
                    )
                }
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            updateDvrWindow()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackUnavailable) return
            if (playbackState == Player.STATE_BUFFERING) {
                triggerError(null)
                triggerBuffering(true)
            } else if (playbackState == Player.STATE_READY) {
                // Wait for the first prepared period. A seek during placeholder resolution
                // can still be overridden by Media3 before the tracks are selected.
                updateDvrWindow()
                applyPendingPlaybackPosition()
                if (playbackUnavailable || pendingPlaybackPositionAt != null) return
                triggerReady()
                triggerDuration(playbackRange?.durationMs ?: videoPlayer.duration)

                updatePositionJob?.cancel()
                updatePositionJob = coroutineScope.launch {
                    while (true) {
                        val range = playbackRange
                        if (range != null && !playbackEnded && pendingPlaybackPositionAt == null) {
                            rememberPlaybackPosition()
                            val position = playbackPositionAt ?: range.sourceStartAt
                            triggerCurrentPosition(position)
                            if (!range.continuous && position >= range.endAt) finishPlayback()
                        } else if (range == null) {
                            val liveOffset = videoPlayer.currentLiveOffset
                            triggerCurrentPosition(if (liveOffset != C.TIME_UNSET)
                                System.currentTimeMillis() - liveOffset else videoPlayer.currentPosition)
                        }
                        delay(500)
                    }
                }
            }

            if (playbackState != Player.STATE_BUFFERING) {
                triggerBuffering(false)
            }

            if (playbackState == Player.STATE_ENDED) {
                if (playbackRange != null) {
                    if (pendingPlaybackPositionAt != null || playbackEnded) return
                    // The native clock may overshoot at EOS (especially without renderers).
                    // Resume from the manifest/window boundary, not the late callback position.
                    val window = playbackWindow()
                    val endPosition = window?.durationMs?.takeIf { it != C.TIME_UNSET && it >= 0 }
                        ?: videoPlayer.currentPosition
                    val range = playbackRange!!
                    val actualEnd = range.absolutePosition(endPosition, window?.startAtOrNull())
                    playbackPositionAt = actualEnd
                    if (range.continuous) {
                        playbackEnded = true
                        cancelPlaybackMonitoring()
                        val playlist = (videoPlayer.currentManifest as? HlsManifest)?.mediaPlaylist
                        val position = if (playlist != null && playlist.hasEndTag) {
                            range.continuationAt(actualEnd, playlist.tags, playlist.segments.size,
                                (playlist.segments.lastOrNull()?.durationUs ?: 0L) / 1_000L)
                        } else actualEnd
                        playbackPositionAt = position
                        triggerCurrentPosition(position)
                        triggerPlaybackWindowEnded(position)
                    } else finishPlayback(playbackPositionAt)
                }
                else {
                    videoPlayer.seekToDefaultPosition()
                    videoPlayer.prepare()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            triggerIsPlayingChanged(isPlaying)
        }

        override fun onRenderedFirstFrame() {
            triggerFirstFrame()
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (subtitleTracksReady) applyMediaTracks(tracks)
            metadata = metadata.copy(
                videoTracks = emptyList(),
                audioTracks = emptyList(),
                subtitleTracks = emptyList()
            )
            triggerMetadata(metadata)

            val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            val videoFormats = videoGroups
                .flatMap { group ->
                    List(group.mediaTrackGroup.length) { trackIndex ->
                        group.mediaTrackGroup
                            .getFormat(trackIndex)
                            .toVideoMetadata()
                            .copy(isSelected = group.isTrackSelected(trackIndex))
                    }
                }
                .mapIndexed { index, metadata ->
                    metadata.copy(index = index)
                }

            metadata = metadata.copy(
                videoTracks = videoFormats,
                supportsAdaptiveVideo = videoGroups.any { it.canAdaptVideo() },
            )

            val audioFormats = videoPlayer.currentTracks.groups
                .filter { it.mediaTrackGroup.type == C.TRACK_TYPE_AUDIO }
                .flatMap { group ->
                    List(group.mediaTrackGroup.length) { trackIndex ->
                        group.mediaTrackGroup
                            .getFormat(trackIndex)
                            .toAudioMetadata()
                            .copy(isSelected = group.isTrackSelected(trackIndex))
                    }
                }
                .mapIndexed { index, metadata ->
                    metadata.copy(index = index)
                }

            metadata = metadata.copy(audioTracks = audioFormats)

            updateSubtitleMetadata()
        }

        override fun onCues(cueGroup: CueGroup) {
            if (subtitleTracksReady && aribCaptions?.selectedIndex == null &&
                subtitleSelection?.let { it.track == null } != true
            ) triggerCues(cueGroup.cues)
        }
    }

    private fun subtitleTracks(): List<Metadata.Subtitle> {
        val aribSelection = aribCaptions?.selectedIndex
        val default = trackSelector.defaultSubtitle(metadata.audioTracks.firstOrNull { it.isSelected == true }?.language)
        val defaultIndex = default?.tracks?.firstOrNull()
        val nativeTracks = videoPlayer.currentTracks.groups
            .filter { it.mediaTrackGroup.type == C.TRACK_TYPE_TEXT }
            .flatMap { group ->
                List(group.mediaTrackGroup.length) { trackIndex ->
                    group.mediaTrackGroup.getFormat(trackIndex).toSubtitleMetadata(group.isTrackSupported(trackIndex))
                        .copy(
                            isSelected = aribSelection == null && group.isTrackSelected(trackIndex),
                            isDefault = default != null && default.group == group.mediaTrackGroup && defaultIndex == trackIndex,
                        )
                }
            }.mapIndexed { index, metadata -> metadata.copy(index = index) }

        return nativeTracks + aribCaptions?.tracks.orEmpty().map { track ->
            Metadata.Subtitle(
                index = track.index, isSelected = track.index == aribSelection,
                mimeType = AribCaptionPacket.MIME_TYPE, language = track.language, label = track.label,
                selectionKey = SubtitleTrackKey(id = track.index.toString(), language = track.language,
                    label = track.label, mimeType = AribCaptionPacket.MIME_TYPE, service = -track.index),
            )
        }
    }

    private fun updateSubtitleMetadata() {
        if (!subtitleTracksReady || applyingSubtitleSelection) return
        var tracks = subtitleTracks()
        val selection = subtitleSelection
        val key = selection?.track
        if (key != null) {
            val candidates = tracks.filter { it.selectionKey != null }
            val manual = manualSubtitleTrack?.let { saved ->
                candidates.firstOrNull { it.index == saved.index && it.selectionKey == saved.selectionKey }
            }
            val match = manual ?: key.findIn(candidates.mapNotNull { it.selectionKey }, selection.lineId == subtitleLineId)
                ?.let(candidates::get)
            if (applySubtitleTrack(match)) tracks = subtitleTracks()
        }
        metadata = metadata.copy(subtitleTracks = tracks, subtitle = tracks.firstOrNull { it.isSelected == true })
        triggerMetadata(metadata)
    }

    private fun Int.fromIndexFindTrack(type: @C.TrackType Int): Pair<TrackGroup, Int> {
        val groups = videoPlayer.currentTracks.groups
            .filter { group -> group.mediaTrackGroup.type == type }
            .map { it.mediaTrackGroup }

        var trackCount = 0
        val group = groups.first { group ->
            trackCount += group.length
            this < trackCount
        }

        val trackIndex = this - (trackCount - group.length)

        return Pair(group, trackIndex)
    }

    private fun Format.toVideoMetadata(video: Metadata.Video? = null): Metadata.Video {
        return (video ?: Metadata.Video()).copy(
            width = width,
            height = height,
            color = colorInfo?.toVideoColor(),
            frameRate = frameRate,
            bitrate = bitrate,
            mimeType = sampleMimeType,
            codecs = codecs,
        )
    }

    private fun Format.toAudioMetadata(audio: Metadata.Audio? = null): Metadata.Audio {
        val av3aHeader = customData as? Av3aHeader
        val isAv3a = sampleMimeType == Av3aHeader.MIME_TYPE
        return (audio ?: Metadata.Audio()).copy(
            channels = channelCount,
            channelsLabel = when {
                av3aHeader != null -> "菁彩声 ${av3aHeader.badgeLayoutLabel}"
                isAv3a -> "菁彩声"
                else -> null
            },
            channelsBadgeLabel = av3aHeader?.badgeLayoutLabel,
            channelsDetailLabel = av3aHeader?.detailLayoutLabel,
            sampleRate = sampleRate,
            bitrate = bitrate,
            mimeType = sampleMimeType,
            language = language,
        )
    }

    private fun Format.toSubtitleMetadata(supported: Boolean): Metadata.Subtitle {
        return Metadata.Subtitle(
            bitrate = bitrate,
            mimeType = sampleMimeType,
            language = language,
            label = label,
            selectionKey = if (supported) SubtitleTrackKey(
                id = id, language = language, label = label,
                mimeType = if (sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES) codecs ?: sampleMimeType else sampleMimeType,
                roleFlags = roleFlags, forced = (selectionFlags and C.SELECTION_FLAG_FORCED) != 0,
                service = accessibilityChannel.takeUnless { it == Format.NO_VALUE },
            ) else null,
        )
    }

    private val metadataListener = object : AnalyticsListener {
        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            metadata = metadata.copy(video = format.toVideoMetadata(metadata.video))
            triggerMetadata(metadata)
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            metadata = metadata.copy(
                video = (metadata.video ?: Metadata.Video()).copy(decoder = decoderName)
            )

            triggerMetadata(metadata)
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            metadata = metadata.copy(audio = format.toAudioMetadata(metadata.audio))
            triggerMetadata(metadata)
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            metadata = metadata.copy(
                audio = (metadata.audio ?: Metadata.Audio()).copy(decoder = decoderName)
            )

            triggerMetadata(metadata)
        }
    }

    private val eventLogger = EventLogger()

    override fun initialize() {
        super.initialize()
        videoPlayer.addListener(playerListener)
        videoPlayer.addAnalyticsListener(metadataListener)
        videoPlayer.addAnalyticsListener(eventLogger)
    }

    override fun release() {
        stopMemorySampling()
        playbackAddressRequestId++
        statsSource = null
        initialHlsResponse.close()
        aribCaptions?.close()
        aribCaptions = null
        playbackCookies.clear()
        redirectHeaders.clear()
        clearCues()
        onCuesListeners.clear()
        subtitlePreviewListener = null
        videoPlayer.removeListener(playerListener)
        videoPlayer.removeAnalyticsListener(metadataListener)
        videoPlayer.removeAnalyticsListener(eventLogger)
        videoPlayer.stop()
        videoPlayer.release()
        super.release()
    }

    override fun prepare(line: ChannelLine) {
        prepare(line, null)
    }

    override fun prepare(line: ChannelLine, playbackRange: PlaybackRange?) {
        prepare(line, playbackRange, null, null)
    }

    internal fun prepare(
        line: ChannelLine, playbackRange: PlaybackRange?, selection: ChannelSubtitleSelection?, lineId: String?,
        media: ChannelMediaTracks = ChannelMediaTracks(),
    ) {
        subtitleTracksReady = false
        subtitleSelection = selection
        subtitleLineId = lineId
        clearCues()
        if (Configs.videoPlayerStopPreviousMediaItem)
            videoPlayer.stop()

        contentTypeAttempts.clear()
        resetInitialHlsResponse()
        val nextLine = line.resolveHttpOptions()
        restoreMediaTracks(media)
        dvrWindow = null
        currentChannelLine = nextLine
        // A new channel/programme must not inherit another playback's authenticated session.
        // Internal reconnects and decoder fallback reuse the current jar.
        playbackCookies = PlaybackCookieJar()
        redirectHeaders = HttpRedirectHeaders()
        this.playbackRange = playbackRange
        playbackPositionAt = playbackRange?.sourceStartAt
        pendingPlaybackPositionAt = playbackRange?.sourceStartAt
        playbackShouldPlay = true
        playbackEnded = false
        playbackUnavailable = false
        playbackRetryCount = 0
        prepare(null)
    }

    override fun play() {
        playbackShouldPlay = true
        if (playbackUnavailable) return
        if (playbackEnded || videoPlayer.playerError != null) {
            if (playbackEnded) playbackPositionAt = playbackRange?.sourceStartAt
            playbackEnded = false
            playbackRetryCount = 0
            prepare()
        } else if (pendingPlaybackPositionAt == null) videoPlayer.play()
    }

    override fun pause() {
        playbackShouldPlay = false
        rememberPlaybackPosition()
        videoPlayer.pause()
        cancelPlaybackMonitoring()
    }

    override val positionIsAbsolute: Boolean
        get() = playbackRange != null || dvrWindow != null || videoPlayer.currentLiveOffset != C.TIME_UNSET

    override fun canSeekTo(position: Long): Boolean {
        val window = playbackWindow() ?: return false
        val range = playbackRange
        if (range != null && !range.continuous && position == range.endAt) return true
        if (!window.isSeekable) return false
        val duration = window.durationMs.takeIf { it != C.TIME_UNSET }
        val relative = if (range != null) {
            range.windowPosition(position, window.startAtOrNull(), duration) ?: return false
        } else if (positionIsAbsolute) {
            val start = window.startAtOrNull() ?: return false
            position - start
        } else position
        return relative >= 0 && (duration == null || relative < duration)
    }

    override fun seekTo(position: Long) {
        val range = playbackRange
        if (range == null) {
            // Live callbacks also report UTC; convert using the actual window, not the EPG start.
            val window = playbackWindow()
            val windowStart = window?.startAtOrNull() ?: if (positionIsAbsolute)
                System.currentTimeMillis() - videoPlayer.currentLiveOffset - videoPlayer.currentPosition
            else null
            val target = if (positionIsAbsolute && windowStart != null) position - windowStart else position
            videoPlayer.seekTo(target.coerceAtLeast(0))
        }
        else {
            playbackPositionAt = if (range.continuous) position.coerceAtLeast(range.startAt)
                else position.coerceIn(range.startAt, range.endAt)
            playbackEnded = false
            pendingPlaybackPositionAt = playbackPositionAt
            if (!range.continuous && playbackPositionAt == range.endAt) finishPlayback()
            else applyPendingPlaybackPosition()
        }
    }

    override fun setVolume(volume: Float) {
        videoPlayer.volume = volume
    }

    override fun getVolume(): Float {
        return videoPlayer.volume
    }

    private fun startMemorySampling() {
        val history = PlaybackHistory()
        memoryJob = coroutineScope.launch(Dispatchers.Main.immediate) {
            while (true) {
                val stats = statsSource?.stats(videoPlayer.isPlaying)
                val format = videoPlayer.videoFormat
                val sample = loadControl.sample(
                    SystemClock.elapsedRealtime(), videoPlayer.totalBufferedDuration,
                    stats?.videoBitrate ?: format?.bitrate?.takeIf { it > 0 },
                    stats?.audioBitrate ?: videoPlayer.audioFormat?.bitrate,
                    format?.width?.takeIf { it > 0 }, format?.height?.takeIf { it > 0 },
                    metadata.video?.decoder,
                )
                memorySample = sample
                memoryReport = history.record(sample)
                PlaybackCrashReport.latest = memoryReport
                delay(1000)
            }
        }
    }

    private fun stopMemorySampling() {
        memoryJob?.cancel()
        memoryJob = null
        memorySample = null
        if (PlaybackCrashReport.latest === memoryReport) PlaybackCrashReport.latest = null
        memoryReport = null
    }

    internal override fun realtimeStats(): RealtimeStats =
        (statsSource?.stats(videoPlayer.isPlaying) ?: RealtimeStats()).copy(memory = memorySample)

    override fun stop() {
        stopMemorySampling()
        dvrWindow = null
        playbackAddressRequestId++
        statsSource = null
        resetInitialHlsResponse()
        clearCues()
        videoPlayer.stop()
        updatePositionJob?.cancel()
        super.stop()
    }

    private fun resetInitialHlsResponse() {
        initialHlsResponse.close()
        initialHlsResponse = HlsInitialResponse()
    }

    private fun Tracks.Group.canAdaptVideo() = type == C.TRACK_TYPE_VIDEO && isAdaptiveSupported &&
        (0 until length).count { isTrackSupported(it) && getTrackFormat(it).bitrate > 0 } >= 2

    internal override fun lineSnapshot(): top.yogiczy.mytv.tv.ui.screensold.channelline.LineSnapshot? {
        val videos = mutableListOf<PlayableVideo>()
        val audios = mutableListOf<PlayableAudio>()
        val schemes = linkedSetOf<String>()
        for (group in videoPlayer.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO && group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val format = group.getTrackFormat(index)
                val default = format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0
                format.drmInitData?.schemeType?.uppercase()?.takeIf {
                    it in setOf("CENC", "CBCS", "CENS", "CBC1")
                }?.let(schemes::add)
                if (group.type == C.TRACK_TYPE_VIDEO) videos.add(PlayableVideo(format.toVideoMetadata(), default))
                else audios.add(PlayableAudio(format.toAudioMetadata(), default))
            }
        }
        if (!currentChannelLine.sampleAesKey.isNullOrBlank()) {
            schemes.add("SAMPLE-AES")
        }
        return trackSnapshot(
            videoPlayer.videoFormat?.toVideoMetadata(), videoPlayer.audioFormat?.toAudioMetadata(),
            videos, audios, metadata.subtitleTracks.filter { it.selectionKey != null },
            realtimeStats(), metadata.videoTrackMode, lineFormat, schemes.joinToString(" / ").ifBlank { null },
        )?.copy(dvrSeconds = dvrWindow?.seconds?.takeIf { it > 0 })
    }

    private fun Format.audioKey() = AudioTrackKey(
        language, label, sampleMimeType, roleFlags, channelCount, sampleRate, bitrate, subtitleLineId,
    )

    private fun Format.videoKey() = VideoTrackKey(
        width, height, sampleMimeType, roleFlags, frameRate, colorInfo?.colorTransfer, bitrate,
    )

    // Reset explicit overrides even when two channels reuse the same URL or track IDs.
    internal fun restoreMediaTracks(selection: ChannelMediaTracks) {
        mediaTracks = selection
        mediaCatalog = null
        val params = videoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setForceHighestSupportedBitrate(!selection.adaptive)
            .build()
        metadata = metadata.copy(videoTrackMode = VideoTrackMode.HIGHEST)
        videoPlayer.trackSelectionParameters = params
        if (subtitleTracksReady) {
            applyMediaTracks(videoPlayer.currentTracks)
            triggerMetadata(metadata)
        }
    }

    private fun applyMediaTracks(tracks: Tracks) {
        // ABR and manual selections also emit onTracksChanged. Only restore on a new catalogue.
        val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_VIDEO }
        val catalog = groups.map { it.mediaTrackGroup }
        if (catalog == mediaCatalog || catalog.isEmpty()) return
        mediaCatalog = catalog
        if (mediaTracks == ChannelMediaTracks()) return
        fun supported(type: Int) = groups.filter { it.type == type }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }
                .map { group.mediaTrackGroup to it }
        }
        val current = videoPlayer.trackSelectionParameters
        val builder = current.buildUpon()
        mediaTracks.audio?.let { key ->
            val options = supported(C.TRACK_TYPE_AUDIO)
            builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            key.findIn(options.map { (group, index) -> group.getFormat(index).audioKey() })?.let {
                val (group, index) = options[it]
                builder.setOverrideForType(TrackSelectionOverride(group, index))
            }
        }
        if (mediaTracks.video != null || mediaTracks.adaptive) {
            val options = supported(C.TRACK_TYPE_VIDEO)
            val index = mediaTracks.video?.findIn(options.map { (group, i) -> group.getFormat(i).videoKey() })
            val mode = when {
                mediaTracks.adaptive && groups.any { it.canAdaptVideo() } ->
                    VideoTrackMode.ADAPTIVE
                index != null -> VideoTrackMode.FIXED
                else -> VideoTrackMode.HIGHEST
            }
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setForceHighestSupportedBitrate(mode != VideoTrackMode.ADAPTIVE)
            if (index != null && mode == VideoTrackMode.FIXED) {
                val (group, i) = options[index]
                builder.setOverrideForType(TrackSelectionOverride(group, i))
            }
            metadata = metadata.copy(videoTrackMode = mode)
        }
        val updated = builder.build()
        if (updated != current) videoPlayer.trackSelectionParameters = updated
    }

    override fun selectVideoTrack(track: Metadata.Video?) {
        if (track?.index == null) {
            mediaTracks = mediaTracks.copy(video = null, adaptive = false)
            updateVideoTrackSelection(VideoTrackMode.DISABLED)
            return
        }

        val (group, trackIndex) = track.index.fromIndexFindTrack(C.TRACK_TYPE_VIDEO)
        mediaTracks = mediaTracks.copy(video = group.getFormat(trackIndex).videoKey(), adaptive = false)
        updateVideoTrackSelection(VideoTrackMode.FIXED, TrackSelectionOverride(group, trackIndex))
    }

    override fun setAdaptiveVideoTrackSelection(adaptive: Boolean) {
        mediaTracks = mediaTracks.copy(video = null, adaptive = adaptive)
        updateVideoTrackSelection(if (adaptive) VideoTrackMode.ADAPTIVE else VideoTrackMode.HIGHEST)
    }

    private fun updateVideoTrackSelection(mode: VideoTrackMode, trackOverride: TrackSelectionOverride? = null) {
        val selection = videoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, mode == VideoTrackMode.DISABLED)
            .setForceHighestSupportedBitrate(mode != VideoTrackMode.ADAPTIVE)
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        trackOverride?.let(selection::setOverrideForType)
        videoPlayer.trackSelectionParameters = selection.build()
        metadata = metadata.copy(videoTrackMode = mode)
        triggerMetadata(metadata)
    }

    override fun selectAudioTrack(track: Metadata.Audio?) {
        if (track?.index == null) {
            mediaTracks = mediaTracks.copy(audio = null)
            videoPlayer.trackSelectionParameters = videoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()

            return
        }

        val (group, trackIndex) = track.index.fromIndexFindTrack(C.TRACK_TYPE_AUDIO)
        mediaTracks = mediaTracks.copy(audio = group.getFormat(trackIndex).audioKey())

        videoPlayer.trackSelectionParameters = videoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group, trackIndex))
            .build()
    }

    override fun selectSubtitleTrack(track: Metadata.Subtitle?) {
        selectSubtitleTrackForMemory(track)
    }

    internal fun selectSubtitleTrackForMemory(track: Metadata.Subtitle?): ChannelSubtitleSelection? {
        if (!subtitleTracksReady) return null
        val selected = track?.let { requested ->
            subtitleTracks().firstOrNull {
                it.index == requested.index && it.selectionKey != null && it.selectionKey == requested.selectionKey
            } ?: return null
        }
        val selection = ChannelSubtitleSelection(selected?.selectionKey, subtitleLineId.takeIf { selected != null })
        manualSubtitleTrack = selected
        subtitleSelection = selection
        applySubtitleTrack(selected, disabled = selected == null)
        updateSubtitleMetadata()
        return selection
    }

    internal fun restoreSubtitleSelection(selection: ChannelSubtitleSelection?) {
        if (subtitleSelection == selection) return
        subtitleSelection = selection
        manualSubtitleTrack = null
        if (!subtitleTracksReady) return
        if (selection?.track == null) applySubtitleTrack(null, disabled = selection != null)
        updateSubtitleMetadata()
    }

    private fun applySubtitleTrack(track: Metadata.Subtitle?, disabled: Boolean = false): Boolean {
        val aribIndex = track?.takeIf { it.mimeType == AribCaptionPacket.MIME_TYPE }?.index
        val current = videoPlayer.trackSelectionParameters
        val updated = current.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disabled || aribIndex != null)
        if (track?.index != null && aribIndex == null) {
            val (group, trackIndex) = track.index.fromIndexFindTrack(C.TRACK_TYPE_TEXT)
            updated.setOverrideForType(TrackSelectionOverride(group, trackIndex))
        }
        val parameters = updated.build()
        val changed = parameters != current || aribCaptions?.selectedIndex != aribIndex
        applyingSubtitleSelection = true
        try {
            if (changed) clearCues()
            if (parameters != current) videoPlayer.trackSelectionParameters = parameters
            aribCaptions?.select(aribIndex)
        } finally {
            applyingSubtitleSelection = false
        }
        return changed
    }

    override fun setVideoSurfaceView(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        videoPlayer.setVideoSurfaceView(surfaceView)
    }

    override fun setVideoTextureView(textureView: TextureView) {
        this.textureView = textureView
        videoPlayer.setVideoTextureView(textureView)
    }
}
