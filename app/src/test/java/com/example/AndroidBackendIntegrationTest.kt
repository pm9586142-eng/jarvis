package com.example

import com.example.agents.JarvisAgent
import com.example.agents.JarvisLanguage
import com.example.ai.AiRepository
import com.example.ai.FreeMultiProviderRouter
import com.example.data.db.ConversationEntity
import com.example.system.SystemTelemetry
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidBackendIntegrationTest {

    @Test
    fun buildConfig_pointsToProductionVercelAndExposesZeroApiKeys() {
        assertEquals("https://jarvis-gray-three-59.vercel.app", BuildConfig.BACKEND_URL)
        assertFalse(
            "GROQ_API_KEY must NOT be bundled in Android APK",
            FreeMultiProviderRouter.isConfiguredKey(BuildConfig.GROQ_API_KEY)
        )
        assertFalse(
            "OPENROUTER_API_KEY must NOT be bundled in Android APK",
            FreeMultiProviderRouter.isConfiguredKey(BuildConfig.OPENROUTER_API_KEY)
        )
    }

    @Test
    fun backendProxy_healthChatSummarizeAndBriefingSucceedViaLocalHttpFixture(): Unit = runBlocking {
        val capturedSessionToken = AtomicReference<String?>(null)
        val server = startLocalBackendFixtureServer { capturedSessionToken.set(it) }
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val repo = AiRepository(
                backendUrlOverride = baseUrl,
                authTokenProvider = { "test-am-ai-session" }
            )
            assertTrue(repo.usesBackendProxy)
            assertEquals(baseUrl, repo.backendUrl)

            val healthy = repo.syncBackendHealth()
            assertTrue("Backend /api/health must respond 200 OK", healthy)

            val telemetry = SystemTelemetry(
                batteryLevel = 88,
                isCharging = true,
                batteryHealth = "OPTIMAL",
                ramUsedMb = 2048,
                ramTotalMb = 6144,
                ramPercent = 33,
                storageUsedGb = 40.0,
                storageTotalGb = 64.0,
                storagePercent = 62,
                networkType = "WIFI",
                isConnected = true,
                uptimeMinutes = 42L
            )

            val chunks = repo.generateStreamingResponse(
                prompt = "Reply concisely with only: AM BACKEND ONLINE",
                agent = JarvisAgent.JARVIS_PRIME,
                language = JarvisLanguage.ENGLISH,
                telemetry = telemetry,
                memories = emptyList(),
                history = emptyList(),
                enableWebSearch = false
            ).toList()

            val finalReply = chunks.lastOrNull().orEmpty().trim()
            assertTrue("Expected non-empty AI chat response from backend", finalReply.isNotEmpty())
            assertEquals("test-am-ai-session", capturedSessionToken.get())
            assertFalse(
                "Chat response returned error payload instead of AI output: $finalReply",
                AiRepository.isErrorConversation(ConversationEntity(sessionId = "s", role = "jarvis", text = finalReply))
            )
            assertTrue(
                "Expected active free provider metadata to be recorded",
                repo.multiProviderStatus.value.activeProviderLabel.isNotBlank()
            )

            val history = listOf(
                ConversationEntity(sessionId = "s", role = "user", text = "Remind me about our free-tier architecture."),
                ConversationEntity(sessionId = "s", role = "jarvis", text = "We route across Gemini Free, Groq Free, and OpenRouter zero-cost models.")
            )
            val summaryResult = repo.summarizeConversation(history, JarvisLanguage.ENGLISH)
            assertTrue(
                "Expected summarizeConversation to succeed against backend fixture: ${summaryResult.exceptionOrNull()?.message}",
                summaryResult.isSuccess
            )
            assertTrue(summaryResult.getOrNull().orEmpty().isNotBlank())

            val (briefingLine, briefingSource) = repo.generateDailyBriefingLine(
                tasksSummary = "1 pending: Verify AM production APK",
                weatherSummary = "Clear, 22C",
                batterySummary = "Battery 88% (Charging)",
                language = JarvisLanguage.ENGLISH
            )
            assertTrue(briefingLine.isNotBlank())
            assertTrue("Expected live-equivalent AI briefing source, got $briefingSource", briefingSource != "fallback")
        } finally {
            server.stop(0)
        }
    }

    private fun startLocalBackendFixtureServer(onSessionToken: (String?) -> Unit = {}): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/health") { exchange ->
            val json = JSONObject().apply {
                put("status", "ok")
                put("geminiConfigured", true)
                put("groqConfigured", true)
                put("openrouterConfigured", false)
                put("activeProvider", "gemini")
                put("activeModel", "gemini-3.8-flash")
            }.toString()
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/api/chat/stream") { exchange ->
            onSessionToken(exchange.requestHeaders.getFirst("X-AM-Auth-Token"))
            exchange.requestBody.use { it.readBytes() }
            val ssePayload = buildString {
                append(
                    "data: ${
                        JSONObject().put(
                            "meta",
                            JSONObject().apply {
                                put("intent", "CHAT")
                                put("language", "ENGLISH")
                                put("provider", "gemini")
                                put("providerLabel", "Gemini Free")
                                put("model", "gemini-3.8-flash")
                            }
                        )
                    }\n\n"
                )
                append("data: ${JSONObject().put("text", "AM BACKEND ONLINE")}\n\n")
                append("data: [DONE]\n\n")
            }
            val bytes = ssePayload.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/api/chat/summarize") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            val json = JSONObject().put(
                "summary",
                "Core topic: Free-tier multi-provider architecture routing across Gemini, Groq, and OpenRouter."
            ).toString()
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/api/briefing") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            val json = JSONObject().apply {
                put("line", "All systems calibrated and ready for your AM production APK verification.")
                put("source", "gemini")
            }.toString()
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return server
    }
}
