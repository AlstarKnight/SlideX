package io.github.alstarknight.slidex

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.Process
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inspector.WindowInspector
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.allViews
import androidx.test.espresso.IdlingRegistry
import androidx.test.espresso.IdlingResource
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder
import org.robolectric.shadows.ShadowUsageStatsManager.UsageStatsBuilder

/**
 * Runs SlideX itself on Robolectric, as on a phone in Chinese that lets it draw over other apps and see their use. The
 * panel is opened by its service in its real overlay window. The screen is so tall that nothing has to be scrolled to.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "zh-rCN-w393dp-h2500dp-xhdpi")
abstract class UiTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    protected val app: Application get() = RuntimeEnvironment.getApplication()
    protected val prefs get() = Prefs(app)
    protected val store get() = ConfigStore.get(app)
    private var service: ServiceController<PanelService>? = null
    private var activity: ActivityController<MainActivity>? = null

    @Before
    fun setUpPhone() {
        // Every test starts as a fresh install, but these outlive a test.
        ConfigStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val lastLoaded = Class.forName("io.github.alstarknight.slidex.RememberLoadedKt").getDeclaredField("lastLoaded")
        (lastLoaded.apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()

        ShadowSettings.setCanDrawOverlays(true)
        shadowOf(app.getSystemService(AppOpsManager::class.java))
            .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        prefs.serviceEnabled = true
        setOwnScreenInFront(false)
        IdlingRegistry.getInstance().register(Drawing)
    }

    @After
    fun closeEverything() {
        checkWindows()
        activity?.close()
        service?.destroy()
        IdlingRegistry.getInstance().unregister(Drawing)
    }

    protected fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    /** Whether Android says that one of SlideX's own screens is in front, or only its service is running. */
    protected fun setOwnScreenInFront(inFront: Boolean) {
        val process = RunningAppProcessInfo(app.packageName, Process.myPid(), emptyArray())
        process.importance = if (inFront) {
            RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } else {
            RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        }
        shadowOf(app.getSystemService(ActivityManager::class.java)).setProcesses(listOf(process))
    }

    /** Installs an app with a launcher icon called [label]. */
    protected fun installApp(label: String, packageName: String): AppItem {
        val activity = ComponentName(packageName, "$packageName.Main")
        val packages = shadowOf(app.packageManager)
        packages.addActivityIfNotPresent(activity).nonLocalizedLabel = label
        packages.addIntentFilterForActivity(
            activity,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                addCategory(Intent.CATEGORY_DEFAULT)
            },
        )
        return AppItem(label, activity.packageName, activity.className)
    }

    /** Puts [item] in the usage history: in front for [minutes] minutes until [minutesAgo] minutes ago. */
    protected fun use(item: AppItem, minutes: Int, minutesAgo: Int) {
        val end = System.currentTimeMillis() - minutesAgo * 60_000L
        val start = end - minutes * 60_000L
        val usage = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        usage.addUsageStats(
            UsageStatsManager.INTERVAL_BEST,
            UsageStatsBuilder.newBuilder().setPackageName(item.packageName).setFirstTimeStamp(start)
                .setLastTimeStamp(end).setLastTimeUsed(end).setTotalTimeInForeground(end - start).build(),
        )
        fun addEvent(time: Long, type: Int) = usage.addEvent(
            EventBuilder.buildEvent().setPackage(item.packageName).setTimeStamp(time).setEventType(type).build(),
        )
        addEvent(start, UsageEvents.Event.ACTIVITY_RESUMED)
        addEvent(end, UsageEvents.Event.ACTIVITY_PAUSED)
    }

    /** Makes the panel one page with [cards]. */
    protected fun showCards(vararg cards: Card) = store.update { PanelConfig(pages = listOf(Page(cards.toList()))) }

    /** The cards of the first page. */
    protected fun cards(): List<Card> = store.config.value.pages[0].cards

    protected fun startService() {
        service = Robolectric.buildService(PanelService::class.java).create().apply { get().onStartCommand(null, 0, 1) }
    }

    /** Hands the service what it was last started with, as Android would. */
    protected fun deliverServiceStart() {
        service!!.get().onStartCommand(shadowOf(app).nextStartedService, 0, 2)
        waitForIdle()
    }

    /** Opens the panel the way the quick settings tile does. */
    protected fun openPanel() {
        if (service == null) startService()
        PanelService.openPanel(app, page = 0)
        deliverServiceStart()
    }

    protected fun openSettings(): ActivityController<MainActivity> {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        activity = controller
        waitForIdle()
        return controller
    }

    /** SlideX's windows over other apps: the edge strip or the floating icon, and the panel while it is open. */
    protected val overlays: List<View>
        get() = WindowInspector.getGlobalWindowViews()
            .filter { it.windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY }

    /** The panel's window, or null while there is none. */
    protected val panel: View? get() = overlays.firstOrNull { it is FrameLayout }

    /** What the panel looks like. */
    protected fun picture(): Bitmap {
        val view = panel!!
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    /** Presses back in the panel. */
    protected fun pressBack() {
        panel!!.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        waitForIdle()
    }

    /** What can be tapped and shows [label], as its text or as the name of its icon. */
    protected fun button(label: String): SemanticsNodeInteraction =
        compose.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction())

    protected fun tap(label: String) {
        button(label).performClick()
        waitForIdle()
        checkWindows()
    }

    protected fun tap(@StringRes label: Int) = tap(text(label))

    /** Opens the settings of the card that shows [text], with a long press on that. */
    protected fun editCard(text: String) {
        compose.onNodeWithText(text).performTouchInput { longClick() }
        waitForIdle()
    }

    /** One of the pages of a card's settings, which are open if it is there. */
    protected fun tab(tab: CardTab): SemanticsNodeInteraction = compose.onNode(hasText(text(tab.label)) and isTab)

    protected fun showTab(tab: CardTab) {
        tab(tab).performClick()
        waitForIdle()
    }

    protected val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** Ends all editing with the button in the header; a card's settings have one of the same name below it. */
    protected fun finishEditing() {
        compose.onAllNodes(hasContentDescription(text(R.string.edit_done))).onFirst().performClick()
        waitForIdle()
    }

    /** Lets everything that goes on finish. With nothing on the screen, Compose would wait 2 seconds for something. */
    protected fun waitForIdle() {
        shadowOf(Looper.getMainLooper()).idle()
        if (composeRoots().isNotEmpty()) compose.waitForIdle()
    }

    /** Lets [time] pass for the service. */
    protected fun pass(time: Duration) = shadowOf(Looper.getMainLooper()).idleFor(time)

    /** Waits for something that takes work off the main thread. */
    protected fun waitFor(condition: () -> Boolean) = compose.waitUntil(WAIT_MS) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    protected fun waitForText(text: String) =
        waitFor { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    /**
     * A dialog has a window of its own, which only an activity can open: from the panel, whose window is the
     * service's, it crashes the app on a phone. Robolectric lets it through, so it is looked for here.
     */
    private fun checkWindows() {
        if (activity != null) return
        val types = WindowInspector.getGlobalWindowViews().map { it.windowType }
        assertTrue("window types: $types", types.none { it <= WindowManager.LayoutParams.LAST_APPLICATION_WINDOW })
    }

    private val View.windowType get() = (layoutParams as WindowManager.LayoutParams).type

    private companion object {
        const val WAIT_MS = 10_000L
    }
}

/** The parts of all windows that are made with Compose. */
private fun composeRoots(): List<ViewRootForTest> =
    WindowInspector.getGlobalWindowViews().flatMap { it.allViews }.filterIsInstance<ViewRootForTest>()

/**
 * What drawing does on a phone besides the picture: it finishes the layouts. Robolectric doesn't draw, and without this
 * a dialog with a text field never gets idle.
 */
private object Drawing : IdlingResource {
    override fun getName() = "drawing"

    override fun isIdleNow(): Boolean {
        Snapshot.sendApplyNotifications()
        composeRoots().filter { it.view.isLaidOut }.forEach { it.measureAndLayoutForTest() }
        return true
    }

    override fun registerIdleTransitionCallback(callback: IdlingResource.ResourceCallback?) = Unit
}
