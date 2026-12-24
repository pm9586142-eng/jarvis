package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.agent.core.AgentConfirmationRequest
import com.example.agent.core.AgentDisambiguationCandidate
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentSettings
import com.example.agent.core.AgentStepRecord
import com.example.agent.core.OllamaReasoningProvider
import com.example.agent.core.AgentTaskState
import com.example.agent.core.AgentTaskStatus
import com.example.agent.core.StepVerificationStatus
import com.example.agent.observation.ScreenContext
import com.example.core.MemorySearchHit
import com.example.core.UnifiedMemoryCategory
import com.example.core.WorkflowEvaluationEngine
import com.example.data.db.AgentTaskEntity
import com.example.data.sync.CloudSyncStatus
import com.example.phone.PhonePermissionManager
import com.example.ui.JarvisViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import com.example.agent.observation.OcrActionParser
import com.example.agent.observation.OcrEntity
import com.example.agent.observation.OcrEntityType
import com.example.ui.ScreenDestination
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AgentControlCenterScreen(viewModel: JarvisViewModel) {
    BackHandler { viewModel.navigateBack() }

    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    val orchestrator = viewModel.agentOrchestrator
    val taskState by orchestrator.taskState.collectAsState()
    val settings by orchestrator.settings.collectAsState()
    val screenSnapshot by orchestrator.screenSnapshot.collectAsState()
    val ocrRunning by orchestrator.ocrRunning.collectAsState()
    val lastOcrText by orchestrator.lastOcrText.collectAsState()
    val ocrStatus by orchestrator.ocrStatus.collectAsState()
    val installedAppsCount by orchestrator.installedAppsCount.collectAsState()
    val presets by orchestrator.presets.collectAsState()
    val history by orchestrator.recentHistory.collectAsState()
    val checkpoints by orchestrator.checkpoints.collectAsState()
    val recentEpisodes by orchestrator.recentEpisodes.collectAsState()
    val learnedWorkflows by orchestrator.learnedWorkflows.collectAsState()
    val frameMetrics by com.example.agent.observation.LiveFrameStreamer.metrics.collectAsState()
    val cloudSyncState by viewModel.cloudSyncState.collectAsState()
    val isListening by viewModel.voiceManager.isListening.collectAsState()
    val coreStatus by viewModel.amCoreEngine.status.collectAsState()
    val runtimeSnapshot by viewModel.modelRuntimeRegistry.snapshot.collectAsState()
    val activeAutonomyLevel by viewModel.autonomyPolicyEngine.level.collectAsState()
    val emergencyHalted by viewModel.autonomyPolicyEngine.emergencyHalted.collectAsState()
    val recentAudits by viewModel.autonomyPolicyEngine.recentAudits.collectAsState()
    val unifiedMemories by viewModel.amMemoryEngine.activeMemories.collectAsState(initial = emptyList())
    val categoryPermissions by viewModel.amMemoryEngine.categoryPermissions.collectAsState()
    val evalReport = remember(recentEpisodes, learnedWorkflows) {
        WorkflowEvaluationEngine.evaluate(recentEpisodes, learnedWorkflows)
    }
    val coroutineScope = rememberCoroutineScope()

    var commandText by remember { mutableStateOf("") }
    var memorySearchHits by remember { mutableStateOf<List<MemorySearchHit>>(emptyList()) }
    var memoryStatusMsg by remember { mutableStateOf<String?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showPresetsDialog by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var permissionVersion by remember { mutableStateOf(0) }

    val handleMemorySearch: (String, UnifiedMemoryCategory?) -> Unit = { q, cat ->
        coroutineScope.launch {
            memorySearchHits = if (q.isBlank()) {
                emptyList()
            } else {
                viewModel.amMemoryEngine.searchHybrid(query = q, categoryFilter = cat)
            }
        }
    }
    val handleAddMemory: (String, String, UnifiedMemoryCategory) -> Unit = { key, content, cat ->
        viewModel.saveUnifiedMemory(key = key, content = content, category = cat) { res ->
            memoryStatusMsg = when {
                !res.ok -> res.blockedReason ?: "Could not save memory."
                res.deduplicated -> "Updated existing memory entry."
                else -> "Saved to Unified Memory."
            }
        }
    }
    val handleDeleteMemory: (Long) -> Unit = { id ->
        coroutineScope.launch {
            viewModel.amMemoryEngine.deleteMemory(id)
            memoryStatusMsg = "Memory removed."
        }
    }
    val handleExportMemory: () -> Unit = {
        viewModel.exportUnifiedMemoryJson { json ->
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "AM AI Unified Memory Export")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export Unified Memory JSON"))
            memoryStatusMsg = "Exported memory JSON (${json.length} chars)."
        }
    }

    val permStatus = remember(permissionVersion, context) {
        PhonePermissionManager.getStatus(context)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startAgentVoiceCommand { commandText = it }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionVersion += 1
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            orchestrator.onDocumentSelected(uri)
        }
    }

    DisposableEffect(orchestrator, documentPickerLauncher) {
        orchestrator.setFilePickerCallback {
            documentPickerLauncher.launch(arrayOf("*/*"))
        }
        onDispose {
            orchestrator.setFilePickerCallback {}
        }
    }

    LaunchedEffect(Unit) {
        orchestrator.refreshScreenSnapshot()
    }

    Scaffold(
        containerColor = tokens.screenBg,
        topBar = {
            AgentTopBar(
                agentEnabled = settings.agentEnabled,
                onBack = { viewModel.navigateBack() },
                onToggleAgent = { enabled -> orchestrator.updateSettings { it.copy(agentEnabled = enabled) } },
                onOpenSettings = { showSettingsDialog = true }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(tokens.screenBg)
        ) {
            val isWide = maxWidth >= 820.dp
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            AgentCommandCard(
                                commandText = commandText,
                                onCommandChange = { commandText = it },
                                presets = presets,
                                onOpenManagePresets = { showPresetsDialog = true },
                                isListening = isListening,
                                taskState = taskState,
                                onRun = {
                                    orchestrator.submitCommand(commandText)
                                },
                                onMicClick = {
                                    if (isListening) {
                                        viewModel.stopVoiceListening()
                                    } else {
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) viewModel.startAgentVoiceCommand { commandText = it }
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onPause = { orchestrator.pauseTask() },
                                onResume = { orchestrator.resumeTask() },
                                onStop = { orchestrator.stopTask() },
                                onRetry = { orchestrator.retryLastTask() },
                                cloudSyncStatus = cloudSyncState.status
                            )
                        }
                        item {
                            AgentPendingPromptsSection(
                                taskState = taskState,
                                onSelectCandidate = { orchestrator.selectCandidate(it) },
                                onConfirm = { approved, edited -> orchestrator.confirmPendingAction(approved, edited) },
                                onSubmitFollowUp = { reply -> orchestrator.submitCommand(reply) }
                            )
                        }
                        item {
                            AgentExecutionTimelineCard(steps = taskState.steps, resultSummary = taskState.resultSummary, lastError = taskState.lastError)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(0.9f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            AgentScreenPreviewCard(
                                snapshot = screenSnapshot,
                                activeAppLabel = taskState.activeAppLabel,
                                installedAppsCount = installedAppsCount,
                                reasoningProviderName = orchestrator.reasoningProvider.capabilities.providerName,
                                ocrConsentGranted = settings.visualOcrConsent,
                                ocrRunning = ocrRunning,
                                ocrStatus = ocrStatus,
                                lastOcrText = lastOcrText,
                                onRunOcrScan = {
                                    if (settings.visualOcrConsent) {
                                        orchestrator.runScreenOcrScan()
                                    } else {
                                        showSettingsDialog = true
                                    }
                                },
                                onAskAiWithOcr = { ocrText ->
                                    viewModel.sendMessage("Analyze this captured screen text and highlight key details or actions:\n\n$ocrText")
                                    viewModel.navigateTo(ScreenDestination.CHAT)
                                },
                                onSaveOcrNote = { ocrText ->
                                    val titleHint = ocrText.lineSequence().firstOrNull { it.isNotBlank() }?.take(42) ?: "Screen OCR Capture"
                                    viewModel.addNote(
                                        title = titleHint,
                                        content = ocrText,
                                        category = "OCR"
                                    )
                                },
                                onSummarizeOcr = { orchestrator.summarizeLastOcr() },
                                onClearOcr = { orchestrator.clearOcrResult() },
                                onRefresh = {
                                    permissionVersion += 1
                                    orchestrator.refreshScreenSnapshot()
                                }
                            )
                        }
                        item {
                            AgentPermissionsCard(
                                accessibilityEnabled = permStatus.accessibility,
                                contactsGranted = permStatus.contacts,
                                notificationsGranted = permStatus.notifications,
                                onRequestAccessibility = { showAccessibilityDisclosure = true },
                                onRequestContacts = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                onPickDocument = { orchestrator.triggerFilePicker() }
                            )
                        }
                        item {
                            AgentHistoryCard(
                                history = history,
                                onClearHistory = { orchestrator.clearHistory() },
                                onReplay = { cmd ->
                                    commandText = cmd
                                    orchestrator.replayTask(cmd)
                                }
                            )
                        }
                        item {
                            com.example.ui.components.AMCoreStatusAndAutonomyPanel(
                                coreStatus = coreStatus,
                                activeLevel = activeAutonomyLevel,
                                emergencyHalted = emergencyHalted,
                                recentAudits = recentAudits,
                                onSelectLevel = { viewModel.setCoreAutonomyLevel(it) },
                                onEmergencyStop = { orchestrator.emergencyStop() },
                                onClearEmergencyStop = { viewModel.clearCoreEmergencyStop() }
                            )
                        }
                        item {
                            com.example.ui.components.ModelRuntimeManagementPanel(
                                snapshot = runtimeSnapshot,
                                onSelectPolicy = { viewModel.setCoreRoutingPolicy(it) },
                                onProbeAll = { viewModel.probeCoreEngines() }
                            )
                        }
                        item {
                            com.example.ui.components.UnifiedMemoryManagerPanel(
                                memories = unifiedMemories,
                                searchHits = memorySearchHits,
                                categoryPermissions = categoryPermissions,
                                onSearch = handleMemorySearch,
                                onAddMemory = handleAddMemory,
                                onToggleCategoryPermission = { cat, enabled ->
                                    viewModel.amMemoryEngine.setCategoryEnabled(cat, enabled)
                                },
                                onDeleteMemory = handleDeleteMemory,
                                onExportJson = handleExportMemory,
                                statusMessage = memoryStatusMsg
                            )
                        }
                        item {
                            com.example.ui.components.ToolRegistryAndEvaluationPanel(
                                evalReport = evalReport
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        com.example.ui.components.AgentActiveCheckpointBanner(
                            checkpoints = checkpoints,
                            onResume = { orchestrator.resumeFromCheckpoint(it) },
                            onDismiss = { orchestrator.dismissCheckpoint(it) }
                        )
                    }
                    item {
                        AgentCommandCard(
                            commandText = commandText,
                            onCommandChange = { commandText = it },
                            presets = presets,
                            onOpenManagePresets = { showPresetsDialog = true },
                            isListening = isListening,
                            taskState = taskState,
                            onRun = { orchestrator.submitCommand(commandText) },
                            onMicClick = {
                                if (isListening) {
                                    viewModel.stopVoiceListening()
                                } else {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) viewModel.startAgentVoiceCommand { commandText = it }
                                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onPause = { orchestrator.pauseTask() },
                            onResume = { orchestrator.resumeTask() },
                            onStop = { orchestrator.stopTask() },
                            onRetry = { orchestrator.retryLastTask() },
                            cloudSyncStatus = cloudSyncState.status
                        )
                    }
                    item {
                        AgentPendingPromptsSection(
                            taskState = taskState,
                            onSelectCandidate = { orchestrator.selectCandidate(it) },
                            onConfirm = { approved, edited -> orchestrator.confirmPendingAction(approved, edited) },
                            onSubmitFollowUp = { reply -> orchestrator.submitCommand(reply) }
                        )
                    }
                    item {
                        AgentExecutionTimelineCard(
                            steps = taskState.steps,
                            resultSummary = taskState.resultSummary,
                            lastError = taskState.lastError
                        )
                    }
                    item {
                        AgentScreenPreviewCard(
                            snapshot = screenSnapshot,
                            activeAppLabel = taskState.activeAppLabel,
                            installedAppsCount = installedAppsCount,
                            reasoningProviderName = orchestrator.reasoningProvider.capabilities.providerName,
                            ocrConsentGranted = settings.visualOcrConsent,
                            ocrRunning = ocrRunning,
                            ocrStatus = ocrStatus,
                            lastOcrText = lastOcrText,
                            onRunOcrScan = {
                                if (settings.visualOcrConsent) {
                                    orchestrator.runScreenOcrScan()
                                } else {
                                    showSettingsDialog = true
                                }
                            },
                            onAskAiWithOcr = { ocrText ->
                                viewModel.sendMessage("Analyze this captured screen text and highlight key details or actions:\n\n$ocrText")
                                viewModel.navigateTo(ScreenDestination.CHAT)
                            },
                            onSaveOcrNote = { ocrText ->
                                val titleHint = ocrText.lineSequence().firstOrNull { it.isNotBlank() }?.take(42) ?: "Screen OCR Capture"
                                viewModel.addNote(
                                    title = titleHint,
                                    content = ocrText,
                                    category = "OCR"
                                )
                            },
                            onSummarizeOcr = { orchestrator.summarizeLastOcr() },
                            onClearOcr = { orchestrator.clearOcrResult() },
                            onRefresh = {
                                permissionVersion += 1
                                orchestrator.refreshScreenSnapshot()
                            }
                        )
                    }
                    item {
                        AgentPermissionsCard(
                            accessibilityEnabled = permStatus.accessibility,
                            contactsGranted = permStatus.contacts,
                            notificationsGranted = permStatus.notifications,
                            onRequestAccessibility = { showAccessibilityDisclosure = true },
                            onRequestContacts = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                            onPickDocument = { orchestrator.triggerFilePicker() }
                        )
                    }
                    item {
                        AgentHistoryCard(
                            history = history,
                            onClearHistory = { orchestrator.clearHistory() },
                            onReplay = { cmd ->
                                commandText = cmd
                                orchestrator.replayTask(cmd)
                            }
                        )
                    }
                    item {
                        com.example.ui.components.AgentEngineDiagnosticsPanel(
                            providerName = orchestrator.reasoningProvider.capabilities.providerName,
                            planSource = taskState.planSource,
                            planConfidence = taskState.planConfidence,
                            settings = settings,
                            frameMetrics = frameMetrics,
                            onToggleCloudPlanning = { enabled ->
                                orchestrator.updateSettings { it.copy(useCloudPlanning = enabled) }
                            },
                            onToggleLiveNotification = { enabled ->
                                orchestrator.updateSettings { it.copy(liveNotificationEnabled = enabled) }
                            },
                            onEmergencyStop = { orchestrator.emergencyStop() }
                        )
                    }
                    item {
                        com.example.ui.components.AgentMemoryAndWorkflowsPanel(
                            episodes = recentEpisodes,
                            workflows = learnedWorkflows,
                            onToggleWorkflow = { id, enabled -> orchestrator.toggleLearnedWorkflow(id, enabled) },
                            onDeleteWorkflow = { id -> orchestrator.deleteLearnedWorkflow(id) },
                            onClearAll = { orchestrator.clearAllLearnedMemory() }
                        )
                    }
                    item {
                        com.example.ui.components.AMCoreStatusAndAutonomyPanel(
                            coreStatus = coreStatus,
                            activeLevel = activeAutonomyLevel,
                            emergencyHalted = emergencyHalted,
                            recentAudits = recentAudits,
                            onSelectLevel = { viewModel.setCoreAutonomyLevel(it) },
                            onEmergencyStop = { orchestrator.emergencyStop() },
                            onClearEmergencyStop = { viewModel.clearCoreEmergencyStop() }
                        )
                    }
                    item {
                        com.example.ui.components.ModelRuntimeManagementPanel(
                            snapshot = runtimeSnapshot,
                            onSelectPolicy = { viewModel.setCoreRoutingPolicy(it) },
                            onProbeAll = { viewModel.probeCoreEngines() }
                        )
                    }
                    item {
                        com.example.ui.components.UnifiedMemoryManagerPanel(
                            memories = unifiedMemories,
                            searchHits = memorySearchHits,
                            categoryPermissions = categoryPermissions,
                            onSearch = handleMemorySearch,
                            onAddMemory = handleAddMemory,
                            onToggleCategoryPermission = { cat, enabled ->
                                viewModel.amMemoryEngine.setCategoryEnabled(cat, enabled)
                            },
                            onDeleteMemory = handleDeleteMemory,
                            onExportJson = handleExportMemory,
                            statusMessage = memoryStatusMsg
                        )
                    }
                    item {
                        com.example.ui.components.ToolRegistryAndEvaluationPanel(
                            evalReport = evalReport
                        )
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            containerColor = tokens.surfaceBg,
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = tokens.accentBright) },
            title = { Text("Accessibility Service Disclosure", color = tokens.textPrimary) },
            text = {
                Text(
                    "AM AI uses the Android Accessibility API solely when you explicitly ask the agent to observe visible screen text, tap, scroll, or type inside an app. AM AI never bypasses OTPs, CAPTCHAs, biometrics, or passwords, and always pauses for your confirmation before sending messages, placing calls, or sharing files.",
                    color = tokens.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        viewModel.openAccessibilitySettings()
                    },
                    modifier = Modifier.testTag("agent_accept_accessibility_btn")
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text("Not Now", color = tokens.textMuted)
                }
            }
        )
    }

    if (showSettingsDialog) {
        AgentSettingsDialog(
            settings = settings,
            onDismiss = { showSettingsDialog = false },
            onUpdate = { orchestrator.updateSettings(it) },
            onClearSessionMemory = { orchestrator.clearSessionMemory() }
        )
    }

    if (showPresetsDialog) {
        AgentPresetsDialog(
            presets = presets,
            onAdd = { orchestrator.addPreset(it) },
            onRemove = { orchestrator.removePreset(it) },
            onReset = { orchestrator.resetPresets() },
            onDismiss = { showPresetsDialog = false }
        )
    }
}

@Composable
private fun AgentTopBar(
    agentEnabled: Boolean,
    onBack: () -> Unit,
    onToggleAgent: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Surface(color = tokens.surfaceBg, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("agent_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.textPrimary)
            }
            Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Agent Control Center",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (agentEnabled) "AUTONOMOUS ENGINE ACTIVE" else "ENGINE PAUSED",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = if (agentEnabled) SentinelEmerald else tokens.textMuted
                )
            }
            Switch(
                checked = agentEnabled,
                onCheckedChange = onToggleAgent,
                modifier = Modifier.testTag("agent_active_switch")
            )
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("agent_settings_btn")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Agent Settings", tint = tokens.textPrimary)
            }
        }
    }
}

@Composable
private fun AgentCommandCard(
    commandText: String,
    onCommandChange: (String) -> Unit,
    presets: List<String>,
    onOpenManagePresets: () -> Unit,
    isListening: Boolean,
    taskState: AgentTaskState,
    onRun: () -> Unit,
    onMicClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    cloudSyncStatus: CloudSyncStatus
) {
    val tokens = LocalJarvisTokens.current
    val statusColor = when (taskState.status) {
        AgentTaskStatus.SUCCEEDED -> SentinelEmerald
        AgentTaskStatus.UNVERIFIED -> QuantumGold
        AgentTaskStatus.FAILED -> AlertCrimson
        AgentTaskStatus.AWAITING_CONFIRMATION, AgentTaskStatus.AWAITING_CLARIFICATION -> QuantumGold
        AgentTaskStatus.EXECUTING,
        AgentTaskStatus.OBSERVING,
        AgentTaskStatus.UNDERSTANDING,
        AgentTaskStatus.PLANNING,
        AgentTaskStatus.VALIDATING,
        AgentTaskStatus.VERIFYING,
        AgentTaskStatus.RECOVERING -> tokens.accentBright
        AgentTaskStatus.PAUSED, AgentTaskStatus.PAUSED_BY_USER -> AtmosphericVioletGlow
        else -> tokens.textMuted
    }
    val (syncLabel, syncColor) = when (cloudSyncStatus) {
        CloudSyncStatus.SYNCED -> "CLOUD SYNC" to SentinelEmerald
        CloudSyncStatus.SYNCING -> "SYNCING" to tokens.accentBright
        CloudSyncStatus.PENDING -> "SYNC PENDING" to QuantumGold
        CloudSyncStatus.ERROR -> "SYNC ERR" to AlertCrimson
        else -> "LOCAL ONLY" to tokens.textMuted
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(label = taskState.status.label.uppercase(), color = statusColor, tag = "agent_status_badge")
                if (taskState.activeAppLabel.isNotBlank()) {
                    StatusPill(label = taskState.activeAppLabel, color = tokens.electricBlue, tag = "agent_active_app_chip")
                }
                Spacer(modifier = Modifier.weight(1f))
                StatusPill(label = syncLabel, color = syncColor, tag = "agent_sync_pill")
                Text(
                    taskState.language.label,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = tokens.textMuted
                )
            }

            OutlinedTextField(
                value = commandText,
                onValueChange = onCommandChange,
                placeholder = { Text("Type English, Hindi, or Hinglish task…", color = tokens.textMuted) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agent_command_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accentBright,
                    unfocusedBorderColor = tokens.glassBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                minLines = 2,
                maxLines = 4
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRun,
                    enabled = commandText.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_run_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Task")
                }
                Surface(
                    shape = CircleShape,
                    color = if (isListening) AlertCrimson.copy(alpha = 0.22f) else tokens.surfaceBg,
                    border = BorderStroke(1.dp, if (isListening) AlertCrimson else tokens.accent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMicClick)
                        .testTag("agent_mic_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isListening) "Stop voice input" else "Start push-to-talk",
                            tint = if (isListening) AlertCrimson else tokens.accentBright
                        )
                    }
                }
            }

            if (taskState.isActive ||
                taskState.status == AgentTaskStatus.PAUSED ||
                taskState.status == AgentTaskStatus.PAUSED_BY_USER ||
                taskState.status == AgentTaskStatus.AWAITING_CONFIRMATION
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (taskState.status == AgentTaskStatus.PAUSED || taskState.status == AgentTaskStatus.PAUSED_BY_USER) {
                        OutlinedButton(
                            onClick = onResume,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("agent_resume_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume")
                        }
                    } else if (taskState.isActive) {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("agent_pause_btn")
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause")
                        }
                    }
                    OutlinedButton(
                        onClick = onStop,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_stop_btn")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            } else if (
                taskState.rawCommand.isNotBlank() &&
                (taskState.status == AgentTaskStatus.FAILED ||
                    taskState.status == AgentTaskStatus.UNVERIFIED ||
                    taskState.status == AgentTaskStatus.CANCELLED)
            ) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_retry_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Last Task")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = tokens.accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenManagePresets)
                        .testTag("agent_manage_presets_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Manage command presets", tint = tokens.accentBright, modifier = Modifier.size(15.dp))
                        Text("Presets", fontSize = 11.sp, color = tokens.accentBright, fontWeight = FontWeight.SemiBold)
                    }
                }
                presets.forEachIndexed { idx, sample ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.surfaceBg,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onCommandChange(sample) }
                            .testTag("agent_sample_$idx")
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(sample, fontSize = 11.sp, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentPendingPromptsSection(
    taskState: AgentTaskState,
    onSelectCandidate: (String) -> Unit,
    onConfirm: (Boolean, String?) -> Unit,
    onSubmitFollowUp: (String) -> Unit
) {
    AnimatedVisibility(visible = taskState.pendingFollowUp != null) {
        taskState.pendingFollowUp?.let { prompt ->
            FollowUpReplyCard(
                question = prompt.question,
                slotLabel = prompt.slot.replace('_', ' ').replaceFirstChar { it.uppercase() },
                onSendReply = onSubmitFollowUp
            )
        }
    }
    AnimatedVisibility(visible = taskState.pendingCandidates.isNotEmpty()) {
        DisambiguationCard(
            question = taskState.pendingCandidateQuestion ?: "Multiple matches found. Please select one:",
            candidates = taskState.pendingCandidates,
            onSelect = onSelectCandidate
        )
    }
    AnimatedVisibility(visible = taskState.pendingConfirmation != null) {
        taskState.pendingConfirmation?.let { req ->
            ConfirmationCard(request = req, onDecision = onConfirm)
        }
    }
}

@Composable
private fun FollowUpReplyCard(
    question: String,
    slotLabel: String,
    onSendReply: (String) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var replyText by remember(question) { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_followup_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill("NEEDS $slotLabel".uppercase(), tokens.accentBright, "agent_followup_pill")
            Text(question, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("Type your reply…", color = tokens.textMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_followup_input")
                )
                Button(
                    enabled = replyText.isNotBlank(),
                    onClick = {
                        val trimmed = replyText.trim()
                        replyText = ""
                        onSendReply(trimmed)
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_followup_send_btn")
                ) {
                    Text("Send")
                }
            }
        }
    }
}

@Composable
private fun DisambiguationCard(
    question: String,
    candidates: List<AgentDisambiguationCandidate>,
    onSelect: (String) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = QuantumGold.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, QuantumGold.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = QuantumGold, modifier = Modifier.size(18.dp))
                Text(question, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            }
            candidates.forEach { cand ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surfaceBg,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(cand.id) }
                        .testTag("agent_candidate_${cand.id}")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(cand.title, color = tokens.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text(cand.subtitle, color = tokens.textMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmationCard(
    request: AgentConfirmationRequest,
    onDecision: (Boolean, String?) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var editedText by remember(request.actionId) { mutableStateOf(request.exactContent) }
    val riskColor = if (request.riskLevel == AgentRiskLevel.HIGH) AlertCrimson else QuantumGold
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = riskColor.copy(alpha = 0.10f),
        border = BorderStroke(1.5.dp, riskColor.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_confirmation_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = riskColor, modifier = Modifier.size(20.dp))
                Text("Confirmation Required", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                Spacer(modifier = Modifier.weight(1f))
                StatusPill(label = request.riskLevel.label.uppercase(), color = riskColor, tag = "agent_confirm_risk_pill")
            }
            Text("App: ${request.appLabel}  •  Target: ${request.recipientOrTarget}", fontSize = 12.sp, color = tokens.textMuted)
            if (request.editableContent) {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text("Exact content to send") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_confirm_edit_input"),
                    minLines = 2
                )
            } else {
                Text(request.exactContent, color = tokens.textPrimary, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onDecision(false, null) },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_cancel_confirm_btn")
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onDecision(true, if (request.editableContent) editedText else null) },
                    colors = ButtonDefaults.buttonColors(containerColor = SentinelEmerald),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_confirm_btn")
                ) {
                    Text("Confirm")
                }
            }
        }
    }
}

@Composable
private fun AgentExecutionTimelineCard(
    steps: List<AgentStepRecord>,
    resultSummary: String?,
    lastError: String?
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_timeline_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Action Execution Timeline", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            if (!resultSummary.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(10.dp), color = tokens.surfaceBg, modifier = Modifier.fillMaxWidth()) {
                    Text(resultSummary, modifier = Modifier.padding(10.dp), fontSize = 12.sp, color = tokens.textPrimary)
                }
            }
            if (!lastError.isNullOrBlank() && lastError != resultSummary) {
                Surface(shape = RoundedCornerShape(10.dp), color = AlertCrimson.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                    Text(lastError, modifier = Modifier.padding(10.dp), fontSize = 12.sp, color = AlertCrimson)
                }
            }
            if (steps.isEmpty()) {
                Text("No task steps running yet. Submit a command above.", fontSize = 12.sp, color = tokens.textMuted)
            } else {
                steps.forEachIndexed { idx, step ->
                    val (icon, tint) = when (step.status) {
                        StepVerificationStatus.VERIFIED -> Icons.Default.CheckCircle to SentinelEmerald
                        StepVerificationStatus.UNVERIFIED -> Icons.Default.Warning to QuantumGold
                        StepVerificationStatus.FAILED -> Icons.Default.ErrorOutline to AlertCrimson
                        StepVerificationStatus.BLOCKED -> Icons.Default.Block to AlertCrimson
                        StepVerificationStatus.AWAITING_USER -> Icons.Default.Warning to QuantumGold
                        StepVerificationStatus.RUNNING -> Icons.Default.PlayArrow to tokens.accentBright
                        else -> Icons.Default.RocketLaunch to tokens.textMuted
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.surfaceBg.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(icon, contentDescription = step.status.name, tint = tint, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${idx + 1}. ${step.action.description}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Text(
                                "${step.action.riskLevel.label}  •  ${step.status.name}${if (step.durationMs > 0) "  •  ${step.durationMs}ms" else ""}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = tint
                            )
                            if (step.detail.isNotBlank()) {
                                Text(step.detail, fontSize = 11.sp, color = tokens.textMuted)
                            }
                            if (step.verificationNote.isNotBlank()) {
                                Text("Check: ${step.verificationNote}", fontSize = 10.sp, color = tokens.accentBright)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentScreenPreviewCard(
    snapshot: ScreenContext?,
    activeAppLabel: String,
    installedAppsCount: Int,
    reasoningProviderName: String,
    ocrConsentGranted: Boolean,
    ocrRunning: Boolean,
    ocrStatus: String?,
    lastOcrText: String?,
    onRunOcrScan: () -> Unit,
    onAskAiWithOcr: (String) -> Unit,
    onSaveOcrNote: (String) -> Unit,
    onSummarizeOcr: () -> Unit,
    onClearOcr: () -> Unit,
    onRefresh: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val context = LocalContext.current
    var ocrActionFeedback by remember(lastOcrText) { mutableStateOf<String?>(null) }
    val extractedEntities = remember(lastOcrText) {
        if (lastOcrText.isNullOrBlank()) emptyList()
        else OcrActionParser.extractEntities(lastOcrText)
    }
    val copyToClipboard: (String, String) -> Unit = { label, value ->
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        }
        ocrActionFeedback = "Copied $label"
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_screen_preview_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Visibility, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Live Screen Context & OCR", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("agent_refresh_screen_btn")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh screen snapshot", tint = tokens.accentBright)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                StatusPill("$installedAppsCount APPS VISIBLE", SentinelEmerald, "agent_apps_count_pill")
                StatusPill(reasoningProviderName.uppercase(), tokens.accentBright, "agent_reasoning_pill")
                StatusPill(
                    label = when {
                        ocrRunning -> "OCR SCANNING…"
                        ocrConsentGranted -> "ML KIT OCR READY"
                        else -> "OCR CONSENT OFF"
                    },
                    color = when {
                        ocrRunning -> QuantumGold
                        ocrConsentGranted -> SentinelEmerald
                        else -> tokens.textMuted
                    },
                    tag = "agent_ocr_status_pill"
                )
            }
            if (snapshot == null) {
                Text(
                    if (activeAppLabel.isNotBlank()) "Accessibility snapshot unavailable (active app: $activeAppLabel). Enable Accessibility Service for live screen observation."
                    else "Accessibility snapshot unavailable. Enable AM AI Accessibility Service or refresh when active.",
                    fontSize = 12.sp,
                    color = tokens.textMuted
                )
            } else {
                Text(snapshot.toSummaryLine(), fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = tokens.accentBright)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (snapshot.isLoading) StatusPill("LOADING", QuantumGold, "agent_scr_loading")
                    if (snapshot.hasVisibleError) StatusPill("ERROR VISIBLE", AlertCrimson, "agent_scr_error")
                    if (snapshot.isPermissionDialog) StatusPill("PERMISSION DIALOG", QuantumGold, "agent_scr_perm")
                    if (snapshot.hasOtpOrPasswordPrompt) StatusPill("PROTECTED INPUT", AlertCrimson, "agent_scr_otp")
                    if (snapshot.hasUntrustedInjectionFlag) StatusPill("INJECTION FILTERED", AlertCrimson, "agent_scr_inj")
                }
                if (snapshot.visibleText.isNotEmpty()) {
                    HorizontalDivider(color = tokens.glassBorder)
                    Text(
                        snapshot.visibleText.take(6).joinToString(" • "),
                        fontSize = 11.sp,
                        color = tokens.textMuted,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                enabled = !ocrRunning,
                onClick = onRunOcrScan,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("agent_run_ocr_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        ocrRunning -> "Scanning Screen OCR…"
                        ocrConsentGranted -> "Scan Screen with On-Device OCR"
                        else -> "Enable OCR Consent in Settings"
                    }
                )
            }
            if (!ocrStatus.isNullOrBlank()) {
                Text(
                    text = ocrStatus,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = if (ocrConsentGranted) tokens.accentBright else QuantumGold,
                    modifier = Modifier.testTag("agent_ocr_status_text")
                )
            }
            if (!lastOcrText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.surfaceBg,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_ocr_result_box")
                ) {
                    Text(
                        text = lastOcrText.take(600),
                        modifier = Modifier.padding(10.dp),
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = tokens.textPrimary,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { copyToClipboard("OCR text", lastOcrText) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_ocr_copy_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onAskAiWithOcr(lastOcrText) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_ocr_ask_ai_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ask AI", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onSaveOcrNote(lastOcrText)
                            ocrActionFeedback = "Saved OCR capture to Notes"
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_ocr_save_note_btn")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Note", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onSummarizeOcr()
                            ocrActionFeedback = "Requested Agent summary"
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_ocr_summarize_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Summarize", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onClearOcr,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_ocr_clear_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear", fontSize = 12.sp)
                    }
                }
                if (extractedEntities.isNotEmpty()) {
                    Text(
                        text = "DETECTED ACTIONS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = tokens.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        extractedEntities.forEachIndexed { idx, entity ->
                            OcrEntityChip(
                                entity = entity,
                                tag = "agent_ocr_entity_${entity.type.name.lowercase()}_$idx",
                                onClick = {
                                    when (entity.type) {
                                        OcrEntityType.URL -> {
                                            val launched = runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(entity.value))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.isSuccess
                                            ocrActionFeedback = if (launched) "Opening link…" else "No browser available"
                                        }
                                        OcrEntityType.EMAIL -> {
                                            val launched = runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${entity.value}"))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.isSuccess
                                            if (!launched) copyToClipboard("email", entity.value)
                                        }
                                        OcrEntityType.PHONE -> {
                                            val launched = runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entity.value}"))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.isSuccess
                                            if (!launched) copyToClipboard("phone", entity.value)
                                        }
                                        OcrEntityType.DATE_TIME -> {
                                            copyToClipboard("date/time", entity.value)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                if (!ocrActionFeedback.isNullOrBlank()) {
                    Text(
                        text = ocrActionFeedback.orEmpty(),
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = SentinelEmerald,
                        modifier = Modifier.testTag("agent_ocr_action_feedback")
                    )
                }
            }
        }
    }
}

@Composable
private fun OcrEntityChip(
    entity: OcrEntity,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val (icon, tint, prefix) = when (entity.type) {
        OcrEntityType.URL -> Triple(Icons.Default.Link, tokens.accentBright, "Open")
        OcrEntityType.EMAIL -> Triple(Icons.Default.Email, SentinelEmerald, "Email")
        OcrEntityType.PHONE -> Triple(Icons.Default.Phone, QuantumGold, "Call")
        OcrEntityType.DATE_TIME -> Triple(Icons.Default.Schedule, AtmosphericVioletGlow, "Copy")
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = "$prefix: ${entity.displayLabel}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AgentPermissionsCard(
    accessibilityEnabled: Boolean,
    contactsGranted: Boolean,
    notificationsGranted: Boolean,
    onRequestAccessibility: () -> Unit,
    onRequestContacts: () -> Unit,
    onPickDocument: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Permissions & Safe Document Access", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            PermissionStatusRow("Accessibility Service", accessibilityEnabled, "Enable", onRequestAccessibility, "agent_perm_accessibility_btn")
            PermissionStatusRow("Contacts Lookup", contactsGranted, "Grant", onRequestContacts, "agent_perm_contacts_btn")
            PermissionStatusRow("Notifications", notificationsGranted, "Check", onRequestAccessibility, "agent_perm_notif_btn")
            OutlinedButton(
                onClick = onPickDocument,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("agent_pick_file_btn")
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Select Document via Android SAF")
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    tag: String
) {
    val tokens = LocalJarvisTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (granted) SentinelEmerald else QuantumGold)
        )
        Text(label, fontSize = 13.sp, color = tokens.textPrimary, modifier = Modifier.weight(1f))
        if (granted) {
            Text("READY", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = SentinelEmerald)
        } else {
            TextButton(
                onClick = onAction,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag(tag)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun AgentHistoryCard(
    history: List<AgentTaskEntity>,
    onClearHistory: () -> Unit,
    onReplay: (String) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Task History", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    IconButton(onClick = onClearHistory, modifier = Modifier.testTag("agent_clear_history_btn")) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Clear agent task history", tint = AlertCrimson)
                    }
                }
            }
            if (history.isEmpty()) {
                Text("No completed tasks recorded yet.", fontSize = 12.sp, color = tokens.textMuted)
            } else {
                history.take(8).forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.surfaceBg.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val isWebTask = item.id.startsWith("web_") || item.activeApp.startsWith("WEB • ")
                            val itemStatusColor = when (item.status) {
                                "SUCCEEDED" -> SentinelEmerald
                                "FAILED", "CANCELLED" -> AlertCrimson
                                else -> QuantumGold
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(item.status, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = itemStatusColor)
                                StatusPill(
                                    label = if (isWebTask) "WEB" else "ANDROID",
                                    color = if (isWebTask) tokens.electricBlue else tokens.accentBright,
                                    tag = "agent_history_platform_$idx"
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(dateFmt.format(Date(item.finishedAt)), fontSize = 10.sp, color = tokens.textMuted)
                            }
                            Text(item.rawCommand, fontSize = 12.sp, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.resultSummary.isNotBlank()) {
                                Text(item.resultSummary, fontSize = 11.sp, color = tokens.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(
                            onClick = { onReplay(item.rawCommand) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("agent_replay_$idx")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Replay task", tint = tokens.accentBright)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentPresetsDialog(
    presets: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var newPreset by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = tokens.surfaceBg,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 540.dp)
                .testTag("agent_presets_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Editable Command Presets", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPreset,
                        onValueChange = { newPreset = it },
                        placeholder = { Text("Add a command preset…", color = tokens.textMuted) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("agent_preset_input")
                    )
                    Button(
                        enabled = newPreset.isNotBlank(),
                        onClick = {
                            onAdd(newPreset.trim())
                            newPreset = ""
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_preset_add_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add preset", modifier = Modifier.size(18.dp))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tokens.glassBg, RoundedCornerShape(10.dp))
                                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item, fontSize = 12.sp, color = tokens.textPrimary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(
                                onClick = { onRemove(item) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("agent_preset_delete_$idx")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove preset", tint = AlertCrimson, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_preset_reset_btn")
                    ) {
                        Text("Reset Defaults", color = tokens.textMuted)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("agent_preset_done_btn")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentSettingsDialog(
    settings: AgentSettings,
    onDismiss: () -> Unit,
    onUpdate: ((AgentSettings) -> AgentSettings) -> Unit,
    onClearSessionMemory: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var ollamaInput by remember(settings.ollamaBaseUrl) { mutableStateOf(settings.ollamaBaseUrl) }
    var ollamaModelInput by remember(settings.ollamaModel) { mutableStateOf(settings.ollamaModel) }
    val urlInvalid = ollamaInput.isNotBlank() && OllamaReasoningProvider.normalizeBaseUrl(ollamaInput) == null
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = tokens.surfaceBg,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Agent Settings", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Confirm Medium-Risk Actions", modifier = Modifier.weight(1f), color = tokens.textPrimary, fontSize = 13.sp)
                    Switch(
                        checked = settings.confirmMediumRisk,
                        onCheckedChange = { v -> onUpdate { it.copy(confirmMediumRisk = v) } },
                        modifier = Modifier.testTag("agent_setting_confirm_medium")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Spoken Agent Responses", modifier = Modifier.weight(1f), color = tokens.textPrimary, fontSize = 13.sp)
                    Switch(
                        checked = settings.voiceFeedbackEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(voiceFeedbackEnabled = v) } },
                        modifier = Modifier.testTag("agent_setting_voice_feedback")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Visual OCR Fallback Consent", modifier = Modifier.weight(1f), color = tokens.textPrimary, fontSize = 13.sp)
                    Switch(
                        checked = settings.visualOcrConsent,
                        onCheckedChange = { v -> onUpdate { it.copy(visualOcrConsent = v) } },
                        modifier = Modifier.testTag("agent_setting_ocr_consent")
                    )
                }
                Text("Max Steps Per Task: ${settings.maxStepsPerTask}", fontSize = 12.sp, color = tokens.textMuted)
                Slider(
                    value = settings.maxStepsPerTask.toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(maxStepsPerTask = v.toInt()) } },
                    valueRange = 4f..24f
                )
                Text("Step Timeout: ${settings.stepTimeoutMs / 1000}s", fontSize = 12.sp, color = tokens.textMuted)
                Slider(
                    value = (settings.stepTimeoutMs / 1000L).toFloat(),
                    onValueChange = { v -> onUpdate { it.copy(stepTimeoutMs = v.toLong() * 1000L) } },
                    valueRange = 5f..30f
                )
                OutlinedTextField(
                    value = ollamaInput,
                    onValueChange = { ollamaInput = it },
                    label = { Text("Optional Local Ollama URL") },
                    placeholder = { Text("http://192.168.1.x:11434") },
                    isError = urlInvalid,
                    supportingText = {
                        if (urlInvalid) {
                            Text("Enter a valid http:// or https:// host URL without credentials.")
                        } else {
                            Text("Used for local summaries; falls back offline automatically.")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_setting_ollama_url")
                )
                OutlinedTextField(
                    value = ollamaModelInput,
                    onValueChange = { ollamaModelInput = it },
                    label = { Text("Ollama Model") },
                    placeholder = { Text("llama3.2:3b") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_setting_ollama_model")
                )
                OutlinedButton(
                    onClick = onClearSessionMemory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("agent_clear_memory_btn")
                ) {
                    Text("Clear Short-Term Session Memory")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        enabled = !urlInvalid,
                        onClick = {
                            onUpdate {
                                it.copy(
                                    ollamaBaseUrl = ollamaInput.trim(),
                                    ollamaModel = ollamaModelInput.trim().ifBlank { OllamaReasoningProvider.DEFAULT_MODEL }
                                )
                            }
                            onDismiss()
                        },
                        modifier = Modifier.testTag("agent_settings_done_btn")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color, tag: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
