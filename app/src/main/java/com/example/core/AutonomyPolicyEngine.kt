package com.example.core

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.RiskClassifier
import com.example.data.db.SecurityLogDao
import com.example.data.db.SecurityLogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * Explicit 4-level autonomy control for AM AI Core.
 * Defaults to LEVEL_2_CONFIRMED per platform safety policy.
 */
enum class AutonomyLevel(
    val levelNumber: Int,
    val shortLabel: String,
    val title: String,
    val description: String
) {
    LEVEL_1_ASSISTED(
        levelNumber = 1,
        shortLabel = "L1 Assisted",
        title = "Level 1 — Assisted",
        description = "AM AI explains and suggests plans only. You approve and trigger every step."
    ),
    LEVEL_2_CONFIRMED(
        levelNumber = 2,
        shortLabel = "L2 Confirmed",
        title = "Level 2 — Confirmed",
        description = "AM AI plans autonomously and executes after confirmation (safe default)."
    ),
    LEVEL_3_CONTROLLED_AUTONOMY(
        levelNumber = 3,
        shortLabel = "L3 Controlled",
        title = "Level 3 — Controlled Autonomy",
        description = "Low-risk read/navigation steps auto-run. Medium and high-risk actions still require confirmation."
    ),
    LEVEL_4_ADVANCED_AUTONOMY(
        levelNumber = 4,
        shortLabel = "L4 Advanced",
        title = "Level 4 — Advanced (Monitored)",
        description = "Approved multi-step low/medium workflows auto-run with continuous monitoring. High-risk, financial, and deletion actions always ask."
    );

    companion object {
        fun fromNumber(level: Int): AutonomyLevel =
            entries.firstOrNull { it.levelNumber == level } ?: LEVEL_2_CONFIRMED

        fun fromName(raw: String?): AutonomyLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LEVEL_2_CONFIRMED
    }
}

enum class AutonomyGateDecision {
    ALLOW_AUTO,
    REQUIRE_CONFIRMATION,
    SUGGEST_ONLY,
    HARD_BLOCK
}

data class AutonomyEvaluation(
    val decision: AutonomyGateDecision,
    val riskLevel: AgentRiskLevel,
    val autonomyLevel: AutonomyLevel,
    val reason: String,
    val isDuplicatePrevented: Boolean = false
)

data class CoreAuditEntry(
    val id: String,
    val eventType: String,
    val severity: String,
    val summary: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Centralized security, autonomy-level, financial/deletion guard, duplicate-execution
 * guard, and persistent audit logging engine for AM AI Core.
 */
class AutonomyPolicyEngine(
    private val securityLogDao: SecurityLogDao? = null,
    initialLevel: AutonomyLevel = AutonomyLevel.LEVEL_2_CONFIRMED,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _level = MutableStateFlow(initialLevel)
    val level: StateFlow<AutonomyLevel> = _level.asStateFlow()

    private val _emergencyHalted = MutableStateFlow(false)
    val emergencyHalted: StateFlow<Boolean> = _emergencyHalted.asStateFlow()

    private val _recentAudits = MutableStateFlow<List<CoreAuditEntry>>(emptyList())
    val recentAudits: StateFlow<List<CoreAuditEntry>> = _recentAudits.asStateFlow()

    private val recentExecutionFingerprints = LinkedHashMap<String, Long>()
    private val lock = Any()

    fun setLevel(newLevel: AutonomyLevel) {
        val prev = _level.value
        _level.value = newLevel
        recordAuditInMemory(
            eventType = "AUTONOMY_CHANGE",
            severity = if (newLevel == AutonomyLevel.LEVEL_4_ADVANCED_AUTONOMY) "WARNING" else "INFO",
            summary = "Autonomy changed ${prev.shortLabel} -> ${newLevel.shortLabel}",
            source = "AM_AI_CORE"
        )
    }

    fun triggerEmergencyStop(reason: String = "User emergency stop") {
        _emergencyHalted.value = true
        recordAuditInMemory(
            eventType = "EMERGENCY_STOP",
            severity = "CRITICAL",
            summary = PromptInjectionFence.redactSensitiveSecrets(reason).take(220),
            source = "AM_AI_CORE"
        )
    }

    fun clearEmergencyStop() {
        _emergencyHalted.value = false
        recordAuditInMemory(
            eventType = "EMERGENCY_CLEAR",
            severity = "INFO",
            summary = "Emergency stop cleared by user",
            source = "AM_AI_CORE"
        )
    }

    fun evaluateAction(
        action: AgentAction,
        confirmMediumRiskSetting: Boolean = true,
        dedupWindowMs: Long = 2_500L,
        isApprovedWorkflow: Boolean = false
    ): AutonomyEvaluation {
        val activeLevel = _level.value

        if (_emergencyHalted.value) {
            return AutonomyEvaluation(
                decision = AutonomyGateDecision.HARD_BLOCK,
                riskLevel = AgentRiskLevel.BLOCKED,
                autonomyLevel = activeLevel,
                reason = "Emergency Stop is active. Clear it before running actions."
            )
        }

        val combinedRaw = "${action.description} ${action.targetLabel.orEmpty()} ${action.parameters.values.joinToString(" ")}"
        val hardBlock = RiskClassifier.detectHardBlockReason(combinedRaw)
        if (hardBlock != null || action.type == AgentActionType.HARD_BLOCKED) {
            return AutonomyEvaluation(
                decision = AutonomyGateDecision.HARD_BLOCK,
                riskLevel = AgentRiskLevel.BLOCKED,
                autonomyLevel = activeLevel,
                reason = hardBlock ?: "Hard-blocked by AM AI safety policy."
            )
        }

        val risk = RiskClassifier.classifyAction(action)
        val isFinancialOrDestructive = FINANCIAL_OR_DELETION_REGEX.containsMatchIn(combinedRaw)
        val isHighRiskEffective = risk == AgentRiskLevel.HIGH || isFinancialOrDestructive

        if (risk == AgentRiskLevel.BLOCKED) {
            return AutonomyEvaluation(
                decision = AutonomyGateDecision.HARD_BLOCK,
                riskLevel = AgentRiskLevel.BLOCKED,
                autonomyLevel = activeLevel,
                reason = "Action classified as BLOCKED by RiskClassifier."
            )
        }

        // Duplicate-execution guard for mutating / external actions within a short window
        if (isMutatingAction(action.type)) {
            val fp = fingerprintAction(action)
            val now = nowMs()
            val duplicate = synchronized(lock) {
                pruneExpiredLocked(now, dedupWindowMs)
                val lastAt = recentExecutionFingerprints[fp]
                lastAt != null && (now - lastAt) < dedupWindowMs
            }
            if (duplicate) {
                return AutonomyEvaluation(
                    decision = AutonomyGateDecision.REQUIRE_CONFIRMATION,
                    riskLevel = AgentRiskLevel.HIGH,
                    autonomyLevel = activeLevel,
                    reason = "Duplicate action prevented within ${dedupWindowMs / 1000}s window.",
                    isDuplicatePrevented = true
                )
            }
        }

        if (activeLevel == AutonomyLevel.LEVEL_1_ASSISTED) {
            return AutonomyEvaluation(
                decision = AutonomyGateDecision.SUGGEST_ONLY,
                riskLevel = if (isHighRiskEffective) AgentRiskLevel.HIGH else risk,
                autonomyLevel = activeLevel,
                reason = "Level 1 (Assisted): review and trigger manually."
            )
        }

        if (isHighRiskEffective) {
            return AutonomyEvaluation(
                decision = AutonomyGateDecision.REQUIRE_CONFIRMATION,
                riskLevel = AgentRiskLevel.HIGH,
                autonomyLevel = activeLevel,
                reason = if (isFinancialOrDestructive) {
                    "Financial or destructive action always requires explicit confirmation."
                } else {
                    "High-risk action always requires explicit user confirmation."
                }
            )
        }

        return when (activeLevel) {
            AutonomyLevel.LEVEL_2_CONFIRMED -> {
                val requires = risk == AgentRiskLevel.MEDIUM || risk == AgentRiskLevel.LOW
                AutonomyEvaluation(
                    decision = if (requires) AutonomyGateDecision.REQUIRE_CONFIRMATION else AutonomyGateDecision.ALLOW_AUTO,
                    riskLevel = risk,
                    autonomyLevel = activeLevel,
                    reason = "Level 2 (Confirmed): plan ready for explicit approval."
                )
            }
            AutonomyLevel.LEVEL_3_CONTROLLED_AUTONOMY -> {
                if (risk == AgentRiskLevel.LOW) {
                    AutonomyEvaluation(
                        decision = AutonomyGateDecision.ALLOW_AUTO,
                        riskLevel = risk,
                        autonomyLevel = activeLevel,
                        reason = "Level 3 (Controlled): permitted low-risk action."
                    )
                } else {
                    AutonomyEvaluation(
                        decision = AutonomyGateDecision.REQUIRE_CONFIRMATION,
                        riskLevel = risk,
                        autonomyLevel = activeLevel,
                        reason = "Level 3 (Controlled): medium-risk action requires confirmation."
                    )
                }
            }
            AutonomyLevel.LEVEL_4_ADVANCED_AUTONOMY -> {
                val allowMedium = risk == AgentRiskLevel.MEDIUM && !confirmMediumRiskSetting && isApprovedWorkflow
                if (risk == AgentRiskLevel.LOW || allowMedium) {
                    AutonomyEvaluation(
                        decision = AutonomyGateDecision.ALLOW_AUTO,
                        riskLevel = risk,
                        autonomyLevel = activeLevel,
                        reason = "Level 4 (Advanced Monitored): permitted under continuous audit."
                    )
                } else {
                    AutonomyEvaluation(
                        decision = AutonomyGateDecision.REQUIRE_CONFIRMATION,
                        riskLevel = risk,
                        autonomyLevel = activeLevel,
                        reason = "Level 4 (Advanced): unapproved medium-risk action requires confirmation."
                    )
                }
            }
            AutonomyLevel.LEVEL_1_ASSISTED -> AutonomyEvaluation(
                decision = AutonomyGateDecision.SUGGEST_ONLY,
                riskLevel = risk,
                autonomyLevel = activeLevel,
                reason = "Level 1 (Assisted): suggestion only."
            )
        }
    }

    fun markActionDispatched(action: AgentAction) {
        if (!isMutatingAction(action.type)) return
        val fp = fingerprintAction(action)
        synchronized(lock) {
            recentExecutionFingerprints[fp] = nowMs()
        }
    }

    fun clearDuplicateHistory() {
        synchronized(lock) {
            recentExecutionFingerprints.clear()
        }
    }

    suspend fun logSecurityEvent(
        eventType: String,
        description: String,
        severity: String = "INFO",
        source: String = "AM_AI_CORE"
    ) {
        val redacted = PromptInjectionFence.redactSensitiveSecrets(description).take(400)
        recordAuditInMemory(eventType, severity, redacted, source)
        runCatching {
            securityLogDao?.insert(
                SecurityLogEntity(
                    timestamp = nowMs(),
                    eventType = eventType.take(40),
                    description = redacted,
                    severity = severity.take(16),
                    sourceAgent = source.take(40)
                )
            )
        }
    }

    fun recordAuditInMemory(
        eventType: String,
        severity: String,
        summary: String,
        source: String
    ) {
        val entry = CoreAuditEntry(
            id = "aud_${nowMs()}_${eventType.hashCode()}",
            eventType = eventType,
            severity = severity,
            summary = PromptInjectionFence.redactSensitiveSecrets(summary).take(260),
            source = source,
            timestamp = nowMs()
        )
        _recentAudits.value = (listOf(entry) + _recentAudits.value).take(40)
    }

    private fun isMutatingAction(type: AgentActionType): Boolean = when (type) {
        AgentActionType.SEND_MESSAGE,
        AgentActionType.PLACE_CALL,
        AgentActionType.SHARE_FILE,
        AgentActionType.CONFIRM,
        AgentActionType.TYPE_TEXT,
        AgentActionType.PASTE_TEXT,
        AgentActionType.LONG_PRESS -> true
        else -> false
    }

    private fun fingerprintAction(action: AgentAction): String {
        val raw = buildString {
            append(action.type.name)
            append('|')
            append(action.targetPackage.orEmpty())
            append('|')
            append(action.targetApp.orEmpty())
            append('|')
            append(action.targetLabel.orEmpty())
            append('|')
            action.parameters.entries.sortedBy { it.key }.forEach { (k, v) ->
                append(k).append('=').append(v.trim().lowercase()).append(';')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun pruneExpiredLocked(now: Long, windowMs: Long) {
        val iter = recentExecutionFingerprints.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (now - e.value > maxOf(windowMs * 4L, 10_000L)) {
                iter.remove()
            }
        }
    }

    companion object {
        private val FINANCIAL_OR_DELETION_REGEX = Regex(
            "(?i)\\b(?:pay|upi|bank\\s+transfer|send\\s+money|purchase|buy\\s+now|checkout|credit\\s+card|debit\\s+card|delete\\s+all|wipe|factory\\s+reset|uninstall|remove\\s+account|permanently\\s+delete)\\b"
        )
    }
}
