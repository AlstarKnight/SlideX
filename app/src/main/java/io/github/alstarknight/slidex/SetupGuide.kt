package io.github.alstarknight.slidex

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

/** The permissions the guide goes through: the one the panel cannot do without first, the hardest to turn on last. */
private enum class GuideStep(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    /** What SlideX needs it for. */
    @StringRes val why: Int,
    /** What to do on the system's page or dialog. */
    @StringRes val how: Int,
    /** The first Android version that refuses it to apps installed from a file until the user allows them to have it. */
    val restrictedSince: Int = Int.MAX_VALUE,
) {
    OVERLAY(
        R.drawable.ic_stat_panel,
        R.string.permission_overlay,
        R.string.guide_overlay,
        R.string.guide_overlay_how,
        restrictedSince = Build.VERSION_CODES.VANILLA_ICE_CREAM,
    ),
    NOTIFICATIONS(
        R.drawable.ic_action_notifications,
        R.string.permission_notifications,
        R.string.guide_notifications,
        R.string.guide_dialog_how,
    ),
    BATTERY(
        R.drawable.ic_guide_battery,
        R.string.permission_battery,
        R.string.guide_battery,
        R.string.guide_dialog_how,
    ),
    ACCESSIBILITY(
        R.drawable.ic_guide_accessibility,
        R.string.permission_accessibility,
        R.string.guide_accessibility,
        R.string.guide_accessibility_how,
        restrictedSince = Build.VERSION_CODES.TIRAMISU,
    ),
}

/**
 * Shown when SlideX is opened for the first time, and again from the permissions page: a page per permission with what
 * it is for and a button to where the system asks for it, then how to open the panel. The service starts only at the
 * end, since an overlay on screen can keep the system's permission dialogs from being tapped. The caller reads
 * [permissions] again whenever the guide comes back into view.
 */
@Composable
fun SetupGuide(prefs: Prefs, permissions: Permissions, onDone: () -> Unit) {
    val context = LocalContext.current
    val steps = remember {
        GuideStep.entries.filter { it != GuideStep.NOTIFICATIONS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU }
    }
    // The page after the last step tells how to open the panel.
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    val step = steps.getOrNull(page)
    val granted = when (step ?: GuideStep.OVERLAY) {
        GuideStep.OVERLAY -> permissions.overlay
        GuideStep.NOTIFICATIONS -> permissions.notifications
        GuideStep.BATTERY -> permissions.battery
        GuideStep.ACCESSIBILITY -> permissions.accessibility
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun request() = when (step ?: GuideStep.OVERLAY) {
        GuideStep.OVERLAY -> context.startActivity(overlaySettingsIntent(context))
        GuideStep.NOTIFICATIONS -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        GuideStep.BATTERY -> context.startActivity(batteryOptimizationIntent(context))
        GuideStep.ACCESSIBILITY -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    fun close() {
        prefs.guideSeen = true
        onDone()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step != null) {
                Text(
                    stringResource(R.string.guide_step, page + 1, steps.size),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = ::close) { Text(stringResource(R.string.guide_skip)) }
            }
        }
        AccentBar(progress = (page + 1f) / (steps.size + 1))
        // A fresh page each time, so it starts scrolled to the top.
        key(page) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (step != null) StepPage(step, granted) else LastPage(prefs, overlayGranted = granted)
            }
        }
        // Goes on to a second line when the system's text size is too large for one.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page > 0) TextButton(onClick = { page-- }) { Text(stringResource(R.string.guide_back)) }
            Spacer(Modifier.weight(1f))
            if (!granted) {
                TextButton(onClick = { if (step != null) page++ else close() }) {
                    Text(stringResource(if (step != null) R.string.guide_not_now else R.string.guide_later))
                }
                Button(onClick = { request() }) { Text(stringResource(R.string.permission_grant)) }
            } else if (step != null) {
                Button(onClick = { page++ }) { Text(stringResource(R.string.guide_next)) }
            } else {
                Button(
                    onClick = {
                        prefs.serviceEnabled = true
                        PanelService.start(context)
                        close()
                    },
                ) { Text(stringResource(R.string.guide_start)) }
            }
        }
    }
}

@Composable
private fun StepPage(step: GuideStep, granted: Boolean) {
    GuideHeading(step.icon, stringResource(step.title))
    Text(stringResource(step.why))
    if (granted) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.permission_granted), color = MaterialTheme.colorScheme.primary)
        }
        return
    }
    Text(stringResource(step.how))
    if (Build.VERSION.SDK_INT >= step.restrictedSince) {
        val context = LocalContext.current
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Hint(stringResource(R.string.guide_restricted))
                OutlinedButton(
                    onClick = {
                        val app = "package:${context.packageName}".toUri()
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                    },
                    colors = outlinedButtonColors(),
                    border = outlinedButtonBorder(),
                ) { Text(stringResource(R.string.guide_app_info)) }
            }
        }
    }
}

/** How to open the panel, or that it still lacks the one permission it cannot do without. */
@Composable
private fun LastPage(prefs: Prefs, overlayGranted: Boolean) {
    if (!overlayGranted) {
        GuideHeading(R.drawable.ic_stat_panel, stringResource(R.string.guide_no_overlay))
        Text(stringResource(R.string.guide_overlay))
        Text(stringResource(R.string.guide_overlay_how))
        return
    }
    GuideHeading(R.drawable.ic_stat_panel, stringResource(R.string.guide_done))
    val howToOpen = when {
        prefs.triggerMode == TriggerMode.BALL -> R.string.guide_done_ball
        prefs.side == Side.LEFT -> R.string.guide_done_edge_left
        else -> R.string.guide_done_edge_right
    }
    Text(stringResource(howToOpen))
    Hint(stringResource(R.string.guide_done_more))
}

@Composable
private fun GuideHeading(@DrawableRes icon: Int, title: String) {
    val extras = LocalThemeExtras.current
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(extras.accentBrush),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(32.dp), tint = extras.onAccent)
    }
    Text(title, style = MaterialTheme.typography.headlineSmall)
}
