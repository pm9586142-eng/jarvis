package com.example.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Resumable on-device checkpoint for paused/interrupted autonomous agent tasks.
 * Never persists passwords, OTPs, or raw screenshots.
 */
@Entity(tableName = "agent_checkpoints")
data class AgentCheckpointEntity(
    @PrimaryKey val taskId: String,
    val rawCommand: String,
    val language: String,
    val stepIndex: Int,
    val planJson: String,
    val activeApp: String,
    val pauseReason: String,
    val updatedAt: Long
)

/**
 * Episodic execution trace recording outcomes, timing, and typed failure classes
 * for transparent reliability analytics and future planning context.
 */
@Entity(tableName = "agent_episodes")
data class AgentEpisodeEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val appPackage: String,
    val commandSummary: String,
    val status: String,
    val errorKind: String,
    val planSource: String,
    val durationMs: Long,
    val verifiedSteps: Int,
    val totalSteps: Int,
    val timestamp: Long
)

/**
 * User-inspectable, versioned learned workflow distilled from verified successful runs.
 * Can be toggled off, deleted, or completely wiped by the user at any time.
 */
@Entity(tableName = "agent_learned_workflows")
data class AgentLearnedWorkflowEntity(
    @PrimaryKey val id: String,
    val triggerNormalized: String,
    val displayTitle: String,
    val targetPackage: String,
    val stepsJson: String,
    val successCount: Int,
    val failureCount: Int,
    val confidence: Float,
    val enabled: Boolean,
    val lastUsedAt: Long
)

@Dao
interface AgentCheckpointDao {
    @Query("SELECT * FROM agent_checkpoints ORDER BY updatedAt DESC LIMIT 5")
    fun observeCheckpoints(): Flow<List<AgentCheckpointEntity>>

    @Query("SELECT * FROM agent_checkpoints WHERE taskId = :taskId LIMIT 1")
    suspend fun getByTaskId(taskId: String): AgentCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AgentCheckpointEntity)

    @Query("DELETE FROM agent_checkpoints WHERE taskId = :taskId")
    suspend fun deleteByTaskId(taskId: String)

    @Query("DELETE FROM agent_checkpoints")
    suspend fun clearAll()
}

@Dao
interface AgentEpisodeDao {
    @Query("SELECT * FROM agent_episodes ORDER BY timestamp DESC LIMIT 40")
    fun observeRecentEpisodes(): Flow<List<AgentEpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AgentEpisodeEntity)

    @Query("DELETE FROM agent_episodes")
    suspend fun clearAll()
}

@Dao
interface AgentLearnedWorkflowDao {
    @Query("SELECT * FROM agent_learned_workflows ORDER BY confidence DESC, lastUsedAt DESC LIMIT 30")
    fun observeWorkflows(): Flow<List<AgentLearnedWorkflowEntity>>

    @Query("SELECT * FROM agent_learned_workflows WHERE triggerNormalized = :trigger LIMIT 1")
    suspend fun findByTrigger(trigger: String): AgentLearnedWorkflowEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AgentLearnedWorkflowEntity)

    @Query("UPDATE agent_learned_workflows SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM agent_learned_workflows WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM agent_learned_workflows")
    suspend fun clearAll()
}
