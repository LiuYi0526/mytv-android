package top.yogiczy.mytv.tv.ui.screensold.videoplayer.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec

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
