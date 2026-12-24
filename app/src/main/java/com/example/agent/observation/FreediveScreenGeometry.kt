package com.example.agent.observation

/**
 * Normalized screen geometry adapted from the coordinate-safety approach in
 * Larry Wang's Freedive project (MIT License).
 *
 * Coordinates are emitted only for complete, in-bounds, non-sensitive interactive
 * elements. Values use a 0..1000 coordinate space so consumers are independent
 * of device resolution and cannot accidentally target clipped/off-screen nodes.
 */
data class NormalizedScreenBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

data class NormalizedScreenElement(
    val id: String,
    val role: ScreenElementRole,
    val label: String,
    val bounds: NormalizedScreenBounds
)

object FreediveScreenGeometry {
    private const val NORMALIZED_MAX = 1000L

    /**
     * Returns null rather than clipping invalid bounds. Clipping could make a
     * partially obscured or stale target appear safe to tap.
     */
    fun normalize(
        bounds: ScreenBounds,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): NormalizedScreenBounds? {
        if (screenWidthPx <= 0 || screenHeightPx <= 0) return null

        val left = bounds.left.toLong()
        val top = bounds.top.toLong()
        val right = bounds.right.toLong()
        val bottom = bounds.bottom.toLong()
        val width = screenWidthPx.toLong()
        val height = screenHeightPx.toLong()

        if (right <= left || bottom <= top) return null
        if (left < 0L || top < 0L || right > width || bottom > height) return null

        fun scale(value: Long, extent: Long): Int =
            ((value * NORMALIZED_MAX + extent / 2L) / extent)
                .coerceIn(0L, NORMALIZED_MAX)
                .toInt()

        return NormalizedScreenBounds(
            left = scale(left, width),
            top = scale(top, height),
            right = scale(right, width),
            bottom = scale(bottom, height)
        )
    }

    /**
     * Exposes only actionable, in-bounds geometry. Password/OTP and permission
     * screens are intentionally excluded from coordinate-based model guidance.
     */
    fun interactiveElements(context: ScreenContext): List<NormalizedScreenElement> {
        if (context.hasOtpOrPasswordPrompt || context.isPermissionDialog) return emptyList()

        return context.interactiveElements.mapNotNull { element ->
            if (element.isPassword) return@mapNotNull null
            val normalized = normalize(element.bounds, context.screenWidthPx, context.screenHeightPx)
                ?: return@mapNotNull null
            NormalizedScreenElement(
                id = element.id,
                role = element.role,
                label = element.displayLabel,
                bounds = normalized
            )
        }
    }
}
