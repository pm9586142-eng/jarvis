package com.example.features

import android.content.Context
import com.example.BuildConfig
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class MacroStepType {
    OPEN_SCREEN,
    SMART_HOME_SCENE,
    SMART_HOME_DEVICE,
    AI_PROMPT,
    OPEN_WEBSITE,
    SPEAK_STATUS;

    companion object {
        fun fromRaw(raw: String): MacroStepType {
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: AI_PROMPT
        }
    }
}

data class MacroStep(
    val id: String,
    val type: MacroStepType,
    val label: String,
    val target: String,
    val param: String? = null
)

data class VoiceMacro(
    val id: String,
    val name: String,
    val triggerKeyword: String,
    val enabled: Boolean = true,
    val steps: List<MacroStep>,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val runCount: Int = 0,
    val lastRunAt: Long? = null,
    val syncStatus: String = "pending_upsert",
    val isDeleted: Boolean = false
)

data class MacroOptionItem(
    val value: String,
    val label: String
)

data class MacroTemplate(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val suggestedKeyword: String,
    val steps: List<MacroStep>
)

object MacroEngine {
    val SCREEN_OPTIONS: List<MacroOptionItem> = listOf(
        MacroOptionItem("smart_home", "Smart Home"),
        MacroOptionItem("dashboard", "Command Center"),
        MacroOptionItem("chat", "Neural Chat"),
        MacroOptionItem("voice", "Voice HUD"),
        MacroOptionItem("productivity", "Productivity & Tasks"),
        MacroOptionItem("memory", "Memory Vault"),
        MacroOptionItem("research", "Research Studio"),
        MacroOptionItem("brain_center", "Multi-AI Center"),
        MacroOptionItem("music_studio", "Music Studio"),
        MacroOptionItem("video_studio", "Video Studio"),
        MacroOptionItem("media_control", "YouTube & Media"),
        MacroOptionItem("security", "Security Center"),
        MacroOptionItem("telemetry", "System Telemetry")
    )

    val SMART_HOME_SCENE_OPTIONS: List<MacroOptionItem> = listOf(
        MacroOptionItem("LAB_FOCUS", "Set Lights to Focus"),
        MacroOptionItem("STEALTH", "Engage Stealth Night Lock"),
        MacroOptionItem("ALL_ACTIVE", "Full Power Matrix")
    )

    val MACRO_TEMPLATES: List<MacroTemplate> = listOf(
        MacroTemplate(
            id = "tpl_morning_routine",
            name = "Morning Routine",
            category = "DAILY",
            description = "Powers on smart home systems, opens Productivity, and delivers your morning AI briefing.",
            suggestedKeyword = "morning routine",
            steps = listOf(
                MacroStep(
                    id = "tpl_mr_1",
                    type = MacroStepType.SMART_HOME_SCENE,
                    label = "Full Power Matrix",
                    target = "ALL_ACTIVE"
                ),
                MacroStep(
                    id = "tpl_mr_2",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Productivity & Tasks",
                    target = "productivity"
                ),
                MacroStep(
                    id = "tpl_mr_3",
                    type = MacroStepType.AI_PROMPT,
                    label = "Morning Executive Briefing",
                    target = "Give me my concise morning briefing covering today's tasks, priorities, and focus plan."
                ),
                MacroStep(
                    id = "tpl_mr_4",
                    type = MacroStepType.SPEAK_STATUS,
                    label = "Speak: Morning Greeting",
                    target = "Good morning, Sir. All systems online and morning briefing ready."
                )
            )
        ),
        MacroTemplate(
            id = "tpl_security_lock",
            name = "Security Lock",
            category = "SECURITY",
            description = "Locks non-essential smart home devices into Stealth mode and opens Security Center.",
            suggestedKeyword = "security lock",
            steps = listOf(
                MacroStep(
                    id = "tpl_sl_1",
                    type = MacroStepType.SMART_HOME_SCENE,
                    label = "Engage Stealth Night Lock",
                    target = "STEALTH"
                ),
                MacroStep(
                    id = "tpl_sl_2",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Security Center",
                    target = "security"
                ),
                MacroStep(
                    id = "tpl_sl_3",
                    type = MacroStepType.SPEAK_STATUS,
                    label = "Speak: Perimeter Secured",
                    target = "Stealth night lock engaged and security perimeter active, Sir."
                )
            )
        ),
        MacroTemplate(
            id = "tpl_focus_protocol",
            name = "Focus Protocol",
            category = "PRODUCTIVITY",
            description = "Opens Smart Home, tunes lighting to Focus 4000K, and confirms deep-work readiness.",
            suggestedKeyword = "focus mode",
            steps = listOf(
                MacroStep(
                    id = "tpl_fp_1",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Smart Home",
                    target = "smart_home"
                ),
                MacroStep(
                    id = "tpl_fp_2",
                    type = MacroStepType.SMART_HOME_SCENE,
                    label = "Set Lights to Focus",
                    target = "LAB_FOCUS"
                ),
                MacroStep(
                    id = "tpl_fp_3",
                    type = MacroStepType.SPEAK_STATUS,
                    label = "Speak: Focus Ready",
                    target = "Focus lighting engaged. Ready for deep work, Sir."
                )
            )
        ),
        MacroTemplate(
            id = "tpl_night_wind_down",
            name = "Night Wind-Down",
            category = "DAILY",
            description = "Engages evening Stealth lighting, opens Music Studio for ambient audio, and says goodnight.",
            suggestedKeyword = "good night",
            steps = listOf(
                MacroStep(
                    id = "tpl_nw_1",
                    type = MacroStepType.SMART_HOME_SCENE,
                    label = "Engage Stealth Night Lock",
                    target = "STEALTH"
                ),
                MacroStep(
                    id = "tpl_nw_2",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Music Studio",
                    target = "music_studio"
                ),
                MacroStep(
                    id = "tpl_nw_3",
                    type = MacroStepType.SPEAK_STATUS,
                    label = "Speak: Evening Confirmation",
                    target = "Evening stealth lighting set. Have a restful night, Sir."
                )
            )
        ),
        MacroTemplate(
            id = "tpl_research_sprint",
            name = "Deep Research Sprint",
            category = "PRODUCTIVITY",
            description = "Sets Focus lights, switches to Research Studio, and opens Google Scholar.",
            suggestedKeyword = "research mode",
            steps = listOf(
                MacroStep(
                    id = "tpl_rs_1",
                    type = MacroStepType.SMART_HOME_SCENE,
                    label = "Set Lights to Focus",
                    target = "LAB_FOCUS"
                ),
                MacroStep(
                    id = "tpl_rs_2",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Research Studio",
                    target = "research"
                ),
                MacroStep(
                    id = "tpl_rs_3",
                    type = MacroStepType.OPEN_WEBSITE,
                    label = "Open Google Scholar",
                    target = "https://scholar.google.com"
                )
            )
        ),
        MacroTemplate(
            id = "tpl_system_diagnostic",
            name = "System Diagnostic Sweep",
            category = "SYSTEM",
            description = "Inspects System Telemetry, opens Security Center, and requests a full health summary.",
            suggestedKeyword = "system check",
            steps = listOf(
                MacroStep(
                    id = "tpl_sd_1",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open System Telemetry",
                    target = "telemetry"
                ),
                MacroStep(
                    id = "tpl_sd_2",
                    type = MacroStepType.OPEN_SCREEN,
                    label = "Open Security Center",
                    target = "security"
                ),
                MacroStep(
                    id = "tpl_sd_3",
                    type = MacroStepType.AI_PROMPT,
                    label = "Run AI: Health Check",
                    target = "Summarize my current system telemetry, pending tasks, and security perimeter status."
                )
            )
        )
    )

    private val WAKE_PREFIX_REGEX = Regex(
        "^(?:(?:hey|ok|okay|hi|hello|हे|ओके)\\s+)?(?:am\\s+ai|am|jarvis|ए\\s*एम|जार्विस)[,!?:.\\s-]*",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_PUNCT_REGEX = Regex("[।.!?]+$")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val INVOCATION_PREFIX_REGEX = Regex(
        "^(?:run|activate|execute|trigger|start)\\s+(?:macro\\s+)?",
        RegexOption.IGNORE_CASE
    )
    private val MACRO_PREFIX_REGEX = Regex("^macro\\s+", RegexOption.IGNORE_CASE)

    fun createFocusPresetSteps(nowMs: Long = System.currentTimeMillis()): List<MacroStep> {
        return listOf(
            MacroStep(
                id = "step_${nowMs}_1",
                type = MacroStepType.OPEN_SCREEN,
                label = "Open Smart Home",
                target = "smart_home"
            ),
            MacroStep(
                id = "step_${nowMs}_2",
                type = MacroStepType.SMART_HOME_SCENE,
                label = "Set Lights to Focus",
                target = "LAB_FOCUS"
            )
        )
    }

    fun instantiateTemplateSteps(
        template: MacroTemplate,
        nowMs: Long = System.currentTimeMillis()
    ): List<MacroStep> {
        return template.steps.mapIndexed { index, step ->
            step.copy(
                id = "step_${nowMs}_${index}_${UUID.randomUUID().toString().take(4)}"
            )
        }
    }

    fun getTemplateCategories(): List<String> {
        return listOf("ALL") + MACRO_TEMPLATES.map { it.category }.distinct()
    }

    fun filterTemplatesByCategory(category: String): List<MacroTemplate> {
        val clean = category.trim().uppercase()
        if (clean.isBlank() || clean == "ALL") return MACRO_TEMPLATES
        return MACRO_TEMPLATES.filter { it.category.equals(clean, ignoreCase = true) }
    }

    fun reorderSteps(
        steps: List<MacroStep>,
        fromIndex: Int,
        toIndex: Int
    ): List<MacroStep> {
        if (fromIndex == toIndex) return steps
        if (fromIndex !in steps.indices || toIndex !in steps.indices) return steps
        val mutable = steps.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable.toList()
    }

    fun normalizeMacroPhrase(rawText: String): String {
        return rawText
            .trim()
            .replace(WAKE_PREFIX_REGEX, "")
            .replace(TRAILING_PUNCT_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .lowercase()
    }

    fun stripMacroInvocationPrefix(normalized: String): String {
        return normalized
            .replace(INVOCATION_PREFIX_REGEX, "")
            .replace(MACRO_PREFIX_REGEX, "")
            .trim()
    }

    fun matchMacroByVoiceOrText(macros: List<VoiceMacro>, rawInput: String): VoiceMacro? {
        val normalized = normalizeMacroPhrase(rawInput)
        if (normalized.isBlank()) return null
        val withoutVerb = stripMacroInvocationPrefix(normalized)

        val candidates = macros
            .filter { it.enabled && !it.isDeleted && it.triggerKeyword.isNotBlank() && it.steps.isNotEmpty() }
            .sortedByDescending { it.triggerKeyword.trim().length }

        for (macro in candidates) {
            val kw = normalizeMacroPhrase(macro.triggerKeyword)
            if (kw.isBlank()) continue
            if (normalized == kw || withoutVerb == kw) {
                return macro
            }
        }
        return null
    }

    fun formatStepSummary(step: MacroStep): String {
        if (step.label.isNotBlank()) return step.label
        return when (step.type) {
            MacroStepType.OPEN_SCREEN -> {
                val opt = SCREEN_OPTIONS.firstOrNull { it.value == step.target }
                if (opt != null) "Open ${opt.label}" else "Open ${step.target}"
            }
            MacroStepType.SMART_HOME_SCENE -> {
                val opt = SMART_HOME_SCENE_OPTIONS.firstOrNull { it.value == step.target }
                opt?.label ?: "Smart Home Scene: ${step.target}"
            }
            MacroStepType.SMART_HOME_DEVICE -> "Toggle ${step.target}"
            MacroStepType.AI_PROMPT -> "Ask AM AI: ${step.target.take(48)}"
            MacroStepType.OPEN_WEBSITE -> "Open ${step.target}"
            MacroStepType.SPEAK_STATUS -> "Speak: \"${step.target.take(40)}\""
        }
    }

    fun getStepTypeBadgeLabel(type: MacroStepType): String {
        return when (type) {
            MacroStepType.OPEN_SCREEN -> "OPEN SCREEN"
            MacroStepType.SMART_HOME_SCENE -> "LIGHT SCENE"
            MacroStepType.SMART_HOME_DEVICE -> "DEVICE"
            MacroStepType.AI_PROMPT -> "AI PROMPT"
            MacroStepType.OPEN_WEBSITE -> "HTTPS"
            MacroStepType.SPEAK_STATUS -> "SPEAK"
        }
    }

    fun mergeMacrosSnapshot(localMacros: List<VoiceMacro>, cloudMacros: List<VoiceMacro>): List<VoiceMacro> {
        val byId = LinkedHashMap<String, VoiceMacro>()
        for (item in localMacros) {
            if (item.id.isNotBlank()) byId[item.id] = item
        }
        for (incoming in cloudMacros) {
            if (incoming.id.isBlank()) continue
            val existing = byId[incoming.id]
            val incomingTs = maxOf(incoming.updatedAt, incoming.createdAt)
            val existingTs = existing?.let { maxOf(it.updatedAt, it.createdAt) } ?: -1L
            if (existing == null || incomingTs >= existingTs) {
                if (existing?.isDeleted == true && !incoming.isDeleted && incomingTs <= existingTs) {
                    continue
                }
                byId[incoming.id] = incoming.copy(syncStatus = "synced")
            }
        }
        return byId.values
            .filter { !it.isDeleted }
            .sortedByDescending { maxOf(it.updatedAt, it.createdAt) }
    }

    fun stepToJson(step: MacroStep): JSONObject {
        return JSONObject().apply {
            put("id", step.id)
            put("type", step.type.name)
            put("label", step.label)
            put("target", step.target)
            if (!step.param.isNullOrBlank()) {
                put("param", step.param)
            }
        }
    }

    fun stepFromJson(obj: JSONObject): MacroStep? {
        val target = obj.optString("target", "").trim()
        if (target.isBlank()) return null
        val type = MacroStepType.fromRaw(obj.optString("type", "AI_PROMPT"))
        return MacroStep(
            id = obj.optString("id", "").ifBlank { "step_${UUID.randomUUID()}" },
            type = type,
            label = obj.optString("label", "").trim(),
            target = target,
            param = obj.optString("param", "").takeIf { it.isNotBlank() }
        )
    }

    fun macroToJson(macro: VoiceMacro): JSONObject {
        return JSONObject().apply {
            put("id", macro.id)
            put("name", macro.name)
            put("triggerKeyword", macro.triggerKeyword)
            put("enabled", macro.enabled)
            put("steps", JSONArray().apply {
                macro.steps.forEach { put(stepToJson(it)) }
            })
            put("createdAt", macro.createdAt)
            put("updatedAt", macro.updatedAt)
            put("runCount", macro.runCount)
            if (macro.lastRunAt != null) put("lastRunAt", macro.lastRunAt)
            put("syncStatus", macro.syncStatus)
            put("isDeleted", macro.isDeleted)
        }
    }

    fun macroFromJson(obj: JSONObject): VoiceMacro? {
        val id = obj.optString("id", "").trim()
        val name = obj.optString("name", "").trim()
        val kw = obj.optString("triggerKeyword", "").trim()
        if (id.isBlank() || name.isBlank() || kw.isBlank()) return null

        val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
        val steps = buildList {
            for (i in 0 until stepsArr.length()) {
                val stepObj = stepsArr.optJSONObject(i) ?: continue
                stepFromJson(stepObj)?.let { add(it) }
            }
        }
        val isDeleted = obj.optBoolean("isDeleted", false)
        if (!isDeleted && steps.isEmpty()) return null

        val now = System.currentTimeMillis()
        val lastRunRaw = obj.optLong("lastRunAt", 0L)
        return VoiceMacro(
            id = id,
            name = name,
            triggerKeyword = kw,
            enabled = obj.optBoolean("enabled", true),
            steps = steps,
            createdAt = obj.optLong("createdAt", now).takeIf { it > 0L } ?: now,
            updatedAt = obj.optLong("updatedAt", now).takeIf { it > 0L } ?: now,
            runCount = obj.optInt("runCount", 0).coerceAtLeast(0),
            lastRunAt = lastRunRaw.takeIf { it > 0L },
            syncStatus = obj.optString("syncStatus", "synced"),
            isDeleted = isDeleted
        )
    }

    fun macrosToJsonArray(macros: List<VoiceMacro>): JSONArray {
        return JSONArray().apply {
            macros.forEach { put(macroToJson(it)) }
        }
    }

    fun macrosFromJsonArray(arr: JSONArray): List<VoiceMacro> {
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                macroFromJson(obj)?.let { add(it) }
            }
        }
    }
}

class MacroRepository(
    context: Context,
    private val backendUrlProvider: () -> String,
    private val authTokenProvider: () -> String = { "" },
    private val userNamespaceProvider: () -> String = { "default" }
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    fun loadCachedMacros(): List<VoiceMacro> {
        val raw = prefs.getString(KEY_MACROS_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            MacroEngine.macrosFromJsonArray(JSONArray(raw))
        }.getOrDefault(emptyList())
    }

    fun saveCachedMacros(macros: List<VoiceMacro>) {
        prefs.edit().putString(KEY_MACROS_JSON, MacroEngine.macrosToJsonArray(macros).toString()).apply()
    }

    suspend fun fetchServerMacros(): Result<List<VoiceMacro>> = withContext(Dispatchers.IO) {
        val base = backendUrlProvider().trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
        }
        try {
            val req = Request.Builder()
                .url("$base/api/macros")
                .addHeader("Accept", "application/json")
                .applySyncHeaders()
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val root = JSONObject(raw)
                val arr = root.optJSONArray("macros") ?: JSONArray()
                Result.success(MacroEngine.macrosFromJsonArray(arr))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertMacroOnServer(macro: VoiceMacro): Boolean = withContext(Dispatchers.IO) {
        val base = backendUrlProvider().trim().trimEnd('/')
        if (base.isBlank()) return@withContext false
        try {
            val body = MacroEngine.macroToJson(macro).toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url("$base/api/macros")
                .addHeader("Accept", "application/json")
                .applySyncHeaders()
                .post(body)
                .build()
            http.newCall(req).execute().use { resp -> resp.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteMacroOnServer(macroId: String): Boolean = withContext(Dispatchers.IO) {
        val base = backendUrlProvider().trim().trimEnd('/')
        if (base.isBlank()) return@withContext false
        try {
            val req = Request.Builder()
                .url("$base/api/macros/${java.net.URLEncoder.encode(macroId, "UTF-8")}")
                .addHeader("Accept", "application/json")
                .applySyncHeaders()
                .delete()
                .build()
            http.newCall(req).execute().use { resp -> resp.isSuccessful || resp.code == 404 }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncMacrosWithServer(localMacros: List<VoiceMacro>): Result<List<VoiceMacro>> =
        withContext(Dispatchers.IO) {
            val base = backendUrlProvider().trim().trimEnd('/')
            if (base.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
            }
            try {
                val payload = JSONObject().apply {
                    put("macros", MacroEngine.macrosToJsonArray(localMacros))
                }
                val req = Request.Builder()
                    .url("$base/api/sync")
                    .addHeader("Accept", "application/json")
                    .applySyncHeaders()
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                http.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                    }
                    val root = JSONObject(raw)
                    val arr = root.optJSONArray("macros") ?: JSONArray()
                    val remote = MacroEngine.macrosFromJsonArray(arr)
                    Result.success(MacroEngine.mergeMacrosSnapshot(localMacros, remote))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun Request.Builder.applySyncHeaders(): Request.Builder {
        val sessionToken = authTokenProvider().trim()
        val appToken = runCatching { BuildConfig.APP_ACCESS_TOKEN.trim() }.getOrDefault("")
            .takeUnless { it.isBlank() || it.equals("UNSET", true) || it.equals("NONE", true) }
            .orEmpty()
        val effectiveToken = sessionToken.ifBlank { appToken }
        if (effectiveToken.isNotBlank()) {
            addHeader("Authorization", "Bearer $effectiveToken")
        }
        val ns = userNamespaceProvider().trim().ifBlank { "default" }
        addHeader("X-Jarvis-User-Id", ns)
        return this
    }

    companion object {
        private const val PREFS_NAME = "am_ai_macros_v1"
        private const val KEY_MACROS_JSON = "macros_json"
    }
}
