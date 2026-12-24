package com.example.agent.brain

import android.content.Context
import android.net.Uri
import com.example.agent.applications.ApplicationAgent
import com.example.agent.applications.FileAgent
import com.example.agent.applications.InstagramAgent
import com.example.agent.applications.WhatsAppAgent
import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentConfirmationRequest
import com.example.agent.core.AgentErrorClassifier
import com.example.agent.core.AgentErrorKind
import com.example.agent.core.AgentIntelligenceProvider
import com.example.agent.core.AgentLanguage
import com.example.agent.core.AgentLearningStore
import com.example.agent.core.AgentMemoryManager
import com.example.agent.core.AgentPendingDialogPrompt
import com.example.agent.core.AgentPreferencesStore
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentSettings
import com.example.agent.core.AgentStepRecord
import com.example.agent.core.AgentTaskState
import com.example.agent.core.AgentTaskStatus
import com.example.agent.core.HybridAgentIntelligenceProvider
import com.example.agent.core.LocalExtractiveReasoningProvider
import com.example.agent.core.OllamaReasoningProvider
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.ReasoningProvider
import com.example.agent.core.RiskClassifier
import com.example.agent.core.StepVerificationStatus
import com.example.agent.core.ToolExecutionProvider
import com.example.agent.core.VisionProvider
import com.example.agent.execution.AndroidActionExecutor
import com.example.agent.observation.FrameSamplingMode
import com.example.agent.observation.LiveFrameStreamer
import com.example.agent.observation.MlKitScreenOcrProvider
import com.example.agent.observation.ScreenContext
import com.example.agent.planning.AgentIntent
import com.example.agent.planning.AgentNluEngine
import com.example.agent.planning.AgentRecoveryManager
import com.example.agent.planning.AgentTaskPlanner
import com.example.agent.planning.TaskPlan
import com.example.agent.planning.TaskVerifier
import com.example.data.db.AgentCheckpointEntity
import com.example.data.db.AgentEpisodeEntity
import com.example.data.db.AgentLearnedWorkflowEntity
import com.example.data.db.AgentTaskDao
import com.example.data.db.AgentTaskEntity
import com.example.phone.AMAccessibilityService
import com.example.phone.PhoneActionExecutor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Central AM AI Autonomous Agent Orchestrator.
 * Executes OBSERVE -> INTERPRET -> PLAN -> VALIDATE -> EXECUTE -> VERIFY -> RECOVER -> REPORT
 * with mandatory user confirmations, disambiguation, loop prevention, and honest verification.
 */
class AMAgentOrchestrator(
    private val context: Context,
    phoneActionExecutor: PhoneActionExecutor,
    private val scope: CoroutineScope,
    private val agentTaskDao: AgentTaskDao? = null,
    private val reasoningProviderOverride: ReasoningProvider? = null,
    val visionProvider: VisionProvider = MlKitScreenOcrProvider(),
    val memoryManager: AgentMemoryManager = AgentMemoryManager(),
    private val preferencesStore: AgentPreferencesStore? = AgentPreferencesStore(context),
    private val toolExecutorOverride: ToolExecutionProvider? = null,
    private val screenSnapshotProvider: () -> ScreenContext? = { AMAccessibilityService.current()?.captureScreenSnapshot() },
    private val onRequestFilePicker: () -> Unit = {},
    private val onSpeakFeedback: (String, AgentLanguage) -> Unit = { _, _ -> },
    private val onTaskPersisted: (AgentTaskEntity) -> Unit = {},
    val learningStore: AgentLearningStore? = null,
    private val optionalCloudPlanner: (suspend (String) -> Result<String>)? = null,
    private val onEmergencyStopVoice: () -> Unit = {},
    val autonomyPolicyEngine: com.example.core.AutonomyPolicyEngine? = null
) {
    private val appAgent = ApplicationAgent(context)
    private val whatsAppAgent = WhatsAppAgent(context, appAgent)
    private val instagramAgent = InstagramAgent(context, appAgent)
    private val fileAgent = FileAgent(context)

    private val _settings = MutableStateFlow(preferencesStore?.load() ?: AgentSettings())
    val settings: StateFlow<AgentSettings> = _settings.asStateFlow()

    private val ollamaProvider = OllamaReasoningProvider(
        baseUrlProvider = { _settings.value.ollamaBaseUrl },
        modelProvider = { _settings.value.ollamaModel },
        fallback = LocalExtractiveReasoningProvider()
    )

    val intelligenceProvider: AgentIntelligenceProvider? = if (reasoningProviderOverride == null) {
        HybridAgentIntelligenceProvider(
            settingsProvider = { _settings.value },
            ollamaProvider = ollamaProvider,
            fallback = LocalExtractiveReasoningProvider(),
            optionalCloudCompletion = optionalCloudPlanner
        )
    } else null

    val reasoningProvider: ReasoningProvider = reasoningProviderOverride ?: intelligenceProvider ?: ollamaProvider

    private val defaultExecutor = AndroidActionExecutor(
        context = context,
        phoneActionExecutor = phoneActionExecutor,
        appAgent = appAgent,
        whatsAppAgent = whatsAppAgent,
        instagramAgent = instagramAgent,
        fileAgent = fileAgent,
        memoryManager = memoryManager,
        reasoningProvider = reasoningProvider,
        onRequestFilePicker = onRequestFilePicker
    )

    private val toolExecutor: ToolExecutionProvider = toolExecutorOverride ?: defaultExecutor

    private val _taskState = MutableStateFlow(AgentTaskState())
    val taskState: StateFlow<AgentTaskState> = _taskState.asStateFlow()

    private val _screenSnapshot = MutableStateFlow<ScreenContext?>(null)
    val screenSnapshot: StateFlow<ScreenContext?> = _screenSnapshot.asStateFlow()

    private val _ocrRunning = MutableStateFlow(false)
    val ocrRunning: StateFlow<Boolean> = _ocrRunning.asStateFlow()

    private val _lastOcrText = MutableStateFlow<String?>(null)
    val lastOcrText: StateFlow<String?> = _lastOcrText.asStateFlow()

    private val _ocrStatus = MutableStateFlow<String?>(null)
    val ocrStatus: StateFlow<String?> = _ocrStatus.asStateFlow()

    private val _installedAppsCount = MutableStateFlow(runCatching { appAgent.discoverInstalledKnownApps().size }.getOrDefault(0))
    val installedAppsCount: StateFlow<Int> = _installedAppsCount.asStateFlow()

    private val _presets = MutableStateFlow(preferencesStore?.loadPresets() ?: AgentPreferencesStore.DEFAULT_PRESETS)
    val presets: StateFlow<List<String>> = _presets.asStateFlow()

    val recentHistory: StateFlow<List<AgentTaskEntity>> = (agentTaskDao?.observeRecentTasks() ?: emptyFlow())
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val checkpoints: StateFlow<List<AgentCheckpointEntity>> = (learningStore?.checkpoints ?: emptyFlow())
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentEpisodes: StateFlow<List<AgentEpisodeEntity>> = (learningStore?.recentEpisodes ?: emptyFlow())
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val learnedWorkflows: StateFlow<List<AgentLearnedWorkflowEntity>> = (learningStore?.learnedWorkflows ?: emptyFlow())
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var activeJob: Job? = null
    private var paused = false
    private var activeTaskPlan: TaskPlan? = null
    private var expectedTargetPackage: String? = null
    private var pendingPlanActions: List<AgentAction> = emptyList()
    private var currentStepIndex: Int = 0
    private var awaitingConfirmationActionId: String? = null
    private var awaitingDisambiguationIndex: Int = -1
    private var recoveryManager = AgentRecoveryManager(
        maxSteps = _settings.value.maxStepsPerTask,
        maxRetriesPerStep = _settings.value.maxRetriesPerStep
    )

    init {
        AgentForegroundNotification.attach(this)
        scope.launch {
            AMAccessibilityService.latestScreenEvent.collect {
                if (_taskState.value.isActive) {
                    refreshScreenSnapshot()
                }
            }
        }
        scope.launch {
            AMAccessibilityService.activePackage.collect { pkg ->
                checkUserTakeover(pkg)
            }
        }
        scope.launch {
            _taskState.collect { state ->
                AgentForegroundNotification.update(context, state, _settings.value.liveNotificationEnabled)
                LiveFrameStreamer.setSamplingMode(
                    when (state.status) {
                        AgentTaskStatus.VERIFYING -> FrameSamplingMode.BURST_VERIFY
                        AgentTaskStatus.EXECUTING, AgentTaskStatus.OBSERVING -> FrameSamplingMode.NORMAL
                        else -> FrameSamplingMode.IDLE
                    }
                )
            }
        }
    }

    fun refreshScreenSnapshot(): ScreenContext? {
        _installedAppsCount.value = runCatching { appAgent.discoverInstalledKnownApps().size }.getOrDefault(0)
        val snap = runCatching { screenSnapshotProvider() }.getOrNull()
        _screenSnapshot.value = snap
        if (snap != null) {
            _taskState.update { state ->
                state.copy(
                    currentScreenSummary = snap.toSummaryLine(),
                    activeAppLabel = if (snap.appLabel.isNotBlank()) snap.appLabel else state.activeAppLabel,
                    activePackage = if (snap.packageName.isNotBlank()) snap.packageName else state.activePackage,
                    isUntrustedContentPresent = snap.hasUntrustedInjectionFlag
                )
            }
        }
        return snap
    }

    fun runScreenOcrScan() {
        if (_ocrRunning.value) return
        val consent = _settings.value.visualOcrConsent
        if (!consent) {
            _ocrStatus.value = "Enable Visual OCR Fallback Consent in Agent Settings to scan the screen."
            return
        }
        _ocrRunning.value = true
        _ocrStatus.value = "Scanning current screen with on-device ML Kit OCR…"
        scope.launch {
            try {
                val result = visionProvider.extractTextFromCurrentScreen(consentGranted = true)
                result.onSuccess { extracted ->
                    if (extracted.isBlank()) {
                        _lastOcrText.value = null
                        _ocrStatus.value = "OCR scan finished — no readable text detected on screen."
                    } else {
                        _lastOcrText.value = extracted
                        defaultExecutor.setExtractedDocumentText(extracted)
                        val lineCount = extracted.lineSequence().count { it.isNotBlank() }
                        _ocrStatus.value = "Captured $lineCount line${if (lineCount == 1) "" else "s"} via ${visionProvider.capabilities.providerName}."
                        _screenSnapshot.update { curr ->
                            if (curr == null) null
                            else {
                                val merged = (curr.visibleText + extracted.lineSequence().map { it.trim() }.filter { it.isNotBlank() })
                                    .distinct()
                                    .take(80)
                                curr.copy(visibleText = merged, source = "accessibility+ocr")
                            }
                        }
                        _taskState.update { state ->
                            state.copy(
                                resultSummary = "Screen OCR captured $lineCount line(s) locally.",
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                    }
                }.onFailure { err ->
                    _ocrStatus.value = err.message ?: "Screen OCR failed."
                }
            } finally {
                _ocrRunning.value = false
            }
        }
    }

    fun clearOcrResult() {
        _lastOcrText.value = null
        _ocrStatus.value = null
        defaultExecutor.setExtractedDocumentText("")
    }

    fun summarizeLastOcr() {
        val text = _lastOcrText.value?.trim().orEmpty()
        if (text.isBlank()) {
            _ocrStatus.value = "No captured OCR text to summarize yet."
            return
        }
        _ocrStatus.value = "Summarizing captured OCR text…"
        scope.launch {
            val summary = reasoningProvider.summarize(
                prompt = "Summarize the captured screen OCR text clearly with key facts and action items.",
                untrustedContent = text,
                language = _taskState.value.language
            ).getOrElse { "Summary unavailable: ${it.message}" }
            _ocrStatus.value = "OCR summary ready."
            _taskState.update { state ->
                state.copy(
                    resultSummary = summary,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun setFilePickerCallback(callback: () -> Unit) {
        // Callers needing dynamic ActivityResultLauncher binding invoke openFilePicker via UI state event.
        pendingFilePickerCallback = callback
    }

    private var pendingFilePickerCallback: (() -> Unit)? = null

    fun triggerFilePicker() {
        pendingFilePickerCallback?.invoke() ?: onRequestFilePicker()
    }

    fun onDocumentSelected(uri: Uri) {
        scope.launch {
            val info = fileAgent.inspectDocumentUri(uri)
            memoryManager.updateContext {
                it.copy(
                    lastFileName = info.displayName,
                    lastFileUri = info.uri,
                    lastFileMimeType = info.mimeType
                )
            }
            if (info.previewText.isNotBlank()) {
                defaultExecutor.setExtractedDocumentText(info.previewText)
            }
            val note = buildString {
                append("Selected document: ${info.displayName} (${info.mimeType})")
                if (info.previewText.isNotBlank()) {
                    append(". Ready to summarize or share securely.")
                } else {
                    append(". Ready to share via Android share sheet (no broad storage permission used).")
                }
            }
            _taskState.update {
                it.copy(
                    resultSummary = note,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun updateSettings(transform: (AgentSettings) -> AgentSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        preferencesStore?.save(next)
        recoveryManager = AgentRecoveryManager(
            maxSteps = next.maxStepsPerTask.coerceIn(3, 30),
            maxRetriesPerStep = next.maxRetriesPerStep.coerceIn(0, 5)
        )
    }

    fun clearSessionMemory() {
        memoryManager.clearSessionMemory()
        defaultExecutor.setExtractedDocumentText("")
        _taskState.update {
            it.copy(
                resultSummary = "Short-term session memory cleared.",
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun clearHistory() {
        scope.launch(Dispatchers.IO) {
            runCatching { agentTaskDao?.clearAll() }
        }
    }

    fun addPreset(command: String) {
        val clean = command.trim()
        if (clean.isBlank()) return
        val next = (_presets.value + clean).distinct().take(20)
        _presets.value = next
        preferencesStore?.savePresets(next)
    }

    fun removePreset(command: String) {
        val next = _presets.value.filterNot { it == command }
        _presets.value = next
        preferencesStore?.savePresets(next)
    }

    fun resetPresets() {
        _presets.value = AgentPreferencesStore.DEFAULT_PRESETS
        preferencesStore?.savePresets(AgentPreferencesStore.DEFAULT_PRESETS)
    }

    fun replayTask(command: String) {
        val clean = command.trim()
        if (clean.isBlank()) return
        submitCommand(clean, isVoice = false)
    }

    fun submitCommand(rawInput: String, isVoice: Boolean = false) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return

        if (!_settings.value.agentEnabled) {
            _taskState.update {
                it.copy(
                    status = AgentTaskStatus.FAILED,
                    rawCommand = trimmed,
                    lastError = "Autonomous Agent is turned off. Enable the Agent switch above to run tasks.",
                    updatedAt = System.currentTimeMillis()
                )
            }
            return
        }

        // "skydive <task>": live screen-driven mode
        val skydive = Regex("(?i)^sky\\s?dive\\b").find(trimmed)
        if (skydive != null) {
            cancelActiveJobOnly()
            val error = com.example.agent.live.SkydiveSession.start(
                trimmed.substring(skydive.range.last + 1).trim(),
                _settings.value.visualOcrConsent
            ) { speakIfEnabled(it, AgentLanguage.HINGLISH) }
            _taskState.value = AgentTaskState(
                rawCommand = trimmed,
                status = if (error == null) AgentTaskStatus.IDLE else AgentTaskStatus.FAILED,
                lastError = error,
                resultSummary = error ?: "Skydive chal raha hai. Rokne ke liye overlay ka STOP dabaiye."
            )
            return
        }

        // Handle multi-turn follow-up answer if the agent asked for a missing slot
        val followUp = _taskState.value.pendingFollowUp
        val effectiveCommand = if (followUp != null) {
            buildFollowUpCommand(followUp, trimmed)
        } else {
            trimmed
        }

        cancelActiveJobOnly()
        paused = false
        awaitingConfirmationActionId = null
        awaitingDisambiguationIndex = -1
        recoveryManager = AgentRecoveryManager(
            maxSteps = _settings.value.maxStepsPerTask,
            maxRetriesPerStep = _settings.value.maxRetriesPerStep
        )

        val taskId = "task_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        memoryManager.recordTurn("user", if (isVoice) "[voice] $effectiveCommand" else effectiveCommand)

        val parsed = AgentNluEngine.parse(effectiveCommand, memoryManager)
        val snap = refreshScreenSnapshot()

        // Hard-block refusal
        if (parsed.intent == AgentIntent.BLOCKED) {
            val plan = AgentTaskPlanner.buildPlan(parsed, _settings.value.stepTimeoutMs)
            val blockedStep = AgentStepRecord(
                action = plan.actions.first(),
                status = StepVerificationStatus.BLOCKED,
                startedAt = now,
                finishedAt = System.currentTimeMillis(),
                detail = "Refused by AM AI safety policy: ${parsed.blockedReason}",
                verificationNote = "No device action executed."
            )
            val finalState = AgentTaskState(
                taskId = taskId,
                rawCommand = effectiveCommand,
                language = parsed.language,
                status = AgentTaskStatus.FAILED,
                activeAppLabel = snap?.appLabel.orEmpty(),
                activePackage = snap?.packageName.orEmpty(),
                currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                steps = listOf(blockedStep),
                lastError = "Blocked unsafe request: ${parsed.blockedReason}.",
                resultSummary = "Refused safely without touching device apps or data.",
                startedAt = now,
                updatedAt = System.currentTimeMillis()
            )
            _taskState.value = finalState
            memoryManager.recordTurn("agent", finalState.lastError.orEmpty())
            speakIfEnabled(finalState.lastError.orEmpty(), parsed.language)
            persistTask(finalState)
            return
        }

        // Follow-up clarification for missing message text or recipient
        if ((parsed.intent == AgentIntent.WHATSAPP_SEND_MESSAGE || parsed.intent == AgentIntent.INSTAGRAM_SEND_DM) &&
            parsed.recipient.isNullOrBlank()
        ) {
            val question = when (parsed.language) {
                AgentLanguage.HINDI -> "आप किसे मैसेज भेजना चाहते हैं?"
                AgentLanguage.HINGLISH -> "Aap kise message bhejna chahte hain?"
                AgentLanguage.ENGLISH -> "Who would you like to send the message to?"
            }
            _taskState.value = AgentTaskState(
                taskId = taskId,
                rawCommand = effectiveCommand,
                language = parsed.language,
                status = AgentTaskStatus.AWAITING_CLARIFICATION,
                currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                pendingFollowUp = AgentPendingDialogPrompt(
                    slot = "recipient",
                    question = question,
                    partialIntent = parsed.intent.name,
                    collectedEntities = mapOf(
                        "app" to (parsed.targetApp ?: "WhatsApp"),
                        "body" to parsed.messageBody.orEmpty()
                    )
                ),
                resultSummary = question,
                startedAt = now,
                updatedAt = now
            )
            speakIfEnabled(question, parsed.language)
            return
        }

        if ((parsed.intent == AgentIntent.WHATSAPP_SEND_MESSAGE || parsed.intent == AgentIntent.INSTAGRAM_SEND_DM) &&
            parsed.messageBody.isNullOrBlank()
        ) {
            val question = when (parsed.language) {
                AgentLanguage.HINDI -> "${parsed.recipient} को क्या मैसेज भेजना है?"
                AgentLanguage.HINGLISH -> "${parsed.recipient} ko kya message bhejna hai?"
                AgentLanguage.ENGLISH -> "What message should I send to ${parsed.recipient}?"
            }
            _taskState.value = AgentTaskState(
                taskId = taskId,
                rawCommand = effectiveCommand,
                language = parsed.language,
                status = AgentTaskStatus.AWAITING_CLARIFICATION,
                currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                pendingFollowUp = AgentPendingDialogPrompt(
                    slot = "message_body",
                    question = question,
                    partialIntent = parsed.intent.name,
                    collectedEntities = mapOf(
                        "app" to (parsed.targetApp ?: "WhatsApp"),
                        "recipient" to parsed.recipient.orEmpty()
                    )
                ),
                resultSummary = question,
                startedAt = now,
                updatedAt = now
            )
            speakIfEnabled(question, parsed.language)
            return
        }

        val plan = AgentTaskPlanner.buildPlan(parsed, _settings.value.stepTimeoutMs)
        if (plan.actions.isEmpty()) {
            val aiPlanner = intelligenceProvider
            if (aiPlanner != null &&
                (OllamaReasoningProvider.normalizeBaseUrl(_settings.value.ollamaBaseUrl) != null || _settings.value.useCloudPlanning)
            ) {
                _taskState.value = AgentTaskState(
                    taskId = taskId,
                    rawCommand = effectiveCommand,
                    language = parsed.language,
                    status = AgentTaskStatus.UNDERSTANDING,
                    currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                    resultSummary = "Analyzing objective with hybrid AI planner…",
                    startedAt = now,
                    updatedAt = now
                )
                activeJob = scope.launch {
                    val aiPlan = aiPlanner.plan(effectiveCommand, snap, parsed.language, _settings.value.stepTimeoutMs)
                    aiPlan.onSuccess { structured ->
                        startStructuredPlan(taskId, effectiveCommand, parsed.language, structured, snap, now)
                    }.onFailure { err ->
                        val msg = "I could not map \"$effectiveCommand\" to an authorized Android action yet. (${err.message ?: "No AI plan available"})"
                        val fail = AgentTaskState(
                            taskId = taskId,
                            rawCommand = effectiveCommand,
                            language = parsed.language,
                            status = AgentTaskStatus.FAILED,
                            currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                            lastError = msg,
                            lastErrorKind = AgentErrorKind.MODEL,
                            startedAt = now,
                            updatedAt = System.currentTimeMillis()
                        )
                        _taskState.value = fail
                        persistTask(fail)
                    }
                }
                return
            }
            val msg = "I could not map \"$effectiveCommand\" to an authorized Android action yet. Try opening an app, searching, reading visible screen text, or messaging a contact."
            _taskState.value = AgentTaskState(
                taskId = taskId,
                rawCommand = effectiveCommand,
                language = parsed.language,
                status = AgentTaskStatus.FAILED,
                currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
                lastError = msg,
                lastErrorKind = AgentErrorKind.TOOL_FAILURE,
                startedAt = now,
                updatedAt = now
            )
            return
        }

        val structuredPlan = TaskPlan.fromActionGraph(
            goal = effectiveCommand,
            graph = plan,
            source = "rules",
            confidence = parsed.confidence
        )
        startStructuredPlan(taskId, effectiveCommand, parsed.language, structuredPlan, snap, now)
    }

    private fun startStructuredPlan(
        taskId: String,
        effectiveCommand: String,
        language: AgentLanguage,
        plan: TaskPlan,
        snap: ScreenContext?,
        startedAtMs: Long
    ) {
        activeTaskPlan = plan
        pendingPlanActions = plan.steps.map { step ->
            val action = step.action
            if (action.type == AgentActionType.SUMMARIZE_CONTENT) {
                action.copy(parameters = action.parameters + ("language" to language.code))
            } else {
                action
            }
        }
        currentStepIndex = 0
        expectedTargetPackage = pendingPlanActions.firstOrNull { !it.targetPackage.isNullOrBlank() }?.targetPackage
        val initialRecords = pendingPlanActions.map { AgentStepRecord(action = it) }
        _taskState.value = AgentTaskState(
            taskId = taskId,
            rawCommand = effectiveCommand,
            language = language,
            status = AgentTaskStatus.VALIDATING,
            activeAppLabel = pendingPlanActions.firstOrNull()?.targetApp ?: snap?.appLabel.orEmpty(),
            activePackage = snap?.packageName.orEmpty(),
            currentScreenSummary = snap?.toSummaryLine() ?: "No active screen snapshot yet.",
            steps = initialRecords,
            planSource = plan.source,
            planConfidence = plan.confidence,
            isUntrustedContentPresent = snap?.hasUntrustedInjectionFlag == true,
            startedAt = startedAtMs,
            updatedAt = System.currentTimeMillis()
        )
        launchExecutionLoop(startIndex = 0, confirmedForStartIndex = false)
    }

    private fun buildFollowUpCommand(prompt: AgentPendingDialogPrompt, answer: String): String {
        val app = prompt.collectedEntities["app"].orEmpty().ifBlank { "WhatsApp" }
        return if (prompt.slot == "recipient") {
            val body = prompt.collectedEntities["body"].orEmpty()
            if (body.isNotBlank()) "$app par $answer ko message bhejo: $body" else "$app par $answer ko message bhejo"
        } else {
            val rec = prompt.collectedEntities["recipient"].orEmpty()
            "$app par $rec ko message bhejo: $answer"
        }
    }

    fun selectCandidate(candidateId: String) {
        val state = _taskState.value
        val selected = state.pendingCandidates.firstOrNull { it.id == candidateId } ?: return
        if (selected.appPackage == "com.instagram.android") {
            memoryManager.updateContext {
                it.copy(lastInstagramHandle = selected.value, lastAppPackage = "com.instagram.android", lastAppLabel = "Instagram")
            }
        } else {
            memoryManager.updateContext {
                it.copy(lastContactName = selected.title, lastContactPhone = selected.value)
            }
        }
        val idx = awaitingDisambiguationIndex.coerceAtLeast(0)
        updateStep(idx) {
            it.copy(
                status = StepVerificationStatus.VERIFIED,
                finishedAt = System.currentTimeMillis(),
                detail = "Selected: ${selected.title} (${selected.subtitle})",
                verificationNote = "User disambiguated target."
            )
        }
        // Inject selected recipient into upcoming message/call actions
        pendingPlanActions = pendingPlanActions.mapIndexed { i, action ->
            if (i > idx && action.type in setOf(AgentActionType.SEND_MESSAGE, AgentActionType.PLACE_CALL, AgentActionType.SHARE_FILE)) {
                action.copy(
                    targetLabel = selected.title,
                    parameters = action.parameters + ("recipient" to selected.title) + ("phone" to selected.value)
                )
            } else {
                action
            }
        }
        _taskState.update {
            it.copy(
                pendingCandidates = emptyList(),
                pendingCandidateQuestion = null,
                status = AgentTaskStatus.EXECUTING,
                updatedAt = System.currentTimeMillis()
            )
        }
        awaitingDisambiguationIndex = -1
        launchExecutionLoop(startIndex = idx + 1, confirmedForStartIndex = false)
    }

    fun confirmPendingAction(approved: Boolean, editedContent: String? = null) {
        val pending = _taskState.value.pendingConfirmation ?: return
        val idx = pendingPlanActions.indexOfFirst { it.id == pending.actionId }
        if (idx < 0) return

        awaitingConfirmationActionId = null
        if (!approved) {
            updateStep(idx) {
                it.copy(
                    status = StepVerificationStatus.SKIPPED,
                    finishedAt = System.currentTimeMillis(),
                    detail = "Cancelled by user before execution.",
                    verificationNote = "Safety confirmation declined."
                )
            }
            val finalState = _taskState.value.copy(
                status = AgentTaskStatus.CANCELLED,
                pendingConfirmation = null,
                resultSummary = "Action cancelled before sending or sharing.",
                updatedAt = System.currentTimeMillis()
            )
            _taskState.value = finalState
            persistTask(finalState)
            return
        }

        if (!editedContent.isNullOrBlank()) {
            val sanitized = PromptInjectionFence.redactSensitiveSecrets(editedContent.trim())
            pendingPlanActions = pendingPlanActions.mapIndexed { i, action ->
                if (i == idx) {
                    val key = if (action.type == AgentActionType.TYPE_TEXT) "text" else "body"
                    action.copy(parameters = action.parameters + (key to sanitized))
                } else {
                    action
                }
            }
            updateStep(idx) { it.copy(action = pendingPlanActions[idx]) }
        }

        _taskState.update {
            it.copy(
                pendingConfirmation = null,
                status = AgentTaskStatus.EXECUTING,
                updatedAt = System.currentTimeMillis()
            )
        }
        launchExecutionLoop(startIndex = idx, confirmedForStartIndex = true)
    }

    fun pauseTask(reason: String? = null, byUserTakeover: Boolean = false) {
        if (!_taskState.value.isActive) return
        paused = true
        val status = if (byUserTakeover) AgentTaskStatus.PAUSED_BY_USER else AgentTaskStatus.PAUSED
        val state = _taskState.value.copy(
            status = status,
            resultSummary = reason ?: if (byUserTakeover) "Paused — you switched apps or took control. Tap Resume to continue." else "Paused by user.",
            lastErrorKind = if (byUserTakeover) AgentErrorKind.USER_INTERRUPTION else null,
            activeCheckpointId = _taskState.value.taskId.ifBlank { null },
            updatedAt = System.currentTimeMillis()
        )
        _taskState.value = state
        val plan = activeTaskPlan
        if (plan != null && learningStore != null && state.taskId.isNotBlank()) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    learningStore.saveCheckpoint(
                        taskId = state.taskId,
                        rawCommand = state.rawCommand,
                        language = state.language,
                        stepIndex = currentStepIndex,
                        plan = plan,
                        activeApp = state.activeAppLabel,
                        pauseReason = state.resultSummary.orEmpty()
                    )
                }
            }
        }
    }

    fun resumeTask() {
        val status = _taskState.value.status
        if (status != AgentTaskStatus.PAUSED && status != AgentTaskStatus.PAUSED_BY_USER) return
        paused = false
        _taskState.update { it.copy(status = AgentTaskStatus.EXECUTING, lastErrorKind = null, updatedAt = System.currentTimeMillis()) }
    }

    fun resumeFromCheckpoint(taskId: String) {
        val store = learningStore ?: return
        scope.launch {
            val cp = store.loadCheckpoint(taskId) ?: return@launch
            val plan = TaskPlan.fromActionsJson(cp.taskId, cp.rawCommand, "checkpoint", cp.planJson) ?: return@launch
            val lang = AgentLanguage.entries.firstOrNull { it.code == cp.language } ?: AgentLanguage.ENGLISH
            cancelActiveJobOnly()
            paused = false
            activeTaskPlan = plan
            pendingPlanActions = plan.steps.map { it.action }
            val safeIdx = cp.stepIndex.coerceIn(0, (pendingPlanActions.size - 1).coerceAtLeast(0))
            currentStepIndex = safeIdx
            val records = pendingPlanActions.mapIndexed { idx, action ->
                AgentStepRecord(
                    action = action,
                    status = if (idx < safeIdx) StepVerificationStatus.VERIFIED else StepVerificationStatus.PENDING
                )
            }
            _taskState.value = AgentTaskState(
                taskId = cp.taskId,
                rawCommand = cp.rawCommand,
                language = lang,
                status = AgentTaskStatus.EXECUTING,
                activeAppLabel = cp.activeApp,
                steps = records,
                planSource = "checkpoint",
                planConfidence = plan.confidence,
                startedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            store.deleteCheckpoint(taskId)
            launchExecutionLoop(startIndex = safeIdx, confirmedForStartIndex = false)
        }
    }

    fun dismissCheckpoint(taskId: String) {
        val store = learningStore ?: return
        scope.launch(Dispatchers.IO) { runCatching { store.deleteCheckpoint(taskId) } }
    }

    fun toggleLearnedWorkflow(id: String, enabled: Boolean) {
        val store = learningStore ?: return
        scope.launch(Dispatchers.IO) { runCatching { store.setWorkflowEnabled(id, enabled) } }
    }

    fun deleteLearnedWorkflow(id: String) {
        val store = learningStore ?: return
        scope.launch(Dispatchers.IO) { runCatching { store.deleteWorkflow(id) } }
    }

    fun clearAllLearnedMemory() {
        val store = learningStore ?: return
        scope.launch(Dispatchers.IO) { runCatching { store.clearAllLearningData() } }
    }

    private fun checkUserTakeover(newPkg: String) {
        val state = _taskState.value
        if (state.status != AgentTaskStatus.EXECUTING || newPkg.isBlank()) return
        val expected = expectedTargetPackage ?: return
        val allowed = setOf(
            context.packageName,
            expected,
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )
        if (newPkg !in allowed && !newPkg.contains("launcher", ignoreCase = true)) {
            pauseTask(
                reason = "Paused — switched to another app ($newPkg). Tap Resume to continue AM AI task.",
                byUserTakeover = true
            )
        }
    }

    /**
     * Global Emergency STOP coordinating coroutine cancellation, ScreenMirrorService/LiveFrameStreamer
     * halt, voice TTS/STT halt, tool cancellation, state cleanup, and notification dismissal.
     */
    fun emergencyStop() {
        autonomyPolicyEngine?.triggerEmergencyStop("Emergency STOP activated by user or voice barge-in.")
        defaultExecutor.cancelInFlight()
        LiveFrameStreamer.stopStreaming(context)
        runCatching { onEmergencyStopVoice() }
        stopTask(summary = "Emergency STOP activated — all active agent actions, capture, and voice halted.")
        AgentForegroundNotification.dismiss(context)
    }

    fun stopTask(summary: String = "Stopped by user.") {
        com.example.agent.live.SkydiveSession.stop()
        cancelActiveJobOnly()
        paused = false
        expectedTargetPackage = null
        awaitingConfirmationActionId = null
        awaitingDisambiguationIndex = -1
        val current = _taskState.value
        val finalState = current.copy(
            status = AgentTaskStatus.CANCELLED,
            pendingConfirmation = null,
            pendingCandidates = emptyList(),
            pendingCandidateQuestion = null,
            pendingFollowUp = null,
            resultSummary = summary,
            updatedAt = System.currentTimeMillis()
        )
        _taskState.value = finalState
        AgentForegroundNotification.dismiss(context)
        if (finalState.taskId.isNotBlank()) {
            persistTask(finalState)
        }
    }

    /**
     * Voice barge-in handler for hands-free agent control (Stop / Pause / Resume / Approve / Deny / Pick candidate).
     * Returns true when the transcript was handled as an active agent control command.
     */
    fun handleVoiceAgentInput(rawTranscript: String): Boolean {
        val clean = rawTranscript.trim().lowercase()
        if (clean.isBlank()) return false
        val state = _taskState.value
        val hasPendingWork = state.isActive || state.pendingConfirmation != null ||
            state.pendingCandidates.isNotEmpty() || state.status == AgentTaskStatus.PAUSED ||
            state.status == AgentTaskStatus.PAUSED_BY_USER
        if (!hasPendingWork) return false

        return when {
            clean in setOf("stop", "emergency stop", "stop agent", "ruko", "band karo", "cancel") -> {
                emergencyStop()
                true
            }
            clean in setOf("pause", "pause agent", "hold on") && state.isActive -> {
                pauseTask()
                true
            }
            clean in setOf("resume", "continue", "aage badho") &&
                (state.status == AgentTaskStatus.PAUSED || state.status == AgentTaskStatus.PAUSED_BY_USER) -> {
                resumeTask()
                true
            }
            state.pendingConfirmation != null && clean in setOf("approve", "confirm", "yes", "send", "haan", "theek hai", "proceed") -> {
                confirmPendingAction(approved = true)
                true
            }
            state.pendingConfirmation != null && clean in setOf("deny", "reject", "no", "nahi", "mat bhejo", "dont send", "don't send") -> {
                confirmPendingAction(approved = false)
                true
            }
            state.pendingCandidates.isNotEmpty() -> {
                val idx = when (clean) {
                    "1", "one", "first", "pehla" -> 0
                    "2", "two", "second", "dusra" -> 1
                    "3", "three", "third", "teesra" -> 2
                    else -> -1
                }
                if (idx in state.pendingCandidates.indices) {
                    selectCandidate(state.pendingCandidates[idx].id)
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    private fun cancelActiveJobOnly() {
        activeJob?.cancel()
        activeJob = null
    }

    fun retryLastTask() {
        val lastCmd = _taskState.value.rawCommand.trim()
        if (lastCmd.isNotBlank() && !_taskState.value.isActive) {
            submitCommand(lastCmd)
        }
    }

    private suspend fun waitForScreenTransition(
        action: AgentAction,
        beforeSnap: ScreenContext?
    ): ScreenContext? {
        val expectsTransition = action.type in setOf(
            AgentActionType.OPEN_APP,
            AgentActionType.TAP_ELEMENT,
            AgentActionType.SEARCH,
            AgentActionType.SCROLL,
            AgentActionType.SWIPE,
            AgentActionType.NAVIGATE_BACK,
            AgentActionType.NAVIGATE_HOME
        )
        if (!expectsTransition || toolExecutorOverride != null) {
            return refreshScreenSnapshot()
        }
        val maxAttempts = if (action.type == AgentActionType.OPEN_APP) 4 else 3
        var latest: ScreenContext? = null
        repeat(maxAttempts) { attempt ->
            delay(if (attempt == 0) 280L else 360L)
            latest = refreshScreenSnapshot()
            val changed = beforeSnap != null && latest != null &&
                (latest!!.structureHash != beforeSnap.structureHash || latest!!.packageName != beforeSnap.packageName)
            if (changed && latest?.isLoading != true) {
                return latest
            }
        }
        return latest
    }

    private suspend fun maybeEnrichWithConsentOcr(current: ScreenContext?): ScreenContext? {
        if (!_settings.value.visualOcrConsent) return current
        val sparse = current == null || current.visibleText.size <= 2
        if (!sparse) return current
        val ocrText = visionProvider.extractTextFromCurrentScreen(consentGranted = true).getOrNull()?.trim().orEmpty()
        if (ocrText.isBlank()) return current
        _lastOcrText.value = ocrText
        defaultExecutor.setExtractedDocumentText(ocrText)
        val ocrLines = ocrText.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.distinct().take(60).toList()
        _ocrStatus.value = "Auto OCR fallback captured ${ocrLines.size} line(s)."
        val merged = if (current != null) {
            current.copy(
                visibleText = (current.visibleText + ocrLines).distinct().take(80),
                source = "accessibility+ocr"
            )
        } else {
            ScreenContext(
                packageName = "ocr.screen",
                appLabel = _taskState.value.activeAppLabel.ifBlank { "Active Screen" },
                visibleText = ocrLines,
                source = "ocr"
            )
        }
        _screenSnapshot.value = merged
        return merged
    }

    private fun launchExecutionLoop(startIndex: Int, confirmedForStartIndex: Boolean) {
        activeJob = scope.launch {
            try {
                var idx = startIndex
                var anyUnverified = false
                while (idx < pendingPlanActions.size) {
                    while (paused) {
                        delay(180)
                    }
                    currentStepIndex = idx
                    val action = pendingPlanActions[idx]
                    val isConfirmed = confirmedForStartIndex && idx == startIndex

                    // Budget & loop protection
                    val budgetError = recoveryManager.checkBudget(action)
                    if (budgetError != null) {
                        failTaskAt(idx, budgetError, "LOOP_OR_BUDGET_GUARD")
                        return@launch
                    }

                    // Mandatory safety confirmation gate
                    val risk = RiskClassifier.classifyAction(action)
                    if (risk == AgentRiskLevel.BLOCKED) {
                        updateStep(idx) {
                            it.copy(
                                status = StepVerificationStatus.BLOCKED,
                                finishedAt = System.currentTimeMillis(),
                                detail = "Blocked by AM AI safety classifier."
                            )
                        }
                        failTaskAt(idx, "Blocked unsafe step: ${action.description}", "HARD_BLOCKED")
                        return@launch
                    }

                    val autonomyEval = autonomyPolicyEngine?.evaluateAction(
                        action = action,
                        confirmMediumRiskSetting = _settings.value.confirmMediumRisk,
                        isApprovedWorkflow = _taskState.value.planSource == "workflow"
                    )
                    if (autonomyEval?.decision == com.example.core.AutonomyGateDecision.HARD_BLOCK) {
                        updateStep(idx) {
                            it.copy(
                                status = StepVerificationStatus.BLOCKED,
                                finishedAt = System.currentTimeMillis(),
                                detail = autonomyEval.reason
                            )
                        }
                        failTaskAt(idx, "Blocked by AM AI safety policy: ${autonomyEval.reason}", "HARD_BLOCKED")
                        return@launch
                    }

                    val requiresAutonomyGate = when (autonomyEval?.decision) {
                        com.example.core.AutonomyGateDecision.HARD_BLOCK,
                        com.example.core.AutonomyGateDecision.SUGGEST_ONLY,
                        com.example.core.AutonomyGateDecision.REQUIRE_CONFIRMATION -> true
                        com.example.core.AutonomyGateDecision.ALLOW_AUTO -> false
                        null -> RiskClassifier.requiresConfirmation(risk, _settings.value)
                    }
                    if (!isConfirmed && requiresAutonomyGate) {
                        requestUserConfirmation(idx, action, risk)
                        return@launch
                    }

                    if (!action.targetPackage.isNullOrBlank()) {
                        expectedTargetPackage = action.targetPackage
                    }
                    _taskState.update {
                        it.copy(status = AgentTaskStatus.EXECUTING, updatedAt = System.currentTimeMillis())
                    }
                    val stepStart = System.currentTimeMillis()
                    updateStep(idx) {
                        it.copy(status = StepVerificationStatus.RUNNING, startedAt = stepStart)
                    }

                    val beforeSnap = maybeEnrichWithConsentOcr(refreshScreenSnapshot())
                    var retries = 0
                    autonomyPolicyEngine?.markActionDispatched(action)
                    val execStartMs = System.currentTimeMillis()
                    var outcome = toolExecutor.execute(action, beforeSnap, confirmed = isConfirmed)
                    com.example.agent.core.AgentToolRegistry.recordToolExecution(
                        type = action.type,
                        ok = outcome.ok,
                        latencyMs = (System.currentTimeMillis() - execStartMs).coerceAtLeast(0L)
                    )

                    _taskState.update {
                        it.copy(status = AgentTaskStatus.VERIFYING, updatedAt = System.currentTimeMillis())
                    }
                    var afterSnap = waitForScreenTransition(action, beforeSnap)
                    var report = TaskVerifier.verify(action, beforeSnap, afterSnap, outcome)

                    // Trigger consent-gated OCR fallback if screen nodes are sparse
                    if (report.ocrFallbackRecommended && _settings.value.visualOcrConsent) {
                        afterSnap = maybeEnrichWithConsentOcr(afterSnap)
                        report = TaskVerifier.verify(action, beforeSnap, afterSnap, outcome)
                    }

                    // Bounded retry loop for transient errors or missed transitions
                    while (!report.verified && report.shouldRetry && !report.needsReplan && recoveryManager.canRetry(retries)) {
                        retries++
                        _taskState.update {
                            it.copy(status = AgentTaskStatus.RECOVERING, updatedAt = System.currentTimeMillis())
                        }
                        if (toolExecutorOverride == null) {
                            delay(350)
                        }
                        val liveObservation = afterSnap ?: refreshScreenSnapshot()
                        outcome = toolExecutor.execute(action, liveObservation, confirmed = isConfirmed)
                        afterSnap = waitForScreenTransition(action, liveObservation)
                        report = TaskVerifier.verify(action, liveObservation, afterSnap, outcome)
                    }

                    if (outcome.requiresConfirmation && !isConfirmed) {
                        requestUserConfirmation(idx, action, risk)
                        return@launch
                    }

                    if (outcome.candidates.size > 1) {
                        awaitingDisambiguationIndex = idx
                        updateStep(idx) {
                            it.copy(
                                status = StepVerificationStatus.AWAITING_USER,
                                detail = outcome.message,
                                verificationNote = "Multiple matches found — waiting for selection.",
                                retryCount = retries
                            )
                        }
                        _taskState.update {
                            it.copy(
                                status = AgentTaskStatus.AWAITING_CLARIFICATION,
                                pendingCandidates = outcome.candidates,
                                pendingCandidateQuestion = outcome.message,
                                resultSummary = outcome.message,
                                updatedAt = System.currentTimeMillis()
                            )
                        }
                        speakIfEnabled(outcome.message, _taskState.value.language)
                        return@launch
                    }

                    if (action.type == AgentActionType.OPEN_FILE_PICKER && toolExecutorOverride == null) {
                        pendingFilePickerCallback?.invoke()
                    }

                    val stepEnd = System.currentTimeMillis()
                    if (!outcome.ok) {
                        val errKind = outcome.errorKind ?: report.errorKind ?: AgentErrorClassifier.classify(outcome.code, outcome.message)
                        updateStep(idx) {
                            it.copy(
                                status = StepVerificationStatus.FAILED,
                                finishedAt = stepEnd,
                                detail = outcome.message,
                                verificationNote = report.note,
                                retryCount = retries,
                                errorCode = outcome.code,
                                errorKind = errKind
                            )
                        }
                        failTaskAt(idx, outcome.message, outcome.code, errKind)
                        return@launch
                    }

                    // Replan/stop safely if an unexpected permission dialog or error appeared
                    if (report.needsReplan && report.replanReason in setOf("permission_dialog", "visible_error")) {
                        updateStep(idx) {
                            it.copy(
                                status = StepVerificationStatus.UNVERIFIED,
                                finishedAt = stepEnd,
                                detail = outcome.message,
                                verificationNote = report.note,
                                retryCount = retries,
                                errorCode = report.replanReason?.uppercase()
                            )
                        }
                        val pausedState = _taskState.value.copy(
                            status = AgentTaskStatus.UNVERIFIED,
                            resultSummary = report.note,
                            lastError = report.note,
                            updatedAt = System.currentTimeMillis()
                        )
                        _taskState.value = pausedState
                        memoryManager.recordTurn("agent", report.note)
                        speakIfEnabled(report.note, pausedState.language)
                        persistTask(pausedState)
                        return@launch
                    }

                    val finalStepStatus = if (report.verified) {
                        StepVerificationStatus.VERIFIED
                    } else {
                        anyUnverified = true
                        StepVerificationStatus.UNVERIFIED
                    }
                    updateStep(idx) {
                        it.copy(
                            status = finalStepStatus,
                            finishedAt = stepEnd,
                            detail = outcome.message,
                            verificationNote = report.note,
                            retryCount = retries
                        )
                    }
                    if (!outcome.extractedText.isNullOrBlank()) {
                        defaultExecutor.setExtractedDocumentText(outcome.extractedText)
                    }
                    idx++
                }

                val lastStep = _taskState.value.steps.lastOrNull()
                val lastMessage = if (anyUnverified) {
                    lastStep?.verificationNote?.takeIf { it.isNotBlank() }
                        ?: "Action ran, but post-action verification could not confirm screen change."
                } else {
                    lastStep?.detail ?: "Task completed."
                }
                val finalStatus = if (anyUnverified) AgentTaskStatus.UNVERIFIED else AgentTaskStatus.SUCCEEDED
                val finalState = _taskState.value.copy(
                    status = finalStatus,
                    resultSummary = lastMessage,
                    lastError = null,
                    pendingConfirmation = null,
                    pendingCandidates = emptyList(),
                    pendingFollowUp = null,
                    updatedAt = System.currentTimeMillis()
                )
                _taskState.value = finalState
                memoryManager.recordTurn("agent", lastMessage)
                speakIfEnabled(lastMessage, finalState.language)
                persistTask(finalState)
            } catch (_: CancellationException) {
                // Handled by stopTask or next submitCommand
            } catch (e: Exception) {
                failTaskAt(currentStepIndex, e.message ?: "Unexpected agent error.", "UNEXPECTED_ERROR")
            }
        }
    }

    private fun requestUserConfirmation(index: Int, action: AgentAction, risk: AgentRiskLevel) {
        awaitingConfirmationActionId = action.id
        val appLabel = action.targetApp ?: "Android"
        val recipient = action.parameters["recipient"] ?: action.targetLabel ?: "Active target"
        val body = action.parameters["body"]
            ?: action.parameters["text"]
            ?: action.parameters["file"]
            ?: action.description
        val request = AgentConfirmationRequest(
            actionId = action.id,
            riskLevel = risk,
            appLabel = appLabel,
            recipientOrTarget = recipient,
            exactContent = body,
            summary = "Confirm before AM AI performs: ${action.description}",
            editableContent = action.type in setOf(AgentActionType.SEND_MESSAGE, AgentActionType.TYPE_TEXT)
        )
        updateStep(index) {
            it.copy(
                status = StepVerificationStatus.AWAITING_USER,
                detail = "Awaiting user approval (${risk.label}).",
                verificationNote = "Paused before external/sensitive action."
            )
        }
        _taskState.update {
            it.copy(
                status = AgentTaskStatus.AWAITING_CONFIRMATION,
                pendingConfirmation = request,
                resultSummary = "Confirmation required before executing ${action.description}.",
                updatedAt = System.currentTimeMillis()
            )
        }
        speakIfEnabled("Please confirm: ${action.description}", _taskState.value.language)
    }

    private fun speakIfEnabled(message: String, language: AgentLanguage) {
        if (!_settings.value.voiceFeedbackEnabled) return
        val clean = message.trim().take(240)
        if (clean.isNotBlank()) {
            onSpeakFeedback(clean, language)
        }
    }

    private fun failTaskAt(index: Int, errorMessage: String, errorCode: String?, errorKind: AgentErrorKind? = null) {
        val resolvedKind = errorKind ?: AgentErrorClassifier.classify(errorCode, errorMessage)
        val finalState = _taskState.value.copy(
            status = AgentTaskStatus.FAILED,
            lastError = errorMessage,
            lastErrorKind = resolvedKind,
            resultSummary = errorMessage,
            pendingConfirmation = null,
            pendingCandidates = emptyList(),
            updatedAt = System.currentTimeMillis()
        )
        if (index in finalState.steps.indices && finalState.steps[index].status == StepVerificationStatus.RUNNING) {
            val updatedSteps = finalState.steps.toMutableList()
            updatedSteps[index] = updatedSteps[index].copy(
                status = StepVerificationStatus.FAILED,
                finishedAt = System.currentTimeMillis(),
                detail = errorMessage,
                errorCode = errorCode,
                errorKind = resolvedKind
            )
            val saved = finalState.copy(steps = updatedSteps)
            _taskState.value = saved
            persistTask(saved)
        } else {
            _taskState.value = finalState
            persistTask(finalState)
        }
        memoryManager.recordTurn("agent", errorMessage)
    }

    private fun updateStep(index: Int, transform: (AgentStepRecord) -> AgentStepRecord) {
        _taskState.update { state ->
            if (index !in state.steps.indices) return@update state
            val list = state.steps.toMutableList()
            list[index] = transform(list[index])
            state.copy(steps = list, updatedAt = System.currentTimeMillis())
        }
    }

    private fun persistTask(state: AgentTaskState) {
        val dao = agentTaskDao ?: return
        if (state.taskId.isBlank()) return
        val stepsArr = JSONArray().apply {
            state.steps.forEach { step ->
                put(
                    JSONObject().apply {
                        put("id", step.action.id)
                        put("type", step.action.type.name)
                        put("desc", step.action.description)
                        put("risk", step.action.riskLevel.name)
                        put("status", step.status.name)
                        put("detail", step.detail.take(300))
                        put("note", step.verificationNote.take(200))
                        put("ms", step.durationMs)
                    }
                )
            }
        }
        val entity = AgentTaskEntity(
            id = state.taskId,
            rawCommand = PromptInjectionFence.redactSensitiveSecrets(state.rawCommand).take(240),
            language = state.language.code,
            status = state.status.name,
            activeApp = state.activeAppLabel,
            resultSummary = PromptInjectionFence.redactSensitiveSecrets(state.resultSummary ?: state.lastError.orEmpty()).take(400),
            stepsJson = stepsArr.toString(),
            stepCount = state.steps.size,
            startedAt = state.startedAt,
            finishedAt = System.currentTimeMillis()
        )
        val planSnapshot = activeTaskPlan
        scope.launch(Dispatchers.IO) {
            runCatching { dao.upsertTask(entity) }
            runCatching { onTaskPersisted(entity) }
            runCatching { learningStore?.recordEpisode(state) }
            if (planSnapshot != null && (state.status == AgentTaskStatus.SUCCEEDED || state.status == AgentTaskStatus.FAILED)) {
                runCatching {
                    learningStore?.recordWorkflowOutcome(
                        rawCommand = state.rawCommand,
                        plan = planSnapshot,
                        targetPackage = state.activePackage,
                        succeeded = state.status == AgentTaskStatus.SUCCEEDED
                    )
                }
            }
            if (state.status.isTerminal) {
                runCatching { learningStore?.deleteCheckpoint(state.taskId) }
            }
        }
    }
}
