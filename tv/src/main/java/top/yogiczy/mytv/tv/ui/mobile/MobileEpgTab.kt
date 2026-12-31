package top.yogiczy.mytv.tv.ui.mobile

import top.yukonga.miuix.kmp.squircle.squircleClip
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgMatchDetails
import top.yogiczy.mytv.core.data.entities.epg.matchDetails
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgrammeReserveList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.utils.ChannelPlayback.Availability
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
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
    playerLine: ChannelLine? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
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

    if (selectedChannel == Channel.EMPTY) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("暂无可查看节目单的频道", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        return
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
                    .squircleClip(16.dp)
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

        MobileProgrammeSchedule(
            selectedChannel = selectedChannel,
            currentChannel = currentChannel,
            currentPlaybackProgramme = currentPlaybackProgramme,
            epgList = epgList,
            reserveList = reserveList,
            settingsViewModel = settingsViewModel,
            nowMillis = nowMillis,
            bottomContentPadding = bottomContentPadding,
            playerLineIndex = playerLineIndex,
            playerLine = playerLine,
            preferredLine = preferredLine,
            onPlayLiveChannel = onPlayLiveChannel,
            onPlayCatchup = onPlayCatchup,
            onToggleReserve = onToggleReserve,
        )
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
}

@Composable
private fun MobileProgrammeSchedule(
    selectedChannel: Channel,
    currentChannel: Channel,
    currentPlaybackProgramme: EpgProgramme?,
    epgList: EpgList,
    reserveList: EpgProgrammeReserveList,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    bottomContentPadding: Dp = 0.dp,
    playerLineIndex: Int? = null,
    playerLine: ChannelLine? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
    onPlayLiveChannel: (Channel) -> Unit,
    onPlayCatchup: ((Channel, EpgProgramme) -> Unit)?,
    onToggleReserve: ((Channel, EpgProgramme) -> Unit)?,
    anchorProgramme: EpgProgramme? = null,
    inSheet: Boolean = false,
) {
    val compact = inSheet || playerLineIndex != null
    val haptics = LocalMobileHaptics.current
    fun toggleReserve(programme: EpgProgramme) {
        val toggle = onToggleReserve ?: return
        toggle(selectedChannel, programme)
        haptics.tick()
    }
    var detailProgramme by remember { mutableStateOf<EpgProgramme?>(null) }
    val showDetailSheet = remember { mutableStateOf(false) }
    var showMatch by remember(selectedChannel) { mutableStateOf(false) }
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
    val initialProgramme = if (inSheet) anchorProgramme else currentPlaybackProgramme.takeIf { playerLineIndex != null }
    val playbackDate = if (initialProgramme != null) {
        Instant.ofEpochMilli(initialProgramme.startAt).atZone(zoneId).toLocalDate()
    } else today
    var selectedDateEpochDay by rememberSaveable(selectedChannel, playbackDate) {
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

    LaunchedEffect(selectedChannel, selectedDate, dayProgrammes.isNotEmpty(), initialProgramme) {
        val activeIndex = dayProgrammes.indexOfFirst { prog ->
            when {
                initialProgramme != null && selectedDate == playbackDate ->
                    prog.startAt == initialProgramme.startAt && prog.endAt == initialProgramme.endAt
                !compact && selectedChannel == currentChannel && currentPlaybackProgramme != null &&
                    currentPlaybackProgramme.startAt == prog.startAt && currentPlaybackProgramme.endAt == prog.endAt -> true
                else -> nowMillis in prog.startAt until prog.endAt
            }
        }
        listState.scrollToItem((activeIndex - 2).coerceAtLeast(0))
    }

    val activeLine = if (playerLineIndex == null) preferredLine(selectedChannel)
        else playerLine ?: selectedChannel.lineList.getOrNull(playerLineIndex)
    val sender = LocalLinkSender.current
    fun archive(prog: EpgProgramme): Availability {
        if (onPlayCatchup == null || prog.endAt > nowMillis) return Availability.NONE
        val local = ChannelPlayback.availability(activeLine, prog.startAt, prog.endAt, nowMillis)
        return if (sender?.controlsTv == true)
            sender.archive(selectedChannel, prog, nowMillis, playerLineIndex)?.availability ?: local
        else local
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (availableDates.isNotEmpty()) {
            key(selectedChannel.name) {
                MobileEpgDateRow(availableDates, selectedDate, today) { date ->
                    selectedDateEpochDay = date.toEpochDay()
                }
            }
        }

        val count = remember(dayProgrammes) {
            dayProgrammes.count { !EpgDisplaySchedule.isPlaceholderTitle(it.title) && it.endAt > it.startAt }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    !settingsViewModel.epgEnable -> "节目单已关闭"
                    epgList.isInitializing && count == 0 -> "节目单加载中…"
                    count == 0 -> "当天暂无节目"
                    else -> "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · $count 个节目"
                },
                modifier = Modifier.weight(1f),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
            )
            Text(
                "匹配详情",
                modifier = Modifier.squircleClip(14.dp)
                    .clickable { showMatch = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.primary,
            )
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
                overscrollEffect = null,
                state = listState,
                modifier = Modifier.fillMaxSize().mobileScrollBar(listState, bottomContentPadding).mobileOverScroll(),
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
                    val availability = archive(prog)
                    val canCatchup = availability != Availability.NONE
                    val isFuture = onToggleReserve != null && prog.startAt > nowMillis && prog.title != EpgDisplaySchedule.UNKNOWN_TITLE
                    val isReserved = isFuture && reserveList.any { it.test(selectedChannel, prog) }

                    MobileProgrammeRow(
                        programme = prog,
                        timeLabel = if (compact) formatProgrammeTime(prog.startAt, zoneId)
                        else formatTimeRange(prog, zoneId),
                        isLiveNow = isLiveNow,
                        isReplayingThis = isReplayingThis,
                        availability = availability,
                        isFuture = isFuture,
                        isReserved = isReserved,
                        showDetailsIcon = !compact,
                        onClick = {
                            when {
                                isLiveNow -> onPlayLiveChannel(selectedChannel)
                                canCatchup -> onPlayCatchup?.invoke(selectedChannel, prog)
                                isFuture -> toggleReserve(prog)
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

    MobileEpgMatchSheet(showMatch, onDismiss = { showMatch = false }) {
        val enabled = settingsViewModel.epgEnable
        remember(epgList, selectedChannel, enabled, nowMillis / 60_000L) {
            epgList.matchDetails(selectedChannel, enabled, nowMillis, zoneId)
        }
    }

    val detailScrollState = rememberScrollState()
    MobileGlassBottomSheet(
        show = showDetailSheet.value,
        title = "节目详情",
        scrollOffset = { detailScrollState.value.toFloat() },
        onDismissRequest = { showDetailSheet.value = false },
    ) { headerPadding ->
        val prog = detailProgramme
        if (prog != null) {
            val isLiveNow = nowMillis >= prog.startAt && nowMillis < prog.endAt
            val availability = archive(prog)
            val canCatchup = availability != Availability.NONE
            val isFuture = onToggleReserve != null && prog.startAt > nowMillis && prog.title != EpgDisplaySchedule.UNKNOWN_TITLE
            val isReserved = isFuture && reserveList.any { it.test(selectedChannel, prog) }

            val primaryActionLabel = when {
                isLiveNow -> "观看直播"
                availability == Availability.PARTIAL -> "部分回看"
                canCatchup -> "回看此节目"
                isFuture -> if (isReserved) "取消预约" else "预约节目"
                else -> null
            }
            val primaryAction: (() -> Unit)? = when {
                isLiveNow -> {
                    {
                        showDetailSheet.value = false
                        onPlayLiveChannel(selectedChannel)
                    }
                }
                canCatchup -> {
                    {
                        showDetailSheet.value = false
                        onPlayCatchup?.invoke(selectedChannel, prog)
                    }
                }
                isFuture -> {
                    {
                        toggleReserve(prog)
                        showDetailSheet.value = false
                    }
                }
                else -> null
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .mobileSheetScroll(detailScrollState, headerPadding),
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
                if (sender != null && !sender.controlsTv && sender.dlna.selected == null &&
                    (isLiveNow || canCatchup || sender.archive(selectedChannel, prog, nowMillis, playerLineIndex) != null)) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = if (isLiveNow) "在电视上播放" else "在电视上回看",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            showDetailSheet.value = false
                            sender.push(selectedChannel, playerLineIndex, prog.takeUnless { isLiveNow })
                        },
                    )
                }
                MobileDialogButtonRow(
                    dismissText = "关闭",
                    onDismiss = { showDetailSheet.value = false },
                    confirmText = primaryActionLabel,
                    onConfirm = primaryAction,
                )
            }
        }
    }
}

@Composable
internal fun MobileEpgDateRow(
    dates: List<LocalDate>,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MiuixTheme.textStyles.main
    val numberStyle = style.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val labelStyle = style.copy(fontSize = 12.sp)
    val textWidth = remember(measurer, numberStyle, labelStyle) {
        maxOf(
            measurer.measure("28", numberStyle).size.width,
            measurer.measure("周四", labelStyle).size.width,
            measurer.measure("今日", labelStyle).size.width,
        )
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Work in pixels so rounding cannot leave a sliver of the next day on screen.
        val widthPx = constraints.maxWidth
        val minWidthPx = with(density) { maxOf(44.dp.roundToPx(), textWidth + 16.dp.roundToPx()) }
        val minGapPx = with(density) { 4.dp.roundToPx() }
        val capacity = (widthPx + minGapPx) / (minWidthPx + minGapPx)
        val slots = (if (capacity % 2 == 0) capacity - 1 else capacity).coerceAtLeast(1)
        val gapPx = if (slots == 1) 0 else minOf(
            with(density) { 6.dp.roundToPx() },
            (widthPx - slots * minWidthPx) / (slots - 1),
        )
        val tilePx = (widthPx - gapPx * (slots - 1)) / slots
        val tileWidth = with(density) { tilePx.toDp() }
        val gap = with(density) { gapPx.toDp() }
        val rowWidth = with(density) { (tilePx * slots + gapPx * (slots - 1)).toDp() }
        val first = (dates.indexOf(selected) - slots / 2).coerceIn(0, (dates.size - slots).coerceAtLeast(0))
        val state = remember(dates, slots, tilePx, gapPx) { LazyListState(first) }
        LaunchedEffect(state, selected) {
            if (state.firstVisibleItemIndex != first || state.firstVisibleItemScrollOffset != 0) {
                state.animateScrollToItem(first)
            }
        }
        LazyRow(
            state = state,
            modifier = Modifier.width(rowWidth),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        ) {
            items(dates, key = { it.toEpochDay() }) { date ->
                EpgDateTile(date, today, date == selected, tileWidth, numberStyle, labelStyle) { onSelect(date) }
            }
        }
    }
}

@Composable
private fun EpgDateTile(
    date: LocalDate,
    today: LocalDate,
    active: Boolean,
    tileWidth: Dp,
    numberStyle: TextStyle,
    labelStyle: TextStyle,
    onClick: () -> Unit,
) {
    val dayLabel = if (date == today) "今日" else date.format(WEEKDAY_FORMATTER)
    val colors = MiuixTheme.colorScheme
    val background by animateColorAsState(
        if (active) colors.primary else colors.surfaceVariant,
        label = "programmeDateBackground",
    )
    val dayColor by animateColorAsState(
        if (active) colors.onPrimary else colors.onSurface,
        label = "programmeDateNumber",
    )
    val labelColor by animateColorAsState(
        if (active) colors.onPrimary else colors.onSurfaceVariantSummary,
        label = "programmeDateLabel",
    )
    Column(
        modifier = Modifier
            .width(tileWidth)
            .heightIn(min = 54.dp)
            .squircleClip(12.dp)
            .background(background)
            .selectable(active, onClick = onClick)
            .semantics { contentDescription = "${date.monthValue}月${date.dayOfMonth}日，$dayLabel" }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(date.dayOfMonth.toString(), style = numberStyle, color = dayColor)
        Text(dayLabel, style = labelStyle, color = labelColor)
    }
}

@Composable
private fun MobileProgrammeRow(
    programme: EpgProgramme,
    timeLabel: String,
    isLiveNow: Boolean,
    isReplayingThis: Boolean,
    availability: Availability,
    isFuture: Boolean,
    isReserved: Boolean,
    showDetailsIcon: Boolean,
    onClick: () -> Unit,
    onShowDetail: () -> Unit,
) {
    val primaryColor = MiuixTheme.colorScheme.primary
    val highlighted = isLiveNow || isReplayingThis
    val hasDescription = !programme.description.isNullOrBlank()
    val body: @Composable () -> Unit = {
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
                availability == Availability.PARTIAL -> "部分回看"
                availability == Availability.FULL -> "回看"
                isReserved -> "已预约"
                isFuture -> "预约"
                else -> null
            }
            if (statusText != null) {
                MobileMiniBadge(
                    text = statusText,
                    highlight = isReplayingThis || isLiveNow || availability != Availability.NONE || isReserved,
                )
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick,
        onLongPress = onShowDetail,
    ) {
        body()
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
    val listState = rememberLazyListState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    val filtered = remember(allChannels, filter) {
        val q = filter.trim()
        if (q.isEmpty()) allChannels
        else allChannels.filter { it.name.contains(q, ignoreCase = true) }
    }
    MobileGlassBottomSheet(
        show = show.value,
        title = "选择频道",
        headerBottomContent = {
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                MobileSearchField(
                    query = filter,
                    onQueryChange = { filter = it },
                    label = "搜索频道名称",
                )
            }
        },
        scrollOffset = listState::sheetScrollOffset,
        onDismissRequest = { show.value = false },
    ) { headerPadding ->
        LazyColumn(
            overscrollEffect = null,
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .mobileSheetScrollBar(listState, headerPadding).mobileOverScroll(),
            contentPadding = mobileSheetContentPadding(headerPadding),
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
                        .squircleClip(10.dp)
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

@Composable
internal fun MobileEpgMatchSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> EpgMatchDetails,
) {
    val matchListState = rememberLazyListState()
    val matchSheetMaxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f
    MobileGlassBottomSheet(
        show = show,
        title = "节目单匹配详情",
        scrollOffset = matchListState::sheetScrollOffset,
        onDismissRequest = onDismiss,
    ) { headerPadding ->
        val details = content()
        LazyColumn(
            overscrollEffect = null,
            state = matchListState,
            modifier = Modifier.fillMaxWidth().heightIn(max = matchSheetMaxHeight)
                .mobileSheetScrollBar(matchListState, headerPadding, interactive = false).mobileOverScroll(),
            contentPadding = mobileSheetContentPadding(headerPadding, extraTop = 4.dp) +
                PaddingValues(horizontal = 16.dp),
        ) {
            item {
                Text(
                    details.summary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 16.dp),
                )
            }
            items(details.rows) { (name, value, missed) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        name, modifier = Modifier.width(90.dp), fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        value, modifier = Modifier.weight(1f), fontSize = 15.sp,
                        color = if (missed) Color(0xFFE08824) else Color.Unspecified,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MobileChannelScheduleSheet(
    show: Boolean,
    channel: Channel,
    anchorProgramme: EpgProgramme?,
    epgList: EpgList,
    reserveList: EpgProgrammeReserveList,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    currentChannel: Channel = Channel.EMPTY,
    currentPlaybackProgramme: EpgProgramme? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
    playerLineIndex: Int? = null,
    playerLine: ChannelLine? = null,
    onPlayLive: (Channel) -> Unit,
    onPlayCatchup: ((Channel, EpgProgramme) -> Unit)? = null,
    onToggleReserve: ((Channel, EpgProgramme) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    MobileGlassBottomSheet(
        show = show,
        title = if (channel.name.isNotBlank()) "${channel.name} · 节目单" else "节目单",
        onDismissRequest = onDismiss,
    ) { padding ->
        Box(
            Modifier.fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.78f)
                .padding(top = padding.calculateTopPadding()),
        ) {
            MobileProgrammeSchedule(
                selectedChannel = channel,
                currentChannel = currentChannel,
                currentPlaybackProgramme = currentPlaybackProgramme,
                epgList = epgList,
                reserveList = reserveList,
                settingsViewModel = settingsViewModel,
                nowMillis = nowMillis,
                bottomContentPadding = mobileSheetContentPadding(padding, extraBottom = 0.dp).calculateBottomPadding(),
                playerLineIndex = playerLineIndex,
                playerLine = playerLine,
                preferredLine = preferredLine,
                onPlayLiveChannel = onPlayLive,
                onPlayCatchup = onPlayCatchup,
                onToggleReserve = onToggleReserve,
                anchorProgramme = anchorProgramme,
                inSheet = true,
            )
        }
    }
}

internal fun formatTimeRange(programme: EpgProgramme, zoneId: ZoneId): String {
    val start = formatProgrammeTime(programme.startAt, zoneId)
    val end = formatProgrammeTime(programme.endAt, zoneId)
    return "$start-$end"
}

private fun formatProgrammeTime(millis: Long, zoneId: ZoneId): String =
    Instant.ofEpochMilli(millis).atZone(zoneId).format(TIME_FORMATTER)
