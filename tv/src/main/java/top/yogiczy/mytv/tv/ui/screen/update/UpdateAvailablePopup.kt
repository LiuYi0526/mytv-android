package top.yogiczy.mytv.tv.ui.screen.update

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import top.yogiczy.mytv.core.data.entities.git.GitRelease
import top.yogiczy.mytv.core.util.utils.ApkInstaller
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.material.SuppressGlobalSnackbar
import top.yogiczy.mytv.tv.ui.theme.colors
import top.yogiczy.mytv.tv.ui.utils.clickableNoIndication
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunched
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.rememberCanRequestPackageInstallsPermission
import java.io.File

@Composable
internal fun UpdateAvailablePopup(updateViewModel: UpdateViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingInstall by remember { mutableStateOf<File?>(null) }
    var downloadFailed by remember { mutableStateOf(false) }
    val (_, requestPermission) = rememberCanRequestPackageInstallsPermission { granted ->
        val file = pendingInstall ?: return@rememberCanRequestPackageInstallsPermission
        pendingInstall = null
        if (granted) {
            onDismiss()
            runCatching {
                check(file.isFile)
                ApkInstaller.installApk(context, file.path)
            }.onFailure { Snackbar.show("无法打开更新安装界面", type = SnackbarType.ERROR) }
        }
    }

    SuppressGlobalSnackbar()

    ReleaseUpdateDialog(
        release = updateViewModel.latestRelease,
        busy = updateViewModel.isUpdating || pendingInstall != null,
        downloadProgress = updateViewModel.downloadProgress,
        verifying = updateViewModel.isVerifyingUpdate || pendingInstall != null,
        downloadFailed = downloadFailed,
        errorMessage = updateViewModel.downloadError,
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                if (pendingInstall != null || updateViewModel.isUpdating) return@launch
                downloadFailed = false
                val file = updateViewModel.downloadVerifiedUpdate(context)
                if (file == null) downloadFailed = true
                else {
                    pendingInstall = file
                    requestPermission()
                }
            }
        },
    )
}

@Composable
internal fun ReleaseUpdateDialog(
    release: GitRelease,
    busy: Boolean,
    downloadProgress: Int? = null,
    verifying: Boolean = false,
    downloadFailed: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val dismiss = { if (!busy) onDismiss() }
    val parentDensity = LocalDensity.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            val scrollStepPx = with(LocalDensity.current) { 72.dp.toPx() }
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
                        .clickableNoIndication(onClick = dismiss),
                )
                Column(
                    modifier = Modifier.align(Alignment.Center)
                        .padding(24.dp)
                        .widthIn(max = 560.dp).fillMaxWidth()
                        .background(MaterialTheme.colors.surfaceContainer, MaterialTheme.shapes.large)
                        .clickableNoIndication { }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown || scrollState.maxValue <= 0) {
                                return@onPreviewKeyEvent false
                            }
                            val delta = when (event.key) {
                                Key.DirectionUp -> -scrollStepPx
                                Key.DirectionDown -> scrollStepPx
                                else -> return@onPreviewKeyEvent false
                            }
                            scope.launch { scrollState.scrollBy(delta) }
                            true
                        }
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "发现新版本 v${release.version}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (scrollState.maxValue > 0) {
                            Text(
                                text = "上下键可滚动",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    }
                    if (release.description.isNotBlank()) {
                        Text(
                            text = release.description,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 160.dp)
                                .verticalScroll(scrollState),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (busy) {
                        val pct = (downloadProgress ?: if (verifying) 100 else 0).coerceIn(0, 100)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (verifying) "正在校验安装包…" else "正在下载更新包…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                )
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(pct / 100f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    } else if (downloadFailed) {
                        Text(
                            text = errorMessage?.takeIf { it.isNotBlank() } ?: "下载安装包或校验失败，请重试。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    ) {
                        Button(
                            onClick = onDismiss,
                            enabled = !busy,
                            modifier = Modifier.handleKeyEvents(onSelect = onDismiss.takeUnless { busy }),
                        ) { Text("取消") }
                        Button(
                            onClick = onConfirm,
                            enabled = !busy,
                            modifier = Modifier.focusOnLaunched().handleKeyEvents(onSelect = onConfirm.takeUnless { busy }),
                        ) {
                            val buttonLabel = when {
                                !busy -> "立即更新"
                                verifying -> "正在校验…"
                                downloadProgress != null -> "下载中 ${downloadProgress.coerceIn(0, 100)}%"
                                else -> "正在下载并校验"
                            }
                            Text(buttonLabel)
                        }
                    }
                }
            }
        }
    }
}
