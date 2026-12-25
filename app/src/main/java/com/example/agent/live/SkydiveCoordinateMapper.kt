package com.example.agent.live

/**
 * Pure Kotlin coordinate mapper for Skydive and accessibility taps using full real display
 * dimensions and system bar / display cutout insets so taps land accurately inside visible targets.
 */
object SkydiveCoordinateMapper {

    data class DisplayMetricsInfo(
        val widthPx: Int,
        val heightPx: Int,
        val insetLeftPx: Int = 0,
        val insetTopPx: Int = 0,
        val insetRightPx: Int = 0,
        val insetBottomPx: Int = 0
    )

    data class ScreenPointPx(
        val xPx: Float,
        val yPx: Float
    )

    data class NormalizedPoint(
        val xRatio: Float,
        val yRatio: Float
    )

    fun nodeCenterInSafeScreen(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        display: DisplayMetricsInfo,
        edgePadPx: Float = 2f
    ): ScreenPointPx {
        val safeW = display.widthPx.coerceAtLeast(1).toFloat()
        val safeH = display.heightPx.coerceAtLeast(1).toFloat()
        val rawCx = (left + right) / 2f
        val rawCy = (top + bottom) / 2f

        val minX = (display.insetLeftPx + edgePadPx).coerceIn(0f, safeW - 1f)
        val maxX = (safeW - display.insetRightPx - edgePadPx).coerceAtLeast(minX)
        val minY = (display.insetTopPx + edgePadPx).coerceIn(0f, safeH - 1f)
        val maxY = (safeH - display.insetBottomPx - edgePadPx).coerceAtLeast(minY)

        return ScreenPointPx(
            xPx = rawCx.coerceIn(minX, maxX),
            yPx = rawCy.coerceIn(minY, maxY)
        )
    }

    fun toNormalizedOnRealDisplay(
        point: ScreenPointPx,
        display: DisplayMetricsInfo
    ): NormalizedPoint {
        val w = display.widthPx.coerceAtLeast(1).toFloat()
        val h = display.heightPx.coerceAtLeast(1).toFloat()
        return NormalizedPoint(
            xRatio = (point.xPx / w).coerceIn(0.01f, 0.99f),
            yRatio = (point.yPx / h).coerceIn(0.01f, 0.99f)
        )
    }

    fun denormalizeToSafeScreen(
        xRatio: Float,
        yRatio: Float,
        display: DisplayMetricsInfo,
        edgePadPx: Float = 2f
    ): ScreenPointPx {
        val w = display.widthPx.coerceAtLeast(1).toFloat()
        val h = display.heightPx.coerceAtLeast(1).toFloat()
        val rawX = w * xRatio.coerceIn(0.02f, 0.98f)
        val rawY = h * yRatio.coerceIn(0.02f, 0.98f)

        val minX = (display.insetLeftPx + edgePadPx).coerceIn(0f, w - 1f)
        val maxX = (w - display.insetRightPx - edgePadPx).coerceAtLeast(minX)
        val minY = (display.insetTopPx + edgePadPx).coerceIn(0f, h - 1f)
        val maxY = (h - display.insetBottomPx - edgePadPx).coerceAtLeast(minY)

        return ScreenPointPx(
            xPx = rawX.coerceIn(minX, maxX),
            yPx = rawY.coerceIn(minY, maxY)
        )
    }
}
