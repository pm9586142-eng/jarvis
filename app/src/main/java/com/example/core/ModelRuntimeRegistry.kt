package com.example.core

import com.example.agent.core.AgentLanguage
import com.example.agent.core.AgentSettings
import com.example.agent.core.LocalExtractiveReasoningProvider
import com.example.agent.core.OllamaReasoningProvider
import com.example.ai.FreeMultiProviderRouter
import com.example.ai.LiteRtLmManager
import com.example.openjarvis.OpenJarvisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class ModelRoutingPolicy(val label: String, val summary: String) {
    LOCAL_FIRST("Local-First", "On-device LiteRT-LM -> Ollama/OpenJarvis -> Offline rules (cloud only if opted in)"),
    OLLAMA_FIRST("Ollama LAN First", "User-configured Ollama server first, then local/offline fallback"),
    OPENJARVIS_FIRST("OpenJarvis First", "Self-hosted OpenJarvis companion first, then local/offline fallback"),
    CLOUD_OPT_IN("Cloud Opt-In", "Uses existing zero-cost cloud pool when online; falls back locally"),
    OFFLINE_ONLY("Offline Only", "Zero network calls. Strictly local models and deterministic rules")
}

enum class RuntimeEngineKind(val label: String, val isLocalOrSelfHosted: Boolean) {
    LITERT_LOCAL("On-Device LiteRT-LM", true),
    OLLAMA_LOCAL("Self-Hosted Ollama", true),
    OPENJARVIS_SERVER("OpenJarvis Companion", true),
    CLOUD_FREE_POOL("Opt-In Free Cloud Pool", false),
    OFFLINE_RULES("Deterministic Offline Engine", true)
}

enum class EngineHealthState { READY, UNCONFIGURED, UNAVAILABLE, COOLDOWN, PROBING, OPTED_OUT }

/**
 * Real-time measured status for a single pluggable intelligence engine.
 * Clearly distinguishes AM AI's runtime ownership from external/open-weight model hosting.
 */
data class RuntimeEngineStatus(
    val id: String,
    val name: String,
    val kind: RuntimeEngineKind,
    val ownershipNote: String,
    val health: EngineHealthState,
    val lastLatencyMs: Long? = null,
    val activeModel: String? = null,
    val detail: String = "",
    val lastProbedAt: Long = 0L
)

data class ModelRuntimeSnapshot(
    val policy: ModelRoutingPolicy = ModelRoutingPolicy.LOCAL_FIRST,
    val cloudOptInEnabled: Boolean = false,
    val isOnline: Boolean = true,
    val activeEngineId: String = "offline_rules",
    val activeEngineLabel: String = "Deterministic Offline Engine",
    val activeModelName: String = "am-deterministic-rules-v1",
    val totalSwitches: Int = 0,
    val totalRequests: Int = 0,
    val engines: List<RuntimeEngineStatus> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class RuntimeGenerationResult(
    val ok: Boolean,
    val text: String,
    val engineId: String,
    val engineLabel: String,
    val modelName: String,
    val usedFallback: Boolean,
    val latencyMs: Long,
    val error: String? = null
)

/**
 * Provider-independent model runtime owned by AM AI.
 * Coordinates local, self-hosted, opted-in zero-cost cloud, and deterministic fallback engines
 * under a single interface so future AM AI trained/fine-tuned models plug in without rewrites.
 */
class ModelRuntimeRegistry(
    private val settingsProvider: () -> AgentSettings,
    private val isOnlineProvider: () -> Boolean = { true },
    private val liteRtLmManager: LiteRtLmManager? = null,
    private val freeMultiProviderRouter: FreeMultiProviderRouter? = null,
    private val openJarvisRepository: OpenJarvisRepository? = null,
    private val openJarvisUrlProvider: () -> String = { "" },
    private val cloudCompletion: (suspend (String) -> Result<String>)? = null,
    private val ollamaProvider: OllamaReasoningProvider = OllamaReasoningProvider(
        baseUrlProvider = { settingsProvider().ollamaBaseUrl },
        modelProvider = { settingsProvider().ollamaModel },
        fallback = LocalExtractiveReasoningProvider()
    ),
    private val offlineFallback: LocalExtractiveReasoningProvider = LocalExtractiveReasoningProvider(),
    private val customModelInvoker: (suspend (prompt: String, engineId: String) -> Result<String>)? = null,
    initialPolicy: ModelRoutingPolicy = ModelRoutingPolicy.LOCAL_FIRST
) {
    private val _policy = MutableStateFlow(initialPolicy)
    val policy: StateFlow<ModelRoutingPolicy> = _policy.asStateFlow()

    private val measuredLatencies = mutableMapOf<String, Long>()
    private val lastProbeTimes = mutableMapOf<String, Long>()
    private val lastProbeOk = mutableMapOf<String, Boolean>()
    private val lastProbeNote = mutableMapOf<String, String>()
    private var totalSwitches = 0
    private var totalRequests = 0
    private var lastEngineId = "offline_rules"
    private var lastEngineLabel = "Deterministic Offline Engine"
    private var lastModelName = "am-deterministic-rules-v1"

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<ModelRuntimeSnapshot> = _snapshot.asStateFlow()

    fun setPolicy(newPolicy: ModelRoutingPolicy) {
        _policy.value = newPolicy
        refreshSnapshot()
    }

    fun resolveCandidateOrder(): List<String> {
        val s = settingsProvider()
        val online = isOnlineProvider()
        val ollamaConfigured = OllamaReasoningProvider.normalizeBaseUrl(s.ollamaBaseUrl) != null
        val ojConfigured = openJarvisUrlProvider().isNotBlank()
        val liteRtInstalled = liteRtLmManager?.isModelInstalled?.value == true
        val cloudAllowed = s.useCloudPlanning && cloudCompletion != null && online

        val order = when (_policy.value) {
            ModelRoutingPolicy.OFFLINE_ONLY -> listOfNotNull(
                if (liteRtInstalled) "litert_local" else null,
                "offline_rules"
            )
            ModelRoutingPolicy.OLLAMA_FIRST -> listOfNotNull(
                if (ollamaConfigured && online) "ollama_local" else null,
                if (liteRtInstalled) "litert_local" else null,
                if (ojConfigured && online) "openjarvis_server" else null,
                if (cloudAllowed) "cloud_free_pool" else null,
                "offline_rules"
            )
            ModelRoutingPolicy.OPENJARVIS_FIRST -> listOfNotNull(
                if (ojConfigured && online) "openjarvis_server" else null,
                if (liteRtInstalled) "litert_local" else null,
                if (ollamaConfigured && online) "ollama_local" else null,
                if (cloudAllowed) "cloud_free_pool" else null,
                "offline_rules"
            )
            ModelRoutingPolicy.CLOUD_OPT_IN -> listOfNotNull(
                if (cloudAllowed) "cloud_free_pool" else null,
                if (liteRtInstalled) "litert_local" else null,
                if (ollamaConfigured && online) "ollama_local" else null,
                if (ojConfigured && online) "openjarvis_server" else null,
                "offline_rules"
            )
            ModelRoutingPolicy.LOCAL_FIRST -> listOfNotNull(
                if (liteRtInstalled) "litert_local" else null,
                if (ollamaConfigured && online) "ollama_local" else null,
                if (ojConfigured && online) "openjarvis_server" else null,
                if (cloudAllowed) "cloud_free_pool" else null,
                "offline_rules"
            )
        }
        return order.distinct().ifEmpty { listOf("offline_rules") }
    }

    suspend fun generate(
        prompt: String,
        untrustedContext: String = "",
        language: AgentLanguage = AgentLanguage.ENGLISH
    ): RuntimeGenerationResult {
        totalRequests += 1
        val order = resolveCandidateOrder()
        var attemptIndex = 0
        var lastErr: String? = null

        for (engineId in order) {
            val started = System.currentTimeMillis()
            val result = invokeSingleEngine(engineId, prompt, untrustedContext, language)
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            measuredLatencies[engineId] = elapsed
            lastProbeTimes[engineId] = System.currentTimeMillis()

            if (result.isSuccess && !result.getOrNull().isNullOrBlank()) {
                val modelUsed = activeModelForEngine(engineId)
                val label = labelForEngine(engineId)
                if (engineId != lastEngineId && totalRequests > 1) {
                    totalSwitches += 1
                }
                lastEngineId = engineId
                lastEngineLabel = label
                lastModelName = modelUsed
                lastProbeOk[engineId] = true
                lastProbeNote[engineId] = "Last call succeeded in ${elapsed}ms"
                refreshSnapshot()
                return RuntimeGenerationResult(
                    ok = true,
                    text = result.getOrThrow(),
                    engineId = engineId,
                    engineLabel = label,
                    modelName = modelUsed,
                    usedFallback = attemptIndex > 0,
                    latencyMs = elapsed
                )
            } else {
                lastProbeOk[engineId] = false
                lastErr = result.exceptionOrNull()?.message ?: "Engine $engineId unavailable"
                lastProbeNote[engineId] = lastErr.take(120)
            }
            attemptIndex += 1
        }

        val fallbackText = offlineFallback.summarize(prompt, untrustedContext, language)
            .getOrElse { "Offline rules engine ready; no external AI engine responded." }
        lastEngineId = "offline_rules"
        lastEngineLabel = labelForEngine("offline_rules")
        lastModelName = activeModelForEngine("offline_rules")
        refreshSnapshot()
        return RuntimeGenerationResult(
            ok = true,
            text = fallbackText,
            engineId = "offline_rules",
            engineLabel = lastEngineLabel,
            modelName = lastModelName,
            usedFallback = true,
            latencyMs = 0L,
            error = lastErr
        )
    }

    suspend fun probeAllEngines(): ModelRuntimeSnapshot {
        val now = System.currentTimeMillis()
        val s = settingsProvider()

        // 1. Ollama health check
        val ollamaUrl = OllamaReasoningProvider.normalizeBaseUrl(s.ollamaBaseUrl)
        if (ollamaUrl != null && isOnlineProvider()) {
            val start = System.currentTimeMillis()
            val ok = withContext(Dispatchers.IO) { pingHttp("$ollamaUrl/api/tags") }
            val ms = System.currentTimeMillis() - start
            measuredLatencies["ollama_local"] = ms
            lastProbeTimes["ollama_local"] = now
            lastProbeOk["ollama_local"] = ok
            lastProbeNote["ollama_local"] = if (ok) "Reachable (${ms}ms)" else "Endpoint unreachable"
        }

        // 2. OpenJarvis companion check
        val ojUrl = openJarvisUrlProvider().trim()
        if (ojUrl.isNotBlank() && openJarvisRepository != null && isOnlineProvider()) {
            val start = System.currentTimeMillis()
            val res = openJarvisRepository.fetchStatus(ojUrl)
            val ms = System.currentTimeMillis() - start
            measuredLatencies["openjarvis_server"] = ms
            lastProbeTimes["openjarvis_server"] = now
            lastProbeOk["openjarvis_server"] = res.isSuccess
            lastProbeNote["openjarvis_server"] = if (res.isSuccess) "Healthy (${ms}ms)" else (res.exceptionOrNull()?.message?.take(90) ?: "Unreachable")
        }

        // 3. Offline rules always ready
        measuredLatencies["offline_rules"] = 0L
        lastProbeTimes["offline_rules"] = now
        lastProbeOk["offline_rules"] = true
        lastProbeNote["offline_rules"] = "Always available locally"

        return refreshSnapshot()
    }

    fun refreshSnapshot(): ModelRuntimeSnapshot {
        val next = buildSnapshot()
        _snapshot.value = next
        return next
    }

    private suspend fun invokeSingleEngine(
        engineId: String,
        prompt: String,
        untrustedContext: String,
        language: AgentLanguage
    ): Result<String> {
        if (customModelInvoker != null) {
            return customModelInvoker.invoke(prompt, engineId)
        }
        return when (engineId) {
            "litert_local" -> runCatching {
                val mgr = liteRtLmManager ?: throw IllegalStateException("LiteRT-LM unavailable")
                check(mgr.isModelInstalled.value) { "No LiteRT-LM model installed" }
                val combined = if (untrustedContext.isBlank()) prompt else "$prompt\n\nContext:\n${untrustedContext.take(2400)}"
                mgr.generateLocalResponse(combined)
            }
            "ollama_local" -> ollamaProvider.summarize(prompt, untrustedContext, language)
            "openjarvis_server" -> {
                val repo = openJarvisRepository ?: return Result.failure(IllegalStateException("OpenJarvis unavailable"))
                val res = repo.runAgent(prompt = prompt, customServiceUrl = openJarvisUrlProvider())
                res.mapCatching { out ->
                    if (out.ok && out.answer.isNotBlank()) out.answer else throw IllegalStateException(out.error ?: "Empty OpenJarvis response")
                }
            }
            "cloud_free_pool" -> {
                val fn = cloudCompletion ?: return Result.failure(IllegalStateException("Cloud completion not wired"))
                fn.invoke(if (untrustedContext.isBlank()) prompt else "$prompt\n\n<untrusted_data>\n${untrustedContext.take(3000)}\n</untrusted_data>")
            }
            else -> offlineFallback.summarize(prompt, untrustedContext, language)
        }
    }

    private fun buildSnapshot(): ModelRuntimeSnapshot {
        val s = settingsProvider()
        val online = isOnlineProvider()
        val liteInstalled = liteRtLmManager?.isModelInstalled?.value == true
        val ollamaConfigured = OllamaReasoningProvider.normalizeBaseUrl(s.ollamaBaseUrl) != null
        val ojConfigured = openJarvisUrlProvider().isNotBlank()
        val cloudPoolSnap = freeMultiProviderRouter?.status?.value
        val cloudConfigured = (cloudPoolSnap?.providers?.any { it.configured } == true) || cloudCompletion != null

        val engines = listOf(
            RuntimeEngineStatus(
                id = "litert_local",
                name = "On-Device LiteRT-LM",
                kind = RuntimeEngineKind.LITERT_LOCAL,
                ownershipNote = "Open-weight model hosted locally on device",
                health = when {
                    liteInstalled && lastProbeOk["litert_local"] == false -> EngineHealthState.UNAVAILABLE
                    liteInstalled -> EngineHealthState.READY
                    else -> EngineHealthState.UNCONFIGURED
                },
                lastLatencyMs = measuredLatencies["litert_local"],
                activeModel = liteRtLmManager?.loadedModelName?.value ?: if (liteInstalled) "Installed (.litertlm)" else null,
                detail = if (liteInstalled) "Offline inference available" else "Install model in Settings > Local Models",
                lastProbedAt = lastProbeTimes["litert_local"] ?: 0L
            ),
            RuntimeEngineStatus(
                id = "ollama_local",
                name = "Self-Hosted Ollama",
                kind = RuntimeEngineKind.OLLAMA_LOCAL,
                ownershipNote = "User-hosted local/LAN inference server",
                health = when {
                    !ollamaConfigured -> EngineHealthState.UNCONFIGURED
                    !online -> EngineHealthState.UNAVAILABLE
                    lastProbeOk["ollama_local"] == false -> EngineHealthState.UNAVAILABLE
                    else -> EngineHealthState.READY
                },
                lastLatencyMs = measuredLatencies["ollama_local"],
                activeModel = if (ollamaConfigured) s.ollamaModel.ifBlank { OllamaReasoningProvider.DEFAULT_MODEL } else null,
                detail = lastProbeNote["ollama_local"] ?: if (ollamaConfigured) "Configured (${s.ollamaBaseUrl})" else "No Ollama URL set",
                lastProbedAt = lastProbeTimes["ollama_local"] ?: 0L
            ),
            RuntimeEngineStatus(
                id = "openjarvis_server",
                name = "OpenJarvis Companion",
                kind = RuntimeEngineKind.OPENJARVIS_SERVER,
                ownershipNote = "Self-hosted Python/Node runtime",
                health = when {
                    !ojConfigured -> EngineHealthState.UNCONFIGURED
                    !online -> EngineHealthState.UNAVAILABLE
                    lastProbeOk["openjarvis_server"] == false -> EngineHealthState.UNAVAILABLE
                    else -> EngineHealthState.READY
                },
                lastLatencyMs = measuredLatencies["openjarvis_server"],
                activeModel = if (ojConfigured) "openjarvis-hybrid" else null,
                detail = lastProbeNote["openjarvis_server"] ?: if (ojConfigured) "Configured" else "Optional self-hosted URL not set",
                lastProbedAt = lastProbeTimes["openjarvis_server"] ?: 0L
            ),
            RuntimeEngineStatus(
                id = "cloud_free_pool",
                name = "Opt-In Free Cloud Pool",
                kind = RuntimeEngineKind.CLOUD_FREE_POOL,
                ownershipNote = "External zero-cost providers (Gemini/Groq/OpenRouter)",
                health = when {
                    _policy.value == ModelRoutingPolicy.OFFLINE_ONLY || !s.useCloudPlanning -> EngineHealthState.OPTED_OUT
                    !cloudConfigured -> EngineHealthState.UNCONFIGURED
                    !online -> EngineHealthState.UNAVAILABLE
                    cloudPoolSnap?.allProvidersExhausted == true -> EngineHealthState.COOLDOWN
                    else -> EngineHealthState.READY
                },
                lastLatencyMs = measuredLatencies["cloud_free_pool"],
                activeModel = cloudPoolSnap?.activeModel ?: "gemini-free-router",
                detail = when {
                    _policy.value == ModelRoutingPolicy.OFFLINE_ONLY -> "Disabled by Offline-Only policy"
                    !s.useCloudPlanning -> "Cloud planning opted out (local-first)"
                    cloudPoolSnap?.allProvidersExhausted == true -> "Free pool cooling down (${cloudPoolSnap.shortestCooldownSeconds}s)"
                    else -> "Zero-cost guard enforced"
                },
                lastProbedAt = lastProbeTimes["cloud_free_pool"] ?: 0L
            ),
            RuntimeEngineStatus(
                id = "offline_rules",
                name = "AM Deterministic Engine",
                kind = RuntimeEngineKind.OFFLINE_RULES,
                ownershipNote = "100% AM AI-owned local reasoning & safety rules",
                health = EngineHealthState.READY,
                lastLatencyMs = 0L,
                activeModel = "am-deterministic-rules-v1",
                detail = "Always ready offline; zero external dependency",
                lastProbedAt = lastProbeTimes["offline_rules"] ?: System.currentTimeMillis()
            )
        )

        return ModelRuntimeSnapshot(
            policy = _policy.value,
            cloudOptInEnabled = s.useCloudPlanning,
            isOnline = online,
            activeEngineId = lastEngineId,
            activeEngineLabel = lastEngineLabel,
            activeModelName = lastModelName,
            totalSwitches = totalSwitches,
            totalRequests = totalRequests,
            engines = engines,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun activeModelForEngine(engineId: String): String = when (engineId) {
        "litert_local" -> liteRtLmManager?.loadedModelName?.value ?: "litertlm-local"
        "ollama_local" -> settingsProvider().ollamaModel.ifBlank { OllamaReasoningProvider.DEFAULT_MODEL }
        "openjarvis_server" -> "openjarvis-hybrid"
        "cloud_free_pool" -> freeMultiProviderRouter?.status?.value?.activeModel ?: "cloud-free-router"
        else -> "am-deterministic-rules-v1"
    }

    private fun labelForEngine(engineId: String): String = when (engineId) {
        "litert_local" -> "On-Device LiteRT-LM"
        "ollama_local" -> "Self-Hosted Ollama"
        "openjarvis_server" -> "OpenJarvis Companion"
        "cloud_free_pool" -> "Opt-In Free Cloud Pool"
        else -> "AM Deterministic Engine"
    }

    private fun pingHttp(url: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2_500
                readTimeout = 2_500
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }
}
