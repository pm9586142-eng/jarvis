package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.CoreVisualMode
import com.example.data.preferences.DashboardLayoutMode
import com.example.data.preferences.HudThemePreset
import com.example.ui.ScreenDestination
import com.example.ui.SharedAiState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class DockModuleItem(
    val label: String,
    val icon: ImageVector,
    val destination: ScreenDestination,
    val tag: String
)

private val CORE_DOCK_MODULES = listOf(
    DockModuleItem("Chat", Icons.Default.AutoAwesome, ScreenDestination.CHAT, "dock_chat"),
    DockModuleItem("Messages", Icons.Default.Forum, ScreenDestination.MESSAGES, "dock_messages"),
    DockModuleItem("Multi-AI", Icons.Default.Hub, ScreenDestination.MULTI_AI_CENTER, "dock_multi_ai"),
    DockModuleItem("Research", Icons.AutoMirrored.Filled.ManageSearch, ScreenDestination.RESEARCH_STUDIO, "dock_research"),
    DockModuleItem("Orbital 3D", Icons.Default.SportsEsports, ScreenDestination.ORBITAL_GAME, "dock_orbital"),
    DockModuleItem("Music", Icons.Default.LibraryMusic, ScreenDestination.MUSIC_STUDIO, "dock_music"),
    DockModuleItem("Video", Icons.Default.Movie, ScreenDestination.VIDEO_STUDIO, "dock_video"),
    DockModuleItem("YouTube", Icons.Default.PlayArrow, ScreenDestination.YOUTUBE_MEDIA, "dock_youtube"),
    DockModuleItem("Web Hub", Icons.Default.Public, ScreenDestination.AUTOMATION_HUB, "dock_automation"),
    DockModuleItem("Voice", Icons.Default.Mic, ScreenDestination.VOICE_HUD, "dock_voice"),
    DockModuleItem("Planner", Icons.Default.TaskAlt, ScreenDestination.PRODUCTIVITY, "dock_planner"),
    DockModuleItem("OpenJarvis", Icons.Default.RocketLaunch, ScreenDestination.OPEN_JARVIS, "dock_openjarvis"),
    DockModuleItem("Sync Diag", Icons.Default.CloudSync, ScreenDestination.ECOSYSTEM_DIAGNOSTICS, "dock_diagnostics"),
    DockModuleItem("Security", Icons.Default.Security, ScreenDestination.SECURITY, "dock_security"),
    DockModuleItem("CLI", Icons.Default.Terminal, ScreenDestination.SYSTEM_TELEMETRY, "dock_telemetry"),
    DockModuleItem("Settings", Icons.Default.Settings, ScreenDestination.SETTINGS, "dock_settings")
)

private val REACTOR_SECTORS: List<Pair<String, ScreenDestination>> = listOf(
    "CHAT" to ScreenDestination.CHAT,
    "BRAIN" to ScreenDestination.MULTI_AI_CENTER,
    "RESEARCH" to ScreenDestination.RESEARCH_STUDIO,
    "VOICE" to ScreenDestination.VOICE_HUD,
    "ORBITAL" to ScreenDestination.ORBITAL_GAME,
    "MUSIC" to ScreenDestination.MUSIC_STUDIO,
    "MEDIA" to ScreenDestination.YOUTUBE_MEDIA,
    "WEB" to ScreenDestination.AUTOMATION_HUB,
    "TASKS" to ScreenDestination.PRODUCTIVITY,
    "VAULT" to ScreenDestination.MEMORY_VAULT,
    "SYNC" to ScreenDestination.ECOSYSTEM_DIAGNOSTICS
)

@Composable
fun CockpitTopStrip(
    sharedAiState: SharedAiState,
    layoutMode: DashboardLayoutMode,
    isSyncing: Boolean,
    onNavigate: (ScreenDestination) -> Unit,
    onTriggerStandby: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleClassicLayout: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val stateColor = when (sharedAiState) {
        SharedAiState.LISTENING -> SentinelEmerald
        SharedAiState.THINKING -> QuantumGold
        SharedAiState.SPEAKING -> AtmosphericVioletGlow
        SharedAiState.OFFLINE -> AlertCrimson
        SharedAiState.IDLE -> tokens.accentBright
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.surfaceBg.copy(alpha = 0.92f))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
            .padding(10.dp)
            .testTag("cockpit_top_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(stateColor, CircleShape)
                )
                Text(
                    text = "AM AI OS • ${sharedAiState.name}",
                    color = stateColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            // 5-button chamfered action strip: STBY | DIAG | SYNC | CLSC | LOCK
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CockpitActionPill("STBY", tokens.textMuted, "cockpit_btn_stby", onTriggerStandby)
                CockpitActionPill("DIAG", tokens.accentBright, "cockpit_btn_diag") {
                    onNavigate(ScreenDestination.ECOSYSTEM_DIAGNOSTICS)
                }
                CockpitActionPill(
                    label = if (isSyncing) "..." else "SYNC",
                    tint = SentinelEmerald,
                    tag = "cockpit_btn_sync",
                    onClick = onSyncNow
                )
                CockpitActionPill(
                    label = if (layoutMode == DashboardLayoutMode.CLASSIC) "CSMC" else "CLSC",
                    tint = QuantumGold,
                    tag = "cockpit_btn_clsc",
                    onClick = onToggleClassicLayout
                )
                CockpitActionPill("LOCK", AlertCrimson, "cockpit_btn_lock") {
                    onNavigate(ScreenDestination.OPENING)
                }
            }
        }

        // Scrollable Top Module Dock Ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CORE_DOCK_MODULES.forEach { mod ->
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.glassBg)
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                        .clickable { onNavigate(mod.destination) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag(mod.tag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = mod.icon,
                        contentDescription = mod.label,
                        tint = tokens.accentBright,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = mod.label,
                        color = tokens.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CockpitActionPill(
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 38.dp, minHeight = 32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (tokens.isLight && tint == tokens.textMuted) tokens.textPrimary else tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Compact holographic theme switcher pill for one-tap switching between
 * Classic Cyan (Cosmic), Stark Gold, and Deep Obsidian on the home dashboard.
 */
@Composable
fun QuickHoloThemePill(
    currentPreset: HudThemePreset,
    onSelectPreset: (HudThemePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val featuredPresets = listOf(
        HudThemePreset.COSMIC_DEFAULT,
        HudThemePreset.STARK_GOLD,
        HudThemePreset.DEEP_OBSIDIAN
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tokens.glassBg.copy(alpha = 0.88f))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("quick_holo_theme_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        featuredPresets.forEach { preset ->
            val selected = preset == currentPreset
            val label = when (preset) {
                HudThemePreset.COSMIC_DEFAULT -> "CYAN"
                HudThemePreset.STARK_GOLD -> "GOLD"
                HudThemePreset.DEEP_OBSIDIAN -> "OBSIDIAN"
                else -> preset.shortLabel
            }
            val pillScale by animateFloatAsState(
                targetValue = if (selected) 1.03f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "quick_holo_scale_${preset.id}"
            )
            val pillBg by animateColorAsState(
                targetValue = if (selected) preset.primaryColor.copy(alpha = 0.22f) else Color.Transparent,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "quick_holo_bg_${preset.id}"
            )
            val borderCol by animateColorAsState(
                targetValue = if (selected) preset.primaryColor else Color.Transparent,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "quick_holo_border_${preset.id}"
            )
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillBg)
                    .border(1.dp, borderCol, RoundedCornerShape(999.dp))
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("quick_holo_theme_${preset.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .background(
                            if (preset == HudThemePreset.DEEP_OBSIDIAN) Color(0xFF0B0F17) else preset.primaryColor,
                            CircleShape
                        )
                        .border(
                            1.dp,
                            if (preset == HudThemePreset.DEEP_OBSIDIAN) preset.primaryColor else preset.bgColor.copy(alpha = 0.6f),
                            CircleShape
                        )
                )
                Text(
                    text = label,
                    color = if (selected) tokens.textPrimary else tokens.textMuted,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun CosmicHudThemeAndLayoutBar(
    currentPreset: HudThemePreset,
    currentLayout: DashboardLayoutMode,
    currentCoreMode: CoreVisualMode,
    onSelectPreset: (HudThemePreset) -> Unit,
    onSelectLayout: (DashboardLayoutMode) -> Unit,
    onSelectCoreMode: (CoreVisualMode) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.glassBg.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HudThemePreset.entries.forEach { preset ->
                val selected = preset == currentPreset
                val springScale by animateFloatAsState(
                    targetValue = if (selected) 1.05f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "hud_preset_scale_${preset.id}"
                )
                val animatedPillBg by animateColorAsState(
                    targetValue = if (selected) tokens.accent.copy(alpha = 0.24f) else tokens.surfaceBg,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "hud_preset_bg_${preset.id}"
                )
                val animatedBorderColor by animateColorAsState(
                    targetValue = if (selected) tokens.accentBright else tokens.glassBorder,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "hud_preset_border_${preset.id}"
                )
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = springScale
                            scaleY = springScale
                        }
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(animatedPillBg)
                        .border(
                            1.dp,
                            animatedBorderColor,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("hud_theme_${preset.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(preset.primaryColor, CircleShape)
                            .border(1.dp, preset.bgColor, CircleShape)
                    )
                    Text(
                        text = preset.shortLabel,
                        color = if (selected) tokens.accentBright else tokens.textMuted,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DashboardLayoutMode.entries.forEach { mode ->
                val selected = mode == currentLayout
                val layoutScale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "layout_scale_${mode.key}"
                )
                val animatedBg by animateColorAsState(
                    targetValue = if (selected) tokens.accent.copy(alpha = 0.2f) else Color.Transparent,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "layout_bg_${mode.key}"
                )
                val animatedBorder by animateColorAsState(
                    targetValue = if (selected) tokens.accent else tokens.glassBorder,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "layout_border_${mode.key}"
                )
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = layoutScale
                            scaleY = layoutScale
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(animatedBg)
                        .border(1.dp, animatedBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectLayout(mode) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                        .testTag("layout_mode_${mode.key.lowercase()}")
                ) {
                    Text(
                        text = mode.key,
                        color = if (selected) tokens.accentBright else tokens.textMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            CoreVisualMode.entries.forEach { core ->
                val selected = core == currentCoreMode
                val coreScale by animateFloatAsState(
                    targetValue = if (selected) 1.04f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "core_visual_scale_${core.key}"
                )
                val animatedCoreBg by animateColorAsState(
                    targetValue = if (selected) QuantumGold.copy(alpha = 0.18f) else Color.Transparent,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "core_visual_bg_${core.key}"
                )
                val animatedCoreBorder by animateColorAsState(
                    targetValue = if (selected) QuantumGold else tokens.glassBorder,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "core_visual_border_${core.key}"
                )
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = coreScale
                            scaleY = coreScale
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(animatedCoreBg)
                        .border(1.dp, animatedCoreBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectCoreMode(core) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                        .testTag("core_visual_${core.key}")
                ) {
                    Text(
                        text = core.label,
                        color = if (selected) QuantumGold else tokens.textMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
fun HologramSphere3DCanvas(
    sharedAiState: SharedAiState,
    audioPulse: Float,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    onCoreTap: () -> Unit = {}
) {
    val tokens = LocalJarvisTokens.current
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0.28f) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val stateColor = when (sharedAiState) {
        SharedAiState.LISTENING -> tokens.onlineGreen
        SharedAiState.THINKING -> QuantumGold
        SharedAiState.SPEAKING -> tokens.violetAccent
        SharedAiState.OFFLINE -> AlertCrimson
        SharedAiState.IDLE -> tokens.accent
    }

    val speedDuration = when {
        reducedMotion -> 60000
        sharedAiState == SharedAiState.THINKING -> 5500
        sharedAiState == SharedAiState.SPEAKING -> 7000
        sharedAiState == SharedAiState.LISTENING -> 8500
        else -> 14000
    }

    val infinite = rememberInfiniteTransition(label = "hologram_3d_sphere")
    val rawAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(speedDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sphere_spin"
    )
    val rawPulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sphere_pulse"
    )
    val autoAngle = if (reducedMotion) 0f else rawAngle
    val pulseScale = if (reducedMotion) 1f else rawPulse

    val timeStr = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateStr = remember(nowMillis) {
        SimpleDateFormat("EEE • dd MMM", Locale.getDefault()).format(Date(nowMillis)).uppercase()
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragYaw += dragAmount.x * 0.008f
                    dragPitch = (dragPitch + dragAmount.y * 0.006f).coerceIn(-1.1f, 1.1f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onCoreTap() })
            }
            .testTag("hologram_3d_sphere"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = (minOf(size.width, size.height) * 0.39f) *
                (pulseScale + (audioPulse.coerceIn(0f, 1f) * 0.08f))

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        stateColor.copy(alpha = 0.24f),
                        tokens.electricBlue.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radius * 1.48f
                )
            )

            drawCircle(
                color = stateColor.copy(alpha = 0.35f),
                radius = radius * 1.16f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f)
            )
            drawArc(
                color = stateColor.copy(alpha = 0.85f),
                startAngle = Math.toDegrees(autoAngle.toDouble()).toFloat(),
                sweepAngle = 78f,
                useCenter = false,
                topLeft = Offset(cx - radius * 1.22f, cy - radius * 1.22f),
                size = Size(radius * 2.44f, radius * 2.44f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )

            val yaw = autoAngle + dragYaw
            val cosY = cos(yaw)
            val sinY = sin(yaw)
            val cosP = cos(dragPitch)
            val sinP = sin(dragPitch)
            val camDist = radius * 3.1f

            fun project(x: Float, y: Float, z: Float): Pair<Offset, Float> {
                val x1 = x * cosY - z * sinY
                val z1 = x * sinY + z * cosY
                val y2 = y * cosP - z1 * sinP
                val z2 = y * sinP + z1 * cosP
                val depthScale = camDist / (camDist - z2)
                return Offset(cx + x1 * depthScale, cy + y2 * depthScale) to z2
            }

            val latSteps = listOf(-0.68f, -0.35f, 0f, 0.35f, 0.68f)
            latSteps.forEach { latFrac ->
                val phi = latFrac * (PI.toFloat() / 2f)
                val ringR = radius * cos(phi)
                val ringY = radius * sin(phi)
                val segs = 28
                var prev: Pair<Offset, Float>? = null
                for (i in 0..segs) {
                    val theta = (i.toFloat() / segs) * 2f * PI.toFloat()
                    val curr = project(ringR * cos(theta), ringY, ringR * sin(theta))
                    prev?.let { p ->
                        val frontAlpha = if ((p.second + curr.second) * 0.5f > 0f) 0.58f else 0.16f
                        drawLine(
                            color = stateColor.copy(alpha = frontAlpha),
                            start = p.first,
                            end = curr.first,
                            strokeWidth = if (frontAlpha > 0.4f) 1.5f else 0.9f
                        )
                    }
                    prev = curr
                }
            }

            val meridians = 8
            for (m in 0 until meridians) {
                val theta = (m.toFloat() / meridians) * PI.toFloat()
                val segs = 24
                var prev: Pair<Offset, Float>? = null
                for (i in 0..segs) {
                    val phi = (i.toFloat() / segs) * 2f * PI.toFloat()
                    val x = radius * cos(phi) * cos(theta)
                    val y = radius * sin(phi)
                    val z = radius * cos(phi) * sin(theta)
                    val curr = project(x, y, z)
                    prev?.let { p ->
                        val frontAlpha = if ((p.second + curr.second) * 0.5f > 0f) 0.52f else 0.14f
                        drawLine(
                            color = tokens.electricBlue.copy(alpha = frontAlpha),
                            start = p.first,
                            end = curr.first,
                            strokeWidth = if (frontAlpha > 0.4f) 1.4f else 0.8f
                        )
                    }
                    if (i % 4 == 0 && curr.second > 0f) {
                        drawCircle(
                            color = stateColor.copy(alpha = 0.88f),
                            radius = 2.6f,
                            center = curr.first
                        )
                    }
                    prev = curr
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timeStr,
                color = tokens.textPrimary,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = com.example.ui.theme.OrbitronFontFamily
            )
            Text(
                text = dateStr,
                color = stateColor,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily
            )
            Text(
                text = "HOLO • ${sharedAiState.name}",
                color = tokens.textMuted,
                fontSize = 8.5.sp,
                fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily
            )
        }
    }
}

@Composable
fun AmReactor12SectorCanvas(
    sharedAiState: SharedAiState,
    audioPulse: Float,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    hasError: Boolean = false,
    onSectorSelected: (ScreenDestination, String) -> Unit,
    onCoreTap: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val stateColor = when {
        hasError || sharedAiState == SharedAiState.OFFLINE -> AlertCrimson
        sharedAiState == SharedAiState.LISTENING -> tokens.onlineGreen
        sharedAiState == SharedAiState.THINKING -> QuantumGold
        sharedAiState == SharedAiState.SPEAKING -> tokens.violetAccent
        else -> tokens.accent
    }
    val secondaryArcColor = when {
        hasError || sharedAiState == SharedAiState.OFFLINE -> AlertCrimson.copy(alpha = 0.65f)
        sharedAiState == SharedAiState.SPEAKING -> tokens.violetAccent
        else -> tokens.electricBlue
    }

    val cycleDuration = when {
        reducedMotion -> 60000
        sharedAiState == SharedAiState.THINKING -> 7500
        sharedAiState == SharedAiState.SPEAKING -> 9000
        sharedAiState == SharedAiState.LISTENING -> 11000
        sharedAiState == SharedAiState.OFFLINE -> 28000
        else -> 16000
    }

    val infinite = rememberInfiniteTransition(label = "arc_reactor")
    val rawRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(cycleDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reactor_rot"
    )
    val rawBreathe by infinite.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reactor_breathe"
    )
    val ringRotation = if (reducedMotion) 0f else rawRotation
    val breathePulse = if (reducedMotion) 1f else rawBreathe

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = offset.x - cx
                    val dy = offset.y - cy
                    val dist = hypot(dx, dy)
                    val maxR = minOf(size.width, size.height) * 0.46f
                    if (dist <= maxR * 0.38f) {
                        onCoreTap()
                    } else if (dist <= maxR * 1.12f) {
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        if (deg < 0f) deg += 360f
                        val idx = ((deg / 30f).toInt()).coerceIn(0, REACTOR_SECTORS.lastIndex)
                        val (label, dest) = REACTOR_SECTORS[idx]
                        onSectorSelected(dest, label)
                    }
                }
            }
            .testTag("arc_reactor_12_sector"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val pulseBoost = 1f + (audioPulse.coerceIn(0f, 1f) * 0.07f)
            val baseR = minOf(size.width, size.height) * 0.42f * breathePulse * pulseBoost
            val outerTickR = baseR * 1.08f
            val collimatorR = baseR * 0.91f
            val hexR = baseR * 0.68f
            val coreR = baseR * 0.42f
            val pivot = Offset(cx, cy)

            // Holographic radial atmosphere glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        stateColor.copy(alpha = if (sharedAiState == SharedAiState.OFFLINE) 0.16f else 0.30f),
                        secondaryArcColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = pivot,
                    radius = outerTickR * 1.38f
                )
            )

            // LAYER 1: Outer perimeter ring + 60 radial measurement ticks + orbital nodes
            drawCircle(
                color = stateColor.copy(alpha = 0.42f),
                radius = outerTickR,
                center = pivot,
                style = Stroke(width = 1.6f)
            )
            for (t in 0 until 60) {
                val isMajor = t % 5 == 0
                val deg = t * 6f + (ringRotation * 0.08f)
                val rad = Math.toRadians(deg.toDouble())
                val innerTick = outerTickR - if (isMajor) 10f else 5f
                drawLine(
                    color = if (isMajor) tokens.accentBright.copy(alpha = 0.80f) else stateColor.copy(alpha = 0.34f),
                    start = Offset(
                        cx + innerTick * cos(rad).toFloat(),
                        cy + innerTick * sin(rad).toFloat()
                    ),
                    end = Offset(
                        cx + outerTickR * cos(rad).toFloat(),
                        cy + outerTickR * sin(rad).toFloat()
                    ),
                    strokeWidth = if (isMajor) 2.2f else 1.1f,
                    cap = StrokeCap.Round
                )
            }
            // Outer sweeping scanner arc + moving perimeter energy nodes
            drawArc(
                color = tokens.accentBright.copy(alpha = 0.88f),
                startAngle = ringRotation * 1.2f,
                sweepAngle = 54f,
                useCenter = false,
                topLeft = Offset(cx - outerTickR * 1.04f, cy - outerTickR * 1.04f),
                size = Size(outerTickR * 2.08f, outerTickR * 2.08f),
                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
            )
            for (p in 0 until 4) {
                val angleRad = Math.toRadians((ringRotation * 1.15f + p * 90f).toDouble())
                val orbitR = outerTickR * 1.04f
                val px = cx + orbitR * cos(angleRad).toFloat()
                val py = cy + orbitR * sin(angleRad).toFloat()
                drawCircle(
                    color = stateColor.copy(alpha = 0.32f),
                    radius = 7f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = if (p % 2 == 0) tokens.accentBright else Color.White,
                    radius = if (p % 2 == 0) 3.4f else 2.4f,
                    center = Offset(px, py)
                )
            }

            // LAYER 2: Segmented circular rings, counter-rotating energy arcs & nodes
            for (i in 0 until 12) {
                val startAngle = i * 30f + 3.5f + (ringRotation * 0.22f)
                drawArc(
                    color = if (i % 2 == 0) stateColor.copy(alpha = 0.78f) else secondaryArcColor.copy(alpha = 0.42f),
                    startAngle = startAngle,
                    sweepAngle = 21f,
                    useCenter = false,
                    topLeft = Offset(cx - collimatorR, cy - collimatorR),
                    size = Size(collimatorR * 2f, collimatorR * 2f),
                    style = Stroke(width = 9f, cap = StrokeCap.Butt)
                )
            }
            drawArc(
                color = stateColor.copy(alpha = 0.86f),
                startAngle = -ringRotation,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = Offset(cx - collimatorR * 0.86f, cy - collimatorR * 0.86f),
                size = Size(collimatorR * 1.72f, collimatorR * 1.72f),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryArcColor.copy(alpha = 0.72f),
                startAngle = -ringRotation + 180f,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = Offset(cx - collimatorR * 0.86f, cy - collimatorR * 0.86f),
                size = Size(collimatorR * 1.72f, collimatorR * 1.72f),
                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
            )

            // LAYER 3: Rotating geometric hexagonal structure + scanning effects
            val hexPath = androidx.compose.ui.graphics.Path()
            val innerHexPath = androidx.compose.ui.graphics.Path()
            val hexAngleOffset = Math.toRadians((ringRotation * 0.35f).toDouble())
            val innerHexAngleOffset = Math.toRadians((-ringRotation * 0.45f + 30f).toDouble())
            for (k in 0 until 6) {
                val a1 = hexAngleOffset + k * (PI / 3.0)
                val hx1 = cx + hexR * cos(a1).toFloat()
                val hy1 = cy + hexR * sin(a1).toFloat()
                if (k == 0) hexPath.moveTo(hx1, hy1) else hexPath.lineTo(hx1, hy1)

                // Radial strut linking hex vertex toward core ring
                val sx = cx + (coreR * 1.18f) * cos(a1).toFloat()
                val sy = cy + (coreR * 1.18f) * sin(a1).toFloat()
                drawLine(
                    color = stateColor.copy(alpha = 0.34f),
                    start = Offset(sx, sy),
                    end = Offset(hx1, hy1),
                    strokeWidth = 1.2f
                )
                drawCircle(
                    color = tokens.accentBright.copy(alpha = 0.85f),
                    radius = 2.8f,
                    center = Offset(hx1, hy1)
                )

                val a2 = innerHexAngleOffset + k * (PI / 3.0)
                val hx2 = cx + (hexR * 0.82f) * cos(a2).toFloat()
                val hy2 = cy + (hexR * 0.82f) * sin(a2).toFloat()
                if (k == 0) innerHexPath.moveTo(hx2, hy2) else innerHexPath.lineTo(hx2, hy2)
            }
            hexPath.close()
            innerHexPath.close()
            drawPath(
                path = hexPath,
                color = tokens.accentBright.copy(alpha = 0.62f),
                style = Stroke(width = 1.8f)
            )
            drawPath(
                path = innerHexPath,
                color = secondaryArcColor.copy(alpha = 0.42f),
                style = Stroke(width = 1.2f)
            )

            // Holographic sweep scanner sector
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        stateColor.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = pivot
                ),
                startAngle = ringRotation * 1.4f,
                sweepAngle = 70f,
                useCenter = true,
                topLeft = Offset(cx - hexR, cy - hexR),
                size = Size(hexR * 2f, hexR * 2f)
            )

            // LAYER 4: Inner dark core disc + glowing cyan rim + inner spinning arc
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tokens.surfaceBg,
                        tokens.screenBg
                    ),
                    center = pivot,
                    radius = coreR
                ),
                radius = coreR,
                center = pivot
            )
            drawCircle(
                color = stateColor.copy(alpha = 0.82f),
                radius = coreR,
                center = pivot,
                style = Stroke(width = 2.4f)
            )
            drawArc(
                color = tokens.accentBright,
                startAngle = -ringRotation * 1.8f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(cx - coreR * 1.16f, cy - coreR * 1.16f),
                size = Size(coreR * 2.32f, coreR * 2.32f),
                style = Stroke(width = 3.0f, cap = StrokeCap.Round)
            )
        }

        // Stacked glowing AM / AI lettering in core disc
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "AM",
                color = tokens.textPrimary,
                fontFamily = com.example.ui.theme.OrbitronFontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.5.sp,
                lineHeight = 19.sp
            )
            Text(
                text = "AI",
                color = stateColor,
                fontFamily = com.example.ui.theme.OrbitronFontFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp,
                lineHeight = 18.sp
            )
        }
    }
}
