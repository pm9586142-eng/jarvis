package com.example.data.sync

import android.content.Context
import com.example.R
import com.example.data.db.AgentTaskEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.SavedPlaceEntity
import com.example.data.db.TaskEntity
import com.example.features.VoiceMacro
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class CloudSyncStatus {
    SIGNED_OUT,
    IDLE,
    SYNCING,
    SYNCED,
    PENDING,
    ERROR
}

data class CloudSyncUiState(
    val status: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    val activeUid: String? = null,
    val lastSyncedAtMillis: Long? = null,
    val syncedTaskCount: Int = 0,
    val syncedNoteCount: Int = 0,
    val syncedMemoryCount: Int = 0,
    val syncedMacroCount: Int = 0,
    val syncedAgentTaskCount: Int = 0,
    val errorMessage: String? = null
)

class FirestoreCloudSyncRepository(
    private val dbProvider: () -> FirebaseFirestore?
) {
    constructor(context: Context) : this({
        try {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        } catch (_: Throwable) {
            null
        }
    })

    constructor(firestore: FirebaseFirestore) : this({ firestore })

    private fun dbOrNull(): FirebaseFirestore? = dbProvider()

    fun observeTasksFlow(uid: String): Flow<List<TaskEntity>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/tasks"
        return db.collection("users").document(uid).collection("tasks")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreTaskDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toTaskEntity(dto, uid)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    fun observeNotesFlow(uid: String): Flow<List<NoteEntity>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/notes"
        return db.collection("users").document(uid).collection("notes")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreNoteDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toNoteEntity(dto)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    fun observeMemoriesFlow(uid: String): Flow<List<Pair<MemoryEntity, Boolean>>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/memories"
        return db.collection("users").document(uid).collection("memories")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreMemoryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toMemoryEntity(dto)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    fun observeMacrosFlow(uid: String): Flow<List<VoiceMacro>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/macros"
        return db.collection("users").document(uid).collection("macros")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreMacroDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toVoiceMacro(dto)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    fun observeSavedPlacesFlow(uid: String): Flow<List<SavedPlaceEntity>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/savedPlaces"
        return db.collection("users").document(uid).collection("savedPlaces")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreSavedPlaceDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toSavedPlaceEntity(dto)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    fun observeAgentTasksFlow(uid: String): Flow<List<Pair<AgentTaskEntity, Boolean>>> {
        val db = dbOrNull() ?: return kotlinx.coroutines.flow.emptyFlow()
        val path = "users/$uid/agentTasks"
        return db.collection("users").document(uid).collection("agentTasks")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreAgentTaskDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toAgentTaskEntity(dto)
                }
            }
            .catch { cause ->
                if (cause is CancellationException && cause !is FirebaseFirestoreException) {
                    throw cause
                }
                FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path)
                throw cause
            }
    }

    suspend fun touchUserSyncHeartbeat(uid: String, displayName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val docId = FirestoreDocMapper.sanitizeDocId(uid, "user")
            val path = "users/$docId"
            val docRef = db.collection("users").document(docId)
            val cleanName = displayName.trim().take(100).ifBlank { "AM AI User" }
            var op = OperationType.GET
            try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    op = OperationType.CREATE
                    docRef.set(
                        mapOf(
                            "userId" to docId,
                            "displayName" to cleanName,
                            "lastSyncAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    op = OperationType.UPDATE
                    docRef.update(
                        mapOf(
                            "displayName" to cleanName,
                            "lastSyncAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun upsertTask(uid: String, task: TaskEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val docId = FirestoreDocMapper.sanitizeDocId(task.syncId, "task")
            val path = "users/$uid/tasks/$docId"
            val docRef = db.collection("users").document(uid).collection("tasks").document(docId)
            var op = OperationType.GET
            try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    op = OperationType.CREATE
                    docRef.set(FirestoreDocMapper.toTaskCreateMap(task, uid)).await()
                } else if (snap.getBoolean("deleted") != true) {
                    op = OperationType.UPDATE
                    docRef.update(FirestoreDocMapper.toTaskUpdateMap(task)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun upsertNote(uid: String, note: NoteEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val docId = FirestoreDocMapper.sanitizeDocId(note.syncId, "note")
            val path = "users/$uid/notes/$docId"
            val docRef = db.collection("users").document(uid).collection("notes").document(docId)
            var op = OperationType.GET
            try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    op = OperationType.CREATE
                    docRef.set(FirestoreDocMapper.toNoteCreateMap(note, uid)).await()
                } else if (snap.getBoolean("deleted") != true) {
                    op = OperationType.UPDATE
                    docRef.update(FirestoreDocMapper.toNoteUpdateMap(note)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun upsertMemory(
        uid: String,
        memory: MemoryEntity,
        deleted: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
        val docId = FirestoreDocMapper.memorySyncId(memory.category, memory.key)
        val path = "users/$uid/memories/$docId"
        val docRef = db.collection("users").document(uid).collection("memories").document(docId)
        var op = OperationType.GET
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                op = OperationType.CREATE
                docRef.set(FirestoreDocMapper.toMemoryCreateMap(memory, uid, deleted = deleted)).await()
            } else if (snap.getBoolean("deleted") != true) {
                op = OperationType.UPDATE
                docRef.update(FirestoreDocMapper.toMemoryUpdateMap(memory, deleted = deleted)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun upsertMacro(uid: String, macro: VoiceMacro): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!macro.isDeleted && macro.steps.isEmpty()) {
                return@withContext Result.success(Unit)
            }
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val docId = FirestoreDocMapper.sanitizeDocId(macro.id, "macro")
            val path = "users/$uid/macros/$docId"
            val docRef = db.collection("users").document(uid).collection("macros").document(docId)
            var op = OperationType.GET
            try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    op = OperationType.CREATE
                    docRef.set(FirestoreDocMapper.toMacroCreateMap(macro, uid)).await()
                } else if (snap.getBoolean("deleted") != true) {
                    op = OperationType.UPDATE
                    docRef.update(FirestoreDocMapper.toMacroUpdateMap(macro)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun upsertSavedPlace(uid: String, place: SavedPlaceEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val docId = FirestoreDocMapper.sanitizeDocId(place.syncId, "place")
            val path = "users/$uid/savedPlaces/$docId"
            val docRef = db.collection("users").document(uid).collection("savedPlaces").document(docId)
            var op = OperationType.GET
            try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    op = OperationType.CREATE
                    docRef.set(FirestoreDocMapper.toSavedPlaceCreateMap(place, uid)).await()
                } else if (snap.getBoolean("deleted") != true) {
                    op = OperationType.UPDATE
                    docRef.update(FirestoreDocMapper.toSavedPlaceUpdateMap(place)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun upsertAgentTask(
        uid: String,
        task: AgentTaskEntity,
        platform: String = if (task.id.startsWith("web_")) "WEB" else "ANDROID",
        deleted: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
        val docId = FirestoreDocMapper.sanitizeDocId(task.id, "agent")
        val path = "users/$uid/agentTasks/$docId"
        val docRef = db.collection("users").document(uid).collection("agentTasks").document(docId)
        var op = OperationType.GET
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                op = OperationType.CREATE
                docRef.set(FirestoreDocMapper.toAgentTaskCreateMap(task, uid, platform = platform, deleted = deleted)).await()
            } else if (snap.getBoolean("deleted") != true) {
                op = OperationType.UPDATE
                docRef.update(FirestoreDocMapper.toAgentTaskUpdateMap(task, deleted = deleted)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, op, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun fetchAllTasks(uid: String): Result<List<TaskEntity>> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
        val path = "users/$uid/tasks"
        try {
            val snap = db.collection("users").document(uid).collection("tasks").limit(200).get().await()
            val items = snap.documents.mapNotNull { doc ->
                val dto = doc.toObject(
                    FirestoreTaskDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                FirestoreDocMapper.toTaskEntity(dto, uid)
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun fetchAllNotes(uid: String): Result<List<NoteEntity>> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
        val path = "users/$uid/notes"
        try {
            val snap = db.collection("users").document(uid).collection("notes").limit(200).get().await()
            val items = snap.documents.mapNotNull { doc ->
                val dto = doc.toObject(
                    FirestoreNoteDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                FirestoreDocMapper.toNoteEntity(dto)
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun fetchAllMemories(uid: String): Result<List<Pair<MemoryEntity, Boolean>>> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val path = "users/$uid/memories"
            try {
                val snap = db.collection("users").document(uid).collection("memories").limit(200).get().await()
                val items = snap.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreMemoryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toMemoryEntity(dto)
                }
                Result.success(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun fetchAllMacros(uid: String): Result<List<VoiceMacro>> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
        val path = "users/$uid/macros"
        try {
            val snap = db.collection("users").document(uid).collection("macros").limit(100).get().await()
            val items = snap.documents.mapNotNull { doc ->
                val dto = doc.toObject(
                    FirestoreMacroDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: return@mapNotNull null
                FirestoreDocMapper.toVoiceMacro(dto)
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun fetchAllSavedPlaces(uid: String): Result<List<SavedPlaceEntity>> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val path = "users/$uid/savedPlaces"
            try {
                val snap = db.collection("users").document(uid).collection("savedPlaces").limit(200).get().await()
                val items = snap.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreSavedPlaceDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toSavedPlaceEntity(dto)
                }
                Result.success(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun fetchAllAgentTasks(uid: String): Result<List<Pair<AgentTaskEntity, Boolean>>> =
        withContext(Dispatchers.IO) {
            val db = dbOrNull() ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
            val path = "users/$uid/agentTasks"
            try {
                val snap = db.collection("users").document(uid).collection("agentTasks").limit(100).get().await()
                val items = snap.documents.mapNotNull { doc ->
                    val dto = doc.toObject(
                        FirestoreAgentTaskDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: return@mapNotNull null
                    FirestoreDocMapper.toAgentTaskEntity(dto)
                }
                Result.success(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
                Result.failure(IllegalStateException(msg, e))
            }
        }

    suspend fun deleteAllUserCloudData(uid: String): Result<Unit> = withContext(Dispatchers.IO) {
        val db = dbOrNull() ?: return@withContext Result.success(Unit)
        val subcollections = listOf("tasks", "notes", "memories", "macros", "savedPlaces", "agentTasks")
        try {
            val userRef = db.collection("users").document(uid)
            for (sub in subcollections) {
                val snap = userRef.collection(sub).get().await()
                for (doc in snap.documents) {
                    doc.reference.delete().await()
                }
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(IllegalStateException(msg, e))
        }
    }
}
