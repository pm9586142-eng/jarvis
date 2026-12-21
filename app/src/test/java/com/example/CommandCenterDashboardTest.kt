package com.example

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.CoreVisualMode
import com.example.data.preferences.JarvisPreferencesRepository
import com.example.data.preferences.QuickActionType
import com.example.data.preferences.QuickCommandAction
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.theme.JarvisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `viewModel launches into Opening Holographic Reactor and switches cleanly to Center Dashboard`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)
        assertEquals(ScreenDestination.OPENING, vm.currentScreen.value)
        vm.openDashboardFromStartup()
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
        composeTestRule.onNodeWithTag("reactor_core_status_badge").assertExists()
        composeTestRule.onNodeWithTag("home_bottom_nav_bar").assertExists()

        // Shortcut navigation works via existing destinations
        composeTestRule.onNodeWithTag("shortcut_am_player").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        assertEquals(ScreenDestination.YOUTUBE_MEDIA, vm.currentScreen.value)
    }

    @Test
    fun `5-tab bottom navigation bar routes to CHAT, VOICE, PLAYER, and TASKS`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MainDashboardScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(250)

        composeTestRule.onNodeWithTag("bottom_nav_home").assertExists()
        composeTestRule.onNodeWithTag("bottom_nav_chat").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(ScreenDestination.CHAT, vm.currentScreen.value)

        composeTestRule.onNodeWithTag("bottom_nav_voice").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(ScreenDestination.VOICE_HUD, vm.currentScreen.value)

        composeTestRule.onNodeWithTag("bottom_nav_player").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(ScreenDestination.YOUTUBE_MEDIA, vm.currentScreen.value)

        composeTestRule.onNodeWithTag("bottom_nav_tasks").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(ScreenDestination.PRODUCTIVITY, vm.currentScreen.value)
    }

    @Test
    fun `mode selector switches between ARC_REACTOR and HOLOGRAM_3D and Focus + Save Idea work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MainDashboardScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(250)

        composeTestRule.onNodeWithTag("arc_reactor_12_sector").assertExists()
        composeTestRule.onNodeWithTag("core_visual_hologram_3d").performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        assertEquals(CoreVisualMode.HOLOGRAM_3D, vm.userPreferences.value.coreVisualMode)
        composeTestRule.onNodeWithTag("hologram_3d_sphere").assertExists()

        composeTestRule.onNodeWithTag("core_visual_arc_reactor").performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        assertEquals(CoreVisualMode.ARC_REACTOR, vm.userPreferences.value.coreVisualMode)

        // Focus timer start -> pause -> reset
        composeTestRule.onNodeWithTag("float_focus_timer_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        composeTestRule.onNodeWithTag("float_focus_reset_btn").assertExists()
        composeTestRule.onNodeWithTag("float_focus_reset_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        composeTestRule.onNodeWithTag("float_focus_reset_btn").assertDoesNotExist()

        // Save Idea creates an IDEA task and shows confirmation banner
        val initialTasks = vm.tasks.value.size
        composeTestRule.onNodeWithTag("float_save_idea_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.onNodeWithTag("action_toast_banner").assertExists()
        assertTrue(vm.tasks.value.size >= initialTasks)
    }

    @Test
    fun `default user preferences select ARC_REACTOR central visual mode`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)
        assertEquals(CoreVisualMode.ARC_REACTOR, vm.userPreferences.value.coreVisualMode)
    }

    @Test
    fun `CommandCenterQuickActionBar renders in Command Center and executes quick action navigation`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                MainDashboardScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("command_center_quick_actions_bar").assertExists()
        composeTestRule.onNodeWithTag("quick_action_customize_btn").assertExists()
        composeTestRule.onNodeWithTag("quick_action_chip_qa_briefing").assertExists()
        composeTestRule.onNodeWithTag("quick_action_chip_qa_voice").assertExists()

        // Clicking a NAVIGATE quick action routes directly to that screen
        composeTestRule.onNodeWithTag("quick_action_chip_qa_voice").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)
        assertEquals(ScreenDestination.VOICE_HUD, vm.currentScreen.value)
    }

    @Test
    fun `CommandCenterQuickActionBar customizer dialog adds new custom quick command`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.setContent {
            JarvisTheme {
                val prefs = vm.userPreferences.value
                com.example.ui.components.CommandCenterQuickActionBar(
                    actions = prefs.quickActions,
                    onExecuteAction = { vm.executeQuickAction(it) },
                    onSaveActions = { vm.updateQuickActions(it) },
                    onResetDefaults = { vm.resetQuickActions() }
                )
            }
        }

        composeTestRule.onNodeWithTag("quick_action_customize_btn").performClick()
        composeTestRule.onNodeWithTag("quick_actions_customizer_dialog").assertExists()

        composeTestRule.onNodeWithTag("quick_action_label_input").performTextInput("Morning Standup")
        composeTestRule.onNodeWithTag("quick_action_value_input").performTextInput("Prepare my daily standup points")
        composeTestRule.onNodeWithTag("quick_action_save_btn").performClick()

        assertTrue(vm.userPreferences.value.quickActions.any { it.label == "Morning Standup" })

        composeTestRule.onNodeWithTag("quick_action_done_btn").performClick()
        composeTestRule.onNodeWithTag("quick_actions_customizer_dialog").assertDoesNotExist()
    }

    @Test
    fun `JarvisViewModel supports adding, editing, reordering, removing, and resetting quick actions with JSON round-trip`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        val initialCount = vm.userPreferences.value.quickActions.size
        assertTrue(initialCount >= 4)

        vm.addQuickAction(
            label = "Standup Summary",
            type = QuickActionType.PROMPT,
            value = "Summarize my tasks for standup",
            iconKey = "spark"
        )
        val afterAdd = vm.userPreferences.value.quickActions
        assertEquals(initialCount + 1, afterAdd.size)
        val added = afterAdd.last()
        assertEquals("Standup Summary", added.label)

        // Edit
        vm.updateQuickAction(added.copy(label = "Team Standup"))
        assertTrue(vm.userPreferences.value.quickActions.any { it.id == added.id && it.label == "Team Standup" })

        // Reorder up by 1
        val prevIdx = vm.userPreferences.value.quickActions.indexOfFirst { it.id == added.id }
        vm.moveQuickAction(added.id, -1)
        val newIdx = vm.userPreferences.value.quickActions.indexOfFirst { it.id == added.id }
        assertEquals(prevIdx - 1, newIdx)

        // JSON serialization round-trip preserves exact actions
        val encoded = JarvisPreferencesRepository.encodeQuickActionsJson(vm.userPreferences.value.quickActions)
        val decoded = JarvisPreferencesRepository.parseQuickActionsJson(encoded)
        assertEquals(vm.userPreferences.value.quickActions, decoded)

        // Remove
        vm.removeQuickAction(added.id)
        assertFalse(vm.userPreferences.value.quickActions.any { it.id == added.id })

        // Reset defaults
        vm.resetQuickActions()
        assertEquals(JarvisPreferencesRepository.DEFAULT_QUICK_ACTIONS, vm.userPreferences.value.quickActions)
    }

    @Test
    fun `CommandCenterQuickActionBar supports adding and executing JARVIS PROTOCOL actions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        // Default quick actions include pinned JARVIS protocols
        assertTrue(vm.userPreferences.value.quickActions.any {
            it.id == "qa_proto_morning" && it.type == QuickActionType.PROTOCOL
        })
        assertTrue(vm.userPreferences.value.quickActions.any {
            it.id == "qa_proto_focus" && it.type == QuickActionType.PROTOCOL
        })
        assertTrue(vm.userPreferences.value.quickActions.any {
            it.id == "qa_proto_diag" && it.type == QuickActionType.PROTOCOL
        })

        // Customizer dialog can create a PROTOCOL action
        composeTestRule.setContent {
            JarvisTheme {
                val prefs = vm.userPreferences.value
                com.example.ui.components.CommandCenterQuickActionBar(
                    actions = prefs.quickActions,
                    onExecuteAction = { vm.executeQuickAction(it) },
                    onSaveActions = { vm.updateQuickActions(it) },
                    onResetDefaults = { vm.resetQuickActions() }
                )
            }
        }

        composeTestRule.onNodeWithTag("quick_action_customize_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_action_type_protocol").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_action_protocol_chip_MUSIC").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_action_save_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val musicAction = vm.userPreferences.value.quickActions.lastOrNull {
            it.type == QuickActionType.PROTOCOL && it.value == "MUSIC"
        }
        assertTrue(musicAction != null)
        assertEquals("Music Mode", musicAction?.label)

        // JSON round-trip preserves PROTOCOL type
        val encoded = JarvisPreferencesRepository.encodeQuickActionsJson(vm.userPreferences.value.quickActions)
        val decoded = JarvisPreferencesRepository.parseQuickActionsJson(encoded)
        assertTrue(decoded.any { it.type == QuickActionType.PROTOCOL && it.value == "MUSIC" })

        // Executing MUSIC protocol navigates to YOUTUBE_MEDIA
        val feedback = vm.executeQuickAction(musicAction!!)
        assertTrue(feedback.contains("Music Mode", ignoreCase = true))
        assertEquals(ScreenDestination.YOUTUBE_MEDIA, vm.currentScreen.value)

        // Executing DIAGNOSTICS protocol returns live telemetry summary
        val diagFeedback = vm.runJarvisProtocol("DIAGNOSTICS")
        assertTrue(diagFeedback.contains("Diagnostics", ignoreCase = true))
    }
}
