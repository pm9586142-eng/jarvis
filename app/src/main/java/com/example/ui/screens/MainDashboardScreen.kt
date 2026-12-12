package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.preferences.CoreVisualMode
import com.example.data.preferences.DashboardLayoutMode
import com.example.media.YouTubePlaybackStatus
import com.example.ui.DailyBriefingState
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.SharedAiState
import com.example.ui.components.ActiveAgentsCommandPanel
import com.example.ui.components.AiCoreOverviewPanel
import com.example.ui.components.AmReactor12SectorCanvas
import com.example.ui.components.CockpitTopStrip
import com.example.ui.components.CommandCenterBottomBar
import com.example.ui.components.CommandCenterDrawerContent
import com.example.ui.components.CommandCenterQuickActionBar
import com.example.ui.components.CommandNotificationsDialog
import com.example.ui.components.CommandSearchDialog
import com.example.ui.components.CosmicHudThemeAndLayoutBar
import com.example.ui.components.HologramSphere3DCanvas
import com.example.ui.components.JarvisHeader
import com.example.ui.components.LiveIntelligenceFeedPanel
import com.example.ui.components.LlmStatusAndroidPanel
import com.example.ui.components.MemoryInsightsAndroidPanel
import com.example.ui.components.MissionTimelinePanel
import com.example.ui.components.NeuralGlassCard
import com.example.ui.components.QuickCommandsPanel
import com.example.ui.components.QuickNewTaskDialog
import com.example.ui.components.StartupDailySummaryCard
import com.example.ui.components.SystemMonitorAndroidPanel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import com.example.ui.theme.SynapticSpark
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun MainDashboardScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val tokens = LocalJarvisTokens.current

    val telemetry by viewModel.telemetry.collectAsState()
    val language by viewModel.selectedLanguage.collectAsState()
    val securityReport by viewModel.securityReport.collectAsState()
    val isListening by viewModel.voiceManager.isListening.collectAsState()
    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsState()
    val audioLevel by viewModel.voiceManager.audioRmsLevel.collectAsState()
    val dailyBriefing by viewModel.dailyBriefing.collectAsState()
    val startupSummaryDismissed by viewModel.startupSummaryDismissed.collectAsState()
    val userPrefs by viewModel.userPreferences.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val conversations by viewModel.allConversations.collectAsState()
    val securityLogs by viewModel.securityLogs.collectAsState()
    val activeAgent by viewModel.selectedAgent.collectAsState()
    val multiProviderStatus by viewModel.aiRepository.multiProviderStatus.collectAsState()
    val localModelInstalled by viewModel.liteRtLmManager.isModelInstalled.collectAsState()
    val localModelName by viewModel.liteRtLmManager.loadedModelName.collectAsState()
    val sharedAiState by viewModel.sharedAiState.collectAsState()
    val ecosystemConfig by viewModel.ecosystemConfig.collectAsState()
    val isSyncingConfig by viewModel.isSyncingConfig.collectAsState()
    val pendingAttachment by viewModel.pendingAttachment.collectAsState()
    val attachmentError by viewModel.attachmentError.collectAsState()
    val youTubeState by viewModel.youTubeState.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val signedInUser = authState.user

    var chatDraft by remember { mutableStateOf("") }
    var showNewTaskDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.markMicPermissionDenied(false)
            viewModel.startVoiceListening()
        } else {
            viewModel.markMicPermissionDenied(true)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.attachUri(uri)
        }
    }

    val handleVoiceActivation: () -> Unit = {
        when {
            isSpeaking -> viewModel.stopSpeaking()
            isListening -> viewModel.stopVoiceListening()
            else -> {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    viewModel.startVoiceListening()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val submitCenterPrompt: () -> Unit = {
        val clean = chatDraft.trim()
        if (clean.isNotEmpty() || pendingAttachment != null) {
            val promptToSend = clean.ifBlank {
                "Analyze attached file: ${pendingAttachment?.name ?: "document"}"
            }
            chatDraft = ""
            viewModel.sendMessage(promptToSend)
            viewModel.navigateTo(ScreenDestination.CHAT)
        }
    }

    val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val sirGreeting = remember(currentHour) {
        when (currentHour) {
            in 5..11 -> "Good morning,"
            in 12..16 -> "Good afternoon,"
            else -> "Good evening,"
        }
    }

    var focusActive by remember { mutableStateOf(false) }
    var focusSecondsLeft by remember { mutableIntStateOf(600) }
    var actionToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focusActive) {
        if (!focusActive) return@LaunchedEffect
        while (focusActive && focusSecondsLeft > 0) {
            delay(1000L)
            focusSecondsLeft -= 1
        }
        if (focusSecondsLeft <= 0) {
            focusActive = false
            focusSecondsLeft = 600
        }
    }

    LaunchedEffect(actionToast) {
        if (actionToast != null) {
            delay(4000L)
            actionToast = null
        }
    }

    val triggerFocusTimer: () -> Unit = {
        focusActive = true
        focusSecondsLeft = 600
        viewModel.speakOpenJarvisText("10-Minute Focus Mode initiated, Sir.")
        actionToast = "10-Minute Focus Mode Active — Locked in"
    }

    val triggerSaveIdea: () -> Unit = {
        val timeStr = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        viewModel.addTask(
            title = "Idea: AM AI Cosmic Brainwave Idea ($timeStr)",
            description = "Captured via AM AI Quick Idea Trigger",
            dueTime = "Today",
            priority = "HIGH",
            category = "IDEA"
        )
        actionToast = "Idea saved to Tasks & Memory Vault!"
    }

    val pendingTasks = remember(tasks) { tasks.filter { !it.isCompleted } }
    val criticalLogs = remember(securityLogs) { securityLogs.filter { it.severity == "CRITICAL" } }
    val statusLabel = when {
        securityReport.defconLevel == 1 -> "LOCKDOWN"
        !telemetry.isConnected -> "OFFLINE"
        !viewModel.isGeminiReady -> "KEY NEEDED"
        else -> "OPTIMAL"
    }
    val statusHealthy = securityReport.defconLevel != 1 && telemetry.isConnected

    val stars = remember {
        val rng = Random(88)
        List(64) { Triple(rng.nextFloat(), rng.nextFloat(), 0.8f + rng.nextFloat() * 1.8f) }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "cosmic_bg")
    val starTwinkle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "twinkle"
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            CommandCenterDrawerContent(
                currentScreen = ScreenDestination.DASHBOARD,
                onSelectDestination = { dest -> viewModel.navigateTo(dest) },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.screenBg)
        ) {
            // Subtle deep midnight cosmic atmosphere & starfield
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tokens.accentBright.copy(alpha = if (tokens.isLight) 0.08f else 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, h * 0.34f),
                        radius = w * 0.80f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AtmosphericVioletGlow.copy(alpha = if (tokens.isLight) 0.05f else 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.16f, h * 0.72f),
                        radius = w * 0.62f
                    )
                )
                if (!tokens.isLight) {
                    for ((idx, s) in stars.withIndex()) {
                        val alpha = (0.22f + 0.48f * sin(starTwinkle + idx)).coerceIn(0.1f, 0.82f)
                        drawCircle(
                            color = if (idx % 2 == 0) tokens.accentBright.copy(alpha = alpha) else SynapticSpark.copy(alpha = alpha),
                            radius = s.third,
                            center = Offset(s.first * w, s.second * h)
                        )
                    }
                }
            }

            if (userPrefs.dashboardLayoutMode == DashboardLayoutMode.CLASSIC) {
                // Classic layout option preserved when user selects CLASSIC layout mode
                ClassicDashboardLayout(
                    viewModel = viewModel,
                    telemetry = telemetry,
                    language = language,
                    securityReport = securityReport,
                    isListening = isListening,
                    audioLevel = audioLevel,
                    dailyBriefing = dailyBriefing,
                    startupSummaryDismissed = startupSummaryDismissed,
                    userPrefs = userPrefs,
                    memoriesCount = memories.size,
                    tasks = tasks,
                    conversations = conversations,
                    securityLogs = securityLogs,
                    pendingTasks = pendingTasks,
                    criticalLogsCount = criticalLogs.size,
                    statusLabel = statusLabel,
                    statusHealthy = statusHealthy,
                    multiProviderStatus = multiProviderStatus,
                    localModelInstalled = localModelInstalled,
                    localModelName = localModelName,
                    sharedAiState = sharedAiState,
                    ecosystemVersion = "v${ecosystemConfig.version}",
                    isSyncingConfig = isSyncingConfig,
                    greeting = if (signedInUser != null) "$sirGreeting ${signedInUser.displayName}." else "$sirGreeting Sir.",
                    userInitials = signedInUser?.initials() ?: "AM",
                    handleMicToggle = handleVoiceActivation,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenSearch = { showSearchDialog = true },
                    onOpenNotifications = { showNotificationsDialog = true },
                    onOpenProfile = { showProfileDialog = true },
                    onOpenNewTask = { showNewTaskDialog = true }
                )
            } else {
                // NEW CENTER-FOCUSED COSMIC INTELLIGENCE DASHBOARD
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    // A. Minimal Cinematic Header (Home Only)
                    HomeMinimalHeader(
                        isConnected = telemetry.isConnected,
                        isAiReady = viewModel.isGeminiReady,
                        userInitials = signedInUser?.initials() ?: "AM",
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenPhoneBridge = { viewModel.openPhoneBridgeDialog() },
                        onOpenSettings = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                        onOpenProfile = { showProfileDialog = true }
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val isWide = maxWidth >= 820.dp
                        val isShortcutsWide = maxWidth >= 560.dp
                        val scrollState = rememberScrollState()

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Spacer(modifier = Modifier.height(2.dp))

                            // Core Visual Mode Pill Toggle (Arc Reactor / 3D Hologram)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(tokens.glassBg.copy(alpha = 0.72f))
                                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(999.dp))
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CoreVisualMode.entries.forEach { mode ->
                                    val selected = userPrefs.coreVisualMode == mode
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 36.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                if (selected) tokens.accent.copy(alpha = 0.22f) else Color.Transparent
                                            )
                                            .clickable { viewModel.updateCoreVisualMode(mode) }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                            .testTag("core_visual_${mode.key}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.label,
                                            color = if (selected) tokens.accentBright else tokens.textMuted,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                }
                            }

                            // B & C. Central Holographic Core + Dynamic Greeting Callout
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 920.dp)
                                    .testTag("hero_command_core_card"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isWide) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier.size(260.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CentralReactorView(
                                                coreVisualMode = userPrefs.coreVisualMode,
                                                sharedAiState = sharedAiState,
                                                audioLevel = audioLevel,
                                                onCoreTap = handleVoiceActivation,
                                                onSectorSelected = { dest -> viewModel.navigateTo(dest) }
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(24.dp))
                                        HomeGreetingCallout(
                                            greetingLine = sirGreeting,
                                            modifier = Modifier.widthIn(max = 300.dp)
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(228.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CentralReactorView(
                                                coreVisualMode = userPrefs.coreVisualMode,
                                                sharedAiState = sharedAiState,
                                                audioLevel = audioLevel,
                                                onCoreTap = handleVoiceActivation,
                                                onSectorSelected = { dest -> viewModel.navigateTo(dest) }
                                            )
                                        }
                                        HomeGreetingCallout(
                                            greetingLine = sirGreeting,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .widthIn(max = 360.dp)
                                        )
                                    }
                                }
                            }

                            // D. Prominent Voice Activation Control with Flanking Equalizer
                            VoiceActivationPillRow(
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                sharedAiState = sharedAiState,
                                audioLevel = audioLevel,
                                onActivateOrStop = handleVoiceActivation
                            )

                            // E. Central Premium Chat Input Bar
                            CentralHomeChatComposer(
                                draft = chatDraft,
                                onDraftChange = { chatDraft = it },
                                pendingAttachmentName = pendingAttachment?.name,
                                attachmentError = attachmentError,
                                isListening = isListening,
                                onClearAttachment = { viewModel.clearPendingAttachment() },
                                onDismissError = { viewModel.clearAttachmentError() },
                                onAttachClick = {
                                    documentPickerLauncher.launch(
                                        arrayOf(
                                            "image/*",
                                            "application/pdf",
                                            "text/plain",
                                            "text/markdown",
                                            "text/csv",
                                            "application/json"
                                        )
                                    )
                                },
                                onMicClick = handleVoiceActivation,
                                onSendClick = submitCenterPrompt
                            )

                            // 4. Compact Quick Access Shortcuts (exact 4 items)
                            HomeQuickAccessShortcuts(
                                isWide = isWide || isShortcutsWide,
                                onOpenAmPlayer = { viewModel.navigateTo(ScreenDestination.YOUTUBE_MEDIA) },
                                onOpenBrowser = { viewModel.navigateTo(ScreenDestination.AUTOMATION_HUB) },
                                onOpenMemory = { viewModel.navigateTo(ScreenDestination.MEMORY_VAULT) },
                                onOpenTasks = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) }
                            )

                            // 4b. Customizable Quick Commands Bar
                            CommandCenterQuickActionBar(
                                actions = userPrefs.quickActions,
                                onExecuteAction = { action ->
                                    actionToast = viewModel.executeQuickAction(action)
                                },
                                onSaveActions = { updated ->
                                    viewModel.updateQuickActions(updated)
                                },
                                onResetDefaults = {
                                    viewModel.resetQuickActions()
                                }
                            )

                            Spacer(modifier = Modifier.weight(1f, fill = false))

                            // 5. Minimal System Status Strip (Real State Only)
                            HomeSystemStatusStrip(
                                isConnected = telemetry.isConnected,
                                isAiReady = viewModel.isGeminiReady,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                memoryCount = memories.size,
                                youTubeStatus = youTubeState.status
                            )
                        }

                        // Floating Quick Action Buttons: Focus Mode & Save Idea
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            // 10-Minute Focus Mode Floating Button
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (focusActive) QuantumGold.copy(alpha = 0.25f)
                                        else tokens.surfaceBg.copy(alpha = 0.92f)
                                    )
                                    .border(
                                        1.dp,
                                        if (focusActive) QuantumGold else tokens.accent.copy(alpha = 0.45f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { triggerFocusTimer() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("float_focus_timer_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Alarm,
                                    contentDescription = "Focus Mode Timer",
                                    tint = if (focusActive) QuantumGold else tokens.accentBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (focusActive) {
                                        val m = focusSecondsLeft / 60
                                        val s = focusSecondsLeft % 60
                                        "FOCUS: $m:${if (s < 10) "0" else ""}$s"
                                    } else "10m Focus",
                                    color = if (focusActive) QuantumGold else tokens.accentBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            // Save Current Idea Floating Button
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.surfaceBg.copy(alpha = 0.92f))
                                    .border(
                                        1.dp,
                                        SynapticSpark.copy(alpha = 0.45f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { triggerSaveIdea() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("float_save_idea_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Save Idea",
                                    tint = SynapticSpark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Save Idea",
                                    color = SynapticSpark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        // Floating Action Toast Banner
                        if (actionToast != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.glassBg.copy(alpha = 0.95f))
                                    .border(1.dp, tokens.accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("action_toast_banner")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = tokens.accentBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = actionToast.orEmpty(),
                                        color = tokens.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewTaskDialog) {
        QuickNewTaskDialog(
            onDismiss = { showNewTaskDialog = false },
            onSave = { title, due, priority ->
                viewModel.addTask(
                    title = title,
                    description = "Created via Command Center",
                    dueTime = due.ifBlank { "Today" },
                    priority = priority,
                    category = "TASK"
                )
                showNewTaskDialog = false
            }
        )
    }

    if (showSearchDialog) {
        CommandSearchDialog(
            tasks = tasks,
            memoriesCount = memories.size,
            onNavigate = { dest ->
                showSearchDialog = false
                viewModel.navigateTo(dest)
            },
            onDismiss = { showSearchDialog = false }
        )
    }

    if (showNotificationsDialog) {
        CommandNotificationsDialog(
            pendingTasks = pendingTasks.take(5),
            securityLogs = securityLogs.take(4),
            onOpenPlanner = {
                showNotificationsDialog = false
                viewModel.navigateTo(ScreenDestination.PRODUCTIVITY)
            },
            onOpenSecurity = {
                showNotificationsDialog = false
                viewModel.navigateTo(ScreenDestination.SECURITY)
            },
            onDismiss = { showNotificationsDialog = false }
        )
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = tokens.surfaceBg,
            title = {
                Text(
                    "USER INFO • AM AI",
                    color = tokens.accentBright,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (signedInUser != null) {
                        Text(
                            "Name: ${signedInUser.displayName}",
                            color = tokens.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Email: ${signedInUser.email.ifBlank { "Not linked" }}",
                            color = tokens.accentBright,
                            fontSize = 12.sp
                        )
                        Text(
                            "Joined: ${signedInUser.formattedJoinedDate()}",
                            color = tokens.textMuted,
                            fontSize = 12.sp
                        )
                        Text(
                            "Account Status: ${if (signedInUser.emailVerified) "Verified" else "Pending"} (${signedInUser.authProviders.joinToString(", ").uppercase()})",
                            color = SentinelEmerald,
                            fontSize = 12.sp
                        )
                    } else {
                        Text(
                            "Sign in with Google or Email to sync your AM AI profile, personalized greetings, and joined date.",
                            color = tokens.textPrimary,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        "Orchestrator: ${activeAgent.codename} • Security DEFCON ${securityReport.defconLevel}",
                        color = tokens.textMuted,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showProfileDialog = false
                        viewModel.navigateTo(ScreenDestination.PROFILE)
                    }
                ) { Text("Open Profile") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showProfileDialog = false
                            viewModel.navigateTo(ScreenDestination.ECOSYSTEM_DIAGNOSTICS)
                        }
                    ) { Text("Diagnostics", color = tokens.textMuted) }
                    TextButton(
                        onClick = {
                            showProfileDialog = false
                            if (signedInUser != null) {
                                viewModel.logoutUser()
                            } else {
                                viewModel.navigateTo(ScreenDestination.AUTH)
                            }
                        }
                    ) {
                        Text(
                            if (signedInUser != null) "Log Out" else "Sign In",
                            color = QuantumGold
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun HomeMinimalHeader(
    isConnected: Boolean,
    isAiReady: Boolean,
    userInitials: String = "AM",
    onOpenDrawer: () -> Unit,
    onOpenPhoneBridge: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val dotColor = when {
        !isConnected -> AlertCrimson
        isAiReady -> SentinelEmerald
        else -> QuantumGold
    }
    val statusText = when {
        !isConnected -> "Offline"
        isAiReady -> "System Online"
        else -> "Standby"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("home_minimal_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.glassBg.copy(alpha = 0.7f))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                    .testTag("header_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Open navigation menu",
                    tint = tokens.accentBright
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(dotColor.copy(alpha = 0.12f))
                    .border(1.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("home_connection_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(dotColor, CircleShape)
                )
                Text(
                    text = statusText,
                    color = dotColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = tokens.textPrimary)) { append("AM ") }
                    withStyle(SpanStyle(color = tokens.accentBright)) { append("AI") }
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.5.sp
            )
            Text(
                text = "COSMIC INTELLIGENCE",
                color = tokens.textMuted,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.6.sp
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onOpenPhoneBridge,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.glassBg.copy(alpha = 0.7f))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                    .testTag("home_phone_bridge_shortcut")
            ) {
                Icon(
                    imageVector = Icons.Default.Smartphone,
                    contentDescription = "Connect Phone",
                    tint = tokens.accentBright,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.glassBg.copy(alpha = 0.7f))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                    .testTag("home_settings_shortcut")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = tokens.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenProfile,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = 0.16f))
                    .border(1.dp, tokens.accentBright.copy(alpha = 0.45f), CircleShape)
                    .testTag("home_profile_btn")
            ) {
                if (userInitials != "AM") {
                    Text(
                        text = userInitials,
                        color = tokens.accentBright,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "User Info",
                        tint = tokens.accentBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CentralReactorView(
    coreVisualMode: CoreVisualMode,
    sharedAiState: SharedAiState,
    audioLevel: Float,
    onCoreTap: () -> Unit,
    onSectorSelected: (ScreenDestination) -> Unit
) {
    if (coreVisualMode == CoreVisualMode.HOLOGRAM_3D) {
        HologramSphere3DCanvas(
            sharedAiState = sharedAiState,
            audioPulse = audioLevel,
            modifier = Modifier.fillMaxSize(),
            onCoreTap = onCoreTap
        )
    } else {
        AmReactor12SectorCanvas(
            sharedAiState = sharedAiState,
            audioPulse = audioLevel,
            modifier = Modifier.fillMaxSize(),
            onSectorSelected = { dest, _ -> onSectorSelected(dest) },
            onCoreTap = onCoreTap
        )
    }
}

@Composable
private fun HomeGreetingCallout(
    greetingLine: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.glassBg.copy(alpha = 0.84f))
            .border(1.dp, tokens.accentBright.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("home_greeting_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = tokens.textPrimary)) { append("$greetingLine ") }
                withStyle(SpanStyle(color = tokens.accentBright)) { append("Sir.") }
            },
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "I am AM AI.\nHow can I help you today?",
            color = tokens.textPrimary.copy(alpha = 0.88f),
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun VoiceActivationPillRow(
    isListening: Boolean,
    isSpeaking: Boolean,
    sharedAiState: SharedAiState,
    audioLevel: Float,
    onActivateOrStop: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val activeTint = when {
        isListening -> SentinelEmerald
        isSpeaking -> AtmosphericVioletGlow
        sharedAiState == SharedAiState.THINKING -> QuantumGold
        else -> tokens.accentBright
    }
    val label = when {
        isListening -> "Listening... Tap to Stop"
        isSpeaking -> "Speaking... Tap to Stop"
        sharedAiState == SharedAiState.THINKING -> "Processing..."
        else -> "Activate Voice"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        EqualizerBars(
            active = isListening || isSpeaking,
            audioLevel = audioLevel,
            tint = activeTint
        )

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(activeTint.copy(alpha = if (isListening || isSpeaking) 0.24f else 0.14f))
                .border(1.2.dp, activeTint.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
                .clickable { onActivateOrStop() }
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("talk_to_jarvis_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isListening || isSpeaking) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = label,
                tint = activeTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = tokens.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        EqualizerBars(
            active = isListening || isSpeaking,
            audioLevel = audioLevel,
            tint = activeTint
        )
    }
}

@Composable
private fun EqualizerBars(
    active: Boolean,
    audioLevel: Float,
    tint: Color
) {
    val heights = remember(active, audioLevel) {
        val base = listOf(0.28f, 0.52f, 0.85f, 0.62f, 0.36f)
        if (!active) base else base.map { (it * (0.55f + audioLevel.coerceIn(0f, 1f) * 0.9f)).coerceIn(0.25f, 1f) }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((22 * frac).dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(tint.copy(alpha = if (active) 0.9f else 0.42f))
            )
        }
    }
}

@Composable
private fun CentralHomeChatComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    pendingAttachmentName: String?,
    attachmentError: String?,
    isListening: Boolean,
    onClearAttachment: () -> Unit,
    onDismissError: () -> Unit,
    onAttachClick: () -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val canSend = draft.isNotBlank() || pendingAttachmentName != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .testTag("dashboard_chat_input_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pendingAttachmentName != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.accent.copy(alpha = 0.14f))
                    .border(1.dp, tokens.accentBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = null,
                    tint = tokens.accentBright,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = pendingAttachmentName,
                    color = tokens.textPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(
                    onClick = onClearAttachment,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove attachment",
                        tint = tokens.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (!attachmentError.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AlertCrimson.copy(alpha = 0.12f))
                    .border(1.dp, AlertCrimson.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = attachmentError,
                    color = AlertCrimson,
                    fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismissError, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss error",
                        tint = AlertCrimson,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(tokens.glassBg.copy(alpha = 0.88f))
                .border(1.2.dp, tokens.accentBright.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onAttachClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_attach_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = "Attach file or image",
                    tint = tokens.accentBright,
                    modifier = Modifier.size(20.dp)
                )
            }

            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = {
                    Text(
                        text = "Ask AM AI anything...",
                        color = tokens.textMuted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSendClick() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    cursorColor = tokens.accentBright,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_chat_input")
            )

            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isListening) SentinelEmerald.copy(alpha = 0.2f) else Color.Transparent)
                    .testTag("home_input_mic_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice dictation",
                    tint = if (isListening) SentinelEmerald else tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onSendClick,
                enabled = canSend,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (canSend) tokens.accentBright else tokens.accent.copy(alpha = 0.2f)
                    )
                    .testTag("home_chat_send_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send prompt",
                    tint = if (canSend) tokens.screenBg else tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private data class HomeShortcutEntry(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun HomeQuickAccessShortcuts(
    isWide: Boolean,
    onOpenAmPlayer: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenTasks: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val items = listOf(
        HomeShortcutEntry("AM Player", Icons.Default.PlayArrow, Color(0xFFEF4444), "shortcut_am_player", onOpenAmPlayer),
        HomeShortcutEntry("Browser", Icons.Default.Public, tokens.accentBright, "shortcut_browser", onOpenBrowser),
        HomeShortcutEntry("Memory", Icons.Default.Memory, AtmosphericVioletGlow, "shortcut_memory", onOpenMemory),
        HomeShortcutEntry("Tasks & Notes", Icons.Default.TaskAlt, SentinelEmerald, "shortcut_tasks_notes", onOpenTasks)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .testTag("home_quick_shortcuts"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val rows = if (isWide) listOf(items) else items.chunked(2)
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.glassBg.copy(alpha = 0.78f))
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                            .clickable { entry.onClick() }
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .testTag(entry.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = entry.label,
                            tint = entry.tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = entry.label,
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSystemStatusStrip(
    isConnected: Boolean,
    isAiReady: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    memoryCount: Int,
    youTubeStatus: YouTubePlaybackStatus
) {
    val tokens = LocalJarvisTokens.current
    val aiStatus = when {
        !isConnected -> "AI Offline" to AlertCrimson
        isAiReady -> "AI Connected" to SentinelEmerald
        else -> "AI Standby" to QuantumGold
    }
    val voiceStatus = when {
        isListening -> "Listening" to SentinelEmerald
        isSpeaking -> "Speaking" to AtmosphericVioletGlow
        else -> "Voice Ready" to tokens.accentBright
    }
    val memoryStatus = "Memory Active ($memoryCount)" to AtmosphericVioletGlow
    val mediaStatus = when (youTubeStatus) {
        YouTubePlaybackStatus.PLAYING -> "Media Playing" to SentinelEmerald
        YouTubePlaybackStatus.PAUSED -> "Media Paused" to QuantumGold
        else -> "Media Ready" to tokens.accentBright
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.glassBg.copy(alpha = 0.72f))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("home_system_status_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        listOf(aiStatus, voiceStatus, memoryStatus, mediaStatus).forEach { (label, tint) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(tint, CircleShape)
                )
                Text(
                    text = label,
                    color = tokens.textPrimary.copy(alpha = 0.9f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ClassicDashboardLayout(
    viewModel: JarvisViewModel,
    telemetry: com.example.system.SystemTelemetry,
    language: com.example.agents.JarvisLanguage,
    securityReport: com.example.security.SecurityReport,
    isListening: Boolean,
    audioLevel: Float,
    dailyBriefing: DailyBriefingState,
    startupSummaryDismissed: Boolean,
    userPrefs: com.example.data.preferences.JarvisUserPreferences,
    memoriesCount: Int,
    tasks: List<com.example.data.db.TaskEntity>,
    conversations: List<com.example.data.db.ConversationEntity>,
    securityLogs: List<com.example.data.db.SecurityLogEntity>,
    pendingTasks: List<com.example.data.db.TaskEntity>,
    criticalLogsCount: Int,
    statusLabel: String,
    statusHealthy: Boolean,
    multiProviderStatus: com.example.ai.MultiProviderPoolStatus,
    localModelInstalled: Boolean,
    localModelName: String?,
    sharedAiState: SharedAiState,
    ecosystemVersion: String,
    isSyncingConfig: Boolean,
    greeting: String,
    userInitials: String = "AM",
    handleMicToggle: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenNewTask: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        JarvisHeader(
            title = "A M  A I",
            subtitle = "UNIFIED COMMAND CENTER • $ecosystemVersion (${userPrefs.hudThemePreset.shortLabel})",
            telemetry = telemetry,
            currentLanguage = language,
            onLanguageSelected = { viewModel.selectLanguage(it) },
            showBackButton = false,
            onOpenSettings = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
            onOpenDrawer = onOpenDrawer,
            statusLabel = statusLabel,
            statusIsHealthy = statusHealthy,
            showLiveClock = true,
            onOpenSearch = onOpenSearch,
            unreadNotificationCount = pendingTasks.size + criticalLogsCount,
            onOpenNotifications = onOpenNotifications,
            userInitials = userInitials,
            onOpenProfile = onOpenProfile
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isTabletWide = maxWidth >= 820.dp
            val layoutMode = userPrefs.dashboardLayoutMode

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CockpitTopStrip(
                    sharedAiState = sharedAiState,
                    layoutMode = layoutMode,
                    isSyncing = isSyncingConfig,
                    onNavigate = { viewModel.navigateTo(it) },
                    onTriggerStandby = {
                        viewModel.stopSpeaking()
                        viewModel.stopVoiceListening()
                    },
                    onSyncNow = { viewModel.syncRemoteConfigNow() },
                    onToggleClassicLayout = { viewModel.updateDashboardLayoutMode(DashboardLayoutMode.COSMIC) }
                )

                if (!startupSummaryDismissed) {
                    StartupDailySummaryCard(
                        dailyBriefing = dailyBriefing,
                        pendingTasksCount = pendingTasks.size,
                        highPriorityPendingCount = pendingTasks.count { it.priority.equals("HIGH", ignoreCase = true) },
                        securityReport = securityReport,
                        autoSpeakOnLaunch = userPrefs.autoSpeakDailySummary,
                        onPlay = { viewModel.speakDailySummary() },
                        onPause = { viewModel.pauseDailySummary() },
                        onResume = { viewModel.resumeDailySummary() },
                        onStop = { viewModel.stopDailySummary() },
                        onDismiss = { viewModel.dismissStartupSummaryBanner() },
                        onToggleAutoSpeak = { viewModel.updateAutoSpeakDailySummary(it) },
                        onOpenTasks = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) },
                        onOpenSecurity = { viewModel.navigateTo(ScreenDestination.SECURITY) }
                    )
                }

                HeroCommandCoreCard(
                    greeting = greeting,
                    audioLevel = audioLevel,
                    isListening = isListening,
                    sharedAiState = sharedAiState,
                    coreVisualMode = userPrefs.coreVisualMode,
                    dailyBriefing = dailyBriefing,
                    engineLabel = multiProviderStatus.activeProviderLabel,
                    ramMb = "${viewModel.hardwareSpecs.availableRamMb}MB",
                    vaultCount = memoriesCount,
                    tasksCount = pendingTasks.size,
                    localAiLabel = if (localModelInstalled) (localModelName ?: "READY") else "CLOUD",
                    syncVersion = ecosystemVersion,
                    onCoreTap = handleMicToggle,
                    onReactorSectorTap = { dest -> viewModel.navigateTo(dest) },
                    onSpeakBriefing = { viewModel.speakDailySummary() },
                    onRefreshBriefing = { viewModel.refreshDailyBriefing(forceRefresh = true) },
                    onOpenChat = { viewModel.navigateTo(ScreenDestination.CHAT) }
                )

                CosmicHudThemeAndLayoutBar(
                    currentPreset = userPrefs.hudThemePreset,
                    currentLayout = layoutMode,
                    currentCoreMode = userPrefs.coreVisualMode,
                    onSelectPreset = { viewModel.updateHudThemePreset(it) },
                    onSelectLayout = { viewModel.updateDashboardLayoutMode(it) },
                    onSelectCoreMode = { viewModel.updateCoreVisualMode(it) }
                )

                if (isTabletWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1.3f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AiCoreOverviewPanel(
                                isGeminiReady = viewModel.isGeminiReady,
                                memoryCount = memoriesCount,
                                isListening = isListening,
                                telemetry = telemetry,
                                securityReport = securityReport
                            )
                            ActiveAgentsCommandPanel { agent, screen ->
                                agent?.let { viewModel.selectAgent(it) }
                                viewModel.navigateTo(screen)
                            }
                            QuickCommandsPanel(
                                onStartNewTask = onOpenNewTask,
                                onOpenCalendar = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) },
                                onStartVoiceChat = { viewModel.navigateTo(ScreenDestination.VOICE_HUD) },
                                onRunWorkflow = { viewModel.navigateTo(ScreenDestination.MULTI_AGENT) }
                            )
                            CommandCenterQuickActionBar(
                                actions = userPrefs.quickActions,
                                onExecuteAction = { action -> viewModel.executeQuickAction(action) },
                                onSaveActions = { updated -> viewModel.updateQuickActions(updated) },
                                onResetDefaults = { viewModel.resetQuickActions() }
                            )
                            LiveIntelligenceFeedPanel(
                                conversations = conversations,
                                securityLogs = securityLogs,
                                onOpenChat = { viewModel.navigateTo(ScreenDestination.CHAT) }
                            )
                            MissionTimelinePanel(
                                tasks = tasks,
                                onToggleTask = { viewModel.toggleTask(it) },
                                onOpenPlanner = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) }
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SystemMonitorAndroidPanel(
                                telemetry = telemetry,
                                cpuCoreCount = viewModel.cpuCoreCount
                            )
                            MemoryInsightsAndroidPanel(
                                memoryCount = memoriesCount,
                                conversationCount = conversations.size,
                                taskCount = tasks.size,
                                onViewMemoryMap = { viewModel.navigateTo(ScreenDestination.MEMORY_VAULT) }
                            )
                            LlmStatusAndroidPanel(
                                isGeminiReady = viewModel.isGeminiReady,
                                geminiModelName = viewModel.aiRepository.modelName,
                                multiProviderStatus = multiProviderStatus,
                                usesBackendProxy = viewModel.aiRepository.usesBackendProxy,
                                localModelInstalled = localModelInstalled,
                                localModelName = localModelName
                            )
                        }
                    }
                } else {
                    AiCoreOverviewPanel(
                        isGeminiReady = viewModel.isGeminiReady,
                        memoryCount = memoriesCount,
                        isListening = isListening,
                        telemetry = telemetry,
                        securityReport = securityReport
                    )
                    QuickCommandsPanel(
                        onStartNewTask = onOpenNewTask,
                        onOpenCalendar = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) },
                        onStartVoiceChat = { viewModel.navigateTo(ScreenDestination.VOICE_HUD) },
                        onRunWorkflow = { viewModel.navigateTo(ScreenDestination.MULTI_AGENT) }
                    )
                    CommandCenterQuickActionBar(
                        actions = userPrefs.quickActions,
                        onExecuteAction = { action -> viewModel.executeQuickAction(action) },
                        onSaveActions = { updated -> viewModel.updateQuickActions(updated) },
                        onResetDefaults = { viewModel.resetQuickActions() }
                    )
                    SystemMonitorAndroidPanel(
                        telemetry = telemetry,
                        cpuCoreCount = viewModel.cpuCoreCount
                    )
                }
            }
        }

        CommandCenterBottomBar(
            telemetry = telemetry,
            dailyBriefing = dailyBriefing,
            isListening = isListening,
            audioLevel = audioLevel,
            onToggleMic = handleMicToggle,
            onTalkToJarvis = { viewModel.navigateTo(ScreenDestination.VOICE_HUD) },
            onPlayBriefing = { viewModel.speakDailySummary() }
        )
    }
}

@Composable
private fun HeroCommandCoreCard(
    greeting: String,
    audioLevel: Float,
    isListening: Boolean,
    sharedAiState: SharedAiState,
    coreVisualMode: CoreVisualMode,
    dailyBriefing: DailyBriefingState,
    engineLabel: String,
    ramMb: String,
    vaultCount: Int,
    tasksCount: Int,
    localAiLabel: String,
    syncVersion: String,
    onCoreTap: () -> Unit,
    onReactorSectorTap: (ScreenDestination) -> Unit,
    onSpeakBriefing: () -> Unit,
    onRefreshBriefing: () -> Unit,
    onOpenChat: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    NeuralGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_command_core_card"),
        borderColor = tokens.accent.copy(alpha = 0.45f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Beyond the stars, intelligence awakens.",
                        color = AtmosphericVioletGlow,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontStyle = FontStyle.Italic
                    )
                    Text(
                        text = greeting,
                        color = tokens.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onOpenChat,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("hero_neural_chat_btn"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Open Neural Chat", tint = tokens.accentBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Neural Chat", color = tokens.accentBright, fontSize = 11.5.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlankingMetricChip("ENGINE", engineLabel.take(10), Modifier.weight(1f))
                FlankingMetricChip("RAM", ramMb, Modifier.weight(1f))
                FlankingMetricChip("VAULT", "$vaultCount", Modifier.weight(1f))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp),
                contentAlignment = Alignment.Center
            ) {
                if (coreVisualMode == CoreVisualMode.ARC_REACTOR) {
                    AmReactor12SectorCanvas(
                        sharedAiState = sharedAiState,
                        audioPulse = audioLevel,
                        modifier = Modifier.fillMaxSize(),
                        onSectorSelected = { dest, _ -> onReactorSectorTap(dest) },
                        onCoreTap = onCoreTap
                    )
                } else {
                    HologramSphere3DCanvas(
                        sharedAiState = sharedAiState,
                        audioPulse = audioLevel,
                        modifier = Modifier.fillMaxSize(),
                        onCoreTap = onCoreTap
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlankingMetricChip("TASKS", "$tasksCount OPEN", Modifier.weight(1f))
                FlankingMetricChip("LOCAL AI", localAiLabel.take(10), Modifier.weight(1f))
                FlankingMetricChip("SYNC", syncVersion, Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceBg, RoundedCornerShape(10.dp))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EXECUTIVE BRIEFING",
                        color = tokens.accentBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clickable(enabled = !dailyBriefing.isLoading) { onSpeakBriefing() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("briefing_speak_btn"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Read aloud", tint = tokens.accentBright, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Speak", color = tokens.accentBright, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Row(
                            modifier = Modifier
                                .clickable(enabled = !dailyBriefing.isLoading) { onRefreshBriefing() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("briefing_refresh_btn"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh briefing", tint = tokens.textPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (dailyBriefing.isLoading) "..." else "Refresh", color = tokens.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                Text(
                    text = dailyBriefing.error ?: dailyBriefing.aiLine.ifBlank { "Synchronizing executive telemetry..." },
                    color = if (dailyBriefing.error != null) QuantumGold else tokens.textPrimary,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dailyBriefing.weatherSummary} • ${if (isListening) "Voice Matrix Active" else dailyBriefing.tasksSummary}",
                    color = tokens.accentBright,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FlankingMetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = modifier
            .background(tokens.surfaceBg, RoundedCornerShape(8.dp))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = tokens.textMuted, fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
        Text(value, color = tokens.accentBright, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
