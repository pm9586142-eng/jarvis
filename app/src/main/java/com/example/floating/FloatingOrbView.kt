package com.example.floating

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Hardware-friendly holographic floating AM orb View.
 * Uses the bundled transparent AM sphere drawable (`R.drawable.img_am_floating_orb`)
 * showing exact uppercase "AM" (never "AI"), augmented with 6 animated holographic states.
 */
class FloatingOrbView(context: Context) : View(context) {

    private val orbBitmap: Bitmap? = runCatching {
        BitmapFactory.decodeResource(resources, R.drawable.img_am_floating_orb)
    }.getOrNull()

    private var orbState: FloatingOrbState = FloatingOrbState.IDLE
    private var audioLevel: Float = 0f
    private var reducedMotion: Boolean = false
    private var animPhase: Float = 0f // 0f..1f continuous loop

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val disabledFilter = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(0.18f) }
    )
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bitmapRect = RectF()
    private val ringRect = RectF()
    private var thinkingShader: SweepGradient? = null
    private var lastShaderRadius: Float = -1f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener {
            animPhase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.floating_orb_cd_idle)
    }

    fun applyState(
        state: FloatingOrbState,
        level: Float,
        reduceMotion: Boolean
    ) {
        val stateChanged = orbState != state
        orbState = state
        audioLevel = level.coerceIn(0f, 1f)
        reducedMotion = reduceMotion

        if (stateChanged) {
            contentDescription = when (state) {
                FloatingOrbState.IDLE -> context.getString(R.string.floating_orb_cd_idle)
                FloatingOrbState.LISTENING -> context.getString(R.string.floating_orb_cd_listening)
                FloatingOrbState.THINKING -> context.getString(R.string.floating_orb_cd_thinking)
                FloatingOrbState.SPEAKING -> context.getString(R.string.floating_orb_cd_speaking)
                FloatingOrbState.ERROR -> context.getString(R.string.floating_orb_cd_error)
                FloatingOrbState.DISABLED -> context.getString(R.string.floating_orb_cd_disabled)
            }
            updateAnimatorSpeed()
        }
        syncAnimatorRunning()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimatorRunning()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun updateAnimatorSpeed() {
        animator.duration = when (orbState) {
            FloatingOrbState.IDLE -> 3000L
            FloatingOrbState.LISTENING -> 1400L
            FloatingOrbState.THINKING -> 1600L
            FloatingOrbState.SPEAKING -> 1200L
            FloatingOrbState.ERROR -> 1500L
            FloatingOrbState.DISABLED -> 3200L
        }
    }

    private fun syncAnimatorRunning() {
        val shouldAnimate = isAttachedToWindow && !reducedMotion && orbState != FloatingOrbState.DISABLED
        if (shouldAnimate) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            animPhase = 0f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val minDim = min(width, height).toFloat()
        if (minDim <= 0f) return

        val outerRadius = minDim * 0.46f
        val pulse = (sin(animPhase * 2f * PI.toFloat()) + 1f) * 0.5f // 0..1

        // 1. State-aware rear halo / expanding energy rings
        when (orbState) {
            FloatingOrbState.IDLE -> {
                glowPaint.shader = null
                glowPaint.color = COLOR_CYAN
                glowPaint.strokeWidth = minDim * 0.032f
                glowPaint.alpha = (48 + pulse * 52).toInt()
                canvas.drawCircle(cx, cy, outerRadius * (0.94f + pulse * 0.04f), glowPaint)
            }

            FloatingOrbState.LISTENING -> {
                val boost = 0.05f + audioLevel * 0.09f
                val wave1 = animPhase
                val wave2 = (animPhase + 0.5f) % 1f
                glowPaint.shader = null
                glowPaint.color = COLOR_CYAN_BRIGHT
                glowPaint.strokeWidth = minDim * 0.034f
                glowPaint.alpha = ((1f - wave1) * (150 + audioLevel * 90)).toInt().coerceIn(0, 240)
                canvas.drawCircle(cx, cy, outerRadius * (0.80f + wave1 * (0.18f + boost)), glowPaint)

                glowPaint.color = COLOR_ELECTRIC_BLUE
                glowPaint.strokeWidth = minDim * 0.024f
                glowPaint.alpha = ((1f - wave2) * 145).toInt().coerceIn(0, 220)
                canvas.drawCircle(cx, cy, outerRadius * (0.80f + wave2 * (0.18f + boost)), glowPaint)
            }

            FloatingOrbState.THINKING -> {
                if (thinkingShader == null || lastShaderRadius != outerRadius) {
                    lastShaderRadius = outerRadius
                    thinkingShader = SweepGradient(
                        cx,
                        cy,
                        intArrayOf(COLOR_CYAN_BRIGHT, COLOR_ELECTRIC_BLUE, COLOR_VIOLET, COLOR_CYAN_BRIGHT),
                        floatArrayOf(0f, 0.35f, 0.72f, 1f)
                    )
                }
                val r = outerRadius * 0.96f
                ringRect.set(cx - r, cy - r, cx + r, cy + r)
                arcPaint.shader = thinkingShader
                arcPaint.strokeWidth = minDim * 0.044f
                arcPaint.alpha = 215
                val deg = animPhase * 360f
                canvas.drawArc(ringRect, deg, 118f, false, arcPaint)
                canvas.drawArc(ringRect, deg + 180f, 108f, false, arcPaint)
                arcPaint.shader = null

                // Orbiting energy particles
                for (i in 0..2) {
                    val angle = ((deg * 1.4f + i * 120f) * PI / 180.0)
                    val px = cx + (cos(angle) * r).toFloat()
                    val py = cy + (sin(angle) * r).toFloat()
                    particlePaint.color = if (i % 2 == 0) COLOR_CYAN_BRIGHT else COLOR_VIOLET
                    particlePaint.alpha = 230
                    canvas.drawCircle(px, py, minDim * 0.026f, particlePaint)
                }
            }

            FloatingOrbState.SPEAKING -> {
                val r = outerRadius * 0.95f
                ringRect.set(cx - r, cy - r, cx + r, cy + r)
                val segCount = 12
                val sweep = 14f
                arcPaint.shader = null
                arcPaint.strokeWidth = minDim * 0.036f
                for (i in 0 until segCount) {
                    val wave = (sin((animPhase * 2f * PI.toFloat()) + i * 0.85f) + 1f) * 0.5f
                    val barAlpha = (90 + wave * 155).toInt().coerceIn(0, 245)
                    arcPaint.color = if (i % 2 == 0) COLOR_CYAN_BRIGHT else COLOR_VIOLET
                    arcPaint.alpha = barAlpha
                    val startAngle = i * (360f / segCount) + animPhase * 30f
                    val radiusBoost = r * (0.94f + wave * (0.06f + audioLevel * 0.05f))
                    ringRect.set(cx - radiusBoost, cy - radiusBoost, cx + radiusBoost, cy + radiusBoost)
                    canvas.drawArc(ringRect, startAngle, sweep, false, arcPaint)
                }
            }

            FloatingOrbState.ERROR -> {
                glowPaint.shader = null
                glowPaint.color = COLOR_CRIMSON
                glowPaint.strokeWidth = minDim * 0.045f
                glowPaint.alpha = (95 + pulse * 135).toInt()
                canvas.drawCircle(cx, cy, outerRadius * 0.95f, glowPaint)
            }

            FloatingOrbState.DISABLED -> {
                glowPaint.shader = null
                glowPaint.color = Color.parseColor("#64748B")
                glowPaint.strokeWidth = minDim * 0.022f
                glowPaint.alpha = 72
                canvas.drawCircle(cx, cy, outerRadius * 0.90f, glowPaint)
            }
        }

        // 2. Primary transparent AM holographic orb artwork (scales gently on active voice)
        val scale = when (orbState) {
            FloatingOrbState.LISTENING -> 0.84f + audioLevel * 0.06f
            FloatingOrbState.SPEAKING -> 0.84f + pulse * 0.04f
            FloatingOrbState.THINKING -> 0.83f
            FloatingOrbState.ERROR -> 0.84f
            FloatingOrbState.DISABLED -> 0.80f
            FloatingOrbState.IDLE -> 0.84f + pulse * 0.018f
        }
        val drawHalf = (minDim * scale) / 2f
        bitmapRect.set(cx - drawHalf, cy - drawHalf, cx + drawHalf, cy + drawHalf)

        imagePaint.colorFilter = if (orbState == FloatingOrbState.DISABLED) disabledFilter else null
        imagePaint.alpha = if (orbState == FloatingOrbState.DISABLED) 125 else 255

        orbBitmap?.let { bmp ->
            canvas.drawBitmap(bmp, null, bitmapRect, imagePaint)
        } ?: run {
            // Defensive vector fallback strictly rendering uppercase "AM" if bitmap decode ever fails
            particlePaint.color = COLOR_NAVY
            particlePaint.alpha = if (orbState == FloatingOrbState.DISABLED) 120 else 240
            canvas.drawCircle(cx, cy, drawHalf * 0.88f, particlePaint)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_CYAN_BRIGHT
                textSize = drawHalf * 0.65f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val fm = txtPaint.fontMetrics
            canvas.drawText("AM", cx, cy - (fm.ascent + fm.descent) / 2f, txtPaint)
        }

        // 3. Subtle front rim pulse while listening so small orbs read immediately over bright apps
        if (orbState == FloatingOrbState.LISTENING) {
            val arcR = drawHalf * 0.94f
            ringRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            arcPaint.shader = null
            arcPaint.color = COLOR_CYAN_BRIGHT
            arcPaint.strokeWidth = minDim * 0.025f
            arcPaint.alpha = (130 + pulse * 100).toInt()
            val rot = animPhase * 360f
            canvas.drawArc(ringRect, rot, 68f, false, arcPaint)
            canvas.drawArc(ringRect, rot + 180f, 68f, false, arcPaint)
        }
    }

    companion object {
        private val COLOR_CYAN = Color.parseColor("#22D3EE")
        private val COLOR_CYAN_BRIGHT = Color.parseColor("#67E8F9")
        private val COLOR_ELECTRIC_BLUE = Color.parseColor("#3B82F6")
        private val COLOR_VIOLET = Color.parseColor("#A855F7")
        private val COLOR_CRIMSON = Color.parseColor("#F43F5E")
        private val COLOR_NAVY = Color.parseColor("#06132B")
    }
}
