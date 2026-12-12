package com.example.ui.screens.messages

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.messaging.BlockedUserEntry
import com.example.messaging.CallType
import com.example.messaging.MessagingPublicProfile
import com.example.messaging.MessagingThemePreference
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.PrivateMessagingConfig
import com.example.messaging.UserDirectoryResult

@Composable
fun ContactSearchDialog(
    initialQuery: String,
    isLoading: Boolean,
    results: List<UserDirectoryResult>,
    errorText: String?,
    onSearchQueryChanged: (String) -> Unit,
    onStartChat: (UserDirectoryResult) -> Unit,
    onStartCall: (UserDirectoryResult, CallType) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceBg,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = palette.emeraldPrimary)
                Text(
                    text = "New AM AI Chat",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Find any signed-in AM AI user by name or email to start a private 1-to-1 chat or call.",
                    color = palette.textMuted,
                    fontSize = 12.5.sp
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        onSearchQueryChanged(it)
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.textMuted) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = {
                                query = ""
                                onSearchQueryChanged("")
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = palette.textMuted)
                            }
                        }
                    },
                    placeholder = { Text("Name or email address...", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_directory_input")
                )

                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.emeraldPrimary)
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(text = errorText, color = palette.alertCrimson, fontSize = 12.sp)
                }

                if (results.isEmpty() && !isLoading) {
                    Text(
                        text = "No matching AM AI users found.",
                        color = palette.textMuted,
                        fontSize = 12.5.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results, key = { it.uid }) { user ->
                            val online = PhoneNumberUtils.isProfileEffectivelyOnline(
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.surfaceAltBg)
                                    .border(1.dp, palette.neonBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .clickable { onStartChat(user) }
                                    .padding(10.dp)
                                    .testTag("directory_user_${user.uid}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AvatarWithOnlineDot(
                                    name = user.displayName,
                                    avatarUrl = user.avatarUrl,
                                    isOnline = online,
                                    sizeDp = 40
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = user.emailMasked.ifBlank { "AM AI User" },
                                        color = palette.textMuted,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCall(user, CallType.AUDIO) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Audio call", tint = palette.emeraldBright, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onStartCall(user, CallType.VIDEO) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = palette.emeraldBright, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = palette.emeraldPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun MessagesSettingsPane(
    publicProfile: MessagingPublicProfile?,
    privateConfig: PrivateMessagingConfig?,
    themePreference: MessagingThemePreference,
    conversationCount: Int,
    onBackToChats: () -> Unit,
    onUpdateBio: (String) -> Unit,
    onUpdateTheme: (MessagingThemePreference) -> Unit,
    onOpenPrivacyDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalMessagesPalette.current

    var showEditBioDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showStorageDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val displayName = publicProfile?.displayName?.takeIf { it.isNotBlank() } ?: "AM AI User"
    val bio = publicProfile?.bio?.takeIf { it.isNotBlank() } ?: "Hey there! I am using AM AI"
    val email = privateConfig?.email?.takeIf { it.isNotBlank() } ?: publicProfile?.emailMasked.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg)
            .testTag("messages_settings_pane")
    ) {
        // Header matching Image 2 Screen 4
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceBg)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBackToChats,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Chats",
                    tint = palette.textPrimary
                )
            }
            Text(
                text = stringResource(R.string.messages_settings_title),
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        HorizontalDivider(color = palette.neonBorder.copy(alpha = 0.4f))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // User Profile Header Card matching Image 2 Screen 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceBg)
                    .clickable { showEditBioDialog = true }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AvatarWithOnlineDot(
                    name = displayName,
                    avatarUrl = publicProfile?.avatarUrl.orEmpty(),
                    isOnline = true,
                    sizeDp = 58
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = displayName,
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = bio,
                        color = palette.textMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (email.isNotBlank()) {
                        Text(
                            text = email,
                            color = palette.emeraldPrimary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { showEditBioDialog = true },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit bio", tint = palette.emeraldPrimary)
                }
            }

            HorizontalDivider(color = palette.dividerColor)

            SettingsMenuRow(
                icon = Icons.Default.AccountCircle,
                title = "Account",
                subtitle = email.ifBlank { "Google Sign-In identity & security" },
                onClick = { showAccountDialog = true },
                testTag = "settings_row_account"
            )
            SettingsMenuRow(
                icon = Icons.Default.Lock,
                title = "Privacy",
                subtitle = "Block contacts, online status, read receipts",
                onClick = onOpenPrivacyDialog,
                testTag = "settings_row_privacy"
            )
            SettingsMenuRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                title = "Chats",
                subtitle = "Theme (${themePreference.name.lowercase().replaceFirstChar { it.uppercase() }}), chat history",
                onClick = { showThemeDialog = true },
                testTag = "settings_row_chats"
            )
            SettingsMenuRow(
                icon = Icons.Default.Notifications,
                title = "Notifications",
                subtitle = "Message & call alerts, previews",
                onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    }
                    runCatching { context.startActivity(intent) }
                },
                testTag = "settings_row_notifications"
            )
            SettingsMenuRow(
                icon = Icons.Default.DataUsage,
                title = "Storage & Data",
                subtitle = "25 MB max upload • $conversationCount active chats",
                onClick = { showStorageDialog = true },
                testTag = "settings_row_storage"
            )
            SettingsMenuRow(
                icon = Icons.Default.AdminPanelSettings,
                title = "App Permissions",
                subtitle = "Manage Camera, Microphone & Notifications",
                onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching { context.startActivity(intent) }
                },
                testTag = "settings_row_permissions"
            )
            SettingsMenuRow(
                icon = Icons.Default.Info,
                title = "About AM AI",
                subtitle = "Version 1.0.0 • Private 1-to-1 Messaging",
                onClick = { showAboutDialog = true },
                testTag = "settings_row_about"
            )
        }
    }

    if (showEditBioDialog) {
        var nextBio by remember(bio) { mutableStateOf(bio) }
        AlertDialog(
            onDismissRequest = { showEditBioDialog = false },
            containerColor = palette.surfaceBg,
            title = { Text("Update About Status", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = nextBio,
                    onValueChange = { if (it.length <= 160) nextBio = it },
                    label = { Text("About status") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateBio(nextBio)
                        showEditBioDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showEditBioDialog = false }) { Text("Cancel", color = palette.textMuted) }
            }
        )
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            containerColor = palette.surfaceBg,
            title = { Text("AM AI Account", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Display Name: $displayName", color = palette.textPrimary, fontSize = 13.5.sp)
                    Text("Email: ${email.ifBlank { "Google Account" }}", color = palette.textPrimary, fontSize = 13.5.sp)
                    Text(
                        text = "UID: ${publicProfile?.uid.orEmpty()}",
                        color = palette.textMuted,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Signed in with Google. All 1-to-1 chats, files, and calls sync securely across your Android & Web sessions.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text("OK", color = palette.emeraldPrimary)
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = palette.surfaceBg,
            title = { Text("Choose Messaging Theme", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        MessagingThemePreference.SYSTEM to "System Default (Matches Android)",
                        MessagingThemePreference.LIGHT to "Light Cosmic Neon",
                        MessagingThemePreference.DARK to "Dark Cosmic Neon"
                    ).forEach { (pref, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdateTheme(pref)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themePreference == pref,
                                onClick = {
                                    onUpdateTheme(pref)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(label, color = palette.textPrimary, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = palette.emeraldPrimary)
                }
            }
        )
    }

    if (showStorageDialog) {
        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            containerColor = palette.surfaceBg,
            title = { Text("Storage & Media Limits", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Active 1-to-1 chats: $conversationCount", color = palette.textPrimary, fontSize = 13.sp)
                    Text("• Maximum attachment size: 25 MB per file", color = palette.textPrimary, fontSize = 13.sp)
                    Text("• Supported formats: Images, Videos, PDFs, Office Documents, ZIP, and Voice/Audio notes.", color = palette.textMuted, fontSize = 12.sp)
                    Text("• Media files are restricted strictly to the two conversation participants via Firebase Storage rules.", color = palette.textMuted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorageDialog = false }) { Text("OK", color = palette.emeraldPrimary) }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = palette.surfaceBg,
            title = { Text("About AM AI Messages", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "AM AI Messages v1.0.0 provides private 1-to-1 messaging, media sharing, and WebRTC HD audio/video calling exclusively between authenticated AM AI users.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close", color = palette.emeraldPrimary) }
            }
        )
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.emeraldPrimary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = palette.textMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textMuted
        )
    }
}

@Composable
fun MessagesPrivacyDialog(
    config: PrivateMessagingConfig?,
    blockedUsers: List<BlockedUserEntry>,
    onSavePrivacy: (Boolean, Boolean, Boolean) -> Unit,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    var showPreviews by remember(config) { mutableStateOf(config?.showPreviews ?: true) }
    var showOnline by remember(config) { mutableStateOf(config?.showOnlineStatus ?: true) }
    var readReceipts by remember(config) { mutableStateOf(config?.sendReadReceipts ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = palette.emeraldPrimary)
                Text(stringResource(R.string.messages_privacy_settings), color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrivacyToggleRow(
                    title = "Notification Previews",
                    subtitle = "Display sender and snippet inside push alerts",
                    checked = showPreviews,
                    onCheckedChange = { showPreviews = it }
                )
                PrivacyToggleRow(
                    title = "Online Status & Last Seen",
                    subtitle = "Share live presence with AM AI contacts",
                    checked = showOnline,
                    onCheckedChange = { showOnline = it }
                )
                PrivacyToggleRow(
                    title = "Read Receipts",
                    subtitle = "Show blue checkmarks when you read messages",
                    checked = readReceipts,
                    onCheckedChange = { readReceipts = it }
                )

                HorizontalDivider(color = palette.dividerColor)
                Text(
                    text = "Blocked Users (${blockedUsers.size})",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (blockedUsers.isEmpty()) {
                    Text("No blocked contacts.", color = palette.textMuted, fontSize = 12.sp)
                } else {
                    blockedUsers.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surfaceAltBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(entry.blockedDisplayName, color = palette.textPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onUnblock(entry.blockedUid) }) {
                                Text("Unblock", color = palette.emeraldPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSavePrivacy(showPreviews, showOnline, readReceipts)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.emeraldPrimary),
                modifier = Modifier.testTag("save_privacy_settings_btn")
            ) { Text("Save", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) }
        }
    )
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = palette.textMuted, fontSize = 11.5.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ReportAbuseDialog(
    targetName: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMessagesPalette.current
    val reasons = remember { listOf("Spam or unsolicited messages", "Harassment or abuse", "Impersonation", "Scam / phishing") }
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = palette.alertCrimson)
                Text("Report $targetName", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reasons.forEach { reason ->
                    val active = selectedReason == reason
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.alertCrimson.copy(alpha = 0.14f) else palette.surfaceAltBg)
                            .border(
                                1.dp,
                                if (active) palette.alertCrimson.copy(alpha = 0.55f) else palette.dividerColor,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedReason = reason }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(reason, color = palette.textPrimary, fontSize = 12.5.sp)
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Additional details (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val fullReason = if (notes.isBlank()) selectedReason else "$selectedReason: ${notes.trim()}"
                    onSubmit(fullReason)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.alertCrimson)
            ) { Text("Submit Report", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textMuted) }
        }
    )
}
