package top.yogiczy.mytv.tv.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import top.yogiczy.mytv.tv.ui.PlayerComponentDialog
import top.yogiczy.mytv.tv.ui.theme.MyTvTheme
import top.yogiczy.mytv.tv.ui.utils.Configs.VideoPlayerCore

class PlayerComponentDialogTest {
    @get:Rule val compose = createComposeRule()

    private fun press(key: Key) = compose.onNode(isDialog()).performKeyInput { pressKey(key) }

    private fun confirm(text: String) {
        val label = hasText(text)
        val focused = isFocused() and (label or hasAnyDescendant(label))
        compose.onNodeWithText(text).assertIsDisplayed()
        press(Key.DirectionRight)
        compose.waitUntil(3000) {
            compose.onAllNodes(focused, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        press(Key.DirectionCenter)
    }

    @Test fun tvDownloadRetryColdRestoreAndRemoval() {
        val scope = MainScope()
        val store = fixtureStore()
        val saved = mutableListOf<VideoPlayerCore>()
        var attempts = 0
        val manager = PlayerComponents(scope, store, install = { target, progress ->
            progress(10)
            withContext(Dispatchers.IO) {
                target.install {
                    if (++attempts == 1) throw ComponentException("下载中断")
                    target.copyFixture(it)
                }
            }
        }, save = { saved.add(it) })
        runBlocking { store.remove() }
        try {
            compose.setContent { MyTvTheme { PlayerComponentDialog(manager) } }
            compose.runOnIdle { manager.select(VideoPlayerCore.IJK) }
            confirm("下载并切换")
            compose.waitUntil(5000) { manager.message.contains("下载中断") }
            assertEquals(VideoPlayerCore.MEDIA3, manager.core)
            assertEquals(0, saved.size)
            confirm("下载并切换")
            compose.waitUntil(8000) { manager.core == VideoPlayerCore.IJK && !manager.visible }
            assertEquals(listOf(VideoPlayerCore.IJK), saved)

            compose.runOnIdle {
                manager.select(VideoPlayerCore.MEDIA3)
                manager.restore(VideoPlayerCore.IJK)
            }
            compose.waitUntil(5000) { manager.core == VideoPlayerCore.IJK }
            assertEquals(2, attempts)
            compose.runOnIdle {
                manager.manage()
                manager.restore(VideoPlayerCore.IJK)
                assertEquals("删除", manager.confirmText)
            }
            confirm("删除")
            confirm("确认删除")
            compose.waitUntil(5000) { !manager.visible && manager.core == VideoPlayerCore.MEDIA3 }
            assertNull(runBlocking { store.inspect() })
        } finally {
            scope.cancel()
            runBlocking { store.remove() }
        }
    }
}
