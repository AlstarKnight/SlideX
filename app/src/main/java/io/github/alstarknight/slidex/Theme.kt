package io.github.alstarknight.slidex

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

/** Corner radius of the cards unless one is set in the settings. */
const val DEFAULT_CARD_RADIUS_DP = 20

/** What the panel's look adds on top of the Material color scheme and shapes. */
@Immutable
data class ThemeExtras(
    val dark: Boolean,
    /** The color as written in the color library, so a card with a color of its own can keep it. */
    val accent: String,
    /** The color to paint with: its gradient, or its one color. */
    val accentBrush: Brush,
    /** Icons and text on [accentBrush]: dark on a pale color, white otherwise. */
    val onAccent: Color,
    /** [accentBrush] for bars, with pale or dark colors made to stand out from the track. */
    val barBrush: Brush,
    /** Gradient for the app title, or null for the plain text color. */
    val titleBrush: Brush?,
)

val LocalThemeExtras = staticCompositionLocalOf {
    ThemeExtras(
        dark = false,
        accent = ColorLibrary.DEFAULT,
        accentBrush = SolidColor(Color(0xFF4F6BEF)),
        onAccent = Color.White,
        barBrush = SolidColor(Color(0xFF4F6BEF)),
        titleBrush = null,
    )
}

/**
 * Fine-tuning of the panel's look on top of the theme, set in the settings. Colors are from the color library, as
 * [Accent] writes them; null follows the theme.
 */
@Serializable
@Immutable
data class Appearance(
    /** Corner radius of the cards in dp, or null for the theme's. */
    val cardRadiusDp: Int? = null,
    /** Space between cards in dp. */
    val cardGapDp: Int = 12,
    /** Space between the panel's edges and the cards in dp. */
    val panelPaddingDp: Int = 12,
    /** Space between a card's edges and its content in dp, across; up and down it is two thirds of that. */
    val cardPaddingDp: Int = 12,
    /** Size of the icons in dp, or null to go by how many are in a row. */
    val iconSizeDp: Int? = null,
    /** Size of the names under icons in sp. */
    val labelSizeSp: Int = 12,
    /** Color of pages without a picture. */
    val backgroundColor: String? = null,
    val switchOnColor: String? = null,
    val switchOffColor: String? = null,
    /** Whether a page with a background picture takes the picture's most colorful color as its color. */
    val accentFromPicture: Boolean = false,
)

val CARD_RADIUS_RANGE = 0..32
val CARD_GAP_RANGE = 0..32
val PANEL_PADDING_RANGE = 0..32
val CARD_PADDING_RANGE = 4..24
val ICON_SIZE_RANGE = 24..72
val LABEL_SIZE_RANGE = 9..16

val LocalAppearance = staticCompositionLocalOf { Appearance() }

/**
 * The color [value] of the library, picked for one thing such as a card or a text; null when it has none of its own, or
 * one from an imported file that is no color.
 */
@Composable
fun libraryColor(value: String?): Accent? {
    val context = LocalContext.current
    val dark = LocalThemeExtras.current.dark
    return remember(value, dark) { value?.takeIf(ColorLibrary::isColor)?.let { resolveAccent(context, it, dark) } }
}

/** What to paint [libraryColor] with. */
@Composable
fun libraryBrush(value: String?): Brush? {
    val color = libraryColor(value)
    return remember(color) { color?.brush() }
}

/** The [content] with all its texts in this [color], small grey ones too. Without one they stay as they are. */
@Composable
fun TextsIn(color: Accent?, content: @Composable () -> Unit) {
    if (color == null) return content()
    val typography = MaterialTheme.typography
    val colored = remember(color, typography) {
        // Only a gradient holds against the color a text asks for, such as grey, so a single color is made one.
        val brush = (if (color.isGradient) color else Accent(color.colors + color.colors)).brush()
        typography.copy(
            headlineMedium = typography.headlineMedium.copy(brush = brush),
            titleMedium = typography.titleMedium.copy(brush = brush),
            bodyLarge = typography.bodyLarge.copy(brush = brush),
            bodyMedium = typography.bodyMedium.copy(brush = brush),
            bodySmall = typography.bodySmall.copy(brush = brush),
            labelMedium = typography.labelMedium.copy(brush = brush),
        )
    }
    MaterialTheme(typography = colored, content = content)
}

/** The look inside a card with its own [style]: its padding, names and switches, else these. */
fun Appearance.forCard(style: CardStyle): Appearance = copy(
    cardPaddingDp = style.paddingDp?.coerceIn(CARD_PADDING_RANGE) ?: cardPaddingDp,
    labelSizeSp = style.labelSizeSp?.coerceIn(LABEL_SIZE_RANGE) ?: labelSizeSp,
    switchOnColor = style.switchOnColor?.takeIf(ColorLibrary::isColor) ?: switchOnColor,
    switchOffColor = style.switchOffColor?.takeIf(ColorLibrary::isColor) ?: switchOffColor,
)

/** Dark or white text, whichever reads better on [background], picked for a page, a card or a switch. */
fun contentColorOn(background: Accent): Color = when {
    background.isGradient -> contentOnAccent(background)
    luminance(background.colors[0]) > 0.5 -> Color(0xFF1D1B20)
    else -> Color.White
}

// Material 3 1.5 draws outlined buttons and unselected filter chips in grey (1.3 did not): an on-surface-variant
// label and an outline-variant edge. These keep the look SlideX had before: a primary label and the stronger outline.
@Composable
fun outlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    contentColor = MaterialTheme.colorScheme.primary,
    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
)

@Composable
fun outlinedButtonBorder(enabled: Boolean = true) =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.12f))

@Composable
fun filterChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outline,
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var accent by remember { mutableStateOf(prefs.accent) }
    var mode by remember { mutableStateOf(prefs.darkMode) }
    var appearance by remember { mutableStateOf(prefs.appearance) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            accent = prefs.accent
            mode = prefs.darkMode
            appearance = prefs.appearance
        }
        prefs.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    CompositionLocalProvider(LocalAppearance provides appearance) {
        AccentTheme(accent, mode.isDark(), content = content)
    }
}

/**
 * The minimal light or dark theme with [accent], a color of the color library, laid over it; pages and cards with a
 * look of their own use it too. [on] is the color it is laid on if that is not one of the theme's greys.
 */
@Composable
fun AccentTheme(accent: String, dark: Boolean, on: Accent? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val color = remember(accent, dark) { resolveAccent(context, accent, dark) }
    val colors = remember(color, dark, on) { minimalColorScheme(color, dark, on) }
    val brush = remember(color) { color.brush() }
    val readableBrush = remember(color, colors) {
        val readable = color.readable(dark)
        if (on == null || readable.readsOn(on, 3.0)) readable.brush() else SolidColor(colors.onSurface)
    }
    val extras = ThemeExtras(
        dark = dark,
        accent = accent,
        accentBrush = brush,
        onAccent = contentOnAccent(color),
        barBrush = readableBrush,
        titleBrush = readableBrush.takeIf { color.isGradient },
    )
    val cardRadius = (LocalAppearance.current.cardRadiusDp ?: DEFAULT_CARD_RADIUS_DP).dp
    MaterialTheme(colorScheme = colors, shapes = Shapes(medium = RoundedCornerShape(cardRadius))) {
        CompositionLocalProvider(LocalThemeExtras provides extras, content = content)
    }
}

/**
 * A page's own look over [base], the look chosen in the settings. A page with a background picture and no light or
 * dark of its own takes whichever reads on the picture, and with [Appearance.accentFromPicture] the picture's color.
 * Text and icons outside a card take the page's text color, since the page may be dark while the settings are light
 * or the other way round, or one that reads on the background color set in the settings; what has other colors there
 * goes in [OnColor] with [LocalPageColor], and a card in [OnCard].
 */
@Composable
fun PageTheme(style: PageStyle, base: ThemeExtras, content: @Composable () -> Unit) {
    val appearance = LocalAppearance.current
    val background = appearance.backgroundColor?.takeIf { style.background == null }
    val picture = style.background?.let { rememberPictureLook(it) }
    val dark = style.darkMode?.isDark() ?: picture?.isDark ?: base.dark
    val pictureAccent = picture?.accent?.takeIf { appearance.accentFromPicture }?.let { Accent.hex(it) }
    AccentTheme(style.ownAccent ?: pictureAccent ?: base.accent, dark) {
        val color = libraryColor(background)
        val text = color?.let(::contentColorOn) ?: MaterialTheme.colorScheme.onSurface
        val behind = (picture?.luminance ?: color?.luminance)?.let(::greyOf)
            ?: (if (dark) DARK_GREYS else LIGHT_GREYS).page
        CompositionLocalProvider(
            LocalContentColor provides text,
            LocalPageColor provides color,
            LocalBehindCards provides behind,
            content = content,
        )
    }
}

/** The background color set in the settings, behind what is on the page but not on a card. */
val LocalPageColor = staticCompositionLocalOf<Accent?> { null }

/** What is seen through a card that lets the page through: a grey (0xRRGGBB) as light as the page or its picture. */
private val LocalBehindCards = staticCompositionLocalOf { LIGHT_GREYS.page }

/** The theme on a [color] of the page's own: light or dark, whichever reads on it. Without one it stays. */
@Composable
fun OnColor(color: Accent?, content: @Composable () -> Unit) {
    if (color == null) {
        content()
    } else {
        AccentTheme(LocalThemeExtras.current.accent, dark = contentColorOn(color) == Color.White, on = color, content)
    }
}

/**
 * The theme on a card of this [color], or of the theme's own color without one: light or dark, whichever reads on it.
 * On a card that is see-through, only [opacity] times as opaque, that goes by what is seen of it and the page together.
 */
@Composable
fun OnCard(color: Accent?, opacity: Float, content: @Composable () -> Unit) {
    val theme = LocalThemeExtras.current
    val card = color ?: Accent(listOf((if (theme.dark) DARK_GREYS else LIGHT_GREYS).card))
    val seen = card.over(LocalBehindCards.current, opacity)
    val dark = isTextWhite(card, seen, white = if (color == null) theme.dark else contentColorOn(color) == Color.White)
    val colors = MaterialTheme.colorScheme
    when {
        color != null || dark != theme.dark -> AccentTheme(theme.accent, dark, on = seen, content)
        Accent(listOf(colors.onSurfaceVariant.toArgb() and 0xFFFFFF)).readsOn(seen, 4.5) -> content()
        // Only the small grey text changes, as it could not be read.
        else -> MaterialTheme(
            remember(colors) { colors.copy(onSurfaceVariant = colors.onSurface.copy(alpha = 0.8f)) },
            content = content,
        )
    }
}

@Composable
private fun DarkMode.isDark(): Boolean = when (this) {
    DarkMode.SYSTEM -> isSystemInDarkTheme()
    DarkMode.LIGHT -> false
    DarkMode.DARK -> true
}

/** Whether the panel is dark now, for what is drawn outside Compose: the edge strip and the floating icon. */
fun Prefs.isDark(context: Context): Boolean = when (darkMode) {
    DarkMode.SYSTEM ->
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    DarkMode.LIGHT -> false
    DarkMode.DARK -> true
}

/** The colors of [value], a color of the color library; [ColorLibrary.WALLPAPER] is the wallpaper's (Android 12+). */
fun resolveAccent(context: Context, value: String, dark: Boolean): Accent {
    if (value == ColorLibrary.WALLPAPER) {
        val color = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary.toArgb()
        } else if (dark) {
            WALLPAPER_FALLBACK_DARK
        } else {
            WALLPAPER_FALLBACK_LIGHT
        }
        return Accent(listOf(color and 0xFFFFFF))
    }
    return Accent.parse(value) ?: Accent.parse(ColorLibrary.DEFAULT)!!
}

// Minipad Next's Material purple, for phones without wallpaper colors.
private const val WALLPAPER_FALLBACK_LIGHT = 0x5452C2
private const val WALLPAPER_FALLBACK_DARK = 0xC3C0FF

/** A 0xRRGGBB color, fully opaque. */
fun opaque(rgb: Int): Color = Color(rgb or OPAQUE)

private const val OPAQUE = -0x1000000

/** Paints this color, or its gradient at its angle across whatever it fills. */
fun Accent.brush(): Brush {
    val paint = colors.map(::opaque)
    if (paint.size == 1) return SolidColor(paint[0])
    val stops = stops()
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val line = gradientLine(angle, size.width, size.height)
            return LinearGradientShader(Offset(line[0], line[1]), Offset(line[2], line[3]), paint, stops)
        }
    }
}

/** A thin progress bar in the page's color, or in [brush], such as the error color for a low battery. */
@Composable
fun AccentBar(progress: Float, modifier: Modifier = Modifier, brush: Brush? = null) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val bar = brush ?: LocalThemeExtras.current.barBrush
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val filled = size.width * progress.coerceIn(0f, 1f)
        if (filled > 0f) drawRoundRect(bar, size = Size(filled, size.height), cornerRadius = radius)
    }
}

private const val INK = 0x1C1C1F

/** Icons and text on [accent]: dark on a pale color, white otherwise. */
fun contentOnAccent(accent: Accent): Color = if (accent.prefersDarkContent) opaque(INK) else Color.White

/**
 * Light or dark greys, with the accent for what Material colors as primary. A pale or dark accent is made readable
 * there by [textColor]; the gradient itself is painted from [Accent.brush]. Laid [on] another color, the accent, small
 * text and outlines take the text color where they would not stand out.
 */
private fun minimalColorScheme(accent: Accent, dark: Boolean, on: Accent?): ColorScheme {
    val greys = if (dark) DARK_GREYS else LIGHT_GREYS
    val page = greys.page
    val card = greys.card
    val text = if (dark) 0xF2F2F4 else INK
    fun reads(color: Int, minContrast: Double) = on == null || Accent(listOf(color)).readsOn(on, minContrast)
    val accentText = accent.textColor(dark)
    val primary = if (reads(accentText, 3.0)) accentText else text
    val smallText = if (dark) 0xA3A3AB else 0x62626A
    val onSurfaceVariant = if (reads(smallText, 4.5)) opaque(smallText) else opaque(text).copy(alpha = 0.8f)
    val line = if (dark) 0x85858D else 0x76767E
    val outline = if (reads(line, 3.0)) opaque(line) else opaque(text).copy(alpha = 0.6f)
    val onPrimary = if (contrast(primary, 0xFFFFFF) >= contrast(primary, INK)) 0xFFFFFF else INK
    val container = mix(card, accentText, 0.18f)
    return if (dark) {
        darkColorScheme(
            primary = opaque(primary), onPrimary = opaque(onPrimary),
            primaryContainer = opaque(container), onPrimaryContainer = opaque(text),
            secondary = opaque(primary), onSecondary = opaque(onPrimary),
            secondaryContainer = opaque(container), onSecondaryContainer = opaque(text),
            tertiary = opaque(primary), onTertiary = opaque(onPrimary),
            background = opaque(page), onBackground = opaque(text),
            surface = opaque(page), onSurface = opaque(text),
            surfaceVariant = opaque(greys.track), onSurfaceVariant = onSurfaceVariant,
            surfaceTint = opaque(primary),
            outline = outline, outlineVariant = opaque(0x303036),
            error = opaque(0xFF8A80), onError = opaque(0x5C0A05),
            surfaceContainerLowest = opaque(0x0A0A0B), surfaceContainerLow = opaque(0x141416),
            surfaceContainer = opaque(page), surfaceContainerHigh = opaque(0x18181B),
            surfaceContainerHighest = opaque(card),
        )
    } else {
        lightColorScheme(
            primary = opaque(primary), onPrimary = opaque(onPrimary),
            primaryContainer = opaque(container), onPrimaryContainer = opaque(text),
            secondary = opaque(primary), onSecondary = opaque(onPrimary),
            secondaryContainer = opaque(container), onSecondaryContainer = opaque(text),
            tertiary = opaque(primary), onTertiary = opaque(onPrimary),
            background = opaque(page), onBackground = opaque(text),
            surface = opaque(page), onSurface = opaque(text),
            surfaceVariant = opaque(greys.track), onSurfaceVariant = onSurfaceVariant,
            surfaceTint = opaque(primary),
            outline = outline, outlineVariant = opaque(0xE1E1E6),
            error = opaque(0xD93036), onError = opaque(0xFFFFFF),
            surfaceContainerLowest = opaque(0xFFFFFF), surfaceContainerLow = opaque(0xF9F9FA),
            surfaceContainer = opaque(page), surfaceContainerHigh = opaque(0xFFFFFF),
            surfaceContainerHighest = opaque(card),
        )
    }
}
