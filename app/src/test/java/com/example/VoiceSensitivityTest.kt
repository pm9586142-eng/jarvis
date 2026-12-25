package com.example

import com.example.data.preferences.JarvisUserPreferences
import com.example.voice.JarvisVoiceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSensitivityTest {

    @Test
    fun `default user preference uses balanced 1_0x voice sensitivity`() {
        val prefs = JarvisUserPreferences()
        assertEquals(JarvisVoiceManager.DEFAULT_VOICE_SENSITIVITY, prefs.voiceSensitivity, 0.0001f)
    }

    @Test
    fun `default sensitivity matches original RMS normalization curve`() {
        assertEquals(0.5f, JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 1.0f), 0.001f)
        assertEquals(1.0f, JarvisVoiceManager.normalizeRmsWithSensitivity(10f, 1.0f), 0.001f)
        assertEquals(0.1f, JarvisVoiceManager.normalizeRmsWithSensitivity(-2f, 1.0f), 0.001f)
    }

    @Test
    fun `lower sensitivity dampens level and higher sensitivity boosts level`() {
        val quiet = JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 0.5f)
        val normal = JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 1.0f)
        val boosted = JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 2.0f)

        assertEquals(0.25f, quiet, 0.001f)
        assertEquals(0.5f, normal, 0.001f)
        assertEquals(1.0f, boosted, 0.001f)
        assertTrue(quiet < normal && normal < boosted)
    }

    @Test
    fun `sensitivity and dB extremes are clamped safely into 0_1 to 1_0`() {
        assertEquals(0.1f, JarvisVoiceManager.normalizeRmsWithSensitivity(-50f, 0.5f), 0.001f)
        assertEquals(1.0f, JarvisVoiceManager.normalizeRmsWithSensitivity(50f, 5.0f), 0.001f)
        // Sensitivity below minimum clamps to 0.5x
        assertEquals(
            JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 0.5f),
            JarvisVoiceManager.normalizeRmsWithSensitivity(4f, 0.01f),
            0.001f
        )
    }

    @Test
    fun `non-finite RMS or sensitivity values fall back safely`() {
        assertEquals(0.1f, JarvisVoiceManager.normalizeRmsWithSensitivity(Float.NaN, 1.0f), 0.001f)
        assertEquals(0.1f, JarvisVoiceManager.normalizeRmsWithSensitivity(4f, Float.POSITIVE_INFINITY), 0.001f)
    }
}
