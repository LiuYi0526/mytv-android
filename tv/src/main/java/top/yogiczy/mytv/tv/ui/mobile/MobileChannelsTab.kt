package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelFavoriteList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme.Companion.progress
import top.yogiczy.mytv.core.data.utils.ChannelPlayback
import top.yogiczy.mytv.tv.ui.screen.channels.components.channelLogoRequest
import top.yogiczy.mytv.tv.ui.screen.channels.components.resolveLogo
import top.yogiczy.mytv.tv.ui.screen.main.MainUiState
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val GROUP_RECENT = "__recent__"
private const val GROUP_ALL = "__all__"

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
    onToggleFavorite: (Channel) -> Unit,
    onOpenSourceSettings: () -> Unit,
    onReload: () -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedGroupKey by rememberSaveable { mutableStateOf(GROUP_ALL) }

    val hasRecent = recentChannels.isNotEmpty()
    LaunchedEffect(hasRecent, filteredChannelGroupList) {
        if (selectedGroupKey == GROUP_RECENT && !hasRecent) {
            selectedGroupKey = GROUP_ALL
        } else if (selectedGroupKey != GROUP_ALL && selectedGroupKey != GROUP_RECENT &&
            filteredChannelGroupList.none { it.name == selectedGroupKey }
        ) {
            selectedGroupKey = GROUP_ALL
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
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
                return
            }

            uiState is MainUiState.Loading && filteredChannelGroupList.isEmpty() -> {
                MobileStateCard(
                    title = uiState.message ?: "正在加载频道…",
                    message = "首次获取或解析订阅源可能需要几秒钟",
                    primaryText = "管理订阅源",
                    onPrimaryClick = onOpenSourceSettings,
                )
                return
            }

            filteredChannelGroupList.isEmpty() -> {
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
                return
            }
        }

        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            MobileSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                label = "搜索频道或当前节目",
            )
        }

        if (searchQuery.isBlank()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasRecent) {
                    item(key = GROUP_RECENT) {
                        MobileFilterChip(
                            label = "最近观看",
                            selected = selectedGroupKey == GROUP_RECENT,
                            onClick = { selectedGroupKey = GROUP_RECENT },
                        )
                    }
                }
                item(key = GROUP_ALL) {
                    MobileFilterChip(
                        label = "全部 (${filteredChannelGroupList.channelList.size})",
                        selected = selectedGroupKey == GROUP_ALL,
                        onClick = { selectedGroupKey = GROUP_ALL },
                    )
                }
                items(filteredChannelGroupList, key = { "grp-${it.name}" }) { group ->
                    MobileFilterChip(
                        label = "${group.name} (${group.channelList.size})",
                        selected = selectedGroupKey == group.name,
                        onClick = { selectedGroupKey = group.name },
                    )
                }
            }
        }

        val displayedChannels = remember(
            searchQuery,
            selectedGroupKey,
            filteredChannelGroupList,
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
                        EpgDisplaySchedule.recent(
                            epgList.displayGuide(ch, nowMillis).programmeList,
                            nowMillis,
                        ).now?.title?.contains(trimmed, ignoreCase = true) == true
                }
            } else {
                when (selectedGroupKey) {
                    GROUP_RECENT -> recentChannels
                    GROUP_ALL -> filteredChannelGroupList.channelList
                    else -> filteredChannelGroupList.firstOrNull { it.name == selectedGroupKey }?.channelList
                        ?: ChannelList()
                }
            }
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
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = 8.dp,
                    end = 12.dp,
                    bottom = bottomContentPadding + 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = displayedChannels,
                    key = { ch -> "${ch.groupName}-${ch.index}-${ch.name}-${ch.lineList.firstOrNull()?.url.orEmpty()}" },
                ) { channel ->
                    val isFav = settingsViewModel.iptvChannelFavoriteEnable &&
                        favoriteChannels.any { it.channel == channel }
                    MobileChannelCard(
                        channel = channel,
                        isPlaying = channel == currentChannel,
                        isFavorite = isFav,
                        favoriteEnabled = settingsViewModel.iptvChannelFavoriteEnable,
                        showLogo = settingsViewModel.uiShowChannelLogo,
                        overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                        logoProvider = settingsViewModel.iptvChannelLogoProvider,
                        showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                        epgList = epgList,
                        nowMillis = nowMillis,
                        onClick = { onSelectChannel(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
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
    val darkTheme = isSystemInDarkTheme()
    val primary = MiuixTheme.colorScheme.primary
    val shape = RoundedCornerShape(12.dp)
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
            .clip(shape)
            .background(bgColor)
            .border(if (selected) 1.2.dp else 0.7.dp, borderColor, shape)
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
internal fun MobileFavoritesTab(
    orderedFavorites: ChannelFavoriteList,
    allChannels: ChannelList,
    epgList: EpgList,
    currentChannel: Channel,
    settingsViewModel: SettingsViewModel,
    nowMillis: Long,
    bottomContentPadding: Dp = 0.dp,
    onSelectChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onClearFavorites: () -> Unit,
) {
    val confirmClear = remember { mutableStateOf(false) }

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
            if (orderedFavorites.isNotEmpty() && settingsViewModel.iptvChannelFavoriteEnable) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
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
        val grouped = remember(orderedFavorites, multiSource) {
            orderedFavorites.groupBy { fav ->
                if (multiSource && fav.iptvSourceName.isNotBlank()) {
                    "${fav.iptvSourceName} · ${fav.groupName.ifBlank { "默认分组" }}"
                } else {
                    fav.groupName.ifBlank { "收藏频道" }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                    val resolved = remember(fav, allChannels, settingsViewModel.iptvSourceCurrent) {
                        if (fav.iptvSourceName == settingsViewModel.iptvSourceCurrent.name) {
                            allChannels.firstOrNull { it.groupName == fav.groupName && it.name == fav.channel.name }
                                ?: allChannels.firstOrNull { it == fav.channel }
                                ?: fav.channel
                        } else {
                            fav.channel
                        }
                    }
                    MobileChannelCard(
                        channel = resolved,
                        isPlaying = resolved == currentChannel,
                        isFavorite = true,
                        favoriteEnabled = true,
                        showLogo = settingsViewModel.uiShowChannelLogo,
                        overrideLogo = settingsViewModel.iptvChannelLogoOverride,
                        logoProvider = settingsViewModel.iptvChannelLogoProvider,
                        showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                        epgList = epgList,
                        nowMillis = nowMillis,
                        onClick = { onSelectChannel(resolved) },
                        onToggleFavorite = { onToggleFavorite(fav.channel) },
                    )
                }
            }
        }
    }

    MobileGlassDialog(
        show = confirmClear.value,
        title = "清空所有收藏",
        summary = "确定要移除全部已收藏的频道吗？此操作无法撤销。",
        onDismissRequest = { confirmClear.value = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "取消",
                onClick = { confirmClear.value = false },
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    confirmClear.value = false
                    onClearFavorites()
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("确认清空")
            }
        }
    }
}

@Composable
internal fun MobileChannelCard(
    channel: Channel,
    isPlaying: Boolean,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    showLogo: Boolean,
    overrideLogo: Boolean,
    logoProvider: String,
    showProgress: Boolean,
    epgList: EpgList,
    nowMillis: Long,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val liveProgramme = remember(epgList, channel, nowMillis / 15_000L) {
        EpgDisplaySchedule.recent(
            epgList.displayGuide(channel, nowMillis).programmeList,
            nowMillis,
        ).now
    }
    val programmeTitle = liveProgramme?.title?.takeIf { it.isNotBlank() } ?: EpgDisplaySchedule.UNKNOWN_TITLE
    val hasReplay = remember(channel) { channel.lineList.any(ChannelPlayback::isSupported) }
    val primaryColor = MiuixTheme.colorScheme.primary

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showLogo) {
                MobileChannelLogo(
                    channel = channel,
                    overrideLogo = overrideLogo,
                    logoProvider = logoProvider,
                    modifier = Modifier.size(width = 56.dp, height = 38.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isPlaying) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(primaryColor),
                        )
                    }
                    if (channel.index >= 0) {
                        Text(
                            text = channel.no,
                            fontSize = 12.sp,
                            color = if (isPlaying) primaryColor else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        text = channel.name,
                        fontSize = 15.sp,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                        color = if (isPlaying) primaryColor else MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (channel.lineList.size > 1) {
                        MobileMiniBadge(text = "${channel.lineList.size}线")
                    }
                    if (hasReplay) {
                        MobileMiniBadge(text = "回看", highlight = true)
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = programmeTitle,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (showProgress) {
                    MobileProgrammeProgress(liveProgramme, nowMillis)
                }
            }

            if (favoriteEnabled) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏频道",
                        tint = if (isFavorite) Color(0xFFFFB300) else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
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
    val preferredUrl = remember(channel, overrideLogo, logoProvider) {
        channel.resolveLogo(overrideLogo, logoProvider)?.takeIf { it.isNotBlank() }
    }
    val fallbackUrl = channel.logo?.takeIf { it.isNotBlank() && it != preferredUrl }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (preferredUrl == null) {
            MobileLogoFallbackText(channel.name)
        } else {
            SubcomposeAsyncImage(
                model = remember(context, preferredUrl) { channelLogoRequest(context, preferredUrl) },
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                error = {
                    if (fallbackUrl != null) {
                        SubcomposeAsyncImage(
                            model = remember(context, fallbackUrl) { channelLogoRequest(context, fallbackUrl) },
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            error = { MobileLogoFallbackText(channel.name) },
                        )
                    } else {
                        MobileLogoFallbackText(channel.name)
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

@Composable
internal fun MobileFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.surfaceVariant
    }
    val textColor = if (selected) {
        Color.White
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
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
            .clip(RoundedCornerShape(5.dp))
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (secondaryText != null && onSecondaryClick != null) {
                        TextButton(
                            text = secondaryText,
                            onClick = onSecondaryClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = onPrimaryClick,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(primaryText, color = Color.White)
                    }
                }
            }
        }
    }
}
