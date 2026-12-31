package top.yogiczy.mytv.tv.ui.mobile

import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.squircle.squircleBorder
import androidx.compose.animation.animateColorAsState

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.BitmapImage
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.currentProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme.Companion.progress
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.core.data.utils.LogoBackdropColors
import top.yogiczy.mytv.core.data.utils.LogoBackdropPalette
import top.yogiczy.mytv.core.data.utils.MobileChannelViewMode
import top.yogiczy.mytv.core.data.utils.MobileRecentGroups
import top.yogiczy.mytv.core.util.utils.isIPv6
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screen.channels.components.channelLogoRequest
import top.yogiczy.mytv.tv.ui.screen.channels.components.resolveLogo
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.theme.FavoriteStarColor
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Collections
import java.util.IdentityHashMap

private const val GROUP_RECENT = MobileRecentGroups.VIRTUAL_GROUP_RECENT
private const val GROUP_ALL = MobileRecentGroups.VIRTUAL_GROUP_ALL
private const val CONTENT_TYPE_CHANNEL_ROW = "channel_row"
private const val CONTENT_TYPE_CHANNEL_GRID_CARD = "channel_grid_card"

private val channelLineBadgeFlagsCache: MutableMap<Channel, Int> =
    Collections.synchronizedMap(IdentityHashMap())

private fun Channel.cachedBadgeFlags(): Int {
    channelLineBadgeFlagsCache[this]?.let { return it }
    var flags = 0
    if (lineList.any(ChannelPlayback::isSupported)) flags = flags or 1
    if (lineList.firstOrNull()?.url?.isIPv6() == true) flags = flags or 2
    channelLineBadgeFlagsCache[this] = flags
    return flags
}

@Composable
internal fun MobileChannelsTab(
    uiState: MainUiState,
    filteredChannelGroupList: ChannelGroupList,
    recentChannels: ChannelList,
    epgList: EpgList,
    currentChannel: Channel,
    favoriteChannels: ChannelFavoriteList,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    bottomContentPadding: Dp = 0.dp,
    onSelectChannel: (Channel) -> Unit,
    onSelectChannelLine: ((Channel, Int) -> Unit)? = null,
    onPlayCatchup: ((Channel, EpgProgramme) -> Unit)? = null,
    onToggleReserve: ((Channel, EpgProgramme) -> Unit)? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
    onToggleFavorite: (Channel) -> Unit,
    onOpenSourceSettings: () -> Unit,
    onReload: () -> Unit,
    sourceRefresh: MobileSourceRefresh,
    active: Boolean = true,
    onSourceChanged: () -> Unit = {},
) {
    val source = settingsViewModel.iptvSourceCurrent
    val sourceAnchor = rememberGlassPopupAnchor()
    var showSources by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active && showSources) showSources = false
    }
    var searchQuery by rememberSaveable(source) { mutableStateOf("") }
    var searchAnchor by rememberSaveable(source) { mutableStateOf<IntArray?>(null) }
    var searching by rememberSaveable(source) { mutableStateOf(false) }
    var selectedGroupKey by rememberSaveable(source) { mutableStateOf(GROUP_ALL) }
    var details by remember(source) { mutableStateOf<ChannelDetailsTarget?>(null) }
    val showGroupSheet = remember { mutableStateOf(false) }
    var pendingHideGroupName by remember { mutableStateOf<String?>(null) }
    val showHideGroupConfirm = remember { mutableStateOf(false) }
    val groupChipsState = rememberLazyListState()
    // Keep one list/grid state alive so switching groups reuses item subcompositions in place;
    // return from playback still restores offsets, while explicit group changes reset to top.
    val channelListState = rememberLazyListState()
    val channelGridState = rememberLazyGridState()
    var pendingRecentGroupRecord by remember(source) { mutableStateOf<String?>(null) }
    val viewMode = settingsViewModel.uiMobileChannelViewMode

    fun resetPosition() {
        channelListState.requestScrollToItem(0)
        channelGridState.requestScrollToItem(0)
    }

    var previousSource by remember { mutableStateOf(source) }
    LaunchedEffect(source) {
        if (previousSource != source) {
            previousSource = source
            groupChipsState.requestScrollToItem(0)
            resetPosition()
        }
    }

    fun cancelSearch() {
        searching = false
        searchQuery = ""
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = active && searching && details == null,
        onBackCompleted = ::cancelSearch,
    )

    val groupChannelsByName = remember(filteredChannelGroupList) {
        HashMap<String, ChannelList>(filteredChannelGroupList.size).apply {
            for (group in filteredChannelGroupList) {
                put(group.name, group.channelList)
            }
        }
    }
    val groupIndexByName = remember(filteredChannelGroupList) {
        HashMap<String, Int>(filteredChannelGroupList.size).apply {
            filteredChannelGroupList.forEachIndexed { idx, group ->
                put(group.name, idx)
            }
        }
    }

    val hasRecent = recentChannels.isNotEmpty()
    LaunchedEffect(hasRecent, groupChannelsByName) {
        if (groupChannelsByName.isEmpty()) return@LaunchedEffect
        if (selectedGroupKey == GROUP_RECENT && !hasRecent ||
            MobileRecentGroups.isRealGroup(selectedGroupKey) && selectedGroupKey !in groupChannelsByName
        ) {
            selectedGroupKey = GROUP_ALL
            resetPosition()
        }
    }

    val targetChipIndex = when (selectedGroupKey) {
        GROUP_ALL -> 0
        GROUP_RECENT -> 1
        else -> groupIndexByName[selectedGroupKey]?.plus(if (hasRecent) 2 else 1) ?: -1
    }
    val targetChipLabel = when (selectedGroupKey) {
        GROUP_ALL -> "全部"
        GROUP_RECENT -> "最近观看"
        else -> selectedGroupKey
    }
    val density = LocalDensity.current
    val showGroups = !searching && filteredChannelGroupList.isNotEmpty()
    var reselect by remember { mutableStateOf(0) }
    LaunchedEffect(targetChipIndex, selectedGroupKey, showGroups, active, reselect) {
        if (!active || !showGroups || targetChipIndex < 0) return@LaunchedEffect
        val layout = snapshotFlow { groupChipsState.layoutInfo }.first {
            it.totalItemsCount > targetChipIndex && it.visibleItemsInfo.isNotEmpty()
        }
        val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
        val visible = layout.visibleItemsInfo.firstOrNull { it.index == targetChipIndex }
        if (visible != null) {
            val delta = visible.offset + visible.size / 2f - center
            if ((delta < -1f && groupChipsState.canScrollBackward) ||
                (delta > 1f && groupChipsState.canScrollForward)
            ) {
                groupChipsState.animateScrollBy(delta)
            }
        } else {
            val estimatedWidthPx = with(density) {
                28.dp.toPx() + targetChipLabel.sumOf { ch ->
                    if (ch.code < 128) 7.5.sp.toPx().toDouble() else 13.sp.toPx().toDouble()
                }.toFloat()
            }
            val targetOffset = (center - estimatedWidthPx / 2f).toInt().coerceAtLeast(0)
            groupChipsState.animateScrollToItem(targetChipIndex, -targetOffset)
        }
    }

    LaunchedEffect(pendingRecentGroupRecord) {
        val groupKey = pendingRecentGroupRecord ?: return@LaunchedEffect
        yield()
        delay(120)
        val updated = MobileRecentGroups.record(settingsViewModel.uiMobileRecentGroups, groupKey)
        if (updated != settingsViewModel.uiMobileRecentGroups) {
            settingsViewModel.uiMobileRecentGroups = updated
        }
        pendingRecentGroupRecord = null
    }

    fun selectGroup(groupKey: String) {
        if (selectedGroupKey != groupKey) {
            selectedGroupKey = groupKey
            resetPosition()
        } else {
            reselect++
        }
        if (MobileRecentGroups.isRealGroup(groupKey)) {
            pendingRecentGroupRecord = groupKey
        }
    }

    fun requestHideGroup(groupName: String) {
        if (!MobileRecentGroups.isRealGroup(groupName)) return
        if (filteredChannelGroupList.size <= 1) {
            Snackbar.show("至少需要保留一个可见分组")
            return
        }
        pendingHideGroupName = groupName
        showHideGroupConfirm.value = true
    }

    val displayedChannels = remember(
        searchQuery,
        selectedGroupKey,
        filteredChannelGroupList,
        groupChannelsByName,
        recentChannels,
        epgList,
        nowMillis / 60_000L,
    ) {
        val trimmed = searchQuery.trim()
        if (trimmed.isNotEmpty()) {
            filteredChannelGroupList.channelList.filter { ch ->
                ch.name.contains(trimmed, ignoreCase = true) ||
                    ch.standardName.contains(trimmed, ignoreCase = true) ||
                    ch.epgName.contains(trimmed, ignoreCase = true) ||
                    epgList.currentProgramme(ch, nowMillis)?.title?.contains(trimmed, ignoreCase = true) == true
            }
        } else {
            when (selectedGroupKey) {
                GROUP_RECENT -> recentChannels
                GROUP_ALL -> filteredChannelGroupList.channelList
                else -> groupChannelsByName[selectedGroupKey] ?: ChannelList()
            }
        }
    }

    // A short result set can clamp a scroll request made in the cancel callback.
    // Wait until the original group has been measured before restoring its offset.
    LaunchedEffect(searching, displayedChannels.size, viewMode) {
        val anchor = searchAnchor ?: return@LaunchedEffect
        if (searching || displayedChannels.isEmpty()) return@LaunchedEffect
        if (viewMode == MobileChannelViewMode.GRID) {
            snapshotFlow { channelGridState.layoutInfo.totalItemsCount }.first { it == displayedChannels.size }
            channelGridState.scrollToItem(anchor[0], anchor[1])
        } else {
            snapshotFlow { channelListState.layoutInfo.totalItemsCount }.first { it == displayedChannels.size }
            channelListState.scrollToItem(anchor[0], anchor[1])
        }
        searchAnchor = null
    }

    MobileChannelScaffold(
        sourceName = source.name,
        count = displayedChannels.size,
        sourceAnchor = sourceAnchor,
        mode = viewMode,
        onModeChange = { settingsViewModel.uiMobileChannelViewMode = it },
        onOpenSources = { showSources = true },
        searching = searching,
        query = searchQuery,
        onQueryChange = {
            if (searchQuery != it) {
                searchQuery = it
                resetPosition()
            }
        },
        onSearch = {
            searching = true
            searchAnchor = if (viewMode == MobileChannelViewMode.GRID) {
                intArrayOf(channelGridState.firstVisibleItemIndex, channelGridState.firstVisibleItemScrollOffset)
            } else {
                intArrayOf(channelListState.firstVisibleItemIndex, channelListState.firstVisibleItemScrollOffset)
            }
        },
        onCancel = ::cancelSearch,
        showGroups = showGroups,
        groups = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    state = groupChipsState,
                    modifier = Modifier.weight(1f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val edge = 10.dp.toPx()
                            val left = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, edge)
                            val right = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - edge, size.width)
                            val rtl = layoutDirection == LayoutDirection.Rtl
                            onDrawWithContent {
                                drawContent()
                                if (groupChipsState.canScrollBackward) drawRect(if (rtl) right else left, blendMode = BlendMode.DstIn)
                                if (groupChipsState.canScrollForward) drawRect(if (rtl) left else right, blendMode = BlendMode.DstIn)
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = GROUP_ALL) {
                        MobileFilterChip(
                            channelGroup = true,
                            label = "全部",
                            selected = selectedGroupKey == GROUP_ALL,
                            onClick = { selectGroup(GROUP_ALL) },
                        )
                    }
                    if (hasRecent) {
                        item(key = GROUP_RECENT) {
                            MobileFilterChip(
                                channelGroup = true,
                                label = "最近观看",
                                selected = selectedGroupKey == GROUP_RECENT,
                                onClick = { selectGroup(GROUP_RECENT) },
                            )
                        }
                    }
                    items(filteredChannelGroupList, key = { "grp-${it.name}" }) { group ->
                        MobileFilterChip(
                            channelGroup = true,
                            label = group.name,
                            selected = selectedGroupKey == group.name,
                            onClick = { selectGroup(group.name) },
                            onLongClick = { requestHideGroup(group.name) },
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .channelGroupPill(selected = false)
                        .clickable { showGroupSheet.value = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "分组",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "展开分组面板",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        },
    ) { topInset ->
        if (filteredChannelGroupList.isEmpty() || uiState is MainUiState.Error) {
            Box(Modifier.padding(top = topInset, bottom = bottomContentPadding)) {
                when {
                    uiState is MainUiState.Error -> {
                        MobileStateCard(
                            title = "订阅源加载失败",
                            message = uiState.message ?: "请检查网络连接或订阅源链接",
                            primaryText = "重试加载",
                            onPrimaryClick = onReload,
                            secondaryText = "管理订阅源",
                            onSecondaryClick = onOpenSourceSettings,
                        )
                    }

                    uiState is MainUiState.Loading -> {
                        MobileStateCard(
                            title = uiState.message ?: "正在加载频道…",
                            message = "首次获取或解析订阅源可能需要几秒钟",
                            primaryText = "管理订阅源",
                            onPrimaryClick = onOpenSourceSettings,
                        )
                    }

                    else -> {
                        MobileStateCard(
                            title = "暂无可用频道",
                            message = if (settingsViewModel.iptvSourceList.isEmpty()) {
                                "尚未添加订阅源，可在设置中手动添加或通过局域网配置导入。"
                            } else {
                                "当前订阅源没有可显示的频道，请检查订阅链接或分组隐藏设置。"
                            },
                            primaryText = "配置订阅源",
                            onPrimaryClick = onOpenSourceSettings,
                            secondaryText = "刷新重试",
                            onSecondaryClick = onReload,
                        )
                    }
                }
            }
            return@MobileChannelScaffold
        }
        val favoriteChannelSet = remember(favoriteChannels, settingsViewModel.iptvChannelFavoriteEnable) {
            if (!settingsViewModel.iptvChannelFavoriteEnable || favoriteChannels.isEmpty()) {
                emptySet()
            } else {
                favoriteChannels.mapTo(HashSet(favoriteChannels.size)) { it.channel }
            }
        }

        val favoriteEnabled = settingsViewModel.iptvChannelFavoriteEnable
        val showLogo = settingsViewModel.uiShowChannelLogo
        val overrideLogo = settingsViewModel.iptvChannelLogoOverride
        val logoProvider = settingsViewModel.iptvChannelLogoProvider
        val showProgress = settingsViewModel.uiShowEpgProgrammeProgress
        val lastPlayedChannel = settingsViewModel.iptvChannelLastPlay
        val openChannelDetails: (Channel) -> Unit = remember(source) {
            { ch -> details = ChannelDetailsTarget(ch) }
        }

        if (displayedChannels.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "没有匹配的频道",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else if (viewMode == MobileChannelViewMode.GRID) {
            LazyVerticalGrid(
                overscrollEffect = null,
                state = channelGridState,
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier.fillMaxSize().mobileScrollBar(channelGridState, bottomContentPadding, topInset).mobileOverScroll(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = topInset + 4.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Positional keys keep visible card nodes, squircle layers, and AsyncImagePainters
                // mounted in-place across group switches instead of detaching and rebuilding all slots.
                items(
                    items = displayedChannels,
                    contentType = { CONTENT_TYPE_CHANNEL_GRID_CARD },
                ) { channel ->
                    val isFav = channel in favoriteChannelSet
                    MobileChannelGridCard(
                        channel = channel,
                        isPlaying = channel == currentChannel,
                        isLastPlayed = currentChannel == Channel.EMPTY &&
                            channel != Channel.EMPTY &&
                            channel == lastPlayedChannel,
                        isFavorite = isFav,
                        favoriteEnabled = favoriteEnabled,
                        showLogo = showLogo,
                        overrideLogo = overrideLogo,
                        logoProvider = logoProvider,
                        showProgress = showProgress,
                        epgList = epgList,
                        nowMillis = nowMillis,
                        onClick = { onSelectChannel(channel) },
                        onLongPress = { openChannelDetails(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
                    )
                }
            }
        } else {
            LazyColumn(
                overscrollEffect = null,
                state = channelListState,
                modifier = Modifier.fillMaxSize().mobileScrollBar(channelListState, bottomContentPadding, topInset).mobileOverScroll(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = topInset + 4.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = displayedChannels,
                    contentType = { CONTENT_TYPE_CHANNEL_ROW },
                ) { channel ->
                    val isFav = channel in favoriteChannelSet
                    MobileChannelCard(
                        channel = channel,
                        isPlaying = channel == currentChannel,
                        isLastPlayed = currentChannel == Channel.EMPTY &&
                            channel != Channel.EMPTY &&
                            channel == lastPlayedChannel,
                        isFavorite = isFav,
                        favoriteEnabled = favoriteEnabled,
                        showLogo = showLogo,
                        overrideLogo = overrideLogo,
                        logoProvider = logoProvider,
                        showProgress = showProgress,
                        epgList = epgList,
                        nowMillis = nowMillis,
                        onClick = { onSelectChannel(channel) },
                        onLongPress = { openChannelDetails(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
                    )
                }
            }
        }
    }

    MobileChannelSourcePopup(
        show = showSources,
        anchor = sourceAnchor,
        sourceName = source.name,
        count = displayedChannels.size,
        sources = settingsViewModel.iptvSourceList,
        current = source,
        refresh = sourceRefresh,
        onDismiss = { showSources = false },
        onManage = onOpenSourceSettings,
        onSelect = {
            if (it != source) onSourceChanged()
            sourceRefresh.select(it, settingsViewModel, onReload)
        },
    )

    MobileChannelDetailsSheet(
        target = details,
        settings = settingsViewModel,
        epgList = epgList,
        nowMillis = nowMillis,
        onPlay = onSelectChannel,
        onPlayLine = onSelectChannelLine,
        onPlayCatchup = onPlayCatchup,
        onToggleReserve = onToggleReserve,
        onToggleFavorite = onToggleFavorite,
        preferredLine = preferredLine,
        onDismiss = { details = null },
    )

    MobileGroupPickerSheet(
        show = showGroupSheet,
        filteredChannelGroupList = filteredChannelGroupList,
        recentChannelsCount = recentChannels.size,
        selectedGroupKey = selectedGroupKey,
        recentGroupNames = settingsViewModel.uiMobileRecentGroups,
        onSelectGroup = ::selectGroup,
        onClearRecentGroups = { settingsViewModel.uiMobileRecentGroups = emptyList() },
        onRequestHideGroup = ::requestHideGroup,
    )

    MobileGlassDialog(
        show = showHideGroupConfirm.value,
        title = "隐藏频道分组",
        summary = "确定要隐藏“${pendingHideGroupName.orEmpty()}”吗？之后可在“设置 → 频道分组显示”中重新开启。",
        onDismissRequest = { showHideGroupConfirm.value = false },
    ) {
        MobileDialogButtonRow(
            dismissText = "取消",
            onDismiss = { showHideGroupConfirm.value = false },
            confirmText = "隐藏此组",
            onConfirm = {
                val target = pendingHideGroupName
                showHideGroupConfirm.value = false
                if (!target.isNullOrBlank()) {
                    if (selectedGroupKey == target) {
                        selectedGroupKey = GROUP_ALL
                    }
                    showGroupSheet.value = false
                    settingsViewModel.iptvChannelGroupHiddenList =
                        settingsViewModel.iptvChannelGroupHiddenList + target
                    onReload()
                    Snackbar.show("已隐藏分组：$target")
                }
            },
        )
    }
}

@Composable
private fun MobileGroupPickerSheet(
    show: MutableState<Boolean>,
    filteredChannelGroupList: ChannelGroupList,
    recentChannelsCount: Int,
    selectedGroupKey: String,
    recentGroupNames: List<String>,
    onSelectGroup: (String) -> Unit,
    onClearRecentGroups: () -> Unit,
    onRequestHideGroup: (String) -> Unit,
) {
    var groupQuery by remember { mutableStateOf("") }
    LaunchedEffect(show.value) {
        if (!show.value) groupQuery = ""
    }

    val gridState = rememberLazyGridState()
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.72f

    MobileGlassBottomSheet(
        show = show.value,
        title = "选择频道分组 (${filteredChannelGroupList.size})",
        headerBottomContent = {
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                MobileSearchField(
                    query = groupQuery,
                    onQueryChange = { groupQuery = it },
                    label = "搜索分组名称（长按分组可隐藏）",
                )
            }
        },
        scrollOffset = gridState::sheetScrollOffset,
        onDismissRequest = { show.value = false },
    ) { headerPadding ->
        val visibleRecentGroups = remember(recentGroupNames, filteredChannelGroupList) {
            MobileRecentGroups.visibleRecent(recentGroupNames, filteredChannelGroupList)
        }
        val matchingGroups = remember(filteredChannelGroupList, groupQuery) {
            MobileRecentGroups.filterGroups(filteredChannelGroupList, groupQuery)
        }
        val isFiltering = groupQuery.isNotBlank()

        if (isFiltering && matchingGroups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .mobileSheetScrollPadding(headerPadding)
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "没有匹配的分组",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            LazyVerticalGrid(
                overscrollEffect = null,
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .mobileSheetScrollBar(gridState, headerPadding).mobileOverScroll(),
                contentPadding = mobileSheetContentPadding(headerPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isFiltering && visibleRecentGroups.isNotEmpty()) {
                    item(
                        key = "sheet-recent-header",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Column(
                            modifier = Modifier.padding(bottom = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "最近浏览",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    text = "清除",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .squircleClip(8.dp)
                                        .clickable(onClick = onClearRecentGroups)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                visibleRecentGroups.forEach { group ->
                                    MobileFilterChip(
                                        label = "${group.name} (${group.channelList.size})",
                                        selected = selectedGroupKey == group.name,
                                        onClick = {
                                            onSelectGroup(group.name)
                                            show.value = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isFiltering) {
                    if (recentChannelsCount > 0) {
                        item(key = "sheet-$GROUP_RECENT") {
                            MobileGroupGridCard(
                                title = "最近观看",
                                count = recentChannelsCount,
                                selected = selectedGroupKey == GROUP_RECENT,
                                onClick = {
                                    onSelectGroup(GROUP_RECENT)
                                    show.value = false
                                },
                            )
                        }
                    }
                    item(key = "sheet-$GROUP_ALL") {
                        MobileGroupGridCard(
                            title = "全部频道",
                            count = filteredChannelGroupList.channelList.size,
                            selected = selectedGroupKey == GROUP_ALL,
                            onClick = {
                                onSelectGroup(GROUP_ALL)
                                show.value = false
                            },
                        )
                    }
                }

                items(matchingGroups, key = { "sheet-grp-${it.name}" }) { group ->
                    MobileGroupGridCard(
                        title = group.name,
                        count = group.channelList.size,
                        selected = selectedGroupKey == group.name,
                        onClick = {
                            onSelectGroup(group.name)
                            show.value = false
                        },
                        onLongClick = { onRequestHideGroup(group.name) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MobileGroupGridCard(
    title: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val darkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val primary = MiuixTheme.colorScheme.primary
    val bgColor = if (selected) {
        primary.copy(alpha = 0.16f)
    } else if (darkTheme) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.04f)
    }
    val borderColor = if (selected) {
        primary.copy(alpha = 0.75f)
    } else if (darkTheme) {
        Color.White.copy(alpha = 0.09f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .squircleSurface(bgColor, 12.dp)
            .squircleBorder(if (selected) 1.2.dp else 0.7.dp, borderColor, 12.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) primary else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "$count 个频道",
            fontSize = 11.5.sp,
            color = if (selected) primary.copy(alpha = 0.85f) else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MobileViewModeToggle(
    mode: MobileChannelViewMode,
    onModeChange: (MobileChannelViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MiuixTheme.colorScheme.primary
    Row(
        modifier = modifier
            .squircleClip(14.dp)
            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val options = listOf(
            MobileChannelViewMode.LIST to Icons.AutoMirrored.Rounded.ViewList,
            MobileChannelViewMode.GRID to Icons.Rounded.GridView,
        )
        options.forEach { (itemMode, icon) ->
            val selected = mode == itemMode
            val colors = MiuixTheme.colorScheme
            val background by animateColorAsState(
                if (selected) colors.surface else Color.Transparent,
                label = "channelViewModeBackground",
            )
            val tint by animateColorAsState(
                if (selected) primary else colors.onSurfaceVariantSummary,
                label = "channelViewModeIcon",
            )
            Box(
                modifier = Modifier
                    .squircleClip(12.dp)
                    .background(background)
                    .clickable { if (!selected) onModeChange(itemMode) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = itemMode.label,
                    tint = tint,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
internal fun MobileFavoritesTab(
    orderedFavorites: ChannelFavoriteList,
    allChannels: ChannelList,
    epgList: EpgList,
    currentChannel: Channel,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    bottomContentPadding: Dp = 0.dp,
    onSelectChannel: (Channel) -> Unit,
    onSelectChannelLine: ((Channel, Int) -> Unit)? = null,
    onPlayCatchup: ((Channel, EpgProgramme) -> Unit)? = null,
    onToggleReserve: ((Channel, EpgProgramme) -> Unit)? = null,
    preferredLine: (Channel) -> ChannelLine? = { it.lineList.firstOrNull() },
    onToggleFavorite: (Channel) -> Unit,
    onClearFavorites: () -> Unit,
) {
    val confirmClear = remember { mutableStateOf(false) }
    var details by remember(settingsViewModel.iptvSourceCurrent) { mutableStateOf<ChannelDetailsTarget?>(null) }
    val viewMode = settingsViewModel.uiMobileChannelViewMode
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "我的收藏 (${orderedFavorites.size})",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (orderedFavorites.isNotEmpty() && settingsViewModel.iptvChannelFavoriteEnable) {
                    MobileViewModeToggle(
                        mode = viewMode,
                        onModeChange = { settingsViewModel.uiMobileChannelViewMode = it },
                    )
                    Row(
                        modifier = Modifier
                            .squircleClip(16.dp)
                            .clickable { confirmClear.value = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "清空",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        if (!settingsViewModel.iptvChannelFavoriteEnable) {
            MobileStateCard(
                title = "频道收藏已关闭",
                message = "启用收藏功能后可在此快速访问常看频道。",
                primaryText = "开启频道收藏",
                onPrimaryClick = { settingsViewModel.iptvChannelFavoriteEnable = true },
            )
            return
        }

        if (orderedFavorites.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无收藏频道，点击频道右侧星标即可加入收藏",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            return
        }

        val multiSource = remember(orderedFavorites) {
            orderedFavorites.map { it.iptvSourceName }.distinct().size > 1
        }
        val channelByGroupAndName = remember(allChannels) {
            HashMap<Pair<String, String>, Channel>(allChannels.size).apply {
                for (ch in allChannels) {
                    putIfAbsent(ch.groupName to ch.name, ch)
                }
            }
        }
        val channelByIdentity = remember(allChannels) {
            HashMap<Channel, Channel>(allChannels.size).apply {
                for (ch in allChannels) {
                    putIfAbsent(ch, ch)
                }
            }
        }
        val grouped = remember(orderedFavorites, multiSource) {
            orderedFavorites.groupBy { fav ->
                if (multiSource && fav.iptvSourceName.isNotBlank()) {
                    "${fav.iptvSourceName} · ${fav.groupName.ifBlank { "默认分组" }}"
                } else {
                    fav.groupName.ifBlank { "收藏频道" }
                }
            }
        }

        if (viewMode == MobileChannelViewMode.GRID) {
            LazyVerticalGrid(
                overscrollEffect = null,
                state = gridState,
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier.fillMaxSize().mobileScrollBar(gridState, bottomContentPadding).mobileOverScroll(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 4.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                grouped.forEach { (sectionTitle, sectionItems) ->
                    item(
                        key = "fav-grid-header-$sectionTitle",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        SmallTitle(
                            text = sectionTitle,
                            insideMargin = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    items(
                        items = sectionItems,
                        key = { fav -> "fav-grid-${fav.iptvSourceName}-${fav.groupName}-${fav.channel.name}-${fav.channel.lineList.firstOrNull()?.url.orEmpty()}" },
                    ) { fav ->
                        val resolved = remember(fav, channelByGroupAndName, channelByIdentity, settingsViewModel.iptvSourceCurrent) {
                            if (fav.iptvSourceName == settingsViewModel.iptvSourceCurrent.name) {
                                channelByGroupAndName[fav.groupName to fav.channel.name]
                                    ?: channelByIdentity[fav.channel]
                                    ?: fav.channel
                            } else {
                                fav.channel
                            }
                        }
                        MobileChannelGridCard(
                            channel = resolved,
                            isPlaying = resolved == currentChannel,
                            isLastPlayed = currentChannel == Channel.EMPTY &&
                                resolved != Channel.EMPTY &&
                                resolved == settingsViewModel.iptvChannelLastPlay,
                            isFavorite = true,
                            favoriteEnabled = true,
                            showLogo = settingsViewModel.uiShowChannelLogo,
                            overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                            logoProvider = settingsViewModel.iptvChannelLogoProvider,
                            showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                            epgList = epgList,
                            nowMillis = nowMillis,
                            onClick = { onSelectChannel(resolved) },
                            onLongPress = { details = ChannelDetailsTarget(resolved, fav) },
                            onToggleFavorite = { onToggleFavorite(fav.channel) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                overscrollEffect = null,
                state = listState,
                modifier = Modifier.fillMaxSize().mobileScrollBar(listState, bottomContentPadding).mobileOverScroll(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 6.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                grouped.forEach { (sectionTitle, sectionItems) ->
                    item(key = "fav-header-$sectionTitle") {
                        SmallTitle(
                            text = sectionTitle,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    items(
                        items = sectionItems,
                        key = { fav -> "fav-${fav.iptvSourceName}-${fav.groupName}-${fav.channel.name}-${fav.channel.lineList.firstOrNull()?.url.orEmpty()}" },
                    ) { fav ->
                        val resolved = remember(fav, channelByGroupAndName, channelByIdentity, settingsViewModel.iptvSourceCurrent) {
                            if (fav.iptvSourceName == settingsViewModel.iptvSourceCurrent.name) {
                                channelByGroupAndName[fav.groupName to fav.channel.name]
                                    ?: channelByIdentity[fav.channel]
                                    ?: fav.channel
                            } else {
                                fav.channel
                            }
                        }
                        MobileChannelCard(
                            channel = resolved,
                            isPlaying = resolved == currentChannel,
                            isLastPlayed = currentChannel == Channel.EMPTY &&
                                resolved != Channel.EMPTY &&
                                resolved == settingsViewModel.iptvChannelLastPlay,
                            isFavorite = true,
                            favoriteEnabled = true,
                            showLogo = settingsViewModel.uiShowChannelLogo,
                            overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                            logoProvider = settingsViewModel.iptvChannelLogoProvider,
                            showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                            epgList = epgList,
                            nowMillis = nowMillis,
                            onClick = { onSelectChannel(resolved) },
                            onLongPress = { details = ChannelDetailsTarget(resolved, fav) },
                            onToggleFavorite = { onToggleFavorite(fav.channel) },
                        )
                    }
                }
            }
        }
    }

    MobileChannelDetailsSheet(
        target = details,
        settings = settingsViewModel,
        epgList = epgList,
        nowMillis = nowMillis,
        onPlay = onSelectChannel,
        onPlayLine = onSelectChannelLine,
        onPlayCatchup = onPlayCatchup,
        onToggleReserve = onToggleReserve,
        onToggleFavorite = onToggleFavorite,
        preferredLine = preferredLine,
        onDismiss = { details = null },
    )

    MobileGlassDialog(
        show = confirmClear.value,
        title = "清空所有收藏",
        summary = "确定要移除全部已收藏的频道吗？此操作无法撤销。",
        onDismissRequest = { confirmClear.value = false },
    ) {
        MobileDialogButtonRow(
            dismissText = "取消",
            onDismiss = { confirmClear.value = false },
            confirmText = "确认清空",
            onConfirm = {
                confirmClear.value = false
                onClearFavorites()
            },
        )
    }
}

@Composable
internal fun MobileChannelGridCard(
    channel: Channel,
    isPlaying: Boolean,
    isLastPlayed: Boolean = false,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    showLogo: Boolean,
    overrideLogo: Boolean,
    logoProvider: String,
    showProgress: Boolean,
    epgList: EpgList,
    nowMillis: Long,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val liveProgramme = remember(epgList, channel, nowMillis / 15_000L) {
        epgList.currentProgramme(channel, nowMillis)
    }
    val programmeTitle = liveProgramme?.title?.takeIf { it.isNotBlank() } ?: EpgDisplaySchedule.UNKNOWN_TITLE
    val badgeFlags = channel.cachedBadgeFlags()
    val hasReplay = (badgeFlags and 1) != 0
    val isIpv6 = (badgeFlags and 2) != 0
    val primaryColor = MiuixTheme.colorScheme.primary

    val preferredUrl = remember(channel, overrideLogo, logoProvider) {
        channel.resolveLogo(overrideLogo, logoProvider)?.takeIf { it.isNotBlank() }
    }
    val fallbackUrl = channel.logo?.takeIf { it.isNotBlank() && it != preferredUrl }
    var useFallback by remember(preferredUrl, fallbackUrl) { mutableStateOf(false) }
    val activeUrl = if (!useFallback) preferredUrl ?: fallbackUrl else fallbackUrl
    var loadFailed by remember(activeUrl) { mutableStateOf(false) }
    val hasLogoToRender = showLogo && activeUrl != null && !loadFailed

    var extractedBackdrop by remember(preferredUrl, fallbackUrl, darkTheme) {
        mutableStateOf<LogoBackdropColors?>(
            LogoBackdropPalette.peekCached(preferredUrl, darkTheme)
                ?: LogoBackdropPalette.peekCached(fallbackUrl, darkTheme)
        )
    }
    val backdrop = when {
        !hasLogoToRender -> LogoBackdropPalette.fallbackColors(channel.name, darkTheme)
        extractedBackdrop != null -> extractedBackdrop!!
        else -> LogoBackdropPalette.neutralPlaceholderColors(darkTheme)
    }

    val stageIsDark = darkTheme || backdrop.isPredominantlyLightLogo

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPlaying) {
                    Modifier.squircleBorder(1.5.dp, primaryColor, CardDefaults.CornerRadius)
                } else {
                    Modifier
                }
            ),
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
        onLongPress = onLongPress,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(backdrop.startArgb), Color(backdrop.endArgb)),
                            start = Offset.Zero,
                            end = Offset(480f, 270f),
                        )
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.64f)
                        .fillMaxHeight(0.58f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!hasLogoToRender) {
                        MobileStageMonogramText(
                            name = channel.name,
                            lightText = stageIsDark,
                        )
                    } else {
                        AsyncImage(
                            model = remember(context, activeUrl) { channelLogoRequest(context, activeUrl) },
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            onSuccess = { state ->
                                val cached = LogoBackdropPalette.peekCached(activeUrl, darkTheme)
                                if (cached != null) {
                                    if (extractedBackdrop != cached) extractedBackdrop = cached
                                } else {
                                    (state.result.image as? BitmapImage)?.bitmap?.let { bmp ->
                                        val extracted = LogoBackdropPalette.extractFromBitmap(
                                            cacheKey = activeUrl,
                                            bitmap = bmp,
                                            darkTheme = darkTheme,
                                            fallbackSeed = channel.name,
                                        )
                                        if (extractedBackdrop != extracted) extractedBackdrop = extracted
                                    }
                                }
                            },
                            onError = {
                                if (!useFallback && preferredUrl != null && fallbackUrl != null) {
                                    useFallback = true
                                } else {
                                    loadFailed = true
                                }
                            },
                        )
                    }
                }

                if (isPlaying) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .squircleClip(6.dp)
                            .background(primaryColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                        Text(
                            text = "播放中",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                } else if (isLastPlayed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        MobileStageOverlayPill(
                            text = "上次观看",
                            stageIsDark = stageIsDark,
                        )
                    }
                }

                if (favoriteEnabled) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (stageIsDark) Color.Black.copy(alpha = 0.26f)
                                else Color.Black.copy(alpha = 0.08f)
                            )
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏频道",
                            tint = if (isFavorite) {
                                FavoriteStarColor
                            } else if (stageIsDark) {
                                Color.White.copy(alpha = 0.85f)
                            } else {
                                Color(0xFF475569)
                            },
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (hasReplay || isIpv6 || channel.lineList.size > 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isIpv6) {
                            MobileStageOverlayPill(text = "IPv6", stageIsDark = stageIsDark)
                        }
                        if (channel.lineList.size > 1) {
                            MobileStageOverlayPill(text = "${channel.lineList.size}线", stageIsDark = stageIsDark)
                        }
                        if (hasReplay) {
                            MobileStageOverlayPill(
                                text = "回看",
                                stageIsDark = stageIsDark,
                                accentColor = primaryColor,
                            )
                        }
                    }
                }

                if (showProgress && liveProgramme != null &&
                    liveProgramme.title != EpgDisplaySchedule.UNKNOWN_TITLE &&
                    liveProgramme.endAt > liveProgramme.startAt
                ) {
                    val ratio = liveProgramme.progress(nowMillis).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(
                                if (stageIsDark) Color.White.copy(alpha = 0.18f)
                                else Color.Black.copy(alpha = 0.10f)
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .background(primaryColor),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (channel.index >= 0) {
                        Text(
                            text = channel.no,
                            fontSize = 11.sp,
                            color = if (isPlaying) primaryColor else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontWeight = FontWeight.Medium,
                            style = MiuixTheme.textStyles.main,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = channel.name,
                        fontSize = 14.sp,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isPlaying) primaryColor else MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = programmeTitle,
                    fontSize = 11.5.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MobileStageMonogramText(
    name: String,
    lightText: Boolean,
) {
    Text(
        text = name.take(5),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (lightText) Color.White.copy(alpha = 0.88f) else Color(0xFF334155),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MobileStageOverlayPill(
    text: String,
    stageIsDark: Boolean,
    accentColor: Color? = null,
) {
    val bg = when {
        accentColor != null -> accentColor.copy(alpha = 0.88f)
        stageIsDark -> Color.Black.copy(alpha = 0.42f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val fg = when {
        accentColor != null -> Color.White
        stageIsDark -> Color.White.copy(alpha = 0.92f)
        else -> Color(0xFF334155)
    }
    Box(
        modifier = Modifier
            .squircleClip(5.dp)
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MobileChannelCard(
    channel: Channel,
    isPlaying: Boolean,
    isLastPlayed: Boolean = false,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    showLogo: Boolean,
    overrideLogo: Boolean,
    logoProvider: String,
    showProgress: Boolean,
    epgList: EpgList,
    nowMillis: Long,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val liveProgramme = remember(epgList, channel, nowMillis / 15_000L) {
        epgList.currentProgramme(channel, nowMillis)
    }
    val colors = MiuixTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(start = 6.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
        onClick = onClick,
        onLongPress = onLongPress,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showLogo || channel.index >= 0 || isLastPlayed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (showLogo) {
                        MobileChannelLogo(
                            channel = channel,
                            overrideLogo = overrideLogo,
                            logoProvider = logoProvider,
                            modifier = Modifier.size(width = 52.dp, height = 30.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (channel.index >= 0) {
                            Text(
                                text = channel.no,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = if (isPlaying) colors.primary else colors.onSurfaceVariantSummary,
                                fontWeight = FontWeight.Medium,
                                style = MiuixTheme.textStyles.main,
                            )
                        }
                        if (isLastPlayed) {
                            Text("上次", fontSize = 10.sp, lineHeight = 15.sp, color = colors.primary)
                        }
                    }
                }
            }
            MobileChannelText(
                title = channel.name,
                programme = liveProgramme,
                showProgress = showProgress,
                nowMillis = nowMillis,
                isPlaying = isPlaying,
                modifier = Modifier.weight(1f),
            )

            if (favoriteEnabled) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏频道",
                        tint = if (isFavorite) FavoriteStarColor else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MobileChannelText(
    title: String,
    programme: EpgProgramme?,
    showProgress: Boolean,
    nowMillis: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val named = programme?.takeUnless { EpgDisplaySchedule.isPlaceholderTitle(it.title) }
    val nameStyle = MiuixTheme.textStyles.main.copy(
        fontSize = 15.sp,
        fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
        color = if (isPlaying) colors.primary else colors.onSurface,
    )
    Column(modifier) {
        if (isPlaying && named == null) {
            // Only measure the active row. Keep a two-line name still whenever it fits.
            BoxWithConstraints {
                val measurer = rememberTextMeasurer()
                val width = constraints.maxWidth
                val scroll = remember(title, nameStyle, measurer, width) {
                    measurer.measure(title, style = nameStyle, maxLines = 2,
                        constraints = Constraints(maxWidth = width)).hasVisualOverflow
                }
                Text(title, style = nameStyle, maxLines = if (scroll) 1 else 2,
                    modifier = if (scroll) Modifier.basicMarquee() else Modifier,
                    overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(title, style = nameStyle, maxLines = if (named == null) 2 else 1,
                modifier = if (isPlaying) Modifier.basicMarquee() else Modifier,
                overflow = TextOverflow.Ellipsis)
        }
        if (named != null) {
            Spacer(Modifier.height(3.dp))
            Text(named.title, fontSize = 12.sp, color = colors.onSurfaceVariantSummary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showProgress) MobileProgrammeProgress(named, nowMillis)
        }
    }
}

@Composable
internal fun MobileProgrammeProgress(programme: EpgProgramme?, nowMillis: Long) {
    if (programme == null || programme.title == EpgDisplaySchedule.UNKNOWN_TITLE ||
        programme.endAt <= programme.startAt
    ) return

    Spacer(modifier = Modifier.height(5.dp))
    LinearProgressIndicator(
        progress = programme.progress(nowMillis).coerceIn(0f, 1f),
        modifier = Modifier.fillMaxWidth(),
        height = 3.dp,
    )
}

@Composable
internal fun MobileChannelLogo(
    channel: Channel,
    overrideLogo: Boolean,
    logoProvider: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val darkTheme = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val preferredUrl = remember(channel, overrideLogo, logoProvider) {
        channel.resolveLogo(overrideLogo, logoProvider)?.takeIf { it.isNotBlank() }
    }
    val fallbackUrl = channel.logo?.takeIf { it.isNotBlank() && it != preferredUrl }

    var isLightLogo by remember(preferredUrl, fallbackUrl, darkTheme) {
        mutableStateOf(
            LogoBackdropPalette.peekCached(preferredUrl, darkTheme)?.isPredominantlyLightLogo
                ?: LogoBackdropPalette.peekCached(fallbackUrl, darkTheme)?.isPredominantlyLightLogo
                ?: false
        )
    }

    val boxBg = if (!darkTheme && isLightLogo) {
        Color(0xFF3B4759)
    } else {
        MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .squircleClip(8.dp)
            .background(boxBg)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        var useFallback by remember(preferredUrl, fallbackUrl) { mutableStateOf(false) }
        val activeUrl = if (!useFallback) preferredUrl ?: fallbackUrl else fallbackUrl
        var loadFailed by remember(activeUrl) { mutableStateOf(false) }

        if (activeUrl == null || loadFailed) {
            MobileLogoFallbackText(channel.name)
        } else {
            AsyncImage(
                model = remember(context, activeUrl) { channelLogoRequest(context, activeUrl) },
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    val cached = LogoBackdropPalette.peekCached(activeUrl, darkTheme)
                    if (cached != null) {
                        if (isLightLogo != cached.isPredominantlyLightLogo) {
                            isLightLogo = cached.isPredominantlyLightLogo
                        }
                    } else {
                        (state.result.image as? BitmapImage)?.bitmap?.let { bmp ->
                            val light = LogoBackdropPalette.extractFromBitmap(
                                cacheKey = activeUrl,
                                bitmap = bmp,
                                darkTheme = darkTheme,
                                fallbackSeed = channel.name,
                            ).isPredominantlyLightLogo
                            if (isLightLogo != light) isLightLogo = light
                        }
                    }
                },
                onError = {
                    if (!useFallback && preferredUrl != null && fallbackUrl != null) {
                        useFallback = true
                    } else {
                        loadFailed = true
                    }
                },
            )
        }
    }
}

@Composable
private fun MobileLogoFallbackText(name: String) {
    Text(
        text = name.take(4),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.channelGroupPill(selected: Boolean): Modifier {
    val colors = MiuixTheme.colorScheme
    val shape = heightIn(min = 32.dp).clip(CircleShape)
    return if (selected) shape.background(colors.primary)
    else shape.background(colors.onSurface.copy(alpha = 0.09f))
        .border(0.8.dp, colors.onSurface.copy(alpha = 0.12f), CircleShape)
}

@Composable
internal fun MobileFilterChip(
    channelGroup: Boolean = false,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val textColor = when {
        selected -> Color.White
        channelGroup -> colors.onSurfaceVariantSummary
        else -> colors.onSurface
    }
    val chip = if (channelGroup) {
        Modifier.channelGroupPill(selected)
    } else {
        Modifier.squircleClip(18.dp).background(if (selected) colors.primary else colors.surfaceVariant)
    }
    Box(
        modifier = chip
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MobileMiniBadge(
    text: String,
    highlight: Boolean = false,
) {
    val bg = if (highlight) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MiuixTheme.colorScheme.surfaceVariant
    }
    val fg = if (highlight) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .squircleClip(5.dp)
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MobileStateCard(
    title: String,
    message: String,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(20.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = message,
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (secondaryText != null && onSecondaryClick != null) {
                        TextButton(
                            text = secondaryText,
                            onClick = onSecondaryClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TextButton(
                        text = primaryText,
                        onClick = onPrimaryClick,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        }
    }
}
