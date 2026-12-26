package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavorite
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.matchDetails
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineDetails
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassBottomSheetDefaults
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class ChannelDetailsTarget(val channel: Channel, val favorite: ChannelFavorite? = null)

@Composable
internal fun MobileChannelDetailsSheet(
    target: ChannelDetailsTarget?,
    settings: SettingsViewModel,
    epgList: EpgList,
    nowMillis: Long,
    onPlay: (Channel) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = remember(target) { LazyListState() }
    MobileGlassBottomSheet(
        show = target != null,
        title = "频道详情",
        // Keep the scrollbar at the sheet edge and inset only the list items.
        insideMargin = DpSize.Zero,
        scrollOffset = state::sheetScrollOffset,
        onDismissRequest = onDismiss,
    ) { headerPadding ->
        if (target == null) return@MobileGlassBottomSheet
        val channel = target.channel
        val active = settings.iptvSourceCurrent
        val sourceName = target.favorite?.iptvSourceName?.ifBlank { null } ?: active.name
        val currentSource = sourceName == active.name
        val source = if (currentSource) active else settings.iptvSourceList.all.firstOrNull { it.name == sourceName }
        val group = target.favorite?.groupName?.ifBlank { null } ?: channel.groupName
        val colors = MiuixTheme.colorScheme
        val zone = remember { ZoneId.systemDefault() }
        val guideEnabled = settings.epgEnable && currentSource
        val match = remember(target, epgList, guideEnabled, nowMillis / 60_000L) {
            epgList.matchDetails(channel, guideEnabled, nowMillis, zone)
        }
        val programmes = remember(target, epgList, guideEnabled, nowMillis / 60_000L) {
            if (guideEnabled) epgList.match(channel, nowMillis)?.programmeList else null
        }
        val live = programmes?.let { EpgDisplaySchedule.recent(it, nowMillis).now }
            ?.takeUnless { EpgDisplaySchedule.isPlaceholderTitle(it.title) }
        val next = remember(programmes, live, nowMillis / 60_000L) {
            programmes?.firstOrNull { it.startAt > nowMillis && !EpgDisplaySchedule.isPlaceholderTitle(it.title) }
        }
        val records by LinePlaybackCache.shared.records.collectAsState()
        var showMatch by remember { mutableStateOf(false) }
        var selectedIndex by remember { mutableIntStateOf(-1) }

        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .78f)
                .mobileSheetScrollBar(state, headerPadding),
            contentPadding = mobileSheetContentPadding(
                headerPadding, extraTop = 6.dp, horizontal = GlassBottomSheetDefaults.InsideMargin.width,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (settings.uiShowChannelLogo) {
                        MobileChannelLogo(channel, settings.iptvChannelLogoOverride, settings.iptvChannelLogoProvider,
                            Modifier.size(66.dp, 46.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(channel.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        val subtitle = listOfNotNull(
                            channel.no.takeIf { channel.index >= 0 },
                            sourceName.takeIf { it.isNotBlank() }, group.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
                    }
                }
            }
            if (channel.lineList.isNotEmpty()) {
                item {
                    GlassDialogButton(
                        onClick = {
                            onDismiss()
                            onPlay(channel)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        role = GlassDialogButtonRole.Primary,
                    ) {
                        Text(
                            text = "观看直播",
                            style = MiuixTheme.textStyles.button,
                            maxLines = 1,
                        )
                    }
                }
            }
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    if (guideEnabled) {
                        if (live != null) {
                            ChannelProgrammeRow("正在播出", live, zone, nowMillis)
                        } else if (programmes != null) {
                            Text("当前时段暂无节目", color = colors.onSurfaceVariantSummary,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp))
                        }
                        if (next != null) {
                            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                            val day = Instant.ofEpochMilli(next.startAt).atZone(zone).toLocalDate()
                            val label = if (day == today) "下一档" else "下一档 · ${day.monthValue}月${day.dayOfMonth}日"
                            ChannelProgrammeRow(label, next, zone)
                        }
                        ArrowPreference(
                            title = "节目单匹配", summary = match.summary,
                            onClick = { showMatch = true },
                        )
                    } else {
                        Text(if (currentSource) "节目单已关闭" else "切换到原订阅源后可查看节目单",
                            modifier = Modifier.padding(16.dp), color = colors.onSurfaceVariantSummary)
                    }
                }
            }
            item {
                Text("播放线路 · ${channel.lineList.size}", fontSize = 14.sp,
                    color = colors.onSurfaceVariantSummary, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            }
            itemsIndexed(channel.lineList) { index, line ->
                val snapshot = remember(source, line) { source?.lineCacheKey(line) }?.let { records[it] }
                val summary = buildList {
                    if (ChannelPlayback.isSupported(line)) add("支持回看")
                    if (snapshot == null) add("暂无播放记录")
                    else {
                        snapshot.format?.let { add(it) }
                        if (snapshot.badges.isNotEmpty()) add("上次记录 " + snapshot.badges.joinToString(" · "))
                    }
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    ArrowPreference(
                        title = line.name?.takeIf { it.isNotBlank() } ?: "线路 ${index + 1}",
                        summary = summary.joinToString(" · ").ifEmpty { null },
                        onClick = { selectedIndex = index },
                    )
                }
            }
        }
        MobileEpgMatchSheet(showMatch, onDismiss = { showMatch = false }) { match }
        val selected = channel.lineList.getOrNull(selectedIndex)
        var reveal by remember(selectedIndex) { mutableStateOf(false) }
        val snapshot = remember(source, selected) { selected?.let { source?.lineCacheKey(it) } }?.let { records[it] }
        val groups = remember(selectedIndex, selected, source, snapshot, reveal) {
            if (selected == null) emptyList()
            else lineDetails(selected, selectedIndex, source ?: IptvSource(name = sourceName), snapshot, null, reveal)
        }
        MobileLineDetailsSheet(groups, reveal, { reveal = !reveal }, { selectedIndex = -1 })
    }
}

@Composable
private fun ChannelProgrammeRow(label: String, programme: EpgProgramme, zone: ZoneId, nowMillis: Long? = null) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        Text("$label   ${formatTimeRange(programme, zone)}", fontSize = 13.sp,
            color = if (nowMillis != null) colors.primary else colors.onSurfaceVariantSummary)
        Text(programme.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        if (nowMillis != null) MobileProgrammeProgress(programme, nowMillis)
    }
}
