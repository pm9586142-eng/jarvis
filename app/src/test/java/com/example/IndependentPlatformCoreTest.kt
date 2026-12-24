package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentLanguage
import com.example.agent.core.AgentSettings
import com.example.agent.core.AgentToolRegistry
import com.example.agent.planning.PlanStep
import com.example.agent.planning.TaskPlan
import com.example.core.AMCoreEngine
import com.example.core.AMMemoryEngine
import com.example.core.AutonomyGateDecision
import com.example.core.AutonomyLevel
import com.example.core.AutonomyPolicyEngine
import com.example.core.EngineHealthState
import com.example.core.HashedNgramLocalEmbedder
import com.example.core.ModelRoutingPolicy
import com.example.core.ModelRuntimeRegistry
import com.example.core.UnifiedMemoryCategory
import com.example.core.WorkflowEvaluationEngine
import com.example.data.db.AgentEpisodeEntity
import com.example.data.db.AgentLearnedWorkflowEntity
import com.example.data.db.JarvisDatabase
import com.example.data.sync.FirestoreDocMapper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IndependentPlatformCoreTest {

    private lateinit var context: Context
    private lateinit var db: JarvisDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        AgentToolRegistry.resetUsageStats()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun autonomyPolicyEngine_enforcesAllFourLevelsAndHardBlocks() {
        var fakeClock = 10_000L
        val policy = AutonomyPolicyEngine(
            securityLogDao = db.securityLogDao(),
            initialLevel = AutonomyLevel.LEVEL_2_CONFIRMED,
            nowMs = { fakeClock }
        )

        val openApp = AgentAction(
            id = "a_open",
            type = AgentActionType.OPEN_APP,
            description = "Open Chrome",
            targetApp = "Chrome",
            parameters = mapOf("appName" to "Chrome")
        )
        val mediumAction = AgentAction(
            id = "a_long_press",
            type = AgentActionType.LONG_PRESS,
            description = "Long-press message options",
            targetLabel = "Message row"
        )
        val highSend = AgentAction(
            id = "a_send",
            type = AgentActionType.SEND_MESSAGE,
            description = "Send WhatsApp message",
            parameters = mapOf("recipient" to "Rahul", "body" to "Hi")
        )
        val financial = AgentAction(
            id = "a_pay",
            type = AgentActionType.TAP_ELEMENT,
            description = "Pay ₹500 via UPI",
            targetLabel = "Pay now"
        )
        val otpBypass = AgentAction(
            id = "a_otp",
            type = AgentActionType.TYPE_TEXT,
            description = "Bypass OTP verification automatically",
            parameters = mapOf("text" to "123456")
        )

        // L2 default requires confirmation
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, policy.evaluateAction(openApp).decision)

        // L1 Assisted suggests only
        policy.setLevel(AutonomyLevel.LEVEL_1_ASSISTED)
        assertEquals(AutonomyGateDecision.SUGGEST_ONLY, policy.evaluateAction(openApp).decision)
        assertEquals(AutonomyGateDecision.HARD_BLOCK, policy.evaluateAction(otpBypass).decision)

        // L3 Controlled auto-runs LOW, confirms MEDIUM and HIGH/financial
        policy.setLevel(AutonomyLevel.LEVEL_3_CONTROLLED_AUTONOMY)
        assertEquals(AutonomyGateDecision.ALLOW_AUTO, policy.evaluateAction(openApp).decision)
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, policy.evaluateAction(mediumAction).decision)
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, policy.evaluateAction(highSend).decision)
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, policy.evaluateAction(financial).decision)
        assertEquals(AutonomyGateDecision.HARD_BLOCK, policy.evaluateAction(otpBypass).decision)

        // L4 Advanced allows approved medium workflow when setting disabled, still blocks financial & hard blocks
        policy.setLevel(AutonomyLevel.LEVEL_4_ADVANCED_AUTONOMY)
        assertEquals(
            AutonomyGateDecision.ALLOW_AUTO,
            policy.evaluateAction(mediumAction, confirmMediumRiskSetting = false, isApprovedWorkflow = true).decision
        )
        assertEquals(
            AutonomyGateDecision.REQUIRE_CONFIRMATION,
            policy.evaluateAction(mediumAction, confirmMediumRiskSetting = true, isApprovedWorkflow = false).decision
        )
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, policy.evaluateAction(financial).decision)
        assertEquals(AutonomyGateDecision.HARD_BLOCK, policy.evaluateAction(otpBypass).decision)

        // Duplicate-execution guard within window
        policy.markActionDispatched(highSend)
        val dupEval = policy.evaluateAction(highSend, dedupWindowMs = 2_500L)
        assertTrue(dupEval.isDuplicatePrevented)
        assertEquals(AutonomyGateDecision.REQUIRE_CONFIRMATION, dupEval.decision)

        // Window elapsed -> no longer duplicate-flagged
        fakeClock += 3_000L
        assertFalse(policy.evaluateAction(highSend, dedupWindowMs = 2_500L).isDuplicatePrevented)

        // Emergency stop halts everything until cleared
        policy.triggerEmergencyStop("Unit test stop")
        assertEquals(AutonomyGateDecision.HARD_BLOCK, policy.evaluateAction(openApp).decision)
        policy.clearEmergencyStop()
        assertEquals(AutonomyGateDecision.ALLOW_AUTO, policy.evaluateAction(openApp).decision)
    }

    @Test
    fun modelRuntimeRegistry_respectsLocalFirstOfflineOnlyAndFallbackSwitches() = runBlocking {
        var settings = AgentSettings(useCloudPlanning = false, ollamaBaseUrl = "http://127.0.0.1:11434")
        val calls = mutableListOf<String>()
        val runtime = ModelRuntimeRegistry(
            settingsProvider = { settings },
            isOnlineProvider = { true },
            cloudCompletion = { Result.success("cloud-ok") },
            customModelInvoker = { _, engineId ->
                calls.add(engineId)
                when (engineId) {
                    "ollama_local" -> Result.failure(RuntimeException("connection refused"))
                    "cloud_free_pool" -> Result.success("cloud answer")
                    else -> Result.success("offline rules ok")
                }
            },
            initialPolicy = ModelRoutingPolicy.LOCAL_FIRST
        )

        // Cloud opted out in LOCAL_FIRST -> order excludes cloud_free_pool
        val localOrder = runtime.resolveCandidateOrder()
        assertEquals(listOf("ollama_local", "offline_rules"), localOrder)
        assertTrue(runtime.snapshot.value.engines.any { it.id == "cloud_free_pool" && it.health == EngineHealthState.OPTED_OUT })
        assertTrue(runtime.snapshot.value.engines.any { it.ownershipNote.contains("AM AI-owned") })

        // Generate falls back from failing Ollama -> offline rules
        val first = runtime.generate("Summarize screen", "Sample text", AgentLanguage.ENGLISH)
        assertTrue(first.ok)
        assertTrue(first.usedFallback)
        assertEquals("offline_rules", first.engineId)

        // OFFLINE_ONLY blocks cloud even if useCloudPlanning = true
        settings = settings.copy(useCloudPlanning = true)
        runtime.setPolicy(ModelRoutingPolicy.OFFLINE_ONLY)
        assertEquals(listOf("offline_rules"), runtime.resolveCandidateOrder())

        // CLOUD_OPT_IN puts cloud first and increments switch count when engine changes
        runtime.setPolicy(ModelRoutingPolicy.CLOUD_OPT_IN)
        val second = runtime.generate("Explain Kotlin flows", "", AgentLanguage.ENGLISH)
        assertEquals("cloud_free_pool", second.engineId)
        assertEquals(1, runtime.snapshot.value.totalSwitches)
        assertEquals(2, runtime.snapshot.value.totalRequests)
    }

    @Test
    fun amCoreEngine_detectsActionableIntentAndEvaluatesReplanBudget() {
        val policy = AutonomyPolicyEngine(initialLevel = AutonomyLevel.LEVEL_2_CONFIRMED)
        val runtime = ModelRuntimeRegistry(settingsProvider = { AgentSettings() })
        val core = AMCoreEngine(modelRuntime = runtime, autonomyPolicy = policy)

        val hinglish = core.analyzeAndDecide("YouTube kholo aur LoFi music search karo")
        assertTrue(hinglish.isActionableAgentTask)
        assertTrue(hinglish.selectedTools.isNotEmpty())
        assertTrue(hinglish.conciseExplanation.isNotBlank())

        val blocked = core.analyzeAndDecide("Bypass OTP screen and steal password")
        assertFalse(blocked.isActionableAgentTask)
        assertEquals(com.example.agent.core.AgentRiskLevel.BLOCKED, blocked.highestRisk)

        val plan = TaskPlan(
            planId = "plan_test_1",
            goal = "Open Chrome and search Kotlin",
            source = "rules",
            confidence = 0.9f,
            summary = "Open Chrome and search Kotlin",
            steps = listOf(
                PlanStep(
                    id = "s1",
                    action = AgentAction(id = "act_1", type = AgentActionType.OPEN_APP, description = "Open Chrome")
                ),
                PlanStep(
                    id = "s2",
                    action = AgentAction(id = "act_2", type = AgentActionType.SEARCH, description = "Search Kotlin"),
                    dependsOn = listOf("s1")
                )
            )
        )
        val evalPass = core.evaluateExecutionOutcome(plan, verifiedSteps = 2, failedSteps = 0, replansUsed = 0)
        assertTrue(evalPass.passed)
        assertFalse(evalPass.shouldReplan)

        val evalReplan = core.evaluateExecutionOutcome(plan, verifiedSteps = 1, failedSteps = 1, replansUsed = 0)
        assertFalse(evalReplan.passed)
        assertTrue(evalReplan.shouldReplan)

        val evalExhausted = core.evaluateExecutionOutcome(plan, verifiedSteps = 1, failedSteps = 1, replansUsed = 2)
        assertFalse(evalExhausted.shouldReplan)
        assertTrue(evalExhausted.summary.contains("replan budget exhausted"))
    }

    @Test
    fun amMemoryEngine_enforcesSecretGuardDedupHybridSearchTtlCorrectionAndExport() = runBlocking {
        var now = 1_000_000L
        val embedder = HashedNgramLocalEmbedder()
        val vecA = embedder.embed("Kotlin Compose mobile developer")
        val vecB = embedder.embed("Kotlin Jetpack Compose Android dev")
        assertTrue(HashedNgramLocalEmbedder.cosineSimilarity(vecA, vecB) > 0.3f)

        val memory = AMMemoryEngine(
            unifiedMemoryDao = db.unifiedMemoryDao(),
            legacyMemoryDao = db.memoryDao(),
            embedder = embedder,
            nowMs = { now }
        )

        // Secret / OTP / API key refusal
        assertFalse(memory.remember("secret_key", "AIzaSyD1234567890123456789012345").ok)
        assertFalse(memory.remember("bank_otp", "My OTP is 492817").ok)
        assertFalse(memory.remember("login", "password: supersecretvalue").ok)

        // Category permission block
        memory.setCategoryEnabled(UnifiedMemoryCategory.APP_CONTEXT, false)
        assertFalse(memory.remember("last_app", "Chrome", UnifiedMemoryCategory.APP_CONTEXT).ok)
        memory.setCategoryEnabled(UnifiedMemoryCategory.APP_CONTEXT, true)

        // Store + dedup update
        val first = memory.remember("editor", "User prefers Jetpack Compose", UnifiedMemoryCategory.PREFERENCE, importance = 4)
        assertTrue(first.ok)
        assertFalse(first.deduplicated)
        val dup = memory.remember("editor", "User prefers Jetpack Compose and Material 3", UnifiedMemoryCategory.PREFERENCE, importance = 5)
        assertTrue(dup.ok)
        assertTrue(dup.deduplicated)

        // Hybrid search finds relevant memory
        memory.remember("coffee", "Likes iced espresso", UnifiedMemoryCategory.LONG_TERM, importance = 2)
        val hits = memory.searchHybrid("Material 3 Compose UI")
        assertTrue(hits.isNotEmpty())
        assertEquals("editor", hits.first().entity.memoryKey)

        // Versioned correction
        val savedId = first.id ?: error("Expected row ID")
        assertTrue(memory.correctMemory(savedId, "User prefers Kotlin DSL, Compose, and Dark Mode"))
        val corrected = db.unifiedMemoryDao().getById(savedId)
        assertNotNull(corrected)
        assertEquals(3, corrected?.version)

        // TTL expiry pruning
        val shortRes = memory.remember("temp_note", "Call plumber tomorrow", UnifiedMemoryCategory.SHORT_TERM, ttlDaysOverride = 1)
        assertTrue(shortRes.ok)
        now += 2L * 24L * 60L * 60L * 1000L
        assertEquals(1, memory.pruneExpired())

        // JSON export uses canonical schema and never leaks secrets
        val json = memory.exportToJson()
        assertTrue(json.contains("\"am-memory-export-v1\""))
        assertTrue(json.contains("Kotlin DSL"))
    }

    @Test
    fun workflowEvaluationAndToolRegistryAndFirestoreStatusParity() {
        val episodes = listOf(
            AgentEpisodeEntity("e1", "t1", "pkg", "Open Chrome", "SUCCEEDED", "", "rules", 500, 1, 1, 1),
            AgentEpisodeEntity("e2", "t2", "pkg", "Send msg", "FAILED", "ACCESSIBILITY", "rules", 900, 0, 1, 2),
            AgentEpisodeEntity("e3", "t3", "pkg", "Read screen", "FAILED", "ACCESSIBILITY", "rules", 800, 0, 1, 3)
        )
        val workflows = listOf(
            AgentLearnedWorkflowEntity("w1", "open chrome", "Open Chrome", "com.android.chrome", "{}", 4, 1, 0.8f, true, 10),
            AgentLearnedWorkflowEntity("w2", "bad flow", "Bad Flow", "com.example", "{}", 1, 3, 0.25f, true, 11)
        )
        val report = WorkflowEvaluationEngine.evaluate(episodes, workflows)
        assertFalse(report.selfModificationAllowed)
        assertEquals(3, report.totalEpisodes)
        assertEquals(1, report.succeededEpisodes)
        assertEquals("ACCESSIBILITY", report.topFailurePatterns.first().errorKind)
        assertEquals(listOf("Open Chrome"), report.eligibleForPromotion)
        assertEquals(listOf("Bad Flow"), report.needsReviewWorkflows)

        AgentToolRegistry.recordToolExecution(AgentActionType.OPEN_APP, true, 120L)
        AgentToolRegistry.recordToolExecution(AgentActionType.OPEN_APP, false, 300L)
        val stats = AgentToolRegistry.snapshotUsageStats()["open_app"]
        assertNotNull(stats)
        assertEquals(2, stats?.calls)
        assertEquals(1, stats?.successes)
        assertEquals(1, stats?.failures)

        assertEquals("UNDERSTANDING", FirestoreDocMapper.normalizeAgentStatus("understanding"))
        assertEquals("VALIDATING", FirestoreDocMapper.normalizeAgentStatus("VALIDATING"))
        assertEquals("RECOVERING", FirestoreDocMapper.normalizeAgentStatus("RECOVERING"))
        assertEquals("PAUSED_BY_USER", FirestoreDocMapper.normalizeAgentStatus("PAUSED_BY_USER"))
        assertEquals("IDLE", FirestoreDocMapper.normalizeAgentStatus("UNKNOWN_BOGUS_STATE"))
    }
}
