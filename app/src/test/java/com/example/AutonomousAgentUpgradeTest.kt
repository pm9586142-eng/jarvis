package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.agent.brain.AMAgentOrchestrator
import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentCapabilityReport
import com.example.agent.core.AgentExecutionOutcome
import com.example.agent.core.AgentMemoryManager
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentSettings
import com.example.agent.core.AgentTaskStatus
import com.example.agent.core.LocalExtractiveReasoningProvider
import com.example.agent.core.RiskClassifier
import com.example.agent.core.StepVerificationStatus
import com.example.agent.core.ToolExecutionProvider
import com.example.agent.core.VisionProvider
import com.example.agent.execution.AndroidActionExecutor
import com.example.agent.observation.RawScreenNode
import com.example.agent.observation.ScreenContext
import com.example.agent.observation.ScreenUnderstandingEngine
import com.example.agent.applications.ApplicationAgent
import com.example.agent.applications.FileAgent
import com.example.agent.applications.InstagramAgent
import com.example.agent.applications.WhatsAppAgent
import com.example.data.db.AgentTaskEntity
import com.example.data.sync.FirestoreAgentTaskDoc
import com.example.data.sync.FirestoreDocMapper
import com.example.agent.planning.TaskVerifier
import com.example.phone.PhoneActionExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomousAgentUpgradeTest {

    @Test
    fun `RiskClassifier elevates destructive tap and long-press labels to HIGH`() {
        val checkoutTap = AgentAction(
            id = "t1",
            type = AgentActionType.TAP_ELEMENT,
            description = "Tap proceed to checkout button",
            targetLabel = "Proceed"
        )
        val deleteLongPress = AgentAction(
            id = "t2",
            type = AgentActionType.LONG_PRESS,
            description = "Long press item to clear all history",
            targetLabel = "Clear all"
        )
        val safeTap = AgentAction(
            id = "t3",
            type = AgentActionType.TAP_ELEMENT,
            description = "Open profile tab",
            targetLabel = "Profile"
        )
        assertEquals(AgentRiskLevel.HIGH, RiskClassifier.classifyAction(checkoutTap))
        assertEquals(AgentRiskLevel.HIGH, RiskClassifier.classifyAction(deleteLongPress))
        assertEquals(AgentRiskLevel.LOW, RiskClassifier.classifyAction(safeTap))
    }

    @Test
    fun `TaskVerifier marks unchanged transition action as unverified and flags OCR fallback`() {
        val before = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.demo",
            appLabel = "Demo",
            rawNodes = listOf(RawScreenNode(text = "Home"))
        )
        val after = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.demo",
            appLabel = "Demo",
            rawNodes = listOf(RawScreenNode(text = "Home"))
        )
        val action = AgentAction(
            id = "a1",
            type = AgentActionType.TAP_ELEMENT,
            description = "Tap search",
            targetLabel = "Search"
        )
        val report = TaskVerifier.verify(
            action = action,
            before = before,
            after = after,
            outcome = AgentExecutionOutcome(ok = true, message = "Tapped", verifiedByObservation = false)
        )
        assertFalse(report.verified)
        assertTrue(report.needsReplan)
        assertEquals("no_screen_transition", report.replanReason)
        assertTrue(report.ocrFallbackRecommended)
    }

    @Test
    fun `TaskVerifier flags permission dialog and visible error for replan`() {
        val permScreen = ScreenUnderstandingEngine.buildContext(
            packageName = "com.android.permissioncontroller",
            appLabel = "Permissions",
            rawNodes = listOf(RawScreenNode(text = "Allow AM AI to access contacts?"))
        )
        val permReport = TaskVerifier.verify(
            action = AgentAction("p1", AgentActionType.TAP_ELEMENT, "Tap Send", targetLabel = "Send"),
            before = null,
            after = permScreen,
            outcome = AgentExecutionOutcome(ok = true, message = "Tapped")
        )
        assertFalse(permReport.verified)
        assertTrue(permReport.needsReplan)
        assertEquals("permission_dialog", permReport.replanReason)

        val errScreen = ScreenUnderstandingEngine.buildContext(
            packageName = "com.example.app",
            appLabel = "App",
            rawNodes = listOf(RawScreenNode(text = "Something went wrong, network error"))
        )
        val errReport = TaskVerifier.verify(
            action = AgentAction("e1", AgentActionType.SEARCH, "Search Kotlin"),
            before = null,
            after = errScreen,
            outcome = AgentExecutionOutcome(ok = true, message = "Searched")
        )
        assertFalse(errReport.verified)
        assertTrue(errReport.needsReplan)
        assertEquals("visible_error", errReport.replanReason)
    }

    @Test
    fun `AndroidActionExecutor does not reuse mismatched lastContactPhone for a different recipient`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val memory = AgentMemoryManager()
        memory.updateContext {
            it.copy(lastContactName = "Amit Sharma", lastContactPhone = "+919999900001")
        }
        val appAgent = ApplicationAgent(app)
        val executor = AndroidActionExecutor(
            context = app,
            phoneActionExecutor = PhoneActionExecutor(app),
            appAgent = appAgent,
            whatsAppAgent = WhatsAppAgent(app, appAgent),
            instagramAgent = InstagramAgent(app, appAgent),
            fileAgent = FileAgent(app),
            memoryManager = memory,
            reasoningProvider = LocalExtractiveReasoningProvider(),
            onRequestFilePicker = {}
        )
        val action = AgentAction(
            id = "m1",
            type = AgentActionType.SEND_MESSAGE,
            description = "Send WhatsApp message to Rahul",
            parameters = mapOf("recipient" to "Rahul", "body" to "Hello Rahul", "app" to "WhatsApp")
        )
        val outcome = executor.execute(action, screenContext = null, confirmed = true)
        assertFalse(outcome.message.contains("9999900001"))
    }

    @Test
    fun `orchestrator marks unverified step honestly and supports retryLastTask`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var calls = 0
        val sameScreen = ScreenUnderstandingEngine.buildContext(
            packageName = "com.demo.app",
            appLabel = "Demo",
            rawNodes = listOf(RawScreenNode(text = "Static Screen"))
        )
        val fakeExecutor = object : ToolExecutionProvider {
            override suspend fun execute(
                action: AgentAction,
                screenContext: ScreenContext?,
                confirmed: Boolean
            ): AgentExecutionOutcome {
                calls += 1
                return AgentExecutionOutcome(ok = true, message = "Dispatched", verifiedByObservation = false)
            }
        }
        val orchestrator = AMAgentOrchestrator(
            context = app,
            phoneActionExecutor = PhoneActionExecutor(app),
            scope = scope,
            agentTaskDao = null,
            preferencesStore = null,
            toolExecutorOverride = fakeExecutor,
            screenSnapshotProvider = { sameScreen }
        )

        orchestrator.submitCommand("Scroll down")
        assertEquals(AgentTaskStatus.UNVERIFIED, orchestrator.taskState.value.status)
        assertTrue(orchestrator.taskState.value.steps.any { it.status == StepVerificationStatus.UNVERIFIED })

        val callsAfterFirst = calls
        assertTrue(callsAfterFirst >= 1)
        orchestrator.retryLastTask()
        assertTrue(calls > callsAfterFirst)
    }

    @Test
    fun `orchestrator invokes consent-gated OCR fallback when screen nodes are sparse`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var ocrCalls = 0
        val fakeVision = object : VisionProvider {
            override val capabilities = AgentCapabilityReport(
                providerName = "Fake OCR",
                supportsReasoning = false,
                supportsVision = true,
                supportsToolCalling = false,
                isLocalOnly = true,
                detail = "Test OCR provider"
            )
            override suspend fun extractTextFromCurrentScreen(consentGranted: Boolean): Result<String> {
                ocrCalls += 1
                return if (consentGranted) {
                    Result.success("Fallback OCR line 1\nFallback OCR line 2")
                } else {
                    Result.failure(SecurityException("Consent off"))
                }
            }
        }
        val sparseScreen = ScreenUnderstandingEngine.buildContext(
            packageName = "com.demo.canvas",
            appLabel = "Canvas",
            rawNodes = listOf(RawScreenNode(text = "OK"))
        )
        val orchestrator = AMAgentOrchestrator(
            context = app,
            phoneActionExecutor = PhoneActionExecutor(app),
            scope = scope,
            agentTaskDao = null,
            visionProvider = fakeVision,
            preferencesStore = null,
            toolExecutorOverride = object : ToolExecutionProvider {
                override suspend fun execute(
                    action: AgentAction,
                    screenContext: ScreenContext?,
                    confirmed: Boolean
                ): AgentExecutionOutcome = AgentExecutionOutcome(
                    ok = true,
                    message = "Observed ${screenContext?.visibleText?.size ?: 0} lines",
                    verifiedByObservation = true
                )
            },
            screenSnapshotProvider = { sparseScreen }
        )
        orchestrator.updateSettings { AgentSettings(visualOcrConsent = true) }
        orchestrator.submitCommand("Read screen")
        assertTrue("Expected OCR fallback to be invoked for sparse screen", ocrCalls >= 1)
    }

    @Test
    fun `FirestoreDocMapper maps cross-platform agentTasks consistently`() {
        val entity = AgentTaskEntity(
            id = "android_task_1",
            rawCommand = "Open YouTube",
            language = "en",
            status = "UNVERIFIED",
            activeApp = "YouTube",
            resultSummary = "Check screen manually",
            stepsJson = """[{"id":"s1","type":"OPEN_APP","desc":"Open YouTube","risk":"LOW","status":"UNVERIFIED","detail":"","note":"","ms":120}]""",
            stepCount = 1,
            startedAt = 1000L,
            finishedAt = 2000L
        )
        val createMap = FirestoreDocMapper.toAgentTaskCreateMap(entity, uid = "user_123", platform = "ANDROID")
        assertEquals("user_123", createMap["userId"])
        assertEquals("ANDROID", createMap["platform"])
        assertEquals("UNVERIFIED", createMap["status"])
        assertEquals("en", createMap["language"])
        assertEquals(1, createMap["stepCount"])
        assertEquals(false, createMap["deleted"])

        val webDoc = FirestoreAgentTaskDoc(
            id = "web_abc",
            userId = "user_123",
            platform = "WEB",
            rawCommand = "Search Wikipedia for Kotlin",
            language = "hinglish",
            status = "SUCCEEDED",
            activeApp = "en.wikipedia.org",
            resultSummary = "Verified URL change",
            stepsJson = "[]",
            stepCount = 1,
            deleted = false,
            clientCreatedAtMillis = 5000L,
            clientUpdatedAtMillis = 7000L
        )
        val mapped = FirestoreDocMapper.toAgentTaskEntity(webDoc)
        assertNotNull(mapped)
        val (webEntity, deleted) = mapped!!
        assertFalse(deleted)
        assertEquals("WEB • en.wikipedia.org", webEntity.activeApp)
        assertEquals("SUCCEEDED", webEntity.status)
        assertEquals("hinglish", webEntity.language)
        assertEquals(7000L, webEntity.finishedAt)
    }
}
