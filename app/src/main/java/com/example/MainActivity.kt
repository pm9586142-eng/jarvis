package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.messaging.AmAiFirebaseMessagingService
import com.example.messaging.MessagingViewModel
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.VoiceModeType
import com.example.ui.components.CinematicOpeningScreen
import com.example.ui.components.PhoneBridgeDialog
import com.example.ui.screens.AgentControlCenterScreen
import com.example.ui.screens.FreefallScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.CloudWebWorkspaceScreen
import com.example.ui.screens.EcosystemDiagnosticsScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.screens.MemoryVaultScreen
import com.example.ui.screens.MultiAgentScreen
import com.example.ui.screens.MultiAiControlCenterScreen
import com.example.ui.screens.MusicStudioScreen
import com.example.ui.screens.OpenJarvisScreen
import com.example.ui.screens.OrbitalGameScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.screens.PluginsScreen
import com.example.ui.screens.ProductivityScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ResearchStudioScreen
import com.example.ui.screens.SecurityCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartHomeScreen
import com.example.ui.screens.SystemTelemetryScreen
import com.example.ui.screens.VisionScannerScreen
import com.example.ui.screens.VoiceHudScreen
import com.example.ui.screens.YouTubeMediaScreen
import com.example.ui.screens.messages.CallOverlayDialog
import com.example.ui.screens.messages.MessagesScreen
import com.example.ui.screens.messages.VoiceConfirmMessageBanner
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()
    private val messagingViewModel: MessagingViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMessagingLaunchIntent(intent)
    }

    private fun handleMessagingLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(AmAiFirebaseMessagingService.EXTRA_OPEN_MESSAGES, false)) {
            val convId = intent.getStringExtra(AmAiFirebaseMessagingService.EXTRA_CONVERSATION_ID)
            viewModel.navigateTo(ScreenDestination.MESSAGES)
            if (!convId.isNullOrBlank()) {
                messagingViewModel.selectConversation(convId)
            }
        }
        val floatingAction = com.example.floating.FloatingOrbQuickAction.fromExtra(
            intent.getStringExtra(com.example.floating.FloatingAssistantBridge.EXTRA_FLOATING_ACTION)
        )
        if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_OPEN_ORB_SETTINGS, false)) {
            viewModel.navigateTo(ScreenDestination.SETTINGS)
        } else if (floatingAction != null) {
            if (floatingAction == com.example.floating.FloatingOrbQuickAction.VOICE_ASSISTANT &&
                intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_REQUEST_MIC_ON_OPEN, false)
            ) {
                pendingMicRequestFromFloatingOrb = true
            }
            viewModel.handleFloatingQuickAction(floatingAction)
        } else if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_OPEN_CHAT, false)) {
            viewModel.navigateTo(ScreenDestination.CHAT)
        } else if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_OPEN_SKYDIVE, false)) {
            viewModel.navigateTo(ScreenDestination.AGENT_CONTROL_CENTER)
        } else if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_OPEN_VOICE_HUD, false)) {
            viewModel.navigateTo(ScreenDestination.VOICE_HUD)
            if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_REQUEST_MIC_ON_OPEN, false) &&
                !com.example.floating.FloatingAssistantBridge.hasMicPermission(this)
            ) {
                pendingMicRequestFromFloatingOrb = true
            } else if (intent.getBooleanExtra(com.example.floating.FloatingAssistantBridge.EXTRA_START_VOICE_ON_OPEN, false) &&
                com.example.floating.FloatingAssistantBridge.hasMicPermission(this)
            ) {
                viewModel.startVoiceListening()
            }
        }
    }

    private var pendingMicRequestFromFloatingOrb by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AmAiFirebaseMessagingService.ensureNotificationChannel(applicationContext)
        handleMessagingLaunchIntent(intent)

        setContent {
            val userPrefs by viewModel.userPreferences.collectAsState()
            JarvisTheme(
                accentTheme = userPrefs.accentTheme,
                hudPreset = userPrefs.hudThemePreset
            ) {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val tokens = LocalJarvisTokens.current
                val currentScreen by viewModel.currentScreen.collectAsState()
                val memoryBanner by viewModel.memorySavedBanner.collectAsState()
                val voiceModeToast by viewModel.voiceModeToastBanner.collectAsState()
                val effectiveReducedMotion = userPrefs.reducedMotion || userPrefs.powerSaving
                val isListening by viewModel.voiceManager.isListening.collectAsState()
                val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsState()
                val isAiThinking by viewModel.isAiThinking.collectAsState()
                val audioLevel by viewModel.voiceManager.audioRmsLevel.collectAsState()
                val livePartialTranscript by viewModel.voiceManager.currentTranscript.collectAsState()
                val lastVoiceFeedback by viewModel.lastVoiceCommandFeedback.collectAsState()
                val bridgeState by viewModel.phoneBridgeState.collectAsState()
                val wifiDiscoveryState by viewModel.wifiDiscoveryState.collectAsState()
                val bluetoothBridgeState by viewModel.bluetoothBridgeState.collectAsState()
                val isPhoneBridgeDialogOpen by viewModel.isPhoneBridgeDialogOpen.collectAsState()
                val phoneBridgeInitialTab by viewModel.phoneBridgeInitialTab.collectAsState()
                val isFindRingActive by viewModel.isFindRingActive.collectAsState()
                val mediaProjectionRequestNonce by viewModel.mediaProjectionRequestNonce.collectAsState()
                val authState by viewModel.authState.collectAsState()
                val firebaseUid by viewModel.authRepository.firebaseUserUid.collectAsState()
                val isRecordingMacro by viewModel.isRecordingMacro.collectAsState()
                val recordedMacroSteps by viewModel.recordedMacroSteps.collectAsState()
                val pendingMsgVoiceIntent by viewModel.pendingMessagingVoiceIntent.collectAsState()
                val pendingVoiceDraft by messagingViewModel.pendingVoiceDraft.collectAsState()
                val incomingCall by messagingViewModel.incomingCall.collectAsState()
                val activeCall by messagingViewModel.webRtcManager.activeCall.collectAsState()
                val isCallMuted by messagingViewModel.webRtcManager.isMuted.collectAsState()
                val isCallVideoEnabled by messagingViewModel.webRtcManager.isVideoEnabled.collectAsState()
                val isCallSpeakerOn by messagingViewModel.webRtcManager.isSpeakerOn.collectAsState()
                val callError by messagingViewModel.webRtcManager.callError.collectAsState()

                LaunchedEffect(Unit) {
                    if (authState.user == null) {
                        viewModel.authRepository.trySilentGoogleSignIn(context)
                    }
                }

                LaunchedEffect(firebaseUid, authState.user?.displayName, authState.user?.avatarUrl, authState.user?.email) {
                    messagingViewModel.syncSignedInUser(
                        uid = firebaseUid,
                        displayName = authState.user?.displayName,
                        avatarUrl = authState.user?.avatarUrl,
                        email = authState.user?.email
                    )
                }

                LaunchedEffect(pendingMsgVoiceIntent) {
                    val intent = pendingMsgVoiceIntent ?: return@LaunchedEffect
                    viewModel.consumePendingMessagingVoiceIntent()
                    messagingViewModel.handleVoiceMessagingIntent(
                        intent = intent,
                        onSpeakReply = { reply -> viewModel.speakMessagingReply(reply) },
                        onNavigateToMessages = { viewModel.navigateTo(ScreenDestination.MESSAGES) }
                    )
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

                LaunchedEffect(pendingMicRequestFromFloatingOrb) {
                    if (pendingMicRequestFromFloatingOrb) {
                        pendingMicRequestFromFloatingOrb = false
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasMic) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.startVoiceListening()
                        }
                    }
                }

                val mediaProjectionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    viewModel.onMediaProjectionPermissionResult(result.resultCode, result.data)
                }

                var pendingScreenCaptureAfterNotif by remember { mutableStateOf(false) }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    if (pendingScreenCaptureAfterNotif) {
                        pendingScreenCaptureAfterNotif = false
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                    }
                }

                LaunchedEffect(mediaProjectionRequestNonce) {
                    if (mediaProjectionRequestNonce > 0L) {
                        viewModel.consumeMediaProjectionRequestNonce()
                        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsNotif) {
                            pendingScreenCaptureAfterNotif = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                        }
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                viewModel.refreshPhoneAccessibilityStatus()
                                viewModel.reconcileFloatingOrbService()
                                messagingViewModel.onAppForegroundChanged(true)
                            }
                            Lifecycle.Event.ON_STOP -> {
                                messagingViewModel.onAppForegroundChanged(false)
                            }
                            else -> {}
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                BackHandler(
                    enabled = currentScreen != ScreenDestination.DASHBOARD &&
                        currentScreen != ScreenDestination.CLOUD_LIVE &&
                        currentScreen != ScreenDestination.OPENING
                ) {
                    viewModel.navigateBack()
                }

                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        key(authState.user?.id ?: "signed_out") {
                            Crossfade(
                                targetState = currentScreen,
                                animationSpec = if (effectiveReducedMotion) {
                                    tween(0)
                                } else {
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                },
                                label = "screen_crossfade"
                            ) { screen ->
                                when (screen) {
                                    ScreenDestination.OPENING -> {
                                        CinematicOpeningScreen(
                                            isListening = isListening,
                                            isSpeaking = isSpeaking,
                                            isThinking = isAiThinking,
                                            audioLevel = audioLevel,
                                            transcript = livePartialTranscript,
                                            lastCommandFeedback = lastVoiceFeedback,
                                            bridgeState = bridgeState,
                                            userDisplayName = authState.user?.displayName,
                                            personalizedGreeting = viewModel.authRepository.buildPersonalizedGreeting(
                                                user = authState.user,
                                                isFirstRegistration = false
                                            ),
                                            onSpeakStartupGreeting = { text, onDone ->
                                                viewModel.speakStartupGreeting(text, onDone)
                                            },
                                            onStartSingleReplyListen = { onSilenceTimeout ->
                                                val hasMic = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasMic) {
                                                    viewModel.startSingleReplyListen(onSilenceTimeout)
                                                } else {
                                                    onSilenceTimeout()
                                                }
                                            },
                                            onActivateVoiceCommand = {
                                                val hasMic = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasMic) {
                                                    viewModel.startVoiceListening()
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            onStopVoiceCommand = {
                                                viewModel.stopVoiceListening()
                                                viewModel.stopSpeaking()
                                            },
                                            onOpenPhoneBridgeDialog = {
                                                viewModel.openPhoneBridgeDialog()
                                            },
                                            onOpenAuthScreen = {
                                                viewModel.navigateTo(ScreenDestination.AUTH)
                                            },
                                            onOpenProfileScreen = {
                                                viewModel.navigateTo(ScreenDestination.PROFILE)
                                            },
                                            onInitializeJarvis = {
                                                viewModel.openDashboardFromStartup()
                                                val name = authState.user?.displayName?.takeIf { it.isNotBlank() }
                                                val prefix = if (name != null) "Welcome back, $name." else "Welcome back, Sir."
                                                viewModel.speakDailySummary(prefix = prefix)
                                            },
                                            onStayIdle = {
                                                // Calm idle state: keep holographic reactor active with zero interruption
                                            }
                                        )
                                    }
                                    ScreenDestination.CLOUD_LIVE -> CloudWebWorkspaceScreen(viewModel)
                                    ScreenDestination.DASHBOARD -> MainDashboardScreen(viewModel)
                                    ScreenDestination.CHAT -> AiChatScreen(viewModel)
                                    ScreenDestination.VOICE_HUD -> VoiceHudScreen(viewModel)
                                    ScreenDestination.MULTI_AGENT -> MultiAgentScreen(viewModel)
                                    ScreenDestination.AGENT_CONTROL_CENTER -> AgentControlCenterScreen(viewModel)
                                    ScreenDestination.FREEFALL -> FreefallScreen(viewModel)
                                    ScreenDestination.SECURITY -> SecurityCenterScreen(viewModel)
                                    ScreenDestination.SYSTEM_TELEMETRY -> SystemTelemetryScreen(viewModel)
                                    ScreenDestination.PLUGINS -> PluginsScreen(viewModel)
                                    ScreenDestination.MEMORY_VAULT -> MemoryVaultScreen(viewModel)
                                    ScreenDestination.PRODUCTIVITY -> ProductivityScreen(viewModel)
                                    ScreenDestination.SMART_HOME -> SmartHomeScreen(viewModel)
                                    ScreenDestination.VISION_SCANNER -> VisionScannerScreen(viewModel)
                                    ScreenDestination.YOUTUBE_MEDIA -> YouTubeMediaScreen(viewModel)
                                    ScreenDestination.INSIGHTS -> InsightsScreen(viewModel)
                                    ScreenDestination.SETTINGS -> SettingsScreen(viewModel)
                                    ScreenDestination.OPEN_JARVIS -> OpenJarvisScreen(viewModel)
                                    ScreenDestination.MULTI_AI_CENTER -> MultiAiControlCenterScreen(viewModel)
                                    ScreenDestination.RESEARCH_STUDIO -> ResearchStudioScreen(viewModel)
                                    ScreenDestination.AUTOMATION_HUB -> AutomationScreen(viewModel)
                                    ScreenDestination.MUSIC_STUDIO -> MusicStudioScreen(viewModel)
                                    ScreenDestination.VIDEO_STUDIO -> VideoStudioScreen(viewModel)
                                    ScreenDestination.ORBITAL_GAME -> OrbitalGameScreen(viewModel)
                                    ScreenDestination.ECOSYSTEM_DIAGNOSTICS -> EcosystemDiagnosticsScreen(viewModel)
                                    ScreenDestination.MESSAGES -> MessagesScreen(
                                        jarvisViewModel = viewModel,
                                        messagingViewModel = messagingViewModel
                                    )
                                    ScreenDestination.AUTH -> AuthScreen(viewModel)
                                    ScreenDestination.PROFILE -> ProfileScreen(viewModel)
                                }
                            }
                        }

                        if (isPhoneBridgeDialogOpen) {
                            PhoneBridgeDialog(
                                bridgeState = bridgeState,
                                defaultServerUrl = viewModel.resolveEffectiveBackendUrl()
                                    .ifBlank { viewModel.resolveEffectiveCloudAppUrl() },
                                wifiState = wifiDiscoveryState,
                                bluetoothState = bluetoothBridgeState,
                                initialTab = phoneBridgeInitialTab,
                                isFindRingActive = isFindRingActive,
                                onStopFindRing = { viewModel.stopFindPhoneRing() },
                                onDismiss = { viewModel.closePhoneBridgeDialog() },
                                onPair = { codeOrQr, serverUrl ->
                                    viewModel.pairPhoneBridge(codeOrQr, serverUrl)
                                },
                                onDisconnect = { viewModel.disconnectPhoneBridge() },
                                onRequestScreenMirror = { viewModel.requestMediaProjectionCapture() },
                                onStopScreenMirror = { viewModel.stopPhoneScreenMirroring() },
                                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                                onStartWifiScan = { viewModel.startWifiLanScan() },
                                onStopWifiScan = { viewModel.stopWifiLanScan() },
                                onOpenWifiPanel = { viewModel.openAndroidWifiPanel() },
                                onStartBluetoothScan = { viewModel.startBluetoothScan() },
                                onStopBluetoothScan = { viewModel.stopBluetoothScan() },
                                onPairOrConnectBluetooth = { address -> viewModel.pairOrConnectBluetoothDevice(address) },
                                onDisconnectBluetooth = { address -> viewModel.disconnectBluetoothDevice(address) },
                                onToggleBleDiscoverable = { enabled -> viewModel.setBleDiscoverable(enabled) },
                                onOpenBluetoothSettings = { viewModel.openAndroidBluetoothSettings() },
                                onPermissionsUpdated = { viewModel.refreshConnectivityStates() }
                            )
                        }

                        if (isRecordingMacro) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tokens.surfaceBg.copy(alpha = 0.96f))
                                    .border(1.dp, AlertCrimson.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("macro_recording_banner"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FiberManualRecord,
                                    contentDescription = "Recording macro",
                                    tint = AlertCrimson,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "REC • ${recordedMacroSteps.size} STEP(S)",
                                        color = AlertCrimson,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.macro_recording_banner_hint),
                                        color = tokens.textPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = {
                                        viewModel.stopMacroRecording()
                                        viewModel.navigateTo(ScreenDestination.AUTOMATION_HUB)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AlertCrimson,
                                        contentColor = tokens.screenBg
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("macro_recording_stop_banner_btn")
                                ) {
                                    Text(
                                        text = "STOP & SAVE",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = voiceModeToast != null,
                            enter = if (effectiveReducedMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 2 }
                            },
                            exit = if (effectiveReducedMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = if (memoryBanner != null) 144.dp else 72.dp
                                )
                        ) {
                            voiceModeToast?.let { toast ->
                                val badgeColor = when {
                                    !toast.enabled -> tokens.textMuted
                                    toast.mode == VoiceModeType.POWER_SAVING -> SentinelEmerald
                                    else -> tokens.accentBright
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(tokens.surfaceBg.copy(alpha = 0.96f))
                                        .border(
                                            1.dp,
                                            if (toast.enabled) badgeColor.copy(alpha = 0.65f) else tokens.glassBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                                        .testTag("voice_mode_toast"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(badgeColor.copy(alpha = 0.16f))
                                            .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    ) {
                                        Icon(
                                            imageVector = if (toast.mode == VoiceModeType.POWER_SAVING) {
                                                Icons.Default.BatteryChargingFull
                                            } else {
                                                Icons.Default.AutoAwesome
                                            },
                                            contentDescription = toast.title,
                                            tint = badgeColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.voice_mode_toast_header),
                                                color = tokens.textMuted,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(badgeColor.copy(alpha = 0.18f))
                                                    .border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        if (toast.enabled) R.string.voice_mode_state_enabled
                                                        else R.string.voice_mode_state_disabled
                                                    ),
                                                    color = badgeColor,
                                                    fontSize = 9.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = toast.title,
                                            color = tokens.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = toast.summary,
                                            color = tokens.textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.dismissVoiceModeToast() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("voice_mode_toast_dismiss")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.voice_mode_toast_dismiss_desc),
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        memoryBanner?.let { banner ->
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 72.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tokens.surfaceBg.copy(alpha = 0.96f))
                                    .border(1.dp, SentinelEmerald.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("memory_saved_toast"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = "Memory saved",
                                    tint = SentinelEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Memory saved (${banner.savedIds.size})",
                                        color = SentinelEmerald,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = banner.summary,
                                        color = tokens.textPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.undoSavedMemories(banner.savedIds) },
                                    modifier = Modifier.testTag("undo_memory_toast_btn")
                                ) {
                                    Text(
                                        text = "UNDO",
                                        color = tokens.accentBright,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.dismissMemoryBanner() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss",
                                        tint = tokens.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        pendingVoiceDraft?.let { draft ->
                            VoiceConfirmMessageBanner(
                                draft = draft,
                                onConfirmSend = messagingViewModel::confirmPendingVoiceDraft,
                                onCancel = messagingViewModel::cancelPendingVoiceDraft,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                            )
                        }

                        if (incomingCall != null || activeCall != null) {
                            CallOverlayDialog(
                                incomingCall = incomingCall,
                                activeCall = activeCall,
                                myUid = messagingViewModel.repository.currentUid(),
                                webRtcManager = messagingViewModel.webRtcManager,
                                isMuted = isCallMuted,
                                isVideoEnabled = isCallVideoEnabled,
                                isSpeakerOn = isCallSpeakerOn,
                                callError = callError,
                                onAcceptIncoming = messagingViewModel::acceptIncomingCall,
                                onDeclineIncoming = messagingViewModel::declineIncomingCall,
                                onEndActiveCall = messagingViewModel::endActiveCall
                            )
                        }
                    }
                }
            }
        }
    }
}
