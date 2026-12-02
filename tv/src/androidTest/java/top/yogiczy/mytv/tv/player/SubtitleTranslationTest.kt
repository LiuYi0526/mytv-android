package top.yogiczy.mytv.tv.player

import androidx.annotation.OptIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationMode
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationProvider
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslations
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.TRADITIONAL_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.translatedSubtitleCues
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class SubtitleTranslationTest {
    @get:Rule val compose = createComposeRule()

    private val source = mutableStateOf("Good evening.")
    private val revision = mutableIntStateOf(0)
    private val mode = mutableStateOf(SubtitleTranslationMode.OFF)

    private fun displayCues(server: MockWebServer, language: String? = null) {
        val config = SubtitleTranslationConfig(server.url("/v1").toString(), "test-key", "test-model")
        displayCues(config, language)
    }

    private fun displayCues(config: SubtitleTranslationConfig, language: String? = null) {
        compose.setContent {
            val cues = listOf(Cue.Builder().setText(source.value).build())
            val output = translatedSubtitleCues(cues, revision.intValue, mode.value, config, language)
            BasicText(output.cues.single().text.toString())
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Test fun compatibleRequestAndThreeDisplayModes() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(translated("大家晚上好。"))
            displayCues(server)
            awaitText("Good evening.")
            assertEquals(0, server.requestCount)

            compose.runOnIdle { mode.value = SubtitleTranslationMode.TRANSLATED }
            awaitText("大家晚上好。")
            val request = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            assertEquals("POST", request.method)
            assertEquals("/v1/chat/completions", request.path)
            assertEquals("Bearer test-key", request.getHeader("Authorization"))
            val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
            assertEquals("test-model", body.getValue("model").jsonPrimitive.content)
            val messages = body.getValue("messages").jsonArray
            val prompt = messages.first().jsonObject.getValue("content").jsonPrimitive.content
            assertTrue(prompt.contains("Identify the source language"))
            assertTrue(prompt.contains("Translate the subtitle text into Simplified Chinese."))
            val message = messages.last().jsonObject
            assertEquals("Good evening.", message.getValue("content").jsonPrimitive.content)

            compose.runOnIdle { mode.value = SubtitleTranslationMode.BILINGUAL }
            awaitText("Good evening.\n大家晚上好。")
            assertEquals(1, server.requestCount)

            compose.runOnIdle { mode.value = SubtitleTranslationMode.OFF }
            awaitText("Good evening.")
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun chatPromptUsesTrackLanguageAndManualOverrides() = runBlocking {
        MockWebServer().use { server ->
            val config = SubtitleTranslationConfig(server.url("/v1").toString(), "test-key", "test-model",
                targetLanguage = "en")
            server.enqueue(translated("Please close the door."))
            assertEquals("Please close the door.", SubtitleTranslations(this, config, "jpn")
                .translate("ドアを閉めてください。")?.text)

            val manual = config.copy(sourceLanguage = "ko", targetLanguage = TRADITIONAL_CHINESE)
            server.enqueue(translated("請關門。"))
            assertEquals("請關門。", SubtitleTranslations(this, manual, "jpn").translate("문을 닫아 주세요.")?.text)

            fun nextPrompt(): String {
                val request = requireNotNull(server.takeRequest(3, TimeUnit.SECONDS))
                return Json.parseToJsonElement(request.body.readUtf8()).jsonObject.getValue("messages")
                    .jsonArray.first().jsonObject.getValue("content").jsonPrimitive.content
            }

            val tracked = nextPrompt()
            assertTrue(tracked.contains("The source language is Japanese."))
            assertTrue(tracked.contains("Translate the subtitle text into English."))
            val selected = nextPrompt()
            assertTrue(selected.contains("The source language is Korean."))
            assertTrue(selected.contains("Translate the subtitle text into Traditional Chinese."))
        }
    }

    @Test fun inFlightTranslationIsSharedWhenTheCueReturns() {
        MockWebServer().use { server ->
            val releaseFirstResponse = CountDownLatch(1)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return if (request.body.readUtf8().contains("Good evening.")) {
                        releaseFirstResponse.await(5, TimeUnit.SECONDS)
                        translated("晚来的译文")
                    } else translated("有效译文")
                }
            }
            displayCues(server)
            try {
                compose.runOnIdle { mode.value = SubtitleTranslationMode.TRANSLATED }
                compose.waitUntil(5_000) { server.requestCount == 1 }

                compose.runOnIdle { revision.intValue++ }
                awaitText("Good evening.")
                compose.runOnIdle { source.value = "Next caption." }
                awaitText("有效译文")

                releaseFirstResponse.countDown()
                compose.runOnIdle { source.value = "Good evening." }
                awaitText("晚来的译文")
                compose.runOnIdle { source.value = "Next caption." }
                awaitText("有效译文")
                compose.onNodeWithText("晚来的译文").assertDoesNotExist()
                compose.runOnIdle { source.value = "Good evening." }
                awaitText("晚来的译文")
                assertEquals(2, server.requestCount)
            } finally {
                releaseFirstResponse.countDown()
            }
        }
    }

    @Test fun expiredCueResultIsCachedAfterItsOnlyWaiterLeaves() = runBlocking {
        MockWebServer().use { server ->
            val releaseResponse = CountDownLatch(1)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    releaseResponse.await(5, TimeUnit.SECONDS)
                    return translated("晚来的译文")
                }
            }
            val config = SubtitleTranslationConfig(server.url("/v1").toString(), "test-key", "test-model")
            val session = SubtitleTranslations(this, config, "en")
            val original = "Good evening."
            val waiter = launch { session.translate(original) }
            try {
                withTimeout(5_000) {
                    while (server.requestCount == 0) delay(10)
                }
                waiter.cancelAndJoin()
                releaseResponse.countDown()
                withTimeout(5_000) {
                    while (session.cached(original) == null) delay(10)
                }
                assertEquals("晚来的译文", session.translate(original)?.text)
                assertEquals(1, server.requestCount)
            } finally {
                releaseResponse.countDown()
            }
        }
    }

    @Test fun httpFailureKeepsCurrentOriginalVisible() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(429))
            server.enqueue(translated("有效译文"))
            displayCues(server)
            compose.runOnIdle { mode.value = SubtitleTranslationMode.TRANSLATED }
            compose.waitUntil(5_000) { server.requestCount == 1 }

            awaitText("Good evening.")

            compose.runOnIdle { source.value = "Next caption." }
            awaitText("有效译文")
        }
    }

    @Test fun traditionalChineseUsesLocalConversionBeforeConfiguredApi() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429))
            source.value = "歡迎收看。\n網絡已連線！"
            mode.value = SubtitleTranslationMode.TRANSLATED
            displayCues(server)
            awaitText("欢迎收看。\n网络已连线！")
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun traditionalChineseWorksWithoutApiAndKeepsNamesInBilingualMode() {
        source.value = "歡迎收看 TVB 新聞。"
        mode.value = SubtitleTranslationMode.BILINGUAL
        displayCues(SubtitleTranslationConfig(), language = "zh-Hant")
        awaitText("歡迎收看 TVB 新聞。\n欢迎收看 TVB 新闻。")
    }

    @Test fun googleCanTranslateWithoutChatCredentials() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveGoogleTranslate") == "true")
        mode.value = SubtitleTranslationMode.BILINGUAL
        displayCues(SubtitleTranslationConfig(provider = SubtitleTranslationProvider.GOOGLE))

        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Good evening.\n", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val visibleText = compose.onAllNodesWithText("晚上", substring = true).fetchSemanticsNodes()
        assertTrue(visibleText.isNotEmpty())
    }

    @Test fun googleTranslatesUsingTheSelectedLanguages() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveGoogleTranslate") == "true")
        val config = SubtitleTranslationConfig(
            provider = SubtitleTranslationProvider.GOOGLE,
            sourceLanguage = "ja",
            targetLanguage = "en",
        )
        val english = SubtitleTranslations(this, config, "eng").translate("ドアを閉めてください。")?.text
        assertTrue(english?.contains("door", ignoreCase = true) == true)
        val traditional = config.copy(sourceLanguage = null, targetLanguage = TRADITIONAL_CHINESE)
        val chinese = SubtitleTranslations(this, traditional, "eng").translate("Please close the door.")?.text
        assertTrue(chinese?.contains("門") == true)
    }

    private fun translated(text: String) =
        MockResponse().setBody("""{"choices":[{"message":{"content":"$text"}}]}""")
}
