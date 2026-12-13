package top.yogiczy.mytv.tv.ui.mobile

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.tv.ui.screensold.main.components.MainContentState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer.Metadata.VideoTrackMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTransformPopup
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class MobileTrackMenu(val title: String, val icon: ImageVector) {
    Video("视轨", Icons.Rounded.Videocam),
    Audio("音轨", Icons.Rounded.GraphicEq),
    Subtitle("字幕", Icons.Rounded.Subtitles),
    Translation("字幕翻译", Icons.Rounded.AutoAwesome),
}

private data class TrackOption(val title: String, val selected: Boolean, val apply: () -> Unit)

@Composable
internal fun rememberMobileTrackMenuAnchors(): Map<MobileTrackMenu, GlassPopupAnchor> =
    MobileTrackMenu.entries.associateWith { rememberGlassPopupAnchor() }

private fun MobileTrackMenu.isAvailable(player: VideoPlayerState): Boolean {
    val metadata = player.metadata
    val supportsTrackControl = player.instance is Media3VideoPlayer
    return when (this) {
        MobileTrackMenu.Video -> supportsTrackControl && metadata.videoTracks.isNotEmpty()
        MobileTrackMenu.Audio -> supportsTrackControl && metadata.audioTracks.isNotEmpty()
        MobileTrackMenu.Subtitle -> metadata.subtitleTracks.isNotEmpty()
        MobileTrackMenu.Translation -> supportsTrackControl && metadata.subtitleTracks.isNotEmpty()
    }
}

@Composable
internal fun MobilePlaybackTrackControls(
    videoPlayerState: VideoPlayerState,
    anchors: Map<MobileTrackMenu, GlassPopupAnchor>,
    toolbarBackdrop: Backdrop?,
    onOpenMenu: (MobileTrackMenu) -> Unit,
    translationMode: SubtitleTranslationMode,
    onSettings: () -> Unit,
) {
    GlassFloatingToolbar(
        modifier = if (toolbarBackdrop == null) {
            Modifier.border(0.5.dp, Color.White.copy(alpha = .24f), RoundedCornerShape(18.dp))
        } else {
            Modifier
        },
        backdrop = toolbarBackdrop,
        cornerRadius = 18.dp,
        outSidePadding = PaddingValues(0.dp),
        material = GlassMaterials.puredThinGlass(isDark = true),
        fill = Color(0xB31A1C22),
        shadow = null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MobileTrackMenu.entries.forEach { menu ->
                val enabled = menu.isAvailable(videoPlayerState)
                val anchor = anchors.getValue(menu)
                IconButton(
                    onClick = { onOpenMenu(menu) },
                    enabled = enabled,
                    modifier = Modifier.size(38.dp).glassPopupAnchor(anchor, cornerRadius = 19.dp),
                ) {
                    Icon(
                        menu.icon, menu.title,
                        modifier = Modifier.size(20.dp).glassPopupAnchorContent(anchor),
                        tint = if (enabled) menu.iconColor(translationMode) else Color.White.copy(alpha = .35f),
                    )
                }
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.Settings, "播放设置", modifier = Modifier.size(20.dp), tint = Color.White)
            }
        }
    }
}

private fun MobileTrackMenu.iconColor(translationMode: SubtitleTranslationMode): Color =
    if (this == MobileTrackMenu.Translation && translationMode != SubtitleTranslationMode.OFF) Color(0xFFFFC107)
    else Color.White

@Composable
internal fun BoxScope.MobilePlaybackTrackMenus(
    videoPlayerState: VideoPlayerState,
    mainContentState: MainContentState,
    expandedMenu: MobileTrackMenu?,
    anchors: Map<MobileTrackMenu, GlassPopupAnchor>,
    backdrop: Backdrop?,
    translationMode: SubtitleTranslationMode,
    onTranslationModeChange: (SubtitleTranslationMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val scene = LocalMobileGlassScene.current
    MobileTrackMenu.entries.forEach { menu ->
        val show = expandedMenu == menu && menu.isAvailable(videoPlayerState)
        GlassTransformPopup(
            show = show,
            onDismissRequest = { if (expandedMenu == menu) onDismiss() },
            anchor = anchors.getValue(menu),
            backdrop = backdrop,
            anchorContent = { Icon(menu.icon, null, modifier = Modifier.size(20.dp), tint = menu.iconColor(translationMode)) },
            sizing = GlassPopupSizing(minWidth = 206.dp, maxWidth = 280.dp, maxHeight = 280.dp),
            gap = 4.dp,
        ) {
            if (scene != null) {
                DisposableEffect(scene) {
                    scene.openOverlays++
                    onDispose { scene.openOverlays-- }
                }
            }
            val metadata = videoPlayerState.metadata
            val supportsTrackControl = videoPlayerState.instance is Media3VideoPlayer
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
            TrackPopupTitle(menu.title)
            TrackPopupOptions(options, enabled = show, onDismiss = onDismiss)
        }
    }
}

@Composable
private fun TrackPopupTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
private fun TrackPopupOptions(options: List<TrackOption>, enabled: Boolean, onDismiss: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(option.selected, enabled = enabled, role = Role.RadioButton, onClick = {
                        onDismiss()
                        option.apply()
                    })
                    .padding(horizontal = 14.dp, vertical = 8.dp),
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
