package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SavedPlaceEntity
import com.example.data.preferences.CoreVisualMode
import com.example.maps.LocationContextState
import com.example.maps.LocationSourceMode
import com.example.maps.MapsPlaceItem
import com.example.ui.ScreenDestination
import com.example.ui.SharedAiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.Exo2FontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.QuantumGold
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun TechnicalHudGridBackground(
    reducedMotion: Boolean,
    powerSaving: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val staticVisuals = reducedMotion || powerSaving

    val stars = remember {
        val rng = Random(88)
        List(44) { Triple(rng.nextFloat(), rng.nextFloat(), 0.9f + rng.nextFloat() * 1.6f) }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "cosmic_grid_bg")
    val rawTwinkle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "grid_twinkle"
    )
    val twinklePhase = if (staticVisuals) 0f else rawTwinkle

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val gridSpacing = 34.dp.toPx().coerceAtLeast(24f)

        // Subtle horizontal and vertical technical HUD grid lines
        val gridColor = if (tokens.isLight) {
            tokens.accent.copy(alpha = 0.08f)
        } else {
            tokens.accent.copy(alpha = 0.055f)
        }
        val majorGridColor = if (tokens.isLight) {
            tokens.electricBlue.copy(alpha = 0.10f)
        } else {
            tokens.electricBlue.copy(alpha = 0.09f)
        }

        var x = 0f
        var colIdx = 0
        while (x <= w) {
            drawLine(
                color = if (colIdx % 4 == 0) majorGridColor else gridColor,
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = if (colIdx % 4 == 0) 1.1f else 0.7f
            )
            x += gridSpacing
            colIdx++
        }

        var y = 0f
        var rowIdx = 0
        while (y <= h) {
            drawLine(
                color = if (rowIdx % 4 == 0) majorGridColor else gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (rowIdx % 4 == 0) 1.1f else 0.7f
            )
            y += gridSpacing
            rowIdx++
        }

        // Radial core glow centered behind the Arc Reactor
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tokens.accent.copy(alpha = if (tokens.isLight) 0.08f else 0.14f),
                    tokens.electricBlue.copy(alpha = if (tokens.isLight) 0.03f else 0.07f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.30f),
                radius = w * 0.78f
            )
        )

        // Subtle lower cosmic ambient violet glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    tokens.violetAccent.copy(alpha = if (tokens.isLight) 0.04f else 0.09f),
                    Color.Transparent
                ),
                center = Offset(w * 0.18f, h * 0.78f),
                radius = w * 0.56f
            )
        )

        // Minimal twinkling particles
        if (!tokens.isLight) {
            for ((idx, star) in stars.withIndex()) {
                val alpha = if (staticVisuals) {
                    0.35f
                } else {
                    (0.18f + 0.45f * sin(twinklePhase + idx)).coerceIn(0.12f, 0.75f)
                }
                drawCircle(
                    color = if (idx % 3 == 0) tokens.violetAccent.copy(alpha = alpha)
                    else tokens.accentBright.copy(alpha = alpha),
                    radius = star.third,
                    center = Offset(star.first * w, star.second * h)
                )
            }
        }
    }
}

@Composable
fun HomeMinimalHeader(
    isConnected: Boolean,
    isAiReady: Boolean,
    hasVoiceError: Boolean = false,
    userInitials: String = "AM",
    onOpenDrawer: () -> Unit,
    onOpenPhoneBridge: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val dotColor = when {
        !isConnected -> AlertCrimson
        hasVoiceError -> AlertCrimson
        isAiReady -> tokens.onlineGreen
        else -> QuantumGold
    }
    val statusText = when {
        !isConnected -> "Offline"
        hasVoiceError -> "Voice Alert"
        isAiReady -> "System Online"
        else -> "Standby"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.screenBg.copy(alpha = 0.88f))
            .testTag("home_minimal_header")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            // LEFT: Hamburger menu (48dp touch target)
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
                    .testTag("header_menu_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.glassBg.copy(alpha = 0.85f))
                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Open navigation menu",
                        tint = tokens.accentBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // CENTER: AM AI branding + COSMIC INTELLIGENCE + System Online indicator
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = tokens.textPrimary)) { append("AM ") }
                        withStyle(SpanStyle(color = tokens.accent)) { append("AI") }
                    },
                    fontFamily = OrbitronFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.4.sp,
                    maxLines = 1
                )
                Text(
                    text = "COSMIC INTELLIGENCE",
                    color = tokens.textMuted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(dotColor.copy(alpha = 0.12f))
                        .border(0.8.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("home_connection_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(dotColor, CircleShape)
                    )
                    Text(
                        text = statusText,
                        color = dotColor,
                        fontSize = 9.5.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // RIGHT: Phone Connect, Settings, Profile (each >=48dp interactive target)
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                IconButton(
                    onClick = onOpenPhoneBridge,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_phone_bridge_shortcut")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.glassBg.copy(alpha = 0.85f))
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = "Connect Phone",
                            tint = tokens.accentBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_settings_shortcut")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.glassBg.copy(alpha = 0.85f))
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_profile_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tokens.accent.copy(alpha = 0.16f))
                            .border(1.dp, tokens.accent.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (userInitials != "AM") {
                            Text(
                                text = userInitials,
                                color = tokens.accentBright,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "User Info",
                                tint = tokens.accentBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Thin glowing cyan bottom divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            tokens.accent.copy(alpha = 0.55f),
                            tokens.electricBlue.copy(alpha = 0.45f),
                            tokens.accent.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
fun ReactorCoreModeSelector(
    selectedMode: CoreVisualMode,
    onSelectMode: (CoreVisualMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val orderedModes = listOf(CoreVisualMode.ARC_REACTOR, CoreVisualMode.HOLOGRAM_3D)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.surfaceBg.copy(alpha = 0.85f))
            .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        orderedModes.forEach { mode ->
            val selected = selectedMode == mode
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (selected) tokens.accent else Color.Transparent
                    )
                    .border(
                        width = 1.dp,
                        color = if (selected) tokens.accentBright else tokens.glassBorder.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                    .testTag("core_visual_${mode.key}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = if (selected) tokens.screenBg else tokens.accentBright.copy(alpha = 0.78f),
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 1.1.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ReactorStatusBadge(
    isConnected: Boolean,
    isAiReady: Boolean,
    hasVoiceError: Boolean,
    sharedAiState: SharedAiState,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val (label, tint) = when {
        hasVoiceError -> "VOICE ERROR" to AlertCrimson
        !isConnected -> "CORE OFFLINE" to AlertCrimson
        sharedAiState == SharedAiState.LISTENING -> "LISTENING" to tokens.onlineGreen
        sharedAiState == SharedAiState.THINKING -> "PROCESSING" to QuantumGold
        sharedAiState == SharedAiState.SPEAKING -> "SPEAKING" to tokens.violetAccent
        !isAiReady -> "STANDBY MODE" to QuantumGold
        else -> "AM CORE NOMINAL" to tokens.accent
    }

    val pulseTransition = rememberInfiniteTransition(label = "core_status_dot")
    val rawAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    val dotAlpha = if (reducedMotion) 1f else rawAlpha

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.glassBg.copy(alpha = 0.85f))
            .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("reactor_core_status_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(tint.copy(alpha = dotAlpha), CircleShape)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 1.4.sp,
            maxLines = 1
        )
    }
}

@Composable
fun HomeGreetingPanel(
    greetingLine: String,
    userDisplayName: String?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        tokens.glassBg.copy(alpha = 0.90f),
                        tokens.surfaceBg.copy(alpha = 0.86f)
                    )
                )
            )
            .border(1.dp, tokens.accent.copy(alpha = 0.48f), RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("home_greeting_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = tokens.textPrimary)) { append("$greetingLine ") }
                withStyle(SpanStyle(color = tokens.accent)) { append("Sir.") }
            },
            fontFamily = OrbitronFontFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = "I am AM AI. How can I help you today?",
            color = tokens.textMuted,
            fontFamily = Exo2FontFamily,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
        if (!userDisplayName.isNullOrBlank()) {
            Text(
                text = "LINKED PROFILE • ${userDisplayName.uppercase()}",
                color = tokens.accentBright.copy(alpha = 0.8f),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VoiceActivationAndFocusCluster(
    isListening: Boolean,
    isSpeaking: Boolean,
    sharedAiState: SharedAiState,
    audioLevel: Float,
    voiceErrorMessage: String?,
    micPermissionDenied: Boolean,
    reducedMotion: Boolean,
    focusActive: Boolean,
    focusPaused: Boolean,
    focusSecondsLeft: Int,
    onActivateOrStop: () -> Unit,
    onToggleFocusTimer: () -> Unit,
    onResetFocusTimer: () -> Unit,
    onSaveIdea: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val hasError = !voiceErrorMessage.isNullOrBlank() || micPermissionDenied

    val activeTint = when {
        hasError && !isListening && !isSpeaking -> AlertCrimson
        isListening -> tokens.onlineGreen
        sharedAiState == SharedAiState.THINKING -> QuantumGold
        isSpeaking -> tokens.violetAccent
        else -> tokens.accent
    }
    val label = when {
        isListening -> "Listening..."
        sharedAiState == SharedAiState.THINKING -> "AM AI is thinking..."
        isSpeaking -> "AM AI is speaking..."
        hasError -> "Retry Voice"
        else -> "Activate Voice"
    }

    val pulseTransition = rememberInfiniteTransition(label = "voice_button_glow")
    val rawGlowAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_glow"
    )
    val glowAlpha = if (reducedMotion) 0.72f else rawGlowAlpha

    val visualizerMode = when {
        isListening -> VisualizerMode.LISTENING
        sharedAiState == SharedAiState.THINKING -> VisualizerMode.PROCESSING
        isSpeaking -> VisualizerMode.SPEAKING
        else -> VisualizerMode.STANDBY
    }
    val voiceWaveVisible = isListening || isSpeaking || sharedAiState == SharedAiState.THINKING

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Voice Activation Pill Button
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 50.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            activeTint.copy(alpha = if (voiceWaveVisible) 0.28f else 0.16f),
                            tokens.glassBg.copy(alpha = 0.90f),
                            activeTint.copy(alpha = if (voiceWaveVisible) 0.28f else 0.16f)
                        )
                    )
                )
                .border(1.4.dp, activeTint.copy(alpha = glowAlpha), RoundedCornerShape(999.dp))
                .clickable { onActivateOrStop() }
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .testTag("talk_to_jarvis_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = when {
                    isListening || isSpeaking -> Icons.Default.Stop
                    hasError -> Icons.Default.Refresh
                    else -> Icons.Default.Mic
                },
                contentDescription = label,
                tint = activeTint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = tokens.textPrimary,
                fontFamily = Exo2FontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Animated audio waveform when voice is active
        AnimatedVisibility(
            visible = voiceWaveVisible,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            AudioWaveVisualizer(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .testTag("home_voice_waveform"),
                audioLevel = audioLevel,
                isActive = voiceWaveVisible,
                mode = visualizerMode,
                height = 28.dp,
                barCount = 24
            )
        }

        if (!voiceErrorMessage.isNullOrBlank()) {
            Text(
                text = voiceErrorMessage,
                color = AlertCrimson,
                fontFamily = Exo2FontFamily,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("home_voice_error_text")
            )
        }

        // Balanced floating HUD pills: 10m Focus & Save Idea (zero overlap with content)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val focusTint = if (focusActive) QuantumGold else tokens.accent
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (focusActive) QuantumGold.copy(alpha = 0.16f)
                        else tokens.glassBg.copy(alpha = 0.88f)
                    )
                    .border(1.dp, focusTint.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .clickable { onToggleFocusTimer() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("float_focus_timer_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = when {
                        focusActive && focusPaused -> Icons.Default.PlayArrow
                        focusActive -> Icons.Default.Pause
                        else -> Icons.Default.Alarm
                    },
                    contentDescription = "Focus Mode Timer",
                    tint = focusTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (focusActive) {
                        val m = focusSecondsLeft / 60
                        val s = focusSecondsLeft % 60
                        val prefix = if (focusPaused) "PAUSED" else "FOCUS"
                        "$prefix $m:${if (s < 10) "0" else ""}$s"
                    } else {
                        "10m Focus"
                    },
                    color = focusTint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }

            if (focusActive) {
                IconButton(
                    onClick = onResetFocusTimer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("float_focus_reset_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tokens.glassBg.copy(alpha = 0.9f))
                            .border(1.dp, tokens.glassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Reset Focus Timer",
                            tint = tokens.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(tokens.glassBg.copy(alpha = 0.88f))
                    .border(1.dp, tokens.violetAccent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .clickable { onSaveIdea() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("float_save_idea_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Save Idea",
                    tint = tokens.violetAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Save Idea",
                    color = tokens.violetAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
        }
    }
}

private data class HudBottomTab(
    val label: String,
    val icon: ImageVector,
    val destination: ScreenDestination,
    val tag: String
)

private val HUD_BOTTOM_TABS = listOf(
    HudBottomTab("HOME", Icons.Default.Home, ScreenDestination.DASHBOARD, "bottom_nav_home"),
    HudBottomTab("CHAT", Icons.AutoMirrored.Filled.Chat, ScreenDestination.CHAT, "bottom_nav_chat"),
    HudBottomTab("VOICE", Icons.Default.Mic, ScreenDestination.VOICE_HUD, "bottom_nav_voice"),
    HudBottomTab("PLAYER", Icons.Default.PlayArrow, ScreenDestination.YOUTUBE_MEDIA, "bottom_nav_player"),
    HudBottomTab("TASKS", Icons.Default.TaskAlt, ScreenDestination.PRODUCTIVITY, "bottom_nav_tasks")
)

@Composable
fun HomeHudBottomNavBar(
    currentScreen: ScreenDestination,
    onNavigate: (ScreenDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.screenBg.copy(alpha = 0.96f))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("home_bottom_nav_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            tokens.accent.copy(alpha = 0.45f),
                            tokens.electricBlue.copy(alpha = 0.45f),
                            tokens.accent.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HUD_BOTTOM_TABS.forEach { tab ->
                val selected = currentScreen == tab.destination
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tab_scale_${tab.label}"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .scale(scale)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) tokens.accent.copy(alpha = 0.16f) else Color.Transparent
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) tokens.accent.copy(alpha = 0.55f) else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onNavigate(tab.destination) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag(tab.tag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) tokens.accent else tokens.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        color = if (selected) tokens.accent else tokens.textMuted,
                        fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun NearbyPlacesDashboardCard(
    locationContext: LocationContextState,
    nearbyPlaces: List<MapsPlaceItem>,
    savedPlaces: List<SavedPlaceEntity>,
    isLoading: Boolean,
    onExploreAmMaps: () -> Unit,
    onRequestGpsOrRefresh: () -> Unit,
    onSelectPlace: (MapsPlaceItem) -> Unit,
    onSearchCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val quickPlaces = remember(nearbyPlaces, savedPlaces) {
        if (nearbyPlaces.isNotEmpty()) {
            nearbyPlaces.take(5)
        } else {
            savedPlaces.take(5).map { saved ->
                MapsPlaceItem(
                    id = "saved_${saved.syncId}",
                    placeId = saved.placeId,
                    title = saved.title,
                    address = saved.address,
                    category = saved.category,
                    latitude = saved.latitude,
                    longitude = saved.longitude,
                    rating = saved.rating,
                    googleMapsUri = saved.googleMapsUri,
                    isSaved = true
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.glassBg.copy(alpha = 0.84f))
            .border(1.dp, tokens.accent.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("dashboard_nearby_maps_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = 0.16f))
                    .border(1.dp, tokens.accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "Nearby Places",
                    tint = tokens.accentBright,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEARBY PLACES & AM MAPS",
                    color = tokens.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (locationContext.mode == LocationSourceMode.GPS) {
                            Icons.Default.GpsFixed
                        } else {
                            Icons.Default.LocationCity
                        },
                        contentDescription = null,
                        tint = if (locationContext.mode == LocationSourceMode.GPS) tokens.onlineGreen else tokens.accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${locationContext.label} (${if (locationContext.mode == LocationSourceMode.GPS) "GPS" else "City Anchor"})",
                        color = tokens.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onRequestGpsOrRefresh,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("dashboard_maps_gps_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Use device GPS location",
                    tint = if (locationContext.hasGpsPermission) tokens.onlineGreen else tokens.accent
                )
            }

            Surface(
                onClick = onExploreAmMaps,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("dashboard_explore_maps_btn"),
                shape = RoundedCornerShape(999.dp),
                color = tokens.accent.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = "Explore AM Maps",
                        tint = tokens.accentBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Explore",
                        color = tokens.accentBright,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (quickPlaces.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPlaces.forEach { place ->
                    Surface(
                        onClick = { onSelectPlace(place) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_nearby_place_chip_${place.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surfaceBg.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, tokens.glassBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (place.isSaved) Icons.Default.Bookmark else Icons.Default.Directions,
                                contentDescription = place.title,
                                tint = if (place.isSaved) tokens.violetAccent else tokens.onlineGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Column {
                                Text(
                                    text = place.title,
                                    color = tokens.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = place.category,
                                    color = tokens.textMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Cafes nearby", "Restaurants nearby", "Hospitals nearby", "EV charging").forEach { query ->
                    Surface(
                        onClick = { onSearchCategory(query) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("dashboard_maps_quick_${query.lowercase().replace(" ", "_")}"),
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.surfaceBg.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, tokens.glassBorder)
                    ) {
                        Text(
                            text = if (isLoading) "Scanning..." else query,
                            color = tokens.accentBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
