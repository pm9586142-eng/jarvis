package com.example.agent.core

import com.example.agent.planning.TaskPlan
import com.example.data.db.AgentCheckpointDao
import com.example.data.db.AgentCheckpointEntity
import com.example.data.db.AgentEpisodeDao
import com.example.data.db.AgentEpisodeEntity
import com.example.data.db.AgentLearnedWorkflowDao
import com.example.data.db.AgentLearnedWorkflowEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.util.UUID

/**
 * Repository coordinating on-device checkpoints, episodic memory, and verified
 * learned workflows. Strictly redacts secrets before storage.
 */
class AgentLearningStore(
    private val checkpointDao: AgentCheckpointDao? = null,
    private val episodeDao: AgentEpisodeDao? = null,
    private val workflowDao: AgentLearnedWorkflowDao? = null
) {
    val checkpoints: Flow<List<AgentCheckpointEntity>> =
        checkpointDao?.observeCheckpoints() ?: emptyFlow()

    val recentEpisodes: Flow<List<AgentEpisodeEntity>> =
        episodeDao?.observeRecentEpisodes() ?: emptyFlow()

    val learnedWorkflows: Flow<List<AgentLearnedWorkflowEntity>> =
        workflowDao?.observeWorkflows() ?: emptyFlow()

    suspend fun saveCheckpoint(
        taskId: String,
        rawCommand: String,
        language: AgentLanguage,
        stepIndex: Int,
        plan: TaskPlan,
        activeApp: String,
        pauseReason: String
    ) {
        val dao = checkpointDao ?: return
        if (taskId.isBlank()) return
        dao.upsert(
            AgentCheckpointEntity(
                taskId = taskId,
                rawCommand = PromptInjectionFence.redactSensitiveSecrets(rawCommand).take(240),
                language = language.code,
                stepIndex = stepIndex.coerceAtLeast(0),
                planJson = plan.toJson(),
                activeApp = activeApp.take(80),
                pauseReason = PromptInjectionFence.redactSensitiveSecrets(pauseReason).take(200),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun loadCheckpoint(taskId: String): AgentCheckpointEntity? =
        checkpointDao?.getByTaskId(taskId)

    suspend fun deleteCheckpoint(taskId: String) {
        checkpointDao?.deleteByTaskId(taskId)
    }

    suspend fun recordEpisode(state: AgentTaskState) {
        val dao = episodeDao ?: return
        if (state.taskId.isBlank()) return
        val verifiedCount = state.steps.count { it.status == StepVerificationStatus.VERIFIED }
        val duration = if (state.startedAt > 0L && state.updatedAt >= state.startedAt) {
            state.updatedAt - state.startedAt
        } else {
            0L
        }
        dao.insert(
            AgentEpisodeEntity(
                id = "ep_${UUID.randomUUID().toString().take(8)}",
                taskId = state.taskId,
                appPackage = state.activePackage.take(100),
                commandSummary = PromptInjectionFence.redactSensitiveSecrets(state.rawCommand).take(160),
                status = state.status.name,
                errorKind = state.lastErrorKind?.name.orEmpty(),
                planSource = state.planSource,
                durationMs = duration,
                verifiedSteps = verifiedCount,
                totalSteps = state.steps.size,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordWorkflowOutcome(
        rawCommand: String,
        plan: TaskPlan,
        targetPackage: String,
        succeeded: Boolean
    ) {
        val dao = workflowDao ?: return
        val normalized = normalizeTrigger(rawCommand)
        if (normalized.length < 4 || plan.steps.isEmpty()) return
        // Avoid auto-learning sensitive/high-risk message payloads directly
        val containsHighRiskBody = plan.steps.any { it.action.type == AgentActionType.SEND_MESSAGE || it.action.type == AgentActionType.PLACE_CALL }
        if (containsHighRiskBody) return

        val existing = dao.findByTrigger(normalized)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val sCount = existing.successCount + if (succeeded) 1 else 0
            val fCount = existing.failureCount + if (succeeded) 0 else 1
            val total = (sCount + fCount).coerceAtLeast(1)
            val conf = (sCount.toFloat() / total.toFloat()).coerceIn(0.1f, 0.99f)
            dao.upsert(
                existing.copy(
                    successCount = sCount,
                    failureCount = fCount,
                    confidence = conf,
                    lastUsedAt = now
                )
            )
        } else if (succeeded) {
            dao.upsert(
                AgentLearnedWorkflowEntity(
                    id = "wf_${UUID.randomUUID().toString().take(8)}",
                    triggerNormalized = normalized,
                    displayTitle = PromptInjectionFence.redactSensitiveSecrets(rawCommand).take(80),
                    targetPackage = targetPackage.take(100),
                    stepsJson = plan.toJson(),
                    successCount = 1,
                    failureCount = 0,
                    confidence = 0.85f,
                    enabled = true,
                    lastUsedAt = now
                )
            )
        }
    }

    suspend fun findMatchingWorkflow(rawCommand: String): AgentLearnedWorkflowEntity? {
        val dao = workflowDao ?: return null
        val existing = dao.findByTrigger(normalizeTrigger(rawCommand)) ?: return null
        return if (existing.enabled && existing.confidence >= 0.6f) existing else null
    }

    suspend fun setWorkflowEnabled(id: String, enabled: Boolean) {
        workflowDao?.setEnabled(id, enabled)
    }

    suspend fun deleteWorkflow(id: String) {
        workflowDao?.deleteById(id)
    }

    suspend fun clearAllLearningData() {
        checkpointDao?.clearAll()
        episodeDao?.clearAll()
        workflowDao?.clearAll()
    }

    companion object {
        fun normalizeTrigger(raw: String): String =
            PromptInjectionFence.redactSensitiveSecrets(raw)
                .trim()
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .take(120)
    }
}
