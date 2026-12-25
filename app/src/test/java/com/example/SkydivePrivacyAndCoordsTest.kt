package com.example

import com.example.agent.live.SkydiveCoordinateMapper
import com.example.agent.live.SkydiveCoordinateMapper.DisplayMetricsInfo
import com.example.agent.live.SkydiveCoordinateMapper.ScreenPointPx
import com.example.agent.live.SkydivePrivacyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkydivePrivacyAndCoordsTest {

    // -------------------------------------------------------------------------
    // SkydivePrivacyGuard
    // -------------------------------------------------------------------------

    @Test
    fun `blocks screenshots when password field is visible even in safe app`() {
        val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
            packageName = "com.example.harmlessapp",
            screenText = "Welcome to settings",
            hasPasswordNode = true
        )
        assertFalse(result.allowed)
        assertNotNull(result.reason)
        assertTrue(result.reason!!.contains("password", ignoreCase = true))
    }

    @Test
    fun `blocks screenshots across exact banking payment and UPI apps`() {
        val packages = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.dreamplug.androidapp",
            "com.paypal.android.p2pmobile",
            "com.chase.sig.android",
            "com.sbi.lotusintouch",
            "com.snapwork.hdfc",
            "com.csam.icici.bank.imobile",
            "in.amazon.mShop.android.shopping"
        )
        packages.forEach { pkg ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = pkg,
                screenText = "Home screen",
                hasPasswordNode = false
            )
            assertFalse("Expected screenshot block for $pkg", result.allowed)
            assertTrue(
                "Expected banking/payment reason for $pkg but got ${result.reason}",
                result.reason?.contains("bank", ignoreCase = true) == true
            )
        }
    }

    @Test
    fun `blocks screenshots for regex matched banking and wallet packages`() {
        val regexPackages = listOf(
            "org.acme.netbank.client",
            "com.regional.upi.transfers",
            "com.mywallet.app",
            "com.example.banking",
            "io.vendor.finance.portal"
        )
        regexPackages.forEach { pkg ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = pkg,
                screenText = "Balance",
                hasPasswordNode = false
            )
            assertFalse("Expected regex block for $pkg", result.allowed)
        }
    }

    @Test
    fun `blocks screenshots across exact messaging chat and email apps`() {
        val packages = listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.thoughtcrime.securesms",
            "com.instagram.android",
            "com.facebook.orca",
            "com.google.android.apps.messaging",
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "ch.protonmail.android",
            "com.slack",
            "com.discord",
            "com.microsoft.teams"
        )
        packages.forEach { pkg ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = pkg,
                screenText = "Chats",
                hasPasswordNode = false
            )
            assertFalse("Expected screenshot block for $pkg", result.allowed)
            assertTrue(
                "Expected messaging/email reason for $pkg but got ${result.reason}",
                result.reason?.contains("messaging", ignoreCase = true) == true
            )
        }
    }

    @Test
    fun `blocks screenshots for regex matched messaging and mail packages`() {
        val regexPackages = listOf(
            "com.company.internal.chat",
            "com.custom.sms.viewer",
            "org.fast.mail.client",
            "com.team.messages.pro"
        )
        regexPackages.forEach { pkg ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = pkg,
                screenText = "Inbox",
                hasPasswordNode = false
            )
            assertFalse("Expected regex block for $pkg", result.allowed)
        }
    }

    @Test
    fun `blocks screenshots on sensitive English and Hindi keywords`() {
        val snippets = listOf(
            "Enter your 6-digit OTP to continue",
            "One-time password sent to your phone",
            "Please enter UPI PIN",
            "Card CVV is on the back",
            "Checkout total payable $49.99",
            "Verify Aadhaar number",
            "Your PAN card details",
            "Bank transfer confirmation",
            "कृपया अपना ओटीपी दर्ज करें",
            "पासवर्ड बदलें",
            "पिन डालें",
            "भुगतान सफल हुआ"
        )
        snippets.forEach { text ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = "com.android.chrome",
                screenText = text,
                hasPasswordNode = false
            )
            assertFalse("Expected keyword block for '$text'", result.allowed)
            assertNotNull(result.reason)
        }
    }

    @Test
    fun `allows screenshots on ordinary non sensitive apps and screens`() {
        val safeCases = listOf(
            "com.android.settings" to "Display Brightness Sound Notifications",
            "com.google.android.apps.maps" to "Directions to Central Park 14 min",
            "com.spotify.music" to "Now Playing Synthwave Radio",
            "com.android.deskclock" to "Alarm set for 7:00 AM"
        )
        safeCases.forEach { (pkg, text) ->
            val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
                packageName = pkg,
                screenText = text,
                hasPasswordNode = false
            )
            assertTrue("Expected allowed for $pkg ($text) but blocked: ${result.reason}", result.allowed)
            assertNull(result.reason)
        }
    }

    @Test
    fun `handles uppercase package names and whitespace cleanly`() {
        val result = SkydivePrivacyGuard.evaluateScreenshotPolicy(
            packageName = "  COM.WHATSAPP  ",
            screenText = "Hello",
            hasPasswordNode = false
        )
        assertFalse(result.allowed)
    }

    // -------------------------------------------------------------------------
    // SkydiveCoordinateMapper
    // -------------------------------------------------------------------------

    @Test
    fun `nodeCenterInSafeScreen computes center and clamps inside system bar and cutout insets`() {
        val display = DisplayMetricsInfo(
            widthPx = 1080,
            heightPx = 2400,
            insetLeftPx = 16,
            insetTopPx = 108,
            insetRightPx = 16,
            insetBottomPx = 132
        )

        val inside = SkydiveCoordinateMapper.nodeCenterInSafeScreen(
            left = 200,
            top = 500,
            right = 600,
            bottom = 700,
            display = display
        )
        assertEquals(400f, inside.xPx, 0.01f)
        assertEquals(600f, inside.yPx, 0.01f)

        val topClipped = SkydiveCoordinateMapper.nodeCenterInSafeScreen(
            left = -40,
            top = 0,
            right = 20,
            bottom = 40,
            display = display,
            edgePadPx = 2f
        )
        assertEquals(18f, topClipped.xPx, 0.01f)
        assertEquals(110f, topClipped.yPx, 0.01f)

        val bottomClipped = SkydiveCoordinateMapper.nodeCenterInSafeScreen(
            left = 1050,
            top = 2300,
            right = 1120,
            bottom = 2420,
            display = display,
            edgePadPx = 2f
        )
        assertEquals(1062f, bottomClipped.xPx, 0.01f)
        assertEquals(2266f, bottomClipped.yPx, 0.01f)
    }

    @Test
    fun `normalized round trip preserves safe screen position on full real display`() {
        val display = DisplayMetricsInfo(
            widthPx = 1080,
            heightPx = 2400,
            insetLeftPx = 0,
            insetTopPx = 96,
            insetRightPx = 0,
            insetBottomPx = 128
        )
        val original = ScreenPointPx(xPx = 540f, yPx = 1200f)
        val normalized = SkydiveCoordinateMapper.toNormalizedOnRealDisplay(original, display)
        assertEquals(0.5f, normalized.xRatio, 0.001f)
        assertEquals(0.5f, normalized.yRatio, 0.001f)

        val restored = SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = normalized.xRatio,
            yRatio = normalized.yRatio,
            display = display
        )
        assertEquals(540f, restored.xPx, 0.5f)
        assertEquals(1200f, restored.yPx, 0.5f)
    }

    @Test
    fun `denormalizeToSafeScreen clamps extreme ratios away from status and nav bars`() {
        val display = DisplayMetricsInfo(
            widthPx = 1080,
            heightPx = 2400,
            insetLeftPx = 20,
            insetTopPx = 100,
            insetRightPx = 20,
            insetBottomPx = 140
        )

        val topLeft = SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = -0.5f,
            yRatio = 0.0f,
            display = display,
            edgePadPx = 2f
        )
        assertEquals(22f, topLeft.xPx, 0.01f)
        assertEquals(102f, topLeft.yPx, 0.01f)

        val bottomRight = SkydiveCoordinateMapper.denormalizeToSafeScreen(
            xRatio = 1.5f,
            yRatio = 1.0f,
            display = display,
            edgePadPx = 2f
        )
        assertEquals(1058f, bottomRight.xPx, 0.01f)
        assertEquals(2258f, bottomRight.yPx, 0.01f)
    }

    @Test
    fun `mapper guards against zero display dimensions safely`() {
        val zeroDisplay = DisplayMetricsInfo(widthPx = 0, heightPx = 0)
        val center = SkydiveCoordinateMapper.nodeCenterInSafeScreen(10, 10, 20, 20, zeroDisplay)
        assertEquals(0f, center.xPx, 0.01f)
        assertEquals(0f, center.yPx, 0.01f)

        val norm = SkydiveCoordinateMapper.toNormalizedOnRealDisplay(ScreenPointPx(0f, 0f), zeroDisplay)
        assertEquals(0.01f, norm.xRatio, 0.001f)
        assertEquals(0.01f, norm.yRatio, 0.001f)
    }
}
