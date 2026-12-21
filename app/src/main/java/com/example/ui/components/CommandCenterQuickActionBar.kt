package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.QuickActionType
import com.example.data.preferences.QuickCommandAction
import com.example.ui.ScreenDestination
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AtmosphericVioletGlow
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

private data class QuickActionScreenOption(
    val destination: ScreenDestination,
    val label: String,
    val iconKey: String
)

private val QUICK_ACTION_SCREEN_OPTIONS = listOf(
    QuickActionScreenOption(ScreenDestination.AGENT_CONTROL_CENTER, "Agent Control", "rocket"),
    QuickActionScreenOption(ScreenDestination.CHAT, "AI Chat", "chat"),
    QuickActionScreenOption(ScreenDestination.VOICE_HUD, "Voice HUD", "mic"),
    QuickActionScreenOption(ScreenDestination.MESSAGES, "Messages", "chat"),
    QuickActionScreenOption(ScreenDestination.PRODUCTIVITY, "Tasks & Notes", "tasks"),
    QuickActionScreenOption(ScreenDestination.RESEARCH_STUDIO, "Research", "search"),
    QuickActionScreenOption(ScreenDestination.MEMORY_VAULT, "Memory Vault", "memory"),
    QuickActionScreenOption(ScreenDestination.SECURITY, "Security", "shield"),
    QuickActionScreenOption(ScreenDestination.AUTOMATION_HUB, "Automation", "bolt"),
    QuickActionScreenOption(ScreenDestination.YOUTUBE_MEDIA, "AM Player", "play"),
    QuickActionScreenOption(ScreenDestination.VIDEO_STUDIO, "Video Studio", "movie"),
    QuickActionScreenOption(ScreenDestination.MAPS_EXPLORER, "AM Maps", "map"),
    QuickActionScreenOption(ScreenDestination.SETTINGS, "Settings", "settings")
)

private data class QuickActionProtocolOption(
    val id: String,
    val label: String,
    val description: String,
    val iconKey: String
)

private val JARVIS_PROTOCOL_OPTIONS = listOf(
    QuickActionProtocolOption("GOOD_MORNING", "Good Morning", "Sync live briefing & priorities", "sun"),
    QuickActionProtocolOption("FOCUS", "Focus Mode", "Engage workspace focus lighting scene", "bolt"),
    QuickActionProtocolOption("MUSIC", "Music Mode", "Launch AM Player audio deck", "music"),
    QuickActionProtocolOption("DIAGNOSTICS", "Diagnostics", "Run battery, RAM & network check", "speed"),
    QuickActionProtocolOption("STANDBY", "Standby", "Stop active voice & enter standby", "power")
)

private val CURATED_QUICK_ACTION_PRESETS = listOf(
    QuickCommandAction(
        id = "preset_proto_morning",
        label = "Good Morning",
        type = QuickActionType.PROTOCOL,
        value = "GOOD_MORNING",
        iconKey = "sun"
    ),
    QuickCommandAction(
        id = "preset_proto_focus",
        label = "Focus Mode",
        type = QuickActionType.PROTOCOL,
        value = "FOCUS",
        iconKey = "bolt"
    ),
    QuickCommandAction(
        id = "preset_proto_music",
        label = "Music Mode",
        type = QuickActionType.PROTOCOL,
        value = "MUSIC",
        iconKey = "music"
    ),
    QuickCommandAction(
        id = "preset_proto_diag",
        label = "Run Diagnostics",
        type = QuickActionType.PROTOCOL,
        value = "DIAGNOSTICS",
        iconKey = "speed"
    ),
    QuickCommandAction(
        id = "preset_proto_standby",
        label = "Standby",
        type = QuickActionType.PROTOCOL,
        value = "STANDBY",
        iconKey = "power"
    ),
    QuickCommandAction(
        id = "preset_briefing",
        label = "Daily Briefing",
        type = QuickActionType.PROMPT,
        value = "Give me a concise executive briefing covering my pending tasks, security status, and top priorities for today.",
        iconKey = "spark"
    ),
    QuickCommandAction(
        id = "preset_summarize_tasks",
        label = "Summarize Tasks",
        type = QuickActionType.PROMPT,
        value = "Review my pending tasks and organize them into Top 3 priorities for right now.",
        iconKey = "tasks"
    ),
    QuickCommandAction(
        id = "preset_messages",
        label = "Open Messages",
        type = QuickActionType.NAVIGATE,
        value = ScreenDestination.MESSAGES.name,
        iconKey = "chat"
    ),
    QuickCommandAction(
        id = "preset_new_brainstorm",
        label = "Brainstorm",
        type = QuickActionType.PROMPT,
        value = "Help me brainstorm 5 creative solutions and action steps for my next project goal.",
        iconKey = "spark"
    ),
    QuickCommandAction(
        id = "preset_video_studio",
        label = "Generate Video",
        type = QuickActionType.NAVIGATE,
        value = ScreenDestination.VIDEO_STUDIO.name,
        iconKey = "movie"
    )
)

private fun quickActionIconForKey(iconKey: String, type: QuickActionType): ImageVector =
    when (iconKey.lowercase()) {
        "sun" -> Icons.Default.WbSunny
        "music" -> Icons.Default.MusicNote
        "speed" -> Icons.Default.Speed
        "power" -> Icons.Default.PowerSettingsNew
        "rocket" -> Icons.Default.RocketLaunch
        "spark" -> Icons.Default.AutoAwesome
        "mic" -> Icons.Default.Mic
        "shield" -> Icons.Default.Security
        "search" -> Icons.Default.Search
        "chat" -> Icons.AutoMirrored.Filled.Chat
        "tasks" -> Icons.Default.TaskAlt
        "memory" -> Icons.Default.Memory
        "play" -> Icons.Default.PlayArrow
        "movie" -> Icons.Default.Movie
        "settings" -> Icons.Default.Settings
        "map" -> Icons.Default.LocationOn
        "compass" -> Icons.Default.Public
        else -> when (type) {
            QuickActionType.NAVIGATE -> Icons.Default.Public
            QuickActionType.PROTOCOL -> Icons.Default.RocketLaunch
            QuickActionType.PROMPT -> Icons.Default.Bolt
        }
    }

@Composable
private fun quickActionTint(action: QuickCommandAction): Color {
    val tokens = LocalJarvisTokens.current
    return when (action.iconKey.lowercase()) {
        "sun" -> QuantumGold
        "music" -> AtmosphericVioletGlow
        "speed" -> SentinelEmerald
        "power" -> AlertCrimson
        "rocket" -> QuantumGold
        "spark" -> QuantumGold
        "mic" -> SentinelEmerald
        "shield" -> AlertCrimson
        "memory" -> AtmosphericVioletGlow
        "tasks" -> SentinelEmerald
        "map" -> tokens.onlineGreen
        else -> when (action.type) {
            QuickActionType.NAVIGATE -> tokens.accentBright
            QuickActionType.PROTOCOL -> QuantumGold
            QuickActionType.PROMPT -> tokens.accent
        }
    }
}

@Composable
fun CommandCenterQuickActionBar(
    actions: List<QuickCommandAction>,
    onExecuteAction: (QuickCommandAction) -> Unit,
    onSaveActions: (List<QuickCommandAction>) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    var showCustomizer by remember { mutableStateOf(false) }
    var openInAddMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.glassBg.copy(alpha = 0.78f))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("command_center_quick_actions_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = tokens.accentBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "PROTOCOLS & COMMANDS",
                    color = tokens.accentBright,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${actions.size}",
                        color = tokens.accentBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.accent.copy(alpha = 0.12f))
                    .border(1.dp, tokens.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable {
                        openInAddMode = false
                        showCustomizer = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("quick_action_customize_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = "Customize quick commands",
                    tint = tokens.accentBright,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Customize",
                    color = tokens.accentBright,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        if (actions.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.surfaceBg.copy(alpha = 0.7f))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        openInAddMode = true
                        showCustomizer = true
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("quick_action_empty_add_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add quick command",
                    tint = tokens.accentBright,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "No quick commands pinned — Tap to add",
                    color = tokens.textMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions.forEach { action ->
                    val tint = quickActionTint(action)
                    val icon = quickActionIconForKey(action.iconKey, action.type)
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tint.copy(alpha = 0.11f))
                            .border(1.dp, tint.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                            .clickable { onExecuteAction(action) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("quick_action_chip_${action.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = action.label,
                            tint = tint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = action.label,
                            color = tokens.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (action.type == QuickActionType.PROTOCOL) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(tint.copy(alpha = 0.2f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "PROTO",
                                    color = tint,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceBg.copy(alpha = 0.75f))
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            openInAddMode = true
                            showCustomizer = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("quick_action_add_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add quick command",
                        tint = tokens.accentBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Add",
                        color = tokens.accentBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showCustomizer) {
        QuickActionsCustomizerDialog(
            actions = actions,
            startWithFocusedForm = openInAddMode,
            onSaveActions = onSaveActions,
            onResetDefaults = onResetDefaults,
            onDismiss = { showCustomizer = false }
        )
    }
}

@Composable
fun QuickActionsCustomizerDialog(
    actions: List<QuickCommandAction>,
    startWithFocusedForm: Boolean = false,
    onSaveActions: (List<QuickCommandAction>) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var draftActions by remember(actions) { mutableStateOf(actions) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var labelInput by remember { mutableStateOf("") }
    var typeInput by remember { mutableStateOf(QuickActionType.PROMPT) }
    var valueInput by remember { mutableStateOf("") }
    var iconKeyInput by remember { mutableStateOf("bolt") }

    fun resetForm() {
        editingId = null
        labelInput = ""
        typeInput = QuickActionType.PROMPT
        valueInput = ""
        iconKeyInput = "bolt"
    }

    fun startEdit(item: QuickCommandAction) {
        editingId = item.id
        labelInput = item.label
        typeInput = item.type
        valueInput = item.value
        iconKeyInput = item.iconKey
    }

    fun commitFormItem() {
        val cleanLabel = labelInput.trim().take(48)
        val cleanValue = valueInput.trim()
        if (cleanLabel.isBlank() || cleanValue.isBlank()) return

        val resolvedIcon = iconKeyInput.ifBlank {
            when (typeInput) {
                QuickActionType.NAVIGATE -> "compass"
                QuickActionType.PROTOCOL -> "rocket"
                QuickActionType.PROMPT -> "bolt"
            }
        }

        val updatedList = if (editingId != null) {
            draftActions.map { existing ->
                if (existing.id == editingId) {
                    existing.copy(
                        label = cleanLabel,
                        type = typeInput,
                        value = cleanValue,
                        iconKey = resolvedIcon
                    )
                } else {
                    existing
                }
            }
        } else {
            draftActions + QuickCommandAction(
                id = "qa_${System.currentTimeMillis()}_${(100..999).random()}",
                label = cleanLabel,
                type = typeInput,
                value = cleanValue,
                iconKey = resolvedIcon
            )
        }
        draftActions = updatedList
        onSaveActions(updatedList)
        resetForm()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 540.dp)
                .testTag("quick_actions_customizer_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = tokens.surfaceBg,
            border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CUSTOMIZE QUICK COMMANDS",
                            color = tokens.accentBright,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (startWithFocusedForm) {
                                "Add a JARVIS protocol, prompt, or screen shortcut"
                            } else {
                                "Reorder, edit, or pin instant JARVIS protocols & commands"
                            },
                            color = tokens.textMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close customizer",
                            tint = tokens.textMuted
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Curated presets row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "POPULAR PRESETS",
                            color = tokens.textMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CURATED_QUICK_ACTION_PRESETS.forEach { preset ->
                                val alreadyPinned = draftActions.any {
                                    it.label.equals(preset.label, ignoreCase = true) && it.type == preset.type
                                }
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (alreadyPinned) tokens.accent.copy(alpha = 0.16f)
                                            else tokens.glassBg
                                        )
                                        .border(
                                            1.dp,
                                            if (alreadyPinned) tokens.accentBright.copy(alpha = 0.55f) else tokens.glassBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable(enabled = !alreadyPinned) {
                                            val created = preset.copy(
                                                id = "qa_${System.currentTimeMillis()}_${(100..999).random()}"
                                            )
                                            val next = draftActions + created
                                            draftActions = next
                                            onSaveActions(next)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("quick_action_preset_${preset.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (alreadyPinned) Icons.Default.TaskAlt else Icons.Default.Add,
                                        contentDescription = if (alreadyPinned) "Added" else "Add ${preset.label}",
                                        tint = if (alreadyPinned) SentinelEmerald else tokens.accentBright,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = preset.label,
                                        color = tokens.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                HorizontalDivider(color = tokens.glassBorder)

                // Add / Edit form
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (editingId != null) "EDIT QUICK COMMAND" else "NEW QUICK COMMAND",
                        color = tokens.accentBright,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Button Label") },
                        placeholder = { Text("e.g., Morning Standup") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accentBright,
                            unfocusedBorderColor = tokens.glassBorder,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary,
                            focusedLabelColor = tokens.accentBright,
                            unfocusedLabelColor = tokens.textMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_action_label_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickActionType.entries.forEach { candidateType ->
                            val selected = typeInput == candidateType
                            val tag = when (candidateType) {
                                QuickActionType.PROMPT -> "quick_action_type_prompt"
                                QuickActionType.NAVIGATE -> "quick_action_type_navigate"
                                QuickActionType.PROTOCOL -> "quick_action_type_protocol"
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) tokens.accent.copy(alpha = 0.2f) else tokens.glassBg
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) tokens.accentBright else tokens.glassBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        typeInput = candidateType
                                        when (candidateType) {
                                            QuickActionType.NAVIGATE -> {
                                                if (QUICK_ACTION_SCREEN_OPTIONS.none { it.destination.name == valueInput }) {
                                                    valueInput = ScreenDestination.CHAT.name
                                                    iconKeyInput = "chat"
                                                }
                                            }
                                            QuickActionType.PROTOCOL -> {
                                                val match = JARVIS_PROTOCOL_OPTIONS.find {
                                                    it.id.equals(valueInput, ignoreCase = true)
                                                }
                                                if (match == null) {
                                                    val first = JARVIS_PROTOCOL_OPTIONS.first()
                                                    valueInput = first.id
                                                    iconKeyInput = first.iconKey
                                                    if (labelInput.isBlank()) {
                                                        labelInput = first.label
                                                    }
                                                }
                                            }
                                            QuickActionType.PROMPT -> {
                                                if (QUICK_ACTION_SCREEN_OPTIONS.any { it.destination.name == valueInput } ||
                                                    JARVIS_PROTOCOL_OPTIONS.any { it.id.equals(valueInput, ignoreCase = true) }
                                                ) {
                                                    valueInput = ""
                                                    iconKeyInput = "bolt"
                                                }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp)
                                    .testTag(tag),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = candidateType.label,
                                    color = if (selected) tokens.accentBright else tokens.textMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    when (typeInput) {
                        QuickActionType.PROMPT -> {
                            OutlinedTextField(
                                value = valueInput,
                                onValueChange = { valueInput = it },
                                label = { Text("JARVIS Command / Prompt") },
                                placeholder = { Text("e.g., Summarize my unread tasks and schedule focus blocks") },
                                minLines = 2,
                                maxLines = 3,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = tokens.accentBright,
                                    unfocusedBorderColor = tokens.glassBorder,
                                    focusedTextColor = tokens.textPrimary,
                                    unfocusedTextColor = tokens.textPrimary,
                                    focusedLabelColor = tokens.accentBright,
                                    unfocusedLabelColor = tokens.textMuted
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_action_value_input")
                            )
                        }
                        QuickActionType.PROTOCOL -> {
                            val selectedProto = JARVIS_PROTOCOL_OPTIONS.find {
                                it.id.equals(valueInput, ignoreCase = true)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Select JARVIS Protocol",
                                    color = tokens.textMuted,
                                    fontSize = 11.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    JARVIS_PROTOCOL_OPTIONS.forEach { proto ->
                                        val selected = valueInput.equals(proto.id, ignoreCase = true)
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (selected) QuantumGold.copy(alpha = 0.2f) else tokens.glassBg
                                                )
                                                .border(
                                                    1.dp,
                                                    if (selected) QuantumGold else tokens.glassBorder,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable {
                                                    val previousDefaultLabels = JARVIS_PROTOCOL_OPTIONS.map { it.label }.toSet()
                                                    valueInput = proto.id
                                                    iconKeyInput = proto.iconKey
                                                    if (labelInput.isBlank() || labelInput in previousDefaultLabels) {
                                                        labelInput = proto.label
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                                .testTag("quick_action_protocol_chip_${proto.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = proto.label,
                                                color = if (selected) QuantumGold else tokens.textPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (selectedProto != null) {
                                    Text(
                                        text = selectedProto.description,
                                        color = tokens.textMuted,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                        QuickActionType.NAVIGATE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Select Target Screen",
                                    color = tokens.textMuted,
                                    fontSize = 11.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    QUICK_ACTION_SCREEN_OPTIONS.forEach { option ->
                                        val selected = valueInput.equals(option.destination.name, ignoreCase = true)
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.glassBg
                                                )
                                                .border(
                                                    1.dp,
                                                    if (selected) tokens.accentBright else tokens.glassBorder,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable {
                                                    valueInput = option.destination.name
                                                    iconKeyInput = option.iconKey
                                                    if (labelInput.isBlank()) {
                                                        labelInput = option.label
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                                .testTag("quick_action_screen_chip_${option.destination.name}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = option.label,
                                                color = if (selected) tokens.accentBright else tokens.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { commitFormItem() },
                            enabled = labelInput.isNotBlank() && valueInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.accent,
                                contentColor = tokens.screenBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("quick_action_save_btn")
                        ) {
                            Icon(
                                imageVector = if (editingId != null) Icons.Default.Edit else Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (editingId != null) "Update Command" else "Add Command",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        if (editingId != null) {
                            OutlinedButton(
                                onClick = { resetForm() },
                                border = BorderStroke(1.dp, tokens.glassBorder),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Cancel", color = tokens.textMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = tokens.glassBorder)

                // Current pinned actions list
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "PINNED IN COMMAND CENTER (${draftActions.size})",
                        color = tokens.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                    if (draftActions.isEmpty()) {
                        Text(
                            text = "No quick commands configured yet.",
                            color = tokens.textMuted,
                            fontSize = 12.sp
                        )
                    } else {
                        draftActions.forEachIndexed { idx, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.glassBg)
                                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("quick_action_manage_row_${item.id}"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.label,
                                            color = tokens.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.type.label} • ${item.value}",
                                            color = tokens.textMuted,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val mutable = draftActions.toMutableList()
                                                val moved = mutable.removeAt(idx)
                                                mutable.add(idx - 1, moved)
                                                draftActions = mutable
                                                onSaveActions(mutable)
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("quick_action_move_up_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Move ${item.label} up",
                                            tint = if (idx > 0) tokens.accentBright else tokens.textMuted.copy(alpha = 0.35f)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < draftActions.lastIndex) {
                                                val mutable = draftActions.toMutableList()
                                                val moved = mutable.removeAt(idx)
                                                mutable.add(idx + 1, moved)
                                                draftActions = mutable
                                                onSaveActions(mutable)
                                            }
                                        },
                                        enabled = idx < draftActions.lastIndex,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("quick_action_move_down_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Move ${item.label} down",
                                            tint = if (idx < draftActions.lastIndex) tokens.accentBright else tokens.textMuted.copy(alpha = 0.35f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { startEdit(item) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("quick_action_edit_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit ${item.label}",
                                            tint = tokens.accentBright
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val next = draftActions.filterNot { it.id == item.id }
                                            draftActions = next
                                            onSaveActions(next)
                                            if (editingId == item.id) resetForm()
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("quick_action_delete_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete ${item.label}",
                                            tint = AlertCrimson
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }

                HorizontalDivider(color = tokens.glassBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onResetDefaults()
                            resetForm()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("quick_action_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = QuantumGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Defaults", color = QuantumGold)
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("quick_action_done_btn")
                    ) {
                        Text("Done", color = tokens.accentBright, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
