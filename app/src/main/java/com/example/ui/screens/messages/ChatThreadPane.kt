package com.example.ui.screens.messages

import android.Manifest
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.messaging.BlockedUserEntry
import com.example.messaging.CallType
import com.example.messaging.MessagingChatMessage
import com.example.messaging.MessagingConversation
import com.example.messaging.MessagingMessageType
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.TypingState
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

private val QUICK_EMOJIS = listOf("👍", "❤️", "😂", "🔥", "👏", "🎉", "🙏", "😎", "🤖", "✨")
private val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "🔥", "👏")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatThreadPane(
    conversation: MessagingConversation,
    allConversations: List<MessagingConversation>,
    messages: List<MessagingChatMessage>,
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
    onSendText: (String, MessagingChatMessage?) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onAttachUri: (Uri, MessagingMessageType?, MessagingChatMessage?) -> Unit,
    onStartVoiceRecord: () -> Unit,
    onStopAndSendVoiceRecord: (MessagingChatMessage?) -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onToggleAudioPlayback: (String, String) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteMessage: (MessagingChatMessage, Boolean) -> Unit,
    onToggleReaction: (MessagingChatMessage, String) -> Unit,
    onForwardMessage: (MessagingConversation, MessagingChatMessage) -> Unit,
    onStartCall: (CallType) -> Unit,
    onOpenGroupInfo: () -> Unit,
    onBlockUser: (String, String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onReportUser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()

    val isGroup = conversation.type == "GROUP"
    val peerUid = if (!isGroup) conversation.participantUids.firstOrNull { it != myUid }.orEmpty() else ""
    val peerName = if (isGroup) {
        conversation.title.ifBlank { "Group Chat" }
    } else {
        peerProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: conversation.participantProfiles[peerUid]?.displayName
            ?: "AM AI User"
    }
    val peerAvatar = if (isGroup) conversation.photoUrl else {
        peerProfile?.avatarUrl?.takeIf { it.isNotBlank() }
            ?: conversation.participantProfiles[peerUid]?.avatarUrl.orEmpty()
    }
    val isPeerBlocked = peerUid.isNotBlank() && blockedUsers.any { it.blockedUid == peerUid }

    var inputText by remember(conversation.id) { mutableStateOf("") }
    var replyTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var editingTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var forwardingTarget by remember(conversation.id) { mutableStateOf<MessagingChatMessage?>(null) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val animatedMessageIds = remember(conversation.id) { HashSet<String>() }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val visualMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachUri(uri, null, replyTarget)
            replyTarget = null
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachUri(uri, MessagingMessageType.DOCUMENT, replyTarget)
            replyTarget = null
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.screenBg)
            .imePadding()
    ) {
        // Chat Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.surfaceBg.copy(alpha = 0.94f))
                .border(1.dp, tokens.glassBorder)
                .padding(horizontal = 8.dp, vertical = 8.dp),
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
                        tint = tokens.textPrimary
                    )
                }
            }

            // Avatar
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = 0.25f))
                    .border(1.dp, tokens.accentBright.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (peerAvatar.isNotBlank()) {
                    AsyncImage(
                        model = peerAvatar,
                        contentDescription = peerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else if (isGroup) {
                    Icon(Icons.Default.Group, contentDescription = peerName, tint = tokens.accentBright)
                } else {
                    Text(peerName.take(2).uppercase(), color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                }
            }

            // Title & Live Presence / Typing Status
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = isGroup) { onOpenGroupInfo() }
            ) {
                Text(
                    text = peerName,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when {
                    typingUsers.isNotEmpty() -> "${typingUsers.joinToString(", ") { it.displayName }} typing..."
                    isGroup -> "${conversation.participantUids.size} members"
                    else -> PhoneNumberUtils.formatLastSeenLabel(peerProfile)
                }
                val isOnlineNow = !isGroup && PhoneNumberUtils.isProfileEffectivelyOnline(peerProfile)
                Text(
                    text = statusText,
                    color = when {
                        typingUsers.isNotEmpty() -> tokens.accentBright
                        isOnlineNow -> SentinelEmerald
                        else -> tokens.textMuted
                    },
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isGroup && !isPeerBlocked) {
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
                    Icon(Icons.Default.Call, contentDescription = stringResource(R.string.messages_voice_call_desc), tint = tokens.accentBright)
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
                    Icon(Icons.Default.Videocam, contentDescription = stringResource(R.string.messages_video_call_desc), tint = tokens.accentBright)
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("thread_overflow_btn")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More chat options", tint = tokens.textPrimary)
                }
                DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                    if (isGroup) {
                        DropdownMenuItem(
                            text = { Text("Group Members & Settings") },
                            leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenGroupInfo()
                            }
                        )
                    } else if (peerUid.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(if (isPeerBlocked) "Unblock $peerName" else "Block $peerName") },
                            leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = AlertCrimson) },
                            onClick = {
                                showOverflowMenu = false
                                if (isPeerBlocked) onUnblockUser(peerUid) else onBlockUser(peerUid, peerName)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Spam / Abuse") },
                            leadingIcon = { Icon(Icons.Default.Report, contentDescription = null, tint = AlertCrimson) },
                            onClick = {
                                showOverflowMenu = false
                                onReportUser(peerUid)
                            }
                        )
                    }
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(messages, key = { _, item -> item.id }) { index, msg ->
                val staggerDelayMs = remember(msg.id) {
                    val tailDistance = (messages.lastIndex - index).coerceIn(0, 6)
                    if (animatedMessageIds.isEmpty()) tailDistance * 16L else 0L
                }
                if (msg.type == MessagingMessageType.SYSTEM || msg.type == MessagingMessageType.CALL_LOG) {
                    AnimatedChatBubbleEntry(
                        messageId = msg.id,
                        isMine = false,
                        seenIds = animatedMessageIds,
                        isSystemPill = true,
                        staggerDelayMs = staggerDelayMs
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = msg.text,
                                color = tokens.textMuted,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.glassBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                } else {
                    val isMine = msg.senderUid == myUid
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
                            Box {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 290.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 16.dp,
                                            bottomStart = if (isMine) 16.dp else 4.dp,
                                            bottomEnd = if (isMine) 4.dp else 16.dp
                                        )
                                    )
                                    .background(
                                        if (isMine) {
                                            Brush.linearGradient(
                                                listOf(
                                                    tokens.accent.copy(alpha = 0.85f),
                                                    AtmosphericVioletGlow.copy(alpha = 0.82f)
                                                )
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                listOf(tokens.surfaceBg, tokens.glassBg)
                                            )
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isMine) tokens.accentBright.copy(alpha = 0.5f) else tokens.glassBorder,
                                        RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 16.dp,
                                            bottomStart = if (isMine) 16.dp else 4.dp,
                                            bottomEnd = if (isMine) 4.dp else 16.dp
                                        )
                                    )
                                    .combinedClickable(
                                        onClick = { showMsgMenu = true },
                                        onLongClick = { showMsgMenu = true }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("message_bubble_${msg.id}"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val textPrimaryColor = if (isMine) Color.White else tokens.textPrimary
                                val textMutedColor = if (isMine) Color.White.copy(alpha = 0.78f) else tokens.textMuted

                                if (isGroup && !isMine) {
                                    Text(
                                        text = msg.senderName,
                                        color = tokens.accentBright,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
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
                                            .background(Color.Black.copy(alpha = 0.22f))
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = msg.replyToSenderName ?: "Reply",
                                            color = tokens.accentBright,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = msg.replyToPreview.orEmpty(),
                                            color = textMutedColor,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (msg.deletedForEveryone) {
                                    Text(
                                        text = "This message was deleted",
                                        color = textMutedColor,
                                        fontSize = 12.5.sp,
                                        fontStyle = FontStyle.Italic
                                    )
                                } else {
                                    when (msg.type) {
                                        MessagingMessageType.IMAGE -> {
                                            if (!msg.mediaUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = msg.mediaUrl,
                                                    contentDescription = msg.mediaFileName ?: "Photo attachment",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(176.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { runCatching { uriHandler.openUri(msg.mediaUrl) } }
                                                )
                                            }
                                        }
                                        MessagingMessageType.VIDEO -> {
                                            OutlinedButton(
                                                onClick = { msg.mediaUrl?.let { runCatching { uriHandler.openUri(it) } } },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Open Video", tint = textPrimaryColor)
                                                Spacer(Modifier.width(6.dp))
                                                Text(msg.mediaFileName ?: "Open Video", color = textPrimaryColor, fontSize = 12.sp)
                                            }
                                        }
                                        MessagingMessageType.DOCUMENT -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black.copy(alpha = 0.22f))
                                                    .clickable { msg.mediaUrl?.let { runCatching { uriHandler.openUri(it) } } }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = "Open Document", tint = textPrimaryColor)
                                                Text(
                                                    text = msg.mediaFileName ?: "Document",
                                                    color = textPrimaryColor,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        MessagingMessageType.VOICE, MessagingMessageType.AUDIO -> {
                                            val isPlaying = playingAudioMessageId == msg.id
                                            val durSec = ((msg.mediaDurationMs ?: 0L) / 1000L).toInt()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.Black.copy(alpha = 0.22f))
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { msg.mediaUrl?.let { onToggleAudioPlayback(msg.id, it) } },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(tokens.accentBright.copy(alpha = 0.25f))
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                        contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                                                        tint = textPrimaryColor
                                                    )
                                                }
                                                Text(
                                                    text = if (isPlaying) "Playing voice note..." else "Voice message (${durSec}s)",
                                                    color = textPrimaryColor,
                                                    fontSize = 12.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                        else -> {}
                                    }

                                    if (msg.text.isNotBlank()) {
                                        Text(
                                            text = msg.text,
                                            color = textPrimaryColor,
                                            fontSize = 14.sp
                                        )
                                    }
                                }

                                // Reactions Strip
                                if (msg.reactions.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        msg.reactions.forEach { (emoji, users) ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black.copy(alpha = 0.3f))
                                                    .clickable { onToggleReaction(msg, emoji) }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(emoji, fontSize = 11.sp)
                                                Text(users.size.toString(), color = Color.White, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }

                                // Footer Time + Receipt Status
                                Row(
                                    modifier = Modifier.align(Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (msg.editedAtMillis != null) {
                                        Text("edited", color = textMutedColor, fontSize = 9.5.sp)
                                    }
                                    Text(
                                        text = PhoneNumberUtils.formatCompactTime(msg.clientCreatedAtMillis),
                                        color = textMutedColor,
                                        fontSize = 10.sp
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
                                            mutedColor = textMutedColor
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
                                        text = { Text("Delete for everyone", color = AlertCrimson) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = AlertCrimson) },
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

        // Upload Progress Bar
        if (uploadProgress != null) {
            LinearProgressIndicator(
                progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = tokens.accentBright
            )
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
                    .background(tokens.surfaceBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeBannerTitle, color = tokens.accentBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = editingTarget?.text ?: replyTarget?.text.orEmpty(),
                        color = tokens.textMuted,
                        fontSize = 11.5.sp,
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
                    Icon(Icons.Default.Close, contentDescription = "Cancel reply or edit", tint = tokens.textMuted)
                }
            }
        }

        // Emoji Quick Picker
        if (showEmojiBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QUICK_EMOJIS.forEach { emoji ->
                    Text(
                        text = emoji,
                        fontSize = 22.sp,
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
                    .background(AlertCrimson.copy(alpha = 0.14f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("You blocked $peerName. Unblock to message.", color = tokens.textPrimary, fontSize = 12.5.sp)
                TextButton(onClick = { onUnblockUser(peerUid) }) {
                    Text("Unblock", color = tokens.accentBright)
                }
            }
        } else if (isRecordingVoiceNote) {
            // Active Voice Note Recording Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("voice_recording_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "REC ${recordingDurationSec}s",
                    color = AlertCrimson,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancelVoiceRecord) {
                    Text("Cancel", color = tokens.textMuted)
                }
                IconButton(
                    onClick = {
                        val r = replyTarget
                        replyTarget = null
                        onStopAndSendVoiceRecord(r)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SentinelEmerald)
                        .testTag("send_voice_note_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice message", tint = Color.White)
                }
            }
        } else {
            // Message Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceBg.copy(alpha = 0.96f))
                    .border(1.dp, tokens.glassBorder)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { showEmojiBar = !showEmojiBar },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("composer_emoji_btn")
                ) {
                    Icon(Icons.Default.EmojiEmotions, contentDescription = "Toggle emoji picker", tint = tokens.accentBright)
                }

                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_attach_btn")
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = stringResource(R.string.messages_attach_desc), tint = tokens.textPrimary)
                    }
                    DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Photo or Video (Gallery)") },
                            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                            onClick = {
                                showAttachMenu = false
                                visualMediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Document or Audio File") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null) },
                            onClick = {
                                showAttachMenu = false
                                documentPicker.launch(arrayOf("*/*"))
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { next ->
                        inputText = next
                        onTypingChanged(next.isNotBlank())
                    },
                    placeholder = { Text(stringResource(R.string.messages_composer_placeholder), fontSize = 13.sp) },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("composer_text_input")
                )

                if (inputText.isBlank() && editingTarget == null) {
                    IconButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) onStartVoiceRecord() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AtmosphericVioletGlow)
                            .testTag("composer_voice_record_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.messages_voice_record_desc), tint = Color.White)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val currentEdit = editingTarget
                            val textToSend = inputText.trim()
                            if (currentEdit != null) {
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
                            .background(tokens.accentBright)
                            .testTag("composer_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.messages_send_desc), tint = tokens.screenBg)
                    }
                }
            }
        }
    }

    forwardingTarget?.let { srcMsg ->
        AlertDialog(
            onDismissRequest = { forwardingTarget = null },
            containerColor = tokens.surfaceBg,
            title = { Text("Forward Message To", color = tokens.accentBright, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allConversations.filter { it.id != conversation.id }.forEach { targetConv ->
                        val title = if (targetConv.type == "GROUP") targetConv.title else {
                            val pUid = targetConv.participantUids.firstOrNull { it != myUid }
                            targetConv.participantProfiles[pUid]?.displayName ?: "AM AI User"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.glassBg)
                                .clickable {
                                    onForwardMessage(targetConv, srcMsg)
                                    forwardingTarget = null
                                }
                                .padding(12.dp)
                        ) {
                            Text(title, color = tokens.textPrimary, fontSize = 13.5.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingTarget = null }) { Text("Cancel", color = tokens.textMuted) }
            }
        )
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
                animationSpec = tween(durationMillis = if (isMine) 160 else 200)
            )
        }
    }

    LaunchedEffect(messageId) {
        if (!alreadySeen && springProgress.value < 1f) {
            if (staggerDelayMs > 0L) {
                kotlinx.coroutines.delay(staggerDelayMs)
            }
            // Outgoing bubbles launch briskly from bottom-right; incoming glide in with buoyant settle
            springProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = if (isSystemPill) 0.80f else if (isMine) 0.68f else 0.74f,
                    stiffness = if (isSystemPill) {
                        Spring.StiffnessMedium
                    } else if (isMine) {
                        480f
                    } else {
                        360f
                    }
                )
            )
        }
    }

    val motionVal = springProgress.value
    val startScale = if (isSystemPill) 0.94f else if (isMine) 0.90f else 0.92f
    val scale = startScale + ((1f - startScale) * motionVal)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val offsetX = when {
                    isSystemPill -> 0f
                    isMine -> 16.dp.toPx() * (1f - motionVal)
                    else -> (-20).dp.toPx() * (1f - motionVal)
                }
                val offsetY = when {
                    isSystemPill -> 8.dp.toPx() * (1f - motionVal)
                    isMine -> 18.dp.toPx() * (1f - motionVal)
                    else -> 12.dp.toPx() * (1f - motionVal)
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
    modifier: Modifier = Modifier
) {
    val description = when (stage) {
        MessageDeliveryStage.READ -> "Read"
        MessageDeliveryStage.DELIVERED -> "Delivered"
        MessageDeliveryStage.SENT -> "Sent"
    }

    val targetColor = when (stage) {
        MessageDeliveryStage.READ -> Color(0xFF67E8F9)
        MessageDeliveryStage.DELIVERED -> Color.White.copy(alpha = 0.92f)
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
                animationSpec = spring(
                    dampingRatio = 0.55f,
                    stiffness = Spring.StiffnessHigh
                )
            )
            stagePopScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMedium
                )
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
                color = Color(0xFF67E8F9).copy(alpha = 0.20f * readGlowProgress),
                radius = w * 0.52f,
                center = Offset(w * 0.54f, h * 0.52f)
            )
        }

        // First checkmark shifts slightly left as the second tick morphs in
        val shiftLeft = -w * 0.12f * secondTickProgress
        val firstPath = Path().apply {
            moveTo(w * 0.18f + shiftLeft, h * 0.56f)
            lineTo(w * 0.39f + shiftLeft, h * 0.77f)
            lineTo(w * 0.76f + shiftLeft, h * 0.30f)
        }
        drawPath(
            path = firstPath,
            color = strokeColor,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Second checkmark morphs progressively from elbow to full stroke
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
                    lineTo(
                        startX + (midX - startX) * segT,
                        startY + (midY - startY) * segT
                    )
                } else {
                    lineTo(midX, midY)
                    val segT = (t - 0.38f) / 0.62f
                    lineTo(
                        midX + (endX - midX) * segT,
                        midY + (endY - midY) * segT
                    )
                }
            }
            drawPath(
                path = secondPath,
                color = strokeColor.copy(alpha = t),
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
