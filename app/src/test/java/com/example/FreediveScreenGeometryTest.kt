package com.example

import com.example.agent.observation.FreediveScreenGeometry
import com.example.agent.observation.RawScreenNode
import com.example.agent.observation.ScreenBounds
import com.example.agent.observation.ScreenUnderstandingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreediveScreenGeometryTest {

    @Test
    fun normalizesBoundsAcrossDeviceResolutions() {
        val normalized = FreediveScreenGeometry.normalize(
            bounds = ScreenBounds(100, 200, 300, 600),
            screenWidthPx = 1000,
            screenHeightPx = 2000
        )

        assertEquals(100, normalized?.left)
        assertEquals(100, normalized?.top)
        assertEquals(300, normalized?.right)
        assertEquals(300, normalized?.bottom)
        assertEquals(200, normalized?.centerX)
        assertEquals(200, normalized?.centerY)
    }

    @Test
    fun rejectsInvalidOrPartiallyOffscreenBoundsInsteadOfClipping() {
        assertNull(FreediveScreenGeometry.normalize(ScreenBounds(0, 0, 0, 10), 100, 100))
        assertNull(FreediveScreenGeometry.normalize(ScreenBounds(-1, 0, 10, 10), 100, 100))
        assertNull(FreediveScreenGeometry.normalize(ScreenBounds(0, 0, 101, 10), 100, 100))
        assertNull(FreediveScreenGeometry.normalize(ScreenBounds(0, 0, 10, 10), 0, 100))
    }

    @Test
    fun exposesOnlySafeInteractiveElements() {
        val context = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.demo",
            appLabel = "Demo",
            rawNodes = listOf(
                RawScreenNode(text = "Continue", bounds = ScreenBounds(100, 100, 300, 200), isClickable = true),
                RawScreenNode(text = "Static label", bounds = ScreenBounds(0, 0, 50, 50))
            ),
            screenWidthPx = 1000,
            screenHeightPx = 1000
        )

        val elements = FreediveScreenGeometry.interactiveElements(context)
        assertEquals(1, elements.size)
        assertEquals("Continue", elements.single().label)
        assertEquals(100, elements.single().bounds.left)
        assertEquals(300, elements.single().bounds.right)

        val passwordContext = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.demo",
            appLabel = "Demo",
            rawNodes = listOf(
                RawScreenNode(text = "Password", bounds = ScreenBounds(10, 10, 90, 40), isEditable = true, isPassword = true),
                RawScreenNode(text = "Continue", bounds = ScreenBounds(100, 100, 300, 200), isClickable = true)
            ),
            screenWidthPx = 1000,
            screenHeightPx = 1000
        )
        assertTrue(FreediveScreenGeometry.interactiveElements(passwordContext).isEmpty())
    }

    @Test
    fun hidesAllCoordinatesOnOtpOrPermissionScreens() {
        val otpContext = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.demo",
            appLabel = "Demo",
            rawNodes = listOf(
                RawScreenNode(text = "Enter OTP", isEditable = true, bounds = ScreenBounds(0, 0, 100, 50)),
                RawScreenNode(text = "Continue", isClickable = true, bounds = ScreenBounds(100, 100, 300, 200))
            ),
            screenWidthPx = 1000,
            screenHeightPx = 1000
        )
        assertTrue(FreediveScreenGeometry.interactiveElements(otpContext).isEmpty())

        val permissionContext = ScreenUnderstandingEngine.buildContext(
            packageName = "com.android.permissioncontroller",
            appLabel = "Permissions",
            rawNodes = listOf(
                RawScreenNode(text = "Allow", isClickable = true, bounds = ScreenBounds(0, 0, 100, 50))
            ),
            screenWidthPx = 1000,
            screenHeightPx = 1000
        )
        assertTrue(FreediveScreenGeometry.interactiveElements(permissionContext).isEmpty())
    }
}
