package top.yogiczy.mytv.tv.ui.screensold.videoplayer

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Only for JPEGs produced by Bitmap.compress. Preserve the gain map and replace the primary XMP. */
internal class MotionHeader(jpeg: ByteArray) {
    var start = 2
        private set
    var end = 2
        private set
    private val buffer = ByteBuffer.wrap(jpeg)
    private var mpBase = 0
    private var entries = 0
    private var gainLength = 0

    init {
        var pos = 2
        while (pos + 4 < jpeg.size && jpeg[pos].toInt() == -1) {
            val tag = jpeg[pos + 1].toInt() and 255
            if (tag == 0xda || tag == 0xd9) break
            val size = buffer.getShort(pos + 2).toInt() and 65535
            require(size >= 2 && pos + 2 + size <= jpeg.size)
            if (tag == 0xe1 && size > 31 && String(jpeg, pos + 4, 29, Charsets.US_ASCII) == "http://ns.adobe.com/xap/1.0/\u0000") {
                start = pos
                end = pos + size + 2
            }
            if (tag == 0xe2 && size >= 10 && buffer.getInt(pos + 4) == 0x4d504600) mpBase = pos + 8
            pos += size + 2
        }
        if (mpBase != 0) {
            // MPF uses TIFF-relative offsets. The first entry describes the base JPEG, the second the gain map.
            if (buffer.getShort(mpBase).toInt() == 0x4949) buffer.order(ByteOrder.LITTLE_ENDIAN)
            val directory = mpBase + buffer.getInt(mpBase + 4)
            repeat(buffer.getShort(directory).toInt() and 65535) { index ->
                val tag = directory + 2 + index * 12
                if ((buffer.getShort(tag).toInt() and 65535) == 0xb002 && buffer.getInt(tag + 4) == 32) {
                    entries = mpBase + buffer.getInt(tag + 8)
                    gainLength = buffer.getInt(entries + 20)
                }
            }
            require(entries > 0 && gainLength > 0 && mpBase + buffer.getInt(entries + 24) == jpeg.size - gainLength)
        }
    }

    val hdrVersion get() = if (gainLength == 0) "" else
        "xmlns:hdrgm=\"http://ns.adobe.com/hdr-gain-map/1.0/\" hdrgm:Version=\"1.0\" "

    val gainItem get() = if (gainLength == 0) "" else
        """<rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="image/jpeg" Item:Semantic="GainMap" Item:Length="$gainLength"/></rdf:li>"""

    fun updateIndex(newSize: Int) {
        if (entries == 0) return
        val delta = newSize - (end - start)
        buffer.putInt(entries + 4, buffer.getInt(entries + 4) + delta)
        if (mpBase < start) buffer.putInt(entries + 24, buffer.getInt(entries + 24) + delta)
    }
}
