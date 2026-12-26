package top.yogiczy.mytv.core.data.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList

class MobileChannelBrowserLogicTest {

    @Test
    fun viewMode_roundTripsAndDefaultsToList() {
        assertEquals(MobileChannelViewMode.LIST, MobileChannelViewMode.fromValue(0))
        assertEquals(MobileChannelViewMode.GRID, MobileChannelViewMode.fromValue(1))
        assertEquals(MobileChannelViewMode.LIST, MobileChannelViewMode.fromValue(99))
        assertEquals(MobileChannelViewMode.GRID, MobileChannelViewMode.LIST.toggle())
        assertEquals(MobileChannelViewMode.LIST, MobileChannelViewMode.GRID.toggle())
    }

    @Test
    fun recentGroups_deduplicatesIgnoresVirtualAndCapsSize() {
        var recent = emptyList<String>()
        recent = MobileRecentGroups.record(recent, MobileRecentGroups.VIRTUAL_GROUP_ALL)
        recent = MobileRecentGroups.record(recent, MobileRecentGroups.VIRTUAL_GROUP_RECENT)
        assertTrue(recent.isEmpty())

        recent = MobileRecentGroups.record(recent, "央视")
        recent = MobileRecentGroups.record(recent, "卫视")
        recent = MobileRecentGroups.record(recent, "港澳台")
        recent = MobileRecentGroups.record(recent, "央视")
        assertEquals(listOf("央视", "港澳台", "卫视"), recent)

        for (i in 1..8) {
            recent = MobileRecentGroups.record(recent, "分组$i", maxSize = 6)
        }
        assertEquals(listOf("分组8", "分组7", "分组6", "分组5", "分组4", "分组3"), recent)
    }

    @Test
    fun recentGroups_filtersVisibleAndSearchesCaseInsensitively() {
        val groups = ChannelGroupList(
            listOf(
                ChannelGroup("央视 HD", ChannelList(listOf(Channel(name = "CCTV-1")))),
                ChannelGroup("港澳台", ChannelList(listOf(Channel(name = "凤凰香港")))),
                ChannelGroup("Sports 体育", ChannelList(listOf(Channel(name = "ESPN")))),
            )
        )

        val visible = MobileRecentGroups.visibleRecent(
            recent = listOf("不存在的旧源组", "港澳台", "央视 HD"),
            availableGroups = groups,
        )
        assertEquals(listOf("港澳台", "央视 HD"), visible.map { it.name })

        val searched = MobileRecentGroups.filterGroups(groups, "sports")
        assertEquals(listOf("Sports 体育"), searched.map { it.name })
        assertEquals(3, MobileRecentGroups.filterGroups(groups, "  ").size)
    }

    @Test
    fun logoBackdropPalette_extractsDominantRedHueInLightAndDarkMode() {
        // Transparent outer margin + vivid red emblem (e.g. BBC / Phoenix red logo).
        val red = 0xFFE52521.toInt()
        val transparent = 0x00000000
        val pixels = IntArray(100) { idx -> if (idx in 25..74) red else transparent }

        val light = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "red")
        val dark = LogoBackdropPalette.analyzePixels(pixels, darkTheme = true, fallbackSeed = "red")

        assertFalse(light.isPredominantlyLightLogo)
        val lightR = (light.startArgb ushr 16) and 0xFF
        val lightB = light.startArgb and 0xFF
        assertTrue("Light backdrop should carry warm red tint ($lightR vs $lightB)", lightR > lightB + 15)
        assertTrue("Light backdrop should stay airy", LogoBackdropPalette.relativeLuminance(light.startArgb) > 0.78f)

        val darkR = (dark.startArgb ushr 16) and 0xFF
        val darkB = dark.startArgb and 0xFF
        assertTrue("Dark backdrop should carry warm red tint ($darkR vs $darkB)", darkR > darkB + 15)
        assertTrue("Dark backdrop should stay deep", LogoBackdropPalette.relativeLuminance(dark.startArgb) < 0.36f)
    }

    @Test
    fun logoBackdropPalette_usesContrastingSlateBackdropForWhiteTransparentLogos() {
        // White silhouette logo on transparent background: must NOT get a near-white card in light mode!
        val white = 0xFFFFFFFF.toInt()
        val transparent = 0x00000000
        val pixels = IntArray(100) { idx -> if (idx < 45) white else transparent }

        val light = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "white-logo")
        assertTrue(light.isPredominantlyLightLogo)
        assertTrue(
            "White logo in light mode needs dark-enough slate backdrop for contrast",
            LogoBackdropPalette.relativeLuminance(light.startArgb) < 0.45f,
        )
        assertNotEquals(light.startArgb, light.endArgb)
    }

    @Test
    fun logoBackdropPalette_treatsWhiteLogoWithDropShadowAndGrayPillConsistentlyAcrossChannels() {
        // Simulates CCTV-8..15 style PNGs: 36% white/silver strokes, 34% soft black drop-shadow,
        // 20% translucent gray number pill, and 10% transparent margin, plus tiny cool-silver bevel noise.
        val silverWhite = 0xF0E6ECF0.toInt()
        val dropShadow = 0x50101010
        val grayPill = 0x58888888
        val transparent = 0x00000000
        val pixels = IntArray(100) { idx ->
            when {
                idx < 36 -> silverWhite
                idx < 70 -> dropShadow
                idx < 90 -> grayPill
                else -> transparent
            }
        }

        val cctv8 = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "CCTV-8 电视剧")
        val cctv10 = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "CCTV-10 科教")
        val cctv12 = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "CCTV-12 社会与法")

        assertTrue(cctv8.isPredominantlyLightLogo)
        assertEquals(cctv10, cctv8)
        assertEquals(cctv10, cctv12)
        assertTrue(LogoBackdropPalette.relativeLuminance(cctv8.startArgb) < 0.45f)
    }

    @Test
    fun logoBackdropPalette_usesNeutralBackdropInsteadOfChannelNameRainbowForDarkAchromaticLogos() {
        val black = 0xFF1A1A1A.toInt()
        val transparent = 0x00000000
        val pixels = IntArray(100) { idx -> if (idx < 40) black else transparent }

        val chA = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "Channel Alpha")
        val chB = LogoBackdropPalette.analyzePixels(pixels, darkTheme = false, fallbackSeed = "Channel Beta")

        assertFalse(chA.isPredominantlyLightLogo)
        assertEquals("Dark monochrome logos should share a clean neutral backdrop", chA, chB)
        assertTrue(LogoBackdropPalette.relativeLuminance(chA.startArgb) > 0.85f)
    }
}
