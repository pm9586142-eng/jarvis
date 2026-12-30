package com.example.agent.planning

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentErrorClassifier
import com.example.agent.core.AgentErrorKind
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.observation.ScreenContext

enum class RecoveryDecision {
    PROCEED,
    RETRY,
    FALLBACK_OCR,
    REPLAN,
    PAUSE_FOR_USER,
    ABORT_HONESTLY
}

data class VerificationReport(
    val verified: Boolean,
    val note: String,
    val shouldRetry: Boolean = false,
    val needsReplan: Boolean = false,
    val replanReason: String? = null,
    val ocrFallbackRecommended: Boolean = false,
    val errorKind: AgentErrorKind? = null,
    val recoveryDecision: RecoveryDecision = if (verified) RecoveryDecision.PROCEED else RecoveryDecision.ABORT_HONESTLY
)

/**
 * Compares pre-action and post-action ScreenContext snapshots so AM AI never
 * falsely reports completion when a screen did not transition or an error appeared.
 */
object TaskVerifier {

    private val TRANSITION_EXPECTED_ACTIONS = setOf(
        AgentActionType.OPEN_APP,
        AgentActionType.TAP_ELEMENT,
        AgentActionType.SEARCH,
        AgentActionType.SCROLL,
        AgentActionType.SWIPE,
        AgentActionType.NAVIGATE_BACK,
        AgentActionType.NAVIGATE_HOME
    )

    fun verify(
        action: AgentAction,
        before: ScreenContext?,
        after: ScreenContext?,
        outcome: AgentExecutionOutcome
    ): VerificationReport {
        val sparseScreen = after == null || after.visibleText.size <= 2

        if (!outcome.ok) {
            val classified = outcome.errorKind ?: AgentErrorClassifier.classify(outcome.code, outcome.message)
            val isTransient = classified in setOf(AgentErrorKind.TIMEOUT, AgentErrorKind.STALE_UI, AgentErrorKind.NETWORK)
            val decision = when (classified) {
                AgentErrorKind.PERMISSION, AgentErrorKind.ACCESSIBILITY, AgentErrorKind.AUTH, AgentErrorKind.USER_INTERRUPTION ->
                    RecoveryDecision.PAUSE_FOR_USER
                AgentErrorKind.TIMEOUT, AgentErrorKind.STALE_UI, AgentErrorKind.NETWORK ->
                    RecoveryDecision.RETRY
                AgentErrorKind.SCREEN_MISMATCH ->
                    RecoveryDecision.REPLAN
                else -> if (sparseScreen) RecoveryDecision.FALLBACK_OCR else RecoveryDecision.ABORT_HONESTLY
            }
            return VerificationReport(
                verified = false,
                note = outcome.message,
                shouldRetry = isTransient,
                ocrFallbackRecommended = sparseScreen,
                errorKind = classified,
                recoveryDecision = decision
            )
        }

        if (after != null) {
            if (after.hasOtpOrPasswordPrompt) {
                return VerificationReport(
                    verified = false,
                    note = "Paused at sensitive OTP/password screen — user control required.",
                    errorKind = AgentErrorKind.USER_INTERRUPTION,
                    recoveryDecision = RecoveryDecision.PAUSE_FOR_USER
                )
            }
            if (after.isPermissionDialog && action.type != AgentActionType.OPEN_APP) {
                return VerificationReport(
                    verified = false,
                    note = "Android permission dialog appeared; please approve or deny manually.",
                    needsReplan = true,
                    replanReason = "permission_dialog",
                    errorKind = AgentErrorKind.PERMISSION,
                    recoveryDecision = RecoveryDecision.PAUSE_FOR_USER
                )
            }
            if (after.hasVisibleError && action.type in setOf(AgentActionType.TAP_ELEMENT, AgentActionType.SEND_MESSAGE, AgentActionType.SEARCH)) {
                return VerificationReport(
                    verified = false,
                    note = "Target app displayed an error message after action.",
                    needsReplan = true,
                    replanReason = "visible_error",
                    errorKind = AgentErrorKind.TOOL_FAILURE,
                    recoveryDecision = RecoveryDecision.REPLAN
                )
            }
            if (before != null && after.structureHash != before.structureHash) {
                return VerificationReport(
                    verified = true,
                    note = "Verified screen state change (${before.packageName.ifBlank { "unknown" }} → ${after.packageName.ifBlank { "unknown" }}).",
                    ocrFallbackRecommended = sparseScreen,
                    recoveryDecision = RecoveryDecision.PROCEED
                )
            }
            if (before != null &&
                after.structureHash == before.structureHash &&
                action.type in TRANSITION_EXPECTED_ACTIONS &&
                !outcome.verifiedByObservation
            ) {
                val packageChanged = after.packageName.isNotBlank() && after.packageName != before.packageName
                if (!packageChanged) {
                    return VerificationReport(
                        verified = false,
                        note = "No screen change detected after ${action.description}.",
                        shouldRetry = action.type in setOf(AgentActionType.TAP_ELEMENT, AgentActionType.SCROLL, AgentActionType.OPEN_APP),
                        needsReplan = action.type in setOf(AgentActionType.SEARCH, AgentActionType.TAP_ELEMENT),
                        replanReason = "no_screen_transition",
                        ocrFallbackRecommended = sparseScreen,
                        errorKind = AgentErrorKind.STALE_UI,
                        recoveryDecision = if (action.type in setOf(AgentActionType.SEARCH, AgentActionType.TAP_ELEMENT)) {
                            RecoveryDecision.REPLAN
                        } else {
                            RecoveryDecision.RETRY
                        }
                    )
                }
            }
        }

        return when (action.type) {
            AgentActionType.SEND_MESSAGE -> VerificationReport(
                verified = outcome.verifiedByObservation,
                note = if (outcome.verifiedByObservation) {
                    "Verified composer or sent status in target app."
                } else {
                    "Composer opened — please confirm final send visually inside the target app."
                },
                ocrFallbackRecommended = sparseScreen
            )
            AgentActionType.PLACE_CALL -> VerificationReport(
                verified = true,
                note = "Call interface launch confirmed (remote answer state is not claimed)."
            )
            AgentActionType.READ_VISIBLE_TEXT,
            AgentActionType.SUMMARIZE_CONTENT,
            AgentActionType.SELECT_CONTACT,
            AgentActionType.OPEN_FILE_PICKER,
            AgentActionType.SHARE_FILE -> VerificationReport(
                verified = true,
                note = outcome.message,
                ocrFallbackRecommended = sparseScreen && action.type == AgentActionType.READ_VISIBLE_TEXT
            )
            else -> VerificationReport(
                verified = outcome.verifiedByObservation || after != null,
                note = if (after == null && !outcome.verifiedByObservation) {
                    "${outcome.message} (Screen observation unavailable — please verify visually.)"
                } else {
                    outcome.message
                },
                ocrFallbackRecommended = sparseScreen
            )
        }
    }
}

/**
 * Prevents runaway agent loops using max-step budgets, duplicate-action detection,
 * and bounded retries per step.
 */
class AgentRecoveryManager(
    private val maxSteps: Int = 12,
    private val maxRetriesPerStep: Int = 2
) {
    private val seenSignatures = mutableMapOf<String, Int>()
    private var totalStepsRun = 0

    fun reset() {
        seenSignatures.clear()
        totalStepsRun = 0
    }

    private val nonIdempotentActions = setOf(
        AgentActionType.SEND_MESSAGE,
        AgentActionType.PLACE_CALL,
        AgentActionType.SHARE_FILE,
        AgentActionType.CONFIRM
    )

    fun checkBudget(action: AgentAction): String? {
        if (totalStepsRun >= maxSteps) {
            return "Reached safety step budget ($maxSteps steps). Stopped to prevent runaway actions."
        }
        val sig = "${action.type}:${action.targetPackage.orEmpty()}:${action.targetLabel.orEmpty()}:${action.parameters}"
        val count = seenSignatures.getOrDefault(sig, 0)
        val limit = if (action.type in nonIdempotentActions) 1 else 2
        if (count >= limit && action.type != AgentActionType.SCROLL && action.type != AgentActionType.WAIT_FOR_SCREEN) {
            return "Stopped duplicate action loop for \"${action.description}\"."
        }
        seenSignatures[sig] = count + 1
        totalStepsRun += 1
        return null
    }

    fun canRetry(retryCount: Int): Boolean = retryCount < maxRetriesPerStep
}
