package top.yogiczy.mytv.tv.ui

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isNotFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSource
import top.yogiczy.mytv.core.data.entities.epgsource.EpgSourceList
import top.yogiczy.mytv.core.data.entities.git.GitRelease
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.LocalPopupState
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.material.PopupManager
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsCategories
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsSplitScreen
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.update.UpdateHistoryScreen
import top.yogiczy.mytv.tv.ui.screen.update.ReleaseUpdateDialog
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs

@OptIn(ExperimentalTestApi::class)
class SettingsSplitNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var originalFocusOptimize = true

    @Before fun setupIsolatedSp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        SP.init(instrumentation.context)
        originalFocusOptimize = Configs.uiFocusOptimize
        Configs.uiFocusOptimize = true
    }

    @After fun restoreTargetSp() {
        Configs.uiFocusOptimize = originalFocusOptimize
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        SP.init(instrumentation.targetContext)
    }

    private fun press(key: Key) = compose.onRoot().performKeyInput { pressKey(key) }

    private fun assertFocused(title: String) {
        val matcher = isFocused() and (hasText(title) or hasAnyDescendant(hasText(title)))
        try {
            compose.waitUntil(5_000) {
                compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (ex: Throwable) {
            val focusedNodes = compose.onAllNodes(isFocused(), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .map { it.config }
            throw AssertionError("Expected '$title' to be focused, but focused nodes were: $focusedNodes", ex)
        }
        compose.onNode(matcher, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun sidebarLiveSwitchesRightPaneAndRoundTripsFocusWithRightLeftAndBack() {
        var exits = 0
        val vm = SettingsViewModel().apply { uiFocusOptimize = true }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(
                                settingsViewModel = vm,
                                onBackPressed = { exits++ },
                            )
                        }
                    }
                }
            }
        }

        // Initial focus lands on first category ("应用"), right pane shows "开机自启"
        assertFocused("应用")
        compose.onNodeWithText("开机自启").assertIsDisplayed()

        // Pressing Up on first category ("应用") reaches "返回", and Down returns to "应用"
        press(Key.DirectionUp)
        assertFocused("返回")
        press(Key.DirectionDown)
        assertFocused("应用")

        // Moving down in sidebar live-switches right pane to "订阅源" -> "节目单"
        press(Key.DirectionDown)
        assertFocused("订阅源")
        compose.onNodeWithText("相似频道合并").assertIsDisplayed()

        press(Key.DirectionDown)
        assertFocused("节目单")
        compose.onNodeWithText("节目单启用").assertIsDisplayed()

        // Pressing Right enters the right pane's first row ("节目单启用")
        press(Key.DirectionRight)
        assertFocused("节目单启用")

        // Pressing Left returns focus to the selected sidebar item ("节目单")
        press(Key.DirectionLeft)
        assertFocused("节目单")

        // Enter right pane again, move down, then press Back -> returns to sidebar without exiting
        press(Key.DirectionRight)
        assertFocused("节目单启用")
        press(Key.DirectionDown)
        assertFocused("节目单管理")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertFocused("节目单")
        compose.runOnIdle { assertEquals(0, exits) }

        // Pressing Back from sidebar exits settings
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test fun touchingAnotherCategoryMovesFocusAndHighlightTogether() {
        val vm = SettingsViewModel().apply { uiFocusOptimize = true }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(settingsViewModel = vm)
                        }
                    }
                }
            }
        }

        assertFocused("应用")
        compose.onNodeWithText("订阅源").performTouchInput { click() }
        assertFocused("订阅源")
        compose.onNode(isNotFocused() and hasAnyDescendant(hasText("应用")), useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithText("相似频道合并").assertIsDisplayed()

        compose.onNodeWithText("播放器").performTouchInput { click() }
        assertFocused("播放器")
        compose.onNode(isNotFocused() and hasAnyDescendant(hasText("订阅源")), useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithText("强制音频软解").assertIsDisplayed()
    }

    @Test fun iptvAndEpgSourceListsOpenInlineInRightPaneAndReturnOnBack() {
        val vm = SettingsViewModel().apply {
            uiFocusOptimize = true
            iptvSourceList = IptvSourceList(listOf(IptvSource("测试直播源", "https://example.test/live.m3u")))
            iptvSourceCurrent = iptvSourceList.first()
            epgSourceList = EpgSourceList(listOf(EpgSource("测试节目单", "https://example.test/epg.xml")))
            epgSourceCurrent = epgSourceList.first()
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(settingsViewModel = vm)
                        }
                    }
                }
            }
        }

        // Move to IPTV category and enter right pane's first item ("订阅源")
        press(Key.DirectionDown)
        assertFocused("订阅源")
        press(Key.DirectionRight)
        press(Key.Enter)

        // IPTV source list opens inline in right pane while left sidebar ("节目单", "播放器") remains visible!
        compose.onNodeWithText("订阅源 / 订阅源管理").assertIsDisplayed()
        compose.onNodeWithText("测试直播源").assertIsDisplayed()
        compose.onNodeWithText("播放器").assertIsDisplayed()

        // Pressing Back returns from inline IPTV source list to IPTV category root
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("相似频道合并").assertIsDisplayed()
        assertFocused("订阅源")

        // Switch to EPG category and open "节目单管理" inline
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        assertFocused("节目单")
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertFocused("节目单管理")
        press(Key.Enter)

        compose.onNodeWithText("节目单 / 节目单管理").assertIsDisplayed()
        compose.onNodeWithText("测试节目单").assertIsDisplayed()
        compose.onNodeWithText("播放器").assertIsDisplayed()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("刷新时间阈值").assertIsDisplayed()
        assertFocused("节目单管理")
    }

    @Test fun sourceDetailEditorAllowsRemoteButtonsFreeRowTraversalAndSingleTopLeftBack() {
        var exits = 0
        val vm = SettingsViewModel().apply {
            uiFocusOptimize = true
            iptvSourceList = IptvSourceList(listOf(IptvSource("测试直播源", "https://example.test/live.m3u")))
            iptvSourceCurrent = iptvSourceList.first()
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(
                                settingsViewModel = vm,
                                onBackPressed = { exits++ },
                            )
                        }
                    }
                }
            }
        }

        // Enter IPTV -> 订阅源管理 -> 编辑订阅源
        press(Key.DirectionDown)
        assertFocused("订阅源")
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        compose.onNodeWithText("订阅源 / 订阅源管理").assertIsDisplayed()
        compose.onAllNodes(hasContentDescription("返回上一级"), useUnmergedTree = true).assertCountEquals(0)

        assertFocused("测试直播源")
        press(Key.DirectionCenter)
        compose.onNodeWithText("订阅源 / 编辑订阅源").assertIsDisplayed()
        compose.onAllNodes(hasContentDescription("返回上一级"), useUnmergedTree = true).assertCountEquals(0)

        // Open "订阅源名称" editor -> press Down to reach "确定", Right to reach "取消", Up back to input, Down -> Right -> Center to cancel
        assertFocused("订阅源名称")
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        assertFocused("确定")
        press(Key.DirectionRight)
        assertFocused("取消")
        press(Key.DirectionUp)
        press(Key.DirectionDown)
        assertFocused("确定")
        press(Key.DirectionRight)
        assertFocused("取消")
        press(Key.DirectionCenter)

        // After cancelling editor, focus returns to "订阅源名称" and freely moves across sibling rows!
        assertFocused("订阅源名称")
        press(Key.DirectionDown)
        assertFocused("订阅源链接")
        press(Key.DirectionDown)
        assertFocused("节目单")
        press(Key.DirectionUp)
        assertFocused("订阅源链接")
        press(Key.DirectionUp)
        assertFocused("订阅源名称")

        // Reopen "订阅源名称", replace text, press Down -> Center on "确定" -> draft updates
        press(Key.DirectionCenter)
        compose.onNode(hasSetTextAction()).performTextReplacement("新直播源名称")
        press(Key.DirectionDown)
        assertFocused("确定")
        press(Key.DirectionCenter)
        compose.onNodeWithText("新直播源名称").assertIsDisplayed()
        assertFocused("订阅源名称")

        // Clicking single top-left "返回" steps back level-by-level: detail -> list -> category root -> exit
        compose.onNodeWithText("返回").performTouchInput { click() }
        compose.onNodeWithText("订阅源 / 订阅源管理").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, exits) }

        compose.onNodeWithText("返回").performTouchInput { click() }
        compose.onNodeWithText("相似频道合并").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, exits) }

        compose.onNodeWithText("返回").performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test fun optionPickersAndRemainingInlineSubPagesKeepSplitPaneAndRestoreFocus() {
        var reloads = 0
        var exits = 0
        val groups = ChannelGroupList(
            listOf(
                ChannelGroup(name = "央视", channelList = ChannelList()),
                ChannelGroup(name = "卫视", channelList = ChannelList()),
                ChannelGroup(name = "地方", channelList = ChannelList()),
            )
        )
        val vm = SettingsViewModel().apply {
            uiFocusOptimize = true
            iptvSourceCacheTime = 0L
            iptvChannelGroupHiddenList = emptySet()
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(
                                channelGroupListProvider = { groups },
                                settingsViewModel = vm,
                                onReload = { reloads++ },
                                onBackPressed = { exits++ },
                            )
                        }
                    }
                }
            }
        }

        // Move to IPTV -> enter right pane -> Down to "订阅源缓存时间" -> open option picker -> select "1小时"
        press(Key.DirectionDown)
        assertFocused("订阅源")
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertFocused("订阅源缓存时间")
        press(Key.DirectionCenter)
        assertFocused("不缓存")
        press(Key.DirectionRight)
        assertFocused("1小时")
        press(Key.DirectionCenter)

        // Option picker closes, value updates, focus returns to "订阅源缓存时间", and Down reaches "频道分组管理"
        assertFocused("订阅源缓存时间")
        compose.onNodeWithText("1小时").assertIsDisplayed()
        press(Key.DirectionDown)
        assertFocused("频道分组管理")

        // Open "频道分组管理" inline -> 3-column grid moves Right/Left across columns before Left exits to sidebar
        press(Key.DirectionCenter)
        compose.onNodeWithText("订阅源 / 频道分组管理").assertIsDisplayed()
        compose.onNodeWithText("播放器").assertIsDisplayed()
        assertFocused("央视")
        press(Key.DirectionRight)
        assertFocused("卫视")
        press(Key.DirectionCenter) // hide "卫视"
        press(Key.DirectionLeft)
        assertFocused("央视")
        press(Key.DirectionLeft)
        assertFocused("订阅源")

        // Re-enter right pane, step back to IPTV category root via Back, verify hidden count updated without premature reload
        press(Key.DirectionRight)
        assertFocused("央视")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("共3个分组，已隐藏1个分组").assertIsDisplayed()
        assertFocused("频道分组管理")
        compose.runOnIdle { assertEquals(0, reloads) }

        // Open Control -> "按键操作映射" inline in right pane while sidebar stays visible
        press(Key.DirectionLeft)
        press(Key.DirectionDown) // 节目单
        press(Key.DirectionDown) // 界面
        press(Key.DirectionDown) // 控制
        assertFocused("控制")
        press(Key.DirectionRight)
        assertFocused("按键操作映射")
        press(Key.DirectionCenter)
        compose.onNodeWithText("控制 / 按键操作映射").assertIsDisplayed()
        compose.onNodeWithText("播放器").assertIsDisplayed()
        assertFocused("恢复默认映射")

        // Step back from "按键操作映射" -> exit Settings -> triggers reload because channel group visibility changed
        compose.onNodeWithText("返回").performTouchInput { click() }
        assertFocused("按键操作映射")
        compose.onNodeWithText("返回").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, reloads)
            assertEquals(0, exits)
        }
    }

    @Test fun switchingCategoriesKeepsFocusInSidebarUntilPressingRightToRestoreRememberedRow() {
        val vm = SettingsViewModel().apply { uiFocusOptimize = true }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(settingsViewModel = vm)
                        }
                    }
                }
            }
        }

        // Enter "应用" right pane and move down to "画中画" (3rd item)
        assertFocused("应用")
        press(Key.DirectionRight)
        assertFocused("开机自启")
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        assertFocused("画中画")
        press(Key.DirectionCenter)

        // Return Left to "应用", switch Down to "订阅源", then Up back to "应用"
        press(Key.DirectionLeft)
        assertFocused("应用")
        press(Key.DirectionDown)
        assertFocused("订阅源")
        press(Key.DirectionUp)

        // Focus MUST remain on "应用" in the left sidebar (not auto-jumping to "画中画")!
        assertFocused("应用")
        compose.onNode(isNotFocused() and hasAnyDescendant(hasText("画中画")), useUnmergedTree = true)
            .assertIsDisplayed()

        // Only when pressing Right does focus jump directly to the remembered "画中画" row!
        press(Key.DirectionRight)
        assertFocused("画中画")
    }

    @Test fun aboutShowsUpdateSettingsBeforeDeviceFields() {
        val vm = SettingsViewModel().apply { uiFocusOptimize = true }
        var checked = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(
                                initialCategory = SettingsCategories.fromRoute("UPDATE"),
                                settingsViewModel = vm,
                                toUpdateScreen = { checked++ },
                            )
                        }
                    }
                }
            }
        }

        assertFocused("关于")
        press(Key.DirectionRight)
        assertFocused("检查更新")
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(1, checked) }
        assertFocused("检查更新")
        press(Key.DirectionDown)
        assertFocused("更新日志")
        press(Key.DirectionDown)
        assertFocused("GitHub 镜像源")
        val originalSource = Configs.updateGitHubSource
        try {
            press(Key.DirectionCenter)
            compose.onNodeWithText("直连失败后用镜像").assertIsDisplayed()
            compose.onNodeWithText("测速").performTouchInput { click() }
            compose.waitUntil(15_000) { !vm.testingUpdateSources && vm.updateSourceLatencies.size == 11 }
            val measured = compose.runOnIdle { vm.updateSourceLatencies[GitHubUpdateSource.PROXY_COM] }
            compose.onNodeWithText("gh-proxy.com").assertIsDisplayed()
            assertTrue(compose.onAllNodes(hasText(measured?.let { "$it ms" } ?: "不可用"))
                .fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText("gh-proxy.com").performTouchInput { click() }
            assertFocused("GitHub 镜像源")
            compose.runOnIdle {
                assertEquals(GitHubUpdateSource.PROXY_COM, vm.updateGitHubSource)
                assertEquals(GitHubUpdateSource.PROXY_COM, Configs.updateGitHubSource)
            }
        } finally {
            Configs.updateGitHubSource = originalSource
        }
        press(Key.DirectionDown)
        assertFocused("更新通道")
        val originalChannel = Configs.updateChannel
        try {
            press(Key.DirectionCenter)
            assertEquals(2, compose.onAllNodes(hasText("稳定版")).fetchSemanticsNodes().size)
            compose.onNodeWithText("测试版").assertIsDisplayed()
            compose.onNodeWithText("测试版").performTouchInput { click() }
            assertFocused("更新通道")
            compose.runOnIdle {
                assertEquals("beta", vm.updateChannel)
                assertEquals("beta", Configs.updateChannel)
                assertTrue(vm.updateSourceLatencies.isEmpty())
            }
        } finally {
            vm.updateChannel = originalChannel
        }
        press(Key.DirectionDown)
        assertFocused("更新强提醒")
        press(Key.DirectionDown)
        assertFocused("应用标识")
        press(Key.DirectionDown)
        assertFocused("设备名称")
        compose.onNodeWithText("${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})").assertIsDisplayed()
        press(Key.DirectionDown)
        assertFocused("设备信息")
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "未知"
        compose.onNodeWithText("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, ABI $primaryAbi)")
            .assertIsDisplayed()
        press(Key.DirectionDown)
        assertFocused("设备标识")
        val deviceId = Globals.deviceId
        assertTrue("The device ID must be available", deviceId.isNotBlank() && deviceId != "Unknown")
        val label = compose.onNodeWithText("设备标识", useUnmergedTree = true).fetchSemanticsNode()
        val value = compose.onNodeWithText(deviceId, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        assertTrue("The device ID must be displayed to the right of its label", value.boundsInRoot.left > label.boundsInRoot.right)
    }

    @Test fun updateAvailableDialogStaysOverAboutAndRequiresConfirmation() {
        var confirmations = 0
        var downloading by mutableStateOf(false)
        compose.setContent {
            MyTvTheme {
                var visible by remember { mutableStateOf(true) }
                androidx.tv.material3.Text("设置 / 关于")
                if (visible) {
                    ReleaseUpdateDialog(
                        release = GitRelease(version = "9.0.0", description = "测试版本的更新摘要"),
                        busy = downloading,
                        downloadProgress = 64.takeIf { downloading },
                        onDismiss = { visible = false },
                        onConfirm = { confirmations++ },
                    )
                }
            }
        }

        compose.onNode(isDialog()).assertIsDisplayed()
        compose.onNodeWithText("设置 / 关于").assertIsDisplayed()
        compose.onNodeWithText("测试版本的更新摘要").assertIsDisplayed()
        val dialog = compose.onNode(isDialog()).fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("发现新版本 v9.0.0").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithText("立即更新").fetchSemanticsNode().boundsInRoot
        val cardMidY = (title.top + button.bottom) / 2f
        assertTrue(
            "The update dialog card is vertically centered (${cardMidY} vs ${dialog.center.y})",
            kotlin.math.abs(cardMidY - dialog.center.y) <= 40f,
        )
        compose.runOnIdle { assertEquals(0, confirmations) }
        compose.onNodeWithText("立即更新").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, confirmations)
            downloading = true
        }
        compose.onNodeWithText("正在下载更新包…").assertIsDisplayed()
        compose.onNodeWithText("64%").assertIsDisplayed()
        compose.onNodeWithText("下载中 64%").assertIsDisplayed()
        compose.runOnIdle { downloading = false }
        compose.onNodeWithText("取消").performTouchInput { click() }
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText("设置 / 关于").assertIsDisplayed()
    }

    @Test fun updateAvailableDialogInheritsScaledDensityAndScrollsLongNotesWithDpad() {
        val longNotes = (1..16).joinToString("\n") { "- 测试版更新条目第 $it 行 (abcdef$it)" }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1.5f)) {
                MyTvTheme {
                    ReleaseUpdateDialog(
                        release = GitRelease(version = "1.4.1-ci.14.abcdef0", description = longNotes),
                        busy = false,
                        onDismiss = {},
                        onConfirm = {},
                    )
                }
            }
        }

        compose.onNode(isDialog()).assertIsDisplayed()
        compose.onNodeWithText("上下键可滚动").assertIsDisplayed()
        val confirmBounds = compose.onNodeWithText("立即更新", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val cancelBounds = compose.onNodeWithText("取消", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // Scaled at density 1.5f, button text height (~20dp = 30px) must not be vertically crushed.
        assertTrue("Confirm button text must not be vertically clipped: $confirmBounds", confirmBounds.height >= 24f)
        assertTrue("Cancel button text must not be vertically clipped: $cancelBounds", cancelBounds.height >= 24f)

        press(Key.DirectionDown)
        press(Key.DirectionDown)
        press(Key.DirectionUp)
        assertFocused("立即更新")
    }

    @Test fun updateHistoryOpensBundledReleaseNotesAndReturnsToTheList() {
        compose.setContent { MyTvTheme { UpdateHistoryScreen {} } }
        compose.onNodeWithText("流光 TV 1.3.0").assertIsDisplayed()
        compose.onNodeWithText("流光 TV 1.2.0").assertIsDisplayed()
        compose.onNodeWithText("流光 TV 1.3.0").performTouchInput { click() }
        compose.onNodeWithText("播放与系统控件").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("流光 TV 1.2.0").assertIsDisplayed()
    }

    @Test fun uiCategoryStartsWithLayoutModeAndOpensThemeInlineWithFocusPreservation() {
        val vm = SettingsViewModel().apply { uiFocusOptimize = true }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(settingsViewModel = vm)
                        }
                    }
                }
            }
        }

        repeat(SettingsCategories.entries.indexOf(SettingsCategories.UI)) { press(Key.DirectionDown) }
        assertFocused("界面")
        press(Key.DirectionRight)
        if (Build.VERSION.SDK_INT >= top.yogiczy.mytv.core.data.utils.UiLayoutMode.MIN_MIUIX_SDK_INT) {
            assertFocused("界面模式")
            press(Key.DirectionDown)
        }
        assertFocused("应用主题")
        press(Key.DirectionCenter)
        compose.onNodeWithText("界面 / 应用主题").assertIsDisplayed()

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("地海蔚蓝"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertFocused("地海蔚蓝")

        // Press Right 5 times consecutively from 1st card "地海蔚蓝": reaches 5th card "龙行绚烂" and stays there
        repeat(5) { press(Key.DirectionRight) }
        assertFocused("龙行绚烂")

        // Press Left -> moves to 4th card "夏绿成荫", then Right -> back to "龙行绚烂"
        press(Key.DirectionLeft)
        assertFocused("夏绿成荫")
        press(Key.DirectionRight)
        assertFocused("龙行绚烂")

        // Up to "恢复默认" -> Left to "界面" sidebar -> Right restores "龙行绚烂"!
        press(Key.DirectionUp)
        assertFocused("恢复默认")
        press(Key.DirectionLeft)
        assertFocused("界面")
        press(Key.DirectionRight)
        assertFocused("龙行绚烂")

        // Pressing Back returns to "界面" root and restores focus to "应用主题"
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertFocused("应用主题")
    }

    @Test fun subtitleTranslationSubPageNetworkSettingsAndArchivedIptvSourcesWorkInSplitPane() {
        val activeSource = IptvSource("启用源", "https://example.test/active.m3u")
        val archivedSource = IptvSource("历史归档源", "https://example.test/archived.m3u")
        val vm = SettingsViewModel().apply {
            uiFocusOptimize = true
            iptvSourceList = IptvSourceList(value = listOf(activeSource), archived = listOf(archivedSource))
            iptvSourceCurrent = activeSource
        }
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPopupManager provides remember { PopupManager() },
                LocalPopupState provides remember { mutableStateListOf() },
            ) {
                MyTvTheme {
                    PopupHandleableApplication {
                        Box(Modifier.width(960.dp).height(540.dp)) {
                            SettingsSplitScreen(
                                settingsViewModel = vm,
                                onRestoreIptvSource = { src ->
                                    vm.iptvSourceList = vm.iptvSourceList.restore(src)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Archived IPTV source is visible and restorable in TV IPTV source list
        press(Key.DirectionDown) // 订阅源
        assertFocused("订阅源")
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        compose.onNodeWithText("历史归档源").assertIsDisplayed()
        compose.onNodeWithText("已归档").assertIsDisplayed()
        press(Key.DirectionDown)
        assertFocused("历史归档源")
        press(Key.DirectionCenter)
        assertFocused("订阅源名称")
        compose.onNodeWithText("恢复订阅源").performTouchInput { click() }
        compose.runOnIdle {
            assertTrue(vm.iptvSourceList.archived.isEmpty())
            assertEquals(2, vm.iptvSourceList.size)
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }

        // Network category now hosts Load Timeout & Line Probe
        compose.onNodeWithText("网络").performTouchInput { click() }
        assertFocused("网络")
        compose.onNodeWithText("加载超时").assertIsDisplayed()
        compose.onNodeWithText("线路测速").assertIsDisplayed()

        // Video Player opens Subtitle Translation inline in right pane and returns on Back
        compose.onNodeWithText("播放器").performTouchInput { click() }
        assertFocused("播放器")
        press(Key.DirectionRight)
        assertFocused("内核")
        repeat(10) { press(Key.DirectionDown) }
        assertFocused("字幕翻译")
        press(Key.DirectionCenter)
        compose.onNodeWithText("播放器 / 字幕翻译").assertIsDisplayed()
        assertFocused("字幕翻译服务")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertFocused("字幕翻译")
    }

    @Test fun cloudSyncMasksSecretTokenAndSupportsDirectEditingWithFocusRestore() {
        val originalGistId = Configs.cloudSyncGithubGistId
        val originalGistToken = Configs.cloudSyncGithubGistToken
        try {
            val vm = SettingsViewModel().apply {
                uiFocusOptimize = true
                cloudSyncGithubGistId = "old-gist-id"
                cloudSyncGithubGistToken = "ghp_super_secret_test_token_value"
            }
            compose.setContent {
                CompositionLocalProvider(
                    LocalDensity provides Density(1f),
                    LocalPopupManager provides remember { PopupManager() },
                    LocalPopupState provides remember { mutableStateListOf() },
                ) {
                    MyTvTheme {
                        PopupHandleableApplication {
                            Box(Modifier.width(960.dp).height(540.dp)) {
                                SettingsSplitScreen(
                                    initialCategory = SettingsCategories.CLOUD_SYNC,
                                    settingsViewModel = vm,
                                )
                            }
                        }
                    }
                }
            }

            assertFocused("云同步")
            compose.onAllNodes(hasText("ghp_super_secret_test_token_value"), useUnmergedTree = true)
                .assertCountEquals(0)
            compose.onNodeWithText("已设置").assertIsDisplayed()

            press(Key.DirectionRight)
            assertFocused("云端数据")
            repeat(3) { press(Key.DirectionDown) }
            assertFocused("Github Gist Id")
            press(Key.DirectionCenter)
            compose.onNodeWithText("扫码修改").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).performTextReplacement("new-gist-id")
            press(Key.DirectionDown)
            assertFocused("确定")
            press(Key.DirectionCenter)

            assertFocused("Github Gist Id")
            compose.onNodeWithText("new-gist-id").assertIsDisplayed()
            compose.runOnIdle { assertEquals("new-gist-id", vm.cloudSyncGithubGistId) }
        } finally {
            Configs.cloudSyncGithubGistId = originalGistId
            Configs.cloudSyncGithubGistToken = originalGistToken
        }
    }
}
