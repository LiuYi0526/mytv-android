package top.yogiczy.mytv.tv.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.media3.common.C
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelLine
import top.yogiczy.mytv.core.data.entities.channel.ChannelLineList
import top.yogiczy.mytv.core.data.utils.SP
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.ui.material.PopupHandleableApplication
import top.yogiczy.mytv.tv.ui.mobile.MobilePlaybackInfoSheet
import top.yogiczy.mytv.tv.ui.screen.live.channels.components.LiveChannelsChannelInfo
import top.yogiczy.mytv.tv.ui.screen.settings.SettingsViewModel
import top.yogiczy.mytv.tv.ui.screen.settings.categories.SettingsUiScreen
import top.yogiczy.mytv.tv.ui.screensold.channelline.components.ChannelLineItem
import top.yogiczy.mytv.tv.ui.screensold.quickop.components.QuickOpBtnList
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.VideoPlayerState
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.components.VideoPlayerMetadata
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.Media3VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoPlayer
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.PlaybackLabelKind
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.player.VideoScanType
import top.yogiczy.mytv.tv.ui.screensold.videotracks.components.VideoTrackItemList
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** Exercise the real toolbar input and lazy focus scrolling without changing user preferences. */
@OptIn(ExperimentalTestApi::class)
class QuickOpToolbarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private var previousSettings: SettingsViewModel? = null
    private val metadata = mutableStateOf(VideoPlayer.Metadata())
    private val tracksReady = mutableStateOf(false)
    private val motion = mutableStateOf(false)
    private val actions = mutableListOf<String>()
    private val video = VideoPlayer.Metadata.Video(width = 3840, height = 2160, bitrate = 38_000_000, mimeType = "video/hevc")
    private val audio = VideoPlayer.Metadata.Audio(channels = 2, language = "en", mimeType = "audio/mp4a-latm")
    private val allTracks = VideoPlayer.Metadata(video = video, audio = audio,
        videoTracks = listOf(video), audioTracks = listOf(audio),
        subtitleTracks = listOf(VideoPlayer.Metadata.Subtitle(language = "en")))

    @Test fun lineShowsItsNameOnceAndOnlyTheAddressWithQuery() {
        val address = "https://example.test/a?x=1&y=2"
        val line = ChannelLine("$address\$备用|User-Agent=Example")
        compose.runOnIdle { SettingsViewModel.instance!!.videoPlayerLineProbeEnabled = false }
        compose.setContent { MyTvTheme { ChannelLineItem(lineProvider = { line }) } }
        compose.onNodeWithText("备用", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(address, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("User-Agent", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    private val networkMetadata = allTracks.copy(
        originalAddress = "https://example.test/live/index.m3u8",
        redirectedAddress = "https://cdn.example.test/stream/index.m3u8?quality=hd",
        additionalHeaders = mapOf("User-Agent" to Configs.defaultVideoPlayerUserAgent, "Cookie" to "••••"),
    )

    @Test fun tvPlaybackShowsAddressesAndUserAgentBesideMedia() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MyTvTheme {
                    VideoPlayerMetadata(Modifier.width(720.dp), metadataProvider = { networkMetadata })
                }
            }
        }
        fun bounds(text: String) = compose.onNodeWithText(text).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val videoTitle = bounds("视频")
        val address = bounds("原地址")
        assertEquals(videoTitle.top, address.top, 1f)
        assertTrue(bounds("音频").top > videoTitle.top)
        assertTrue(bounds("编码: audio/mp4a-latm").right < address.left)
        assertTrue(bounds("请求头").top > bounds("跳转后地址").top)
        assertTrue(bounds("User-Agent: ${Configs.defaultVideoPlayerUserAgent}").left >= address.left)
        bounds("Cookie: ••••")
    }

    @Test fun mobilePlaybackKeepsUserAgentBelowAddresses() {
        compose.setContent {
            val scope = rememberCoroutineScope()
            val player = remember {
                VideoPlayerState(Media3VideoPlayer(instrumentation.targetContext, scope)).apply {
                    metadata = networkMetadata
                }
            }
            DisposableEffect(player) { onDispose { player.release() } }
            MiuixTheme(colors = lightColorScheme()) {
                Scaffold {
                    MobilePlaybackInfoSheet(true, Channel.EMPTY, SettingsViewModel.instance!!, player) {}
                }
            }
        }
        val agent = compose.onNodeWithText(Configs.defaultVideoPlayerUserAgent)
        agent.performScrollTo().assertIsDisplayed()
        fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top
        assertTrue(top("视频") < top("音频"))
        assertTrue(top("音频") < top("地址"))
        assertTrue(top("跳转后地址") < top("请求头"))
        assertTrue(top("请求头") < top("User-Agent"))
        compose.onNodeWithText("附加请求头").assertDoesNotExist()
    }

    @Test fun requestHeadersScrollWithTheAddressesAndResetOnChange() {
        val header = "https://site.test/" + "path/".repeat(30)
        compose.setContent {
            MyTvTheme {
                VideoPlayerMetadata(
                    modifier = Modifier.width(320.dp).heightIn(max = 160.dp),
                    metadataProvider = { metadata.value },
                )
            }
        }
        compose.onNodeWithText("请求头").assertDoesNotExist()
        compose.runOnIdle {
            metadata.value = VideoPlayer.Metadata(
                originalAddress = "https://example.test/live",
                additionalHeaders = mapOf("Referer" to header, "User-Agent" to "Example"),
            )
        }
        compose.onNodeWithText("请求头").assertIsDisplayed()
        compose.onNodeWithText("Referer: $header").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("User-Agent: Example").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { metadata.value = VideoPlayer.Metadata(originalAddress = "https://example.test/next") }
        compose.onNodeWithText("请求头").assertDoesNotExist()
        compose.onNodeWithText("User-Agent: Example").assertDoesNotExist()
    }

    @Test fun longPlaybackAddressesWrapWithoutLosingTheirSuffixes() {
        val original = "https://example.test/live/index.m3u8?token=${"aB%2B".repeat(48)}&expires=12345"
        val redirected = "https://cdn.example.test/master.m3u8?session=${"a1b2".repeat(60)}&format=mpegts"
        compose.setContent {
            MyTvTheme {
                VideoPlayerMetadata(
                    modifier = Modifier.width(320.dp).heightIn(max = 160.dp),
                    metadataProvider = { VideoPlayer.Metadata(originalAddress = original, redirectedAddress = redirected) },
                )
            }
        }
        listOf(original, redirected).forEach { address ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(address).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertTrue("The fixture must wrap over more than two lines", layout.lineCount > 2)
            assertFalse("A playback address was clipped", layout.hasVisualOverflow)
            assertEquals(address.length, layout.getLineEnd(layout.lineCount - 1))
        }
    }

    @Test fun playbackInformationNameAndStateFitOnSeparateLines() {
        show(fontScale = 1.2f)
        val row = compose.onNodeWithTag("toolbar")
        for (status in listOf("已关闭", "已开启")) {
            val label = "播放信息\n$status"
            val layouts = mutableListOf<TextLayoutResult>()
            row.performScrollToNode(hasText(label))
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(2, layout.lineCount)
            assertEquals(label.indexOf('\n') + 1, layout.getLineStart(1))
            assertFalse("The player information name or state was truncated", layout.hasVisualOverflow)
            compose.onNodeWithContentDescription("播放信息，$status").performTouchInput { click() }
        }
    }

    @Test fun playbackInformationLabelsTheFieldRateOnlyForSingleFieldSamples() {
        val stats = mutableStateOf(VideoPlayer.RealtimeStats(
            videoFrameRate = 25f, videoScanType = VideoScanType.INTERLACED, videoFieldRate = 50f,
        ))
        compose.setContent {
            MyTvTheme {
                VideoPlayerMetadata(metadataProvider = { VideoPlayer.Metadata(video = video.copy(frameRate = 50f)) },
                    statsProvider = { stats.value })
            }
        }
        compose.onNodeWithText("帧率: 25 fps（50 场/秒）").assertIsDisplayed()
        compose.runOnIdle { stats.value = VideoPlayer.RealtimeStats(videoFrameRate = 50f, videoScanType = VideoScanType.PROGRESSIVE) }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("帧率: 50 fps").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("帧率: 50 fps").assertIsDisplayed()
    }

    @Test fun playbackInformationShowsHevcSeiTransferAlongsideTheBaseColorInformation() {
        val stats = mutableStateOf(VideoPlayer.RealtimeStats(videoPreferredColorTransfer = C.COLOR_TRANSFER_HLG))
        val sourceColor = VideoPlayer.Metadata.Video.Color(
            space = "BT.2020", range = "有限范围", lumaBitDepth = 10, chromaBitDepth = 10,
        )
        compose.setContent {
            MyTvTheme {
                VideoPlayerMetadata(metadataProvider = { VideoPlayer.Metadata(video = video.copy(color = sourceColor)) },
                    statsProvider = { stats.value })
            }
        }
        compose.onNodeWithText("颜色空间: BT.2020 · 有限范围 · HLG").assertIsDisplayed()
        compose.onNodeWithText("位深: 10 bit").assertIsDisplayed()
        compose.runOnIdle { stats.value = VideoPlayer.RealtimeStats() }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("颜色空间: BT.2020 · 有限范围").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("颜色空间: BT.2020 · 有限范围").assertIsDisplayed()
    }

    @Test fun channelInfoKeepsVideoAndAudioTagsVisibleAlongsideTheChannelName() {
        val channelName = "测试频道"
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                MyTvTheme {
                    LiveChannelsChannelInfo(
                        modifier = Modifier.width(420.dp),
                        channelProvider = { Channel(name = channelName) },
                        playerMetadataProvider = { VideoPlayer.Metadata(
                            video = video.copy(mimeType = "video/dolby-vision", codecs = "dvhe.08.06", frameRate = 50f),
                            audio = audio.copy(mimeType = "audio/eac3-joc"),
                        ) },
                        showChannelLogo = false,
                        showNetSpeed = false,
                        channelNameFirst = true,
                    )
                }
            }
        }
        for (label in listOf(channelName, "3840×2160", "50FPS", "Dolby Vision", "H.265", "2.0", "Dolby Atmos")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse("The label was clipped: $label", layouts.single().hasVisualOverflow)
        }
    }

    @Test fun playbackLabelSettingsToggleIndependentlyAndKeepLineStatus() {
        val settings = requireNotNull(SettingsViewModel.instance)
        val showSettings = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                MyTvTheme {
                    PopupHandleableApplication {
                        if (showSettings.value) {
                            SettingsUiScreen(settingsViewModel = settings)
                        } else {
                            LiveChannelsChannelInfo(
                                channelProvider = { Channel(name = "测试频道", lineList = ChannelLineList(listOf(
                                    ChannelLine(url = "https://example.test/1"),
                                    ChannelLine(url = "https://example.test/2"),
                                ))) },
                                playerMetadataProvider = { allTracks.copy(video = video.copy(frameRate = 50f)) },
                                showChannelLogo = false,
                                showNetSpeed = false,
                                channelNameFirst = true,
                            )
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("H.265").assertIsDisplayed()
        compose.onNodeWithText("AAC").assertIsDisplayed()
        compose.runOnIdle { showSettings.value = true }
        compose.onNodeWithText("播放标签").performClick()
        compose.onNodeWithText("分辨率").assertIsFocused()
        compose.onNodeWithText("帧率").performClick()
        compose.onNodeWithText("HDR").performClick()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("播放标签").assertIsFocused()
        compose.onNodeWithText("已开启 5 项").assertIsDisplayed()
        compose.runOnIdle {
            val hidden = setOf(PlaybackLabelKind.FRAME_RATE, PlaybackLabelKind.HDR)
            assertEquals(hidden, Configs.uiHiddenPlaybackLabels)
            assertEquals(hidden, SettingsViewModel().uiHiddenPlaybackLabels)
            showSettings.value = false
        }
        compose.onNodeWithText("50FPS").assertDoesNotExist()
        compose.onNodeWithText("3840×2160").assertIsDisplayed()
        compose.onNodeWithText("H.265").assertIsDisplayed()
        compose.onNodeWithText("AAC").assertIsDisplayed()
        compose.onNodeWithText("1/2").assertIsDisplayed()
        compose.runOnIdle { settings.uiHiddenPlaybackLabels = emptySet() }
        compose.onNodeWithText("50FPS").assertIsDisplayed()
    }

    @Test fun playbackLabelSettingsMigrateLegacyAndRoundTripPartialConfiguration() {
        assertTrue(Configs.uiHiddenPlaybackLabels.isEmpty())
        SP.putBoolean(Configs.KEY.UI_SHOW_PLAYBACK_MEDIA_LABELS.name, false)
        assertEquals(PlaybackLabelKind.entries.toSet(), Configs.uiHiddenPlaybackLabels)

        Configs.fromPartial(Globals.json.decodeFromString("""{"uiShowPlaybackMediaLabels":true}"""))
        assertTrue(Configs.uiHiddenPlaybackLabels.isEmpty())
        Configs.fromPartial(Globals.json.decodeFromString("""{"uiShowPlaybackMediaLabels":false}"""))
        assertEquals(PlaybackLabelKind.entries.toSet(), Configs.uiHiddenPlaybackLabels)

        Configs.fromPartial(Globals.json.decodeFromString(
            """{"uiShowPlaybackMediaLabels":false,"uiHiddenPlaybackLabels":["AUDIO_CODEC","FUTURE_LABEL"]}""",
        ))
        Configs.fromPartial(Globals.json.decodeFromString("{}"))
        assertEquals(setOf(PlaybackLabelKind.AUDIO_CODEC), Configs.uiHiddenPlaybackLabels)
        assertEquals(setOf("AUDIO_CODEC"), Configs.toPartial().uiHiddenPlaybackLabels)
    }

    @Before fun isolatedSettings() {
        instrumentation.runOnMainSync {
            previousSettings = SettingsViewModel.instance
            SP.getInstance(instrumentation.context).edit().clear().commit()
            SP.init(instrumentation.context)
            SettingsViewModel.instance = SettingsViewModel()
        }
    }

    @After fun restoreSettings() {
        instrumentation.runOnMainSync {
            SettingsViewModel.instance = previousSettings
            SP.getInstance(instrumentation.context).edit().clear().commit()
            SP.init(instrumentation.targetContext)
        }
    }

    private fun show(tracks: VideoPlayer.Metadata = allTracks, ready: Boolean = true, fontScale: Float = 1f) {
        metadata.value = tracks
        tracksReady.value = ready
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                MyTvTheme {
                    Box(Modifier.width(960.dp).background(Color.Black)) {
                        QuickOpBtnList(
                            modifier = Modifier.testTag("toolbar"),
                            channelProvider = { Channel(name = "测试频道", lineList = ChannelLineList(listOf(
                                ChannelLine(name = "线路 1"),
                            ))) },
                            playerMetadataProvider = { metadata.value },
                            tracksReadyProvider = { tracksReady.value },
                            onShowEpg = { actions += "epg" },
                            onShowChannelLine = { actions += "line" },
                            onShowVideoPlayerController = { actions += "controller" },
                            onShowVideoTracks = { actions += "video" },
                            onShowAudioTracks = { actions += "audio" },
                            onShowSubtitleTracks = { actions += "subtitle" },
                            motionPhoto = motion.value,
                            onToggleCapture = { motion.value = !motion.value },
                            onCapture = { actions += if (motion.value) "motion" else "still" },
                            toDashboardScreen = { actions += "dashboard" },
                            onShowMoreSettings = { actions += "settings" },
                            onDismissRequest = { actions += "dismiss" },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun press(key: Key, times: Int = 1) {
        repeat(times) {
            compose.onRoot().performKeyInput { pressKey(key) }
            compose.waitForIdle()
        }
    }

    @Test fun videoTrackMenuStartsWithOffAndFocusesTheDefaultTrack() {
        val highTrack = video.copy(isSelected = true)
        val lowTrack = video.copy(width = 1280, height = 720, bitrate = 2_000_000, isSelected = false)
        metadata.value = allTracks.copy(
            videoTracks = listOf(highTrack, lowTrack),
            supportsAdaptiveVideo = true,
        )
        compose.setContent {
            MyTvTheme {
                VideoTrackItemList(
                    metadataProvider = { metadata.value },
                    onAdaptiveSelected = { actions += "adaptive" },
                    onSelected = { actions += if (it == null) "disabled" else "fixed" },
                )
            }
        }
        compose.onNodeWithText("最高画质").assertDoesNotExist()
        compose.onNodeWithText("关闭").assertIsDisplayed()
        compose.onNodeWithText("自动（随网速）").assertIsDisplayed()
        compose.onNode(isFocused() and hasAnyDescendant(hasText(highTrack.shortLabel)), useUnmergedTree = true)
            .assertExists()
        press(Key.DirectionCenter)
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("fixed", "adaptive", "disabled"), actions) }
    }

    @Test fun captureLongPressChangesModeWithoutTriggeringTheShutter() {
        show()
        press(Key.DirectionLeft, 3)
        compose.onNodeWithContentDescription("普通截图，长按切换").assertIsFocused()
        press(Key.DirectionCenter)
        press(Key.L) // Keyboard equivalent of holding OK.
        compose.onNodeWithContentDescription("实况照片，长按切换").assertIsFocused()
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("still", "motion"), actions) }
    }

    @Test fun remoteReachesTheLastItemAndReturnsWithoutClippingTheFirst() {
        show()
        compose.onNodeWithContentDescription("节目单").assertIsFocused()
        press(Key.DirectionRight, 2)
        compose.onNodeWithContentDescription("播放控制").assertIsFocused()
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("controller"), actions) }
        press(Key.DirectionRight, 11)
        compose.onNodeWithContentDescription("设置").assertIsDisplayed().assertIsFocused()
        press(Key.DirectionLeft, 13)
        val first = compose.onNodeWithContentDescription("节目单").assertIsFocused().assertIsDisplayed()
        val bounds = first.fetchSemanticsNode().boundsInRoot
        val row = compose.onNodeWithTag("toolbar").fetchSemanticsNode().boundsInRoot
        assertTrue("First item lost its safe inset", bounds.left > row.left)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("controller", "epg"), actions) }
    }

    @Test fun remoteWrapsFocusAndScrollsBetweenBothEnds() {
        show(VideoPlayer.Metadata(), ready = false)
        val first = compose.onNodeWithContentDescription("节目单").assertIsFocused()
        val last = compose.onNodeWithContentDescription("设置").assertIsNotDisplayed()

        press(Key.DirectionLeft)

        last.assertIsDisplayed().assertIsFocused()
        val row = compose.onNodeWithTag("toolbar").fetchSemanticsNode().boundsInRoot
        assertTrue("Last item lost its safe inset", last.fetchSemanticsNode().boundsInRoot.right < row.right)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("settings"), actions) }

        press(Key.DirectionLeft)
        compose.onNodeWithContentDescription("主界面").assertIsFocused()
        press(Key.DirectionRight)
        last.assertIsFocused()
        first.assertIsNotDisplayed()

        press(Key.DirectionRight)

        first.assertIsDisplayed().assertIsFocused()
        assertTrue("First item lost its safe inset", first.fetchSemanticsNode().boundsInRoot.left > row.left)
        press(Key.DirectionCenter)
        compose.runOnIdle { assertEquals(listOf("settings", "epg"), actions) }
    }

    @Test fun lateTracksKeepTheFocusedActionAndVideoParametersFitTwoLines() {
        show(VideoPlayer.Metadata(), ready = false)
        press(Key.DirectionRight, 9)
        compose.onNodeWithContentDescription("主界面").assertIsFocused()
        compose.runOnIdle { metadata.value = allTracks }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("主界面").assertIsFocused()
        val label = "3840 × 2160\n38.00Mbps"
        compose.onNodeWithTag("toolbar").performScrollToNode(hasText(label))
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(2, layouts.single().lineCount)
        assertFalse("Resolution or bitrate was truncated", layouts.single().hasVisualOverflow)
        val width = compose.onNode(hasContentDescription("视频轨道", substring = true)).fetchSemanticsNode().boundsInRoot.width
        compose.onNodeWithTag("toolbar").performScrollToNode(hasContentDescription("音轨", substring = true))
        assertEquals(width, compose.onNode(hasContentDescription("音轨", substring = true)).fetchSemanticsNode().boundsInRoot.width, 0.1f)
    }

    @Test fun chineseTrackLabelsGrowVerticallyWhenTwoLinesNeedMoreRoom() {
        val chineseAudio = audio.copy(language = "zh")
        show(
            tracks = allTracks.copy(
                audio = chineseAudio,
                audioTracks = listOf(chineseAudio),
                subtitleTracks = emptyList(),
            ),
            fontScale = 1.25f,
        )
        val toolbar = compose.onNodeWithTag("toolbar")
        for (label in listOf("立体声\n中文", "字幕\n无字幕")) {
            toolbar.performScrollToNode(hasText(label))
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(label, 2, layout.lineCount)
            assertFalse(label, layout.hasVisualOverflow)
        }
    }

    @Test fun touchSwipeAndTapReachTrackMenusAndTriggerOnlyOnce() {
        show()
        val row = compose.onNodeWithTag("toolbar")
        row.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        row.performScrollToNode(hasContentDescription("字幕，关闭"))
        compose.onNodeWithContentDescription("字幕，关闭").performTouchInput { click() }
        row.performScrollToNode(hasContentDescription("音轨", substring = true))
        compose.onNode(hasContentDescription("音轨", substring = true)).performTouchInput { click() }
        row.performTouchInput { swipeRight() }
        compose.waitForIdle()
        row.performScrollToNode(hasContentDescription("节目单"))
        compose.onNodeWithContentDescription("节目单").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("subtitle", "audio", "epg"), actions) }
    }

    @Test fun absentTracksRemainVisibleButCannotReceiveTouchOrRemoteFocus() {
        show(VideoPlayer.Metadata(), ready = true)
        compose.onNodeWithTag("toolbar").performScrollToNode(hasContentDescription("视频轨道，无视轨"))
        compose.onNodeWithContentDescription("视频轨道，无视轨").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithContentDescription("音轨，无音轨").assertIsNotEnabled()
        compose.onNodeWithContentDescription("字幕，无字幕").assertIsNotEnabled()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        press(Key.DirectionRight, 9)
        compose.onNodeWithContentDescription("主界面").assertIsFocused()
        compose.onNodeWithContentDescription("清除缓存").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").assertDoesNotExist()
    }

    @Test fun aFocusedTrackThatDisappearsReturnsFocusToTheFirstAction() {
        show()
        press(Key.DirectionRight, 7)
        compose.onNodeWithContentDescription("字幕，关闭").assertIsFocused()
        compose.runOnIdle { metadata.value = VideoPlayer.Metadata(); tracksReady.value = false }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("节目单").assertIsFocused()
    }
}
