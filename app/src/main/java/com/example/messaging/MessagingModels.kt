package com.example.messaging

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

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

enum class PhoneVerificationStep {
    IDLE,
    SENDING_CODE,
    CODE_SENT,
    VERIFYING,
    VERIFIED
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
    val avatarUrl: String = "",
    val phoneLast4: String = "",
    val phoneHash: String = "",
    val phoneVerified: Boolean = false,
    val bio: String = "",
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
    val phoneNumberE164: String = "",
    val countryCode: String = "+91",
    val phoneHash: String = "",
    val phoneVerified: Boolean = false,
    val showPreviews: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val sendReadReceipts: Boolean = true,
    val allowGroupInvites: Boolean = true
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

data class PhoneLookupResult(
    val registered: Boolean,
    val uid: String = "",
    val displayName: String = "",
    val avatarUrl: String = "",
    val phoneLast4: String = "",
    val phoneE164: String = "",
    val phoneHash: String = ""
)

@Keep
@IgnoreExtraProperties
data class ParticipantSummary(
    val displayName: String = "AM AI User",
    val avatarUrl: String = "",
    val phoneLast4: String = ""
)

@Keep
@IgnoreExtraProperties
data class MessagingConversation(
    val id: String = "",
    val type: String = "DIRECT", // DIRECT | GROUP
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

data class PendingVoiceMessageDraft(
    val id: String,
    val conversationId: String,
    val recipientUid: String,
    val recipientName: String,
    val messageText: String,
    val createdAtMillis: Long = System.currentTimeMillis()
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
