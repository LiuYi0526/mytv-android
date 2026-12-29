package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Bitmap.photoJpeg(): ByteArray = ByteArrayOutputStream().use {
    check(compress(Bitmap.CompressFormat.JPEG, 95, it))
    it.toByteArray()
}

internal fun savePlaybackPhoto(context: Context, jpeg: ByteArray, video: File? = null, coverUs: Long = 0L) {
    val now = System.currentTimeMillis()
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date(now))
    val name = "LiuguangTV_" + stamp + if (video == null) ".jpg" else "_MP.jpg"
    fun write(output: OutputStream) = output.buffered().use {
        if (video == null) it.write(jpeg) else writeMotionPhoto(it, jpeg, video, coverUs)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.DATE_TAKEN, now)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/流光TV")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            write(checkNotNull(resolver.openOutputStream(uri)))
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    } else {
        @Suppress("DEPRECATION")
        val album = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "流光TV")
        check(album.isDirectory || album.mkdirs())
        val file = File(album, name)
        val temp = File.createTempFile(".capture", ".tmp", album)
        try {
            write(temp.outputStream())
            check(temp.renameTo(file))
        } finally {
            temp.delete()
        }
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf("image/jpeg"), null)
    }
}
