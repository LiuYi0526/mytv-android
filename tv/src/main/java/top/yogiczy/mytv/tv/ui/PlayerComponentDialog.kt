package top.yogiczy.mytv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.tv.components.PlayerComponents
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched

@Composable
internal fun PlayerComponentDialog(components: PlayerComponents) {
    if (!components.visible) return
    val density = LocalDensity.current
    Dialog(onDismissRequest = components::dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides density) {
            Column(
                Modifier.width(410.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(components.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(components.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                    Button(
                        // The focused action disappears while downloading. Restore focus on retry, too.
                        modifier = Modifier.focusOnLaunched(components.confirmText.orEmpty()),
                        onClick = components::dismiss,
                    ) { Text(components.dismissText) }
                    components.confirmText?.let { action ->
                        Button(onClick = components::confirm) { Text(action) }
                    }
                }
            }
        }
    }
}
