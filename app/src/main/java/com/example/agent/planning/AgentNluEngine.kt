package com.example.agent.planning

import com.example.agent.core.AgentLanguage
import com.example.agent.core.AgentMemoryManager
import com.example.agent.core.RiskClassifier

enum class AgentIntent {
    WHATSAPP_SEARCH_CONTACT,
    WHATSAPP_SEND_MESSAGE,
    WHATSAPP_CALL,
    WHATSAPP_READ_UNREAD,
    INSTAGRAM_SEARCH_ACCOUNT,
    INSTAGRAM_READ_PROFILE,
    INSTAGRAM_SEND_DM,
    INSTAGRAM_READ_DMS,
    FILE_SEARCH,
    FILE_SUMMARIZE,
    FILE_SHARE_TO_APP,
    OPEN_APP,
    SEARCH_IN_APP,
    READ_SCREEN,
    TAP_ELEMENT,
    LONG_PRESS_ELEMENT,
    TYPE_TEXT,
    SCROLL,
    SWIPE,
    NAVIGATE_BACK,
    NAVIGATE_HOME,
    OPEN_NOTIFICATIONS,
    COPY_TEXT,
    PASTE_TEXT,
    CLARIFY_NEEDED,
    BLOCKED,
    UNKNOWN
}

data class ParsedAgentCommand(
    val rawCommand: String,
    val language: AgentLanguage,
    val intent: AgentIntent,
    val targetApp: String? = null,
    val recipient: String? = null,
    val messageBody: String? = null,
    val query: String? = null,
    val fileQuery: String? = null,
    val direction: String? = null,
    val blockedReason: String? = null,
    val openProfileAndSummarize: Boolean = false,
    val confidence: Float = 0.90f
)

/**
 * Multilingual (English / Hindi Devanagari / Hinglish) intent classifier and entity extractor
 * powering the autonomous planner without requiring paid cloud APIs.
 */
object AgentNluEngine {
    private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
    private val HINGLISH_MARKERS = Regex(
        "(?i)\\b(par|pe|ko|ki|ka|ke|mein|me|bhejo|bhej|kholo|khol|karo|batao|dekho|dhundo|dhund|dhoondo|likho|aao|aaunga|nahi|hai|kya|ab|usko|unko|ye|yeh|is|mujhe|mera|meri|mere|kaise|raste)\\b"
    )

    private val APP_KEYWORDS = listOf(
        "whatsapp" to "WhatsApp",
        "whats app" to "WhatsApp",
        "whatsapp business" to "WhatsApp Business",
        "instagram" to "Instagram",
        "insta" to "Instagram",
        "chrome" to "Chrome",
        "youtube" to "YouTube",
        "yt" to "YouTube",
        "gmail" to "Gmail",
        "email" to "Gmail",
        "google" to "Google",
        "facebook" to "Facebook",
        "linkedin" to "LinkedIn",
        "twitter" to "X",
        "amazon" to "Amazon",
        "flipkart" to "Flipkart",
        "spotify" to "Spotify",
        "netflix" to "Netflix",
        "wikipedia" to "Wikipedia",
        "telegram" to "Telegram"
    )

    fun detectLanguage(text: String): AgentLanguage = when {
        DEVANAGARI_REGEX.containsMatchIn(text) -> AgentLanguage.HINDI
        HINGLISH_MARKERS.containsMatchIn(text) -> AgentLanguage.HINGLISH
        else -> AgentLanguage.ENGLISH
    }

    fun parse(rawInput: String, memory: AgentMemoryManager? = null): ParsedAgentCommand {
        val cleaned = rawInput.trim()
            .replace(Regex("(?i)^(?:hey\\s+)?(?:am|am\\s+ai|jarvis)[,\\s]+"), "")
            .trim()
        val lang = detectLanguage(cleaned)
        val lower = cleaned.lowercase()

        RiskClassifier.detectHardBlockReason(cleaned)?.let { reason ->
            return ParsedAgentCommand(
                rawCommand = rawInput,
                language = lang,
                intent = AgentIntent.BLOCKED,
                blockedReason = reason
            )
        }

        val app = detectApp(lower)

        // Cross-app PDF/File share: "ye PDF WhatsApp par Amit ko bhejo" / "send this PDF to Amit on WhatsApp"
        if (hasFileKeyword(lower) && (lower.contains("bhejo") || lower.contains("send") || lower.contains("share"))) {
            val recipientRaw = extractRecipient(cleaned)
            val resolvedRecipient = memory?.resolvePronounRecipient(recipientRaw)?.first ?: recipientRaw
            val resolvedFile = memory?.resolvePronounFile(extractFileName(cleaned))?.first
            return ParsedAgentCommand(
                rawCommand = rawInput,
                language = lang,
                intent = AgentIntent.FILE_SHARE_TO_APP,
                targetApp = app ?: "WhatsApp",
                recipient = resolvedRecipient,
                fileQuery = resolvedFile ?: "PDF"
            )
        }

        // File search / summarize
        if (hasFileKeyword(lower)) {
            val isSummary = lower.contains("summary") || lower.contains("summarize") || lower.contains("saraansh") || lower.contains("batao")
            val fileHint = memory?.resolvePronounFile(extractFileName(cleaned))?.first ?: extractFileName(cleaned)
            return ParsedAgentCommand(
                rawCommand = rawInput,
                language = lang,
                intent = if (isSummary) AgentIntent.FILE_SUMMARIZE else AgentIntent.FILE_SEARCH,
                fileQuery = fileHint
            )
        }

        // WhatsApp workflows
        if (app == "WhatsApp" || app == "WhatsApp Business") {
            if (lower.contains("unread") || lower.contains("summary") || lower.contains("read message") ||
                lower.contains("padho") || lower.contains("messages ka summary")
            ) {
                return ParsedAgentCommand(rawInput, lang, AgentIntent.WHATSAPP_READ_UNREAD, targetApp = app)
            }
            if (lower.contains("call") || lower.contains("phone lagao") || lower.contains("baat karao")) {
                val rawRec = extractRecipient(cleaned)
                val resolved = memory?.resolvePronounRecipient(rawRec)?.first ?: rawRec
                return ParsedAgentCommand(rawInput, lang, AgentIntent.WHATSAPP_CALL, targetApp = app, recipient = resolved)
            }
            if (lower.contains("message") || lower.contains("msg") || lower.contains("bhejo") ||
                lower.contains("send") || lower.contains("text")
            ) {
                val rawRec = extractRecipient(cleaned)
                val resolved = memory?.resolvePronounRecipient(rawRec)?.first ?: rawRec
                val body = extractMessageBody(cleaned)
                return ParsedAgentCommand(
                    rawCommand = rawInput,
                    language = lang,
                    intent = AgentIntent.WHATSAPP_SEND_MESSAGE,
                    targetApp = app,
                    recipient = resolved,
                    messageBody = body
                )
            }
            if (lower.contains("search") || lower.contains("dhundo") || lower.contains("dhoondo") || lower.contains("find")) {
                val rawRec = extractRecipient(cleaned) ?: extractSearchQuery(cleaned)
                return ParsedAgentCommand(rawInput, lang, AgentIntent.WHATSAPP_SEARCH_CONTACT, targetApp = app, recipient = rawRec, query = rawRec)
            }
            return ParsedAgentCommand(rawInput, lang, AgentIntent.OPEN_APP, targetApp = app)
        }

        // Instagram workflows
        if (app == "Instagram") {
            if (lower.contains("unread") || lower.contains("dm summary") || lower.contains("read dm") || lower.contains("messages padho")) {
                return ParsedAgentCommand(rawInput, lang, AgentIntent.INSTAGRAM_READ_DMS, targetApp = app)
            }
            if (lower.contains("dm") || lower.contains("message") || lower.contains("msg") ||
                lower.contains("bhejo") || lower.contains("send")
            ) {
                val rawRec = extractRecipient(cleaned)
                val resolved = memory?.resolvePronounRecipient(rawRec)?.first ?: rawRec
                val body = extractMessageBody(cleaned)
                return ParsedAgentCommand(
                    rawCommand = rawInput,
                    language = lang,
                    intent = AgentIntent.INSTAGRAM_SEND_DM,
                    targetApp = app,
                    recipient = resolved,
                    messageBody = body
                )
            }
            val wantsProfileInfo = lower.contains("bio") || lower.contains("visible") ||
                lower.contains("information") || lower.contains("profile") || lower.contains("batao")
            if (lower.contains("search") || lower.contains("dhundo") || lower.contains("find") || wantsProfileInfo) {
                val handleOrName = extractInstagramTarget(cleaned) ?: memory?.resolvePronounRecipient(null)?.first
                val intent = if (wantsProfileInfo && handleOrName != null && !lower.contains("search")) {
                    AgentIntent.INSTAGRAM_READ_PROFILE
                } else {
                    AgentIntent.INSTAGRAM_SEARCH_ACCOUNT
                }
                return ParsedAgentCommand(
                    rawCommand = rawInput,
                    language = lang,
                    intent = intent,
                    targetApp = app,
                    recipient = handleOrName,
                    query = handleOrName,
                    openProfileAndSummarize = wantsProfileInfo
                )
            }
            return ParsedAgentCommand(rawInput, lang, AgentIntent.OPEN_APP, targetApp = app)
        }

        // Pronoun follow-up message ("ab usko message bhejo: ...") without app name
        if ((lower.contains("message") || lower.contains("msg") || lower.contains("dm") || lower.contains("bhejo")) &&
            (lower.contains("usko") || lower.contains("unko") || lower.contains("him") || lower.contains("her") ||
                Regex("(?i)\\b(?:amit|rahul|priya|ko)\\b").containsMatchIn(cleaned))
        ) {
            val rawRec = extractRecipient(cleaned)
            val (resolvedName, kind) = memory?.resolvePronounRecipient(rawRec) ?: Pair(rawRec, null)
            val body = extractMessageBody(cleaned)
            val targetApp = if (kind == "instagram_handle" || lower.contains("dm")) "Instagram" else "WhatsApp"
            val intent = if (targetApp == "Instagram") AgentIntent.INSTAGRAM_SEND_DM else AgentIntent.WHATSAPP_SEND_MESSAGE
            return ParsedAgentCommand(rawInput, lang, intent, targetApp = targetApp, recipient = resolvedName, messageBody = body)
        }

        // Multi-step app search (e.g., "Open Chrome and search Kotlin coroutines")
        if (app != null && (lower.contains("search") || lower.contains("dhundo") || lower.contains("find") || lower.contains("play"))) {
            val query = extractSearchQuery(cleaned)
            return ParsedAgentCommand(rawInput, lang, AgentIntent.SEARCH_IN_APP, targetApp = app, query = query)
        }

        // Screen navigation & accessibility actions
        return when {
            lower.contains("go back") || lower == "back" || lower.contains("peeche jao") || lower.contains("piche jao") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.NAVIGATE_BACK)
            lower.contains("go home") || lower == "home" || lower.contains("home screen") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.NAVIGATE_HOME)
            lower.contains("notification") && (lower.contains("open") || lower.contains("kholo") || lower.contains("show")) ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.OPEN_NOTIFICATIONS)
            lower.contains("scroll") -> {
                val dir = if (lower.contains("up") || lower.contains("upar")) "up" else "down"
                ParsedAgentCommand(rawInput, lang, AgentIntent.SCROLL, direction = dir)
            }
            lower.contains("swipe") -> {
                val dir = when {
                    lower.contains("left") -> "left"
                    lower.contains("right") -> "right"
                    lower.contains("down") -> "down"
                    else -> "up"
                }
                ParsedAgentCommand(rawInput, lang, AgentIntent.SWIPE, direction = dir)
            }
            lower.startsWith("long press ") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.LONG_PRESS_ELEMENT, query = cleaned.removePrefix("long press ").trim())
            lower.startsWith("tap ") || lower.startsWith("click ") ->
                ParsedAgentCommand(
                    rawInput, lang, AgentIntent.TAP_ELEMENT,
                    query = cleaned.replace(Regex("(?i)^(?:tap|click)(?:\\s+on)?\\s+"), "").trim()
                )
            lower.startsWith("type ") || lower.startsWith("enter ") ->
                ParsedAgentCommand(
                    rawInput, lang, AgentIntent.TYPE_TEXT,
                    messageBody = cleaned.replace(Regex("(?i)^(?:type|enter)\\s+"), "").trim()
                )
            lower.contains("copy") && lower.contains("text") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.COPY_TEXT)
            lower.contains("paste") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.PASTE_TEXT)
            lower.contains("read screen") || lower.contains("what is on") || lower.contains("screen par kya") ||
                lower.contains("visible information") || lower.contains("batao ki") ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.READ_SCREEN)
            app != null ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.OPEN_APP, targetApp = app)
            Regex("(?i)^(?:open|launch|kholo)\\s+(.+)$").containsMatchIn(cleaned) -> {
                val match = Regex("(?i)^(?:open|launch|kholo)\\s+(.+)$").find(cleaned)
                val guessedApp = match?.groupValues?.getOrNull(1)?.trim()
                    ?.replace(Regex("(?i)\\s+(?:app|kholo)$"), "")?.trim()
                ParsedAgentCommand(rawInput, lang, AgentIntent.OPEN_APP, targetApp = guessedApp)
            }
            else ->
                ParsedAgentCommand(rawInput, lang, AgentIntent.UNKNOWN, query = cleaned)
        }
    }

    private fun detectApp(lower: String): String? {
        for ((keyword, label) in APP_KEYWORDS) {
            if (Regex("(?i)\\b${Regex.escape(keyword)}\\b").containsMatchIn(lower)) {
                return label
            }
        }
        return null
    }

    private fun hasFileKeyword(lower: String): Boolean =
        Regex("(?i)\\b(?:pdf|downloads?|document|doc|file)\\b").containsMatchIn(lower)

    private fun extractFileName(text: String): String? {
        val explicitPdf = Regex("([\\w\\-. ]+\\.pdf)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!explicitPdf.isNullOrBlank()) return explicitPdf
        if (text.contains("pdf", ignoreCase = true)) return "PDF"
        return null
    }

    private fun extractRecipient(text: String): String? {
        // Hinglish: "Amit ko message bhejo" / "WhatsApp par Rahul ko search karo"
        Regex("(?i)(?:par|pe|on)\\s+([\\p{L}0-9._\\s]{2,32}?)\\s+(?:ko|ki\\s+id)\\b").find(text)?.let {
            val v = it.groupValues[1].trim()
            if (v.isNotBlank()) return v
        }
        Regex("(?i)\\b([\\p{L}0-9._]{2,24})\\s+ko\\s+(?:message|msg|dm|call|search|phone)").find(text)?.let {
            val v = it.groupValues[1].trim()
            if (v.isNotBlank() && !v.equals("whatsapp", true) && !v.equals("instagram", true)) return v
        }
        // English: "message to Amit", "call Amit", "send DM to Rahul"
        Regex("(?i)(?:message|msg|dm|text|call|send(?:\\s+\\w+)?\\s+to)\\s+([\\p{L}0-9._]+)").find(text)?.let {
            val v = it.groupValues[1].trim()
            if (v.lowercase() !in setOf("to", "on", "a", "an", "the", "whatsapp", "instagram", "him", "her", "me", "my", "this")) {
                return v
            }
            if (v.lowercase() in setOf("him", "her")) return v
        }
        Regex("(?i)\\bto\\s+([\\p{L}0-9._]+)").find(text)?.let {
            val v = it.groupValues[1].trim()
            if (v.lowercase() !in setOf("whatsapp", "instagram", "chrome")) return v
        }
        return null
    }

    private fun extractInstagramTarget(text: String): String? {
        Regex("(?i)@([a-z0-9._]{2,30})").find(text)?.let { return it.groupValues[1] }
        Regex("(?i)(?:par|pe|on)\\s+([\\p{L}0-9._\\s]{2,32}?)\\s+(?:ki\\s+id|ka\\s+profile|profile|ko)\\b").find(text)?.let {
            return it.groupValues[1].trim()
        }
        Regex("(?i)(?:search|find|open)\\s+(?:for\\s+)?([\\p{L}0-9._\\s]{2,32}?)\\s*(?:on\\s+instagram|profile|account|id|$)").find(text)?.let {
            val candidate = it.groupValues[1].trim()
            if (candidate.isNotBlank() && !candidate.equals("instagram", true)) return candidate
        }
        return extractRecipient(text)
    }

    private fun extractMessageBody(text: String): String? {
        // Explicit "ki ..." Hinglish clause
        Regex("(?i)\\bki\\s+(.+)$").find(text)?.let {
            val v = it.groupValues[1].trim().trim('"', '\'', '।', '.')
            if (v.isNotBlank()) return v
        }
        // Colon style: "message bhejo: Main 10 minute mein..."
        val colonIdx = text.indexOf(':')
        if (colonIdx in 1 until text.lastIndex) {
            val v = text.substring(colonIdx + 1).trim().trim('"', '\'')
            if (v.isNotBlank()) return v
        }
        // English "saying ..." or "that ..."
        Regex("(?i)\\b(?:saying|that)\\s+(.+)$").find(text)?.let {
            val v = it.groupValues[1].trim().trim('"', '\'')
            if (v.isNotBlank()) return v
        }
        return null
    }

    private fun extractSearchQuery(text: String): String? {
        Regex("(?i)(?:search|find|dhundo|dhoondo|play)(?:\\s+for|\\s+karo)?\\s+(.+?)(?:\\s+on\\s+\\w+|\\s+in\\s+\\w+|\\s+karo|$)").find(text)?.let {
            val v = it.groupValues[1].trim()
                .replace(Regex("(?i)^(?:chrome|youtube|google|spotify|amazon|flipkart|wikipedia)\\s+(?:par|pe|mein|and)?\\s*"), "")
                .trim()
            if (v.isNotBlank()) return v
        }
        return null
    }
}
