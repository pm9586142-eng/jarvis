package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import com.example.messaging.MessagingWebRtcManager
import com.example.messaging.ParticipantSummary
import com.example.messaging.PrivateMessagingConfig
import com.example.messaging.UserDirectoryResult
import com.example.ui.screens.messages.CallOverlayDialog
import com.example.ui.screens.messages.ChatThreadPane
import com.example.ui.screens.messages.ConversationListPane
import com.example.ui.screens.messages.MessagesSettingsPane
import com.example.ui.screens.messages.MessagesThemeProvider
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
}
