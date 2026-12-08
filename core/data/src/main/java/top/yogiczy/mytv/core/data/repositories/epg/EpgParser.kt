package top.yogiczy.mytv.core.data.repositories.epg

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.utils.ChannelAlias
import top.yogiczy.mytv.core.data.utils.Loggable
import java.io.InputStream
import kotlin.time.measureTimedValue

object EpgParser : Loggable("EpgParser") {
    suspend fun fromXml(inputStream: InputStream, logStages: Boolean = false): EpgList = withContext(Dispatchers.IO) {
        try {
            log.d("开始解析节目单xml...")
            val onTiming = if (logStages) { timing: XmltvParser.Timing ->
                log.i(
                    "XMLTV 分段计时 xmlScanUs=${timing.scanNanos / 1_000} textUs=${timing.textNanos / 1_000} " +
                        "timestampUs=${timing.timestampNanos / 1_000} buildUs=${timing.buildNanos / 1_000} " +
                        "sortedChannels=${timing.channelsNeedingSort}/${timing.channelsWithProgrammes}",
                )
            } else null
            val result = measureTimedValue {
                inputStream.use { stream ->
                    XmltvParser(Xml.newPullParser(), ChannelAlias::standardChannelName).parse(stream, onTiming)
                }
            }
            log.i("节目单xml解析完成", null, result.duration)
            result.value
        } catch (ex: Exception) {
            log.e("节目单xml解析失败", ex)
            throw ex
        }
    }
}
