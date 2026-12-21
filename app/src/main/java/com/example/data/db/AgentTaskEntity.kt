package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val rawCommand: String,
    val language: String,
    val status: String,
    val activeApp: String,
    val resultSummary: String,
    val stepsJson: String,
    val stepCount: Int,
    val startedAt: Long,
    val finishedAt: Long
)
