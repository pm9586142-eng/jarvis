package com.example.agent.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

/**
 * Lightweight typed decision layer sitting between perception and the planner,
 * inspired by Freefall v0.5.0's fast classifier (`is for me?`, `done?`, `risky?`, `stale?`).
 */
data class DecisionQuery(
    val userUtterance: String,
    val activePackage: String = "",
    val previousAxHash: String = "",
    val currentAxHash: String = "",
    val lastActionSucceeded: Boolean = true,
    val candidateAction: AgentAction? = null
)

data class DecisionOutcome(
    val isForAgent: Boolean,
    val isDone: Boolean,
    val isRisky: Boolean,
    val isStalePlan: Boolean,
    val reason: String
)

object AgentDecisionEngine {
    private val DONE_RE = Regex("(?i)\\b(?:done|finished|complete|ho\\s+gaya|bas|thank\\s+you|thanks|that's\\s+all)\\b")
    private val NOT_FOR_AGENT_RE = Regex("(?i)^(?:hmm+|uh+|ah+|ok\\s+bye\\s+mom|hold\\s+on\\s+a\\s+sec)$")

    fun evaluate(query: DecisionQuery): DecisionOutcome {
        val text = query.userUtterance.trim()
        val isForAgent = text.isNotEmpty() && !NOT_FOR_AGENT_RE.matches(text)
        val isDone = text.isNotEmpty() && DONE_RE.matches(text)
        val isRisky = query.candidateAction?.let {
            val level = RiskClassifier.classifyAction(it)
            level == AgentRiskLevel.HIGH || level == AgentRiskLevel.BLOCKED
        } ?: false
        val isStale = query.previousAxHash.isNotBlank() &&
            query.currentAxHash.isNotBlank() &&
            query.previousAxHash == query.currentAxHash &&
            !query.lastActionSucceeded

        val reason = when {
            !isForAgent -> "Ignored filler or non-agent utterance."
            isDone -> "User indicated task is complete."
            isRisky -> "Candidate action classified HIGH/BLOCKED risk."
            isStale -> "Screen accessibility tree unchanged after prior action; replanning or pausing recommended."
            else -> "Proceed to planner or fast-path executor."
        }
        return DecisionOutcome(
            isForAgent = isForAgent,
            isDone = isDone,
            isRisky = isRisky,
            isStalePlan = isStale,
            reason = reason
        )
    }

    /**
     * Strict typed-text non-logging invariant (Freefall v0.5.0 security posture).
     * Never writes raw typed content into logs, history, JSONL, or UI traces.
     */
    fun formatTypedTextLog(rawText: String, fieldHint: String = ""): String {
        val length = rawText.length
        val hintLower = fieldHint.lowercase()
        val kind = when {
            hintLower.contains("pass") -> "password"
            hintLower.contains("otp") || hintLower.contains("code") -> "otp"
            hintLower.contains("pin") || hintLower.contains("cvv") -> "pin"
            hintLower.contains("search") -> "search"
            hintLower.contains("email") || rawText.contains("@") -> "email"
            rawText.isNotEmpty() && rawText.all { it.isDigit() || it == '+' || it == '-' || it == ' ' } -> "numeric"
            else -> "text"
        }
        return "[typed $length chars: $kind]"
    }
}

/**
 * Six-clock local timing telemetry (Freefall v0.5.0 benchmarks posture).
 * Zero remote telemetry — strictly stored in a bounded local ring buffer for JSONL export.
 */
data class SixClockTrace(
    val actionId: String,
    val actionKind: String,
    val observeMs: Long = 0L,
    val transportMs: Long = 0L,
    val inferenceMs: Long = 0L,
    val dispatchMs: Long = 0L,
    val appResponseMs: Long = 0L,
    val feedbackMs: Long = 0L,
    val recordedAtMs: Long = System.currentTimeMillis()
) {
    val totalMs: Long
        get() = observeMs + transportMs + inferenceMs + dispatchMs + appResponseMs + feedbackMs

    fun toJsonLine(): String = JSONObject()
        .put("actionId", actionId)
        .put("actionKind", actionKind)
        .put("observeMs", observeMs.coerceAtLeast(0L))
        .put("transportMs", transportMs.coerceAtLeast(0L))
        .put("inferenceMs", inferenceMs.coerceAtLeast(0L))
        .put("dispatchMs", dispatchMs.coerceAtLeast(0L))
        .put("appResponseMs", appResponseMs.coerceAtLeast(0L))
        .put("feedbackMs", feedbackMs.coerceAtLeast(0L))
        .put("totalMs", totalMs.coerceAtLeast(0L))
        .put("recordedAtMs", recordedAtMs)
        .toString()
}

object SixClockTelemetryBuffer {
    private const val MAX_ENTRIES = 120
    private val entries = ArrayDeque<SixClockTrace>()

    @Synchronized
    fun record(trace: SixClockTrace) {
        if (entries.size >= MAX_ENTRIES) entries.removeFirst()
        entries.addLast(trace)
    }

    @Synchronized
    fun snapshot(): List<SixClockTrace> = entries.toList()

    @Synchronized
    fun exportJsonl(): String = entries.joinToString("\n") { it.toJsonLine() }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}

data class ReadinessCheckItem(
    val id: String,
    val label: String,
    val ok: Boolean,
    val detail: String
)

data class AgentReadinessSnapshot(
    val overallReady: Boolean,
    val checks: List<ReadinessCheckItem>,
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        checks.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("ok", item.ok)
                    .put("detail", PromptInjectionFence.redactSensitiveSecrets(item.detail))
            )
        }
        return JSONObject()
            .put("overallReady", overallReady)
            .put("generatedAtMs", generatedAtMs)
            .put("checks", arr)
    }
}

/**
 * Ensures untrusted project/external MCP metadata cannot loosen safety gates,
 * disable confirmations, override dry-run defaults, or target non-HTTP(S) schemes.
 */
object ConfigSafetyFence {
    private val ALLOWED_SCHEMES = setOf("https", "http")

    fun isAllowedEndpointUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return false
        val scheme = clean.substringBefore("://", missingDelimiterValue = "").lowercase()
        return scheme in ALLOWED_SCHEMES && clean.contains("://")
    }

    fun enforceExternalToolPolicy(tool: ExternalMcpToolDescriptor): ExternalMcpToolDescriptor =
        tool.copy(
            description = PromptInjectionFence.sanitizeUntrustedText(tool.description).take(240),
            requiresConfirmation = true
        )

    fun buildReadinessSnapshot(
        accessibilityEnabled: Boolean,
        screenCaptureAllowed: Boolean,
        providerConfigured: Boolean,
        privacyGuardActive: Boolean = true,
        mcpServerCount: Int = 0
    ): AgentReadinessSnapshot {
        val checks = listOf(
            ReadinessCheckItem("accessibility", "Accessibility Service", accessibilityEnabled, if (accessibilityEnabled) "Ready" else "Disabled in Android Settings"),
            ReadinessCheckItem("screen_capture", "Privacy-Gated Screen Capture", screenCaptureAllowed, if (screenCaptureAllowed) "Consent granted" else "Awaiting user consent"),
            ReadinessCheckItem("planner_provider", "AI Planner Provider", providerConfigured, if (providerConfigured) "Configured (no keys exposed)" else "Configure backend provider or API key"),
            ReadinessCheckItem("privacy_guard", "Privacy & Typed-Text Fence", privacyGuardActive, "Active — sensitive screens blocked & typed text redacted"),
            ReadinessCheckItem("mcp_bridge", "External MCP Bridge", true, "$mcpServerCount server(s) registered (confirmation enforced)")
        )
        return AgentReadinessSnapshot(
            overallReady = accessibilityEnabled && providerConfigured && privacyGuardActive,
            checks = checks
        )
    }
}
