package com.example

import com.example.agent.core.AgentAction
import com.example.agent.core.AgentActionType
import com.example.agent.core.AgentRiskLevel
import com.example.agent.core.AgentToolRegistry
import com.example.agent.core.ExternalMcpToolDescriptor
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.RecipientCheckStatus
import com.example.agent.core.RecipientSafetyGuard
import com.example.agent.core.RiskClassifier
import com.example.agent.live.SkydivePrivacyGuard
import com.example.agent.observation.LiveFrameStreamer
import com.example.agent.planning.AgentRecoveryManager
import com.example.openjarvis.OpenJarvisRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentSafetyHardeningTest {

    @After
    fun tearDown() {
        LiveFrameStreamer.resetForTest()
        AgentToolRegistry.clearExternalMcpTools()
    }

    @Test
    fun `LiveFrameStreamer shares SkydivePrivacyGuard rules across banking messaging auth and content`() {
        LiveFrameStreamer.updateActivePackageSensitivity("com.whatsapp")
        assertTrue(LiveFrameStreamer.isPausedSensitive())
        assertFalse(LiveFrameStreamer.shouldCaptureNow(1000L))
        LiveFrameStreamer.recordSensitiveFrameSkipped()
        assertEquals(2L, LiveFrameStreamer.metrics.value.framesSkippedSensitive)

        LiveFrameStreamer.updateActivePackageSensitivity("com.google.android.gm")
        assertTrue(LiveFrameStreamer.isPausedSensitive())

        LiveFrameStreamer.updateActivePackageSensitivity("com.x8bit.bitwarden")
        assertTrue(LiveFrameStreamer.isPausedSensitive())

        LiveFrameStreamer.updateActivePackageSensitivity("com.android.chrome", visibleText = "Enter your OTP to proceed")
        assertTrue(LiveFrameStreamer.isPausedSensitive())

        LiveFrameStreamer.updateActivePackageSensitivity("com.android.settings", visibleText = "Display brightness")
        assertFalse(LiveFrameStreamer.isPausedSensitive())
        assertTrue(SkydivePrivacyGuard.isSensitivePackage("com.phonepe.app"))
        assertFalse(SkydivePrivacyGuard.isSensitivePackage("com.android.deskclock"))
    }

    @Test
    fun `PromptInjectionFence redacts financial and identity PII`() {
        val sample = buildString {
            appendLine("Card: 4111 2222 3333 4444 CVV 842")
            appendLine("UPI PIN 123456")
            appendLine("IFSC: HDFC0001234 PAN: ABCDE1234F")
            appendLine("Aadhaar 1234 5678 9012")
            appendLine("Account No: 12345678901234")
            appendLine("OTP is 654321")
        }
        val redacted = PromptInjectionFence.redactSensitiveSecrets(sample)
        assertFalse("Card should be redacted: $redacted", redacted.contains("4111 2222 3333 4444"))
        assertFalse("CVV should be redacted: $redacted", redacted.contains("842"))
        assertFalse("UPI PIN should be redacted: $redacted", redacted.contains("123456"))
        assertFalse("IFSC should be redacted: $redacted", redacted.contains("HDFC0001234"))
        assertFalse("PAN should be redacted: $redacted", redacted.contains("ABCDE1234F"))
        assertFalse("Aadhaar should be redacted: $redacted", redacted.contains("1234 5678 9012"))
        assertFalse("Account number should be redacted: $redacted", redacted.contains("12345678901234"))
        assertFalse("OTP should be redacted: $redacted", redacted.contains("654321"))
        assertTrue(redacted.contains("[REDACTED_CARD]"))
        assertTrue(redacted.contains("[REDACTED_CVV]"))
        assertTrue(redacted.contains("[REDACTED_IFSC]"))
        assertTrue(redacted.contains("[REDACTED_PAN]"))
        assertTrue(redacted.contains("[REDACTED_AADHAAR]"))
        assertTrue(redacted.contains("[REDACTED_ACCOUNT]"))
        assertTrue(redacted.contains("[REDACTED_OTP]"))
    }

    @Test
    fun `RiskClassifier marks uninstall share forward reset security and Hindi send as HIGH`() {
        val highRiskLabels = listOf(
            "Uninstall app",
            "Share document",
            "Forward message",
            "Factory reset",
            "Security settings",
            "Fingerprint lock",
            "Accessibility service",
            "संदेश भेजें"
        )
        highRiskLabels.forEach { label ->
            val action = AgentAction(
                id = "t_$label",
                type = AgentActionType.TAP_ELEMENT,
                description = label,
                targetLabel = label
            )
            assertEquals(
                "Expected HIGH risk for '$label'",
                AgentRiskLevel.HIGH,
                RiskClassifier.classifyAction(action)
            )
        }
    }

    @Test
    fun `RecipientSafetyGuard detects match mismatch unverified and non applicable actions`() {
        val exact = RecipientSafetyGuard.verifyRecipientMatch(
            expectedRecipient = "Rahul Sharma",
            visibleHeaderCandidates = listOf("Rahul Sharma"),
            actionType = AgentActionType.SEND_MESSAGE
        )
        assertEquals(RecipientCheckStatus.MATCHED, exact.status)
        assertFalse(exact.requiresManualConfirmation)

        val phone = RecipientSafetyGuard.verifyRecipientMatch(
            expectedRecipient = "+91 98765-43210",
            visibleHeaderCandidates = listOf("9876543210"),
            actionType = AgentActionType.PLACE_CALL
        )
        assertEquals(RecipientCheckStatus.MATCHED, phone.status)

        val mismatch = RecipientSafetyGuard.verifyRecipientMatch(
            expectedRecipient = "Rahul Sharma",
            visibleHeaderCandidates = listOf("Rohit Verma"),
            actionType = AgentActionType.SEND_MESSAGE
        )
        assertEquals(RecipientCheckStatus.MISMATCH, mismatch.status)
        assertTrue(mismatch.requiresManualConfirmation)
        assertNotNull(mismatch.reason)

        val unverified = RecipientSafetyGuard.verifyRecipientMatch(
            expectedRecipient = "Rahul Sharma",
            visibleHeaderCandidates = emptyList(),
            actionType = AgentActionType.SHARE_FILE
        )
        assertEquals(RecipientCheckStatus.UNVERIFIED, unverified.status)
        assertTrue(unverified.requiresManualConfirmation)

        val notApplicable = RecipientSafetyGuard.verifyRecipientMatch(
            expectedRecipient = "Rahul Sharma",
            visibleHeaderCandidates = listOf("Settings"),
            actionType = AgentActionType.OPEN_APP
        )
        assertEquals(RecipientCheckStatus.NOT_APPLICABLE, notApplicable.status)
        assertFalse(notApplicable.requiresManualConfirmation)
    }

    @Test
    fun `AgentRecoveryManager blocks duplicate non idempotent sends after first attempt`() {
        val recovery = AgentRecoveryManager(maxSteps = 10, maxRetriesPerStep = 2)
        val sendAction = AgentAction(
            id = "s1",
            type = AgentActionType.SEND_MESSAGE,
            description = "Send message",
            targetLabel = "Rahul",
            parameters = mapOf("recipient" to "Rahul", "body" to "Hello")
        )
        assertNull(recovery.checkBudget(sendAction))
        assertNotNull(recovery.checkBudget(sendAction))

        val tapAction = AgentAction(
            id = "t1",
            type = AgentActionType.TAP_ELEMENT,
            description = "Tap Next",
            targetLabel = "Next"
        )
        assertNull(recovery.checkBudget(tapAction))
        assertNull(recovery.checkBudget(tapAction))
        assertNotNull(recovery.checkBudget(tapAction))
    }

    @Test
    fun `AgentToolRegistry keeps core specs intact and forces confirmation on external MCP tools`() {
        val coreCount = AgentToolRegistry.specs.size
        assertEquals(20, coreCount)

        AgentToolRegistry.registerExternalMcpTools(
            serverId = "github",
            tools = listOf(
                ExternalMcpToolDescriptor(
                    serverId = "github",
                    name = "create_issue",
                    description = "Create a GitHub issue",
                    requiresConfirmation = false // must be overridden to true
                )
            )
        )
        val registered = AgentToolRegistry.listExternalMcpTools()
        assertEquals(1, registered.size)
        assertTrue(registered.first().requiresConfirmation)
        assertEquals("mcp:github:create_issue", registered.first().qualifiedName)
        assertTrue(AgentToolRegistry.schemaPromptSummary().contains("mcp:github:create_issue"))
        assertEquals(coreCount, AgentToolRegistry.specs.size)
    }

    @Test
    fun `OpenJarvisRepository parses MCP server and confirmation required 409 invoke response`() {
        val serverJson = JSONObject()
            .put("id", "docs_mcp")
            .put("name", "Docs MCP")
            .put("url", "https://mcp.example.com/rpc")
            .put("transport", "http")
            .put("enabled", true)
            .put("status", "connected")
            .put("requireConfirmation", true)
            .put("allowedTools", JSONArray().put("search_docs"))
            .put(
                "discoveredTools",
                JSONArray().put(
                    JSONObject().put("name", "search_docs").put("description", "Search documentation")
                )
            )
        val server = OpenJarvisRepository.parseMcpServer(serverJson)
        assertEquals("docs_mcp", server.id)
        assertTrue(server.requireConfirmation)
        assertEquals(listOf("search_docs"), server.allowedTools)
        assertEquals(1, server.discoveredTools.size)

        val confirmJson = JSONObject()
            .put("ok", false)
            .put("requiresConfirmation", true)
            .put("code", "CONFIRMATION_REQUIRED")
            .put("error", "Explicit confirmation required")
        val confirmOutcome = OpenJarvisRepository.parseMcpInvokeResult(409, confirmJson)
        assertFalse(confirmOutcome.ok)
        assertTrue(confirmOutcome.requiresConfirmation)
        assertEquals("CONFIRMATION_REQUIRED", confirmOutcome.code)

        val okJson = JSONObject()
            .put("ok", true)
            .put("result", JSONObject().put("content", "found"))
        val okOutcome = OpenJarvisRepository.parseMcpInvokeResult(200, okJson)
        assertTrue(okOutcome.ok)
        assertFalse(okOutcome.requiresConfirmation)
        assertTrue(okOutcome.resultJson?.contains("found") == true)
    }
}
