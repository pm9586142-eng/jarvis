package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.agent.live.FreefallRuntimeStatus
import com.example.agent.live.FreefallSessionController
import com.example.ui.theme.LocalJarvisTokens

/**
 * Dedicated Freefall entry card rendered on the AM AI Home screen.
 * Surfaces live mode (Guide / Confirm / Dry-Run) and status (Privacy Hold, Guiding, Idle).
 */
@Composable
fun FreefallHomeCard(
    onOpenFreefall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    val ffState by FreefallSessionController.state.collectAsStateWithLifecycle()

    val statusColor = when (ffState.status) {
        FreefallRuntimeStatus.PRIVACY_HOLD -> MaterialTheme.colorScheme.tertiary
        FreefallRuntimeStatus.ERROR, FreefallRuntimeStatus.STOPPED -> MaterialTheme.colorScheme.error
        FreefallRuntimeStatus.GUIDING, FreefallRuntimeStatus.OBSERVING -> tokens.accentBright
        else -> tokens.accent
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(tokens.glassBg, tokens.surfaceBg)
                )
            )
            .border(
                width = 1.dp,
                color = statusColor.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onOpenFreefall)
            .testTag("freefall_home_card"),
        color = androidx.compose.ui.graphics.Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.16f))
                    .border(1.dp, statusColor.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "Open Freefall Workspace",
                    tint = statusColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "FREEFALL",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(statusColor.copy(alpha = 0.16f))
                            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${ffState.operatingMode.label.uppercase()} • ${ffState.status.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = ffState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Launch Freefall",
                tint = tokens.accentBright,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
