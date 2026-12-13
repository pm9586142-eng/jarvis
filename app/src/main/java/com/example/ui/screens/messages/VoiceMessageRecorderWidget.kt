package com.example.ui.screens.messages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.messaging.RecordedVoiceDraft

@Composable
fun VoiceMessageRecorderWidget(
    isRecordingVoiceNote: Boolean,
    recordingDurationMs: Long,
    recordingDurationSec: Int,
    recordingAmplitudes: List<Float>,
    recordedVoiceDraft: RecordedVoiceDraft?,
    isPlayingPreview: Boolean,
    previewPositionMs: Long,
    previewDurationMs: Long,
    onCancelRecording: () -> Unit,
    onStopForPreview: () -> Unit,
    onSendImmediateRecording: () -> Unit,
    onTogglePreviewPlayback: () -> Unit,
    onSeekPreview: (Float) -> Unit,
    onDiscardDraft: () -> Unit,
    onReRecord: () -> Unit,
    onSendDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMessagesPalette.current
    val outerShape = RoundedCornerShape(24.dp)
    val borderColor = if (isRecordingVoiceNote) {
        palette.alertCrimson.copy(alpha = 0.72f)
    } else {
        palette.voiceNoteBorder
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .clip(outerShape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(palette.voiceNoteBgStart, palette.voiceNoteBgEnd)
                )
            )
            .border(1.dp, borderColor, outerShape)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("voice_recording_bar")
    ) {
        AnimatedContent(
            targetState = isRecordingVoiceNote,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "voiceRecorderStateTransition"
        ) { recording ->
            if (recording) {
                val effectiveMs = if (recordingDurationMs > 0L) {
                    recordingDurationMs
                } else {
                    recordingDurationSec * 1000L
                }
                LiveVoiceRecordingBarContent(
                    durationMs = effectiveMs,
                    amplitudes = recordingAmplitudes,
                    onCancelRecording = onCancelRecording,
                    onStopForPreview = onStopForPreview,
                    onSendImmediateRecording = onSendImmediateRecording
                )
            } else if (recordedVoiceDraft != null) {
                val totalMs = previewDurationMs.takeIf { it > 0L } ?: recordedVoiceDraft.durationMs
                RecordedVoicePreviewContent(
                    draft = recordedVoiceDraft,
                    isPlaying = isPlayingPreview,
                    positionMs = previewPositionMs,
                    totalMs = totalMs,
                    onTogglePlayback = onTogglePreviewPlayback,
                    onSeekPreview = onSeekPreview,
                    onDiscardDraft = onDiscardDraft,
                    onReRecord = onReRecord,
                    onSendDraft = onSendDraft
                )
            }
        }
    }
}

@Composable
private fun LiveVoiceRecordingBarContent(
    durationMs: Long,
    amplitudes: List<Float>,
    onCancelRecording: () -> Unit,
    onStopForPreview: () -> Unit,
    onSendImmediateRecording: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    val pulseTransition = rememberInfiniteTransition(label = "recPulseTransition")
    val recDotAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "recDotAlpha"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onCancelRecording,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .testTag("voice_record_cancel_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.messages_voice_cancel_desc),
                tint = palette.alertCrimson
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(palette.alertCrimson.copy(alpha = recDotAlpha))
                    .semantics { contentDescription = "Recording active" }
                    .testTag("voice_live_rec_indicator")
            )
            Text(
                text = formatVoiceTimestamp(durationMs),
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("voice_recording_timer")
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        LiveScrollingWaveformCanvas(
            amplitudes = amplitudes,
            startColor = palette.accentVioletBright,
            midColor = palette.emeraldBright,
            tipColor = palette.accentCyanGlow,
            inactiveColor = palette.textMuted.copy(alpha = 0.25f),
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .testTag("voice_live_waveform")
        )

        IconButton(
            onClick = onStopForPreview,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(palette.surfaceAltBg)
                .border(1.dp, palette.accentCyanGlow.copy(alpha = 0.75f), CircleShape)
                .testTag("voice_record_stop_preview_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Stop,
                contentDescription = stringResource(R.string.messages_voice_stop_preview_desc),
                tint = palette.accentCyanGlow
            )
        }

        IconButton(
            onClick = onSendImmediateRecording,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(ctaGradientBrush(palette))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .testTag("send_voice_note_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.messages_voice_send_desc),
                tint = Color.White
            )
        }
    }
}

@Composable
private fun RecordedVoicePreviewContent(
    draft: RecordedVoiceDraft,
    isPlaying: Boolean,
    positionMs: Long,
    totalMs: Long,
    onTogglePlayback: () -> Unit,
    onSeekPreview: (Float) -> Unit,
    onDiscardDraft: () -> Unit,
    onReRecord: () -> Unit,
    onSendDraft: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    val safeTotalMs = totalMs.coerceAtLeast(1L)
    val playFraction = (positionMs.toFloat() / safeTotalMs.toFloat()).coerceIn(0f, 1f)
    val peaks = if (draft.waveformPeaks.isNotEmpty()) {
        draft.waveformPeaks
    } else {
        DEFAULT_WAVEFORM_PEAKS
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_preview_panel"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onTogglePlayback,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ctaGradientBrush(palette))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .testTag("voice_preview_play_pause_btn")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) {
                        stringResource(R.string.messages_voice_pause_preview_desc)
                    } else {
                        stringResource(R.string.messages_voice_play_preview_desc)
                    },
                    tint = Color.White
                )
            }

            InteractivePreviewWaveformCanvas(
                peaks = peaks,
                playProgress = playFraction,
                playedStartColor = palette.accentCyanGlow,
                playedEndColor = palette.emeraldBright,
                unplayedColor = palette.accentVioletBright.copy(alpha = 0.38f),
                playheadColor = Color.White,
                onSeekFraction = onSeekPreview,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .testTag("voice_preview_waveform")
            )

            Text(
                text = "${formatVoiceTimestamp(positionMs)} / ${formatVoiceTimestamp(totalMs)}",
                color = palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("voice_preview_duration")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onDiscardDraft,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("voice_preview_discard_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.messages_voice_cancel_desc),
                    tint = palette.alertCrimson
                )
            }

            Text(
                text = stringResource(R.string.messages_voice_preview_hint),
                color = palette.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onReRecord,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceAltBg)
                    .border(1.dp, palette.neonBorder, CircleShape)
                    .testTag("voice_preview_rerecord_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = stringResource(R.string.messages_voice_rerecord_desc),
                    tint = palette.accentCyanGlow
                )
            }

            IconButton(
                onClick = onSendDraft,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ctaGradientBrush(palette))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .testTag("send_voice_note_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.messages_voice_send_desc),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun LiveScrollingWaveformCanvas(
    amplitudes: List<Float>,
    startColor: Color,
    midColor: Color,
    tipColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barCount = 34
        val step = size.width / barCount
        val barWidth = (step * 0.52f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
        val minBarH = 4.dp.toPx()
        val tail = amplitudes.takeLast(barCount)
        val emptySlots = barCount - tail.size

        for (i in 0 until barCount) {
            val amp = if (i < emptySlots) 0f else tail[i - emptySlots].coerceIn(0.08f, 1f)
            val isPopulated = i >= emptySlots
            val barH = if (isPopulated) {
                (size.height * amp).coerceAtLeast(minBarH)
            } else {
                minBarH
            }
            val top = (size.height - barH) / 2f
            val x = i * step + (step - barWidth) / 2f
            val barColor = if (!isPopulated) {
                inactiveColor
            } else {
                val t = i.toFloat() / (barCount - 1).coerceAtLeast(1)
                when {
                    t < 0.5f -> lerpColor(startColor, midColor, t * 2f)
                    else -> lerpColor(midColor, tipColor, (t - 0.5f) * 2f)
                }
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun InteractivePreviewWaveformCanvas(
    peaks: List<Float>,
    playProgress: Float,
    playedStartColor: Color,
    playedEndColor: Color,
    unplayedColor: Color,
    playheadColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .pointerInput(peaks.size) {
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1)
                    onSeekFraction((offset.x / w.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(peaks.size) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val w = size.width.coerceAtLeast(1)
                    onSeekFraction((change.position.x / w.toFloat()).coerceIn(0f, 1f))
                }
            }
    ) {
        val count = peaks.size.coerceAtLeast(1)
        val step = size.width / count
        val barWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
        val minBarH = 4.dp.toPx()
        val playheadX = size.width * playProgress.coerceIn(0f, 1f)

        peaks.forEachIndexed { idx, rawRatio ->
            val ratio = rawRatio.coerceIn(0.10f, 1f)
            val barH = (size.height * ratio).coerceAtLeast(minBarH)
            val top = (size.height - barH) / 2f
            val x = idx * step + (step - barWidth) / 2f
            val centerBarX = x + barWidth / 2f
            val isPlayed = centerBarX <= playheadX && playProgress > 0f
            val t = idx.toFloat() / (count - 1).coerceAtLeast(1)
            val color = if (isPlayed) {
                lerpColor(playedStartColor, playedEndColor, t)
            } else {
                unplayedColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        if (playProgress > 0f && playProgress < 1f) {
            drawLine(
                color = playheadColor.copy(alpha = 0.9f),
                start = Offset(playheadX, 2.dp.toPx()),
                end = Offset(playheadX, size.height - 2.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

internal fun formatVoiceTimestamp(durationMs: Long): String {
    val totalSec = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private val DEFAULT_WAVEFORM_PEAKS = listOf(
    0.26f, 0.44f, 0.34f, 0.70f, 0.56f, 0.30f, 0.82f, 0.92f, 0.52f, 0.68f,
    0.42f, 0.78f, 0.60f, 0.38f, 0.74f, 0.46f, 0.64f, 0.35f, 0.58f, 0.86f,
    0.48f, 0.62f, 0.32f, 0.50f
)
