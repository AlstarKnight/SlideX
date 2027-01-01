package io.github.alstarknight.slidex

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorLibraryTest {

    private val allBuiltIn =
        ColorLibrary.SOLIDS + ColorLibrary.GRADIENTS + ColorLibrary.RAINBOWS + ColorLibrary.MATERIALS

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
        // Written as any color is saved, or a picked one would not be found again.
        for (color in allBuiltIn) assertEquals(color.name, color.value, Accent.parse(color.value)!!.format())
        assertEquals("星空", ColorLibrary.GRADIENTS.first().name)
        assertEquals(ColorLibrary.GRADIENTS.first().value, ColorLibrary.DEFAULT)
    }

    @Test
    fun onlyColorsCountAsColors() {
        for (color in listOf(ColorLibrary.WALLPAPER, ColorLibrary.DEFAULT, "#3E63DD")) {
            assertTrue(color, ColorLibrary.isColor(color))
        }
        for (other in listOf("", "red", "#fff", "linear-gradient(red, blue)")) {
            assertFalse(other, ColorLibrary.isColor(other))
        }
    }

    @Test
    fun textOnAPickedColorIsDarkOrWhite() {
        fun text(name: String) = contentColorOn(Accent.parse(allBuiltIn.first { it.name == name }.value)!!)
        for (name in listOf("黑色", "藏青", "靛蓝", "绿色", "星空", "紫水晶")) assertEquals(name, Color.White, text(name))
        for (name in listOf("白色", "浅灰", "浅黄", "彩虹", "樱花", "银色")) assertNotEquals(name, Color.White, text(name))
    }

    @Test
    fun aGradientReadsOnlyWhereAllOfItDoes() {
        val white = Accent(listOf(0xFFFFFF))
        val black = Accent(listOf(0x000000))
        val both = Accent(listOf(0x000000, 0xFFFFFF))
        assertTrue(white.readsOn(black, 4.5))
        assertTrue(Accent(listOf(0xFFFFFF, 0xFFFF00)).readsOn(black, 4.5))
        assertFalse(white.readsOn(both, 1.5))
        assertFalse(both.readsOn(white, 1.5))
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
        assertFalse(darkIcons("紫水晶"))
        assertTrue(darkIcons("蓝紫"))
        assertTrue(darkIcons("极光"))
        assertTrue(darkIcons("樱花"))
        assertTrue(darkIcons("镭射"))
        assertTrue(darkIcons("柔光彩虹"))
    }

    @Test
    fun textColorReadsOnPageAndCard() {
        val presets = ThemePreset.entries.map { LibraryColor(it.name, ColorLibrary.legacy(it)) }
        for (color in allBuiltIn + presets.filter { it.value != ColorLibrary.WALLPAPER }) {
            val accent = Accent.parse(color.value)!!
            for (dark in listOf(false, true)) {
                val greys = if (dark) DARK_GREYS else LIGHT_GREYS
                val text = accent.textColor(dark)
                assertTrue("${color.name} on page, dark: $dark", contrast(text, greys.page) >= 4.5)
                assertTrue("${color.name} on card, dark: $dark", contrast(text, greys.card) >= 4.5)
            }
        }
        // A strong color stays as it is.
        assertEquals(0x3E63DD, Accent(listOf(0x3E63DD)).textColor(dark = false))
    }

    @Test
    fun titleAndBarsStandOutInEveryColor() {
        for (color in allBuiltIn) {
            val accent = Accent.parse(color.value)!!
            for (dark in listOf(false, true)) {
                val greys = if (dark) DARK_GREYS else LIGHT_GREYS
                val shown = accent.readable(dark)
                assertEquals(accent.positions to accent.angle, shown.positions to shown.angle)
                for (part in shown.colors) {
                    for (background in listOf(greys.page, greys.card, greys.track)) {
                        assertTrue("${color.name}, dark: $dark", contrast(part, background) >= 3.0)
                    }
                }
            }
        }
        // 星空 is strong enough on light as it is.
        assertEquals(ColorLibrary.DEFAULT, Accent.parse(ColorLibrary.DEFAULT)!!.readable(dark = false).format())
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
    fun aSeeThroughColorIsSeenTogetherWithWhatIsBehindIt() {
        val gradient = Accent(listOf(0x000000, 0xFFFFFF), listOf(20, 80), angle = 90)
        assertEquals(gradient, gradient.over(0x123456, 1f))
        assertEquals(gradient.copy(colors = listOf(0x7F7F7F, 0xFFFFFF)), gradient.over(0xFFFFFF, 0.5f))
        assertEquals(gradient.copy(colors = listOf(0x123456, 0x123456)), gradient.over(0x123456, 0f))
    }

    @Test
    fun aGreyIsAsLightAsItIsMadeFor() {
        for (level in 0..255) assertEquals(level * 0x010101, greyOf(luminance(level * 0x010101)))
    }

    @Test
    fun textOnASeeThroughCardGoesByWhatIsSeen() {
        /** The transparencies at which the text on a card of the color [name] is white. */
        fun white(name: String, page: Int): List<Int> {
            val card = Accent.parse(allBuiltIn.first { it.name == name }.value)!!
            val onOpaque = contentColorOn(card) == Color.White
            return (0..100 step 10).filter { isTextWhite(card, card.over(page, 1f - it / 100f), onOpaque) }
        }
        val all = (0..100 step 10).toList()
        // A dark page lets white text stay, and a light one dark text.
        for (name in listOf("紫色", "黄色", "夜空", "星空")) assertEquals(name, all, white(name, DARK_GREYS.page))
        for (name in listOf("浅蓝", "樱花", "紫金")) assertEquals(name, emptyList<Int>(), white(name, LIGHT_GREYS.page))
        // The other way round the text changes once, sooner on a color that is closer to the page.
        assertEquals(listOf(0), white("黄色", LIGHT_GREYS.page))
        assertEquals(listOf(0, 10, 20), white("紫色", LIGHT_GREYS.page))
        assertEquals(listOf(0, 10, 20, 30, 40, 50), white("夜空", LIGHT_GREYS.page))
        assertEquals(listOf(50, 60, 70, 80, 90, 100), white("浅蓝", DARK_GREYS.page))
    }

    @Test
    fun textOnASeeThroughCardCanBeReadInEveryColor() {
        for (color in allBuiltIn) {
            val card = Accent.parse(color.value)!!
            val onOpaque = contentColorOn(card) == Color.White
            for (page in 0..255 step 15) {
                for (transparency in 0..100 step 5) {
                    val seen = card.over(page * 0x010101, 1f - transparency / 100f)
                    val white = isTextWhite(card, seen, onOpaque)
                    val contrast = contrast(if (white) 0xFFFFFF else 0x1C1C1F, greyOf(seen.luminance))
                    assertTrue("${color.name}, page $page, $transparency%: $contrast", contrast > 2.5)
                    if (transparency == 0) assertEquals(color.name, onOpaque, white)
                }
            }
        }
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
    fun pictureIsDarkWhenWhiteTextReadsBetter() {
        fun isDark(rgb: Int) = pictureLook(IntArray(16) { rgb or 0xFF000000.toInt() }).isDark
        assertTrue(isDark(0x202020))
        assertTrue(isDark(0x606060))
        // A daylight sky and sand are light, although less than half as bright as white.
        assertFalse(isDark(0x7FB2E5))
        assertFalse(isDark(0xB4A98C))
        assertFalse(isDark(0xF0F0F0))
        for (grey in 0..255) {
            val color = grey shl 16 or (grey shl 8) or grey
            val white = contrast(color, 0xFFFFFF)
            val ink = contrast(color, 0x1C1C1F)
            // Close to the turning point either reads as well.
            if (maxOf(white, ink) / minOf(white, ink) > 1.1) assertEquals("grey $grey", white > ink, isDark(color))
        }
    }
}
