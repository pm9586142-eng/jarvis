package com.example

import com.example.floating.FloatingAssistantBridge
import com.example.floating.FloatingOrbEdge
import com.example.floating.FloatingOrbGeometry
import com.example.floating.FloatingOrbSnapshot
import com.example.floating.FloatingOrbState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingOrbTest {

    @After
    fun tearDown() {
        FloatingAssistantBridge.resetForTest()
    }

    @Test
    fun `mapVisualState covers all six orb states accurately`() {
        assertEquals(
            FloatingOrbState.DISABLED,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = false,
                voiceModeEnabled = true,
                hasError = false,
                isListening = true,
                isThinking = false,
                isSpeaking = false
            )
        )
        assertEquals(
            FloatingOrbState.DISABLED,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = false,
                hasError = false,
                isListening = false,
                isThinking = false,
                isSpeaking = false
            )
        )
        assertEquals(
            FloatingOrbState.LISTENING,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = true,
                hasError = false,
                isListening = true,
                isThinking = false,
                isSpeaking = false
            )
        )
        assertEquals(
            FloatingOrbState.THINKING,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = true,
                hasError = false,
                isListening = false,
                isThinking = true,
                isSpeaking = false
            )
        )
        assertEquals(
            FloatingOrbState.SPEAKING,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = true,
                hasError = false,
                isListening = false,
                isThinking = false,
                isSpeaking = true
            )
        )
        assertEquals(
            FloatingOrbState.ERROR,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = true,
                hasError = true,
                isListening = false,
                isThinking = false,
                isSpeaking = false
            )
        )
        assertEquals(
            FloatingOrbState.IDLE,
            FloatingOrbGeometry.mapVisualState(
                hasRequiredPermissions = true,
                voiceModeEnabled = true,
                hasError = false,
                isListening = false,
                isThinking = false,
                isSpeaking = false
            )
        )
    }

    @Test
    fun `clampPosition respects screen edges and status navigation insets`() {
        val topLeft = FloatingOrbGeometry.clampPosition(
            x = -120,
            y = -50,
            screenWidth = 1080,
            screenHeight = 2400,
            orbSizePx = 180,
            topInsetPx = 80,
            bottomInsetPx = 120,
            edgeMarginPx = 24
        )
        assertEquals(24, topLeft.x)
        assertEquals(104, topLeft.y)

        val bottomRight = FloatingOrbGeometry.clampPosition(
            x = 2000,
            y = 3000,
            screenWidth = 1080,
            screenHeight = 2400,
            orbSizePx = 180,
            topInsetPx = 80,
            bottomInsetPx = 120,
            edgeMarginPx = 24
        )
        assertEquals(1080 - 180 - 24, bottomRight.x)
        assertEquals(2400 - 120 - 180 - 24, bottomRight.y)
    }

    @Test
    fun `snapToNearestEdge snaps left or right based on orb center`() {
        val (leftEdge, leftX) = FloatingOrbGeometry.snapToNearestEdge(
            currentX = 120,
            screenWidth = 1080,
            orbSizePx = 180,
            edgeMarginPx = 20
        )
        assertEquals(FloatingOrbEdge.LEFT, leftEdge)
        assertEquals(20, leftX)

        val (rightEdge, rightX) = FloatingOrbGeometry.snapToNearestEdge(
            currentX = 650,
            screenWidth = 1080,
            orbSizePx = 180,
            edgeMarginPx = 20
        )
        assertEquals(FloatingOrbEdge.RIGHT, rightEdge)
        assertEquals(1080 - 180 - 20, rightX)
    }

    @Test
    fun `yRatio round-trips accurately across portrait and landscape resize`() {
        val y = FloatingOrbGeometry.computeOrbYFromRatio(
            yRatio = 0.5f,
            screenHeight = 2400,
            orbSizePx = 180,
            topInsetPx = 100,
            bottomInsetPx = 100,
            edgeMarginPx = 20
        )
        val recovered = FloatingOrbGeometry.computeYRatio(
            y = y,
            screenHeight = 2400,
            orbSizePx = 180,
            topInsetPx = 100,
            bottomInsetPx = 100,
            edgeMarginPx = 20
        )
        assertEquals(0.5f, recovered, 0.01f)

        val landscapeY = FloatingOrbGeometry.computeOrbYFromRatio(
            yRatio = recovered,
            screenHeight = 1080,
            orbSizePx = 180,
            topInsetPx = 60,
            bottomInsetPx = 80,
            edgeMarginPx = 20
        )
        assertTrue(landscapeY in 80..(1080 - 80 - 180 - 20))
    }

    @Test
    fun `computeVoiceCardAnchor keeps compact voice card inside visible screen`() {
        val rightBottom = FloatingOrbGeometry.computeVoiceCardAnchor(
            orbX = 880,
            orbY = 2000,
            orbSizePx = 180,
            screenWidth = 1080,
            screenHeight = 2400,
            estimatedCardHeightPx = 600,
            desiredCardWidthPx = 860,
            topInsetPx = 80,
            bottomInsetPx = 120,
            marginPx = 30,
            gapPx = 24
        )
        assertEquals(1080 - 860 - 30, rightBottom.x)
        assertTrue(rightBottom.y >= 110)
        assertTrue(rightBottom.y + 600 <= 2400 - 120 - 30)

        val leftTop = FloatingOrbGeometry.computeVoiceCardAnchor(
            orbX = 24,
            orbY = 120,
            orbSizePx = 180,
            screenWidth = 1080,
            screenHeight = 2400,
            estimatedCardHeightPx = 600,
            desiredCardWidthPx = 860,
            topInsetPx = 80,
            bottomInsetPx = 120,
            marginPx = 30,
            gapPx = 24
        )
        assertEquals(30, leftTop.x)
        assertEquals(120 + 180 + 24, leftTop.y)
    }

    @Test
    fun `bridge coordinates host callbacks and truthful mic privacy label`() {
        var listenCalls = 0
        var stopListenCalls = 0
        var stopSpeakCalls = 0
        var savedEdge: FloatingOrbEdge? = null
        var savedRatio = -1f
        var hiddenState: Boolean? = null

        val host = object : FloatingAssistantBridge.AssistantHostCallbacks {
            override fun onOrbStartListening() { listenCalls++ }
            override fun onOrbStopListening() { stopListenCalls++ }
            override fun onOrbStopSpeaking() { stopSpeakCalls++ }
            override fun onOrbPositionChanged(edge: FloatingOrbEdge, yRatio: Float) {
                savedEdge = edge
                savedRatio = yRatio
            }
            override fun onOrbHiddenChanged(hidden: Boolean) { hiddenState = hidden }
            override fun onOrbEnabledChanged(enabled: Boolean) {}
        }

        // Detached state returns false safely
        assertFalse(FloatingAssistantBridge.requestStartListening())

        FloatingAssistantBridge.attachHost(host)
        assertTrue(FloatingAssistantBridge.snapshot.value.isViewModelAttached)
        assertTrue(FloatingAssistantBridge.snapshot.value.micPrivacyLabel.contains("orb stays visible", ignoreCase = true))

        assertTrue(FloatingAssistantBridge.requestStartListening())
        assertEquals(1, listenCalls)

        FloatingAssistantBridge.updateFromHost(
            orbState = FloatingOrbState.IDLE,
            statusText = "Tap orb for quick actions",
            transcript = "",
            assistantPreview = "",
            errorMessage = null,
            audioLevel = 0f,
            languageLabel = "EN",
            isMicActive = false,
            reducedMotion = false,
            orbSizeDp = 60,
            edge = FloatingOrbEdge.RIGHT,
            yRatio = 0.38f,
            isHidden = false,
            hasMicPermission = true
        )
        assertTrue(FloatingAssistantBridge.snapshot.value.micPrivacyLabel.contains("no always-on", ignoreCase = true))

        FloatingAssistantBridge.updateFromHost(
            orbState = FloatingOrbState.LISTENING,
            statusText = "Listening…",
            transcript = "Open Chrome",
            assistantPreview = "",
            errorMessage = null,
            audioLevel = 0.7f,
            languageLabel = "HINGLISH",
            isMicActive = true,
            reducedMotion = false,
            orbSizeDp = 72, // intentionally out of 56..64 range
            edge = FloatingOrbEdge.LEFT,
            yRatio = 1.4f, // intentionally out of 0..1 range
            isHidden = false,
            hasMicPermission = true
        )
        assertEquals(FloatingOrbSnapshot.MAX_ORB_SIZE_DP, FloatingAssistantBridge.snapshot.value.orbSizeDp)
        assertEquals(1f, FloatingAssistantBridge.snapshot.value.yRatio, 0.001f)
        assertTrue(FloatingAssistantBridge.snapshot.value.micPrivacyLabel.contains("active", ignoreCase = true))

        FloatingAssistantBridge.notifyPositionSaved(FloatingOrbEdge.LEFT, 0.25f)
        assertEquals(FloatingOrbEdge.LEFT, savedEdge)
        assertEquals(0.25f, savedRatio, 0.001f)

        FloatingAssistantBridge.setHidden(true)
        assertEquals(true, hiddenState)
        assertFalse(FloatingAssistantBridge.snapshot.value.isExpanded)

        FloatingAssistantBridge.requestStopVoice()
        assertEquals(1, stopListenCalls)
        assertEquals(1, stopSpeakCalls)
        assertFalse(FloatingAssistantBridge.snapshot.value.isMicActive)

        FloatingAssistantBridge.detachHost(host)
        assertFalse(FloatingAssistantBridge.snapshot.value.isViewModelAttached)
    }
}
