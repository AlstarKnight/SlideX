package io.github.alstarknight.slidex

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** A page of a card's settings. */
enum class CardTab(@StringRes val label: Int) {
    ICONS(R.string.card_tab_icons),
    TEXT(R.string.card_tab_text),
    LAYOUT(R.string.card_tab_layout),
    COLORS(R.string.card_tab_colors),
}

/** The pages of a card's settings, which open on the first. */
private val Card.tabs: List<CardTab>
    get() = when (this) {
        is GridCard, is UsageCard -> listOf(CardTab.ICONS, CardTab.LAYOUT, CardTab.COLORS)
        is TextCard -> listOf(CardTab.TEXT, CardTab.LAYOUT, CardTab.COLORS)
        else -> listOf(CardTab.LAYOUT, CardTab.COLORS)
    }

/** Which card's settings are open at the bottom of the panel, what is shown of them, and how much they cover. */
@Stable
class CardSheetState {
    /** The card whose settings are open, by id. */
    var cardId by mutableStateOf<String?>(null)
        private set

    /** The same, but it stays after they are closed. */
    var lastCardId by mutableStateOf<String?>(null)
        private set
    var tab by mutableStateOf(CardTab.LAYOUT)

    /** Which of the card's colors is picked, by the name of what it is for; null is the first. */
    var colorTarget by mutableStateOf<String?>(null)
    var renaming by mutableStateOf(false)

    /** How far the sheet is out: 0 is below the panel, 1 is all the way. */
    val out = Animatable(0f)

    /** Its height above the navigation bar in pixels, the same for every card. */
    var height by mutableIntStateOf(0)

    /** How much of the pages it covers, in pixels; as soon as it starts to open, that is all it will cover. */
    val covers: Float get() = height * maxOf(out.value, out.targetValue)

    fun open(card: Card) {
        if (card.id == cardId) return
        cardId = card.id
        lastCardId = card.id
        tab = card.tabs.first()
        colorTarget = null
        renaming = false
    }

    fun close() {
        cardId = null
        renaming = false
    }

    /** Whether the icons or the text of [card] are edited in the card itself, as its first page is shown. */
    fun editsContent(card: Card): Boolean = card.id == cardId &&
        (card is GridCard && tab == CardTab.ICONS || card is TextCard && tab == CardTab.TEXT)
}

/** Goes on what holds the pages and the sheet of [state], which takes up to half of the height there is. */
@Composable
fun Modifier.holdsSheet(state: CardSheetState): Modifier {
    val bars = systemInsets()
    return layout { measurable, constraints ->
        val room = constraints.maxHeight - bars.getTop(this) - bars.getBottom(this)
        state.height = minOf(SHEET_HEIGHT.roundToPx(), room / 2)
        val content = measurable.measure(constraints)
        layout(content.width, content.height) { content.place(0, 0) }
    }
}

/** What the system covers at the edges, apart from the keyboard. */
@Composable
private fun systemInsets() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/**
 * The settings of [card] at the bottom of the panel. The pages above them can still be used. They are drawn in the
 * panel's own window, as it cannot open another one (see [PanelDialog]), and slide in and out with [open].
 * [onEditAccent] opens the editor for a color of the user's over the panel.
 */
@Composable
fun BoxScope.CardSheet(
    state: CardSheetState,
    card: Card?,
    open: Boolean,
    store: ConfigStore,
    onEditAccent: (AccentEdit) -> Unit,
) {
    LaunchedEffect(open) {
        if (open) {
            state.out.animateTo(1f, tween(OPEN_MS, easing = LinearOutSlowInEasing))
        } else {
            state.out.animateTo(0f, tween(CLOSE_MS, easing = FastOutLinearInEasing))
        }
    }
    // While they slide out, the settings are still those of the card there was.
    var last by remember { mutableStateOf<Card?>(null) }
    if (card != null) last = card
    val gone by remember { derivedStateOf { state.out.value == 0f } }
    val shown = last?.takeUnless { card == null && gone } ?: return

    val bars = systemInsets()
    val density = LocalDensity.current
    // While the card's name is typed, only its row is left above the keyboard.
    val keyboard = WindowInsets.imeAnimationTarget.getBottom(density)
    val height by animateIntAsState(
        if (state.renaming && keyboard > 0) {
            keyboard + with(density) { (TOP_PADDING + TITLE_HEIGHT).roundToPx() }
        } else {
            state.height + bars.getBottom(density)
        },
        tween(OPEN_MS, easing = LinearOutSlowInEasing),
    )
    Surface(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(with(density) { height.toDp() })
            .graphicsLayer { translationY = (1f - state.out.value) * size.height }
            .dropShadow(SHEET_SHAPE, Shadow(24.dp, offset = DpOffset(0.dp, (-6).dp), alpha = 0.16f))
            .nestedScroll(KeepSideways),
        shape = SHEET_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(top = TOP_PADDING),
        ) {
            key(shown.id) {
                SheetTitle(shown, state, store)
                Column(Modifier.padding(horizontal = SIDE_PADDING)) {
                    Row {
                        shown.tabs.forEach { tab -> SheetTab(tab, tab == state.tab, Modifier.weight(1f)) { state.tab = tab } }
                    }
                    HorizontalDivider()
                }
                // Every page starts at its top.
                key(state.tab) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(start = SIDE_PADDING, top = 4.dp, end = SIDE_PADDING, bottom = 16.dp),
                    ) {
                        ProvideTextStyle(LocalTextStyle.current.copy(fontSize = LABEL_SIZE)) {
                            when (state.tab) {
                                CardTab.ICONS -> IconOptions(shown, store)
                                CardTab.TEXT -> if (shown is TextCard) TextOptions(shown, store)
                                CardTab.LAYOUT -> LayoutOptions(shown, store)
                                CardTab.COLORS -> ColorOptions(shown, state, store, onEditAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val OPEN_MS = 220
private const val CLOSE_MS = 160
private val SHEET_HEIGHT = 358.dp
private val SHEET_SHAPE = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val TOP_PADDING = 4.dp
private val TITLE_HEIGHT = 48.dp
private val SIDE_PADDING = 16.dp
private val LABEL_SIZE = 15.sp

/** What a row of colors does not scroll sideways stays here, or it would pull the panel shut. */
private val KeepSideways = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        available.copy(y = 0f)
}

/** The card's name, which can be changed in place, and the buttons for that, to delete the card and to finish. */
@Composable
private fun SheetTitle(card: Card, state: CardSheetState, store: ConfigStore) {
    Row(
        Modifier
            .height(TITLE_HEIGHT)
            .padding(start = SIDE_PADDING, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.renaming) {
            val name = remember { TextFieldState(card.title) }
            val commit = {
                store.update { it.renameCard(card.id, name.text.trim().toString()) }
                state.renaming = false
            }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            val label = stringResource(R.string.card_rename)
            BasicTextField(
                name,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .semantics { contentDescription = label },
                textStyle = MaterialTheme.typography.titleMedium.copy(color = LocalContentColor.current),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { commit() },
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorator = { field ->
                    Box(
                        Modifier
                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) { field() }
                },
            )
            SmallIconButton(rememberVectorPainter(Icons.Default.Check), R.string.done, BUTTON_SIZE, onClick = commit)
        } else {
            Text(
                card.title,
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            SmallIconButton(rememberVectorPainter(Icons.Default.Edit), R.string.card_rename, BUTTON_SIZE) {
                state.renaming = true
            }
            SmallIconButton(rememberVectorPainter(Icons.Default.Delete), R.string.card_delete, BUTTON_SIZE) {
                state.close()
                store.update { it.removeCard(card.id) }
                if (card is WidgetCard) store.deleteUnused()
            }
            SmallIconButton(rememberVectorPainter(Icons.Default.Check), R.string.edit_done, BUTTON_SIZE, onClick = state::close)
        }
    }
}

private val BUTTON_SIZE = 44.dp

@Composable
private fun SheetTab(tab: CardTab, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .height(44.dp)
            .selectable(selected = chosen, role = Role.Tab, onClick = onClick)
            .then(if (chosen) Modifier.underline(colors.primary) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(tab.label),
            color = if (chosen) colors.primary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = LABEL_SIZE),
        )
    }
}

/** What the cards that show icons have in common. */
private class IconLayout(val columns: Int, val showLabels: Boolean, val columnGapDp: Int?, val rowGapDp: Int)

@Composable
private fun IconOptions(card: Card, store: ConfigStore) {
    val icons = when (card) {
        is GridCard -> IconLayout(card.columns, card.showLabels, card.columnGapDp, card.rowGapDp)
        is UsageCard -> IconLayout(card.columns, card.showLabels, card.columnGapDp, card.rowGapDp)
        else -> return
    }
    StepperRow(R.string.card_columns, icons.columns, COLUMN_RANGE) { n -> store.update { it.setColumns(card.id, n) } }
    if (card is UsageCard) {
        StepperRow(R.string.card_rows, card.rows, USAGE_ROW_RANGE) { n -> store.update { it.setUsageRows(card.id, n) } }
    }
    SwitchRow(stringResource(R.string.card_show_labels), icons.showLabels) { show ->
        store.update { it.setShowLabels(card.id, show) }
    }
    if (icons.showLabels) {
        DefaultSlider(R.string.card_label_size, card.style.labelSizeSp, LABEL_SIZE_RANGE, "sp") { sp ->
            store.update { it.setCardStyle(card.id) { style -> style.copy(labelSizeSp = sp) } }
        }
    }
    DefaultSlider(
        R.string.card_column_gap,
        icons.columnGapDp,
        COLUMN_GAP_RANGE,
        "dp",
        GAP_STEP,
        R.string.column_gap_auto,
    ) { dp -> store.update { it.setColumnGap(card.id, dp) } }
    OptionSlider(R.string.card_row_gap, icons.rowGapDp, ROW_GAP_RANGE, GAP_STEP, { "${it}dp" }) { dp ->
        store.update { it.setRowGap(card.id, dp) }
    }
    if (icons.columnGapDp != null) Hint(stringResource(R.string.card_gap_fills))
}

private const val GAP_STEP = 4
private const val CARD_HEIGHT_STEP = 8

@Composable
private fun TextOptions(card: TextCard, store: ConfigStore) {
    fun update(transform: (TextCard) -> TextCard) = store.update { it.updateTextCard(card.id, transform) }
    OptionSlider(R.string.text_size, card.textSize, TEXT_SIZE_RANGE, valueText = { "${it}sp" }) { size ->
        update { it.copy(textSize = size) }
    }
    ChipsRow(R.string.text_style) {
        OptionChip(stringResource(R.string.text_bold), card.bold) { update { it.copy(bold = !it.bold) } }
        OptionChip(stringResource(R.string.text_italic), card.italic) { update { it.copy(italic = !it.italic) } }
        OptionChip(stringResource(R.string.text_centered), card.centered) { update { it.copy(centered = !it.centered) } }
    }
    Hint(stringResource(R.string.text_edit_hint))
}

@Composable
private fun LayoutOptions(card: Card, store: ConfigStore) {
    fun updateStyle(transform: (CardStyle) -> CardStyle) = store.update { it.setCardStyle(card.id, transform) }
    ChipsRow(R.string.card_width) {
        for ((width, label) in WIDTHS) {
            OptionChip(stringResource(label), card.style.width == width) { updateStyle { it.copy(width = width) } }
        }
    }
    val height = when (card) {
        is TextCard -> card.heightDp
        is NoteCard -> card.heightDp
        is WidgetCard -> card.heightDp
        else -> null
    }
    if (height != null) {
        val auto = stringResource(R.string.height_auto)
        OptionSlider(
            R.string.card_height,
            height,
            if (card is WidgetCard) WIDGET_HEIGHT_RANGE else CARD_HEIGHT_RANGE,
            if (card is WidgetCard) WIDGET_HEIGHT_STEP else CARD_HEIGHT_STEP,
            { if (it == AUTO_HEIGHT) auto else "${it}dp" },
        ) { dp -> store.update { it.setCardHeight(card.id, dp) } }
    }
    if (card is TextCard) {
        SwitchRow(stringResource(R.string.text_card_background), card.cardBackground) { on ->
            store.update { it.updateTextCard(card.id) { text -> text.copy(cardBackground = on) } }
        }
    } else {
        SwitchRow(stringResource(R.string.card_show_title), card.showTitle) { show ->
            store.update { it.setShowTitle(card.id, show) }
        }
    }
    // A text card straight on the page has no corners.
    if (card !is TextCard || card.cardBackground) {
        DefaultSlider(R.string.card_radius, card.style.cornerRadiusDp, CARD_RADIUS_RANGE, "dp") { dp ->
            updateStyle { it.copy(cornerRadiusDp = dp) }
        }
    }
    DefaultSlider(R.string.card_padding, card.style.paddingDp, CARD_PADDING_RANGE, "dp") { dp ->
        updateStyle { it.copy(paddingDp = dp) }
    }
}

private val WIDTHS = listOf(
    CardWidth.FULL to R.string.card_width_full,
    CardWidth.HALF to R.string.card_width_half,
    CardWidth.THIRD to R.string.card_width_third,
)

/**
 * Whether the texts under the card's title can have a color of their own. A text card has its own setting for that, a
 * widget draws its texts itself, and the brightness card is only a slider.
 */
private val Card.hasTextColor: Boolean
    get() = when (this) {
        is GridCard -> showLabels
        is UsageCard -> showLabels
        is SystemCard -> kind != SystemKind.BRIGHTNESS
        is NoteCard, is HitokotoCard, is ScreenTimeCard -> true
        is TextCard, is WidgetCard -> false
    }

/** Something on a card that can have a color of its own: [color], or null for what [none] says. */
private class ColorTarget(
    val name: String,
    val color: String?,
    @StringRes val none: Int,
    val onPick: (String?) -> Unit,
)

/** One color picker, above it a row of what on the card the color is for, if that is more than the card. */
@Composable
private fun ColorOptions(
    card: Card,
    state: CardSheetState,
    store: ConfigStore,
    onEditAccent: (AccentEdit) -> Unit,
) {
    @Composable
    fun target(
        name: String,
        color: String?,
        @StringRes none: Int = R.string.style_default,
        set: CardStyle.(String?) -> CardStyle,
    ) = ColorTarget(name, color, none) { picked -> store.update { it.setCardStyle(card.id) { style -> style.set(picked) } } }

    val style = card.style
    val onCard = target(stringResource(R.string.color_of_card), style.color) { copy(color = it) }
    val common = buildList {
        add(onCard)
        if (card.showTitle) {
            add(target(stringResource(R.string.color_of_title), style.titleColor) { copy(titleColor = it) })
        }
        if (card.hasTextColor) {
            add(target(stringResource(R.string.color_of_text), style.textColor) { copy(textColor = it) })
        }
    }
    val targets = when {
        card is TextCard -> {
            val onText = ColorTarget(
                stringResource(R.string.color_of_text),
                card.color,
                R.string.color_follow_theme,
            ) { picked -> store.update { it.updateTextCard(card.id) { text -> text.copy(color = picked) } } }
            if (card.cardBackground) listOf(onText, onCard) else listOf(onText)
        }
        card is GridCard && card.items.any { it is ActionItem && it.action in SWITCH_ACTIONS } -> common + listOf(
            target(stringResource(R.string.color_of_switch_on), style.switchOnColor) { copy(switchOnColor = it) },
            target(stringResource(R.string.color_of_switch_off), style.switchOffColor) { copy(switchOffColor = it) },
        )
        card is SystemCard && card.kind == SystemKind.BATTERY -> common + listOf(
            target(
                stringResource(R.string.color_of_battery),
                style.batteryColor,
                R.string.color_follow_theme,
            ) { copy(batteryColor = it) },
            target(
                stringResource(R.string.color_of_low_battery, LOW_BATTERY_PERCENT),
                style.batteryLowColor,
                R.string.color_follow_theme,
            ) { copy(batteryLowColor = it) },
        )
        else -> common
    }
    // The one picked last may be gone, with the title or the names under the icons.
    val picked = targets.find { it.name == state.colorTarget } ?: targets.first()
    if (targets.size > 1) {
        Chips { targets.forEach { OptionChip(it.name, it == picked) { state.colorTarget = it.name } } }
    }
    // Each starts at its own color in the library.
    key(picked.name) { ColorChoice(title = null, picked.color, onEditAccent, picked.none, picked.onPick) }
}

/** A name on the left and [chips] on the right, or in the rows below it where they don't fit. */
@Composable
private fun ChipsRow(@StringRes label: Int, chips: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.padding(end = 10.dp))
        Chips(chips)
    }
}

@Composable
private fun Chips(chips: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
}

/** One of a few things to choose, or a thing to turn on and off. */
@Composable
fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 36.dp),
        border = filterChipBorder(selected),
        // The label has 8dp of its own on both sides.
        contentPadding = PaddingValues(horizontal = 4.dp),
    )
}

/** A number with buttons to make it smaller and bigger within [range]. */
@Composable
private fun StepperRow(@StringRes label: Int, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        SmallIconButton(
            painterResource(R.drawable.ic_remove),
            R.string.card_columns_fewer,
            BUTTON_SIZE,
            enabled = value > range.first,
        ) { onChange(value - 1) }
        Text(
            "$value",
            Modifier.widthIn(min = 24.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
        SmallIconButton(
            rememberVectorPainter(Icons.Default.Add),
            R.string.card_columns_more,
            BUTTON_SIZE,
            enabled = value < range.last,
        ) { onChange(value + 1) }
    }
}

/** An [OptionSlider] over [range] with one more stop before it, [none], which stands for null. */
@Composable
private fun DefaultSlider(
    @StringRes label: Int,
    value: Int?,
    range: IntRange,
    unit: String,
    step: Int = 1,
    @StringRes none: Int = R.string.style_default,
    onChange: (Int?) -> Unit,
) {
    val default = stringResource(none)
    val stop = range.first - step
    OptionSlider(label, value ?: stop, stop..range.last, step, { if (it == stop) default else "$it$unit" }) {
        onChange(it.takeIf { picked -> picked != stop })
    }
}

/**
 * A slider over [range] in steps of [step], between its name and what it is set to. Where the panel is too narrow or the
 * system's letters are too big for that, those two are above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionSlider(
    @StringRes label: Int,
    value: Int,
    range: IntRange,
    step: Int = 1,
    valueText: (Int) -> String,
    onChange: (Int) -> Unit,
) {
    val name = stringResource(label)
    val slider: @Composable (Modifier) -> Unit = { modifier ->
        val state = remember(range) {
            SliderState(value.toFloat(), trackRange = range.first.toFloat()..range.last.toFloat())
        }
        state.value = value.toFloat()
        val touches = remember { MutableInteractionSource() }
        Slider(
            state = state,
            onValueChange = {
                val picked = (it / step).roundToInt() * step
                if (picked != value) onChange(picked)
            },
            modifier = modifier.semantics { contentDescription = name },
            interactionSource = touches,
            thumb = { SliderDefaults.Thumb(touches, thumbSize = DpSize(4.dp, 28.dp)) },
            track = { SliderDefaults.Track(it, Modifier.height(12.dp)) },
        )
    }
    val valueColor = MaterialTheme.colorScheme.onSurfaceVariant
    val valueStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
    val labelWidth = 64.dp
    val lettersFit = with(LocalDensity.current) { LABEL_SIZE.toDp() } * 4 <= labelWidth
    BoxWithConstraints {
        if (lettersFit && maxWidth >= SLIDER_ROW_MIN_WIDTH) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, Modifier.width(labelWidth))
                slider(Modifier.weight(1f))
                Text(
                    valueText(value),
                    Modifier.widthIn(min = 42.dp),
                    color = valueColor,
                    textAlign = TextAlign.End,
                    style = valueStyle,
                )
            }
        } else {
            Column {
                Row {
                    Text(name, Modifier.weight(1f))
                    Text(valueText(value), color = valueColor, style = valueStyle)
                }
                slider(Modifier)
            }
        }
    }
}

/** In a row this wide, a slider still has room to be set to the one it should be. */
private val SLIDER_ROW_MIN_WIDTH = 240.dp
