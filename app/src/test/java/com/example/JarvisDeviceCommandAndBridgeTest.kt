package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.agents.JarvisLanguage
import com.example.phone.PhoneActionExecutor
import com.example.phone.PhoneBridgeUiState
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.components.CinematicOpeningScreen
import com.example.ui.theme.JarvisTheme
import com.example.voice.AppLaunchEntity
import com.example.voice.DashboardReplyDecision
import com.example.voice.JarvisDeviceCommandRegistry
import com.example.voice.JarvisDeviceIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp")
class JarvisDeviceCommandAndBridgeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `dashboard permission reply parses English Hindi Hinglish and rejects unrelated speech`() {
        assertEquals(DashboardReplyDecision.YES, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Yes"))
        assertEquals(DashboardReplyDecision.YES, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Haan"))
        assertEquals(DashboardReplyDecision.YES, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Dashboard kholo"))
        assertEquals(DashboardReplyDecision.YES, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Open my dashboard"))

        assertEquals(DashboardReplyDecision.NO, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("No"))
        assertEquals(DashboardReplyDecision.NO, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Nahi"))
        assertEquals(DashboardReplyDecision.NO, JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Abhi nahi"))

        assertNull(JarvisDeviceCommandRegistry.parseDashboardPermissionReply(""))
        assertNull(JarvisDeviceCommandRegistry.parseDashboardPermissionReply("Tell me a joke"))
    }

    @Test
    fun `command registry parses wake words app entities settings and Android navigation`() {
        val wake = JarvisDeviceCommandRegistry.detectWakeWord("Hey AM AI, open YouTube.")
        assertTrue(wake.detected)
        assertEquals("open youtube", wake.strippedCommand)

        val yt = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Hey AM AI, open YouTube.")
        assertEquals(JarvisDeviceIntent.OPEN_PHONE_APP, yt?.intent)
        assertEquals("youtube", yt?.entity?.appKey)

        val wa = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open WhatsApp on my phone.")
        assertEquals(JarvisDeviceIntent.OPEN_PHONE_APP, wa?.intent)
        assertEquals("whatsapp", wa?.entity?.appKey)
        assertTrue(wa?.explicitPhoneTarget == true)

        val ig = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Instagram kholo")
        assertEquals(JarvisDeviceIntent.OPEN_PHONE_APP, ig?.intent)
        assertEquals("instagram", ig?.entity?.appKey)

        val jio = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open Jio settings")
        assertEquals(JarvisDeviceIntent.OPEN_PHONE_APP, jio?.intent)
        assertEquals("jio_settings", jio?.entity?.appKey)
        assertEquals("android.settings.NETWORK_OPERATOR_SETTINGS", jio?.entity?.intentAction)

        val cam = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open the camera")
        assertEquals(JarvisDeviceIntent.OPEN_CAMERA, cam?.intent)

        val back = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Go back")
        assertEquals(JarvisDeviceIntent.GO_BACK, back?.intent)
        assertTrue(back?.requiresAccessibility == true)

        val home = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Go to home screen")
        assertEquals(JarvisDeviceIntent.GO_HOME, home?.intent)

        val mirror = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Show my phone screen")
        assertEquals(JarvisDeviceIntent.SHOW_PHONE_SCREEN, mirror?.intent)
        assertTrue(mirror?.requiresMediaProjection == true)

        val dash = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open my AM AI dashboard")
        assertEquals(JarvisDeviceIntent.OPEN_DASHBOARD, dash?.intent)

        val stop = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Stop listening")
        assertEquals(JarvisDeviceIntent.STOP_LISTENING, stop?.intent)

        // Hindi Devanagari phrasing
        val hi = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("इंस्टाग्राम खोलो", JarvisLanguage.HINDI)
        assertEquals(JarvisDeviceIntent.OPEN_PHONE_APP, hi?.intent)
        assertEquals("instagram", hi?.entity?.appKey)
    }

    @Test
    fun `PhoneActionExecutor honestly reports missing Accessibility permission and missing apps without faking success`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = PhoneActionExecutor(context)

        val backRes = executor.goBack()
        assertFalse(backRes.ok)
        assertEquals("ACCESSIBILITY_SERVICE", backRes.missingPermission)
        assertEquals("ACCESSIBILITY_REQUIRED", backRes.code)

        val missingAppRes = executor.launchEntity(
            AppLaunchEntity(
                appKey = "nonexistent_app_xyz",
                displayName = "Nonexistent XYZ",
                androidPackages = listOf("com.nonexistent.xyz.fake")
            )
        )
        assertFalse(missingAppRes.ok)
        assertEquals("APP_NOT_INSTALLED", missingAppRes.code)

        val homeRes = executor.goHome()
        assertNotNull(homeRes.message)
    }

    @Test
    fun `JarvisViewModel stays on OPENING screen on NO or non-dashboard commands and opens DASHBOARD on YES`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        assertEquals(ScreenDestination.OPENING, vm.currentScreen.value)

        // Saying NO keeps reactor active without opening dashboard
        vm.processVoiceInput("Abhi nahi")
        assertEquals(ScreenDestination.OPENING, vm.currentScreen.value)

        // Running a voice command from reactor stays on reactor unless dashboard requested
        vm.processVoiceInput("Go back")
        assertEquals(ScreenDestination.OPENING, vm.currentScreen.value)

        // Saying Dashboard kholo transitions to Dashboard
        vm.processVoiceInput("Dashboard kholo")
        assertEquals(ScreenDestination.DASHBOARD, vm.currentScreen.value)
    }

    @Test
    fun `CinematicOpeningScreen renders black orange-golden reactor UI and honors NO button calm idle transition`() {
        var stayIdleCalled = false
        var initializedCalled = false
        var connectPhoneClicked = false

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                CinematicOpeningScreen(
                    isListening = false,
                    isSpeaking = false,
                    isThinking = false,
                    audioLevel = 0f,
                    transcript = null,
                    lastCommandFeedback = null,
                    bridgeState = PhoneBridgeUiState(),
                    onSpeakStartupGreeting = { _, onDone -> onDone() },
                    onStartSingleReplyListen = { onSilence -> onSilence() },
                    onActivateVoiceCommand = {},
                    onStopVoiceCommand = {},
                    onOpenPhoneBridgeDialog = { connectPhoneClicked = true },
                    onInitializeJarvis = { initializedCalled = true },
                    onStayIdle = { stayIdleCalled = true }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(800)

        composeTestRule.onNodeWithTag("jarvis_startup_screen").assertExists()
        composeTestRule.onNodeWithTag("startup_connect_phone_btn").assertExists().performClick()
        assertTrue(connectPhoneClicked)

        composeTestRule.onNodeWithTag("dashboard_permission_prompt").assertExists()
        composeTestRule.onNodeWithTag("authenticate_system_btn").assertExists()
        composeTestRule.onNodeWithTag("stay_here_btn").assertExists().performClick()
        composeTestRule.mainClock.advanceTimeBy(100)

        assertTrue(stayIdleCalled)
        assertFalse(initializedCalled)
        // Reactor screen stays mounted in calm idle!
        composeTestRule.onNodeWithTag("jarvis_startup_screen").assertExists()
        composeTestRule.onNodeWithTag("enter_voice_mode_btn").assertExists()
    }
}
