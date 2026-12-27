package top.yogiczy.mytv.core.data.repositories.git

import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.yogiczy.mytv.core.data.utils.Constants

enum class GitHubUpdateSource(val host: String = "", val manifestOnly: Boolean = false) {
    DIRECT,
    AUTO,
    PROXY_ORG("gh-proxy.org"),
    PROXY_COM("gh-proxy.com"),
    GEEKERTAO("ghfile.geekertao.top"),
    GHFAST("ghfast.top"),
    THREE_W("gh.3w.pm"),
    CORS_ISTEED("cors.isteed.cc"),
    PROXY_NET("ghproxy.net"),
    RAW_GITHACK("raw.githack.com", manifestOnly = true),
    RAWCDN_GITHACK("rawcdn.githack.com", manifestOnly = true),
    GITHACK("githack.com", manifestOnly = true),
    ;

    fun urls(original: String, preferred: List<GitHubUpdateSource> = emptyList()): List<String> {
        val manifest = isOfficialUpdateManifest(original)
        if (!manifest && !isOfficialUpdateAsset(original) && !componentAsset.matches(original)) return listOf(original)
        if (this == AUTO || (manifestOnly && !manifest)) {
            val measuredMirrors = preferred.filter { it.host.isNotEmpty() && (manifest || !it.manifestOnly) }.take(2)
            return (listOf(DIRECT) + measuredMirrors + listOf(PROXY_ORG, PROXY_COM))
                .distinct().map { it.address(original) }
        }
        return listOf(address(original))
    }

    private fun address(original: String): String = when {
        host.isEmpty() -> original
        manifestOnly -> checkNotNull(original.toHttpUrlOrNull()).newBuilder().host(host).build().toString()
        else -> "https://$host/$original"
    }

    suspend fun <T> request(
        original: String,
        preferred: List<GitHubUpdateSource> = emptyList(),
        attempt: suspend (String) -> T,
    ): T {
        val candidates = urls(original, preferred)
        for (candidate in candidates.dropLast(1)) {
            try {
                return attempt(candidate)
            } catch (ex: CancellationException) {
                throw ex
            } catch (_: Exception) {
                // Try the next configured route after a failed request or invalid response.
            }
        }
        return attempt(candidates.last())
    }

    companion object {
        private val componentAsset = Regex(
            Regex.escape(Constants.APP_REPO + "/releases/download/component-") + "[a-zA-Z0-9.-]+/[a-zA-Z0-9._-]+\\.bin"
        )
        private val releaseBase = (Constants.APP_REPO + "/releases/download/").toHttpUrlOrNull()!!

        fun isOfficialUpdateManifest(url: String): Boolean = url in Constants.GIT_RELEASE_LATEST_URL.values

        fun isOfficialUpdateAsset(url: String): Boolean {
            val target = url.toHttpUrlOrNull() ?: return false
            return target.isHttps && target.host == releaseBase.host && target.port == releaseBase.port &&
                target.username.isEmpty() && target.password.isEmpty() &&
                target.encodedPath.startsWith(releaseBase.encodedPath) &&
                target.pathSegments.last().endsWith(".apk", ignoreCase = true)
        }
    }
}
