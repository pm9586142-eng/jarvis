package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.agents.JarvisAgent
import com.example.bridge.AMNativeBridge
import com.example.sync.AndroidRemoteConfigSyncManager
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.components.ChatSidebarContent
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.JarvisTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1400dp")
class CloudLiveSyncTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `AndroidRemoteConfigSyncManager parses liveWebUrl cleanly`() {
        val mgr = AndroidRemoteConfigSyncManager(backendUrlProvider = { "https://jarvis-gray-three-59.vercel.app" })
        val snapshot = mgr.parseConfigJson(
            """
            {
              "version": 4,
              "liveWebUrl": "https://am-ai-live.example.com/",
              "activeProvider": "gemini",
              "defaultModel": "gemini-3.8-flash"
            }
            """.trimIndent(),
            fromCache = false,
            syncedAt = 1234L
        )
        assertEquals("https://am-ai-live.example.com", snapshot.liveWebUrl)
        assertEquals(4, snapshot.version)
    }

    @Test
    fun `JarvisViewModel resolves custom Cloud App URL, switches workspaces, and persists cloud mode flag`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        val defaultUrl = vm.resolveEffectiveCloudAppUrl()
        assertTrue(defaultUrl.startsWith("http"))

        vm.updateCloudAppUrl("https://custom-ai-studio-preview.vercel.app/")
        assertEquals("https://custom-ai-studio-preview.vercel.app", vm.resolveEffectiveCloudAppUrl())

        vm.switchToNativeWorkspace()
        assertEquals(ScreenDestination.DASHBOARD, vm.currentScreen.value)

        vm.openCloudLiveWorkspace()
        assertEquals(ScreenDestination.CLOUD_LIVE, vm.currentScreen.value)

        vm.updateCloudAppModeEnabled(false)
        val prefs = app.getSharedPreferences(JarvisViewModel.PREFS_NAME, Context.MODE_PRIVATE)
        assertEquals(false, prefs.getBoolean(JarvisViewModel.KEY_CLOUD_APP_MODE_ENABLED, true))
    }

    @Test
    fun `AMNativeBridge exposes Android app flag, version, and valid telemetry JSON`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)
        var syncTriggered = false

        val bridge = AMNativeBridge(
            context = app,
            viewModel = vm,
            webViewProvider = { null },
            onSyncReloadRequested = { syncTriggered = true },
            onRequestMicPermission = { cb -> cb(false) }
        )

        assertTrue(bridge.isAndroidApp())
        assertTrue(bridge.getAppVersion().isNotBlank())

        val telemetryJson = JSONObject(bridge.getDeviceTelemetryJson())
        assertTrue(telemetryJson.has("batteryLevel"))
        assertTrue(telemetryJson.has("ramUsedMb"))
        assertTrue(telemetryJson.has("ramTotalMb"))
        assertTrue(telemetryJson.has("networkType"))
        assertTrue(telemetryJson.getInt("cpuCores") >= 1)
        assertTrue(telemetryJson.has("deviceModel"))

        // Verify sync trigger helper doesn't throw when invoked
        bridge.syncWebUpdateNow()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(syncTriggered)
    }

    @Test
    fun `SettingsScreen renders AI Studio to Android Live Sync controls`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                SettingsScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("settings_cloud_live_card").assertExists()
        composeTestRule.onNodeWithTag("settings_cloud_live_switch").assertExists()
        composeTestRule.onNodeWithTag("settings_cloud_url_input").assertExists()
        composeTestRule.onNodeWithTag("settings_save_launch_cloud_btn").assertExists()
        composeTestRule.onNodeWithTag("settings_check_cloud_update_btn").assertExists()
    }

    @Test
    fun `ChatSidebarContent exposes Live Cloud UI workspace action`() {
        var navigatedTo: ScreenDestination? = null

        composeTestRule.setContent {
            JarvisTheme {
                Box(modifier = Modifier.width(300.dp).height(1100.dp)) {
                    ChatSidebarContent(
                        sessions = emptyList(),
                        activeSessionId = "s1",
                        sessionSearchQuery = "",
                        onSessionSearchChange = {},
                        selectedAgent = JarvisAgent.JARVIS_PRIME,
                        customAgents = emptyList(),
                        selectedCustomAgent = null,
                        showCollapseButton = false,
                        onCollapse = {},
                        onNewChat = {},
                        onSelectSession = {},
                        onToggleSaveSession = {},
                        onRenameSession = {},
                        onDeleteSession = {},
                        onSelectAgent = {},
                        onSelectCustomAgent = {},
                        onNavigate = { navigatedTo = it },
                        onClearHistory = {},
                        hasMessagesInActiveSession = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sidebar_cloud_live_btn").assertExists().performClick()
        assertEquals(ScreenDestination.CLOUD_LIVE, navigatedTo)
    }
}
