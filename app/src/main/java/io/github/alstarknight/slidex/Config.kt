package io.github.alstarknight.slidex

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Everything the panel shows: pages of cards. Stored as JSON and used for import/export. */
@Serializable
data class PanelConfig(
    val version: Int = 1,
    val pages: List<Page> = listOf(Page()),
    /** The background picture of every page that has none of its own, with its fit and see-through cards. */
    val panelStyle: PageStyle = PageStyle(),
)

@Serializable
data class Page(
    val cards: List<Card> = emptyList(),
    val style: PageStyle = PageStyle(),
    /** Apps in which the panel opens on this page instead of the first one, like the original app's 情景模式. */
    val sceneApps: Set<String> = emptySet(),
)

/** How one page looks; every page can have its own. */
@Serializable
data class PageStyle(
    /** Look preset of earlier versions; read as its color by [ownAccent], never written any more. */
    val preset: ThemePreset? = null,
    /** This page's color from the color library, as [Accent] writes it, or null to follow the settings. */
    val accent: String? = null,
    /** LIGHT or DARK, or null to follow the settings. */
    val darkMode: DarkMode? = null,
    /** Picture behind the page: a file name under `files/backgrounds`, or null for the theme color. */
    val background: String? = null,
    val backgroundFit: BackgroundFit = BackgroundFit.CROP,
    /** How see-through the page's background is, in percent; 0 is opaque. */
    val backgroundTransparency: Int = 0,
    /** How see-through the cards are, in percent. */
    val cardTransparency: Int = 0,
)

/** How a background picture fills the page. It stays put while the cards scroll, so a long page never stretches it. */
@Serializable
enum class BackgroundFit {
    /** Fills the page, cutting off what does not fit, evenly from both sides. */
    CROP,

    /** As wide as the page, from the top; the theme color fills the rest when the picture is shorter. */
    FILL_WIDTH,

    /** Stretched to the page's size. */
    STRETCH,
}

val TRANSPARENCY_RANGE = 0..100

/** The page's own color, also when it comes from a look preset of an earlier version. */
val PageStyle.ownAccent: String? get() = accent ?: preset?.let(ColorLibrary::legacy)

/** How see-through cards start out over a picture set for the whole panel, in percent. */
const val PICTURE_CARD_TRANSPARENCY = 35

/**
 * Look presets of earlier versions, after the interface styles of Minipad Next. The color library took their place;
 * they stay so older settings and configs still read, see [ColorLibrary.legacy].
 */
@Serializable
enum class ThemePreset {
    /** Blue-purple gradients; "dreamy" when light, a starry night when dark. */
    STARRY,

    /** Material You: wallpaper colors on Android 12+, the Material baseline before that. */
    MATERIAL,

    /** Quiet paper look with thin borders and one blue accent. */
    PAPER,

    /** Warm cream and orange. */
    CLASSIC,
}

@Serializable
enum class DarkMode { SYSTEM, LIGHT, DARK }

@Serializable
sealed interface Card {
    val id: String
    val title: String

    /** Whether the title is shown above the card's content; it always is while the page is edited. */
    val showTitle: Boolean

    /** The card's width and its own look, over the panel's. */
    val style: CardStyle
}

/** One card's width and own look; each null follows the look all cards share. */
@Serializable
data class CardStyle(
    val width: CardWidth = CardWidth.FULL,
    val cornerRadiusDp: Int? = null,
    /** Color of the card. This and the other colors are from the color library, as [Accent] writes them. */
    val color: String? = null,
    val titleColor: String? = null,
    /** Color of the texts under the title; for a text card that is [TextCard.color], and a widget draws its own. */
    val textColor: String? = null,
    /** Space between the card's edges and its content in dp, across; up and down it is two thirds of that. */
    val paddingDp: Int? = null,
    /** Size of the names under the icons in sp. */
    val labelSizeSp: Int? = null,
    val switchOnColor: String? = null,
    val switchOffColor: String? = null,
    /** Color of the battery card's bar, and of the bar while the battery is low. */
    val batteryColor: String? = null,
    val batteryLowColor: String? = null,
)

/** How much of a row a card takes, in [ROW_UNITS]; narrower cards share a row with the cards after them. */
@Serializable
enum class CardWidth(val units: Int) { FULL(6), HALF(3), THIRD(2) }

/** Units in a row of cards. */
const val ROW_UNITS = 6

/**
 * [cards] in the rows they are shown in: each row takes the next cards while their [units], which are those of their
 * widths unless they are shown wider, add up to a row.
 */
fun cardRows(cards: List<Card>, units: (Card) -> Int = { it.style.width.units }): List<List<Card>> {
    val rows = mutableListOf<MutableList<Card>>()
    var used = ROW_UNITS
    for (card in cards) {
        if (used + units(card) > ROW_UNITS) {
            rows += mutableListOf<Card>()
            used = 0
        }
        rows.last() += card
        used += units(card)
    }
    return rows
}

/** A titled grid of icons (apps, links, shortcuts), like the original app's cards. */
@Serializable
@SerialName("grid")
data class GridCard(
    override val id: String,
    override val title: String,
    val items: List<Item> = emptyList(),
    /** Icons per row. */
    val columns: Int = DEFAULT_COLUMNS,
    override val showTitle: Boolean = true,
    /** Whether the names are shown under the icons. */
    val showLabels: Boolean = true,
    /** Space between rows of icons in dp. */
    val rowGapDp: Int = DEFAULT_ROW_GAP,
    /**
     * Space between icons side by side in dp, the icons growing or shrinking to fill the rest of the width; null
     * gives them the size set for all cards, or else one for the number of [columns].
     */
    val columnGapDp: Int? = null,
    override val style: CardStyle = CardStyle(),
) : Card

const val DEFAULT_COLUMNS = 4
val COLUMN_RANGE = 1..6
const val DEFAULT_ROW_GAP = 16
val ROW_GAP_RANGE = 0..40
val COLUMN_GAP_RANGE = 0..64

@Serializable
@SerialName("note")
data class NoteCard(
    override val id: String,
    override val title: String,
    val text: String = "",
    val heightDp: Int = AUTO_HEIGHT,
    override val showTitle: Boolean = true,
    override val style: CardStyle = CardStyle(),
) : Card

/** Text shown as it is, like the original app's text module: a heading, a motto, a reminder. */
@Serializable
@SerialName("text")
data class TextCard(
    override val id: String,
    override val title: String,
    val text: String = "",
    /** Font size in sp. */
    val textSize: Int = DEFAULT_TEXT_SIZE,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val centered: Boolean = false,
    /** Color of the text from the color library, as [Accent] writes it, or null for the theme's text color. */
    val color: String? = null,
    /** Whether the text sits on a card like the others, or straight on the page. */
    val cardBackground: Boolean = false,
    val heightDp: Int = AUTO_HEIGHT,
    override val style: CardStyle = CardStyle(),
) : Card {
    /** Only the text is shown; the title just names the card in edit mode. */
    override val showTitle: Boolean get() = false
}

const val DEFAULT_TEXT_SIZE = 18
val TEXT_SIZE_RANGE = 10..48

/** A sentence from the Hitokoto service (hitokoto.cn), like the original app's 一言 card; a tap shows another. */
@Serializable
@SerialName("hitokoto")
data class HitokotoCard(
    override val id: String,
    override val title: String,
    override val showTitle: Boolean = true,
    override val style: CardStyle = CardStyle(),
) : Card

/** Height of text and note cards: [AUTO_HEIGHT] fits the content, anything else is a fixed height in dp. */
const val AUTO_HEIGHT = 0
val CARD_HEIGHT_RANGE = AUTO_HEIGHT..480

/** Live system information or controls: battery, brightness, volume, memory and storage. */
@Serializable
@SerialName("system")
data class SystemCard(
    override val id: String,
    override val title: String,
    val kind: SystemKind,
    override val showTitle: Boolean = true,
    override val style: CardStyle = CardStyle(),
) : Card

@Serializable
enum class SystemKind { BATTERY, BRIGHTNESS, VOLUME, STORAGE }

/** Apps taken from the usage history: the most recently used or the most used ones. */
@Serializable
@SerialName("usage")
data class UsageCard(
    override val id: String,
    override val title: String,
    val kind: UsageKind,
    val columns: Int = DEFAULT_COLUMNS,
    /** How many rows of apps are shown at most. */
    val rows: Int = DEFAULT_USAGE_ROWS,
    override val showTitle: Boolean = true,
    val showLabels: Boolean = true,
    val rowGapDp: Int = DEFAULT_ROW_GAP,
    val columnGapDp: Int? = null,
    override val style: CardStyle = CardStyle(),
) : Card

const val DEFAULT_USAGE_ROWS = 2
val USAGE_ROW_RANGE = 1..6

@Serializable
enum class UsageKind { RECENT, FREQUENT }

/** How long each app was on screen today, the longest first. */
@Serializable
@SerialName("screentime")
data class ScreenTimeCard(
    override val id: String,
    override val title: String,
    override val showTitle: Boolean = true,
    override val style: CardStyle = CardStyle(),
) : Card

/** Another app's home-screen widget, hosted in the panel under the system-assigned [widgetId]. */
@Serializable
@SerialName("widget")
data class WidgetCard(
    override val id: String,
    override val title: String,
    val widgetId: Int,
    val heightDp: Int = DEFAULT_WIDGET_HEIGHT,
    override val showTitle: Boolean = true,
    override val style: CardStyle = CardStyle(),
) : Card

const val DEFAULT_WIDGET_HEIGHT = 180
val WIDGET_HEIGHT_RANGE = 60..480
const val WIDGET_HEIGHT_STEP = 20

@Serializable
sealed interface Item {
    val label: String
}

@Serializable
@SerialName("app")
data class AppItem(override val label: String, val packageName: String, val activityName: String) : Item

/** A web address, an app scheme such as `alipays://…`, or an `intent:` URI. */
@Serializable
@SerialName("link")
data class LinkItem(override val label: String, val uri: String) : Item

@Serializable
@SerialName("action")
data class ActionItem(override val label: String, val action: Action) : Item

/** What the item opens or does, whatever it is called. */
val Item.target: Any
    get() = when (this) {
        is AppItem -> packageName to activityName
        is LinkItem -> uri
        is ActionItem -> action
    }

@Serializable
enum class Action {
    NOTIFICATIONS,
    QUICK_SETTINGS,
    RECENTS,
    HOME,
    BACK,
    LOCK_SCREEN,
    SCREENSHOT,
    SPLIT_SCREEN,
    PLAY_PAUSE,
    NEXT_TRACK,
    PREVIOUS_TRACK,
    VOLUME_UP,
    VOLUME_DOWN,
    FLASHLIGHT,
    VOICE_ASSISTANT,
    WIFI,
    BLUETOOTH,
    MOBILE_DATA,
    HOTSPOT,
    LOCATION,
    NFC,
    AIRPLANE_MODE,
    AUTO_ROTATE,
    FORCE_LANDSCAPE,
    FORCE_PORTRAIT,
    AUTO_BRIGHTNESS,
    KEEP_SCREEN_ON,
    EYE_CARE,
    SILENT,
    VIBRATE,
    POWER_MENU,
    APP_DRAWER,
    CAMERA,
    GALLERY,
    DIALER,
    SETTINGS,
}

/** The four ways out of the floating icon; its long press shows a shortcut in each. */
@Serializable
enum class Direction { UP, DOWN, LEFT, RIGHT }

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
    classDiscriminator = "type"
}

fun PanelConfig.toJson(): String = json.encodeToString(this)

/** Parses a config file; throws [IllegalArgumentException] (incl. SerializationException) when it is not valid. */
fun parseConfig(text: String): PanelConfig {
    val config = json.decodeFromString<PanelConfig>(text)
    return if (config.pages.isEmpty()) config.copy(pages = listOf(Page())) else config
}
