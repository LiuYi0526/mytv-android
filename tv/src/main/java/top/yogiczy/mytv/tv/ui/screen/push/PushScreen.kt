package top.yogiczy.mytv.tv.ui.screen.push

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import top.yogiczy.mytv.tv.link.LinkReceiver
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import top.yogiczy.mytv.core.util.utils.actionView
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.components.LAN_SERVER_UNAVAILABLE
import top.yogiczy.mytv.tv.ui.screen.components.Qrcode
import top.yogiczy.mytv.tv.ui.screen.components.rememberLanServerUrl
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication

@Composable
internal fun PushScreen(
    receiver: LinkReceiver? = null,
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    onBackPressed: () -> Unit = {},
) {
    LaunchedEffect(Unit) {
        while (true) {
            settingsViewModel.refresh()
            delay(1000)
        }
    }

    AppScreen(
        modifier = modifier,
        header = { Text("数据推送") },
        canBack = true,
        onBackPressed = onBackPressed,
    ) {
        if (receiver == null) PushContent() else ReceiverPanel(receiver)
    }
}

@Composable
private fun ReceiverPanel(receiver: LinkReceiver) {
    val url = rememberLanServerUrl()
    val endpoint by receiver.endpoint.collectAsState()
    val phone by receiver.connected.collectAsState()
    val authorized by receiver.authorized.collectAsState()
    val error by receiver.error.collectAsState()
    val pending by receiver.pending.collectAsState()
    val approval = pending
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (approval != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("允许 ${approval.name} 推送节目并控制电视播放？")
                Text("请核对手机上的数字  ${approval.code}", style = androidx.tv.material3.MaterialTheme.typography.headlineMedium)
                Text("请仅在两端数字一致时允许。新授权会替换之前的手机。")
                val allowed by androidx.compose.runtime.produceState(false, approval) {
                    value = approval.answer.await()
                }
                if (allowed) {
                    Text("电视已允许，正在等待手机确认…")
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        ReceiverButton("拒绝", Modifier.focusRequester(focus)) { approval.answer.complete(false) }
                        ReceiverButton("允许") { approval.answer.complete(true) }
                    }
                    LaunchedEffect(approval) { focus.requestFocus() }
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(42.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("手机连接电视")
                        endpoint?.let {
                            Qrcode(Modifier.width(162.dp).height(162.dp), it.qr)
                            Text(it.address)
                        } ?: Text(error ?: if (url == null) LAN_SERVER_UNAVAILABLE else "正在启动…")
                        Text(phone?.let { "已连接 · $it" } ?: "在流光 TV 手机端选择「连接电视」")
                    }
                    if (url != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("网页配置")
                        val context = LocalContext.current
                        Qrcode(Modifier.width(162.dp).height(162.dp).clickableNoIndication { context.actionView(url) }, url)
                        Text(url)
                        Text("使用浏览器打开")
                    }
                }
                if (authorized) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (phone != null) ReceiverButton("断开连接", onClick = receiver::disconnect)
                    ReceiverButton("取消手机授权", onClick = receiver::forget)
                }
            }
        }
    }
}

@Composable
fun PushContent(modifier: Modifier = Modifier) {
    val serverUrl = rememberLanServerUrl()
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (serverUrl == null) {
                Text(LAN_SERVER_UNAVAILABLE)
            } else {
                Qrcode(
                    modifier = Modifier
                        .width(200.dp)
                        .height(200.dp)
                        .clickableNoIndication { context.actionView(serverUrl) },
                    text = serverUrl,
                )

                Spacer(Modifier.height(20.dp))
                Text(serverUrl)
                Text("请使用同一局域网的设备扫码或打开链接")
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun PushScreenPreview() {
    MyTvTheme {
        PushScreen()
    }
}

@Composable
internal fun ReceiverButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.handleKeyEvents(onSelect = onClick)
            .onFocusChanged { focused = it.isFocused }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { onClick.invoke(); true }
            }
            .focusable()
            .background(if (focused) Color.White else Color.White.copy(alpha = .18f), RoundedCornerShape(24.dp))
            .sizeIn(minWidth = 96.dp, minHeight = 48.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (focused) Color.Black else Color.White) }
}
