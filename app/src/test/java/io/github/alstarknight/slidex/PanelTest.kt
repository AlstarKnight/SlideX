package io.github.alstarknight.slidex

import android.content.Intent
import android.os.BatteryManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Looking at the panel and using what is on it. */
class PanelTest : UiTest() {

    @Test
    fun aFreshInstallShowsTheDefaultCards() {
        openPanel()
        for (title in listOf(
            R.string.default_card_apps,
            R.string.default_card_shortcuts,
            R.string.default_card_switches,
            R.string.system_battery,
            R.string.default_card_note,
        )) {
            compose.onNodeWithText(text(title)).assertIsDisplayed()
        }
    }

    @Test
    fun everyKindOfCardShowsWhatItIsFor() {
        val maps = installApp("地图", "com.example.maps")
        use(maps, minutes = 25, minutesAgo = 5)
        HitokotoCache.put(Hitokoto("山重水复疑无路"), System.currentTimeMillis())
        showCards(
            GridCard("grid", "图标", listOf(maps.copy(label = "导航"), LinkItem("主页", "https://example.com"))),
            NoteCard("note", "便签", "买牛奶"),
            TextCard("text", "文字", "早上好"),
            HitokotoCard("hitokoto", "一言"),
            SystemCard("battery", "电量", SystemKind.BATTERY),
            SystemCard("brightness", "亮度", SystemKind.BRIGHTNESS),
            SystemCard("volume", "音量", SystemKind.VOLUME),
            SystemCard("storage", "内存与存储", SystemKind.STORAGE),
            UsageCard("recent", "最近使用", UsageKind.RECENT),
            ScreenTimeCard("time", "今日使用"),
            WidgetCard("widget", "小部件", widgetId = 1),
        )
        openPanel()
        app.sendBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 57))
        for (shown in listOf(
            "导航",
            "主页",
            "买牛奶",
            "早上好",
            "山重水复疑无路",
            "57%",
            text(R.string.volume_media),
            text(R.string.storage_internal),
            text(R.string.screen_time_total, text(R.string.duration_minutes, 25)),
            text(R.string.widget_missing),
        )) {
            waitForText(shown)
            compose.onNodeWithText(shown).assertIsDisplayed()
        }
        // One for the brightness and three for the volume.
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).assertCountEquals(4)
    }

    @Test
    fun anAppOpensAndThePanelCloses() {
        val maps = installApp("地图", "com.example.maps")
        showCards(GridCard("grid", "图标", listOf(maps)))
        openPanel()
        tap("地图")
        assertEquals("com.example.maps", shadowOf(app).nextStartedActivity.component?.packageName)
        assertNull(panel)
    }

    @Test
    fun aSwitchFlipsAndThePanelStaysOpen() {
        showCards(GridCard("grid", "开关", listOf(ActionItem("常亮", Action.KEEP_SCREEN_ON))))
        openPanel()
        val before = overlays.size
        tap("常亮")
        assertEquals("the window that keeps the screen on", before + 1, overlays.size)
        assertNotNull(panel)
        tap("常亮")
        assertEquals(before, overlays.size)
    }

    @Test
    fun backClosesOneThingAtATime() {
        showCards(GridCard("grid", "图标", listOf(ActionItem("全部应用", Action.APP_DRAWER))))
        openPanel()
        tap("全部应用")
        compose.onNodeWithText(text(R.string.action_app_drawer)).assertIsDisplayed()
        pressBack()
        compose.onNodeWithText(text(R.string.action_app_drawer)).assertDoesNotExist()
        assertNotNull(panel)
        pressBack()
        assertNull(panel)
    }

    @Test
    fun theAppDrawerFindsAndOpensAnApp() {
        installApp("地图", "com.example.maps")
        installApp("音乐", "com.example.music")
        showCards(GridCard("grid", "图标", listOf(ActionItem("全部应用", Action.APP_DRAWER))))
        openPanel()
        tap("全部应用")
        waitForText("地图")
        compose.onNode(hasSetTextAction()).performTextInput("音")
        compose.onNodeWithText("地图").assertDoesNotExist()
        tap("音乐")
        assertEquals("com.example.music", shadowOf(app).nextStartedActivity.component?.packageName)
        assertNull(panel)
    }

    @Test
    fun aSwipeTurnsThePage() {
        store.update {
            PanelConfig(pages = listOf(Page(listOf(NoteCard("a", "第一页"))), Page(listOf(NoteCard("b", "第二页")))))
        }
        openPanel()
        compose.onNodeWithText("1 / 2").assertIsDisplayed()
        compose.onNodeWithText("第一页").performTouchInput { swipeLeft() }
        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        compose.onNodeWithText("第二页").assertIsDisplayed()
    }

    @Test
    fun aTapBesideThePanelClosesIt() {
        openPanel()
        compose.onRoot().performTouchInput { click(Offset(10f, centerY)) }
        waitForIdle()
        assertNull(panel)
    }

    @Test
    fun aCardShowsWhatItLoadedLastUntilTheNewIsThere() {
        val maps = installApp("地图", "com.example.maps")
        val music = installApp("音乐", "com.example.music")
        use(maps, minutes = 1, minutesAgo = 5)
        showCards(UsageCard("recent", "最近使用", UsageKind.RECENT))
        openPanel()
        waitForText("地图")
        pressBack()

        use(music, minutes = 1, minutesAgo = 1)
        compose.mainClock.autoAdvance = false
        openPanel()
        compose.onNode(hasText("地图")).assertExists()
        compose.mainClock.autoAdvance = true
        waitForText("音乐")
    }
}
