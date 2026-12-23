package com.example.agent.planning

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentToolRegistry
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.RiskClassifier
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A single node in a structured multi-step TaskPlan with explicit dependencies,
 * preconditions, fallback strategy, and planner confidence.
 */
data class PlanStep(
    val id: String,
    val action: AgentAction,
    val dependsOn: List<String> = emptyList(),
    val preconditions: List<String> = emptyList(),
    val fallbackStrategy: String = "retry_then_report",
    val confidence: Float = 1.0f
)

/**
 * Structured, serializable execution plan owned by AM AI regardless of which
 * intelligence provider (rules, Ollama, or opted-in cloud router) produced it.
 */
data class TaskPlan(
    val planId: String,
    val goal: String,
    val source: String, // "rules" | "ollama" | "cloud_router" | "workflow"
    val confidence: Float,
    val summary: String,
    val steps: List<PlanStep>
) {
    fun toActionGraph(): ActionGraph = ActionGraph(
        planId = planId,
        summary = summary,
        actions = steps.map { it.action }
    )

    fun toJson(): String {
        val arr = JSONArray()
        steps.forEach { step ->
            arr.put(
                JSONObject().apply {
                    put("id", step.id)
                    put("type", step.action.type.name)
                    put("description", step.action.description)
                    put("targetApp", step.action.targetApp.orEmpty())
                    put("targetPackage", step.action.targetPackage.orEmpty())
                    put("targetLabel", step.action.targetLabel.orEmpty())
                    put("params", JSONObject(step.action.parameters))
                    put("risk", step.action.riskLevel.name)
                    put("timeoutMs", step.action.timeoutMs)
                    put("dependsOn", JSONArray(step.dependsOn))
                    put("confidence", step.confidence.toDouble())
                    put("fallback", step.fallbackStrategy)
                }
            )
        }
        return JSONObject().apply {
            put("planId", planId)
            put("goal", goal)
            put("source", source)
            put("confidence", confidence.toDouble())
            put("summary", summary)
            put("steps", arr)
        }.toString()
    }

    companion object {
        fun fromActionGraph(
            goal: String,
            graph: ActionGraph,
            source: String = "rules",
            confidence: Float = 0.92f
        ): TaskPlan {
            val steps = graph.actions.mapIndexed { idx, action ->
                val fencedAction = action.copy(
                    parameters = PromptInjectionFence.sanitizeActionParameters(action.parameters),
                    riskLevel = RiskClassifier.classifyAction(action)
                )
                PlanStep(
                    id = fencedAction.id,
                    action = fencedAction,
                    dependsOn = if (idx > 0) listOf(graph.actions[idx - 1].id) else emptyList(),
                    confidence = confidence
                )
            }
            return TaskPlan(
                planId = graph.planId,
                goal = goal,
                source = source,
                confidence = confidence,
                summary = graph.summary,
                steps = steps
            )
        }

        /**
         * Safely parses a JSON plan returned by an LLM/provider.
         * Drops unknown tool names, fences all parameters through PromptInjectionFence,
         * and re-classifies risk deterministically via RiskClassifier (never trusting model risk claims).
         */
        fun parseSafeFromModelJson(
            goal: String,
            rawJson: String,
            source: String,
            defaultTimeoutMs: Long = 10_000L
        ): Result<TaskPlan> {
            return runCatching {
                val jsonStart = rawJson.indexOf('{')
                val jsonEnd = rawJson.lastIndexOf('}')
                require(jsonStart >= 0 && jsonEnd > jsonStart) { "Model response did not contain a JSON object." }
                val root = JSONObject(rawJson.substring(jsonStart, jsonEnd + 1))
                val stepsArr = root.optJSONArray("steps")
                    ?: throw IllegalArgumentException("JSON plan missing 'steps' array.")
                val builtSteps = mutableListOf<PlanStep>()
                var prevId: String? = null

                for (i in 0 until minOf(stepsArr.length(), 10)) {
                    val obj = stepsArr.optJSONObject(i) ?: continue
                    val toolName = obj.optString("tool").ifBlank { obj.optString("action") }.trim()
                    val spec = AgentToolRegistry.specForName(toolName)
                        ?: AgentActionType.entries.firstOrNull { it.name.equals(toolName, ignoreCase = true) }
                            ?.let { AgentToolRegistry.specFor(it) }
                        ?: continue

                    val paramsObj = obj.optJSONObject("params")
                    val rawParams = mutableMapOf<String, String>()
                    if (paramsObj != null) {
                        val keys = paramsObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            rawParams[k] = paramsObj.optString(k)
                        }
                    }
                    val rawDesc = obj.optString("description").ifBlank { spec.description }
                    val rawTargetApp = obj.optString("targetApp").ifBlank { rawParams["appName"].orEmpty() }
                    val rawTargetLabel = obj.optString("targetLabel").ifBlank { rawParams["query"].orEmpty() }
                    val rawCombined = "$rawDesc $rawTargetApp $rawTargetLabel ${rawParams.values.joinToString(" ")}"
                    if (RiskClassifier.detectHardBlockReason(rawCombined) != null) continue

                    val fencedParams = PromptInjectionFence.sanitizeActionParameters(rawParams)
                    val targetApp = PromptInjectionFence.sanitizeUntrustedText(rawTargetApp).ifBlank { null }
                    val targetLabel = PromptInjectionFence.sanitizeUntrustedText(rawTargetLabel).ifBlank { null }
                    val desc = PromptInjectionFence.sanitizeUntrustedText(rawDesc).take(160)

                    val id = "ai_${UUID.randomUUID().toString().take(8)}"
                    val baseAction = AgentAction(
                        id = id,
                        type = spec.actionType,
                        description = desc,
                        targetApp = targetApp,
                        targetLabel = targetLabel,
                        parameters = fencedParams,
                        requiredPermissions = spec.requiredPermissions,
                        timeoutMs = defaultTimeoutMs,
                        riskLevel = spec.baseRisk,
                        verificationStrategy = spec.verificationStrategy
                    )
                    val validation = AgentToolRegistry.validate(baseAction)
                    if (!validation.valid) continue

                    val classified = baseAction.copy(riskLevel = RiskClassifier.classifyAction(baseAction))
                    if (classified.riskLevel == AgentRiskLevel.BLOCKED) continue

                    val stepConf = obj.optDouble("confidence", 0.72).toFloat().coerceIn(0.1f, 1.0f)
                    builtSteps.add(
                        PlanStep(
                            id = id,
                            action = classified,
                            dependsOn = if (prevId != null) listOf(prevId) else emptyList(),
                            fallbackStrategy = obj.optString("fallback").ifBlank { "retry_then_report" },
                            confidence = stepConf
                        )
                    )
                    prevId = id
                }

                require(builtSteps.isNotEmpty()) { "No valid authorized steps parsed from model plan." }
                val avgConf = builtSteps.map { it.confidence }.average().toFloat()
                TaskPlan(
                    planId = "plan_${UUID.randomUUID().toString().take(8)}",
                    goal = goal,
                    source = source,
                    confidence = avgConf,
                    summary = root.optString("summary").ifBlank {
                        "${builtSteps.size}-step plan via $source"
                    }.let { PromptInjectionFence.sanitizeUntrustedText(it).take(200) },
                    steps = builtSteps
                )
            }
        }

        fun fromActionsJson(
            planId: String,
            goal: String,
            source: String,
            stepsJson: String
        ): TaskPlan? {
            return runCatching {
                val root = JSONObject(stepsJson)
                val arr = root.optJSONArray("steps") ?: return null
                val list = mutableListOf<PlanStep>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = AgentActionType.entries.firstOrNull { it.name == obj.optString("type") } ?: continue
                    val paramsObj = obj.optJSONObject("params")
                    val params = mutableMapOf<String, String>()
                    if (paramsObj != null) {
                        val keys = paramsObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            params[k] = paramsObj.optString(k)
                        }
                    }
                    val action = AgentAction(
                        id = obj.optString("id").ifBlank { "cp_${UUID.randomUUID().toString().take(6)}" },
                        type = type,
                        description = obj.optString("description"),
                        targetApp = obj.optString("targetApp").ifBlank { null },
                        targetPackage = obj.optString("targetPackage").ifBlank { null },
                        targetLabel = obj.optString("targetLabel").ifBlank { null },
                        parameters = PromptInjectionFence.sanitizeActionParameters(params),
                        timeoutMs = obj.optLong("timeoutMs", 10_000L).coerceIn(2_000L, 45_000L),
                        riskLevel = AgentRiskLevel.entries.firstOrNull { it.name == obj.optString("risk") }
                            ?: AgentRiskLevel.LOW
                    )
                    list.add(
                        PlanStep(
                            id = action.id,
                            action = action.copy(riskLevel = RiskClassifier.classifyAction(action)),
                            confidence = obj.optDouble("confidence", 0.8).toFloat().coerceIn(0.1f, 1.0f),
                            fallbackStrategy = obj.optString("fallback").ifBlank { "retry_then_report" }
                        )
                    )
                }
                if (list.isEmpty()) null else TaskPlan(
                    planId = root.optString("planId").ifBlank { planId },
                    goal = root.optString("goal").ifBlank { goal },
                    source = root.optString("source").ifBlank { source },
                    confidence = root.optDouble("confidence", 0.8).toFloat().coerceIn(0.1f, 1.0f),
                    summary = root.optString("summary").ifBlank { "Resumed ${list.size}-step plan" },
                    steps = list
                )
            }.getOrNull()
        }
    }
}
