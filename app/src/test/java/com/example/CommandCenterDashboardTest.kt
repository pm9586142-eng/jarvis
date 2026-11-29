package com.example

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.CoreVisualMode
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.theme.JarvisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1400dp")
class CommandCenterDashboardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `viewModel launches into Cloud Live Workspace when online and switches cleanly to Center Dashboard`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)
        val expectedInitial = if (vm.isNetworkOnline.value) {
            ScreenDestination.CLOUD_LIVE
        } else {
            ScreenDestination.DASHBOARD
        }
        assertEquals(expectedInitial, vm.currentScreen.value)
        vm.switchToNativeWorkspace()
        assertEquals(ScreenDestination.DASHBOARD, vm.currentScreen.value)
        assertTrue(vm.cpuCoreCount >= 1)
    }

    @Test
    fun `MainDashboardScreen renders minimal cinematic header, circular reactor, voice pill, central chat input, 4 shortcuts, and slim status bar`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MainDashboardScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("home_minimal_header").assertExists()
        composeTestRule.onAllNodesWithText("COSMIC INTELLIGENCE").onFirst().assertExists()
        composeTestRule.onNodeWithTag("hero_command_core_card").assertExists()
        composeTestRule.onNodeWithTag("arc_reactor_12_sector").assertExists()
        composeTestRule.onNodeWithTag("home_greeting_card").assertExists()
        composeTestRule.onNodeWithTag("talk_to_jarvis_button").assertExists()
        composeTestRule.onNodeWithTag("dashboard_chat_input").assertExists()
        composeTestRule.onNodeWithTag("home_attach_btn").assertExists()
        composeTestRule.onNodeWithTag("home_input_mic_btn").assertExists()
        composeTestRule.onNodeWithTag("home_chat_send_btn").assertExists()

        // 4 compact quick access shortcuts
        composeTestRule.onNodeWithTag("shortcut_am_player").assertExists()
        composeTestRule.onNodeWithTag("shortcut_browser").assertExists()
        composeTestRule.onNodeWithTag("shortcut_memory").assertExists()
        composeTestRule.onNodeWithTag("shortcut_tasks_notes").assertExists()

        // Minimal 4-item system status bar & removal of large telemetry dashboard clutter
        composeTestRule.onNodeWithTag("home_system_status_bar").assertExists()
        composeTestRule.onNodeWithTag("ai_core_overview_panel").assertDoesNotExist()

        // Shortcut navigation works via existing destinations
        composeTestRule.onNodeWithTag("shortcut_am_player").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        assertEquals(ScreenDestination.YOUTUBE_MEDIA, vm.currentScreen.value)
    }

    @Test
    fun `default user preferences select ARC_REACTOR central visual mode`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)
        assertEquals(CoreVisualMode.ARC_REACTOR, vm.userPreferences.value.coreVisualMode)
    }
}
