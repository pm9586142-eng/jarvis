package com.example.messaging

import android.app.Activity
import android.app.Application
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.File

class MessagingViewModel @JvmOverloads constructor(
    application: Application,
    backendUrlProvider: () -> String = { BuildConfig.BACKEND_URL }
) : AndroidViewModel(application) {

    val repository = MessagingRepository(application, backendUrlProvider)
    val webRtcManager = MessagingWebRtcManager(application, repository)

    private val _publicProfile = MutableStateFlow<MessagingPublicProfile?>(null)
    val publicProfile: StateFlow<MessagingPublicProfile?> = _publicProfile.asStateFlow()

    private val _privateConfig = MutableStateFlow<PrivateMessagingConfig?>(null)
    val privateConfig: StateFlow<PrivateMessagingConfig?> = _privateConfig.asStateFlow()

    private val _conversations = MutableStateFlow<List<MessagingConversation>>(emptyList())
    val conversations: StateFlow<List<MessagingConversation>> = _conversations.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _messages = MutableStateFlow<List<MessagingChatMessage>>(emptyList())
    val messages: StateFlow<List<MessagingChatMessage>> = _messages.asStateFlow()

    private val _typingUsers = MutableStateFlow<List<TypingState>>(emptyList())
    val typingUsers: StateFlow<List<TypingState>> = _typingUsers.asStateFlow()

    private val _activePeerProfile = MutableStateFlow<MessagingPublicProfile?>(null)
    val activePeerProfile: StateFlow<MessagingPublicProfile?> = _activePeerProfile.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUserEntry>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserEntry>> = _blockedUsers.asStateFlow()

    private val _incomingCall = MutableStateFlow<CallSignalingSession?>(null)
    val incomingCall: StateFlow<CallSignalingSession?> = _incomingCall.asStateFlow()

    private val _totalUnreadCount = MutableStateFlow(0)
    val totalUnreadCount: StateFlow<Int> = _totalUnreadCount.asStateFlow()

    private val _isLoadingProfile = MutableStateFlow(false)
    val isLoadingProfile: StateFlow<Boolean> = _isLoadingProfile.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Int?>(null)
    val uploadProgress: StateFlow<Int?> = _uploadProgress.asStateFlow()

    private val _otpStep = MutableStateFlow(PhoneVerificationStep.IDLE)
    val otpStep: StateFlow<PhoneVerificationStep> = _otpStep.asStateFlow()

    private val _otpPhoneE164 = MutableStateFlow("")
    val otpPhoneE164: StateFlow<String> = _otpPhoneE164.asStateFlow()

    private val _otpError = MutableStateFlow<String?>(null)
    val otpError: StateFlow<String?> = _otpError.asStateFlow()

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val _lookupResult = MutableStateFlow<PhoneLookupResult?>(null)
    val lookupResult: StateFlow<PhoneLookupResult?> = _lookupResult.asStateFlow()

    private val _isLookingUpPhone = MutableStateFlow(false)
    val isLookingUpPhone: StateFlow<Boolean> = _isLookingUpPhone.asStateFlow()

    private val _lookupError = MutableStateFlow<String?>(null)
    val lookupError: StateFlow<String?> = _lookupError.asStateFlow()

    private val _isNewChatDialogOpen = MutableStateFlow(false)
    val isNewChatDialogOpen: StateFlow<Boolean> = _isNewChatDialogOpen.asStateFlow()

    private val _newChatPrefillPhone = MutableStateFlow("")
    val newChatPrefillPhone: StateFlow<String> = _newChatPrefillPhone.asStateFlow()

    private val _isRecordingVoiceNote = MutableStateFlow(false)
    val isRecordingVoiceNote: StateFlow<Boolean> = _isRecordingVoiceNote.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0)
    val recordingDurationSec: StateFlow<Int> = _recordingDurationSec.asStateFlow()

    private val _playingAudioMessageId = MutableStateFlow<String?>(null)
    val playingAudioMessageId: StateFlow<String?> = _playingAudioMessageId.asStateFlow()

    private val _pendingVoiceDraft = MutableStateFlow<PendingVoiceMessageDraft?>(null)
    val pendingVoiceDraft: StateFlow<PendingVoiceMessageDraft?> = _pendingVoiceDraft.asStateFlow()

    private var activeUid: String = ""
    private var userDisplayName: String = "AM AI User"
    private var userAvatarUrl: String = ""

    private var convsJob: Job? = null
    private var blockedJob: Job? = null
    private var incomingCallsJob: Job? = null
    private var messagesJob: Job? = null
    private var typingJob: Job? = null
    private var peerJob: Job? = null
    private var heartbeatJob: Job? = null
    private var typingStopJob: Job? = null
    private var recordingTimerJob: Job? = null

    private var mediaRecorder: MediaRecorder? = null
    private var voiceNoteFile: File? = null
    private var voiceRecordingStartedMs: Long = 0L
    private var mediaPlayer: MediaPlayer? = null

    fun syncSignedInUser(uid: String?, displayName: String?, avatarUrl: String?) {
        val cleanUid = uid?.trim().orEmpty()
        userDisplayName = displayName?.takeIf { it.isNotBlank() } ?: "AM AI User"
        userAvatarUrl = avatarUrl.orEmpty()

        if (cleanUid.isBlank() || repository.currentUid().isBlank()) {
            teardownUserSession()
            return
        }
        if (cleanUid == activeUid && _publicProfile.value != null) {
            return
        }
        activeUid = cleanUid
        startUserSession(cleanUid)
    }

    private fun startUserSession(uid: String) {
        teardownListenersOnly()
        viewModelScope.launch {
            _isLoadingProfile.value = true
            repository.ensureMessagingProfile(userDisplayName, userAvatarUrl).fold(
                onSuccess = { (pub, priv) ->
                    _publicProfile.value = pub
                    _privateConfig.value = priv
                    _errorBanner.value = null
                    repository.registerFcmToken()
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Unable to initialize AM AI Messages."
                }
            )
            _isLoadingProfile.value = false
        }

        convsJob = viewModelScope.launch {
            repository.observeConversations(uid)
                .catch { err ->
                    if (err !is CancellationException) {
                        _errorBanner.value = err.message ?: "Conversation sync error."
                    }
                }
                .collect { list ->
                    _conversations.value = list
                    _totalUnreadCount.value = list.sumOf { it.unreadCounts[uid] ?: 0 }
                    restartIncomingCallWatcher(list.map { it.id }, uid)
                    val activeId = _activeConversationId.value
                    if (activeId != null) {
                        val conv = list.firstOrNull { it.id == activeId }
                        if (conv != null && conv.type == "DIRECT") {
                            val peerUid = conv.participantUids.firstOrNull { it != uid }.orEmpty()
                            if (peerUid.isNotBlank() && _activePeerProfile.value?.uid != peerUid) {
                                subscribePeer(peerUid)
                            }
                        }
                    }
                }
        }

        blockedJob = viewModelScope.launch {
            repository.observeBlockedUsers(uid)
                .catch { /* keep empty on transient error */ }
                .collect { _blockedUsers.value = it }
        }

        heartbeatJob = viewModelScope.launch {
            while (activeUid == uid) {
                repository.updatePresenceHeartbeat(true)
                delay(25_000L)
            }
        }
    }

    private fun restartIncomingCallWatcher(convIds: List<String>, uid: String) {
        incomingCallsJob?.cancel()
        incomingCallsJob = viewModelScope.launch {
            repository.observeIncomingCalls(convIds, uid)
                .catch { /* ignore */ }
                .collect { call ->
                    if (webRtcManager.activeCall.value == null) {
                        _incomingCall.value = call
                    }
                }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        if (activeUid.isBlank()) return
        viewModelScope.launch {
            repository.updatePresenceHeartbeat(inForeground)
        }
    }

    fun teardownUserSession() {
        val current = activeUid
        activeUid = ""
        if (current.isNotBlank()) {
            viewModelScope.launch {
                repository.updatePresenceHeartbeat(false)
            }
        }
        teardownListenersOnly()
        _publicProfile.value = null
        _privateConfig.value = null
        _conversations.value = emptyList()
        _activeConversationId.value = null
        _messages.value = emptyList()
        _typingUsers.value = emptyList()
        _activePeerProfile.value = null
        _blockedUsers.value = emptyList()
        _incomingCall.value = null
        _totalUnreadCount.value = 0
        stopAudioPlayback()
        cancelVoiceNoteRecording()
        webRtcManager.cleanupCallResources()
    }

    private fun teardownListenersOnly() {
        convsJob?.cancel()
        blockedJob?.cancel()
        incomingCallsJob?.cancel()
        messagesJob?.cancel()
        typingJob?.cancel()
        peerJob?.cancel()
        heartbeatJob?.cancel()
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        messagesJob?.cancel()
        typingJob?.cancel()
        peerJob?.cancel()
        _messages.value = emptyList()
        _typingUsers.value = emptyList()
        _activePeerProfile.value = null

        if (conversationId.isNullOrBlank()) return

        val conv = _conversations.value.firstOrNull { it.id == conversationId }
        val myUid = activeUid
        if (conv != null && conv.type == "DIRECT" && myUid.isNotBlank()) {
            val peerUid = conv.participantUids.firstOrNull { it != myUid }.orEmpty()
            if (peerUid.isNotBlank()) subscribePeer(peerUid)
        }

        messagesJob = viewModelScope.launch {
            repository.observeMessages(conversationId)
                .catch { err ->
                    if (err !is CancellationException) {
                        _errorBanner.value = err.message ?: "Unable to sync messages."
                    }
                }
                .collect { items ->
                    val filtered = items.filter { activeUid !in it.deletedForUids }
                    _messages.value = filtered
                    val currentConv = _conversations.value.firstOrNull { it.id == conversationId }
                    if (currentConv != null) {
                        val sendReceipts = _privateConfig.value?.sendReadReceipts ?: true
                        repository.markConversationMessagesRead(currentConv, filtered, sendReceipts)
                    }
                }
        }

        typingJob = viewModelScope.launch {
            repository.observeTypingStates(conversationId, activeUid)
                .catch { /* ignore */ }
                .collect { _typingUsers.value = it }
        }
    }

    private fun subscribePeer(peerUid: String) {
        peerJob?.cancel()
        peerJob = viewModelScope.launch {
            repository.observePeerProfile(peerUid)
                .catch { /* ignore */ }
                .collect { _activePeerProfile.value = it }
        }
    }

    fun clearBanners() {
        _errorBanner.value = null
        _statusBanner.value = null
    }

    // --- Phone OTP Verification ---

    fun sendPhoneOtp(activity: Activity, dialCode: String, rawLocalPhone: String) {
        val e164 = PhoneNumberUtils.normalizePhoneToE164(rawLocalPhone, dialCode)
        if (!PhoneNumberUtils.isValidE164PhoneNumber(e164)) {
            _otpError.value = "Enter a valid mobile number with country code."
            return
        }
        _otpError.value = null
        _otpPhoneE164.value = e164
        _otpStep.value = PhoneVerificationStep.SENDING_CODE

        repository.sendPhoneOtp(
            activity = activity,
            phoneE164 = e164,
            resendToken = resendToken,
            onCodeSent = { verId, token ->
                verificationId = verId
                resendToken = token
                _otpStep.value = PhoneVerificationStep.CODE_SENT
            },
            onAutoVerifiedCredential = { cred ->
                completePhoneCredentialLinking(cred, dialCode)
            },
            onError = { msg ->
                _otpError.value = msg
                _otpStep.value = PhoneVerificationStep.IDLE
            }
        )
    }

    fun verifyOtpCode(code: String, dialCode: String = "+91") {
        val verId = verificationId
        val cleanCode = code.trim()
        if (verId.isNullOrBlank()) {
            _otpError.value = "Request an OTP code first."
            return
        }
        if (cleanCode.length < 6) {
            _otpError.value = "Enter the 6-digit verification code."
            return
        }
        val credential = PhoneAuthProvider.getCredential(verId, cleanCode)
        completePhoneCredentialLinking(credential, dialCode)
    }

    private fun completePhoneCredentialLinking(credential: PhoneAuthCredential, dialCode: String) {
        viewModelScope.launch {
            _otpStep.value = PhoneVerificationStep.VERIFYING
            _otpError.value = null
            repository.linkPhoneCredential(credential).fold(
                onSuccess = {
                    repository.ensureMessagingProfile(userDisplayName, userAvatarUrl, dialCode).fold(
                        onSuccess = { (pub, priv) ->
                            _publicProfile.value = pub
                            _privateConfig.value = priv
                            _otpStep.value = PhoneVerificationStep.VERIFIED
                            _statusBanner.value = "Verified mobile number linked to AM AI."
                        },
                        onFailure = { err ->
                            _otpError.value = err.message
                            _otpStep.value = PhoneVerificationStep.CODE_SENT
                        }
                    )
                },
                onFailure = { err ->
                    _otpError.value = err.message ?: "Verification failed."
                    _otpStep.value = PhoneVerificationStep.CODE_SENT
                }
            )
        }
    }

    fun resetOtpFlow() {
        _otpStep.value = PhoneVerificationStep.IDLE
        _otpError.value = null
    }

    // --- Contact Discovery & Direct / Group Conversations ---

    fun openNewChatDialog(prefillPhone: String = "") {
        _newChatPrefillPhone.value = prefillPhone
        _lookupResult.value = null
        _lookupError.value = null
        _isNewChatDialogOpen.value = true
    }

    fun closeNewChatDialog() {
        _isNewChatDialogOpen.value = false
    }

    fun lookupPhoneNumber(rawInput: String, dialCode: String = "+91") {
        viewModelScope.launch {
            _isLookingUpPhone.value = true
            _lookupError.value = null
            repository.lookupUserByPhone(rawInput, dialCode).fold(
                onSuccess = { _lookupResult.value = it },
                onFailure = { _lookupError.value = it.message ?: "Lookup failed." }
            )
            _isLookingUpPhone.value = false
        }
    }

    fun startDirectChatWithLookup(result: PhoneLookupResult) {
        if (!result.registered || result.uid.isBlank()) return
        if (result.uid == activeUid) {
            _lookupError.value = "You cannot start a chat with your own number."
            return
        }
        viewModelScope.launch {
            repository.createOrOpenDirectConversation(
                targetUid = result.uid,
                targetName = result.displayName,
                targetAvatarUrl = result.avatarUrl,
                targetPhoneLast4 = result.phoneLast4,
                currentDisplayName = userDisplayName,
                currentAvatarUrl = userAvatarUrl
            ).fold(
                onSuccess = { convId ->
                    _isNewChatDialogOpen.value = false
                    selectConversation(convId)
                },
                onFailure = { err ->
                    _lookupError.value = err.message ?: "Unable to start conversation."
                }
            )
        }
    }

    fun createGroup(
        title: String,
        members: List<Pair<String, ParticipantSummary>>,
        photoUri: Uri?,
        onCreated: () -> Unit
    ) {
        viewModelScope.launch {
            repository.createGroupConversation(
                title = title,
                members = members,
                currentDisplayName = userDisplayName,
                currentAvatarUrl = userAvatarUrl,
                photoUri = photoUri
            ).fold(
                onSuccess = { convId ->
                    selectConversation(convId)
                    onCreated()
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Unable to create group."
                }
            )
        }
    }

    fun addMemberToGroupByPhone(conversation: MessagingConversation, rawPhone: String, dialCode: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            repository.lookupUserByPhone(rawPhone, dialCode).fold(
                onSuccess = { res ->
                    if (!res.registered || res.uid.isBlank()) {
                        onDone("This number is not registered with AM AI.")
                    } else {
                        repository.addGroupMembers(
                            conversation,
                            listOf(res.uid to ParticipantSummary(res.displayName, res.avatarUrl, res.phoneLast4))
                        ).fold(
                            onSuccess = { onDone(null) },
                            onFailure = { onDone(it.message) }
                        )
                    }
                },
                onFailure = { onDone(it.message) }
            )
        }
    }

    fun removeGroupMember(conversation: MessagingConversation, targetUid: String) {
        viewModelScope.launch {
            repository.removeGroupMember(conversation, targetUid).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun promoteGroupAdmin(conversation: MessagingConversation, targetUid: String) {
        viewModelScope.launch {
            repository.promoteGroupAdmin(conversation, targetUid).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun updateGroupTitle(conversationId: String, title: String) {
        viewModelScope.launch {
            repository.updateGroupTitle(conversationId, title).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    // --- Messaging Actions ---

    fun notifyComposerTyping(conversationId: String, hasText: Boolean) {
        viewModelScope.launch {
            repository.setTypingStatus(conversationId, userDisplayName, hasText)
        }
        typingStopJob?.cancel()
        if (hasText) {
            typingStopJob = viewModelScope.launch {
                delay(4000L)
                repository.setTypingStatus(conversationId, userDisplayName, false)
            }
        }
    }

    fun sendTextMessage(
        conversation: MessagingConversation,
        text: String,
        replyTo: MessagingChatMessage? = null,
        forwardedFromUid: String? = null
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.setTypingStatus(conversation.id, userDisplayName, false)
            repository.sendChatMessage(
                conversation = conversation,
                senderName = userDisplayName,
                type = MessagingMessageType.TEXT,
                text = text,
                replyTo = replyTo,
                forwardedFromUid = forwardedFromUid
            ).onFailure { err ->
                _errorBanner.value = err.message ?: "Failed to send message."
            }
        }
    }

    fun uploadAndSendAttachment(
        conversation: MessagingConversation,
        uri: Uri,
        explicitType: MessagingMessageType? = null,
        caption: String = "",
        replyTo: MessagingChatMessage? = null
    ) {
        viewModelScope.launch {
            _uploadProgress.value = 1
            repository.uploadAttachmentFromUri(
                conversationId = conversation.id,
                uri = uri,
                explicitType = explicitType,
                onProgress = { pct -> _uploadProgress.value = pct }
            ).fold(
                onSuccess = { (resolvedType, uploaded) ->
                    repository.sendChatMessage(
                        conversation = conversation,
                        senderName = userDisplayName,
                        type = resolvedType,
                        text = caption,
                        replyTo = replyTo,
                        media = uploaded
                    ).onFailure { err ->
                        _errorBanner.value = err.message
                    }
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Attachment upload failed."
                }
            )
            _uploadProgress.value = null
        }
    }

    // --- Voice Note Recording & Playback ---

    fun startVoiceNoteRecording() {
        if (_isRecordingVoiceNote.value) return
        runCatching {
            val outFile = File(getApplication<Application>().cacheDir, "am_voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(getApplication())
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96_000)
            recorder.setAudioSamplingRate(44_100)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()

            mediaRecorder = recorder
            voiceNoteFile = outFile
            voiceRecordingStartedMs = System.currentTimeMillis()
            _recordingDurationSec.value = 0
            _isRecordingVoiceNote.value = true

            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                while (_isRecordingVoiceNote.value) {
                    _recordingDurationSec.value =
                        ((System.currentTimeMillis() - voiceRecordingStartedMs) / 1000L).toInt()
                    delay(500L)
                }
            }
        }.onFailure { err ->
            _errorBanner.value = "Unable to record voice note: ${err.message}"
            cancelVoiceNoteRecording()
        }
    }

    fun stopAndSendVoiceNote(conversation: MessagingConversation, replyTo: MessagingChatMessage? = null) {
        if (!_isRecordingVoiceNote.value) return
        recordingTimerJob?.cancel()
        _isRecordingVoiceNote.value = false
        val durationMs = (System.currentTimeMillis() - voiceRecordingStartedMs).coerceAtLeast(500L)
        val recordedFile = voiceNoteFile

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        voiceNoteFile = null

        if (recordedFile == null || !recordedFile.exists()) return
        viewModelScope.launch {
            _uploadProgress.value = 1
            repository.uploadVoiceNoteFile(
                conversationId = conversation.id,
                audioFile = recordedFile,
                durationMs = durationMs,
                onProgress = { pct -> _uploadProgress.value = pct }
            ).fold(
                onSuccess = { uploaded ->
                    repository.sendChatMessage(
                        conversation = conversation,
                        senderName = userDisplayName,
                        type = MessagingMessageType.VOICE,
                        text = "",
                        replyTo = replyTo,
                        media = uploaded
                    )
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Voice note upload failed."
                }
            )
            runCatching { recordedFile.delete() }
            _uploadProgress.value = null
        }
    }

    fun cancelVoiceNoteRecording() {
        recordingTimerJob?.cancel()
        _isRecordingVoiceNote.value = false
        _recordingDurationSec.value = 0
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        voiceNoteFile?.let { runCatching { it.delete() } }
        voiceNoteFile = null
    }

    fun toggleAudioPlayback(messageId: String, mediaUrl: String) {
        if (_playingAudioMessageId.value == messageId) {
            stopAudioPlayback()
            return
        }
        stopAudioPlayback()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(mediaUrl)
                setOnPreparedListener {
                    it.start()
                    _playingAudioMessageId.value = messageId
                }
                setOnCompletionListener {
                    stopAudioPlayback()
                }
                setOnErrorListener { _, _, _ ->
                    stopAudioPlayback()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        }.onFailure {
            _errorBanner.value = "Unable to play audio message."
        }
    }

    fun stopAudioPlayback() {
        _playingAudioMessageId.value = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    fun editMessage(conversationId: String, messageId: String, newText: String) {
        viewModelScope.launch {
            repository.editChatMessage(conversationId, messageId, newText).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun deleteMessage(conversationId: String, message: MessagingChatMessage, forEveryone: Boolean) {
        viewModelScope.launch {
            repository.deleteChatMessage(conversationId, message, forEveryone).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun toggleReaction(conversationId: String, message: MessagingChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(conversationId, message, emoji).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun forwardMessageToConversation(
        targetConversation: MessagingConversation,
        sourceMessage: MessagingChatMessage
    ) {
        viewModelScope.launch {
            val media = if (!sourceMessage.mediaUrl.isNullOrBlank()) {
                MediaAttachmentUpload(
                    url = sourceMessage.mediaUrl,
                    storagePath = sourceMessage.mediaStoragePath.orEmpty(),
                    mimeType = sourceMessage.mediaMimeType ?: "application/octet-stream",
                    fileName = sourceMessage.mediaFileName ?: "forwarded",
                    sizeBytes = sourceMessage.mediaSizeBytes ?: 0L,
                    durationMs = sourceMessage.mediaDurationMs
                )
            } else null

            repository.sendChatMessage(
                conversation = targetConversation,
                senderName = userDisplayName,
                type = sourceMessage.type,
                text = sourceMessage.text,
                forwardedFromUid = sourceMessage.senderUid,
                media = media
            ).onSuccess {
                _statusBanner.value = "Message forwarded."
            }.onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    // --- Privacy, Block, Report ---

    fun updatePrivacy(
        showPreviews: Boolean,
        showOnlineStatus: Boolean,
        sendReadReceipts: Boolean,
        allowGroupInvites: Boolean
    ) {
        viewModelScope.launch {
            repository.updatePrivacySettings(
                showPreviews = showPreviews,
                showOnlineStatus = showOnlineStatus,
                sendReadReceipts = sendReadReceipts,
                allowGroupInvites = allowGroupInvites
            ).onSuccess {
                _privateConfig.value = _privateConfig.value?.copy(
                    showPreviews = showPreviews,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts,
                    allowGroupInvites = allowGroupInvites
                )
                _publicProfile.value = _publicProfile.value?.copy(
                    showPreviews = showPreviews,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts
                )
                _statusBanner.value = "Privacy settings updated."
            }.onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun blockUser(blockedUid: String, blockedName: String) {
        viewModelScope.launch {
            repository.blockUser(blockedUid, blockedName).onSuccess {
                _statusBanner.value = "$blockedName blocked."
            }.onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            repository.unblockUser(blockedUid).onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    fun reportUser(reportedUid: String, conversationId: String?, reason: String) {
        viewModelScope.launch {
            repository.reportAbuse(reportedUid, conversationId, null, reason).onSuccess {
                _statusBanner.value = "Report submitted for safety review."
            }.onFailure {
                _errorBanner.value = it.message
            }
        }
    }

    // --- Calls ---

    fun startCall(conversation: MessagingConversation, callType: CallType) {
        val peerUid = conversation.participantUids.firstOrNull { it != activeUid }.orEmpty()
        if (peerUid.isBlank()) {
            _errorBanner.value = "Calls are supported for 1:1 conversations."
            return
        }
        val peerName = conversation.participantProfiles[peerUid]?.displayName ?: "AM AI User"
        webRtcManager.startOutgoingCall(
            conversation = conversation,
            callerName = userDisplayName,
            calleeUid = peerUid,
            calleeName = peerName,
            callType = callType
        )
    }

    fun acceptIncomingCall() {
        val incoming = _incomingCall.value ?: return
        _incomingCall.value = null
        selectConversation(incoming.conversationId)
        webRtcManager.acceptIncomingCall(incoming)
    }

    fun declineIncomingCall() {
        val incoming = _incomingCall.value ?: return
        _incomingCall.value = null
        val conv = _conversations.value.firstOrNull { it.id == incoming.conversationId }
        webRtcManager.endOrDeclineCall(conv, incoming, CallStatus.DECLINED, userDisplayName)
    }

    fun endActiveCall() {
        val active = webRtcManager.activeCall.value ?: return
        val conv = _conversations.value.firstOrNull { it.id == active.conversationId }
        val finalStatus = if (active.status == CallStatus.RINGING && active.callerUid == activeUid) {
            CallStatus.MISSED
        } else {
            CallStatus.ENDED
        }
        webRtcManager.endOrDeclineCall(conv, active, finalStatus, userDisplayName)
    }

    // --- Voice Assistant Integration (Requires Confirmation Before Sending) ---

    fun handleVoiceMessagingIntent(
        intent: MessagingVoiceIntent,
        onSpeakReply: (String) -> Unit,
        onNavigateToMessages: () -> Unit
    ) {
        if (activeUid.isBlank()) {
            onNavigateToMessages()
            onSpeakReply("Please sign in with Google in AM AI Messages to use voice messaging.")
            return
        }

        when (intent) {
            MessagingVoiceIntent.OpenMessages -> {
                onNavigateToMessages()
                val unread = _totalUnreadCount.value
                val reply = if (unread > 0) {
                    "Opening AM AI Messages. You have $unread unread messages."
                } else {
                    "Opening AM AI Messages."
                }
                onSpeakReply(reply)
            }

            MessagingVoiceIntent.ReadUnreadMessages -> {
                onNavigateToMessages()
                val unreadConvs = _conversations.value.filter { (it.unreadCounts[activeUid] ?: 0) > 0 }
                if (unreadConvs.isEmpty()) {
                    onSpeakReply("You have no unread messages in AM AI Messages.")
                } else {
                    val topSummaries = unreadConvs.take(3).joinToString(". ") { conv ->
                        val name = resolveConversationDisplayName(conv)
                        val count = conv.unreadCounts[activeUid] ?: 0
                        val preview = if (_privateConfig.value?.showPreviews != false) {
                            ": ${conv.lastMessageText.ifBlank { "new message" }}"
                        } else ""
                        "$name ($count unread)$preview"
                    }
                    onSpeakReply("You have ${unreadConvs.size} unread conversations. $topSummaries")
                }
            }

            is MessagingVoiceIntent.StartChatWithPhone -> {
                onNavigateToMessages()
                viewModelScope.launch {
                    val dialCode = _privateConfig.value?.countryCode ?: "+91"
                    repository.lookupUserByPhone(intent.rawPhone, dialCode).fold(
                        onSuccess = { res ->
                            if (res.registered && res.uid.isNotBlank()) {
                                _isNewChatDialogOpen.value = false
                                repository.createOrOpenDirectConversation(
                                    targetUid = res.uid,
                                    targetName = res.displayName,
                                    targetAvatarUrl = res.avatarUrl,
                                    targetPhoneLast4 = res.phoneLast4,
                                    currentDisplayName = userDisplayName,
                                    currentAvatarUrl = userAvatarUrl
                                ).onSuccess { convId ->
                                    selectConversation(convId)
                                    onSpeakReply("Opened conversation with ${res.displayName}.")
                                }
                            } else {
                                _newChatPrefillPhone.value = intent.rawPhone
                                _lookupResult.value = res
                                _isNewChatDialogOpen.value = true
                                onSpeakReply("This number is not registered with AM AI. Would you like to share an invite?")
                            }
                        },
                        onFailure = { err ->
                            openNewChatDialog(intent.rawPhone)
                            onSpeakReply(err.message ?: "Unable to verify phone number.")
                        }
                    )
                }
            }

            is MessagingVoiceIntent.OpenMessagesTarget -> {
                onNavigateToMessages()
                val match = findConversationByRecipientQuery(intent.recipientQuery)
                if (match != null) {
                    selectConversation(match.id)
                    onSpeakReply("Opened chat with ${resolveConversationDisplayName(match)}. What would you like to say?")
                } else {
                    val normalizedPhone = PhoneNumberUtils.normalizePhoneToE164(
                        intent.recipientQuery,
                        _privateConfig.value?.countryCode ?: "+91"
                    )
                    if (PhoneNumberUtils.isValidE164PhoneNumber(normalizedPhone)) {
                        handleVoiceMessagingIntent(
                            MessagingVoiceIntent.StartChatWithPhone(intent.recipientQuery),
                            onSpeakReply,
                            onNavigateToMessages
                        )
                    } else {
                        openNewChatDialog()
                        onSpeakReply("I could not find ${intent.recipientQuery} in your recent chats. Search by mobile number in New Chat.")
                    }
                }
            }

            is MessagingVoiceIntent.SendMessageToUser -> {
                onNavigateToMessages()
                val match = findConversationByRecipientQuery(intent.recipientQuery)
                if (match == null) {
                    openNewChatDialog()
                    onSpeakReply("Recipient ${intent.recipientQuery} was not found in your AM AI conversations. Please select a contact first.")
                    return
                }
                val recipientName = resolveConversationDisplayName(match)
                val recipientUid = match.participantUids.firstOrNull { it != activeUid }.orEmpty()
                selectConversation(match.id)
                _pendingVoiceDraft.value = PendingVoiceMessageDraft(
                    id = "vdraft_${System.currentTimeMillis()}",
                    conversationId = match.id,
                    recipientUid = recipientUid,
                    recipientName = recipientName,
                    messageText = intent.messageText.trim()
                )
                onSpeakReply(
                    "Ready to send to $recipientName: ${intent.messageText}. Please tap Confirm and Send on screen."
                )
            }
        }
    }

    fun confirmPendingVoiceDraft() {
        val draft = _pendingVoiceDraft.value ?: return
        val conv = _conversations.value.firstOrNull { it.id == draft.conversationId } ?: return
        _pendingVoiceDraft.value = null
        sendTextMessage(conv, draft.messageText)
    }

    fun cancelPendingVoiceDraft() {
        _pendingVoiceDraft.value = null
    }

    fun resolveConversationDisplayName(conv: MessagingConversation): String {
        if (conv.type == "GROUP") return conv.title.ifBlank { "Group Chat" }
        val peerUid = conv.participantUids.firstOrNull { it != activeUid }
        return if (peerUid != null) {
            conv.participantProfiles[peerUid]?.displayName ?: "AM AI User"
        } else {
            "AM AI Chat"
        }
    }

    private fun findConversationByRecipientQuery(query: String): MessagingConversation? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return null
        return _conversations.value.firstOrNull { conv ->
            val label = resolveConversationDisplayName(conv).lowercase()
            label == q || label.contains(q)
        }
    }

    override fun onCleared() {
        super.onCleared()
        teardownUserSession()
        webRtcManager.release()
    }
}
