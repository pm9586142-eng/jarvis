package com.example.core

import com.example.agent.core.AgentMemoryManager
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentToolRegistry
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.RiskClassifier
import com.example.agent.observation.ScreenContext
import com.example.agent.planning.AgentIntent
import com.example.agent.planning.AgentNluEngine
import com.example.agent.planning.TaskPlan
import com.example.agents.JarvisLanguage
import com.example.ai.BrainIntent
import com.example.ai.DetectedBrainLanguage
import com.example.ai.JarvisBrainEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Bounded reasoning budget preventing runaway planning or infinite retry loops.
 */
data class ReasoningBudget(
    val maxSteps: Int = 12,
    val maxReplans: Int = 2,
    val maxLatencyMs: Long = 20_000L
)

/**
 * Concise, user-safe reasoning summary owned by AM AI Core.
 * Deliberately excludes private chain-of-thought; surfaces only decisions, plans, and confidence.
 */
data class CoreDecisionRecord(
    val requestId: String,
    val inputSummary: String,
    val detectedLanguage: DetectedBrainLanguage,
    val brainIntent: BrainIntent,
    val isFollowUp: Boolean,
    val isActionableAgentTask: Boolean,
    val resolvedObjective: String,
    val selectedTools: List<String>,
    val confidence: Float,
    val highestRisk: AgentRiskLevel,
    val autonomyLevel: AutonomyLevel,
    val engineId: String,
    val conciseExplanation: String,
    val completionCriteria: List<String>,
    val budget: ReasoningBudget,
    val timestamp: Long = System.currentTimeMillis()
)

data class CoreEvaluationResult(
    val passed: Boolean,
    val verifiedRatio: Float,
    val confidenceAdjusted: Float,
    val shouldReplan: Boolean,
    val summary: String
)

data class AMCoreStatusSnapshot(
    val version: String = CORE_VERSION,
    val healthy: Boolean = true,
    val activeAutonomyLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_CONFIRMED,
    val emergencyHalted: Boolean = false,
    val registeredToolsCount: Int = AgentToolRegistry.specs.size,
    val totalDecisions: Int = 0,
    val activeEngineLabel: String = "AM Deterministic Engine",
    val routingPolicy: ModelRoutingPolicy = ModelRoutingPolicy.LOCAL_FIRST,
    val lastDecisionSummary: String = "Idle — ready for local-first reasoning.",
    val lastConfidence: Float = 1.0f,
    val lastUpdatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CORE_VERSION = "1.0.0"
    }
}

/**
 * AM AI CORE — Central Independent Intelligence Engine.
 * Coordinates language detection, intent recognition, pronoun/context resolution,
 * bounded task planning, tool selection, autonomy policy, self-evaluation, and model routing
 * across chat, voice, and autonomous Android agent workflows.
 */
class AMCoreEngine(
    val modelRuntime: ModelRuntimeRegistry,
    val autonomyPolicy: AutonomyPolicyEngine,
    private val agentMemoryManager: AgentMemoryManager = AgentMemoryManager(),
    private val defaultBudget: ReasoningBudget = ReasoningBudget()
) {
    private val _status = MutableStateFlow(AMCoreStatusSnapshot())
    val status: StateFlow<AMCoreStatusSnapshot> = _status.asStateFlow()

    private val _lastDecision = MutableStateFlow<CoreDecisionRecord?>(null)
    val lastDecision: StateFlow<CoreDecisionRecord?> = _lastDecision.asStateFlow()

    private var totalDecisions = 0

    fun analyzeAndDecide(
        rawInput: String,
        selectedLanguage: JarvisLanguage = JarvisLanguage.ENGLISH,
        hasConversationHistory: Boolean = false,
        screenContext: ScreenContext? = null,
        memoryHints: List<String> = emptyList(),
        budget: ReasoningBudget = defaultBudget
    ): CoreDecisionRecord {
        val safeInput = PromptInjectionFence.sanitizeUntrustedText(rawInput).trim()
        val analysis = JarvisBrainEngine.analyzePrompt(safeInput, selectedLanguage, hasConversationHistory)
        // Resolve references/pronouns against short-term agent context
        val (resolvedRecipient, _) = agentMemoryManager.resolvePronounRecipient(null)
        val (resolvedFile, _) = agentMemoryManager.resolvePronounFile(null)
        val parsedAgent = AgentNluEngine.parse(
            rawInput = safeInput,
            memory = agentMemoryManager
        )

        val isActionable = isActionableAgentCommand(safeInput, parsedAgent.intent)
        val selectedTools = selectToolsForIntent(parsedAgent.intent, safeInput)
        val hardBlock = RiskClassifier.detectHardBlockReason(rawInput)
        val highestRisk = when {
            hardBlock != null -> AgentRiskLevel.BLOCKED
            selectedTools.any { it == "send_message" || it == "place_call" || it == "share_file" } -> AgentRiskLevel.HIGH
            selectedTools.any { it == "long_press" || it == "paste_text" } -> AgentRiskLevel.MEDIUM
            else -> AgentRiskLevel.LOW
        }

        val resolvedObjective = buildString {
            append(safeInput.take(180))
            if (analysis.isFollowUp && !resolvedRecipient.isNullOrBlank()) {
                append(" [ctx:$resolvedRecipient]")
            } else if (analysis.isFollowUp && !resolvedFile.isNullOrBlank()) {
                append(" [file:$resolvedFile]")
            }
            if (memoryHints.isNotEmpty()) {
                append(" [mem:${memoryHints.size}]")
            }
        }

        val confidence = if (hardBlock != null) {
            0.99f
        } else {
            val base = if (isActionable) parsedAgent.confidence else 0.84f
            val screenBoost = if (screenContext != null) 0.04f else 0f
            val memBoost = if (memoryHints.isNotEmpty()) 0.03f else 0f
            (base + screenBoost + memBoost).coerceIn(0.25f, 0.99f)
        }

        val runtimeSnap = modelRuntime.refreshSnapshot()
        val criteria = buildCompletionCriteria(isActionable, selectedTools, hardBlock != null)
        val conciseExplanation = when {
            hardBlock != null -> "Blocked by safety policy: $hardBlock."
            isActionable -> "Recognized actionable ${parsedAgent.intent.name.lowercase()} task; routed via ${autonomyPolicy.level.value.shortLabel} (${selectedTools.size} tool${if (selectedTools.size == 1) "" else "s"})."
            else -> "Recognized ${analysis.intent.label} query in ${analysis.detectedLanguage.label}; using ${runtimeSnap.activeEngineLabel}."
        }

        val decision = CoreDecisionRecord(
            requestId = "dec_${UUID.randomUUID().toString().take(8)}",
            inputSummary = PromptInjectionFence.redactSensitiveSecrets(safeInput).take(140),
            detectedLanguage = analysis.detectedLanguage,
            brainIntent = analysis.intent,
            isFollowUp = analysis.isFollowUp,
            isActionableAgentTask = isActionable && hardBlock == null,
            resolvedObjective = resolvedObjective,
            selectedTools = selectedTools,
            confidence = confidence,
            highestRisk = highestRisk,
            autonomyLevel = autonomyPolicy.level.value,
            engineId = runtimeSnap.activeEngineId,
            conciseExplanation = conciseExplanation,
            completionCriteria = criteria,
            budget = budget
        )

        totalDecisions += 1
        _lastDecision.value = decision
        autonomyPolicy.recordAuditInMemory(
            eventType = "CORE_DECISION",
            severity = if (hardBlock != null) "WARNING" else "INFO",
            summary = "${decision.requestId}: ${decision.conciseExplanation}",
            source = "AM_AI_CORE"
        )
        refreshStatus(runtimeSnap, decision)
        return decision
    }

    /**
     * Bounded post-execution self-evaluation to decide whether to accept, warn, or replan.
     * Never claims completion unless steps were genuinely verified.
     */
    fun evaluateExecutionOutcome(
        plan: TaskPlan,
        verifiedSteps: Int,
        failedSteps: Int,
        replansUsed: Int,
        budget: ReasoningBudget = defaultBudget
    ): CoreEvaluationResult {
        val total = plan.steps.size.coerceAtLeast(1)
        val ratio = verifiedSteps.toFloat() / total.toFloat()
        val passed = failedSteps == 0 && verifiedSteps == plan.steps.size && plan.steps.isNotEmpty()
        val shouldReplan = failedSteps > 0 && replansUsed < budget.maxReplans
        val adjustedConfidence = (plan.confidence * (0.4f + 0.6f * ratio)).coerceIn(0.05f, 0.99f)
        val summary = when {
            passed -> "All ${plan.steps.size} planned step(s) verified."
            shouldReplan -> "Partial progress ($verifiedSteps/$total verified, $failedSteps failed). Replan budget available (${replansUsed + 1}/${budget.maxReplans})."
            failedSteps > 0 -> "Stopped honestly: $verifiedSteps/$total verified, $failedSteps failed (replan budget exhausted)."
            else -> "Completed with unverified steps ($verifiedSteps/$total verified)."
        }
        return CoreEvaluationResult(
            passed = passed,
            verifiedRatio = ratio,
            confidenceAdjusted = adjustedConfidence,
            shouldReplan = shouldReplan,
            summary = summary
        )
    }

    fun refreshStatus(
        runtimeSnap: ModelRuntimeSnapshot = modelRuntime.snapshot.value,
        decision: CoreDecisionRecord? = _lastDecision.value
    ) {
        _status.value = AMCoreStatusSnapshot(
            version = AMCoreStatusSnapshot.CORE_VERSION,
            healthy = !autonomyPolicy.emergencyHalted.value,
            activeAutonomyLevel = autonomyPolicy.level.value,
            emergencyHalted = autonomyPolicy.emergencyHalted.value,
            registeredToolsCount = AgentToolRegistry.specs.size,
            totalDecisions = totalDecisions,
            activeEngineLabel = runtimeSnap.activeEngineLabel,
            routingPolicy = runtimeSnap.policy,
            lastDecisionSummary = decision?.conciseExplanation ?: "Idle — ready for local-first reasoning.",
            lastConfidence = decision?.confidence ?: 1.0f,
            lastUpdatedAt = System.currentTimeMillis()
        )
    }

    private fun isActionableAgentCommand(input: String, intent: AgentIntent): Boolean {
        if (intent == AgentIntent.UNKNOWN || intent == AgentIntent.BLOCKED) return false
        if (intent != AgentIntent.CLARIFY_NEEDED) return true
        val lower = input.lowercase()
        val actionVerbs = listOf(
            "open ", "launch ", "search ", "find ", "send ", "message ", "msg ", "call ",
            "read screen", "scan screen", "scroll ", "swipe ", "go back", "go home",
            "share ", "file ", "pdf", "kholo", "bhejo", "dhoondo", "padho", "summarize screen"
        )
        return actionVerbs.any { lower.contains(it) }
    }

    private fun selectToolsForIntent(intent: AgentIntent, rawInput: String): List<String> {
        val lower = rawInput.lowercase()
        return when (intent) {
            AgentIntent.OPEN_APP -> listOf("open_app")
            AgentIntent.SEARCH_IN_APP,
            AgentIntent.INSTAGRAM_SEARCH_ACCOUNT -> listOf("open_app", "search")
            AgentIntent.WHATSAPP_SEARCH_CONTACT -> listOf("select_contact", "open_app")
            AgentIntent.WHATSAPP_SEND_MESSAGE,
            AgentIntent.INSTAGRAM_SEND_DM -> listOf("select_contact", "open_app", "send_message")
            AgentIntent.WHATSAPP_CALL -> listOf("select_contact", "place_call")
            AgentIntent.WHATSAPP_READ_UNREAD,
            AgentIntent.INSTAGRAM_READ_PROFILE,
            AgentIntent.INSTAGRAM_READ_DMS,
            AgentIntent.READ_SCREEN -> listOf("read_visible_text")
            AgentIntent.FILE_SEARCH -> listOf("open_file_picker")
            AgentIntent.FILE_SUMMARIZE -> listOf("open_file_picker", "summarize_content")
            AgentIntent.FILE_SHARE_TO_APP -> listOf("open_file_picker", "share_file")
            AgentIntent.TAP_ELEMENT -> listOf("tap_element")
            AgentIntent.LONG_PRESS_ELEMENT -> listOf("long_press")
            AgentIntent.TYPE_TEXT -> listOf("type_text")
            AgentIntent.SCROLL -> listOf("scroll")
            AgentIntent.SWIPE -> listOf("swipe")
            AgentIntent.NAVIGATE_BACK -> listOf("navigate_back")
            AgentIntent.NAVIGATE_HOME -> listOf("navigate_home")
            AgentIntent.OPEN_NOTIFICATIONS -> listOf("open_notifications")
            AgentIntent.COPY_TEXT -> listOf("copy_text")
            AgentIntent.PASTE_TEXT -> listOf("paste_text")
            else -> buildList {
                if (lower.contains("open ") || lower.contains("kholo")) add("open_app")
                if (lower.contains("search") || lower.contains("dhoondo")) add("search")
                if (lower.contains("read screen") || lower.contains("padho")) add("read_visible_text")
            }
        }
    }

    private fun buildCompletionCriteria(
        isActionable: Boolean,
        tools: List<String>,
        isBlocked: Boolean
    ): List<String> = when {
        isBlocked -> listOf("Action must be refused and logged in security audit.")
        !isActionable -> listOf("Response matches user language and cites only verified facts.")
        tools.isEmpty() -> listOf("Clarify missing target or app before acting.")
        else -> tools.map { tool ->
            val strat = AgentToolRegistry.specForName(tool)?.verificationStrategy ?: "observed_result"
            "$tool -> $strat"
        }
    }
}
