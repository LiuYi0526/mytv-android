package top.yogiczy.mytv.tv.ui.screensold.channelline.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.material.SimplePopup
import top.yogiczy.mytv.tv.ui.screensold.channelline.LineDetailGroup
import top.yogiczy.mytv.tv.ui.screensold.channelline.copyPlaybackAddress
import top.yogiczy.mytv.tv.ui.screensold.channelline.isRedactedLineSecret
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents

@Composable
internal fun LineDetailsPopup(
    groups: (Boolean) -> List<LineDetailGroup>,
    onClose: () -> Unit,
) {
    SimplePopup(visibleProvider = { true }, onDismissRequest = onClose) {
        LineDetailsDrawer(groups, onClose)
    }
}

@Composable
internal fun LineDetailsDrawer(
    groups: (Boolean) -> List<LineDetailGroup>,
    onClose: () -> Unit,
) {
    Drawer(
        modifier = Modifier.widthIn(max = 570.dp).fillMaxWidth(),
        position = DrawerPosition.Center,
        header = { Text("线路详情") },
        onDismissRequest = onClose,
    ) {
        val context = LocalContext.current
        var revealed by remember { mutableStateOf(false) }
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            groups(revealed).forEachIndexed { index, group ->
                Text(group.title, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 10.dp, top = 8.dp))
                group.rows.forEachIndexed { row, (label, value) ->
                    var focused by remember { mutableStateOf(false) }
                    val license = isRedactedLineSecret(label) && group.title == "DRM 信息"
                    val hint = when {
                        license -> if (revealed) " · 确认隐藏" else " · 确认显示"
                        group.addresses -> " · 长按复制"
                        else -> ""
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (index == 0 && row == 0) Modifier.focusOnLaunched() else Modifier)
                            .onFocusChanged { focused = it.isFocused }
                            .handleKeyEvents(
                                onSelect = if (license) ({ revealed = !revealed }) else null,
                                onLongSelect = if (group.addresses) ({
                                    copyPlaybackAddress(context, label, value)
                                }) else null,
                            )
                            .focusable()
                            .background(if (focused) colors.onSurface.copy(alpha = .16f) else Color.Transparent,
                                RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(label + hint, style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurface.copy(alpha = .68f))
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
