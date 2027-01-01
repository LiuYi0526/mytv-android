package top.yogiczy.mytv.tv

import android.app.Application
import android.content.Intent
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.util.DebugLogger
import io.sentry.Hint
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid
import okhttp3.OkHttpClient
import top.yogiczy.mytv.core.data.AppData
import top.yogiczy.mytv.core.data.network.TrustAllSSLSocketFactory
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackCrashReport
import java.util.UUID
import kotlin.system.exitProcess

class MyTVApplication : Application(), SingletonImageLoader.Factory {
    // Leave room for the crash intent even if ART just failed a tiny allocation.
    @Volatile private var crashReserve: ByteArray? = ByteArray(256 * 1024)

    override fun onCreate() {
        super.onCreate()

        initSentry()
        crashHandle()
        AppData.init(applicationContext)
        UnsafeTrustManager.enableUnsafeTrustManager()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // Coil 2 cache metadata cannot be read by Coil 3, so start from a fresh directory.
        Thread { cacheDir.resolve("image_cache").deleteRecursively() }.start()

        return ImageLoader.Builder(context)
            .logger(DebugLogger())
            .components {
                // Coil 3 serves disk hits without revalidating origin cache headers, so cached
                // logos still show when a slow or offline logo host would make Coil 2 fail.
                add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache_v3"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    private val imageHttpClient by lazy {
        // Logo hosts in IPTV playlists often use self-signed or mismatched certificates.
        OkHttpClient.Builder()
            .sslSocketFactory(TrustAllSSLSocketFactory.sslSocketFactory, TrustAllSSLSocketFactory.trustManager)
            .hostnameVerifier { _, _ -> true }
            .build()
    }

    private fun initSentry() {
        SentryAndroid.init(this) { options ->
            options.environment = BuildConfig.BUILD_TYPE
            options.dsn = BuildConfig.SENTRY_DSN
            options.tracesSampleRate = 1.0
            options.beforeSend =
                SentryOptions.BeforeSendCallback { event: SentryEvent, _: Hint ->
                    if (event.level == null) event.level = SentryLevel.FATAL

                    if (BuildConfig.DEBUG) return@BeforeSendCallback null
                    if (SentryLevel.ERROR != event.level && SentryLevel.FATAL != event.level) return@BeforeSendCallback null
                    if (event.exceptions?.any { ex -> ex.type?.contains("Http") == true } == true) return@BeforeSendCallback null

                    event
                }
        }

        var sentryDeviceId: String? = null
        @Suppress("UnstableApiUsage")
        Sentry.withScope { scope ->
            sentryDeviceId = scope.options.distinctId
        }
        Globals.deviceId = sentryDeviceId?.takeIf { it.isNotBlank() } ?: localDeviceId()
    }

    private fun localDeviceId(): String {
        val file = noBackupFilesDir.resolve("device-id")
        val savedId = runCatching { file.readText() }.getOrNull()
        return savedId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().also { id ->
            runCatching { file.writeText(id) }
        }
    }

    private fun crashHandle() {
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            crashReserve = null
            val report = PlaybackCrashReport.latest
            if (throwable !is OutOfMemoryError) {
                throwable.printStackTrace()
                Sentry.captureException(throwable)
            }

            val intent = Intent(this, CrashHandlerActivity::class.java).apply {
                putExtra("error_message", throwable.message?.take(4096) ?: throwable.javaClass.name)
                putExtra("playback_memory", report)
                val trace = try {
                    throwable.stackTraceToString().take(32768)
                } catch (_: OutOfMemoryError) {
                    throwable.javaClass.name
                }
                putExtra("error_stacktrace", trace)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)

            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(1)
        }
    }
}
