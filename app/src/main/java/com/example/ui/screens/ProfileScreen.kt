package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.sync.CloudSyncStatus
import com.example.ui.JarvisViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.ScreenDestination
import com.example.ui.components.NeuralGlassCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

@Composable
fun ProfileScreen(viewModel: JarvisViewModel) {
    val tokens = LocalJarvisTokens.current
    val authState by viewModel.authState.collectAsState()
    val cloudSyncState by viewModel.cloudSyncState.collectAsState()
    val user = authState.user

    var editingName by remember { mutableStateOf(false) }
    var editingFullProfile by remember { mutableStateOf(false) }
    var nameDraft by remember(user?.displayName) { mutableStateOf(user?.displayName.orEmpty()) }
    var ageDraft by remember(user?.age) { mutableStateOf(user?.age?.toString().orEmpty()) }
    var phoneDraft by remember(user?.phoneNumber) { mutableStateOf(user?.phoneNumber.orEmpty()) }
    var dobDraft by remember(user?.dateOfBirth) { mutableStateOf(user?.dateOfBirth.orEmpty()) }
    var genderDraft by remember(user?.gender) { mutableStateOf(user?.gender.orEmpty()) }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }

    LaunchedEffect(user?.id) {
        if (user != null) {
            nameDraft = user.displayName
            ageDraft = user.age?.toString().orEmpty()
            phoneDraft = user.phoneNumber
            dobDraft = user.dateOfBirth
            genderDraft = user.gender
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accentBright,
        unfocusedBorderColor = tokens.glassBorder,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accentBright,
        unfocusedLabelColor = tokens.textMuted
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBg)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("profile_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { viewModel.navigateBack() },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = tokens.accentBright
                    )
                }
                Column {
                    Text(
                        text = "USER INFO • PROFILE",
                        color = tokens.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Personal identity & AM AI account",
                        color = tokens.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        authState.errorMessage?.let { err ->
            Text(
                text = err,
                color = AlertCrimson,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AlertCrimson.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            )
        }

        authState.infoMessage?.let { info ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SentinelEmerald.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SentinelEmerald, modifier = Modifier.size(16.dp))
                Text(text = info, color = SentinelEmerald, fontSize = 12.sp)
            }
        }

        if (user == null) {
            NeuralGlassCard(borderColor = tokens.accent.copy(alpha = 0.45f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(tokens.accent.copy(alpha = 0.16f), CircleShape)
                            .border(1.dp, tokens.accentBright, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Profile",
                            tint = tokens.accentBright,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = "Sign in to AM AI",
                        color = tokens.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sign in with Google or Email to view your display name, email, joined date, and personalize greetings.",
                        color = tokens.textMuted,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = { viewModel.navigateTo(ScreenDestination.AUTH) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = Color(0xFF02050B)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("profile_open_auth_btn")
                    ) {
                        Text("Sign In / Create Account", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            NeuralGlassCard(borderColor = tokens.accent.copy(alpha = 0.45f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (user.avatarUrl.isNotBlank() && user.avatarUrl.startsWith("https://")) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = "${user.displayName} avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, tokens.accentBright, CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .background(tokens.accent.copy(alpha = 0.2f), CircleShape)
                                    .border(1.5.dp, tokens.accentBright, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = user.initials(),
                                    color = tokens.accentBright,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = user.displayName,
                                color = tokens.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("profile_display_name_text")
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(14.dp))
                                Text(
                                    text = user.email.ifBlank { "No email" },
                                    color = tokens.accentBright,
                                    fontSize = 12.sp,
                                    modifier = Modifier.testTag("profile_email_text")
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(13.dp))
                                Text(
                                    text = "Joined ${user.formattedJoinedDate()}",
                                    color = tokens.textMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.testTag("profile_joined_date_text")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { editingName = !editingName },
                            border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("profile_update_name_toggle")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.accentBright)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Update Name", color = tokens.accentBright, fontSize = 12.sp)
                        }

                        Button(
                            onClick = { editingFullProfile = !editingFullProfile },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = Color(0xFF02050B)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Edit Profile", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (editingName) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("Profile Display Name") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_name_edit_field")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { editingName = false }) {
                                Text("Cancel", color = tokens.textMuted)
                            }
                            Button(
                                onClick = {
                                    viewModel.updateUserProfile(displayName = nameDraft)
                                    editingName = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SentinelEmerald,
                                    contentColor = Color(0xFF02050B)
                                ),
                                modifier = Modifier.testTag("profile_save_name_btn")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save Name", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    ProfileInfoRow("Display Name", user.displayName, tokens.textPrimary, tokens.textMuted)
                    ProfileInfoRow("Email", user.email.ifBlank { "Not set" }, tokens.accentBright, tokens.textMuted)
                    ProfileInfoRow("Joined Date", user.formattedJoinedDate(), tokens.textPrimary, tokens.textMuted)
                    ProfileInfoRow(
                        "Account Status",
                        if (user.emailVerified) "Verified (${user.authProviders.joinToString(", ").uppercase()})" else "Pending",
                        SentinelEmerald,
                        tokens.textMuted
                    )
                    user.age?.let { ProfileInfoRow("Age", "$it", tokens.textPrimary, tokens.textMuted) }
                    if (user.phoneNumber.isNotBlank()) ProfileInfoRow("Phone", user.phoneNumber, tokens.textPrimary, tokens.textMuted)
                }
            }

            if (editingFullProfile) {
                NeuralGlassCard(borderColor = tokens.accentBright.copy(alpha = 0.55f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "EDIT PROFILE",
                            color = tokens.accentBright,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            label = { Text("Full Name") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = user.email,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Email (Primary)") },
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = ageDraft,
                            onValueChange = { ageDraft = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("Age") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = phoneDraft,
                            onValueChange = { phoneDraft = it },
                            label = { Text("Phone Number") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = dobDraft,
                            onValueChange = { dobDraft = it },
                            label = { Text("Date of Birth (YYYY-MM-DD)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = genderDraft,
                            onValueChange = { genderDraft = it },
                            label = { Text("Gender") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.updateUserProfile(
                                    displayName = nameDraft,
                                    age = ageDraft.toIntOrNull(),
                                    phoneNumber = phoneDraft,
                                    dateOfBirth = dobDraft,
                                    gender = genderDraft
                                )
                                editingFullProfile = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = Color(0xFF02050B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Save Profile Changes", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            NeuralGlassCard(
                borderColor = tokens.accent.copy(alpha = 0.45f),
                modifier = Modifier.testTag("profile_cloud_sync_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val syncStatusLabel = when (cloudSyncState.status) {
                        CloudSyncStatus.SYNCING -> stringResource(R.string.sync_status_syncing)
                        CloudSyncStatus.SYNCED -> stringResource(R.string.sync_status_synced)
                        CloudSyncStatus.PENDING -> stringResource(R.string.sync_status_pending)
                        CloudSyncStatus.ERROR -> stringResource(R.string.sync_status_error)
                        CloudSyncStatus.IDLE, CloudSyncStatus.SIGNED_OUT -> stringResource(R.string.sync_status_idle)
                    }
                    val syncStatusColor = when (cloudSyncState.status) {
                        CloudSyncStatus.SYNCED -> SentinelEmerald
                        CloudSyncStatus.SYNCING -> tokens.accentBright
                        CloudSyncStatus.PENDING -> QuantumGold
                        CloudSyncStatus.ERROR -> AlertCrimson
                        CloudSyncStatus.IDLE, CloudSyncStatus.SIGNED_OUT -> tokens.textMuted
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = stringResource(R.string.sync_account_card_title),
                                tint = syncStatusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.sync_account_card_title),
                                color = tokens.accentBright,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = syncStatusLabel,
                            color = syncStatusColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    val lastSyncedLabel = remember(cloudSyncState.lastSyncedAtMillis) {
                        cloudSyncState.lastSyncedAtMillis?.let { ts ->
                            SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(ts))
                        } ?: "Pending initial sync"
                    }
                    ProfileInfoRow("Last Cloud Sync", lastSyncedLabel, tokens.textPrimary, tokens.textMuted)
                    ProfileInfoRow(
                        "Synced Records",
                        "T:${cloudSyncState.syncedTaskCount} • N:${cloudSyncState.syncedNoteCount} • M:${cloudSyncState.syncedMemoryCount} • V:${cloudSyncState.syncedMacroCount}",
                        tokens.accentBright,
                        tokens.textMuted
                    )
                    cloudSyncState.errorMessage?.let { syncErr ->
                        Text(text = syncErr, color = AlertCrimson, fontSize = 11.sp)
                    }
                    Text(
                        text = stringResource(R.string.sync_background_schedule_note),
                        color = tokens.textMuted,
                        fontSize = 10.5.sp
                    )
                    OutlinedButton(
                        onClick = { viewModel.syncCloudNow() },
                        enabled = cloudSyncState.status != CloudSyncStatus.SYNCING,
                        border = BorderStroke(1.dp, tokens.accentBright.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("profile_sync_now_btn")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = tokens.accentBright, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sync_now_button),
                            color = tokens.accentBright,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.logoutUser() },
                    border = BorderStroke(1.dp, QuantumGold.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("profile_logout_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = QuantumGold, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Out", color = QuantumGold, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("profile_delete_account_btn")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = AlertCrimson, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete", color = AlertCrimson, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDeleteDialog && user != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = tokens.surfaceBg,
            title = { Text("Delete AM AI Account?", color = AlertCrimson) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This permanently deletes your AM AI profile and active session.",
                        color = tokens.textPrimary,
                        fontSize = 13.sp
                    )
                    if (user.primaryProvider == "email" && user.hasPassword) {
                        OutlinedTextField(
                            value = deletePassword,
                            onValueChange = { deletePassword = it },
                            label = { Text("Current Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteUserAccount(deletePassword)
                        showDeleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("Delete Account", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = tokens.textMuted)
                }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(
    label: String,
    value: String,
    valueColor: Color,
    labelColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = labelColor, fontSize = 12.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}
