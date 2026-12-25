package com.example.floating

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import kotlin.math.abs

/**
 * Manages the floating AM holographic orb window, edge-snap drag physics,
 * compact floating voice card, and long-press quick menu (Hide / Close / Settings).
 */
class FloatingOrbOverlayManager(
    private val context: Context,
    private val onTapOrb: () -> Unit,
    private val onQuickAction: (FloatingOrbQuickAction) -> Unit = {},
    private val onOpenVoiceHud: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenChat: () -> Unit = {},
    private val onOpenSkydive: () -> Unit = {},
    private val onHideOrb: () -> Unit,
    private val onCloseService: () -> Unit,
    private val onToggleSpeakStop: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()

    private var orbView: FloatingOrbView? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null

    private var cardView: View? = null
    private var cardParams: WindowManager.LayoutParams? = null
    private var cardStateBadge: TextView? = null
    private var cardLangChip: TextView? = null
    private var cardStatusText: TextView? = null
    private var cardTranscriptText: TextView? = null
    private var cardReplyText: TextView? = null
    private var cardPrivacyText: TextView? = null
    private var cardWaveformView: FloatingWaveformView? = null
    private var cardPrimaryBtn: TextView? = null
    private var cardMiniOrb: FloatingOrbView? = null

    private var menuView: View? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var actionMenuView: View? = null
    private var actionMenuParams: WindowManager.LayoutParams? = null

    private var currentSnapshot = FloatingOrbSnapshot()
    private var isDragging = false
    private var longPressTriggered = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var startParamX = 0
    private var startParamY = 0

    private val longPressRunnable = Runnable {
        if (!isDragging && orbView != null) {
            longPressTriggered = true
            orbView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            showQuickMenu()
        }
    }

    private val overlayWindowType: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    fun applySnapshot(snapshot: FloatingOrbSnapshot) {
        currentSnapshot = snapshot
        if (snapshot.isHidden || !FloatingAssistantBridge.hasOverlayPermission(context)) {
            removeAllViews()
            return
        }
        ensureOrbAdded(snapshot)
        updateOrbSizeAndAppearance(snapshot)
        when {
            snapshot.isQuickMenuOpen -> {
                removeVoiceCard()
                removeQuickMenu()
                showActionMenu()
            }
            snapshot.isExpanded -> {
                removeActionMenu()
                removeQuickMenu()
                showOrUpdateVoiceCard(snapshot)
            }
            else -> {
                removeActionMenu()
                removeVoiceCard()
            }
        }
    }

    fun onConfigurationChanged() {
        val params = orbParams ?: return
        val orb = orbView ?: return
        val metrics = screenBounds()
        val orbSizePx = dp(currentSnapshot.orbSizeDp)
        val clampedY = FloatingOrbGeometry.computeOrbYFromRatio(
            yRatio = currentSnapshot.yRatio,
            screenHeight = metrics.height,
            orbSizePx = orbSizePx,
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            edgeMarginPx = dp(EDGE_MARGIN_DP)
        )
        val edgeX = FloatingOrbGeometry.computeOrbXForEdge(
            edge = currentSnapshot.edge,
            screenWidth = metrics.width,
            orbSizePx = orbSizePx,
            edgeMarginPx = dp(EDGE_MARGIN_DP)
        )
        params.x = edgeX
        params.y = clampedY
        params.width = orbSizePx
        params.height = orbSizePx
        runCatching { windowManager.updateViewLayout(orb, params) }
        if (cardView != null) {
            updateVoiceCardAnchor()
        }
        if (actionMenuView != null) {
            showActionMenu()
        }
        if (menuView != null) {
            removeQuickMenu()
        }
    }

    fun removeAllViews() {
        mainHandler.removeCallbacks(longPressRunnable)
        snapAnimator?.cancel()
        snapAnimator = null
        removeActionMenu()
        removeQuickMenu()
        removeVoiceCard()
        orbView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { Log.w(TAG, "Error removing orb view", it) }
        }
        orbView = null
        orbParams = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureOrbAdded(snapshot: FloatingOrbSnapshot) {
        val existing = orbView
        if (existing != null) {
            if (existing.isAttachedToWindow) return
            // Stale detached view — remove cleanly before re-attaching to avoid duplicate windows
            runCatching { windowManager.removeViewImmediate(existing) }
            orbView = null
            orbParams = null
        }
        val metrics = screenBounds()
        val orbSizePx = dp(snapshot.orbSizeDp)
        val edgeMarginPx = dp(EDGE_MARGIN_DP)
        val initialX = FloatingOrbGeometry.computeOrbXForEdge(
            edge = snapshot.edge,
            screenWidth = metrics.width,
            orbSizePx = orbSizePx,
            edgeMarginPx = edgeMarginPx
        )
        val initialY = FloatingOrbGeometry.computeOrbYFromRatio(
            yRatio = snapshot.yRatio,
            screenHeight = metrics.height,
            orbSizePx = orbSizePx,
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            edgeMarginPx = edgeMarginPx
        )

        val view = FloatingOrbView(context).apply {
            applyState(snapshot.orbState, snapshot.audioLevel, snapshot.reducedMotion)
        }
        val params = WindowManager.LayoutParams(
            orbSizePx,
            orbSizePx,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        view.setOnTouchListener { v, event -> handleOrbTouch(v, event) }

        if (addViewSafely(view, params, "orb")) {
            orbView = view
            orbParams = params
            Log.i(TAG, "Floating AM orb attached to WindowManager at ($initialX,$initialY)")
        }
    }

    private fun addViewSafely(view: View, params: WindowManager.LayoutParams, label: String): Boolean {
        return try {
            windowManager.addView(view, params)
            true
        } catch (e: WindowManager.BadTokenException) {
            Log.e(TAG, "BadTokenException adding $label overlay window", e)
            FloatingAssistantBridge.setError(context.getString(R.string.floating_orb_bad_token_error))
            false
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException adding $label overlay window", e)
            FloatingAssistantBridge.setError(context.getString(R.string.floating_orb_overlay_revoked_error))
            false
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error adding $label overlay window", e)
            FloatingAssistantBridge.setError(context.getString(R.string.floating_orb_overlay_revoked_error))
            false
        }
    }

    private fun updateOrbSizeAndAppearance(snapshot: FloatingOrbSnapshot) {
        val view = orbView ?: return
        val params = orbParams ?: return
        view.applyState(snapshot.orbState, snapshot.audioLevel, snapshot.reducedMotion)
        val desiredPx = dp(snapshot.orbSizeDp)
        if (params.width != desiredPx || params.height != desiredPx) {
            val metrics = screenBounds()
            params.width = desiredPx
            params.height = desiredPx
            params.x = FloatingOrbGeometry.computeOrbXForEdge(
                edge = snapshot.edge,
                screenWidth = metrics.width,
                orbSizePx = desiredPx,
                edgeMarginPx = dp(EDGE_MARGIN_DP)
            )
            params.y = FloatingOrbGeometry.computeOrbYFromRatio(
                yRatio = snapshot.yRatio,
                screenHeight = metrics.height,
                orbSizePx = desiredPx,
                topInsetPx = metrics.topInset,
                bottomInsetPx = metrics.bottomInset,
                edgeMarginPx = dp(EDGE_MARGIN_DP)
            )
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun handleOrbTouch(view: View, event: MotionEvent): Boolean {
        val params = orbParams ?: return false
        val metrics = screenBounds()
        val orbSizePx = params.width
        val marginPx = dp(EDGE_MARGIN_DP)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapAnimator?.cancel()
                removeQuickMenu()
                isDragging = false
                longPressTriggered = false
                downRawX = event.rawX
                downRawY = event.rawY
                startParamX = params.x
                startParamY = params.y
                mainHandler.removeCallbacks(longPressRunnable)
                mainHandler.postDelayed(longPressRunnable, longPressTimeoutMs)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downRawX).toInt()
                val dy = (event.rawY - downRawY).toInt()
                if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    isDragging = true
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (currentSnapshot.isExpanded) {
                        FloatingAssistantBridge.setExpanded(false)
                    }
                    if (currentSnapshot.isQuickMenuOpen) {
                        FloatingAssistantBridge.setQuickMenuOpen(false)
                    }
                }
                if (isDragging) {
                    val clamped = FloatingOrbGeometry.clampPosition(
                        x = startParamX + dx,
                        y = startParamY + dy,
                        screenWidth = metrics.width,
                        screenHeight = metrics.height,
                        orbSizePx = orbSizePx,
                        topInsetPx = metrics.topInset,
                        bottomInsetPx = metrics.bottomInset,
                        edgeMarginPx = marginPx
                    )
                    params.x = clamped.x
                    params.y = clamped.y
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                mainHandler.removeCallbacks(longPressRunnable)
                if (longPressTriggered) {
                    return true
                }
                if (isDragging) {
                    snapOrbToNearestEdge(view, params, metrics)
                } else {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onTapOrb()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                mainHandler.removeCallbacks(longPressRunnable)
                if (isDragging) {
                    snapOrbToNearestEdge(view, params, metrics)
                }
                return true
            }
        }
        return false
    }

    private fun snapOrbToNearestEdge(
        view: View,
        params: WindowManager.LayoutParams,
        metrics: ScreenBounds
    ) {
        val marginPx = dp(EDGE_MARGIN_DP)
        val (edge, targetX) = FloatingOrbGeometry.snapToNearestEdge(
            currentX = params.x,
            screenWidth = metrics.width,
            orbSizePx = params.width,
            edgeMarginPx = marginPx
        )
        val yRatio = FloatingOrbGeometry.computeYRatio(
            y = params.y,
            screenHeight = metrics.height,
            orbSizePx = params.height,
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            edgeMarginPx = marginPx
        )
        FloatingAssistantBridge.notifyPositionSaved(edge, yRatio)

        val startX = params.x
        snapAnimator?.cancel()
        if (currentSnapshot.reducedMotion || startX == targetX) {
            params.x = targetX
            runCatching { windowManager.updateViewLayout(view, params) }
            return
        }
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 260L
            interpolator = OvershootInterpolator(1.05f)
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun showOrUpdateVoiceCard(snapshot: FloatingOrbSnapshot) {
        if (cardView == null) {
            buildVoiceCardView()
        }
        val stateColor = stateAccentColor(snapshot.orbState)
        cardMiniOrb?.applyState(snapshot.orbState, snapshot.audioLevel, snapshot.reducedMotion)
        cardStateBadge?.text = snapshot.orbState.label.uppercase()
        cardStateBadge?.setTextColor(stateColor)
        cardLangChip?.text = snapshot.languageLabel
        cardStatusText?.text = snapshot.errorMessage?.takeIf { it.isNotBlank() } ?: snapshot.statusText
        cardStatusText?.setTextColor(
            if (!snapshot.errorMessage.isNullOrBlank()) Color.parseColor("#FDA4AF")
            else Color.parseColor("#F1F5F9")
        )

        val transcript = snapshot.transcript.trim()
        cardTranscriptText?.visibility = if (transcript.isNotEmpty()) View.VISIBLE else View.GONE
        cardTranscriptText?.text = if (transcript.isNotEmpty()) "“$transcript”" else ""

        val reply = snapshot.assistantPreview.trim()
        cardReplyText?.visibility = if (reply.isNotEmpty()) View.VISIBLE else View.GONE
        cardReplyText?.text = reply

        val showWave = snapshot.orbState == FloatingOrbState.LISTENING ||
            snapshot.orbState == FloatingOrbState.SPEAKING ||
            snapshot.orbState == FloatingOrbState.THINKING
        cardWaveformView?.visibility = if (showWave) View.VISIBLE else View.GONE
        cardWaveformView?.applyState(snapshot.orbState, snapshot.audioLevel, snapshot.reducedMotion)

        cardPrivacyText?.text = snapshot.micPrivacyLabel
        cardPrimaryBtn?.text = when (snapshot.orbState) {
            FloatingOrbState.LISTENING, FloatingOrbState.SPEAKING -> context.getString(R.string.floating_orb_stop)
            FloatingOrbState.ERROR -> context.getString(R.string.floating_orb_retry)
            else -> context.getString(R.string.floating_orb_speak)
        }
        cardPrimaryBtn?.background = pillDrawable(
            fillColor = if (snapshot.orbState == FloatingOrbState.LISTENING || snapshot.orbState == FloatingOrbState.SPEAKING) {
                Color.parseColor("#33F43F5E")
            } else {
                Color.parseColor("#3322D3EE")
            },
            strokeColor = if (snapshot.orbState == FloatingOrbState.LISTENING || snapshot.orbState == FloatingOrbState.SPEAKING) {
                Color.parseColor("#F43F5E")
            } else {
                Color.parseColor("#22D3EE")
            },
            radiusDp = 12
        )
        cardPrimaryBtn?.setTextColor(
            if (snapshot.orbState == FloatingOrbState.LISTENING || snapshot.orbState == FloatingOrbState.SPEAKING) {
                Color.parseColor("#FECDD3")
            } else {
                Color.parseColor("#A5F3FC")
            }
        )

        updateVoiceCardAnchor()
    }

    private fun buildVoiceCardView() {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillDrawable(
                fillColor = Color.parseColor("#F0071226"),
                strokeColor = Color.parseColor("#9922D3EE"),
                radiusDp = 20
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(12).toFloat()
        }

        // Top row: Mini AM Orb + State + Language + Close
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val miniOrb = FloatingOrbView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(8)
            }
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val brandRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandLabel = TextView(context).apply {
            text = "AM"
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val stateBadge = TextView(context).apply {
            text = "READY"
            setTextColor(Color.parseColor("#67E8F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(8), 0, 0, 0)
        }
        val langChip = TextView(context).apply {
            text = "EN"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = pillDrawable(Color.parseColor("#2238BDF8"), Color.parseColor("#6638BDF8"), 8)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        brandRow.addView(brandLabel)
        brandRow.addView(stateBadge)

        val statusTxt = TextView(context).apply {
            text = "Tap orb to speak"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(brandRow)
        titleCol.addView(statusTxt)

        val closeBtn = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            contentDescription = context.getString(R.string.floating_orb_collapse_cd)
            setOnClickListener { FloatingAssistantBridge.setExpanded(false) }
        }
        headerRow.addView(miniOrb)
        headerRow.addView(titleCol)
        headerRow.addView(langChip)
        headerRow.addView(closeBtn)

        // Animated cyan -> electric blue -> violet waveform
        val waveformView = FloatingWaveformView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(26)
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(2)
            }
            visibility = View.GONE
        }

        // Live transcript & assistant reply preview
        val transcriptTxt = TextView(context).apply {
            setTextColor(Color.parseColor("#67E8F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
            visibility = View.GONE
        }
        val replyTxt = TextView(context).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
            visibility = View.GONE
        }

        // Quick navigation chips: Chat & Skydive
        val chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val chatChip = TextView(context).apply {
            text = context.getString(R.string.floating_orb_chip_chat)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setTextColor(Color.parseColor("#67E8F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = pillDrawable(Color.parseColor("#1F0EA5E9"), Color.parseColor("#8038BDF8"), 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                FloatingAssistantBridge.setExpanded(false)
                onOpenChat()
            }
        }
        val skydiveChip = TextView(context).apply {
            text = context.getString(R.string.floating_orb_chip_skydive)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setTextColor(Color.parseColor("#DDD6FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = pillDrawable(Color.parseColor("#247C3AED"), Color.parseColor("#80A855F7"), 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                FloatingAssistantBridge.setExpanded(false)
                onOpenSkydive()
            }
        }
        chipRow.addView(chatChip)
        chipRow.addView(skydiveChip)

        // Honest microphone privacy caption
        val privacyTxt = TextView(context).apply {
            text = "Mic idle — tap-to-talk only"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(0, dp(6), 0, dp(8))
        }

        // Action row: Speak/Stop & Open AM AI (48dp touch height)
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val primaryBtn = TextView(context).apply {
            text = context.getString(R.string.floating_orb_speak)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { onToggleSpeakStop() }
        }
        val openBtn = TextView(context).apply {
            text = context.getString(R.string.floating_orb_open_app)
            gravity = Gravity.CENTER
            minimumHeight = dp(48)
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = pillDrawable(Color.parseColor("#29A855F7"), Color.parseColor("#A855F7"), 12)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                FloatingAssistantBridge.setExpanded(false)
                onOpenVoiceHud()
            }
        }
        actionRow.addView(primaryBtn)
        actionRow.addView(openBtn)

        root.addView(headerRow)
        root.addView(waveformView)
        root.addView(transcriptTxt)
        root.addView(replyTxt)
        root.addView(chipRow)
        root.addView(privacyTxt)
        root.addView(actionRow)

        val params = WindowManager.LayoutParams(
            dp(CARD_WIDTH_DP),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        if (addViewSafely(root, params, "voice_card")) {
            cardView = root
            cardParams = params
            cardMiniOrb = miniOrb
            cardStateBadge = stateBadge
            cardLangChip = langChip
            cardStatusText = statusTxt
            cardTranscriptText = transcriptTxt
            cardReplyText = replyTxt
            cardPrivacyText = privacyTxt
            cardWaveformView = waveformView
            cardPrimaryBtn = primaryBtn
        }
    }

    private fun updateVoiceCardAnchor() {
        val cView = cardView ?: return
        val cParams = cardParams ?: return
        val oParams = orbParams ?: return
        val metrics = screenBounds()
        val anchor = FloatingOrbGeometry.computeVoiceCardAnchor(
            orbX = oParams.x,
            orbY = oParams.y,
            orbSizePx = oParams.width,
            screenWidth = metrics.width,
            screenHeight = metrics.height,
            estimatedCardHeightPx = dp(ESTIMATED_CARD_HEIGHT_DP),
            desiredCardWidthPx = dp(CARD_WIDTH_DP),
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            marginPx = dp(CARD_MARGIN_DP),
            gapPx = dp(10)
        )
        cParams.width = anchor.width
        cParams.x = anchor.x
        cParams.y = anchor.y
        runCatching { windowManager.updateViewLayout(cView, cParams) }
    }

    private fun removeVoiceCard() {
        cardView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        cardView = null
        cardParams = null
        cardMiniOrb = null
        cardStateBadge = null
        cardLangChip = null
        cardStatusText = null
        cardTranscriptText = null
        cardReplyText = null
        cardPrivacyText = null
        cardWaveformView = null
        cardPrimaryBtn = null
    }

    private fun showActionMenu() {
        removeActionMenu()
        val oParams = orbParams ?: return
        val metrics = screenBounds()

        val container = FrameLayout(context).apply {
            setOnClickListener { FloatingAssistantBridge.setQuickMenuOpen(false) }
        }
        val menu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillDrawable(
                fillColor = Color.parseColor("#F5071226"),
                strokeColor = Color.parseColor("#AA22D3EE"),
                radiusDp = 18
            )
            setPadding(dp(10), dp(10), dp(10), dp(8))
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(2), dp(6))
        }
        val title = TextView(context).apply {
            text = context.getString(R.string.floating_orb_quick_menu_title)
            setTextColor(Color.parseColor("#67E8F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val dismiss = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            contentDescription = context.getString(R.string.floating_orb_collapse_cd)
            setOnClickListener { FloatingAssistantBridge.setQuickMenuOpen(false) }
        }
        header.addView(title)
        header.addView(dismiss)
        menu.addView(header)

        val actions = listOf(
            Triple(FloatingOrbQuickAction.IMAGE_TRANSLATION, R.string.floating_orb_menu_image_translation, "#38BDF8"),
            Triple(FloatingOrbQuickAction.CIRCLE_TO_SEARCH, R.string.floating_orb_menu_circle_to_search, "#60A5FA"),
            Triple(FloatingOrbQuickAction.ASK_ABOUT_SCREEN, R.string.floating_orb_menu_ask_screen, "#22D3EE"),
            Triple(FloatingOrbQuickAction.ASK_AM_AI, R.string.floating_orb_menu_ask_ai, "#A5F3FC"),
            Triple(FloatingOrbQuickAction.VOICE_ASSISTANT, R.string.floating_orb_menu_voice_assistant, "#34D399"),
            Triple(FloatingOrbQuickAction.SKYDIVE_AGENT, R.string.floating_orb_menu_skydive, "#C084FC")
        )

        actions.forEach { (action, labelRes, colorHex) ->
            val accent = Color.parseColor(colorHex)
            val row = TextView(context).apply {
                text = context.getString(labelRes)
                setTextColor(Color.parseColor("#F1F5F9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(dp(12), dp(4), dp(12), dp(4))
                background = pillDrawable(
                    fillColor = Color.argb(30, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    strokeColor = Color.argb(115, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    radiusDp = 12
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                setOnClickListener {
                    FloatingAssistantBridge.setQuickMenuOpen(false)
                    onQuickAction(action)
                }
            }
            menu.addView(row)
        }

        val hint = TextView(context).apply {
            text = context.getString(R.string.floating_orb_menu_options_hint)
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        menu.addView(hint)

        val anchor = FloatingOrbGeometry.computeVoiceCardAnchor(
            orbX = oParams.x,
            orbY = oParams.y,
            orbSizePx = oParams.width,
            screenWidth = metrics.width,
            screenHeight = metrics.height,
            estimatedCardHeightPx = dp(404),
            desiredCardWidthPx = dp(248),
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            marginPx = dp(CARD_MARGIN_DP),
            gapPx = dp(10)
        )

        val params = WindowManager.LayoutParams(
            anchor.width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchor.x
            y = anchor.y
        }

        container.addView(menu)
        container.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                FloatingAssistantBridge.setQuickMenuOpen(false)
                true
            } else {
                false
            }
        }

        if (addViewSafely(container, params, "action_menu")) {
            actionMenuView = container
            actionMenuParams = params
        }
    }

    private fun removeActionMenu() {
        actionMenuView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        actionMenuView = null
        actionMenuParams = null
    }

    private fun showQuickMenu() {
        removeActionMenu()
        removeQuickMenu()
        removeVoiceCard()
        val oParams = orbParams ?: return
        val metrics = screenBounds()

        val container = FrameLayout(context).apply {
            setOnClickListener { removeQuickMenu() }
        }
        val menu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillDrawable(
                fillColor = Color.parseColor("#F50A1428"),
                strokeColor = Color.parseColor("#AA38BDF8"),
                radiusDp = 16
            )
            setPadding(dp(6), dp(6), dp(6), dp(6))
            elevation = dp(10).toFloat()
        }

        fun menuItem(label: String, textColor: Int, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                gravity = Gravity.CENTER_VERTICAL
                minimumWidth = dp(138)
                minimumHeight = dp(48)
                setPadding(dp(14), 0, dp(14), 0)
                setOnClickListener {
                    removeQuickMenu()
                    onClick()
                }
            }
        }

        menu.addView(menuItem(context.getString(R.string.floating_orb_action_hide), Color.parseColor("#E2E8F0")) {
            onHideOrb()
        })
        menu.addView(menuItem(context.getString(R.string.floating_orb_action_settings), Color.parseColor("#67E8F9")) {
            onOpenSettings()
        })
        menu.addView(menuItem(context.getString(R.string.floating_orb_action_close), Color.parseColor("#FDA4AF")) {
            onCloseService()
        })

        val anchor = FloatingOrbGeometry.computeVoiceCardAnchor(
            orbX = oParams.x,
            orbY = oParams.y,
            orbSizePx = oParams.width,
            screenWidth = metrics.width,
            screenHeight = metrics.height,
            estimatedCardHeightPx = dp(164),
            desiredCardWidthPx = dp(156),
            topInsetPx = metrics.topInset,
            bottomInsetPx = metrics.bottomInset,
            marginPx = dp(CARD_MARGIN_DP),
            gapPx = dp(8)
        )

        val params = WindowManager.LayoutParams(
            anchor.width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchor.x
            y = anchor.y
        }

        container.addView(menu)
        container.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                removeQuickMenu()
                true
            } else {
                false
            }
        }

        if (addViewSafely(container, params, "options_menu")) {
            menuView = container
            menuParams = params
        }
    }

    private fun removeQuickMenu() {
        menuView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        menuView = null
        menuParams = null
    }

    private fun stateAccentColor(state: FloatingOrbState): Int = when (state) {
        FloatingOrbState.IDLE -> Color.parseColor("#67E8F9")
        FloatingOrbState.LISTENING -> Color.parseColor("#22D3EE")
        FloatingOrbState.THINKING -> Color.parseColor("#C084FC")
        FloatingOrbState.SPEAKING -> Color.parseColor("#34D399")
        FloatingOrbState.ERROR -> Color.parseColor("#FB7185")
        FloatingOrbState.DISABLED -> Color.parseColor("#94A3B8")
    }

    private fun pillDrawable(fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
        }
    }

    private data class ScreenBounds(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    )

    private fun screenBounds(): ScreenBounds {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.statusBars() or
                    android.view.WindowInsets.Type.navigationBars() or
                    android.view.WindowInsets.Type.displayCutout()
            )
            ScreenBounds(
                width = metrics.bounds.width().coerceAtLeast(320),
                height = metrics.bounds.height().coerceAtLeast(480),
                topInset = insets.top,
                bottomInset = insets.bottom
            )
        } else {
            val dm = context.resources.displayMetrics
            ScreenBounds(
                width = dm.widthPixels.coerceAtLeast(320),
                height = dm.heightPixels.coerceAtLeast(480),
                topInset = dp(28),
                bottomInset = dp(48)
            )
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    companion object {
        private const val TAG = "FloatingOrbOverlayMgr"
        private const val EDGE_MARGIN_DP = 10
        private const val CARD_MARGIN_DP = 12
        private const val CARD_WIDTH_DP = 296
        private const val ESTIMATED_CARD_HEIGHT_DP = 276
    }
}
