package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class OrangeReactorState {
    BOOT,
    IDLE,
    LISTENING,
    SPEAKING,
    THINKING
}

private val EmberGold = Color(0xFFFFB020)
private val SolarOrange = Color(0xFFFF8C00)
private val DeepAmber = Color(0xFFFF5500)
private val BrightCore = Color(0xFFFFE09A)

private data class ReactorEmber(
    val baseAngle: Float,
    val radiusFactor: Float,
    val speedFactor: Float,
    val sizePx: Float,
    val phaseOffset: Float
)

@Composable
fun OrangeGoldenReactorCanvas(
    state: OrangeReactorState,
    audioLevel: Float,
    statusLabel: String,
    modifier: Modifier = Modifier,
    reactorSize: Dp = 290.dp,
    onClick: () -> Unit = {}
) {
    val embers = remember {
        val rng = Random(2050)
        List(38) {
            ReactorEmber(
                baseAngle = rng.nextFloat() * 360f,
                radiusFactor = 0.24f + rng.nextFloat() * 0.23f,
                speedFactor = if (it % 2 == 0) 0.5f + rng.nextFloat() else -(0.4f + rng.nextFloat()),
                sizePx = 1.6f + rng.nextFloat() * 2.8f,
                phaseOffset = rng.nextFloat() * (2f * PI.toFloat())
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "orange_golden_reactor")
    val slowAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_ring"
    )
    val counterAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counter_ring"
    )
    val fastAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_ring"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reactor_pulse"
    )

    val speedMult = when (state) {
        OrangeReactorState.SPEAKING, OrangeReactorState.LISTENING -> 1.4f
        OrangeReactorState.THINKING -> 1.75f
        OrangeReactorState.BOOT -> 1.9f
        OrangeReactorState.IDLE -> 1.0f
    }
    val energyGain = when (state) {
        OrangeReactorState.SPEAKING -> 0.55f + audioLevel.coerceIn(0f, 1f) * 0.45f
        OrangeReactorState.LISTENING -> 0.45f + audioLevel.coerceIn(0f, 1f) * 0.50f
        OrangeReactorState.THINKING -> 0.5f
        OrangeReactorState.BOOT -> 0.65f
        OrangeReactorState.IDLE -> 0.25f + pulse * 0.12f
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(reactorSize)
                .semantics { contentDescription = "AM AI Holographic Reactor: $statusLabel" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val maxR = minOf(w, h) * 0.48f

                // Outer golden-orange bloom halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            BrightCore.copy(alpha = 0.28f + energyGain * 0.22f),
                            SolarOrange.copy(alpha = 0.22f + energyGain * 0.16f),
                            DeepAmber.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = maxR * (1.02f + energyGain * 0.08f)
                    ),
                    radius = maxR * (1.02f + energyGain * 0.08f),
                    center = Offset(cx, cy)
                )

                // Expanding shockwave pulse ring
                val waveRadius = maxR * (0.48f + pulse * 0.46f)
                drawCircle(
                    color = EmberGold.copy(alpha = (1f - pulse) * (0.28f + energyGain * 0.2f)),
                    radius = waveRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2f)
                )

                // Calibrated 60-tick perimeter dial
                val tickOuter = maxR * 0.96f
                val tickInnerMinor = maxR * 0.91f
                val tickInnerMajor = maxR * 0.87f
                for (i in 0 until 60) {
                    val deg = (i * 6f) + (slowAngle * 0.25f * speedMult)
                    val rad = deg * (PI / 180.0)
                    val isMajor = i % 5 == 0
                    val inner = if (isMajor) tickInnerMajor else tickInnerMinor
                    drawLine(
                        color = if (isMajor) EmberGold.copy(alpha = 0.72f) else SolarOrange.copy(alpha = 0.30f),
                        start = Offset(cx + cos(rad).toFloat() * inner, cy + sin(rad).toFloat() * inner),
                        end = Offset(cx + cos(rad).toFloat() * tickOuter, cy + sin(rad).toFloat() * tickOuter),
                        strokeWidth = if (isMajor) 2.5f else 1.2f,
                        cap = StrokeCap.Round
                    )
                }

                // Segmented Outer Reactor Ring (4 sweeping HUD arcs)
                rotate(degrees = slowAngle * speedMult, pivot = Offset(cx, cy)) {
                    val r = maxR * 0.80f
                    val arcRect = Size(r * 2f, r * 2f)
                    val topLeft = Offset(cx - r, cy - r)
                    for (seg in 0 until 4) {
                        drawArc(
                            color = SolarOrange.copy(alpha = 0.75f),
                            startAngle = seg * 90f + 8f,
                            sweepAngle = 64f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcRect,
                            style = Stroke(width = 6.5f, cap = StrokeCap.Round)
                        )
                    }
                }

                // Counter-rotating Segmented Energy Ring
                rotate(degrees = counterAngle * speedMult, pivot = Offset(cx, cy)) {
                    val r = maxR * 0.67f
                    val arcRect = Size(r * 2f, r * 2f)
                    val topLeft = Offset(cx - r, cy - r)
                    for (seg in 0 until 6) {
                        drawArc(
                            color = EmberGold.copy(alpha = 0.82f),
                            startAngle = seg * 60f + 6f,
                            sweepAngle = 40f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcRect,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                        )
                    }
                }

                // Tilted 3D Orbital Ellipses
                for (tilt in listOf(-28f, 34f)) {
                    rotate(degrees = tilt + (slowAngle * 0.15f), pivot = Offset(cx, cy)) {
                        drawOval(
                            color = EmberGold.copy(alpha = 0.32f + energyGain * 0.18f),
                            topLeft = Offset(cx - maxR * 0.88f, cy - maxR * 0.28f),
                            size = Size(maxR * 1.76f, maxR * 0.56f),
                            style = Stroke(width = 1.6f)
                        )
                    }
                }

                // Inner High-Energy Plasma Ring
                rotate(degrees = fastAngle * speedMult, pivot = Offset(cx, cy)) {
                    val r = maxR * 0.52f
                    val arcRect = Size(r * 2f, r * 2f)
                    val topLeft = Offset(cx - r, cy - r)
                    for (seg in 0 until 3) {
                        drawArc(
                            color = BrightCore.copy(alpha = 0.90f),
                            startAngle = seg * 120f + 12f,
                            sweepAngle = 82f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcRect,
                            style = Stroke(width = 5f, cap = StrokeCap.Round)
                        )
                    }
                }

                // Drifting golden particles around rings
                for (ember in embers) {
                    val deg = ember.baseAngle + (slowAngle * ember.speedFactor * speedMult)
                    val rad = deg * (PI / 180.0)
                    val rDist = maxR * (ember.radiusFactor * 2f) * (0.94f + 0.08f * sin(pulse * 2f * PI.toFloat() + ember.phaseOffset))
                    val px = cx + cos(rad).toFloat() * rDist
                    val py = cy + sin(rad).toFloat() * rDist
                    drawCircle(
                        color = BrightCore.copy(alpha = (0.45f + energyGain * 0.45f).coerceIn(0f, 1f)),
                        radius = ember.sizePx,
                        center = Offset(px, py)
                    )
                }

                // Core Medallion Glow & Center Disc
                val coreR = maxR * (0.31f + energyGain * 0.03f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF281200),
                            Color(0xFF0A0400),
                            Color.Black
                        ),
                        center = Offset(cx, cy),
                        radius = coreR
                    ),
                    radius = coreR,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = EmberGold.copy(alpha = 0.85f),
                    radius = coreR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.6f)
                )
            }

            // Centerpiece AM AI emblem
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "AM AI",
                    color = BrightCore,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 3.sp
                )
                Text(
                    text = state.name,
                    color = EmberGold.copy(alpha = 0.9f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            AnimatedVisibility(
                visible = state == OrangeReactorState.LISTENING,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                ListeningPulseRingIndicator(
                    color = EmberGold,
                    size = 16.dp,
                    testTag = "reactor_listening_pulse_ring"
                )
            }
            Text(
                text = statusLabel,
                color = EmberGold.copy(alpha = 0.88f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )
        }
    }
}
