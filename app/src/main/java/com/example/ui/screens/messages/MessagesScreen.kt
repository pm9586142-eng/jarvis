package com.example.ui.screens.messages

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.messaging.MessagesTab
import com.example.messaging.MessagingViewModel
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination

@Composable
fun MessagesScreen(
    jarvisViewModel: JarvisViewModel,
    messagingViewModel: MessagingViewModel
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    val authState by jarvisViewModel.authState.collectAsState()
    val myUid = messagingViewModel.repository.currentUid()

    val activeTab by messagingViewModel.activeTab.collectAsState()
    val themePreference by messagingViewModel.themePreference.collectAsState()
    val publicProfile by messagingViewModel.publicProfile.collectAsState()
    val privateConfig by messagingViewModel.privateConfig.collectAsState()
    val conversations by messagingViewModel.conversations.collectAsState()
    val activeConversationId by messagingViewModel.activeConversationId.collectAsState()
    val messages by messagingViewModel.messages.collectAsState()
    val hasMoreMessages by messagingViewModel.hasMoreMessages.collectAsState()
    val isLoadingOlderMessages by messagingViewModel.isLoadingOlderMessages.collectAsState()
    val inChatSearchQuery by messagingViewModel.inChatSearchQuery.collectAsState()
    val stagedAttachment by messagingViewModel.stagedAttachment.collectAsState()
    val typingUsers by messagingViewModel.typingUsers.collectAsState()
    val activePeerProfile by messagingViewModel.activePeerProfile.collectAsState()
    val blockedUsers by messagingViewModel.blockedUsers.collectAsState()
    val callHistory by messagingViewModel.callHistory.collectAsState()
    val totalUnreadCount by messagingViewModel.totalUnreadCount.collectAsState()

    val errorBanner by messagingViewModel.errorBanner.collectAsState()
    val statusBanner by messagingViewModel.statusBanner.collectAsState()
    val uploadProgress by messagingViewModel.uploadProgress.collectAsState()

    val isNewChatOpen by messagingViewModel.isNewChatDialogOpen.collectAsState()
    val newChatPrefill by messagingViewModel.newChatPrefillQuery.collectAsState()
    val isSearchingUsers by messagingViewModel.isSearchingUsers.collectAsState()
    val directoryUsers by messagingViewModel.directoryUsers.collectAsState()
    val directoryError by messagingViewModel.directoryError.collectAsState()

    val isRecordingVoiceNote by messagingViewModel.isRecordingVoiceNote.collectAsState()
    val recordingDurationSec by messagingViewModel.recordingDurationSec.collectAsState()
    val recordingDurationMs by messagingViewModel.recordingDurationMs.collectAsState()
    val recordingAmplitudes by messagingViewModel.recordingAmplitudes.collectAsState()
    val recordedVoiceDraft by messagingViewModel.recordedVoiceDraft.collectAsState()
    val isPlayingVoicePreview by messagingViewModel.isPlayingVoicePreview.collectAsState()
    val voicePreviewPositionMs by messagingViewModel.voicePreviewPositionMs.collectAsState()
    val voicePreviewDurationMs by messagingViewModel.voicePreviewDurationMs.collectAsState()
    val playingAudioMessageId by messagingViewModel.playingAudioMessageId.collectAsState()

    val locationContext by jarvisViewModel.locationContext.collectAsState()
    val mapsExplorerState by jarvisViewModel.mapsExplorerState.collectAsState()
    val savedPlaces by jarvisViewModel.savedPlaces.collectAsState()
    val pendingSharePlace by jarvisViewModel.pendingSharePlaceToMessages.collectAsState()

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var reportTargetUid by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        jarvisViewModel.onLocationPermissionResult(granted)
    }

    val handleRequestGpsOrRefresh: () -> Unit = {
        if (locationContext.hasGpsPermission) {
            jarvisViewModel.refreshDeviceLocation(forceGps = true)
        } else {
            locationPermLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(myUid) {
        if (myUid.isNotBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    MessagesThemeProvider(preference = themePreference) {
        val palette = LocalMessagesPalette.current

        if (authState.user == null || myUid.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.screenBg)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(24.dp)
                    .testTag("messages_auth_gate"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AmNeonLogoBadge(sizeDp = 76)
                Spacer(Modifier.size(16.dp))
                Text(
                    text = "Sign in to open AM AI Messages",
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = "Connect • Chat • Share",
                    color = palette.emeraldBright,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "AM AI Messages uses your signed-in AM AI account so you can privately chat, share files, and place HD calls with other registered AM AI users.",
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(20.dp))
                Button(
                    onClick = { jarvisViewModel.navigateTo(ScreenDestination.AUTH) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(ctaGradientBrush(palette))
                        .testTag("messages_goto_signin_btn")
                ) {
                    Text("Sign in with Google", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.size(8.dp))
                IconButton(onClick = { jarvisViewModel.navigateBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textMuted)
                }
            }
            return@MessagesThemeProvider
        }

        val activeConversation = remember(conversations, activeConversationId) {
            conversations.firstOrNull { it.id == activeConversationId }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .testTag("am_ai_messages_screen")
        ) {
            if (!errorBanner.isNullOrBlank() || !statusBanner.isNullOrBlank()) {
                val isError = !errorBanner.isNullOrBlank()
                val text = errorBanner ?: statusBanner.orEmpty()
                val bannerColor = if (isError) palette.alertCrimson else palette.emeraldPrimary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerColor.copy(alpha = 0.14f))
                        .border(1.dp, bannerColor.copy(alpha = 0.4f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = text, color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { messagingViewModel.clearBanners() }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss banner", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            pendingSharePlace?.let { stagedPlace ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.emeraldSoftBg)
                        .border(1.dp, palette.emeraldBright.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("messages_pending_place_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = palette.emeraldBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (activeConversation == null) {
                            "Select a chat to share: ${stagedPlace.title}"
                        } else {
                            "Ready to share place: ${stagedPlace.title}"
                        },
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeConversation != null) {
                        Button(
                            onClick = {
                                messagingViewModel.sendSharedLocationMessage(
                                    conversation = activeConversation,
                                    title = stagedPlace.title,
                                    address = stagedPlace.address,
                                    latitude = stagedPlace.latitude,
                                    longitude = stagedPlace.longitude,
                                    placeId = stagedPlace.placeId,
                                    googleMapsUri = stagedPlace.googleMapsUri
                                )
                                jarvisViewModel.consumePendingSharePlaceToMessages()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("messages_send_staged_place_btn")
                        ) {
                            Text("Send Place", fontSize = 11.5.sp, color = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { jarvisViewModel.consumePendingSharePlaceToMessages() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel share place", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWideTablet = maxWidth >= 780.dp

                if (isWideTablet) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .width(360.dp)
                                .fillMaxHeight()
                                .border(1.dp, palette.neonBorder.copy(alpha = 0.45f))
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (activeTab == MessagesTab.SETTINGS) {
                                    MessagesSettingsPane(
                                        publicProfile = publicProfile,
                                        privateConfig = privateConfig,
                                        themePreference = themePreference,
                                        conversationCount = conversations.size,
                                        onBackToChats = { messagingViewModel.setActiveTab(MessagesTab.CHATS) },
                                        onUpdateBio = messagingViewModel::updateBio,
                                        onUpdateTheme = messagingViewModel::updateThemePreference,
                                        onOpenPrivacyDialog = { showPrivacyDialog = true }
                                    )
                                } else {
                                    ConversationListPane(
                                        activeTab = activeTab,
                                        conversations = conversations,
                                        activeConversationId = activeConversationId,
                                        myUid = myUid,
                                        directoryUsers = directoryUsers,
                                        isSearchingUsers = isSearchingUsers,
                                        callHistory = callHistory,
                                        onSelectTab = messagingViewModel::setActiveTab,
                                        onBackDashboard = { jarvisViewModel.navigateBack() },
                                        onSelectConversation = { messagingViewModel.selectConversation(it) },
                                        onSearchDirectory = messagingViewModel::searchDirectoryUsers,
                                        onStartChatWithUser = messagingViewModel::startDirectChatWithUser,
                                        onStartCallWithUser = messagingViewModel::startCallWithUser,
                                        onCallbackFromHistory = messagingViewModel::startCallById,
                                        onOpenNewChat = { messagingViewModel.openNewChatDialog() },
                                        onOpenSettingsTab = { messagingViewModel.setActiveTab(MessagesTab.SETTINGS) }
                                    )
                                }
                            }
                            MessagesBottomNavBar(
                                activeTab = activeTab,
                                totalUnreadCount = totalUnreadCount,
                                onSelectTab = messagingViewModel::setActiveTab
                            )
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (activeConversation != null) {
                                ChatThreadPane(
                                    conversation = activeConversation,
                                    allConversations = conversations,
                                    messages = messages,
                                    hasMoreMessages = hasMoreMessages,
                                    isLoadingOlderMessages = isLoadingOlderMessages,
                                    inChatSearchQuery = inChatSearchQuery,
                                    stagedAttachment = stagedAttachment,
                                    myUid = myUid,
                                    peerProfile = activePeerProfile,
                                    typingUsers = typingUsers,
                                    blockedUsers = blockedUsers,
                                    uploadProgress = uploadProgress,
                                    isRecordingVoiceNote = isRecordingVoiceNote,
                                    recordingDurationSec = recordingDurationSec,
                                    playingAudioMessageId = playingAudioMessageId,
                                    showBackButton = false,
                                    onBack = { messagingViewModel.selectConversation(null) },
                                    onLoadOlderMessages = messagingViewModel::loadOlderMessages,
                                    onInChatSearchChanged = messagingViewModel::updateInChatSearchQuery,
                                    onSendText = { txt, reply -> messagingViewModel.sendTextMessage(activeConversation, txt, reply) },
                                    onTypingChanged = { hasText -> messagingViewModel.notifyComposerTyping(activeConversation.id, hasText) },
                                    onStageAttachment = messagingViewModel::stageAttachment,
                                    onClearStagedAttachment = messagingViewModel::clearStagedAttachment,
                                    onSendStagedAttachment = { cap, reply -> messagingViewModel.sendStagedAttachment(activeConversation, cap, reply) },
                                    onOpenVerifiedAttachment = { msg, onAuthorized ->
                                        val url = msg.mediaUrl ?: return@ChatThreadPane
                                        messagingViewModel.verifyAndOpenAttachment(activeConversation.id, msg.mediaStoragePath, url, onAuthorized)
                                    },
                                    onStartVoiceRecord = messagingViewModel::startVoiceNoteRecording,
                                    onStopAndSendVoiceRecord = { reply -> messagingViewModel.stopAndSendVoiceNote(activeConversation, reply) },
                                    onCancelVoiceRecord = messagingViewModel::cancelVoiceNoteRecording,
                                    onToggleAudioPlayback = messagingViewModel::toggleAudioPlayback,
                                    onEditMessage = { msgId, next -> messagingViewModel.editMessage(activeConversation.id, msgId, next) },
                                    onDeleteMessage = { msg, all -> messagingViewModel.deleteMessage(activeConversation.id, msg, all) },
                                    onToggleReaction = { msg, emoji -> messagingViewModel.toggleReaction(activeConversation.id, msg, emoji) },
                                    onForwardMessage = { targetConv, srcMsg -> messagingViewModel.forwardMessageToConversation(targetConv, srcMsg) },
                                    onStartCall = { type -> messagingViewModel.startCall(activeConversation, type) },
                                    onBlockUser = messagingViewModel::blockUser,
                                    onUnblockUser = messagingViewModel::unblockUser,
                                    onReportUser = { uid -> reportTargetUid = uid },
                                    recordingDurationMs = recordingDurationMs,
                                    recordingAmplitudes = recordingAmplitudes,
                                    recordedVoiceDraft = recordedVoiceDraft,
                                    isPlayingVoicePreview = isPlayingVoicePreview,
                                    voicePreviewPositionMs = voicePreviewPositionMs,
                                    voicePreviewDurationMs = voicePreviewDurationMs,
                                    onStopVoiceForPreview = messagingViewModel::stopVoiceNoteForPreview,
                                    onToggleVoicePreviewPlayback = messagingViewModel::toggleRecordedVoicePreviewPlayback,
                                    onSeekVoicePreview = messagingViewModel::seekRecordedVoicePreview,
                                    onDiscardVoiceDraft = messagingViewModel::discardRecordedVoiceDraft,
                                    onSendRecordedVoiceDraft = { reply -> messagingViewModel.sendRecordedVoiceDraft(activeConversation, reply) },
                                    locationContext = locationContext,
                                    savedPlaces = savedPlaces,
                                    nearbyPlaces = mapsExplorerState.nearbyPlaces,
                                    onSendSharedLocation = { title, address, lat, lng, placeId, uri ->
                                        messagingViewModel.sendSharedLocationMessage(
                                            conversation = activeConversation,
                                            title = title,
                                            address = address,
                                            latitude = lat,
                                            longitude = lng,
                                            placeId = placeId,
                                            googleMapsUri = uri
                                        )
                                    },
                                    onOpenLocationInAmMaps = { sharedLoc ->
                                        jarvisViewModel.openCoordinatesInAmMaps(
                                            title = sharedLoc.title,
                                            latitude = sharedLoc.latitude,
                                            longitude = sharedLoc.longitude,
                                            placeId = sharedLoc.placeId,
                                            googleMapsUri = sharedLoc.googleMapsUri,
                                            address = sharedLoc.addressOrSummary
                                        )
                                    },
                                    onRequestGpsOrRefresh = handleRequestGpsOrRefresh
                                )
                            } else {
                                EmptyConversationPlaceholder()
                            }
                        }
                    }
                } else {
                    // Single-pane mobile layout matching Image 2 (4 screens)
                    BackHandler(enabled = activeConversation != null) {
                        messagingViewModel.selectConversation(null)
                    }
                    BackHandler(enabled = activeConversation == null && activeTab != MessagesTab.CHATS) {
                        messagingViewModel.setActiveTab(MessagesTab.CHATS)
                    }

                    if (activeConversation == null) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                if (activeTab == MessagesTab.SETTINGS) {
                                    MessagesSettingsPane(
                                        publicProfile = publicProfile,
                                        privateConfig = privateConfig,
                                        themePreference = themePreference,
                                        conversationCount = conversations.size,
                                        onBackToChats = { messagingViewModel.setActiveTab(MessagesTab.CHATS) },
                                        onUpdateBio = messagingViewModel::updateBio,
                                        onUpdateTheme = messagingViewModel::updateThemePreference,
                                        onOpenPrivacyDialog = { showPrivacyDialog = true }
                                    )
                                } else {
                                    ConversationListPane(
                                        activeTab = activeTab,
                                        conversations = conversations,
                                        activeConversationId = activeConversationId,
                                        myUid = myUid,
                                        directoryUsers = directoryUsers,
                                        isSearchingUsers = isSearchingUsers,
                                        callHistory = callHistory,
                                        onSelectTab = messagingViewModel::setActiveTab,
                                        onBackDashboard = { jarvisViewModel.navigateBack() },
                                        onSelectConversation = { messagingViewModel.selectConversation(it) },
                                        onSearchDirectory = messagingViewModel::searchDirectoryUsers,
                                        onStartChatWithUser = messagingViewModel::startDirectChatWithUser,
                                        onStartCallWithUser = messagingViewModel::startCallWithUser,
                                        onCallbackFromHistory = messagingViewModel::startCallById,
                                        onOpenNewChat = { messagingViewModel.openNewChatDialog() },
                                        onOpenSettingsTab = { messagingViewModel.setActiveTab(MessagesTab.SETTINGS) }
                                    )
                                }
                            }
                            MessagesBottomNavBar(
                                activeTab = activeTab,
                                totalUnreadCount = totalUnreadCount,
                                onSelectTab = messagingViewModel::setActiveTab
                            )
                        }
                    } else {
                        ChatThreadPane(
                            conversation = activeConversation,
                            allConversations = conversations,
                            messages = messages,
                            hasMoreMessages = hasMoreMessages,
                            isLoadingOlderMessages = isLoadingOlderMessages,
                            inChatSearchQuery = inChatSearchQuery,
                            stagedAttachment = stagedAttachment,
                            myUid = myUid,
                            peerProfile = activePeerProfile,
                            typingUsers = typingUsers,
                            blockedUsers = blockedUsers,
                            uploadProgress = uploadProgress,
                            isRecordingVoiceNote = isRecordingVoiceNote,
                            recordingDurationSec = recordingDurationSec,
                            playingAudioMessageId = playingAudioMessageId,
                            showBackButton = true,
                            onBack = { messagingViewModel.selectConversation(null) },
                            onLoadOlderMessages = messagingViewModel::loadOlderMessages,
                            onInChatSearchChanged = messagingViewModel::updateInChatSearchQuery,
                            onSendText = { txt, reply -> messagingViewModel.sendTextMessage(activeConversation, txt, reply) },
                            onTypingChanged = { hasText -> messagingViewModel.notifyComposerTyping(activeConversation.id, hasText) },
                            onStageAttachment = messagingViewModel::stageAttachment,
                            onClearStagedAttachment = messagingViewModel::clearStagedAttachment,
                            onSendStagedAttachment = { cap, reply -> messagingViewModel.sendStagedAttachment(activeConversation, cap, reply) },
                            onOpenVerifiedAttachment = { msg, onAuthorized ->
                                val url = msg.mediaUrl ?: return@ChatThreadPane
                                messagingViewModel.verifyAndOpenAttachment(activeConversation.id, msg.mediaStoragePath, url) { verifiedUrl ->
                                    onAuthorized(verifiedUrl)
                                }
                            },
                            onStartVoiceRecord = messagingViewModel::startVoiceNoteRecording,
                            onStopAndSendVoiceRecord = { reply -> messagingViewModel.stopAndSendVoiceNote(activeConversation, reply) },
                            onCancelVoiceRecord = messagingViewModel::cancelVoiceNoteRecording,
                            onToggleAudioPlayback = messagingViewModel::toggleAudioPlayback,
                            onEditMessage = { msgId, next -> messagingViewModel.editMessage(activeConversation.id, msgId, next) },
                            onDeleteMessage = { msg, all -> messagingViewModel.deleteMessage(activeConversation.id, msg, all) },
                            onToggleReaction = { msg, emoji -> messagingViewModel.toggleReaction(activeConversation.id, msg, emoji) },
                            onForwardMessage = { targetConv, srcMsg -> messagingViewModel.forwardMessageToConversation(targetConv, srcMsg) },
                            onStartCall = { type -> messagingViewModel.startCall(activeConversation, type) },
                            onBlockUser = messagingViewModel::blockUser,
                            onUnblockUser = messagingViewModel::unblockUser,
                            onReportUser = { uid -> reportTargetUid = uid },
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            recordingDurationMs = recordingDurationMs,
                            recordingAmplitudes = recordingAmplitudes,
                            recordedVoiceDraft = recordedVoiceDraft,
                            isPlayingVoicePreview = isPlayingVoicePreview,
                            voicePreviewPositionMs = voicePreviewPositionMs,
                            voicePreviewDurationMs = voicePreviewDurationMs,
                            onStopVoiceForPreview = messagingViewModel::stopVoiceNoteForPreview,
                            onToggleVoicePreviewPlayback = messagingViewModel::toggleRecordedVoicePreviewPlayback,
                            onSeekVoicePreview = messagingViewModel::seekRecordedVoicePreview,
                            onDiscardVoiceDraft = messagingViewModel::discardRecordedVoiceDraft,
                            onSendRecordedVoiceDraft = { reply -> messagingViewModel.sendRecordedVoiceDraft(activeConversation, reply) },
                            locationContext = locationContext,
                            savedPlaces = savedPlaces,
                            nearbyPlaces = mapsExplorerState.nearbyPlaces,
                            onSendSharedLocation = { title, address, lat, lng, placeId, uri ->
                                messagingViewModel.sendSharedLocationMessage(
                                    conversation = activeConversation,
                                    title = title,
                                    address = address,
                                    latitude = lat,
                                    longitude = lng,
                                    placeId = placeId,
                                    googleMapsUri = uri
                                )
                            },
                            onOpenLocationInAmMaps = { sharedLoc ->
                                jarvisViewModel.openCoordinatesInAmMaps(
                                    title = sharedLoc.title,
                                    latitude = sharedLoc.latitude,
                                    longitude = sharedLoc.longitude,
                                    placeId = sharedLoc.placeId,
                                    googleMapsUri = sharedLoc.googleMapsUri,
                                    address = sharedLoc.addressOrSummary
                                )
                            },
                            onRequestGpsOrRefresh = handleRequestGpsOrRefresh
                        )
                    }
                }
            }
        }

        if (isNewChatOpen) {
            ContactSearchDialog(
                initialQuery = newChatPrefill,
                isLoading = isSearchingUsers,
                results = directoryUsers,
                errorText = directoryError,
                onSearchQueryChanged = messagingViewModel::searchDirectoryUsers,
                onStartChat = messagingViewModel::startDirectChatWithUser,
                onStartCall = messagingViewModel::startCallWithUser,
                onDismiss = messagingViewModel::closeNewChatDialog
            )
        }

        if (showPrivacyDialog) {
            MessagesPrivacyDialog(
                config = privateConfig,
                blockedUsers = blockedUsers,
                onSavePrivacy = messagingViewModel::updatePrivacy,
                onUnblock = messagingViewModel::unblockUser,
                onDismiss = { showPrivacyDialog = false }
            )
        }

        reportTargetUid?.let { uidToReport ->
            val name = activeConversation?.participantProfiles?.get(uidToReport)?.displayName ?: "AM AI User"
            ReportAbuseDialog(
                targetName = name,
                onSubmit = { reason ->
                    messagingViewModel.reportUser(uidToReport, activeConversation?.id, reason)
                },
                onDismiss = { reportTargetUid = null }
            )
        }
    }
}

@Composable
private fun MessagesBottomNavBar(
    activeTab: MessagesTab,
    totalUnreadCount: Int,
    onSelectTab: (MessagesTab) -> Unit
) {
    val palette = LocalMessagesPalette.current
    Column {
        HorizontalDivider(color = palette.neonBorder.copy(alpha = 0.45f))
        NavigationBar(
            containerColor = palette.surfaceBg,
            contentColor = palette.textPrimary,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val itemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = palette.emeraldBright,
                selectedTextColor = palette.emeraldBright,
                indicatorColor = palette.emeraldSoftBg,
                unselectedIconColor = palette.textMuted,
                unselectedTextColor = palette.textMuted
            )

            NavigationBarItem(
                selected = activeTab == MessagesTab.CHATS,
                onClick = { onSelectTab(MessagesTab.CHATS) },
                icon = {
                    if (totalUnreadCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(containerColor = palette.accentViolet, contentColor = Color.White) {
                                    Text(if (totalUnreadCount > 99) "99+" else totalUnreadCount.toString(), fontSize = 10.sp)
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = stringResource(R.string.messages_tab_chats))
                        }
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = stringResource(R.string.messages_tab_chats))
                    }
                },
                label = { Text(stringResource(R.string.messages_tab_chats), fontSize = 11.5.sp) },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_chats")
            )

            NavigationBarItem(
                selected = activeTab == MessagesTab.CONTACTS,
                onClick = { onSelectTab(MessagesTab.CONTACTS) },
                icon = { Icon(Icons.Default.People, contentDescription = stringResource(R.string.messages_tab_contacts)) },
                label = { Text(stringResource(R.string.messages_tab_contacts), fontSize = 11.5.sp) },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_contacts")
            )

            NavigationBarItem(
                selected = activeTab == MessagesTab.CALLS,
                onClick = { onSelectTab(MessagesTab.CALLS) },
                icon = { Icon(Icons.Default.Call, contentDescription = stringResource(R.string.messages_tab_calls)) },
                label = { Text(stringResource(R.string.messages_tab_calls), fontSize = 11.5.sp) },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_calls")
            )

            NavigationBarItem(
                selected = activeTab == MessagesTab.SETTINGS,
                onClick = { onSelectTab(MessagesTab.SETTINGS) },
                icon = { Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.messages_settings_title)) },
                label = { Text(stringResource(R.string.messages_settings_title), fontSize = 11.5.sp) },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_settings")
            )
        }
    }
}

@Composable
private fun EmptyConversationPlaceholder() {
    val palette = LocalMessagesPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.chatCanvasBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AmNeonLogoBadge(sizeDp = 84)
        Spacer(Modifier.size(16.dp))
        Text(
            text = stringResource(R.string.messages_title),
            color = palette.textPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.size(4.dp))
        Text(
            text = "Connect • Chat • Share",
            color = palette.emeraldBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.messages_subtitle),
            color = palette.textMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}
