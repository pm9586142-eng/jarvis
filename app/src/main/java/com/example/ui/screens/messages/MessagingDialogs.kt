package com.example.ui.screens.messages

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.messaging.BlockedUserEntry
import com.example.messaging.MessagingConversation
import com.example.messaging.ParticipantSummary
import com.example.messaging.PhoneLookupResult
import com.example.messaging.PhoneNumberUtils
import com.example.messaging.PhoneVerificationStep
import com.example.messaging.PrivateMessagingConfig
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun CountryDialSelector(
    selectedDial: String,
    onSelectDial: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    var expanded by remember { mutableStateOf(false) }
    val selectedItem = remember(selectedDial) {
        PhoneNumberUtils.COUNTRY_DIAL_CODES.firstOrNull { it.dial == selectedDial }
            ?: PhoneNumberUtils.COUNTRY_DIAL_CODES.first()
    }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .defaultMinSize(minHeight = 52.dp)
                .testTag("country_dial_selector"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = "${selectedItem.badge} ${selectedItem.dial}",
                color = tokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            PhoneNumberUtils.COUNTRY_DIAL_CODES.forEach { country ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${country.badge}  ${country.name} (${country.dial})",
                            fontSize = 13.sp
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectDial(country.dial)
                    }
                )
            }
        }
    }
}

@Composable
fun PhoneVerificationCard(
    phoneVerified: Boolean,
    verifiedPhoneE164: String,
    otpStep: PhoneVerificationStep,
    otpPhoneE164: String,
    otpError: String?,
    onSendOtp: (Activity, String, String) -> Unit,
    onVerifyCode: (String, String) -> Unit,
    onResetOtp: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    var dialCode by remember { mutableStateOf("+91") }
    var phoneInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    if (phoneVerified && verifiedPhoneE164.isNotBlank()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SentinelEmerald.copy(alpha = 0.12f))
                .border(1.dp, SentinelEmerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("phone_verified_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Verified mobile number",
                tint = SentinelEmerald,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VERIFIED MOBILE LINKED",
                    color = SentinelEmerald,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = verifiedPhoneE164,
                    color = tokens.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.surfaceBg.copy(alpha = 0.92f))
            .border(1.dp, AtmosphericVioletGlow.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("phone_verification_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PhoneAndroid,
                contentDescription = null,
                tint = tokens.accentBright,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.messages_phone_verify_title),
                    color = tokens.accentBright,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.messages_phone_verify_subtitle),
                    color = tokens.textMuted,
                    fontSize = 11.sp
                )
            }
        }

        if (otpStep == PhoneVerificationStep.IDLE || otpStep == PhoneVerificationStep.SENDING_CODE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountryDialSelector(
                    selectedDial = dialCode,
                    onSelectDial = { dialCode = it }
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Mobile number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("otp_phone_input")
                )
            }
            Button(
                onClick = {
                    val act = context.findHostActivity() ?: return@Button
                    onSendOtp(act, dialCode, phoneInput)
                },
                enabled = otpStep != PhoneVerificationStep.SENDING_CODE && phoneInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("send_otp_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (otpStep == PhoneVerificationStep.SENDING_CODE) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Send OTP Verification Code", fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(
                text = "Enter 6-digit OTP sent to $otpPhoneE164",
                color = tokens.textPrimary,
                fontSize = 11.5.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = otpCode,
                    onValueChange = { if (it.length <= 6) otpCode = it.filter(Char::isDigit) },
                    label = { Text("6-digit OTP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("otp_code_input")
                )
                Button(
                    onClick = { onVerifyCode(otpCode, dialCode) },
                    enabled = otpStep != PhoneVerificationStep.VERIFYING && otpCode.length == 6,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("verify_otp_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (otpStep == PhoneVerificationStep.VERIFYING) "..." else "Verify")
                }
            }
            TextButton(onClick = onResetOtp) {
                Text("Change Number", color = tokens.textMuted, fontSize = 11.sp)
            }
        }

        if (!otpError.isNullOrBlank()) {
            Text(
                text = otpError,
                color = AlertCrimson,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun NewChatLookupDialog(
    initialPhone: String,
    isLoading: Boolean,
    lookupResult: PhoneLookupResult?,
    lookupError: String?,
    onSearchPhone: (String, String) -> Unit,
    onStartChat: (PhoneLookupResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalJarvisTokens.current
    var dialCode by remember { mutableStateOf("+91") }
    var phoneInput by remember(initialPhone) { mutableStateOf(initialPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = tokens.accentBright)
                Text("Start Chat by Mobile Number", color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Search any verified mobile number to start an internet conversation inside AM AI Messages.",
                    color = tokens.textMuted,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CountryDialSelector(selectedDial = dialCode, onSelectDial = { dialCode = it })
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Mobile number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_chat_phone_input")
                    )
                }
                Button(
                    onClick = { onSearchPhone(phoneInput, dialCode) },
                    enabled = !isLoading && phoneInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("new_chat_search_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isLoading) "Searching..." else "Find AM AI User")
                }

                if (!lookupError.isNullOrBlank()) {
                    Text(text = lookupError, color = AlertCrimson, fontSize = 12.sp)
                }

                lookupResult?.let { res ->
                    if (res.registered) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SentinelEmerald.copy(alpha = 0.14f))
                                .border(1.dp, SentinelEmerald.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                                .testTag("lookup_registered_card"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = res.displayName.take(2).uppercase(),
                                    color = tokens.accentBright,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.displayName, color = tokens.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                Text(
                                    "Registered AM AI user ••••${res.phoneLast4}",
                                    color = SentinelEmerald,
                                    fontSize = 11.sp
                                )
                            }
                            Button(
                                onClick = { onStartChat(res) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("lookup_open_chat_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Chat")
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.glassBg)
                                .border(1.dp, AlertCrimson.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                                .testTag("lookup_unregistered_card"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.messages_unregistered_notice),
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                            Text(
                                text = "AM AI never sends automatic SMS messages. You can share an invitation manually if you'd like.",
                                color = tokens.textMuted,
                                fontSize = 11.sp
                            )
                            OutlinedButton(
                                onClick = {
                                    val shareText = "Join me on AM AI Messages so we can chat & call securely inside the AM AI app! (${res.phoneE164})"
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Invite to AM AI Messages"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("lookup_share_invite_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.messages_invite_action))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = tokens.accentBright)
            }
        }
    )
}

@Composable
fun CreateGroupDialog(
    onLookupPhone: suspend (String, String) -> Result<PhoneLookupResult>,
    onCreateGroup: (String, List<Pair<String, ParticipantSummary>>, Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var groupTitle by remember { mutableStateOf("") }
    var groupPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var dialCode by remember { mutableStateOf("+91") }
    var phoneInput by remember { mutableStateOf("") }
    var searchFeedback by remember { mutableStateOf<String?>(null) }
    var pendingMembers = remember { mutableStateListOf<Pair<String, ParticipantSummary>>() }
    var isSearching by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) groupPhotoUri = uri
    }

    // Launched search trigger
    var triggerSearchNonce by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(triggerSearchNonce) {
        if (triggerSearchNonce <= 0) return@LaunchedEffect
        isSearching = true
        searchFeedback = null
        onLookupPhone(phoneInput, dialCode).fold(
            onSuccess = { res ->
                if (!res.registered || res.uid.isBlank()) {
                    searchFeedback = "This number is not registered with AM AI."
                } else if (pendingMembers.any { it.first == res.uid }) {
                    searchFeedback = "${res.displayName} is already added."
                } else {
                    pendingMembers.add(
                        res.uid to ParticipantSummary(res.displayName, res.avatarUrl, res.phoneLast4)
                    )
                    phoneInput = ""
                    searchFeedback = "Added ${res.displayName}"
                }
            },
            onFailure = { err ->
                searchFeedback = err.message ?: "Lookup failed."
            }
        )
        isSearching = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.GroupAdd, contentDescription = null, tint = AtmosphericVioletGlow)
                Text("Create AM AI Group", color = tokens.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (groupPhotoUri != null) "Group photo selected ✓" else "Choose group photo (optional)")
                }

                HorizontalDivider(color = tokens.glassBorder)
                Text("Add Members by Verified Mobile Number", color = tokens.accentBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CountryDialSelector(selectedDial = dialCode, onSelectDial = { dialCode = it })
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { triggerSearchNonce++ },
                    enabled = !isSearching && phoneInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp)
                ) {
                    Text(if (isSearching) "Looking up..." else "+ Add Member")
                }

                if (!searchFeedback.isNullOrBlank()) {
                    Text(
                        text = searchFeedback!!,
                        color = if (searchFeedback!!.startsWith("Added")) SentinelEmerald else AlertCrimson,
                        fontSize = 11.sp
                    )
                }

                pendingMembers.forEach { (uid, summary) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.glassBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(summary.displayName, color = tokens.textPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { pendingMembers.removeAll { it.first == uid } },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove member", tint = AlertCrimson, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreateGroup(groupTitle, pendingMembers.toList(), groupPhotoUri) },
                enabled = groupTitle.trim().length >= 2 && pendingMembers.isNotEmpty(),
                modifier = Modifier.testTag("confirm_create_group_btn")
            ) {
                Text("Create Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = tokens.textMuted)
            }
        }
    )
}

@Composable
fun GroupInfoDialog(
    conversation: MessagingConversation,
    myUid: String,
    onAddMemberByPhone: (String, String, (String?) -> Unit) -> Unit,
    onPromoteAdmin: (String) -> Unit,
    onRemoveMember: (String) -> Unit,
    onUpdateTitle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val isAdmin = myUid in conversation.adminUids
    var editableTitle by remember(conversation.id) { mutableStateOf(conversation.title) }
    var dialCode by remember { mutableStateOf("+91") }
    var addPhone by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        title = {
            Text(conversation.title.ifBlank { "Group Info" }, color = tokens.accentBright, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = editableTitle,
                            onValueChange = { editableTitle = it },
                            label = { Text("Group Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onUpdateTitle(editableTitle) },
                            enabled = editableTitle.trim().length >= 2
                        ) {
                            Text("Save")
                        }
                    }
                    HorizontalDivider(color = tokens.glassBorder)
                    Text("Add Member", color = tokens.accentBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CountryDialSelector(selectedDial = dialCode, onSelectDial = { dialCode = it })
                        OutlinedTextField(
                            value = addPhone,
                            onValueChange = { addPhone = it },
                            label = { Text("Phone number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onAddMemberByPhone(addPhone, dialCode) { err ->
                                feedback = err ?: "Member added."
                                if (err == null) addPhone = ""
                            }
                        },
                        enabled = addPhone.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add to Group") }

                    feedback?.let {
                        Text(it, color = if (it == "Member added.") SentinelEmerald else AlertCrimson, fontSize = 11.sp)
                    }
                }

                HorizontalDivider(color = tokens.glassBorder)
                Text(
                    text = "Members (${conversation.participantUids.size})",
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )

                conversation.participantUids.forEach { uid ->
                    val name = conversation.participantProfiles[uid]?.displayName ?: "AM AI User"
                    val memberIsAdmin = uid in conversation.adminUids
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.glassBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uid == myUid) "$name (You)" else name,
                                color = tokens.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (memberIsAdmin) {
                                Text("ADMIN", color = SentinelEmerald, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                        if (isAdmin && uid != myUid) {
                            if (!memberIsAdmin) {
                                TextButton(onClick = { onPromoteAdmin(uid) }) {
                                    Text("Make Admin", fontSize = 11.sp, color = tokens.accentBright)
                                }
                            }
                            TextButton(onClick = { onRemoveMember(uid) }) {
                                Text("Remove", fontSize = 11.sp, color = AlertCrimson)
                            }
                        }
                    }
                }

                if (conversation.participantUids.size > 1) {
                    OutlinedButton(
                        onClick = {
                            onRemoveMember(myUid)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Leave Group", color = AlertCrimson)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = tokens.accentBright) }
        }
    )
}

@Composable
fun MessagesPrivacyDialog(
    config: PrivateMessagingConfig?,
    blockedUsers: List<BlockedUserEntry>,
    onSavePrivacy: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var showPreviews by remember(config) { mutableStateOf(config?.showPreviews ?: true) }
    var showOnline by remember(config) { mutableStateOf(config?.showOnlineStatus ?: true) }
    var readReceipts by remember(config) { mutableStateOf(config?.sendReadReceipts ?: true) }
    var groupInvites by remember(config) { mutableStateOf(config?.allowGroupInvites ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = tokens.accentBright)
                Text(stringResource(R.string.messages_privacy_settings), color = tokens.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                PrivacyToggleRow(
                    title = "Allow Group Invites",
                    subtitle = "Let AM AI contacts add you to groups",
                    checked = groupInvites,
                    onCheckedChange = { groupInvites = it }
                )

                HorizontalDivider(color = tokens.glassBorder)
                Text(
                    text = "Blocked Users (${blockedUsers.size})",
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (blockedUsers.isEmpty()) {
                    Text("No blocked contacts.", color = tokens.textMuted, fontSize = 11.5.sp)
                } else {
                    blockedUsers.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.glassBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(entry.blockedDisplayName, color = tokens.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onUnblock(entry.blockedUid) }) {
                                Text("Unblock", color = tokens.accentBright, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSavePrivacy(showPreviews, showOnline, readReceipts, groupInvites)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_privacy_settings_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = tokens.textMuted) }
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
    val tokens = LocalJarvisTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = tokens.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = tokens.textMuted, fontSize = 11.sp)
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
    val tokens = LocalJarvisTokens.current
    val reasons = remember { listOf("Spam or unsolicited messages", "Harassment or abuse", "Impersonation", "Scam / phishing") }
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceBg,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = AlertCrimson)
                Text("Report $targetName", color = tokens.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                            .background(if (active) AlertCrimson.copy(alpha = 0.18f) else tokens.glassBg)
                            .border(
                                1.dp,
                                if (active) AlertCrimson.copy(alpha = 0.65f) else tokens.glassBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedReason = reason }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(reason, color = tokens.textPrimary, fontSize = 12.sp)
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
                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
            ) { Text("Submit Report") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = tokens.textMuted) }
        }
    )
}
