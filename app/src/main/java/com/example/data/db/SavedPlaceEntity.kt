package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

object SavedPlaceSyncStatus {
    const val PENDING_UPSERT = "PENDING_UPSERT"
    const val PENDING_DELETE = "PENDING_DELETE"
    const val SYNCED = "SYNCED"
}

fun generateSavedPlaceSyncId(): String =
    "place_${UUID.randomUUID().toString().replace("-", "")}"

@Entity(
    tableName = "saved_places",
    indices = [Index(value = ["syncId"], unique = true)]
)
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val syncId: String = generateSavedPlaceSyncId(),
    val placeId: String = "",
    val title: String,
    val address: String = "",
    val category: String = "Place",
    val latitude: Double,
    val longitude: Double,
    val googleMapsUri: String = "",
    val rating: Double? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val isDeleted: Boolean = false,
    val syncStatus: String = SavedPlaceSyncStatus.PENDING_UPSERT
)
