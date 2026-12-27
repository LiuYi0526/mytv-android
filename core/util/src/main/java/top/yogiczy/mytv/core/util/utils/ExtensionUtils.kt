package top.yogiczy.mytv.core.util.utils

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.max

fun Long.humanizeMs(): String {
    return when (this) {
        in 0..<60_000 -> "${this / 1000}秒"
        in 60_000..<3_600_000 -> "${this / 60_000}分钟"
        in 3_600_000..<86_400_000 -> "${this / 3_600_000}小时"
        else -> "${this / 86_400_000}天"
    }
}

fun Long.humanizeBytes(): String {
    return when (this) {
        in 0..<1024 -> "${this}B"
        in 1024..<1048576 -> "${this / 1024}KB"
        in 1048576..<1073741824 -> "${this / 1048576}MB"
        else -> "${this / 1073741824}GB"
    }
}

fun String.isIPv6(): Boolean {
    val urlPattern = Pattern.compile(
        "^((http|https)://)?(\\[[0-9a-fA-F:]+])(:[0-9]+)?(/.*)?$"
    )
    return urlPattern.matcher(this).matches()
}

fun String.compareVersion(version2: String): Int {
    fun parseVersion(version: String): Pair<List<Int>, List<String>?> {
        val normalized = version.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val mainParts = normalized.split("-", limit = 2)
        val versionNumbers = mainParts[0].split(".").map { it.toIntOrNull() ?: 0 }
        val preReleaseParts = mainParts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.split(".")
        return versionNumbers to preReleaseParts
    }

    fun comparePreRelease(parts1: List<String>?, parts2: List<String>?): Int {
        if (parts1 == null && parts2 == null) return 0
        if (parts1 == null) return 1
        if (parts2 == null) return -1

        val maxLen = maxOf(parts1.size, parts2.size)
        for (i in 0 until maxLen) {
            val id1 = parts1.getOrNull(i) ?: return -1
            val id2 = parts2.getOrNull(i) ?: return 1
            if (id1 == id2) continue
            val num1 = id1.toLongOrNull()
            val num2 = id2.toLongOrNull()
            val cmp = when {
                num1 != null && num2 != null -> num1.compareTo(num2)
                num1 != null -> -1
                num2 != null -> 1
                else -> id1.compareTo(id2)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    val (v1, preRelease1) = parseVersion(this)
    val (v2, preRelease2) = parseVersion(version2)
    val maxLength = maxOf(v1.size, v2.size)

    for (i in 0 until maxLength) {
        val part1 = v1.getOrElse(i) { 0 }
        val part2 = v2.getOrElse(i) { 0 }
        if (part1 > part2) return 1
        if (part1 < part2) return -1
    }

    return comparePreRelease(preRelease1, preRelease2)
}

fun String.urlHost(): String {
    return this.split("://").getOrElse(1) { "" }.split("/").firstOrNull() ?: this
}

fun Context.actionView(url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        startActivity(intent)
    }
}

fun String.toHeaders(): Map<String, String> {
    return runCatching {
        lines().associate {
            val (key, value) = it.split(":", limit = 2)
            key.trim() to value.trim()
        }
    }.getOrElse { emptyMap() }
}

fun String.headersValid(): Boolean {
    if (isBlank()) return true

    return lines().all { line ->
        val parts = line.split(":", limit = 2)
        parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()
    }
}

fun Int.humanizeBitrate(base: Int = 1000, unitSeparator: String = ""): String {
    return when (val value = max(0, this)) {
        in 0..<base -> "$value${unitSeparator}bps"
        in base..<base * base -> "${value / base}${unitSeparator}Kbps"

        else -> "${String.format(Locale.getDefault(), "%.2f", value.toFloat() / base / base)}${unitSeparator}Mbps"
    }
}

fun Int.humanizeAudioChannels(): String {
    return when (this) {
        1 -> "单声道"
        2 -> "立体声"
        3 -> "2.1 声道"
        4 -> "4.0 四声道"
        5 -> "5.0 环绕声"
        6 -> "5.1 环绕声"
        7 -> "6.1 环绕声"
        8 -> "7.1 环绕声"
        10 -> "7.1.2 杜比全景声"
        12 -> "7.1.4 杜比全景声"
        else -> "${this}声道"
    }
}

fun String.humanizeLanguage(): String {
    return when (this.lowercase()) {
        "zh" -> "中文"
        "chs" -> "简体中文"
        "en" -> "英语"
        else -> this
    }
}

fun String.ensureSuffix(suffix: String): String {
    return if (endsWith(suffix)) this else "$this$suffix"
}
