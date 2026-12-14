package top.yogiczy.mytv.tv.ui.screen.update

import android.content.Context
import android.content.pm.PackageInfo
import androidx.core.content.pm.PackageInfoCompat
import java.io.File

@Suppress("DEPRECATION")
internal fun verifyUpdateApk(context: Context, file: File, expectedVersion: String) {
    // Android verifies signing compatibility during installation. Only read package metadata here.
    val packageManager = context.packageManager
    val installed = packageManager.getPackageInfo(context.packageName, 0)
    val update = checkNotNull(packageManager.getPackageArchiveInfo(file.path, 0)) {
        "无法读取更新包，文件可能不完整"
    }
    verifyUpdateMetadata(installed, update, expectedVersion)
}

internal fun verifyUpdateMetadata(installed: PackageInfo, update: PackageInfo, expectedVersion: String) {
    check(update.packageName == installed.packageName) { "更新包与当前应用的包名不一致" }
    check(update.versionName == expectedVersion) { "更新包版本与更新清单不一致" }
    check(PackageInfoCompat.getLongVersionCode(update) > PackageInfoCompat.getLongVersionCode(installed)) {
        "更新包版本没有高于当前版本"
    }
}
