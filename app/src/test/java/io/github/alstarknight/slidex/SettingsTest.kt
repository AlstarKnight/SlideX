package io.github.alstarknight.slidex

import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings

/** SlideX's own screens. */
class SettingsTest : UiTest() {

    private fun openPage(title: Int) {
        openSettings()
        tap(title)
    }

    @Test
    fun everyPageOpensAndGoesBack() {
        val activity = openSettings().get()
        for (page in listOf(
            R.string.page_permissions,
            R.string.page_trigger,
            R.string.page_theme,
            R.string.page_advanced,
            R.string.page_config,
            R.string.page_about,
        )) {
            tap(page)
            compose.onNodeWithText(text(R.string.setting_enable)).assertDoesNotExist()
            compose.onNodeWithText(text(page)).assertIsDisplayed()
            activity.onBackPressedDispatcher.onBackPressed()
            waitForIdle()
            compose.onNodeWithText(text(R.string.setting_enable)).assertIsDisplayed()
        }
    }

    @Test
    fun theSwitchStartsAndStopsTheService() {
        prefs.serviceEnabled = false
        openSettings()
        assertNull(shadowOf(app).nextStartedService)
        val switch = compose.onNode(isToggleable())
        switch.assertIsOff().performClick()
        assertEquals(PanelService::class.java.name, shadowOf(app).nextStartedService.component?.className)
        assertTrue(prefs.serviceEnabled)
        switch.assertIsOn().performClick()
        assertEquals(PanelService::class.java.name, shadowOf(app).nextStoppedService.component?.className)
        assertFalse(prefs.serviceEnabled)
    }

    @Test
    fun withoutItsPermissionTheSwitchLeadsToTheSystemPageForIt() {
        prefs.serviceEnabled = false
        val activity = openSettings()
        // Taken away on a system page: SlideX notices when it is in front again.
        ShadowSettings.setCanDrawOverlays(false)
        activity.pause().resume()
        compose.onNode(isToggleable()).performClick()
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, shadowOf(app).nextStartedActivity.action)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun theTriggerPageFollowsTheKindOfTrigger() {
        openPage(R.string.page_trigger)
        compose.onNodeWithText(text(R.string.setting_handle_width)).assertIsDisplayed()
        tap(R.string.trigger_ball)
        assertEquals(TriggerMode.BALL, prefs.triggerMode)
        compose.onNodeWithText(text(R.string.setting_handle_width)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.setting_ball_size)).assertIsDisplayed()
    }

    @Test
    fun aColorIsMadeAndUsed() {
        openPage(R.string.page_theme)
        tap(R.string.accent_custom)
        compose.onNode(hasText(text(R.string.accent_kind_solid)) and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasSetTextAction() and hasText(text(R.string.accent_name))).performTextReplacement("夜空")
        tap(R.string.done)
        assertEquals("夜空", prefs.customColors.single().name)
        assertEquals(prefs.customColors.single().value, prefs.accent)
        tap(R.string.dark_mode_dark)
        assertEquals(DarkMode.DARK, prefs.darkMode)
    }

    @Test
    fun configsAreAddedRenamedSwitchedAndDeleted() {
        store.update { PanelConfig(pages = listOf(Page(listOf(NoteCard("a", "便签"))))) }
        openPage(R.string.page_config)
        tap(R.string.config_new)
        assertEquals(listOf(text(R.string.config_default_name), "配置 2"), store.profiles.value.map { it.name })
        assertEquals("the new one is in use", 5, cards().size)

        compose.onAllNodes(hasContentDescription(text(R.string.config_rename)))[1].performClick()
        waitForIdle()
        compose.onNode(hasSetTextAction()).performTextReplacement("工作")
        tap(R.string.done)
        assertEquals("工作", store.profiles.value[1].name)

        tap(text(R.string.config_default_name))
        assertEquals("便签", cards().single().title)

        tap(R.string.config_delete)
        compose.onAllNodes(hasText(text(R.string.config_delete)) and hasClickAction())[0].performClick()
        waitForIdle()
        assertEquals(listOf(text(R.string.config_default_name)), store.profiles.value.map { it.name })
    }

    @Test
    fun appsForTheBlacklistArePicked() {
        installApp("地图", "com.example.maps")
        openPage(R.string.page_advanced)
        tap(R.string.setting_blacklist)
        waitForText("地图")
        tap("地图")
        tap(R.string.done)
        assertEquals(setOf("com.example.maps"), prefs.listedApps)
    }

    @Test
    fun theAboutPageTellsHowFastThePanelOpened() {
        OpenTimes.add(500)
        openPage(R.string.page_about)
        val times = OpenTimes.summary!!
        compose.onNodeWithText(
            if (times.later == 0) {
                text(R.string.open_times_first, times.first)
            } else {
                text(R.string.open_times, times.first, times.later, times.median, times.slowest)
            },
        ).assertIsDisplayed()
    }
}
