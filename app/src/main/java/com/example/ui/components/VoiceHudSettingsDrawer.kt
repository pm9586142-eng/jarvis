package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.JarvisUserPreferences
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.MetallicSilver
import com.example.ui.theme.MetallicSilverMuted
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassBorder
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import com.example.voice.JarvisVoiceManager
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Right-edge slide-over settings drawer for the Voice Intelligence HUD.
 * Highlights a live segmented voice sensitivity meter paired with the gain slider
 * plus core voice tuning controls (mode, volume, rate, pitch).
 */
@Composable
fun VoiceHudSettingsDrawer(
    visible: Boolean,
    prefs: JarvisUserPreferences,
    audioRms: Float,
    isListening: Boolean,
    onDismiss: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onVoiceModeChange: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onVisualizerSensitivityChange: (Float) -> Unit = {}
) {
    BackHandler(enabled = visible) { onDismiss() }

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim backdrop
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("voice_hud_settings_scrim")
            )
        }

        // Slide-over drawer panel
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 290.dp, max = 340.dp)
                    .fillMaxWidth(0.86f)
                    .background(ObsidianBlack.copy(alpha = 0.97f))
                    .border(1.dp, ObsidianGlassBorder)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("voice_hud_settings_drawer")
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IceBlue.copy(alpha = 0.16f))
                                .border(1.dp, IceBlue.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = IceBlueBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.voice_hud_settings_title),
                                color = MetallicSilver,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = stringResource(R.string.voice_hud_settings_subtitle),
                                color = MetallicSilverMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("voice_hud_settings_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.voice_hud_settings_close),
                            tint = MetallicSilverMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = ObsidianGlassBorder
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Featured Voice Sensitivity Meter + Slider + Live Waveform Card
                    VoiceSensitivityMeterCard(
                        sensitivity = prefs.voiceSensitivity,
                        visualizerSensitivity = prefs.visualizerSensitivity,
                        audioRms = audioRms,
                        isListening = isListening,
                        reducedMotion = prefs.reducedMotion || prefs.powerSaving,
                        onSensitivityChange = onSensitivityChange
                    )

                    // Audio Visualizer Sensitivity Calibration Card
                    AudioVisualizerSettingsCard(
                        calibration = prefs.visualizerSensitivity,
                        audioRms = audioRms,
                        isListening = isListening,
                        onCalibrationChange = onVisualizerSensitivityChange
                    )

                    // Voice Mode Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianGlass)
                            .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = stringResource(R.string.voice_hud_voice_mode_label),
                                color = MetallicSilver,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.voice_hud_voice_mode_subtitle),
                                color = MetallicSilverMuted,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Switch(
                            checked = prefs.voiceModeEnabled,
                            onCheckedChange = onVoiceModeChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBlack,
                                checkedTrackColor = SentinelEmerald,
                                uncheckedBorderColor = ObsidianGlassBorder
                            ),
                            modifier = Modifier.testTag("voice_hud_mode_switch")
                        )
                    }

                    // Output Tuning Card (Volume, Rate, Pitch)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianGlass)
                            .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceDrawerSliderRow(
                            label = stringResource(R.string.voice_hud_volume_label),
                            valueText = "${(prefs.voiceVolume * 100).roundToInt()}%",
                            value = prefs.voiceVolume,
                            valueRange = 0f..1f,
                            onValueChange = onVolumeChange,
                            tag = "voice_hud_volume_slider"
                        )
                        VoiceDrawerSliderRow(
                            label = stringResource(R.string.voice_hud_rate_label),
                            valueText = "${formatTwoDecimals(prefs.speechRate)}x",
                            value = prefs.speechRate,
                            valueRange = 0.5f..2.0f,
                            onValueChange = onSpeechRateChange,
                            tag = "voice_hud_rate_slider"
                        )
                        VoiceDrawerSliderRow(
                            label = stringResource(R.string.voice_hud_pitch_label),
                            valueText = "${formatTwoDecimals(prefs.speechPitch)}x",
                            value = prefs.speechPitch,
                            valueRange = 0.5f..2.0f,
                            onValueChange = onSpeechPitchChange,
                            tag = "voice_hud_pitch_slider"
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun VoiceSensitivityMeterCard(
    sensitivity: Float,
    visualizerSensitivity: Float,
    audioRms: Float,
    isListening: Boolean,
    reducedMotion: Boolean,
    onSensitivityChange: (Float) -> Unit
) {
    val minSens = JarvisVoiceManager.MIN_VOICE_SENSITIVITY
    val maxSens = JarvisVoiceManager.MAX_VOICE_SENSITIVITY
    val clampedSens = sensitivity.coerceIn(minSens, maxSens)
    val clampedRms = if (isListening) audioRms.coerceIn(0f, 1f) else 0f
    val meterPercent = (clampedRms * 100).roundToInt()

    val tierLabel = when {
        clampedSens < 0.85f -> stringResource(R.string.voice_hud_sensitivity_low)
        clampedSens > 1.25f -> stringResource(R.string.voice_hud_sensitivity_high)
        else -> stringResource(R.string.voice_hud_sensitivity_balanced)
    }
    val tierColor = when {
        clampedSens < 0.85f -> IceBlueBright
        clampedSens > 1.25f -> QuantumGold
        else -> SentinelEmerald
    }
    val meterDesc = stringResource(R.string.voice_hud_sensitivity_meter_desc)
    val isModified = kotlin.math.abs(clampedSens - JarvisVoiceManager.DEFAULT_VOICE_SENSITIVITY) > 0.02f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianGlass)
            .border(1.dp, IceBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("voice_hud_sensitivity_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Label + gain badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = IceBlueBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.voice_hud_sensitivity_label),
                    color = MetallicSilver,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tierColor.copy(alpha = 0.16f))
                    .border(1.dp, tierColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("voice_hud_sensitivity_badge")
            ) {
                Text(
                    text = "${formatTwoDecimals(clampedSens)}x • $tierLabel",
                    color = tierColor,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Live Segmented Sensitivity Meter with Gain Marker
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBlack.copy(alpha = 0.85f))
                .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .semantics { contentDescription = "$meterDesc, $meterPercent%" }
                .testTag("voice_hud_sensitivity_meter")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val segmentCount = 18
                val gapPx = 4.dp.toPx()
                val segWidth = ((size.width - gapPx * (segmentCount - 1)) / segmentCount).coerceAtLeast(2f)
                val litCount = if (clampedRms <= 0f) 0 else (clampedRms * segmentCount).roundToInt().coerceIn(1, segmentCount)

                for (i in 0 until segmentCount) {
                    val x = i * (segWidth + gapPx)
                    val fraction = (i + 1).toFloat() / segmentCount
                    val activeColor = when {
                        fraction <= 0.45f -> IceBlueBright
                        fraction <= 0.72f -> SentinelEmerald
                        fraction <= 0.88f -> QuantumGold
                        else -> AlertCrimson
                    }
                    val barColor = if (i < litCount) activeColor else ObsidianGlassBorder.copy(alpha = 0.55f)
                    val heightScale = 0.58f + 0.42f * fraction
                    val barHeight = size.height * heightScale
                    val topY = (size.height - barHeight) / 2f
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, topY),
                        size = Size(segWidth, barHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }

                // Vertical marker reflecting current slider gain position
                val gainRatio = ((clampedSens - minSens) / (maxSens - minSens)).coerceIn(0f, 1f)
                val markerX = gainRatio * size.width
                drawLine(
                    color = tierColor.copy(alpha = 0.95f),
                    start = Offset(markerX, -2.dp.toPx()),
                    end = Offset(markerX, size.height + 2.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Honest live level readout + hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isListening) {
                    stringResource(R.string.voice_hud_sensitivity_hint_live)
                } else {
                    stringResource(R.string.voice_hud_sensitivity_hint_idle)
                },
                color = if (isListening) SentinelEmerald else MetallicSilverMuted,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                text = "$meterPercent%",
                color = if (isListening) SentinelEmerald else MetallicSilverMuted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("voice_hud_sensitivity_meter_pct")
            )
        }

        // Sensitivity Slider
        Slider(
            value = clampedSens,
            onValueChange = onSensitivityChange,
            valueRange = minSens..maxSens,
            colors = SliderDefaults.colors(
                thumbColor = IceBlueBright,
                activeTrackColor = IceBlue,
                inactiveTrackColor = ObsidianGlassBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("voice_hud_sensitivity_slider")
        )

        // Min / Default / Max scale labels + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.voice_hud_sensitivity_min_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(R.string.voice_hud_sensitivity_default_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(R.string.voice_hud_sensitivity_max_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Real-time scrolling audio waveform directly beneath the sensitivity slider
        LiveSensitivityWaveform(
            audioRms = calibrateVisualizerLevel(clampedRms, visualizerSensitivity),
            isListening = isListening,
            accentColor = tierColor,
            reducedMotion = reducedMotion
        )

        if (isModified) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                TextButton(
                    onClick = { onSensitivityChange(JarvisVoiceManager.DEFAULT_VOICE_SENSITIVITY) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("voice_hud_sensitivity_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = IceBlueBright,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.voice_hud_sensitivity_reset),
                        color = IceBlueBright,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioVisualizerSettingsCard(
    calibration: Float,
    audioRms: Float,
    isListening: Boolean,
    onCalibrationChange: (Float) -> Unit
) {
    val minCal = MIN_VISUALIZER_SENSITIVITY
    val maxCal = MAX_VISUALIZER_SENSITIVITY
    val clampedCal = if (calibration.isFinite()) calibration.coerceIn(minCal, maxCal) else DEFAULT_VISUALIZER_SENSITIVITY
    val rawActiveRms = if (isListening) audioRms.coerceIn(0f, 1f) else 0f
    val calibratedLevel = calibrateVisualizerLevel(rawActiveRms, clampedCal)
    val calibratedPercent = (calibratedLevel * 100f).roundToInt()

    val tierLabel = when {
        clampedCal < 0.85f -> stringResource(R.string.voice_hud_visualizer_tier_subtle)
        clampedCal > 1.35f -> stringResource(R.string.voice_hud_visualizer_tier_vivid)
        else -> stringResource(R.string.voice_hud_visualizer_tier_balanced)
    }
    val tierColor = when {
        clampedCal < 0.85f -> IceBlueBright
        clampedCal > 1.35f -> QuantumGold
        else -> SentinelEmerald
    }
    val isModified = abs(clampedCal - DEFAULT_VISUALIZER_SENSITIVITY) > 0.02f
    val meterDesc = stringResource(R.string.voice_hud_visualizer_meter_desc)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianGlass)
            .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("voice_hud_visualizer_settings_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row with title + tier badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = tierColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.voice_hud_visualizer_title),
                    color = MetallicSilver,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tierColor.copy(alpha = 0.16f))
                    .border(1.dp, tierColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("voice_hud_visualizer_badge")
            ) {
                Text(
                    text = "${formatTwoDecimals(clampedCal)}x • $tierLabel",
                    color = tierColor,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Calibration label + calibrated response percentage
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.voice_hud_visualizer_calibration_label),
                color = MetallicSilver,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$calibratedPercent%",
                color = if (isListening) tierColor else MetallicSilverMuted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("voice_hud_visualizer_response_pct")
            )
        }

        // Live calibrated visualizer response bar with 1.0x nominal tick mark
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(ObsidianBlack.copy(alpha = 0.85f))
                .border(1.dp, ObsidianGlassBorder, RoundedCornerShape(999.dp))
                .semantics { contentDescription = "$meterDesc, $calibratedPercent%" }
                .testTag("voice_hud_visualizer_response_bar")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (calibratedLevel > 0.005f) {
                    val fillWidth = (size.width * calibratedLevel).coerceIn(4f, size.width)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(IceBlueBright, tierColor)
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
                // Marker showing the unscaled raw RMS input level when active
                if (rawActiveRms > 0.01f) {
                    val rawX = (rawActiveRms * size.width).coerceIn(2f, size.width - 2f)
                    drawLine(
                        color = MetallicSilver.copy(alpha = 0.85f),
                        start = Offset(rawX, 0f),
                        end = Offset(rawX, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }

        Slider(
            value = clampedCal,
            onValueChange = onCalibrationChange,
            valueRange = minCal..maxCal,
            colors = SliderDefaults.colors(
                thumbColor = tierColor,
                activeTrackColor = tierColor,
                inactiveTrackColor = ObsidianGlassBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("voice_hud_visualizer_sensitivity_slider")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.voice_hud_visualizer_min_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(R.string.voice_hud_visualizer_default_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = stringResource(R.string.voice_hud_visualizer_max_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = if (isListening) {
                stringResource(R.string.voice_hud_visualizer_hint_live) + " • " +
                    stringResource(R.string.voice_hud_visualizer_calibration_desc)
            } else {
                stringResource(R.string.voice_hud_visualizer_hint_idle) + " • " +
                    stringResource(R.string.voice_hud_visualizer_calibration_desc)
            },
            color = MetallicSilverMuted,
            fontSize = 10.sp,
            lineHeight = 14.sp
        )

        if (isModified) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                TextButton(
                    onClick = { onCalibrationChange(DEFAULT_VISUALIZER_SENSITIVITY) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("voice_hud_visualizer_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = IceBlueBright,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.voice_hud_sensitivity_reset),
                        color = IceBlueBright,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceDrawerSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MetallicSilver,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                color = IceBlueBright,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = IceBlueBright,
                activeTrackColor = IceBlue,
                inactiveTrackColor = ObsidianGlassBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(tag)
        )
    }
}

private const val WAVEFORM_SAMPLE_COUNT = 32

@Composable
private fun LiveSensitivityWaveform(
    audioRms: Float,
    isListening: Boolean,
    accentColor: Color,
    reducedMotion: Boolean
) {
    val latestRms by rememberUpdatedState(audioRms)
    val smoothLiveRms by animateFloatAsState(
        targetValue = if (isListening) audioRms.coerceIn(0f, 1f) else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = 420f)
        },
        label = "waveform_live_rms"
    )
    val samples = remember {
        mutableStateListOf<Float>().apply {
            repeat(WAVEFORM_SAMPLE_COUNT) { add(0f) }
        }
    }
    val peaks = remember {
        mutableStateListOf<Float>().apply {
            repeat(WAVEFORM_SAMPLE_COUNT) { add(0f) }
        }
    }

    LaunchedEffect(isListening, reducedMotion) {
        val peakDecay = if (reducedMotion) 0.06f else 0.032f
        if (isListening) {
            // Shift live mic sample and peak envelope in lockstep while listening
            while (true) {
                val updated = appendWaveformSample(samples.toList(), latestRms, WAVEFORM_SAMPLE_COUNT)
                val shiftedPeaks = appendWaveformSample(peaks.toList(), 0f, WAVEFORM_SAMPLE_COUNT)
                val updatedPeaks = updateWaveformPeaks(shiftedPeaks, updated, decayPerTick = peakDecay)
                for (i in updated.indices) {
                    if (i < samples.size) samples[i] = updated[i] else samples.add(updated[i])
                    if (i < peaks.size) peaks[i] = updatedPeaks[i] else peaks.add(updatedPeaks[i])
                }
                delay(if (reducedMotion) 140L else 60L)
            }
        } else {
            // Gracefully decay bars and peak caps back to honest flat baseline when idle
            if (samples.any { it > 0.01f } || peaks.any { it > 0.01f }) {
                while (samples.any { it > 0.01f } || peaks.any { it > 0.01f }) {
                    val decayed = appendWaveformSample(samples.toList(), 0f, WAVEFORM_SAMPLE_COUNT)
                    val shiftedPeaks = appendWaveformSample(peaks.toList(), 0f, WAVEFORM_SAMPLE_COUNT)
                    val decayedPeaks = updateWaveformPeaks(shiftedPeaks, decayed, decayPerTick = 0.055f)
                    for (i in decayed.indices) {
                        if (i < samples.size) samples[i] = decayed[i] else samples.add(decayed[i])
                        if (i < peaks.size) peaks[i] = decayedPeaks[i] else peaks.add(decayedPeaks[i])
                    }
                    delay(45L)
                }
                for (i in samples.indices) samples[i] = 0f
                for (i in peaks.indices) peaks[i] = 0f
            }
        }
    }

    val phase = if (isListening && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "drawer_waveform_phase")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831855f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "drawer_waveform_offset"
        )
        animated
    } else {
        0f
    }

    val statusText = if (isListening) {
        stringResource(R.string.voice_hud_waveform_listening)
    } else {
        stringResource(R.string.voice_hud_waveform_standby)
    }
    val waveformDesc = stringResource(R.string.voice_hud_waveform_desc)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBlack.copy(alpha = 0.88f))
            .border(
                1.dp,
                if (isListening) accentColor.copy(alpha = 0.55f) else ObsidianGlassBorder,
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = "$waveformDesc ($statusText)" }
            .testTag("voice_hud_sensitivity_waveform"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.voice_hud_waveform_label),
                color = MetallicSilverMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isListening) SentinelEmerald else MetallicSilverMuted.copy(alpha = 0.5f))
                )
                Text(
                    text = statusText,
                    color = if (isListening) SentinelEmerald else MetallicSilverMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("voice_hud_waveform_status")
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            val midY = size.height / 2f
            val count = samples.size.coerceAtLeast(1)
            val stepX = size.width / count
            val barWidth = (stepX * 0.52f).coerceAtLeast(2.dp.toPx())
            val capHeight = 2.dp.toPx()
            val capGap = 1.5.dp.toPx()

            // Subtle horizontal center baseline
            drawLine(
                color = ObsidianGlassBorder.copy(alpha = 0.8f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx()
            )

            val upperPeakPoints = ArrayList<Offset>(count)
            val lowerPeakPoints = ArrayList<Offset>(count)
            var hasActiveSignal = false

            for (i in 0 until count) {
                val rawSample = if (i == count - 1 && isListening) {
                    maxOf(samples[i], smoothLiveRms).coerceIn(0f, 1f)
                } else {
                    samples[i].coerceIn(0f, 1f)
                }
                val rawPeak = maxOf(peaks.getOrNull(i) ?: 0f, rawSample).coerceIn(0f, 1f)
                if (rawPeak > 0.02f) hasActiveSignal = true

                val xCenter = i * stepX + stepX / 2f
                val waveMod = if (isListening && rawPeak > 0.01f && !reducedMotion) {
                    val norm = i.toFloat() / count
                    0.82f + 0.18f * abs(sin(norm * 7.5f + phase))
                } else {
                    1f
                }

                val amplitudeFraction = computeWaveformBarFraction(rawSample * waveMod)
                val halfBar = (size.height * amplitudeFraction) / 2f
                val barTop = (midY - halfBar).coerceAtLeast(capHeight + 1f)
                val barBottom = (midY + halfBar).coerceAtMost(size.height - capHeight - 1f)

                val peakFraction = computeWaveformBarFraction(rawPeak * waveMod)
                val peakHalfBar = (size.height * peakFraction) / 2f
                val peakTop = (midY - peakHalfBar).coerceIn(capHeight, barTop)
                val peakBottom = (midY + peakHalfBar).coerceIn(barBottom, size.height - capHeight)

                upperPeakPoints.add(Offset(xCenter, peakTop))
                lowerPeakPoints.add(Offset(xCenter, peakBottom))

                val barColor = if (rawSample > 0.01f) {
                    Brush.verticalGradient(
                        colors = listOf(IceBlueBright, accentColor, SentinelEmerald),
                        startY = barTop,
                        endY = barBottom
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianGlassBorder.copy(alpha = 0.65f),
                            ObsidianGlassBorder.copy(alpha = 0.45f)
                        ),
                        startY = barTop,
                        endY = barBottom
                    )
                }

                drawRoundRect(
                    brush = barColor,
                    topLeft = Offset(xCenter - barWidth / 2f, barTop),
                    size = Size(barWidth, (barBottom - barTop).coerceAtLeast(2.dp.toPx())),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // Floating reactive peak-hold caps on active bars
                if (rawPeak > 0.03f) {
                    val capColor = when {
                        rawPeak > 0.85f -> AlertCrimson
                        rawPeak > 0.65f -> QuantumGold
                        else -> IceBlueBright
                    }
                    val upperCapY = (minOf(peakTop, barTop - capGap)).coerceIn(0f, midY - capHeight)
                    val lowerCapY = (maxOf(peakBottom, barBottom + capGap) - capHeight)
                        .coerceIn(midY, size.height - capHeight)
                    if (rawPeak > 0.65f && !reducedMotion) {
                        drawRoundRect(
                            color = capColor.copy(alpha = 0.28f),
                            topLeft = Offset(xCenter - barWidth * 0.7f, upperCapY - 1.dp.toPx()),
                            size = Size(barWidth * 1.4f, capHeight + 2.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                        drawRoundRect(
                            color = capColor.copy(alpha = 0.28f),
                            topLeft = Offset(xCenter - barWidth * 0.7f, lowerCapY - 1.dp.toPx()),
                            size = Size(barWidth * 1.4f, capHeight + 2.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                    drawRoundRect(
                        color = capColor.copy(alpha = 0.92f),
                        topLeft = Offset(xCenter - barWidth / 2f, upperCapY),
                        size = Size(barWidth, capHeight),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                    drawRoundRect(
                        color = capColor.copy(alpha = 0.78f),
                        topLeft = Offset(xCenter - barWidth / 2f, lowerCapY),
                        size = Size(barWidth, capHeight),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
            }

            if (isListening || hasActiveSignal) {
                val upperSmoothPath = buildSmoothEnvelopePath(upperPeakPoints)
                val lowerSmoothPath = buildSmoothEnvelopePath(lowerPeakPoints)

                // Soft translucent envelope fill between mirrored peak curves
                if (upperPeakPoints.size >= 2 && lowerPeakPoints.size >= 2) {
                    val fillPath = Path().apply {
                        addPath(upperSmoothPath)
                        for (i in lowerPeakPoints.lastIndex downTo 0) {
                            val pt = lowerPeakPoints[i]
                            if (i == lowerPeakPoints.lastIndex) {
                                lineTo(pt.x, pt.y)
                            } else {
                                val next = lowerPeakPoints[i + 1]
                                val midX = (next.x + pt.x) / 2f
                                val midYPt = (next.y + pt.y) / 2f
                                quadraticTo(next.x, next.y, midX, midYPt)
                            }
                        }
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                IceBlueBright.copy(alpha = 0.14f),
                                accentColor.copy(alpha = 0.03f),
                                accentColor.copy(alpha = 0.12f)
                            )
                        )
                    )
                }

                val stroke = Stroke(
                    width = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                drawPath(path = upperSmoothPath, color = IceBlueBright.copy(alpha = 0.65f), style = stroke)
                drawPath(path = lowerSmoothPath, color = accentColor.copy(alpha = 0.45f), style = stroke)

                // Live crest glow dot at the newest incoming sample edge
                if (isListening && smoothLiveRms > 0.02f && upperPeakPoints.isNotEmpty()) {
                    val crest = upperPeakPoints.last()
                    val crestColor = when {
                        smoothLiveRms > 0.85f -> AlertCrimson
                        smoothLiveRms > 0.65f -> QuantumGold
                        else -> IceBlueBright
                    }
                    if (!reducedMotion) {
                        drawCircle(
                            color = crestColor.copy(alpha = 0.32f),
                            radius = 5.5.dp.toPx(),
                            center = crest
                        )
                    }
                    drawCircle(
                        color = crestColor,
                        radius = 2.4.dp.toPx(),
                        center = crest
                    )
                }
            }
        }
    }
}

internal fun appendWaveformSample(
    current: List<Float>,
    nextSample: Float,
    maxSamples: Int = WAVEFORM_SAMPLE_COUNT
): List<Float> {
    val safeSize = maxSamples.coerceAtLeast(1)
    val clamped = if (nextSample.isFinite()) nextSample.coerceIn(0f, 1f) else 0f
    val padded = if (current.size >= safeSize) {
        current.takeLast(safeSize)
    } else {
        List(safeSize - current.size) { 0f } + current
    }
    return padded.drop(1) + clamped
}

internal fun updateWaveformPeaks(
    currentPeaks: List<Float>,
    samples: List<Float>,
    decayPerTick: Float = 0.045f
): List<Float> {
    val safeDecay = if (decayPerTick.isFinite()) decayPerTick.coerceAtLeast(0f) else 0.045f
    return List(samples.size) { i ->
        val rawSample = samples[i]
        val sample = if (rawSample.isFinite()) rawSample.coerceIn(0f, 1f) else 0f
        val rawPeak = currentPeaks.getOrNull(i) ?: 0f
        val prevPeak = if (rawPeak.isFinite()) rawPeak.coerceIn(0f, 1f) else 0f
        if (sample >= prevPeak) {
            sample
        } else {
            val decayed = (prevPeak - safeDecay).coerceAtLeast(0f)
            maxOf(sample, if (decayed < 0.005f) 0f else decayed)
        }
    }
}

private fun buildSmoothEnvelopePath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) return path
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) / 2f
        val midY = (prev.y + curr.y) / 2f
        path.quadraticTo(prev.x, prev.y, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}

internal fun computeWaveformBarFraction(
    amplitude: Float,
    minFraction: Float = 0.08f
): Float {
    if (!amplitude.isFinite()) return minFraction
    val clamped = amplitude.coerceIn(0f, 1f)
    return (minFraction + clamped * (0.92f - minFraction)).coerceIn(minFraction, 0.96f)
}

private fun formatTwoDecimals(value: Float): String {
    val scaled = (value * 100f).roundToInt() / 100f
    return String.format(java.util.Locale.US, "%.2f", scaled).trimEnd('0').trimEnd('.').let {
        if (it.contains('.')) it else "$it.0"
    }
}
