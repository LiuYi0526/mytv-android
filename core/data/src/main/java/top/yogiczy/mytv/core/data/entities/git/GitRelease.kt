package top.yogiczy.mytv.core.data.entities.git

/**
 * git版本信息
 */
data class GitRelease(
    val version: String = "0.0.0",
    val downloadUrl: String = "",
    val description: String = "",
    val sha256: String? = null,
) {
    fun requireApkSha256(): String {
        val digest = checkNotNull(sha256) { "更新清单缺少安装包 SHA-256，请重新检查更新" }
        check(digest.matches(Regex("[0-9a-fA-F]{64}"))) { "更新清单中的 SHA-256 格式无效" }
        return digest.lowercase()
    }
}
