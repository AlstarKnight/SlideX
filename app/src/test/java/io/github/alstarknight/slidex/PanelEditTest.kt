package io.github.alstarknight.slidex

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Changing pages, cards and icons in the panel itself. */
class PanelEditTest : UiTest() {

    /** The header's button, which ends all editing; a card being edited has one of the same name for itself. */
    private fun finishEditing() {
        compose.onAllNodes(hasContentDescription(text(R.string.edit_done))).onLast().performClick()
        waitForIdle()
    }

    private fun editCard(title: String) {
        compose.onNodeWithText(title).performTouchInput { longClick() }
        waitForIdle()
    }

    private fun dragHandle(card: Int): SemanticsNodeInteraction =
        compose.onAllNodes(hasContentDescription(text(R.string.card_drag)))[card]

    private fun items(): List<Item> = (cards().single() as GridCard).items

    @Test
    fun everyKindOfCardCanBeAddedAndOpensForEditing() {
        HitokotoCache.put(Hitokoto("山重水复疑无路"), System.currentTimeMillis())
        // The button for a widget is left out: it leaves the panel for a list of widgets.
        val buttons = mapOf(
            R.string.page_add_grid_card to GridCard::class,
            R.string.page_add_note_card to NoteCard::class,
            R.string.page_add_text_card to TextCard::class,
            R.string.page_add_hitokoto_card to HitokotoCard::class,
            R.string.page_add_battery_card to SystemCard::class,
            R.string.page_add_brightness_card to SystemCard::class,
            R.string.page_add_volume_card to SystemCard::class,
            R.string.page_add_storage_card to SystemCard::class,
            R.string.page_add_recent_card to UsageCard::class,
            R.string.page_add_frequent_card to UsageCard::class,
            R.string.page_add_screen_time_card to ScreenTimeCard::class,
        )
        for ((button, kind) in buttons) {
            showCards()
            openPanel()
            tap(R.string.edit_start)
            tap(button)
            assertEquals(kind, cards().single()::class)
            compose.onNodeWithText(text(R.string.card_look)).assertIsDisplayed()
            finishEditing()
            compose.onNodeWithText(text(R.string.card_look)).assertDoesNotExist()
            pressBack()
        }
    }

    @Test
    fun aLongPressOnATitleEditsOnlyThatCard() {
        showCards(GridCard("a", "常用"), GridCard("b", "工具"))
        openPanel()
        editCard("工具")
        compose.onNodeWithText(text(R.string.card_look)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.page_add)).assertDoesNotExist()
        tap(R.string.card_columns_more)
        tap(R.string.card_width_half)
        assertEquals(listOf(DEFAULT_COLUMNS, DEFAULT_COLUMNS + 1), cards().map { (it as GridCard).columns })
        assertEquals(listOf(CardWidth.FULL, CardWidth.HALF), cards().map { it.style.width })
    }

    @Test
    fun aCardIsRenamedAndDeleted() {
        showCards(GridCard("a", "常用"), GridCard("b", "工具"))
        openPanel()
        editCard("工具")
        tap(R.string.card_rename)
        compose.onNode(hasSetTextAction()).performTextReplacement("小工具")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("常用", "小工具"), cards().map { it.title })
        tap(R.string.card_delete)
        assertEquals(listOf("常用"), cards().map { it.title })
    }

    @Test
    fun cardsAreDraggedByTheirHandles() {
        showCards(GridCard("a", "常用"), GridCard("b", "工具"), GridCard("c", "其他"))
        openPanel()
        tap(R.string.edit_start)
        val step = dragHandle(1).getUnclippedBoundsInRoot().top - dragHandle(0).getUnclippedBoundsInRoot().top
        dragHandle(0).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, step.toPx() / 10)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf("b", "a", "c"), cards().map { it.id })
    }

    @Test
    fun narrowCardsShareARowUntilTheyAreEdited() {
        val half = CardStyle(width = CardWidth.HALF)
        showCards(NoteCard("a", "左边", style = half), NoteCard("b", "右边", style = half))
        fun tops() = listOf("左边", "右边").map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        openPanel()
        assertEquals(tops()[0], tops()[1])
        tap(R.string.edit_start)
        assertNotEquals(tops()[0], tops()[1])
    }

    @Test
    fun theTextOfATextCardIsTyped() {
        showCards(TextCard("a", "标题", "早上好"))
        openPanel()
        editCard("早上好")
        compose.onNode(hasSetTextAction()).performTextReplacement("晚安")
        finishEditing()
        compose.onNodeWithText("晚安").assertIsDisplayed()
        assertEquals("晚安", (cards().single() as TextCard).text)
    }

    @Test
    fun appsAndActionsAreAddedTogether() {
        val maps = installApp("地图", "com.example.maps")
        showCards(GridCard("a", "常用"))
        openPanel()
        editCard("常用")
        tap(R.string.item_add)
        waitForText("地图")
        tap("地图")
        tap(R.string.add_tab_actions)
        tap(R.string.action_lock_screen)
        tap(text(R.string.add_selected, 2))
        assertEquals(listOf(maps, ActionItem(text(R.string.action_lock_screen), Action.LOCK_SCREEN)), items())
    }

    @Test
    fun whatACardHasCannotBeAddedToItAgain() {
        val maps = installApp("地图", "com.example.maps")
        val music = installApp("音乐", "com.example.music")
        val lock = ActionItem("锁", Action.LOCK_SCREEN)
        val home = LinkItem("主页", "https://example.com")
        showCards(GridCard("a", "常用", listOf(maps.copy(label = "导航"), lock, home)))
        openPanel()
        editCard("常用")
        tap(R.string.item_add)
        waitForText("地图")
        fun row(label: String) = compose.onNode(hasText(label) and hasText(text(R.string.item_added)))
        row("地图").assertIsDisplayed().assertHasNoClickAction()
        row("音乐").assertDoesNotExist()
        tap("音乐")
        tap(R.string.add_tab_actions)
        row(text(R.string.action_lock_screen)).assertIsDisplayed().assertHasNoClickAction()
        tap(R.string.add_tab_link)
        compose.onNode(hasSetTextAction() and hasText(text(R.string.link_label))).performTextReplacement("同一个")
        val address = compose.onNode(hasSetTextAction() and hasText(text(R.string.link_uri)))
        val add = compose.onAllNodes(hasText(text(R.string.item_add)) and hasClickAction()).onLast()
        address.performTextReplacement("https://example.com/2")
        add.assertIsEnabled()
        address.performTextReplacement(home.uri)
        add.assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.link_added)).assertIsDisplayed()
        tap(text(R.string.add_selected, 1))
        assertEquals(listOf(maps.copy(label = "导航"), lock, home, music), items())
    }

    @Test
    fun aLinkOfYourOwnIsAdded() {
        showCards(GridCard("a", "常用"))
        openPanel()
        editCard("常用")
        tap(R.string.item_add)
        tap(R.string.add_tab_link)
        compose.onNode(hasSetTextAction() and hasText(text(R.string.link_label))).performTextReplacement("主页")
        compose.onNode(hasSetTextAction() and hasText(text(R.string.link_uri)))
            .performTextReplacement("https://example.com")
        compose.onAllNodes(hasText(text(R.string.item_add)) and hasClickAction()).onLast().performClick()
        waitForIdle()
        assertEquals(listOf(LinkItem("主页", "https://example.com")), items())
    }

    @Test
    fun anIconIsRenamedMovedAndRemoved() {
        val lock = ActionItem("锁", Action.LOCK_SCREEN)
        val shot = ActionItem("截", Action.SCREENSHOT)
        showCards(GridCard("a", "常用", listOf(lock, shot)))
        openPanel()
        editCard("常用")
        tap("锁")
        compose.onNode(hasSetTextAction()).performTextReplacement("锁屏")
        tap(R.string.done)
        assertEquals(listOf(lock.copy(label = "锁屏"), shot), items())

        val icon = button("锁屏")
        icon.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(width / 10f, 0f)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf(shot, lock.copy(label = "锁屏")), items())

        compose.onAllNodes(hasContentDescription(text(R.string.item_remove)))[0].performClick()
        waitForIdle()
        assertEquals(listOf(lock.copy(label = "锁屏")), items())
    }

    @Test
    fun whileAPageIsEditedItsIconsAreDraggedAndATapEditsTheirCard() {
        val lock = ActionItem("锁", Action.LOCK_SCREEN)
        val shot = ActionItem("截", Action.SCREENSHOT)
        showCards(GridCard("a", "常用", listOf(lock, shot)))
        openPanel()
        tap(R.string.edit_start)
        fun icon(label: String) = compose.onNodeWithText(label, useUnmergedTree = true)
        val step = icon("截").getUnclippedBoundsInRoot().left - icon("锁").getUnclippedBoundsInRoot().left
        icon("锁").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(step.toPx() / 10, 0f)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf(shot, lock), items())
        icon("锁").performTouchInput { longClick() }
        waitForIdle()
        compose.onNodeWithText(text(R.string.card_look)).assertDoesNotExist()

        icon("锁").performClick()
        waitForIdle()
        compose.onNodeWithText(text(R.string.card_look)).assertIsDisplayed()
        assertEquals(listOf(shot, lock), items())
    }

    @Test
    fun pagesAreAddedMovedAndDeleted() {
        fun cardCounts() = store.config.value.pages.map { it.cards.size }
        showCards(GridCard("a", "常用"))
        openPanel()
        tap(R.string.edit_start)
        button(text(R.string.page_delete)).assertIsNotEnabled()
        tap(R.string.page_add)
        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        tap(R.string.page_move_left)
        compose.onNodeWithText("1 / 2").assertIsDisplayed()
        assertEquals(listOf(0, 1), cardCounts())
        tap(R.string.page_add)
        compose.onNodeWithText("3 / 3").assertIsDisplayed()
        tap(R.string.page_delete)
        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        assertEquals(listOf(0, 1), cardCounts())
    }

    @Test
    fun aPageTakesAColorMadeInThePanel() {
        openPanel()
        tap(R.string.edit_start)
        compose.onNode(isToggleable() and hasAnySibling(hasText(text(R.string.page_own_theme)))).performClick()
        tap(R.string.accent_custom)
        compose.onNodeWithText(text(R.string.accent_new_title)).assertIsDisplayed()
        tap(R.string.accent_kind_solid)
        tap(R.string.done)
        assertEquals(prefs.customColors.single().value, store.config.value.pages.single().style.accent)
    }

    @Test
    fun aPageOpensInTheAppsPickedForIt() {
        installApp("地图", "com.example.maps")
        openPanel()
        tap(R.string.edit_start)
        tap(R.string.scene_apps)
        waitForText("地图")
        tap("地图")
        tap(R.string.done)
        assertEquals(setOf("com.example.maps"), store.config.value.pages.single().sceneApps)
        assertTrue(compose.onAllNodes(hasText(text(R.string.listed_apps_count, 1))).fetchSemanticsNodes().isNotEmpty())
    }
}
