package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.agent.core.AppScopedNotesStore
import com.example.agent.core.ConfigSafetyFence
import com.example.agent.core.InstantCommandGrammar
import com.example.agent.core.SixClockTelemetryBuffer
import com.example.agent.live.FreefallOperatingMode
import com.example.agent.live.FreefallRuntimeStatus
import com.example.agent.live.FreefallSessionController
import com.example.agent.live.SkydivePrivacyGuard
import com.example.agent.live.SkydiveSession
import com.example.phone.AMAccessibilityService
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.theme.LocalJarvisTokens

private val FREEFALL_SAMPLE_PROMPTS = listOf(
    "Point at search bar",
    "Scroll down",
    "YouTube kholo",
    "Clear overlay"
)

@Composable
fun FreefallScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    val ffState by FreefallSessionController.state.collectAsStateWithLifecycle()

    val notesStore = remember(context) { AppScopedNotesStore(context) }
    var notesMap by remember { mutableStateOf(notesStore.listAll()) }
    var commandText by remember { mutableStateOf("") }
    var notePkg by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    val accessibilityEnabled = AMAccessibilityService.current() != null
    val consentGranted = remember(ffState.status) { SkydivePrivacyGuard.isConsentAccepted(context) }
    val hasGeminiKey = BuildConfig.GEMINI_API_KEY.let { it.isNotBlank() && !it.startsWith("MY_") }
    val providerReady = SkydiveSession.configuredBackendPlanner != null || hasGeminiKey
    val readiness = remember(accessibilityEnabled, consentGranted, providerReady, ffState.timeline.size) {
        ConfigSafetyFence.buildReadinessSnapshot(
            accessibilityEnabled = accessibilityEnabled,
            screenCaptureAllowed = consentGranted,
            providerConfigured = providerReady,
            privacyGuardActive = true,
            mcpServerCount = 0
        )
    }
    val traces = remember(ffState.timeline.size, ffState.status) { SixClockTelemetryBuffer.snapshot() }

    LaunchedEffect(Unit) {
        notesMap = notesStore.listAll()
    }

    BackHandler {
        viewModel.navigateTo(ScreenDestination.DASHBOARD)
    }

    fun launchCommand(rawInput: String) {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return
        feedbackBanner = null

        val instant = InstantCommandGrammar.parse(
            rawInput = clean,
            lastCommand = ffState.lastInstantCommand,
            lastCommandAtMs = ffState.lastInstantAtMs
        )
        if (instant != null && (instant.kind.name == "CLEAR_OVERLAY" || instant.kind.name == "POINT_HINT")) {
            FreefallSessionController.recordInstantCommand(instant)
            if (instant.kind.name == "CLEAR_OVERLAY") {
                FreefallSessionController.onGuideHighlight(null)
                FreefallSessionController.appendTimeline("GUIDE", "Cleared visual overlay.", ffState.operatingMode)
                feedbackBanner = "Overlay cleared."
            } else {
                FreefallSessionController.onGuideHighlight("Guide: ${instant.argument}")
                FreefallSessionController.appendTimeline("GUIDE", "Guide hint set for '${instant.argument}'.", ffState.operatingMode)
                feedbackBanner = "Guide hint set: ${instant.argument}"
            }
            return
        }

        val err = SkydiveSession.start(
            goal = clean,
            sendScreenshot = ffState.sendScreenshots && consentGranted,
            operatingMode = ffState.operatingMode
        ) { spoken ->
            viewModel.speakOpenJarvisText(spoken)
        }
        if (err != null) {
            feedbackBanner = err
        } else {
            FreefallSessionController.appendTimeline("START", "Launched (${ffState.operatingMode.label}): $clean", ffState.operatingMode)
            commandText = ""
            feedbackBanner = "${ffState.operatingMode.label} session active."
        }
    }

    fun shareText(title: String, mimeType: String, payload: String) {
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, payload)
            }
            context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            feedbackBanner = "Export ready: $title"
        }.onFailure {
            feedbackBanner = "Export failed: ${it.message ?: "no share target"}"
        }
    }

    val controlsBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Mode Switcher Card (Default: GUIDE)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "OPERATING MODE",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accentBright
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FreefallOperatingMode.entries.forEach { mode ->
                            val selected = ffState.operatingMode == mode
                            val tag = when (mode) {
                                FreefallOperatingMode.GUIDE -> "freefall_mode_guide"
                                FreefallOperatingMode.CONFIRM -> "freefall_mode_confirm"
                                FreefallOperatingMode.DRY_RUN -> "freefall_mode_dry_run"
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.surfaceBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        1.dp,
                                        if (selected) tokens.accentBright else tokens.glassBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { FreefallSessionController.setOperatingMode(mode) }
                                    .testTag(tag)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) tokens.accentBright else tokens.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = ffState.operatingMode.shortHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                }
            }

            // Live Command Composer Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LIVE COMMAND (${ffState.operatingMode.label.uppercase()})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accentBright
                    )
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        placeholder = {
                            Text("English, Hindi, or Hinglish command...", style = MaterialTheme.typography.bodySmall)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("freefall_command_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { launchCommand(commandText) },
                            enabled = commandText.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("freefall_start_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Start ${ffState.operatingMode.label}")
                        }
                        Button(
                            onClick = {
                                SkydiveSession.stop()
                                viewModel.stopSpeaking()
                                feedbackBanner = "Emergency stop engaged."
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("freefall_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Stop")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Send gated screenshots",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                            Text(
                                "Always blocked on OTP, password, banking & chat screens",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                        Switch(
                            checked = ffState.sendScreenshots,
                            onCheckedChange = { FreefallSessionController.setSendScreenshots(it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FREEFALL_SAMPLE_PROMPTS.take(3).forEach { sample ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.surfaceBg,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(8.dp))
                                    .clickable { commandText = sample }
                            ) {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Readiness Doctor Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                            Icon(Icons.Default.Security, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                            Text(
                                "READINESS DOCTOR",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = tokens.accentBright
                            )
                        }
                        if (!accessibilityEnabled) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("freefall_accessibility_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("  Enable")
                            }
                        }
                    }
                    readiness.checks.forEach { check ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(check.label, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                            Text(
                                text = check.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (check.ok) tokens.accentBright else MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    val telemetryAndNotesBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Session Timeline Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "SESSION TIMELINE (${ffState.timeline.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accentBright
                    )
                    if (ffState.timeline.isEmpty()) {
                        Text(
                            "No Freefall activity yet. Start a Guide command to see visual highlights and redacted logs here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    } else {
                        ffState.timeline.take(8).forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.surfaceBg)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.kind}: ${item.summary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentBright,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Per-App Scoped Notes Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "PER-APP SCOPED NOTES (${notesMap.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accentBright
                    )
                    OutlinedTextField(
                        value = notePkg,
                        onValueChange = { notePkg = it },
                        placeholder = { Text("Package name (e.g. com.android.chrome)", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = noteBody,
                            onValueChange = { noteBody = it },
                            placeholder = { Text("Preference only (secrets auto-redacted)", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (notePkg.isNotBlank() && noteBody.isNotBlank()) {
                                    notesStore.setNote(notePkg, noteBody)
                                    notesMap = notesStore.listAll()
                                    noteBody = ""
                                    feedbackBanner = "Scoped note saved locally."
                                }
                            },
                            enabled = notePkg.isNotBlank() && noteBody.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("freefall_note_save_button")
                        ) {
                            Text("Save")
                        }
                    }
                    notesMap.entries.take(5).forEach { (pkg, valNote) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.surfaceBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pkg, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tokens.accentBright)
                                Text(valNote, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    notesStore.clearNote(pkg)
                                    notesMap = notesStore.listAll()
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete note for $pkg", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Local Traces & Export Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.glassBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "LOCAL TRACES & EXPORT (${traces.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.accentBright
                    )
                    Text(
                        "Stored strictly on-device. Typed inputs are logged as [typed N chars: kind].",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textMuted
                    )
                    traces.takeLast(3).reversed().forEach { tr ->
                        Text(
                            text = "${tr.actionKind}: obs ${tr.observeMs}ms • inf ${tr.inferenceMs}ms • act ${tr.dispatchMs}ms • total ${tr.totalMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textPrimary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                shareText(
                                    title = "AM AI Freefall Export (JSON)",
                                    mimeType = "application/json",
                                    payload = FreefallSessionController.buildExportJson(notesStore, readiness)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("freefall_export_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                val jsonl = FreefallSessionController.buildExportJsonl().ifBlank { "{\"empty\":true}" }
                                shareText(
                                    title = "AM AI Freefall Traces (JSONL)",
                                    mimeType = "text/plain",
                                    payload = jsonl
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("freefall_export_jsonl_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" JSONL")
                        }
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("freefall_clear_data_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear local data", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tokens.screenBg, tokens.surfaceBg)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(ScreenDestination.DASHBOARD) },
                    modifier = Modifier.testTag("freefall_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Home",
                        tint = tokens.textPrimary
                    )
                }
                Icon(Icons.Default.Visibility, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "FREEFALL",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Text(
                        "${ffState.operatingMode.label} • ${ffState.status.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentBright
                    )
                }
            }

            // Status & Privacy Hold Banner
            AnimatedVisibility(visible = ffState.status == FreefallRuntimeStatus.PRIVACY_HOLD || ffState.lastGuideHint != null || feedbackBanner != null) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (ffState.status == FreefallRuntimeStatus.PRIVACY_HOLD) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f))
                                .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                            Text(
                                "Privacy Hold: ${ffState.privacyReason ?: "sensitive screen detected"}. Capture & cloud calls paused.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary
                            )
                        }
                    }
                    ffState.lastGuideHint?.let { hint ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.accent.copy(alpha = 0.16f))
                                .border(1.dp, tokens.accentBright.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                            Text(hint, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                        }
                    }
                    feedbackBanner?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.accentBright,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            // Adaptive Workspace Content
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val isExpanded = maxWidth >= 720.dp
                if (isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            item { controlsBlock() }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            item { telemetryAndNotesBlock() }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { controlsBlock() }
                        item { telemetryAndNotesBlock() }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear local Freefall data?") },
            text = { Text("This deletes your local Freefall timeline, six-clock timing traces, and per-app scoped notes from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        FreefallSessionController.clearLocalTimelineAndTraces(notesStore)
                        notesMap = notesStore.listAll()
                        showClearDialog = false
                        feedbackBanner = "Local Freefall data cleared."
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
