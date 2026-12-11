package com.example.ui.screens.messages

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.messaging.MessagingConversation
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.PhoneVerificationStep
import com.example.messaging.PrivateMessagingConfig
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

@Composable
fun ConversationListPane(
    conversations: List<MessagingConversation>,
    activeConversationId: String?,
    myUid: String,
    publicProfile: MessagingPublicProfile?,
    privateConfig: PrivateMessagingConfig?,
    otpStep: PhoneVerificationStep,
    otpPhoneE164: String,
    otpError: String?,
    onBackDashboard: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenNewGroup: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onSendOtp: (Activity, String, String) -> Unit,
    onVerifyOtp: (String, String) -> Unit,
    onResetOtp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(conversations, searchQuery, myUid) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) conversations
        else conversations.filter { conv ->
            val label = if (conv.type == "GROUP") {
                conv.title
            } else {
                val peerUid = conv.participantUids.firstOrNull { it != myUid }
                conv.participantProfiles[peerUid]?.displayName ?: "AM AI User"
            }
            label.lowercase().contains(q) || conv.lastMessageText.lowercase().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.screenBg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBackDashboard,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_back_dashboard_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Dashboard",
                    tint = tokens.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.messages_title),
                    color = tokens.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ENCRYPTED TRANSPORT • REAL-TIME SYNC",
                    color = tokens.accentBright,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            IconButton(
                onClick = onOpenNewGroup,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_new_group_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.GroupAdd,
                    contentDescription = stringResource(R.string.messages_new_group),
                    tint = AtmosphericVioletGlow
                )
            }
            IconButton(
                onClick = onOpenPrivacy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_privacy_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = stringResource(R.string.messages_privacy_settings),
                    tint = tokens.accentBright
                )
            }
        }

        // Phone verification banner or verified badge
        PhoneVerificationCard(
            phoneVerified = publicProfile?.phoneVerified == true,
            verifiedPhoneE164 = privateConfig?.phoneNumberE164.orEmpty(),
            otpStep = otpStep,
            otpPhoneE164 = otpPhoneE164,
            otpError = otpError,
            onSendOtp = onSendOtp,
            onVerifyCode = onVerifyOtp,
            onResetOtp = onResetOtp
        )

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = tokens.textMuted)
            },
            placeholder = { Text(stringResource(R.string.messages_search_placeholder), fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("messages_search_input")
        )

        // Conversation List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item(key = "empty_conversations") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tokens.glassBg)
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = tokens.accentBright,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching conversations" else "No AM AI Messages yet",
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Tap New Chat below to look up any registered mobile number and start messaging.",
                            color = tokens.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { conv ->
                    val isGroup = conv.type == "GROUP"
                    val peerUid = if (!isGroup) conv.participantUids.firstOrNull { it != myUid } else null
                    val peerSummary = peerUid?.let { conv.participantProfiles[it] }
                    val displayName = if (isGroup) conv.title.ifBlank { "Group Chat" } else (peerSummary?.displayName ?: "AM AI User")
                    val avatarUrl = if (isGroup) conv.photoUrl else peerSummary?.avatarUrl.orEmpty()
                    val unread = conv.unreadCounts[myUid] ?: 0
                    val selected = conv.id == activeConversationId

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) tokens.accent.copy(alpha = 0.16f) else tokens.glassBg
                            )
                            .border(
                                1.dp,
                                if (selected) tokens.accentBright.copy(alpha = 0.65f) else tokens.glassBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectConversation(conv.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("conversation_row_${conv.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Avatar with Neon Ring
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(tokens.accent.copy(alpha = 0.35f), AtmosphericVioletGlow.copy(alpha = 0.35f))
                                    )
                                )
                                .border(1.5.dp, tokens.accentBright.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else if (isGroup) {
                                Icon(Icons.Default.Group, contentDescription = displayName, tint = tokens.accentBright, modifier = Modifier.size(22.dp))
                            } else {
                                Text(
                                    text = displayName.take(2).uppercase(),
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = displayName,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = PhoneNumberUtils.formatCompactTime(conv.lastMessageAtMillis),
                                    color = if (unread > 0) tokens.accentBright else tokens.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = conv.lastMessageText.ifBlank { "Tap to start chatting..." },
                                    color = if (unread > 0) tokens.textPrimary else tokens.textMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (unread > 0) {
                                    Box(
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clip(CircleShape)
                                            .background(AtmosphericVioletGlow)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (unread > 99) "99+" else unread.toString(),
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary New Chat CTA matching neon Cosmic design
        Button(
            onClick = onOpenNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 50.dp)
                .testTag("messages_new_chat_btn"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AtmosphericVioletGlow,
                contentColor = Color.White
            )
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.messages_new_chat), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}
