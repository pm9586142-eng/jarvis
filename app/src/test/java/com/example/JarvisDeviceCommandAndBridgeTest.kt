package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.agents.JarvisLanguage
import com.example.phone.BleIncomingMessage
import com.example.phone.BluetoothBridgeManager
import com.example.phone.BluetoothBridgeUiState
import com.example.phone.BluetoothDeviceItem
import com.example.phone.DiscoveredAmServer
import com.example.phone.PhoneActionExecutor
import com.example.phone.PhoneBridgeUiState
import com.example.phone.WifiDiscoveryUiState
import com.example.phone.WifiLanDiscoveryManager
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.components.CinematicOpeningScreen
import com.example.ui.components.PhoneBridgeDialogSurface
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

        // New phone control commands
        val volUp = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Volume up")
        assertEquals(JarvisDeviceIntent.PHONE_VOLUME_CONTROL, volUp?.intent)
        assertEquals("up", volUp?.actionTarget)

        val torchOn = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Turn on flashlight")
        assertEquals(JarvisDeviceIntent.PHONE_FLASHLIGHT, torchOn?.intent)
        assertEquals("on", torchOn?.actionTarget)

        val battery = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Battery status")
        assertEquals(JarvisDeviceIntent.PHONE_BATTERY_STATUS, battery?.intent)

        val notif = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open notifications")
        assertEquals(JarvisDeviceIntent.PHONE_OPEN_NOTIFICATIONS, notif?.intent)
        assertTrue(notif?.requiresAccessibility == true)

        val tap = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Tap on Skip")
        assertEquals(JarvisDeviceIntent.PHONE_TAP_ELEMENT, tap?.intent)
        assertEquals("skip", tap?.actionTarget)
        assertTrue(tap?.requiresAccessibility == true)

        val scrollDown = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Scroll down")
        assertEquals(JarvisDeviceIntent.PHONE_SCROLL, scrollDown?.intent)
        assertEquals("down", scrollDown?.actionTarget)

        val call = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Call Rahul")
        assertEquals(JarvisDeviceIntent.PHONE_CALL, call?.intent)
        assertEquals("rahul", call?.actionTarget)
        assertTrue(call?.requiresConfirmation == true)

        val sms = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Send SMS to Priya saying Hello")
        assertEquals(JarvisDeviceIntent.PHONE_SMS, sms?.intent)
        assertEquals("priya", sms?.actionTarget)
        assertEquals("hello", sms?.messageBody)
        assertTrue(sms?.requiresConfirmation == true)

        // Wi-Fi & Bluetooth commands
        val btConnect = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Connect my phone via Bluetooth")
        assertEquals(JarvisDeviceIntent.CONNECT_PHONE_BLUETOOTH, btConnect?.intent)

        val wifiScan = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Scan Wi-Fi servers")
        assertEquals(JarvisDeviceIntent.SCAN_WIFI_SERVERS, wifiScan?.intent)

        val btScan = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Scan nearby Bluetooth devices")
        assertEquals(JarvisDeviceIntent.PHONE_BLUETOOTH_SCAN, btScan?.intent)

        val wifiPanel = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Open Wi-Fi settings")
        assertEquals(JarvisDeviceIntent.PHONE_WIFI_CONTROL, wifiPanel?.intent)

        val btPanel = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Bluetooth settings kholo")
        assertEquals(JarvisDeviceIntent.PHONE_BLUETOOTH_CONTROL, btPanel?.intent)
    }

    @Test
    fun `PhoneActionExecutor honestly reports missing Accessibility permission and missing apps without faking success`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = PhoneActionExecutor(context)

        val backRes = executor.goBack()
        assertFalse(backRes.ok)
        assertEquals("ACCESSIBILITY_SERVICE", backRes.missingPermission)
        assertEquals("ACCESSIBILITY_REQUIRED", backRes.code)

        val tapRes = executor.tapElement("Skip")
        assertFalse(tapRes.ok)
        assertEquals("ACCESSIBILITY_SERVICE", tapRes.missingPermission)
        assertEquals("ACCESSIBILITY_REQUIRED", tapRes.code)

        val callRes = executor.handleCall("9876543210", confirmed = false)
        assertTrue(callRes.ok)
        assertTrue(callRes.requiresConfirmation)
        assertEquals("CONFIRMATION_REQUIRED", callRes.code)
        assertNotNull(executor.getPendingConfirmation())

        val cancelRes = executor.confirmPendingAction(false)
        assertTrue(cancelRes.ok)
        assertEquals("ACTION_CANCELLED", cancelRes.code)
        assertNull(executor.getPendingConfirmation())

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

    @Test
    fun `WifiLanDiscoveryManager and BluetoothBridgeManager protocol helpers work accurately`() {
        val candidates = WifiLanDiscoveryManager.buildSubnetCandidateIps("192.168.1.42")
        assertEquals(253, candidates.size)
        assertFalse(candidates.contains("192.168.1.42"))
        assertTrue(candidates.contains("192.168.1.1"))
        assertEquals("http://192.168.1.10:8787", WifiLanDiscoveryManager.normalizeServerUrl("192.168.1.10", 8787))

        assertEquals(
            "9a7c0001-4e6f-4d28-a6b0-1c8e2b5a4e00",
            BluetoothBridgeManager.AM_AI_BLE_SERVICE_UUID.toString()
        )

        val buffer = StringBuilder()
        val pairJson = """{"t":"PAIR","c":"482910","s":"sess_99","u":"http://192.168.1.10:8787"}""" + "\n"
        val rawBytes = pairJson.toByteArray(Charsets.UTF_8)
        val lines = mutableListOf<String>()
        var offset = 0
        while (offset < rawBytes.size) {
            val end = minOf(offset + 20, rawBytes.size)
            lines.addAll(BluetoothBridgeManager.appendChunkAndDrainLines(buffer, rawBytes.copyOfRange(offset, end)))
            offset = end
        }
        assertEquals(1, lines.size)

        val pairMsg = BluetoothBridgeManager.parseBleLineMessage(lines.first()) as? BleIncomingMessage.PairRequest
        assertNotNull(pairMsg)
        assertEquals("482910", pairMsg?.pairingCode)
        assertEquals("sess_99", pairMsg?.sessionId)
        assertEquals("http://192.168.1.10:8787", pairMsg?.baseUrl)

        val cmdLine = """{"t":"CMD","intent":"OPEN_PHONE_APP","rawText":"open whatsapp","entity":{"appKey":"whatsapp","displayName":"WhatsApp","androidPackages":["com.whatsapp"]}}"""
        val cmdMsg = BluetoothBridgeManager.parseBleLineMessage(cmdLine) as? BleIncomingMessage.CommandRequest
        assertNotNull(cmdMsg)
        assertEquals("OPEN_PHONE_APP", cmdMsg?.intent)
        assertEquals("whatsapp", cmdMsg?.entity?.appKey)
    }

    @Test
    fun `PhoneBridgeDialog renders Pairing, Wi-Fi LAN, and Bluetooth tabs cleanly`() {
        var wifiScanClicked = false
        var bleToggleValue: Boolean? = null

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                PhoneBridgeDialogSurface(
                    bridgeState = PhoneBridgeUiState(),
                    defaultServerUrl = "http://192.168.1.10:8787",
                    wifiState = WifiDiscoveryUiState(
                        wifiConnected = true,
                        localIpAddress = "192.168.1.42",
                        servers = listOf(
                            DiscoveredAmServer(
                                name = "AM AI (Desktop)",
                                host = "192.168.1.10",
                                port = 8787,
                                url = "http://192.168.1.10:8787",
                                source = "mDNS (_amai._tcp)",
                                mdnsActive = true
                            )
                        )
                    ),
                    bluetoothState = BluetoothBridgeUiState(
                        bluetoothSupported = true,
                        bluetoothEnabled = true,
                        permissionsGranted = true,
                        bondedDevices = listOf(
                            BluetoothDeviceItem(
                                name = "AM Desktop",
                                address = "AA:BB:CC:DD:EE:FF",
                                typeLabel = "Dual BT/BLE",
                                bonded = true
                            )
                        )
                    ),
                    onDismiss = {},
                    onPair = { _, _ -> },
                    onDisconnect = {},
                    onRequestScreenMirror = {},
                    onStopScreenMirror = {},
                    onOpenAccessibilitySettings = {},
                    onStartWifiScan = { wifiScanClicked = true },
                    onToggleBleDiscoverable = { bleToggleValue = it }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(200)

        composeTestRule.onNodeWithTag("phone_bridge_tab_pairing").assertExists()
        composeTestRule.onNodeWithTag("phone_bridge_tab_wifi").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        composeTestRule.onNodeWithTag("wifi_scan_btn").performClick()
        assertTrue(wifiScanClicked)
        composeTestRule.onNodeWithTag("wifi_discovered_server_item").assertExists()

        composeTestRule.onNodeWithTag("phone_bridge_tab_bluetooth").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        composeTestRule.onNodeWithTag("ble_discoverable_btn").performClick()
        assertEquals(true, bleToggleValue)
        composeTestRule.onNodeWithTag("bt_scan_nearby_btn").assertExists()
    }

    @Test
    fun `PhoneActionExecutor raw intent extraction, safe mute, ScreenMirrorService stop, and bridge URL normalization work cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = PhoneActionExecutor(context)

        // Target extraction preserves real payloads without verb prefixes
        assertEquals("Skip", executor.extractTapTarget("click Skip"))
        assertEquals("Accept Cookies", executor.extractTapTarget("Tap on Accept Cookies"))
        assertEquals("Hello World", executor.extractTypeText("type Hello World"))
        assertEquals("left", executor.extractSwipeDirection("swipe left"))
        assertEquals("on", executor.extractFlashlightAction("turn on flashlight"))
        assertEquals("off", executor.extractFlashlightAction("flashlight band karo"))
        assertEquals("wifi", executor.extractSettingsTarget("open wifi settings"))
        assertEquals("Rahul", executor.extractCallTarget("call Rahul confirmed"))

        // Mute / unmute must never throw uncaught SecurityException when DND policy access is absent
        val muteRes = executor.executeByRawIntent("PHONE_VOLUME_CONTROL", null, "mute phone")
        assertTrue(muteRes.ok)
        val unmuteRes = executor.executeByRawIntent("PHONE_VOLUME_CONTROL", null, "unmute")
        assertTrue(unmuteRes.ok)

        // ScreenMirrorService.stop resets mirroring state cleanly without background startService crash
        com.example.phone.ScreenMirrorService.stop(context)
        assertFalse(com.example.phone.ScreenMirrorService.isMirroring.value)

        // Bridge URL normalization picks http for private LAN / .local and https for public domains
        assertEquals("http://192.168.1.44:8787", com.example.phone.PhoneBridgeManager.normalizeBridgeServerUrl("192.168.1.44:8787/"))
        assertEquals("http://desktop.local:8787", com.example.phone.PhoneBridgeManager.normalizeBridgeServerUrl("desktop.local:8787"))
        assertEquals("https://amai.example.com", com.example.phone.PhoneBridgeManager.normalizeBridgeServerUrl("amai.example.com"))
    }

    @Test
    fun `PhoneActionExecutor validates normalized gestures, find phone ring, and clipboard sync reliably`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executor = PhoneActionExecutor(context)

        // Registry parses ring & clipboard intents across English & Hinglish
        val ringCmd = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Ring my phone")
        assertEquals(JarvisDeviceIntent.PHONE_FIND_RING, ringCmd?.intent)
        val stopRingCmd = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Stop ringing")
        assertEquals(JarvisDeviceIntent.PHONE_STOP_RING, stopRingCmd?.intent)
        val setClipCmd = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Copy to phone clipboard: AM AI 2026")
        assertEquals(JarvisDeviceIntent.PHONE_SET_CLIPBOARD, setClipCmd?.intent)
        assertEquals("am ai 2026", setClipCmd?.actionTarget)
        val getClipCmd = JarvisDeviceCommandRegistry.parseJarvisDeviceCommand("Get phone clipboard")
        assertEquals(JarvisDeviceIntent.PHONE_GET_CLIPBOARD, getClipCmd?.intent)

        // Normalized tap/swipe bounds clamping & non-finite guard
        val coords = executor.parseNormalizedCoords(
            "tap",
            org.json.JSONObject().apply {
                put("x", 0.0)
                put("y", 1.5)
            }
        )
        assertNotNull(coords)
        assertEquals(0.02, coords!!.first, 0.0001)
        assertEquals(0.98, coords.second, 0.0001)

        val fallbackCoords = executor.parseNormalizedCoords("tap at 0.35 0.65", null)
        assertNotNull(fallbackCoords)
        assertEquals(0.35, fallbackCoords!!.first, 0.0001)
        assertEquals(0.65, fallbackCoords.second, 0.0001)
        assertNull(executor.parseNormalizedCoords("tap without numbers", org.json.JSONObject().put("x", "invalid")))

        val swipePts = executor.parseNormalizedSwipe(
            "swipe",
            org.json.JSONObject().apply {
                put("x1", 0.5)
                put("y1", 0.8)
                put("x2", 0.5)
                put("y2", 0.2)
            }
        )
        assertNotNull(swipePts)
        assertEquals(listOf(0.5, 0.8, 0.5, 0.2), swipePts)
        assertNull(executor.parseNormalizedSwipe("swipe bad", null))

        // Invalid coords vs Accessibility gate
        val invalidTap = executor.executeByRawIntent("PHONE_TAP_AT", null, "tap missing", null)
        assertFalse(invalidTap.ok)
        assertEquals("INVALID_COORDS", invalidTap.code)

        val validTapNoA11y = executor.executeByRawIntent(
            "PHONE_TAP_AT",
            null,
            "tap",
            org.json.JSONObject().apply {
                put("x", 0.5)
                put("y", 0.5)
            }
        )
        assertFalse(validTapNoA11y.ok)
        assertEquals("ACCESSIBILITY_REQUIRED", validTapNoA11y.code)

        // Clipboard round-trip via executeByRawIntent meta
        val emptyClip = executor.setClipboardText("   ")
        assertFalse(emptyClip.ok)
        assertEquals("EMPTY_CLIPBOARD", emptyClip.code)

        val setClipRes = executor.executeByRawIntent(
            "PHONE_SET_CLIPBOARD",
            null,
            "copy to phone clipboard: ignored",
            org.json.JSONObject().put("clipboardText", "JarvisBridgeSync-99")
        )
        assertTrue(setClipRes.ok)
        assertEquals("JarvisBridgeSync-99", setClipRes.clipboardText)

        val getClipRes = executor.executeByRawIntent("PHONE_GET_CLIPBOARD", null, "get phone clipboard", null)
        assertTrue(getClipRes.ok)
        assertEquals("JarvisBridgeSync-99", getClipRes.clipboardText)

        // Find phone ring + stop ring toggle state cleanly
        val startRingRes = executor.executeByRawIntent("PHONE_FIND_RING", null, "ring my phone", null)
        assertTrue(startRingRes.ok)
        assertTrue(executor.isFindRingActive.value)

        val stopRingRes = executor.executeByRawIntent("PHONE_STOP_RING", null, "stop ringing", null)
        assertTrue(stopRingRes.ok)
        assertFalse(executor.isFindRingActive.value)
    }
}

