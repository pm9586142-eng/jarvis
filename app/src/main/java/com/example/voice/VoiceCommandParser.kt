package com.example.voice

enum class LocalVoiceCommand {
    OPEN_SECURITY,
    TOGGLE_LOCKDOWN,
    CHECK_BATTERY,
    STOP,
    NEW_CHAT,
    TOGGLE_POWER_SAVING,
    ENABLE_POWER_SAVING,
    DISABLE_POWER_SAVING,
    TOGGLE_REDUCED_MOTION,
    ENABLE_REDUCED_MOTION,
    DISABLE_REDUCED_MOTION,
    OPEN_MAPS
}

sealed interface OpenJarvisVoiceDirective {
    data object OpenScreen : OpenJarvisVoiceDirective
    data object CheckEngines : OpenJarvisVoiceDirective
    data class DeepResearch(val query: String) : OpenJarvisVoiceDirective
    data class HybridSearch(val query: String) : OpenJarvisVoiceDirective
}

object VoiceCommandParser {

    private val WAKE_PREFIX_REGEX = Regex(
        "^(?:(?:hey|hi|ok|okay)\\s+)?(?:am\\s+ai|am|jarvis)(?:\\s+please)?\\s+"
    )
    private val QUESTION_LEAD_REGEX = Regex(
        "^(?:what|why|how|when|where|who|explain|describe|define|tell me about)\\b"
    )
    private val POWER_SAVING_PHRASE_REGEX = Regex(
        "\\b(?:power\\s+saving(?:\\s+mode)?|power\\s+save(?:\\s+mode)?|power\\s+saver(?:\\s+mode)?|battery\\s+saver(?:\\s+mode)?|low\\s+power(?:\\s+mode)?)\\b"
    )
    private val REDUCED_MOTION_PHRASE_REGEX = Regex(
        "\\b(?:reduced\\s+motion(?:\\s+mode)?|reduce\\s+motion(?:\\s+mode)?|motion\\s+reduction(?:\\s+mode)?|minimal\\s+(?:motion|animations?))\\b"
    )
    private val DISABLE_ACTION_REGEX = Regex(
        "\\b(?:turn\\s+off|switch\\s+off|disable|deactivate|stop|exit|end|cancel|off)\\b"
    )
    private val ENABLE_ACTION_REGEX = Regex(
        "\\b(?:turn\\s+on|switch\\s+on|enable|activate|start|on)\\b"
    )
    private val TOGGLE_ACTION_REGEX = Regex("\\b(?:toggle|flip)\\b")
    private val BARE_POWER_SAVING_REGEX = Regex(
        "^(?:(?:please|can you|could you|just|switch)\\s+)?(?:the\\s+)?(?:power\\s+saving(?:\\s+mode)?|power\\s+save(?:\\s+mode)?|power\\s+saver(?:\\s+mode)?|battery\\s+saver(?:\\s+mode)?|low\\s+power(?:\\s+mode)?)(?:\\s+(?:please|now))?$"
    )
    private val BARE_REDUCED_MOTION_REGEX = Regex(
        "^(?:(?:please|can you|could you|just|switch)\\s+)?(?:the\\s+)?(?:reduced\\s+motion(?:\\s+mode)?|reduce\\s+motion(?:\\s+mode)?|motion\\s+reduction(?:\\s+mode)?|minimal\\s+(?:motion|animations?))(?:\\s+(?:please|now))?$"
    )
    private val IMPERATIVE_REDUCE_MOTION_REGEX = Regex("\\breduce\\s+motion(?:\\s+mode)?\\b")

    private fun normalize(transcript: String): String {
        var text = transcript
            .lowercase()
            .replace(Regex("[^a-z0-9\\s']"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        repeat(2) {
            val stripped = WAKE_PREFIX_REGEX.replaceFirst(text, "").trim()
            if (stripped.isEmpty() || stripped == text) return@repeat
            text = stripped
        }
        return text
    }

    private fun parseModeCommand(normalized: String): LocalVoiceCommand? {
        if (normalized.isEmpty() || QUESTION_LEAD_REGEX.containsMatchIn(normalized)) {
            return null
        }

        if (POWER_SAVING_PHRASE_REGEX.containsMatchIn(normalized)) {
            return when {
                DISABLE_ACTION_REGEX.containsMatchIn(normalized) -> LocalVoiceCommand.DISABLE_POWER_SAVING
                ENABLE_ACTION_REGEX.containsMatchIn(normalized) -> LocalVoiceCommand.ENABLE_POWER_SAVING
                TOGGLE_ACTION_REGEX.containsMatchIn(normalized) ||
                    BARE_POWER_SAVING_REGEX.matches(normalized) -> LocalVoiceCommand.TOGGLE_POWER_SAVING
                else -> null
            }
        }

        if (REDUCED_MOTION_PHRASE_REGEX.containsMatchIn(normalized)) {
            return when {
                DISABLE_ACTION_REGEX.containsMatchIn(normalized) -> LocalVoiceCommand.DISABLE_REDUCED_MOTION
                ENABLE_ACTION_REGEX.containsMatchIn(normalized) -> LocalVoiceCommand.ENABLE_REDUCED_MOTION
                TOGGLE_ACTION_REGEX.containsMatchIn(normalized) -> LocalVoiceCommand.TOGGLE_REDUCED_MOTION
                IMPERATIVE_REDUCE_MOTION_REGEX.containsMatchIn(normalized) &&
                    BARE_REDUCED_MOTION_REGEX.matches(normalized) -> LocalVoiceCommand.ENABLE_REDUCED_MOTION
                BARE_REDUCED_MOTION_REGEX.matches(normalized) -> LocalVoiceCommand.TOGGLE_REDUCED_MOTION
                else -> null
            }
        }

        return null
    }

    fun parse(transcript: String): LocalVoiceCommand? {
        val normalized = normalize(transcript)

        if (normalized.isEmpty()) return null

        if (
            normalized == "stop" ||
            normalized == "stop listening" ||
            normalized == "stop speaking" ||
            normalized == "exit hands free" ||
            normalized == "exit hands free mode" ||
            normalized == "cancel"
        ) {
            return LocalVoiceCommand.STOP
        }

        parseModeCommand(normalized)?.let { return it }

        return when {
            normalized.contains("open security") ||
                normalized == "security" ||
                normalized == "security center" ||
                normalized.contains("show security") -> LocalVoiceCommand.OPEN_SECURITY

            normalized.contains("toggle lockdown") ||
                normalized == "lockdown" ||
                normalized.contains("emergency lockdown") ||
                normalized.contains("engage lockdown") ||
                normalized.contains("disengage lockdown") -> LocalVoiceCommand.TOGGLE_LOCKDOWN

            normalized.contains("what's my battery") ||
                normalized.contains("whats my battery") ||
                normalized.contains("what is my battery") ||
                normalized.contains("battery level") ||
                normalized.contains("battery status") ||
                normalized == "battery" -> LocalVoiceCommand.CHECK_BATTERY

            normalized == "new chat" ||
                normalized.contains("start new chat") ||
                normalized.contains("open new chat") ||
                normalized.contains("new session") -> LocalVoiceCommand.NEW_CHAT

            normalized == "open maps" ||
                normalized == "open map" ||
                normalized == "open am maps" ||
                normalized == "am maps" ||
                normalized == "maps explorer" ||
                normalized == "show map" ||
                normalized == "show maps" ||
                normalized.contains("open maps explorer") -> LocalVoiceCommand.OPEN_MAPS

            else -> null
        }
    }

    fun parseOpenJarvisDirective(transcript: String): OpenJarvisVoiceDirective? {
        val raw = transcript.trim()
        if (raw.isEmpty()) return null
        val normalized = normalize(raw)

        if (
            normalized == "open openjarvis" ||
            normalized == "openjarvis" ||
            normalized == "open open jarvis" ||
            normalized.contains("openjarvis kholo") ||
            normalized.contains("open jarvis kholo") ||
            raw.contains("ओपनजर्विस खोलो")
        ) {
            return OpenJarvisVoiceDirective.OpenScreen
        }

        if (
            normalized.contains("check openjarvis engines") ||
            normalized.contains("check local engines") ||
            normalized.contains("openjarvis engine status") ||
            normalized.contains("engine status check karo") ||
            raw.contains("इंजन चेक करो")
        ) {
            return OpenJarvisVoiceDirective.CheckEngines
        }

        val researchPrefixes = listOf(
            "deep research on ",
            "deep research about ",
            "run deep research on ",
            "openjarvis research ",
            "research karo "
        )
        for (prefix in researchPrefixes) {
            if (normalized.startsWith(prefix)) {
                val query = normalized.removePrefix(prefix).trim()
                if (query.length >= 2) {
                    return OpenJarvisVoiceDirective.DeepResearch(query)
                }
            }
        }
        if (raw.contains("डीप रिसर्च") && raw.length > 10) {
            val cleaned = raw.replace("डीप रिसर्च", "").trim()
            if (cleaned.length >= 2) {
                return OpenJarvisVoiceDirective.DeepResearch(cleaned)
            }
        }

        val hybridPrefixes = listOf(
            "search hybrid memory for ",
            "hybrid search ",
            "openjarvis search ",
            "hybrid memory search "
        )
        for (prefix in hybridPrefixes) {
            if (normalized.startsWith(prefix)) {
                val query = normalized.removePrefix(prefix).trim()
                if (query.length >= 2) {
                    return OpenJarvisVoiceDirective.HybridSearch(query)
                }
            }
        }

        return null
    }
}
