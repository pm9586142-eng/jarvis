package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.preferences.JarvisUserPreferences
import com.example.floating.FloatingAssistantBridge
import com.example.floating.FloatingOrbSnapshot
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingOrbSettingsCard(
    prefs: JarvisUserPreferences,
    accent: Color,
    onToggleOrbEnabled: (Boolean) -> Unit,
    onToggleOrbHidden: (Boolean) -> Unit,
    onOrbSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalJarvisTokens.current
    val bridgeSnapshot by FloatingAssistantBridge.snapshot.collectAsState()

    var hasOverlay by remember { mutableStateOf(FloatingAssistantBridge.hasOverlayPermission(context)) }
    var hasMic by remember { mutableStateOf(FloatingAssistantBridge.hasMicPermission(context)) }
    var hasNotif by remember { mutableStateOf(FloatingAssistantBridge.hasNotificationPermission(context)) }
    var ignoresBatteryOpt by remember { mutableStateOf(FloatingAssistantBridge.isIgnoringBatteryOptimizations(context)) }
    var inlineStatus by remember { mutableStateOf<String?>(null) }

    fun refreshPermissions() {
        hasOverlay = FloatingAssistantBridge.hasOverlayPermission(context)
        hasMic = FloatingAssistantBridge.hasMicPermission(context)
        hasNotif = FloatingAssistantBridge.hasNotificationPermission(context)
        ignoresBatteryOpt = FloatingAssistantBridge.isIgnoringBatteryOptimizations(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                if (FloatingAssistantBridge.isPendingEnableAfterOverlayGrant()) {
                    val granted = FloatingAssistantBridge.consumePendingEnableAfterOverlayGrant()
                    if (granted && FloatingAssistantBridge.hasOverlayPermission(context)) {
                        inlineStatus = null
                        onToggleOrbEnabled(true)
                    } else if (granted) {
                        inlineStatus = context.getString(R.string.floating_orb_overlay_denied_msg)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshPermissions()
        inlineStatus = if (granted) {
            null
        } else {
            context.getString(R.string.floating_orb_mic_denied_msg)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        refreshPermissions()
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
            .background(tokens.glassBg)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("settings_floating_orb_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_am_floating_orb,
                contentDescription = stringResource(R.string.floating_orb_cd_idle),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.floating_orb_settings_title),
                    color = tokens.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = stringResource(R.string.floating_orb_settings_subtitle),
                    color = tokens.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Switch(
                checked = prefs.floatingOrbEnabled && hasOverlay,
                onCheckedChange = { wantEnable ->
                    refreshPermissions()
                    if (!wantEnable) {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                        inlineStatus = null
                        onToggleOrbEnabled(false)
                    } else if (!hasOverlay) {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(true)
                        inlineStatus = context.getString(R.string.floating_orb_grant_overlay_next)
                        runCatching {
                            context.startActivity(FloatingAssistantBridge.buildOverlaySettingsIntent(context))
                        }.onFailure {
                            FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                            inlineStatus = context.getString(R.string.floating_orb_overlay_denied_msg)
                        }
                    } else {
                        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
                        inlineStatus = null
                        onToggleOrbEnabled(true)
                    }
                },
                colors = SwitchDefaults.colors(checkedThumbColor = accent),
                modifier = Modifier.testTag("settings_floating_orb_switch")
            )
        }

        // Honest tap-to-talk privacy & Android 14–16 notice
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.08f))
                .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = bridgeSnapshot.micPrivacyLabel + ". " +
                    stringResource(R.string.floating_orb_tap_only_note),
                color = tokens.textMuted,
                fontSize = 10.5.sp,
                lineHeight = 14.sp
            )
        }

        // Permission status chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PermissionChip(
                icon = Icons.Default.Layers,
                label = if (hasOverlay) "Overlay OK" else "Allow Overlay",
                granted = hasOverlay,
                onClick = {
                    runCatching {
                        context.startActivity(FloatingAssistantBridge.buildOverlaySettingsIntent(context))
                    }
                },
                tag = "orb_perm_overlay_btn"
            )
            PermissionChip(
                icon = Icons.Default.Mic,
                label = if (hasMic) "Mic OK" else "Allow Mic",
                granted = hasMic,
                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                tag = "orb_perm_mic_btn"
            )
            PermissionChip(
                icon = Icons.Default.Notifications,
                label = if (hasNotif) "Alerts OK" else "Allow Alerts",
                granted = hasNotif,
                onClick = {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                tag = "orb_perm_notif_btn"
            )
            PermissionChip(
                icon = Icons.Default.BatteryAlert,
                label = if (ignoresBatteryOpt) "Battery Unrestricted" else "Battery Settings",
                granted = ignoresBatteryOpt,
                warningTint = QuantumGold,
                onClick = {
                    runCatching {
                        context.startActivity(FloatingAssistantBridge.buildBatteryOptimizationSettingsIntent())
                    }
                },
                tag = "orb_perm_battery_btn"
            )
        }

        // Orb size slider (56–64dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.floating_orb_size_label),
                    color = tokens.textPrimary,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${prefs.floatingOrbSizeDp}dp",
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Slider(
                value = prefs.floatingOrbSizeDp.toFloat(),
                onValueChange = { onOrbSizeChange(it.toInt()) },
                valueRange = FloatingOrbSnapshot.MIN_ORB_SIZE_DP.toFloat()..FloatingOrbSnapshot.MAX_ORB_SIZE_DP.toFloat(),
                steps = 7,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                modifier = Modifier.testTag("settings_floating_orb_size_slider")
            )
        }

        if (prefs.floatingOrbEnabled && bridgeSnapshot.isServiceRunning) {
            OutlinedButton(
                onClick = { onToggleOrbHidden(!prefs.floatingOrbHidden) },
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("settings_floating_orb_visibility_btn")
            ) {
                Icon(
                    imageVector = if (prefs.floatingOrbHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (prefs.floatingOrbHidden) "SHOW FLOATING AM ORB" else "HIDE FLOATING AM ORB",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        val displayedError = inlineStatus ?: bridgeSnapshot.errorMessage
        if (!displayedError.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = AlertCrimson,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = displayedError,
                    color = AlertCrimson,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.testTag("settings_floating_orb_status")
                )
            }
        }
    }
}

@Composable
private fun PermissionChip(
    icon: ImageVector,
    label: String,
    granted: Boolean,
    onClick: () -> Unit,
    tag: String,
    warningTint: Color = AlertCrimson
) {
    val tint = if (granted) SentinelEmerald else warningTint
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = tint.copy(alpha = 0.12f),
            contentColor = tint
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.CheckCircle else icon,
            contentDescription = label,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
