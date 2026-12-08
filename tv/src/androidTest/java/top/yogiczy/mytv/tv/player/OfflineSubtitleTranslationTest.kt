package top.yogiczy.mytv.tv.player

import android.app.DownloadManager
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.TRADITIONAL_CHINESE
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleModel
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.OfflineSubtitleLanguages
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationConfig
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslationProvider
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.SubtitleTranslations
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.offlineLanguages
import top.yogiczy.mytv.tv.ui.screensold.videoplayer.translation.resolveSourceLanguage

class OfflineSubtitleTranslationTest {
    private val defaults = SubtitleTranslationConfig(provider = SubtitleTranslationProvider.ML_KIT)

    @Test fun resolvesTrackTagsAndManualOverridesWithCompatibleDefaults() {
        val legacy = Json.decodeFromString<SubtitleTranslationConfig>("""{"provider":"ML_KIT"}""")
        assertEquals(defaults, legacy)
        for (tag in listOf(null, "", "und", "en-US", "eng")) {
            assertEquals(OfflineSubtitleLanguages("en", "zh"), legacy.offlineLanguages(tag))
        }
        for (tag in listOf(null, "", "und")) {
            assertNull(legacy.resolveSourceLanguage(tag))
        }
        for (tag in listOf("ja", "ja-JP", "jpn")) {
            assertEquals(OfflineSubtitleLanguages("ja", "zh"), legacy.offlineLanguages(tag))
        }
        assertEquals(OfflineSubtitleLanguages("fr", "zh"), legacy.offlineLanguages("fre"))
        assertEquals(OfflineSubtitleLanguages("id", "zh"), legacy.offlineLanguages("ind-ID"))
        assertEquals(OfflineSubtitleLanguages("hr", "zh"), legacy.offlineLanguages("hbs-hrv"))
        assertNull(legacy.offlineLanguages("zxx"))

        val manual = legacy.copy(sourceLanguage = "ko", targetLanguage = "ja")
        val saved = Json.encodeToString(SubtitleTranslationConfig.serializer(), manual)
        assertEquals(manual, Json.decodeFromString<SubtitleTranslationConfig>(saved))
        assertEquals(OfflineSubtitleLanguages("ko", "ja"), manual.offlineLanguages("eng"))
        assertEquals(listOf("ko", "ja"), manual.offlineLanguages(null)?.models)
        assertEquals(listOf("zh"), legacy.offlineLanguages(null)?.models)
        assertEquals(emptyList<String>(), legacy.offlineLanguages("zh-Hant")?.models)
        val traditional = legacy.copy(targetLanguage = TRADITIONAL_CHINESE)
        assertEquals(traditional, Json.decodeFromString<SubtitleTranslationConfig>(
            Json.encodeToString(SubtitleTranslationConfig.serializer(), traditional),
        ))
        assertEquals(legacy.offlineLanguages("eng"), traditional.offlineLanguages("eng"))
        assertEquals(emptyList<String>(), traditional.offlineLanguages("zh-Hans")?.models)

        val selectedInOldVersion = Json.decodeFromString<SubtitleTranslationConfig>(
            """{"provider":"ML_KIT","offlineSourceLanguage":"ja","offlineTargetLanguage":"zh-Hant"}""",
        )
        for (provider in SubtitleTranslationProvider.entries) {
            val switched = selectedInOldVersion.copy(provider = provider)
            assertEquals("ja", switched.resolveSourceLanguage("eng"))
            assertEquals(TRADITIONAL_CHINESE, switched.targetLanguage)
        }
    }

    @Test fun convertsChineseScriptLocallyOnlyForChineseTargets() = runBlocking {
        withContext(Dispatchers.Main) {
            val original = "關閉電視"
            val session = SubtitleTranslations(this, defaults, "zh-Hant")
            val result = requireNotNull(session.translate(original))
            assertEquals("关闭电视", result.text)
            assertFalse(result.needsGoogleAttribution)
            for (provider in SubtitleTranslationProvider.entries) {
                val traditional = defaults.copy(provider = provider, targetLanguage = TRADITIONAL_CHINESE)
                val result = requireNotNull(SubtitleTranslations(this, traditional, "zh-Hans").translate("关闭电视"))
                assertEquals("關閉電視", result.text)
                assertFalse(result.needsGoogleAttribution)
            }
            assertNull(SubtitleTranslations(this, defaults.copy(targetLanguage = "en"), "zh-Hant")
                .translate(original))
            assertNull(SubtitleTranslations(this, defaults.copy(sourceLanguage = "ja"), null)
                .translate(original))
        }
    }

    @Test fun downloadedChineseModelSupportsSimplifiedAndTraditionalTargets() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMlKit") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val model = requireNotNull(OfflineSubtitleModel.get(context))
            val languages = requireNotNull(defaults.offlineLanguages("eng"))
            prepareModel(model, languages)
            requireNotNull(model.openTranslator(languages)).use { translator ->
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                try {
                    val session = SubtitleTranslations(scope, defaults, "eng", translator)
                    val original = "Please close the door before you leave."
                    session.prefetch(listOf(original))
                    val result = withTimeout(15_000) {
                        while (session.cached(original) == null) delay(20)
                        requireNotNull(session.cached(original))
                    }
                    assertTrue(result.text.any { it in '\u4e00'..'\u9fff' })
                    assertTrue(result.needsGoogleAttribution)
                    assertEquals(result, session.translate(original))
                    val traditional = defaults.copy(targetLanguage = TRADITIONAL_CHINESE)
                    val traditionalSession = SubtitleTranslations(scope, traditional, "eng", translator)
                    val traditionalResult = requireNotNull(withTimeout(15_000) { traditionalSession.translate(original) })
                    assertTrue(traditionalResult.text.contains("門"))
                    assertTrue(traditionalResult.needsGoogleAttribution)
                } finally {
                    scope.cancel()
                }
            }
        }
    }

    @Test fun translatesIntoAndOutOfJapaneseUsingTheSelectedLanguages() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMlKit") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        withContext(Dispatchers.Main) {
            val model = requireNotNull(OfflineSubtitleModel.get(context))
            val intoJapanese = defaults.copy(targetLanguage = "ja")
            val forward = requireNotNull(intoJapanese.offlineLanguages("eng"))
            prepareModel(model, forward)
            requireNotNull(model.openTranslator(forward)).use { translator ->
                val result = withTimeout(15_000) {
                    SubtitleTranslations(this, intoJapanese, "eng", translator)
                        .translate("Please close the door.")
                }
                assertTrue(requireNotNull(result).text.any { it in '\u3040'..'\u30ff' })
                assertTrue(result.needsGoogleAttribution)
            }

            val intoEnglish = defaults.copy(sourceLanguage = "ja", targetLanguage = "en")
            val reverse = requireNotNull(intoEnglish.offlineLanguages("fra"))
            assertEquals(OfflineSubtitleModel.Status.READY, model.status(reverse))
            requireNotNull(model.openTranslator(reverse)).use { translator ->
                val result = withTimeout(15_000) {
                    SubtitleTranslations(this, intoEnglish, "fra", translator).translate("ドアを閉めてください。")
                }
                assertTrue(requireNotNull(result).text.contains("door", ignoreCase = true))
                assertTrue(result.needsGoogleAttribution)
            }
        }
    }

    private suspend fun prepareModel(model: OfflineSubtitleModel, languages: OfflineSubtitleLanguages) {
        model.refresh(languages)
        withTimeout(15_000) {
            while (model.status(languages) == OfflineSubtitleModel.Status.CHECKING) delay(50)
        }
        if (model.status(languages) != OfflineSubtitleModel.Status.READY) {
            model.download(languages)
            withTimeoutOrNull(60_000) {
                while (model.status(languages) == OfflineSubtitleModel.Status.DOWNLOADING) delay(200)
            }
        }
        val state = model.status(languages)
        val downloads = if (state == OfflineSubtitleModel.Status.READY) "" else {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.getSystemService(DownloadManager::class.java)?.query(DownloadManager.Query())?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(listOf(DownloadManager.COLUMN_STATUS, DownloadManager.COLUMN_REASON,
                            DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR, DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            .joinToString { name -> "$name=${cursor.getLong(cursor.getColumnIndexOrThrow(name))}" })
                    }
                }.joinToString(" | ")
            }.orEmpty()
        }
        assertEquals("ML Kit model state for $languages. Downloads $downloads", OfflineSubtitleModel.Status.READY, state)
    }
}
