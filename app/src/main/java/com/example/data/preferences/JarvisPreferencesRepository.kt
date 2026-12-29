package com.example.data.preferences

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.agents.JarvisAgent
import com.example.agents.JarvisLanguage
import com.example.ai.AndroidAiRoutingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class JarvisAccentTheme(
    val key: String,
    val label: String,
    val primary: Color,
    val bright: Color,
    val glow: Color
) {
    CYAN("CYAN", "Arc Cyan", Color(0xFF38BDF8), Color(0xFF7DD3FC), Color(0xFF0284C7)),
    VIOLET("VIOLET", "Synaptic Violet", Color(0xFFA78BFA), Color(0xFFC4B5FD), Color(0xFF7C3AED)),
    EMERALD("EMERALD", "Sentinel Emerald", Color(0xFF10B981), Color(0xFF6EE7B7), Color(0xFF059669)),
    GOLD("GOLD", "Mark Gold", Color(0xFFFBBF24), Color(0xFFFDE68A), Color(0xFFD97706)),
    CRIMSON("CRIMSON", "Defense Crimson", Color(0xFFF43F5E), Color(0xFFFDA4AF), Color(0xFFE11D48));

    companion object {
        fun fromKey(value: String?): JarvisAccentTheme =
            entries.find { it.key.equals(value, ignoreCase = true) } ?: CYAN
    }
}

enum class HudThemePreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val isLight: Boolean,
    val bgColor: Color,
    val surfaceColor: Color,
    val glassColor: Color,
    val borderColor: Color,
    val primaryColor: Color,
    val brightColor: Color,
    val glowColor: Color,
    val textPrimary: Color,
    val textMuted: Color
) {
    COSMIC_DEFAULT(
        id = "cosmic",
        label = "Cosmic Default",
        shortLabel = "COSMIC",
        isLight = false,
        bgColor = Color(0xFF020711),
        surfaceColor = Color(0xFF06111F),
        glassColor = Color(0xFF07172B),
        borderColor = Color(0xFF13385C),
        primaryColor = Color(0xFF00DDF5),
        brightColor = Color(0xFF55E5FF),
        glowColor = Color(0xFF168BFF),
        textPrimary = Color(0xFFF1F7FF),
        textMuted = Color(0xFFA9B9CC)
    ),
    ARC_CYAN(
        id = "arc_cyan",
        label = "Arc Cyan",
        shortLabel = "ARC CYAN",
        isLight = false,
        bgColor = Color(0xFF010A14),
        surfaceColor = Color(0xFF06162A),
        glassColor = Color(0xFF091E36),
        borderColor = Color(0xFF155E75),
        primaryColor = Color(0xFF22D3EE),
        brightColor = Color(0xFFA5F3FC),
        glowColor = Color(0xFF0EA5E9),
        textPrimary = Color(0xFFECFEFF),
        textMuted = Color(0xFF94A3B8)
    ),
    STARK_GOLD(
        id = "stark_gold",
        label = "Stark Gold",
        shortLabel = "STARK GOLD",
        isLight = false,
        bgColor = Color(0xFF090602),
        surfaceColor = Color(0xFF161005),
        glassColor = Color(0xFF211708),
        borderColor = Color(0xFF78350F),
        primaryColor = Color(0xFFFFB020),
        brightColor = Color(0xFFFDE68A),
        glowColor = Color(0xFFF59E0B),
        textPrimary = Color(0xFFFEF3C7),
        textMuted = Color(0xFFD6B98C)
    ),
    DEEP_OBSIDIAN(
        id = "deep_obsidian",
        label = "Deep Obsidian",
        shortLabel = "OBSIDIAN",
        isLight = false,
        bgColor = Color(0xFF030407),
        surfaceColor = Color(0xFF0B0F17),
        glassColor = Color(0xFF101622),
        borderColor = Color(0xFF334155),
        primaryColor = Color(0xFFCBD5E1),
        brightColor = Color(0xFFF1F5F9),
        glowColor = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF8FAFC),
        textMuted = Color(0xFF94A3B8)
    ),
    LIGHT_HUD(
        id = "light_hud",
        label = "Light HUD",
        shortLabel = "LIGHT HUD",
        isLight = true,
        bgColor = Color(0xFFF3F7FD),
        surfaceColor = Color(0xFFFFFFFF),
        glassColor = Color(0xFFE8F0FC),
        borderColor = Color(0xFFBBD0F0),
        primaryColor = Color(0xFF0057B8),
        brightColor = Color(0xFF0284C7),
        glowColor = Color(0xFF1D4ED8),
        textPrimary = Color(0xFF0F172A),
        textMuted = Color(0xFF475569)
    );

    companion object {
        fun fromId(value: String?): HudThemePreset =
            entries.find { it.id.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true) }
                ?: COSMIC_DEFAULT
    }
}

enum class DashboardLayoutMode(val key: String, val label: String) {
    COSMIC("COSMIC", "Cosmic Cockpit"),
    COMPACT("COMPACT", "Compact HUD"),
    FOCUS("FOCUS", "Focus Core"),
    CLASSIC("CLASSIC", "Classic Cards");

    companion object {
        fun fromKey(value: String?): DashboardLayoutMode =
            entries.find { it.key.equals(value, ignoreCase = true) } ?: COSMIC
    }
}

enum class CoreVisualMode(val key: String, val label: String) {
    HOLOGRAM_3D("hologram_3d", "3D HOLOGRAM"),
    ARC_REACTOR("arc_reactor", "ARC REACTOR");

    companion object {
        fun fromKey(value: String?): CoreVisualMode =
            entries.find { it.key.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true) }
                ?: ARC_REACTOR
    }
}

enum class QuickActionType(val key: String, val label: String) {
    PROMPT("PROMPT", "AI Command"),
    NAVIGATE("NAVIGATE", "Open Screen"),
    PROTOCOL("PROTOCOL", "Protocol");

    companion object {
        fun fromKey(value: String?): QuickActionType =
            entries.find { it.key.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true) }
                ?: PROMPT
    }
}

data class QuickCommandAction(
    val id: String,
    val label: String,
    val type: QuickActionType,
    val value: String,
    val iconKey: String = "bolt"
)

data class JarvisUserPreferences(
    val language: JarvisLanguage = JarvisLanguage.ENGLISH,
    val defaultAgent: JarvisAgent = JarvisAgent.JARVIS_PRIME,
    val speechRate: Float = 0.90f,
    val speechPitch: Float = 1.00f,
    val voiceVolume: Float = 1.0f,
    val voiceSensitivity: Float = 1.0f,
    val visualizerSensitivity: Float = 1.0f,
    val voiceMuted: Boolean = false,
    val voiceModeEnabled: Boolean = true,
    val femaleVoiceEnabled: Boolean = true,
    val neuralTtsEnabled: Boolean = true,
    val continuousConversationMode: Boolean = false,
    val autoSpeakReplies: Boolean = false,
    val autoSpeakDailySummary: Boolean = true,
    val webSearchEnabled: Boolean = true,
    val autoExtractMemories: Boolean = true,
    val accentTheme: JarvisAccentTheme = JarvisAccentTheme.CYAN,
    val hudThemePreset: HudThemePreset = HudThemePreset.COSMIC_DEFAULT,
    val dashboardLayoutMode: DashboardLayoutMode = DashboardLayoutMode.COSMIC,
    val coreVisualMode: CoreVisualMode = CoreVisualMode.ARC_REACTOR,
    val aiRoutingMode: AndroidAiRoutingMode = AndroidAiRoutingMode.HYBRID,
    val openJarvisServiceUrl: String = "",
    val customBackendUrl: String = "",
    val cloudAppModeEnabled: Boolean = true,
    val cloudAppUrl: String = "",
    val cachedRemoteConfigJson: String = "",
    val weatherCityName: String = JarvisPreferencesRepository.DEFAULT_WEATHER_CITY,
    val weatherLatitude: Double = JarvisPreferencesRepository.DEFAULT_WEATHER_LAT,
    val weatherLongitude: Double = JarvisPreferencesRepository.DEFAULT_WEATHER_LON,
    val preferManualLocation: Boolean = false,
    val powerSaving: Boolean = false,
    val reducedMotion: Boolean = false,
    val floatingOrbEnabled: Boolean = false,
    val floatingOrbHidden: Boolean = false,
    val floatingOrbEdge: String = "RIGHT",
    val floatingOrbYRatio: Float = 0.38f,
    val floatingOrbSizeDp: Int = 60,
    val quickActions: List<QuickCommandAction> = JarvisPreferencesRepository.DEFAULT_QUICK_ACTIONS
)

class JarvisPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.jarvisDataStore

    val preferencesFlow: Flow<JarvisUserPreferences> = dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            val lang = prefs[KEY_LANGUAGE]?.let { raw ->
                JarvisLanguage.entries.find { it.name == raw }
            } ?: JarvisLanguage.ENGLISH

            val agent = prefs[KEY_DEFAULT_AGENT]?.let { raw ->
                JarvisAgent.entries.find { it.name == raw }
            } ?: JarvisAgent.JARVIS_PRIME

            val routingMode = prefs[KEY_AI_ROUTING_MODE]?.let { raw ->
                AndroidAiRoutingMode.entries.find { it.name == raw }
            } ?: AndroidAiRoutingMode.HYBRID

            JarvisUserPreferences(
                language = lang,
                defaultAgent = agent,
                speechRate = (prefs[KEY_SPEECH_RATE] ?: 0.90f).coerceIn(0.5f, 2.0f),
                speechPitch = (prefs[KEY_SPEECH_PITCH] ?: 1.00f).coerceIn(0.5f, 2.0f),
                voiceVolume = (prefs[KEY_VOICE_VOLUME] ?: 1.0f).coerceIn(0f, 1.0f),
                voiceSensitivity = (prefs[KEY_VOICE_SENSITIVITY] ?: 1.0f).coerceIn(0.5f, 2.0f),
                visualizerSensitivity = (prefs[KEY_VISUALIZER_SENSITIVITY] ?: 1.0f).coerceIn(0.4f, 2.5f),
                voiceMuted = prefs[KEY_VOICE_MUTED] ?: false,
                voiceModeEnabled = prefs[KEY_VOICE_MODE_ENABLED] ?: true,
                femaleVoiceEnabled = prefs[KEY_FEMALE_VOICE] ?: true,
                neuralTtsEnabled = prefs[KEY_NEURAL_TTS] ?: true,
                continuousConversationMode = prefs[KEY_CONTINUOUS_MODE] ?: false,
                autoSpeakReplies = prefs[KEY_AUTO_SPEAK] ?: false,
                autoSpeakDailySummary = prefs[KEY_AUTO_SPEAK_DAILY_SUMMARY] ?: true,
                webSearchEnabled = prefs[KEY_WEB_SEARCH] ?: true,
                autoExtractMemories = prefs[KEY_AUTO_EXTRACT_MEMORIES] ?: true,
                accentTheme = JarvisAccentTheme.fromKey(prefs[KEY_ACCENT_THEME]),
                hudThemePreset = HudThemePreset.fromId(prefs[KEY_HUD_THEME_PRESET]),
                dashboardLayoutMode = DashboardLayoutMode.fromKey(prefs[KEY_DASHBOARD_LAYOUT_MODE]),
                coreVisualMode = CoreVisualMode.fromKey(prefs[KEY_CORE_VISUAL_MODE]),
                aiRoutingMode = routingMode,
                openJarvisServiceUrl = prefs[KEY_OPENJARVIS_SERVICE_URL] ?: "",
                customBackendUrl = prefs[KEY_CUSTOM_BACKEND_URL] ?: "",
                cloudAppModeEnabled = prefs[KEY_CLOUD_APP_MODE_ENABLED] ?: true,
                cloudAppUrl = prefs[KEY_CLOUD_APP_URL] ?: "",
                cachedRemoteConfigJson = prefs[KEY_CACHED_REMOTE_CONFIG_JSON] ?: "",
                weatherCityName = prefs[KEY_WEATHER_CITY_NAME]?.takeIf { it.isNotBlank() } ?: DEFAULT_WEATHER_CITY,
                weatherLatitude = prefs[KEY_WEATHER_LAT] ?: DEFAULT_WEATHER_LAT,
                weatherLongitude = prefs[KEY_WEATHER_LON] ?: DEFAULT_WEATHER_LON,
                preferManualLocation = prefs[KEY_PREFER_MANUAL_LOCATION] ?: false,
                powerSaving = prefs[KEY_POWER_SAVING] ?: false,
                reducedMotion = prefs[KEY_REDUCED_MOTION] ?: false,
                floatingOrbEnabled = prefs[KEY_FLOATING_ORB_ENABLED] ?: false,
                floatingOrbHidden = prefs[KEY_FLOATING_ORB_HIDDEN] ?: false,
                floatingOrbEdge = prefs[KEY_FLOATING_ORB_EDGE]?.takeIf { it == "LEFT" || it == "RIGHT" } ?: "RIGHT",
                floatingOrbYRatio = (prefs[KEY_FLOATING_ORB_Y_RATIO] ?: 0.38f).coerceIn(0f, 1f),
                floatingOrbSizeDp = (prefs[KEY_FLOATING_ORB_SIZE_DP] ?: 60).coerceIn(56, 64),
                quickActions = parseQuickActionsJson(prefs[KEY_QUICK_ACTIONS_JSON])
            )
        }

    suspend fun setLanguage(language: JarvisLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    suspend fun setFloatingOrbEnabled(enabled: Boolean) {
        dataStore.edit {
            it[KEY_FLOATING_ORB_ENABLED] = enabled
            if (!enabled) it[KEY_FLOATING_ORB_HIDDEN] = false
        }
    }

    suspend fun setFloatingOrbHidden(hidden: Boolean) {
        dataStore.edit { it[KEY_FLOATING_ORB_HIDDEN] = hidden }
    }

    suspend fun setFloatingOrbPosition(edge: String, yRatio: Float) {
        val safeEdge = if (edge.equals("LEFT", ignoreCase = true)) "LEFT" else "RIGHT"
        dataStore.edit {
            it[KEY_FLOATING_ORB_EDGE] = safeEdge
            it[KEY_FLOATING_ORB_Y_RATIO] = yRatio.coerceIn(0f, 1f)
        }
    }

    suspend fun setFloatingOrbSizeDp(sizeDp: Int) {
        dataStore.edit { it[KEY_FLOATING_ORB_SIZE_DP] = sizeDp.coerceIn(56, 64) }
    }

    suspend fun setDefaultAgent(agent: JarvisAgent) {
        dataStore.edit { it[KEY_DEFAULT_AGENT] = agent.name }
    }

    suspend fun setSpeechRate(rate: Float) {
        dataStore.edit { it[KEY_SPEECH_RATE] = rate.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        dataStore.edit { it[KEY_SPEECH_PITCH] = pitch.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setVoiceVolume(volume: Float) {
        dataStore.edit { it[KEY_VOICE_VOLUME] = volume.coerceIn(0f, 1.0f) }
    }

    suspend fun setVoiceSensitivity(sensitivity: Float) {
        dataStore.edit { it[KEY_VOICE_SENSITIVITY] = sensitivity.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setVisualizerSensitivity(sensitivity: Float) {
        dataStore.edit { it[KEY_VISUALIZER_SENSITIVITY] = sensitivity.coerceIn(0.4f, 2.5f) }
    }

    suspend fun setVoiceMuted(muted: Boolean) {
        dataStore.edit { it[KEY_VOICE_MUTED] = muted }
    }

    suspend fun setVoiceModeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_VOICE_MODE_ENABLED] = enabled }
    }

    suspend fun setFemaleVoiceEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_FEMALE_VOICE] = enabled }
    }

    suspend fun setNeuralTtsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NEURAL_TTS] = enabled }
    }

    suspend fun setContinuousConversationMode(enabled: Boolean) {
        dataStore.edit { it[KEY_CONTINUOUS_MODE] = enabled }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_SPEAK] = enabled }
    }

    suspend fun setAutoSpeakDailySummary(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_SPEAK_DAILY_SUMMARY] = enabled }
    }

    suspend fun setWebSearchEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_WEB_SEARCH] = enabled }
    }

    suspend fun setAutoExtractMemories(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_EXTRACT_MEMORIES] = enabled }
    }

    suspend fun setAccentTheme(theme: JarvisAccentTheme) {
        dataStore.edit { it[KEY_ACCENT_THEME] = theme.key }
    }

    suspend fun setHudThemePreset(preset: HudThemePreset) {
        dataStore.edit { it[KEY_HUD_THEME_PRESET] = preset.id }
    }

    suspend fun setDashboardLayoutMode(mode: DashboardLayoutMode) {
        dataStore.edit { it[KEY_DASHBOARD_LAYOUT_MODE] = mode.key }
    }

    suspend fun setCoreVisualMode(mode: CoreVisualMode) {
        dataStore.edit { it[KEY_CORE_VISUAL_MODE] = mode.key }
    }

    suspend fun setAiRoutingMode(mode: AndroidAiRoutingMode) {
        dataStore.edit { it[KEY_AI_ROUTING_MODE] = mode.name }
    }

    suspend fun setOpenJarvisServiceUrl(url: String) {
        dataStore.edit { it[KEY_OPENJARVIS_SERVICE_URL] = url.trim() }
    }

    suspend fun setCustomBackendUrl(url: String) {
        dataStore.edit { it[KEY_CUSTOM_BACKEND_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setCloudAppModeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CLOUD_APP_MODE_ENABLED] = enabled }
    }

    suspend fun setCloudAppUrl(url: String) {
        dataStore.edit { it[KEY_CLOUD_APP_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setCachedRemoteConfigJson(json: String) {
        dataStore.edit { it[KEY_CACHED_REMOTE_CONFIG_JSON] = json }
    }

    suspend fun setWeatherLocation(cityName: String, latitude: Double, longitude: Double) {
        dataStore.edit {
            it[KEY_WEATHER_CITY_NAME] = cityName.trim().ifBlank { DEFAULT_WEATHER_CITY }
            it[KEY_WEATHER_LAT] = latitude
            it[KEY_WEATHER_LON] = longitude
        }
    }

    suspend fun setPreferManualLocation(preferManual: Boolean) {
        dataStore.edit { it[KEY_PREFER_MANUAL_LOCATION] = preferManual }
    }

    suspend fun setPowerSaving(enabled: Boolean) {
        dataStore.edit { it[KEY_POWER_SAVING] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        dataStore.edit { it[KEY_REDUCED_MOTION] = enabled }
    }

    suspend fun setQuickActions(actions: List<QuickCommandAction>) {
        val sanitized = actions.mapIndexed { idx, action ->
            action.copy(
                id = action.id.trim().ifBlank { "qa_${System.currentTimeMillis()}_$idx" },
                label = action.label.trim().take(48),
                value = action.value.trim(),
                iconKey = action.iconKey.trim().ifBlank { "bolt" }
            )
        }.filter { it.label.isNotBlank() && it.value.isNotBlank() }
        dataStore.edit { it[KEY_QUICK_ACTIONS_JSON] = encodeQuickActionsJson(sanitized) }
    }

    suspend fun resetQuickActions() {
        dataStore.edit { it.remove(KEY_QUICK_ACTIONS_JSON) }
    }

    companion object {
        const val DEFAULT_WEATHER_CITY = "Surat, India"
        const val DEFAULT_WEATHER_LAT = 21.1702
        const val DEFAULT_WEATHER_LON = 72.8311

        val DEFAULT_QUICK_ACTIONS: List<QuickCommandAction> = listOf(
            QuickCommandAction(
                id = "qa_proto_morning",
                label = "Good Morning",
                type = QuickActionType.PROTOCOL,
                value = "GOOD_MORNING",
                iconKey = "sun"
            ),
            QuickCommandAction(
                id = "qa_proto_focus",
                label = "Focus Mode",
                type = QuickActionType.PROTOCOL,
                value = "FOCUS",
                iconKey = "bolt"
            ),
            QuickCommandAction(
                id = "qa_proto_diag",
                label = "Diagnostics",
                type = QuickActionType.PROTOCOL,
                value = "DIAGNOSTICS",
                iconKey = "speed"
            ),
            QuickCommandAction(
                id = "qa_briefing",
                label = "Daily Briefing",
                type = QuickActionType.PROMPT,
                value = "Give me a concise executive briefing covering my pending tasks, security status, and top priorities for today.",
                iconKey = "spark"
            ),
            QuickCommandAction(
                id = "qa_voice",
                label = "Voice HUD",
                type = QuickActionType.NAVIGATE,
                value = "VOICE_HUD",
                iconKey = "mic"
            ),
            QuickCommandAction(
                id = "qa_security",
                label = "Security Scan",
                type = QuickActionType.NAVIGATE,
                value = "SECURITY",
                iconKey = "shield"
            ),
            QuickCommandAction(
                id = "qa_research",
                label = "Research",
                type = QuickActionType.NAVIGATE,
                value = "RESEARCH_STUDIO",
                iconKey = "search"
            ),
            QuickCommandAction(
                id = "qa_agent",
                label = "Agent Control",
                type = QuickActionType.NAVIGATE,
                value = "AGENT_CONTROL_CENTER",
                iconKey = "rocket"
            )
        )

        fun encodeQuickActionsJson(actions: List<QuickCommandAction>): String {
            val array = JSONArray()
            actions.forEach { item ->
                val obj = JSONObject()
                obj.put("id", item.id)
                obj.put("label", item.label)
                obj.put("type", item.type.key)
                obj.put("value", item.value)
                obj.put("iconKey", item.iconKey)
                array.put(obj)
            }
            return array.toString()
        }

        fun parseQuickActionsJson(raw: String?): List<QuickCommandAction> {
            if (raw == null) return DEFAULT_QUICK_ACTIONS
            if (raw.isBlank()) return DEFAULT_QUICK_ACTIONS
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<QuickCommandAction>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim().ifBlank { "qa_$i" }
                    val label = obj.optString("label").trim()
                    val value = obj.optString("value").trim()
                    if (label.isBlank() || value.isBlank()) continue
                    val type = QuickActionType.fromKey(obj.optString("type"))
                    if (type == QuickActionType.NAVIGATE && value.equals("MAPS_EXPLORER", ignoreCase = true)) continue
                    val iconKey = obj.optString("iconKey").trim().ifBlank { "bolt" }
                    out.add(
                        QuickCommandAction(
                            id = id,
                            label = label,
                            type = type,
                            value = value,
                            iconKey = iconKey
                        )
                    )
                }
                out
            }.getOrElse { DEFAULT_QUICK_ACTIONS }
        }

        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_DEFAULT_AGENT = stringPreferencesKey("default_agent")
        private val KEY_SPEECH_RATE = floatPreferencesKey("speech_rate")
        private val KEY_SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        private val KEY_VOICE_VOLUME = floatPreferencesKey("voice_volume")
        private val KEY_VOICE_SENSITIVITY = floatPreferencesKey("voice_sensitivity")
        private val KEY_VISUALIZER_SENSITIVITY = floatPreferencesKey("visualizer_sensitivity")
        private val KEY_VOICE_MUTED = booleanPreferencesKey("voice_muted")
        private val KEY_VOICE_MODE_ENABLED = booleanPreferencesKey("voice_mode_enabled")
        private val KEY_FEMALE_VOICE = booleanPreferencesKey("female_voice_enabled")
        private val KEY_NEURAL_TTS = booleanPreferencesKey("neural_tts_enabled")
        private val KEY_CONTINUOUS_MODE = booleanPreferencesKey("continuous_conversation_mode")
        private val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        private val KEY_AUTO_SPEAK_DAILY_SUMMARY = booleanPreferencesKey("auto_speak_daily_summary")
        private val KEY_WEB_SEARCH = booleanPreferencesKey("web_search_enabled")
        private val KEY_AUTO_EXTRACT_MEMORIES = booleanPreferencesKey("auto_extract_memories")
        private val KEY_ACCENT_THEME = stringPreferencesKey("accent_theme")
        private val KEY_HUD_THEME_PRESET = stringPreferencesKey("hud_theme_preset")
        private val KEY_DASHBOARD_LAYOUT_MODE = stringPreferencesKey("dashboard_layout_mode")
        private val KEY_CORE_VISUAL_MODE = stringPreferencesKey("core_visual_mode")
        private val KEY_AI_ROUTING_MODE = stringPreferencesKey("ai_routing_mode")
        private val KEY_OPENJARVIS_SERVICE_URL = stringPreferencesKey("openjarvis_service_url")
        private val KEY_CUSTOM_BACKEND_URL = stringPreferencesKey("custom_backend_url")
        private val KEY_CLOUD_APP_MODE_ENABLED = booleanPreferencesKey("cloud_app_mode_enabled")
        private val KEY_CLOUD_APP_URL = stringPreferencesKey("cloud_app_url")
        private val KEY_CACHED_REMOTE_CONFIG_JSON = stringPreferencesKey("cached_remote_config_json")
        private val KEY_WEATHER_CITY_NAME = stringPreferencesKey("weather_city_name")
        private val KEY_WEATHER_LAT = doublePreferencesKey("weather_lat")
        private val KEY_WEATHER_LON = doublePreferencesKey("weather_lon")
        private val KEY_PREFER_MANUAL_LOCATION = booleanPreferencesKey("prefer_manual_location")
        private val KEY_POWER_SAVING = booleanPreferencesKey("power_saving")
        private val KEY_REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        private val KEY_FLOATING_ORB_ENABLED = booleanPreferencesKey("floating_orb_enabled")
        private val KEY_FLOATING_ORB_HIDDEN = booleanPreferencesKey("floating_orb_hidden")
        private val KEY_FLOATING_ORB_EDGE = stringPreferencesKey("floating_orb_edge")
        private val KEY_FLOATING_ORB_Y_RATIO = floatPreferencesKey("floating_orb_y_ratio")
        private val KEY_FLOATING_ORB_SIZE_DP = intPreferencesKey("floating_orb_size_dp")
        private val KEY_QUICK_ACTIONS_JSON = stringPreferencesKey("custom_quick_actions_json")
    }
}
