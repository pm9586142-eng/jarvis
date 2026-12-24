package com.example.data.sync

import androidx.annotation.Keep
import com.example.data.db.AgentTaskEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.NoteSyncStatus
import com.example.data.db.SavedPlaceEntity
import com.example.data.db.SavedPlaceSyncStatus
import com.example.data.db.TaskEntity
import com.example.data.db.TaskSyncStatus
import com.example.features.MacroStep
import com.example.features.MacroStepType
import com.example.features.VoiceMacro
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class FirestoreUserSyncProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    @ServerTimestamp val lastSyncAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreTaskDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val dueTime: String = "",
    val triggerAtMillis: Long? = null,
    val completed: Boolean = false,
    val deleted: Boolean = false,
    val priority: String = "MEDIUM",
    val category: String = "TASK",
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreNoteDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "GENERAL",
    val pinned: Boolean = false,
    val deleted: Boolean = false,
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreMemoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val key: String = "",
    val category: String = "FACT",
    val content: String = "",
    val importance: Int = 3,
    val deleted: Boolean = false,
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreMacroDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val triggerKeyword: String = "",
    val enabled: Boolean = true,
    val deleted: Boolean = false,
    val steps: List<Map<String, Any?>> = emptyList(),
    val runCount: Int = 0,
    val lastRunAtMillis: Long? = null,
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSavedPlaceDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val placeId: String = "",
    val title: String = "",
    val address: String = "",
    val category: String = "Place",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val googleMapsUri: String = "",
    val rating: Double? = null,
    val notes: String = "",
    val deleted: Boolean = false,
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreAgentTaskDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "ANDROID",
    val rawCommand: String = "",
    val language: String = "en",
    val status: String = "IDLE",
    val activeApp: String = "",
    val resultSummary: String = "",
    val stepsJson: String = "[]",
    val stepCount: Int = 0,
    val deleted: Boolean = false,
    val clientCreatedAtMillis: Long = 0L,
    val clientUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object FirestoreDocMapper {
    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    private val INVALID_ID_CHAR_REGEX = Regex("[^a-zA-Z0-9_\\-]")
    private val VALID_PRIORITIES = setOf("HIGH", "MEDIUM", "LOW")
    private val VALID_TASK_CATEGORIES = setOf("TASK", "REMINDER", "SCHEDULE", "NOTE")
    private val VALID_MEMORY_CATEGORIES = setOf(
        "PREFERENCE", "PROJECT", "INSTRUCTION", "TOPIC", "DECISION", "COMMAND", "FACT"
    )
    private val VALID_AGENT_PLATFORMS = setOf("ANDROID", "WEB")
    private val VALID_AGENT_LANGUAGES = setOf("en", "hi", "hi-en", "hinglish")
    private val VALID_AGENT_STATUSES = setOf(
        "IDLE", "OBSERVING", "UNDERSTANDING", "PLANNING", "VALIDATING",
        "AWAITING_CLARIFICATION", "AWAITING_CONFIRMATION",
        "EXECUTING", "PAUSED", "PAUSED_BY_USER", "VERIFYING", "RECOVERING",
        "SUCCEEDED", "UNVERIFIED", "FAILED", "CANCELLED"
    )

    fun sanitizeDocId(raw: String, prefix: String = "doc"): String {
        val clean = raw.trim()
        if (clean.length in 1..128 && VALID_ID_REGEX.matches(clean)) {
            return clean
        }
        val normalized = clean.replace(INVALID_ID_CHAR_REGEX, "_").trim('_').take(128)
        if (normalized.isNotBlank()) return normalized
        return "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    }

    fun memorySyncId(category: String, key: String): String {
        val normCat = normalizeMemoryCategory(category)
        val normKey = key.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$normCat::$normKey".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return "mem_$hex"
    }

    fun normalizePriority(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_PRIORITIES) upper else "MEDIUM"
    }

    fun normalizeTaskCategory(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_TASK_CATEGORIES) upper else "TASK"
    }

    fun normalizeMemoryCategory(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_MEMORY_CATEGORIES) upper else "FACT"
    }

    fun safeLong(value: Any?): Long? = when (value) {
        is Long -> value
        is Int -> value.toLong()
        is Double -> value.toLong()
        is Float -> value.toLong()
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull()
        else -> null
    }

    fun safeInt(value: Any?): Int? = when (value) {
        is Int -> value
        is Long -> value.toInt()
        is Double -> value.toInt()
        is Float -> value.toInt()
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    fun toTaskCreateMap(task: TaskEntity, uid: String): Map<String, Any> {
        val createdMs = task.createdAt.coerceAtLeast(0L)
        val updatedMs = maxOf(task.updatedAt, createdMs).coerceAtLeast(0L)
        return buildMap {
            put("userId", uid)
            put("title", task.title.trim().take(200).ifBlank { "Untitled Task" })
            put("description", task.description.trim().take(2000))
            put("dueTime", task.dueTime.trim().take(120))
            task.triggerAtMillis?.takeIf { it >= 0L }?.let { put("triggerAtMillis", it) }
            put("completed", task.isCompleted)
            put("deleted", task.isDeleted)
            put("priority", normalizePriority(task.priority))
            put("category", normalizeTaskCategory(task.category))
            put("clientCreatedAtMillis", createdMs)
            put("clientUpdatedAtMillis", updatedMs)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toTaskUpdateMap(task: TaskEntity): Map<String, Any> {
        val updatedMs = maxOf(task.updatedAt, task.createdAt).coerceAtLeast(0L)
        return buildMap {
            put("title", task.title.trim().take(200).ifBlank { "Untitled Task" })
            put("description", task.description.trim().take(2000))
            put("dueTime", task.dueTime.trim().take(120))
            task.triggerAtMillis?.takeIf { it >= 0L }?.let { put("triggerAtMillis", it) }
            put("completed", task.isCompleted)
            if (task.isDeleted) {
                put("deleted", true)
            }
            put("priority", normalizePriority(task.priority))
            put("category", normalizeTaskCategory(task.category))
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toTaskEntity(doc: FirestoreTaskDoc, uid: String): TaskEntity? {
        val docId = doc.id.trim()
        val title = doc.title.trim()
        if (docId.isBlank() || title.isBlank()) return null
        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        return TaskEntity(
            syncId = docId,
            ownerUid = doc.userId.ifBlank { uid },
            title = title,
            description = doc.description,
            dueTime = doc.dueTime,
            triggerAtMillis = doc.triggerAtMillis?.takeIf { it > 0L },
            isCompleted = doc.completed,
            priority = normalizePriority(doc.priority),
            category = normalizeTaskCategory(doc.category),
            createdAt = createdMs,
            updatedAt = maxOf(updatedMs, createdMs),
            isDeleted = doc.deleted,
            syncStatus = TaskSyncStatus.SYNCED
        )
    }

    fun toNoteCreateMap(note: NoteEntity, uid: String): Map<String, Any> {
        val createdMs = note.createdAt.coerceAtLeast(0L)
        val updatedMs = maxOf(note.updatedAt, createdMs).coerceAtLeast(0L)
        return mapOf(
            "userId" to uid,
            "title" to note.title.trim().take(200).ifBlank { "Untitled Note" },
            "content" to note.content.take(10000),
            "category" to note.category.trim().take(32).ifBlank { "GENERAL" },
            "pinned" to note.pinned,
            "deleted" to note.isDeleted,
            "clientCreatedAtMillis" to createdMs,
            "clientUpdatedAtMillis" to updatedMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toNoteUpdateMap(note: NoteEntity): Map<String, Any> {
        val updatedMs = maxOf(note.updatedAt, note.createdAt).coerceAtLeast(0L)
        return buildMap {
            put("title", note.title.trim().take(200).ifBlank { "Untitled Note" })
            put("content", note.content.take(10000))
            put("category", note.category.trim().take(32).ifBlank { "GENERAL" })
            put("pinned", note.pinned)
            if (note.isDeleted) {
                put("deleted", true)
            }
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toNoteEntity(doc: FirestoreNoteDoc): NoteEntity? {
        val docId = doc.id.trim()
        val title = doc.title.trim()
        if (docId.isBlank() || title.isBlank()) return null
        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        return NoteEntity(
            syncId = docId,
            title = title,
            content = doc.content,
            category = doc.category.trim().ifBlank { "GENERAL" },
            pinned = doc.pinned,
            createdAt = createdMs,
            updatedAt = maxOf(updatedMs, createdMs),
            isDeleted = doc.deleted,
            syncStatus = NoteSyncStatus.SYNCED
        )
    }

    fun toMemoryCreateMap(
        memory: MemoryEntity,
        uid: String,
        deleted: Boolean = false
    ): Map<String, Any> {
        val createdMs = memory.createdAt.coerceAtLeast(0L)
        val updatedMs = maxOf(memory.updatedAt, createdMs).coerceAtLeast(0L)
        return mapOf(
            "userId" to uid,
            "key" to memory.key.trim().take(120).ifBlank { "memory" },
            "category" to normalizeMemoryCategory(memory.category),
            "content" to memory.content.trim().take(1000).ifBlank { "Memory entry" },
            "importance" to memory.importance.coerceIn(1, 5),
            "deleted" to deleted,
            "clientCreatedAtMillis" to createdMs,
            "clientUpdatedAtMillis" to updatedMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toMemoryUpdateMap(
        memory: MemoryEntity,
        deleted: Boolean = false
    ): Map<String, Any> {
        val updatedMs = maxOf(memory.updatedAt, memory.createdAt).coerceAtLeast(0L)
        return buildMap {
            put("key", memory.key.trim().take(120).ifBlank { "memory" })
            put("category", normalizeMemoryCategory(memory.category))
            put("content", memory.content.trim().take(1000).ifBlank { "Memory entry" })
            put("importance", memory.importance.coerceIn(1, 5))
            if (deleted) {
                put("deleted", true)
            }
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toMemoryEntity(doc: FirestoreMemoryDoc): Pair<MemoryEntity, Boolean>? {
        val key = doc.key.trim()
        val content = doc.content.trim()
        if (doc.id.isBlank() || key.isBlank() || content.isBlank()) return null
        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        val entity = MemoryEntity(
            key = key,
            category = normalizeMemoryCategory(doc.category),
            content = content,
            importance = doc.importance.coerceIn(1, 5),
            createdAt = createdMs,
            updatedAt = maxOf(updatedMs, createdMs)
        )
        return entity to doc.deleted
    }

    fun toStepMap(step: MacroStep): Map<String, Any> {
        val cleanId = sanitizeDocId(step.id, "step")
        val cleanLabel = step.label.trim().take(200)
        val cleanTarget = step.target.trim().take(500).ifBlank { "dashboard" }
        return buildMap {
            put("id", cleanId)
            put("type", step.type.name)
            put("label", cleanLabel)
            put("target", cleanTarget)
            step.param?.trim()?.take(500)?.takeIf { it.isNotBlank() }?.let {
                put("param", it)
            }
        }
    }

    fun toMacroCreateMap(macro: VoiceMacro, uid: String): Map<String, Any> {
        val createdMs = macro.createdAt.coerceAtLeast(0L)
        val updatedMs = maxOf(macro.updatedAt, createdMs).coerceAtLeast(0L)
        val stepMaps = macro.steps.take(25).map { toStepMap(it) }
        return buildMap {
            put("userId", uid)
            put("name", macro.name.trim().take(120).ifBlank { "Voice Macro" })
            put("triggerKeyword", macro.triggerKeyword.trim().take(120).ifBlank { "macro" })
            put("enabled", macro.enabled)
            put("steps", stepMaps)
            put("runCount", macro.runCount.coerceAtLeast(0))
            macro.lastRunAt?.takeIf { it >= 0L }?.let { put("lastRunAtMillis", it) }
            put("deleted", macro.isDeleted)
            put("clientCreatedAtMillis", createdMs)
            put("clientUpdatedAtMillis", updatedMs)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toMacroUpdateMap(macro: VoiceMacro): Map<String, Any> {
        val updatedMs = maxOf(macro.updatedAt, macro.createdAt).coerceAtLeast(0L)
        val stepMaps = macro.steps.take(25).map { toStepMap(it) }
        return buildMap {
            put("name", macro.name.trim().take(120).ifBlank { "Voice Macro" })
            put("triggerKeyword", macro.triggerKeyword.trim().take(120).ifBlank { "macro" })
            put("enabled", macro.enabled)
            put("steps", stepMaps)
            put("runCount", macro.runCount.coerceAtLeast(0))
            macro.lastRunAt?.takeIf { it >= 0L }?.let { put("lastRunAtMillis", it) }
            if (macro.isDeleted) {
                put("deleted", true)
            }
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toVoiceMacro(doc: FirestoreMacroDoc): VoiceMacro? {
        val docId = doc.id.trim()
        val name = doc.name.trim()
        val keyword = doc.triggerKeyword.trim()
        if (docId.isBlank() || name.isBlank() || keyword.isBlank()) return null

        val parsedSteps = doc.steps.mapNotNull { raw ->
            val target = (raw["target"] as? String)?.trim().orEmpty()
            if (target.isBlank()) return@mapNotNull null
            val id = (raw["id"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                ?: "step_${UUID.randomUUID().toString().take(8)}"
            val type = MacroStepType.fromRaw((raw["type"] as? String).orEmpty())
            val label = (raw["label"] as? String)?.trim().orEmpty()
            val param = (raw["param"] as? String)?.trim()?.takeIf { it.isNotBlank() }
            MacroStep(id = id, type = type, label = label, target = target, param = param)
        }
        if (!doc.deleted && parsedSteps.isEmpty()) return null

        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        return VoiceMacro(
            id = docId,
            name = name,
            triggerKeyword = keyword,
            enabled = doc.enabled,
            steps = parsedSteps,
            createdAt = createdMs,
            updatedAt = maxOf(updatedMs, createdMs),
            runCount = doc.runCount.coerceAtLeast(0),
            lastRunAt = doc.lastRunAtMillis?.takeIf { it > 0L },
            syncStatus = "synced",
            isDeleted = doc.deleted
        )
    }

    fun toSavedPlaceCreateMap(place: SavedPlaceEntity, uid: String): Map<String, Any> {
        val createdMs = place.createdAt.coerceAtLeast(0L)
        val updatedMs = maxOf(place.updatedAt, createdMs).coerceAtLeast(0L)
        return buildMap {
            put("userId", uid)
            put("placeId", place.placeId.trim().take(256))
            put("title", place.title.trim().take(200).ifBlank { "Saved Place" })
            put("address", place.address.trim().take(500))
            put("category", place.category.trim().take(64).ifBlank { "Place" })
            put("latitude", place.latitude)
            put("longitude", place.longitude)
            put("googleMapsUri", place.googleMapsUri.trim().take(2048))
            place.rating?.takeIf { it in 0.0..5.0 }?.let { put("rating", it) }
            put("notes", place.notes.trim().take(2000))
            put("deleted", place.isDeleted)
            put("clientCreatedAtMillis", createdMs)
            put("clientUpdatedAtMillis", updatedMs)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toSavedPlaceUpdateMap(place: SavedPlaceEntity): Map<String, Any> {
        val updatedMs = maxOf(place.updatedAt, place.createdAt).coerceAtLeast(0L)
        return buildMap {
            put("placeId", place.placeId.trim().take(256))
            put("title", place.title.trim().take(200).ifBlank { "Saved Place" })
            put("address", place.address.trim().take(500))
            put("category", place.category.trim().take(64).ifBlank { "Place" })
            put("latitude", place.latitude)
            put("longitude", place.longitude)
            put("googleMapsUri", place.googleMapsUri.trim().take(2048))
            place.rating?.takeIf { it in 0.0..5.0 }?.let { put("rating", it) }
            put("notes", place.notes.trim().take(2000))
            if (place.isDeleted) {
                put("deleted", true)
            }
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toSavedPlaceEntity(doc: FirestoreSavedPlaceDoc): SavedPlaceEntity? {
        val docId = doc.id.trim()
        val title = doc.title.trim()
        if (docId.isBlank() || title.isBlank()) return null
        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        return SavedPlaceEntity(
            syncId = docId,
            placeId = doc.placeId.trim(),
            title = title,
            address = doc.address.trim(),
            category = doc.category.trim().ifBlank { "Place" },
            latitude = doc.latitude,
            longitude = doc.longitude,
            googleMapsUri = doc.googleMapsUri.trim(),
            rating = doc.rating?.takeIf { it in 0.0..5.0 },
            notes = doc.notes.trim(),
            createdAt = createdMs,
            updatedAt = maxOf(updatedMs, createdMs),
            isDeleted = doc.deleted,
            syncStatus = SavedPlaceSyncStatus.SYNCED
        )
    }

    fun normalizeAgentPlatform(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_AGENT_PLATFORMS) upper else "ANDROID"
    }

    fun normalizeAgentLanguage(raw: String): String {
        val lower = raw.trim().lowercase()
        return if (lower in VALID_AGENT_LANGUAGES) lower else "en"
    }

    fun normalizeAgentStatus(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_AGENT_STATUSES) upper else "IDLE"
    }

    fun toAgentTaskCreateMap(
        task: AgentTaskEntity,
        uid: String,
        platform: String = if (task.id.startsWith("web_")) "WEB" else "ANDROID",
        deleted: Boolean = false
    ): Map<String, Any> {
        val createdMs = task.startedAt.coerceAtLeast(0L)
        val updatedMs = maxOf(task.finishedAt, createdMs).coerceAtLeast(0L)
        val cleanActiveApp = task.activeApp.removePrefix("WEB • ").removePrefix("ANDROID • ").trim().take(200)
        return mapOf(
            "userId" to uid,
            "platform" to normalizeAgentPlatform(platform),
            "rawCommand" to task.rawCommand.trim().take(1000).ifBlank { "Agent task" },
            "language" to normalizeAgentLanguage(task.language),
            "status" to normalizeAgentStatus(task.status),
            "activeApp" to cleanActiveApp,
            "resultSummary" to task.resultSummary.trim().take(1000),
            "stepsJson" to task.stepsJson.take(16000).ifBlank { "[]" },
            "stepCount" to task.stepCount.coerceIn(0, 100),
            "deleted" to deleted,
            "clientCreatedAtMillis" to createdMs,
            "clientUpdatedAtMillis" to updatedMs,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toAgentTaskUpdateMap(
        task: AgentTaskEntity,
        deleted: Boolean = false
    ): Map<String, Any> {
        val updatedMs = maxOf(task.finishedAt, task.startedAt).coerceAtLeast(0L)
        val cleanActiveApp = task.activeApp.removePrefix("WEB • ").removePrefix("ANDROID • ").trim().take(200)
        return buildMap {
            put("rawCommand", task.rawCommand.trim().take(1000).ifBlank { "Agent task" })
            put("language", normalizeAgentLanguage(task.language))
            put("status", normalizeAgentStatus(task.status))
            put("activeApp", cleanActiveApp)
            put("resultSummary", task.resultSummary.trim().take(1000))
            put("stepsJson", task.stepsJson.take(16000).ifBlank { "[]" })
            put("stepCount", task.stepCount.coerceIn(0, 100))
            if (deleted) {
                put("deleted", true)
            }
            put("clientUpdatedAtMillis", updatedMs)
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    fun toAgentTaskEntity(doc: FirestoreAgentTaskDoc): Pair<AgentTaskEntity, Boolean>? {
        val docId = doc.id.trim()
        val rawCommand = doc.rawCommand.trim()
        if (docId.isBlank() || rawCommand.isBlank()) return null
        val createdMs = doc.clientCreatedAtMillis.takeIf { it > 0L }
            ?: doc.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedMs = doc.clientUpdatedAtMillis.takeIf { it > 0L }
            ?: doc.updatedAt?.toDate()?.time
            ?: createdMs
        val platform = normalizeAgentPlatform(doc.platform)
        val rawApp = doc.activeApp.trim()
        val labeledApp = if (platform == "WEB" && !rawApp.startsWith("WEB • ")) {
            if (rawApp.isBlank()) "WEB • Browser Agent" else "WEB • $rawApp"
        } else {
            rawApp
        }
        val entity = AgentTaskEntity(
            id = docId,
            rawCommand = rawCommand,
            language = normalizeAgentLanguage(doc.language),
            status = normalizeAgentStatus(doc.status),
            activeApp = labeledApp,
            resultSummary = doc.resultSummary.trim(),
            stepsJson = doc.stepsJson.ifBlank { "[]" },
            stepCount = doc.stepCount.coerceIn(0, 100),
            startedAt = createdMs,
            finishedAt = maxOf(updatedMs, createdMs)
        )
        return entity to doc.deleted
    }
}
