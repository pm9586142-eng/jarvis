package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens

enum class VoiceHelpCategory(val id: String, val label: String) {
    ALL("all", "All"),
    CONTROLS("controls", "Controls"),
    PHONE("phone", "Phone"),
    MEDIA("media", "Media"),
    RESEARCH("research", "Research"),
    HINGLISH("hinglish", "Hindi / Hinglish")
}

data class VoiceHelpCommand(
    val id: String,
    val title: String,
    val examplePhrase: String,
    val description: String,
    val category: VoiceHelpCategory,
    val icon: ImageVector,
    val keywords: String = ""
)

object VoiceCommandsCatalog {
    val items: List<VoiceHelpCommand> = listOf(
        // Instant Controls
        VoiceHelpCommand(
            id = "ctrl_security",
            title = "Open Security Center",
            examplePhrase = "open security",
            description = "Opens audit logs, safety status, and security controls.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.Security,
            keywords = "security center audit safety"
        ),
        VoiceHelpCommand(
            id = "ctrl_lockdown",
            title = "Toggle Lockdown Mode",
            examplePhrase = "toggle lockdown",
            description = "Engages or disengages emergency lockdown mode.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.Security,
            keywords = "lockdown emergency engage disengage"
        ),
        VoiceHelpCommand(
            id = "ctrl_battery",
            title = "Check Battery Status",
            examplePhrase = "what's my battery",
            description = "Reads out your current device battery telemetry.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.GraphicEq,
            keywords = "battery level percent power"
        ),
        VoiceHelpCommand(
            id = "ctrl_new_chat",
            title = "Start New Chat",
            examplePhrase = "new chat",
            description = "Creates a fresh conversation session with AM AI.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.GraphicEq,
            keywords = "chat session conversation"
        ),
        VoiceHelpCommand(
            id = "ctrl_power_saving",
            title = "Enable Power Saving",
            examplePhrase = "turn on power saving",
            description = "Reduces HUD animations and background load to save battery.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.GraphicEq,
            keywords = "power saver battery low mode disable"
        ),
        VoiceHelpCommand(
            id = "ctrl_reduced_motion",
            title = "Toggle Reduced Motion",
            examplePhrase = "toggle reduced motion",
            description = "Switches minimal motion mode on or off across the HUD.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.GraphicEq,
            keywords = "motion animation accessibility"
        ),
        VoiceHelpCommand(
            id = "ctrl_stop",
            title = "Stop Listening / Speaking",
            examplePhrase = "stop listening",
            description = "Immediately cancels active mic input or speech output.",
            category = VoiceHelpCategory.CONTROLS,
            icon = Icons.Default.GraphicEq,
            keywords = "stop cancel exit hands free"
        ),

        // Phone & Hardware
        VoiceHelpCommand(
            id = "phone_flashlight_on",
            title = "Turn On Flashlight",
            examplePhrase = "turn on flashlight",
            description = "Switches on your device torch immediately.",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "torch light flash"
        ),
        VoiceHelpCommand(
            id = "phone_volume",
            title = "Set Volume Level",
            examplePhrase = "set volume to 60 percent",
            description = "Adjusts volume to a target level, or say \"volume up\" / \"volume down\".",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "volume louder quieter mute sound"
        ),
        VoiceHelpCommand(
            id = "phone_wifi",
            title = "Wi-Fi Settings",
            examplePhrase = "open wifi settings",
            description = "Opens the Wi-Fi panel or scans for local LAN servers.",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "wifi wi-fi network lan"
        ),
        VoiceHelpCommand(
            id = "phone_bluetooth",
            title = "Bluetooth Settings",
            examplePhrase = "open bluetooth settings",
            description = "Opens Bluetooth controls or searches nearby devices.",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "bluetooth pair scan"
        ),
        VoiceHelpCommand(
            id = "phone_camera",
            title = "Open Camera",
            examplePhrase = "open camera",
            description = "Launches your device camera app.",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "camera cam selfie photo"
        ),
        VoiceHelpCommand(
            id = "phone_notifications",
            title = "Open Notifications",
            examplePhrase = "open notifications",
            description = "Expands the notification shade (requires Accessibility Service).",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "notifications shade panel quick settings"
        ),
        VoiceHelpCommand(
            id = "phone_find",
            title = "Find My Phone",
            examplePhrase = "find my phone",
            description = "Rings your phone loudly; say \"stop ringing\" to silence it.",
            category = VoiceHelpCategory.PHONE,
            icon = Icons.Default.PhoneAndroid,
            keywords = "ring locate find phone stop"
        ),

        // Media & YouTube
        VoiceHelpCommand(
            id = "media_pause",
            title = "Pause Playback",
            examplePhrase = "pause music",
            description = "Pauses active media or music playback.",
            category = VoiceHelpCategory.MEDIA,
            icon = Icons.Default.PlayArrow,
            keywords = "pause stop music media video"
        ),
        VoiceHelpCommand(
            id = "media_resume",
            title = "Resume Playback",
            examplePhrase = "resume music",
            description = "Continues your paused track or video.",
            category = VoiceHelpCategory.MEDIA,
            icon = Icons.Default.PlayArrow,
            keywords = "resume play music media"
        ),
        VoiceHelpCommand(
            id = "media_next",
            title = "Next Track",
            examplePhrase = "next track",
            description = "Skips forward to the next song or video in queue.",
            category = VoiceHelpCategory.MEDIA,
            icon = Icons.Default.PlayArrow,
            keywords = "next skip song track video"
        ),
        VoiceHelpCommand(
            id = "media_seek",
            title = "Skip Forward",
            examplePhrase = "skip forward 30 seconds",
            description = "Jumps ahead in the current YouTube video (or say \"rewind 15 seconds\").",
            category = VoiceHelpCategory.MEDIA,
            icon = Icons.Default.PlayArrow,
            keywords = "skip forward rewind seek youtube"
        ),

        // Research & Memory (OpenJarvis)
        VoiceHelpCommand(
            id = "res_openjarvis",
            title = "Open OpenJarvis",
            examplePhrase = "open openjarvis",
            description = "Launches the local OpenJarvis workspace screen.",
            category = VoiceHelpCategory.RESEARCH,
            icon = Icons.Default.Memory,
            keywords = "openjarvis workspace local"
        ),
        VoiceHelpCommand(
            id = "res_engines",
            title = "Check Local Engines",
            examplePhrase = "check openjarvis engines",
            description = "Reports status of configured local AI engines.",
            category = VoiceHelpCategory.RESEARCH,
            icon = Icons.Default.Memory,
            keywords = "engine status local check"
        ),
        VoiceHelpCommand(
            id = "res_deep",
            title = "Run Deep Research",
            examplePhrase = "deep research on Kotlin coroutines",
            description = "Starts a deep research query inside OpenJarvis.",
            category = VoiceHelpCategory.RESEARCH,
            icon = Icons.Default.Memory,
            keywords = "deep research search topic"
        ),
        VoiceHelpCommand(
            id = "res_memory",
            title = "Search Hybrid Memory",
            examplePhrase = "search hybrid memory for project notes",
            description = "Searches your indexed hybrid memory store.",
            category = VoiceHelpCategory.RESEARCH,
            icon = Icons.Default.Memory,
            keywords = "hybrid memory search notes vault"
        ),

        // Hindi / Hinglish
        VoiceHelpCommand(
            id = "hi_torch",
            title = "Torch Chalao",
            examplePhrase = "torch chalao",
            description = "Turns on the flashlight using a Hinglish voice command.",
            category = VoiceHelpCategory.HINGLISH,
            icon = Icons.Default.Translate,
            keywords = "torch jalao flashlight hindi hinglish"
        ),
        VoiceHelpCommand(
            id = "hi_volume",
            title = "Volume Badhao",
            examplePhrase = "awaz badhao",
            description = "Raises volume (or say \"awaz kam karo\" to lower it).",
            category = VoiceHelpCategory.HINGLISH,
            icon = Icons.Default.Translate,
            keywords = "awaz badhao kam karo volume hindi hinglish"
        ),
        VoiceHelpCommand(
            id = "hi_openjarvis",
            title = "OpenJarvis Kholo",
            examplePhrase = "openjarvis kholo",
            description = "Opens OpenJarvis using Hinglish phrasing.",
            category = VoiceHelpCategory.HINGLISH,
            icon = Icons.Default.Translate,
            keywords = "openjarvis kholo hindi hinglish"
        ),
        VoiceHelpCommand(
            id = "hi_research",
            title = "Research Karo",
            examplePhrase = "research karo Android Compose",
            description = "Runs an OpenJarvis deep research task in Hinglish.",
            category = VoiceHelpCategory.HINGLISH,
            icon = Icons.Default.Translate,
            keywords = "research karo deep hindi hinglish"
        )
    )
}

/**
 * Interactive Voice Commands help modal for the Voice Intelligence HUD.
 * Users can search, filter by category, and tap any example phrase to execute it immediately.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCommandsHelpModal(
    onDismiss: () -> Unit,
    onTryCommand: (String) -> Unit
) {
    val tokens = LocalJarvisTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(VoiceHelpCategory.ALL) }

    val filteredCommands = remember(query, selectedCategory) {
        val q = query.trim().lowercase()
        VoiceCommandsCatalog.items.filter { item ->
            val matchesCat = selectedCategory == VoiceHelpCategory.ALL || item.category == selectedCategory
            val matchesQuery = q.isBlank() ||
                "${item.title} ${item.examplePhrase} ${item.description} ${item.keywords} ${item.category.label}"
                    .lowercase()
                    .contains(q)
            matchesCat && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceBg,
        contentColor = tokens.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .testTag("voice_help_modal"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tokens.accentBright.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = null,
                        tint = tokens.accentBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Commands Guide",
                        color = tokens.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any example phrase to run it right now",
                        color = tokens.textMuted,
                        fontSize = 11.5.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("voice_help_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close voice commands help",
                        tint = tokens.textMuted
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search commands or examples…",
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
                            modifier = Modifier.testTag("voice_help_clear_search_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear command search",
                                tint = tokens.textMuted
                            )
                        }
                    }
                },
                singleLine = true,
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
                    .testTag("voice_help_search")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceHelpCategory.entries.forEach { category ->
                    val selected = category == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) tokens.accentBright.copy(alpha = 0.2f) else tokens.glassBg,
                        border = BorderStroke(
                            1.dp,
                            if (selected) tokens.accentBright else tokens.glassBorder
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedCategory = category }
                            .testTag("voice_help_cat_${category.id}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category.label,
                                color = if (selected) tokens.accentBright else tokens.textMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredCommands.isEmpty()) {
                    item(key = "empty_state") {
                        Text(
                            text = "No voice commands match \"$query\".",
                            color = tokens.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(vertical = 20.dp, horizontal = 6.dp)
                        )
                    }
                } else {
                    items(filteredCommands, key = { it.id }) { cmd ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.glassBg,
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 60.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onTryCommand(cmd.examplePhrase)
                                }
                                .testTag("voice_help_item_${cmd.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accentBright.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = cmd.icon,
                                        contentDescription = null,
                                        tint = tokens.accentBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = cmd.title,
                                            color = tokens.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Text(
                                            text = cmd.category.label.uppercase(),
                                            color = tokens.textMuted,
                                            fontSize = 9.sp,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                    Text(
                                        text = "\"${cmd.examplePhrase}\"",
                                        color = tokens.accentBright,
                                        fontSize = 11.5.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cmd.description,
                                        color = tokens.textMuted,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "TRY",
                                    color = tokens.accentBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Tip: Prefix any command with \"Hey AM AI\" or \"Jarvis\", or ask any question naturally.",
                color = tokens.textMuted,
                fontSize = 10.5.sp,
                fontFamily = JetBrainsMonoFontFamily,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
