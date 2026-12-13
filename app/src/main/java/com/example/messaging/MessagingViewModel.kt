package com.example.messaging

import android.app.Application
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.maps.MapsMessageCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.sqrt
import kotlin.math.sqrt

class MessagingViewModel @JvmOverloads constructor(
    application: Application,
    backendUrlProvider: () -> String = { BuildConfig.BACKEND_URL }
) : AndroidViewModel(application) {

    val repository = MessagingRepository(application, backendUrlProvider)
    val webRtcManager = MessagingWebRtcManager(application, repository)

    private val _activeTab = MutableStateFlow(MessagesTab.CHATS)
    val activeTab: StateFlow<MessagesTab> = _activeTab.asStateFlow()

    private val _themePreference = MutableStateFlow(MessagingThemePreference.SYSTEM)
    val themePreference: StateFlow<MessagingThemePreference> = _themePreference.asStateFlow()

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

    private val _olderMessages = MutableStateFlow<List<MessagingChatMessage>>(emptyList())
    private val _hasMoreMessages = MutableStateFlow(false)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()

    private val _isLoadingOlderMessages = MutableStateFlow(false)
    val isLoadingOlderMessages: StateFlow<Boolean> = _isLoadingOlderMessages.asStateFlow()

    private val _inChatSearchQuery = MutableStateFlow("")
    val inChatSearchQuery: StateFlow<String> = _inChatSearchQuery.asStateFlow()

    private val _typingUsers = MutableStateFlow<List<TypingState>>(emptyList())
    val typingUsers: StateFlow<List<TypingState>> = _typingUsers.asStateFlow()

    private val _activePeerProfile = MutableStateFlow<MessagingPublicProfile?>(null)
    val activePeerProfile: StateFlow<MessagingPublicProfile?> = _activePeerProfile.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUserEntry>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserEntry>> = _blockedUsers.asStateFlow()

    private val _callHistory = MutableStateFlow<List<CallHistoryEntry>>(emptyList())
    val callHistory: StateFlow<List<CallHistoryEntry>> = _callHistory.asStateFlow()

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

    private val _stagedAttachment = MutableStateFlow<StagedAttachment?>(null)
    val stagedAttachment: StateFlow<StagedAttachment?> = _stagedAttachment.asStateFlow()

    // Directory search for registered AM AI users by name or email
    private val _directoryUsers = MutableStateFlow<List<UserDirectoryResult>>(emptyList())
    val directoryUsers: StateFlow<List<UserDirectoryResult>> = _directoryUsers.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    private val _directoryError = MutableStateFlow<String?>(null)
    val directoryError: StateFlow<String?> = _directoryError.asStateFlow()

    private val _isNewChatDialogOpen = MutableStateFlow(false)
    val isNewChatDialogOpen: StateFlow<Boolean> = _isNewChatDialogOpen.asStateFlow()

    private val _newChatPrefillQuery = MutableStateFlow("")
    val newChatPrefillQuery: StateFlow<String> = _newChatPrefillQuery.asStateFlow()

    private val _isRecordingVoiceNote = MutableStateFlow(false)
    val isRecordingVoiceNote: StateFlow<Boolean> = _isRecordingVoiceNote.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0)
    val recordingDurationSec: StateFlow<Int> = _recordingDurationSec.asStateFlow()

    private val _recordingDurationMs = MutableStateFlow(0L)
    val recordingDurationMs: StateFlow<Long> = _recordingDurationMs.asStateFlow()

    private val _recordingAmplitudes = MutableStateFlow<List<Float>>(emptyList())
    val recordingAmplitudes: StateFlow<List<Float>> = _recordingAmplitudes.asStateFlow()

    private val _recordedVoiceDraft = MutableStateFlow<RecordedVoiceDraft?>(null)
    val recordedVoiceDraft: StateFlow<RecordedVoiceDraft?> = _recordedVoiceDraft.asStateFlow()

    private val _isPlayingVoicePreview = MutableStateFlow(false)
    val isPlayingVoicePreview: StateFlow<Boolean> = _isPlayingVoicePreview.asStateFlow()

    private val _voicePreviewPositionMs = MutableStateFlow(0L)
    val voicePreviewPositionMs: StateFlow<Long> = _voicePreviewPositionMs.asStateFlow()

    private val _voicePreviewDurationMs = MutableStateFlow(0L)
    val voicePreviewDurationMs: StateFlow<Long> = _voicePreviewDurationMs.asStateFlow()

    private val _playingAudioMessageId = MutableStateFlow<String?>(null)
    val playingAudioMessageId: StateFlow<String?> = _playingAudioMessageId.asStateFlow()

    private val _pendingVoiceDraft = MutableStateFlow<PendingVoiceMessageDraft?>(null)
    val pendingVoiceDraft: StateFlow<PendingVoiceMessageDraft?> = _pendingVoiceDraft.asStateFlow()

    private var activeUid: String = ""
    private var userDisplayName: String = "AM AI User"
    private var userAvatarUrl: String = ""
    private var userEmail: String = ""

    private var convsJob: Job? = null
    private var blockedJob: Job? = null
    private var incomingCallsJob: Job? = null
    private var callHistoryJob: Job? = null
    private var messagesJob: Job? = null
    private var typingJob: Job? = null
    private var peerJob: Job? = null
    private var heartbeatJob: Job? = null
    private var typingStopJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var previewProgressJob: Job? = null
    private var searchUsersJob: Job? = null

    private var mediaRecorder: MediaRecorder? = null
    private var voiceNoteFile: File? = null
    private var voiceRecordingStartedMs: Long = 0L
    private val capturedRawPeaks = mutableListOf<Float>()
    private var mediaPlayer: MediaPlayer? = null
    private var previewMediaPlayer: MediaPlayer? = null
    private var isPreviewPrepared: Boolean = false

    fun syncSignedInUser(
        uid: String?,
        displayName: String?,
        avatarUrl: String?,
        email: String? = null
    ) {
        val cleanUid = uid?.trim().orEmpty()
        userDisplayName = displayName?.takeIf { it.isNotBlank() } ?: "AM AI User"
        userAvatarUrl = avatarUrl.orEmpty()
        userEmail = email.orEmpty()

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
            repository.ensureMessagingProfile(userDisplayName, userAvatarUrl, userEmail).fold(
                onSuccess = { (pub, priv) ->
                    _publicProfile.value = pub
                    _privateConfig.value = priv
                    _themePreference.value = priv.themePreference
                    _errorBanner.value = null
                    repository.registerFcmToken()
                    searchDirectoryUsers("")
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
                    restartCallHistoryWatcher(list, uid)
                    val activeId = _activeConversationId.value
                    if (activeId != null) {
                        val conv = list.firstOrNull { it.id == activeId }
                        if (conv != null) {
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

    private fun restartCallHistoryWatcher(convs: List<MessagingConversation>, uid: String) {
        callHistoryJob?.cancel()
        callHistoryJob = viewModelScope.launch {
            repository.observeCallHistory(convs, uid)
                .catch { /* ignore */ }
                .collect { _callHistory.value = it }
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
        _olderMessages.value = emptyList()
        _hasMoreMessages.value = false
        _typingUsers.value = emptyList()
        _activePeerProfile.value = null
        _blockedUsers.value = emptyList()
        _callHistory.value = emptyList()
        _directoryUsers.value = emptyList()
        _stagedAttachment.value = null
        _incomingCall.value = null
        _totalUnreadCount.value = 0
        stopAudioPlayback()
        cancelVoiceNoteRecording()
        discardRecordedVoiceDraft()
        webRtcManager.cleanupCallResources()
    }

    private fun teardownListenersOnly() {
        convsJob?.cancel()
        blockedJob?.cancel()
        incomingCallsJob?.cancel()
        callHistoryJob?.cancel()
        messagesJob?.cancel()
        typingJob?.cancel()
        peerJob?.cancel()
        heartbeatJob?.cancel()
    }

    fun setActiveTab(tab: MessagesTab) {
        _activeTab.value = tab
        if (tab == MessagesTab.CONTACTS && _directoryUsers.value.isEmpty()) {
            searchDirectoryUsers("")
        }
    }

    fun updateThemePreference(pref: MessagingThemePreference) {
        _themePreference.value = pref
        viewModelScope.launch {
            repository.updateThemePreference(pref).onSuccess {
                _privateConfig.value = _privateConfig.value?.copy(themePreference = pref)
            }
        }
    }

    fun updateBio(newBio: String) {
        viewModelScope.launch {
            repository.updateBio(newBio).onSuccess { savedBio ->
                _publicProfile.value = _publicProfile.value?.copy(bio = savedBio)
                _statusBanner.value = "About bio updated."
            }.onFailure { err ->
                _errorBanner.value = err.message ?: "Unable to update bio."
            }
        }
    }

    fun updateInChatSearchQuery(query: String) {
        _inChatSearchQuery.value = query
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        messagesJob?.cancel()
        typingJob?.cancel()
        peerJob?.cancel()
        _messages.value = emptyList()
        _olderMessages.value = emptyList()
        _hasMoreMessages.value = false
        _inChatSearchQuery.value = ""
        _stagedAttachment.value = null
        _typingUsers.value = emptyList()
        _activePeerProfile.value = null
        stopAudioPlayback()
        cancelVoiceNoteRecording()
        discardRecordedVoiceDraft()

        if (conversationId.isNullOrBlank()) return

        val conv = _conversations.value.firstOrNull { it.id == conversationId }
        val myUid = activeUid
        if (conv != null && myUid.isNotBlank()) {
            val peerUid = conv.participantUids.firstOrNull { it != myUid }.orEmpty()
            if (peerUid.isNotBlank()) subscribePeer(peerUid)
        }

        messagesJob = viewModelScope.launch {
            repository.observeMessages(conversationId, LIVE_PAGE_SIZE)
                .catch { err ->
                    if (err !is CancellationException) {
                        _errorBanner.value = err.message ?: "Unable to sync messages."
                    }
                }
                .collect { liveItems ->
                    val mergedById = linkedMapOf<String, MessagingChatMessage>()
                    _olderMessages.value.forEach { mergedById[it.id] = it }
                    liveItems.forEach { mergedById[it.id] = it }
                    val merged = mergedById.values
                        .filter { activeUid !in it.deletedForUids }
                        .sortedBy { it.clientCreatedAtMillis }

                    _messages.value = merged
                    if (_olderMessages.value.isEmpty()) {
                        _hasMoreMessages.value = liveItems.size >= LIVE_PAGE_SIZE.toInt()
                    }
                    val currentConv = _conversations.value.firstOrNull { it.id == conversationId }
                    if (currentConv != null) {
                        val sendReceipts = _privateConfig.value?.sendReadReceipts ?: true
                        repository.markConversationMessagesRead(currentConv, merged, sendReceipts)
                    }
                }
        }

        typingJob = viewModelScope.launch {
            repository.observeTypingStates(conversationId, activeUid)
                .catch { /* ignore */ }
                .collect { _typingUsers.value = it }
        }
    }

    fun loadOlderMessages() {
        val convId = _activeConversationId.value ?: return
        if (_isLoadingOlderMessages.value || !_hasMoreMessages.value) return
        val oldestTs = _messages.value.minOfOrNull { it.clientCreatedAtMillis } ?: return

        viewModelScope.launch {
            _isLoadingOlderMessages.value = true
            repository.loadOlderMessages(convId, oldestTs, 30L).fold(
                onSuccess = { olderBatch ->
                    if (olderBatch.isEmpty()) {
                        _hasMoreMessages.value = false
                    } else {
                        val combinedOlder = (_olderMessages.value + olderBatch)
                            .distinctBy { it.id }
                            .sortedBy { it.clientCreatedAtMillis }
                        _olderMessages.value = combinedOlder

                        val mergedById = linkedMapOf<String, MessagingChatMessage>()
                        combinedOlder.forEach { mergedById[it.id] = it }
                        _messages.value.forEach { mergedById[it.id] = it }
                        _messages.value = mergedById.values
                            .filter { activeUid !in it.deletedForUids }
                            .sortedBy { it.clientCreatedAtMillis }
                        _hasMoreMessages.value = olderBatch.size >= 30
                    }
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Unable to load older messages."
                }
            )
            _isLoadingOlderMessages.value = false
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

    // --- AM AI User Directory & 1-to-1 Direct Conversations ---

    fun openNewChatDialog(prefillQuery: String = "") {
        _newChatPrefillQuery.value = prefillQuery
        _directoryError.value = null
        _isNewChatDialogOpen.value = true
        searchDirectoryUsers(prefillQuery)
    }

    fun closeNewChatDialog() {
        _isNewChatDialogOpen.value = false
    }

    fun searchDirectoryUsers(query: String) {
        searchUsersJob?.cancel()
        searchUsersJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(180L)
            _isSearchingUsers.value = true
            _directoryError.value = null
            repository.searchAmAiUsers(query).fold(
                onSuccess = { _directoryUsers.value = it },
                onFailure = { _directoryError.value = it.message ?: "Unable to search AM AI users." }
            )
            _isSearchingUsers.value = false
        }
    }

    fun startDirectChatWithUser(user: UserDirectoryResult) {
        if (user.uid.isBlank() || user.uid == activeUid) return
        viewModelScope.launch {
            val myEmailMasked = _publicProfile.value?.emailMasked.orEmpty()
            repository.createOrOpenDirectConversation(
                targetUid = user.uid,
                targetName = user.displayName,
                targetAvatarUrl = user.avatarUrl,
                targetEmailMasked = user.emailMasked,
                currentDisplayName = userDisplayName,
                currentAvatarUrl = userAvatarUrl,
                currentEmailMasked = myEmailMasked
            ).fold(
                onSuccess = { convId ->
                    _isNewChatDialogOpen.value = false
                    _activeTab.value = MessagesTab.CHATS
                    selectConversation(convId)
                },
                onFailure = { err ->
                    _directoryError.value = err.message ?: "Unable to open conversation."
                    _errorBanner.value = err.message ?: "Unable to open conversation."
                }
            )
        }
    }

    fun startCallWithUser(user: UserDirectoryResult, callType: CallType) {
        if (user.uid.isBlank() || user.uid == activeUid) return
        viewModelScope.launch {
            val myEmailMasked = _publicProfile.value?.emailMasked.orEmpty()
            repository.createOrOpenDirectConversation(
                targetUid = user.uid,
                targetName = user.displayName,
                targetAvatarUrl = user.avatarUrl,
                targetEmailMasked = user.emailMasked,
                currentDisplayName = userDisplayName,
                currentAvatarUrl = userAvatarUrl,
                currentEmailMasked = myEmailMasked
            ).fold(
                onSuccess = { convId ->
                    _activeTab.value = MessagesTab.CHATS
                    selectConversation(convId)
                    val conv = _conversations.value.firstOrNull { it.id == convId }
                        ?: MessagingConversation(
                            id = convId,
                            type = "DIRECT",
                            participantUids = listOf(activeUid, user.uid).sorted(),
                            participantProfiles = mapOf(
                                activeUid to ParticipantSummary(userDisplayName, userAvatarUrl, myEmailMasked),
                                user.uid to ParticipantSummary(user.displayName, user.avatarUrl, user.emailMasked)
                            )
                        )
                    startCall(conv, callType)
                },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Unable to start call."
                }
            )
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

    fun sendSharedLocationMessage(
        conversation: MessagingConversation,
        title: String,
        address: String,
        latitude: Double?,
        longitude: Double?,
        placeId: String = "",
        googleMapsUri: String = ""
    ) {
        val cleanTitle = title.trim().ifBlank { "Shared Location" }
        val resolvedUri = googleMapsUri.trim().ifBlank {
            MapsMessageCodec.buildGoogleMapsPlaceUrl(cleanTitle, latitude, longitude, placeId)
        }
        val formattedText = MapsMessageCodec.formatShareText(
            title = cleanTitle,
            address = address.trim(),
            latitude = latitude,
            longitude = longitude
        )
        val media = MediaAttachmentUpload(
            url = resolvedUri,
            storagePath = MapsMessageCodec.encodeStorageMetadata(latitude, longitude, placeId),
            mimeType = MapsMessageCodec.AM_LOCATION_MIME_TYPE,
            fileName = cleanTitle.take(255),
            sizeBytes = 0L
        )
        viewModelScope.launch {
            repository.sendChatMessage(
                conversation = conversation,
                senderName = userDisplayName,
                type = MessagingMessageType.TEXT,
                text = formattedText,
                media = media
            ).onFailure { err ->
                _errorBanner.value = err.message ?: "Failed to share location."
            }
        }
    }

    fun stageAttachment(uri: Uri, explicitType: MessagingMessageType? = null) {
        viewModelScope.launch {
            repository.inspectAttachmentUri(uri, explicitType).fold(
                onSuccess = { _stagedAttachment.value = it },
                onFailure = { err ->
                    _errorBanner.value = err.message ?: "Unsupported or unreadable file."
                }
            )
        }
    }

    fun clearStagedAttachment() {
        _stagedAttachment.value = null
    }

    fun sendStagedAttachment(
        conversation: MessagingConversation,
        caption: String = "",
        replyTo: MessagingChatMessage? = null
    ) {
        val staged = _stagedAttachment.value ?: return
        _stagedAttachment.value = null
        uploadAndSendAttachment(
            conversation = conversation,
            uri = staged.uri,
            explicitType = staged.messageType,
            caption = caption,
            replyTo = replyTo
        )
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
                participantUids = conversation.participantUids,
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

    // --- Voice Note Recording, Live Waveform & Instant Preview Playback ---

    fun startVoiceNoteRecording() {
        if (_isRecordingVoiceNote.value) return
        stopAudioPlayback()
        discardRecordedVoiceDraft()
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
            capturedRawPeaks.clear()
            _recordingDurationSec.value = 0
            _recordingDurationMs.value = 0L
            _recordingAmplitudes.value = emptyList()
            _isRecordingVoiceNote.value = true

            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                while (_isRecordingVoiceNote.value) {
                    val elapsedMs = (System.currentTimeMillis() - voiceRecordingStartedMs).coerceAtLeast(0L)
                    _recordingDurationMs.value = elapsedMs
                    _recordingDurationSec.value = (elapsedMs / 1000L).toInt()

                    val rawAmp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = normalizeVoiceAmplitude(rawAmp)
                    capturedRawPeaks.add(normalized)
                    _recordingAmplitudes.value = capturedRawPeaks.takeLast(LIVE_WAVEFORM_BAR_COUNT)
                    delay(WAVEFORM_SAMPLE_INTERVAL_MS)
                }
            }
        }.onFailure { err ->
            _errorBanner.value = "Unable to record voice note: ${err.message}"
            cancelVoiceNoteRecording()
        }
    }

    fun stopVoiceNoteForPreview() {
        if (!_isRecordingVoiceNote.value) return
        recordingTimerJob?.cancel()
        _isRecordingVoiceNote.value = false
        val elapsedMs = (System.currentTimeMillis() - voiceRecordingStartedMs).coerceAtLeast(500L)
        val recordedFile = voiceNoteFile
        val snapshotPeaks = capturedRawPeaks.toList()

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        voiceNoteFile = null
        capturedRawPeaks.clear()
        _recordingAmplitudes.value = emptyList()
        _recordingDurationMs.value = 0L
        _recordingDurationSec.value = 0

        if (recordedFile == null || !recordedFile.exists()) {
            _errorBanner.value = "Recorded audio file could not be saved."
            return
        }

        val resampled = resampleWaveformPeaks(snapshotPeaks, PREVIEW_WAVEFORM_BAR_COUNT)
        _voicePreviewPositionMs.value = 0L
        _voicePreviewDurationMs.value = elapsedMs
        _isPlayingVoicePreview.value = false
        _recordedVoiceDraft.value = RecordedVoiceDraft(
            filePath = recordedFile.absolutePath,
            durationMs = elapsedMs,
            waveformPeaks = resampled
        )
    }

    fun toggleRecordedVoicePreviewPlayback() {
        val draft = _recordedVoiceDraft.value ?: return
        stopAudioPlayback()

        if (_isPlayingVoicePreview.value) {
            runCatching { previewMediaPlayer?.pause() }
            previewProgressJob?.cancel()
            _isPlayingVoicePreview.value = false
            val currentPos = runCatching { previewMediaPlayer?.currentPosition?.toLong() }.getOrNull()
            if (currentPos != null) {
                val maxDur = _voicePreviewDurationMs.value.coerceAtLeast(draft.durationMs).coerceAtLeast(1L)
                _voicePreviewPositionMs.value = currentPos.coerceIn(0L, maxDur)
            }
            return
        }

        val existingPlayer = previewMediaPlayer
        if (existingPlayer != null && isPreviewPrepared) {
            runCatching {
                val targetMs = _voicePreviewPositionMs.value.toInt().coerceAtLeast(0)
                existingPlayer.seekTo(targetMs)
                existingPlayer.start()
                _isPlayingVoicePreview.value = true
                startPreviewProgressTicker()
            }.onFailure {
                stopRecordedVoicePreviewPlayer(resetPosition = true)
                _errorBanner.value = "Unable to play voice recording preview."
            }
            return
        }

        val file = File(draft.filePath)
        if (!file.exists()) {
            _errorBanner.value = "Voice recording file is unavailable."
            discardRecordedVoiceDraft()
            return
        }

        stopRecordedVoicePreviewPlayer(resetPosition = false)
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    isPreviewPrepared = true
                    val actualDur = mp.duration.takeIf { it > 0 }?.toLong() ?: draft.durationMs
                    _voicePreviewDurationMs.value = actualDur
                    val targetPos = _voicePreviewPositionMs.value.toInt().coerceIn(0, actualDur.toInt())
                    if (targetPos > 0) {
                        mp.seekTo(targetPos)
                    }
                    mp.start()
                    _isPlayingVoicePreview.value = true
                    startPreviewProgressTicker()
                }
                setOnCompletionListener {
                    previewProgressJob?.cancel()
                    _isPlayingVoicePreview.value = false
                    _voicePreviewPositionMs.value = 0L
                    runCatching { previewMediaPlayer?.seekTo(0) }
                }
                setOnErrorListener { _, _, _ ->
                    stopRecordedVoicePreviewPlayer(resetPosition = true)
                    _errorBanner.value = "Unable to play voice recording preview."
                    true
                }
                prepareAsync()
            }
            previewMediaPlayer = player
        }.onFailure {
            stopRecordedVoicePreviewPlayer(resetPosition = true)
            _errorBanner.value = "Unable to play voice recording preview."
        }
    }

    fun seekRecordedVoicePreview(fraction: Float) {
        val draft = _recordedVoiceDraft.value ?: return
        val totalMs = _voicePreviewDurationMs.value.takeIf { it > 0L } ?: draft.durationMs
        if (totalMs <= 0L) return
        val clampedFraction = fraction.coerceIn(0f, 1f)
        val targetMs = (totalMs * clampedFraction).toLong().coerceIn(0L, totalMs)
        _voicePreviewPositionMs.value = targetMs
        if (isPreviewPrepared) {
            runCatching { previewMediaPlayer?.seekTo(targetMs.toInt()) }
        }
    }

    fun discardRecordedVoiceDraft() {
        val draft = _recordedVoiceDraft.value
        stopRecordedVoicePreviewPlayer(resetPosition = true)
        _recordedVoiceDraft.value = null
        _voicePreviewDurationMs.value = 0L
        if (draft != null) {
            runCatching { File(draft.filePath).delete() }
        }
    }

    fun sendRecordedVoiceDraft(conversation: MessagingConversation, replyTo: MessagingChatMessage? = null) {
        val draft = _recordedVoiceDraft.value ?: return
        val effectiveDurationMs = _voicePreviewDurationMs.value.takeIf { it > 0L } ?: draft.durationMs
        stopRecordedVoicePreviewPlayer(resetPosition = true)
        _recordedVoiceDraft.value = null
        _voicePreviewDurationMs.value = 0L
        uploadAndSendRecordedAudioFile(
            conversation = conversation,
            recordedFile = File(draft.filePath),
            durationMs = effectiveDurationMs,
            replyTo = replyTo
        )
    }

    fun stopAndSendVoiceNote(conversation: MessagingConversation, replyTo: MessagingChatMessage? = null) {
        if (!_isRecordingVoiceNote.value) {
            if (_recordedVoiceDraft.value != null) {
                sendRecordedVoiceDraft(conversation, replyTo)
            }
            return
        }
        recordingTimerJob?.cancel()
        _isRecordingVoiceNote.value = false
        val durationMs = (System.currentTimeMillis() - voiceRecordingStartedMs).coerceAtLeast(500L)
        val recordedFile = voiceNoteFile

        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        voiceNoteFile = null
        capturedRawPeaks.clear()
        _recordingAmplitudes.value = emptyList()
        _recordingDurationMs.value = 0L
        _recordingDurationSec.value = 0

        if (recordedFile == null || !recordedFile.exists()) return
        uploadAndSendRecordedAudioFile(
            conversation = conversation,
            recordedFile = recordedFile,
            durationMs = durationMs,
            replyTo = replyTo
        )
    }

    private fun uploadAndSendRecordedAudioFile(
        conversation: MessagingConversation,
        recordedFile: File,
        durationMs: Long,
        replyTo: MessagingChatMessage?
    ) {
        if (!recordedFile.exists()) return
        viewModelScope.launch {
            _uploadProgress.value = 1
            repository.uploadVoiceNoteFile(
                conversationId = conversation.id,
                participantUids = conversation.participantUids,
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
        _recordingDurationMs.value = 0L
        _recordingAmplitudes.value = emptyList()
        capturedRawPeaks.clear()
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        voiceNoteFile?.let { runCatching { it.delete() } }
        voiceNoteFile = null
    }

    private fun startPreviewProgressTicker() {
        previewProgressJob?.cancel()
        previewProgressJob = viewModelScope.launch {
            while (_isPlayingVoicePreview.value) {
                val pos = runCatching { previewMediaPlayer?.currentPosition?.toLong() }.getOrNull()
                if (pos != null) {
                    val maxDur = _voicePreviewDurationMs.value.coerceAtLeast(1L)
                    _voicePreviewPositionMs.value = pos.coerceIn(0L, maxDur)
                }
                delay(50L)
            }
        }
    }

    private fun stopRecordedVoicePreviewPlayer(resetPosition: Boolean) {
        previewProgressJob?.cancel()
        previewProgressJob = null
        _isPlayingVoicePreview.value = false
        isPreviewPrepared = false
        if (resetPosition) {
            _voicePreviewPositionMs.value = 0L
        }
        runCatching { previewMediaPlayer?.stop() }
        runCatching { previewMediaPlayer?.release() }
        previewMediaPlayer = null
    }

    fun toggleAudioPlayback(messageId: String, mediaUrl: String) {
        if (_playingAudioMessageId.value == messageId) {
            stopAudioPlayback()
            return
        }
        stopAudioPlayback()
        if (_isPlayingVoicePreview.value) {
            runCatching { previewMediaPlayer?.pause() }
            previewProgressJob?.cancel()
            _isPlayingVoicePreview.value = false
        }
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

    fun verifyAndOpenAttachment(
        conversationId: String,
        storagePath: String?,
        mediaUrl: String,
        onAuthorized: (String) -> Unit
    ) {
        viewModelScope.launch {
            val ok = repository.verifyAttachmentDownloadAccess(conversationId, storagePath)
            if (ok) {
                onAuthorized(mediaUrl)
            } else {
                _errorBanner.value = "You are not authorized to access this attachment."
            }
        }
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
        sendReadReceipts: Boolean
    ) {
        viewModelScope.launch {
            repository.updatePrivacySettings(
                showPreviews = showPreviews,
                showOnlineStatus = showOnlineStatus,
                sendReadReceipts = sendReadReceipts
            ).onSuccess {
                _privateConfig.value = _privateConfig.value?.copy(
                    showPreviews = showPreviews,
                    showOnlineStatus = showOnlineStatus,
                    sendReadReceipts = sendReadReceipts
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

    fun startCallById(conversationId: String, callType: CallType) {
        val conv = _conversations.value.firstOrNull { it.id == conversationId } ?: return
        startCall(conv, callType)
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

    fun switchCamera() {
        webRtcManager.switchCamera()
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
                openNewChatDialog(intent.rawPhone)
                onSpeakReply("Searching registered AM AI contacts.")
            }

            is MessagingVoiceIntent.OpenMessagesTarget -> {
                onNavigateToMessages()
                val match = findConversationByRecipientQuery(intent.recipientQuery)
                if (match != null) {
                    selectConversation(match.id)
                    onSpeakReply("Opened chat with ${resolveConversationDisplayName(match)}.")
                } else {
                    viewModelScope.launch {
                        val results = repository.searchAmAiUsers(intent.recipientQuery).getOrNull().orEmpty()
                        val firstMatch = results.firstOrNull()
                        if (firstMatch != null) {
                            startDirectChatWithUser(firstMatch)
                            onSpeakReply("Opened chat with ${firstMatch.displayName}.")
                        } else {
                            openNewChatDialog(intent.recipientQuery)
                            onSpeakReply("Search for ${intent.recipientQuery} in AM AI Contacts.")
                        }
                    }
                }
            }

            is MessagingVoiceIntent.SendMessageToUser -> {
                onNavigateToMessages()
                val match = findConversationByRecipientQuery(intent.recipientQuery)
                if (match == null) {
                    openNewChatDialog(intent.recipientQuery)
                    onSpeakReply("Recipient ${intent.recipientQuery} was not found in your AM AI chats. Please select a contact.")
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
        val peerUid = conv.participantUids.firstOrNull { it != activeUid }
        return if (peerUid != null) {
            conv.participantProfiles[peerUid]?.displayName ?: "AM AI User"
        } else {
            "AM AI Chat"
        }
    }

    private fun findConversationByRecipientQuery(query: String): MessagingConversation? {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return null
        return _conversations.value.firstOrNull { conv ->
            val label = resolveConversationDisplayName(conv).lowercase(Locale.ROOT)
            val peerUid = conv.participantUids.firstOrNull { it != activeUid }
            val emailMasked = peerUid?.let { conv.participantProfiles[it]?.emailMasked?.lowercase(Locale.ROOT) }.orEmpty()
            label == q || label.contains(q) || (emailMasked.isNotBlank() && emailMasked.contains(q))
        }
    }

    override fun onCleared() {
        super.onCleared()
        teardownUserSession()
        webRtcManager.release()
    }

    companion object {
        private const val LIVE_PAGE_SIZE = 50L
        private const val WAVEFORM_SAMPLE_INTERVAL_MS = 75L
        private const val LIVE_WAVEFORM_BAR_COUNT = 44
        private const val PREVIEW_WAVEFORM_BAR_COUNT = 36

        internal fun normalizeVoiceAmplitude(rawAmplitude: Int): Float {
            if (rawAmplitude <= 0) return 0.10f
            val linear = (rawAmplitude.toFloat() / 32767f).coerceIn(0f, 1f)
            return if (linear > 0.01f) {
                sqrt(linear.toDouble()).toFloat().coerceIn(0.14f, 1f)
            } else {
                0.10f
            }
        }

        internal fun resampleWaveformPeaks(raw: List<Float>, targetCount: Int = PREVIEW_WAVEFORM_BAR_COUNT): List<Float> {
            if (targetCount <= 0) return emptyList()
            if (raw.isEmpty()) {
                return List(targetCount) { idx ->
                    val wave = kotlin.math.sin(idx * 0.55).toFloat()
                    (0.26f + 0.14f * kotlin.math.abs(wave)).coerceIn(0.14f, 1f)
                }
            }
            if (raw.size == targetCount) {
                return raw.map { it.coerceIn(0.10f, 1f) }
            }
            if (raw.size < targetCount) {
                return List(targetCount) { outIdx ->
                    val srcPos = outIdx.toFloat() * (raw.size - 1).coerceAtLeast(0) / (targetCount - 1).coerceAtLeast(1)
                    val lo = srcPos.toInt().coerceIn(0, raw.lastIndex)
                    val hi = (lo + 1).coerceIn(0, raw.lastIndex)
                    val frac = srcPos - lo
                    (raw[lo] * (1f - frac) + raw[hi] * frac).coerceIn(0.10f, 1f)
                }
            }
            return List(targetCount) { bucket ->
                val start = (bucket * raw.size) / targetCount
                val end = (((bucket + 1) * raw.size) / targetCount).coerceAtLeast(start + 1).coerceAtMost(raw.size)
                var peak = 0.10f
                for (i in start until end) {
                    val v = raw[i]
                    if (v > peak) peak = v
                }
                peak.coerceIn(0.10f, 1f)
            }
        }
    }
}
