package com.example.agent.core

import com.example.agent.observation.ScreenContext

data class AgentCapabilityReport(
    val providerName: String,
    val supportsReasoning: Boolean,
    val supportsVision: Boolean,
    val supportsToolCalling: Boolean,
    val isLocalOnly: Boolean,
    val detail: String
)

interface ReasoningProvider {
    val capabilities: AgentCapabilityReport
    suspend fun summarize(
        prompt: String,
        untrustedContent: String,
        language: AgentLanguage
    ): Result<String>
}

interface VisionProvider {
    val capabilities: AgentCapabilityReport
    suspend fun extractTextFromCurrentScreen(consentGranted: Boolean): Result<String>
}

interface SpeechRecognitionProvider {
    val isAvailable: Boolean
    fun startListening(language: AgentLanguage, onResult: (String) -> Unit, onError: (String) -> Unit)
    fun stopListening()
}

interface TextToSpeechProvider {
    val isAvailable: Boolean
    fun speak(text: String, language: AgentLanguage)
    fun stop()
}

interface ToolExecutionProvider {
    suspend fun execute(
        action: AgentAction,
        screenContext: ScreenContext?,
        confirmed: Boolean
    ): AgentExecutionOutcome
}

/**
 * Free-first deterministic local reasoning fallback requiring zero paid APIs or network.
 * Always wraps external content in an untrusted data boundary before summarization.
 */
class LocalExtractiveReasoningProvider : ReasoningProvider {
    override val capabilities = AgentCapabilityReport(
        providerName = "AM Local Extractive Engine",
        supportsReasoning = true,
        supportsVision = false,
        supportsToolCalling = true,
        isLocalOnly = true,
        detail = "On-device deterministic summarization and planning with zero paid API dependency."
    )

    override suspend fun summarize(
        prompt: String,
        untrustedContent: String,
        language: AgentLanguage
    ): Result<String> {
        val fenced = PromptInjectionFence.sanitizeUntrustedText(untrustedContent)
        if (fenced.isBlank()) {
            return Result.success(
                when (language) {
                    AgentLanguage.HINDI -> "कोई पठनीय जानकारी उपलब्ध नहीं है।"
                    AgentLanguage.HINGLISH -> "Koi readable information visible nahi hai."
                    AgentLanguage.ENGLISH -> "No readable information is currently available."
                }
            )
        }
        val lines = fenced.lineSequence()
            .map { it.trim() }
            .filter { it.length >= 4 }
            .distinct()
            .take(8)
            .toList()

        val summary = if (lines.isEmpty()) {
            fenced.take(300)
        } else {
            lines.joinToString("\n• ", prefix = "• ")
        }

        val header = when (language) {
            AgentLanguage.HINDI -> "उपलब्ध जानकारी का सारांश (स्थानीय):"
            AgentLanguage.HINGLISH -> "Visible info summary (local):"
            AgentLanguage.ENGLISH -> "Summary (local, untrusted external text filtered):"
        }
        return Result.success("$header\n$summary")
    }
}

/**
 * Consent-gated vision/OCR provider placeholder that honestly reports when OCR
 * is not consented or no local OCR binary is attached—never fakes screenshot results.
 */
class ConsentGatedVisionProvider : VisionProvider {
    override val capabilities = AgentCapabilityReport(
        providerName = "Local Accessibility-First Vision",
        supportsReasoning = false,
        supportsVision = false,
        supportsToolCalling = false,
        isLocalOnly = true,
        detail = "Prefers AccessibilityNodeInfo. Screenshot OCR requires explicit consent and an attached local OCR engine."
    )

    override suspend fun extractTextFromCurrentScreen(consentGranted: Boolean): Result<String> {
        return if (!consentGranted) {
            Result.failure(
                SecurityException("Visual screen capture consent is turned off in Agent Settings.")
            )
        } else {
            Result.failure(
                UnsupportedOperationException(
                    "Local OCR model is not attached on this build. Using Android Accessibility tree text instead."
                )
            )
        }
    }
}
