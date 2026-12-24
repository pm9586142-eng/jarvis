package com.example.agent.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AgentTaskContext(
    val lastAppLabel: String? = null,
    val lastAppPackage: String? = null,
    val lastContactName: String? = null,
    val lastContactPhone: String? = null,
    val lastInstagramHandle: String? = null,
    val lastFileName: String? = null,
    val lastFileUri: String? = null,
    val lastFileMimeType: String? = null,
    val lastSearchQuery: String? = null,
    val updatedAt: Long = 0L
)

data class AgentSessionTurn(
    val role: String, // "user" or "agent"
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Separates short-term conversation turns, active task entity context, and
 * user-approved preferences. Never persists private messages, OTPs, or passwords.
 */
class AgentMemoryManager(private val maxTurns: Int = 20) {
    private val _taskContext = MutableStateFlow(AgentTaskContext())
    val taskContext: StateFlow<AgentTaskContext> = _taskContext.asStateFlow()

    private val _sessionTurns = MutableStateFlow<List<AgentSessionTurn>>(emptyList())
    val sessionTurns: StateFlow<List<AgentSessionTurn>> = _sessionTurns.asStateFlow()

    fun recordTurn(role: String, text: String) {
        val redacted = PromptInjectionFence.redactSensitiveSecrets(text).trim()
        if (redacted.isBlank()) return
        val next = (_sessionTurns.value + AgentSessionTurn(role, redacted)).takeLast(maxTurns)
        _sessionTurns.value = next
    }

    fun updateContext(transform: (AgentTaskContext) -> AgentTaskContext) {
        _taskContext.value = transform(_taskContext.value).copy(updatedAt = System.currentTimeMillis())
    }

    fun resolvePronounRecipient(rawCandidate: String?): Pair<String?, String?> {
        val clean = rawCandidate?.trim().orEmpty()
        val ctx = _taskContext.value
        val isPronoun = clean.isBlank() || ANAPHORA_PERSON.matches(clean)
        if (!isPronoun) return Pair(clean, null)
        return when {
            !ctx.lastInstagramHandle.isNullOrBlank() && ctx.lastAppPackage == "com.instagram.android" ->
                Pair(ctx.lastInstagramHandle, "instagram_handle")
            !ctx.lastContactName.isNullOrBlank() ->
                Pair(ctx.lastContactName, "contact_name")
            !ctx.lastInstagramHandle.isNullOrBlank() ->
                Pair(ctx.lastInstagramHandle, "instagram_handle")
            else -> Pair(null, null)
        }
    }

    fun resolvePronounFile(rawCandidate: String?): Pair<String?, String?> {
        val clean = rawCandidate?.trim().orEmpty()
        val ctx = _taskContext.value
        val isFileRef = clean.isBlank() || ANAPHORA_FILE.matches(clean)
        return if (isFileRef && !ctx.lastFileName.isNullOrBlank()) {
            Pair(ctx.lastFileName, ctx.lastFileUri)
        } else {
            Pair(clean.ifBlank { null }, null)
        }
    }

    fun clearTaskContext() {
        _taskContext.value = AgentTaskContext()
    }

    fun clearSessionMemory() {
        _sessionTurns.value = emptyList()
        _taskContext.value = AgentTaskContext()
    }

    companion object {
        private val ANAPHORA_PERSON = Regex(
            "(?i)^(?:usko|unko|use|unhe|unhein|uska|unki|him|her|them|that\\s+person|that\\s+contact|that\\s+profile|same\\s+person|same\\s+contact|same\\s+id|wahi)$"
        )
        private val ANAPHORA_FILE = Regex(
            "(?i)^(?:ye\\s+pdf|is\\s+pdf|yeh\\s+pdf|ye\\s+file|is\\s+file|is\\s+document|ye\\s+document|that\\s+pdf|that\\s+file|that\\s+document|this\\s+pdf|this\\s+file|this\\s+document|it)$"
        )
    }
}

/**
 * Lightweight local preferences store for Agent Control Center settings.
 */
class AgentPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AgentSettings = AgentSettings(
        agentEnabled = prefs.getBoolean(KEY_ENABLED, true),
        confirmMediumRisk = prefs.getBoolean(KEY_CONFIRM_MEDIUM, true),
        visualOcrConsent = prefs.getBoolean(KEY_OCR_CONSENT, false),
        voiceFeedbackEnabled = prefs.getBoolean(KEY_VOICE_FEEDBACK, true),
        useCloudPlanning = prefs.getBoolean(KEY_CLOUD_PLANNING, false),
        liveNotificationEnabled = prefs.getBoolean(KEY_LIVE_NOTIFICATION, true),
        maxStepsPerTask = prefs.getInt(KEY_MAX_STEPS, 12).coerceIn(3, 30),
        stepTimeoutMs = prefs.getLong(KEY_STEP_TIMEOUT, 10_000L).coerceIn(3_000L, 45_000L),
        maxRetriesPerStep = prefs.getInt(KEY_MAX_RETRIES, 2).coerceIn(0, 5),
        syncHistoryToBackend = prefs.getBoolean(KEY_SYNC_HISTORY, false),
        ollamaBaseUrl = prefs.getString(KEY_OLLAMA_URL, "").orEmpty(),
        ollamaModel = prefs.getString(KEY_OLLAMA_MODEL, OllamaReasoningProvider.DEFAULT_MODEL).orEmpty()
            .ifBlank { OllamaReasoningProvider.DEFAULT_MODEL },
        autonomyLevelNumber = prefs.getInt(KEY_AUTONOMY_LEVEL, 2).coerceIn(1, 4),
        routingPolicyName = prefs.getString(KEY_ROUTING_POLICY, "LOCAL_FIRST").orEmpty().ifBlank { "LOCAL_FIRST" }
    )

    fun save(settings: AgentSettings) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.agentEnabled)
            .putBoolean(KEY_CONFIRM_MEDIUM, settings.confirmMediumRisk)
            .putBoolean(KEY_OCR_CONSENT, settings.visualOcrConsent)
            .putBoolean(KEY_VOICE_FEEDBACK, settings.voiceFeedbackEnabled)
            .putBoolean(KEY_CLOUD_PLANNING, settings.useCloudPlanning)
            .putBoolean(KEY_LIVE_NOTIFICATION, settings.liveNotificationEnabled)
            .putInt(KEY_MAX_STEPS, settings.maxStepsPerTask.coerceIn(3, 30))
            .putLong(KEY_STEP_TIMEOUT, settings.stepTimeoutMs.coerceIn(3_000L, 45_000L))
            .putInt(KEY_MAX_RETRIES, settings.maxRetriesPerStep.coerceIn(0, 5))
            .putBoolean(KEY_SYNC_HISTORY, settings.syncHistoryToBackend)
            .putString(KEY_OLLAMA_URL, settings.ollamaBaseUrl.trim())
            .putString(KEY_OLLAMA_MODEL, settings.ollamaModel.trim().ifBlank { OllamaReasoningProvider.DEFAULT_MODEL })
            .putInt(KEY_AUTONOMY_LEVEL, settings.autonomyLevelNumber.coerceIn(1, 4))
            .putString(KEY_ROUTING_POLICY, settings.routingPolicyName.ifBlank { "LOCAL_FIRST" })
            .apply()
    }

    fun loadPresets(): List<String> {
        val raw = prefs.getString(KEY_PRESETS_JSON, null) ?: return DEFAULT_PRESETS
        return runCatching {
            val arr = org.json.JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
            if (list.isEmpty()) DEFAULT_PRESETS else list
        }.getOrElse { DEFAULT_PRESETS }
    }

    fun savePresets(presets: List<String>) {
        val clean = presets.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
        val arr = org.json.JSONArray()
        clean.forEach { arr.put(it) }
        prefs.edit().putString(KEY_PRESETS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "am_agent_settings"
        private const val KEY_ENABLED = "agent_enabled"
        private const val KEY_CONFIRM_MEDIUM = "confirm_medium_risk"
        private const val KEY_OCR_CONSENT = "visual_ocr_consent"
        private const val KEY_VOICE_FEEDBACK = "voice_feedback_enabled"
        private const val KEY_CLOUD_PLANNING = "use_cloud_planning"
        private const val KEY_LIVE_NOTIFICATION = "live_notification_enabled"
        private const val KEY_MAX_STEPS = "max_steps_per_task"
        private const val KEY_STEP_TIMEOUT = "step_timeout_ms"
        private const val KEY_MAX_RETRIES = "max_retries_per_step"
        private const val KEY_SYNC_HISTORY = "sync_history_to_backend"
        private const val KEY_OLLAMA_URL = "ollama_base_url"
        private const val KEY_OLLAMA_MODEL = "ollama_model"
        private const val KEY_AUTONOMY_LEVEL = "autonomy_level_number"
        private const val KEY_ROUTING_POLICY = "routing_policy_name"
        private const val KEY_PRESETS_JSON = "custom_presets_json"

        val DEFAULT_PRESETS = listOf(
            "Open Chrome and search Kotlin coroutines",
            "WhatsApp par Amit ko message bhejo ki main kal aaunga",
            "Instagram par Rahul ki ID search karo aur visible info batao",
            "Read screen",
            "Ye PDF WhatsApp par Amit ko bhejo"
        )
    }
}
