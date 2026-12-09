package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.VideoTrackMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class MobileTrackMenu(val title: String, val icon: ImageVector) {
    Video("视轨", Icons.Rounded.Videocam),
    Audio("音轨", Icons.Rounded.GraphicEq),
    Subtitle("字幕", Icons.Rounded.Subtitles),
    Translation("字幕翻译", Icons.Rounded.AutoAwesome),
}

private data class TrackOption(val title: String, val selected: Boolean, val apply: () -> Unit)

@Composable
internal fun MobilePlaybackTrackControls(
    videoPlayerState: VideoPlayerState,
    mainContentState: MainContentState,
    expandedMenu: MobileTrackMenu?,
    onMenuChange: (MobileTrackMenu?) -> Unit,
    translationMode: SubtitleTranslationMode,
    onTranslationModeChange: (SubtitleTranslationMode) -> Unit,
    onSettings: () -> Unit,
) {
    val metadata = videoPlayerState.metadata
    val supportsTrackControl = videoPlayerState.instance is Media3VideoPlayer
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.background(Color.Black.copy(alpha = .58f), shape), verticalAlignment = Alignment.CenterVertically) {
        MobileTrackMenu.entries.forEach { menu ->
            val enabled = when (menu) {
                MobileTrackMenu.Video -> supportsTrackControl && metadata.videoTracks.isNotEmpty()
                MobileTrackMenu.Audio -> supportsTrackControl && metadata.audioTracks.isNotEmpty()
                MobileTrackMenu.Subtitle -> metadata.subtitleTracks.isNotEmpty()
                MobileTrackMenu.Translation -> supportsTrackControl && metadata.subtitleTracks.isNotEmpty()
            }
            // The popup uses the same box as its button for positioning.
            androidx.compose.foundation.layout.Box {
                IconButton(onClick = { onMenuChange(menu) }, enabled = enabled, modifier = Modifier.size(38.dp)) {
                    Icon(
                        menu.icon, menu.title, modifier = Modifier.size(20.dp),
                        tint = when {
                            !enabled -> Color.White.copy(alpha = .35f)
                            menu == MobileTrackMenu.Translation && translationMode != SubtitleTranslationMode.OFF -> Color(0xFFFFC107)
                            else -> Color.White
                        },
                    )
                }
                if (expandedMenu == menu && enabled) {
                    val options = when (menu) {
                        MobileTrackMenu.Video -> buildList {
                            val mode = metadata.videoTrackMode
                            add(TrackOption("关闭", mode == VideoTrackMode.DISABLED) { videoPlayerState.selectVideoTrack(null) })
                            if (metadata.supportsAdaptiveVideo || mode == VideoTrackMode.ADAPTIVE) {
                                add(TrackOption("自动（随网速）", mode == VideoTrackMode.ADAPTIVE) {
                                    videoPlayerState.setAdaptiveVideoTrackSelection(true)
                                })
                            }
                            metadata.videoTracks.forEachIndexed { index, track ->
                                add(TrackOption(track.shortLabel.ifBlank { "视轨 ${index + 1}" },
                                    track.isSelected == true && mode != VideoTrackMode.ADAPTIVE && mode != VideoTrackMode.DISABLED) {
                                    videoPlayerState.selectVideoTrack(track)
                                })
                            }
                        }

                        MobileTrackMenu.Audio -> buildList {
                            add(TrackOption("关闭", metadata.audioTracks.none { it.isSelected == true }) {
                                videoPlayerState.selectAudioTrack(null)
                            })
                            metadata.audioTracks.forEachIndexed { index, track ->
                                add(TrackOption(track.shortLabel.ifBlank { "音轨 ${index + 1}" }, track.isSelected == true) {
                                    videoPlayerState.selectAudioTrack(track)
                                })
                            }
                        }

                        MobileTrackMenu.Subtitle -> buildList {
                            val showDefault = supportsTrackControl && videoPlayerState.tracksReady
                            val closedLabel = if (showDefault && metadata.subtitleTracks.none { it.isDefault }) "关闭（默认）" else "关闭"
                            add(TrackOption(closedLabel, metadata.subtitleTracks.none { it.isSelected == true }) {
                                mainContentState.selectSubtitleTrack(null)
                            })
                            metadata.subtitleTracks.forEachIndexed { index, track ->
                                val label = track.shortLabel.ifBlank { "字幕 ${index + 1}" }
                                add(TrackOption(if (showDefault && track.isDefault) "$label（默认）" else label,
                                    track.isSelected == true) { mainContentState.selectSubtitleTrack(track) })
                            }
                        }

                        MobileTrackMenu.Translation -> SubtitleTranslationMode.entries.map { mode ->
                            TrackOption(mode.title, mode == translationMode) { onTranslationModeChange(mode) }
                        }
                    }
                    MobileTrackPopup(menu.title, options, onDismiss = { onMenuChange(null) })
                }
            }
        }
        IconButton(onClick = onSettings, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Rounded.Settings, "播放设置", modifier = Modifier.size(20.dp), tint = Color.White)
        }
    }
}

@Composable
private fun MobileTrackPopup(title: String, options: List<TrackOption>, onDismiss: () -> Unit) {
    val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(margin) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
                val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
                val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width else anchorBounds.left
                val y = anchorBounds.top - popupContentSize.height - margin
                return IntOffset(x.coerceIn(margin, maxX), y.coerceIn(margin, maxY))
            }
        }
    }
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Popup(position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(
            Modifier.widthIn(min = 206.dp, max = 280.dp).shadow(12.dp, shape)
                .clip(shape).background(colors.surface).padding(vertical = 8.dp),
        ) {
            Text(title, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
            Column(Modifier.heightIn(max = 234.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(option.selected, role = Role.RadioButton, onClick = {
                                option.apply()
                                onDismiss()
                            }).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp),
                            tint = if (option.selected) colors.primary else Color.Transparent)
                        Text(option.title, modifier = Modifier.weight(1f), fontSize = 14.sp,
                            fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = colors.onSurface)
                    }
                }
            }
        }
    }
}
