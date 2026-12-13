package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun getAllActive(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<SavedPlaceEntity>

    @Query("SELECT * FROM saved_places WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): SavedPlaceEntity?

    @Query(
        "SELECT * FROM saved_places WHERE isDeleted = 0 AND " +
            "((:placeId != '' AND placeId = :placeId) OR " +
            "(ABS(latitude - :lat) < 0.0002 AND ABS(longitude - :lng) < 0.0002 AND LOWER(title) = LOWER(:title))) " +
            "LIMIT 1"
    )
    suspend fun findActiveMatch(placeId: String, lat: Double, lng: Double, title: String): SavedPlaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedPlaceEntity): Long

    @Update
    suspend fun update(entity: SavedPlaceEntity)

    @Query("UPDATE saved_places SET isDeleted = 1, syncStatus = 'PENDING_DELETE', updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE saved_places SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markSynced(id: Long)
}
