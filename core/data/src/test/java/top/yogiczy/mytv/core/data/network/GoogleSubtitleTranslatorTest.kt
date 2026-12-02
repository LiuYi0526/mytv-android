package top.yogiczy.mytv.core.data.network

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class GoogleSubtitleTranslatorTest {
    @Test
    fun sendsTextWithoutCredentialsAndJoinsTranslationSegments() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(
                """[[["晚上好。\n","Good evening.\n"],null,[null],["欢迎收看新闻。","Welcome to the news."]],null,"en"]""",
            ))
            val translator = GoogleSubtitleTranslator(server.url("/translate_a/single"))
            val text = "Good evening.\nWelcome to the news. & weather?"

            assertEquals("晚上好。\n欢迎收看新闻。", translator.translate(text))
            val request = requireNotNull(server.takeRequest(3, TimeUnit.SECONDS))
            val url = requireNotNull(request.requestUrl)
            assertEquals("POST", request.method)
            assertEquals("gtx", url.queryParameter("client"))
            assertEquals("auto", url.queryParameter("sl"))
            assertEquals("zh-CN", url.queryParameter("tl"))
            assertEquals("t", url.queryParameter("dt"))
            assertEquals("q=$text", URLDecoder.decode(request.body.readUtf8(), "UTF-8"))
            assertNull(request.getHeader("Authorization"))
        }
    }

    @Test
    fun usesExplicitSourceAndTraditionalChineseTarget() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""[[["請關門。","ドアを閉めてください。"]]]"""))
            val translator = GoogleSubtitleTranslator(server.url("/translate_a/single"), "ja", "zh-Hant")

            assertEquals("請關門。", translator.translate("ドアを閉めてください。"))
            val url = requireNotNull(server.takeRequest(3, TimeUnit.SECONDS)?.requestUrl)
            assertEquals("ja", url.queryParameter("sl"))
            assertEquals("zh-TW", url.queryParameter("tl"))
        }
    }

    @Test
    fun returnsNoTranslationWhenTheServiceRateLimitsOrReturnsInvalidData() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429))
            server.enqueue(MockResponse().setBody("invalid JSON"))
            server.enqueue(MockResponse().setBody("""[[[null]]]"""))
            val translator = GoogleSubtitleTranslator(server.url("/translate_a/single"))

            repeat(3) { assertNull(translator.translate("Good evening.")) }
        }
    }
}
