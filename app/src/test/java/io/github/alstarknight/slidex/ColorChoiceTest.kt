package io.github.alstarknight.slidex

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.roundToIntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Everything that has a color of its own to pick takes it from the one color library. */
class ColorChoiceTest : UiTest() {

    private val switches = listOf(ActionItem("无线", Action.WIFI), ActionItem("蓝牙", Action.BLUETOOTH))

    private fun color(name: String): String =
        (ColorLibrary.SOLIDS + ColorLibrary.GRADIENTS + ColorLibrary.RAINBOWS + ColorLibrary.MATERIALS)
            .first { it.name == name }.value

    private fun editCard(title: String) {
        compose.onNodeWithText(title).performTouchInput { longClick() }
        waitForIdle()
    }

    private fun finishEditing() {
        compose.onAllNodes(hasContentDescription(text(R.string.edit_done))).onLast().performClick()
        waitForIdle()
    }

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** Shows another [group] of colors in one of the color choices on the screen, counted from the top. */
    private fun showGroup(choice: Int, group: Int) {
        compose.onAllNodes(hasText(text(group)) and isTab)[choice].performClick()
        waitForIdle()
    }

    /** The swatches called [name] on the screen, which may also be the name of a group. */
    private fun swatches(name: String): SemanticsNodeInteractionCollection =
        compose.onAllNodes(hasText(name) and hasClickAction() and !isTab)

    private fun pick(name: String) {
        swatches(name).onLast().performClick()
        waitForIdle()
    }

    /** What the panel looks like. */
    private fun picture(): Bitmap {
        val view = panel!!
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    /** The most colorful pixel in part of the picture. */
    private fun Bitmap.color(xs: IntRange, ys: IntRange): Int =
        xs.flatMap { x -> ys.map { y -> getPixel(x, y) } }.maxBy {
            val channels = listOf(Color.red(it), Color.green(it), Color.blue(it))
            channels.max() - channels.min()
        }

    /** That a gradient from red to blue goes from [start] to [end], neither of which is the pale color behind it. */
    private fun assertRainbow(start: Int, end: Int) {
        assertTrue("start: ${Accent.hex(start)}", Color.red(start) - Color.blue(start) > 50)
        assertTrue("end: ${Accent.hex(end)}", Color.blue(end) - Color.red(end) > 50)
    }

    @Test
    fun aTextTakesAGradientThatRunsOverIt() {
        showCards(TextCard("a", "文字", "早上好", textSize = 28))
        openPanel()
        editCard("早上好")
        showGroup(0, R.string.accent_group_rainbow)
        pick("彩虹")
        assertEquals(color("彩虹"), (cards().single() as TextCard).color)
        finishEditing()
        val text = compose.onNodeWithText("早上好").fetchSemanticsNode().boundsInWindow.roundToIntRect()
        val height = text.top until text.bottom
        val picture = picture()
        assertRainbow(
            picture.color(text.left until text.left + text.width / 5, height),
            picture.color(text.right - text.width / 5 until text.right, height),
        )
    }

    @Test
    fun cardsAndSwitchesTakeColorsOfEveryKind() {
        showCards(GridCard("a", "常用", switches))
        openPanel()
        editCard("常用")
        showGroup(0, R.string.accent_group_gradient)
        pick("霓虹")
        showGroup(1, R.string.accent_group_rainbow)
        pick("棉花糖")
        showGroup(2, R.string.accent_group_material)
        pick("欧泊")
        val style = cards().single().style
        assertEquals(
            listOf("霓虹", "棉花糖", "欧泊").map(::color),
            listOf(style.color, style.switchOnColor, style.switchOffColor),
        )
        // The chip before the colors goes back to the look of the other cards.
        swatches(text(R.string.style_default))[0].performClick()
        assertNull(cards().single().style.color)
    }

    @Test
    fun theBatteryBarTakesAGradient() {
        showCards(SystemCard("a", "电量", SystemKind.BATTERY))
        openPanel()
        editCard("电量")
        showGroup(1, R.string.accent_group_rainbow)
        pick("彩虹")
        showGroup(2, R.string.accent_group_material)
        pick("欧泊")
        assertEquals(color("彩虹"), cards().single().style.batteryColor)
        assertEquals(color("欧泊"), cards().single().style.batteryLowColor)
    }

    @Test
    fun theSettingsOfferTheSameColors() {
        openSettings()
        tap(R.string.page_theme)
        // The theme's own rows, above these choices, have the same colors.
        showGroup(0, R.string.accent_group_rainbow)
        pick("彩虹")
        assertEquals(color("彩虹"), prefs.appearance.backgroundColor)
        showGroup(2, R.string.accent_group_material)
        pick("欧泊")
        assertEquals(color("欧泊"), prefs.appearance.switchOffColor)
    }

    @Test
    fun aPageIsPaintedInTheGradientOfTheSettings() {
        prefs.appearance = Appearance(
            backgroundColor = color("彩虹"),
            switchOnColor = color("金色"),
            switchOffColor = color("银色"),
        )
        showCards(GridCard("a", "常用", switches))
        openPanel()
        compose.onNodeWithText("无线").assertIsDisplayed()
        val picture = picture()
        val rightEdge = picture.width - 10 until picture.width
        val bottom = picture.height - 210..picture.height - 200
        assertRainbow(picture.color(rightEdge, 200..210), picture.color(rightEdge, bottom))
    }

    @Test
    fun whatIsWrittenOnAColorCanBeRead() {
        fun card(color: String?) = SystemCard("a", "内存", SystemKind.STORAGE, style = CardStyle(color = color))
        showCards(card(null))
        openPanel()
        waitForText(text(R.string.storage_ram))
        tap(R.string.edit_start)
        val hint = compose.onAllNodes(hasText("可用", substring = true), useUnmergedTree = true).onFirst()
        for (name in listOf("星空", "梦境", "彩虹", "银色", "藏青", "白色")) {
            prefs.appearance = Appearance(backgroundColor = color(name))
            showCards(card(color(name)))
            waitForIdle()
            val picture = picture()
            fun assertReads(text: SemanticsNodeInteraction) {
                val area = text.fetchSemanticsNode().boundsInWindow.roundToIntRect()
                val behind = picture.getPixel(area.left, area.top)
                val contrast = (area.left until area.right).maxOf { x ->
                    (area.top until area.bottom).maxOf { y -> contrast(picture.getPixel(x, y), behind) }
                }
                assertTrue("$name: $contrast", contrast > 2.5)
            }
            assertReads(compose.onNodeWithText(text(R.string.app_name)))
            assertReads(compose.onNodeWithText(text(R.string.page_edit_hint)))
            assertReads(compose.onNodeWithText(text(R.string.page_add_note_card), useUnmergedTree = true))
            assertReads(hint)
        }
    }

    @Test
    fun aColorMadeForOneThingIsThereForTheOthers() {
        showCards(GridCard("a", "常用", switches))
        openPanel()
        editCard("常用")
        showGroup(2, R.string.accent_group_mine)
        showGroup(1, R.string.accent_group_mine)
        swatches(text(R.string.accent_custom))[0].performClick()
        waitForIdle()
        compose.onNodeWithText(text(R.string.accent_new_title)).assertIsDisplayed()
        pick(text(R.string.accent_kind_solid))
        tap(R.string.done)
        val made = prefs.customColors.single()
        assertEquals(made.value, cards().single().style.switchOnColor)
        swatches(made.name)[0].assertIsSelected()
        swatches(made.name)[1].performClick()
        assertEquals(made.value, cards().single().style.switchOffColor)
    }

    @Test
    fun colorsOfEarlierVersionsAreStillPicked() {
        val style = CardStyle(color = "#3E63DD", switchOnColor = "#F29900", switchOffColor = "oops")
        showCards(GridCard("a", "常用", switches, style = style))
        openPanel()
        editCard("常用")
        swatches("靛蓝").assertCountEquals(1).onFirst().assertIsSelected()
        swatches(text(R.string.accent_current)).assertCountEquals(1).onFirst().assertIsSelected()
        // What is no color counts as none.
        swatches(text(R.string.style_default)).onLast().assertIsSelected()
    }
}
