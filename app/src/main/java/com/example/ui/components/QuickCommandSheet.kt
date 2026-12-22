package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.CoreVisualMode
import com.example.data.preferences.HudThemePreset
import com.example.ui.ScreenDestination
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens

data class QuickCommandEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val keywords: String,
    val icon: ImageVector,
    val accentColor: Color? = null,
    val onRun: () -> Unit
)

/**
 * Floating Quick Command Sheet for the AM AI home dashboard — Android counterpart to Cmd+K.
 * Provides instant keyboard-filtered access to subsystems, holographic themes, voice, core mode,
 * focus timer, and Autonomous Agent actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCommandSheet(
    currentPreset: HudThemePreset,
    recentCommands: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onNavigate: (ScreenDestination) -> Unit,
    onSelectTheme: (HudThemePreset) -> Unit,
    onSelectCoreMode: (CoreVisualMode) -> Unit,
    onActivateVoice: () -> Unit,
    onStartFocusTimer: () -> Unit,
    onSaveIdea: () -> Unit,
    onRunInAgent: (String) -> Unit = {},
    onAskAiChat: (String) -> Unit = {}
) {
    val tokens = LocalJarvisTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val actions = remember(currentPreset, tokens.accentBright) {
        buildList {
            add(
                QuickCommandEntry(
                    id = "nav_agent",
                    title = "Open Autonomous Agent",
                    subtitle = "Run tasks, inspect screen & on-device OCR",
                    category = "AGENT",
                    keywords = "agent autonomous ocr scan screen control",
                    icon = Icons.Default.SmartToy,
                    onRun = { onNavigate(ScreenDestination.AGENT_CONTROL_CENTER) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_chat",
                    title = "Open AI Chat",
                    subtitle = "Start a conversation with AM AI",
                    category = "NAVIGATE",
                    keywords = "chat message prompt ask",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    onRun = { onNavigate(ScreenDestination.CHAT) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_voice",
                    title = "Open Voice HUD",
                    subtitle = "Full-screen voice assistant console",
                    category = "NAVIGATE",
                    keywords = "voice hud mic talk speak",
                    icon = Icons.Default.Mic,
                    onRun = { onNavigate(ScreenDestination.VOICE_HUD) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_messages",
                    title = "Open AM AI Messages",
                    subtitle = "Private 1:1 chats & calls",
                    category = "NAVIGATE",
                    keywords = "messages inbox chat call",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    onRun = { onNavigate(ScreenDestination.MESSAGES) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_player",
                    title = "Open AM Player",
                    subtitle = "YouTube & media playback",
                    category = "NAVIGATE",
                    keywords = "youtube media player music video",
                    icon = Icons.Default.PlayArrow,
                    onRun = { onNavigate(ScreenDestination.YOUTUBE_MEDIA) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_browser",
                    title = "Open Automation & Browser",
                    subtitle = "Safe web launcher & voice macros",
                    category = "NAVIGATE",
                    keywords = "browser web automation macro",
                    icon = Icons.Default.Public,
                    onRun = { onNavigate(ScreenDestination.AUTOMATION_HUB) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_memory",
                    title = "Open Memory Vault",
                    subtitle = "Browse stored context & directives",
                    category = "NAVIGATE",
                    keywords = "memory vault notes context",
                    icon = Icons.Default.Memory,
                    onRun = { onNavigate(ScreenDestination.MEMORY_VAULT) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_tasks",
                    title = "Open Tasks & Notes",
                    subtitle = "Manage missions & reminders",
                    category = "NAVIGATE",
                    keywords = "tasks notes todo reminders productivity",
                    icon = Icons.Default.TaskAlt,
                    onRun = { onNavigate(ScreenDestination.PRODUCTIVITY) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_telemetry",
                    title = "Open System Telemetry",
                    subtitle = "Diagnostics, hardware & CLI",
                    category = "NAVIGATE",
                    keywords = "telemetry diagnostics stats cli",
                    icon = Icons.Default.Speed,
                    onRun = { onNavigate(ScreenDestination.SYSTEM_TELEMETRY) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_security",
                    title = "Open Security Center",
                    subtitle = "Audit logs & safety status",
                    category = "NAVIGATE",
                    keywords = "security audit logs safety defcon",
                    icon = Icons.Default.Security,
                    onRun = { onNavigate(ScreenDestination.SECURITY) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "nav_settings",
                    title = "Open Settings",
                    subtitle = "Models, voice, sync & theme options",
                    category = "NAVIGATE",
                    keywords = "settings preferences config",
                    icon = Icons.Default.Settings,
                    onRun = { onNavigate(ScreenDestination.SETTINGS) }
                )
            )
            HudThemePreset.entries.forEach { preset ->
                add(
                    QuickCommandEntry(
                        id = "theme_${preset.id}",
                        title = "Theme: ${preset.label}",
                        subtitle = if (preset == currentPreset) "Active holographic scheme" else "Switch HUD palette instantly",
                        category = "THEME",
                        keywords = "theme color palette hologram ${preset.label} ${preset.id}",
                        icon = Icons.Default.Palette,
                        accentColor = preset.primaryColor,
                        onRun = { onSelectTheme(preset) }
                    )
                )
            }
            add(
                QuickCommandEntry(
                    id = "core_voice",
                    title = "Activate Voice Now",
                    subtitle = "Start listening for a command",
                    category = "CORE",
                    keywords = "listen mic speak voice activate",
                    icon = Icons.Default.Mic,
                    onRun = onActivateVoice
                )
            )
            add(
                QuickCommandEntry(
                    id = "core_ocr",
                    title = "Scan Screen with Agent OCR",
                    subtitle = "Open Agent Control Center for on-device OCR",
                    category = "CORE",
                    keywords = "ocr scan screen read vision mlkit",
                    icon = Icons.Default.DocumentScanner,
                    onRun = { onNavigate(ScreenDestination.AGENT_CONTROL_CENTER) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "core_hologram_3d",
                    title = "Core Visual: 3D Hologram",
                    subtitle = "Switch home centerpiece to 3D sphere",
                    category = "CORE",
                    keywords = "core hologram 3d sphere",
                    icon = Icons.Default.AutoAwesome,
                    onRun = { onSelectCoreMode(CoreVisualMode.HOLOGRAM_3D) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "core_arc_reactor",
                    title = "Core Visual: Arc Reactor",
                    subtitle = "Switch home centerpiece to 12-sector reactor",
                    category = "CORE",
                    keywords = "core arc reactor 2d",
                    icon = Icons.Default.AutoAwesome,
                    onRun = { onSelectCoreMode(CoreVisualMode.ARC_REACTOR) }
                )
            )
            add(
                QuickCommandEntry(
                    id = "core_focus",
                    title = "Start 10-Minute Focus Timer",
                    subtitle = "Begin focused countdown on dashboard",
                    category = "CORE",
                    keywords = "focus timer pomodoro 10m",
                    icon = Icons.Default.Timer,
                    onRun = onStartFocusTimer
                )
            )
            add(
                QuickCommandEntry(
                    id = "core_save_idea",
                    title = "Quick Save Idea",
                    subtitle = "Capture a note into Tasks & Memory",
                    category = "CORE",
                    keywords = "save idea note capture task",
                    icon = Icons.Default.AutoAwesome,
                    onRun = onSaveIdea
                )
            )
        }
    }

    val filtered = remember(actions, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) actions
        else actions.filter {
            "${it.title} ${it.subtitle} ${it.category} ${it.keywords}".lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceBg,
        contentColor = tokens.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.62f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .testTag("quick_command_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Commands",
                    color = tokens.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("quick_command_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close quick commands",
                        tint = tokens.textMuted
                    )
                }
            }

            val trimmedQuery = query.trim()

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search or type a prompt for Agent / Chat…",
                        color = tokens.textMuted,
                        fontSize = 13.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = tokens.accentBright
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.testTag("quick_command_clear_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = tokens.textMuted
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (trimmedQuery.isNotBlank()) {
                            onDismiss()
                            onAskAiChat(trimmedQuery)
                        }
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accentBright,
                    unfocusedBorderColor = tokens.glassBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    cursorColor = tokens.accentBright
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_command_search")
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (trimmedQuery.isNotBlank()) {
                    item(key = "section_run_now") {
                        Text(
                            text = "RUN TYPED COMMAND",
                            color = tokens.textMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(top = 2.dp, start = 4.dp)
                        )
                    }
                    item(key = "run_in_agent") {
                        QuickCommandRow(
                            title = "Run in Autonomous Agent",
                            subtitle = trimmedQuery,
                            category = "AGENT",
                            icon = Icons.Default.SmartToy,
                            tint = tokens.accentBright,
                            tag = "quick_command_run_agent",
                            onClick = {
                                onDismiss()
                                onRunInAgent(trimmedQuery)
                            }
                        )
                    }
                    item(key = "run_in_chat") {
                        QuickCommandRow(
                            title = "Ask AI Chat",
                            subtitle = trimmedQuery,
                            category = "CHAT",
                            icon = Icons.AutoMirrored.Filled.Send,
                            tint = tokens.accentBright,
                            tag = "quick_command_run_chat",
                            onClick = {
                                onDismiss()
                                onAskAiChat(trimmedQuery)
                            }
                        )
                    }
                } else if (recentCommands.isNotEmpty()) {
                    item(key = "section_recent") {
                        Text(
                            text = "RECENT COMMANDS",
                            color = tokens.textMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(top = 2.dp, start = 4.dp)
                        )
                    }
                    items(recentCommands.take(4).withIndex().toList(), key = { "recent_${it.index}_${it.value.hashCode()}" }) { (idx, cmd) ->
                        QuickCommandRow(
                            title = cmd,
                            subtitle = "Tap to load & run in Agent or AI Chat",
                            category = "RECENT",
                            icon = Icons.Default.History,
                            tint = tokens.textMuted,
                            tag = "quick_command_recent_$idx",
                            onClick = { query = cmd }
                        )
                    }
                }

                if (filtered.isEmpty() && trimmedQuery.isBlank()) {
                    item {
                        Text(
                            text = "No commands available.",
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                        )
                    }
                } else if (filtered.isNotEmpty()) {
                    item(key = "section_actions") {
                        Text(
                            text = if (trimmedQuery.isBlank()) "ACTIONS & NAVIGATION" else "MATCHING ACTIONS",
                            color = tokens.textMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    items(filtered, key = { it.id }) { action ->
                        val tint = action.accentColor ?: tokens.accentBright
                        QuickCommandRow(
                            title = action.title,
                            subtitle = action.subtitle,
                            category = action.category,
                            icon = action.icon,
                            tint = tint,
                            tag = "quick_command_item_${action.id}",
                            onClick = {
                                onDismiss()
                                action.onRun()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCommandRow(
    title: String,
    subtitle: String,
    category: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.glassBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = tokens.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = tokens.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = category,
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
    }
}
