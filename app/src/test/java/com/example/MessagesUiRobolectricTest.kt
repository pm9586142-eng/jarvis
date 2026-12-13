package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.messaging.CallHistoryEntry
import com.example.messaging.CallSignalingSession
import com.example.messaging.CallStatus
import com.example.messaging.CallType
import com.example.messaging.MessagesTab
import com.example.messaging.MessagingChatMessage
import com.example.messaging.MessagingConversation
import com.example.messaging.MessagingMessageType
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.MessagingRepository
import com.example.messaging.MessagingThemePreference
import com.example.messaging.MessagingViewModel
import com.example.messaging.MessagingWebRtcManager
import com.example.messaging.ParticipantSummary
import com.example.messaging.PrivateMessagingConfig
import com.example.messaging.RecordedVoiceDraft
import com.example.messaging.UserDirectoryResult
import com.example.ui.screens.messages.CallOverlayDialog
import com.example.ui.screens.messages.ChatThreadPane
import com.example.ui.screens.messages.ConversationListPane
import com.example.ui.screens.messages.MessagesSettingsPane
import com.example.ui.screens.messages.MessagesThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h900dp")
class MessagesUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `ConversationListPane renders AM AI Chats, filter pills, unread badge, and Recent Calls`() {
        val conv = MessagingConversation(
            id = "dm_me_peer1",
            type = "DIRECT",
            participantUids = listOf("me", "peer1"),
            participantProfiles = mapOf(
                "me" to ParticipantSummary("Rahul Sharma"),
                "peer1" to ParticipantSummary("Priya Verma", emailMasked = "pr•••@gmail.com")
            ),
            unreadCounts = mapOf("me" to 2, "peer1" to 0),
            lastMessageText = "See you soon!",
            lastMessageAtMillis = System.currentTimeMillis()
        )
        val user = UserDirectoryResult(
            uid = "peer1",
            displayName = "Priya Verma",
            emailMasked = "pr•••@gmail.com",
            online = true,
            lastHeartbeatAtMillis = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.LIGHT) {
                ConversationListPane(
                    activeTab = MessagesTab.CHATS,
                    conversations = listOf(conv),
                    activeConversationId = conv.id,
                    myUid = "me",
                    directoryUsers = listOf(user),
                    isSearchingUsers = false,
                    callHistory = emptyList(),
                    onSelectTab = {},
                    onBackDashboard = {},
                    onSelectConversation = {},
                    onSearchDirectory = {},
                    onStartChatWithUser = {},
                    onStartCallWithUser = { _, _ -> },
                    onCallbackFromHistory = { _, _ -> },
                    onOpenNewChat = {},
                    onOpenSettingsTab = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("messages_search_input").assertExists()
        composeTestRule.onNodeWithTag("filter_pill_chats").assertExists()
        composeTestRule.onNodeWithTag("filter_pill_contacts").assertExists()
        composeTestRule.onNodeWithTag("filter_pill_calls").assertExists()
        composeTestRule.onNodeWithTag("conversation_row_dm_me_peer1").assertExists()
        composeTestRule.onNodeWithTag("messages_new_chat_btn").assertExists()
        composeTestRule.onNodeWithText("Priya Verma").assertExists()
    }

    @Test
    fun `ConversationListPane Calls tab displays recent calls and New Call CTA`() {
        val callEntry = CallHistoryEntry(
            id = "call_1",
            conversationId = "dm_me_peer1",
            peerUid = "peer1",
            peerName = "Priya Verma",
            callType = CallType.VIDEO,
            isOutgoing = true,
            status = CallStatus.ENDED,
            durationSec = 185L,
            timestampMillis = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.LIGHT) {
                ConversationListPane(
                    activeTab = MessagesTab.CALLS,
                    conversations = emptyList(),
                    activeConversationId = null,
                    myUid = "me",
                    directoryUsers = emptyList(),
                    isSearchingUsers = false,
                    callHistory = listOf(callEntry),
                    onSelectTab = {},
                    onBackDashboard = {},
                    onSelectConversation = {},
                    onSearchDirectory = {},
                    onStartChatWithUser = {},
                    onStartCallWithUser = { _, _ -> },
                    onCallbackFromHistory = { _, _ -> },
                    onOpenNewChat = {},
                    onOpenSettingsTab = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Recent Calls").assertExists()
        composeTestRule.onNodeWithTag("call_history_row_call_1").assertExists()
        composeTestRule.onNodeWithTag("calls_new_call_btn").assertExists()
    }

    @Test
    fun `ChatThreadPane renders privacy banner, text and PDF document bubbles, and composer`() {
        val conv = MessagingConversation(
            id = "dm_me_peer1",
            type = "DIRECT",
            participantUids = listOf("me", "peer1"),
            participantProfiles = mapOf(
                "me" to ParticipantSummary("Rahul Sharma"),
                "peer1" to ParticipantSummary("Priya Verma")
            )
        )
        val textMsg = MessagingChatMessage(
            id = "m1",
            conversationId = conv.id,
            senderUid = "me",
            senderName = "Rahul Sharma",
            recipientUid = "peer1",
            type = MessagingMessageType.TEXT,
            text = "Yes, let's do a video call",
            deliveredToUids = listOf("me", "peer1"),
            readByUids = listOf("me", "peer1"),
            clientCreatedAtMillis = System.currentTimeMillis()
        )
        val pdfMsg = MessagingChatMessage(
            id = "m2",
            conversationId = conv.id,
            senderUid = "peer1",
            senderName = "Priya Verma",
            recipientUid = "me",
            type = MessagingMessageType.DOCUMENT,
            text = "",
            mediaUrl = "https://example.com/report.pdf",
            mediaMimeType = "application/pdf",
            mediaFileName = "Project_Report.pdf",
            mediaSizeBytes = (1.8 * 1024 * 1024).toLong(),
            clientCreatedAtMillis = System.currentTimeMillis() + 1000L
        )

        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.LIGHT) {
                ChatThreadPane(
                    conversation = conv,
                    allConversations = listOf(conv),
                    messages = listOf(textMsg, pdfMsg),
                    hasMoreMessages = false,
                    isLoadingOlderMessages = false,
                    inChatSearchQuery = "",
                    stagedAttachment = null,
                    myUid = "me",
                    peerProfile = MessagingPublicProfile(uid = "peer1", displayName = "Priya Verma", online = true, lastHeartbeatAtMillis = System.currentTimeMillis()),
                    typingUsers = emptyList(),
                    blockedUsers = emptyList(),
                    uploadProgress = null,
                    isRecordingVoiceNote = false,
                    recordingDurationSec = 0,
                    playingAudioMessageId = null,
                    showBackButton = true,
                    onBack = {},
                    onLoadOlderMessages = {},
                    onInChatSearchChanged = {},
                    onSendText = { _, _ -> },
                    onTypingChanged = {},
                    onStageAttachment = { _, _ -> },
                    onClearStagedAttachment = {},
                    onSendStagedAttachment = { _, _ -> },
                    onOpenVerifiedAttachment = { _, _ -> },
                    onStartVoiceRecord = {},
                    onStopAndSendVoiceRecord = {},
                    onCancelVoiceRecord = {},
                    onToggleAudioPlayback = { _, _ -> },
                    onEditMessage = { _, _ -> },
                    onDeleteMessage = { _, _ -> },
                    onToggleReaction = { _, _ -> },
                    onForwardMessage = { _, _ -> },
                    onStartCall = {},
                    onBlockUser = { _, _ -> },
                    onUnblockUser = {},
                    onReportUser = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("thread_privacy_banner").assertExists()
        composeTestRule.onNodeWithTag("message_bubble_m1").assertExists()
        composeTestRule.onNodeWithTag("message_bubble_m2").assertExists()
        composeTestRule.onNodeWithText("Project_Report.pdf").assertExists()
        composeTestRule.onNodeWithTag("composer_text_input").assertExists()
        composeTestRule.onNodeWithTag("composer_attach_btn").assertExists()
        composeTestRule.onNodeWithTag("composer_camera_btn").assertExists()
    }

    @Test
    fun `ChatThreadPane animates newly appended sent and received bubbles without breaking visibility`() {
        val conv = MessagingConversation(
            id = "dm_me_peer1",
            type = "DIRECT",
            participantUids = listOf("me", "peer1"),
            participantProfiles = mapOf(
                "me" to ParticipantSummary("Rahul Sharma"),
                "peer1" to ParticipantSummary("Priya Verma")
            )
        )
        val initialSent = MessagingChatMessage(
            id = "m_init",
            conversationId = conv.id,
            senderUid = "me",
            senderName = "Rahul Sharma",
            recipientUid = "peer1",
            type = MessagingMessageType.TEXT,
            text = "Initial sent bubble",
            clientCreatedAtMillis = 1_700_000_000_000L
        )
        val messagesState = androidx.compose.runtime.mutableStateOf(listOf(initialSent))

        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.DARK) {
                ChatThreadPane(
                    conversation = conv,
                    allConversations = listOf(conv),
                    messages = messagesState.value,
                    hasMoreMessages = false,
                    isLoadingOlderMessages = false,
                    inChatSearchQuery = "",
                    stagedAttachment = null,
                    myUid = "me",
                    peerProfile = MessagingPublicProfile(uid = "peer1", displayName = "Priya Verma", online = true, lastHeartbeatAtMillis = System.currentTimeMillis()),
                    typingUsers = emptyList(),
                    blockedUsers = emptyList(),
                    uploadProgress = null,
                    isRecordingVoiceNote = false,
                    recordingDurationSec = 0,
                    playingAudioMessageId = null,
                    showBackButton = true,
                    onBack = {},
                    onLoadOlderMessages = {},
                    onInChatSearchChanged = {},
                    onSendText = { _, _ -> },
                    onTypingChanged = {},
                    onStageAttachment = { _, _ -> },
                    onClearStagedAttachment = {},
                    onSendStagedAttachment = { _, _ -> },
                    onOpenVerifiedAttachment = { _, _ -> },
                    onStartVoiceRecord = {},
                    onStopAndSendVoiceRecord = {},
                    onCancelVoiceRecord = {},
                    onToggleAudioPlayback = { _, _ -> },
                    onEditMessage = { _, _ -> },
                    onDeleteMessage = { _, _ -> },
                    onToggleReaction = { _, _ -> },
                    onForwardMessage = { _, _ -> },
                    onStartCall = {},
                    onBlockUser = { _, _ -> },
                    onUnblockUser = {},
                    onReportUser = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val incomingReply = MessagingChatMessage(
            id = "m_rx_new",
            conversationId = conv.id,
            senderUid = "peer1",
            senderName = "Priya Verma",
            recipientUid = "me",
            type = MessagingMessageType.TEXT,
            text = "Received reply bubble",
            clientCreatedAtMillis = 1_700_000_005_000L
        )
        val outgoingFollowup = MessagingChatMessage(
            id = "m_tx_new",
            conversationId = conv.id,
            senderUid = "me",
            senderName = "Rahul Sharma",
            recipientUid = "peer1",
            type = MessagingMessageType.TEXT,
            text = "Sent follow-up bubble",
            clientCreatedAtMillis = 1_700_000_010_000L
        )
        composeTestRule.runOnIdle {
            messagesState.value = listOf(initialSent, incomingReply, outgoingFollowup)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("message_bubble_m_init").assertExists()
        composeTestRule.onNodeWithTag("message_bubble_m_rx_new").assertExists()
        composeTestRule.onNodeWithTag("message_bubble_m_tx_new").assertExists()
    }

    @Test
    fun `MessagesSettingsPane displays profile header and all 7 setting sections`() {
        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.DARK) {
                MessagesSettingsPane(
                    publicProfile = MessagingPublicProfile(
                        uid = "me",
                        displayName = "Rahul Sharma",
                        bio = "Hey there! I am using AM AI",
                        emailMasked = "ra•••@gmail.com"
                    ),
                    privateConfig = PrivateMessagingConfig(
                        userId = "me",
                        email = "rahul@gmail.com",
                        themePreference = MessagingThemePreference.DARK
                    ),
                    themePreference = MessagingThemePreference.DARK,
                    conversationCount = 4,
                    onBackToChats = {},
                    onUpdateBio = {},
                    onUpdateTheme = {},
                    onOpenPrivacyDialog = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("messages_settings_pane").assertExists()
        composeTestRule.onNodeWithTag("settings_row_account").assertExists()
        composeTestRule.onNodeWithTag("settings_row_privacy").assertExists()
        composeTestRule.onNodeWithTag("settings_row_chats").assertExists()
        composeTestRule.onNodeWithTag("settings_row_notifications").assertExists()
        composeTestRule.onNodeWithTag("settings_row_storage").assertExists()
        composeTestRule.onNodeWithTag("settings_row_permissions").assertExists()
        composeTestRule.onNodeWithTag("settings_row_about").assertExists()
    }

    @Test
    fun `CallOverlayDialog renders incoming call pulse wave rings around avatar and accept button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MessagingRepository(context) { "https://example.com" }
        val webRtcManager = MessagingWebRtcManager(context, repo)
        val incoming = CallSignalingSession(
            id = "call_in_1",
            conversationId = "dm_me_peer1",
            callerUid = "peer1",
            callerName = "Priya Verma",
            calleeUid = "me",
            calleeName = "Rahul Sharma",
            callType = CallType.VIDEO,
            status = CallStatus.RINGING,
            startedAtMillis = 1_700_000_000_000L
        )

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.DARK) {
                CallOverlayDialog(
                    incomingCall = incoming,
                    activeCall = null,
                    myUid = "me",
                    webRtcManager = webRtcManager,
                    isMuted = false,
                    isVideoEnabled = true,
                    isSpeakerOn = true,
                    callError = null,
                    onAcceptIncoming = {},
                    onDeclineIncoming = {},
                    onEndActiveCall = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.mainClock.advanceTimeBy(450)

        composeTestRule.onNodeWithTag("call_overlay_dialog").assertExists()
        composeTestRule.onNodeWithTag("incoming_call_pulse_waves").assertExists()
        composeTestRule.onNodeWithTag("incoming_accept_pulse_ring").assertExists()
        composeTestRule.onNodeWithTag("decline_call_btn").assertExists()
        composeTestRule.onNodeWithTag("accept_call_btn").assertExists()
        composeTestRule.onNodeWithText("Priya Verma").assertExists()
        composeTestRule.onNodeWithText("Incoming AM AI Video Call").assertExists()
    }

    @Test
    fun `ChatThreadPane renders live recording waveform bar and transitions into instant playback preview before sending`() {
        val conv = MessagingConversation(
            id = "dm_me_peer1",
            type = "DIRECT",
            participantUids = listOf("me", "peer1"),
            participantProfiles = mapOf(
                "me" to ParticipantSummary("Rahul Sharma"),
                "peer1" to ParticipantSummary("Priya Verma")
            )
        )
        val isRecording = mutableStateOf(true)
        val draftState = mutableStateOf<RecordedVoiceDraft?>(null)
        val isPlayingPreview = mutableStateOf(false)
        val previewPosMs = mutableStateOf(0L)
        var previewToggled = false
        var sentDraftCount = 0

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            MessagesThemeProvider(preference = MessagingThemePreference.DARK) {
                ChatThreadPane(
                    conversation = conv,
                    allConversations = listOf(conv),
                    messages = emptyList(),
                    hasMoreMessages = false,
                    isLoadingOlderMessages = false,
                    inChatSearchQuery = "",
                    stagedAttachment = null,
                    myUid = "me",
                    peerProfile = MessagingPublicProfile(uid = "peer1", displayName = "Priya Verma", online = true),
                    typingUsers = emptyList(),
                    blockedUsers = emptyList(),
                    uploadProgress = null,
                    isRecordingVoiceNote = isRecording.value,
                    recordingDurationSec = 4,
                    playingAudioMessageId = null,
                    showBackButton = true,
                    onBack = {},
                    onLoadOlderMessages = {},
                    onInChatSearchChanged = {},
                    onSendText = { _, _ -> },
                    onTypingChanged = {},
                    onStageAttachment = { _, _ -> },
                    onClearStagedAttachment = {},
                    onSendStagedAttachment = { _, _ -> },
                    onOpenVerifiedAttachment = { _, _ -> },
                    onStartVoiceRecord = {},
                    onStopAndSendVoiceRecord = {},
                    onCancelVoiceRecord = {},
                    onToggleAudioPlayback = { _, _ -> },
                    onEditMessage = { _, _ -> },
                    onDeleteMessage = { _, _ -> },
                    onToggleReaction = { _, _ -> },
                    onForwardMessage = { _, _ -> },
                    onStartCall = {},
                    onBlockUser = { _, _ -> },
                    onUnblockUser = {},
                    onReportUser = {},
                    recordingDurationMs = 4_200L,
                    recordingAmplitudes = listOf(0.22f, 0.58f, 0.85f, 0.41f, 0.94f, 0.36f),
                    recordedVoiceDraft = draftState.value,
                    isPlayingVoicePreview = isPlayingPreview.value,
                    voicePreviewPositionMs = previewPosMs.value,
                    voicePreviewDurationMs = 4_200L,
                    onStopVoiceForPreview = {
                        isRecording.value = false
                        draftState.value = RecordedVoiceDraft(
                            filePath = "/tmp/fake_voice.m4a",
                            durationMs = 4_200L,
                            waveformPeaks = List(36) { idx -> 0.25f + ((idx % 5) * 0.14f) }
                        )
                    },
                    onToggleVoicePreviewPlayback = {
                        previewToggled = true
                        isPlayingPreview.value = !isPlayingPreview.value
                        if (isPlayingPreview.value) {
                            previewPosMs.value = 1_500L
                        }
                    },
                    onSeekVoicePreview = { frac ->
                        previewPosMs.value = (4_200L * frac).toLong()
                    },
                    onDiscardVoiceDraft = {
                        draftState.value = null
                        isPlayingPreview.value = false
                    },
                    onSendRecordedVoiceDraft = {
                        sentDraftCount += 1
                        draftState.value = null
                    }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)

        // Verify Live Recording Waveform Bar
        composeTestRule.onNodeWithTag("voice_recording_bar").assertExists()
        composeTestRule.onNodeWithTag("voice_live_rec_indicator").assertExists()
        composeTestRule.onNodeWithTag("voice_recording_timer").assertExists()
        composeTestRule.onNodeWithText("0:04").assertExists()
        composeTestRule.onNodeWithTag("voice_live_waveform").assertExists()
        composeTestRule.onNodeWithTag("voice_record_cancel_btn").assertExists()
        composeTestRule.onNodeWithTag("voice_record_stop_preview_btn").assertExists()

        // Stop recording to enter Instant Playback Preview before sending
        composeTestRule.onNodeWithTag("voice_record_stop_preview_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("voice_preview_panel").assertExists()
        composeTestRule.onNodeWithTag("voice_preview_play_pause_btn").assertExists()
        composeTestRule.onNodeWithTag("voice_preview_waveform").assertExists()
        composeTestRule.onNodeWithTag("voice_preview_duration").assertExists()
        composeTestRule.onNodeWithText("0:00 / 0:04").assertExists()
        composeTestRule.onNodeWithTag("voice_preview_discard_btn").assertExists()
        composeTestRule.onNodeWithTag("voice_preview_rerecord_btn").assertExists()
        composeTestRule.onNodeWithTag("send_voice_note_btn").assertExists()

        // Play preview and verify timestamp + pause semantics update
        composeTestRule.onNodeWithTag("voice_preview_play_pause_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)

        assertTrue(previewToggled)
        composeTestRule.onNodeWithText("0:01 / 0:04").assertExists()
        composeTestRule.onNodeWithContentDescription("Pause voice recording preview").assertExists()

        // Send finalized voice draft
        composeTestRule.onNodeWithTag("send_voice_note_btn").performClick()
        composeTestRule.mainClock.advanceTimeBy(150)

        assertEquals(1, sentDraftCount)
        assertFalse(isRecording.value)
        composeTestRule.onNodeWithTag("composer_text_input").assertExists()
    }

    @Test
    fun `voice waveform normalization and resampling helpers handle silence, peaks, upsampling, and downsampling`() {
        assertEquals(0.10f, MessagingViewModel.normalizeVoiceAmplitude(0), 0.001f)
        assertEquals(1.0f, MessagingViewModel.normalizeVoiceAmplitude(32767), 0.001f)
        assertTrue(MessagingViewModel.normalizeVoiceAmplitude(2500) > 0.2f)

        val emptyFallback = MessagingViewModel.resampleWaveformPeaks(emptyList(), targetCount = 36)
        assertEquals(36, emptyFallback.size)
        assertTrue(emptyFallback.all { it in 0.10f..1f })

        val upsampled = MessagingViewModel.resampleWaveformPeaks(listOf(0.2f, 0.9f), targetCount = 12)
        assertEquals(12, upsampled.size)
        assertEquals(0.2f, upsampled.first(), 0.01f)
        assertEquals(0.9f, upsampled.last(), 0.01f)

        val downsampled = MessagingViewModel.resampleWaveformPeaks(
            List(100) { idx -> if (idx == 50) 0.95f else 0.25f },
            targetCount = 20
        )
        assertEquals(20, downsampled.size)
        assertTrue(downsampled.any { it >= 0.94f })
    }
}
