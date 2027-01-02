package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.FloatingOrbHomeToggleCard
import com.example.ui.components.HologramSphere3DCanvas
import com.example.ui.components.HomeGreetingPanel
import com.example.ui.components.HomeHudBottomNavBar
import com.example.ui.components.HomeMinimalHeader
import com.example.ui.components.JarvisHeader
import com.example.ui.components.LiveIntelligenceFeedPanel
import com.example.ui.components.LlmStatusAndroidPanel
import com.example.data.db.SavedPlaceEntity
import com.example.maps.LocationContextState
import com.example.maps.MapsPlaceItem
import com.example.ui.components.MemoryInsightsAndroidPanel
import com.example.ui.components.MissionTimelinePanel
import com.example.ui.components.NeuralGlassCard
import com.example.ui.components.QuickCommandsPanel
import com.example.ui.components.QuickCommandSheet
import com.example.ui.components.QuickHoloThemePill
import com.example.ui.components.QuickNewTaskDialog
import com.example.ui.components.ReactorCoreModeSelector
import com.example.ui.components.ReactorStatusBadge
import com.example.ui.components.StartupDailySummaryCard
import com.example.ui.components.SystemMonitorAndroidPanel
import com.example.ui.components.TechnicalHudGridBackground
import com.example.ui.components.VoiceActivationAndFocusCluster
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.Exo2FontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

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
    val voiceErrorMessage by viewModel.voiceErrorMessage.collectAsState()
    val micPermissionDenied by viewModel.micPermissionDenied.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val signedInUser = authState.user
    val locationContext by viewModel.locationContext.collectAsState()
    val mapsExplorerState by viewModel.mapsExplorerState.collectAsState()
    val savedPlaces by viewModel.savedPlaces.collectAsState()
    val commandHistory by viewModel.commandHistory.collectAsState()
    val agentRecentHistory by viewModel.agentOrchestrator.recentHistory.collectAsState()
    val recentQuickCommands = remember(commandHistory, agentRecentHistory) {
        (agentRecentHistory.map { it.rawCommand } + commandHistory.map { it.rawText })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
    }
    val effectiveReducedMotion = userPrefs.reducedMotion || userPrefs.powerSaving
    val hasVoiceError = !voiceErrorMessage.isNullOrBlank() || micPermissionDenied

    var chatDraft by remember { mutableStateOf("") }
    var showNewTaskDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showQuickCommandSheet by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    val handleRequestGpsOrRefresh: () -> Unit = {
        if (locationContext.hasGpsPermission) {
            viewModel.refreshDeviceLocation(forceGps = true)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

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
    var focusPaused by remember { mutableStateOf(false) }
    var focusSecondsLeft by remember { mutableIntStateOf(600) }
    var actionToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focusActive, focusPaused) {
        if (!focusActive || focusPaused) return@LaunchedEffect
        while (focusActive && !focusPaused && focusSecondsLeft > 0) {
            delay(1000L)
            focusSecondsLeft -= 1
        }
        if (focusActive && focusSecondsLeft <= 0) {
            focusActive = false
            focusPaused = false
            focusSecondsLeft = 600
            actionToast = "10-Minute Focus Session Complete!"
        }
    }

    LaunchedEffect(actionToast) {
        if (actionToast != null) {
            delay(4000L)
            actionToast = null
        }
    }

    val toggleFocusTimer: () -> Unit = {
        if (!focusActive) {
            focusActive = true
            focusPaused = false
            focusSecondsLeft = 600
            viewModel.speakOpenJarvisText("10-Minute Focus Mode initiated, Sir.")
            actionToast = "10-Minute Focus Mode Active — Locked in"
        } else {
            focusPaused = !focusPaused
            actionToast = if (focusPaused) "Focus Timer Paused" else "Focus Timer Resumed"
        }
    }

    val resetFocusTimer: () -> Unit = {
        focusActive = false
        focusPaused = false
        focusSecondsLeft = 600
        actionToast = "Focus Timer Reset"
    }

    val triggerSaveIdea: () -> Unit = {
        val draftIdea = chatDraft.trim()
        val timeStr = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val ideaTitle = if (draftIdea.isNotBlank()) {
            chatDraft = ""
            "Idea: $draftIdea"
        } else {
            "Idea: AM AI Cosmic Brainwave Idea ($timeStr)"
        }
        viewModel.addTask(
            title = ideaTitle,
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
            TechnicalHudGridBackground(
                reducedMotion = effectiveReducedMotion,
                powerSaving = userPrefs.powerSaving
            )

            if (userPrefs.dashboardLayoutMode == DashboardLayoutMode.CLASSIC) {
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
                    onOpenNewTask = { showNewTaskDialog = true },
                    locationContext = locationContext,
                    nearbyPlaces = mapsExplorerState.nearbyPlaces,
                    savedPlaces = savedPlaces,
                    isMapsLoading = mapsExplorerState.isSearching,
                    onRequestGpsOrRefresh = handleRequestGpsOrRefresh
                )
            } else {
                // HYBRID JARVIS + STARK INDUSTRIES + COSMIC INTELLIGENCE HOME DASHBOARD
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                    HomeMinimalHeader(
                        isConnected = telemetry.isConnected,
                        isAiReady = viewModel.isGeminiReady,
                        hasVoiceError = hasVoiceError,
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
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 1. Arc Reactor / 3D Hologram Mode Selector + Quick Holographic Theme Pill
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReactorCoreModeSelector(
                                    selectedMode = userPrefs.coreVisualMode,
                                    onSelectMode = { viewModel.updateCoreVisualMode(it) }
                                )
                                QuickHoloThemePill(
                                    currentPreset = userPrefs.hudThemePreset,
                                    onSelectPreset = { viewModel.updateHudThemePreset(it) }
                                )
                            }

                            // 2. Central Holographic Core + Status Badge + Greeting + Voice/Focus Cluster
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 940.dp)
                                    .testTag("hero_command_core_card"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isWide) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier.size(256.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CentralReactorView(
                                                    coreVisualMode = userPrefs.coreVisualMode,
                                                    sharedAiState = sharedAiState,
                                                    audioLevel = audioLevel,
                                                    reducedMotion = effectiveReducedMotion,
                                                    hasError = hasVoiceError,
                                                    onCoreTap = handleVoiceActivation,
                                                    onSectorSelected = { dest -> viewModel.navigateTo(dest) }
                                                )
                                            }
                                            ReactorStatusBadge(
                                                isConnected = telemetry.isConnected,
                                                isAiReady = viewModel.isGeminiReady,
                                                hasVoiceError = hasVoiceError,
                                                sharedAiState = sharedAiState,
                                                reducedMotion = effectiveReducedMotion
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.widthIn(max = 420.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            HomeGreetingPanel(
                                                greetingLine = sirGreeting,
                                                userDisplayName = signedInUser?.displayName
                                            )
                                            VoiceActivationAndFocusCluster(
                                                isListening = isListening,
                                                isSpeaking = isSpeaking,
                                                sharedAiState = sharedAiState,
                                                audioLevel = audioLevel,
                                                voiceErrorMessage = voiceErrorMessage,
                                                micPermissionDenied = micPermissionDenied,
                                                reducedMotion = effectiveReducedMotion,
                                                focusActive = focusActive,
                                                focusPaused = focusPaused,
                                                focusSecondsLeft = focusSecondsLeft,
                                                onActivateOrStop = handleVoiceActivation,
                                                onToggleFocusTimer = toggleFocusTimer,
                                                onResetFocusTimer = resetFocusTimer,
                                                onSaveIdea = triggerSaveIdea
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(226.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CentralReactorView(
                                                coreVisualMode = userPrefs.coreVisualMode,
                                                sharedAiState = sharedAiState,
                                                audioLevel = audioLevel,
                                                reducedMotion = effectiveReducedMotion,
                                                hasError = hasVoiceError,
                                                onCoreTap = handleVoiceActivation,
                                                onSectorSelected = { dest -> viewModel.navigateTo(dest) }
                                            )
                                        }
                                        ReactorStatusBadge(
                                            isConnected = telemetry.isConnected,
                                            isAiReady = viewModel.isGeminiReady,
                                            hasVoiceError = hasVoiceError,
                                            sharedAiState = sharedAiState,
                                            reducedMotion = effectiveReducedMotion
                                        )
                                        HomeGreetingPanel(
                                            greetingLine = sirGreeting,
                                            userDisplayName = signedInUser?.displayName
                                        )
                                        VoiceActivationAndFocusCluster(
                                            isListening = isListening,
                                            isSpeaking = isSpeaking,
                                            sharedAiState = sharedAiState,
                                            audioLevel = audioLevel,
                                            voiceErrorMessage = voiceErrorMessage,
                                            micPermissionDenied = micPermissionDenied,
                                            reducedMotion = effectiveReducedMotion,
                                            focusActive = focusActive,
                                            focusPaused = focusPaused,
                                            focusSecondsLeft = focusSecondsLeft,
                                            onActivateOrStop = handleVoiceActivation,
                                            onToggleFocusTimer = toggleFocusTimer,
                                            onResetFocusTimer = resetFocusTimer,
                                            onSaveIdea = triggerSaveIdea
                                        )
                                    }
                                }
                            }

                            // 3. Central Chat Input Composer (Routes cleanly into AiChatScreen)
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

                            // 4. Compact Subsystem Quick Shortcuts (AM Player, Browser, Memory, Tasks & Notes)
                            HomeQuickAccessShortcuts(
                                isWide = isWide || isShortcutsWide,
                                onOpenAmPlayer = { viewModel.navigateTo(ScreenDestination.YOUTUBE_MEDIA) },
                                onOpenBrowser = { viewModel.navigateTo(ScreenDestination.AUTOMATION_HUB) },
                                onOpenMemory = { viewModel.navigateTo(ScreenDestination.MEMORY_VAULT) },
                                onOpenTasks = { viewModel.navigateTo(ScreenDestination.PRODUCTIVITY) }
                            )

                            // 5. Customizable Quick Commands Bar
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

                            // 5b. Floating AM Ball ON/OFF Quick Control
                            FloatingOrbHomeToggleCard(
                                orbEnabled = userPrefs.floatingOrbEnabled,
                                orbHidden = userPrefs.floatingOrbHidden,
                                onToggleEnabled = { enabled -> viewModel.updateFloatingOrbEnabled(enabled) },
                                onShowOrb = { viewModel.updateFloatingOrbHidden(false) },
                                modifier = Modifier.widthIn(max = 680.dp)
                            )

                            // 5c. Dedicated Freefall Live Guidance Module Card
                            com.example.ui.components.FreefallHomeCard(
                                onOpenFreefall = { viewModel.navigateTo(ScreenDestination.FREEFALL) },
                                modifier = Modifier.widthIn(max = 680.dp)
                            )

                            // 6. Slim Live Telemetry Strip
                            HomeSystemStatusStrip(
                                isConnected = telemetry.isConnected,
                                isAiReady = viewModel.isGeminiReady,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                memoryCount = memories.size,
                                youTubeStatus = youTubeState.status
                            )
                        }

                        // Floating Action Toast Banner
                        if (actionToast != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.glassBg.copy(alpha = 0.96f))
                                    .border(1.dp, tokens.accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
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
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                        }

                        // Floating Quick Command Sheet Trigger
                        Surface(
                            shape = CircleShape,
                            color = tokens.glassBg.copy(alpha = 0.96f),
                            border = BorderStroke(1.2.dp, tokens.accentBright.copy(alpha = 0.7f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 14.dp)
                                .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
                                .clip(CircleShape)
                                .clickable { showQuickCommandSheet = true }
                                .testTag("home_quick_command_fab")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Open Quick Commands",
                                    tint = tokens.accentBright,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // 7. Fixed 5-Tab Bottom Navigation Bar (HOME | CHAT | VOICE | PLAYER | TASKS)
                    HomeHudBottomNavBar(
                        currentScreen = ScreenDestination.DASHBOARD,
                        onNavigate = { dest -> viewModel.navigateTo(dest) }
                    )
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

    if (showQuickCommandSheet) {
        QuickCommandSheet(
            currentPreset = userPrefs.hudThemePreset,
            recentCommands = recentQuickCommands,
            onDismiss = { showQuickCommandSheet = false },
            onNavigate = { dest -> viewModel.navigateTo(dest) },
            onSelectTheme = { preset -> viewModel.updateHudThemePreset(preset) },
            onSelectCoreMode = { mode -> viewModel.updateCoreVisualMode(mode) },
            onActivateVoice = handleVoiceActivation,
            onStartFocusTimer = toggleFocusTimer,
            onSaveIdea = triggerSaveIdea,
            onRunInAgent = { prompt ->
                viewModel.agentOrchestrator.submitCommand(prompt)
                viewModel.navigateTo(ScreenDestination.AGENT_CONTROL_CENTER)
            },
            onAskAiChat = { prompt ->
                viewModel.sendMessage(prompt)
                viewModel.navigateTo(ScreenDestination.CHAT)
            }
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
private fun CentralReactorView(
    coreVisualMode: CoreVisualMode,
    sharedAiState: SharedAiState,
    audioLevel: Float,
    reducedMotion: Boolean,
    hasError: Boolean,
    onCoreTap: () -> Unit,
    onSectorSelected: (ScreenDestination) -> Unit
) {
    if (coreVisualMode == CoreVisualMode.HOLOGRAM_3D) {
        HologramSphere3DCanvas(
            sharedAiState = sharedAiState,
            audioPulse = audioLevel,
            modifier = Modifier.fillMaxSize(),
            reducedMotion = reducedMotion,
            onCoreTap = onCoreTap
        )
    } else {
        AmReactor12SectorCanvas(
            sharedAiState = sharedAiState,
            audioPulse = audioLevel,
            modifier = Modifier.fillMaxSize(),
            reducedMotion = reducedMotion,
            hasError = hasError,
            onSectorSelected = { dest, _ -> onSectorSelected(dest) },
            onCoreTap = onCoreTap
        )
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
                        if (canSend) tokens.accent else tokens.accent.copy(alpha = 0.2f)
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
        HomeShortcutEntry("Memory", Icons.Default.Memory, tokens.violetAccent, "shortcut_memory", onOpenMemory),
        HomeShortcutEntry("Tasks & Notes", Icons.Default.TaskAlt, tokens.onlineGreen, "shortcut_tasks_notes", onOpenTasks)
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
                            .background(tokens.glassBg.copy(alpha = 0.82f))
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
                            fontFamily = Exo2FontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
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
    onOpenNewTask: () -> Unit,
    locationContext: LocationContextState = LocationContextState(),
    nearbyPlaces: List<MapsPlaceItem> = emptyList(),
    savedPlaces: List<SavedPlaceEntity> = emptyList(),
    isMapsLoading: Boolean = false,
    onRequestGpsOrRefresh: () -> Unit = {}
) {
    val tokens = LocalJarvisTokens.current
    var classicActionToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(classicActionToast) {
        if (classicActionToast != null) {
            kotlinx.coroutines.delay(3800)
            classicActionToast = null
        }
    }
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

                FloatingOrbHomeToggleCard(
                    orbEnabled = userPrefs.floatingOrbEnabled,
                    orbHidden = userPrefs.floatingOrbHidden,
                    onToggleEnabled = { enabled -> viewModel.updateFloatingOrbEnabled(enabled) },
                    onShowOrb = { viewModel.updateFloatingOrbHidden(false) }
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
                                onExecuteAction = { action ->
                                    classicActionToast = viewModel.executeQuickAction(action)
                                },
                                onSaveActions = { updated -> viewModel.updateQuickActions(updated) },
                                onResetDefaults = { viewModel.resetQuickActions() }
                            )
                            com.example.ui.components.FreefallHomeCard(
                                onOpenFreefall = { viewModel.navigateTo(ScreenDestination.FREEFALL) }
                            )
                            if (classicActionToast != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tokens.glassBg)
                                        .border(1.dp, tokens.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("classic_action_toast_banner"),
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
                                        text = classicActionToast.orEmpty(),
                                        color = tokens.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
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
                        onExecuteAction = { action ->
                            classicActionToast = viewModel.executeQuickAction(action)
                        },
                        onSaveActions = { updated -> viewModel.updateQuickActions(updated) },
                        onResetDefaults = { viewModel.resetQuickActions() }
                    )
                    if (classicActionToast != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.glassBg)
                                .border(1.dp, tokens.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("classic_action_toast_banner"),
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
                                text = classicActionToast.orEmpty(),
                                color = tokens.textPrimary,
                                fontSize = 11.5.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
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
