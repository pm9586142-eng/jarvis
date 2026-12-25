package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.example.agent.live.SkydivePrivacyGuard
import com.example.floating.FloatingAssistantBridge
import com.example.floating.FloatingOrbState
import com.example.floating.FloatingOrbView
import com.example.floating.FloatingWaveformView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkydiveAndFloatingOrbRobolectricTest {

    @After
    fun tearDown() {
        FloatingAssistantBridge.resetForTest()
    }

    @Test
    fun `skydive consent defaults to false and persists accept and revoke`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(SkydivePrivacyGuard.isConsentAccepted(context))

        SkydivePrivacyGuard.setConsentAccepted(context, true)
        assertTrue(SkydivePrivacyGuard.isConsentAccepted(context))

        SkydivePrivacyGuard.setConsentAccepted(context, false)
        assertFalse(SkydivePrivacyGuard.isConsentAccepted(context))
    }

    @Test
    fun `floating waveform view measures and draws across all orb states without error`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val waveform = FloatingWaveformView(context)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(78, View.MeasureSpec.EXACTLY)
        waveform.measure(widthSpec, heightSpec)
        waveform.layout(0, 0, 360, 78)

        val bitmap = Bitmap.createBitmap(360, 78, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        FloatingOrbState.entries.forEach { state ->
            waveform.applyState(state = state, level = 0.72f, reduceMotion = false)
            waveform.draw(canvas)
            waveform.applyState(state = state, level = 0.35f, reduceMotion = true)
            waveform.draw(canvas)
        }
        bitmap.recycle()
    }

    @Test
    fun `floating orb view updates content description and draws all states cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val orb = FloatingOrbView(context)
        val spec = View.MeasureSpec.makeMeasureSpec(180, View.MeasureSpec.EXACTLY)
        orb.measure(spec, spec)
        orb.layout(0, 0, 180, 180)

        val bitmap = Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val stateDescriptions = mapOf(
            FloatingOrbState.IDLE to R.string.floating_orb_cd_idle,
            FloatingOrbState.LISTENING to R.string.floating_orb_cd_listening,
            FloatingOrbState.THINKING to R.string.floating_orb_cd_thinking,
            FloatingOrbState.SPEAKING to R.string.floating_orb_cd_speaking,
            FloatingOrbState.ERROR to R.string.floating_orb_cd_error,
            FloatingOrbState.DISABLED to R.string.floating_orb_cd_disabled
        )

        stateDescriptions.forEach { (state, resId) ->
            orb.applyState(state = state, level = 0.5f, reduceMotion = true)
            assertEquals(context.getString(resId), orb.contentDescription.toString())
            orb.draw(canvas)
        }
        bitmap.recycle()
    }

    @Test
    fun `floating bridge intent extras are distinct and chip labels exist`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chatExtra = FloatingAssistantBridge.EXTRA_OPEN_CHAT
        val skydiveExtra = FloatingAssistantBridge.EXTRA_OPEN_SKYDIVE

        assertTrue(chatExtra.isNotBlank())
        assertTrue(skydiveExtra.isNotBlank())
        assertNotEquals(chatExtra, skydiveExtra)
        assertNotEquals(chatExtra, FloatingAssistantBridge.EXTRA_OPEN_VOICE_HUD)
        assertNotEquals(skydiveExtra, FloatingAssistantBridge.EXTRA_OPEN_ORB_SETTINGS)

        assertEquals("CHAT", context.getString(R.string.floating_orb_chip_chat))
        assertEquals("SKYDIVE", context.getString(R.string.floating_orb_chip_skydive))
    }
}
