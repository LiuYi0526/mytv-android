package top.yogiczy.mytv.tv.components

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import top.yogiczy.mytv.core.data.repositories.git.GitHubUpdateSource
import java.io.File
import java.io.IOException

internal fun ComponentStore.copyFixture(file: File) {
    val pack = component.packages.getValue(abi)
    InstrumentationRegistry.getInstrumentation().context.assets.open("ijk-test.aar").use { input ->
        var skip = pack.offset
        while (skip > 0) {
            val n = input.skip(skip)
            check(n > 0)
            skip -= n
        }
        val bytes = ByteArray(pack.length.toInt())
        java.io.DataInputStream(input).readFully(bytes)
        file.writeBytes(bytes)
    }
}

internal fun fixtureStore(abi: String = ijkComponent.processAbi()!!): ComponentStore {
    val root = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("component-fixture")
    return ComponentStore(root, ijkComponent, abi)
}

internal fun prepareIjkFixture() = runBlocking {
    val store = fixtureStore()
    store.install { store.copyFixture(it) }
    store.loadIjk()
}

class ComponentStoreTest {
    @Test fun verifiesAllArchitecturesAndDeletes() = runBlocking {
        for (abi in ijkComponent.packages.keys) {
            val store = fixtureStore(abi)
            store.remove()
            assertNull(store.inspect())
            store.install { store.copyFixture(it) }
            assertTrue(store.inspect()!!.valid)
            store.remove()
            assertNull(store.inspect())
        }
    }

    @Test fun invalidOrInterruptedUpdateKeepsOldFiles() = runBlocking {
        val store = fixtureStore()
        store.install { store.copyFixture(it) }
        val before = store.inspect()
        assertTrue(before!!.valid)
        for (interrupt in listOf(false, true)) {
            try {
                store.install { file ->
                    if (interrupt) throw IOException("interrupted")
                    store.copyFixture(file)
                    java.io.RandomAccessFile(file, "rw").use { it.write(0) }
                }
                fail("Invalid component installed")
            } catch (_: IOException) {}
            assertEquals(before, store.inspect())
        }
        store.remove()
    }

    @Test fun modifiedLibraryCannotBeLoaded() = runBlocking {
        val store = fixtureStore()
        store.install { store.copyFixture(it) }
        store.load { dir ->
            val file = dir.resolve(store.component.libraries.first())
            assertTrue(file.delete())
            file.writeText("invalid")
        }
        assertFalse(store.inspect()!!.valid)
        try {
            store.load { fail("unverified library") }
            fail("accepted changed library")
        } catch (_: IOException) {}
        store.remove()
    }

    @Test fun componentUrlsUseConfiguredMirrorsWithoutBecomingApkAssets() {
        val url = ijkComponent.assetUrl("arm64-v8a")
        assertEquals("https://gh-proxy.org/$url", GitHubUpdateSource.PROXY_ORG.urls(url).single())
        assertFalse(GitHubUpdateSource.isOfficialUpdateAsset(url))
        assertEquals(listOf("https://example.org/a.bin"), GitHubUpdateSource.AUTO.urls("https://example.org/a.bin"))
    }
}
