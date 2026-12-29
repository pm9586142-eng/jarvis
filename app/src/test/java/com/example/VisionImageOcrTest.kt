package com.example

import com.example.agent.observation.OcrEntity
import com.example.agent.observation.OcrEntityType
import com.example.vision.VisionEntityActionType
import com.example.vision.VisionImageOcrHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionImageOcrTest {

    @Test
    fun `empty and whitespace input returns clean empty result`() {
        val result = VisionImageOcrHelper.evaluateAndPrepare("   \n\t  ")
        assertEquals("", result.safeText)
        assertEquals(0, result.lineCount)
        assertTrue(result.entities.isEmpty())
        assertFalse(result.isSensitive)
        assertNull(result.privacyReason)
    }

    @Test
    fun `normal scanned text extracts lines and entities and allows cloud actions`() {
        val raw = """
            AM AI Conference 2026
            Contact: hello@example.com
            Website: https://example.org/agenda
        """.trimIndent()
        val result = VisionImageOcrHelper.evaluateAndPrepare(raw)
        assertFalse(result.isSensitive)
        assertNull(result.privacyReason)
        assertEquals(3, result.lineCount)
        assertTrue(result.safeText.contains("AM AI Conference 2026"))
        assertTrue(result.entities.isNotEmpty())
    }

    @Test
    fun `sensitive OTP PIN and Hindi payment text flags result and clears entities`() {
        val sensitiveInputs = listOf(
            "Your one-time password OTP is 482913",
            "Enter UPI PIN to authorize payment",
            "कृपया अपना ओटीपी किसी के साथ साझा न करें"
        )
        sensitiveInputs.forEach { sample ->
            val result = VisionImageOcrHelper.evaluateAndPrepare(sample)
            assertTrue("Expected sensitive flag for '$sample'", result.isSensitive)
            assertNotNull(result.privacyReason)
            assertTrue(result.entities.isEmpty())
        }
    }

    @Test
    fun `translate and ask ai prompts include language and scanned text`() {
        val translate = VisionImageOcrHelper.buildTranslatePrompt("Bonjour le monde", "English")
        assertTrue(translate.contains("English"))
        assertTrue(translate.contains("Bonjour le monde"))

        val askAi = VisionImageOcrHelper.buildAskAiPrompt("Meeting moved to 4 PM")
        assertTrue(askAi.contains("Meeting moved to 4 PM"))
        assertTrue(askAi.contains("Analyze", ignoreCase = true))
    }

    @Test
    fun `oversized scanned text is safely capped`() {
        val huge = "A".repeat(8000)
        val result = VisionImageOcrHelper.evaluateAndPrepare(huge)
        assertTrue(result.safeText.length <= 4000)
    }

    @Test
    fun `resolveEntityAction maps safe schemes and blocks unsafe URLs`() {
        val url = VisionImageOcrHelper.resolveEntityAction(
            OcrEntity(OcrEntityType.URL, "https://example.org", "example.org")
        )
        assertEquals(VisionEntityActionType.OPEN_URL, url.type)
        assertEquals("https://example.org", url.uriString)

        val unsafe = VisionImageOcrHelper.resolveEntityAction(
            OcrEntity(OcrEntityType.URL, "javascript:alert(1)", "bad")
        )
        assertEquals(VisionEntityActionType.COPY_ONLY, unsafe.type)
        assertNull(unsafe.uriString)

        val email = VisionImageOcrHelper.resolveEntityAction(
            OcrEntity(OcrEntityType.EMAIL, "team@example.com", "team@example.com")
        )
        assertEquals(VisionEntityActionType.SEND_EMAIL, email.type)
        assertEquals("mailto:team@example.com", email.uriString)

        val phone = VisionImageOcrHelper.resolveEntityAction(
            OcrEntity(OcrEntityType.PHONE, "+1 (555) 010-9999", "+1 (555) 010-9999")
        )
        assertEquals(VisionEntityActionType.DIAL_PHONE, phone.type)
        assertEquals("tel:+15550109999", phone.uriString)
    }
}
