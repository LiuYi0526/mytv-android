package top.yogiczy.mytv.core.data.repositories.iptv.parser

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class M3uCatchupTest {
    @Test fun nativeDoesNotInheritTemplatesOrGlobalLimit() = runBlocking {
        val items = M3uIptvParser().parse("""
            #EXTM3U catchup="append" catchup-days="7" catchup-source="?playseek={b:10}" timeshift-source="?start={b:10}"
            #EXTINF:-1 catchup="native",Auto window
            https://example.test/live
            #EXTINF:-1 catchup="native" catchup-time="10800",Capped
            https://example.test/other
            #EXTINF:-1,Normal
            https://example.test/normal
        """.trimIndent())
        assertEquals(listOf(null, 10800L, 604800L), items.map { it.catchupWindowSeconds })
        assertTrue(items.take(2).all { it.catchupSource == null && it.timeshiftSource == null })
        assertEquals("?playseek={b:10}", items.last().catchupSource)
    }

    @Test fun channelLimitsOverrideHeaderAcrossUnits() = runBlocking {
        val items = M3uIptvParser().parse("""
            #EXTM3U catchup="append" catchup-source="?s={b:10}&e={e:10}" catchup-days="7" timeshift-source="?s={b:10}"
            #EXTINF:-1 catchup-time="10800",Sports
            https://example.test/a
            #EXTINF:-1 catchup-days="0.125" timeshift-source="?from={b:10}",Sports
            https://example.test/b
            #EXTINF:-1 catchup-days="1" catchup-time="172800",News
            https://example.test/c
            #EXTINF:-1 catchup-time="0",Disabled
            https://example.test/d
            #EXTINF:-1 catchup-time="-1" catchup-days="NaN",Invalid
            https://example.test/e
            #EXTINF:-1,Default
            https://example.test/f
        """.trimIndent())
        assertEquals(listOf(10800L, 10800L, 172800L, 0L, 604800L, 604800L), items.map { it.catchupWindowSeconds })
        val lines = items.take(2)
        assertEquals(listOf("?s={b:10}", "?from={b:10}"), lines.map { it.timeshiftSource })
        assertTrue(lines.all { it.catchupWindowSeconds == 10800L })
    }

    @Test fun headerDefaultsAndChannelOverridesAreIndependent() = runBlocking {
        val items = M3uIptvParser().parse("""
            #EXTM3U catchup="append" catchup-source="?b={b:10}&d={duration}" pltv2tvod="false"
            #EXTINF:-1 group-title="A;B" catchup="default" catchup-source="https://archive.test/{b:yyyyMMdd,HHmmss}",First, HD
            https://example.test/first
            #EXTINF:-1,Second
            https://example.test/second
            #EXTINF:-1 catchup="none",Disabled
            https://example.test/PLTV/3
        """.trimIndent())
        assertEquals(4, items.size)
        items.take(2).forEach {
            assertEquals("First, HD", it.name)
            assertEquals("default", it.catchup)
            assertEquals("https://archive.test/{b:yyyyMMdd,HHmmss}", it.catchupSource)
            assertFalse(it.pltv2tvod)
        }
        assertEquals("append", items[2].catchup)
        assertEquals("?b={b:10}&d={duration}", items[2].catchupSource)
        assertEquals("none", items[3].catchup)
    }

    @Test fun kodiOptionsPreserveEqualsAndDoNotLeakAcrossChannels() = runBlocking {
        val items = M3uIptvParser().parse("""
            #EXTM3U
            #EXTINF:-1 group-title="A;B",Replay
            #KODIPROP:catchup = "append"
            #KODIPROP:catchup-source=?b={b:10}&token=a=b==
            #KODIPROP:pltv2tvod=false
            #KODIPROP:catchup-source-extra=ignored
            https://example.test/live
            #EXTINF:-1,Plain
            https://example.test/plain
        """.trimIndent())
        items.take(2).forEach {
            assertEquals("append", it.catchup)
            assertEquals("?b={b:10}&token=a=b==", it.catchupSource)
            assertFalse(it.pltv2tvod)
        }
        assertNull(items.last().catchup)
        assertNull(items.last().catchupSource)
        assertTrue(items.last().pltv2tvod)
    }

    @Test fun singleQuotedAndUnquotedAttributesAreAccepted() = runBlocking {
        val item = M3uIptvParser().parse("""
            #EXTM3U
            #EXTINF:-1 catchup=default catchup-source='https://example.test/{b:10}',Replay
            https://example.test/live
        """.trimIndent()).single()
        assertEquals("default", item.catchup)
        assertEquals("https://example.test/{b:10}", item.catchupSource)
    }
}
