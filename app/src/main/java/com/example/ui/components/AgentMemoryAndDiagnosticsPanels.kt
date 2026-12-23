package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agent.core.AgentSettings
import com.example.agent.core.AgentToolRegistry
import com.example.agent.observation.LiveFrameMetrics
import com.example.data.db.AgentCheckpointEntity
import com.example.data.db.AgentEpisodeEntity
import com.example.data.db.AgentLearnedWorkflowEntity
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

/**
 * Resumable task checkpoint banner displayed when an autonomous run was paused
 * or interrupted by the user switching apps.
 */
@Composable
fun AgentActiveCheckpointBanner(
    checkpoints: List<AgentCheckpointEntity>,
    onResume: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val latest = checkpoints.firstOrNull() ?: return
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = QuantumGold.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, QuantumGold.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_checkpoint_banner")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Restore, contentDescription = null, tint = QuantumGold, modifier = Modifier.size(18.dp))
                Text(
                    "INTERRUPTED TASK CHECKPOINT",
                    style = MaterialTheme.typography.labelSmall,
                    color = QuantumGold,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Text(
                latest.rawCommand,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (latest.pauseReason.isNotBlank()) {
                Text(
                    latest.pauseReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onResume(latest.taskId) },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_checkpoint_resume_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Resume Step ${latest.stepIndex + 1}")
                }
                OutlinedButton(
                    onClick = { onDismiss(latest.taskId) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_checkpoint_dismiss_btn")
                ) {
                    Text("Dismiss")
                }
            }
        }
    }
}

/**
 * Diagnostics card surfacing model-independent intelligence provider state,
 * LiveFrameStreamer deduplication metrics, typed Tool Registry count,
 * privacy toggles, and single-tap Emergency STOP.
 */
@Composable
fun AgentEngineDiagnosticsPanel(
    providerName: String,
    planSource: String,
    planConfidence: Float,
    settings: AgentSettings,
    frameMetrics: LiveFrameMetrics,
    onToggleCloudPlanning: (Boolean) -> Unit,
    onToggleLiveNotification: (Boolean) -> Unit,
    onEmergencyStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_diagnostics_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Text(
                    "ENGINE & SAFETY DIAGNOSTICS",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Intelligence: $providerName",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary
            )
            Text(
                "Tools Registered: ${AgentToolRegistry.specs.size}  •  Last Plan: ${planSource.uppercase()} (${(planConfidence * 100).toInt()}%)",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = tokens.textMuted
            )
            Text(
                "Frame Streamer: ${if (frameMetrics.streaming) "LIVE" else "STANDBY"}  •  ${frameMetrics.samplingMode.label}  •  Dedup: ${frameMetrics.framesDeduplicated}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = if (frameMetrics.pausedSensitive) QuantumGold else tokens.textMuted
            )
            if (frameMetrics.pausedSensitive) {
                Text(
                    "Capture paused automatically on sensitive/password screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = QuantumGold
                )
            }
            HorizontalDivider(color = tokens.glassBorder.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cloud Planning Fallback (Opt-In)", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                    Text("Off by default (local-first). Uses AM AI free router when on.", fontSize = 11.sp, color = tokens.textMuted)
                }
                Switch(
                    checked = settings.useCloudPlanning,
                    onCheckedChange = onToggleCloudPlanning,
                    modifier = Modifier.testTag("agent_cloud_planning_switch")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Control Notification", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                    Text("Show Pause / Approve / STOP controls across apps.", fontSize = 11.sp, color = tokens.textMuted)
                }
                Switch(
                    checked = settings.liveNotificationEnabled,
                    onCheckedChange = onToggleLiveNotification,
                    modifier = Modifier.testTag("agent_live_notif_switch")
                )
            }
            Button(
                onClick = onEmergencyStop,
                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("agent_emergency_stop_btn")
            ) {
                Icon(Icons.Default.Stop, contentDescription = "Emergency stop autonomous agent", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Emergency STOP (Halt Agent, Capture & Voice)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * User-inspectable episodic memory summary and learned workflow controls.
 * Lets the user enable, disable, delete, or wipe learned procedures at any time.
 */
@Composable
fun AgentMemoryAndWorkflowsPanel(
    episodes: List<AgentEpisodeEntity>,
    workflows: List<AgentLearnedWorkflowEntity>,
    onToggleWorkflow: (String, Boolean) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val successCount = episodes.count { it.status == "SUCCEEDED" }
    val unverifiedCount = episodes.count { it.status == "UNVERIFIED" }
    val failedCount = episodes.count { it.status == "FAILED" }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_memory_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Text(
                    "EPISODIC MEMORY & LEARNED WORKFLOWS",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (episodes.isNotEmpty() || workflows.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_wipe_memory_btn")
                    ) {
                        Text("Wipe", color = AlertCrimson, fontSize = 12.sp)
                    }
                }
            }
            Text(
                "Episodes: ${episodes.size}  •  OK: $successCount  •  Unverified: $unverifiedCount  •  Failed: $failedCount",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = tokens.textMuted
            )
            if (workflows.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                    Text(
                        "No learned workflows yet. Verified successful runs appear here so you can inspect, toggle, or delete them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }
            } else {
                workflows.take(5).forEach { wf ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surfaceBg.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, tokens.glassBorder.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    wf.displayTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Confidence ${(wf.confidence * 100).toInt()}%  •  ${wf.successCount} ok / ${wf.failureCount} fail",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = SentinelEmerald
                                )
                            }
                            Switch(
                                checked = wf.enabled,
                                onCheckedChange = { onToggleWorkflow(wf.id, it) }
                            )
                            IconButton(
                                onClick = { onDeleteWorkflow(wf.id) },
                                modifier = Modifier.testTag("agent_delete_workflow_${wf.id}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete learned workflow",
                                    tint = tokens.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
