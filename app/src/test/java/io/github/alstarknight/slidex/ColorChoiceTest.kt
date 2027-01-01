package io.github.alstarknight.slidex

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.BatteryManager
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import kotlin.math.abs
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

    private val red = Accent.parse(color("红色"))!!.colors.single()

    /** Opens the colors in the settings of the card that shows [text]. */
    private fun editColors(text: String) {
        editCard(text)
        showTab(CardTab.COLORS)
    }

    /** Shows another [group] of colors in one of the color choices on the screen, counted from the top. */
    private fun showGroup(group: Int, choice: Int = 0) {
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

    /** The most colorful pixel in part of the picture. */
    private fun Bitmap.color(xs: IntRange, ys: IntRange): Int =
        xs.flatMap { x -> ys.map { y -> getPixel(x, y) } }.maxBy(::chroma)

    private fun area(node: SemanticsNodeInteraction): IntRect =
        node.fetchSemanticsNode().boundsInWindow.roundToIntRect()

    private fun area(text: String): IntRect = area(compose.onNodeWithText(text, useUnmergedTree = true))

    /** The most colorful pixel of [text] on the screen. */
    private fun colorOf(text: String): Int {
        val area = area(text)
        return picture().color(area.left until area.right, area.top until area.bottom)
    }

    /** How much of the color in [rgb] is not grey, 0 to 255. */
    private fun chroma(rgb: Int): Int =
        listOf(Color.red(rgb), Color.green(rgb), Color.blue(rgb)).let { it.max() - it.min() }

    /** That [rgb] is [expected], give or take what the edges of letters blur. */
    private fun assertColor(expected: Int, rgb: Int) {
        val off = listOf(16, 8, 0).maxOf { abs((rgb shr it and 0xFF) - (expected shr it and 0xFF)) }
        assertTrue("${Accent.hex(rgb)} is not ${Accent.hex(expected)}", off < 12)
    }

    /** That the gradient 彩虹 goes from one end of [text] to the other. */
    private fun assertRainbowOver(text: String) {
        val area = area(text)
        val height = area.top until area.bottom
        val picture = picture()
        assertRainbow(
            picture.color(area.left until area.left + area.width / 5, height),
            picture.color(area.right - area.width / 5 until area.right, height),
        )
    }

    /** That what [node] says stands out from what is behind it, with a contrast of more than [least]. */
    private fun assertReads(name: String, node: SemanticsNodeInteraction, picture: Bitmap, least: Double = 2.5) {
        val area = area(node)
        val behind = picture.getPixel(area.left, area.top)
        val contrast = (area.left until area.right).maxOf { x ->
            (area.top until area.bottom).maxOf { y -> contrast(picture.getPixel(x, y), behind) }
        }
        assertTrue("$name: $contrast", contrast > least)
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
        editColors("早上好")
        showGroup(R.string.accent_group_rainbow)
        pick("彩虹")
        assertEquals(color("彩虹"), (cards().single() as TextCard).color)
        finishEditing()
        assertRainbowOver("早上好")
    }

    @Suppress("DEPRECATION")
    @Test
    fun theTitleAndTheTextsUnderItTakeAColorEach() {
        app.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, 64)
                .putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING),
        )
        showCards(SystemCard("a", "电量", SystemKind.BATTERY))
        openPanel()
        val texts = listOf("64%", text(R.string.battery_charging))
        assertTrue("grey at first", (texts + "电量").all { chroma(colorOf(it)) < 12 })
        editColors("电量")
        tap(R.string.color_of_text)
        pick("红色")
        finishEditing()
        texts.forEach { assertColor(red, colorOf(it)) }
        assertTrue("not the title", chroma(colorOf("电量")) < 12)
        editColors("电量")
        tap(R.string.color_of_title)
        showGroup(R.string.accent_group_gradient)
        pick("星空")
        finishEditing()
        texts.forEach { assertColor(red, colorOf(it)) }
        val title = colorOf("电量")
        assertTrue("the title is ${Accent.hex(title)}", Color.blue(title) - Color.red(title) > 50)
        assertEquals(CardStyle(titleColor = color("星空"), textColor = color("红色")), cards().single().style)
        editColors("电量")
        for (one in listOf(R.string.color_of_title, R.string.color_of_text)) {
            tap(one)
            showGroup(R.string.accent_group_rainbow)
            tap(R.string.style_default)
        }
        assertEquals(CardStyle(), cards().single().style)
    }

    @Test
    fun aGradientRunsOverTheTitleAndOverEachTextUnderIt() {
        use(installApp("地图", "com.example.maps"), minutes = 30, minutesAgo = 5)
        HitokotoCache.put(Hitokoto("山重水复疑无路", "游山西村", "陆游"), System.currentTimeMillis())
        val style = CardStyle(titleColor = color("彩虹"), textColor = color("彩虹"))
        showCards(
            GridCard("a", "图标", listOf(ActionItem("锁定屏幕", Action.LOCK_SCREEN)), style = style),
            HitokotoCard("b", "一言", style = style),
            SystemCard("c", "声音", SystemKind.VOLUME, style = style),
            SystemCard("d", "空间", SystemKind.STORAGE, style = style),
            ScreenTimeCard("e", "今日使用", style = style),
        )
        openPanel()
        waitForText(text(R.string.storage_ram))
        waitForText("地图")
        val texts = listOf(
            "锁定屏幕", "山重水复疑无路", "—— 陆游「游山西村」", text(R.string.volume_media), text(R.string.storage_ram),
            text(R.string.screen_time_total, text(R.string.duration_minutes, 30)), "地图",
        )
        (cards().map { it.title } + texts).forEach(::assertRainbowOver)
    }

    @Test
    fun whatIsNoTextOfTheCardKeepsItsColor() {
        val style = CardStyle(textColor = color("红色"))
        showCards(
            GridCard("a", "常用", listOf(LinkItem("网址", "https://example.com")), style = style),
            NoteCard("b", "便签", "买牛奶", style = style),
            NoteCard("c", "空的", style = style),
        )
        openPanel()
        assertColor(red, colorOf("网址"))
        assertColor(red, colorOf("买牛奶"))
        // The letter on a badge goes with the badge.
        assertTrue("the letter", chroma(colorOf("网")) < chroma(colorOf("网址")) / 2)
        // What an empty note says does not look like something written in it.
        val hint = chroma(colorOf(text(R.string.note_placeholder)))
        assertTrue("the hint: $hint", hint in chroma(colorOf("买牛奶")).let { it / 2..it * 3 / 4 })
    }

    @Test
    fun cardsAndSwitchesTakeColorsOfEveryKind() {
        showCards(GridCard("a", "常用", switches))
        openPanel()
        editColors("常用")
        showGroup(R.string.accent_group_gradient)
        pick("霓虹")
        tap(R.string.color_of_switch_on)
        showGroup(R.string.accent_group_rainbow)
        pick("棉花糖")
        tap(R.string.color_of_switch_off)
        showGroup(R.string.accent_group_material)
        pick("欧泊")
        val style = cards().single().style
        assertEquals(
            listOf("霓虹", "棉花糖", "欧泊").map(::color),
            listOf(style.color, style.switchOnColor, style.switchOffColor),
        )
        // Each shows its own color, and the chip before the colors goes back to the look of the other cards.
        tap(R.string.color_of_card)
        swatches("霓虹").assertCountEquals(1).onFirst().assertIsSelected()
        tap(R.string.style_default)
        assertNull(cards().single().style.color)
    }

    @Test
    fun theBatteryBarTakesAGradient() {
        showCards(SystemCard("a", "电量", SystemKind.BATTERY))
        openPanel()
        editColors("电量")
        tap(R.string.color_of_battery)
        showGroup(R.string.accent_group_rainbow)
        pick("彩虹")
        tap(text(R.string.color_of_low_battery, LOW_BATTERY_PERCENT))
        showGroup(R.string.accent_group_material)
        pick("欧泊")
        assertEquals(color("彩虹"), cards().single().style.batteryColor)
        assertEquals(color("欧泊"), cards().single().style.batteryLowColor)
    }

    @Test
    fun theSettingsOfferTheSameColors() {
        openSettings()
        tap(R.string.page_theme)
        // The theme's own rows, above these choices, have the same colors.
        showGroup(R.string.accent_group_rainbow, choice = 0)
        pick("彩虹")
        assertEquals(color("彩虹"), prefs.appearance.backgroundColor)
        showGroup(R.string.accent_group_material, choice = 2)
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
        val button = compose.onNodeWithText(text(R.string.page_add_note_card), useUnmergedTree = true)
        val hint = compose.onAllNodes(hasText("可用", substring = true), useUnmergedTree = true).onFirst()
        for (name in listOf("星空", "梦境", "彩虹", "银色", "藏青", "白色")) {
            prefs.appearance = Appearance(backgroundColor = color(name))
            showCards(card(color(name)))
            waitForIdle()
            val picture = picture()
            assertReads(name, compose.onNodeWithText(text(R.string.app_name)), picture)
            assertReads(name, compose.onNodeWithText(text(R.string.page_edit_hint)), picture)
            assertReads(name, button, picture)
            assertReads(name, hint, picture)
        }
    }

    @Test
    fun whatIsWrittenOnASeeThroughCardCanBeRead() {
        HitokotoCache.put(Hitokoto("山重水复疑无路", "游山西村", "陆游"), System.currentTimeMillis())
        val night = BackgroundImages.file(app, "night.png")
        night.parentFile!!.mkdirs()
        val dark = Bitmap.createBitmap(90, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(16, 32, 64)) }
        night.outputStream().use { dark.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val cards = listOf(null, "紫色", "蓝色", "浅蓝", "藏青", "星空", "樱花").mapIndexed { i, name ->
            HitokotoCard("$i", "$name", style = CardStyle(color = name?.let(::color)))
        }
        // The last ones have a color from the settings or a picture that does not go with their own light or dark.
        val pages = listOf(
            PageStyle(darkMode = DarkMode.LIGHT) to null,
            PageStyle(darkMode = DarkMode.DARK) to null,
            PageStyle(darkMode = DarkMode.LIGHT) to "夜空",
            PageStyle(darkMode = DarkMode.DARK) to "浅黄",
            PageStyle(darkMode = DarkMode.DARK) to "紫色",
            PageStyle(darkMode = DarkMode.LIGHT, background = night.name) to null,
        )
        openPanel()
        for ((page, background) in pages) {
            prefs.appearance = Appearance(backgroundColor = background?.let(::color))
            for (transparency in listOf(35, 70, 100)) {
                store.update { PanelConfig(pages = listOf(Page(cards, page.copy(cardTransparency = transparency)))) }
                page.background?.let { waitFor { BackgroundImages.cachedLook(it) != null } }
                waitForIdle()
                val picture = picture()
                for ((i, card) in cards.withIndex()) {
                    val name = "${card.title}, $transparency%, on $background $page"
                    assertReads(name, compose.onNodeWithText(card.title), picture)
                    // Paler than the rest.
                    assertReads(name, compose.onAllNodesWithText("—— 陆游「游山西村」")[i], picture, least = 2.2)
                }
            }
        }
    }

    @Test
    fun aSeeThroughCardKeepsItsColorWhenItsTextChanges() {
        prefs.appearance = Appearance(backgroundColor = "#000000")
        val cards = listOf(null, "浅蓝").map { NoteCard("$it", "$it", style = CardStyle(color = it?.let(::color))) }
        val page = Page(cards, PageStyle(darkMode = DarkMode.LIGHT, cardTransparency = 70))
        store.update { PanelConfig(pages = listOf(page)) }
        openPanel()
        val picture = picture()
        for ((card, color) in cards zip listOf(0xFFFFFF, 0xE8F0FE)) {
            val title = area(card.title)
            assertColor(mix(0x000000, color, 0.3f), picture.getPixel(title.left, title.top))
        }
    }

    @Test
    fun aColorMadeForOneThingIsThereForTheOthers() {
        showCards(GridCard("a", "常用", switches))
        openPanel()
        editColors("常用")
        tap(R.string.color_of_switch_on)
        showGroup(R.string.accent_group_mine)
        tap(R.string.accent_custom)
        compose.onNodeWithText(text(R.string.accent_new_title)).assertIsDisplayed()
        pick(text(R.string.accent_kind_solid))
        tap(R.string.done)
        val made = prefs.customColors.single()
        assertEquals(made.value, cards().single().style.switchOnColor)
        swatches(made.name).assertCountEquals(1).onFirst().assertIsSelected()
        tap(R.string.color_of_switch_off)
        showGroup(R.string.accent_group_mine)
        pick(made.name)
        assertEquals(made.value, cards().single().style.switchOffColor)
    }

    @Test
    fun colorsOfEarlierVersionsAreStillPicked() {
        val style = CardStyle(color = "#3E63DD", switchOnColor = "#F29900", switchOffColor = "oops")
        showCards(GridCard("a", "常用", switches, style = style))
        openPanel()
        editColors("常用")
        swatches("靛蓝").assertCountEquals(1).onFirst().assertIsSelected()
        tap(R.string.color_of_switch_on)
        swatches(text(R.string.accent_current)).assertCountEquals(1).onFirst().assertIsSelected()
        // What is no color counts as none.
        tap(R.string.color_of_switch_off)
        swatches(text(R.string.style_default)).assertCountEquals(1).onFirst().assertIsSelected()
    }
}
