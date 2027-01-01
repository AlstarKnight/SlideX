package io.github.alstarknight.slidex

import android.content.Intent
import android.graphics.Insets
import android.os.BatteryManager
import android.view.KeyEvent
import android.view.WindowInsets
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The settings of a card, at the bottom of the panel, and the page above them. On the screen of a phone. */
@Config(qualifiers = "zh-rCN-w393dp-h852dp-xhdpi")
class CardSheetTest : UiTest() {

    private val half = CardStyle(CardWidth.HALF)
    private val third = CardStyle(CardWidth.THIRD)

    private fun icons(count: Int) = List(count) { ActionItem("第 $it", Action.LOCK_SCREEN) }
    private fun notes(count: Int) = Array<Card>(count) { NoteCard("$it", "便签$it", "第 $it 条") }

    private fun open(vararg cards: Card) {
        showCards(*cards)
        openPanel()
    }

    private fun card(id: String): Card = store.config.value.card(id)!!

    private fun bounds(text: String): DpRect =
        compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun has(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun has(@StringRes text: Int) = has(text(text))
    private val settingsOpen get() = has(CardTab.LAYOUT.label)

    /** Where the settings start: the title row is above the tabs. */
    private val sheetTop: Dp get() = tab(CardTab.LAYOUT).getUnclippedBoundsInRoot().top - 52.dp
    private val screenHeight: Dp get() = compose.onRoot().getUnclippedBoundsInRoot().height

    private fun slider(@StringRes label: Int): SemanticsNodeInteraction = compose.onNode(
        hasContentDescription(text(label)) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress),
    )

    /** Taps on a slider, [at] 0 for its left end to 1 for its right end. Both are 10dp inside what it says it takes. */
    private fun slide(@StringRes label: Int, at: Float) {
        slider(label).performScrollTo().performTouchInput {
            val end = 11.dp.toPx()
            click(Offset(end + (width - 2 * end) * at, centerY))
        }
        waitForIdle()
    }

    private fun flip(@StringRes label: Int) {
        compose.onNode(isToggleable() and hasAnySibling(hasText(text(label)))).performScrollTo().performClick()
        waitForIdle()
    }

    /** One of the buttons of the settings, where other things may have the same name above them. */
    private fun sheetButton(@StringRes label: Int): SemanticsNodeInteraction =
        compose.onAllNodes(hasContentDescription(text(label)) and hasClickAction()).onLast()

    private fun tapInSheet(@StringRes label: Int) {
        sheetButton(label).performClick()
        waitForIdle()
    }

    private fun showKeyboard(height: Dp) {
        val px = (height.value * app.resources.displayMetrics.density).toInt()
        val ime = WindowInsets.Type.ime()
        panel!!.dispatchApplyWindowInsets(
            WindowInsets.Builder().setInsets(ime, Insets.of(0, 0, 0, px)).setVisible(ime, px > 0).build(),
        )
        waitForIdle()
    }

    /** What the card's settings have on the page that is open, in the order it is read. */
    private fun options(): List<Int> {
        val top = tab(CardTab.LAYOUT).fetchSemanticsNode().positionInRoot.y
        return OPTIONS.mapNotNull { option ->
            val nodes = compose.onAllNodes(hasText(text(option))).fetchSemanticsNodes()
            nodes.map { it.positionInRoot }.firstOrNull { it.y > top }?.let { option to it }
        }.sortedWith(compareBy({ it.second.y }, { it.second.x })).map { it.first }
    }

    @Config(qualifiers = "zh-rCN-w393dp-h2500dp-xhdpi")
    @Test
    fun everyKindOfCardHasItsOptions() {
        val names = listOf(R.string.card_show_labels, R.string.card_label_size)
        val gaps = listOf(R.string.card_column_gap, R.string.card_row_gap)
        val icons = listOf(R.string.card_columns) + names + gaps
        val usageIcons = listOf(R.string.card_columns, R.string.card_rows) + names + gaps
        val corners = listOf(R.string.card_radius, R.string.card_padding)
        val layout = listOf(R.string.card_width, R.string.card_show_title) + corners
        val tallLayout = listOf(R.string.card_width, R.string.card_height, R.string.card_show_title) + corners
        val textLayout =
            listOf(R.string.card_width, R.string.card_height, R.string.text_card_background, R.string.card_padding)
        val textOnCardLayout = textLayout.dropLast(1) + corners
        val noTexts = listOf(R.string.color_of_card, R.string.color_of_title)
        val colors = noTexts + R.string.color_of_text
        val switchColors = colors + listOf(R.string.color_of_switch_on, R.string.color_of_switch_off)
        val wifi = ActionItem("无线", Action.WIFI)
        val expected = listOf<Pair<Card, Map<CardTab, List<Int>>>>(
            GridCard("grid", "图标卡片", icons(2)) to
                mapOf(CardTab.ICONS to icons, CardTab.LAYOUT to layout, CardTab.COLORS to colors),
            GridCard("switches", "开关卡片", listOf(wifi)) to
                mapOf(CardTab.ICONS to icons, CardTab.LAYOUT to layout, CardTab.COLORS to switchColors),
            UsageCard("usage", "常用应用", UsageKind.FREQUENT) to
                mapOf(CardTab.ICONS to usageIcons, CardTab.LAYOUT to layout, CardTab.COLORS to colors),
            TextCard("text", "文字卡片", "早点睡") to mapOf(
                CardTab.TEXT to listOf(R.string.text_size, R.string.text_style),
                CardTab.LAYOUT to textLayout,
                CardTab.COLORS to listOf(),
            ),
            TextCard("onCard", "有底色的文字", "多喝水", cardBackground = true) to mapOf(
                CardTab.TEXT to listOf(R.string.text_size, R.string.text_style),
                CardTab.LAYOUT to textOnCardLayout,
                CardTab.COLORS to listOf(R.string.color_of_text, R.string.color_of_card),
            ),
            NoteCard("note", "便签卡片") to mapOf(CardTab.LAYOUT to tallLayout, CardTab.COLORS to colors),
            WidgetCard("widget", "小部件", widgetId = 7) to
                mapOf(CardTab.LAYOUT to tallLayout, CardTab.COLORS to noTexts),
            HitokotoCard("hitokoto", "一言") to mapOf(CardTab.LAYOUT to layout, CardTab.COLORS to colors),
            SystemCard("battery", "电量", SystemKind.BATTERY) to mapOf(
                CardTab.LAYOUT to layout,
                CardTab.COLORS to colors + R.string.color_of_battery,
            ),
            SystemCard("brightness", "亮度", SystemKind.BRIGHTNESS) to
                mapOf(CardTab.LAYOUT to layout, CardTab.COLORS to noTexts),
            SystemCard("volume", "音量", SystemKind.VOLUME) to
                mapOf(CardTab.LAYOUT to layout, CardTab.COLORS to colors),
            SystemCard("storage", "内存", SystemKind.STORAGE) to
                mapOf(CardTab.LAYOUT to layout, CardTab.COLORS to colors),
            ScreenTimeCard("time", "今日使用") to mapOf(CardTab.LAYOUT to layout, CardTab.COLORS to colors),
        )
        HitokotoCache.put(Hitokoto("山重水复疑无路"), System.currentTimeMillis())
        open(*expected.map { it.first }.toTypedArray())
        for ((card, tabs) in expected) {
            editCard(if (card is TextCard) card.text else card.title)
            val shown = CardTab.entries.filter { compose.onAllNodes(hasText(text(it.label)) and isTab).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(card.title, tabs.keys.toList(), shown)
            tab(shown.first()).assertIsSelected()
            for ((tab, options) in tabs) {
                showTab(tab)
                assertEquals("${card.title} $tab", options.map(::text), options().map(::text))
                assertEquals(tab == CardTab.COLORS, has(R.string.accent_group_rainbow))
            }
            pressBack()
        }
    }

    @Test
    fun whatIsSetForIconsIsSaved() {
        open(UsageCard("a", "最近使用", UsageKind.RECENT, columns = 6))
        fun card() = card("a") as UsageCard
        editCard("最近使用")
        compose.onAllNodes(hasContentDescription(text(R.string.card_columns_more)))[0].assertIsNotEnabled()
        compose.onAllNodes(hasContentDescription(text(R.string.card_columns_fewer)))[0].performClick()
        compose.onAllNodes(hasContentDescription(text(R.string.card_columns_more)))[1].performClick()
        slide(R.string.card_label_size, 1f)
        slide(R.string.card_row_gap, 0f)
        assertTrue("no gap of its own", !has(R.string.card_gap_fills))
        slide(R.string.card_column_gap, 1f)
        assertTrue("what the gap does", has(R.string.card_gap_fills))
        assertEquals(
            UsageCard(
                "a", "最近使用", UsageKind.RECENT, columns = 5, rows = DEFAULT_USAGE_ROWS + 1,
                columnGapDp = COLUMN_GAP_RANGE.last, rowGapDp = ROW_GAP_RANGE.first,
                style = CardStyle(labelSizeSp = LABEL_SIZE_RANGE.last),
            ),
            card(),
        )
        // The left ends of these leave it to the look of all cards.
        slide(R.string.card_label_size, 0f)
        slide(R.string.card_column_gap, 0f)
        assertEquals(listOf(null, null), listOf(card().style.labelSizeSp, card().columnGapDp))
        flip(R.string.card_show_labels)
        assertEquals(false, card().showLabels)
        assertEquals("the size of names that are not shown", false, has(R.string.card_label_size))
        showTab(CardTab.COLORS)
        assertEquals("the color of names that are not shown", false, has(R.string.color_of_text))
    }

    @Test
    fun whatIsSetForTheLayoutIsSaved() {
        open(NoteCard("a", "便签"), TextCard("b", "文字", "早点睡"), WidgetCard("c", "小部件", widgetId = 7))
        editCard("便签")
        slide(R.string.card_height, 1f)
        slide(R.string.card_radius, 1f)
        slide(R.string.card_padding, 1f)
        tap(R.string.card_width_third)
        flip(R.string.card_show_title)
        assertEquals("the card shows it", 1, compose.onAllNodes(hasText("便签")).fetchSemanticsNodes().size)
        val style = CardStyle(CardWidth.THIRD, CARD_RADIUS_RANGE.last, paddingDp = CARD_PADDING_RANGE.last)
        assertEquals(
            NoteCard("a", "便签", heightDp = CARD_HEIGHT_RANGE.last, showTitle = false, style = style),
            card("a"),
        )
        slide(R.string.card_height, 0f)
        slide(R.string.card_radius, 0f)
        slide(R.string.card_padding, 0f)
        tap(R.string.card_width_full)
        flip(R.string.card_show_title)
        assertEquals(NoteCard("a", "便签"), card("a"))
        pressBack()

        editCard("早点睡")
        slide(R.string.text_size, 1f)
        listOf(R.string.text_bold, R.string.text_italic, R.string.text_centered).forEach { tap(it) }
        showTab(CardTab.LAYOUT)
        flip(R.string.text_card_background)
        assertEquals(
            TextCard(
                "b", "文字", "早点睡", bold = true, italic = true, centered = true, cardBackground = true,
                textSize = TEXT_SIZE_RANGE.last,
            ),
            card("b"),
        )
        pressBack()

        editCard("小部件")
        slide(R.string.card_height, 0f)
        assertEquals(WIDGET_HEIGHT_RANGE.first, (card("c") as WidgetCard).heightDp)
        slide(R.string.card_height, 0.5f)
        val height = (card("c") as WidgetCard).heightDp
        assertTrue("$height is in the middle", abs(height - WIDGET_HEIGHT_RANGE.average()) <= WIDGET_HEIGHT_STEP)
        assertEquals("a whole number of steps", 0, height % WIDGET_HEIGHT_STEP)
    }

    @Test
    fun aSliderFollowsTheFinger() {
        open(NoteCard("a", "便签"))
        editCard("便签")
        val sizes = mutableSetOf<Int?>()
        slider(R.string.card_radius).performTouchInput { down(centerLeft + Offset(11.dp.toPx(), 0f)) }
        repeat(40) {
            slider(R.string.card_radius).performTouchInput { moveBy(Offset(width / 50f, 0f)) }
            waitForIdle()
            sizes += card("a").style.cornerRadiusDp
        }
        slider(R.string.card_radius).performTouchInput { up() }
        waitForIdle()
        assertTrue("$sizes", sizes.size > 20)
        assertTrue("$sizes", card("a").style.cornerRadiusDp!! in 22..30)
        // No corners are not the same as the corners of all cards, which are one stop further.
        for (radius in listOf(0, null)) {
            slider(R.string.card_radius).performSemanticsAction(SemanticsActions.SetProgress) { set ->
                assertTrue(set((radius ?: -1).toFloat()))
            }
            waitForIdle()
            assertEquals(radius, card("a").style.cornerRadiusDp)
        }
    }

    @Test
    fun aNarrowCardOfIconsIsWholeOnlyWhileItsIconsAreEdited() {
        open(
            GridCard("a", "左", icons(2), style = third),
            GridCard("b", "右", listOf(ActionItem("锁", Action.LOCK_SCREEN)), style = third),
        )
        val width = bounds("锁").left - bounds("第 0").left
        fun crosses() = compose.onAllNodes(hasContentDescription(text(R.string.item_remove))).fetchSemanticsNodes().size
        editCard("左")
        assertEquals(2, crosses())
        assertTrue(has(R.string.item_add))
        assertTrue("the next card is below it", bounds("锁").top > bounds("第 0").bottom)
        showTab(CardTab.LAYOUT)
        assertEquals(0, crosses())
        assertEquals(false, has(R.string.item_add))
        assertEquals(bounds("第 0").top, bounds("锁").top)
        assertEquals(width, bounds("锁").left - bounds("第 0").left)
        tap(R.string.card_width_half)
        assertTrue("it is as wide as it is set", bounds("锁").left - bounds("第 0").left > width)
        showTab(CardTab.ICONS)
        compose.onAllNodes(hasContentDescription(text(R.string.item_remove)))[0].performClick()
        waitForIdle()
        assertEquals(listOf("第 1"), (card("a") as GridCard).items.map { it.label })
    }

    @Test
    fun theSettingsAreAsTallForEveryCardAndPage() {
        open(GridCard("a", "图标", icons(3)), NoteCard("b", "便签"))
        editCard("图标")
        val tops = mutableListOf<Dp>()
        for (tab in listOf(CardTab.ICONS, CardTab.LAYOUT, CardTab.COLORS)) {
            showTab(tab)
            tops += sheetTop
        }
        compose.onNodeWithText("便签").performClick()
        waitForIdle()
        tops += sheetTop
        assertEquals(List(4) { screenHeight - 358.dp }, tops)
    }

    @Config(qualifiers = "zh-rCN-w852dp-h393dp-land-xhdpi")
    @Test
    fun onALowScreenTheSettingsTakeHalfAndScroll() {
        open(GridCard("a", "图标", icons(3)), NoteCard("b", "便签"))
        editCard("图标")
        assertEquals(screenHeight.value / 2, sheetTop.value, 1f)
        compose.onNodeWithText("第 0").assertIsDisplayed()
        val card = bounds("第 0")
        repeat(3) {
            compose.onNodeWithText(text(R.string.card_show_labels)).performTouchInput {
                swipe(center, center - Offset(0f, 200.dp.toPx()))
            }
            waitForIdle()
        }
        val last = slider(R.string.card_row_gap).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$last", last.bottom <= screenHeight)
        assertEquals("the page stayed", card, bounds("第 0"))
        slide(R.string.card_row_gap, 1f)
        assertEquals(ROW_GAP_RANGE.last, (card("a") as GridCard).rowGapDp)
        // The next page starts at its top again.
        showTab(CardTab.LAYOUT)
        compose.onNodeWithText(text(R.string.card_width)).assertIsDisplayed()
    }

    @Test
    fun aTapOnAnotherCardOpensItsSettingsAndNotTheApp() {
        val maps = installApp("地图", "com.example.maps")
        open(NoteCard("a", "便签"), GridCard("b", "应用", listOf(maps)))
        editCard("便签")
        showTab(CardTab.COLORS)
        compose.onNodeWithText("地图").performTouchInput { click() }
        waitForIdle()
        tab(CardTab.ICONS).assertIsSelected()
        // Its icons are to look at while something else is set.
        showTab(CardTab.LAYOUT)
        compose.onNodeWithText("地图").performTouchInput { click() }
        waitForIdle()
        assertNull(shadowOf(app).nextStartedActivity)
        assertNotNull(panel)
        tapInSheet(R.string.edit_done)
        tap("地图")
        assertEquals("com.example.maps", shadowOf(app).nextStartedActivity.component?.packageName)
    }

    @Test
    fun anotherCardStartsWithItsOwn() {
        val switches = GridCard("a", "开关", listOf(ActionItem("无线", Action.WIFI)))
        open(switches, SystemCard("b", "电量", SystemKind.BATTERY))
        editCard("开关")
        showTab(CardTab.COLORS)
        tap(R.string.color_of_text)
        // What is open stays open.
        compose.onAllNodes(hasText("开关")).onFirst().performTouchInput { longClick() }
        waitForIdle()
        button(text(R.string.color_of_text)).assertIsSelected()
        tapInSheet(R.string.card_rename)
        compose.onNodeWithText("电量").performClick()
        waitForIdle()
        assertEquals("not its name", 0, compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
        showTab(CardTab.COLORS)
        button(text(R.string.color_of_card)).assertIsSelected()
    }

    @Test
    fun whatIsNotShownHasNoColor() {
        open(GridCard("a", "开关", listOf(ActionItem("无线", Action.WIFI))))
        editCard("开关")
        showTab(CardTab.COLORS)
        tap(R.string.color_of_switch_on)
        showTab(CardTab.LAYOUT)
        flip(R.string.card_show_title)
        showTab(CardTab.COLORS)
        assertEquals(false, has(R.string.color_of_title))
        // The same one is picked, although it is at another place now.
        button(text(R.string.color_of_switch_on)).assertIsSelected()
        tap(R.string.color_of_text)
        showTab(CardTab.ICONS)
        flip(R.string.card_show_labels)
        showTab(CardTab.COLORS)
        assertEquals(false, has(R.string.color_of_text))
        button(text(R.string.color_of_card)).assertIsSelected()
    }

    @Test
    fun withoutItsBackgroundATextHasOneColor() {
        open(TextCard("a", "文字", "早点睡", cardBackground = true))
        editCard("早点睡")
        showTab(CardTab.COLORS)
        tap(R.string.color_of_card)
        showTab(CardTab.LAYOUT)
        flip(R.string.text_card_background)
        showTab(CardTab.COLORS)
        assertEquals(false, has(R.string.color_of_card))
        button(text(R.string.color_follow_theme)).assertIsSelected()
    }

    @Test
    fun theySlideOut() {
        open(NoteCard("a", "便签"))
        editCard("便签")
        compose.mainClock.autoAdvance = false
        panel!!.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        val tops = List(10) {
            compose.mainClock.advanceTimeByFrame()
            sheetTop
        }
        compose.mainClock.autoAdvance = true
        assertTrue("$tops", tops.distinct().size > 5 && tops == tops.sorted() && tops.last() < screenHeight)
        waitForIdle()
        assertEquals(false, settingsOpen)
    }

    @Test
    fun theyCloseBackToWhereTheyWereOpened() {
        open(NoteCard("a", "便签"), NoteCard("b", "另一张"))
        // From the panel.
        editCard("便签")
        pressBack()
        assertEquals(false, settingsOpen)
        compose.onNode(hasContentDescription(text(R.string.edit_start))).assertIsDisplayed()
        // From the page while it is edited, each with what closes them.
        tap(R.string.edit_start)
        for (close in listOf({ pressBack() }, { tapInSheet(R.string.edit_done) })) {
            compose.onNodeWithText("另一张").performClick()
            waitForIdle()
            assertTrue(settingsOpen)
            assertEquals("only its settings", false, has(R.string.page_add))
            compose.onNode(hasContentDescription(text(R.string.card_drag))).assertDoesNotExist()
            close()
            assertEquals(false, settingsOpen)
            assertTrue("the page is edited again", has(R.string.page_add))
        }
        // The button in the header ends it all.
        compose.onNodeWithText("便签").performClick()
        waitForIdle()
        finishEditing()
        assertEquals(listOf(false, false), listOf(settingsOpen, has(R.string.page_add)))
        pressBack()
        assertNull(panel)
    }

    @Test
    fun aRowOfColorsPulledTooFarDoesNotCloseThePanel() {
        open(NoteCard("a", "便签"))
        editCard("便签")
        showTab(CardTab.COLORS)
        compose.onNodeWithText(text(R.string.style_default)).performTouchInput {
            swipe(center, center + Offset(250.dp.toPx(), 0f), durationMillis = 200)
        }
        waitForIdle()
        assertNotNull(panel)
        assertTrue(settingsOpen)
    }

    @Test
    fun anotherPageClosesThem() {
        store.update { PanelConfig(pages = listOf(Page(listOf(NoteCard("a", "便签"))), Page(listOf(NoteCard("b", "另一页"))))) }
        openPanel()
        editCard("便签")
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.9f, height * 0.4f), Offset(width * 0.3f, height * 0.4f), durationMillis = 100)
        }
        waitForIdle()
        compose.onNodeWithText("另一页").assertIsDisplayed()
        assertEquals(false, settingsOpen)
    }

    @Test
    fun aCardIsDeletedAndRenamedInItsSettings() {
        open(NoteCard("a", "便签"), NoteCard("b", "另一张"))
        editCard("便签")
        tapInSheet(R.string.card_rename)
        compose.onNode(hasSetTextAction() and hasText("便签")).assertIsFocused().performTextReplacement(" 买菜 ")
        tap(R.string.done)
        assertEquals("买菜", card("a").title)
        assertTrue("the settings stay", settingsOpen)
        tapInSheet(R.string.card_delete)
        assertEquals(listOf("b"), cards().map { it.id })
        assertEquals(false, settingsOpen)
        compose.onNodeWithText("另一张").assertIsDisplayed()
        compose.onNode(hasContentDescription(text(R.string.edit_start))).assertIsDisplayed()
    }

    @Test
    fun aNewCardIsInViewWithItsSettingsAndAfterThem() {
        open(*notes(8))
        tap(R.string.edit_start)
        scrollTo(text(R.string.page_add_text_card))
        tap(R.string.page_add_text_card)
        assertEquals(text(R.string.default_card_text), cards().last().title)
        val hint = bounds(text(R.string.text_card_hint))
        assertTrue("$hint is above $sheetTop", hint.top > HEADER && hint.bottom < sheetTop)
        pressBack()
        assertTrue(has(R.string.page_add))
        compose.onNodeWithText(text(R.string.default_card_text)).assertIsDisplayed()
    }

    @Test
    fun theKeyboardTakesTheirPlaceWhileTheCardIsTyped() {
        open(TextCard("a", "文字", "早点睡", centered = true))
        val text = bounds("早点睡")
        editCard("早点睡")
        assertEquals("it stays as it is", text, bounds("早点睡"))
        val field = compose.onNode(hasSetTextAction())
        // A tap beside the text does as well.
        compose.onRoot().performTouchInput { click(Offset(width * 0.9f, ((text.top + text.bottom) / 2).toPx())) }
        waitForIdle()
        field.assertIsFocused().performTextInput("，晚安")
        showKeyboard(300.dp)
        assertTrue("below the screen", sheetTop >= screenHeight)
        assertEquals("早点睡，晚安", (card("a") as TextCard).text)
        showKeyboard(0.dp)
        assertEquals(screenHeight - 358.dp, sheetTop)
    }

    @Test
    fun whatIsTypedOnThePageEndsWhenTheyOpen() {
        open(NoteCard("a", "便签", "买牛奶"), NoteCard("b", "另一张"))
        compose.onNode(hasSetTextAction() and hasText("买牛奶")).performClick().assertIsFocused()
        showKeyboard(300.dp)
        editCard("另一张")
        compose.onNode(hasSetTextAction() and hasText("买牛奶")).assertIsNotFocused()
        assertEquals(screenHeight - 358.dp, sheetTop)
    }

    @Test
    fun whileItIsRenamedOnlyTheTitleRowIsAboveTheKeyboard() {
        open(NoteCard("a", "便签"))
        editCard("便签")
        tapInSheet(R.string.card_rename)
        showKeyboard(300.dp)
        val field = compose.onNode(hasSetTextAction() and hasText("便签")).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$field", field.bottom <= screenHeight - 300.dp)
        assertEquals(screenHeight - 352.dp, sheetTop)
        assertTrue("the tabs are behind the keyboard", sheetTop + 52.dp >= screenHeight - 300.dp)
        tap(R.string.done)
        showKeyboard(0.dp)
        assertEquals(screenHeight - 358.dp, sheetTop)
    }

    @Test
    fun aNoteIsStillWrittenWhileItsSettingsAreOpen() {
        open(NoteCard("a", "便签", "买牛奶"))
        editCard("便签")
        compose.onNode(hasSetTextAction()).performClick().assertIsFocused().performTextReplacement("取快递")
        waitForIdle()
        assertEquals("取快递", (card("a") as NoteCard).text)
    }

    @Test
    fun theirCardGoesToTheTopAndStaysThere() {
        open(*notes(12))
        scrollTo("便签5")
        editCard("便签5")
        val before = bounds("第 5 条")
        assertEquals("just below the header", HEADER + 12.dp, cardTop("便签5"))
        for (at in listOf(0.3f, 0.5f, 1f)) {
            slide(R.string.card_height, at)
            assertEquals(before.top, bounds("第 5 条").top)
        }
        // A card further down comes to the same place.
        slide(R.string.card_height, 0f)
        compose.onNodeWithText("便签6").performClick()
        waitForIdle()
        assertEquals(HEADER + 12.dp, cardTop("便签6"))
    }

    @Test
    fun theirCardIsAsFarBelowTheHeaderOnEveryPage() {
        open(*notes(12))
        for (space in listOf(PANEL_PADDING_RANGE.first, PANEL_PADDING_RANGE.last)) {
            prefs.appearance = prefs.appearance.copy(panelPaddingDp = space)
            waitForIdle()
            editCard("便签3")
            assertEquals("with $space", HEADER + 12.dp, cardTop("便签3"))
            pressBack()
        }
    }

    @Test
    fun theyFollowTheirCardAlsoAfterAFingerWasOnThePage() {
        open(*notes(12))
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("便签5").performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(100)
        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.3f))
            moveBy(Offset(0f, 60.dp.toPx()), delayMillis = 100)
            // It stays still before it lets go, or the page would fly on.
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        compose.mainClock.autoAdvance = true
        waitForIdle()
        assertNotEquals("it did not get there", HEADER + 12.dp, cardTop("便签5"))
        slide(R.string.card_height, 1f)
        assertEquals("but it does not grow behind them", HEADER + 12.dp, cardTop("便签5"))
    }

    @Test
    fun theLastCardIsAboveThemAlsoWhenItGrows() {
        open(*notes(12))
        scrollTo("便签11")
        editCard("便签11")
        assertEquals(sheetTop - 16.dp, cardBottom("第 11 条"))
        slide(R.string.card_height, 0.4f)
        assertTrue("it is taller", (card("11") as NoteCard).heightDp > 150)
        assertEquals(sheetTop - 16.dp, cardBottom("第 11 条"))
        // It does not go further up than to the header.
        slide(R.string.card_height, 1f)
        assertEquals(HEADER + 12.dp, cardTop("便签11"))
    }

    @Test
    fun theLastCardIsAlsoAboveThemInAnotherRow() {
        open(*notes(10), NoteCard("x", "旁边", style = half), NoteCard("y", "最后", "第 y 条"))
        scrollTo("最后")
        editCard("最后")
        tap(R.string.card_width_half)
        assertEquals("beside the other", cardTop("旁边"), cardTop("最后"))
        slide(R.string.card_height, 0.4f)
        assertEquals(sheetTop - 16.dp, cardBottom("第 y 条"))
    }

    @Test
    fun aCardThatMovesToAnotherRowStaysInView() {
        open(NoteCard("x", "前面", style = half), *notes(10))
        editCard("便签0")
        assertTrue("below the narrow one", cardTop("便签0") > cardTop("前面"))
        tap(R.string.card_width_half)
        assertEquals("beside it", cardTop("前面"), cardTop("便签0"))
        compose.onAllNodes(hasText("便签0")).onFirst().assertIsDisplayed()
        tap(R.string.card_width_full)
        assertEquals(HEADER + 12.dp, cardTop("便签0"))
    }

    @Test
    fun aCardDoesNotMoveWhenItJoinsTheRowAbove() {
        open(
            NoteCard("x", "左", style = half),
            GridCard("y", "右", icons(2), style = half),
            *notes(10),
        )
        editCard("右")
        assertEquals("below the header", HEADER + 12.dp, cardTop("右"))
        compose.mainClock.autoAdvance = false
        for (next in listOf(CardTab.LAYOUT, CardTab.ICONS)) {
            tab(next).performClick()
            repeat(30) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals("$next, frame $it", HEADER + 12.dp, cardTop("右"))
            }
            if (next == CardTab.LAYOUT) assertEquals("beside it", HEADER + 12.dp, cardTop("左"))
        }
        compose.mainClock.autoAdvance = true
    }

    @Suppress("DEPRECATION")
    @Test
    fun aCardThatIsMadeAnewIsNotEmptyAtFirst() {
        app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 57))
        open(GridCard("a", "图标", icons(2), style = half), SystemCard("b", "电量", SystemKind.BATTERY, style = half))
        editCard("图标")
        val below = bounds("57%").top
        compose.mainClock.autoAdvance = false
        tab(CardTab.LAYOUT).performClick()
        repeat(5) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("57%").assertIsDisplayed()
        }
        compose.mainClock.autoAdvance = true
        assertTrue("beside the icons now", bounds("57%").top < below)
    }

    @Test
    fun theirCardHasALineAroundIt() {
        open(NoteCard("a", "便签"), NoteCard("b", "另一张"))
        editCard("便签")
        val picture = picture()
        /** What is drawn on the page 1dp to the left of a card. */
        fun beside(title: String): Int {
            val place = compose.onAllNodes(hasText(title)).onFirst().getUnclippedBoundsInRoot()
            val left = place.left - DEFAULT_PADDING.dp - 1.dp
            return with(compose.density) { picture.getPixel(left.roundToPx(), place.top.roundToPx()) }
        }
        assertNotEquals(beside("另一张"), beside("便签"))
    }

    @Test
    fun cardsInTheSameRowAreNotMadeAnew() {
        HitokotoCache.put(Hitokoto("山重水复疑无路"), System.currentTimeMillis())
        open(NoteCard("a", "便签", style = half), HitokotoCard("b", "一言", style = half))
        // A card made from here on would start with this.
        HitokotoCache.put(Hitokoto("柳暗花明又一村"), System.currentTimeMillis())
        editCard("一言")
        compose.onNodeWithText("便签").performClick()
        waitForIdle()
        pressBack()
        compose.onNodeWithText("山重水复疑无路").assertIsDisplayed()
    }

    @Test
    fun anIconIsDraggedToRowsBehindThem() {
        open(GridCard("a", "很多", icons(60)))
        editCard("很多")
        val icon = compose.onNodeWithText("第 0", useUnmergedTree = true)
        val way = sheetTop - 20.dp - bounds("第 0").top
        compose.mainClock.autoAdvance = false
        icon.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        repeat(20) {
            icon.performTouchInput { moveBy(Offset(0f, way.toPx() / 20)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(5000)
        icon.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        waitForIdle()
        val place = (card("a") as GridCard).items.indexOfFirst { it.label == "第 0" }
        assertTrue("$place", place >= 56)
        assertTrue("it is above them", bounds("第 0").bottom < sheetTop)
    }

    @Test
    fun aLongPressBesideTheTitleOpensThem() {
        open(SystemCard("a", "电量", SystemKind.BATTERY))
        compose.onNodeWithText("电量").performTouchInput { longClick(Offset(width + 100.dp.toPx(), centerY)) }
        waitForIdle()
        assertTrue(settingsOpen)
    }

    @Test
    fun aLongPressOnWhatHasNoTitleOpensThem() {
        HitokotoCache.put(Hitokoto("山重水复疑无路"), System.currentTimeMillis())
        open(HitokotoCard("a", "一言", showTitle = false))
        compose.onNodeWithText("山重水复疑无路").performTouchInput { longClick() }
        waitForIdle()
        assertTrue(settingsOpen)
    }

    /** Swipes the page up until [text] is well above its end. */
    private fun scrollTo(text: String) {
        repeat(20) {
            val node = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().firstOrNull()
            if (node != null && node.positionInRoot.y < panel!!.height * 0.8f) return
            compose.onRoot().performTouchInput { swipe(center, center - Offset(0f, height * 0.2f), durationMillis = 500) }
            waitForIdle()
        }
    }

    /** The card around the title [title], which is the first of that name on the screen. */
    private fun cardTop(title: String): Dp {
        // The title is 8dp below the padding of the card.
        val top = compose.onAllNodes(hasText(title)).onFirst().getUnclippedBoundsInRoot().top
        return top - (DEFAULT_PADDING * 2 / 3).dp - 8.dp
    }

    /** The bottom of the card with the field that says [note], which has 8dp below it besides the card's padding. */
    private fun cardBottom(note: String): Dp = bounds(note).bottom + 8.dp + (DEFAULT_PADDING * 2 / 3).dp

    private companion object {
        val HEADER = 56.dp
        const val DEFAULT_PADDING = 12
        val OPTIONS = listOf(
            R.string.card_columns, R.string.card_rows, R.string.card_show_labels, R.string.card_label_size,
            R.string.card_column_gap, R.string.card_row_gap, R.string.text_size, R.string.text_style,
            R.string.card_width, R.string.card_height, R.string.card_show_title, R.string.text_card_background,
            R.string.card_radius, R.string.card_padding, R.string.color_of_card, R.string.color_of_title,
            R.string.color_of_text, R.string.color_of_switch_on, R.string.color_of_switch_off,
            R.string.color_of_battery,
        )
    }
}
