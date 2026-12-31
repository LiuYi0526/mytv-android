package top.yogiczy.mytv.tv.ui.mobile

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelGroupIdx
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.currentProgramme
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.theme.FavoriteStarColor
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class PlaybackPanel(val label: String) {
    Groups("分类"), Channels("频道"), Programmes("节目单"), Lines("线路"),
}

@Composable
internal fun MobilePlaybackScreen(
    videoPlayerState: VideoPlayerState,
    mainContentState: MainContentState,
    channelGroups: ChannelGroupList,
    epgList: EpgList,
    settingsViewModel: SettingsViewModel,
    isFavorite: Boolean?,
    isFullscreen: Boolean,
    isScreenLocked: Boolean,
    revealLockTrigger: Int,
    inPictureInPicture: Boolean,
    nowMillis: Long,
    onToggleFavorite: () -> Unit,
    onToggleChannelFavorite: ((Channel) -> Unit)? = null,
    onToggleFullscreen: (Boolean) -> Unit,
    onToggleScreenLock: () -> Unit,
    onBack: () -> Unit,
) {
    val channel = mainContentState.currentChannel
    val lineIndex = mainContentState.currentChannelLineIdx
    val sender = LocalLinkSender.current
    val allChannels = remember(channelGroups) { channelGroups.channelList }
    val playingGroup = remember(channelGroups, channel.groupName, channel.index, channel) {
        channelGroups.getOrNull(channelGroups.channelGroupIdx(channel))
    }
    var panel by rememberSaveable {
        mutableStateOf(if (mainContentState.currentPlaybackEpgProgramme == null) PlaybackPanel.Channels else PlaybackPanel.Programmes)
    }
    var groupName by rememberSaveable { mutableStateOf(playingGroup?.name) }
    LaunchedEffect(playingGroup?.name) {
        if (groupName != null) groupName = playingGroup?.name
    }
    var showInfo by remember { mutableStateOf(false) }
    var details by remember(settingsViewModel.iptvSourceCurrent, isFullscreen, inPictureInPicture) {
        mutableStateOf<ChannelDetailsTarget?>(null)
    }
    var trackMenu by remember { mutableStateOf<MobileTrackMenu?>(null) }
    val trackMenuAnchors = rememberMobileTrackMenuAnchors()
    var translationMode by rememberSaveable { mutableStateOf(SubtitleTranslationMode.OFF) }
    LaunchedEffect(inPictureInPicture) {
        if (inPictureInPicture) {
            showInfo = false
            trackMenu = null
        }
    }
    val inline = !isFullscreen && !inPictureInPicture
    val density = LocalDensity.current
    var windowBottomPx by remember { mutableIntStateOf(0) }
    var playerBottomPx by remember { mutableIntStateOf(0) }
    val sheetHeight = if (inline) {
        val availablePx = if (playerBottomPx > 0) (windowBottomPx - playerBottomPx).coerceAtLeast(0) else 0
        with(density) { availablePx.toDp() }
    } else {
        null
    }
    val colors = MiuixTheme.colorScheme
    val pageColor = if (inline) colors.surface else Color.Black
    val playbackBackdrop = if (!inPictureInPicture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        settingsViewModel.uiMobileBlurEnabled && isRuntimeShaderSupported()
    ) {
        // Fill the SurfaceView hole only in the sampled layer, keeping live video visible.
        rememberLayerBackdrop(onDrawUnderlay = { drawRect(pageColor) })
    } else {
        null
    }
    val glassScene = remember(playbackBackdrop) { playbackBackdrop?.let(::MobileGlassScene) }
    val captureBackdrop = playbackBackdrop?.takeIf { trackMenu != null || (glassScene?.openOverlays ?: 0) > 0 }

    CompositionLocalProvider(
        LocalMobileGlassScene provides glassScene,
        LocalPlaybackSheetHeight provides sheetHeight,
    ) {
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { coords ->
                windowBottomPx = (coords.positionInWindow().y + coords.size.height).roundToInt()
            },
        ) {
            Column(
                Modifier.fillMaxSize()
                    .then(if (captureBackdrop != null) Modifier.layerBackdrop(captureBackdrop) else Modifier)
                    .background(pageColor),
            ) {
                if (inline) {
                    Row(
                        modifier = Modifier.fillMaxWidth().zIndex(1f).background(colors.surface)
                            .statusBarsPadding().padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MobileBackButton(onClick = onBack, label = "返回频道浏览")
                        if (settingsViewModel.uiShowChannelLogo && channel != Channel.EMPTY) {
                            MobileChannelLogo(
                                channel, settingsViewModel.iptvChannelLogoOverride, settingsViewModel.iptvChannelLogoProvider,
                                modifier = Modifier.size(width = 42.dp, height = 32.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                channel.name.ifBlank { "播放" }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = channel.groupName.ifBlank { settingsViewModel.iptvSourceCurrent.name }
                            if (subtitle.isNotBlank()) {
                                Text(subtitle, fontSize = 12.sp, color = colors.onSurfaceVariantSummary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        GlassFloatingToolbar(outSidePadding = PaddingValues(0.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ConnectTvButton(channel, lineIndex, mainContentState.currentPlaybackEpgProgramme)
                                if (isFavorite != null) {
                                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            if (isFavorite) "取消收藏" else "收藏频道",
                                            tint = if (isFavorite) FavoriteStarColor else colors.onSurface,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showInfo = true },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(Icons.Rounded.Info, "播放信息", tint = colors.onSurface)
                                }
                            }
                        }
                    }
                }

                MobilePlayerSection(
                    videoPlayerState = videoPlayerState,
                    mainContentState = mainContentState,
                    allChannels = allChannels,
                    epgList = epgList,
                    settingsViewModel = settingsViewModel,
                    isFavorite = isFavorite,
                    isFullscreen = isFullscreen,
                    isScreenLocked = isScreenLocked,
                    revealLockTrigger = revealLockTrigger,
                    inPictureInPicture = inPictureInPicture,
                    nowMillis = nowMillis,
                    trackMenu = trackMenu,
                    trackMenuAnchors = trackMenuAnchors,
                    onTrackMenuChange = { trackMenu = it },
                    trackBackdrop = playbackBackdrop,
                    translationMode = translationMode,
                    onToggleFavorite = onToggleFavorite,
                    onToggleFullscreen = onToggleFullscreen,
                    onToggleScreenLock = onToggleScreenLock,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        playerBottomPx = (coords.positionInWindow().y + coords.size.height).roundToInt()
                    },
                )

                if (inline) {
                    PlaybackTabs(panel, lineIndex, channel.lineList.size) { panel = it }

                    // Draw behind the visible system gesture handle. Only the end of the list needs clearance.
                    val gestureInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val listPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = gestureInset)
                    val groupGridState = rememberLazyGridState()
                    AnimatedContent(
                        targetState = panel,
                        modifier = Modifier.weight(1f).fillMaxWidth().zIndex(1f).background(colors.surface),
                        transitionSpec = { (fadeIn(tween(180)) togetherWith fadeOut(tween(120))) using null },
                        label = "playbackTabContent",
                    ) { activePanel ->
                        when (activePanel) {
                            PlaybackPanel.Groups -> LazyVerticalGrid(
                overscrollEffect = null,
                                state = groupGridState,
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize().mobileScrollBar(groupGridState, gestureInset).mobileOverScroll(),
                                contentPadding = listPadding,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item(key = "all-channels") {
                                    MobileGroupGridCard(
                                        title = "全部频道",
                                        count = allChannels.size,
                                        selected = groupName == null,
                                        onClick = {
                                            groupName = null
                                            panel = PlaybackPanel.Channels
                                        },
                                    )
                                }
                                items(channelGroups, key = { "group-${it.name}" }) { group ->
                                    MobileGroupGridCard(
                                        title = group.name.ifBlank { "未分组" },
                                        count = group.channelList.size,
                                        selected = group.name == groupName,
                                        onClick = {
                                            groupName = group.name
                                            panel = PlaybackPanel.Channels
                                        },
                                    )
                                }
                            }

                            PlaybackPanel.Channels -> {
                                val channels = channelGroups.firstOrNull { it.name == groupName }?.channelList ?: allChannels
                                val current = remember(channels, channel, channel.groupName, channel.index) {
                                    channels.resolveChannel(channel)
                                }
                                val currentIndex = remember(channels, current) { channels.indexOfFirst { it === current } }
                                val state = key(groupName) {
                                    rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0))
                                }
                                LaunchedEffect(state, channels, currentIndex) {
                                    if (currentIndex < 0) return@LaunchedEffect
                                    val visibleItems = snapshotFlow { state.layoutInfo.visibleItemsInfo }
                                        .first { it.isNotEmpty() }
                                    if (visibleItems.none { it.index == currentIndex }) {
                                        state.scrollToItem(currentIndex)
                                    }
                                }
                                LazyColumn(
                                    overscrollEffect = null,
                                    state = state,
                                    modifier = Modifier.fillMaxSize().mobileScrollBar(state, gestureInset).mobileOverScroll(),
                                    contentPadding = listPadding,
                                ) {
                                    itemsIndexed(
                                        items = channels,
                                        contentType = { _, _ -> "playback_channel_row" },
                                    ) { _, entry ->
                                        val live = remember(epgList, entry, nowMillis / 15_000L) {
                                            epgList.currentProgramme(entry, nowMillis)
                                        }
                                        PlaybackListRow(
                                            title = entry.name,
                                            programme = live,
                                            showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                                            nowMillis = nowMillis,
                                            selected = entry === current,
                                            onLongPress = { details = ChannelDetailsTarget(entry) },
                                            leading = {
                                                if (settingsViewModel.uiShowChannelLogo) {
                                                    MobileChannelLogo(
                                                        entry, settingsViewModel.iptvChannelLogoOverride,
                                                        settingsViewModel.iptvChannelLogoProvider,
                                                        modifier = Modifier.size(width = 52.dp, height = 32.dp),
                                                    )
                                                }
                                            },
                                            onClick = {
                                                if (sender?.controlsTv == true) {
                                                    sender.play(entry)
                                                } else if (entry !== current) {
                                                    mainContentState.changeCurrentChannel(entry)
                                                } else if (mainContentState.playbackStatus != null) {
                                                    mainContentState.changeCurrentChannel(entry, lineIndex, forceReload = true)
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            PlaybackPanel.Programmes -> MobileEpgTab(
                                allChannels = allChannels,
                                currentChannel = channel,
                                currentPlaybackProgramme = mainContentState.currentPlaybackEpgProgramme,
                                epgList = epgList,
                                reserveList = settingsViewModel.epgChannelReserveList,
                                settingsViewModel = settingsViewModel,
                                nowMillis = nowMillis,
                                bottomContentPadding = gestureInset,
                                playerLineIndex = lineIndex,
                                playerLine = mainContentState.currentPlaybackLine,
                                onPlayLiveChannel = {
                                    if (sender?.controlsTv == true) {
                                        sender.play(it, lineIndex)
                                    } else if (mainContentState.playbackStatus != null) {
                                        mainContentState.changeCurrentChannel(it, lineIndex)
                                    }
                                },
                                onPlayCatchup = { entry, programme ->
                                    if (sender?.controlsTv == true) {
                                        sender.play(entry, lineIndex, programme)
                                    } else mainContentState.changeCurrentChannel(entry, lineIndex, programme)
                                },
                                onToggleReserve = mainContentState::reverseEpgProgrammeOrNot,
                            )

                            PlaybackPanel.Lines -> MobilePlaybackLines(
                                source = settingsViewModel.iptvSourceCurrent,
                                player = videoPlayerState,
                                channel = channel,
                                currentLineIdx = lineIndex,
                                probeEnabled = settingsViewModel.videoPlayerLineProbeEnabled,
                                onSelectLine = { if (it != lineIndex) mainContentState.changeCurrentChannel(channel, it) },
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = listPadding,
                            )
                        }
                    }
                }
            }

            // These menus sample the page layer and need room outside the clipped video area.
            if (!inPictureInPicture && !isScreenLocked) {
                MobilePlaybackTrackMenus(
                    videoPlayerState = videoPlayerState,
                    mainContentState = mainContentState,
                    expandedMenu = trackMenu,
                    anchors = trackMenuAnchors,
                    backdrop = playbackBackdrop,
                    translationMode = translationMode,
                    onTranslationModeChange = { translationMode = it },
                    onDismiss = { trackMenu = null },
                )
            }
        }

        if (!inPictureInPicture) {
            if (sender != null) MobileTvLinkSheet(sender, channelGroups.channelList, settingsViewModel)
            MobileChannelDetailsSheet(
                target = details,
                settings = settingsViewModel,
                epgList = epgList,
                nowMillis = nowMillis,
                onPlay = { entry ->
                    if (sender?.controlsTv == true) {
                        sender.play(entry)
                    } else if (entry == channel) {
                        mainContentState.changeCurrentChannel(entry, lineIndex, forceReload = mainContentState.playbackStatus != null)
                    } else {
                        mainContentState.changeCurrentChannel(entry)
                    }
                },
                onPlayLine = { entry, selectedLineIdx ->
                    if (sender?.controlsTv == true) {
                        sender.play(entry, selectedLineIdx)
                    } else {
                        mainContentState.changeCurrentChannel(
                            entry,
                            lineIdx = selectedLineIdx,
                            forceReload = entry == channel && mainContentState.playbackStatus != null,
                        )
                    }
                },
                onPlayCatchup = { entry, prog ->
                    val targetLineIdx = if (entry == channel) lineIndex else null
                    if (sender?.controlsTv == true) {
                        sender.play(entry, targetLineIdx, prog)
                    } else {
                        mainContentState.changeCurrentChannel(entry, lineIdx = targetLineIdx, playbackEpgProgramme = prog)
                    }
                },
                onToggleReserve = mainContentState::reverseEpgProgrammeOrNot,
                onToggleFavorite = onToggleChannelFavorite,
                currentChannel = channel,
                currentPlaybackProgramme = mainContentState.currentPlaybackEpgProgramme,
                preferredLine = mainContentState::preferredLine,
                playerLineIndex = lineIndex,
                playerLine = mainContentState.currentPlaybackLine,
                onDismiss = { details = null },
            )
            MobilePlaybackInfoSheet(
                show = showInfo,
                channel = channel,
                settings = settingsViewModel,
                player = videoPlayerState,
                onDismissRequest = { showInfo = false },
            )
        }
    }
}

@Composable
private fun PlaybackTabs(
    panel: PlaybackPanel,
    lineIndex: Int,
    lineCount: Int,
    onSelect: (PlaybackPanel) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val backdrop = rememberLayerBackdrop()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().zIndex(1f).padding(horizontal = 8.dp, vertical = 5.dp)) {
        // Sample only the strip underneath the tabs, never the video or the indicator itself.
        Box(Modifier.matchParentSize().clip(CircleShape).layerBackdrop(backdrop).background(colors.surface))
        val count = PlaybackPanel.entries.size
        val tabWidth = with(GlassSegmentedTabRowDefaults) {
            (maxWidth - TrackPadding * 2 - TabGap * (count - 1)) / count - TabPaddingHorizontal * 2
        }
        val fraction = "${lineIndex + 1}/$lineCount"
        val fullLabel = "线路 $fraction"
        val labelWidth = measurer.measure(fullLabel, MiuixTheme.textStyles.subtitle).size.width
        val availableWidth = with(LocalDensity.current) { tabWidth.roundToPx() }
        val tabs = PlaybackPanel.entries.map {
            when {
                it != PlaybackPanel.Lines || lineCount == 0 -> it.label
                labelWidth <= availableWidth -> fullLabel
                else -> fraction
            }
        }
        GlassSegmentedTabRow(
            tabs = tabs,
            selectedIndex = panel.ordinal,
            onSelect = { onSelect(PlaybackPanel.entries[it]) },
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
            shadow = null,
            selectedContentColor = colors.primary,
            contentColor = colors.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun PlaybackListRow(
    title: String,
    programme: EpgProgramme?,
    showProgress: Boolean,
    nowMillis: Long,
    selected: Boolean,
    onLongPress: () -> Unit,
    leading: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(if (selected) colors.primary.copy(alpha = .12f) else Color.Transparent)
                .semantics { this.selected = selected }
                .combinedClickable(onClick = onClick, onLongClick = onLongPress, onLongClickLabel = "频道详情")
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading()
            MobileChannelText(
                title = title,
                programme = programme,
                showProgress = showProgress,
                nowMillis = nowMillis,
                isPlaying = selected,
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.onSurface.copy(alpha = .08f)))
    }
}
