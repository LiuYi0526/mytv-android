package top.yogiczy.mytv.tv.ui.screen.settings.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import top.yogiczy.mytv.tv.sync.CloudSync
import top.yogiczy.mytv.tv.sync.CloudSyncData
import top.yogiczy.mytv.tv.sync.CloudSyncProvider
import top.yogiczy.mytv.tv.ui.material.CircularProgressIndicator
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.screen.components.AppScaffoldHeaderBtn
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsCategoryScreen
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsListItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsOptionPickerItem
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsPickerOption
import top.yogiczy.mytv.tv.ui.screen.settings.components.SettingsRequestTextItem
import top.yogiczy.mytv.tv.ui.screen.settings.settingsVM
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SettingsCloudSyncScreen(
    modifier: Modifier = Modifier,
    settingsViewModel: SettingsViewModel = settingsVM,
    onReload: () -> Unit = {},
    onBackPressed: () -> Unit = {},
    debugInitialSyncData: CloudSyncData? = null,
) {
    val providerOptions = remember {
        CloudSyncProvider.entries.map { provider ->
            val pullText = if (provider.supportPull) "支持拉取" else "不支持拉取"
            val pushText = if (provider.supportPush) "支持推送" else "不支持推送"
            SettingsPickerOption(
                value = provider,
                label = provider.label,
                supportingText = "$pullText · $pushText",
            )
        }
    }
    val coroutineScope = rememberCoroutineScope()
    var syncData by remember { mutableStateOf(debugInitialSyncData) }
    var skipInitialPull by remember { mutableStateOf(debugInitialSyncData != null) }

    suspend fun pullSyncData() {
        if (!settingsViewModel.cloudSyncProvider.supportPull) {
            syncData = CloudSyncData.EMPTY
            return
        }
        syncData = null
        runCatching { syncData = CloudSync.pull() }
            .onFailure {
                Snackbar.show("拉取云端失败")
                syncData = CloudSyncData.EMPTY
            }
    }

    fun onCredentialSaved(label: String) {
        Snackbar.show("$label 已更新")
        if (settingsViewModel.cloudSyncProvider.supportPull) {
            coroutineScope.launch { pullSyncData() }
        }
    }

    LaunchedEffect(settingsViewModel.cloudSyncProvider) {
        if (skipInitialPull) {
            skipInitialPull = false
        } else {
            pullSyncData()
        }
    }

    SettingsCategoryScreen(
        modifier = modifier,
        header = { Text("设置 / 云同步") },
        headerExtra = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (settingsViewModel.cloudSyncProvider.supportPull) {
                    AppScaffoldHeaderBtn(
                        title = "拉取云端",
                        imageVector = Icons.Outlined.CloudDownload,
                        loading = syncData == null,
                        onSelect = { coroutineScope.launch { pullSyncData() } },
                    )
                }

                if (settingsViewModel.cloudSyncProvider.supportPush) {
                    var pushLoading by remember { mutableStateOf(false) }
                    AppScaffoldHeaderBtn(
                        title = "推送云端",
                        imageVector = Icons.Outlined.CloudUpload,
                        loading = pushLoading,
                        onSelect = {
                            coroutineScope.launch {
                                pushLoading = true
                                runCatching { CloudSync.push() }
                                    .onSuccess {
                                        Snackbar.show("推送云端成功")
                                        pullSyncData()
                                    }
                                    .onFailure { Snackbar.show("推送云端失败") }
                                pushLoading = false
                            }
                        },
                    )
                }
            }
        },
        onBackPressed = onBackPressed,
    ) { firstItemFocusRequester ->
        item {
            SettingsListItem(
                modifier = Modifier.focusRequester(firstItemFocusRequester),
                headlineContent = "云端数据",
                supportingContent = "长按应用当前云端数据",
                trailingContent = {
                    if (syncData == null) {
                        return@SettingsListItem CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = LocalContentColor.current,
                            trackColor = MaterialTheme.colorScheme.surface.copy(0.1f),
                            strokeWidth = 3.dp,
                        )
                    }

                    syncData?.let { nnSyncData ->
                        if (nnSyncData == CloudSyncData.EMPTY) {
                            Text("无云端数据")
                        } else {
                            Column {
                                Text("云端版本：${nnSyncData.version}")

                                val timeFormat =
                                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                                Text("推送时间：${timeFormat.format(nnSyncData.syncAt)}")

                                Text("推送设备：${nnSyncData.syncFrom}")

                                nnSyncData.description?.let { Text("备注：$it") }
                            }
                        }
                    }
                },
                onLongSelect = {
                    syncData?.let { nnSyncData ->
                        if (syncData != CloudSyncData.EMPTY) {
                            coroutineScope.launch {
                                nnSyncData.apply()
                                settingsViewModel.refresh()
                                Snackbar.show("应用云端数据成功")
                                onReload()
                            }
                        }
                    }
                },
            )
        }

        item {
            SettingsListItem(
                headlineContent = "自动拉取",
                supportingContent = "应用启动时自动拉取云端数据并应用",
                trailingContent = {
                    Switch(settingsViewModel.cloudSyncAutoPull, null)
                },
                onSelect = {
                    settingsViewModel.cloudSyncAutoPull = !settingsViewModel.cloudSyncAutoPull
                },
            )
        }

        item {
            val currentProvider = settingsViewModel.cloudSyncProvider
            SettingsOptionPickerItem(
                title = "云同步服务商",
                valueText = currentProvider.label,
                options = providerOptions,
                isSelected = { it == currentProvider },
                columns = GridCells.Fixed(1),
                onSelected = { settingsViewModel.cloudSyncProvider = it },
            )
        }

        when (settingsViewModel.cloudSyncProvider) {
            CloudSyncProvider.GITHUB_GIST -> {
                item {
                    SettingsRequestTextItem(
                        title = "Github Gist Id",
                        value = settingsViewModel.cloudSyncGithubGistId,
                        description = "GitHub Gist 链接末尾的唯一标识字符串",
                        editorDescription = "可直接输入或点击“扫码修改”通过局域网网页填写；留空清除。",
                        onChange = {
                            settingsViewModel.cloudSyncGithubGistId = it.trim()
                            onCredentialSaved("Github Gist Id")
                        },
                    )
                }

                item {
                    SettingsRequestTextItem(
                        title = "Github Gist Token",
                        value = settingsViewModel.cloudSyncGithubGistToken,
                        description = "推送配置需要具备 gist 权限的 Personal Access Token",
                        editorDescription = "密钥将掩码显示，可直接输入或扫码配置；留空清除。",
                        secret = true,
                        onChange = {
                            settingsViewModel.cloudSyncGithubGistToken = it.trim()
                            onCredentialSaved("Github Gist Token")
                        },
                    )
                }
            }

            CloudSyncProvider.GITEE_GIST -> {
                item {
                    SettingsRequestTextItem(
                        title = "Gitee 代码片段 Id",
                        value = settingsViewModel.cloudSyncGiteeGistId,
                        description = "Gitee 代码片段链接末尾的标识字符串",
                        editorDescription = "可直接输入或点击“扫码修改”通过局域网网页填写；留空清除。",
                        onChange = {
                            settingsViewModel.cloudSyncGiteeGistId = it.trim()
                            onCredentialSaved("Gitee 代码片段 Id")
                        },
                    )
                }

                item {
                    SettingsRequestTextItem(
                        title = "Gitee 代码片段 Token",
                        value = settingsViewModel.cloudSyncGiteeGistToken,
                        description = "具备 gists 权限的 Gitee 私人令牌",
                        editorDescription = "令牌将掩码显示，可直接输入或扫码配置；留空清除。",
                        secret = true,
                        onChange = {
                            settingsViewModel.cloudSyncGiteeGistToken = it.trim()
                            onCredentialSaved("Gitee 代码片段 Token")
                        },
                    )
                }
            }

            CloudSyncProvider.NETWORK_URL -> {
                item {
                    SettingsRequestTextItem(
                        title = "网络链接",
                        value = settingsViewModel.cloudSyncNetworkUrl,
                        description = "支持网络地址，或 base64:// 后接 UTF-8 同步数据的 Base64 编码",
                        editorDescription = "填写同步 JSON 直链或 base64:// 同步串；留空清除。",
                        uri = true,
                        onChange = {
                            settingsViewModel.cloudSyncNetworkUrl = it.trim()
                            onCredentialSaved("网络链接")
                        },
                    )
                }
            }

            CloudSyncProvider.LOCAL_FILE -> {
                item {
                    SettingsRequestTextItem(
                        title = "本地文件路径",
                        value = settingsViewModel.cloudSyncLocalFilePath,
                        description = "用于读写云同步 JSON 的设备本地文件路径",
                        editorDescription = "填写完整本地文件路径；留空恢复默认。",
                        onChange = {
                            settingsViewModel.cloudSyncLocalFilePath = it.trim()
                            onCredentialSaved("本地文件路径")
                        },
                    )
                }
            }

            CloudSyncProvider.WEBDAV -> {
                item {
                    SettingsRequestTextItem(
                        title = "WebDAV 地址",
                        value = settingsViewModel.cloudSyncWebDavUrl,
                        description = "WebDAV 同步目录或目标文件的完整地址",
                        editorDescription = "例如 https://dav.example.com/mytv/；留空清除。",
                        uri = true,
                        onChange = {
                            settingsViewModel.cloudSyncWebDavUrl = it.trim()
                            onCredentialSaved("WebDAV 地址")
                        },
                    )
                }

                item {
                    SettingsRequestTextItem(
                        title = "WebDAV 用户名",
                        value = settingsViewModel.cloudSyncWebDavUsername,
                        description = "WebDAV 登录账号",
                        editorDescription = "可直接输入或点击“扫码修改”填写；留空清除。",
                        onChange = {
                            settingsViewModel.cloudSyncWebDavUsername = it.trim()
                            onCredentialSaved("WebDAV 用户名")
                        },
                    )
                }

                item {
                    SettingsRequestTextItem(
                        title = "WebDAV 密码",
                        value = settingsViewModel.cloudSyncWebDavPassword,
                        description = "WebDAV 登录密码或应用专用密码",
                        editorDescription = "密码将掩码显示，可直接输入或扫码配置；留空清除。",
                        secret = true,
                        onChange = {
                            settingsViewModel.cloudSyncWebDavPassword = it.trim()
                            onCredentialSaved("WebDAV 密码")
                        },
                    )
                }
            }
        }
    }
}

@Preview(device = "id:Android TV (720p)")
@Composable
private fun SettingsCloudSyncScreenPreview() {
    MyTvTheme {
        SettingsCloudSyncScreen(
            settingsViewModel = SettingsViewModel().apply {
                cloudSyncGithubGistId = "GistId".repeat(3)
                cloudSyncGithubGistToken = "sjdoiasjidosjd".repeat(10)
            },
            debugInitialSyncData = CloudSyncData(
                version = "9.9.9",
                syncFrom = "客厅的电视",
                syncAt = System.currentTimeMillis(),
                description = "mytv-android云同步测试",
            ),
        )
    }
}
