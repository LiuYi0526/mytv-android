package top.yogiczy.mytv.core.data.entities.epg

import java.time.Instant
import java.time.ZoneId
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.lookup
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource

/** Consecutive channel counts track provenance without retaining source URLs. */
data class GuideSource(val name: String, val count: Int, val status: GuideStatus) {
    companion object {
        fun from(source: EpgSource, count: Int, status: GuideStatus) = GuideSource(
            source.name.takeUnless { "://" in it }?.ifBlank { null } ?: "节目单", count, status,
        )
    }
}

enum class GuideStatus { LOADING, CACHE, READY, MISSING, FAILED, FALLBACK }

internal enum class MatchField(val summary: String) {
    ID("已通过 tvg-id 匹配"),
    ID_ALIAS("已通过 tvg-id 别名匹配"),
    TVG_NAME("已通过 tvg-name 匹配"),
    STANDARD_NAME("已通过标准频道名匹配"),
    NAME("已通过频道名匹配"),
}

data class EpgMatchDetails(val summary: String, val rows: List<Row> = emptyList()) {
    data class Row(val label: String, val value: String, val missed: Boolean = false)
}

private fun EpgList.sourceOf(match: Epg): String {
    var index = value.indexOfFirst { it === match }
    if (index >= 0) for (source in sources) {
        if (index < source.count) return source.name
        index -= source.count
    }
    return "来源未记录"
}

fun EpgList.matchDetails(
    channel: Channel, enabled: Boolean, at: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(),
): EpgMatchDetails {
    if (!enabled) return EpgMatchDetails("节目单已关闭")
    return lookup(channel) { field, candidates ->
        val match = EpgList.choose(candidates, at)
        if (match == null || field == null) {
            val summary = when {
                isInitializing || awaitingSnapshot -> "节目单加载中"
                sources.isNotEmpty() && sources.all { it.status == GuideStatus.FAILED } -> "节目单更新失败"
                sources.isEmpty() && isEmpty() -> "暂无节目单数据"
                else -> "未匹配"
            }
            return@lookup EpgMatchDetails(summary, listOf(
                EpgMatchDetails.Row("tvg-id", channel.epgId.ifBlank { "未设置" }),
                EpgMatchDetails.Row("tvg-name", channel.epgName.ifBlank { "未设置" }),
                EpgMatchDetails.Row("节目单来源", sources.joinToString("、") { it.name }.ifBlank { "来源未记录" }),
            ))
        }

        // Count by start date, just like the date tabs. Ignore display-only gap fillers.
        val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        var today = 0
        var total = 0
        for (programme in match.programmeList) {
            if (programme.endAt <= programme.startAt || EpgDisplaySchedule.isPlaceholderTitle(programme.title)) continue
            if (programme.startAt in start until end) today++
            total++
        }
        EpgMatchDetails(field.summary, buildList {
            if (field != MatchField.ID && field != MatchField.ID_ALIAS && channel.epgId.isNotBlank()) {
                add(EpgMatchDetails.Row("未命中 ID", channel.epgId, missed = true))
            }
            if ((field == MatchField.STANDARD_NAME || field == MatchField.NAME) && channel.epgName.isNotBlank()) {
                add(EpgMatchDetails.Row("未命中名称", channel.epgName, missed = true))
            }
            val id = match.channelId.orEmpty()
            val name = match.channelList.firstOrNull { it.isNotBlank() && it != id }
            add(EpgMatchDetails.Row("匹配 ID", id.ifBlank { "未提供" }))
            add(EpgMatchDetails.Row("匹配名称", name ?: "未提供"))
            add(EpgMatchDetails.Row("节目单来源", sourceOf(match)))
            add(EpgMatchDetails.Row("节目数量", "今日 $today 个，共 $total 个"))
        })
    }
}
