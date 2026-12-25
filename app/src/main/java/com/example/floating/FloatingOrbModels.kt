package com.example.floating

import kotlin.math.roundToInt

/**
 * Six visual animation states for the floating AM holographic orb.
 */
enum class FloatingOrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    ERROR("Attention"),
    DISABLED("Paused")
}

/**
 * Screen edge to which the floating AM orb snaps after dragging.
 */
enum class FloatingOrbEdge(val key: String) {
    LEFT("LEFT"),
    RIGHT("RIGHT");

    companion object {
        fun fromKey(raw: String?): FloatingOrbEdge {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: RIGHT
        }
    }
}

/**
 * Six real quick-menu actions surfaced when tapping the floating AM orb.
 */
enum class FloatingOrbQuickAction(val extraValue: String) {
    IMAGE_TRANSLATION("image_translation"),
    CIRCLE_TO_SEARCH("circle_to_search"),
    ASK_ABOUT_SCREEN("ask_about_screen"),
    ASK_AM_AI("ask_am_ai"),
    VOICE_ASSISTANT("voice_assistant"),
    SKYDIVE_AGENT("skydive_agent");

    companion object {
        fun fromExtra(raw: String?): FloatingOrbQuickAction? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.extraValue.equals(raw, ignoreCase = true) }
        }
    }
}

/**
 * Immutable UI snapshot rendered inside the floating AM orb, quick menu, and compact voice card.
 */
data class FloatingOrbSnapshot(
    val orbState: FloatingOrbState = FloatingOrbState.IDLE,
    val statusText: String = "Tap orb for quick actions",
    val transcript: String = "",
    val assistantPreview: String = "",
    val errorMessage: String? = null,
    val audioLevel: Float = 0f,
    val languageLabel: String = "EN",
    val isExpanded: Boolean = false,
    val isQuickMenuOpen: Boolean = false,
    val isHidden: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isViewModelAttached: Boolean = false,
    val isMicActive: Boolean = false,
    val hasMicPermission: Boolean = false,
    val reducedMotion: Boolean = false,
    val orbSizeDp: Int = DEFAULT_ORB_SIZE_DP,
    val edge: FloatingOrbEdge = FloatingOrbEdge.RIGHT,
    val yRatio: Float = DEFAULT_ORB_Y_RATIO
) {
    val micPrivacyLabel: String
        get() = when {
            isMicActive -> "Microphone active — tap Stop anytime"
            !hasMicPermission -> "Mic off — orb stays visible; allow mic when using Voice"
            else -> "Mic idle — tap-to-talk only (no always-on mic)"
        }

    companion object {
        const val MIN_ORB_SIZE_DP = 56
        const val MAX_ORB_SIZE_DP = 64
        const val DEFAULT_ORB_SIZE_DP = 60
        const val DEFAULT_ORB_Y_RATIO = 0.38f
    }
}

/**
 * Pure Kotlin geometry helper for dragging bounds, horizontal edge snapping,
 * orientation clamping, and compact floating voice card anchoring.
 */
object FloatingOrbGeometry {
    data class PointPx(val x: Int, val y: Int)
    data class CardAnchorPx(val x: Int, val y: Int, val width: Int)

    fun clampPosition(
        x: Int,
        y: Int,
        screenWidth: Int,
        screenHeight: Int,
        orbSizePx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int,
        edgeMarginPx: Int
    ): PointPx {
        val minX = edgeMarginPx.coerceAtLeast(0)
        val maxX = (screenWidth - orbSizePx - edgeMarginPx).coerceAtLeast(minX)
        val minY = (topInsetPx + edgeMarginPx).coerceAtLeast(0)
        val maxY = (screenHeight - bottomInsetPx - orbSizePx - edgeMarginPx).coerceAtLeast(minY)
        return PointPx(
            x = x.coerceIn(minX, maxX),
            y = y.coerceIn(minY, maxY)
        )
    }

    fun snapToNearestEdge(
        currentX: Int,
        screenWidth: Int,
        orbSizePx: Int,
        edgeMarginPx: Int
    ): Pair<FloatingOrbEdge, Int> {
        val centerX = currentX + (orbSizePx / 2f)
        val edge = if (centerX <= screenWidth / 2f) FloatingOrbEdge.LEFT else FloatingOrbEdge.RIGHT
        val targetX = computeOrbXForEdge(edge, screenWidth, orbSizePx, edgeMarginPx)
        return edge to targetX
    }

    fun computeOrbXForEdge(
        edge: FloatingOrbEdge,
        screenWidth: Int,
        orbSizePx: Int,
        edgeMarginPx: Int
    ): Int {
        val minX = edgeMarginPx.coerceAtLeast(0)
        val maxX = (screenWidth - orbSizePx - edgeMarginPx).coerceAtLeast(minX)
        return when (edge) {
            FloatingOrbEdge.LEFT -> minX
            FloatingOrbEdge.RIGHT -> maxX
        }
    }

    fun computeOrbYFromRatio(
        yRatio: Float,
        screenHeight: Int,
        orbSizePx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int,
        edgeMarginPx: Int
    ): Int {
        val clampedRatio = yRatio.coerceIn(0f, 1f)
        val minY = (topInsetPx + edgeMarginPx).coerceAtLeast(0)
        val maxY = (screenHeight - bottomInsetPx - orbSizePx - edgeMarginPx).coerceAtLeast(minY)
        return (minY + (maxY - minY) * clampedRatio).roundToInt().coerceIn(minY, maxY)
    }

    fun computeYRatio(
        y: Int,
        screenHeight: Int,
        orbSizePx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int,
        edgeMarginPx: Int
    ): Float {
        val minY = (topInsetPx + edgeMarginPx).coerceAtLeast(0)
        val maxY = (screenHeight - bottomInsetPx - orbSizePx - edgeMarginPx).coerceAtLeast(minY)
        val span = maxY - minY
        if (span <= 0) return FloatingOrbSnapshot.DEFAULT_ORB_Y_RATIO
        return ((y - minY).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    fun computeVoiceCardAnchor(
        orbX: Int,
        orbY: Int,
        orbSizePx: Int,
        screenWidth: Int,
        screenHeight: Int,
        estimatedCardHeightPx: Int,
        desiredCardWidthPx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int,
        marginPx: Int,
        gapPx: Int
    ): CardAnchorPx {
        val maxAllowedWidth = (screenWidth - marginPx * 2).coerceAtLeast(180)
        val cardWidth = desiredCardWidthPx.coerceIn(180, maxAllowedWidth)
        val x = if (orbX + orbSizePx / 2 <= screenWidth / 2) {
            marginPx
        } else {
            (screenWidth - cardWidth - marginPx).coerceAtLeast(marginPx)
        }

        val minY = topInsetPx + marginPx
        val maxY = (screenHeight - bottomInsetPx - estimatedCardHeightPx - marginPx).coerceAtLeast(minY)
        val aboveY = orbY - estimatedCardHeightPx - gapPx
        val belowY = orbY + orbSizePx + gapPx
        val chosenY = when {
            aboveY >= minY -> aboveY
            belowY <= maxY -> belowY
            else -> ((aboveY + belowY) / 2).coerceIn(minY, maxY)
        }
        return CardAnchorPx(x = x, y = chosenY, width = cardWidth)
    }

    fun mapVisualState(
        hasRequiredPermissions: Boolean,
        voiceModeEnabled: Boolean,
        hasError: Boolean,
        isListening: Boolean,
        isThinking: Boolean,
        isSpeaking: Boolean
    ): FloatingOrbState {
        return when {
            !hasRequiredPermissions || !voiceModeEnabled -> FloatingOrbState.DISABLED
            isListening -> FloatingOrbState.LISTENING
            isThinking -> FloatingOrbState.THINKING
            isSpeaking -> FloatingOrbState.SPEAKING
            hasError -> FloatingOrbState.ERROR
            else -> FloatingOrbState.IDLE
        }
    }
}
