package com.example.agent.core

enum class AgentRiskLevel(val label: String) {
    LOW("Low Risk"),
    MEDIUM("Medium Risk"),
    HIGH("High Risk"),
    BLOCKED("Blocked")
}

enum class AgentLanguage(val label: String, val code: String) {
    ENGLISH("English", "en"),
    HINDI("Hindi", "hi"),
    HINGLISH("Hinglish", "hi-en")
}

enum class AgentTaskStatus(val label: String, val isTerminal: Boolean = false) {
    IDLE("Ready"),
    OBSERVING("Observing"),
    UNDERSTANDING("Understanding"),
    PLANNING("Planning"),
    VALIDATING("Validating"),
    AWAITING_CLARIFICATION("Needs Clarification"),
    AWAITING_CONFIRMATION("Awaiting Confirmation"),
    EXECUTING("Executing"),
    PAUSED("Paused"),
    PAUSED_BY_USER("Paused by User"),
    VERIFYING("Verifying"),
    RECOVERING("Recovering"),
    SUCCEEDED("Completed", isTerminal = true),
    UNVERIFIED("Unverified", isTerminal = true),
    FAILED("Failed", isTerminal = true),
    CANCELLED("Cancelled", isTerminal = true)
}

enum class AgentActionType {
    OPEN_APP,
    TAP_ELEMENT,
    LONG_PRESS,
    TYPE_TEXT,
    SCROLL,
    SWIPE,
    NAVIGATE_BACK,
    NAVIGATE_HOME,
    OPEN_NOTIFICATIONS,
    SELECT_CONTACT,
    SEARCH,
    READ_VISIBLE_TEXT,
    COPY_TEXT,
    PASTE_TEXT,
    WAIT_FOR_SCREEN,
    CONFIRM,
    SHARE_FILE,
    PLACE_CALL,
    SEND_MESSAGE,
    OPEN_FILE_PICKER,
    SUMMARIZE_CONTENT,
    HARD_BLOCKED
}

enum class StepVerificationStatus {
    PENDING,
    RUNNING,
    VERIFIED,
    UNVERIFIED,
    AWAITING_USER,
    BLOCKED,
    SKIPPED,
    FAILED
}

data class AgentAction(
    val id: String,
    val type: AgentActionType,
    val description: String,
    val targetApp: String? = null,
    val targetPackage: String? = null,
    val targetLabel: String? = null,
    val parameters: Map<String, String> = emptyMap(),
    val requiredPermissions: List<String> = emptyList(),
    val timeoutMs: Long = 10_000L,
    val riskLevel: AgentRiskLevel = AgentRiskLevel.LOW,
    val expectedResult: String = "",
    val verificationStrategy: String = "screen_change_or_intent",
    val failureHandling: String = "retry_then_report"
)

data class AgentStepRecord(
    val action: AgentAction,
    val status: StepVerificationStatus = StepVerificationStatus.PENDING,
    val startedAt: Long = 0L,
    val finishedAt: Long = 0L,
    val detail: String = "",
    val verificationNote: String = "",
    val retryCount: Int = 0,
    val errorCode: String? = null,
    val errorKind: AgentErrorKind? = null
) {
    val durationMs: Long
        get() = if (startedAt > 0L && finishedAt >= startedAt) finishedAt - startedAt else 0L
}

data class AgentDisambiguationCandidate(
    val id: String,
    val title: String,
    val subtitle: String,
    val value: String,
    val appPackage: String? = null,
    val metadata: Map<String, String> = emptyMap()
)

data class AgentConfirmationRequest(
    val actionId: String,
    val riskLevel: AgentRiskLevel,
    val appLabel: String,
    val recipientOrTarget: String,
    val exactContent: String,
    val summary: String,
    val editableContent: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class AgentSettings(
    val agentEnabled: Boolean = true,
    val confirmMediumRisk: Boolean = true,
    val visualOcrConsent: Boolean = false,
    val voiceFeedbackEnabled: Boolean = true,
    val useCloudPlanning: Boolean = false,
    val liveNotificationEnabled: Boolean = true,
    val maxStepsPerTask: Int = 12,
    val stepTimeoutMs: Long = 10_000L,
    val maxRetriesPerStep: Int = 2,
    val syncHistoryToBackend: Boolean = false,
    val ollamaBaseUrl: String = "",
    val ollamaModel: String = "llama3.2:3b",
    val autonomyLevelNumber: Int = 2, // Level 2 — Confirmed (safe default)
    val routingPolicyName: String = "LOCAL_FIRST"
)

data class AgentPendingDialogPrompt(
    val slot: String, // e.g., "message_body", "recipient"
    val question: String,
    val partialIntent: String,
    val collectedEntities: Map<String, String> = emptyMap()
)

data class AgentTaskState(
    val taskId: String = "",
    val rawCommand: String = "",
    val language: AgentLanguage = AgentLanguage.ENGLISH,
    val status: AgentTaskStatus = AgentTaskStatus.IDLE,
    val activeAppLabel: String = "",
    val activePackage: String = "",
    val currentScreenSummary: String = "No active screen snapshot yet.",
    val steps: List<AgentStepRecord> = emptyList(),
    val pendingCandidates: List<AgentDisambiguationCandidate> = emptyList(),
    val pendingCandidateQuestion: String? = null,
    val pendingConfirmation: AgentConfirmationRequest? = null,
    val pendingFollowUp: AgentPendingDialogPrompt? = null,
    val resultSummary: String? = null,
    val lastError: String? = null,
    val lastErrorKind: AgentErrorKind? = null,
    val planSource: String = "rules",
    val planConfidence: Float = 1.0f,
    val activeCheckpointId: String? = null,
    val isUntrustedContentPresent: Boolean = false,
    val startedAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val isActive: Boolean
        get() = status == AgentTaskStatus.OBSERVING ||
            status == AgentTaskStatus.UNDERSTANDING ||
            status == AgentTaskStatus.PLANNING ||
            status == AgentTaskStatus.VALIDATING ||
            status == AgentTaskStatus.EXECUTING ||
            status == AgentTaskStatus.VERIFYING ||
            status == AgentTaskStatus.RECOVERING
}

data class AgentExecutionOutcome(
    val ok: Boolean,
    val message: String,
    val code: String? = null,
    val errorKind: AgentErrorKind? = null,
    val missingPermission: String? = null,
    val candidates: List<AgentDisambiguationCandidate> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val extractedText: String? = null,
    val targetAppOpened: String? = null,
    val verifiedByObservation: Boolean = false
)
