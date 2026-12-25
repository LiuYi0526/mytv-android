package top.yogiczy.mytv.tv

import android.app.KeyguardManager
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.media.PlaybackControllerTimeline
import top.yogiczy.mytv.core.data.utils.DeviceTilt
import top.yogiczy.mytv.core.data.utils.Logger
import top.yogiczy.mytv.core.data.utils.UiLayoutMode
import top.yogiczy.mytv.core.data.utils.classifySensorDegrees
import top.yogiczy.mytv.core.data.utils.resolveAutoFullscreenTarget
import top.yogiczy.mytv.core.data.utils.shouldUseMobilePortrait
import top.yogiczy.mytv.tv.ui.App
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.mobile.MobileApp
import top.yogiczy.mytv.tv.ui.mobile.MobileBackNavigation
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screen.timingclose.LocalTimingCloseViewModel
import top.yogiczy.mytv.tv.ui.screen.timingclose.TimingCloseViewModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.utlis.HttpServer
import top.yogiczy.mytv.tv.utlis.MediaPlaybackAction
import top.yogiczy.mytv.tv.utlis.SystemMediaControls
import kotlin.system.exitProcess

internal val LocalPictureInPictureHost = staticCompositionLocalOf<MainActivity?> { null }

internal class ChannelPlaybackControls(
    val player: VideoPlayerState,
    val isCurrentDestination: () -> Boolean,
    val channelName: () -> String,
    val programmeTimelineAt: (Long) -> Pair<EpgProgramme?, PlaybackControllerTimeline>,
    val logoUrls: () -> List<String>,
    val previousChannel: () -> Unit,
    val nextChannel: () -> Unit,
    val isFavorite: () -> Boolean?,
    val toggleFavorite: () -> Unit,
    val stopPlayback: () -> Unit,
)

class MainActivity : ComponentActivity() {
    private val timingCloseViewModel: TimingCloseViewModel by viewModels()
    private val supportsLockScreenPlayback get() =
        resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK != Configuration.UI_MODE_TYPE_TELEVISION
    private val systemMediaControls by lazy(LazyThreadSafetyMode.NONE) {
        SystemMediaControls(this, lifecycleScope, supportsLockScreenPlayback, ::handleMediaAction)
    }
    internal var channelPlaybackControls by mutableStateOf<ChannelPlaybackControls?>(null)
    internal var playbackInPictureInPicture by mutableStateOf(false)
        private set
    private var playbackActivityStarted by mutableStateOf(false)
    private val pipLog = Logger.create("PlaybackPiP")
    private val supportsPip by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
    private var screenLocked by mutableStateOf(true)
    private var autoPipRegistered = false
    private var lockScreenPlayback by mutableStateOf<ChannelPlaybackControls?>(null)
    private var backgroundAudioPlayback by mutableStateOf<ChannelPlaybackControls?>(null)
    private val backgroundPlayback get() = backgroundAudioPlayback ?: lockScreenPlayback
    private var pausedInBackground: VideoPlayerState? = null
    private var activeMobilePortrait by mutableStateOf(false)
    private var showRemoteTvEscapePrompt by mutableStateOf(false)
    private var remoteTvEscapeDismissedInSession by mutableStateOf(false)
    private var pendingRemoteEscapeConfirmUp = false
    private var pendingRemoteEscapeDismissUp = false
    private var switchToTvLandscapeCallback: (() -> Unit)? = null

    private val mediaActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            MediaPlaybackAction.entries.firstOrNull { it.broadcastAction == intent.action }
                ?.let(::handleMediaAction)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenLocked = intent.action == Intent.ACTION_SCREEN_OFF || isDeviceLocked()
            if (lockScreenPlayback == null || intent.action == Intent.ACTION_SCREEN_OFF) return
            lifecycleScope.launch {
                // Let the returning activity resume before handling an unlock to the launcher.
                delay(250)
                val playback = lockScreenPlayback ?: return@launch
                if (!isDeviceLocked()) {
                    if (!playbackActivityStarted) pauseForBackground(playback.player)
                    lockScreenPlayback = null
                }
            }
        }
    }

    private fun handleMediaAction(action: MediaPlaybackAction) {
        val playback = channelPlaybackControls ?: return
        val player = playback.player
        val inBackground = backgroundPlayback === playback
        if (!playbackActivityStarted && !inBackground) return
        if (!playback.isCurrentDestination() ||
            (!player.hasControllableMedia && !playbackInPictureInPicture && !inBackground)
        ) return
        when (action) {
            MediaPlaybackAction.BACKGROUND_AUDIO -> if (playbackInPictureInPicture) {
                backgroundAudioPlayback = playback
                if (!moveTaskToBack(true)) backgroundAudioPlayback = null
            }
            MediaPlaybackAction.PLAY -> if (!player.playRequested) player.play()
            MediaPlaybackAction.PAUSE -> if (player.playRequested) player.pause()
            MediaPlaybackAction.PREVIOUS_CHANNEL -> playback.previousChannel()
            MediaPlaybackAction.NEXT_CHANNEL -> playback.nextChannel()
            MediaPlaybackAction.ADD_FAVORITE -> if (playback.isFavorite() == false) playback.toggleFavorite()
            MediaPlaybackAction.REMOVE_FAVORITE -> if (playback.isFavorite() == true) playback.toggleFavorite()
            MediaPlaybackAction.OPEN_PLAYER -> systemMediaControls.openPlayer()
            MediaPlaybackAction.STOP -> {
                backgroundAudioPlayback = null
                lockScreenPlayback = null
                playback.stopPlayback()
                systemMediaControls.clear()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedOrientation = if (shouldUseMobilePortrait(Configs.uiLayoutMode)) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        ContextCompat.registerReceiver(
            this,
            mediaActionReceiver,
            IntentFilter().apply { MediaPlaybackAction.entries.forEach { addAction(it.broadcastAction) } },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            // These protected broadcasts can come from a privileged system process.
            ContextCompat.RECEIVER_EXPORTED,
        )
        observeSystemMediaControls()

        lifecycleScope.launch {
            timingCloseViewModel.status.collect { status ->
                if (status.hasExpired) closeApp()
            }
        }

        setContent {
            val settingsViewModel = settingsVM
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && supportsPip) {
                LaunchedEffect(settingsViewModel) {
                    // Publish while foregrounded, before the launcher starts the swipe-to-home animation.
                    snapshotFlow {
                        val state = pipState(settingsViewModel.appPipEnable, screenLocked)
                        val auto = state.autoEnter(Build.VERSION.SDK_INT)
                        auto to (if (auto || playbackInPictureInPicture) state.playRequested else null)
                    }.collect { (auto, playing) ->
                        if (autoPipRegistered || auto || playing != null) {
                            updatePictureInPicture(auto, playing == true)
                        }
                    }
                }
            }
            val useMobilePortrait = shouldUseMobilePortrait(settingsViewModel.uiLayoutMode)
            var mobileFullscreen by rememberSaveable { mutableStateOf(false) }
            var mobileAutoRotateAllowed by remember { mutableStateOf(false) }
            var statusBarDarkBackground by remember { mutableStateOf(true) }
            val isDarkTheme = isSystemInDarkTheme()

            var systemAutoRotateEnabled by remember {
                mutableStateOf(
                    Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                )
            }
            DisposableEffect(Unit) {
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        systemAutoRotateEnabled =
                            Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                    }
                }
                contentResolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                    false,
                    observer,
                )
                onDispose {
                    contentResolver.unregisterContentObserver(observer)
                }
            }

            val currentFullscreen by rememberUpdatedState(mobileFullscreen)
            val currentAutoRotateAllowed by rememberUpdatedState(
                useMobilePortrait &&
                    mobileAutoRotateAllowed &&
                    systemAutoRotateEnabled &&
                    !playbackInPictureInPicture
            )
            DisposableEffect(useMobilePortrait, playbackActivityStarted) {
                if (!useMobilePortrait || !playbackActivityStarted) {
                    onDispose { }
                } else {
                    var lastTilt: DeviceTilt? = null
                    val orientationListener = object : OrientationEventListener(this@MainActivity) {
                        override fun onOrientationChanged(orientation: Int) {
                            val newTilt = classifySensorDegrees(orientation, lastTilt)
                            val target = resolveAutoFullscreenTarget(
                                previousTilt = lastTilt,
                                newTilt = newTilt,
                                currentFullscreen = currentFullscreen,
                                autoRotateAllowed = currentAutoRotateAllowed,
                            )
                            lastTilt = newTilt
                            if (target != null) {
                                mobileFullscreen = target
                            }
                        }
                    }
                    if (orientationListener.canDetectOrientation()) {
                        orientationListener.enable()
                    }
                    onDispose {
                        orientationListener.disable()
                    }
                }
            }

            LaunchedEffect(useMobilePortrait) {
                if (!useMobilePortrait) {
                    mobileFullscreen = false
                    showRemoteTvEscapePrompt = false
                    pendingRemoteEscapeConfirmUp = false
                    pendingRemoteEscapeDismissUp = false
                }
            }

            val hideSystemBars = !useMobilePortrait || mobileFullscreen || playbackInPictureInPicture
            val targetOrientation = when {
                !useMobilePortrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                mobileFullscreen -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }

            SideEffect {
                activeMobilePortrait =
                    useMobilePortrait && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !playbackInPictureInPicture
                switchToTvLandscapeCallback = {
                    showRemoteTvEscapePrompt = false
                    pendingRemoteEscapeConfirmUp = false
                    pendingRemoteEscapeDismissUp = false
                    settingsViewModel.uiLayoutMode = UiLayoutMode.TV_LANDSCAPE
                    Snackbar.show("已切换为电视横屏界面")
                }
                WindowCompat.setDecorFitsSystemWindows(window, false)
                if (!isInPictureInPictureMode && requestedOrientation != targetOrientation) {
                    requestedOrientation = targetOrientation
                }
                if (hideSystemBars) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                } else {
                    window.clearFlags(
                        WindowManager.LayoutParams.FLAG_FULLSCREEN or
                            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                            WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION,
                    )
                    window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                    @Suppress("DEPRECATION")
                    run {
                        window.statusBarColor = android.graphics.Color.TRANSPARENT
                        window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                        window.isStatusBarContrastEnforced = false
                    }
                }
                WindowCompat.getInsetsController(window, window.decorView).let { insetsController ->
                    if (hideSystemBars) {
                        insetsController.hide(WindowInsetsCompat.Type.statusBars())
                        insetsController.hide(WindowInsetsCompat.Type.navigationBars())
                        insetsController.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    } else {
                        insetsController.show(WindowInsetsCompat.Type.statusBars())
                        insetsController.show(WindowInsetsCompat.Type.navigationBars())
                        insetsController.isAppearanceLightStatusBars = !statusBarDarkBackground
                        insetsController.isAppearanceLightNavigationBars = !statusBarDarkBackground
                    }
                }
            }

            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            CompositionLocalProvider(
                LocalTimingCloseViewModel provides timingCloseViewModel,
                LocalPictureInPictureHost provides this,
            ) {
                if (useMobilePortrait && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    MobileBackNavigation(settingsViewModel.uiMobilePredictiveBack) {
                        MobileApp(
                            settingsViewModel = settingsViewModel,
                            isFullscreen = mobileFullscreen,
                            showRemoteTvPrompt = showRemoteTvEscapePrompt,
                            onConfirmSwitchToTv = { switchToTvLandscapeCallback?.invoke() },
                            onDismissRemoteTvPrompt = {
                                showRemoteTvEscapePrompt = false
                                remoteTvEscapeDismissedInSession = true
                                pendingRemoteEscapeConfirmUp = false
                                pendingRemoteEscapeDismissUp = false
                            },
                            onFullscreenChange = { mobileFullscreen = it },
                            onAutoRotateAllowedChange = { mobileAutoRotateAllowed = it },
                            onStatusBarDarkBackgroundChange = { statusBarDarkBackground = it },
                            onBackPressed = ::closeApp,
                        )
                    }
                } else {
                    MyTvTheme {
                        App(
                            settingsViewModel = settingsViewModel,
                            onBackPressed = ::closeApp,
                        )
                    }
                }
            }
        }

        // Use the themed background only for startup. An opaque window clears areas that
        // playback does not cover, so a previous page cannot remain in the letterbox area.
        window.decorView.doOnPreDraw {
            window.setBackgroundDrawableResource(android.R.color.black)
        }

        HttpServer.startService(applicationContext)
    }

    private fun observeSystemMediaControls() {
        lifecycleScope.launch {
            snapshotFlow { playbackActivityStarted || backgroundPlayback != null }.collectLatest { enabled ->
                if (!enabled) {
                    systemMediaControls.clear()
                    return@collectLatest
                }
                coroutineScope {
                    var now by mutableLongStateOf(System.currentTimeMillis())
                    launch {
                        while (true) {
                            // Guide-based playback still advances when there is no native position.
                            delay(1_000 - now % 1_000)
                            now = System.currentTimeMillis()
                        }
                    }
                    snapshotFlow {
                        val playback = channelPlaybackControls ?: return@snapshotFlow null
                        val player = playback.player
                        val inBackground = backgroundPlayback === playback
                        if (!playbackActivityStarted && !inBackground) return@snapshotFlow null
                        if (!playback.isCurrentDestination() ||
                            (!player.hasControllableMedia && (!inBackground || player.error != null))
                        ) {
                            return@snapshotFlow null
                        }
                        val state = when {
                            !player.playRequested -> PlaybackState.STATE_PAUSED
                            player.isPlaying -> PlaybackState.STATE_PLAYING
                            else -> PlaybackState.STATE_BUFFERING
                        }
                        val (programme, timeline) = playback.programmeTimelineAt(now)
                        val progress = timeline.progressAt(now)
                        SystemMediaControls.State(
                            channelName = playback.channelName(),
                            programme = programme,
                            logoUrls = playback.logoUrls(),
                            playbackState = state,
                            progress = progress?.copy(elapsedMs = progress.elapsedMs / 1_000 * 1_000),
                            isFavorite = playback.isFavorite(),
                            inBackground = inBackground,
                        )
                    }.collect { state ->
                        if (state == null) systemMediaControls.clear() else systemMediaControls.publish(state)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        screenLocked = isDeviceLocked()
        playbackActivityStarted = true
    }

    override fun onResume() {
        super.onResume()
        screenLocked = isDeviceLocked()
        backgroundAudioPlayback = null
        lockScreenPlayback = null
        val paused = pausedInBackground
        pausedInBackground = null
        if (paused != null && channelPlaybackControls?.player === paused) paused.play()
    }

    override fun onStop() {
        val playback = channelPlaybackControls
        if (playback != null && supportsPip && Configs.appPipEnable) {
            pipLog.i("onStop inPip=$playbackInPictureInPicture auto=$autoPipRegistered locked=${isDeviceLocked()}")
        }
        val keepBackgroundAudio = !isFinishing && playback != null &&
            backgroundAudioPlayback === playback && playback.isCurrentDestination()
        if (!keepBackgroundAudio) backgroundAudioPlayback = null
        if (!keepBackgroundAudio && !isFinishing && supportsLockScreenPlayback &&
            playback != null && playback.isCurrentDestination() &&
            (playback.player.playRequested || lockScreenPlayback === playback) && isDeviceLocked()
        ) {
            lockScreenPlayback = playback
        } else {
            lockScreenPlayback = null
            if (!isFinishing && playback != null && !keepBackgroundAudio) pauseForBackground(playback.player)
        }
        playbackActivityStarted = false
        super.onStop()
    }

    private fun pauseForBackground(player: VideoPlayerState) {
        if (player.playRequested) {
            pausedInBackground = player
            player.pause()
        }
    }

    private fun isDeviceLocked(): Boolean =
        !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun closeApp() {
        systemMediaControls.clear()
        finish()
        exitProcess(0)
    }

    override fun onDestroy() {
        systemMediaControls.clear()
        unregisterReceiver(screenReceiver)
        unregisterReceiver(mediaActionReceiver)
        HttpServer.stopService(applicationContext)
        super.onDestroy()
    }

    private fun pipState(enabled: Boolean, locked: Boolean): PlaybackPip {
        val playback = channelPlaybackControls
        val player = playback?.player
        return PlaybackPip(
            enabled = enabled,
            onPlayer = playback?.isCurrentDestination?.invoke() == true,
            playerReady = player?.canEnterPictureInPicture == true,
            locked = locked,
            background = !playbackActivityStarted || backgroundPlayback != null,
            playRequested = player?.playRequested == true,
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun updatePictureInPicture(auto: Boolean, playing: Boolean) {
        try {
            setPictureInPictureParams(pictureInPictureParams(playing, auto))
            if (autoPipRegistered != auto) pipLog.i("自动进入=$auto")
            autoPipRegistered = auto
        } catch (e: RuntimeException) {
            pipLog.w("更新画中画参数失败 auto=$auto", e)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supportsPip || isFinishing) return
        val state = pipState(Configs.appPipEnable, isDeviceLocked())
        if (channelPlaybackControls != null) pipLog.i("离开播放页 auto=$autoPipRegistered $state")
        if (!state.enterOnLeave(Build.VERSION.SDK_INT, autoPipRegistered, isInPictureInPictureMode)) return
        try {
            val entered = enterPictureInPictureMode(pictureInPictureParams(state.playRequested, false))
            pipLog.i("手动请求画中画结果=$entered")
        } catch (e: RuntimeException) {
            pipLog.w("请求画中画失败", e)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pictureInPictureParams(playRequested: Boolean, auto: Boolean): PictureInPictureParams {
        val actions = listOf(
            MediaPlaybackAction.BACKGROUND_AUDIO,
            MediaPlaybackAction.forPlayback(playRequested),
            MediaPlaybackAction.NEXT_CHANNEL,
        ).map { action ->
            RemoteAction(action.icon(this), action.label, action.label, action.pendingIntent(this))
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(auto)
            }
            .build()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (activeMobilePortrait && (event.flags and KeyEvent.FLAG_SOFT_KEYBOARD) == 0) {
            val keyCode = event.keyCode
            if (showRemoteTvEscapePrompt) {
                when {
                    UiLayoutMode.isRemoteConfirmKey(keyCode) -> {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                            pendingRemoteEscapeConfirmUp = true
                        } else if (event.action == KeyEvent.ACTION_UP && pendingRemoteEscapeConfirmUp) {
                            pendingRemoteEscapeConfirmUp = false
                            switchToTvLandscapeCallback?.invoke()
                        }
                        return true
                    }
                    UiLayoutMode.isRemoteDismissKey(keyCode) -> {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                            pendingRemoteEscapeDismissUp = true
                        } else if (event.action == KeyEvent.ACTION_UP && pendingRemoteEscapeDismissUp) {
                            pendingRemoteEscapeDismissUp = false
                            showRemoteTvEscapePrompt = false
                            remoteTvEscapeDismissedInSession = true
                        }
                        return true
                    }
                    UiLayoutMode.isRemoteEscapeTriggerKey(keyCode) -> {
                        return true
                    }
                }
            } else if (!remoteTvEscapeDismissedInSession && UiLayoutMode.isRemoteEscapeTriggerKey(keyCode)) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    showRemoteTvEscapePrompt = true
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipLog.i("画中画状态=$isInPictureInPictureMode auto=$autoPipRegistered")
        playbackInPictureInPicture = isInPictureInPictureMode
    }
}
