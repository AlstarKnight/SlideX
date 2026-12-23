package io.github.alstarknight.slidex

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Foreground service that keeps the edge handle or the floating icon on screen and opens the panel from it. */
class PanelService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var prefs: Prefs
    private lateinit var windowManager: WindowManager
    private lateinit var launcher: ItemLauncher
    private var handle: EdgeHandleView? = null
    private var ball: FloatingBall? = null
    private var panel: PanelWindow? = null

    /** A panel being built out of sight, see [warmUp]. */
    private var warmUp: PanelWindow? = null
    private val scope = MainScope()

    /** Where the edge handle is being dragged to: its side and top, saved when it is let go. */
    private var handleDrag: Pair<Side, Int>? = null

    /** While the trigger is hidden from the notification: when it comes back (wall clock), and the wait for it. */
    private var hiddenUntil = 0L
    private var showAgainJob: Job? = null
    private val hidden get() = hiddenUntil != 0L

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        windowManager = getSystemService(WindowManager::class.java)
        launcher = ItemLauncher(this)
        // Add the overlay before going foreground: Android 15 only lets an overlay app start a
        // foreground service from the background while one of its overlay windows is visible.
        if (Settings.canDrawOverlays(this)) addTrigger()
        prefs.prefs.registerOnSharedPreferenceChangeListener(this)
        scope.launch { ActionAccessibilityService.foregroundPackage.collect { updateTriggerVisibility() } }
        scope.launch { ActionAccessibilityService.keyboardTop.collect { updateKeyboard() } }
        scope.launch { warmUp() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (prefs.showNotification && !startInForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_HIDE -> hideForAWhile()
            ACTION_SHOW -> showAgain()
            // The tile and the shortcut still open the panel while the trigger is hidden, and bring it back.
            ACTION_OPEN_PANEL -> if (hidden) showAgain()
        }
        if (handle == null && ball == null && !hidden) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_OPEN_PANEL) {
            openPanel(ball?.side ?: prefs.side, intent.getIntExtra(EXTRA_PAGE, -1).takeIf { it >= 0 })
        }
        return START_STICKY
    }

    private fun startInForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        true
    } catch (e: IllegalStateException) {
        Log.w(TAG, "Cannot start in foreground", e)
        false
    }

    override fun onDestroy() {
        scope.cancel()
        prefs.prefs.unregisterOnSharedPreferenceChangeListener(this)
        warmUp?.remove()
        panel?.remove()
        removeTrigger()
        launcher.release()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateHandle()
        ball?.update()
        updateTriggerVisibility()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key == Prefs.KEY_SHOW_NOTIFICATION) {
            if (prefs.showNotification) {
                startInForeground()
            } else {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            return
        }
        if (key == Prefs.KEY_TEMP_HIDE_MINUTES) {
            updateNotification()
            return
        }
        // Hidden from the notification: the trigger comes back with the new settings.
        if (hidden) return
        if ((prefs.triggerMode == TriggerMode.BALL) != (ball != null)) {
            removeTrigger()
            addTrigger()
        } else {
            updateHandle()
            ball?.update()
            updateKeyboard()
            updateTriggerVisibility()
        }
    }

    private fun addTrigger() {
        when (prefs.triggerMode) {
            TriggerMode.EDGE -> addHandle()
            TriggerMode.BALL -> ball = FloatingBall(
                this,
                windowManager,
                prefs,
                onTap = ::onBallTap,
                onPullStart = { side, rawX -> openPanel(side, heldAt = rawX) },
                onPull = { rawX -> panel?.drag(rawX) },
                onPullEnd = ::releasePanel,
                onPick = { item -> launcher.launch(item) },
            ).also { it.add() }
        }
        updateKeyboard()
        updateTriggerVisibility()
    }

    private fun updateKeyboard() {
        ball?.keyboardTop = ActionAccessibilityService.keyboardTop.value.takeIf { prefs.avoidKeyboard }
    }

    /**
     * Shows the trigger unless the panel is open, the app list rules out the app in front, or it is landscape. A
     * landscape forced from the panel keeps it, so the panel can still be opened to undo it.
     */
    private fun updateTriggerVisibility() {
        val front = ActionAccessibilityService.foregroundPackage.value
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        // The handle stays while a finger drags the panel out from it: hiding it would cancel the touch.
        val visible = panel?.held != false &&
            triggerAllowedIn(front, prefs.appListMode, prefs.listedApps, packageName) &&
            !(landscape && prefs.hideInLandscape && !launcher.orientationForced)
        handle?.visibility = if (visible) View.VISIBLE else View.GONE
        ball?.visible = visible
    }

    /**
     * Takes the edge handle or the floating icon (and an open panel) off the screen for a few minutes, e.g. when it
     * covers a system permission dialog, which Android does not let anyone tap through an overlay. The windows are
     * removed, not just made invisible, so no overlay of SlideX is left on screen.
     */
    private fun hideForAWhile() {
        if (handle == null && ball == null) return
        val millis = prefs.tempHideMinutes * 60_000L
        hiddenUntil = System.currentTimeMillis() + millis
        warmUp?.remove()
        panel?.remove()
        removeTrigger()
        showAgainJob?.cancel()
        // Waits in steps by the wall clock: a sleeping phone stops the coroutine clock, so one long delay could
        // bring the trigger back long after the time shown in the notification.
        showAgainJob = scope.launch {
            while (true) {
                val left = hiddenUntil - System.currentTimeMillis()
                if (left <= 0) break
                delay(left.coerceAtMost(30_000L))
            }
            showAgain()
        }
        updateNotification()
    }

    private fun showAgain() {
        if (!hidden) return
        hiddenUntil = 0L
        showAgainJob?.cancel()
        showAgainJob = null
        if (Settings.canDrawOverlays(this)) addTrigger()
        updateNotification()
    }

    private fun updateNotification() {
        if (!prefs.showNotification) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    /** A tap on the floating icon opens the panel, or runs the action chosen for it. */
    private fun onBallTap(side: Side) {
        val action = prefs.ballTapAction
        if (action == null) openPanel(side) else launcher.launch(ActionItem(getString(action.labelRes), action))
    }

    /** Lets go of a panel pulled out by a finger, moving sideways at [velocityX]. */
    private fun releasePanel(velocityX: Float) {
        panel?.release(velocityX)
        updateTriggerVisibility()
    }

    private fun removeTrigger() {
        handle?.let { windowManager.removeView(it) }
        handle = null
        ball?.remove()
        ball = null
    }

    private fun addHandle() {
        val view = EdgeHandleView(
            this,
            onOpen = { rawX -> openPanel(prefs.side, heldAt = rawX.takeIf { prefs.followFinger }) },
            onDrag = { rawX -> panel?.drag(rawX) },
            onRelease = ::releasePanel,
            onMove = ::moveHandle,
            onMoveEnd = ::dropHandle,
        )
        handle = view
        applyHandleStyle(view)
        windowManager.addView(view, handleLayoutParams())
    }

    /** Follows a long-press drag of the handle: up and down, and over to whichever side the finger is nearer. */
    private fun moveHandle(rawX: Float, rawY: Float) {
        val view = handle ?: return
        val screen = windowManager.screenSize()
        val params = handleLayoutParams()
        val side = nearestSide(rawX, screen.x)
        params.gravity = Gravity.TOP or if (side == Side.LEFT) Gravity.LEFT else Gravity.RIGHT
        params.y = (rawY - params.height / 2f).roundToInt().coerceIn(0, (screen.y - params.height).coerceAtLeast(0))
        view.side = side
        windowManager.updateViewLayout(view, params)
        handleDrag = side to params.y
    }

    private fun dropHandle() {
        val (side, top) = handleDrag ?: return
        handleDrag = null
        val height = handleLayoutParams().height
        prefs.setHandlePlacement(side, handlePositionPercent(windowManager.screenSize().y, height, top))
    }

    private fun updateHandle() {
        val view = handle ?: return
        if (handleDrag != null) return
        applyHandleStyle(view)
        windowManager.updateViewLayout(view, handleLayoutParams())
    }

    private fun applyHandleStyle(view: EdgeHandleView) {
        view.side = prefs.side
        view.showStrip = prefs.showHandle
        view.accent = resolveAccent(this, prefs.accent, prefs.isDark(this))
    }

    private fun handleLayoutParams(): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val width = (prefs.handleWidthDp * density).toInt()
        val height = (prefs.handleHeightDp * density).toInt()
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or if (prefs.side == Side.LEFT) Gravity.LEFT else Gravity.RIGHT
            y = handleTop(windowManager.screenSize().y, height, prefs.handlePositionPercent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    /**
     * Opens the panel on [page], or by default on the page whose scene lists the app in front; with [heldAt] it
     * follows a finger at that screen x instead of sliding out.
     */
    private fun openPanel(side: Side, page: Int? = null, heldAt: Float? = null) {
        if (panel != null || (handle == null && ball == null)) return
        val start = SystemClock.uptimeMillis()
        warmUp?.remove()
        panel = panelWindow(side, page) { OpenTimes.add(SystemClock.uptimeMillis() - start) }.also { it.show(heldAt) }
        updateTriggerVisibility()
    }

    /**
     * Builds the panel once out of sight a little after the start, and throws it away. The first panel takes several
     * times as long as the later ones, as the code for it, the config, the icons and the app lists are all loaded with
     * it; this way they are there before the user opens it.
     */
    private suspend fun warmUp() {
        // Building the panel holds up the main thread for a moment, so not while SlideX's own screens are in use.
        do delay(WARM_UP_DELAY_MS) while (ownScreenInFront())
        withContext(Dispatchers.IO) { ConfigStore.get(this@PanelService) }
        if (panel != null || (handle == null && ball == null)) return
        warmUp = panelWindow(prefs.side, page = null, onShown = {}).also { it.show(invisible = true) }
        // Time for the cards to load what they show; it is kept for the panels to come.
        delay(WARM_UP_MS)
        warmUp?.remove()
    }

    private fun ownScreenInFront(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun panelWindow(side: Side, page: Int?, onShown: () -> Unit): PanelWindow {
        val store = ConfigStore.get(this)
        return PanelWindow(
            context = this,
            windowManager = windowManager,
            side = side,
            initialPage = page ?: store.config.value.scenePage(ActionAccessibilityService.foregroundPackage.value),
            widthFraction = prefs.panelWidthPercent / 100f,
            scrimAlpha = prefs.scrimPercent / 100f,
            blurBehind = prefs.panelBlur,
            seeThroughOnBrightness = prefs.brightnessSeeThrough,
            store = store,
            launcher = launcher,
            onOpenSettings = {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            onShown = onShown,
            onClosed = {
                warmUp = null
                panel = null
                updateTriggerVisibility()
            },
        )
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_MIN),
        )
        fun action(requestCode: Int, name: String) = PendingIntent.getService(
            this,
            requestCode,
            Intent(this, PanelService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_panel)
            .setOngoing(true)
        if (hidden) {
            // Counts down to the time the trigger comes back; a tap brings it back now.
            val show = action(2, ACTION_SHOW)
            builder.setContentTitle(getString(R.string.notification_hidden_title))
                .setContentText(getString(R.string.notification_hidden_text))
                .setContentIntent(show)
                .setWhen(hiddenUntil)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .addAction(notificationAction(getString(R.string.notification_action_show), show))
        } else {
            builder.setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setContentIntent(action(0, ACTION_OPEN_PANEL))
            if (handle != null || ball != null) {
                val label = getString(R.string.notification_action_hide, prefs.tempHideMinutes)
                builder.addAction(notificationAction(label, action(1, ACTION_HIDE)))
            }
        }
        return builder.build()
    }

    private fun notificationAction(title: String, intent: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat_panel), title, intent).build()

    companion object {
        private const val TAG = "PanelService"
        private const val CHANNEL_ID = "service"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_OPEN_PANEL = "io.github.alstarknight.slidex.OPEN_PANEL"
        private const val ACTION_HIDE = "io.github.alstarknight.slidex.HIDE_FOR_A_WHILE"
        private const val ACTION_SHOW = "io.github.alstarknight.slidex.SHOW_AGAIN"
        private const val EXTRA_PAGE = "page"
        private const val WARM_UP_DELAY_MS = 3000L
        private const val WARM_UP_MS = 1000L

        fun start(context: Context) {
            val intent = Intent(context, PanelService::class.java)
            try {
                if (Prefs(context).showNotification) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: IllegalStateException) {
                // Android can refuse to start services from the background; opening the app starts it again.
                Log.w(TAG, "Cannot start the service", e)
            }
        }

        /** Opens the panel on [page], e.g. to show a card that was just added outside it. */
        fun openPanel(context: Context, page: Int) {
            if (!Prefs(context).serviceEnabled) return
            val intent = Intent(context, PanelService::class.java).setAction(ACTION_OPEN_PANEL).putExtra(EXTRA_PAGE, page)
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot open the panel", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PanelService::class.java))
        }
    }
}
