package io.github.alstarknight.slidex

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

val SystemKind.labelRes: Int
    get() = when (this) {
        SystemKind.BATTERY -> R.string.system_battery
        SystemKind.BRIGHTNESS -> R.string.system_brightness
        SystemKind.VOLUME -> R.string.system_volume
        SystemKind.STORAGE -> R.string.system_storage
    }

/** Body of a system [card]; [onClose] closes the panel, e.g. before opening a permission page. */
@Composable
fun SystemCardContent(card: SystemCard, onClose: () -> Unit) {
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (card.kind) {
            SystemKind.BATTERY -> BatteryInfo(card.style)
            SystemKind.BRIGHTNESS -> BrightnessSlider(onClose)
            SystemKind.VOLUME -> VolumeSliders()
            SystemKind.STORAGE -> StorageInfo()
        }
    }
}

@Composable
private fun BatteryInfo(style: CardStyle) {
    val context = LocalContext.current
    val filter = remember { IntentFilter(Intent.ACTION_BATTERY_CHANGED) }
    // The battery broadcast is sticky: it tells the current state at once, before the first frame.
    var battery by remember { mutableStateOf(context.registerReceiver(null, filter)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                battery = intent
            }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val intent = battery ?: return
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val percent = if (level >= 0 && scale > 0) level * 100 / scale else 0
    val status = when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
        BatteryManager.BATTERY_STATUS_CHARGING -> R.string.battery_charging
        BatteryManager.BATTERY_STATUS_FULL -> R.string.battery_full
        BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.battery_discharging
        else -> R.string.battery_not_charging
    }
    val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
        BatteryManager.BATTERY_HEALTH_GOOD -> R.string.battery_health_good
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.battery_health_overheat
        BatteryManager.BATTERY_HEALTH_DEAD -> R.string.battery_health_dead
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.battery_health_over_voltage
        BatteryManager.BATTERY_HEALTH_COLD -> R.string.battery_health_cold
        else -> R.string.battery_health_unknown
    }
    val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
    val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f

    Row(verticalAlignment = Alignment.Bottom) {
        Text("$percent%", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(status),
            Modifier.padding(bottom = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    AccentBar(
        progress = percent / 100f,
        brush = if (percent <= LOW_BATTERY_PERCENT) {
            libraryBrush(style.batteryLowColor) ?: SolidColor(MaterialTheme.colorScheme.error)
        } else {
            libraryBrush(style.batteryColor)
        },
    )
    Text(
        stringResource(R.string.battery_details, temperature, voltage, stringResource(health)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BrightnessSlider(onClose: () -> Unit) {
    val context = LocalContext.current
    if (!Settings.System.canWrite(context)) {
        PermissionHint(R.string.needs_write_settings) {
            context.startActivity(ItemLauncher.writeSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onClose()
        }
        return
    }
    val resolver = context.contentResolver
    val max = remember { maxBrightness(context) }
    var value by remember {
        mutableFloatStateOf(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, max / 2).toFloat())
    }
    // What this drag last wrote, or null before its first change; the slider moves many times per step.
    var written by remember { mutableStateOf<Int?>(null) }
    val seeThrough = LocalPanelSeeThrough.current
    DisposableEffect(seeThrough) { onDispose { seeThrough(false) } }
    Slider(
        value = value,
        onValueChange = {
            seeThrough(true)
            value = it
            val brightness = it.roundToInt()
            if (brightness != written) {
                try {
                    if (written == null) {
                        Settings.System.putInt(
                            resolver,
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                        )
                    }
                    Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
                    written = brightness
                } catch (e: SecurityException) {
                    // Lost the permission while the panel was open; the slider just stops having an effect.
                }
            }
        },
        valueRange = 1f..max.toFloat(),
        onValueChangeFinished = {
            written = null
            seeThrough(false)
        },
    )
}

/** Highest brightness setting; some phones go above the usual 255. */
private fun maxBrightness(context: Context): Int {
    val system = Resources.getSystem()
    val id = system.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
    val configured = if (id != 0) system.getInteger(id) else DEFAULT_MAX_BRIGHTNESS
    val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 0)
    return maxOf(configured, current, 2)
}

@Composable
private fun VolumeSliders() {
    VolumeRow(R.string.volume_media, AudioManager.STREAM_MUSIC)
    VolumeRow(R.string.volume_ring, AudioManager.STREAM_RING)
    VolumeRow(R.string.volume_alarm, AudioManager.STREAM_ALARM)
}

@Composable
private fun VolumeRow(label: Int, stream: Int) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val min = remember(stream) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) audio.getStreamMinVolume(stream) else 0 }
    val max = remember(stream) { audio.getStreamMaxVolume(stream).coerceAtLeast(min + 1) }
    var value by remember(stream) { mutableFloatStateOf(audio.getStreamVolume(stream).toFloat()) }
    // What this drag last set, or null before its first change; the slider reports each step many times.
    var written by remember(stream) { mutableStateOf<Int?>(null) }
    // Between drags the slider follows the volume keys and the system's volume bar.
    DisposableEffect(context, stream) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (written == null) value = audio.getStreamVolume(stream).toFloat()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(VOLUME_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(label),
            Modifier
                .width(48.dp)
                .wrapContentWidth(Alignment.Start),
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = value,
            onValueChange = {
                value = it
                val volume = it.roundToInt()
                if (volume != written) {
                    try {
                        audio.setStreamVolume(stream, volume, 0)
                        written = volume
                    } catch (e: SecurityException) {
                        // Changing the ringer volume can need Do Not Disturb access; leave it as it is.
                    }
                }
            },
            onValueChangeFinished = {
                written = null
                if (Prefs(context).volumeShowsSystemBar) {
                    try {
                        audio.adjustStreamVolume(stream, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
                    } catch (e: SecurityException) {
                        // The ringer volume under Do Not Disturb, as above.
                    }
                }
            },
            modifier = Modifier.weight(1f),
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
        )
    }
}

/** Free and total space as text, and how full it is from 0 to 1. Make it off the main thread: writing sizes is slow. */
private class SpaceStats(context: Context, available: Long, total: Long) {
    val text: String = context.getString(
        R.string.storage_available,
        Formatter.formatShortFileSize(context, available),
        Formatter.formatShortFileSize(context, total),
    )
    val used: Float = if (total > 0) (total - available).toFloat() / total else 0f
}

private class StorageStats(val ram: SpaceStats, val disk: SpaceStats, val uptimeMillis: Long)

private fun readStorageStats(context: Context): StorageStats {
    val memory = ActivityManager.MemoryInfo()
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
    val disk = StatFs(Environment.getDataDirectory().path)
    return StorageStats(
        ram = SpaceStats(context, memory.availMem, memory.totalMem),
        disk = SpaceStats(context, disk.availableBytes, disk.totalBytes),
        uptimeMillis = SystemClock.elapsedRealtime(),
    )
}

@Composable
private fun StorageInfo() {
    val context = LocalContext.current
    val stats = rememberLoaded("storage", STORAGE_REFRESH_MS) { readStorageStats(context) } ?: return
    UsageRow(R.string.storage_ram, stats.ram)
    UsageRow(R.string.storage_internal, stats.disk)
    val minutes = stats.uptimeMillis / 60_000
    Text(
        stringResource(R.string.uptime, minutes / (24 * 60), minutes / 60 % 24, minutes % 60),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UsageRow(label: Int, space: SpaceStats) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(
                stringResource(label),
                Modifier
                    .weight(1f)
                    .wrapContentWidth(Alignment.Start),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                space.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AccentBar(progress = space.used)
    }
}

/** Explains a missing permission, with a button that opens its settings page. */
@Composable
fun PermissionHint(message: Int, onGrant: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(message),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onGrant,
            colors = outlinedButtonColors(),
            border = outlinedButtonBorder(),
        ) { Text(stringResource(R.string.permission_grant)) }
    }
}

/** The battery card's bar has its color for a low battery up to here. */
const val LOW_BATTERY_PERCENT = 20
private const val DEFAULT_MAX_BRIGHTNESS = 255
private const val STORAGE_REFRESH_MS = 2000L

/** Sent by the system when any volume changes; it is not in the SDK. */
private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
