package com.example.core

import com.example.data.db.AgentEpisodeEntity
import com.example.data.db.AgentLearnedWorkflowEntity

data class FailurePatternStat(
    val errorKind: String,
    val count: Int,
    val recommendation: String
)

data class WorkflowEvaluationReport(
    val totalEpisodes: Int,
    val succeededEpisodes: Int,
    val overallSuccessRate: Float,
    val topFailurePatterns: List<FailurePatternStat>,
    val eligibleForPromotion: List<String>,
    val needsReviewWorkflows: List<String>,
    val recommendations: List<String>,
    val selfModificationAllowed: Boolean = false
)

/**
 * Controlled improvement & evaluation engine for AM AI.
 * Analyzes verified outcomes and failure traces without ever rewriting source code,
 * altering security policies, or promoting unverified workflows automatically.
 */
object WorkflowEvaluationEngine {
    const val MIN_RUNS_FOR_PROMOTION = 3
    const val MIN_SUCCESS_RATE_FOR_PROMOTION = 0.75f

    fun evaluate(
        episodes: List<AgentEpisodeEntity>,
        workflows: List<AgentLearnedWorkflowEntity>
    ): WorkflowEvaluationReport {
        val total = episodes.size
        val succeeded = episodes.count { it.status == "SUCCEEDED" }
        val rate = if (total == 0) 1.0f else succeeded.toFloat() / total.toFloat()

        val failureCounts = episodes
            .filter { it.status != "SUCCEEDED" && it.errorKind.isNotBlank() }
            .groupingBy { it.errorKind }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (kind, count) ->
                FailurePatternStat(
                    errorKind = kind,
                    count = count,
                    recommendation = recommendationForFailure(kind)
                )
            }

        val eligible = workflows.filter { wf ->
            val runs = wf.successCount + wf.failureCount
            val wfRate = if (runs == 0) 0f else wf.successCount.toFloat() / runs.toFloat()
            wf.enabled && runs >= MIN_RUNS_FOR_PROMOTION && wfRate >= MIN_SUCCESS_RATE_FOR_PROMOTION
        }.map { it.displayTitle }

        val needsReview = workflows.filter { wf ->
            val runs = wf.successCount + wf.failureCount
            val wfRate = if (runs == 0) 1f else wf.successCount.toFloat() / runs.toFloat()
            runs >= 2 && wfRate < 0.5f
        }.map { it.displayTitle }

        val recommendations = buildList {
            if (total == 0) {
                add("Run tasks to build real reliability statistics and verified workflow templates.")
            } else if (rate < 0.65f) {
                add("Overall task success is ${(rate * 100).toInt()}%. Stay on Level 2 (Confirmed) until top failure causes are resolved.")
            }
            failureCounts.firstOrNull()?.let { top ->
                add("Most frequent failure: ${top.errorKind} (${top.count}x) — ${top.recommendation}")
            }
            if (needsReview.isNotEmpty()) {
                add("${needsReview.size} learned workflow(s) fell below 50% success and should be reviewed or disabled.")
            }
            if (eligible.isNotEmpty()) {
                add("${eligible.size} workflow(s) met reliability criteria (>=3 runs, >=75% success) for user-approved reuse.")
            }
        }

        return WorkflowEvaluationReport(
            totalEpisodes = total,
            succeededEpisodes = succeeded,
            overallSuccessRate = rate,
            topFailurePatterns = failureCounts,
            eligibleForPromotion = eligible,
            needsReviewWorkflows = needsReview,
            recommendations = recommendations,
            selfModificationAllowed = false
        )
    }

    private fun recommendationForFailure(errorKind: String): String = when (errorKind.uppercase()) {
        "PERMISSION" -> "Verify Contacts/Notification permissions before running."
        "ACCESSIBILITY" -> "Ensure AM AI Accessibility Service is active in Android Settings."
        "STALE_UI", "SCREEN_MISMATCH" -> "Re-observe active screen before tapping or typing."
        "TIMEOUT" -> "Increase step timeout slightly or retry when app finishes loading."
        "NETWORK" -> "Switch to Local-First or Offline-Only model policy when connection drops."
        "MODEL" -> "Keep deterministic rules fallback active or configure a healthy local model."
        "USER_INTERRUPTION" -> "Resume safely from saved checkpoint."
        else -> "Review last step detail and confirm parameters before retrying."
    }
}
