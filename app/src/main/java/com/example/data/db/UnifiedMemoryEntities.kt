package com.example.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Vector-ready unified memory table supporting all 8 AM AI memory categories,
 * TTL expiration, user approval flags, versioning, soft-delete tombstones, and sync status.
 */
@Entity(
    tableName = "unified_memories",
    indices = [
        Index(value = ["syncId"], unique = true),
        Index(value = ["category"]),
        Index(value = ["expiresAtMillis"]),
        Index(value = ["deleted"])
    ]
)
data class UnifiedMemoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val syncId: String,
    val memoryKey: String,
    /**
     * One of: SHORT_TERM, LONG_TERM, TASK, WORKFLOW, APP_CONTEXT, KNOWLEDGE, PREFERENCE, EXECUTION_HISTORY
     */
    val category: String,
    val content: String,
    val source: String = "USER", // USER | EXTRACTED | SYSTEM | WORKFLOW
    val importance: Int = 3, // 1..5
    val userApproved: Boolean = true,
    val version: Int = 1,
    val embeddingModel: String = "",
    val embeddingBlob: ByteArray? = null,
    val expiresAtMillis: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val syncStatus: String = "LOCAL_ONLY" // LOCAL_ONLY | PENDING_SYNC | SYNCED
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is UnifiedMemoryEntity) return false
        return id == other.id &&
            syncId == other.syncId &&
            memoryKey == other.memoryKey &&
            category == other.category &&
            content == other.content &&
            source == other.source &&
            importance == other.importance &&
            userApproved == other.userApproved &&
            version == other.version &&
            embeddingModel == other.embeddingModel &&
            expiresAtMillis == other.expiresAtMillis &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt &&
            deleted == other.deleted &&
            syncStatus == other.syncStatus
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + syncId.hashCode()
        result = 31 * result + memoryKey.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + version
        result = 31 * result + deleted.hashCode()
        return result
    }
}

@Dao
interface UnifiedMemoryDao {
    @Query("SELECT * FROM unified_memories WHERE deleted = 0 ORDER BY importance DESC, updatedAt DESC")
    fun observeAllActive(): Flow<List<UnifiedMemoryEntity>>

    @Query("SELECT * FROM unified_memories WHERE deleted = 0 ORDER BY importance DESC, updatedAt DESC")
    suspend fun getAllActive(): List<UnifiedMemoryEntity>

    @Query("SELECT * FROM unified_memories WHERE deleted = 0 AND category = :category ORDER BY importance DESC, updatedAt DESC")
    fun observeByCategory(category: String): Flow<List<UnifiedMemoryEntity>>

    @Query("SELECT * FROM unified_memories WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): UnifiedMemoryEntity?

    @Query("SELECT * FROM unified_memories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UnifiedMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UnifiedMemoryEntity): Long

    @Query("UPDATE unified_memories SET deleted = 1, syncStatus = 'PENDING_SYNC', updatedAt = :now WHERE id = :id")
    suspend fun softDeleteById(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM unified_memories WHERE expiresAtMillis IS NOT NULL AND expiresAtMillis <= :now")
    suspend fun purgeExpired(now: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM unified_memories WHERE category = :category")
    suspend fun wipeCategory(category: String)

    @Query("DELETE FROM unified_memories")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM unified_memories WHERE deleted = 0")
    suspend fun activeCount(): Int
}
