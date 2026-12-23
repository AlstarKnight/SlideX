package io.github.alstarknight.slidex

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt

/**
 * One card's own options, shown under it while it is edited in the panel: its width, its title, the names under its
 * icons and their spacing, its height, a text card's text style, and its own look.
 */
@Composable
fun CardStyleControls(card: Card, store: ConfigStore) {
    fun updateStyle(transform: (CardStyle) -> CardStyle) = store.update { it.setCardStyle(card.id, transform) }
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        ChoiceRow(
            stringResource(R.string.card_width),
            listOf(
                CardWidth.FULL to R.string.card_width_full,
                CardWidth.HALF to R.string.card_width_half,
                CardWidth.THIRD to R.string.card_width_third,
            ),
            card.style.width,
        ) { width -> updateStyle { it.copy(width = width) } }
        Hint(stringResource(R.string.card_width_hint))
        // A text card never shows its title.
        if (card !is TextCard) {
            SwitchRow(stringResource(R.string.card_show_title), card.showTitle) { show ->
                store.update { it.setShowTitle(card.id, show) }
            }
        }
        val showLabels = when (card) {
            is GridCard -> card.showLabels
            is UsageCard -> card.showLabels
            else -> null
        }
        if (showLabels != null) {
            SwitchRow(stringResource(R.string.card_show_labels), showLabels) { show ->
                store.update { it.setShowLabels(card.id, show) }
            }
        }
        val gaps = when (card) {
            is GridCard -> card.columnGapDp to card.rowGapDp
            is UsageCard -> card.columnGapDp to card.rowGapDp
            else -> null
        }
        if (gaps != null) {
            val (columnGap, rowGap) = gaps
            // The slider's first stop, left of 0, is "auto".
            val auto = stringResource(R.string.column_gap_auto)
            SliderRow(
                stringResource(R.string.card_column_gap),
                "dp",
                columnGap ?: AUTO_COLUMN_GAP_STOP,
                AUTO_COLUMN_GAP_STOP..COLUMN_GAP_RANGE.last,
                step = GAP_STEP,
                valueText = { if (it < 0) auto else "${it}dp" },
            ) { dp -> store.update { it.setColumnGap(card.id, dp.takeIf { gap -> gap >= 0 }) } }
            SliderRow(stringResource(R.string.card_row_gap), "dp", rowGap, ROW_GAP_RANGE, step = GAP_STEP) { dp ->
                store.update { it.setRowGap(card.id, dp) }
            }
            Hint(stringResource(R.string.card_gap_hint))
        }
        val height = when (card) {
            is TextCard -> card.heightDp
            is NoteCard -> card.heightDp
            is WidgetCard -> card.heightDp
            else -> null
        }
        if (height != null) {
            val widget = card is WidgetCard
            val auto = stringResource(R.string.height_auto)
            SliderRow(
                stringResource(R.string.card_height),
                "dp",
                height,
                if (widget) WIDGET_HEIGHT_RANGE else CARD_HEIGHT_RANGE,
                step = if (widget) WIDGET_HEIGHT_STEP else CARD_HEIGHT_STEP,
                valueText = { if (it == AUTO_HEIGHT) auto else "${it}dp" },
            ) { dp -> store.update { it.setCardHeight(card.id, dp) } }
        }
        if (card is TextCard) TextStyleRows(card, store)
        HorizontalDivider()
        CardLookRows(card) { transform -> updateStyle(transform) }
    }
}

/**
 * The card's own corners, padding and color, and the size of its icons' names and color of its switches; each
 * option's "default" follows the look all cards share, set in the settings.
 */
@Composable
private fun CardLookRows(card: Card, update: ((CardStyle) -> CardStyle) -> Unit) {
    val style = card.style
    val default = R.string.style_default
    Text(stringResource(R.string.card_look), style = MaterialTheme.typography.titleSmall)
    // A text card straight on the page has no corners or color of its own.
    val onCard = card !is TextCard || card.cardBackground
    if (onCard) {
        DefaultSliderRow(
            stringResource(R.string.setting_card_radius),
            "dp",
            style.cornerRadiusDp,
            CARD_RADIUS_RANGE,
        ) { value -> update { it.copy(cornerRadiusDp = value) } }
    }
    DefaultSliderRow(
        stringResource(R.string.setting_card_padding),
        "dp",
        style.paddingDp,
        CARD_PADDING_RANGE,
    ) { value -> update { it.copy(paddingDp = value) } }
    if (onCard) {
        ColorChoice(stringResource(R.string.card_color), style.color, followLabel = default) { color ->
            update { it.copy(color = color) }
        }
    }
    val showsLabels = when (card) {
        is GridCard -> card.showLabels
        is UsageCard -> card.showLabels
        else -> false
    }
    if (showsLabels) {
        DefaultSliderRow(
            stringResource(R.string.setting_label_size),
            "sp",
            style.labelSizeSp,
            LABEL_SIZE_RANGE,
        ) { value -> update { it.copy(labelSizeSp = value) } }
    }
    if (card is GridCard && card.items.any { it is ActionItem && it.action in SWITCH_ACTIONS }) {
        ColorChoice(
            stringResource(R.string.setting_switch_on_color),
            style.switchOnColor,
            followLabel = default,
        ) { color -> update { it.copy(switchOnColor = color) } }
        ColorChoice(
            stringResource(R.string.setting_switch_off_color),
            style.switchOffColor,
            followLabel = default,
        ) { color -> update { it.copy(switchOffColor = color) } }
    }
    if (card is SystemCard && card.kind == SystemKind.BATTERY) {
        // The strong colors first: the bar is thin.
        val swatches = SWATCHES.reversed()
        ColorChoice(stringResource(R.string.battery_color), style.batteryColor, swatches = swatches) { color ->
            update { it.copy(batteryColor = color) }
        }
        ColorChoice(
            stringResource(R.string.battery_low_color, LOW_BATTERY_PERCENT),
            style.batteryLowColor,
            swatches = swatches,
        ) { color -> update { it.copy(batteryLowColor = color) } }
    }
    Hint(stringResource(R.string.card_look_hint))
}

/** A [SliderRow] over [range] with one more stop before it, [defaultLabel], which stands for null. */
@Composable
fun DefaultSliderRow(
    title: String,
    unit: String,
    value: Int?,
    range: IntRange,
    @StringRes defaultLabel: Int = R.string.style_default,
    onChange: (Int?) -> Unit,
) {
    val default = stringResource(defaultLabel)
    val stop = range.first - 1
    SliderRow(title, unit, value ?: stop, stop..range.last, valueText = { if (it == stop) default else "$it$unit" }) {
        onChange(it.takeIf { picked -> picked != stop })
    }
}

private const val CARD_HEIGHT_STEP = 8
private const val GAP_STEP = 4
private const val AUTO_COLUMN_GAP_STOP = -GAP_STEP

@Composable
private fun TextStyleRows(card: TextCard, store: ConfigStore) {
    fun update(transform: (TextCard) -> TextCard) = store.update { it.updateTextCard(card.id, transform) }
    SliderRow(stringResource(R.string.text_size), "sp", card.textSize, TEXT_SIZE_RANGE) { size ->
        update { it.copy(textSize = size) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = card.bold,
            onClick = { update { it.copy(bold = !it.bold) } },
            label = { Text(stringResource(R.string.text_bold)) },
            border = filterChipBorder(card.bold),
        )
        FilterChip(
            selected = card.italic,
            onClick = { update { it.copy(italic = !it.italic) } },
            label = { Text(stringResource(R.string.text_italic)) },
            border = filterChipBorder(card.italic),
        )
        FilterChip(
            selected = card.centered,
            onClick = { update { it.copy(centered = !it.centered) } },
            label = { Text(stringResource(R.string.text_centered)) },
            border = filterChipBorder(card.centered),
        )
    }
    SwitchRow(stringResource(R.string.text_card_background), card.cardBackground) { on ->
        update { it.copy(cardBackground = on) }
    }
    Text(stringResource(R.string.text_color))
    FilterChip(
        selected = card.color == null,
        onClick = { update { it.copy(color = null) } },
        label = { Text(stringResource(R.string.text_color_theme)) },
        border = filterChipBorder(card.color == null),
    )
    TEXT_COLORS.chunked(5).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { color ->
                val chosen = color.equals(card.color, ignoreCase = true)
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(color.toColorInt()))
                        .border(
                            if (chosen) 3.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
                        .clickable { update { it.copy(color = color) } },
                )
            }
        }
    }
}

private val TEXT_COLORS = listOf(
    "#FFFFFF", "#9E9E9E", "#000000", "#F44336", "#FF9800",
    "#FFEB3B", "#4CAF50", "#2196F3", "#9C27B0", "#E91E63",
)

/**
 * The look of the panel page at [pageIndex], edited on the page itself, after the original app's page settings: its
 * own color and light or dark, a background picture, and how see-through the page and its cards are; below that, the
 * picture of every page without one of its own ([panelStyle]). [onEditAccent] opens the editor for a color of the
 * user's over the panel. [onPickBackground] leaves the panel for the system photo picker, which cannot show above it,
 * for this page's picture or, with true, the whole panel's.
 */
@Composable
fun PageStyleEditor(
    pageIndex: Int,
    style: PageStyle,
    panelStyle: PageStyle,
    store: ConfigStore,
    onEditAccent: (AccentEdit) -> Unit,
    onPickBackground: (panelWide: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    fun update(transform: (PageStyle) -> PageStyle) = store.update { it.setPageStyle(pageIndex, transform) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.page_style), style = MaterialTheme.typography.titleMedium)
            val ownTheme = style.ownAccent != null || style.darkMode != null
            SwitchRow(stringResource(R.string.page_own_theme), ownTheme) { on ->
                update { it.copy(accent = if (on) prefs.accent else null, preset = null, darkMode = null) }
            }
            if (ownTheme) {
                AccentPicker(style.ownAccent ?: prefs.accent, onEditAccent) { accent ->
                    update { it.copy(accent = accent, preset = null) }
                }
                ChoiceRow(
                    stringResource(R.string.setting_dark_mode),
                    listOf(
                        null to R.string.style_default,
                        DarkMode.LIGHT to R.string.dark_mode_light,
                        DarkMode.DARK to R.string.dark_mode_dark,
                    ),
                    style.darkMode,
                ) { mode -> update { it.copy(darkMode = mode) } }
            }
            Hint(stringResource(R.string.page_own_theme_hint))
            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onPickBackground(false) },
                    modifier = Modifier.weight(1f),
                    colors = outlinedButtonColors(),
                    border = outlinedButtonBorder(),
                ) {
                    val label = if (style.background == null) R.string.background_pick else R.string.background_change
                    Text(stringResource(label))
                }
                if (style.background != null) {
                    OutlinedButton(
                        onClick = {
                            update { it.copy(background = null) }
                            store.deleteUnused()
                        },
                        modifier = Modifier.weight(1f),
                        colors = outlinedButtonColors(),
                        border = outlinedButtonBorder(),
                    ) {
                        Text(stringResource(R.string.background_remove))
                    }
                }
            }
            if (style.background != null) {
                ChoiceRow(
                    stringResource(R.string.background_fit),
                    listOf(
                        BackgroundFit.CROP to R.string.fit_crop,
                        BackgroundFit.FILL_WIDTH to R.string.fit_fill_width,
                        BackgroundFit.STRETCH to R.string.fit_stretch,
                    ),
                    style.backgroundFit,
                ) { fit -> update { it.copy(backgroundFit = fit) } }
                Hint(stringResource(R.string.background_fit_hint))
            }
            // A page that shows the whole panel's picture is as see-through as set for that one, below.
            if (style.background != null || panelStyle.background == null) {
                SliderRow(
                    stringResource(R.string.background_transparency),
                    "%",
                    style.backgroundTransparency,
                    TRANSPARENCY_RANGE,
                ) { value -> update { it.copy(backgroundTransparency = value) } }
                SliderRow(
                    stringResource(R.string.card_transparency),
                    "%",
                    style.cardTransparency,
                    TRANSPARENCY_RANGE,
                ) { value -> update { it.copy(cardTransparency = value) } }
                Hint(stringResource(R.string.transparency_hint))
            }
            HorizontalDivider()
            PanelBackgroundEditor(panelStyle, store) { onPickBackground(true) }
        }
    }
}

/**
 * The picture behind every page that has none of its own: pick, change or remove it, how it fills a page, and how
 * see-through it and the cards over it are.
 */
@Composable
private fun PanelBackgroundEditor(style: PageStyle, store: ConfigStore, onPick: () -> Unit) {
    fun update(transform: (PageStyle) -> PageStyle) = store.update { it.setPanelStyle(transform) }
    Text(stringResource(R.string.panel_background), style = MaterialTheme.typography.titleSmall)
    Hint(stringResource(R.string.panel_background_hint))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onPick,
            modifier = Modifier.weight(1f),
            colors = outlinedButtonColors(),
            border = outlinedButtonBorder(),
        ) {
            Text(stringResource(if (style.background == null) R.string.background_pick else R.string.background_change))
        }
        if (style.background != null) {
            OutlinedButton(
                onClick = {
                    update { it.copy(background = null) }
                    store.deleteUnused()
                },
                modifier = Modifier.weight(1f),
                colors = outlinedButtonColors(),
                border = outlinedButtonBorder(),
            ) {
                Text(stringResource(R.string.background_remove))
            }
        }
    }
    if (style.background != null) {
        ChoiceRow(
            stringResource(R.string.background_fit),
            listOf(
                BackgroundFit.CROP to R.string.fit_crop,
                BackgroundFit.FILL_WIDTH to R.string.fit_fill_width,
                BackgroundFit.STRETCH to R.string.fit_stretch,
            ),
            style.backgroundFit,
        ) { fit -> update { it.copy(backgroundFit = fit) } }
        SliderRow(
            stringResource(R.string.background_transparency),
            "%",
            style.backgroundTransparency,
            TRANSPARENCY_RANGE,
        ) { value -> update { it.copy(backgroundTransparency = value) } }
        SliderRow(
            stringResource(R.string.card_transparency),
            "%",
            style.cardTransparency,
            TRANSPARENCY_RANGE,
        ) { value -> update { it.copy(cardTransparency = value) } }
    }
}

/**
 * The apps in which the panel opens on this page, like the original app's scenes (情景模式); [onPick] shows the app
 * list. Knowing the app in front needs the accessibility service.
 */
@Composable
fun SceneEditor(apps: Set<String>, onPick: () -> Unit) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.scene_title), style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPick)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.scene_apps), Modifier.weight(1f))
                Text(
                    if (apps.isEmpty()) {
                        stringResource(R.string.listed_apps_none)
                    } else {
                        stringResource(R.string.listed_apps_count, apps.size)
                    },
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Hint(stringResource(R.string.scene_hint))
            if (!ActionAccessibilityService.isEnabled(context)) Hint(stringResource(R.string.needs_accessibility_hint))
        }
    }
}
