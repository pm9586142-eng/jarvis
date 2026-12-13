package com.example.ui.screens.messages

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.SavedPlaceEntity
import com.example.maps.LocationContextState
import com.example.maps.LocationSourceMode
import com.example.maps.MapsIntentHelper
import com.example.maps.MapsMessageCodec
import com.example.maps.MapsPlaceItem
import com.example.maps.SharedLocationCardData
import com.example.messaging.BlockedUserEntry
import com.example.messaging.CallType
import com.example.messaging.MessagingChatMessage
import com.example.messaging.MessagingConversation
import com.example.messaging.MessagingMessageType
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.RecordedVoiceDraft
import com.example.messaging.StagedAttachment
import com.example.messaging.TypingState
import java.io.File
import java.util.Locale

private val QUICK_EMOJIS = listOf("👍", "❤️", "😂", "😊", "🔥", "👏", "🎉", "🙏", "😎", "✨")
private val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "🔥", "👏")

private fun createTempCameraPhotoUri(context: Context): Uri? {
    return runCatching {
        val dir = File(context.cacheDir, "backups").apply { mkdirs() }
        val file = File(dir, "am_cam_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatThreadPane(
    conversation: MessagingConversation,
    allConversations: List<MessagingConversation>,
    messages: List<MessagingChatMessage>,
    hasMoreMessages: Boolean,
    isLoadingOlderMessages: Boolean,
    inChatSearchQuery: String,
    stagedAttachment: StagedAttachment?,
    myUid: String,
    peerProfile: MessagingPublicProfile?,
    typingUsers: List<TypingState>,
    blockedUsers: List<BlockedUserEntry>,
    uploadProgress: Int?,
    isRecordingVoiceNote: Boolean,
    recordingDurationSec: Int,
    playingAudioMessageId: String?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onLoadOlderMessages: () -> Unit,
    onInChatSearchChanged: (String) -> Unit,
    onSendText: (String, MessagingChatMessage?) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onStageAttachment: (Uri, MessagingMessageType?) -> Unit,
    onClearStagedAttachment: () -> Unit,
    onSendStagedAttachment: (String, MessagingChatMessage?) -> Unit,
    onOpenVerifiedAttachment: (MessagingChatMessage, (String) -> Unit) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onStopAndSendVoiceRecord: (MessagingChatMessage?) -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onToggleAudioPlayback: (String, String) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteMessage: (MessagingChatMessage, Boolean) -> Unit,
    onToggleReaction: (MessagingChatMessage, String) -> Unit,
    onForwardMessage: (MessagingConversation, MessagingChatMessage) -> Unit,
    onStartCall: (CallType) -> Unit,
    onBlockUser: (String, String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onReportUser: (String) -> Unit,
    modifier: Modifier = Modifier,
    recordingDurationMs: Long = 0L,
    recordingAmplitudes: List<Float> = emptyList(),
    recordedVoiceDraft: RecordedVoiceDraft? = null,
    isPlayingVoicePreview: Boolean = false,
    voicePreviewPositionMs: Long = 0L,
    voicePreviewDurationMs: Long = 0L,
    onStopVoiceForPreview: () -> Unit = {},
    onToggleVoicePreviewPlayback: () -> Unit = {},
    onSeekVoicePreview: (Float) -> Unit = {},
    onDiscardVoiceDraft: () -> Unit = {},
    onSendRecordedVoiceDraft: (MessagingChatMessage?) -> Unit = { onStopAndSendVoiceRecord(it) },
    locationContext: LocationContextState = LocationContextState(),
    savedPlaces: List<SavedPlaceEntity> = emptyList(),
    nearbyPlaces: List<MapsPlaceItem> = emptyList(),
    onSendSharedLocation: (title: String, address: String, lat: Double?, lng: Double?, placeId: String, uri: String) -> Unit = { _, _, _, _, _, _ -> },
    onOpenLocationInAmMaps: (SharedLocationCardData) -> Unit = {},
    onRequestGpsOrRefresh: () -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalMessagesPalette.current
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()

    val peerUid = conversation.participantUids.firstOrNull { it != myUid }.orEmpty()
    val peerName = peerProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: conversation.participantProfiles[peerUid]?.displayName
        ?: "AM AI User"
    val peerAvatar = peerProfile?.avatarUrl?.takeIf { it.isNotBlank() }
        ?: conversation.participantProfiles[peerUid]?.avatarUrl.orEmpty()
    val isPeerOnline = PhoneNumberUtils.isProfileEffectivelyOnline(peerProfile)
    val isPeerBlocked = peerUid.isNotBlank() && blockedUsers.any { it.blockedUid == peerUid }

    var inputText by remember(conversation.id) { mutableStateOf("") }
    var replyTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var editingTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var forwardingTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var lightboxImageUrl by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showShareLocationDialog by remember { mutableStateOf(false) }
    var showInChatSearch by remember(conversation.id) { mutableStateOf(false) }
    val animatedMessageIds = remember(conversation.id) { HashSet<String>() }

    val displayedMessages = remember(messages, inChatSearchQuery) {
        val q = inChatSearchQuery.trim().lowercase()
        if (q.isBlank()) messages
        else messages.filter {
            it.text.lowercase().contains(q) || (it.mediaFileName?.lowercase()?.contains(q) == true)
        }
    }

    LaunchedEffect(displayedMessages.size) {
        if (displayedMessages.isNotEmpty() && inChatSearchQuery.isBlank()) {
            listState.animateScrollToItem(displayedMessages.size - 1)
        }
    }

    val visualMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onStageAttachment(uri, null)
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onStageAttachment(uri, MessagingMessageType.DOCUMENT)
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onStageAttachment(uri, MessagingMessageType.AUDIO)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            onStageAttachment(uri, MessagingMessageType.IMAGE)
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempCameraPhotoUri(context)
            if (uri != null) {
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoiceRecord()
    }

    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val mic = grants[Manifest.permission.RECORD_AUDIO] == true
        val cam = grants[Manifest.permission.CAMERA] == true
        if (mic && cam) onStartCall(CallType.VIDEO)
        else if (mic) onStartCall(CallType.AUDIO)
    }

    fun launchCameraCapture() {
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasCam) {
            val uri = createTempCameraPhotoUri(context)
            if (uri != null) {
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            }
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.chatCanvasBg)
            .imePadding()
    ) {
        // Peer Header matching Image 2 Screen 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceBg)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("thread_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.messages_back_desc),
                        tint = palette.textPrimary
                    )
                }
            }

            AvatarWithOnlineDot(
                name = peerName,
                avatarUrl = peerAvatar,
                isOnline = isPeerOnline,
                sizeDp = 42
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peerName,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when {
                    typingUsers.isNotEmpty() -> "typing..."
                    else -> PhoneNumberUtils.formatLastSeenLabel(peerProfile)
                }
                Text(
                    text = statusText,
                    color = when {
                        typingUsers.isNotEmpty() -> palette.emeraldBright
                        isPeerOnline -> palette.onlineGreen
                        else -> palette.textMuted
                    },
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isPeerBlocked) {
                IconButton(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) onStartCall(CallType.AUDIO)
                        else callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("thread_voice_call_btn")
                ) {
                    Icon(Icons.Default.Call, contentDescription = stringResource(R.string.messages_voice_call_desc), tint = palette.emeraldBright)
                }
                IconButton(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasMic && hasCam) onStartCall(CallType.VIDEO)
                        else callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("thread_video_call_btn")
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = stringResource(R.string.messages_video_call_desc), tint = palette.emeraldBright)
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("thread_overflow_btn")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More chat options", tint = palette.textPrimary)
                }
                DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (showInChatSearch) "Hide Search" else "Search in chat") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            showInChatSearch = !showInChatSearch
                            if (!showInChatSearch) onInChatSearchChanged("")
                        }
                    )
                    if (peerUid.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(if (isPeerBlocked) "Unblock $peerName" else "Block $peerName") },
                            leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = palette.alertCrimson) },
                            onClick = {
                                showOverflowMenu = false
                                if (isPeerBlocked) onUnblockUser(peerUid) else onBlockUser(peerUid, peerName)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Spam / Abuse") },
                            leadingIcon = { Icon(Icons.Default.Report, contentDescription = null, tint = palette.alertCrimson) },
                            onClick = {
                                showOverflowMenu = false
                                onReportUser(peerUid)
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = palette.neonBorder.copy(alpha = 0.45f))

        // Collapsible In-Chat Search Strip
        if (showInChatSearch) {
            OutlinedTextField(
                value = inChatSearchQuery,
                onValueChange = onInChatSearchChanged,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textMuted) },
                trailingIcon = {
                    IconButton(onClick = {
                        onInChatSearchChanged("")
                        showInChatSearch = false
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Close chat search", tint = palette.textMuted)
                    }
                },
                placeholder = { Text("Search messages in this chat...", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surfaceBg,
                    unfocusedContainerColor = palette.surfaceBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("in_chat_search_input")
            )
        }

        // Chat Wallpaper Canvas + Messages Stream
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatWallpaperPattern(
                dotColor = palette.chatPatternDot,
                modifier = Modifier.fillMaxSize()
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Privacy Notice Pill
                item(key = "privacy_notice_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.privacyBannerBg)
                            .border(1.dp, palette.neonBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("thread_privacy_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = palette.privacyBannerText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.messages_thread_privacy_banner),
                            color = palette.privacyBannerText,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // Older messages pagination trigger
                if (hasMoreMessages) {
                    item(key = "load_older_messages") {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onLoadOlderMessages,
                                enabled = !isLoadingOlderMessages,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.testTag("load_older_messages_btn")
                            ) {
                                if (isLoadingOlderMessages) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("Load older messages", fontSize = 12.sp, color = palette.emeraldBright)
                            }
                        }
                    }
                }

                itemsIndexed(displayedMessages, key = { _, item -> item.id }) { index, msg ->
                    val prevDateLabel = if (index > 0) {
                        PhoneNumberUtils.formatDateDividerLabel(displayedMessages[index - 1].clientCreatedAtMillis)
                    } else null
                    val currentDateLabel = PhoneNumberUtils.formatDateDividerLabel(msg.clientCreatedAtMillis)
                    if (prevDateLabel != currentDateLabel) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentDateLabel,
                                color = palette.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceBg.copy(alpha = 0.92f))
                                    .border(1.dp, palette.neonBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                    }

                    val staggerDelayMs = remember(msg.id) {
                        val tailDistance = (displayedMessages.lastIndex - index).coerceIn(0, 6)
                        if (animatedMessageIds.isEmpty()) tailDistance * 14L else 0L
                    }

                    if (msg.type == MessagingMessageType.SYSTEM) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = msg.text,
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceBg.copy(alpha = 0.9f))
                                    .border(1.dp, palette.neonBorder.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else if (msg.type == MessagingMessageType.CALL_LOG) {
                        // Rich Call Event Card
                        val isVideoCall = msg.callType == CallType.VIDEO || msg.text.contains("video", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceBg)
                                    .border(1.dp, palette.neonBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(palette.emeraldSoftBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = null,
                                        tint = palette.emeraldBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = msg.text,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = PhoneNumberUtils.formatCompactTime(msg.clientCreatedAtMillis),
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                if (!isPeerBlocked) {
                                    Button(
                                        onClick = { onStartCall(if (isVideoCall) CallType.VIDEO else CallType.AUDIO) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = palette.emeraldPrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(18.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                                    ) {
                                        Text("Call Back", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else {
                        val isMine = msg.senderUid == myUid
                        val isVoiceCard = msg.type == MessagingMessageType.VOICE || msg.type == MessagingMessageType.AUDIO
                        var showMsgMenu by remember { mutableStateOf(false) }

                        AnimatedChatBubbleEntry(
                            messageId = msg.id,
                            isMine = isMine,
                            seenIds = animatedMessageIds,
                            isSystemPill = false,
                            staggerDelayMs = staggerDelayMs
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                            ) {
                                val bubbleShape = RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (isMine) 18.dp else 4.dp,
                                    bottomEnd = if (isMine) 4.dp else 18.dp
                                )
                                val bubbleBgModifier = when {
                                    isVoiceCard && !msg.deletedForEveryone -> Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(palette.voiceNoteBgStart, palette.voiceNoteBgEnd)
                                            )
                                        )
                                        .border(1.dp, palette.voiceNoteBorder, bubbleShape)
                                    isMine -> Modifier
                                        .background(outgoingBubbleBrush(palette))
                                        .border(1.dp, palette.emeraldBright.copy(alpha = 0.5f), bubbleShape)
                                    else -> Modifier
                                        .background(palette.incomingBubbleBg)
                                        .border(1.dp, palette.bubbleBorder, bubbleShape)
                                }
                                Box {
                                    Column(
                                        modifier = Modifier
                                            .widthIn(max = 296.dp)
                                            .clip(bubbleShape)
                                            .then(bubbleBgModifier)
                                            .combinedClickable(
                                                onClick = { showMsgMenu = true },
                                                onLongClick = { showMsgMenu = true }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("message_bubble_${msg.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val textPrimaryColor = if (isMine) palette.outgoingBubbleText else palette.incomingBubbleText
                                        val textMutedColor = if (isMine) palette.outgoingBubbleMuted else palette.incomingBubbleMuted

                                        if (!msg.forwardedFromUid.isNullOrBlank()) {
                                            Text(
                                                text = "Forwarded",
                                                color = textMutedColor,
                                                fontSize = 10.sp,
                                                fontStyle = FontStyle.Italic
                                            )
                                        }
                                        if (!msg.replyToMessageId.isNullOrBlank()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Black.copy(alpha = if (palette.isDark) 0.25f else 0.06f))
                                                    .padding(7.dp)
                                            ) {
                                                Text(
                                                    text = msg.replyToSenderName ?: "Reply",
                                                    color = palette.emeraldPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = msg.replyToPreview.orEmpty(),
                                                    color = textMutedColor,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        if (msg.deletedForEveryone) {
                                            Text(
                                                text = "This message was deleted",
                                                color = textMutedColor,
                                                fontSize = 13.sp,
                                                fontStyle = FontStyle.Italic
                                            )
                                        } else {
                                            when (msg.type) {
                                                MessagingMessageType.IMAGE -> {
                                                    if (!msg.mediaUrl.isNullOrBlank()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .border(
                                                                    1.dp,
                                                                    palette.emeraldBright.copy(alpha = 0.45f),
                                                                    RoundedCornerShape(10.dp)
                                                                )
                                                        ) {
                                                            AsyncImage(
                                                                model = msg.mediaUrl,
                                                                contentDescription = msg.mediaFileName ?: "Photo attachment",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(185.dp)
                                                                    .clickable {
                                                                        onOpenVerifiedAttachment(msg) { authorizedUrl ->
                                                                            lightboxImageUrl = authorizedUrl
                                                                        }
                                                                    }
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomStart)
                                                                    .padding(8.dp)
                                                                    .clip(RoundedCornerShape(5.dp))
                                                                    .background(Color.Black.copy(alpha = 0.65f))
                                                                    .border(
                                                                        1.dp,
                                                                        Color.White.copy(alpha = 0.4f),
                                                                        RoundedCornerShape(5.dp)
                                                                    )
                                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                                            ) {
                                                                Text(
                                                                    text = "HD",
                                                                    color = Color.White,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    letterSpacing = 0.5.sp
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    onOpenVerifiedAttachment(msg) { authorizedUrl ->
                                                                        runCatching { uriHandler.openUri(authorizedUrl) }
                                                                    }
                                                                },
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .padding(6.dp)
                                                                    .size(34.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color.Black.copy(alpha = 0.58f))
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Download,
                                                                    contentDescription = "Download photo",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                MessagingMessageType.VIDEO -> {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color.Black.copy(alpha = if (palette.isDark) 0.25f else 0.06f))
                                                            .clickable {
                                                                onOpenVerifiedAttachment(msg) { authorizedUrl ->
                                                                    runCatching { uriHandler.openUri(authorizedUrl) }
                                                                }
                                                            }
                                                            .padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(Icons.Default.PlayArrow, contentDescription = "Open Video", tint = palette.emeraldPrimary)
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = msg.mediaFileName ?: "Video attachment",
                                                                color = textPrimaryColor,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val sizeStr = PhoneNumberUtils.formatFileSize(msg.mediaSizeBytes)
                                                            if (sizeStr.isNotBlank()) {
                                                                Text(sizeStr, color = textMutedColor, fontSize = 11.sp)
                                                            }
                                                        }
                                                        Icon(Icons.Default.Download, contentDescription = "Download video", tint = palette.emeraldPrimary)
                                                    }
                                                }

                                                MessagingMessageType.DOCUMENT -> {
                                                    val isPdf = (msg.mediaMimeType?.contains("pdf", ignoreCase = true) == true) ||
                                                        (msg.mediaFileName?.endsWith(".pdf", ignoreCase = true) == true)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color.Black.copy(alpha = if (palette.isDark) 0.22f else 0.05f))
                                                            .clickable {
                                                                onOpenVerifiedAttachment(msg) { authorizedUrl ->
                                                                    runCatching { uriHandler.openUri(authorizedUrl) }
                                                                }
                                                            }
                                                            .padding(9.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(38.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (isPdf) Color(0xFFDC2626) else palette.emeraldPrimary),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (isPdf) {
                                                                Text("PDF", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                                            } else {
                                                                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = msg.mediaFileName ?: "Document",
                                                                color = textPrimaryColor,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val sizeStr = PhoneNumberUtils.formatFileSize(msg.mediaSizeBytes)
                                                            Text(
                                                                text = sizeStr.ifBlank { msg.mediaMimeType ?: "Document" },
                                                                color = textMutedColor,
                                                                fontSize = 11.sp
                                                            )
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .clip(CircleShape)
                                                                .background(palette.emeraldPrimary.copy(alpha = 0.14f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Download,
                                                                contentDescription = "Download Document",
                                                                tint = palette.emeraldPrimary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                MessagingMessageType.VOICE, MessagingMessageType.AUDIO -> {
                                                    val isPlaying = playingAudioMessageId == msg.id
                                                    val durSec = ((msg.mediaDurationMs ?: 0L) / 1000L).toInt()
                                                    val voiceTextColor = palette.textPrimary
                                                    val voiceMutedColor = palette.textMuted
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        IconButton(
                                                            onClick = { msg.mediaUrl?.let { onToggleAudioPlayback(msg.id, it) } },
                                                            modifier = Modifier
                                                                .size(42.dp)
                                                                .clip(CircleShape)
                                                                .background(ctaGradientBrush(palette))
                                                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                                contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                                                                tint = Color.White
                                                            )
                                                        }
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            VoiceWaveformBars(
                                                                isPlaying = isPlaying,
                                                                activeColor = if (palette.isDark) Color(0xFF60EFFF) else palette.emeraldPrimary,
                                                                inactiveColor = palette.accentVioletBright.copy(alpha = 0.45f),
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(22.dp)
                                                            )
                                                            Text(
                                                                text = if (isPlaying) "Playing..." else "0:${durSec.toString().padStart(2, '0')}",
                                                                color = voiceMutedColor,
                                                                fontSize = 11.sp,
                                                                fontFamily = FontFamily.Monospace
                                                            )
                                                        }
                                                        Box(modifier = Modifier.size(38.dp)) {
                                                            AvatarWithOnlineDot(
                                                                name = if (isMine) msg.senderName else peerName,
                                                                avatarUrl = if (isMine) "" else peerAvatar,
                                                                isOnline = false,
                                                                sizeDp = 36
                                                            )
                                                            Icon(
                                                                imageVector = Icons.Default.Mic,
                                                                contentDescription = null,
                                                                tint = palette.emeraldBright,
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomStart)
                                                                    .size(14.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                else -> {}
                                            }

                                            val sharedLocation = remember(
                                                msg.id,
                                                msg.mediaMimeType,
                                                msg.mediaStoragePath,
                                                msg.mediaFileName,
                                                msg.mediaUrl,
                                                msg.text
                                            ) {
                                                MapsMessageCodec.decodeLocationMessage(msg)
                                            }

                                            if (sharedLocation != null) {
                                                SharedLocationBubbleCard(
                                                    sharedLocation = sharedLocation,
                                                    messageId = msg.id,
                                                    textPrimaryColor = textPrimaryColor,
                                                    textMutedColor = textMutedColor,
                                                    onOpenInAmMaps = { onOpenLocationInAmMaps(sharedLocation) },
                                                    onDirections = {
                                                        MapsIntentHelper.openTurnByTurnDirections(
                                                            context = context,
                                                            latitude = sharedLocation.latitude,
                                                            longitude = sharedLocation.longitude,
                                                            label = sharedLocation.title,
                                                            fallbackUri = sharedLocation.googleMapsUri
                                                        )
                                                    }
                                                )
                                            } else if (msg.text.isNotBlank()) {
                                                Text(
                                                    text = msg.text,
                                                    color = textPrimaryColor,
                                                    fontSize = 14.5.sp,
                                                    lineHeight = 20.sp
                                                )
                                            }
                                        }

                                        if (msg.reactions.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                msg.reactions.forEach { (emoji, users) ->
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(palette.surfaceBg.copy(alpha = 0.85f))
                                                            .clickable { onToggleReaction(msg, emoji) }
                                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(emoji, fontSize = 11.sp)
                                                        Text(users.size.toString(), color = palette.textPrimary, fontSize = 10.sp)
                                                    }
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.align(Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (msg.editedAtMillis != null) {
                                                Text("edited", color = textMutedColor, fontSize = 10.sp)
                                            }
                                            Text(
                                                text = PhoneNumberUtils.formatCompactTime(msg.clientCreatedAtMillis),
                                                color = textMutedColor,
                                                fontSize = 10.5.sp
                                            )
                                            if (isMine && !msg.deletedForEveryone) {
                                                val isRead = msg.readByUids.any { it != myUid }
                                                val isDelivered = msg.deliveredToUids.any { it != myUid }
                                                val stage = when {
                                                    isRead -> MessageDeliveryStage.READ
                                                    isDelivered -> MessageDeliveryStage.DELIVERED
                                                    else -> MessageDeliveryStage.SENT
                                                }
                                                MorphingReceiptCheckmark(
                                                    stage = stage,
                                                    mutedColor = textMutedColor,
                                                    readColor = palette.readTickColor,
                                                    deliveredColor = palette.outgoingBubbleMuted
                                                )
                                            }
                                        }
                                    }

                                    DropdownMenu(expanded = showMsgMenu, onDismissRequest = { showMsgMenu = false }) {
                                        DropdownMenuItem(
                                            text = {
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    REACTION_EMOJIS.forEach { emoji ->
                                                        Text(
                                                            text = emoji,
                                                            fontSize = 18.sp,
                                                            modifier = Modifier.clickable {
                                                                showMsgMenu = false
                                                                onToggleReaction(msg, emoji)
                                                            }
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {}
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Reply") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                                            onClick = {
                                                showMsgMenu = false
                                                editingTarget = null
                                                replyTarget = msg
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Forward") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                                            onClick = {
                                                showMsgMenu = false
                                                forwardingTarget = msg
                                            }
                                        )
                                        if (isMine && msg.type == MessagingMessageType.TEXT && !msg.deletedForEveryone) {
                                            DropdownMenuItem(
                                                text = { Text("Edit") },
                                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                onClick = {
                                                    showMsgMenu = false
                                                    replyTarget = null
                                                    editingTarget = msg
                                                    inputText = msg.text
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Delete for me") },
                                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                            onClick = {
                                                showMsgMenu = false
                                                onDeleteMessage(msg, false)
                                            }
                                        )
                                        if (isMine && !msg.deletedForEveryone) {
                                            DropdownMenuItem(
                                                text = { Text("Delete for everyone", color = palette.alertCrimson) },
                                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = palette.alertCrimson) },
                                                onClick = {
                                                    showMsgMenu = false
                                                    onDeleteMessage(msg, true)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Upload Progress Bar
        if (uploadProgress != null) {
            LinearProgressIndicator(
                progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = palette.emeraldPrimary
            )
        }

        // Staged Attachment Preview Strip before sending
        if (stagedAttachment != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceBg)
                    .border(1.dp, palette.dividerColor)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("staged_attachment_preview"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.emeraldSoftBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (stagedAttachment.messageType) {
                            MessagingMessageType.IMAGE -> Icons.Default.PhotoLibrary
                            MessagingMessageType.AUDIO -> Icons.Default.AudioFile
                            else -> Icons.AutoMirrored.Filled.InsertDriveFile
                        },
                        contentDescription = null,
                        tint = palette.emeraldPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stagedAttachment.fileName,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Ready to send • ${PhoneNumberUtils.formatFileSize(stagedAttachment.sizeBytes)}",
                        color = palette.emeraldPrimary,
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onClearStagedAttachment, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = palette.textMuted)
                }
            }
        }

        // Reply / Edit Banner
        val activeBannerTitle = when {
            editingTarget != null -> "Editing message"
            replyTarget != null -> "Replying to ${replyTarget?.senderName}"
            else -> null
        }
        if (activeBannerTitle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeBannerTitle, color = palette.emeraldPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = editingTarget?.text ?: replyTarget?.text.orEmpty(),
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        editingTarget = null
                        replyTarget = null
                        inputText = ""
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel reply or edit", tint = palette.textMuted)
                }
            }
        }

        // Emoji Quick Picker
        if (showEmojiBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QUICK_EMOJIS.forEach { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 23.sp,
                        modifier = Modifier
                            .clickable { inputText += emoji }
                            .padding(4.dp)
                    )
                }
            }
        }

        if (isPeerBlocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.alertCrimson.copy(alpha = 0.14f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("You blocked $peerName. Unblock to message.", color = palette.textPrimary, fontSize = 12.5.sp)
                TextButton(onClick = { onUnblockUser(peerUid) }) {
                    Text("Unblock", color = palette.emeraldPrimary)
                }
            }
        } else if (isRecordingVoiceNote || recordedVoiceDraft != null) {
            VoiceMessageRecorderWidget(
                isRecordingVoiceNote = isRecordingVoiceNote,
                recordingDurationMs = recordingDurationMs,
                recordingDurationSec = recordingDurationSec,
                recordingAmplitudes = recordingAmplitudes,
                recordedVoiceDraft = recordedVoiceDraft,
                isPlayingPreview = isPlayingVoicePreview,
                previewPositionMs = voicePreviewPositionMs,
                previewDurationMs = voicePreviewDurationMs,
                onCancelRecording = onCancelVoiceRecord,
                onStopForPreview = onStopVoiceForPreview,
                onSendImmediateRecording = {
                    val r = replyTarget
                    replyTarget = null
                    onStopAndSendVoiceRecord(r)
                },
                onTogglePreviewPlayback = onToggleVoicePreviewPlayback,
                onSeekPreview = onSeekVoicePreview,
                onDiscardDraft = onDiscardVoiceDraft,
                onReRecord = {
                    onDiscardVoiceDraft()
                    val hasMic = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) onStartVoiceRecord() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onSendDraft = {
                    val r = replyTarget
                    replyTarget = null
                    onSendRecordedVoiceDraft(r)
                }
            )
        } else {
            // Cosmic Neon Capsule Composer + Gradient Send/Mic Circle matching Mockup
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(palette.inputBg)
                        .border(1.dp, palette.neonBorder, RoundedCornerShape(28.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showEmojiBar = !showEmojiBar },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("composer_emoji_btn")
                    ) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = "Toggle emoji picker", tint = palette.textMuted)
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { next ->
                            inputText = next
                            onTypingChanged(next.isNotBlank())
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.messages_composer_placeholder),
                                fontSize = 14.sp,
                                color = palette.textMuted
                            )
                        },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("composer_text_input")
                    )

                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("composer_attach_btn")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = stringResource(R.string.messages_attach_desc), tint = palette.textMuted)
                        }
                        DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Photo or Video (Gallery)") },
                                leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = palette.emeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    visualMediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Take Photo (Camera)") },
                                leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null, tint = palette.emeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    launchCameraCapture()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Document or PDF") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, tint = palette.emeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    documentPicker.launch(
                                        arrayOf(
                                            "application/pdf",
                                            "text/plain",
                                            "application/msword",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                            "application/vnd.ms-excel",
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/zip"
                                        )
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Audio File") },
                                leadingIcon = { Icon(Icons.Default.AudioFile, contentDescription = null, tint = palette.emeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    audioPicker.launch(arrayOf("audio/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share Place / Location") },
                                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = palette.emeraldBright) },
                                modifier = Modifier.testTag("composer_share_location_item"),
                                onClick = {
                                    showAttachMenu = false
                                    showShareLocationDialog = true
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = { launchCameraCapture() },
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("composer_camera_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Take photo", tint = palette.textMuted)
                    }
                }

                if (inputText.isBlank() && editingTarget == null && stagedAttachment == null) {
                    IconButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) onStartVoiceRecord() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ctaGradientBrush(palette))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .testTag("composer_voice_record_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.messages_voice_record_desc), tint = Color.White)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val currentEdit = editingTarget
                            val textToSend = inputText.trim()
                            if (stagedAttachment != null) {
                                val r = replyTarget
                                replyTarget = null
                                inputText = ""
                                onTypingChanged(false)
                                onSendStagedAttachment(textToSend, r)
                            } else if (currentEdit != null) {
                                editingTarget = null
                                inputText = ""
                                if (textToSend.isNotBlank()) onEditMessage(currentEdit.id, textToSend)
                            } else {
                                val r = replyTarget
                                replyTarget = null
                                inputText = ""
                                onTypingChanged(false)
                                onSendText(textToSend, r)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ctaGradientBrush(palette))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .testTag("composer_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.messages_send_desc), tint = Color.White)
                    }
                }
            }
        }
    }

    // Lightbox Dialog for Images
    lightboxImageUrl?.let { imgUrl ->
        Dialog(
            onDismissRequest = { lightboxImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = imgUrl,
                        contentDescription = "Full size image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { runCatching { uriHandler.openUri(imgUrl) } },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Open or save image", tint = Color.White)
                        }
                        IconButton(
                            onClick = { lightboxImageUrl = null },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    forwardingTarget?.let { srcMsg ->
        AlertDialog(
            onDismissRequest = { forwardingTarget = null },
            containerColor = palette.surfaceBg,
            title = { Text("Forward Message To", color = palette.emeraldPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allConversations.filter { it.id != conversation.id }.forEach { targetConv ->
                        val pUid = targetConv.participantUids.firstOrNull { it != myUid }
                        val title = targetConv.participantProfiles[pUid]?.displayName ?: "AM AI User"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceAltBg)
                                .clickable {
                                    onForwardMessage(targetConv, srcMsg)
                                    forwardingTarget = null
                                }
                                .padding(12.dp)
                        ) {
                            Text(title, color = palette.textPrimary, fontSize = 13.5.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingTarget = null }) { Text("Cancel", color = palette.textMuted) }
            }
        )
    }

    if (showShareLocationDialog) {
        SharePlacePickerDialog(
            locationContext = locationContext,
            savedPlaces = savedPlaces,
            nearbyPlaces = nearbyPlaces,
            onRequestGpsOrRefresh = onRequestGpsOrRefresh,
            onSendPlace = { title, address, lat, lng, placeId, uri ->
                onSendSharedLocation(title, address, lat, lng, placeId, uri)
                showShareLocationDialog = false
            },
            onDismiss = { showShareLocationDialog = false }
        )
    }
}

@Composable
fun SharedLocationBubbleCard(
    sharedLocation: SharedLocationCardData,
    messageId: String,
    textPrimaryColor: Color,
    textMutedColor: Color,
    onOpenInAmMaps: () -> Unit,
    onDirections: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMessagesPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = if (palette.isDark) 0.28f else 0.06f))
            .border(1.dp, palette.emeraldBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("message_location_card_$messageId"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.emeraldPrimary.copy(alpha = 0.2f))
                    .border(1.dp, palette.emeraldBright.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "Shared Place",
                    tint = palette.emeraldBright,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sharedLocation.title,
                    color = textPrimaryColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sharedLocation.addressOrSummary,
                    color = textMutedColor,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (sharedLocation.latitude != null && sharedLocation.longitude != null) {
            Text(
                text = String.format(
                    Locale.US,
                    "Pin: %.5f, %.5f",
                    sharedLocation.latitude,
                    sharedLocation.longitude
                ),
                color = palette.emeraldBright,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenInAmMaps,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.emeraldBright.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("message_location_open_maps_$messageId")
            ) {
                Icon(
                    imageVector = Icons.Default.Map,
                    contentDescription = "View in AM Maps",
                    tint = palette.emeraldBright,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("AM Maps", color = palette.emeraldBright, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = onDirections,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("message_location_directions_$messageId")
            ) {
                Icon(
                    imageVector = Icons.Default.Directions,
                    contentDescription = "Open Turn-by-Turn Directions",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text("Directions", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SharePlacePickerDialog(
    locationContext: LocationContextState,
    savedPlaces: List<SavedPlaceEntity>,
    nearbyPlaces: List<MapsPlaceItem>,
    onRequestGpsOrRefresh: () -> Unit,
    onSendPlace: (title: String, address: String, lat: Double?, lng: Double?, placeId: String, uri: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    var customTitle by remember { mutableStateOf("") }
    var customAddress by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceBg,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = palette.emeraldBright)
                Text("Share Place or Location", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Current Location Anchor Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.emeraldSoftBg)
                        .border(1.dp, palette.emeraldBright.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (locationContext.mode == LocationSourceMode.GPS) {
                            "Current GPS Location"
                        } else {
                            "Active City Anchor"
                        },
                        color = palette.emeraldBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = locationContext.label,
                        color = palette.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = String.format(Locale.US, "%.5f, %.5f", locationContext.latitude, locationContext.longitude),
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRequestGpsOrRefresh,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("share_place_refresh_gps_btn")
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp), tint = palette.emeraldBright)
                            Spacer(Modifier.width(4.dp))
                            Text(if (locationContext.hasGpsPermission) "Refresh GPS" else "Use GPS", fontSize = 11.sp, color = palette.emeraldBright)
                        }
                        Button(
                            onClick = {
                                onSendPlace(
                                    locationContext.label,
                                    if (locationContext.mode == LocationSourceMode.GPS) "Shared live device position" else "Shared anchor city",
                                    locationContext.latitude,
                                    locationContext.longitude,
                                    "",
                                    ""
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("share_current_anchor_btn")
                        ) {
                            Text("Share Pin", fontSize = 11.5.sp, color = Color.White)
                        }
                    }
                }

                // Custom Pin Label
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Custom place name (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_place_custom_title")
                )
                OutlinedTextField(
                    value = customAddress,
                    onValueChange = { customAddress = it },
                    label = { Text("Address or meeting note") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_place_custom_address")
                )
                if (customTitle.isNotBlank()) {
                    Button(
                        onClick = {
                            onSendPlace(
                                customTitle.trim(),
                                customAddress.trim().ifBlank { locationContext.label },
                                locationContext.latitude,
                                locationContext.longitude,
                                "",
                                ""
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("share_place_custom_send_btn")
                    ) {
                        Text("Send \"${customTitle.trim()}\"", color = Color.White, fontSize = 12.sp)
                    }
                }

                if (savedPlaces.isNotEmpty()) {
                    Text("Saved Places", color = palette.emeraldBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    savedPlaces.take(5).forEach { saved ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceAltBg)
                                .clickable {
                                    onSendPlace(
                                        saved.title,
                                        saved.address,
                                        saved.latitude,
                                        saved.longitude,
                                        saved.placeId,
                                        saved.googleMapsUri
                                    )
                                }
                                .padding(10.dp)
                                .testTag("share_saved_place_${saved.syncId}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = palette.accentVioletBright, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(saved.title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (saved.address.isNotBlank()) {
                                    Text(saved.address, color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                if (nearbyPlaces.isNotEmpty()) {
                    Text("Nearby Places", color = palette.emeraldBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    nearbyPlaces.take(5).forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceAltBg)
                                .clickable {
                                    onSendPlace(
                                        place.title,
                                        place.address,
                                        place.latitude,
                                        place.longitude,
                                        place.placeId,
                                        place.googleMapsUri
                                    )
                                }
                                .padding(10.dp)
                                .testTag("share_nearby_place_${place.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = palette.emeraldBright, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(place.title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (place.address.isNotBlank()) {
                                    Text(place.address, color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textMuted)
            }
        }
    )
}

@Composable
private fun VoiceWaveformBars(
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val heights = remember {
        listOf(0.35f, 0.72f, 0.48f, 0.92f, 0.6f, 0.3f, 0.85f, 0.98f, 0.54f, 0.74f, 0.42f, 0.88f, 0.62f, 0.45f, 0.78f, 0.36f, 0.68f, 0.4f)
    }
    Canvas(modifier = modifier) {
        val count = heights.size
        val step = size.width / count
        val barWidth = (step * 0.52f).coerceAtLeast(2.dp.toPx())
        heights.forEachIndexed { idx, ratio ->
            val barH = (size.height * ratio).coerceAtLeast(4.dp.toPx())
            val top = (size.height - barH) / 2f
            val x = idx * step + (step - barWidth) / 2f
            val active = if (isPlaying) idx % 2 == 0 || idx < count / 2 else idx < 9
            drawRoundRect(
                color = if (active) activeColor else inactiveColor,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun ChatWallpaperPattern(
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val step = 48.dp.toPx()
        val traceStroke = 0.8.dp.toPx()
        var y = step / 2f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) step / 2f else step
            while (x < size.width) {
                drawCircle(
                    color = dotColor,
                    radius = 1.6.dp.toPx(),
                    center = Offset(x, y)
                )
                drawLine(
                    color = dotColor.copy(alpha = dotColor.alpha * 0.55f),
                    start = Offset(x, y),
                    end = Offset(x + step * 0.45f, y),
                    strokeWidth = traceStroke
                )
                drawLine(
                    color = dotColor.copy(alpha = dotColor.alpha * 0.45f),
                    start = Offset(x + step * 0.45f, y),
                    end = Offset(x + step * 0.65f, y + step * 0.25f),
                    strokeWidth = traceStroke
                )
                drawCircle(
                    color = dotColor.copy(alpha = dotColor.alpha * 0.55f),
                    radius = 3.2.dp.toPx(),
                    center = Offset(x + step * 0.65f, y + step * 0.25f),
                    style = Stroke(width = traceStroke)
                )
                x += step * 1.8f
            }
            y += step * 1.45f
            row++
        }
    }
}

private enum class MessageDeliveryStage {
    SENT,
    DELIVERED,
    READ
}

@Composable
private fun AnimatedChatBubbleEntry(
    messageId: String,
    isMine: Boolean,
    seenIds: MutableSet<String>,
    isSystemPill: Boolean,
    staggerDelayMs: Long = 0L,
    content: @Composable () -> Unit
) {
    val alreadySeen = remember(messageId) { seenIds.contains(messageId) }
    val springProgress = remember(messageId) { Animatable(if (alreadySeen) 1f else 0f) }
    val alphaProgress = remember(messageId) { Animatable(if (alreadySeen) 1f else 0f) }

    LaunchedEffect(messageId) {
        if (!alreadySeen) {
            seenIds.add(messageId)
            if (staggerDelayMs > 0L) {
                kotlinx.coroutines.delay(staggerDelayMs)
            }
            alphaProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (isMine) 150 else 180)
            )
        }
    }

    LaunchedEffect(messageId) {
        if (!alreadySeen && springProgress.value < 1f) {
            if (staggerDelayMs > 0L) {
                kotlinx.coroutines.delay(staggerDelayMs)
            }
            springProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = if (isSystemPill) 0.84f else if (isMine) 0.76f else 0.82f,
                    stiffness = if (isSystemPill) Spring.StiffnessMedium else if (isMine) 520f else 420f
                )
            )
        }
    }

    val motionVal = springProgress.value
    val startScale = if (isSystemPill) 0.96f else if (isMine) 0.94f else 0.95f
    val scale = startScale + ((1f - startScale) * motionVal)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val offsetX = when {
                    isSystemPill -> 0f
                    isMine -> 12.dp.toPx() * (1f - motionVal)
                    else -> (-12).dp.toPx() * (1f - motionVal)
                }
                val offsetY = when {
                    isSystemPill -> 6.dp.toPx() * (1f - motionVal)
                    isMine -> 10.dp.toPx() * (1f - motionVal)
                    else -> 8.dp.toPx() * (1f - motionVal)
                }
                alpha = alphaProgress.value.coerceIn(0f, 1f)
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
                transformOrigin = if (isSystemPill) {
                    TransformOrigin.Center
                } else {
                    TransformOrigin(if (isMine) 1f else 0f, 1f)
                }
            }
    ) {
        content()
    }
}

@Composable
private fun MorphingReceiptCheckmark(
    stage: MessageDeliveryStage,
    mutedColor: Color,
    readColor: Color,
    deliveredColor: Color,
    modifier: Modifier = Modifier
) {
    val description = when (stage) {
        MessageDeliveryStage.READ -> "Read"
        MessageDeliveryStage.DELIVERED -> "Delivered"
        MessageDeliveryStage.SENT -> "Sent"
    }

    val targetColor = when (stage) {
        MessageDeliveryStage.READ -> readColor
        MessageDeliveryStage.DELIVERED -> deliveredColor
        MessageDeliveryStage.SENT -> mutedColor
    }
    val strokeColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 220),
        label = "receiptTint"
    )

    val secondTickProgress by animateFloatAsState(
        targetValue = if (stage == MessageDeliveryStage.SENT) 0f else 1f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "secondTickMorph"
    )

    val readGlowProgress by animateFloatAsState(
        targetValue = if (stage == MessageDeliveryStage.READ) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "readGlow"
    )

    val stagePopScale = remember { Animatable(1f) }
    var previousStage by remember { mutableStateOf(stage) }
    LaunchedEffect(stage) {
        if (stage != previousStage) {
            previousStage = stage
            stagePopScale.snapTo(1f)
            stagePopScale.animateTo(
                targetValue = 1.18f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh)
            )
            stagePopScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    Canvas(
        modifier = modifier
            .size(16.dp)
            .graphicsLayer {
                scaleX = stagePopScale.value
                scaleY = stagePopScale.value
            }
            .semantics { contentDescription = description }
    ) {
        val w = size.width
        val h = size.height
        val strokeWidth = (w * 0.115f).coerceAtLeast(1.4.dp.toPx())

        if (readGlowProgress > 0.02f) {
            drawCircle(
                color = readColor.copy(alpha = 0.18f * readGlowProgress),
                radius = w * 0.52f,
                center = Offset(w * 0.54f, h * 0.52f)
            )
        }

        val shiftLeft = -w * 0.12f * secondTickProgress
        val firstPath = Path().apply {
            moveTo(w * 0.18f + shiftLeft, h * 0.56f)
            lineTo(w * 0.39f + shiftLeft, h * 0.77f)
            lineTo(w * 0.76f + shiftLeft, h * 0.30f)
        }
        drawPath(
            path = firstPath,
            color = strokeColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (secondTickProgress > 0.02f) {
            val t = secondTickProgress.coerceIn(0f, 1f)
            val startX = w * 0.42f
            val startY = h * 0.62f
            val midX = w * 0.57f
            val midY = h * 0.77f
            val endX = w * 0.94f
            val endY = h * 0.30f

            val secondPath = Path().apply {
                moveTo(startX, startY)
                if (t <= 0.38f) {
                    val segT = t / 0.38f
                    lineTo(startX + (midX - startX) * segT, startY + (midY - startY) * segT)
                } else {
                    lineTo(midX, midY)
                    val segT = (t - 0.38f) / 0.62f
                    lineTo(midX + (endX - midX) * segT, midY + (endY - midY) * segT)
                }
            }
            drawPath(
                path = secondPath,
                color = strokeColor.copy(alpha = t),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}
