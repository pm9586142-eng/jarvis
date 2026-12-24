package com.example.core

import com.example.agent.core.PromptInjectionFence
import com.example.data.db.MemoryDao
import com.example.data.db.UnifiedMemoryDao
import com.example.data.db.UnifiedMemoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

enum class UnifiedMemoryCategory(val label: String, val defaultTtlDays: Int?) {
    SHORT_TERM("Short-Term", 1),
    LONG_TERM("Long-Term", null),
    TASK("Task Memory", 14),
    WORKFLOW("Workflow", null),
    APP_CONTEXT("App Context", 7),
    KNOWLEDGE("Knowledge", null),
    PREFERENCE("Preference", null),
    EXECUTION_HISTORY("Execution History", 30);

    companion object {
        fun fromRaw(raw: String?): UnifiedMemoryCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LONG_TERM
    }
}

data class MemorySearchHit(
    val entity: UnifiedMemoryEntity,
    val score: Float,
    val semanticScore: Float,
    val lexicalScore: Float
)

data class MemoryStoreResult(
    val ok: Boolean,
    val id: Long? = null,
    val deduplicated: Boolean = false,
    val blockedReason: String? = null
)

/**
 * Unified AM AI Memory Engine coordinating all 8 memory categories, local vector search,
 * secret redaction, duplicate detection, TTL expiration, per-category permissions,
 * versioned corrections, and portable JSON export.
 */
class AMMemoryEngine(
    private val unifiedMemoryDao: UnifiedMemoryDao? = null,
    private val legacyMemoryDao: MemoryDao? = null,
    private val embedder: MemoryEmbedder = HashedNgramLocalEmbedder(),
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    val activeMemories: Flow<List<UnifiedMemoryEntity>> =
        unifiedMemoryDao?.observeAllActive() ?: emptyFlow()

    private val _categoryPermissions = MutableStateFlow(
        UnifiedMemoryCategory.entries.associateWith { true }
    )
    val categoryPermissions: StateFlow<Map<UnifiedMemoryCategory, Boolean>> =
        _categoryPermissions.asStateFlow()

    fun setCategoryEnabled(category: UnifiedMemoryCategory, enabled: Boolean) {
        _categoryPermissions.value = _categoryPermissions.value.toMutableMap().apply {
            put(category, enabled)
        }
    }

    fun isCategoryEnabled(category: UnifiedMemoryCategory): Boolean =
        _categoryPermissions.value[category] ?: true

    suspend fun remember(
        key: String,
        content: String,
        category: UnifiedMemoryCategory = UnifiedMemoryCategory.LONG_TERM,
        importance: Int = 3,
        source: String = "USER",
        userApproved: Boolean = true,
        ttlDaysOverride: Int? = category.defaultTtlDays
    ): MemoryStoreResult {
        if (!isCategoryEnabled(category)) {
            return MemoryStoreResult(ok = false, blockedReason = "${category.label} memory is disabled in permissions.")
        }
        if (containsForbiddenCredential(content) || containsForbiddenCredential(key)) {
            return MemoryStoreResult(ok = false, blockedReason = "Refused to store passwords, OTPs, API keys, or secrets in memory.")
        }
        val safeKey = PromptInjectionFence.redactSensitiveSecrets(key).trim().take(120)
        val safeContent = PromptInjectionFence.redactSensitiveSecrets(content).trim().take(1_600)
        if (safeKey.isBlank() || safeContent.isBlank()) {
            return MemoryStoreResult(ok = false, blockedReason = "Memory key and content must not be empty.")
        }

        val dao = unifiedMemoryDao ?: return MemoryStoreResult(ok = false, blockedReason = "Unified memory database unavailable.")
        val now = nowMs()
        val expiresAt = ttlDaysOverride?.takeIf { it > 0 }?.let { now + it * DAY_MS }
        val vector = embedder.embed("$safeKey $safeContent")
        val syncId = deterministicSyncId(category, safeKey)

        // Duplicate check: exact syncId or high semantic cosine similarity within same category
        val existingExact = dao.getBySyncId(syncId)
        if (existingExact != null && !existingExact.deleted) {
            val updated = existingExact.copy(
                content = safeContent,
                importance = maxOf(existingExact.importance, importance.coerceIn(1, 5)),
                version = existingExact.version + 1,
                userApproved = userApproved,
                embeddingModel = embedder.modelId,
                embeddingBlob = HashedNgramLocalEmbedder.toBytes(vector),
                expiresAtMillis = expiresAt ?: existingExact.expiresAtMillis,
                updatedAt = now,
                syncStatus = "PENDING_SYNC"
            )
            val rowId = dao.upsert(updated)
            return MemoryStoreResult(ok = true, id = rowId, deduplicated = true)
        }

        val sameCategory = dao.getAllActive().filter { it.category == category.name }
        val nearDup = sameCategory.firstOrNull { cand ->
            val candVec = HashedNgramLocalEmbedder.fromBytes(cand.embeddingBlob)
            HashedNgramLocalEmbedder.cosineSimilarity(vector, candVec) >= 0.94f &&
                cand.content.equals(safeContent, ignoreCase = true)
        }
        if (nearDup != null) {
            val merged = nearDup.copy(
                importance = maxOf(nearDup.importance, importance.coerceIn(1, 5)),
                version = nearDup.version + 1,
                updatedAt = now,
                syncStatus = "PENDING_SYNC"
            )
            val rowId = dao.upsert(merged)
            return MemoryStoreResult(ok = true, id = rowId, deduplicated = true)
        }

        val entity = UnifiedMemoryEntity(
            syncId = syncId,
            memoryKey = safeKey,
            category = category.name,
            content = safeContent,
            source = source.take(24),
            importance = importance.coerceIn(1, 5),
            userApproved = userApproved,
            version = 1,
            embeddingModel = embedder.modelId,
            embeddingBlob = HashedNgramLocalEmbedder.toBytes(vector),
            expiresAtMillis = expiresAt,
            createdAt = now,
            updatedAt = now,
            deleted = false,
            syncStatus = "PENDING_SYNC"
        )
        val id = dao.upsert(entity)
        return MemoryStoreResult(ok = true, id = id, deduplicated = false)
    }

    suspend fun correctMemory(
        id: Long,
        newContent: String,
        newImportance: Int? = null
    ): Boolean {
        val dao = unifiedMemoryDao ?: return false
        if (containsForbiddenCredential(newContent)) return false
        val existing = dao.getById(id) ?: return false
        val safe = PromptInjectionFence.redactSensitiveSecrets(newContent).trim().take(1_600)
        if (safe.isBlank()) return false
        val vector = embedder.embed("${existing.memoryKey} $safe")
        dao.upsert(
            existing.copy(
                content = safe,
                importance = (newImportance ?: existing.importance).coerceIn(1, 5),
                version = existing.version + 1,
                embeddingModel = embedder.modelId,
                embeddingBlob = HashedNgramLocalEmbedder.toBytes(vector),
                updatedAt = nowMs(),
                syncStatus = "PENDING_SYNC"
            )
        )
        return true
    }

    suspend fun searchHybrid(
        query: String,
        categoryFilter: UnifiedMemoryCategory? = null,
        limit: Int = 8,
        includeUnapproved: Boolean = false
    ): List<MemorySearchHit> {
        val dao = unifiedMemoryDao ?: return emptyList()
        val now = nowMs()
        val all = dao.getAllActive().filter { entity ->
            val notExpired = entity.expiresAtMillis == null || entity.expiresAtMillis > now
            val catOk = categoryFilter == null || entity.category == categoryFilter.name
            val approvedOk = includeUnapproved || entity.userApproved
            notExpired && catOk && approvedOk
        }
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return all.take(limit).map { MemorySearchHit(it, 1f, 0f, 0f) }
        }
        val qVec = embedder.embed(cleanQuery)
        val qTokens = cleanQuery.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }

        return all.map { entity ->
            val storedVec = HashedNgramLocalEmbedder.fromBytes(entity.embeddingBlob)
            val effectiveVec = if (storedVec.size == embedder.dimensions) {
                storedVec
            } else {
                embedder.embed("${entity.memoryKey} ${entity.content}")
            }
            val semantic = HashedNgramLocalEmbedder.cosineSimilarity(qVec, effectiveVec)
            val haystack = "${entity.memoryKey} ${entity.content} ${entity.category}".lowercase()
            val lex = if (qTokens.isEmpty()) 0f else {
                qTokens.count { haystack.contains(it) }.toFloat() / qTokens.size.toFloat()
            }
            val importanceBoost = (entity.importance.coerceIn(1, 5) / 5f) * 0.12f
            val combined = (semantic * 0.58f + lex * 0.30f + importanceBoost).coerceIn(0f, 1f)
            MemorySearchHit(entity = entity, score = combined, semanticScore = semantic, lexicalScore = lex)
        }
            .filter { it.score >= 0.16f || it.lexicalScore > 0f }
            .sortedByDescending { it.score }
            .take(limit)
    }

    suspend fun pruneExpired(): Int = unifiedMemoryDao?.purgeExpired(nowMs()) ?: 0

    suspend fun deleteMemory(id: Long) {
        unifiedMemoryDao?.softDeleteById(id, nowMs())
    }

    suspend fun wipeCategory(category: UnifiedMemoryCategory) {
        unifiedMemoryDao?.wipeCategory(category.name)
    }

    suspend fun clearAll() {
        unifiedMemoryDao?.clearAll()
    }

    suspend fun exportToJson(): String {
        val dao = unifiedMemoryDao
        val items = dao?.getAllActive().orEmpty()
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("syncId", m.syncId)
                    put("key", m.memoryKey)
                    put("category", m.category)
                    put("content", PromptInjectionFence.redactSensitiveSecrets(m.content))
                    put("source", m.source)
                    put("importance", m.importance)
                    put("version", m.version)
                    put("userApproved", m.userApproved)
                    put("expiresAtMillis", m.expiresAtMillis ?: JSONObject.NULL)
                    put("updatedAt", m.updatedAt)
                }
            )
        }
        return JSONObject().apply {
            put("schemaVersion", "am-memory-export-v1")
            put("exportedAtMillis", nowMs())
            put("embeddingModel", embedder.modelId)
            put("count", items.size)
            put("memories", arr)
        }.toString(2)
    }

    /**
     * Generates a deterministic sync ID so records stay idempotent across Android and Firestore.
     */
    fun deterministicSyncId(category: UnifiedMemoryCategory, key: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${category.name}::${key.trim().lowercase()}".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "umem_$hex"
    }

    /**
     * Convenience wrapper to ensure a legacy Room MemoryEntity count can be inspected alongside unified storage.
     */
    suspend fun legacyCount(): Int = legacyMemoryDao?.count() ?: 0

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        private val SECRET_GUARD_REGEX = Regex(
            "(?i)(?:\\b(?:api[_ -]?key|secret[_ -]?key|password|passwd)\\s*[:=]|\\bbearer\\s+[a-z0-9_\\-\\.]{12,}|\\bcvv\\s*[:=]?\\s*\\d{3,4}\\b|\\botp\\s+(?:is|:)\\s*\\d{4,8}\\b|\\bsk-[a-z0-9]{16,}\\b|\\baiza[a-z0-9_\\-]{20,}\\b)"
        )

        fun containsForbiddenCredential(text: String): Boolean =
            SECRET_GUARD_REGEX.containsMatchIn(text) || PromptInjectionFence.containsOtpOrVerificationCode(text)

        fun randomSyncId(): String = "umem_${UUID.randomUUID().toString().replace("-", "").take(24)}"
    }
}
