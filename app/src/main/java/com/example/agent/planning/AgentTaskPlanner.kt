package com.example.agent.planning

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentPermissionChecker
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.RiskClassifier
import com.example.agent.applications.ApplicationCatalog
import java.util.UUID

data class ActionGraph(
    val planId: String,
    val summary: String,
    val actions: List<AgentAction>
)

/**
 * Generates explicit multi-step ActionGraphs with unique IDs, permissions,
 * timeouts, risk levels, and post-condition verification strategies.
 */
object AgentTaskPlanner {

    private fun newActionId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().take(8)}"

    fun buildPlan(parsed: ParsedAgentCommand, defaultTimeoutMs: Long = 10_000L): ActionGraph {
        val actions = when (parsed.intent) {
            AgentIntent.BLOCKED -> listOf(
                AgentAction(
                    id = newActionId("blk"),
                    type = AgentActionType.HARD_BLOCKED,
                    description = "Blocked unsafe operation: ${parsed.blockedReason}",
                    riskLevel = AgentRiskLevel.BLOCKED,
                    expectedResult = "Refuse safely without executing.",
                    verificationStrategy = "policy_guard"
                )
            )

            AgentIntent.WHATSAPP_SEARCH_CONTACT -> listOf(
                openAppStep("WhatsApp", defaultTimeoutMs),
                AgentAction(
                    id = newActionId("wa_srch"),
                    type = AgentActionType.SELECT_CONTACT,
                    description = "Search WhatsApp contact \"${parsed.recipient ?: parsed.query.orEmpty()}\"",
                    targetApp = parsed.targetApp ?: "WhatsApp",
                    targetPackage = ApplicationCatalog.packageForName(parsed.targetApp ?: "WhatsApp"),
                    targetLabel = parsed.recipient ?: parsed.query,
                    parameters = mapOf("query" to (parsed.recipient ?: parsed.query.orEmpty())),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_CONTACTS),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW,
                    expectedResult = "Matching contacts listed or disambiguated.",
                    verificationStrategy = "candidate_list_or_chat_open"
                )
            )

            AgentIntent.WHATSAPP_SEND_MESSAGE -> {
                val appLabel = parsed.targetApp ?: "WhatsApp"
                val recipient = parsed.recipient.orEmpty()
                val body = parsed.messageBody.orEmpty()
                listOf(
                    AgentAction(
                        id = newActionId("wa_sel"),
                        type = AgentActionType.SELECT_CONTACT,
                        description = "Resolve recipient \"$recipient\" for $appLabel",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = recipient,
                        parameters = mapOf("query" to recipient),
                        requiredPermissions = listOf(AgentPermissionChecker.PERM_CONTACTS),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.LOW,
                        expectedResult = "Unique recipient verified before preparing message."
                    ),
                    AgentAction(
                        id = newActionId("wa_msg"),
                        type = AgentActionType.SEND_MESSAGE,
                        description = "Prepare and send $appLabel message to $recipient",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = recipient,
                        parameters = mapOf("recipient" to recipient, "body" to body, "channel" to "whatsapp"),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.HIGH,
                        expectedResult = "Message composer opened and confirmed send result verified.",
                        verificationStrategy = "visible_composer_or_sent_indicator"
                    )
                )
            }

            AgentIntent.WHATSAPP_CALL -> {
                val appLabel = parsed.targetApp ?: "WhatsApp"
                val recipient = parsed.recipient.orEmpty()
                listOf(
                    AgentAction(
                        id = newActionId("wa_csel"),
                        type = AgentActionType.SELECT_CONTACT,
                        description = "Resolve contact \"$recipient\" for call",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = recipient,
                        parameters = mapOf("query" to recipient),
                        requiredPermissions = listOf(AgentPermissionChecker.PERM_CONTACTS),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.LOW,
                        expectedResult = "Unique contact selected before calling."
                    ),
                    AgentAction(
                        id = newActionId("wa_call"),
                        type = AgentActionType.PLACE_CALL,
                        description = "Open $appLabel call interface for $recipient",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = recipient,
                        parameters = mapOf("recipient" to recipient, "channel" to "whatsapp"),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.HIGH,
                        expectedResult = "Call interface opened cleanly (answer state not assumed).",
                        verificationStrategy = "call_screen_launched"
                    )
                )
            }

            AgentIntent.WHATSAPP_READ_UNREAD -> listOf(
                AgentAction(
                    id = newActionId("wa_unread"),
                    type = AgentActionType.READ_VISIBLE_TEXT,
                    description = "Read accessible WhatsApp notifications/visible messages (OTP-redacted)",
                    targetApp = parsed.targetApp ?: "WhatsApp",
                    targetPackage = ApplicationCatalog.packageForName(parsed.targetApp ?: "WhatsApp"),
                    parameters = mapOf("mode" to "unread_summary"),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW,
                    expectedResult = "Visible authorized message lines extracted."
                ),
                AgentAction(
                    id = newActionId("wa_sum"),
                    type = AgentActionType.SUMMARIZE_CONTENT,
                    description = "Summarize visible WhatsApp messages locally",
                    targetApp = parsed.targetApp ?: "WhatsApp",
                    parameters = mapOf("topic" to "WhatsApp messages"),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW,
                    expectedResult = "Concise OTP-safe summary presented."
                )
            )

            AgentIntent.INSTAGRAM_SEARCH_ACCOUNT,
            AgentIntent.INSTAGRAM_READ_PROFILE -> {
                val query = parsed.recipient ?: parsed.query.orEmpty()
                val steps = mutableListOf(
                    openAppStep("Instagram", defaultTimeoutMs),
                    AgentAction(
                        id = newActionId("ig_srch"),
                        type = AgentActionType.SEARCH,
                        description = "Search Instagram for \"$query\"",
                        targetApp = "Instagram",
                        targetPackage = ApplicationCatalog.packageForName("Instagram"),
                        targetLabel = query,
                        parameters = mapOf("query" to query, "mode" to "instagram_profile"),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.LOW,
                        expectedResult = "Instagram search results or matching profile visible."
                    )
                )
                if (parsed.openProfileAndSummarize || parsed.intent == AgentIntent.INSTAGRAM_READ_PROFILE) {
                    steps.add(
                        AgentAction(
                            id = newActionId("ig_read"),
                            type = AgentActionType.READ_VISIBLE_TEXT,
                            description = "Read publicly visible Instagram profile details",
                            targetApp = "Instagram",
                            targetPackage = ApplicationCatalog.packageForName("Instagram"),
                            parameters = mapOf("mode" to "instagram_profile_read"),
                            requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                            timeoutMs = defaultTimeoutMs,
                            riskLevel = AgentRiskLevel.LOW,
                            expectedResult = "Public bio, name, and handle captured without bypassing privacy."
                        )
                    )
                    steps.add(
                        AgentAction(
                            id = newActionId("ig_sum"),
                            type = AgentActionType.SUMMARIZE_CONTENT,
                            description = "Summarize visible Instagram profile information",
                            targetApp = "Instagram",
                            parameters = mapOf("topic" to "Instagram profile $query"),
                            timeoutMs = defaultTimeoutMs,
                            riskLevel = AgentRiskLevel.LOW,
                            expectedResult = "Honest summary of visible public info."
                        )
                    )
                }
                steps
            }

            AgentIntent.INSTAGRAM_SEND_DM -> {
                val recipient = parsed.recipient.orEmpty()
                val body = parsed.messageBody.orEmpty()
                listOf(
                    openAppStep("Instagram", defaultTimeoutMs),
                    AgentAction(
                        id = newActionId("ig_dm"),
                        type = AgentActionType.SEND_MESSAGE,
                        description = "Prepare and send Instagram DM to $recipient",
                        targetApp = "Instagram",
                        targetPackage = ApplicationCatalog.packageForName("Instagram"),
                        targetLabel = recipient,
                        parameters = mapOf("recipient" to recipient, "body" to body, "channel" to "instagram"),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.HIGH,
                        expectedResult = "Instagram DM composer opened; send confirmed and checked."
                    )
                )
            }

            AgentIntent.INSTAGRAM_READ_DMS -> listOf(
                AgentAction(
                    id = newActionId("ig_dms"),
                    type = AgentActionType.READ_VISIBLE_TEXT,
                    description = "Read accessible visible Instagram DMs",
                    targetApp = "Instagram",
                    targetPackage = ApplicationCatalog.packageForName("Instagram"),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                ),
                AgentAction(
                    id = newActionId("ig_dmsum"),
                    type = AgentActionType.SUMMARIZE_CONTENT,
                    description = "Summarize visible Instagram DMs locally",
                    targetApp = "Instagram",
                    parameters = mapOf("topic" to "Instagram DMs"),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.FILE_SEARCH -> listOf(
                AgentAction(
                    id = newActionId("file_pick"),
                    type = AgentActionType.OPEN_FILE_PICKER,
                    description = "Open Android document picker to locate ${parsed.fileQuery ?: "document"}",
                    targetApp = "Files",
                    targetLabel = parsed.fileQuery ?: "document",
                    parameters = mapOf("query" to parsed.fileQuery.orEmpty(), "mode" to "search"),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW,
                    expectedResult = "Scoped-storage document picker launched (zero broad storage permissions)."
                )
            )

            AgentIntent.FILE_SUMMARIZE -> listOf(
                AgentAction(
                    id = newActionId("file_sum_pick"),
                    type = AgentActionType.OPEN_FILE_PICKER,
                    description = "Select document to summarize via Android SAF",
                    targetApp = "Files",
                    targetLabel = parsed.fileQuery ?: "document",
                    parameters = mapOf("query" to parsed.fileQuery.orEmpty(), "mode" to "summarize"),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                ),
                AgentAction(
                    id = newActionId("file_sum"),
                    type = AgentActionType.SUMMARIZE_CONTENT,
                    description = "Summarize selected document locally",
                    targetApp = "Files",
                    parameters = mapOf("topic" to (parsed.fileQuery ?: "document")),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.FILE_SHARE_TO_APP -> {
                val appLabel = parsed.targetApp ?: "WhatsApp"
                val recipient = parsed.recipient.orEmpty()
                val fileLabel = parsed.fileQuery ?: "PDF"
                listOf(
                    AgentAction(
                        id = newActionId("file_sh_pick"),
                        type = AgentActionType.OPEN_FILE_PICKER,
                        description = "Verify or select $fileLabel via Android SAF",
                        targetApp = "Files",
                        targetLabel = fileLabel,
                        parameters = mapOf("query" to fileLabel, "mode" to "share"),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.LOW
                    ),
                    AgentAction(
                        id = newActionId("file_share"),
                        type = AgentActionType.SHARE_FILE,
                        description = "Share $fileLabel via $appLabel${if (recipient.isNotBlank()) " to $recipient" else ""}",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = recipient.ifBlank { fileLabel },
                        parameters = mapOf("recipient" to recipient, "file" to fileLabel),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.HIGH,
                        expectedResult = "Share sheet opened after explicit user confirmation."
                    )
                )
            }

            AgentIntent.OPEN_APP -> listOf(openAppStep(parsed.targetApp.orEmpty(), defaultTimeoutMs))

            AgentIntent.SEARCH_IN_APP -> {
                val appLabel = parsed.targetApp ?: "Chrome"
                val q = parsed.query.orEmpty()
                listOf(
                    AgentAction(
                        id = newActionId("app_srch"),
                        type = AgentActionType.SEARCH,
                        description = "Open $appLabel and search \"$q\"",
                        targetApp = appLabel,
                        targetPackage = ApplicationCatalog.packageForName(appLabel),
                        targetLabel = q,
                        parameters = mapOf("query" to q),
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = AgentRiskLevel.LOW,
                        expectedResult = "$appLabel opened with search query \"$q\"."
                    )
                )
            }

            AgentIntent.READ_SCREEN -> listOf(
                AgentAction(
                    id = newActionId("scr_read"),
                    type = AgentActionType.READ_VISIBLE_TEXT,
                    description = "Observe active screen elements and visible text",
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                ),
                AgentAction(
                    id = newActionId("scr_sum"),
                    type = AgentActionType.SUMMARIZE_CONTENT,
                    description = "Summarize visible screen content",
                    parameters = mapOf("topic" to "current screen"),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.TAP_ELEMENT -> listOf(
                AgentAction(
                    id = newActionId("tap"),
                    type = AgentActionType.TAP_ELEMENT,
                    description = "Tap \"${parsed.query.orEmpty()}\"",
                    targetLabel = parsed.query,
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.LONG_PRESS_ELEMENT -> listOf(
                AgentAction(
                    id = newActionId("lpress"),
                    type = AgentActionType.LONG_PRESS,
                    description = "Long-press \"${parsed.query.orEmpty()}\"",
                    targetLabel = parsed.query,
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.MEDIUM
                )
            )

            AgentIntent.TYPE_TEXT -> listOf(
                AgentAction(
                    id = newActionId("type"),
                    type = AgentActionType.TYPE_TEXT,
                    description = "Type text into focused field",
                    parameters = mapOf("text" to parsed.messageBody.orEmpty()),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.SCROLL -> listOf(
                AgentAction(
                    id = newActionId("scroll"),
                    type = AgentActionType.SCROLL,
                    description = "Scroll ${parsed.direction ?: "down"}",
                    parameters = mapOf("direction" to (parsed.direction ?: "down")),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.SWIPE -> listOf(
                AgentAction(
                    id = newActionId("swipe"),
                    type = AgentActionType.SWIPE,
                    description = "Swipe ${parsed.direction ?: "up"}",
                    parameters = mapOf("direction" to (parsed.direction ?: "up")),
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.NAVIGATE_BACK -> listOf(
                AgentAction(
                    id = newActionId("back"),
                    type = AgentActionType.NAVIGATE_BACK,
                    description = "Press system Back",
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.NAVIGATE_HOME -> listOf(
                AgentAction(
                    id = newActionId("home"),
                    type = AgentActionType.NAVIGATE_HOME,
                    description = "Return to Android Home screen",
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.OPEN_NOTIFICATIONS -> listOf(
                AgentAction(
                    id = newActionId("notif"),
                    type = AgentActionType.OPEN_NOTIFICATIONS,
                    description = "Open notification shade",
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.COPY_TEXT -> listOf(
                AgentAction(
                    id = newActionId("copy"),
                    type = AgentActionType.COPY_TEXT,
                    description = "Copy visible focused text to clipboard",
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.LOW
                )
            )

            AgentIntent.PASTE_TEXT -> listOf(
                AgentAction(
                    id = newActionId("paste"),
                    type = AgentActionType.PASTE_TEXT,
                    description = "Paste clipboard text into focused field",
                    requiredPermissions = listOf(AgentPermissionChecker.PERM_ACCESSIBILITY),
                    timeoutMs = defaultTimeoutMs,
                    riskLevel = AgentRiskLevel.MEDIUM
                )
            )

            AgentIntent.CLARIFY_NEEDED, AgentIntent.UNKNOWN -> emptyList()
        }

        val classified = actions.map { it.copy(riskLevel = RiskClassifier.classifyAction(it)) }
        val summary = when {
            classified.isEmpty() -> "No executable device plan matched that request."
            else -> "${classified.size}-step plan: ${classified.joinToString(" → ") { it.description }}"
        }
        return ActionGraph(
            planId = "plan_${UUID.randomUUID().toString().take(8)}",
            summary = summary,
            actions = classified
        )
    }

    private fun openAppStep(appName: String, timeoutMs: Long): AgentAction {
        val label = appName.ifBlank { "requested app" }
        return AgentAction(
            id = newActionId("open"),
            type = AgentActionType.OPEN_APP,
            description = "Open $label",
            targetApp = label,
            targetPackage = ApplicationCatalog.packageForName(label),
            parameters = mapOf("appName" to label),
            timeoutMs = timeoutMs,
            riskLevel = AgentRiskLevel.LOW,
            expectedResult = "$label launched to foreground.",
            verificationStrategy = "package_or_intent_ok"
        )
    }
}
