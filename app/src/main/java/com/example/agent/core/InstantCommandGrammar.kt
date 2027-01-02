package com.example.agent.core

import java.util.Locale

enum class InstantCommandKind {
    SCROLL_UP,
    SCROLL_DOWN,
    BACK,
    HOME,
    OPEN_APP,
    OPEN_URL,
    POINT_HINT,
    REPEAT_LAST,
    PAUSE,
    STOP,
    CLEAR_OVERLAY,
    NEXT_TAB,
    PREV_TAB
}

data class InstantCommandResult(
    val kind: InstantCommandKind,
    val argument: String = "",
    val label: String = kind.name.lowercase(Locale.US),
    val repeatedFromPrevious: Boolean = false
)

/**
 * Deterministic ~1 ms local command grammar (no LLM call) inspired by Freefall v0.5.0.
 * Handles simple navigation, scroll, repeat ("again" / "a little more" within 15 s),
 * overlay clearing, and tab commands across English, Hindi, and Hinglish.
 */
object InstantCommandGrammar {
    const val REPEAT_WINDOW_MS: Long = 15_000L

    private val SCROLL_DOWN_RE = Regex("^(?:please\\s+)?(?:scroll\\s+down|page\\s+down|move\\s+down|niche\\s+(?:scroll|jao|karo)|नीचे\\s*(?:स्क्रॉल|जाओ)?)$", RegexOption.IGNORE_CASE)
    private val SCROLL_UP_RE = Regex("^(?:please\\s+)?(?:scroll\\s+up|page\\s+up|move\\s+up|upar\\s+(?:scroll|jao|karo)|ऊपर\\s*(?:स्क्रॉल|जाओ)?)$", RegexOption.IGNORE_CASE)
    private val BACK_RE = Regex("^(?:go\\s+back|back|navigate\\s+back|piche\\s+jao|peeche\\s+jao|पीछे\\s*जाओ)$", RegexOption.IGNORE_CASE)
    private val HOME_RE = Regex("^(?:go\\s+home|home\\s+screen|home|ghar\\s+jao|होम\\s*स्क्रीन)$", RegexOption.IGNORE_CASE)
    private val PAUSE_RE = Regex("^(?:pause|hold\\s+on|wait|ruko|रुको)$", RegexOption.IGNORE_CASE)
    private val STOP_RE = Regex("^(?:stop|cancel|abort|band\\s+karo|ruk\\s+jao|रोको|बंद\\s*करो)$", RegexOption.IGNORE_CASE)
    private val CLEAR_RE = Regex("^(?:clear\\s+overlay|clear\\s+ink|clear\\s+highlight|hide\\s+guide|overlay\\s+hatao)$", RegexOption.IGNORE_CASE)
    private val NEXT_TAB_RE = Regex("^(?:next\\s+tab|agla\\s+tab|अगला\\s*टैब)$", RegexOption.IGNORE_CASE)
    private val PREV_TAB_RE = Regex("^(?:prev(?:ious)?\\s+tab|pichla\\s+tab|पिछला\\s*टैब)$", RegexOption.IGNORE_CASE)
    private val REPEAT_RE = Regex("^(?:again|do\\s+it\\s+again|a\\s+little\\s+more|more|same\\s+again|phir\\s+se|thoda\\s+aur|और\\s*थोड़ा|फिर\\s*से)$", RegexOption.IGNORE_CASE)
    private val OPEN_URL_RE = Regex("^(?:open|visit|go\\s+to)\\s+(https?://\\S+)$", RegexOption.IGNORE_CASE)
    private val OPEN_APP_RE = Regex("^(?:open|launch|start)\\s+([a-zA-Z0-9][a-zA-Z0-9\\s._-]{1,40})$", RegexOption.IGNORE_CASE)
    private val OPEN_APP_HI_RE = Regex("^([a-zA-Z0-9\\u0900-\\u097F][a-zA-Z0-9\\u0900-\\u097F\\s._-]{1,40})\\s+(?:kholo|khol|open\\s+karo|खोलो)$", RegexOption.IGNORE_CASE)
    private val POINT_RE = Regex("^(?:point\\s+(?:at|to)|highlight|show\\s+me\\s+where)\\s+(.{2,60})$", RegexOption.IGNORE_CASE)

    private val REPEATABLE_KINDS = setOf(
        InstantCommandKind.SCROLL_UP,
        InstantCommandKind.SCROLL_DOWN,
        InstantCommandKind.BACK,
        InstantCommandKind.NEXT_TAB,
        InstantCommandKind.PREV_TAB
    )

    fun parse(
        rawInput: String,
        lastCommand: InstantCommandResult? = null,
        lastCommandAtMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): InstantCommandResult? {
        val text = rawInput.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty() || text.length > 80) return null

        // Safety gate: never fast-path risky/blocked commands
        if (RiskClassifier.detectHardBlockReason(text) != null) return null

        if (REPEAT_RE.matches(text)) {
            val withinWindow = lastCommand != null &&
                lastCommandAtMs > 0L &&
                (nowMs - lastCommandAtMs) in 0..REPEAT_WINDOW_MS &&
                lastCommand.kind in REPEATABLE_KINDS
            return if (withinWindow) {
                lastCommand!!.copy(repeatedFromPrevious = true)
            } else {
                null
            }
        }

        return when {
            SCROLL_DOWN_RE.matches(text) -> InstantCommandResult(InstantCommandKind.SCROLL_DOWN, "down", "Scroll down")
            SCROLL_UP_RE.matches(text) -> InstantCommandResult(InstantCommandKind.SCROLL_UP, "up", "Scroll up")
            BACK_RE.matches(text) -> InstantCommandResult(InstantCommandKind.BACK, "", "Go back")
            HOME_RE.matches(text) -> InstantCommandResult(InstantCommandKind.HOME, "", "Go home")
            PAUSE_RE.matches(text) -> InstantCommandResult(InstantCommandKind.PAUSE, "", "Pause")
            STOP_RE.matches(text) -> InstantCommandResult(InstantCommandKind.STOP, "", "Stop")
            CLEAR_RE.matches(text) -> InstantCommandResult(InstantCommandKind.CLEAR_OVERLAY, "", "Clear overlay")
            NEXT_TAB_RE.matches(text) -> InstantCommandResult(InstantCommandKind.NEXT_TAB, "", "Next tab")
            PREV_TAB_RE.matches(text) -> InstantCommandResult(InstantCommandKind.PREV_TAB, "", "Previous tab")
            else -> {
                OPEN_URL_RE.find(text)?.let {
                    val url = it.groupValues[1].trim()
                    return InstantCommandResult(InstantCommandKind.OPEN_URL, url, "Open $url")
                }
                POINT_RE.find(text)?.let {
                    val target = it.groupValues[1].trim()
                    return InstantCommandResult(InstantCommandKind.POINT_HINT, target, "Highlight $target")
                }
                OPEN_APP_RE.find(text)?.let {
                    val app = it.groupValues[1].trim()
                    if (app.contains(" and ", ignoreCase = true) || app.contains(" then ", ignoreCase = true)) return null
                    return InstantCommandResult(InstantCommandKind.OPEN_APP, app, "Open $app")
                }
                OPEN_APP_HI_RE.find(text)?.let {
                    val app = it.groupValues[1].trim()
                    return InstantCommandResult(InstantCommandKind.OPEN_APP, app, "Open $app")
                }
                null
            }
        }
    }
}
