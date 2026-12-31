package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavorite
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.core.data.entities.epg.matchDetails
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.ui.screen.channels.components.resolveLogo
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.copyPlaybackAddress
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineDetails
import top.yogiczy.mytv.tv.ui.screensold.channelline.withCachedDvr
import top.yogiczy.mytv.tv.ui.theme.FavoriteStarColor
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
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
    onPlayLine: ((Channel, Int) -> Unit)? = null,
    onPlayCatchup: ((Channel, EpgProgramme) -> Unit)? = null,
    onToggleReserve: ((Channel, EpgProgramme) -> Unit)? = null,
    onToggleFavorite: ((Channel) -> Unit)? = null,
    reserveList: EpgProgrammeReserveList = settings.epgChannelReserveList,
    currentChannel: Channel = Channel.EMPTY,
    currentPlaybackProgramme: EpgProgramme? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
    playerLineIndex: Int? = null,
    playerLine: ChannelLine? = null,
    onDismiss: () -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(target) {
        if (target != null) state.scrollToItem(0)
    }
    MobileGlassBottomSheet(
        show = target != null,
        title = "频道详情",
        progressiveBlur = true,
        scrollOffset = { state.sheetScrollOffset() },
        onDismissRequest = onDismiss,
    ) { headerPadding ->
        if (target == null) return@MobileGlassBottomSheet
        val channel = target.channel
        val sender = LocalLinkSender.current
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
        val rawLogo = channel.logo?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedLogo = remember(channel, settings.iptvChannelLogoOverride, settings.iptvChannelLogoProvider) {
            if (!settings.iptvChannelLogoOverride || channel.epgName.isBlank()) null
            else channel.resolveLogo(true, settings.iptvChannelLogoProvider)?.trim()?.takeIf { it.isNotEmpty() }
        }
        val isFavorite = remember(settings.iptvChannelFavoriteList, channel) {
            settings.iptvChannelFavoriteList.any { it.channel == channel }
        }
        val records by LinePlaybackCache.shared.records.collectAsState()
        var showMatch by remember(target) { mutableStateOf(false) }
        var showSchedule by remember(target) { mutableStateOf(false) }
        var scheduleAnchor by remember(target) { mutableStateOf<EpgProgramme?>(null) }
        var selectedIndex by remember(target) { mutableIntStateOf(-1) }

        LazyColumn(
            overscrollEffect = null,
            state = state,
            modifier = Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .78f)
                .mobileSheetScrollBar(state, headerPadding).mobileOverScroll(),
            contentPadding = mobileSheetContentPadding(headerPadding, extraTop = 6.dp),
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
                    if (settings.iptvChannelFavoriteEnable && onToggleFavorite != null) {
                        IconButton(
                            onClick = { onToggleFavorite(channel) },
                            modifier = Modifier.size(42.dp),
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = if (isFavorite) "取消收藏" else "收藏频道",
                                tint = if (isFavorite) FavoriteStarColor else colors.onSurfaceVariantActions,
                            )
                        }
                    }
                }
            }
            if (channel.lineList.isNotEmpty()) {
                item {
                    if (sender != null && !sender.controlsTv) {
                        MobileDialogButtonRow(
                            dismissText = "在电视上播放",
                            onDismiss = {
                                onDismiss()
                                sender.push(channel)
                            },
                            confirmText = "观看直播",
                            onConfirm = {
                                onDismiss()
                                onPlay(channel)
                            },
                        )
                    } else {
                        GlassDialogButton(
                            onClick = {
                                onDismiss()
                                onPlay(channel)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlassDialogButtonRole.Primary,
                        ) {
                            Text(
                                text = if (sender?.controlsTv == true) "在电视上播放" else "观看直播",
                                style = MiuixTheme.textStyles.button,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    if (guideEnabled) {
                        val hasSchedule = !programmes.isNullOrEmpty()
                        if (programmes != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable(enabled = hasSchedule, onClickLabel = "查看节目单") {
                                        scheduleAnchor = live ?: next
                                        showSchedule = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (live != null) {
                                        ChannelProgrammeRow("正在播出", live, zone, nowMillis)
                                    } else {
                                        Text("当前时段暂无节目", color = colors.onSurfaceVariantSummary)
                                        if (hasSchedule && next == null) Text("点击查看完整节目单", fontSize = 13.sp)
                                    }
                                    if (next != null) {
                                        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                                        val day = Instant.ofEpochMilli(next.startAt).atZone(zone).toLocalDate()
                                        val label = if (day == today) "下一档" else "下一档 · ${day.monthValue}月${day.dayOfMonth}日"
                                        ChannelProgrammeRow(label, next, zone)
                                    }
                                }
                                if (hasSchedule) Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "查看节目单",
                                    tint = colors.onSurfaceVariantActions,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Box(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                    .height(0.5.dp).background(colors.onSurface.copy(alpha = 0.08f)),
                            )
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
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    insideMargin = PaddingValues(horizontal = 16.dp),
                ) {
                    CopyableChannelLogoRow(label = "tvg-logo", url = rawLogo)
                    if (resolvedLogo != null && resolvedLogo != rawLogo) {
                        Box(
                            Modifier.fillMaxWidth().height(0.5.dp)
                                .background(colors.onSurface.copy(alpha = 0.08f)),
                        )
                        CopyableChannelLogoRow(label = "生效台标", url = resolvedLogo)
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
                    if (ChannelPlayback.isSupported(line.withCachedDvr(snapshot))) add("支持回看")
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
        MobileChannelScheduleSheet(
            show = showSchedule,
            channel = channel,
            anchorProgramme = scheduleAnchor,
            epgList = epgList,
            reserveList = reserveList,
            settingsViewModel = settings,
            nowMillis = nowMillis,
            currentChannel = currentChannel,
            currentPlaybackProgramme = currentPlaybackProgramme,
            preferredLine = preferredLine,
            playerLineIndex = playerLineIndex.takeIf { channel == currentChannel },
            playerLine = playerLine.takeIf { channel == currentChannel },
            onPlayLive = { ch ->
                showSchedule = false
                onDismiss()
                onPlay(ch)
            },
            onPlayCatchup = if (currentSource && onPlayCatchup != null) {
                { ch, prog ->
                    showSchedule = false
                    onDismiss()
                    onPlayCatchup(ch, prog)
                }
            } else null,
            onToggleReserve = if (currentSource) onToggleReserve else null,
            onDismiss = { showSchedule = false },
        )
        MobileEpgMatchSheet(showMatch, onDismiss = { showMatch = false }) { match }
        val selected = channel.lineList.getOrNull(selectedIndex)
        var reveal by remember(selectedIndex) { mutableStateOf(false) }
        val snapshot = remember(source, selected) { selected?.let { source?.lineCacheKey(it) } }?.let { records[it] }
        val groups = remember(selectedIndex, selected, source, snapshot, reveal) {
            if (selected == null) emptyList()
            else lineDetails(selected, selectedIndex, source ?: IptvSource(name = sourceName), snapshot, null, reveal)
        }
        val canPlaySelectedLine = selected != null && currentSource && onPlayLine != null
        MobileLineDetailsSheet(
            groups = groups,
            revealed = reveal,
            onToggle = { reveal = !reveal },
            onDismiss = { selectedIndex = -1 },
            playActionLabel = if (canPlaySelectedLine) {
                if (sender?.controlsTv == true) "在电视上播放此线路" else "使用此线路播放"
            } else null,
            onPlayLine = if (canPlaySelectedLine) {
                {
                    val idx = selectedIndex
                    selectedIndex = -1
                    onDismiss()
                    onPlayLine?.invoke(channel, idx)
                }
            } else null,
        )
    }
}

@Composable
private fun ChannelProgrammeRow(
    label: String,
    programme: EpgProgramme,
    zone: ZoneId,
    nowMillis: Long? = null,
) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text("$label   ${formatTimeRange(programme, zone)}", fontSize = 13.sp,
            color = if (nowMillis != null) colors.primary else colors.onSurfaceVariantSummary)
        Text(programme.title, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp))
        if (nowMillis != null) MobileProgrammeProgress(programme, nowMillis)
    }
}

@Composable
private fun CopyableChannelLogoRow(label: String, url: String?) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val haptics = LocalMobileHaptics.current
    fun copyLogo(): Boolean {
        if (url == null || !copyPlaybackAddress(context, label, url)) return false
        haptics.confirm()
        return true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (url != null) {
                    Modifier
                        .pointerInput(context, label, url) {
                            detectTapGestures(onLongPress = { copyLogo() })
                        }
                        .semantics { onLongClick(label = "复制$label", action = ::copyLogo) }
                } else {
                    Modifier
                }
            )
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 15.sp, color = colors.onSurface)
            if (url != null) {
                Text("长按复制", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
            }
        }
        Text(
            text = url ?: "未设置",
            fontSize = 13.sp,
            color = colors.onSurfaceVariantSummary,
        )
    }
}
