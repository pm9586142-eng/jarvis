package com.example

import com.example.agent.core.AppScopedNotesStore
import com.example.agent.core.ConfigSafetyFence
import com.example.agent.core.SixClockTelemetryBuffer
import com.example.agent.core.SixClockTrace
import com.example.agent.live.FreefallOperatingMode
import com.example.agent.live.FreefallRuntimeStatus
import com.example.agent.live.FreefallSessionController
import com.example.ui.ScreenDestination
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FreefallWorkspaceTest {

    @After
    fun tearDown() {
        FreefallSessionController.resetForTest()
        SixClockTelemetryBuffer.clear()
    }

    @Test
    fun `Freefall defaults to GUIDE mode and switches cleanly`() {
        FreefallSessionController.resetForTest()
        assertEquals(FreefallOperatingMode.GUIDE, FreefallSessionController.state.value.operatingMode)
        assertFalse(FreefallSessionController.shouldExecuteDirectly(FreefallOperatingMode.GUIDE, "tap"))
        assertFalse(FreefallSessionController.shouldExecuteDirectly(FreefallOperatingMode.DRY_RUN, "tap"))
        assertTrue(FreefallSessionController.shouldExecuteDirectly(FreefallOperatingMode.CONFIRM, "tap"))

        FreefallSessionController.setOperatingMode(FreefallOperatingMode.CONFIRM)
        assertEquals(FreefallOperatingMode.CONFIRM, FreefallSessionController.state.value.operatingMode)

        FreefallSessionController.onSessionStarted("Open settings", FreefallOperatingMode.DRY_RUN)
        assertEquals(FreefallRuntimeStatus.OBSERVING, FreefallSessionController.state.value.status)

        FreefallSessionController.onStopped("Stopped.")
        assertEquals(FreefallRuntimeStatus.STOPPED, FreefallSessionController.state.value.status)
    }

    @Test
    fun `Freefall export JSON redacts typed secrets and includes readiness and traces`() {
        val notes = AppScopedNotesStore(RuntimeEnvironment.getApplication())
        notes.setNote("com.android.chrome", "Prefer reader view. OTP is 776655")
        FreefallSessionController.recordTypedAction("Password box", "TopSecret99!")
        SixClockTelemetryBuffer.record(
            SixClockTrace(actionId = "ff_t1", actionKind = "GUIDE", observeMs = 15, inferenceMs = 120)
        )
        val readiness = ConfigSafetyFence.buildReadinessSnapshot(
            accessibilityEnabled = false,
            screenCaptureAllowed = true,
            providerConfigured = true
        )
        val exportText = FreefallSessionController.buildExportJson(notes, readiness)
        assertFalse(exportText.contains("776655"))
        assertFalse(exportText.contains("TopSecret99!"))
        assertTrue(exportText.contains("[typed 12 chars: password]"))

        val parsed = JSONObject(exportText)
        assertEquals("am_ai_freefall_local_export_v1", parsed.getString("schema"))
        assertEquals("ANDROID", parsed.getString("platform"))
        assertEquals(1, parsed.getJSONArray("traces").length())

        FreefallSessionController.clearLocalTimelineAndTraces(notes)
        assertTrue(FreefallSessionController.state.value.timeline.isEmpty())
        assertTrue(SixClockTelemetryBuffer.snapshot().isEmpty())
        assertTrue(notes.listAll().isEmpty())
    }

    @Test
    fun `ScreenDestination includes dedicated FREEFALL route`() {
        assertTrue(ScreenDestination.entries.contains(ScreenDestination.FREEFALL))
    }
}
