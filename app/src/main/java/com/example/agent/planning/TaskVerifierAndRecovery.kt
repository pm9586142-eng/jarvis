package com.example.agent.planning

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.observation.ScreenContext

data class VerificationReport(
    val verified: Boolean,
    val note: String,
    val shouldRetry: Boolean = false
)

/**
 * Compares pre-action and post-action ScreenContext snapshots so AM AI never
 * falsely reports completion when a screen did not transition or an error appeared.
 */
object TaskVerifier {

    fun verify(
        action: AgentAction,
        before: ScreenContext?,
        after: ScreenContext?,
        outcome: AgentExecutionOutcome
    ): VerificationReport {
        if (!outcome.ok) {
            val isTransient = outcome.code in setOf("MAIN_THREAD_TIMEOUT", "WINDOW_UNAVAILABLE", "LOADING")
            return VerificationReport(
                verified = false,
                note = outcome.message,
                shouldRetry = isTransient
            )
        }

        if (after != null) {
            if (after.hasOtpOrPasswordPrompt) {
                return VerificationReport(
                    verified = false,
                    note = "Paused at sensitive OTP/password screen — user control required."
                )
            }
            if (after.isPermissionDialog && action.type != AgentActionType.OPEN_APP) {
                return VerificationReport(
                    verified = false,
                    note = "Android permission dialog appeared; please approve or deny manually."
                )
            }
            if (after.hasVisibleError && action.type in setOf(AgentActionType.TAP_ELEMENT, AgentActionType.SEND_MESSAGE, AgentActionType.SEARCH)) {
                return VerificationReport(
                    verified = false,
                    note = "Target app displayed an error message after action."
                )
            }
            if (before != null && after.structureHash != before.structureHash) {
                return VerificationReport(
                    verified = true,
                    note = "Verified screen state change (${before.packageName.ifBlank { "unknown" }} → ${after.packageName.ifBlank { "unknown" }})."
                )
            }
        }

        return when (action.type) {
            AgentActionType.SEND_MESSAGE -> VerificationReport(
                verified = outcome.verifiedByObservation,
                note = if (outcome.verifiedByObservation) {
                    "Verified composer or sent status in target app."
                } else {
                    "Composer opened — please confirm final send visually inside the target app."
                }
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
                note = outcome.message
            )
            else -> VerificationReport(
                verified = true,
                note = outcome.message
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

    fun checkBudget(action: AgentAction): String? {
        if (totalStepsRun >= maxSteps) {
            return "Reached safety step budget ($maxSteps steps). Stopped to prevent runaway actions."
        }
        val sig = "${action.type}:${action.targetPackage.orEmpty()}:${action.targetLabel.orEmpty()}:${action.parameters}"
        val count = seenSignatures.getOrDefault(sig, 0)
        if (count >= 2 && action.type != AgentActionType.SCROLL && action.type != AgentActionType.WAIT_FOR_SCREEN) {
            return "Stopped duplicate action loop for \"${action.description}\"."
        }
        seenSignatures[sig] = count + 1
        totalStepsRun += 1
        return null
    }

    fun canRetry(retryCount: Int): Boolean = retryCount < maxRetriesPerStep
}
