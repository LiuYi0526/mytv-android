package top.yogiczy.mytv.tv.ui.mobile

import top.yogiczy.mytv.tv.ui.screensold.channelline.copyPlaybackAddress
import androidx.compose.foundation.clickable
import top.yogiczy.mytv.tv.ui.screensold.channelline.LineDetailGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.playbackMetadataDetails
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.playbackLabels
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MobilePlaybackInfoSheet(
    show: Boolean,
    channel: Channel,
    settings: SettingsViewModel,
    player: VideoPlayerState,
    maxSheetHeight: Dp? = null,
    onDismissRequest: () -> Unit,
) {
    val hasBackdrop = LocalMobileGlassScene.current != null
    val defaultMaxHeight = LocalConfiguration.current.screenHeightDp.dp * .76f
    val targetSheetMaxHeight = maxSheetHeight ?: defaultMaxHeight
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentMaxHeight = if (hasBackdrop) {
        targetSheetMaxHeight
    } else {
        (targetSheetMaxHeight - navBarBottom).coerceAtLeast(0.dp)
    }
    val scrollState = rememberScrollState()
    MobileGlassBottomSheet(
        show = show,
        title = "播放信息",
        onDismissRequest = onDismissRequest,
        progressiveBlur = true,
        scrollOffset = { scrollState.value.toFloat() },
    ) { headerPadding ->
        val colors = MiuixTheme.colorScheme
        val metadata = player.metadata
        val details = playbackMetadataDetails(metadata, player.instance::realtimeStats)
        val hidden = settings.uiHiddenPlaybackLabels
        val headerValues = metadata.video?.playbackLabels(details.stats, hidden).orEmpty() +
            metadata.audio?.playbackLabels(hidden).orEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = contentMaxHeight)
                .verticalScroll(scrollState)
                .padding(headerPadding)
                .then(if (hasBackdrop) Modifier.navigationBarsPadding() else Modifier)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (settings.uiShowChannelLogo && channel != Channel.EMPTY) {
                    MobileChannelLogo(
                        channel, settings.iptvChannelLogoOverride, settings.iptvChannelLogoProvider,
                        modifier = Modifier.size(width = 82.dp, height = 52.dp),
                    )
                }
                Text(channel.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    color = colors.onSurface)
                if (headerValues.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        headerValues.forEach { value -> PlaybackInfoBadge(value) }
                    }
                }
            }

            PlaybackInfoGroup("视频", details.video)
            PlaybackInfoGroup("音频", details.audio)
            PlaybackInfoGroup(
                "地址",
                listOfNotNull(
                    metadata.originalAddress?.let { "原地址" to it },
                    metadata.originalAddress?.let { metadata.redirectedAddress?.let { address -> "跳转后地址" to address } },
                ),
                stackValues = true,
            )
            PlaybackInfoGroup("附加请求头", metadata.additionalHeaders.toList())
            if (details.video.isEmpty() && details.audio.isEmpty() && metadata.originalAddress == null &&
                metadata.additionalHeaders.isEmpty()) {
                Text("暂无播放信息", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
internal fun MobileLineDetailsSheet(
    groups: List<LineDetailGroup>,
    revealed: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(groups.isNotEmpty()) {
        if (groups.isNotEmpty()) scroll.scrollTo(0)
    }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * .76f
    MobileGlassBottomSheet(
        show = groups.isNotEmpty(),
        title = "线路详情",
        onDismissRequest = onDismiss,
        progressiveBlur = true,
        scrollOffset = { scroll.value.toFloat() },
    ) { headerPadding ->
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxHeight)
                .verticalScroll(scroll).mobileSheetScrollPadding(headerPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            groups.forEach { group ->
                PlaybackInfoGroup(group.title, group.rows, group.addresses)
                if (group.rows.any { it.first == "license_key" }) {
                    Text(
                        if (revealed) "隐藏密钥" else "显示密钥",
                        modifier = Modifier.clickable(onClick = onToggle).padding(12.dp),
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackInfoBadge(text: String) {
    GlassCard(
        cornerRadius = 6.dp,
        insideMargin = PaddingValues(horizontal = 7.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            maxLines = 1,
        )
    }
}

@Composable
private fun PlaybackInfoGroup(title: String, rows: List<Pair<String, String>>, stackValues: Boolean = false) {
    if (rows.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, modifier = Modifier.padding(horizontal = 4.dp), fontSize = 13.sp,
            fontWeight = FontWeight.Medium, color = colors.onSurfaceVariantSummary)
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            insideMargin = PaddingValues(horizontal = 14.dp),
        ) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.onSurface.copy(alpha = .09f)))
                }
                if (stackValues) {
                    CopyablePlaybackAddress(label, value)
                } else {
                    val singleLineValue = label == "颜色空间"
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(label, fontSize = 15.sp, color = colors.onSurface)
                        Text(
                            value,
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                            color = colors.onSurfaceVariantSummary,
                            maxLines = if (singleLineValue) 1 else Int.MAX_VALUE,
                            overflow = if (singleLineValue) TextOverflow.Ellipsis else TextOverflow.Clip,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyablePlaybackAddress(label: String, address: String) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    fun copyAddress() = copyPlaybackAddress(context, label, address)

    Column(
        Modifier.fillMaxWidth()
            .pointerInput(context, label, address) { detectTapGestures(onLongPress = { copyAddress() }) }
            .semantics { onLongClick(label = "复制$label", action = ::copyAddress) }
            .padding(vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, fontSize = 15.sp, color = colors.onSurface)
        Text(address, fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
    }
}
