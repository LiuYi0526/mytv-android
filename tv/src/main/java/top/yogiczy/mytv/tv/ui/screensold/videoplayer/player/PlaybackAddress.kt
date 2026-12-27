package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine

private val sensitiveHeader = Regex(
    "auth|cookie|token|secret|session|password|credential|signature|api[-_]?key|access[-_]?key",
    RegexOption.IGNORE_CASE,
)

/** Show the effective UA and explicit headers, never the cookie jar or automatic authentication. */
internal fun ChannelLine.diagnosticHeaders(
    headers: Map<String, String>,
    userAgent: String,
): Map<String, String> {
    if (!playableUrl.startsWith("http://", true) && !playableUrl.startsWith("https://", true)) return emptyMap()
    return mapOf("User-Agent" to userAgent).withDiagnosticHeaders(
        headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
    )
}

internal fun Map<String, String>.withDiagnosticHeaders(overrides: Map<String, String>): Map<String, String> {
    if (overrides.isEmpty()) return this
    return toMutableMap().apply {
        overrides.forEach { (name, value) ->
            val key = if (name.equals("User-Agent", ignoreCase = true)) "User-Agent" else name
            keys.removeAll { it != key && it.equals(key, ignoreCase = true) }
            put(key, if (sensitiveHeader.containsMatchIn(name)) "••••" else value)
        }
    }
}

internal fun Uri.toDiagnosticAddress(): String = buildString {
    scheme?.let { append(it).append(':') }
    if (!isHierarchical) {
        append('…')
        return@buildString
    }
    encodedAuthority?.let { append("//").append(it.substringAfterLast('@')) }
    encodedPath?.let { append(it) }
    encodedQuery?.let { append('?').append(it) }
}

@OptIn(UnstableApi::class)
internal fun DataSource.Factory.observePlaybackEntry(entry: Uri, onResponse: (Uri) -> Unit): DataSource.Factory =
    DataSource.Factory {
        val upstream = createDataSource()
        object : DataSource by upstream {
            override fun open(dataSpec: DataSpec): Long {
                val length = upstream.open(dataSpec)
                if (dataSpec.uri == entry) upstream.uri?.let(onResponse)
                return length
            }
        }
    }
