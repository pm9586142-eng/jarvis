package com.example.agent.live

import com.example.agent.core.AgentDecisionEngine
import com.example.agent.core.AgentReadinessSnapshot
import com.example.agent.core.AppScopedNotesStore
import com.example.agent.core.InstantCommandResult
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.SixClockTelemetryBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * Operating mode for the dedicated AM AI Freefall module.
 * Defaults to [GUIDE] (non-acting visual highlights first) per user preference.
 */
enum class FreefallOperatingMode(val label: String, val shortHint: String) {
    GUIDE("Guide", "Visual highlights only — never taps or types automatically"),
    CONFIRM("Confirm", "Acts with approval gate before risky or external actions"),
    DRY_RUN("Dry-Run", "Previews planned steps without acting or highlighting")
}

enum class FreefallRuntimeStatus(val label: String) {
    IDLE("IDLE"),
    OBSERVING("OBSERVING"),
    GUIDING("GUIDING"),
    AWAITING_CONFIRMATION("CONFIRM"),
    PAUSED("PAUSED"),
    PRIVACY_HOLD("PRIVACY HOLD"),
    STOPPED("STOPPED"),
    ERROR("ERROR")
}

data class FreefallTimelineItem(
    val id: String,
    val kind: String,
    val summary: String,
    val mode: FreefallOperatingMode,
    val timestampMs: Long = System.currentTimeMillis()
)

data class FreefallUiState(
    val operatingMode: FreefallOperatingMode = FreefallOperatingMode.GUIDE,
    val status: FreefallRuntimeStatus = FreefallRuntimeStatus.IDLE,
    val statusMessage: String = "Ready in Guide mode (visual highlights only).",
    val activePackage: String = "",
    val activeGoal: String = "",
    val privacyReason: String? = null,
    val lastGuideHint: String? = null,
    val sendScreenshots: Boolean = false,
    val timeline: List<FreefallTimelineItem> = emptyList(),
    val lastInstantCommand: InstantCommandResult? = null,
    val lastInstantAtMs: Long = 0L
)

/**
 * Shared reactive controller connecting the Home Freefall card, the dedicated
 * FreefallScreen workspace, and the existing SkydiveSession live engine.
 * Keeps all notes, readiness snapshots, and six-clock traces strictly local.
 */
object FreefallSessionController {
    private const val MAX_TIMELINE_ITEMS = 60

    private val _state = MutableStateFlow(FreefallUiState())
    val state: StateFlow<FreefallUiState> = _state.asStateFlow()

    fun setOperatingMode(mode: FreefallOperatingMode) {
        _state.update {
            it.copy(
                operatingMode = mode,
                statusMessage = when (mode) {
                    FreefallOperatingMode.GUIDE -> "Guide mode active: visual highlights only."
                    FreefallOperatingMode.CONFIRM -> "Confirm mode active: risky actions require approval."
                    FreefallOperatingMode.DRY_RUN -> "Dry-Run mode active: preview plans without acting."
                }
            )
        }
    }

    fun setSendScreenshots(enabled: Boolean) {
        _state.update { it.copy(sendScreenshots = enabled) }
    }

    fun onSessionStarted(goal: String, mode: FreefallOperatingMode) {
        _state.update {
            it.copy(
                operatingMode = mode,
                status = if (mode == FreefallOperatingMode.GUIDE) FreefallRuntimeStatus.GUIDING else FreefallRuntimeStatus.OBSERVING,
                activeGoal = PromptInjectionFence.redactSensitiveSecrets(goal).take(240),
                privacyReason = null,
                statusMessage = "Starting ${mode.label} session..."
            )
        }
    }

    fun onStatusUpdate(
        status: FreefallRuntimeStatus,
        message: String,
        activePackage: String? = null,
        privacyReason: String? = null
    ) {
        val safeMessage = PromptInjectionFence.redactSensitiveSecrets(message).take(280)
        _state.update {
            it.copy(
                status = status,
                statusMessage = safeMessage,
                activePackage = activePackage ?: it.activePackage,
                privacyReason = privacyReason
            )
        }
    }

    fun onGuideHighlight(hint: String?) {
        _state.update {
            it.copy(
                lastGuideHint = hint?.let { raw -> PromptInjectionFence.redactSensitiveSecrets(raw).take(160) }
            )
        }
    }

    fun recordInstantCommand(cmd: InstantCommandResult, atMs: Long = System.currentTimeMillis()) {
        _state.update { it.copy(lastInstantCommand = cmd, lastInstantAtMs = atMs) }
    }

    fun appendTimeline(kind: String, summary: String, mode: FreefallOperatingMode = _state.value.operatingMode) {
        val safeSummary = PromptInjectionFence.redactSensitiveSecrets(summary).take(240)
        val entry = FreefallTimelineItem(
            id = "ff_${System.currentTimeMillis()}_${_state.value.timeline.size}",
            kind = kind.uppercase(),
            summary = safeSummary,
            mode = mode
        )
        _state.update { current ->
            current.copy(timeline = (listOf(entry) + current.timeline).take(MAX_TIMELINE_ITEMS))
        }
    }

    fun recordTypedAction(actionLabel: String, rawText: String, mode: FreefallOperatingMode = _state.value.operatingMode) {
        val redacted = AgentDecisionEngine.formatTypedTextLog(rawText, actionLabel)
        val safeLabel = PromptInjectionFence.redactSensitiveSecrets(actionLabel).take(80)
        val entry = FreefallTimelineItem(
            id = "ff_${System.currentTimeMillis()}_${_state.value.timeline.size}",
            kind = "TYPE",
            summary = "Input $redacted into '$safeLabel'".take(240),
            mode = mode
        )
        _state.update { current ->
            current.copy(timeline = (listOf(entry) + current.timeline).take(MAX_TIMELINE_ITEMS))
        }
    }

    fun onStopped(reason: String = "Session stopped.") {
        _state.update {
            it.copy(
                status = FreefallRuntimeStatus.STOPPED,
                privacyReason = null,
                lastGuideHint = null,
                statusMessage = reason
            )
        }
        appendTimeline("STOP", reason)
    }

    fun shouldExecuteDirectly(mode: FreefallOperatingMode, action: String): Boolean {
        if (action == "clear" || action == "done" || action == "ask") return false
        return mode == FreefallOperatingMode.CONFIRM
    }

    fun clearLocalTimelineAndTraces(notesStore: AppScopedNotesStore? = null) {
        SixClockTelemetryBuffer.clear()
        notesStore?.listAll()?.keys?.toList()?.forEach { notesStore.clearNote(it) }
        _state.update {
            it.copy(
                status = FreefallRuntimeStatus.IDLE,
                statusMessage = "Local timeline, traces, and notes cleared.",
                privacyReason = null,
                lastGuideHint = null,
                timeline = emptyList(),
                lastInstantCommand = null,
                lastInstantAtMs = 0L
            )
        }
    }

    /**
     * Builds a sanitized local JSON export bundle containing mode, readiness snapshot,
     * redacted per-app notes, timeline entries, and six-clock timing traces.
     */
    fun buildExportJson(
        notesStore: AppScopedNotesStore,
        readiness: AgentReadinessSnapshot
    ): String {
        val current = _state.value
        val notesJson = JSONObject()
        notesStore.listAll().forEach { (pkg, note) ->
            notesJson.put(pkg, PromptInjectionFence.redactSensitiveSecrets(note))
        }
        val timelineArr = JSONArray()
        current.timeline.forEach { item ->
            timelineArr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("kind", item.kind)
                    .put("summary", item.summary)
                    .put("mode", item.mode.name)
                    .put("timestampMs", item.timestampMs)
            )
        }
        val tracesArr = JSONArray()
        SixClockTelemetryBuffer.snapshot().forEach { trace ->
            tracesArr.put(JSONObject(trace.toJsonLine()))
        }
        return JSONObject()
            .put("schema", "am_ai_freefall_local_export_v1")
            .put("platform", "ANDROID")
            .put("exportedAtMs", System.currentTimeMillis())
            .put("operatingMode", current.operatingMode.name)
            .put("status", current.status.name)
            .put("readiness", readiness.toJson())
            .put("scopedNotes", notesJson)
            .put("timeline", timelineArr)
            .put("traces", tracesArr)
            .toString(2)
    }

    fun buildExportJsonl(): String = SixClockTelemetryBuffer.exportJsonl()

    fun resetForTest() {
        _state.value = FreefallUiState()
    }
}
