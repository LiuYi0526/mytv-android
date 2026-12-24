package top.yogiczy.mytv.core.data.repositories.git

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import top.yogiczy.mytv.core.data.entities.git.GitRelease
import top.yogiczy.mytv.core.data.network.await
import top.yogiczy.mytv.core.data.repositories.git.parser.GitReleaseParser
import top.yogiczy.mytv.core.data.utils.Loggable
import java.util.concurrent.TimeUnit
import kotlin.time.TimeSource

/**
 * git数据获取
 */
class GitRepository : Loggable("GitRepository") {

    /**
     * 获取最新发行版
     */
    suspend fun latestRelease(
        url: String,
        source: GitHubUpdateSource = GitHubUpdateSource.DIRECT,
        preferred: List<GitHubUpdateSource> = emptyList(),
    ): GitRelease {
        log.d("获取最新发行版: $url")

        try {
            return fetchRelease(
                httpClient = client,
                url = url,
                source = source,
                preferred = preferred,
            )
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            log.e("获取最新发行版失败", ex)
            throw Exception("获取最新发行版失败，请检查网络连接", ex)
        }
    }

    suspend fun measureUpdateSources(url: String, onResult: (GitHubUpdateSource, Long?) -> Unit) = coroutineScope {
        require(GitHubUpdateSource.isOfficialUpdateManifest(url))
        for (source in GitHubUpdateSource.entries.filter { it != GitHubUpdateSource.AUTO }) {
            launch {
                val start = TimeSource.Monotonic.markNow()
                val latency = try {
                    fetchRelease(
                        httpClient = probeClient,
                        url = url,
                        source = source,
                        noCache = true,
                    )
                    start.elapsedNow().inWholeMilliseconds
                } catch (ex: CancellationException) {
                    throw ex
                } catch (_: Exception) {
                    null
                }
                onResult(source, latency)
            }
        }
    }

    private suspend fun fetchRelease(
        httpClient: OkHttpClient,
        url: String,
        source: GitHubUpdateSource,
        preferred: List<GitHubUpdateSource> = emptyList(),
        noCache: Boolean = false,
    ): GitRelease {
        val parser = GitReleaseParser.instances.first { it.isSupport(url) }
        return withContext(Dispatchers.IO) {
            source.request(url, preferred) { address ->
                val request = Request.Builder()
                    .url(address)
                    .apply { if (noCache) cacheControl(CacheControl.FORCE_NETWORK) }
                    .build()
                httpClient.newCall(request).await().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    val body = checkNotNull(response.body)
                    check(!body.source().request(2L * 1024 * 1024 + 1)) { "更新清单过大" }
                    parser.parse(body.string()).also { release ->
                        if (GitHubUpdateSource.isOfficialUpdateManifest(url)) {
                            check(GitHubUpdateSource.isOfficialUpdateAsset(release.downloadUrl)) {
                                "安装包地址与发布仓库不一致"
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        val client = OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()

        val probeClient = client.newBuilder()
            .dispatcher(Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 16
            })
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .callTimeout(3500, TimeUnit.MILLISECONDS)
            .build()
    }
}
