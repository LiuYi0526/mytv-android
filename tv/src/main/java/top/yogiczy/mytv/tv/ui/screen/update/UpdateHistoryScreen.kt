package top.yogiczy.mytv.tv.ui.screen.update

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.util.utils.compareVersion
import top.yogiczy.mytv.tv.ui.rememberChildPadding
import top.yogiczy.mytv.tv.ui.screen.components.AppScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched

@Composable
internal fun UpdateHistoryScreen(onBackPressed: () -> Unit) {
    val assets = LocalContext.current.assets
    val versions = remember(assets) {
        assets.list("release-notes").orEmpty()
            .filter { it.endsWith(".md") }
            .map { it.removeSuffix(".md") }
            .sortedWith { left, right -> right.compareVersion(left) }
    }
    var openVersion by rememberSaveable { mutableStateOf<String?>(null) }
    var lastVersion by rememberSaveable { mutableStateOf<String?>(null) }
    val version = openVersion
    if (version == null) {
        SettingsCategoryScreen(header = { Text("更新日志") }, onBackPressed = onBackPressed) { firstItem ->
            if (versions.isEmpty()) item {
                SettingsListItem(
                    modifier = Modifier.focusRequester(firstItem),
                    headlineContent = "暂无更新日志",
                )
            }
            items(versions, key = { it }) {
                SettingsListItem(
                    modifier = if (it == (lastVersion ?: versions.first())) Modifier.focusRequester(firstItem) else Modifier,
                    headlineContent = "流光 TV $it",
                    link = true,
                    onSelect = {
                        lastVersion = it
                        openVersion = it
                    },
                )
            }
        }
    } else {
        val text = remember(assets, version) {
            runCatching { assets.open("release-notes/$version.md").bufferedReader().use { it.readText() } }
                .getOrDefault("无法读取此版本的更新日志。")
        }
        ReleaseNotesScreen(version, text) { openVersion = null }
    }
}

@Composable
private fun ReleaseNotesScreen(version: String, notes: String, onBackPressed: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 100.dp.toPx() }
    val padding = rememberChildPadding()
    val lines = remember(notes) { notes.lineSequence().filter { it.isNotBlank() && !it.startsWith("# ") }.toList() }
    AppScreen(
        header = { Text("流光 TV $version") },
        canBack = true,
        focusBackOnEntry = false,
        onBackPressed = onBackPressed,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(padding.paddingValues)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val delta = when (event.key) {
                        Key.DirectionUp -> -step
                        Key.DirectionDown -> step
                        else -> return@onPreviewKeyEvent false
                    }
                    scope.launch { scroll.scrollBy(delta) }
                    true
                }
                .focusOnLaunched().focusable().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (line in lines) {
                Text(
                    text = line.removePrefix("## ").removePrefix("### ").replaceFirst(Regex("^- "), "• "),
                    style = if (line.startsWith("## ")) MaterialTheme.typography.titleMedium
                        else MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
