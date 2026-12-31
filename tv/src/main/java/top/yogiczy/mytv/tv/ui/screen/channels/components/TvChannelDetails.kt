package top.yogiczy.mytv.tv.ui.screen.channels.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.match
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.matchDetails
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.SimplePopup
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.screensold.channelline.LinePlaybackCache
import top.yogiczy.mytv.tv.ui.screensold.channelline.components.LineDetailsDrawer
import top.yogiczy.mytv.tv.ui.screensold.channelline.copyPlaybackAddress
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineCacheKey
import top.yogiczy.mytv.tv.ui.screensold.channelline.lineDetails
import top.yogiczy.mytv.tv.ui.screensold.channelline.withCachedDvr
import top.yogiczy.mytv.tv.ui.theme.FavoriteStarColor
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus

@Composable
internal fun isChannelFavorite(channel: Channel): Boolean {
    val settings = settingsVM
    return settings.iptvChannelFavoriteEnable && settings.iptvChannelFavoriteList.any { it.channel == channel }
}

@Composable
internal fun FavoriteStar(modifier: Modifier = Modifier) {
    Icon(Icons.Rounded.Star, "已收藏", tint = FavoriteStarColor, modifier = modifier.size(20.dp))
}

/** Mirror the live player’s H shortcut only while a channel has focus. */
@Composable
internal fun Modifier.channelDetails(
    channel: Channel,
    epgListProvider: () -> EpgList,
    onPlay: () -> Unit,
    onUserAction: (() -> Unit)? = null,
): Modifier {
    val origin = remember { FocusRequester() }
    var open by remember(channel) { mutableStateOf(false) }
    var restore by remember(channel) { mutableStateOf(false) }
    if (open) {
        val active by rememberUpdatedState(onUserAction)
        LaunchedEffect(Unit) {
            while (active != null) {
                active?.invoke()
                delay(1_000)
            }
        }
        ChannelDetailsPopup(channel, epgListProvider, onPlay = {
            open = false
            onPlay()
        }, onClose = {
            open = false
            active?.invoke()
            restore = true
        })
    } else if (restore) {
        // The parent live panel reclaims focus as the popup is removed.
        LaunchedEffect(Unit) {
            withFrameNanos { }
            origin.saveRequestFocus()
            restore = false
        }
    }
    return focusRequester(origin).onPreviewKeyEvent {
        val event = it.nativeKeyEvent
        when (event.keyCode) {
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_H -> {
                if (event.keyCode == KeyEvent.KEYCODE_H && !event.hasNoModifiers()) return@onPreviewKeyEvent false
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) open = true
                true
            }
            else -> false
        }
    }
}

@Composable
private fun ChannelDetailsPopup(
    channel: Channel,
    epgListProvider: () -> EpgList,
    onPlay: () -> Unit,
    onClose: () -> Unit,
) {
    val settings = settingsVM
    val active = settings.iptvSourceCurrent
    val favorite = settings.iptvChannelFavoriteList.firstOrNull { it.channel == channel }
    val saved = favorite?.takeIf { channel.index < 0 }
    val sourceName = saved?.iptvSourceName?.takeIf(String::isNotBlank) ?: active.name
    val current = sourceName == active.name
    val source = if (current) active else settings.iptvSourceList.all.firstOrNull { it.name == sourceName }
    val records by LinePlaybackCache.shared.records.collectAsState()
    val listState = rememberLazyListState()
    var selected by remember { mutableIntStateOf(-1) }
    var lastLine by remember { mutableIntStateOf(-1) }
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { if (selected >= 0) selected = -1 else onClose() }

    // Use one popup focus scope for both levels so Back restores the exact line.
    SimplePopup(visibleProvider = { true }, onDismissRequest = dismiss) {
        val line = channel.lineList.getOrNull(selected)
        if (line != null) {
            val index = selected
            val snapshot = source?.lineCacheKey(line)?.let { records[it] }
            LineDetailsDrawer(
                groups = { reveal ->
                    lineDetails(line, index, source ?: IptvSource(name = sourceName), snapshot, null, reveal)
                },
                onClose = dismiss,
            )
            return@SimplePopup
        }

        val now by produceState(System.currentTimeMillis()) {
            while (true) {
                delay(60_000 - value % 60_000)
                value = System.currentTimeMillis()
            }
        }
        val epg = epgListProvider()
        val enabled = current && settings.epgEnable
        val match = remember(epg, enabled, now) { epg.matchDetails(channel, enabled, now) }
        val programmes = remember(epg, enabled, now) { if (enabled) epg.match(channel, now)?.programmeList else null }
        val live = programmes?.let { EpgDisplaySchedule.recent(it, now).now }
            ?.takeUnless { EpgDisplaySchedule.isPlaceholderTitle(it.title) }
        val next = programmes?.firstOrNull { it.startAt > now && !EpgDisplaySchedule.isPlaceholderTitle(it.title) }
        val context = LocalContext.current
        val focus = remember { FocusRequester() }
        val colors = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        val muted = colors.onSurface.copy(alpha = .7f)
        val rawLogo = channel.logo?.trim()?.takeIf(String::isNotEmpty)
        val resolvedLogo = remember(channel, settings.iptvChannelLogoOverride, settings.iptvChannelLogoProvider) {
            if (!settings.iptvChannelLogoOverride || channel.epgName.isBlank()) null
            else channel.resolveLogo(true, settings.iptvChannelLogoProvider)?.trim()?.takeIf(String::isNotEmpty)
        }
        val subtitle = listOfNotNull(
            channel.no.takeIf { channel.index >= 0 }, sourceName.takeIf(String::isNotBlank),
            (saved?.groupName?.ifBlank { null } ?: channel.groupName).takeIf(String::isNotBlank),
        ).joinToString(" · ")

        Drawer(Modifier.width(390.dp), header = { Text("频道详情") }, onDismissRequest = dismiss) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (settings.uiShowChannelLogo) {
                    ChannelsChannelItemLogo(Modifier.size(64.dp, 40.dp), channelProvider = { channel })
                }
                Column(Modifier.weight(1f)) {
                    Text(channel.name, style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotEmpty()) Text(subtitle, style = type.bodySmall, color = muted,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (settings.iptvChannelFavoriteEnable && favorite != null) FavoriteStar()
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (channel.lineList.isNotEmpty()) item("play") {
                    DetailRow("观看直播", modifier = if (lastLine < 0) Modifier.focusRequester(focus) else Modifier,
                        onClick = onPlay)
                }
                if (enabled && (live != null || next != null)) item("guide") {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (live != null) ProgrammeRow("正在播出", live)
                        if (next != null) ProgrammeRow("下一档", next)
                    }
                }
                item("match") {
                    val canExpand = current && match.rows.isNotEmpty()
                    DetailRow("节目单匹配", if (current) match.summary else "请切换至该订阅源查看",
                        modifier = if (channel.lineList.isEmpty()) Modifier.focusRequester(focus) else Modifier,
                        onClick = if (canExpand) ({ expanded = !expanded }) else null,
                        expanded = expanded,
                    ) {
                        if (expanded) match.rows.forEach { row ->
                            Text("${row.label}   ${row.value}", style = type.bodySmall,
                                color = if (row.missed) Color(0xFFE49E00) else Color.Unspecified)
                        }
                    }
                }
                if (channel.lineList.isNotEmpty()) item("lines") {
                    Text("播放线路 · ${channel.lineList.size}", color = muted, style = type.labelMedium,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                }
                itemsIndexed(channel.lineList) { index, entry ->
                    val key = remember(source, entry) { source?.lineCacheKey(entry) }
                    val info = key?.let { records[it] }
                    val summary = buildList {
                        if (ChannelPlayback.isSupported(entry.withCachedDvr(info))) add("支持回看")
                        if (info == null) add("暂无播放记录")
                        else {
                            info.format?.let { add(it) }
                            addAll(info.badges)
                        }
                    }.joinToString(" · ")
                    DetailRow(entry.name?.takeIf(String::isNotBlank) ?: "线路 ${index + 1}", summary,
                        modifier = if (lastLine == index) Modifier.focusRequester(focus) else Modifier,
                        onClick = { lastLine = index; selected = index })
                }
                item("logo-header") {
                    Text("台标信息", color = muted, style = type.labelMedium,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                }
                item("tvg-logo") {
                    DetailRow(
                        title = if (rawLogo != null) "tvg-logo · 确认复制" else "tvg-logo",
                        subtitle = rawLogo ?: "未设置",
                        onClick = rawLogo?.let { url -> { copyPlaybackAddress(context, "tvg-logo", url) } },
                        showChevron = false,
                    )
                }
                if (resolvedLogo != null && resolvedLogo != rawLogo) {
                    item("resolved-logo") {
                        DetailRow(
                            title = "生效台标 · 确认复制",
                            subtitle = resolvedLogo,
                            onClick = { copyPlaybackAddress(context, "生效台标", resolvedLogo) },
                            showChevron = false,
                        )
                    }
                }
            }
            LaunchedEffect(Unit) { focus.saveRequestFocus() }
        }
    }
}

@Composable
private fun ProgrammeRow(label: String, programme: EpgProgramme) {
    val time = remember { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()) }
    val range = time.format(Instant.ofEpochMilli(programme.startAt)) + "–" + time.format(Instant.ofEpochMilli(programme.endAt))
    Column {
        Text("$label  $range", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
        Text(programme.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailRow(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    expanded: Boolean = false,
    showChevron: Boolean = onClick != null,
    extra: @Composable () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val text = if (focused) colors.surface else colors.onSurface
    Row(modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
        .handleKeyEvents(
            onSelect = onClick,
            onLongSelect = if (!showChevron) onClick else null,
        ).focusable()
        .background(if (focused) colors.onSurface else colors.onSurface.copy(alpha = .08f), MaterialTheme.shapes.small)
        .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides text) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = text.copy(alpha = .78f))
                extra()
            }
            if (showChevron) Icon(Icons.Default.ChevronRight, null,
                modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 0f))
        }
    }
}
