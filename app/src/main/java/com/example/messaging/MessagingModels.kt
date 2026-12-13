package com.example.messaging

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

enum class MessagesTab {
    CHATS,
    CONTACTS,
    CALLS,
    SETTINGS
}

enum class MessagingThemePreference {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromString(raw: String?): MessagingThemePreference {
            return when (raw?.trim()?.uppercase()) {
                "LIGHT" -> LIGHT
                "DARK" -> DARK
                else -> SYSTEM
            }
        }
    }
}

enum class MessagingMessageType {
    TEXT,
    IMAGE,
    VIDEO,
    DOCUMENT,
    AUDIO,
    VOICE,
    SYSTEM,
    CALL_LOG;

    companion object {
        fun fromString(raw: String?): MessagingMessageType {
            val upper = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == upper } ?: TEXT
        }
    }
}

enum class CallType {
    AUDIO,
    VIDEO;

    companion object {
        fun fromString(raw: String?): CallType {
            return if (raw?.trim()?.uppercase() == "VIDEO") VIDEO else AUDIO
        }
    }
}

enum class CallStatus {
    RINGING,
    ACCEPTED,
    DECLINED,
    ENDED,
    MISSED;

    companion object {
        fun fromString(raw: String?): CallStatus {
            val upper = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == upper } ?: RINGING
        }
    }
}

enum class CallConnectionHealth {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED
}

data class CountryDialCode(
    val iso: String,
    val name: String,
    val dial: String,
    val badge: String
)

@Keep
@IgnoreExtraProperties
data class MessagingPublicProfile(
    val uid: String = "",
    val displayName: String = "AM AI User",
    val displayNameLower: String = "",
    val avatarUrl: String = "",
    val emailMasked: String = "",
    val phoneLast4: String = "",
    val phoneHash: String = "",
    val phoneVerified: Boolean = false,
    val bio: String = "Available on AM AI",
    val online: Boolean = false,
    val lastHeartbeatAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    val showOnlineStatus: Boolean = true,
    val sendReadReceipts: Boolean = true,
    val showPreviews: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class PrivateMessagingConfig(
    val userId: String = "",
    val email: String = "",
    val phoneNumberE164: String = "",
    val countryCode: String = "+91",
    val phoneHash: String = "",
    val phoneVerified: Boolean = false,
    val showPreviews: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val sendReadReceipts: Boolean = true,
    val themePreference: MessagingThemePreference = MessagingThemePreference.SYSTEM
)

@Keep
@IgnoreExtraProperties
data class UserDirectoryResult(
    val uid: String = "",
    val displayName: String = "AM AI User",
    val emailMasked: String = "",
    val avatarUrl: String = "",
    val bio: String = "",
    val online: Boolean = false,
    val lastHeartbeatAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    val showOnlineStatus: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class BlockedUserEntry(
    val userId: String = "",
    val blockedUid: String = "",
    val blockedDisplayName: String = "Blocked User",
    val reason: String = "",
    val createdAtMillis: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class ParticipantSummary(
    val displayName: String = "AM AI User",
    val avatarUrl: String = "",
    val emailMasked: String = "",
    val phoneLast4: String = ""
)

@Keep
@IgnoreExtraProperties
data class MessagingConversation(
    val id: String = "",
    val type: String = "DIRECT", // 1-to-1 private AM AI chat only
    val title: String = "",
    val photoUrl: String = "",
    val participantUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val createdByUid: String = "",
    val participantProfiles: Map<String, ParticipantSummary> = emptyMap(),
    val unreadCounts: Map<String, Int> = emptyMap(),
    val lastMessageId: String = "",
    val lastMessageText: String = "",
    val lastMessageType: String = "TEXT",
    val lastMessageSenderUid: String = "",
    val lastMessageAtMillis: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class MessagingChatMessage(
    val id: String = "",
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "AM AI User",
    val recipientUid: String = "",
    val type: MessagingMessageType = MessagingMessageType.TEXT,
    val text: String = "",
    val mediaUrl: String? = null,
    val mediaStoragePath: String? = null,
    val mediaMimeType: String? = null,
    val mediaFileName: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaDurationMs: Long? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    val forwardedFromUid: String? = null,
    val callId: String? = null,
    val callType: CallType? = null,
    val callStatus: CallStatus? = null,
    val callDurationSec: Long? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val deliveredToUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val deletedForUids: List<String> = emptyList(),
    val deletedForEveryone: Boolean = false,
    val editedAtMillis: Long? = null,
    val clientCreatedAtMillis: Long = 0L,
    val pendingLocal: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class TypingState(
    val uid: String = "",
    val displayName: String = "",
    val typing: Boolean = false,
    val updatedAtMillis: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class CallSignalingSession(
    val id: String = "",
    val conversationId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val callType: CallType = CallType.AUDIO,
    val status: CallStatus = CallStatus.RINGING,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long? = null
)

data class CallHistoryEntry(
    val id: String,
    val conversationId: String,
    val peerUid: String,
    val peerName: String,
    val peerAvatarUrl: String = "",
    val callType: CallType = CallType.AUDIO,
    val isOutgoing: Boolean = true,
    val status: CallStatus = CallStatus.ENDED,
    val durationSec: Long = 0L,
    val timestampMillis: Long = 0L
)

data class StagedAttachment(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val messageType: MessagingMessageType
)

data class PendingVoiceMessageDraft(
    val id: String,
    val conversationId: String,
    val recipientUid: String,
    val recipientName: String,
    val messageText: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class RecordedVoiceDraft(
    val filePath: String,
    val durationMs: Long,
    val waveformPeaks: List<Float>
)

data class RecordedVoiceDraft(
    val filePath: String,
    val durationMs: Long,
    val waveformPeaks: List<Float>
)

sealed interface MessagingVoiceIntent {
    data object OpenMessages : MessagingVoiceIntent
    data object ReadUnreadMessages : MessagingVoiceIntent
    data class StartChatWithPhone(val rawPhone: String) : MessagingVoiceIntent
    data class SendMessageToUser(val recipientQuery: String, val messageText: String) : MessagingVoiceIntent
    data class OpenMessagesTarget(val recipientQuery: String) : MessagingVoiceIntent
}

data class MediaAttachmentUpload(
    val url: String,
    val storagePath: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Long,
    val durationMs: Long? = null
)
