package top.yogiczy.mytv.tv.ui.utils

import top.yogiczy.mytv.core.data.repositories.epg.EpgUpdateProgress
import top.yogiczy.mytv.core.util.utils.humanizeBytes

internal fun EpgUpdateProgress.label(): String = when (stage) {
    EpgUpdateProgress.Stage.PREPARING -> "正在连接…"
    EpgUpdateProgress.Stage.DOWNLOADING -> totalBytes?.let { total ->
        val percent = (bytesRead.toDouble() / total * 100).toInt().coerceIn(0, 100)
        "下载 $percent%（${bytesRead.humanizeBytes()} / ${total.humanizeBytes()}）"
    } ?: "已下载 ${bytesRead.humanizeBytes()}"
    EpgUpdateProgress.Stage.PARSING -> "正在解析节目单…"
    EpgUpdateProgress.Stage.SAVING -> "正在保存节目单…"
    EpgUpdateProgress.Stage.LOADING -> "正在加载节目单…"
    EpgUpdateProgress.Stage.COMPLETE -> "更新完成"
}
