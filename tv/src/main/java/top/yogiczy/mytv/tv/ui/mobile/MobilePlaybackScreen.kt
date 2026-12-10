package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.first
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelGroupIdx
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.epg.EpgDisplaySchedule
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.epg.EpgList.Companion.displayGuide
import top.yogiczy.mytv.core.data.entities.epg.EpgProgramme
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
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
    onToggleFullscreen: (Boolean) -> Unit,
    onToggleScreenLock: () -> Unit,
    onBack: () -> Unit,
) {
    val channel = mainContentState.currentChannel
    val lineIndex = mainContentState.currentChannelLineIdx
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
    val showInfo = remember { mutableStateOf(false) }
    val inline = !isFullscreen && !inPictureInPicture
    val colors = MiuixTheme.colorScheme

    Column(Modifier.fillMaxSize().background(if (inline) colors.surface else Color.Black)) {
        if (inline) {
            Row(
                modifier = Modifier.fillMaxWidth().zIndex(1f).background(colors.surface)
                    .statusBarsPadding().padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(46.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回频道浏览", tint = colors.onSurface)
                }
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
                if (isFavorite != null) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(44.dp)) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            if (isFavorite) "取消收藏" else "收藏频道",
                            tint = if (isFavorite) Color(0xFFFFB300) else colors.onSurface,
                        )
                    }
                }
                IconButton(onClick = { showInfo.value = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Info, "播放信息", tint = colors.onSurface)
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
            onToggleFavorite = onToggleFavorite,
            onToggleFullscreen = onToggleFullscreen,
            onToggleScreenLock = onToggleScreenLock,
        )

        if (inline) {
            Row(Modifier.fillMaxWidth().zIndex(1f).background(colors.surface)
                .selectableGroup().padding(horizontal = 12.dp, vertical = 5.dp)) {
                PlaybackPanel.entries.forEach { choice ->
                    val active = choice == panel
                    val label = if (choice == PlaybackPanel.Lines && channel.lineList.isNotEmpty()) {
                        "线路 ${lineIndex + 1}/${channel.lineList.size}"
                    } else choice.label
                    Box(
                        modifier = Modifier.weight(1f).height(46.dp)
                            .selectable(active, role = Role.Tab, onClick = { panel = choice }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) colors.primary else colors.onSurfaceVariantSummary)
                        if (active) {
                            Box(Modifier.align(Alignment.BottomCenter).size(width = 28.dp, height = 3.dp)
                                .background(colors.primary, RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }

            // Draw behind the visible system gesture handle. Only the end of the list needs clearance.
            val gestureInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val listPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = gestureInset)
            Box(Modifier.weight(1f).fillMaxWidth().zIndex(1f).background(colors.surface)) {
                when (panel) {
                    PlaybackPanel.Groups -> LazyColumn(contentPadding = listPadding) {
                        item {
                            PlaybackListRow("全部频道", "${allChannels.size} 个频道", selected = groupName == null) {
                                groupName = null
                                panel = PlaybackPanel.Channels
                            }
                        }
                        items(channelGroups) { group ->
                            PlaybackListRow(group.name.ifBlank { "未分组" }, "${group.channelList.size} 个频道",
                                selected = group.name == groupName) {
                                groupName = group.name
                                panel = PlaybackPanel.Channels
                            }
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
                        LazyColumn(state = state, contentPadding = listPadding) {
                            itemsIndexed(channels) { _, entry ->
                                val live = remember(epgList, entry, nowMillis / 15_000L) {
                                    EpgDisplaySchedule.recent(epgList.displayGuide(entry, nowMillis).programmeList, nowMillis).now
                                }?.takeUnless { it.title == EpgDisplaySchedule.UNKNOWN_TITLE }
                                PlaybackListRow(
                                    title = entry.name,
                                    programme = live,
                                    showProgress = settingsViewModel.uiShowEpgProgrammeProgress,
                                    nowMillis = nowMillis,
                                    selected = entry === current,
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
                                        if (entry !== current) {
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
                        onPlayLiveChannel = {
                            if (mainContentState.playbackStatus != null) {
                                mainContentState.changeCurrentChannel(it, lineIndex, forceReload = true)
                            }
                        },
                        onPlayCatchup = { entry, programme -> mainContentState.changeCurrentChannel(entry, lineIndex, programme) },
                        onToggleReserve = mainContentState::reverseEpgProgrammeOrNot,
                    )

                    PlaybackPanel.Lines -> MobilePlaybackLines(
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

    MobilePlaybackInfoSheet(showInfo, channel, settingsViewModel, videoPlayerState)
}

@Composable
private fun PlaybackListRow(
    title: String,
    programme: EpgProgramme?,
    showProgress: Boolean,
    nowMillis: Long,
    selected: Boolean,
    leading: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(if (selected) colors.primary.copy(alpha = .12f) else Color.Transparent)
                .selectable(selected, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (selected) colors.primary else colors.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val programmeTitle = programme?.title.orEmpty()
                if (programmeTitle.isNotBlank()) {
                    Text(programmeTitle, color = colors.onSurfaceVariantSummary, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (showProgress) {
                    MobileProgrammeProgress(programme, nowMillis)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.onSurface.copy(alpha = .08f)))
    }
}
