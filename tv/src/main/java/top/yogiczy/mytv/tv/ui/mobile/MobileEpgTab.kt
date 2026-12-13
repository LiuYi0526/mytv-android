package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.animation.animateColorAsState

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.core.data.media.PlaybackProgrammeNavigation
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd", Locale.CHINA)
private val WEEKDAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.CHINA)

@Composable
internal fun MobileEpgTab(
    allChannels: ChannelList,
    currentChannel: Channel,
    currentPlaybackProgramme: EpgProgramme?,
    epgList: EpgList,
    reserveList: EpgProgrammeReserveList,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    bottomContentPadding: Dp = 0.dp,
    playerLineIndex: Int? = null,
    onPlayLiveChannel: (Channel) -> Unit,
    onPlayCatchup: (Channel, EpgProgramme) -> Unit,
    onToggleReserve: (Channel, EpgProgramme) -> Unit,
) {
    var manualChannel by remember { mutableStateOf<Channel?>(null) }
    val selectedChannel = remember(manualChannel, currentChannel, allChannels, playerLineIndex) {
        val candidate = manualChannel
        if (playerLineIndex != null) {
            currentChannel
        } else if (candidate != null && allChannels.any { it == candidate }) {
            candidate
        } else if (currentChannel != Channel.EMPTY) {
            currentChannel
        } else {
            allChannels.firstOrNull() ?: Channel.EMPTY
        }
    }

    val showChannelPicker = remember { mutableStateOf(false) }
    var detailProgramme by remember { mutableStateOf<EpgProgramme?>(null) }
    val showDetailSheet = remember { mutableStateOf(false) }

    if (selectedChannel == Channel.EMPTY) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("暂无可查看节目单的频道", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        return
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember(nowMillis / 60_000L, zoneId) {
        Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    }
    val guide = remember(epgList, selectedChannel, nowMillis / 60_000L) {
        epgList.displayGuide(selectedChannel, nowMillis)
    }
    val programmesByDate = remember(guide, zoneId) {
        guide.programmeList.groupBy { prog ->
            Instant.ofEpochMilli(prog.startAt).atZone(zoneId).toLocalDate()
        }.toSortedMap()
    }
    val availableDates = remember(programmesByDate) { programmesByDate.keys.toList() }
    val playbackDate = if (playerLineIndex != null && currentPlaybackProgramme != null) {
        Instant.ofEpochMilli(currentPlaybackProgramme.startAt).atZone(zoneId).toLocalDate()
    } else today
    var selectedDateEpochDay by rememberSaveable(selectedChannel.name, playbackDate) {
        mutableStateOf(playbackDate.toEpochDay())
    }
    val selectedDate = remember(availableDates, selectedDateEpochDay, today) {
        val target = LocalDate.ofEpochDay(selectedDateEpochDay)
        when {
            target in availableDates -> target
            today in availableDates -> today
            else -> availableDates.lastOrNull() ?: today
        }
    }

    val dayProgrammes = programmesByDate[selectedDate].orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(selectedChannel.name, selectedDate, dayProgrammes.isNotEmpty()) {
        val activeIndex = dayProgrammes.indexOfFirst { prog ->
            val isReplaying = selectedChannel == currentChannel &&
                currentPlaybackProgramme != null &&
                currentPlaybackProgramme.startAt == prog.startAt &&
                currentPlaybackProgramme.endAt == prog.endAt
            if (playerLineIndex != null && currentPlaybackProgramme != null) isReplaying
            else isReplaying || (nowMillis >= prog.startAt && nowMillis < prog.endAt)
        }
        if (activeIndex >= 0) {
            listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
        } else {
            listState.scrollToItem(0)
        }
    }

    val activeLine = remember(selectedChannel, playerLineIndex) {
        selectedChannel.lineList.getOrNull(playerLineIndex ?: 0)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (playerLineIndex == null) Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (settingsViewModel.uiShowChannelLogo) {
                MobileChannelLogo(
                    channel = selectedChannel,
                    overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                    logoProvider = settingsViewModel.iptvChannelLogoProvider,
                    modifier = Modifier.size(width = 48.dp, height = 32.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedChannel.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (selectedChannel == currentChannel) "当前播放频道" else "点击节目可直接切台或回看",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            if (manualChannel != null && selectedChannel != currentChannel && currentChannel != Channel.EMPTY) {
                MobileFilterChip(
                    label = "跟随当前",
                    selected = false,
                    onClick = { manualChannel = null },
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant)
                    .clickable { showChannelPicker.value = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "换频道",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }

        if (availableDates.isNotEmpty()) {
            val datesState = rememberLazyListState()
            if (playerLineIndex != null) {
                LaunchedEffect(availableDates, selectedDate) {
                    val index = availableDates.indexOf(selectedDate)
                    if (index >= 0 && datesState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                        datesState.scrollToItem((index - 1).coerceAtLeast(0))
                    }
                }
            }
            LazyRow(
                state = datesState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(availableDates, key = { it.toEpochDay() }) { date ->
                    val selectDate = { selectedDateEpochDay = date.toEpochDay() }
                    if (playerLineIndex != null) {
                        PlaybackDateTile(date, today, selected = date == selectedDate, onClick = selectDate)
                    } else {
                        MobileFilterChip(
                            label = formatRelativeDate(date, today),
                            selected = date == selectedDate,
                            onClick = selectDate,
                        )
                    }
                }
            }
        }

        if (dayProgrammes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("当天暂无节目单信息", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 8.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = dayProgrammes,
                    key = { idx, prog -> "${prog.startAt}-${prog.endAt}-$idx" },
                ) { _, prog ->
                    val isLiveNow = nowMillis >= prog.startAt && nowMillis < prog.endAt
                    val isReplayingThis = selectedChannel == currentChannel &&
                        currentPlaybackProgramme != null &&
                        currentPlaybackProgramme.startAt == prog.startAt &&
                        currentPlaybackProgramme.endAt == prog.endAt
                    val canCatchup = !isLiveNow && prog.endAt <= nowMillis && activeLine != null &&
                        PlaybackProgrammeNavigation.canStart(prog, activeLine, nowMillis)
                    val isFuture = prog.startAt > nowMillis && prog.title != EpgDisplaySchedule.UNKNOWN_TITLE
                    val isReserved = isFuture && reserveList.any { it.test(selectedChannel, prog) }

                    MobileProgrammeRow(
                        programme = prog,
                        timeLabel = if (playerLineIndex != null) formatProgrammeTime(prog.startAt, zoneId)
                        else formatTimeRange(prog, zoneId),
                        isLiveNow = isLiveNow,
                        isReplayingThis = isReplayingThis,
                        canCatchup = canCatchup,
                        isFuture = isFuture,
                        isReserved = isReserved,
                        showDetailsIcon = playerLineIndex == null,
                        onClick = {
                            when {
                                isLiveNow -> onPlayLiveChannel(selectedChannel)
                                canCatchup -> onPlayCatchup(selectedChannel, prog)
                                isFuture -> onToggleReserve(selectedChannel, prog)
                                prog.description?.isNotBlank() == true -> {
                                    detailProgramme = prog
                                    showDetailSheet.value = true
                                }
                            }
                        },
                        onShowDetail = {
                            detailProgramme = prog
                            showDetailSheet.value = true
                        },
                    )
                }
            }
        }
    }

    MobileChannelPickerSheet(
        show = showChannelPicker,
        allChannels = allChannels,
        selectedChannel = selectedChannel,
        onSelect = { picked ->
            manualChannel = if (picked == currentChannel) null else picked
            showChannelPicker.value = false
        },
    )

    MobileGlassBottomSheet(
        show = showDetailSheet.value,
        title = "节目详情",
        onDismissRequest = { showDetailSheet.value = false },
    ) {
        val prog = detailProgramme
        if (prog != null) {
            val isLiveNow = nowMillis >= prog.startAt && nowMillis < prog.endAt
            val canCatchup = !isLiveNow && prog.endAt <= nowMillis && activeLine != null &&
                PlaybackProgrammeNavigation.canStart(prog, activeLine, nowMillis)
            val isFuture = prog.startAt > nowMillis && prog.title != EpgDisplaySchedule.UNKNOWN_TITLE
            val isReserved = isFuture && reserveList.any { it.test(selectedChannel, prog) }

            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = prog.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${selectedChannel.name} · ${formatTimeRange(prog, zoneId)}",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = prog.description?.takeIf { it.isNotBlank() } ?: "暂无节目简介",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        text = "关闭",
                        onClick = { showDetailSheet.value = false },
                        modifier = Modifier.weight(1f),
                    )
                    when {
                        isLiveNow -> Button(
                            onClick = {
                                showDetailSheet.value = false
                                onPlayLiveChannel(selectedChannel)
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("观看直播") }

                        canCatchup -> Button(
                            onClick = {
                                showDetailSheet.value = false
                                onPlayCatchup(selectedChannel, prog)
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("回看此节目") }

                        isFuture -> Button(
                            onClick = {
                                onToggleReserve(selectedChannel, prog)
                                showDetailSheet.value = false
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(if (isReserved) "取消预约" else "预约节目") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackDateTile(date: LocalDate, today: LocalDate, selected: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val background by animateColorAsState(
        if (selected) colors.primary else colors.surfaceVariant,
        label = "programmeDateBackground",
    )
    val dayColor by animateColorAsState(
        if (selected) colors.onPrimary else colors.onSurface,
        label = "programmeDateNumber",
    )
    val labelColor by animateColorAsState(
        if (selected) colors.onPrimary else colors.onSurfaceVariantSummary,
        label = "programmeDateLabel",
    )
    val dayLabel = when (date) {
        today.minusDays(1) -> "昨日"
        today -> "今日"
        today.plusDays(1) -> "明日"
        else -> date.format(WEEKDAY_FORMATTER)
    }
    val description = "${date.monthValue}月${date.dayOfMonth}日，$dayLabel"
    Column(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .selectable(selected, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = dayColor,
        )
        Text(
            text = dayLabel,
            fontSize = 12.sp,
            color = labelColor,
        )
    }
}

@Composable
private fun MobileProgrammeRow(
    programme: EpgProgramme,
    timeLabel: String,
    isLiveNow: Boolean,
    isReplayingThis: Boolean,
    canCatchup: Boolean,
    isFuture: Boolean,
    isReserved: Boolean,
    showDetailsIcon: Boolean,
    onClick: () -> Unit,
    onShowDetail: () -> Unit,
) {
    val primaryColor = MiuixTheme.colorScheme.primary
    val highlighted = isLiveNow || isReplayingThis
    val hasDescription = !programme.description.isNullOrBlank()

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick,
        onLongPress = onShowDetail,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = timeLabel,
                fontSize = 12.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (highlighted) primaryColor else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = programme.title,
                    fontSize = 14.sp,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                    color = if (highlighted) primaryColor else MiuixTheme.colorScheme.onSurface,
                    maxLines = if (hasDescription) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasDescription) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = programme.description.orEmpty(),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasDescription && showDetailsIcon) {
                IconButton(onClick = onShowDetail) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "节目简介",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            val statusText = when {
                isReplayingThis -> "正在回看"
                isLiveNow -> "直播中"
                canCatchup -> "回看"
                isReserved -> "已预约"
                isFuture -> "预约"
                else -> null
            }
            if (statusText != null) {
                MobileMiniBadge(
                    text = statusText,
                    highlight = isReplayingThis || isLiveNow || canCatchup || isReserved,
                )
            }
        }
    }
}

@Composable
internal fun MobileChannelPickerSheet(
    show: androidx.compose.runtime.MutableState<Boolean>,
    allChannels: ChannelList,
    selectedChannel: Channel,
    onSelect: (Channel) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    MobileGlassBottomSheet(
        show = show.value,
        title = "选择频道",
        onDismissRequest = { show.value = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MobileSearchField(
                query = filter,
                onQueryChange = { filter = it },
                label = "搜索频道名称",
            )
            val filtered = remember(allChannels, filter) {
                val q = filter.trim()
                if (q.isEmpty()) allChannels
                else allChannels.filter { it.name.contains(q, ignoreCase = true) }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    items = filtered,
                    key = { "${it.groupName}-${it.index}-${it.name}-${it.lineList.firstOrNull()?.url.orEmpty()}" },
                ) { ch ->
                    val isCurrent = ch == selectedChannel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isCurrent) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .clickable { onSelect(ch) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (ch.groupName.isNotBlank()) "${ch.name} · ${ch.groupName}" else ch.name,
                            fontSize = 14.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isCurrent) {
                            MobileMiniBadge(text = "已选", highlight = true)
                        }
                    }
                }
            }
        }
    }
}

private fun formatRelativeDate(date: LocalDate, today: LocalDate): String {
    val base = date.format(DATE_FORMATTER)
    return when (date) {
        today.minusDays(1) -> "昨天 $base"
        today -> "今天 $base"
        today.plusDays(1) -> "明天 $base"
        else -> base
    }
}

private fun formatTimeRange(programme: EpgProgramme, zoneId: ZoneId): String {
    val start = formatProgrammeTime(programme.startAt, zoneId)
    val end = formatProgrammeTime(programme.endAt, zoneId)
    return "$start-$end"
}

private fun formatProgrammeTime(millis: Long, zoneId: ZoneId): String =
    Instant.ofEpochMilli(millis).atZone(zoneId).format(TIME_FORMATTER)
