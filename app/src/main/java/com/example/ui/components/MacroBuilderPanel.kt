package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import sh.calvin.reorderable.ReorderableColumn
import com.example.R
import com.example.data.sync.CloudSyncStatus
import com.example.features.AutomationRepository
import com.example.features.MacroEngine
import com.example.features.MacroStep
import com.example.features.MacroStepType
import com.example.features.MacroTemplate
import com.example.features.VoiceMacro
import com.example.ui.JarvisViewModel
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MacroBuilderPanel(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tokens = LocalJarvisTokens.current
    val macros by viewModel.macros.collectAsState()
    val devices by viewModel.smartDevices.collectAsState()
    val isRecording by viewModel.isRecordingMacro.collectAsState()
    val recordedSteps by viewModel.recordedMacroSteps.collectAsState()
    val macroStatus by viewModel.macroStatusMessage.collectAsState()
    val cloudSyncState by viewModel.cloudSyncState.collectAsState()

    var editingMacroId by remember { mutableStateOf<String?>(null) }
    var macroName by remember { mutableStateOf("") }
    var triggerKeyword by remember { mutableStateOf("") }
    var macroEnabled by remember { mutableStateOf(true) }
    var draftSteps by remember { mutableStateOf<List<MacroStep>>(emptyList()) }

    var selectedStepType by remember { mutableStateOf(MacroStepType.OPEN_SCREEN) }
    var selectedTarget by remember { mutableStateOf(MacroEngine.SCREEN_OPTIONS.first().value) }
    var stepTypeExpanded by remember { mutableStateOf(false) }
    var targetMenuExpanded by remember { mutableStateOf(false) }
    var showTemplateLibrary by remember { mutableStateOf(false) }
    var selectedTemplateCategory by remember { mutableStateOf("ALL") }
    var templateNotice by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun importTemplate(template: MacroTemplate, append: Boolean) {
        val freshSteps = MacroEngine.instantiateTemplateSteps(template)
        if (append && draftSteps.isNotEmpty()) {
            val combined = draftSteps + freshSteps
            draftSteps = combined
            viewModel.updateRecordedMacroSteps(combined)
            if (macroName.isBlank()) macroName = template.name
            if (triggerKeyword.isBlank()) triggerKeyword = template.suggestedKeyword
            templateNotice = "Appended ${freshSteps.size} steps from \"${template.name}\"."
        } else {
            editingMacroId = null
            macroName = template.name
            triggerKeyword = template.suggestedKeyword
            macroEnabled = true
            draftSteps = freshSteps
            viewModel.updateRecordedMacroSteps(freshSteps)
            templateNotice = "Imported \"${template.name}\" (${freshSteps.size} steps) into new macro."
        }
        formError = null
        showTemplateLibrary = false
    }

    LaunchedEffect(recordedSteps, isRecording) {
        if (recordedSteps.isNotEmpty() || isRecording) {
            draftSteps = recordedSteps
        }
    }

    fun startVoiceCaptureForKeyword() {
        viewModel.startMacroKeywordCapture { spoken ->
            triggerKeyword = spoken
            if (macroName.isBlank()) {
                macroName = spoken.split(Regex("\\s+")).joinToString(" ") { word ->
                    word.replaceFirstChar { ch -> ch.uppercase() }
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.markMicPermissionDenied(false)
            startVoiceCaptureForKeyword()
        } else {
            viewModel.markMicPermissionDenied(true)
            formError = "Microphone permission required for voice capture."
        }
    }

    fun onStepTypeSelected(nextType: MacroStepType) {
        selectedStepType = nextType
        selectedTarget = when (nextType) {
            MacroStepType.OPEN_SCREEN -> MacroEngine.SCREEN_OPTIONS.first().value
            MacroStepType.SMART_HOME_SCENE -> MacroEngine.SMART_HOME_SCENE_OPTIONS.first().value
            MacroStepType.SMART_HOME_DEVICE -> devices.firstOrNull()?.id ?: "dev_1"
            MacroStepType.OPEN_WEBSITE -> AutomationRepository.APPROVED_WEBSITES.firstOrNull()?.url
                ?: "https://github.com"
            MacroStepType.AI_PROMPT, MacroStepType.SPEAK_STATUS -> ""
        }
    }

    fun addStepToDraft() {
        formError = null
        var cleanTarget = selectedTarget.trim()
        val label: String
        when (selectedStepType) {
            MacroStepType.OPEN_SCREEN -> {
                val opt = MacroEngine.SCREEN_OPTIONS.firstOrNull { it.value == cleanTarget }
                label = if (opt != null) "Open ${opt.label}" else "Open $cleanTarget"
            }
            MacroStepType.SMART_HOME_SCENE -> {
                val opt = MacroEngine.SMART_HOME_SCENE_OPTIONS.firstOrNull { it.value == cleanTarget }
                label = opt?.label ?: "Smart Home Scene: $cleanTarget"
            }
            MacroStepType.SMART_HOME_DEVICE -> {
                val dev = devices.firstOrNull { it.id == cleanTarget }
                label = dev?.let { "Toggle ${it.name}" } ?: "Toggle $cleanTarget"
            }
            MacroStepType.OPEN_WEBSITE -> {
                val validated = AutomationRepository.validateWebsiteUrl(cleanTarget).getOrNull()
                if (validated == null) {
                    formError = "Enter a valid HTTPS website URL."
                    return
                }
                cleanTarget = validated
                label = "Open $cleanTarget"
            }
            MacroStepType.AI_PROMPT -> {
                if (cleanTarget.isBlank()) {
                    formError = "Enter an AI prompt command."
                    return
                }
                label = "Ask AM AI: ${cleanTarget.take(48)}"
            }
            MacroStepType.SPEAK_STATUS -> {
                if (cleanTarget.isBlank()) {
                    formError = "Enter a spoken confirmation message."
                    return
                }
                label = "Speak: ${cleanTarget.take(48)}"
            }
        }

        val step = MacroStep(
            id = "step_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
            type = selectedStepType,
            label = label,
            target = cleanTarget
        )
        val next = draftSteps + step
        draftSteps = next
        viewModel.updateRecordedMacroSteps(next)
        if (selectedStepType == MacroStepType.AI_PROMPT || selectedStepType == MacroStepType.SPEAK_STATUS) {
            selectedTarget = ""
        }
    }

    fun reorderSteps(fromIndex: Int, toIndex: Int) {
        val next = MacroEngine.reorderSteps(draftSteps, fromIndex, toIndex)
        if (next != draftSteps) {
            draftSteps = next
            viewModel.updateRecordedMacroSteps(next)
        }
    }

    fun moveStep(index: Int, delta: Int) {
        reorderSteps(index, index + delta)
    }

    fun removeStep(stepId: String) {
        val next = draftSteps.filterNot { it.id == stepId }
        draftSteps = next
        viewModel.updateRecordedMacroSteps(next)
    }

    val activeMacros = remember(macros) { macros.filter { !it.isDeleted } }

    NeuralGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("macro_builder_panel"),
        borderColor = if (isRecording) AlertCrimson.copy(alpha = 0.7f) else tokens.accent.copy(alpha = 0.45f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = stringResource(R.string.macro_builder_title),
                        tint = tokens.accentBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.macro_builder_title)} (${activeMacros.size})",
                        color = tokens.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = {
                        viewModel.syncMacrosWithServer(silent = false)
                        viewModel.syncCloudNow()
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("macro_sync_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = stringResource(R.string.macro_sync_now),
                        tint = tokens.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            val macroCloudStatusColor = when (cloudSyncState.status) {
                CloudSyncStatus.SYNCED -> SentinelEmerald
                CloudSyncStatus.SYNCING -> tokens.accentBright
                CloudSyncStatus.PENDING -> QuantumGold
                CloudSyncStatus.ERROR -> AlertCrimson
                CloudSyncStatus.IDLE, CloudSyncStatus.SIGNED_OUT -> tokens.textMuted
            }
            val macroCloudStatusText = when (cloudSyncState.status) {
                CloudSyncStatus.SYNCING -> "${stringResource(R.string.sync_status_syncing)} • Cloud Macros"
                CloudSyncStatus.SYNCED -> "${stringResource(R.string.sync_status_synced)} • ${cloudSyncState.syncedMacroCount} Cloud Macro(s)"
                CloudSyncStatus.PENDING -> "${stringResource(R.string.sync_status_pending)} • Queued for Cloud"
                CloudSyncStatus.ERROR -> cloudSyncState.errorMessage ?: stringResource(R.string.sync_status_error)
                CloudSyncStatus.IDLE -> "${stringResource(R.string.sync_status_idle)} • Cloud Ready"
                CloudSyncStatus.SIGNED_OUT -> "Local cache • Sign in for Cloud Firestore sync"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("macro_cloud_sync_status")
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = "Cloud macro sync status",
                    tint = macroCloudStatusColor,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = macroCloudStatusText,
                    color = macroCloudStatusColor,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Text(
                text = stringResource(R.string.macro_builder_subtitle),
                color = tokens.textMuted,
                fontSize = 11.5.sp
            )

            // Live Record + Focus Preset Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        formError = null
                        if (isRecording) {
                            viewModel.stopMacroRecording()
                        } else {
                            viewModel.startMacroRecording()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) AlertCrimson else tokens.accent,
                        contentColor = tokens.screenBg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("macro_record_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                        contentDescription = if (isRecording) "Stop macro recording" else "Start macro recording",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRecording) {
                            "${stringResource(R.string.macro_record_stop)} (${draftSteps.size})"
                        } else {
                            stringResource(R.string.macro_record_start)
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        editingMacroId = null
                        macroName = "Focus Lighting Routine"
                        triggerKeyword = "focus mode"
                        macroEnabled = true
                        draftSteps = viewModel.loadFocusPresetSteps()
                        formError = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("macro_focus_preset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Load Focus Preset",
                        tint = QuantumGold,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.macro_focus_preset),
                        color = QuantumGold,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Quick Templates Strip + Expandable Template Library
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { showTemplateLibrary = !showTemplateLibrary },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("macro_template_library_toggle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmarks,
                        contentDescription = stringResource(R.string.macro_template_library_title),
                        tint = tokens.accentBright,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${stringResource(R.string.macro_template_library_browse)} (${MacroEngine.MACRO_TEMPLATES.size})",
                        color = tokens.accentBright,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showTemplateLibrary) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = tokens.accentBright,
                        modifier = Modifier.size(16.dp)
                    )
                }

                MacroEngine.MACRO_TEMPLATES.take(2).forEach { quickTpl ->
                    OutlinedButton(
                        onClick = { importTemplate(quickTpl, append = false) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("macro_quick_template_${quickTpl.id}")
                    ) {
                        Text(
                            text = quickTpl.name,
                            color = tokens.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showTemplateLibrary) {
                val filteredTemplates = remember(selectedTemplateCategory) {
                    MacroEngine.filterTemplatesByCategory(selectedTemplateCategory)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceBg, RoundedCornerShape(12.dp))
                        .border(1.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .testTag("macro_template_library_panel"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.macro_template_library_title),
                        color = tokens.accentBright,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MacroEngine.getTemplateCategories().forEach { category ->
                            val selected = selectedTemplateCategory == category
                            FilterChip(
                                selected = selected,
                                onClick = { selectedTemplateCategory = category },
                                label = {
                                    Text(
                                        text = category,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.accent.copy(alpha = 0.22f),
                                    selectedLabelColor = tokens.accentBright
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("macro_template_cat_$category")
                            )
                        }
                    }

                    filteredTemplates.forEach { tpl ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tokens.glassBg, RoundedCornerShape(10.dp))
                                .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                                .testTag("macro_template_card_${tpl.id}"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.name,
                                        color = tokens.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${tpl.category} • \"${tpl.suggestedKeyword}\" • ${tpl.steps.size} steps",
                                        color = QuantumGold,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Text(
                                text = tpl.description,
                                color = tokens.textMuted,
                                fontSize = 11.sp
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                tpl.steps.forEachIndexed { idx, step ->
                                    Text(
                                        text = "${idx + 1}. ${MacroEngine.formatStepSummary(step)}",
                                        color = tokens.textPrimary,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .background(tokens.surfaceBg, RoundedCornerShape(6.dp))
                                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (draftSteps.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { importTemplate(tpl, append = true) },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("macro_template_append_${tpl.id}")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.macro_template_append),
                                            color = tokens.accentBright,
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Button(
                                    onClick = { importTemplate(tpl, append = false) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.screenBg
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("macro_template_use_${tpl.id}")
                                ) {
                                    Text(
                                        text = stringResource(R.string.macro_template_import),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            templateNotice?.let { info ->
                Text(
                    text = info,
                    color = tokens.accentBright,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AlertCrimson.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(1.dp, AlertCrimson.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(AlertCrimson)
                    )
                    Text(
                        text = "LIVE REC: Navigate to Smart Home and tap LAB FOCUS — actions record automatically (${draftSteps.size} step(s)).",
                        color = tokens.textPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            macroStatus?.let { notice ->
                Text(
                    text = notice,
                    color = SentinelEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Macro Metadata Fields
            OutlinedTextField(
                value = macroName,
                onValueChange = { macroName = it },
                label = { Text(stringResource(R.string.macro_name_label), fontSize = 12.sp) },
                placeholder = { Text("Focus Lighting Routine", fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accent,
                    unfocusedBorderColor = tokens.glassBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("macro_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = triggerKeyword,
                    onValueChange = { triggerKeyword = it },
                    label = { Text(stringResource(R.string.macro_keyword_label), fontSize = 12.sp) },
                    placeholder = { Text("focus mode", fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.glassBorder,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("macro_keyword_input")
                )

                OutlinedButton(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            startVoiceCaptureForKeyword()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                        .testTag("macro_voice_capture_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.macro_voice_capture_desc),
                        tint = tokens.accentBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Step Sequence List
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SEQUENCE (${draftSteps.size} STEPS)",
                    color = tokens.accentBright,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (draftSteps.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            draftSteps = emptyList()
                            viewModel.updateRecordedMacroSteps(emptyList())
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("macro_clear_steps_btn")
                    ) {
                        Text("CLEAR", color = AlertCrimson, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            if (draftSteps.isEmpty()) {
                Text(
                    text = "No steps yet. Tap RECORD LIVE MACRO, load FOCUS PRESET, or add steps manually below.",
                    color = tokens.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.glassBg, RoundedCornerShape(10.dp))
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                )
            } else {
                ReorderableColumn(
                    list = draftSteps,
                    onSettle = { fromIndex, toIndex ->
                        reorderSteps(fromIndex, toIndex)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("macro_steps_reorderable_list")
                ) { index, step, isDragging ->
                    key(step.id) {
                        ReorderableItem {
                            val handleInteractionSource = remember { MutableInteractionSource() }
                            val dragElevation by animateDpAsState(
                                targetValue = if (isDragging) 14.dp else 0.dp,
                                label = "macroStepDragElevation"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .shadow(
                                        elevation = dragElevation,
                                        shape = RoundedCornerShape(10.dp),
                                        ambientColor = tokens.accentBright,
                                        spotColor = tokens.accentBright
                                    )
                                    .background(
                                        color = if (isDragging) tokens.surfaceBg else tokens.glassBg,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .border(
                                        width = if (isDragging) 1.5.dp else 1.dp,
                                        color = if (isDragging) tokens.accentBright else tokens.glassBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = {},
                                    interactionSource = handleInteractionSource,
                                    enabled = draftSteps.size > 1,
                                    modifier = Modifier
                                        .draggableHandle(
                                            enabled = draftSteps.size > 1,
                                            interactionSource = handleInteractionSource,
                                            onDragStarted = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        )
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("macro_step_drag_handle_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DragIndicator,
                                        contentDescription = stringResource(R.string.macro_drag_step_desc, index + 1),
                                        tint = if (isDragging) tokens.accentBright else tokens.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "${index + 1}.",
                                    color = tokens.accentBright,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = MacroEngine.getStepTypeBadgeLabel(step.type),
                                        color = QuantumGold,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = MacroEngine.formatStepSummary(step),
                                        color = tokens.textPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { moveStep(index, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("macro_step_up_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Move step up",
                                        tint = if (index > 0) tokens.textPrimary else tokens.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { moveStep(index, 1) },
                                    enabled = index < draftSteps.lastIndex,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("macro_step_down_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Move step down",
                                        tint = if (index < draftSteps.lastIndex) tokens.textPrimary else tokens.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { removeStep(step.id) },
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("macro_step_remove_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove step",
                                        tint = AlertCrimson,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Manual Add Step Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.glassBg, RoundedCornerShape(10.dp))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ADD STEP MANUALLY",
                    color = tokens.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                Box {
                    OutlinedButton(
                        onClick = { stepTypeExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("macro_step_type_selector")
                    ) {
                        Text(
                            text = "Action: ${MacroEngine.getStepTypeBadgeLabel(selectedStepType)}",
                            color = tokens.accentBright,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    DropdownMenu(
                        expanded = stepTypeExpanded,
                        onDismissRequest = { stepTypeExpanded = false }
                    ) {
                        MacroStepType.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(MacroEngine.getStepTypeBadgeLabel(st)) },
                                onClick = {
                                    stepTypeExpanded = false
                                    onStepTypeSelected(st)
                                }
                            )
                        }
                    }
                }

                when (selectedStepType) {
                    MacroStepType.OPEN_SCREEN,
                    MacroStepType.SMART_HOME_SCENE,
                    MacroStepType.SMART_HOME_DEVICE -> {
                        val options = when (selectedStepType) {
                            MacroStepType.OPEN_SCREEN -> MacroEngine.SCREEN_OPTIONS
                            MacroStepType.SMART_HOME_SCENE -> MacroEngine.SMART_HOME_SCENE_OPTIONS
                            MacroStepType.SMART_HOME_DEVICE -> devices.map {
                                com.example.features.MacroOptionItem(it.id, "${it.name} (${it.room})")
                            }
                            else -> emptyList()
                        }
                        val activeLabel = options.firstOrNull { it.value == selectedTarget }?.label ?: selectedTarget
                        Box {
                            OutlinedButton(
                                onClick = { targetMenuExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("macro_step_target_selector")
                            ) {
                                Text(
                                    text = "Target: $activeLabel",
                                    color = tokens.textPrimary,
                                    fontSize = 11.5.sp
                                )
                            }
                            DropdownMenu(
                                expanded = targetMenuExpanded,
                                onDismissRequest = { targetMenuExpanded = false }
                            ) {
                                options.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            targetMenuExpanded = false
                                            selectedTarget = opt.value
                                        }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = selectedTarget,
                            onValueChange = { selectedTarget = it },
                            label = {
                                Text(
                                    when (selectedStepType) {
                                        MacroStepType.OPEN_WEBSITE -> "HTTPS website URL"
                                        MacroStepType.SPEAK_STATUS -> "Confirmation speech message"
                                        else -> "JARVIS prompt / command"
                                    },
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tokens.accent,
                                unfocusedBorderColor = tokens.glassBorder,
                                focusedTextColor = tokens.textPrimary,
                                unfocusedTextColor = tokens.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("macro_step_target_input")
                        )
                    }
                }

                OutlinedButton(
                    onClick = { addStepToDraft() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("macro_add_step_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add step", tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.macro_add_step),
                        color = tokens.accentBright,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            formError?.let { err ->
                Text(err, color = AlertCrimson, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
            }

            // Enable toggle & Save Macro Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(
                        checked = macroEnabled,
                        onCheckedChange = { macroEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelEmerald,
                            checkedTrackColor = SentinelEmerald.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.testTag("macro_enabled_switch")
                    )
                    Text("Voice active", color = tokens.textPrimary, fontSize = 12.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editingMacroId != null) {
                        TextButton(
                            onClick = {
                                editingMacroId = null
                                macroName = ""
                                triggerKeyword = ""
                                draftSteps = emptyList()
                                viewModel.updateRecordedMacroSteps(emptyList())
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("CANCEL", color = tokens.textMuted, fontSize = 11.sp)
                        }
                    }

                    Button(
                        onClick = {
                            if (macroName.isBlank()) {
                                formError = "Enter a macro name."
                                return@Button
                            }
                            if (triggerKeyword.isBlank()) {
                                formError = "Enter a custom voice keyword."
                                return@Button
                            }
                            if (draftSteps.isEmpty()) {
                                formError = "Record or add at least one step."
                                return@Button
                            }
                            if (isRecording) viewModel.stopMacroRecording()
                            viewModel.saveMacro(
                                id = editingMacroId,
                                name = macroName,
                                triggerKeyword = triggerKeyword,
                                enabled = macroEnabled,
                                steps = draftSteps
                            )
                            editingMacroId = null
                            macroName = ""
                            triggerKeyword = ""
                            macroEnabled = true
                            draftSteps = emptyList()
                            formError = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SentinelEmerald,
                            contentColor = tokens.screenBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("macro_save_btn")
                    ) {
                        Text(
                            text = if (editingMacroId != null) {
                                stringResource(R.string.macro_update)
                            } else {
                                stringResource(R.string.macro_save)
                            },
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Saved Macros List
            if (activeMacros.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SAVED VOICE MACROS",
                        color = tokens.textMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )

                    activeMacros.forEach { macro ->
                        SavedMacroCard(
                            macro = macro,
                            onRun = { viewModel.executeMacro(macro) },
                            onEdit = {
                                editingMacroId = macro.id
                                macroName = macro.name
                                triggerKeyword = macro.triggerKeyword
                                macroEnabled = macro.enabled
                                draftSteps = macro.steps
                                viewModel.updateRecordedMacroSteps(macro.steps)
                                formError = null
                            },
                            onToggle = { viewModel.toggleMacroEnabled(macro.id) },
                            onDelete = { viewModel.deleteMacro(macro.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedMacroCard(
    macro: VoiceMacro,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.glassBg, RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = if (macro.enabled) tokens.accent.copy(alpha = 0.4f) else tokens.glassBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
            .testTag("saved_macro_card_${macro.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = macro.name,
                    color = tokens.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Voice: \"${macro.triggerKeyword}\" • ${macro.steps.size} steps • ${macro.runCount} runs",
                    color = tokens.accentBright,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Switch(
                checked = macro.enabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SentinelEmerald,
                    checkedTrackColor = SentinelEmerald.copy(alpha = 0.35f)
                )
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            macro.steps.forEachIndexed { idx, step ->
                Text(
                    text = "${idx + 1}. ${MacroEngine.formatStepSummary(step)}",
                    color = tokens.textMuted,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .background(tokens.surfaceBg, RoundedCornerShape(6.dp))
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("edit_macro_btn_${macro.id}")
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit macro", tint = tokens.accent, modifier = Modifier.size(17.dp))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("delete_macro_btn_${macro.id}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete macro", tint = AlertCrimson, modifier = Modifier.size(17.dp))
            }
            Button(
                onClick = onRun,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.screenBg),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("run_macro_btn_${macro.id}")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Run macro", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("RUN", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        }
    }
}
