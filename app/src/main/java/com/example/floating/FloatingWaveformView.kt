package com.example.floating

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Compact animated cyan → electric blue → violet waveform rendered inside
 * the floating AM orb's voice card when listening, thinking, or speaking.
 */
class FloatingWaveformView(context: Context) : View(context) {

    private var orbState: FloatingOrbState = FloatingOrbState.IDLE
    private var audioLevel: Float = 0f
    private var reducedMotion: Boolean = false
    private var phase: Float = 0f
    private var cachedWidth: Int = -1

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1150L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun applyState(state: FloatingOrbState, level: Float, reduceMotion: Boolean) {
        orbState = state
        audioLevel = level.coerceIn(0f, 1f)
        reducedMotion = reduceMotion
        syncRunning()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncRunning()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun syncRunning() {
        val active = isAttachedToWindow && !reducedMotion &&
            (orbState == FloatingOrbState.LISTENING ||
                orbState == FloatingOrbState.SPEAKING ||
                orbState == FloatingOrbState.THINKING)
        if (active) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            phase = 0f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (cachedWidth != width) {
            cachedWidth = width
            barPaint.shader = LinearGradient(
                0f, 0f, w, 0f,
                intArrayOf(COLOR_CYAN, COLOR_ELECTRIC_BLUE, COLOR_VIOLET, COLOR_CYAN),
                floatArrayOf(0f, 0.36f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        val barCount = 19
        val spacing = w / (barCount * 1.9f)
        val barWidth = (w - spacing * (barCount - 1)) / barCount
        val centerY = h / 2f
        val minBarH = (h * 0.16f).coerceAtLeast(3f)
        val maxBarH = h * 0.92f

        for (i in 0 until barCount) {
            val distNorm = 1f - kotlin.math.abs((i - (barCount - 1) / 2f) / ((barCount - 1) / 2f))
            val envelope = 0.28f + distNorm * 0.72f
            val wave = if (reducedMotion) {
                0.45f
            } else {
                val freq = when (orbState) {
                    FloatingOrbState.LISTENING -> 0.58f
                    FloatingOrbState.SPEAKING -> 0.74f
                    FloatingOrbState.THINKING -> 0.38f
                    else -> 0.2f
                }
                (sin((phase * 2f * PI.toFloat()) + i * freq) + 1f) * 0.5f
            }
            val energy = when (orbState) {
                FloatingOrbState.LISTENING -> 0.24f + audioLevel * 0.65f + wave * 0.42f
                FloatingOrbState.SPEAKING -> 0.34f + audioLevel * 0.35f + wave * 0.52f
                FloatingOrbState.THINKING -> 0.22f + wave * 0.35f
                else -> 0.14f
            }.coerceIn(0f, 1f)

            val barH = (minBarH + (maxBarH - minBarH) * energy * envelope).coerceIn(minBarH, maxBarH)
            val left = i * (barWidth + spacing)
            val top = centerY - barH / 2f
            val bottom = centerY + barH / 2f
            val radius = barWidth / 2f
            barPaint.alpha = when (orbState) {
                FloatingOrbState.LISTENING, FloatingOrbState.SPEAKING -> 240
                FloatingOrbState.THINKING -> 175
                else -> 95
            }
            canvas.drawRoundRect(left, top, left + barWidth, bottom, radius, radius, barPaint)
        }
    }

    companion object {
        private val COLOR_CYAN = Color.parseColor("#22D3EE")
        private val COLOR_ELECTRIC_BLUE = Color.parseColor("#3B82F6")
        private val COLOR_VIOLET = Color.parseColor("#A855F7")
    }
}
