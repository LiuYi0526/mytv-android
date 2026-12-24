package top.yogiczy.mytv.core.data.entities.iptvsource

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class IptvSourceListTest {
    private val a = IptvSource("A", "https://example.org/a", transformJs = "script", epgUrls = listOf("https://example.org/guide"))
    private val b = IptvSource("B", "https://example.org/b")
    private val c = IptvSource("C", "https://example.org/c")
    private val sources = IptvSourceList(listOf(a, b, c))

    @Test fun archiveSurvivesReloadAndRestoresToEndWithOriginalSettings() {
        val archived = sources.archive(a)
        val loaded = Json.decodeFromString<IptvSourceList>(Json.encodeToString(archived))
        assertEquals(listOf(b, c), loaded.toList())
        assertEquals(listOf(a), loaded.archived)
        assertEquals(IptvSourceList(listOf(b, c, a)), loaded.restore(a))
        assertSame(loaded, loaded.archive(a))
        assertSame(loaded, loaded.restore(c))
    }

    @Test fun reorderPreservesArchiveAndCannotWrapAtEitherEnd() {
        val list = sources.archive(b)
        assertSame(list, list.move(a, -1))
        assertSame(list, list.move(c, 1))
        assertSame(list, list.move(b, 1))
        val moved = list.move(c, -1)
        assertEquals(listOf(c, a), moved.value)
        assertEquals(listOf(b), moved.archived)
        assertEquals(list, moved.move(c, 1))
    }

    @Test fun otherEditsPreserveArchiveAndGuideChangesIncludeIt() {
        val renamed = b.copy(name = "New")
        val edited = sources.archive(a).save(b, renamed).remove(c).save(null, c)
        assertEquals(listOf(renamed, c), edited.value)
        assertEquals(listOf(a), edited.archived)
        val changed = edited.mapAll { it.copy(epgUrls = emptyList()) }
        assertEquals(a.copy(epgUrls = emptyList()), changed.archived.single())
        assertEquals(IptvSourceList(listOf(renamed, c)), edited.remove(a))
    }
}
