package io.github.alstarknight.slidex

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorLibraryTest {

    private val allBuiltIn = ColorLibrary.GRADIENTS + ColorLibrary.RAINBOWS + ColorLibrary.MATERIALS

    @Test
    fun solidColorReadsAndWrites() {
        val accent = Accent.parse("#3E63DD")!!
        assertEquals(listOf(0x3E63DD), accent.colors)
        assertFalse(accent.isGradient)
        assertEquals("#3e63dd", accent.format())
    }

    @Test
    fun minipadGradientsRoundTrip() {
        // As Minipad Next writes them: plain stops, stops with places, other angles, up to seven stops.
        val written = listOf(
            "linear-gradient(135deg, #4facfe, #00c6fb)",
            "linear-gradient(90deg, #ff5f6d, #ffa94d, #f5d142, #51cf66, #4dabf7, #9775fa, #ffffff)",
            "linear-gradient(135deg, #8e9eab 0%, #eef2f3 30%, #9ba7b0 50%, #f5f7f8 72%, #7f8c96 100%)",
            "linear-gradient(0deg, #000000 0%, #ffffff 0%)",
        )
        for (text in written) assertEquals(text, Accent.parse(text)!!.format())
    }

    @Test
    fun upperCaseAndSpacesAreRead() {
        val accent = Accent.parse("  linear-gradient(45deg,#ABCDEF 10%,  #123456 90%) ")!!
        assertEquals(listOf(0xABCDEF, 0x123456), accent.colors)
        assertEquals(listOf(10, 90), accent.positions)
        assertEquals(45, accent.angle)
    }

    @Test
    fun brokenColorsAreRejected() {
        val broken = listOf(
            null, "", "red", "#12345", "#1234567", "#gggggg",
            "linear-gradient(135deg, #ffffff)",
            "linear-gradient(361deg, #ffffff, #000000)",
            "linear-gradient(to right, #ffffff, #000000)",
            "linear-gradient(135deg, #ffffff 0%, #000000)",
            "linear-gradient(135deg, #ffffff 50%, #000000 20%)",
            "linear-gradient(135deg, #ffffff 0%, #000000 101%)",
            "linear-gradient(135deg, #111111, #222222, #333333, #444444, #555555, #666666, #777777, #888888)",
            "radial-gradient(#ffffff, #000000)",
        )
        for (text in broken) assertNull(text, Accent.parse(text))
    }

    @Test
    fun everyBuiltInColorReads() {
        for (color in allBuiltIn) assertNotNull(color.name, Accent.parse(color.value))
        assertEquals("星空", ColorLibrary.GRADIENTS.first().name)
        assertEquals(ColorLibrary.GRADIENTS.first().value, ColorLibrary.DEFAULT)
    }

    @Test
    fun builtInNamesAreUnique() {
        assertEquals(allBuiltIn.size, allBuiltIn.map { it.name }.toSet().size)
    }

    @Test
    fun stopsSpreadEvenlyWithoutPlaces() {
        assertEquals(listOf(0f, 0.5f, 1f), Accent.parse("linear-gradient(135deg, #000000, #777777, #ffffff)")!!.stops())
        val placed = Accent.parse("linear-gradient(135deg, #000000 0%, #777777 30%, #ffffff 100%)")!!
        assertEquals(listOf(0f, 0.3f, 1f), placed.stops())
    }

    @Test
    fun iconsOnAccentAreWhiteOnDarkAndDarkOnPale() {
        fun darkIcons(name: String) =
            Accent.parse(allBuiltIn.first { it.name == name }.value)!!.prefersDarkContent
        assertFalse(darkIcons("星空"))
        assertFalse(darkIcons("紫金"))
        assertFalse(darkIcons("翡翠"))
        assertTrue(darkIcons("樱花"))
        assertTrue(darkIcons("镭射"))
        assertTrue(darkIcons("柔光彩虹"))
    }

    @Test
    fun readableColorStandsOutOnItsBackground() {
        for (color in allBuiltIn) {
            val accent = Accent.parse(color.value)!!
            for (background in listOf(0xFFFFFF, 0x1D1D20)) {
                assertTrue(color.name, contrast(readableColor(accent, background), background) >= 3.0)
            }
        }
        // A strong color stays as it is.
        assertEquals(0x1A73E8, readableColor(Accent(listOf(0x1A73E8)), 0xFFFFFF))
    }

    @Test
    fun gradientLineFollowsCssAngles() {
        assertArrayEquals(floatArrayOf(50f, 100f, 50f, 0f), gradientLine(0, 100f, 100f), 0.01f)
        assertArrayEquals(floatArrayOf(0f, 50f, 100f, 50f), gradientLine(90, 100f, 100f), 0.01f)
        assertArrayEquals(floatArrayOf(50f, 0f, 50f, 100f), gradientLine(180, 100f, 100f), 0.01f)
        // 135deg on a square runs corner to corner.
        assertArrayEquals(floatArrayOf(0f, 0f, 100f, 100f), gradientLine(135, 100f, 100f), 0.01f)
    }

    @Test
    fun mixMovesPartWay() {
        assertEquals(0x000000, mix(0x000000, 0xFFFFFF, 0f))
        assertEquals(0xFFFFFF, mix(0x000000, 0xFFFFFF, 1f))
        assertEquals(0x7F7F7F, mix(0x000000, 0xFFFFFF, 0.5f))
    }

    @Test
    fun oldPresetsBecomeColors() {
        assertEquals(ColorLibrary.DEFAULT, ColorLibrary.legacy(ThemePreset.STARRY))
        assertEquals(ColorLibrary.WALLPAPER, ColorLibrary.legacy(ThemePreset.MATERIAL))
        assertEquals("#3e63dd", ColorLibrary.legacy(ThemePreset.PAPER))
        assertEquals("#d9822b", ColorLibrary.legacy(ThemePreset.CLASSIC))
    }

    @Test
    fun greyPictureHasNoAccent() {
        val look = pictureLook(IntArray(100) { 0xFF808080.toInt() })
        assertNull(look.accent)
        assertEquals(luminance(0x808080), look.luminance, 1e-9)
    }

    @Test
    fun pictureAccentIsItsColorfulPart() {
        // Mostly dark grey, a fifth strong blue, a sliver of red too small to count.
        val pixels = IntArray(100) { i ->
            when {
                i < 20 -> 0xFF1A73E8.toInt()
                i < 22 -> 0xFFFF0000.toInt()
                else -> 0xFF202020.toInt()
            }
        }
        val look = pictureLook(pixels)
        assertEquals(0x1A73E8, look.accent)
        assertTrue(look.luminance < 0.5)
    }

    @Test
    fun lightPictureIsLight() {
        assertTrue(pictureLook(IntArray(16) { 0xFFF0F0F0.toInt() }).luminance > 0.5)
    }
}
