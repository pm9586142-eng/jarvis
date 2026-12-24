package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agent.core.AgentToolRegistry
import com.example.core.AMCoreStatusSnapshot
import com.example.core.AutonomyLevel
import com.example.core.CoreAuditEntry
import com.example.core.EngineHealthState
import com.example.core.MemorySearchHit
import com.example.core.ModelRoutingPolicy
import com.example.core.ModelRuntimeSnapshot
import com.example.core.UnifiedMemoryCategory
import com.example.core.WorkflowEvaluationReport
import com.example.data.db.UnifiedMemoryEntity
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.QuantumGold
import com.example.ui.theme.SentinelEmerald

@Composable
fun AMCoreStatusAndAutonomyPanel(
    coreStatus: AMCoreStatusSnapshot,
    activeLevel: AutonomyLevel,
    emergencyHalted: Boolean,
    recentAudits: List<CoreAuditEntry>,
    onSelectLevel: (AutonomyLevel) -> Unit,
    onEmergencyStop: () -> Unit,
    onClearEmergencyStop: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    var showAudits by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceBg,
        border = BorderStroke(1.dp, if (emergencyHalted) AlertCrimson.copy(alpha = 0.7f) else tokens.glassBorder),
        modifier = Modifier.fillMaxWidth().testTag("am_core_status_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Psychology, contentDescription = "AM AI Core", tint = tokens.accentBright, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "AM AI CORE v${coreStatus.version}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily),
                        color = tokens.textPrimary
                    )
                    Text(
                        "${coreStatus.activeEngineLabel} · ${coreStatus.registeredToolsCount} tools · ${coreStatus.totalDecisions} decisions",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = (if (emergencyHalted) AlertCrimson else SentinelEmerald).copy(alpha = 0.16f)
                ) {
                    Text(
                        if (emergencyHalted) "HALTED" else "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = if (emergencyHalted) AlertCrimson else SentinelEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                coreStatus.lastDecisionSummary,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary
            )

            HorizontalDivider(color = tokens.glassBorder)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                Text(
                    "Autonomy Policy",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutonomyLevel.entries.forEach { lvl ->
                    val selected = lvl == activeLevel
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.glassBg,
                        border = BorderStroke(1.dp, if (selected) tokens.accentBright else tokens.glassBorder),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onSelectLevel(lvl) }
                            .testTag("autonomy_level_${lvl.levelNumber}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                lvl.shortLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) tokens.accentBright else tokens.textPrimary
                            )
                        }
                    }
                }
            }

            Text(
                activeLevel.description,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (emergencyHalted) {
                    Button(
                        onClick = onClearEmergencyStop,
                        colors = ButtonDefaults.buttonColors(containerColor = SentinelEmerald),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("clear_emergency_stop_button")
                    ) {
                        Text("Clear Halt", color = tokens.screenBg, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onEmergencyStop,
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("core_emergency_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Emergency Stop", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = { showAudits = !showAudits },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("toggle_audit_log_button")
                ) {
                    Text("Audit (${recentAudits.size})")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(if (showAudits) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }

            AnimatedVisibility(visible = showAudits) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (recentAudits.isEmpty()) {
                        Text("No audit entries recorded yet.", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                    } else {
                        recentAudits.take(6).forEach { entry ->
                            Text(
                                "[${entry.eventType}] ${entry.summary}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                                color = when (entry.severity) {
                                    "CRITICAL" -> AlertCrimson
                                    "WARNING" -> QuantumGold
                                    else -> tokens.textMuted
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModelRuntimeManagementPanel(
    snapshot: ModelRuntimeSnapshot,
    onSelectPolicy: (ModelRoutingPolicy) -> Unit,
    onProbeAll: () -> Unit
) {
    val tokens = LocalJarvisTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth().testTag("model_runtime_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Model Runtime & Routing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Text(
                        "Provider-independent · ${snapshot.totalRequests} calls · ${snapshot.totalSwitches} switches",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
                IconButton(onClick = onProbeAll, modifier = Modifier.testTag("probe_engines_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Probe model engines", tint = tokens.accentBright)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModelRoutingPolicy.entries.forEach { policy ->
                    val selected = policy == snapshot.policy
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tokens.accent.copy(alpha = 0.22f) else tokens.glassBg,
                        border = BorderStroke(1.dp, if (selected) tokens.accentBright else tokens.glassBorder),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onSelectPolicy(policy) }
                            .testTag("routing_policy_${policy.name.lowercase()}")
                    ) {
                        Text(
                            policy.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) tokens.accentBright else tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                        )
                    }
                }
            }

            Text(snapshot.policy.summary, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)

            snapshot.engines.forEach { eng ->
                val stateColor = when (eng.health) {
                    EngineHealthState.READY -> SentinelEmerald
                    EngineHealthState.COOLDOWN -> QuantumGold
                    EngineHealthState.UNAVAILABLE -> AlertCrimson
                    EngineHealthState.OPTED_OUT, EngineHealthState.UNCONFIGURED, EngineHealthState.PROBING -> tokens.textMuted
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.glassBg,
                    border = BorderStroke(1.dp, tokens.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(eng.name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = tokens.textPrimary)
                            Text(eng.ownershipNote, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tokens.textMuted)
                            val latencyLabel = eng.lastLatencyMs?.let { " · ${it}ms" } ?: ""
                            Text("${eng.detail}$latencyLabel", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            eng.health.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            color = stateColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedMemoryManagerPanel(
    memories: List<UnifiedMemoryEntity>,
    searchHits: List<MemorySearchHit>,
    categoryPermissions: Map<UnifiedMemoryCategory, Boolean>,
    onSearch: (String, UnifiedMemoryCategory?) -> Unit,
    onAddMemory: (String, String, UnifiedMemoryCategory) -> Unit,
    onToggleCategoryPermission: (UnifiedMemoryCategory, Boolean) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onExportJson: () -> Unit,
    statusMessage: String?
) {
    val tokens = LocalJarvisTokens.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<UnifiedMemoryCategory?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var newKey by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }
    var addCategory by remember { mutableStateOf(UnifiedMemoryCategory.LONG_TERM) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth().testTag("unified_memory_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Memory, contentDescription = "Unified Memory", tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Unified Memory Engine (${memories.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Text(
                        "8 categories · Local vector index · Secrets blocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
                IconButton(onClick = { showAdd = !showAdd }, modifier = Modifier.testTag("toggle_add_memory_button")) {
                    Icon(Icons.Default.Add, contentDescription = "Add memory", tint = tokens.accentBright)
                }
                IconButton(onClick = onExportJson, modifier = Modifier.testTag("export_memory_json_button")) {
                    Icon(Icons.Default.Download, contentDescription = "Export memory JSON", tint = tokens.accentBright)
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(statusMessage, style = MaterialTheme.typography.labelSmall, color = SentinelEmerald)
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selectedCategory == null) tokens.accent.copy(alpha = 0.2f) else tokens.glassBg,
                    border = BorderStroke(1.dp, if (selectedCategory == null) tokens.accentBright else tokens.glassBorder),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable {
                        selectedCategory = null
                        onSearch(query, null)
                    }
                ) {
                    Text("All", style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
                }
                UnifiedMemoryCategory.entries.forEach { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) tokens.accent.copy(alpha = 0.2f) else tokens.glassBg,
                        border = BorderStroke(1.dp, if (active) tokens.accentBright else tokens.glassBorder),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable {
                            selectedCategory = cat
                            onSearch(query, cat)
                        }
                    ) {
                        Text(cat.label, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
                    }
                }
            }

            selectedCategory?.let { cat ->
                val enabled = categoryPermissions[cat] ?: true
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow saving ${cat.label}", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { onToggleCategoryPermission(cat, it) })
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it, selectedCategory)
                },
                placeholder = { Text("Semantic + keyword search...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accentBright,
                    unfocusedBorderColor = tokens.glassBorder,
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("unified_memory_search_input")
            )

            AnimatedVisibility(visible = showAdd) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newKey,
                        onValueChange = { newKey = it },
                        label = { Text("Key / Topic") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newContent,
                        onValueChange = { newContent = it },
                        label = { Text("Fact (no passwords/OTPs)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            UnifiedMemoryCategory.LONG_TERM,
                            UnifiedMemoryCategory.PREFERENCE,
                            UnifiedMemoryCategory.KNOWLEDGE,
                            UnifiedMemoryCategory.TASK
                        ).forEach { c ->
                            TextButton(onClick = { addCategory = c }) {
                                Text(
                                    c.label,
                                    color = if (addCategory == c) tokens.accentBright else tokens.textMuted,
                                    fontWeight = if (addCategory == c) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (newKey.isNotBlank() && newContent.isNotBlank()) {
                                onAddMemory(newKey, newContent, addCategory)
                                newKey = ""
                                newContent = ""
                                showAdd = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("save_unified_memory_button")
                    ) {
                        Text("Save to Unified Memory")
                    }
                }
            }

            val shown = if (query.isNotBlank()) searchHits.map { it.entity to it.score } else {
                memories.filter { selectedCategory == null || it.category == selectedCategory?.name }.take(8).map { it to null }
            }
            if (shown.isEmpty()) {
                Text("No matching memories stored yet.", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            } else {
                shown.forEach { (item, score) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.glassBg,
                        border = BorderStroke(1.dp, tokens.glassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val scoreStr = score?.let { " · ${(it * 100).toInt()}%" } ?: ""
                                Text(
                                    "${item.memoryKey} (${item.category} v${item.version}$scoreStr)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                                    color = tokens.accentBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(item.content, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteMemory(item.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolRegistryAndEvaluationPanel(
    evalReport: WorkflowEvaluationReport
) {
    val tokens = LocalJarvisTokens.current
    var expanded by remember { mutableStateOf(false) }
    val statsMap = remember(expanded, evalReport.totalEpisodes) { AgentToolRegistry.snapshotUsageStats() }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceBg,
        border = BorderStroke(1.dp, tokens.glassBorder),
        modifier = Modifier.fillMaxWidth().testTag("tool_registry_eval_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).clickable { expanded = !expanded }
            ) {
                Icon(Icons.Default.Build, contentDescription = "Tool Registry", tint = tokens.accentBright, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Tool Registry (${AgentToolRegistry.specs.size}) & Evaluation",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = tokens.textPrimary
                    )
                    Text(
                        "Success ${(evalReport.overallSuccessRate * 100).toInt()}% (${evalReport.succeededEpisodes}/${evalReport.totalEpisodes}) · Self-mod blocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = "Toggle registry", tint = tokens.textMuted)
            }

            evalReport.recommendations.take(2).forEach { rec ->
                Text("• $rec", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentToolRegistry.specs.forEach { spec ->
                        val st = statsMap[spec.name]
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.glassBg,
                            border = BorderStroke(1.dp, tokens.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        spec.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = tokens.accentBright,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "${spec.baseRisk.name} · ${st?.calls ?: 0} calls",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                                        color = when (spec.baseRisk.name) {
                                            "HIGH" -> AlertCrimson
                                            "MEDIUM" -> QuantumGold
                                            else -> SentinelEmerald
                                        }
                                    )
                                }
                                Text(spec.description, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = tokens.textMuted)
                                Text(
                                    "verify=${spec.verificationStrategy} · out=${spec.outputSchema}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp),
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
