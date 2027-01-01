package io.github.alstarknight.slidex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** A group of the color library: its title and its colors. */
private class AccentGroup(val title: Int, val colors: List<LibraryColor>)

/** The color library as a picker shows it: its groups, the last being the user's own, and what is done with those. */
private class AccentChoices(
    val groups: List<AccentGroup>,
    /** The picked color as the groups have it. */
    val picked: String?,
    /** Makes a new color, starting from the picked one; null when there is no room for more. */
    val onAdd: (() -> Unit)?,
    /** The picked color if the user made it, which can be changed. */
    val own: CustomColor?,
    val onEditOwn: (CustomColor) -> Unit,
)

/**
 * One of the user's colors being made or changed in an [AccentEditor]. The editor is shown apart from the
 * [AccentPicker] that asks for it, since in the panel it has to cover the whole panel.
 */
class AccentEdit(
    val start: CustomColor,
    val isNew: Boolean,
    /** Name of another color with this value, or null; colors are told apart by their value. */
    val sameAs: (value: String) -> String?,
    val onSave: (CustomColor) -> Unit,
    val onDelete: () -> Unit,
)

/**
 * The color library to pick from, one row of named swatches per group: single colors, the wallpaper's first, gradients,
 * rainbows, material colors and the user's own. "＋" makes a new color, starting from the one picked; a color of the
 * user's own can be edited or deleted once it is picked. [onEdit] is to show an [AccentEditor] for either.
 */
@Composable
fun AccentPicker(selected: String?, onEdit: (AccentEdit) -> Unit, onSelect: (String) -> Unit) {
    val choices = accentChoices(selected, onEdit, onSelect)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.groups.forEach { group ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(group.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccentRow(choices, group, onSelect)
            }
        }
        EditOwnButton(choices)
    }
}

/**
 * The same color library for one thing that may have a color of its own, with less room: one group at a time, picked
 * above its row. A chip before the colors, [followLabel], picks none. It keeps its own selection. In a card's settings,
 * which say above it what the color is for, it has no [title], and the groups and the chip are as big as the rest there.
 */
@Composable
fun ColorChoice(
    title: String?,
    initial: String?,
    onEdit: (AccentEdit) -> Unit,
    @StringRes followLabel: Int = R.string.color_follow_theme,
    onSelect: (String?) -> Unit,
) {
    var selected by remember { mutableStateOf(initial?.takeIf(ColorLibrary::isColor)) }
    fun select(color: String?) {
        selected = color
        onSelect(color)
    }
    val choices = accentChoices(selected, onEdit, ::select)
    val groups = choices.groups
    var shown by remember {
        val withPicked = groups.indexOfFirst { group -> group.colors.any { it.value == choices.picked } }
        mutableIntStateOf(withPicked.coerceAtLeast(0))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) Text(title)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            groups.forEachIndexed { i, group ->
                GroupTab(stringResource(group.title), i == shown, if (title != null) 8.dp else 10.dp) { shown = i }
            }
        }
        // Every group starts at its own place.
        key(shown) {
            AccentRow(choices, groups[shown], ::select) {
                if (title == null) {
                    OptionChip(stringResource(followLabel), selected == null) { select(null) }
                } else {
                    FilterChip(
                        selected = selected == null,
                        onClick = { select(null) },
                        label = { Text(stringResource(followLabel)) },
                        border = filterChipBorder(selected == null),
                    )
                }
            }
        }
        if (shown == groups.lastIndex) EditOwnButton(choices)
    }
}

/** The color library with [selected] picked, and the user's colors as they are saved now. */
@Composable
private fun accentChoices(
    selected: String?,
    onEdit: (AccentEdit) -> Unit,
    onSelect: (String) -> Unit,
): AccentChoices {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val dark = LocalThemeExtras.current.dark
    val custom = customColors(prefs)
    // Earlier versions wrote colors in capitals.
    val picked = selected?.let { Accent.parse(it)?.format() ?: it }
    val wallpaper = LibraryColor(stringResource(R.string.accent_wallpaper), ColorLibrary.WALLPAPER)
    val builtIn = listOf(
        AccentGroup(R.string.accent_group_solid, listOf(wallpaper) + ColorLibrary.SOLIDS),
        AccentGroup(R.string.accent_group_gradient, ColorLibrary.GRADIENTS),
        AccentGroup(R.string.accent_group_rainbow, ColorLibrary.RAINBOWS),
        AccentGroup(R.string.accent_group_material, ColorLibrary.MATERIALS),
    )
    val library = builtIn.flatMap { it.colors }
    val own = custom.map { LibraryColor(it.name, it.value) }
    // A color in use that is in no group, such as one from an imported config, still shows.
    val current = picked?.takeIf { value -> (library + own).none { it.value == value } }
        ?.let { LibraryColor(stringResource(R.string.accent_current), it) }
    val defaultName = stringResource(R.string.accent_default_name, custom.size + 1)

    // Changes the colors as they are saved now, as the settings and the panel may both have a picker open.
    fun change(transform: (List<CustomColor>) -> List<CustomColor>) {
        prefs.customColors = transform(prefs.customColors)
    }

    fun edit(start: CustomColor, isNew: Boolean) = onEdit(
        AccentEdit(
            start = start,
            isNew = isNew,
            sameAs = { value ->
                // A color being changed may stay as it is.
                (library + own).firstOrNull { it.value == value && (isNew || value != start.value) }?.name
            },
            onSave = { color ->
                change { colors -> if (isNew) colors + color else colors.map { if (it == start) color else it } }
                onSelect(color.value)
            },
            onDelete = { change { it - start } },
        ),
    )

    return AccentChoices(
        groups = builtIn + AccentGroup(R.string.accent_group_mine, own + listOfNotNull(current)),
        picked = picked,
        onAdd = {
            val start = resolveAccent(context, selected ?: ColorLibrary.DEFAULT, dark).format()
            edit(CustomColor(defaultName, start), isNew = true)
        }.takeIf { custom.size < MAX_CUSTOM_COLORS },
        own = custom.firstOrNull { it.value == picked },
        onEditOwn = { edit(it, isNew = false) },
    )
}

/** The colors the user made, also as another picker changes them. */
@Composable
private fun customColors(prefs: Prefs): List<CustomColor> {
    var colors by remember { mutableStateOf(prefs.customColors) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == Prefs.KEY_CUSTOM_COLORS) colors = prefs.customColors
        }
        prefs.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return colors
}

/** The name of a group of colors, underlined while that is the one shown. */
@Composable
private fun GroupTab(title: String, chosen: Boolean, padding: Dp, onClick: () -> Unit) {
    val color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        title,
        Modifier
            .selectable(selected = chosen, role = Role.Tab, onClick = onClick)
            .padding(end = 20.dp)
            .then(if (chosen) Modifier.underline(color) else Modifier)
            .padding(vertical = padding),
        style = MaterialTheme.typography.labelLarge,
        color = color,
    )
}

/** Marks a tab as the one shown. */
fun Modifier.underline(color: Color) = drawBehind {
    val y = size.height - 2.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
}

/** The swatches of [group] after [leading], from the picked one on if it is far down the row. */
@Composable
private fun AccentRow(
    choices: AccentChoices,
    group: AccentGroup,
    onSelect: (String) -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val picked = group.colors.indexOfFirst { it.value == choices.picked }
    LazyRow(
        state = rememberLazyListState(if (picked < FIRST_SWATCHES) 0 else picked),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) item { leading() }
        items(group.colors) { color -> AccentSwatch(color, color.value == choices.picked) { onSelect(color.value) } }
        if (group === choices.groups.last() && choices.onAdd != null) item { AddSwatch(choices.onAdd) }
    }
}

/** So many swatches are on the screen at the start of a row. */
private const val FIRST_SWATCHES = 4

/** Edits or deletes the picked color, when it is one the user made. */
@Composable
private fun EditOwnButton(choices: AccentChoices) {
    val own = choices.own ?: return
    TextButton(onClick = { choices.onEditOwn(own) }) { Text(stringResource(R.string.accent_edit, own.name)) }
}

/** A round swatch of [color] over its name; the picked one has a ring. */
@Composable
private fun AccentSwatch(color: LibraryColor, chosen: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val dark = LocalThemeExtras.current.dark
    val accent = remember(color.value, dark) { resolveAccent(context, color.value, dark) }
    val brush = remember(accent) { accent.brush() }
    // White would not show on a white card.
    val edge = if (accent.isGradient) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .width(SWATCH_CELL)
            .selectable(selected = chosen, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(SWATCH_SIZE)
                .then(
                    if (chosen) {
                        Modifier
                            .border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .padding(4.dp)
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .background(brush)
                .border(1.dp, edge, CircleShape),
        )
        Text(color.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddSwatch(onClick: () -> Unit) {
    Column(
        Modifier
            .width(SWATCH_CELL)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .size(SWATCH_SIZE)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
        }
        Text(stringResource(R.string.accent_custom), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

private val SWATCH_CELL = 52.dp
private val SWATCH_SIZE = 36.dp

/** What a color being made is: one color, a gradient, or a material color, whose colors each have a place. */
private enum class AccentKind { SOLID, GRADIENT, MATERIAL }

/** One color of the color being edited: its hex as typed, and its place from 0 to 100 (material colors only). */
private data class EditStop(val hex: String, val place: Int)

private fun Accent.toEditStops(): List<EditStop> {
    val places = stops().map { (it * 100).roundToInt() }
    return colors.mapIndexed { i, color -> EditStop(Accent.hex(color), places[i]) }
}

private fun Accent.editKind(): AccentKind = when {
    !isGradient -> AccentKind.SOLID
    positions != null -> AccentKind.MATERIAL
    else -> AccentKind.GRADIENT
}

/** The color [hex] stands for (with or without its #), or null while it is not one. */
private fun parseHex(hex: String): Int? {
    val text = hex.trim()
    return Accent.parse(if (text.startsWith("#")) text else "#$text")?.colors?.singleOrNull()
}

/** The color the editor shows, or null while a color in it is not valid. Places are kept rising, as Minipad needs. */
private fun editedAccent(kind: AccentKind, stops: List<EditStop>, angle: Int): Accent? {
    val used = if (kind == AccentKind.SOLID) stops.take(1) else stops
    val colors = used.map { parseHex(it.hex) ?: return null }
    if (kind != AccentKind.SOLID && colors.size < 2) return null
    val positions = if (kind == AccentKind.MATERIAL) used.map { it.place }.runningReduce { a, b -> max(a, b) } else null
    return Accent(colors, positions, if (kind == AccentKind.SOLID) Accent.DEFAULT_ANGLE else angle)
}

/**
 * Makes or changes one of the user's colors: its name, kind, colors (2 to 7 for a gradient, each with a place for a
 * material color) and angle, with a preview of how it looks on a switch, the title, a bar and the edge strip. Paste
 * reads a color copied in Minipad Next, and Copy writes this one the same way. [inPanel] tells whether it is shown in
 * the panel's window or in an activity.
 */
@Composable
fun AccentEditor(edit: AccentEdit, inPanel: Boolean, onClose: () -> Unit) {
    val start = edit.start
    val context = LocalContext.current
    val initial = remember { Accent.parse(start.value) ?: Accent.parse(ColorLibrary.DEFAULT)!! }
    var name by remember { mutableStateOf(start.name) }
    var kind by remember { mutableStateOf(initial.editKind()) }
    var stops by remember { mutableStateOf(initial.toEditStops()) }
    var angle by remember { mutableIntStateOf(initial.angle) }
    // A paste starts the controls that keep their own position over.
    var pastes by remember { mutableIntStateOf(0) }
    val accent = editedAccent(kind, stops, angle)
    val sameAs = accent?.let { edit.sameAs(it.format()) }
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }

    EditorDialog(
        inPanel = inPanel,
        onDismiss = onClose,
        title = { Text(stringResource(if (edit.isNew) R.string.accent_new_title else R.string.accent_edit_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (accent != null) AccentPreview(accent)
                if (sameAs != null) Hint(stringResource(R.string.accent_same, sameAs))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.accent_name)) },
                    singleLine = true,
                )
                key(pastes) {
                    ChoiceRow(
                        stringResource(R.string.accent_kind),
                        listOf(
                            AccentKind.SOLID to R.string.accent_kind_solid,
                            AccentKind.GRADIENT to R.string.accent_kind_gradient,
                            AccentKind.MATERIAL to R.string.accent_kind_material,
                        ),
                        kind,
                    ) { new ->
                        kind = new
                        if (new != AccentKind.SOLID && stops.size < 2) stops = stops + EditStop(stops.first().hex, 100)
                    }
                    val shown = if (kind == AccentKind.SOLID) stops.take(1) else stops
                    shown.forEachIndexed { i, stop ->
                        StopEditor(
                            stop = stop,
                            showPlace = kind == AccentKind.MATERIAL,
                            canMoveUp = i > 0,
                            canMoveDown = i < shown.lastIndex,
                            canRemove = kind != AccentKind.SOLID && stops.size > 2,
                            onChange = { new -> stops = stops.toMutableList().also { it[i] = new } },
                            onMove = { offset -> stops = stops.move(i, i + offset) },
                            onRemove = { stops = stops.filterIndexed { j, _ -> j != i } },
                        )
                    }
                    if (kind != AccentKind.SOLID && stops.size < Accent.MAX_STOPS) {
                        TextButton(onClick = { stops = stops + EditStop(stops.last().hex, 100) }) {
                            Text(stringResource(R.string.accent_add_stop))
                        }
                    }
                    if (kind != AccentKind.SOLID) {
                        SliderRow(stringResource(R.string.accent_angle), "°", angle, 0..360) { angle = it }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                                ?.coerceToText(context)?.toString()
                            val pasted = Accent.parse(text)
                            if (pasted == null) {
                                Toast.makeText(context, R.string.accent_paste_failed, Toast.LENGTH_SHORT).show()
                            } else {
                                kind = pasted.editKind()
                                stops = pasted.toEditStops()
                                angle = pasted.angle
                                pastes++
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = outlinedButtonColors(),
                        border = outlinedButtonBorder(),
                    ) { Text(stringResource(R.string.accent_paste)) }
                    OutlinedButton(
                        onClick = {
                            val value = accent?.format() ?: return@OutlinedButton
                            clipboard?.setPrimaryClip(ClipData.newPlainText(name, value))
                            // Android 13 and later show their own note when something is copied.
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(context, R.string.accent_copied, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = accent != null,
                        colors = outlinedButtonColors(),
                        border = outlinedButtonBorder(accent != null),
                    ) { Text(stringResource(R.string.accent_copy)) }
                }
                if (!edit.isNew) {
                    TextButton(
                        onClick = {
                            edit.onDelete()
                            onClose()
                        },
                    ) {
                        Text(stringResource(R.string.accent_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    accent?.let { edit.onSave(CustomColor(name.trim().ifEmpty { start.name }, it.format())) }
                    onClose()
                },
                enabled = accent != null && sameAs == null,
            ) { Text(stringResource(R.string.done)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** An [AlertDialog], or in the panel's window, which cannot open one, the same as a [PanelDialog]. */
@Composable
private fun EditorDialog(
    inPanel: Boolean,
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    if (!inPanel) {
        AlertDialog(onDismiss, confirmButton, dismissButton = dismissButton, title = title, text = text)
        return
    }
    // Stays clear of the keyboard, and scrolls when there is too little room.
    PanelDialog(onDismiss, Modifier.safeDrawingPadding()) {
        ProvideTextStyle(MaterialTheme.typography.titleMedium, title)
        Box(Modifier.weight(1f, fill = false)) { text() }
        Row(Modifier.align(Alignment.End)) {
            dismissButton()
            confirmButton()
        }
    }
}

/** How [accent] looks: on a switch that is on, as the title, as a bar and as the edge strip. */
@Composable
private fun AccentPreview(accent: Accent) {
    val dark = LocalThemeExtras.current.dark
    val brush = remember(accent) { accent.brush() }
    val readableBrush = remember(accent, dark) { accent.readable(dark).brush() }
    val strip = remember(accent) { accent.copy(angle = 180).brush() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .size(SWATCH_SIZE)
                .clip(CircleShape)
                .background(brush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_action_wifi),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentOnAccent(accent),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge.copy(brush = readableBrush))
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            ) { drawRoundRect(readableBrush, cornerRadius = CornerRadius(size.height / 2)) }
        }
        Box(
            Modifier
                .width(4.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(strip),
        )
    }
}

/**
 * One color of the color being edited: a swatch that opens hue, saturation and brightness sliders, its hex, buttons
 * to move it up or down or remove it, and for a material color the slider for its place.
 */
@Composable
private fun StopEditor(
    stop: EditStop,
    showPlace: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onChange: (EditStop) -> Unit,
    onMove: (offset: Int) -> Unit,
    onRemove: () -> Unit,
) {
    val color = parseHex(stop.hex)
    var picking by remember { mutableStateOf(false) }
    // Hue, saturation and brightness as the sliders were last set.
    var sliders by remember { mutableStateOf(FloatArray(3)) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color?.let(::opaque) ?: Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(onClickLabel = stringResource(R.string.accent_pick_color)) { picking = !picking },
            )
            OutlinedTextField(
                value = stop.hex,
                onValueChange = { onChange(stop.copy(hex = it.take(HEX_LENGTH))) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                isError = color == null,
            )
            IconButton(onClick = { onMove(-1) }, modifier = Modifier.size(36.dp), enabled = canMoveUp) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.accent_stop_up))
            }
            IconButton(onClick = { onMove(1) }, modifier = Modifier.size(36.dp), enabled = canMoveDown) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.accent_stop_down))
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp), enabled = canRemove) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.accent_stop_remove))
            }
        }
        if (picking && color != null) {
            // Grey and black have no hue in their hex, so what the sliders were set to counts as long as it gives the
            // color; it no longer does after typing one or moving the colors.
            val hsv = if (Accent.hex(android.graphics.Color.HSVToColor(sliders)) == Accent.hex(color)) {
                sliders
            } else {
                FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
            }
            fun set(hue: Float = hsv[0], saturation: Float = hsv[1], value: Float = hsv[2]) {
                sliders = floatArrayOf(hue, saturation, value)
                onChange(stop.copy(hex = Accent.hex(android.graphics.Color.HSVToColor(sliders))))
            }
            LabeledSlider(R.string.accent_hue, hsv[0], 0f..360f) { set(hue = it) }
            LabeledSlider(R.string.accent_saturation, hsv[1], 0f..1f) { set(saturation = it) }
            LabeledSlider(R.string.accent_value, hsv[2], 0f..1f) { set(value = it) }
        }
        if (showPlace) {
            LabeledSlider(R.string.accent_place, stop.place.toFloat(), 0f..100f) {
                onChange(stop.copy(place = it.roundToInt()))
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    @StringRes label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall)
        Slider(value = value, onValueChange = onChange, modifier = Modifier.weight(1f), valueRange = range)
    }
}

/** `#rrggbb`. */
private const val HEX_LENGTH = 7
