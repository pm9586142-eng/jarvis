package com.example.agent.core

import com.example.agent.observation.ScreenContext

/**
 * Formal typed tool specification used by both the executor and AI planners
 * so every autonomous action declares its schema, permissions, risk, timeout,
 * verification strategy, and cancellation capability.
 */
data class AgentToolSpec(
    val actionType: AgentActionType,
    val name: String,
    val description: String,
    val requiredParams: List<String> = emptyList(),
    val optionalParams: List<String> = emptyList(),
    val requiredPermissions: List<String> = emptyList(),
    val baseRisk: AgentRiskLevel = AgentRiskLevel.LOW,
    val defaultTimeoutMs: Long = 10_000L,
    val verificationStrategy: String = "screen_change_or_intent",
    val supportsCancel: Boolean = true,
    val category: String = "Android System",
    val outputSchema: String = "{ok: boolean, message: string, verifiedByObservation: boolean}",
    val errorHandling: String = "classify_retry_or_report"
)

data class ToolUsageStats(
    val calls: Int = 0,
    val successes: Int = 0,
    val failures: Int = 0,
    val lastLatencyMs: Long = 0L
)

data class ToolValidationResult(
    val valid: Boolean,
    val errors: List<String> = emptyList()
)

data class ExternalMcpToolDescriptor(
    val serverId: String,
    val name: String,
    val description: String = "",
    val baseRisk: AgentRiskLevel = AgentRiskLevel.HIGH,
    val requiresConfirmation: Boolean = true
) {
    val qualifiedName: String
        get() = "mcp:${serverId.trim()}:${name.trim()}"
}

/**
 * Central typed tool registry wrapping AM AI's supported Android actions.
 * Prevents AI planners from inventing unauthorized or malformed tool calls.
 */
object AgentToolRegistry {

    val specs: List<AgentToolSpec> = listOf(
        AgentToolSpec(
            actionType = AgentActionType.OPEN_APP,
            name = "open_app",
            description = "Launch an installed Android app via official PackageManager launch intent.",
            requiredParams = listOf("appName"),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "package_or_intent_ok"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SEARCH,
            name = "search",
            description = "Search inside Chrome, YouTube, Instagram, or supported catalog apps.",
            requiredParams = listOf("query"),
            optionalParams = listOf("mode"),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "package_or_screen_change"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SELECT_CONTACT,
            name = "select_contact",
            description = "Query device contacts safely and disambiguate matching recipients.",
            requiredParams = listOf("query"),
            requiredPermissions = listOf(AgentPermissionChecker.PERM_CONTACTS),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "candidate_list_or_chat_open"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SEND_MESSAGE,
            name = "send_message",
            description = "Prepare and (after explicit user approval) send a message via WhatsApp, Instagram, or SMS.",
            requiredParams = listOf("recipient", "body"),
            optionalParams = listOf("channel", "phone"),
            baseRisk = AgentRiskLevel.HIGH,
            verificationStrategy = "visible_composer_or_sent_indicator"
        ),
        AgentToolSpec(
            actionType = AgentActionType.PLACE_CALL,
            name = "place_call",
            description = "Open call interface for a verified contact after explicit user approval.",
            requiredParams = listOf("recipient"),
            optionalParams = listOf("channel", "phone"),
            baseRisk = AgentRiskLevel.HIGH,
            verificationStrategy = "call_screen_launched"
        ),
        AgentToolSpec(
            actionType = AgentActionType.READ_VISIBLE_TEXT,
            name = "read_visible_text",
            description = "Read OTP-redacted visible text from active screen via Accessibility or OCR fallback.",
            optionalParams = listOf("mode"),
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "text_extracted"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SUMMARIZE_CONTENT,
            name = "summarize_content",
            description = "Summarize sanitized observed text locally or via opted-in intelligence provider.",
            optionalParams = listOf("topic", "content", "language"),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "summary_produced"
        ),
        AgentToolSpec(
            actionType = AgentActionType.TAP_ELEMENT,
            name = "tap_element",
            description = "Tap an accessible UI control matching target label or view ID.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "screen_change"
        ),
        AgentToolSpec(
            actionType = AgentActionType.LONG_PRESS,
            name = "long_press",
            description = "Long-press a visible accessible UI control.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.MEDIUM,
            verificationStrategy = "screen_change"
        ),
        AgentToolSpec(
            actionType = AgentActionType.TYPE_TEXT,
            name = "type_text",
            description = "Type sanitized text into the currently focused editable field.",
            requiredParams = listOf("text"),
            optionalParams = listOf("purpose"),
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "field_updated"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SCROLL,
            name = "scroll",
            description = "Scroll the active scrollable view up or down.",
            optionalParams = listOf("direction"),
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "screen_change"
        ),
        AgentToolSpec(
            actionType = AgentActionType.SWIPE,
            name = "swipe",
            description = "Perform a directional swipe gesture on screen.",
            optionalParams = listOf("direction"),
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW,
            verificationStrategy = "screen_change"
        ),
        AgentToolSpec(
            actionType = AgentActionType.NAVIGATE_BACK,
            name = "navigate_back",
            description = "Trigger Android global Back navigation.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW
        ),
        AgentToolSpec(
            actionType = AgentActionType.NAVIGATE_HOME,
            name = "navigate_home",
            description = "Return to the Android Home launcher.",
            baseRisk = AgentRiskLevel.LOW
        ),
        AgentToolSpec(
            actionType = AgentActionType.OPEN_NOTIFICATIONS,
            name = "open_notifications",
            description = "Expand the Android notification shade.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW
        ),
        AgentToolSpec(
            actionType = AgentActionType.COPY_TEXT,
            name = "copy_text",
            description = "Copy text from the focused input field.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.LOW
        ),
        AgentToolSpec(
            actionType = AgentActionType.PASTE_TEXT,
            name = "paste_text",
            description = "Paste clipboard text into the focused input field.",
            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
            baseRisk = AgentRiskLevel.MEDIUM
        ),
        AgentToolSpec(
            actionType = AgentActionType.OPEN_FILE_PICKER,
            name = "open_file_picker",
            description = "Launch Android SAF document picker (zero broad storage permissions).",
            optionalParams = listOf("query", "mode"),
            baseRisk = AgentRiskLevel.LOW
        ),
        AgentToolSpec(
            actionType = AgentActionType.SHARE_FILE,
            name = "share_file",
            description = "Share a SAF-selected document via Android share sheet after explicit approval.",
            optionalParams = listOf("recipient", "file", "mimeType"),
            baseRisk = AgentRiskLevel.HIGH
        ),
        AgentToolSpec(
            actionType = AgentActionType.WAIT_FOR_SCREEN,
            name = "wait_for_screen",
            description = "Pause briefly to observe the active screen state.",
            baseRisk = AgentRiskLevel.LOW
        )
    )

    private val specByType = specs.associateBy { it.actionType }
    private val specByName = specs.associateBy { it.name.lowercase() }
    private val statsLock = Any()
    private val usageStatsMap = mutableMapOf<String, ToolUsageStats>()
    private val externalMcpTools = linkedMapOf<String, ExternalMcpToolDescriptor>()

    fun specFor(type: AgentActionType): AgentToolSpec? = specByType[type]

    fun specForName(name: String): AgentToolSpec? = specByName[name.trim().lowercase()]

    fun allNames(): List<String> = specs.map { it.name }

    fun recordToolExecution(type: AgentActionType, ok: Boolean, latencyMs: Long = 0L) {
        val name = specByType[type]?.name ?: return
        synchronized(statsLock) {
            val prev = usageStatsMap[name] ?: ToolUsageStats()
            usageStatsMap[name] = ToolUsageStats(
                calls = prev.calls + 1,
                successes = prev.successes + if (ok) 1 else 0,
                failures = prev.failures + if (ok) 0 else 1,
                lastLatencyMs = latencyMs.coerceAtLeast(0L)
            )
        }
    }

    fun getUsageStats(name: String): ToolUsageStats = synchronized(statsLock) {
        usageStatsMap[name.trim().lowercase()] ?: ToolUsageStats()
    }

    fun snapshotUsageStats(): Map<String, ToolUsageStats> = synchronized(statsLock) {
        usageStatsMap.toMap()
    }

    fun resetUsageStats() {
        synchronized(statsLock) {
            usageStatsMap.clear()
        }
    }

    fun validate(action: AgentAction): ToolValidationResult {
        if (action.type == AgentActionType.HARD_BLOCKED) {
            return ToolValidationResult(false, listOf("Action is hard-blocked by safety policy."))
        }
        val spec = specFor(action.type)
            ?: return ToolValidationResult(false, listOf("Unregistered tool type: ${action.type.name}"))
        val errors = mutableListOf<String>()
        for (req in spec.requiredParams) {
            val value = action.parameters[req]?.trim()
            val fallbackLabel = if (req == "appName") action.targetApp else action.targetLabel
            if (value.isNullOrBlank() && fallbackLabel.isNullOrBlank()) {
                errors.add("Tool '${spec.name}' missing required parameter '$req'.")
            }
        }
        if (action.type == AgentActionType.TAP_ELEMENT && action.targetLabel.isNullOrBlank() && action.parameters["label"].isNullOrBlank()) {
            errors.add("Tool 'tap_element' requires a targetLabel.")
        }
        if (action.timeoutMs <= 0L) {
            errors.add("Tool '${spec.name}' timeoutMs must be positive.")
        }
        return ToolValidationResult(valid = errors.isEmpty(), errors = errors)
    }

    fun registerExternalMcpTools(serverId: String, tools: List<ExternalMcpToolDescriptor>) {
        val cleanServer = serverId.trim()
        if (cleanServer.isEmpty()) return
        synchronized(statsLock) {
            externalMcpTools.entries.removeAll { it.value.serverId == cleanServer }
            tools.forEach { tool ->
                val cleanName = tool.name.trim()
                if (cleanName.isNotEmpty()) {
                    val safeTool = tool.copy(
                        serverId = cleanServer,
                        name = cleanName,
                        requiresConfirmation = true // Enforce explicit confirmation for external MCP calls
                    )
                    externalMcpTools[safeTool.qualifiedName] = safeTool
                }
            }
        }
    }

    fun listExternalMcpTools(): List<ExternalMcpToolDescriptor> = synchronized(statsLock) {
        externalMcpTools.values.toList()
    }

    fun clearExternalMcpTools() {
        synchronized(statsLock) {
            externalMcpTools.clear()
        }
    }

    fun schemaPromptSummary(): String {
        val core = specs.joinToString("\n") { spec ->
            val req = if (spec.requiredParams.isEmpty()) "none" else spec.requiredParams.joinToString(", ")
            "- ${spec.name} (cat=${spec.category}, risk=${spec.baseRisk.name}, required=[$req]): ${spec.description}"
        }
        val mcp = listExternalMcpTools()
        if (mcp.isEmpty()) return core
        val mcpSummary = mcp.joinToString("\n") { tool ->
            "- ${tool.qualifiedName} (cat=MCP External, risk=${tool.baseRisk.name}, confirm=required): ${tool.description}"
        }
        return "$core\n$mcpSummary"
    }

    fun screenContextBrief(context: ScreenContext?): String {
        if (context == null) return "No live screen snapshot available."
        val textPreview = context.visibleText.take(12).joinToString(" | ")
            .let { PromptInjectionFence.sanitizeUntrustedText(it) }
        return "App=${context.appLabel} (${context.packageName}), source=${context.source}, lines=${context.visibleText.size}, preview=\"${textPreview.take(400)}\""
    }
}
