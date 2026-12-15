package top.yogiczy.mytv.core.data.repositories.git

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.utils.Constants
import java.io.IOException

class GitHubUpdateSourceTest {
    private val manifest = Constants.GIT_RELEASE_LATEST_URL.getValue("stable")
    private val betaManifest = Constants.GIT_RELEASE_LATEST_URL.getValue("beta")
    private val apk = Constants.APP_REPO + "/releases/download/v1.3.0/liuguang.apk"
    private val betaApk = Constants.APP_REPO + "/releases/download/ci/liuguang-tv-1.4.1-ci.3.20398f9-arm64-v8a.apk"

    @Test fun onlyMirrorsOfficialManifestAndReleaseAssets() {
        assertEquals(listOf(manifest), GitHubUpdateSource.DIRECT.urls(manifest))
        assertEquals(listOf("https://gh-proxy.org/$manifest"), GitHubUpdateSource.PROXY_ORG.urls(manifest))
        assertEquals(listOf("https://gh-proxy.com/$apk"), GitHubUpdateSource.PROXY_COM.urls(apk))
        assertTrue(GitHubUpdateSource.isOfficialUpdateAsset(apk))
        for (url in listOf(
            "https://github.com/other/project/releases/download/v1.3.0/liuguang.apk",
            apk.replace("https:", "http:"),
            apk.replace("github.com", "github.com.example.invalid"),
            apk.replace("github.com", "github.com:8443"),
        )) {
            assertFalse(GitHubUpdateSource.isOfficialUpdateAsset(url))
            assertEquals(listOf(url), GitHubUpdateSource.AUTO.urls(url))
        }
    }

    @Test fun autoTriesDirectFirstAndStopsAtTheFirstSuccessfulMirror() = runBlocking {
        val requests = mutableListOf<String>()
        val response = GitHubUpdateSource.AUTO.request(manifest) {
            requests += it
            if (it == manifest) throw IOException("direct route unavailable")
            "verified response"
        }
        assertEquals("verified response", response)
        assertEquals(listOf(manifest, "https://gh-proxy.org/$manifest"), requests)
    }

    @Test fun cancellingDirectRequestDoesNotStartAMirrorRequest() = runBlocking {
        val requests = mutableListOf<String>()
        val result = runCatching {
            GitHubUpdateSource.AUTO.request(manifest) {
                requests += it
                throw CancellationException("left the page")
            }
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(listOf(manifest), requests)
    }

    @Test fun fullMirrorsCanRewriteBothOfficialUrlsAndGithackOnlyRewritesTheManifest() {
        val sources = GitHubUpdateSource.entries.filter { it.host.isNotEmpty() }
        assertEquals(10, sources.size)
        assertEquals(3, sources.count { it.manifestOnly })
        for (source in sources) {
            if (source.manifestOnly) {
                assertEquals(listOf(manifest.replace("raw.githubusercontent.com", source.host)), source.urls(manifest))
                assertEquals(apk, source.urls(apk).first())
                assertFalse(source.urls(apk).any { source.host in it })
            } else {
                assertEquals(listOf("https://${source.host}/$manifest"), source.urls(manifest))
                assertEquals(listOf("https://${source.host}/$apk"), source.urls(apk))
            }
        }
    }

    @Test fun measuredMirrorsAreTriedInOrderAfterDirectAndRawMirrorsAreSkippedForApks() {
        val ranking = listOf(GitHubUpdateSource.RAW_GITHACK, GitHubUpdateSource.GHFAST, GitHubUpdateSource.CORS_ISTEED)
        val auto = GitHubUpdateSource.AUTO
        assertEquals(listOf(manifest, manifest.replace("raw.githubusercontent.com", "raw.githack.com"),
            "https://ghfast.top/$manifest"), auto.urls(manifest, ranking).take(3))
        assertEquals(listOf(apk, "https://ghfast.top/$apk", "https://cors.isteed.cc/$apk"), auto.urls(apk, ranking).take(3))
    }

    @Test fun betaChannelManifestAndRollingPreReleaseApksWorkAcrossAllMirrors() {
        assertTrue(GitHubUpdateSource.isOfficialUpdateAsset(betaApk))
        val sources = GitHubUpdateSource.entries.filter { it.host.isNotEmpty() }
        for (source in sources) {
            if (source.manifestOnly) {
                assertEquals(
                    listOf(betaManifest.replace("raw.githubusercontent.com", source.host)),
                    source.urls(betaManifest),
                )
                assertEquals(betaApk, source.urls(betaApk).first())
                assertFalse(source.urls(betaApk).any { source.host in it })
            } else {
                assertEquals(listOf("https://${source.host}/$betaManifest"), source.urls(betaManifest))
                assertEquals(listOf("https://${source.host}/$betaApk"), source.urls(betaApk))
            }
        }
    }
}
