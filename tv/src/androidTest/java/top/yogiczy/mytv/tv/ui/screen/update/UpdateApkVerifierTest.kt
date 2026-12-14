package top.yogiczy.mytv.tv.ui.screen.update

import android.content.pm.PackageInfo
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.util.utils.Downloader
import java.io.File
import java.security.MessageDigest

class UpdateApkVerifierTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun corruptedDownloadIsRejectedAndAutoRetriesWithAFreshDigest() {
        val file = File.createTempFile("test-update-", ".apk", context.cacheDir)
        try {
            MockWebServer().use { server ->
                val body = "0123456789abcdef".repeat(2048) + "end"
                val digest = MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).toHexString()
                server.enqueue(MockResponse().setBody(body.dropLast(1) + "X"))
                server.enqueue(MockResponse().setChunkedBody(body, 1500))
                val url = server.url("/app.apk").toString()
                val routes = mutableListOf<String>()
                val original = Constants.APP_REPO + "/releases/download/v1.4.0/app.apk"
                runBlocking {
                    GitHubUpdateSource.AUTO.request(original) { route ->
                        routes += route
                        Downloader.downloadTo(url, file.path, digest, null)
                    }
                }
                assertEquals(listOf(original, "https://gh-proxy.org/$original"), routes)
                assertEquals(body, file.readText())
            }
        } finally {
            file.delete()
        }
    }

    @Suppress("DEPRECATION")
    private fun info(code: Int, name: String = context.packageName) = PackageInfo().apply {
        packageName = name
        versionCode = code
        versionName = "1.4.0"
    }

    @Test fun acceptsNewerVersionWithoutReadingSignatures() {
        verifyUpdateMetadata(info(130), info(140), "1.4.0")
    }

    @Test fun rejectsWrongPackageOrManifestVersionAndNonIncreasingCodes() {
        val installed = info(130)
        for (update in listOf(info(140, "other.package"), info(130), info(129))) {
            assertThrows(IllegalStateException::class.java) { verifyUpdateMetadata(installed, update, "1.4.0") }
        }
        assertThrows(IllegalStateException::class.java) { verifyUpdateMetadata(installed, info(140), "1.5.0") }
    }

    @Test fun installedApkIsParsedButCannotBeReinstalledAsAnUpdate() {
        val apk = File(context.applicationInfo.sourceDir)
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName!!
        val error = assertThrows(IllegalStateException::class.java) { verifyUpdateApk(context, apk, version) }
        assertTrue(error.message.orEmpty().contains("没有高于"))
    }
}
