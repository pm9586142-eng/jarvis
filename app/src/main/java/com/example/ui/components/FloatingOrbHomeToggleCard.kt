package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.floating.FloatingAssistantBridge
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

/**
 * Compact ON/OFF control surfaced on the Home Dashboard so users can enable,
 * show, or disable the floating AM shortcut ball without hunting in Settings.
 * Requires ONLY overlay permission (`SYSTEM_ALERT_WINDOW`); microphone permission
 * is requested lazily only when the user chooses Voice Assistant.
 */
@Composable
fun FloatingOrbHomeToggleCard(
    orbEnabled: Boolean,
    orbHidden: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onShowOrb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalJarvisTokens.current
    val bridgeSnapshot by FloatingAssistantBridge.snapshot.collectAsState()

    var hasOverlay by remember { mutableStateOf(FloatingAssistantBridge.hasOverlayPermission(context)) }
    var inlineMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, orbEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = FloatingAssistantBridge.hasOverlayPermission(context)
                hasOverlay = nowGranted
                if (FloatingAssistantBridge.isPendingEnableAfterOverlayGrant()) {
                    if (nowGranted) {
                        FloatingAssistantBridge.consumePendingEnableAfterOverlayGrant()
                        inlineMessage = null
                        onToggleEnabled(true)
                    } else {
                        FloatingAssistantBridge.consumePendingEnableAfterOverlayGrant()
                        inlineMessage = context.getString(R.string.floating_orb_overlay_denied_msg)
                    }
                } else if (nowGranted) {
                    inlineMessage = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isActive = orbEnabled && bridgeSnapshot.isServiceRunning && hasOverlay
    val statusText = when {
        inlineMessage != null -> inlineMessage!!
        !bridgeSnapshot.errorMessage.isNullOrBlank() && orbEnabled -> bridgeSnapshot.errorMessage!!
        !hasOverlay -> stringResource(R.string.floating_orb_dashboard_perm_needed)
        isActive && orbHidden -> stringResource(R.string.floating_orb_dashboard_hidden)
        isActive -> stringResource(R.string.floating_orb_dashboard_on)
        orbEnabled && !bridgeSnapshot.isServiceRunning -> stringResource(R.string.floating_orb_dashboard_perm_needed)
        else -> stringResource(R.string.floating_orb_dashboard_off)
    }
    val statusColor = when {
        !inlineMessage.isNullOrBlank() || (!bridgeSnapshot.errorMessage.isNullOrBlank() && orbEnabled) -> AlertCrimson
        isActive -> SentinelEmerald
        else -> tokens.textMuted
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_am_floating_orb)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.glassBg.copy(alpha = 0.88f))
            .border(
                1.dp,
                if (isActive) SentinelEmerald.copy(alpha = 0.55f) else tokens.glassBorder,
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("home_floating_orb_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_am_floating_orb,
                contentDescription = stringResource(R.string.floating_orb_cd_idle),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.floating_orb_dashboard_title),
                    color = tokens.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_floating_orb_status")
                )
            }
            Switch(
                checked = orbEnabled && hasOverlay,
                onCheckedChange = { wantOn ->
                    val currentOverlay = FloatingAssistantBridge.hasOverlayPermission(context)
                    hasOverlay = currentOverlay
                    if (!wantOn) {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                        inlineMessage = null
                        onToggleEnabled(false)
                    } else if (!currentOverlay) {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(true)
                        inlineMessage = context.getString(R.string.floating_orb_grant_overlay_next)
                        runCatching {
                            context.startActivity(FloatingAssistantBridge.buildOverlaySettingsIntent(context))
                        }.onFailure {
                            FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                            inlineMessage = context.getString(R.string.floating_orb_overlay_denied_msg)
                        }
                    } else {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                        inlineMessage = null
                        onToggleEnabled(true)
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SentinelEmerald,
                    checkedTrackColor = SentinelEmerald.copy(alpha = 0.35f)
                ),
                modifier = Modifier.testTag("home_floating_orb_switch")
            )
        }

        if (isActive && orbHidden) {
            OutlinedButton(
                onClick = onShowOrb,
                border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("home_floating_orb_show_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.floating_orb_dashboard_show_btn),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else if (!inlineMessage.isNullOrBlank() && !hasOverlay) {
            OutlinedButton(
                onClick = {
                    FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(true)
                    runCatching {
                        context.startActivity(FloatingAssistantBridge.buildOverlaySettingsIntent(context))
                    }
                },
                border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.accentBright),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("home_floating_orb_retry_btn")
            ) {
                Text(
                    text = stringResource(R.string.floating_orb_dashboard_retry_btn),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
