package com.example.agent.core

/**
 * Unified 12-class failure taxonomy for honest reporting and deterministic recovery.
 */
enum class AgentErrorKind(val label: String, val defaultRecovery: String) {
    NETWORK("Network", "Retry with backoff or switch to local offline fallback."),
    MODEL("Model / AI", "Fallback to next configured provider or rule planner."),
    AUTH("Authentication", "Pause task and prompt user to sign in."),
    PERMISSION("Permission", "Pause task and request missing Android permission."),
    ACCESSIBILITY("Accessibility", "Prompt user to enable Accessibility Service or use intent fallback."),
    STALE_UI("Stale UI", "Re-observe fresh screen snapshot and retry match once."),
    SCREEN_MISMATCH("Screen Mismatch", "Wait for transition; replan if wrong app remains active."),
    APP_CRASH("App Crash", "Retry app launch once; otherwise report honestly."),
    TIMEOUT("Timeout", "Cancel hung step cleanly and offer Retry or Stop."),
    TOOL_FAILURE("Tool Failure", "Surface adapter failure and try safe alternative."),
    UNCERTAIN_RESULT("Uncertain Result", "Mark UNVERIFIED and request visual user check."),
    USER_INTERRUPTION("User Interruption", "Suspend immediately (PAUSED_BY_USER) with resumable checkpoint.")
}

/**
 * Deterministic classifier translating execution error codes, messages, and context
 * into one of the 12 typed AgentErrorKind categories.
 */
object AgentErrorClassifier {
    fun classify(
        code: String?,
        message: String?,
        timedOut: Boolean = false
    ): AgentErrorKind {
        if (timedOut) return AgentErrorKind.TIMEOUT
        val c = code.orEmpty().uppercase()
        val m = message.orEmpty().lowercase()
        return when {
            c == "USER_INTERRUPTION" || c == "PAUSED_BY_USER" || m.contains("user took over") || m.contains("switched app") ->
                AgentErrorKind.USER_INTERRUPTION
            c == "ACCESSIBILITY_REQUIRED" || c == "SCREEN_UNAVAILABLE" || m.contains("accessibility service") ->
                AgentErrorKind.ACCESSIBILITY
            c == "PERMISSION_REQUIRED" || c == "CONTACTS_PERMISSION_REQUIRED" || c == "PERMISSION_DIALOG" || m.contains("permission") ->
                AgentErrorKind.PERMISSION
            c == "AUTH_REQUIRED" || c == "UNAUTHENTICATED" || m.contains("sign in") || m.contains("unauthorized") ->
                AgentErrorKind.AUTH
            c == "TIMEOUT" || c == "MAIN_THREAD_TIMEOUT" || m.contains("timed out") || m.contains("timeout") ->
                AgentErrorKind.TIMEOUT
            c == "NETWORK_ERROR" || c == "OFFLINE" || m.contains("unknownhost") || m.contains("network") || m.contains("unreachable") ->
                AgentErrorKind.NETWORK
            c == "MODEL_ERROR" || c == "OLLAMA_ERROR" || c == "INVALID_PLAN_JSON" || m.contains("model unavailable") || m.contains("llm") ->
                AgentErrorKind.MODEL
            c == "APP_CRASH" || m.contains("stopped unexpectedly") || m.contains("returned to launcher") ->
                AgentErrorKind.APP_CRASH
            c == "SCREEN_MISMATCH" || c == "WRONG_PACKAGE" || m.contains("wrong app") || m.contains("unexpected screen") ->
                AgentErrorKind.SCREEN_MISMATCH
            c == "STALE_UI" || c == "NO_SCREEN_TRANSITION" || c == "ELEMENT_NOT_FOUND" || m.contains("could not find") ->
                AgentErrorKind.STALE_UI
            c == "UNCERTAIN_RESULT" || c == "UNVERIFIED" || m.contains("could not be automatically verified") || m.contains("verify visually") ->
                AgentErrorKind.UNCERTAIN_RESULT
            else -> AgentErrorKind.TOOL_FAILURE
        }
    }
}
