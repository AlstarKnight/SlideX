package io.github.alstarknight.slidex

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A color of the color library, written as in Minipad Next so a color copied there pastes here and back: `#rrggbb`
 * for one color, `linear-gradient(135deg, #a, #b)` for a gradient, whose stops may carry positions
 * (`#a 0%, #b 30%`), as Minipad's material colors do.
 */
data class Accent(
    /** The colors as 0xRRGGBB. */
    val colors: List<Int>,
    /** Where each color sits, 0 to 100, or null to spread them evenly. */
    val positions: List<Int>? = null,
    val angle: Int = DEFAULT_ANGLE,
) {
    val isGradient: Boolean get() = colors.size > 1

    /** Where each color sits, from 0 to 1. */
    fun stops(): List<Float> =
        positions?.map { it / 100f }
            ?: colors.indices.map { if (colors.size > 1) it.toFloat() / colors.lastIndex else 0f }

    /** The mean luminance of its colors. */
    val luminance: Double get() = colors.map(::luminance).average()

    /** Whether dark icons read better on it than white ones. */
    val prefersDarkContent: Boolean get() = luminance > DARK_CONTENT_LUMINANCE

    /** Whether all of it stands out on all of [background] with at least [minContrast]. */
    fun readsOn(background: Accent, minContrast: Double): Boolean =
        colors.all { color -> background.colors.all { contrast(color, it) >= minContrast } }

    /** Each of its colors changed just enough to stand out on [background] with at least [minContrast]. */
    fun readableOn(background: Int, minContrast: Double): Accent =
        copy(colors = colors.map { readableColor(it, background, minContrast) })

    /** What is seen of it when it is only [opacity] times as opaque, over a [background] of one color. */
    fun over(background: Int, opacity: Float): Accent = copy(colors = colors.map { mix(background, it, opacity) })

    fun format(): String {
        if (!isGradient) return hex(colors[0])
        val stops = colors.indices.joinToString(", ") { i -> hex(colors[i]) + (positions?.let { " ${it[i]}%" } ?: "") }
        return "linear-gradient(${angle}deg, $stops)"
    }

    companion object {
        const val DEFAULT_ANGLE = 135
        const val MAX_STOPS = 7
        private val HEX = Regex("^#[0-9a-fA-F]{6}$")
        private val ANGLE = Regex("^(\\d{1,3})deg$")
        private val STOP = Regex("^(#[0-9a-fA-F]{6})(?:\\s+(\\d{1,3})%)?$")

        /** Reads a color as Minipad writes it, or null when it is not one. */
        fun parse(value: String?): Accent? {
            val text = value?.trim() ?: return null
            if (HEX.matches(text)) return Accent(listOf(rgb(text)))
            if (!text.startsWith("linear-gradient(") || !text.endsWith(")")) return null
            val parts = text.substring("linear-gradient(".length, text.length - 1).split(",").map { it.trim() }
            val angle = ANGLE.matchEntire(parts.first())?.groupValues?.get(1)?.toInt() ?: return null
            val stops = parts.drop(1)
            if (angle > 360 || stops.size < 2 || stops.size > MAX_STOPS) return null
            val matched = stops.map { STOP.matchEntire(it) ?: return null }
            val places = matched.map { it.groupValues[2].takeIf(String::isNotEmpty)?.toInt() }
            if (places.any { it != null && it > 100 }) return null
            // Either every stop has a place, rising, or none has.
            val positions = if (places.all { it == null }) {
                null
            } else {
                val all = places.map { it ?: return null }
                if (all.zipWithNext().any { (a, b) -> b < a }) return null
                all
            }
            return Accent(matched.map { rgb(it.groupValues[1]) }, positions, angle)
        }

        fun hex(color: Int): String = "#%06x".format(color and 0xFFFFFF)

        private fun rgb(hex: String): Int = hex.substring(1).toInt(16)
    }
}

/** Above this luminance dark text has more contrast than white text, below it white text has more. */
const val DARK_CONTENT_LUMINANCE = 0.2

/**
 * On a color of this luminance dark and white text look equally easy to read. Contrast as [contrast] has it is the same
 * at [DARK_CONTENT_LUMINANCE], but that counts white text on a strong color for less than it looks.
 */
private const val MIDDLE_LUMINANCE = 0.3

/**
 * Whether the text is white on a [card] that lets the page through, so that it is [seen] in other colors. It stays as it
 * is on the opaque card, [white] or dark, unless the page makes the card too light or too dark for that.
 */
fun isTextWhite(card: Accent, seen: Accent, white: Boolean): Boolean =
    if (white) {
        seen.luminance <= max(card.luminance, MIDDLE_LUMINANCE)
    } else {
        seen.luminance < min(card.luminance, MIDDLE_LUMINANCE)
    }

/** Relative luminance of a 0xRRGGBB color, 0 for black to 1 for white. */
fun luminance(color: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((color shr shift) and 0xFF) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** The grey with this [luminance], as 0xRRGGBB. */
fun greyOf(luminance: Double): Int {
    val level = if (luminance <= 0.0031308) luminance * 12.92 else 1.055 * luminance.pow(1 / 2.4) - 0.055
    return (level * 0xFF).roundToInt() * 0x010101
}

/** Contrast ratio between two 0xRRGGBB colors, 1 to 21. */
fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** [a] moved [fraction] of the way to [b], both 0xRRGGBB. */
fun mix(a: Int, b: Int, fraction: Float): Int {
    fun channel(shift: Int): Int {
        val x = (a shr shift) and 0xFF
        val y = (b shr shift) and 0xFF
        return (x + (y - x) * fraction).toInt().coerceIn(0, 255) shl shift
    }
    return channel(16) or channel(8) or channel(0)
}

/**
 * [color] made darker (on a light [background]) or lighter (on a dark one) until its contrast is [minContrast]. Every
 * channel moves by the same amount, so a pale color stays colorful where mixing it with black would turn it grey.
 */
fun readableColor(color: Int, background: Int, minContrast: Double): Int {
    val change = if (luminance(background) > 0.5) -READABLE_STEP else READABLE_STEP
    var readable = color
    // Enough steps to reach black or white.
    for (step in 0..0xFF / READABLE_STEP) {
        if (contrast(readable, background) >= minContrast) break
        fun channel(shift: Int) = ((readable shr shift and 0xFF) + change).coerceIn(0, 0xFF) shl shift
        readable = channel(16) or channel(8) or channel(0)
    }
    return readable
}

private const val READABLE_STEP = 8

/** The greys of the light or the dark look that colors have to stand out on, as 0xRRGGBB. */
class BaseGreys(val page: Int, val card: Int, val track: Int)

val LIGHT_GREYS = BaseGreys(page = 0xF4F4F6, card = 0xFFFFFF, track = 0xE9E9ED)
val DARK_GREYS = BaseGreys(page = 0x0F0F11, card = 0x1D1D20, track = 0x2B2B30)

/**
 * The color to use for small text, outlines and checked controls: the color of this accent that stands out most, made
 * to read on both the page and a card, as a pale accent like 樱花 would not on white.
 */
fun Accent.textColor(dark: Boolean): Int {
    // The one of the two that is closer to the text, so what reads on it reads on the other as well.
    val background = if (dark) DARK_GREYS.card else LIGHT_GREYS.page
    return readableColor(colors.maxBy { contrast(it, background) }, background, minContrast = 4.5)
}

/** This accent as the app title and bars show it: every color of it stands out on the page and on a bar's track. */
fun Accent.readable(dark: Boolean): Accent =
    readableOn((if (dark) DARK_GREYS else LIGHT_GREYS).track, minContrast = 3.0)

/**
 * Start and end (x0, y0, x1, y1) of a CSS `linear-gradient` at [angle] degrees over a [width] by [height] box, so a
 * gradient looks the same here as in Minipad: 0 points up, 90 to the right, 135 to the bottom right.
 */
fun gradientLine(angle: Int, width: Float, height: Float): FloatArray {
    val radians = Math.toRadians(angle.toDouble())
    val dx = sin(radians).toFloat()
    val dy = -cos(radians).toFloat()
    val half = (abs(width * dx) + abs(height * dy)) / 2
    val cx = width / 2
    val cy = height / 2
    return floatArrayOf(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half)
}

/** One named color of the library, written as [Accent] reads it, or [ColorLibrary.WALLPAPER]. */
data class LibraryColor(val name: String, val value: String)

/** A color the user made, kept in the settings and shared by every config. */
@Serializable
data class CustomColor(val name: String, val value: String)

const val MAX_CUSTOM_COLORS = 64

/**
 * The built-in colors, after Minipad Next's color library. Whatever has a color of its own to pick takes it from here,
 * or from the colors the user made: the theme, a page, a card, a text, a switch or a bar.
 */
object ColorLibrary {
    /** The wallpaper's color on Android 12 and later, a Material purple before. */
    const val WALLPAPER = "wallpaper"

    /** Whether [value] is a color of the library, or one like them; an imported file may have anything for a color. */
    fun isColor(value: String): Boolean = value == WALLPAPER || Accent.parse(value) != null

    private fun gradient(vararg stops: String) = "linear-gradient(135deg, ${stops.joinToString(", ")})"

    /** Strong colors for texts, switches and bars, then pale and dark ones for cards and pages. */
    val SOLIDS = listOf(
        LibraryColor("白色", "#ffffff"),
        LibraryColor("灰色", "#8a8f98"),
        LibraryColor("黑色", "#000000"),
        LibraryColor("红色", "#e5484d"),
        LibraryColor("橙色", "#d9822b"),
        LibraryColor("黄色", "#c99a06"),
        LibraryColor("绿色", "#16a34a"),
        LibraryColor("青色", "#00a3bf"),
        LibraryColor("蓝色", "#3b82f6"),
        LibraryColor("靛蓝", "#3e63dd"),
        LibraryColor("紫色", "#8b5cf6"),
        LibraryColor("粉色", "#ec4899"),
        LibraryColor("浅灰", "#f2f2f7"),
        LibraryColor("米白", "#fff8e7"),
        LibraryColor("浅黄", "#fbe9a6"),
        LibraryColor("浅绿", "#e6f4ea"),
        LibraryColor("浅蓝", "#e8f0fe"),
        LibraryColor("浅粉", "#fce8f0"),
        LibraryColor("深灰", "#1c1c1e"),
        LibraryColor("藏青", "#1f2a44"),
        LibraryColor("夜空", "#0e1024"),
    )

    val GRADIENTS = listOf(
        LibraryColor("星空", gradient("#4f6bef", "#7b4fe0", "#b34fd8")),
        LibraryColor("梦境", gradient("#4facfe", "#a18cd1", "#fbc2eb")),
        LibraryColor("蓝紫", gradient("#5fb4ff", "#d66cf0")),
        LibraryColor("霓虹", gradient("#29d9f5", "#e83cf4")),
        LibraryColor("星云", gradient("#3a1c71", "#d76d77", "#ffaf7b")),
        LibraryColor("极光", gradient("#38d6c4", "#4a7cf0")),
        LibraryColor("樱花", gradient("#fbc2eb", "#a6c1ee")),
    )

    val RAINBOWS = listOf(
        LibraryColor("彩虹", gradient("#ff5f6d", "#ffa94d", "#f5d142", "#51cf66", "#4dabf7", "#9775fa")),
        LibraryColor("极光彩虹", gradient("#43e97b", "#38f9d7", "#4facfe", "#a18cd1")),
        LibraryColor("柔光彩虹", gradient("#ffb3ba", "#ffdfba", "#fff5ba", "#baffc9", "#bae1ff", "#d7baff")),
        LibraryColor("棉花糖", gradient("#ffd1ff", "#c8b6ff", "#b8e0ff")),
    )

    /** Metal, pearl, iridescent and crystal looks: several stops with places imitate the shine. */
    val MATERIALS = listOf(
        LibraryColor(
            "镭射",
            gradient("#ff9a9e 0%", "#fad0c4 20%", "#a1c4fd 40%", "#c2e9fb 60%", "#d4fc79 80%", "#fbc2eb 100%"),
        ),
        LibraryColor("极光膜", gradient("#00c9ff 0%", "#92fe9d 30%", "#f9f586 50%", "#fd8bd9 72%", "#a18cd1 100%")),
        LibraryColor("欧泊", gradient("#a8edea 0%", "#fed6e3 30%", "#d4c4fb 55%", "#c2f0e0 78%", "#fbe3c4 100%")),
        LibraryColor("珠光紫", gradient("#c9b6e4 0%", "#f3ecff 30%", "#b9a3dc 50%", "#efe6ff 72%", "#a991cf 100%")),
        LibraryColor("紫水晶", gradient("#3c1053 0%", "#9d50bb 30%", "#6e48aa 50%", "#c39be6 72%", "#3c1053 100%")),
        LibraryColor("紫金", gradient("#4b1d6e 0%", "#8a4fc0 28%", "#d9b64a 50%", "#fff0b3 62%", "#6a2c91 100%")),
        LibraryColor("银色", gradient("#8e9eab 0%", "#eef2f3 30%", "#9ba7b0 50%", "#f5f7f8 72%", "#7f8c96 100%")),
        LibraryColor("金色", gradient("#a8741a 0%", "#f6dc8a 30%", "#c08a2a 50%", "#fff0b3 72%", "#9a6b16 100%")),
        LibraryColor("玫瑰金", gradient("#b76e79 0%", "#f6cfcf 30%", "#c4878d 50%", "#fde4e1 72%", "#a65e6a 100%")),
        LibraryColor("翡翠", gradient("#0b5e3b 0%", "#4fd1a1 30%", "#138a5a 50%", "#8ee8c4 72%", "#0a4d31 100%")),
    )

    val DEFAULT = GRADIENTS.first().value

    /** The color that stands for a look preset of earlier versions. */
    fun legacy(preset: ThemePreset): String = when (preset) {
        ThemePreset.STARRY -> DEFAULT
        ThemePreset.MATERIAL -> WALLPAPER
        ThemePreset.PAPER -> "#3e63dd"
        ThemePreset.CLASSIC -> "#d9822b"
    }
}

/** What a background picture is like: how light it is, and its most colorful color (0xRRGGBB) if it has one. */
data class PictureLook(val luminance: Double, val accent: Int?) {
    /** Whether white text reads better on it than dark text. */
    val isDark: Boolean get() = luminance < DARK_CONTENT_LUMINANCE
}

/**
 * Looks at a small copy of a picture, as ARGB [pixels]: their mean luminance, and the average of the pixels in the
 * most colorful hue that covers a fair part of it (at least 5%). Grey pictures have no accent.
 */
fun pictureLook(pixels: IntArray): PictureLook {
    if (pixels.isEmpty()) return PictureLook(0.5, null)
    val hues = 12
    val counts = IntArray(hues)
    val scores = DoubleArray(hues)
    val sums = Array(hues) { LongArray(3) }
    var light = 0.0
    for (pixel in pixels) {
        val color = pixel and 0xFFFFFF
        light += luminance(color)
        val r = (color shr 16 and 0xFF) / 255.0
        val g = (color shr 8 and 0xFF) / 255.0
        val b = (color and 0xFF) / 255.0
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val chroma = high - low
        val saturation = if (high == 0.0) 0.0 else chroma / high
        if (saturation < 0.3 || high < 0.25) continue
        val hue = when (high) {
            r -> ((g - b) / chroma).mod(6.0)
            g -> (b - r) / chroma + 2
            else -> (r - g) / chroma + 4
        } * 60
        val bin = (hue / (360.0 / hues)).toInt().coerceIn(0, hues - 1)
        counts[bin]++
        scores[bin] += saturation * high
        sums[bin][0] += (color shr 16 and 0xFF).toLong()
        sums[bin][1] += (color shr 8 and 0xFF).toLong()
        sums[bin][2] += (color and 0xFF).toLong()
    }
    val best = (0 until hues).filter { counts[it] >= pixels.size * 0.05 }.maxByOrNull { scores[it] }
    val accent = best?.let { bin ->
        val n = counts[bin]
        ((sums[bin][0] / n).toInt() shl 16) or ((sums[bin][1] / n).toInt() shl 8) or (sums[bin][2] / n).toInt()
    }
    return PictureLook(light / pixels.size, accent)
}
