package com.example.ui.screens.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.messaging.CallHistoryEntry
import com.example.messaging.CallStatus
import com.example.messaging.CallType
import com.example.messaging.MessagesTab
import com.example.messaging.MessagingConversation
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.UserDirectoryResult

@Composable
fun ConversationListPane(
    activeTab: MessagesTab,
    conversations: List<MessagingConversation>,
    activeConversationId: String?,
    myUid: String,
    directoryUsers: List<UserDirectoryResult>,
    isSearchingUsers: Boolean,
    callHistory: List<CallHistoryEntry>,
    onSelectTab: (MessagesTab) -> Unit,
    onBackDashboard: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onSearchDirectory: (String) -> Unit,
    onStartChatWithUser: (UserDirectoryResult) -> Unit,
    onStartCallWithUser: (UserDirectoryResult, CallType) -> Unit,
    onCallbackFromHistory: (String, CallType) -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMessagesPalette.current
    var searchQuery by remember { mutableStateOf("") }

    val filteredConversations = remember(conversations, searchQuery, myUid) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) conversations
        else conversations.filter { conv ->
            val peerUid = conv.participantUids.firstOrNull { it != myUid }
            val peerName = conv.participantProfiles[peerUid]?.displayName ?: "AM AI User"
            val peerEmail = conv.participantProfiles[peerUid]?.emailMasked.orEmpty()
            peerName.lowercase().contains(q) ||
                peerEmail.lowercase().contains(q) ||
                conv.lastMessageText.lowercase().contains(q)
        }
    }

    val peerOnlineMap = remember(directoryUsers) {
        directoryUsers.associate { user ->
            user.uid to PhoneNumberUtils.isProfileEffectivelyOnline(
                MessagingPublicProfile(
                    uid = user.uid,
                    online = user.online,
                    lastHeartbeatAtMillis = user.lastHeartbeatAtMillis,
                    showOnlineStatus = user.showOnlineStatus
                )
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg)
    ) {
        // Cosmic Neon Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceBg)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBackDashboard,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_back_dashboard_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.messages_back_desc),
                    tint = palette.textPrimary
                )
            }

            AmNeonLogoBadge(sizeDp = 36)

            Text(
                text = stringResource(R.string.messages_title),
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onOpenNewChat,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_header_new_chat_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.PersonAdd,
                    contentDescription = stringResource(R.string.messages_find_users_desc),
                    tint = palette.emeraldBright
                )
            }

            IconButton(
                onClick = onOpenSettingsTab,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("messages_header_settings_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.messages_settings_title),
                    tint = palette.emeraldBright
                )
            }
        }

        // Neon Pill Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { next ->
                searchQuery = next
                if (activeTab == MessagesTab.CONTACTS) {
                    onSearchDirectory(next)
                }
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = palette.emeraldBright)
            },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = {
                        searchQuery = ""
                        if (activeTab == MessagesTab.CONTACTS) onSearchDirectory("")
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = palette.textMuted)
                    }
                }
            },
            placeholder = {
                Text(
                    text = when (activeTab) {
                        MessagesTab.CONTACTS -> stringResource(R.string.messages_search_directory_placeholder)
                        MessagesTab.CALLS -> stringResource(R.string.messages_search_calls_placeholder)
                        else -> stringResource(R.string.messages_search_placeholder)
                    },
                    fontSize = 13.sp,
                    color = palette.textMuted
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.inputBg,
                unfocusedContainerColor = palette.inputBg,
                focusedBorderColor = palette.emeraldBright,
                unfocusedBorderColor = palette.neonBorder,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("messages_search_input")
        )

        // Quick Filter Pills (Chats | Contacts | Calls)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPillChip(
                label = stringResource(R.string.messages_tab_chats),
                icon = Icons.AutoMirrored.Filled.Chat,
                selected = activeTab == MessagesTab.CHATS,
                onClick = { onSelectTab(MessagesTab.CHATS) },
                modifier = Modifier.testTag("filter_pill_chats")
            )
            FilterPillChip(
                label = stringResource(R.string.messages_tab_contacts),
                icon = Icons.Default.People,
                selected = activeTab == MessagesTab.CONTACTS,
                onClick = { onSelectTab(MessagesTab.CONTACTS) },
                modifier = Modifier.testTag("filter_pill_contacts")
            )
            FilterPillChip(
                label = stringResource(R.string.messages_tab_calls),
                icon = Icons.Default.Call,
                selected = activeTab == MessagesTab.CALLS,
                onClick = { onSelectTab(MessagesTab.CALLS) },
                modifier = Modifier.testTag("filter_pill_calls")
            )
        }

        HorizontalDivider(color = palette.neonBorder.copy(alpha = 0.35f))

        // Tab Body
        when (activeTab) {
            MessagesTab.CHATS -> {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (filteredConversations.isEmpty()) {
                            item(key = "empty_chats") {
                                EmptyListCard(
                                    title = if (searchQuery.isNotBlank()) "No matching chats" else "No AM AI chats yet",
                                    subtitle = "Search registered AM AI users by name or email to start a private 1-to-1 chat.",
                                    ctaLabel = stringResource(R.string.messages_new_chat),
                                    onCtaClick = onOpenNewChat
                                )
                            }
                        } else {
                            items(filteredConversations, key = { it.id }) { conv ->
                                val peerUid = conv.participantUids.firstOrNull { it != myUid }.orEmpty()
                                val summary = conv.participantProfiles[peerUid]
                                val displayName = summary?.displayName?.takeIf { it.isNotBlank() } ?: "AM AI User"
                                val avatarUrl = summary?.avatarUrl.orEmpty()
                                val unread = conv.unreadCounts[myUid] ?: 0
                                val isOnline = peerOnlineMap[peerUid] == true
                                val isSelected = conv.id == activeConversationId
                                val isMineLast = conv.lastMessageSenderUid == myUid && conv.lastMessageText.isNotBlank()

                                val rowShape = RoundedCornerShape(14.dp)
                                val rowBgModifier = if (isSelected) {
                                    Modifier
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                        .clip(rowShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(palette.selectedRowStart, palette.selectedRowEnd)
                                            )
                                        )
                                        .border(1.dp, palette.neonBorder, rowShape)
                                } else {
                                    Modifier
                                        .padding(horizontal = 8.dp, vertical = 1.dp)
                                        .clip(rowShape)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(rowBgModifier)
                                        .defaultMinSize(minHeight = 70.dp)
                                        .clickable { onSelectConversation(conv.id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("conversation_row_${conv.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AvatarWithOnlineDot(
                                        name = displayName,
                                        avatarUrl = avatarUrl,
                                        isOnline = isOnline,
                                        sizeDp = 50
                                    )

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = displayName,
                                                color = palette.textPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = PhoneNumberUtils.formatCompactTime(conv.lastMessageAtMillis),
                                                color = if (unread > 0 || isSelected) palette.emeraldBright else palette.textMuted,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val previewPrefix = when (conv.lastMessageType) {
                                                "IMAGE" -> "Photo • "
                                                "VIDEO" -> "Video • "
                                                "DOCUMENT" -> "📎 "
                                                "VOICE", "AUDIO" -> "🎤 "
                                                "CALL_LOG" -> "📞 "
                                                else -> ""
                                            }
                                            val previewText = if (conv.lastMessageText.isBlank()) {
                                                "Tap to send a message"
                                            } else if (conv.lastMessageText.startsWith(previewPrefix.trim())) {
                                                conv.lastMessageText
                                            } else {
                                                "$previewPrefix${conv.lastMessageText}"
                                            }
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isMineLast) {
                                                    Icon(
                                                        imageVector = Icons.Default.DoneAll,
                                                        contentDescription = null,
                                                        tint = palette.emeraldBright,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = previewText,
                                                    color = if (unread > 0) palette.textPrimary else palette.textMuted,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (unread > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(start = 8.dp)
                                                        .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            Brush.linearGradient(
                                                                colors = listOf(palette.accentViolet, palette.accentVioletBright)
                                                            )
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (unread > 99) "99+" else unread.toString(),
                                                        color = palette.unreadBadgeText,
                                                        fontSize = 11.sp,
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

                    // Bottom Glowing Blue-to-Violet Gradient New Chat CTA matching Mockup
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(ctaGradientBrush(palette))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(26.dp))
                            .clickable(onClick = onOpenNewChat)
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .testTag("messages_new_chat_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddComment,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.messages_new_chat),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            MessagesTab.CONTACTS -> {
                val q = searchQuery.trim().lowercase()
                val filteredDir = remember(directoryUsers, q) {
                    if (q.isBlank()) directoryUsers
                    else directoryUsers.filter {
                        it.displayName.lowercase().contains(q) ||
                            it.emailMasked.lowercase().contains(q) ||
                            it.bio.lowercase().contains(q)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "directory_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AM AI Directory (${filteredDir.size})",
                                color = palette.emeraldBright,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isSearchingUsers) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.emeraldBright
                                )
                            }
                        }
                    }

                    if (filteredDir.isEmpty() && !isSearchingUsers) {
                        item(key = "empty_contacts") {
                            EmptyListCard(
                                title = "No AM AI users found",
                                subtitle = "Registered AM AI accounts appear here. Search by full name or email address.",
                                ctaLabel = "Refresh Directory",
                                onCtaClick = { onSearchDirectory(searchQuery) }
                            )
                        }
                    } else {
                        items(filteredDir, key = { it.uid }) { user ->
                            val isOnline = PhoneNumberUtils.isProfileEffectivelyOnline(
                                MessagingPublicProfile(
                                    uid = user.uid,
                                    online = user.online,
                                    lastHeartbeatAtMillis = user.lastHeartbeatAtMillis,
                                    showOnlineStatus = user.showOnlineStatus
                                )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceBg)
                                    .border(1.dp, palette.neonBorder.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                    .clickable { onStartChatWithUser(user) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("contact_row_${user.uid}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AvatarWithOnlineDot(
                                    name = user.displayName,
                                    avatarUrl = user.avatarUrl,
                                    isOnline = isOnline,
                                    sizeDp = 46
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = user.emailMasked.ifBlank { user.bio.ifBlank { "AM AI User" } },
                                        color = palette.textMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCallWithUser(user, CallType.AUDIO) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = "Voice call ${user.displayName}",
                                        tint = palette.emeraldBright
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCallWithUser(user, CallType.VIDEO) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Videocam,
                                        contentDescription = "Video call ${user.displayName}",
                                        tint = palette.emeraldBright
                                    )
                                }
                            }
                        }
                    }
                }
            }

            MessagesTab.CALLS -> {
                val q = searchQuery.trim().lowercase()
                val filteredCalls = remember(callHistory, q) {
                    if (q.isBlank()) callHistory
                    else callHistory.filter { it.peerName.lowercase().contains(q) }
                }
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "recent_calls_hdr") {
                            Text(
                                text = stringResource(R.string.messages_recent_calls),
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        if (filteredCalls.isEmpty()) {
                            item(key = "empty_calls") {
                                EmptyListCard(
                                    title = "No recent calls",
                                    subtitle = "Start a HD voice or video call from any 1-to-1 AM AI conversation.",
                                    ctaLabel = stringResource(R.string.messages_new_call),
                                    onCtaClick = onOpenNewChat
                                )
                            }
                        } else {
                            items(filteredCalls, key = { it.id }) { entry ->
                                val isMissed = entry.status == CallStatus.MISSED || entry.status == CallStatus.DECLINED
                                val dirIcon = when {
                                    isMissed -> Icons.AutoMirrored.Filled.CallMissed
                                    entry.isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                    else -> Icons.AutoMirrored.Filled.CallReceived
                                }
                                val dirColor = if (isMissed) palette.alertCrimson else palette.onlineGreen
                                val dirLabel = when {
                                    isMissed -> "Missed"
                                    entry.callType == CallType.VIDEO -> "Video Call"
                                    entry.isOutgoing -> "Outgoing"
                                    else -> "Incoming"
                                }
                                val durLabel = PhoneNumberUtils.formatCompactCallDuration(entry.durationSec)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 60.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.surfaceBg.copy(alpha = 0.8f))
                                        .border(1.dp, palette.neonBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        .clickable { onCallbackFromHistory(entry.conversationId, entry.callType) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("call_history_row_${entry.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AvatarWithOnlineDot(
                                        name = entry.peerName,
                                        avatarUrl = entry.peerAvatarUrl,
                                        isOnline = peerOnlineMap[entry.peerUid] == true,
                                        sizeDp = 46
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.peerName,
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = null,
                                                tint = dirColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "$dirLabel • ${PhoneNumberUtils.formatCompactTime(entry.timestampMillis)}",
                                                color = palette.textMuted,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (durLabel.isNotBlank()) {
                                        Text(
                                            text = durLabel,
                                            color = palette.textMuted,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = { onCallbackFromHistory(entry.conversationId, entry.callType) },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palette.emeraldSoftBg)
                                            .border(1.dp, palette.neonBorder.copy(alpha = 0.6f), CircleShape)
                                    ) {
                                        Icon(
                                            imageVector = if (entry.callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                            contentDescription = "Call back ${entry.peerName}",
                                            tint = palette.emeraldBright,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Full-width Gradient New Call CTA
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .height(50.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(ctaGradientBrush(palette))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(26.dp))
                            .clickable(onClick = onOpenNewChat)
                            .testTag("calls_new_call_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.messages_new_call),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            MessagesTab.SETTINGS -> {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FilterPillChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMessagesPalette.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier
                        .background(ctaGradientBrush(palette))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), shape)
                } else {
                    Modifier
                        .background(palette.filterPillInactiveBg)
                        .border(1.dp, palette.dividerColor, shape)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else palette.textMuted,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = if (selected) Color.White else palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun AvatarWithOnlineDot(
    name: String,
    avatarUrl: String,
    isOnline: Boolean,
    sizeDp: Int = 46
) {
    val palette = LocalMessagesPalette.current
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(palette.emeraldSoftBg)
                .border(1.5.dp, palette.neonBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                Text(
                    text = name.trim().take(2).uppercase().ifBlank { "AM" },
                    color = palette.emeraldBright,
                    fontWeight = FontWeight.Bold,
                    fontSize = (sizeDp / 3).sp
                )
            }
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(palette.onlineGreen)
                    .border(2.dp, palette.surfaceBg, CircleShape)
            )
        }
    }
}

@Composable
private fun EmptyListCard(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCtaClick: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surfaceBg)
            .border(1.dp, palette.neonBorder.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Chat,
            contentDescription = null,
            tint = palette.emeraldBright,
            modifier = Modifier.size(36.dp)
        )
        Text(
            text = title,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Text(
            text = subtitle,
            color = palette.textMuted,
            fontSize = 12.5.sp
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = onCtaClick,
            shape = RoundedCornerShape(20.dp)
        ) {
            Text(ctaLabel, color = palette.emeraldBright, fontWeight = FontWeight.SemiBold)
        }
    }
}
