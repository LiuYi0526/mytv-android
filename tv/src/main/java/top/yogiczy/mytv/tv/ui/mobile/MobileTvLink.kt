package top.yogiczy.mytv.tv.ui.mobile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.tv.link.*
import top.yogiczy.mytv.tv.link.Target
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalLinkSender = staticCompositionLocalOf<LinkSender?> { null }

@Composable
internal fun ConnectTvButton(channel: Channel? = null, index: Int? = null,
    replay: top.yogiczy.mytv.core.data.entities.epg.EpgProgramme? = null,
) {
    val sender = LocalLinkSender.current ?: return
    val tv = sender.tv?.name ?: sender.dlna.selected?.name
    val colors = MiuixTheme.colorScheme
    IconButton(onClick = { sender.open(channel, index, replay) }, modifier = Modifier.size(44.dp)) {
        Icon(
            if (tv == null) Icons.Rounded.Cast else Icons.Rounded.CastConnected,
            if (tv == null) "连接电视" else "已连接 $tv",
            tint = if (tv == null) colors.onSurface else colors.primary,
        )
    }
}

@Composable
internal fun MobileTvLinkSheet(sender: LinkSender, channels: List<Channel>, settings: SettingsViewModel) {
    val app = LocalContext.current.applicationContext
    val tv = sender.tv
    val dlna = sender.dlna
    val renderer = dlna.selected
    val field = remember { TextFieldState() }
    var manual by remember { mutableStateOf(false) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { value ->
            runCatching { require(value.startsWith(PREFIX)); Target.parse(value) }
                .onSuccess(sender::connect).onFailure { sender.message = "请扫描电视「手机连接电视」下的二维码" }
        }
    }
    val targets = if (sender.visible && tv == null && !sender.busy && renderer == null && !dlna.busy) {
        remember(app) { discover(app) }.collectAsState(initial = emptyList()).value
    } else emptyList()
    var page by remember(tv, renderer, sender.visible) { mutableStateOf("") }
    fun back() {
        if (page.isNotEmpty()) page = "" else sender.closeSheet()
    }
    MobileGlassBottomSheet(
        show = sender.visible,
        title = when (page) {
            "remote" -> "遥控器"
            "device" -> "设备详情"
            else -> renderer?.name ?: tv?.name ?: "连接电视"
        },
        onDismissRequest = ::back,
    ) { padding ->
        val list = rememberLazyListState()
        LaunchedEffect(page, tv, renderer, sender.code.isNotEmpty()) { list.scrollToItem(0) }
        LazyColumn(
            state = list, overscrollEffect = null,
            modifier = Modifier.fillMaxWidth().imePadding()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .82f)
                .mobileSheetScrollBar(list, padding).mobileOverScroll(),
            contentPadding = mobileSheetContentPadding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sender.message.isNotBlank()) item { Text(sender.message) }
            if (page.isNotEmpty()) {
                item { TextButton(text = "返回控制面板", onClick = ::back) }
                if (page == "remote") item { DirectionPad(sender) }
                else item {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(tv?.name ?: renderer?.name.orEmpty(), fontSize = 18.sp)
                            Text(if (tv != null) "流光 TV · 已连接" else "DLNA")
                            Text(tv?.address ?: renderer?.control?.host.orEmpty())
                        }
                    }
                }
            } else if (renderer != null) {
                item { DlnaPanel(sender, renderer) }
                item { ArrowPreference(title = "设备详情", onClick = { page = "device" }) }
            } else if (tv != null) {
                val channel = sender.current
                if (channel != null) item {
                    TextButton(
                        text = when {
                            sender.temporary != null -> "临时推送 · ${channel.name}"
                            sender.programme != null -> "在电视上回看 · ${sender.programme?.title}"
                            else -> "在电视上播放 · ${channel.name}"
                        },
                        modifier = Modifier.fillMaxWidth(), enabled = !sender.busy,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = { sender.sendCurrent {} },
                    )
                }
                val state = sender.player
                if (state != null) item { PlaybackCard(sender, state, channels, settings) }
                else item { Text("已连接，长按频道可推送到电视", color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Column {
                            SwitchPreference(
                                title = "遥控模式",
                                summary = if (sender.controlsTv) "点选频道和节目在电视上播放" else "点选在手机播放，长按可推送到电视",
                                checked = sender.controlsTv,
                                onCheckedChange = { sender.remoteMode = it },
                            )
                            if (state != null) {
                                ArrowPreference(title = "遥控器", onClick = { page = "remote" })
                                for ((key, action, title) in listOf(Triple("lines", "line", "播放线路"), Triple("tracks", "audio", "音轨"))) {
                                    val options = state.optJSONArray(key) ?: continue
                                    val labels = List(options.length()) { options.optString(it) }
                                    if (labels.isNotEmpty()) MobileGlassDropdown(
                                        title = title, items = labels, selectedIndex = state.optInt(action, -1),
                                        enabled = labels.size > 1,
                                    ) { sender.control(action, it.toLong(), state.optInt("revision")) }
                                }
                            }
                            ArrowPreference(title = "设备详情", onClick = { page = "device" })
                        }
                    }
                }
                item { DisconnectButton(sender) }
            } else if (sender.busy) {
                if (sender.code.isNotEmpty()) {
                    item { Text(sender.code, fontSize = 32.sp, color = MiuixTheme.colorScheme.primary) }
                    item { TextButton(text = "数字一致", modifier = Modifier.fillMaxWidth(), onClick = sender::confirmPairing) }
                }
                item { TextButton(text = "取消连接", modifier = Modifier.fillMaxWidth(), onClick = sender::disconnect) }
            } else {
                item { Text("可用设备", color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Column {
                            if (targets.isEmpty() && dlna.devices.isEmpty()) {
                                Text("正在查找电视…", modifier = Modifier.padding(18.dp))
                            }
                            for (target in targets) ArrowPreference(
                                title = target.name, summary = "流光 TV", onClick = { sender.connect(target) },
                            )
                            for (device in dlna.devices) ArrowPreference(
                                title = device.name, summary = "DLNA · ${device.control.host}", onClick = { dlna.select(device) },
                            )
                        }
                    }
                }
                item { Text("首次连接请打开同一局域网内电视首页的「推送」。", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp) }
                item { Text("其他连接方式", color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                item {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Column {
                            ArrowPreference(title = "扫码连接", onClick = {
                                scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    .setOrientationLocked(false).setBeepEnabled(false).setPrompt("扫描电视上的连接二维码"))
                            })
                            ArrowPreference(title = "手动输入地址", onClick = { manual = !manual })
                            if (manual) Column(Modifier.padding(horizontal = 14.dp)) {
                                SourceEditorField(field, "电视地址", "192.168.1.10:12345", TextFieldLineLimits.SingleLine)
                                TextButton(text = "连接", modifier = Modifier.fillMaxWidth(), onClick = {
                                    runCatching { Target.parse(field.text.toString().trim()) }
                                        .onSuccess(sender::connect).onFailure { sender.message = "请输入电视显示的局域网 IP 和端口" }
                                })
                            }
                            ArrowPreference(title = "查找普通电视", summary = dlna.message.ifBlank { "DLNA" },
                                enabled = !dlna.busy, onClick = dlna::search)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisconnectButton(sender: LinkSender) {
    Button(modifier = Modifier.fillMaxWidth(), onClick = sender::disconnect) {
        Text("断开连接", color = Color(0xFFE65454))
    }
}

@Composable
private fun PlaybackCard(sender: LinkSender, state: org.json.JSONObject, channels: List<Channel>, settings: SettingsViewModel) {
    val colors = MiuixTheme.colorScheme
    val name = state.optString("channel")
    val channel = remember(name, channels) { channels.firstOrNull { it.name == name } }
    val playing = state.optBoolean("playing")
    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (channel != null && settings.uiShowChannelLogo) {
                    MobileChannelLogo(channel, settings.iptvChannelLogoOverride, settings.iptvChannelLogoProvider, Modifier.size(58.dp, 40.dp))
                } else Icon(Icons.Rounded.CastConnected, null, tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val programme = state.optString("programme")
                    val status = state.optString("state")
                    Text(if (status == "播放中" && programme.isNotBlank()) programme else listOf(status, programme).filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = 13.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(state.optString("mode"), fontSize = 13.sp, color = colors.primary,
                    modifier = Modifier.background(colors.primary.copy(alpha = .12f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
            }
            if (state.has("position")) RemoteProgress(state, sender)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                ControlIcon(Icons.Rounded.SkipPrevious, "上一台") { sender.control("previous") }
                IconButton(onClick = remoteKey { sender.control(if (playing) "pause" else "play") },
                    modifier = Modifier.size(54.dp).background(colors.primary, CircleShape)) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (playing) "暂停" else "播放", tint = colors.onPrimary, modifier = Modifier.size(32.dp))
                }
                ControlIcon(Icons.Rounded.SkipNext, "下一台") { sender.control("next") }
            }
            val maximum = state.optInt("maxVolume")
            if (maximum > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                val muted = state.optBoolean("muted")
                ControlIcon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    if (muted) "取消静音" else "静音") { sender.control("mute") }
                var drag by remember { mutableStateOf<Float?>(null) }
                val level = drag ?: (state.optInt("volume").toFloat() / maximum)
                Slider(value = level, onValueChange = { drag = it }, modifier = Modifier.weight(1f),
                    onValueChangeFinished = {
                        drag?.let { sender.control("volume", Math.round(it * maximum).toLong()) }
                        drag = null
                    })
                Text("${Math.round(level * maximum)}/$maximum", color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
            }
            if (state.optString("mode") != "直播") TextButton(text = "返回直播",
                modifier = Modifier.fillMaxWidth(), onClick = remoteKey { sender.control("live") })
        }
    }
}

@Composable
private fun ControlIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, click: () -> Unit) {
    IconButton(onClick = remoteKey(click), modifier = modifier.size(48.dp)) {
        Icon(icon, label, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun remoteKey(action: () -> Unit): () -> Unit {
    val haptics = LocalMobileHaptics.current
    return {
        haptics.tick()
        action()
    }
}

@Composable
private fun DirectionPad(sender: LinkSender) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(250.dp).background(colors.onSurface.copy(alpha = .08f), CircleShape).padding(10.dp)) {
            ControlIcon(Icons.Rounded.KeyboardArrowUp, "上", Modifier.align(Alignment.TopCenter)) { sender.control("up") }
            ControlIcon(Icons.Rounded.KeyboardArrowDown, "下", Modifier.align(Alignment.BottomCenter)) { sender.control("down") }
            ControlIcon(Icons.Rounded.KeyboardArrowLeft, "左", Modifier.align(Alignment.CenterStart)) { sender.control("left") }
            ControlIcon(Icons.Rounded.KeyboardArrowRight, "右", Modifier.align(Alignment.CenterEnd)) { sender.control("right") }
            IconButton(modifier = Modifier.align(Alignment.Center).size(94.dp).background(colors.primary, CircleShape),
                onClick = remoteKey { sender.control("ok") }) { Text("确认", color = colors.onPrimary, fontSize = 19.sp) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            ControlIcon(Icons.Rounded.ArrowBack, "返回") { sender.control("back") }
            ControlIcon(Icons.Rounded.Menu, "菜单") { sender.control("menu") }
        }
    }
}

@Composable
private fun RemoteProgress(state: org.json.JSONObject, sender: LinkSender) {
    val start = state.getLong("start")
    val end = state.getLong("end")
    if (end <= start) return
    val revision = state.optInt("revision")
    var drag by remember(revision) { mutableStateOf<Long?>(null) }
    val position = drag ?: state.getLong("position")
    val span = end - start
    val seekable = state.optBoolean("seekable")
    fun label(ms: Long): String = if (state.optBoolean("absolute")) {
        android.text.format.DateFormat.format("HH:mm:ss", ms).toString()
    } else android.text.format.DateUtils.formatElapsedTime(ms / 1000)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label(start))
        Text(label(position), color = MiuixTheme.colorScheme.primary)
        Text(label(end))
    }
    Slider(
        value = ((position - start).toFloat() / span).coerceIn(0f, 1f),
        enabled = seekable,
        onValueChange = { fraction ->
            if (seekable) drag = (start + (span * fraction).toLong()).coerceIn(state.getLong("min"), state.getLong("max"))
        },
        onValueChangeFinished = {
            drag?.let { sender.control("seek", it, revision) }
            drag = null
        },
    )
}

@Composable
private fun DlnaPanel(sender: LinkSender, device: DlnaRenderer) {
    val session = sender.dlna
    val channel = sender.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("仅支持直播直连，播放能力取决于电视。")
        if (session.message.isNotBlank()) Text(session.message)
        if (channel != null) {
            var index by remember(channel, sender.line) { mutableIntStateOf(sender.line ?: 0) }
            if (channel.lineList.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(text = "上一条", enabled = index > 0 && !session.busy, onClick = { index-- })
                    Text("线路 ${index + 1}/${channel.lineList.size}", modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically))
                    TextButton(text = "下一条", enabled = index < channel.lineList.lastIndex && !session.busy, onClick = { index++ })
                }
            }
            val available = channel.lineList.getOrNull(index)?.dlnaUrl() != null
            Text(if (available) "接收设备 ${device.control.host}。会通过局域网发送完整直播链接，可能包含私密参数。请核对设备后再投屏。"
                else "线路含专用请求头、受保护内容或非 HTTP 地址，无法直接投屏。")
            TextButton(text = "投屏直播 · ${channel.name}", modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(), enabled = available && !session.busy,
                onClick = { sender.castCurrent(index) {} })
        } else Text("长按频道选择「在电视上播放」，确认后投屏。")
        if (session.lastChannel.isNotBlank()) {
            Text("上次投屏 · ${session.lastChannel}")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((name, action) in listOf("播放" to TransportAction.Play, "暂停" to TransportAction.Pause, "停止" to TransportAction.Stop)) {
                    TextButton(text = name, modifier = Modifier.weight(1f), enabled = !session.busy,
                        onClick = remoteKey { session.control(action) })
                }
            }
        }
        if (!session.busy) DisconnectButton(sender)
    }
}
