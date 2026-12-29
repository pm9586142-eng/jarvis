package com.example

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import com.example.floating.FloatingAssistantBridge
import com.example.floating.FloatingAssistantService
import com.example.floating.FloatingOrbEdge
import com.example.floating.FloatingOrbQuickAction
import com.example.floating.FloatingOrbState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FloatingShortcutLifecycleTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        FloatingAssistantBridge.resetForTest()
        ShadowSettings.setCanDrawOverlays(false)
    }

    @After
    fun tearDown() {
        FloatingAssistantBridge.resetForTest()
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test
    fun `overlay permission check drives service start independently of microphone permission`() {
        // Without overlay permission, start() must refuse safely and report a clear error
        assertFalse(FloatingAssistantBridge.hasOverlayPermission(app))
        assertFalse(FloatingAssistantService.start(app))
        assertEquals(FloatingOrbState.ERROR, FloatingAssistantBridge.snapshot.value.orbState)
        assertNotNull(FloatingAssistantBridge.snapshot.value.errorMessage)

        // With overlay permission granted and NO microphone permission, start() MUST succeed
        ShadowSettings.setCanDrawOverlays(true)
        assertTrue(FloatingAssistantBridge.hasOverlayPermission(app))
        assertFalse(FloatingAssistantBridge.hasMicPermission(app))
        assertTrue(FloatingAssistantService.start(app))
    }

    @Test
    fun `service runs cleanly with overlay granted and mic denied and preserves user enabled flag`() {
        ShadowSettings.setCanDrawOverlays(true)
        var enabledCallbacks = mutableListOf<Boolean>()
        val host = object : FloatingAssistantBridge.AssistantHostCallbacks {
            override fun onOrbStartListening() {}
            override fun onOrbStopListening() {}
            override fun onOrbStopSpeaking() {}
            override fun onOrbPositionChanged(edge: FloatingOrbEdge, yRatio: Float) {}
            override fun onOrbHiddenChanged(hidden: Boolean) {}
            override fun onOrbEnabledChanged(enabled: Boolean) { enabledCallbacks.add(enabled) }
        }
        FloatingAssistantBridge.attachHost(host)

        val controller = Robolectric.buildService(
            FloatingAssistantService::class.java,
            Intent(app, FloatingAssistantService::class.java).apply {
                action = FloatingAssistantService.ACTION_START
            }
        )
        controller.create().startCommand(0, 1)

        val snap = FloatingAssistantBridge.snapshot.value
        assertTrue("Service must stay running even when mic is denied", snap.isServiceRunning)
        assertNull(snap.errorMessage)
        assertTrue(snap.micPrivacyLabel.contains("orb stays visible", ignoreCase = true))
        assertTrue("Transient startup must never disable user preference", enabledCallbacks.isEmpty())

        // Calling ACTION_START repeatedly must keep running cleanly without disabling
        controller.startCommand(0, 2)
        assertTrue(FloatingAssistantBridge.snapshot.value.isServiceRunning)

        // Android may recreate a sticky foreground service with a null intent after a kill.
        val restartResult = controller.get().onStartCommand(null, 0, 3)
        assertEquals(android.app.Service.START_STICKY, restartResult)
        assertTrue(FloatingAssistantBridge.snapshot.value.isServiceRunning)

        // ACTION_STOP disables cleanly and stops service (and must not request sticky restart).
        val stopResult = controller.get().onStartCommand(
            Intent(app, FloatingAssistantService::class.java).apply {
                action = FloatingAssistantService.ACTION_STOP
            },
            0,
            4
        )
        assertEquals(android.app.Service.START_NOT_STICKY, stopResult)
        assertEquals(listOf(false), enabledCallbacks)
        assertFalse(FloatingAssistantBridge.snapshot.value.isServiceRunning)

        controller.destroy()
        FloatingAssistantBridge.detachHost(host)
    }

    @Test
    fun `service refuses to stay alive when overlay permission is missing on startCommand`() {
        ShadowSettings.setCanDrawOverlays(false)
        val controller = Robolectric.buildService(
            FloatingAssistantService::class.java,
            Intent(app, FloatingAssistantService::class.java).apply {
                action = FloatingAssistantService.ACTION_START
            }
        )
        controller.create().startCommand(0, 1)

        assertFalse(FloatingAssistantBridge.snapshot.value.isServiceRunning)
        assertEquals(FloatingOrbState.ERROR, FloatingAssistantBridge.snapshot.value.orbState)
        assertTrue(shadowOf(controller.get()).isStoppedBySelf)
        controller.destroy()
    }

    @Test
    fun `pending overlay enable flag consumes exactly once`() {
        assertFalse(FloatingAssistantBridge.isPendingEnableAfterOverlayGrant())
        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(true)
        assertTrue(FloatingAssistantBridge.isPendingEnableAfterOverlayGrant())
        assertTrue(FloatingAssistantBridge.consumePendingEnableAfterOverlayGrant())
        assertFalse(FloatingAssistantBridge.isPendingEnableAfterOverlayGrant())
        assertFalse(FloatingAssistantBridge.consumePendingEnableAfterOverlayGrant())
    }

    @Test
    fun `hidden state closes quick menu and expanded voice card cleanly`() {
        FloatingAssistantBridge.setQuickMenuOpen(true)
        assertTrue(FloatingAssistantBridge.snapshot.value.isQuickMenuOpen)
        assertFalse(FloatingAssistantBridge.snapshot.value.isExpanded)

        FloatingAssistantBridge.setExpanded(true)
        assertTrue(FloatingAssistantBridge.snapshot.value.isExpanded)
        assertFalse(FloatingAssistantBridge.snapshot.value.isQuickMenuOpen)

        FloatingAssistantBridge.setHidden(true)
        assertTrue(FloatingAssistantBridge.snapshot.value.isHidden)
        assertFalse(FloatingAssistantBridge.snapshot.value.isExpanded)
        assertFalse(FloatingAssistantBridge.snapshot.value.isQuickMenuOpen)

        FloatingAssistantBridge.setHidden(false)
        assertFalse(FloatingAssistantBridge.snapshot.value.isHidden)
    }

    @Test
    fun `position persistence clamps edge ratio and notifies attached host`() {
        var savedEdge: FloatingOrbEdge? = null
        var savedRatio = -1f
        val host = object : FloatingAssistantBridge.AssistantHostCallbacks {
            override fun onOrbStartListening() {}
            override fun onOrbStopListening() {}
            override fun onOrbStopSpeaking() {}
            override fun onOrbPositionChanged(edge: FloatingOrbEdge, yRatio: Float) {
                savedEdge = edge
                savedRatio = yRatio
            }
            override fun onOrbHiddenChanged(hidden: Boolean) {}
            override fun onOrbEnabledChanged(enabled: Boolean) {}
        }
        FloatingAssistantBridge.attachHost(host)
        FloatingAssistantBridge.notifyPositionSaved(FloatingOrbEdge.LEFT, 1.75f)
        assertEquals(FloatingOrbEdge.LEFT, savedEdge)
        assertEquals(1f, savedRatio, 0.001f)
        assertEquals(FloatingOrbEdge.LEFT, FloatingAssistantBridge.snapshot.value.edge)
        assertEquals(1f, FloatingAssistantBridge.snapshot.value.yRatio, 0.001f)
        FloatingAssistantBridge.detachHost(host)
    }

    @Test
    fun `all six quick menu actions round trip extras and route safely with detached recovery`() {
        assertEquals(6, FloatingOrbQuickAction.entries.size)
        val distinctExtras = FloatingOrbQuickAction.entries.map { it.extraValue }.toSet()
        assertEquals(6, distinctExtras.size)

        FloatingOrbQuickAction.entries.forEach { action ->
            assertEquals(action, FloatingOrbQuickAction.fromExtra(action.extraValue))
            // Detached host returns false so service can launch MainActivity safely
            assertFalse(FloatingAssistantBridge.requestQuickAction(action))
        }
        assertNull(FloatingOrbQuickAction.fromExtra("unknown_action"))

        val received = mutableListOf<FloatingOrbQuickAction>()
        val host = object : FloatingAssistantBridge.AssistantHostCallbacks {
            override fun onOrbStartListening() {}
            override fun onOrbStopListening() {}
            override fun onOrbStopSpeaking() {}
            override fun onOrbPositionChanged(edge: FloatingOrbEdge, yRatio: Float) {}
            override fun onOrbHiddenChanged(hidden: Boolean) {}
            override fun onOrbEnabledChanged(enabled: Boolean) {}
            override fun onOrbQuickAction(action: FloatingOrbQuickAction) { received.add(action) }
        }
        FloatingAssistantBridge.attachHost(host)
        FloatingOrbQuickAction.entries.forEach { action ->
            assertTrue(FloatingAssistantBridge.requestQuickAction(action))
        }
        assertEquals(FloatingOrbQuickAction.entries, received)

        FloatingAssistantBridge.setError("Temporary failure")
        assertEquals(FloatingOrbState.ERROR, FloatingAssistantBridge.snapshot.value.orbState)
        FloatingAssistantBridge.clearError()
        assertEquals(FloatingOrbState.IDLE, FloatingAssistantBridge.snapshot.value.orbState)
        assertNull(FloatingAssistantBridge.snapshot.value.errorMessage)
        FloatingAssistantBridge.detachHost(host)
    }

    @Test
    fun `manifest declares specialUse foreground service type and quick menu strings`() {
        val pm = app.packageManager
        val serviceInfo = pm.getServiceInfo(
            android.content.ComponentName(app, FloatingAssistantService::class.java),
            PackageManager.GET_META_DATA
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            serviceInfo.foregroundServiceType
        )
        assertEquals("Image Translation", app.getString(R.string.floating_orb_menu_image_translation))
        assertEquals("Circle to Search", app.getString(R.string.floating_orb_menu_circle_to_search))
        assertEquals("Ask About the Screen", app.getString(R.string.floating_orb_menu_ask_screen))
        assertEquals("Ask AM AI", app.getString(R.string.floating_orb_menu_ask_ai))
        assertEquals("Voice Assistant", app.getString(R.string.floating_orb_menu_voice_assistant))
        assertEquals("Skydive Agent", app.getString(R.string.floating_orb_menu_skydive))
        assertEquals("FLOATING AM BALL", app.getString(R.string.floating_orb_dashboard_title))
    }
}
