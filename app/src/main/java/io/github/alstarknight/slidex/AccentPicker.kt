package io.github.alstarknight.slidex

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** A group of the color library: its title and its colors. */
private class AccentGroup(val title: Int, val colors: List<LibraryColor>)

/**
 * The color library to pick from, one row of named swatches per group: the wallpaper's color, gradients, rainbows,
 * material colors and the user's own. "＋" makes a new color, starting from the one picked; a color of the user's
 * own can be edited or deleted once it is picked.
 */
@Composable
fun AccentPicker(selected: String?, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val dark = LocalThemeExtras.current.dark
    var custom by remember { mutableStateOf(prefs.customColors) }
    // The color being made or changed, with the index of the user's color it replaces, or null for a new one.
    var editing by remember { mutableStateOf<Pair<Int?, CustomColor>?>(null) }
    val groups = listOf(
        AccentGroup(
            R.string.accent_group_system,
            listOf(LibraryColor(stringResource(R.string.accent_wallpaper), ColorLibrary.WALLPAPER)),
        ),
        AccentGroup(R.string.accent_group_gradient, ColorLibrary.GRADIENTS),
        AccentGroup(R.string.accent_group_rainbow, ColorLibrary.RAINBOWS),
        AccentGroup(R.string.accent_group_material, ColorLibrary.MATERIALS),
    )
    val known = groups.flatMap { group -> group.colors.map { it.value } } + custom.map { it.value }
    // A color in use that is in no group, such as one from an imported config, still shows.
    val current = selected?.takeIf { it !in known }?.let { LibraryColor(stringResource(R.string.accent_current), it) }
    val mine = custom.map { LibraryColor(it.name, it.value) } + listOfNotNull(current)
    val defaultName = stringResource(R.string.accent_default_name, custom.size + 1)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { group -> AccentRow(stringResource(group.title), group.colors, selected, onSelect) }
        AccentRow(stringResource(R.string.accent_group_mine), mine, selected, onSelect) {
            if (custom.size < MAX_CUSTOM_COLORS) {
                AddSwatch {
                    val start = resolveAccent(context, selected ?: ColorLibrary.DEFAULT, dark).format()
                    editing = null to CustomColor(defaultName, start)
                }
            }
        }
        val index = custom.indexOfFirst { it.value == selected }
        if (index >= 0) {
            TextButton(onClick = { editing = index to custom[index] }) {
                Text(stringResource(R.string.accent_edit, custom[index].name))
            }
        }
    }

    editing?.let { (index, start) ->
        AccentEditor(
            start = start,
            canDelete = index != null,
            onDismiss = { editing = null },
            onSave = { color ->
                custom = if (index == null) custom + color else custom.toMutableList().also { it[index] = color }
                prefs.customColors = custom
                onSelect(color.value)
                editing = null
            },
            onDelete = {
                custom = custom.filterIndexed { i, _ -> i != index }
                prefs.customColors = custom
                editing = null
            },
        )
    }
}

@Composable
private fun AccentRow(
    title: String,
    colors: List<LibraryColor>,
    selected: String?,
    onSelect: (String) -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            colors.forEach { color -> AccentSwatch(color, color.value == selected) { onSelect(color.value) } }
            trailing()
        }
    }
}

/** A round swatch of [color] over its name; the picked one has a ring. */
@Composable
private fun AccentSwatch(color: LibraryColor, chosen: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val dark = LocalThemeExtras.current.dark
    val brush = remember(color.value, dark) { resolveAccent(context, color.value, dark).brush() }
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
                .background(brush),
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
 * reads a color copied in Minipad Next, and Copy writes this one the same way.
 */
@Composable
private fun AccentEditor(
    start: CustomColor,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (CustomColor) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val initial = remember { Accent.parse(start.value) ?: Accent.parse(ColorLibrary.DEFAULT)!! }
    var name by remember { mutableStateOf(start.name) }
    var kind by remember { mutableStateOf(initial.editKind()) }
    var stops by remember { mutableStateOf(initial.toEditStops()) }
    var angle by remember { mutableIntStateOf(initial.angle) }
    // A paste starts the controls that keep their own position over.
    var pastes by remember { mutableIntStateOf(0) }
    val accent = editedAccent(kind, stops, angle)
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (canDelete) R.string.accent_edit_title else R.string.accent_new_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (accent != null) AccentPreview(accent)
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
                if (canDelete) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.accent_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { accent?.let { onSave(CustomColor(name.trim().ifEmpty { start.name }, it.format())) } },
                enabled = accent != null,
            ) { Text(stringResource(R.string.done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** How [accent] looks: on a switch that is on, as the title, as a bar and as the edge strip. */
@Composable
private fun AccentPreview(accent: Accent) {
    val brush = remember(accent) { accent.brush() }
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
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge.copy(brush = brush))
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            ) { drawRoundRect(brush, cornerRadius = CornerRadius(size.height / 2)) }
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
            val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
            fun set(hue: Float = hsv[0], saturation: Float = hsv[1], value: Float = hsv[2]) {
                val picked = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))
                onChange(stop.copy(hex = Accent.hex(picked)))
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
