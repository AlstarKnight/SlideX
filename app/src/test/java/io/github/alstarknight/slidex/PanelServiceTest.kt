package io.github.alstarknight.slidex

import android.app.NotificationManager
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** The edge strip and the floating icon that open the panel, and what the service does with their windows. */
class PanelServiceTest : UiTest() {

    private val screenWidth get() = app.resources.displayMetrics.widthPixels.toFloat()

    /** Moves a finger over [view] through the screen's [xs], and lifts it where it has rested for a moment. */
    private fun drag(view: View, vararg xs: Float) {
        var time = 0L
        fun send(action: Int, x: Float) {
            time += 50
            view.dispatchTouchEvent(MotionEvent.obtain(0, time, action, x, 500f, 0))
            waitForIdle()
        }
        send(MotionEvent.ACTION_DOWN, xs.first())
        xs.drop(1).forEach { send(MotionEvent.ACTION_MOVE, it) }
        repeat(4) { send(MotionEvent.ACTION_MOVE, xs.last()) }
        send(MotionEvent.ACTION_UP, xs.last())
    }

    /** Taps the button in the service's notification. */
    private fun tapNotificationButton() {
        val notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        notification.actions.single().actionIntent.send()
        deliverServiceStart()
    }

    @Test
    fun aSwipeFromTheEdgePullsThePanelOut() {
        startService()
        drag(overlays.single(), screenWidth - 5, screenWidth * 0.8f, screenWidth * 0.2f)
        assertNotNull(panel)
        compose.onNodeWithText(text(R.string.default_card_apps)).assertIsDisplayed()
    }

    @Test
    fun aPanelPulledOutOnlyALittleGoesBack() {
        startService()
        drag(overlays.single(), screenWidth - 5, screenWidth * 0.8f)
        assertNull(panel)
        assertEquals("the edge strip", View.VISIBLE, overlays.single().visibility)
    }

    @Test
    fun theFloatingIconOpensThePanel() {
        prefs.triggerMode = TriggerMode.BALL
        startService()
        val icon = overlays.single()
        icon.performClick()
        waitForIdle()
        compose.onNodeWithText(text(R.string.default_card_apps)).assertIsDisplayed()
        assertEquals("the icon under the panel", View.GONE, icon.visibility)
        pressBack()
        assertEquals(View.VISIBLE, icon.visibility)
        drag(icon, screenWidth - 50, screenWidth * 0.5f, screenWidth * 0.2f)
        assertNotNull(panel)
    }

    @Test
    fun aLongPressOnTheFloatingIconShowsItsShortcuts() {
        prefs.triggerMode = TriggerMode.BALL
        prefs.ballMenu = mapOf(Direction.UP to installApp("地图", "com.example.maps"))
        startService()
        overlays.single().performLongClick()
        waitForIdle()
        compose.onNode(hasClickAction() and hasAnySibling(hasText("地图")), useUnmergedTree = true).performClick()
        waitForIdle()
        assertEquals("com.example.maps", shadowOf(app).nextStartedActivity.component?.packageName)
        assertEquals("only the icon is left", 1, overlays.size)
    }

    @Test
    fun theNotificationHidesEverythingForAWhile() {
        prefs.tempHideMinutes = 5
        openPanel()
        tapNotificationButton()
        assertTrue(overlays.isEmpty())
        // The same button now brings it back early.
        tapNotificationButton()
        assertEquals("the edge strip", View.VISIBLE, overlays.single().visibility)
    }

    @Test
    fun aPanelIsBuiltOutOfSightBeforeTheFirstOpening() {
        startService()
        assertNull(panel)
        pass(Duration.ofSeconds(3))
        waitFor { panel != null }
        assertEquals(View.INVISIBLE, panel?.visibility)
        pass(Duration.ofSeconds(1))
        assertNull(panel)
        assertEquals("the edge strip", View.VISIBLE, overlays.single().visibility)
    }

    @Test
    fun noPanelIsBuiltWhileSlideXIsInUse() {
        setOwnScreenInFront(true)
        startService()
        pass(Duration.ofSeconds(3))
        // It would be there a moment later, as the config is read off the main thread first.
        repeat(20) {
            Thread.sleep(10)
            pass(Duration.ofMillis(10))
            assertNull(panel)
        }
        setOwnScreenInFront(false)
        pass(Duration.ofSeconds(3))
        waitFor { panel != null }
    }

    @Test
    fun aPanelOpenedMeanwhileTakesThePlaceOfTheOneOutOfSight() {
        startService()
        pass(Duration.ofSeconds(3))
        waitFor { panel != null }
        openPanel()
        assertEquals("the edge strip and one panel", 2, overlays.size)
        assertEquals(View.VISIBLE, panel?.visibility)
        // The one out of sight would be gone by now; the open one stays.
        pass(Duration.ofSeconds(2))
        assertNotNull(panel)
    }
}
