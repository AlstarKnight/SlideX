package io.github.alstarknight.slidex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** Dragging cards and icons on a page that is longer than the screen. */
@Config(qualifiers = "zh-rCN-w393dp-h800dp-xhdpi")
class LongPageTest : UiTest() {

    private fun editPage(vararg cards: Card) {
        showCards(*cards)
        openPanel()
        tap(R.string.edit_start)
    }

    private fun notes(count: Int) = Array<Card>(count) { NoteCard("$it", "便签$it") }

    private fun top(text: String): Dp = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    private fun handle(title: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription(text(R.string.card_drag)) and hasAnySibling(hasText(title)))

    private fun icon(label: String): SemanticsNodeInteraction =
        compose.onNodeWithText(label, useUnmergedTree = true)

    /**
     * Drags by [dy], a little every frame, after pressing for [press] milliseconds and holding still for [hold] more
     * before letting go. Every step is a gesture of its own: within one, the page is not drawn again. While something
     * is dragged the page never gets idle.
     */
    private fun SemanticsNodeInteraction.drag(dy: Dp, press: Long = 0, hold: Long = 0) {
        compose.mainClock.autoAdvance = false
        performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(press)
        repeat(STEPS) {
            performTouchInput { moveBy(Offset(0f, dy.toPx() / STEPS)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(hold)
        performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        waitForIdle()
    }

    /** Drags to just above the bottom of the screen, or just below the header, and stays there for a while. */
    private fun SemanticsNodeInteraction.dragToEdge(bottom: Boolean, press: Long = 0) =
        drag((if (bottom) 780.dp else 120.dp) - getUnclippedBoundsInRoot().top, press, hold = 8000)

    private fun order() = cards().map { it.id }

    @Test
    fun theFirstCardMovesOnlyAsFarAsItIsDragged() {
        editPage(*notes(10))
        val before = top("便签0")
        handle("便签0").drag(top("便签1") - before)
        assertEquals(listOf("1", "0", "2", "3", "4", "5", "6", "7", "8", "9"), order())
        assertEquals("the page stayed where it was", before, top("便签1"))
    }

    @Test
    fun aCardHeldAtTheBottomGoesToTheEndOfThePage() {
        editPage(*notes(10))
        handle("便签1").dragToEdge(bottom = true)
        assertEquals(listOf("0", "2", "3", "4", "5", "6", "7", "8", "9", "1"), order())
        compose.onNodeWithText("便签1").assertIsDisplayed()
    }

    @Test
    fun aCardHeldAtTheTopGoesToTheStartOfThePage() {
        editPage(*notes(10))
        compose.onNodeWithText("便签4").drag((-600).dp)
        handle("便签7").dragToEdge(bottom = false)
        assertEquals(listOf("7", "0", "1", "2", "3", "4", "5", "6", "8", "9"), order())
        compose.onNodeWithText("便签7").assertIsDisplayed()
    }

    @Test
    fun aCardIsDraggedPastOneTallerThanTheScreen() {
        val apps = GridCard("many", "很多", List(80) { ActionItem("第 $it", Action.LOCK_SCREEN) })
        editPage(NoteCard("a", "上面"), apps, NoteCard("b", "下面"))
        handle("上面").dragToEdge(bottom = true)
        assertEquals(listOf("many", "b", "a"), order())
        handle("上面").dragToEdge(bottom = false)
        assertEquals(listOf("a", "many", "b"), order())
    }

    @Test
    fun aCardStaysUnderTheFingerWhileItsPlaceIsOffTheScreen() {
        val apps = GridCard("many", "很多", List(45) { ActionItem("第 $it", Action.LOCK_SCREEN) })
        editPage(NoteCard("a", "上面"), apps, NoteCard("b", "下面"))
        handle("上面").drag(560.dp)
        assertEquals(listOf("many", "a", "b"), order())
    }

    @Test
    fun anIconIsDraggedToRowsThatAreOffTheScreen() {
        val apps = List(80) { ActionItem("第 $it", Action.LOCK_SCREEN) }
        editPage(NoteCard("a", "上面"), GridCard("many", "很多", apps), NoteCard("b", "下面"))
        fun items() = (cards()[1] as GridCard).items
        icon("第 1").dragToEdge(bottom = true, press = LONG_PRESS)
        assertEquals("the same place in the last row", 77, items().indexOf(apps[1]))
        icon("第 1").assertIsDisplayed()
        icon("第 1").dragToEdge(bottom = false, press = LONG_PRESS)
        assertEquals(apps, items())
        assertEquals("the cards stayed", listOf("a", "many", "b"), order())
    }

    private companion object {
        const val STEPS = 20
        const val LONG_PRESS = 1000L
    }
}
