package io.github.alstarknight.slidex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Dragging a whole card to another page, on a screen of a phone's size. */
@Config(qualifiers = "zh-rCN-w393dp-h800dp-xhdpi")
class OtherPageTest : UiTest() {

    private var finger = Offset.Zero

    /** Opens a panel with the notes [pages], a letter each. */
    private fun openPages(vararg pages: String) {
        store.update { PanelConfig(pages = pages.map { page -> Page(page.map { NoteCard("$it", "便签$it") }) }) }
        openPanel()
    }

    private fun editPages(vararg pages: String) {
        openPages(*pages)
        tap(R.string.edit_start)
    }

    private fun assertPages(vararg pages: String) =
        assertEquals(pages.toList(), store.config.value.pages.map { page -> page.cards.joinToString("") { it.id } })

    /** That page [number] is in view, of [count]. */
    private fun assertInView(number: Int, count: Int) =
        compose.onNodeWithText("$number / $count").assertIsDisplayed()

    private fun assertShown(card: Char) = compose.onNodeWithText("便签$card").assertIsDisplayed()

    private fun top(card: Char): Dp = compose.onNodeWithText("便签$card").getUnclippedBoundsInRoot().top

    /** Swipes up or down in the middle of the panel, or sideways on the hint above the cards. */
    private fun swipe(dx: Dp = 0.dp, dy: Dp = 0.dp) {
        compose.onRoot().performTouchInput {
            val from = if (dx == 0.dp) center else Offset(centerX, 90.dp.toPx())
            swipe(from, from + Offset(dx.toPx(), dy.toPx()))
        }
        waitForIdle()
    }

    /** Puts the finger on a card's handle. From then on it moves on the whole panel, as the handle leaves the screen. */
    private fun pickUp(card: Char) {
        val handle = hasContentDescription(text(R.string.card_drag)) and hasAnySibling(hasText("便签$card"))
        finger = compose.onNode(handle).fetchSemanticsNode().boundsInRoot.center
        // While something is dragged the panel never gets idle.
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(FINGER, finger) }
    }

    /** Moves the finger a little every frame, and then holds it still for [hold] milliseconds. */
    private fun move(dx: Dp = 0.dp, dy: Dp = 0.dp, hold: Long = 0) {
        repeat(STEPS) {
            compose.onRoot().performTouchInput {
                finger += Offset(dx.toPx() / STEPS, dy.toPx() / STEPS)
                moveTo(FINGER, finger)
            }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(hold)
    }

    private fun toRightEdge(hold: Long = ONE_TURN) = move(dx = 30.dp, hold = hold)

    private fun toLeftEdge(hold: Long = ONE_TURN) = move(dx = (-310).dp, hold = hold)

    private fun letGo() {
        compose.onRoot().performTouchInput { up(FINGER) }
        settle()
    }

    private fun settle() {
        compose.mainClock.autoAdvance = true
        waitForIdle()
    }

    @Test
    fun aCardHeldAtTheRightGoesToTheNextPage() {
        editPages("ab", "cd")
        pickUp('a')
        toRightEdge()
        assertInView(2, 2)
        letGo()
        assertPages("b", "acd")
        assertInView(2, 2)
        assertShown('a')
    }

    @Test
    fun aCardHeldAtTheLeftGoesToThePageBefore() {
        editPages("ab", "cd")
        pickUp('b')
        toRightEdge()
        letGo()
        assertPages("a", "cbd")
        pickUp('d')
        toLeftEdge()
        assertInView(1, 2)
        letGo()
        assertPages("ad", "cb")
    }

    @Test
    fun theCardGoesWhereTheFingerDoes() {
        editPages("a", "bcd", "e")
        pickUp('a')
        toRightEdge()
        val row = top('d') - top('c')
        // Going down along the side and waiting there is no wish to go on to a further page.
        move(dy = row * 2, hold = ONE_TURN)
        assertInView(2, 3)
        letGo()
        assertPages("", "bcad", "e")
        // Nor is it at the left, where the finger came all the way from the right.
        pickUp('b')
        toRightEdge()
        toLeftEdge()
        move(dy = row, hold = ONE_TURN)
        assertInView(2, 3)
        letGo()
        assertPages("", "cbad", "e")
    }

    @Test
    fun theCardGoesInWhereALongPageIsScrolledTo() {
        editPages("ab", "cdefghijklmn")
        swipe(dx = (-150).dp)
        swipe(dy = (-200).dp)
        swipe(dx = 150.dp)
        pickUp('a')
        toRightEdge()
        letGo()
        val shown = "acdefghijklmn".filter { compose.onAllNodesWithText("便签$it").fetchSemanticsNodes().isNotEmpty() }
        val inOrder = shown.toList().sortedBy(::top).joinToString("")
        assertEquals("the page stayed where it was: $inOrder", -1, inOrder.indexOf('c'))
        assertTrue("the card went in there: $inOrder", 'a' in inOrder)
        assertPages("b", "cdefghijklmn".replace(inOrder.replace("a", ""), inOrder))
    }

    @Test
    fun theCardIsInSightOnAPageScrolledToItsOptions() {
        editPages("ab", "cd")
        swipe(dx = (-150).dp)
        repeat(3) { swipe(dy = (-300).dp) }
        compose.onNodeWithText("便签d").assertDoesNotExist()
        swipe(dx = 150.dp)
        pickUp('a')
        toRightEdge()
        assertShown('a')
        letGo()
        assertPages("b", "cda")
    }

    @Test
    fun keptStillTheCardGoesOnToFurtherPages() {
        editPages("ab", "c", "d")
        pickUp('a')
        toRightEdge(hold = 2 * ONE_TURN)
        assertInView(3, 3)
        letGo()
        assertPages("b", "c", "ad")
    }

    @Test
    fun aCardGoesThereAndBack() {
        editPages("ab", "c")
        pickUp('b')
        toRightEdge()
        assertInView(2, 2)
        toLeftEdge()
        assertInView(1, 2)
        letGo()
        assertPages("ab", "c")
    }

    @Test
    fun theOnlyCardGoesToAnEmptyPage() {
        editPages("a", "")
        pickUp('a')
        toRightEdge()
        letGo()
        assertPages("", "a")
        assertShown('a')
    }

    @Test
    fun theCardStaysOnItsPageWhenLetGoTooEarly() {
        editPages("ab", "c")
        pickUp('a')
        toRightEdge(hold = 200)
        letGo()
        assertPages("ab", "c")
        assertInView(1, 2)
    }

    @Test
    fun lettingGoDoesNotStopThePage() {
        editPages("ab", "c")
        pickUp('a')
        toRightEdge(hold = 0)
        compose.mainClock.advanceTimeUntil { compose.onAllNodesWithText("便签c").fetchSemanticsNodes().isNotEmpty() }
        letGo()
        assertPages("b", "ac")
        assertInView(2, 2)
        assertShown('a')
    }

    @Test
    fun thereIsNothingBeforeTheFirstPageAndAfterTheLast() {
        editPages("ab", "c")
        pickUp('a')
        toLeftEdge()
        letGo()
        assertPages("ab", "c")
        pickUp('b')
        toRightEdge(hold = 3 * ONE_TURN)
        letGo()
        assertPages("a", "cb")
    }

    @Test
    fun aFingerThatDriftsToTheSideTurnsNoPage() {
        editPages("abcde", "f")
        pickUp('a')
        move(dx = 30.dp, dy = top('d') - top('a'), hold = ONE_TURN)
        assertInView(1, 2)
        // It has to go away from the side and come back.
        move(dx = (-30).dp)
        move(dx = 30.dp, hold = ONE_TURN)
        assertInView(2, 2)
        letGo()
        assertPages("bcde", "fa")
    }

    @Test
    fun onlyTheFingerWithTheCardMovesIt() {
        editPages("ab", "c")
        // The hand rests on the screen all the time, and another finger touches it for a moment.
        compose.onRoot().performTouchInput { down(HAND, bottomCenter) }
        pickUp('a')
        toRightEdge()
        compose.onRoot().performTouchInput { down(OTHER_FINGER, topCenter) }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { up(OTHER_FINGER) }
        move(dy = 200.dp)
        letGo()
        assertPages("b", "ca")
        compose.onRoot().performTouchInput { up(HAND) }
    }

    @Test
    fun aCardGoesBackWhenAndroidTakesTheTouch() {
        editPages("ab", "c")
        pickUp('a')
        toRightEdge()
        compose.onRoot().performTouchInput { cancel() }
        settle()
        assertPages("ab", "c")
    }

    @Test
    fun aCardHeldAtTheBottomGoesToTheEndOfTheOtherPage() {
        editPages("ab", "cdefghijklmn")
        pickUp('a')
        toRightEdge()
        move(dy = 780.dp - top('a'), hold = 8000)
        letGo()
        assertPages("b", "cdefghijklmna")
        assertShown('a')
    }

    // The card's options are longer than a phone's screen.
    @Config(qualifiers = "zh-rCN-w393dp-h2500dp-xhdpi")
    @Test
    fun aCardEditedOnItsOwnIsStillEditedOnTheOtherPage() {
        openPages("ab", "cd")
        val half = CardStyle(CardWidth.HALF)
        store.update { it.setCardStyle("c") { half }.setCardStyle("d") { half } }
        compose.onNodeWithText("便签a").performTouchInput { longClick() }
        waitForIdle()
        pickUp('a')
        // The button to finish is between the handle and the side.
        move(dx = 60.dp, hold = ONE_TURN)
        assertTrue("cards side by side make room", top('d') > top('c'))
        letGo()
        assertPages("b", "acd")
        compose.onNodeWithText(text(R.string.card_width)).assertExists()
    }

    private companion object {
        const val STEPS = 20
        const val FINGER = 1
        const val HAND = 2
        const val OTHER_FINGER = 3

        /** Long enough for a page to turn, and too short for the one after it. */
        const val ONE_TURN = 900L
    }
}
