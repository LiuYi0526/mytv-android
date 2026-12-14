package top.yogiczy.mytv.core.data.repositories.git.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import top.yogiczy.mytv.core.data.entities.git.GitRelease

/** Selects an APK for the device's OS ABI order, ignoring checksums and other release assets. */
internal object ReleaseManifest {
    private data class Apk(val name: String, val url: String, val sha256: String?)

    fun parse(data: String, supportedAbis: List<String>): GitRelease {
        val json = Json.parseToJsonElement(data).jsonObject
        val assets = json.getValue("assets").jsonArray.map { it.jsonObject }.mapNotNull { asset ->
            val url = asset["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val name = asset["name"]?.jsonPrimitive?.content ?: url.substringBefore('?').substringAfterLast('/')
            if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
            val sha256 = (asset["sha256"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            Apk(name, url, sha256)
        }
        val selected = supportedAbis.firstNotNullOfOrNull { abi ->
            assets.firstOrNull { it.name.contains(abi, ignoreCase = true) }
        } ?: assets.firstOrNull {
            it.name.contains("universal", ignoreCase = true) || it.name.contains("-all-", ignoreCase = true)
        } ?: error("没有适合当前设备架构的安装包")
        return GitRelease(
            version = json.getValue("tag_name").jsonPrimitive.content.removePrefix("v"),
            downloadUrl = selected.url,
            sha256 = selected.sha256,
            description = json["body"]?.jsonPrimitive?.content.orEmpty(),
        )
    }
}
