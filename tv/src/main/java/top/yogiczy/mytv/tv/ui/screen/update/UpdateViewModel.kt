package top.yogiczy.mytv.tv.ui.screen.update

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.git.GitRelease
import top.yogiczy.mytv.core.data.repositories.git.GitRepository
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.core.data.utils.Logger
import top.yogiczy.mytv.core.util.utils.Downloader
import top.yogiczy.mytv.core.util.utils.compareVersion
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import java.io.File

class UpdateViewModel : ViewModel() {
    private val log = Logger.create("UpdateViewModel")

    private val checkMutex = Mutex()
    var checkError by mutableStateOf<String?>(null)
        private set
    private var releaseSource = GitHubUpdateSource.DIRECT
    private var preferredMirrors = emptyList<GitHubUpdateSource>()

    private var _isUpdating by mutableStateOf(false)
    val isUpdating get() = _isUpdating

    private var _isUpdateAvailable by mutableStateOf(false)
    val isUpdateAvailable get() = _isUpdateAvailable

    private var _latestRelease by mutableStateOf(GitRelease())
    val latestRelease get() = _latestRelease

    var checkedChannel by mutableStateOf("")
        private set

    fun clearCheckedRelease() {
        checkError = null
        _isUpdateAvailable = false
        _latestRelease = GitRelease()
        checkedChannel = ""
    }


    suspend fun checkUpdate(
        currentVersion: String,
        channel: String,
        source: GitHubUpdateSource,
        measuredMirrors: List<GitHubUpdateSource>,
    ) = checkMutex.withLock {
        checkError = null
        _isUpdateAvailable = false
        checkedChannel = channel
        try {
            log.i("开始检查更新（${channel}）...")
            val releaseUrl = Constants.GIT_RELEASE_LATEST_URL[channel] ?: Constants.GIT_RELEASE_LATEST_URL.getValue("stable")
            _latestRelease = GitRepository().latestRelease(releaseUrl, source, measuredMirrors)
            releaseSource = source
            preferredMirrors = measuredMirrors
            _isUpdateAvailable = _latestRelease.version.compareVersion(currentVersion) > 0
            log.i("最新版本: ${_latestRelease.version}")
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            log.e("检查更新失败", ex)
            _latestRelease = GitRelease()
            checkError = ex.message ?: "检查更新失败"
        }
    }

    suspend fun downloadVerifiedUpdate(context: Context): File? {
        if (!_isUpdateAvailable || _isUpdating) return null
        val release = _latestRelease
        val source = releaseSource
        val mirrors = preferredMirrors
        _isUpdating = true

        return try {
            val expectedSha256 = release.requireApkSha256()
            log.i("开始下载更新...")
            Snackbar.show(
                "开始下载更新",
                leadingLoading = true,
                duration = 10_000,
                id = "downloadProcess",
            )

            val verifiedFile = withContext(Dispatchers.IO) {
                val download = File.createTempFile("update-", ".apk", context.cacheDir)
                try {
                    source.request(release.downloadUrl, mirrors) { address ->
                        Downloader.downloadTo(address, download.path, expectedSha256) {
                            Snackbar.show(
                                "正在下载更新: $it%",
                                leadingLoading = true,
                                duration = 10_000,
                                id = "downloadProcess",
                            )
                        }
                        verifyUpdateApk(context, download, release.version)
                    }
                    val verified = File(context.cacheDir, "verified-update.apk")
                    check(download.renameTo(verified)) { "无法保存已校验的更新包" }
                    verified
                } finally {
                    download.delete()
                }
            }

            Snackbar.show("更新包下载并校验成功", id = "downloadProcess")
            log.i("更新包下载并校验成功: ${release.version}")
            verifiedFile
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Snackbar.show(ex.message ?: "准备更新失败", type = SnackbarType.ERROR, id = "downloadProcess")
            log.e("准备更新失败", ex)
            null
        } finally {
            _isUpdating = false
        }
    }

    companion object {
        var instance: UpdateViewModel? = null
    }
}

val updateVM: UpdateViewModel
    @Composable get() = UpdateViewModel.instance ?: viewModel<UpdateViewModel>().also {
        UpdateViewModel.instance = it
    }
