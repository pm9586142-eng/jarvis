package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Compact concentric pulse-ring indicator paired with voice status labels while actively listening.
 * When [reducedMotion] is true, renders a calm static halo ring around the core dot.
 */
@Composable
fun ListeningPulseRingIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    coreRadiusRatio: Float = 0.22f,
    reducedMotion: Boolean = false,
    testTag: String = "listening_pulse_ring"
) {
    val transition = rememberInfiniteTransition(label = "listening_pulse_ring")
    val rawPrimaryProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_primary"
    )
    val rawSecondaryProgress by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_secondary"
    )

    val primaryProgress = if (reducedMotion) 0.55f else rawPrimaryProgress
    val secondaryProgress = if (reducedMotion) 0f else rawSecondaryProgress % 1f

    Canvas(
        modifier = modifier
            .size(size)
            .testTag(testTag)
    ) {
        val maxRadius = minOf(this.size.width, this.size.height) / 2f
        val coreRadius = maxRadius * coreRadiusRatio.coerceIn(0.15f, 0.4f)
        val strokeWidth = (maxRadius * 0.14f).coerceAtLeast(1.5f)

        // Outer expanding ring(s)
        if (reducedMotion) {
            drawCircle(
                color = color.copy(alpha = 0.38f),
                radius = coreRadius + (maxRadius - coreRadius) * primaryProgress,
                style = Stroke(width = strokeWidth)
            )
        } else {
            val primaryRadius = coreRadius + (maxRadius - coreRadius) * primaryProgress
            val primaryAlpha = (1f - primaryProgress) * 0.72f
            drawCircle(
                color = color.copy(alpha = primaryAlpha),
                radius = primaryRadius,
                style = Stroke(width = strokeWidth)
            )

            val secondaryRadius = coreRadius + (maxRadius - coreRadius) * secondaryProgress
            val secondaryAlpha = (1f - secondaryProgress) * 0.52f
            drawCircle(
                color = color.copy(alpha = secondaryAlpha),
                radius = secondaryRadius,
                style = Stroke(width = strokeWidth * 0.85f)
            )
        }

        // Solid glowing center dot
        drawCircle(
            color = color.copy(alpha = 0.24f),
            radius = coreRadius * 1.45f
        )
        drawCircle(
            color = color,
            radius = coreRadius
        )
    }
}
