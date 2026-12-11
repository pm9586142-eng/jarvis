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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.messaging.MessagingViewModel
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

@Composable
fun MessagesScreen(
    jarvisViewModel: JarvisViewModel,
    messagingViewModel: MessagingViewModel
) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current

    val authState by jarvisViewModel.authState.collectAsState()
    val myUid = messagingViewModel.repository.currentUid()

    val publicProfile by messagingViewModel.publicProfile.collectAsState()
    val privateConfig by messagingViewModel.privateConfig.collectAsState()
    val conversations by messagingViewModel.conversations.collectAsState()
    val activeConversationId by messagingViewModel.activeConversationId.collectAsState()
    val messages by messagingViewModel.messages.collectAsState()
    val typingUsers by messagingViewModel.typingUsers.collectAsState()
    val activePeerProfile by messagingViewModel.activePeerProfile.collectAsState()
    val blockedUsers by messagingViewModel.blockedUsers.collectAsState()

    val errorBanner by messagingViewModel.errorBanner.collectAsState()
    val statusBanner by messagingViewModel.statusBanner.collectAsState()
    val uploadProgress by messagingViewModel.uploadProgress.collectAsState()

    val otpStep by messagingViewModel.otpStep.collectAsState()
    val otpPhoneE164 by messagingViewModel.otpPhoneE164.collectAsState()
    val otpError by messagingViewModel.otpError.collectAsState()

    val isNewChatOpen by messagingViewModel.isNewChatDialogOpen.collectAsState()
    val newChatPrefill by messagingViewModel.newChatPrefillPhone.collectAsState()
    val isLookingUpPhone by messagingViewModel.isLookingUpPhone.collectAsState()
    val lookupResult by messagingViewModel.lookupResult.collectAsState()
    val lookupError by messagingViewModel.lookupError.collectAsState()

    val isRecordingVoiceNote by messagingViewModel.isRecordingVoiceNote.collectAsState()
    val recordingDurationSec by messagingViewModel.recordingDurationSec.collectAsState()
    val playingAudioMessageId by messagingViewModel.playingAudioMessageId.collectAsState()

    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showGroupInfoDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var reportTargetUid by remember { mutableStateOf<String?>(null) }

    // Request POST_NOTIFICATIONS cleanly when entering AM AI Messages on Android 13+
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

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

    if (authState.user == null || myUid.isBlank()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.screenBg)
                .padding(24.dp)
                .testTag("messages_auth_gate"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = tokens.accentBright,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.size(12.dp))
            Text(
                text = "Sign in to open AM AI Messages",
                color = tokens.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = "AM AI Messages uses your Google-authenticated Firebase account and verified mobile number for real-time Android & Web chat.",
                color = tokens.textMuted,
                fontSize = 13.sp
            )
            Spacer(Modifier.size(18.dp))
            Button(
                onClick = { jarvisViewModel.navigateTo(ScreenDestination.AUTH) },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("messages_goto_signin_btn")
            ) {
                Text("Sign in with Google")
            }
            Spacer(Modifier.size(8.dp))
            IconButton(onClick = { jarvisViewModel.navigateBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.textMuted)
            }
        }
        return
    }

    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBg)
            .testTag("am_ai_messages_screen")
    ) {
        if (!errorBanner.isNullOrBlank() || !statusBanner.isNullOrBlank()) {
            val isError = !errorBanner.isNullOrBlank()
            val text = errorBanner ?: statusBanner.orEmpty()
            val bannerColor = if (isError) AlertCrimson else SentinelEmerald
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerColor.copy(alpha = 0.16f))
                    .border(1.dp, bannerColor.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = text, color = tokens.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { messagingViewModel.clearBanners() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss banner", tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWideTablet = maxWidth >= 780.dp

            if (isWideTablet) {
                Row(modifier = Modifier.fillMaxSize()) {
                    ConversationListPane(
                        conversations = conversations,
                        activeConversationId = activeConversationId,
                        myUid = myUid,
                        publicProfile = publicProfile,
                        privateConfig = privateConfig,
                        otpStep = otpStep,
                        otpPhoneE164 = otpPhoneE164,
                        otpError = otpError,
                        onBackDashboard = { jarvisViewModel.navigateBack() },
                        onSelectConversation = { messagingViewModel.selectConversation(it) },
                        onOpenNewChat = { messagingViewModel.openNewChatDialog() },
                        onOpenNewGroup = { showCreateGroupDialog = true },
                        onOpenPrivacy = { showPrivacyDialog = true },
                        onSendOtp = messagingViewModel::sendPhoneOtp,
                        onVerifyOtp = messagingViewModel::verifyOtpCode,
                        onResetOtp = messagingViewModel::resetOtpFlow,
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .border(1.dp, tokens.glassBorder)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (activeConversation != null) {
                            ChatThreadPane(
                                conversation = activeConversation,
                                allConversations = conversations,
                                messages = messages,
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
                                onSendText = { txt, reply -> messagingViewModel.sendTextMessage(activeConversation, txt, reply) },
                                onTypingChanged = { hasText -> messagingViewModel.notifyComposerTyping(activeConversation.id, hasText) },
                                onAttachUri = { uri, type, reply -> messagingViewModel.uploadAndSendAttachment(activeConversation, uri, type, "", reply) },
                                onStartVoiceRecord = messagingViewModel::startVoiceNoteRecording,
                                onStopAndSendVoiceRecord = { reply -> messagingViewModel.stopAndSendVoiceNote(activeConversation, reply) },
                                onCancelVoiceRecord = messagingViewModel::cancelVoiceNoteRecording,
                                onToggleAudioPlayback = messagingViewModel::toggleAudioPlayback,
                                onEditMessage = { msgId, next -> messagingViewModel.editMessage(activeConversation.id, msgId, next) },
                                onDeleteMessage = { msg, all -> messagingViewModel.deleteMessage(activeConversation.id, msg, all) },
                                onToggleReaction = { msg, emoji -> messagingViewModel.toggleReaction(activeConversation.id, msg, emoji) },
                                onForwardMessage = { targetConv, srcMsg -> messagingViewModel.forwardMessageToConversation(targetConv, srcMsg) },
                                onStartCall = { type -> messagingViewModel.startCall(activeConversation, type) },
                                onOpenGroupInfo = { showGroupInfoDialog = true },
                                onBlockUser = messagingViewModel::blockUser,
                                onUnblockUser = messagingViewModel::unblockUser,
                                onReportUser = { uid -> reportTargetUid = uid }
                            )
                        } else {
                            EmptyConversationPlaceholder()
                        }
                    }
                }
            } else {
                // Single-pane mobile layout with BackHandler from thread -> conversation list
                BackHandler(enabled = activeConversation != null) {
                    messagingViewModel.selectConversation(null)
                }

                if (activeConversation == null) {
                    ConversationListPane(
                        conversations = conversations,
                        activeConversationId = activeConversationId,
                        myUid = myUid,
                        publicProfile = publicProfile,
                        privateConfig = privateConfig,
                        otpStep = otpStep,
                        otpPhoneE164 = otpPhoneE164,
                        otpError = otpError,
                        onBackDashboard = { jarvisViewModel.navigateBack() },
                        onSelectConversation = { messagingViewModel.selectConversation(it) },
                        onOpenNewChat = { messagingViewModel.openNewChatDialog() },
                        onOpenNewGroup = { showCreateGroupDialog = true },
                        onOpenPrivacy = { showPrivacyDialog = true },
                        onSendOtp = messagingViewModel::sendPhoneOtp,
                        onVerifyOtp = messagingViewModel::verifyOtpCode,
                        onResetOtp = messagingViewModel::resetOtpFlow
                    )
                } else {
                    ChatThreadPane(
                        conversation = activeConversation,
                        allConversations = conversations,
                        messages = messages,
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
                        onSendText = { txt, reply -> messagingViewModel.sendTextMessage(activeConversation, txt, reply) },
                        onTypingChanged = { hasText -> messagingViewModel.notifyComposerTyping(activeConversation.id, hasText) },
                        onAttachUri = { uri, type, reply -> messagingViewModel.uploadAndSendAttachment(activeConversation, uri, type, "", reply) },
                        onStartVoiceRecord = messagingViewModel::startVoiceNoteRecording,
                        onStopAndSendVoiceRecord = { reply -> messagingViewModel.stopAndSendVoiceNote(activeConversation, reply) },
                        onCancelVoiceRecord = messagingViewModel::cancelVoiceNoteRecording,
                        onToggleAudioPlayback = messagingViewModel::toggleAudioPlayback,
                        onEditMessage = { msgId, next -> messagingViewModel.editMessage(activeConversation.id, msgId, next) },
                        onDeleteMessage = { msg, all -> messagingViewModel.deleteMessage(activeConversation.id, msg, all) },
                        onToggleReaction = { msg, emoji -> messagingViewModel.toggleReaction(activeConversation.id, msg, emoji) },
                        onForwardMessage = { targetConv, srcMsg -> messagingViewModel.forwardMessageToConversation(targetConv, srcMsg) },
                        onStartCall = { type -> messagingViewModel.startCall(activeConversation, type) },
                        onOpenGroupInfo = { showGroupInfoDialog = true },
                        onBlockUser = messagingViewModel::blockUser,
                        onUnblockUser = messagingViewModel::unblockUser,
                        onReportUser = { uid -> reportTargetUid = uid }
                    )
                }
            }
        }
    }

    if (isNewChatOpen) {
        NewChatLookupDialog(
            initialPhone = newChatPrefill,
            isLoading = isLookingUpPhone,
            lookupResult = lookupResult,
            lookupError = lookupError,
            onSearchPhone = messagingViewModel::lookupPhoneNumber,
            onStartChat = messagingViewModel::startDirectChatWithLookup,
            onDismiss = messagingViewModel::closeNewChatDialog
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onLookupPhone = { phone, dial -> messagingViewModel.repository.lookupUserByPhone(phone, dial) },
            onCreateGroup = { title, members, photoUri ->
                messagingViewModel.createGroup(title, members, photoUri) {
                    showCreateGroupDialog = false
                }
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    if (showGroupInfoDialog && activeConversation != null && activeConversation.type == "GROUP") {
        GroupInfoDialog(
            conversation = activeConversation,
            myUid = myUid,
            onAddMemberByPhone = { phone, dial, cb ->
                messagingViewModel.addMemberToGroupByPhone(activeConversation, phone, dial, cb)
            },
            onPromoteAdmin = { uid -> messagingViewModel.promoteGroupAdmin(activeConversation, uid) },
            onRemoveMember = { uid -> messagingViewModel.removeGroupMember(activeConversation, uid) },
            onUpdateTitle = { next -> messagingViewModel.updateGroupTitle(activeConversation.id, next) },
            onDismiss = { showGroupInfoDialog = false }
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

@Composable
private fun EmptyConversationPlaceholder() {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Chat,
            contentDescription = null,
            tint = tokens.accentBright,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.size(12.dp))
        Text(
            text = stringResource(R.string.messages_title),
            color = tokens.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = stringResource(R.string.messages_subtitle),
            color = tokens.textMuted,
            fontSize = 12.5.sp
        )
    }
}
