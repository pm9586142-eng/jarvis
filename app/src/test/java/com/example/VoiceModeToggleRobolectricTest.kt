package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.ui.JarvisViewModel
import com.example.ui.VoiceModeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceModeToggleRobolectricTest {

    @Test
    fun processVoiceInput_updatesPowerSavingAndReducedMotionAndEmitsToastBanner() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = JarvisViewModel(app)

        assertFalse(vm.userPreferences.value.powerSaving)
        assertFalse(vm.userPreferences.value.reducedMotion)
        assertNull(vm.voiceModeToastBanner.value)

        // Enable power saving
        vm.processVoiceInput("enable power saving")
        assertTrue(vm.userPreferences.value.powerSaving)
        assertFalse(vm.userPreferences.value.reducedMotion)
        val powerOnToast = vm.voiceModeToastBanner.value
        assertNotNull(powerOnToast)
        assertEquals(VoiceModeType.POWER_SAVING, powerOnToast?.mode)
        assertTrue(powerOnToast?.enabled == true)
        assertEquals("Power Saving Mode Enabled", powerOnToast?.title)

        // Toggle power saving back off
        vm.processVoiceInput("toggle power saving")
        assertFalse(vm.userPreferences.value.powerSaving)
        val powerOffToast = vm.voiceModeToastBanner.value
        assertEquals(VoiceModeType.POWER_SAVING, powerOffToast?.mode)
        assertFalse(powerOffToast?.enabled == true)

        // Enable reduced motion
        vm.processVoiceInput("Hey AM, reduce motion")
        assertTrue(vm.userPreferences.value.reducedMotion)
        val motionOnToast = vm.voiceModeToastBanner.value
        assertEquals(VoiceModeType.REDUCED_MOTION, motionOnToast?.mode)
        assertTrue(motionOnToast?.enabled == true)

        // Re-enable power saving, then disable reduced motion -> toast clarifies power saving still limits animations
        vm.processVoiceInput("turn on power saving")
        vm.processVoiceInput("turn off reduced motion")
        assertTrue(vm.userPreferences.value.powerSaving)
        assertFalse(vm.userPreferences.value.reducedMotion)
        val motionOffWithPowerOn = vm.voiceModeToastBanner.value
        assertEquals(VoiceModeType.REDUCED_MOTION, motionOffWithPowerOn?.mode)
        assertFalse(motionOffWithPowerOn?.enabled == true)
        assertTrue(motionOffWithPowerOn?.summary?.contains("Power Saving", ignoreCase = true) == true)

        // Dismiss clears banner immediately
        vm.dismissVoiceModeToast()
        assertNull(vm.voiceModeToastBanner.value)
    }
}
