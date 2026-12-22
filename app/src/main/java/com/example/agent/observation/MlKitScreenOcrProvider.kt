package com.example.agent.observation

import android.graphics.Bitmap
import com.example.agent.core.AgentCapabilityReport
import com.example.agent.core.PromptInjectionFence
import com.example.agent.core.VisionProvider
import com.example.phone.AMAccessibilityService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Consent-gated, on-device ML Kit Text Recognition provider for the AM AI Autonomous Agent.
 * Uses Android AccessibilityService.takeScreenshot() (API 30+) and never transmits screenshots
 * off-device or runs without explicit user consent.
 */
class MlKitScreenOcrProvider(
    private val screenshotCapturer: suspend () -> Result<Bitmap> = { captureViaAccessibility() },
    private val textRecognizer: suspend (Bitmap) -> Result<String> = { recognizeWithMlKit(it) }
) : VisionProvider {

    override val capabilities = AgentCapabilityReport(
        providerName = "ML Kit On-Device OCR",
        supportsReasoning = false,
        supportsVision = true,
        supportsToolCalling = false,
        isLocalOnly = true,
        detail = "On-device Latin OCR via AccessibilityService.takeScreenshot (API 30+) with explicit user consent."
    )

    override suspend fun extractTextFromCurrentScreen(consentGranted: Boolean): Result<String> {
        if (!consentGranted) {
            return Result.failure(
                SecurityException("Visual OCR consent is turned off. Enable it in Agent Settings to scan the screen.")
            )
        }

        val bitmapResult = screenshotCapturer()
        val bitmap = bitmapResult.getOrElse { return Result.failure(it) }

        return try {
            val rawResult = textRecognizer(bitmap)
            val rawText = rawResult.getOrElse { return Result.failure(it) }
            val trimmed = rawText.trim()
            if (trimmed.isBlank()) {
                return Result.success("")
            }
            val scanned = PromptInjectionFence.scanAndFence(trimmed)
            val safe = PromptInjectionFence.redactSensitiveSecrets(scanned.sanitizedText)
            Result.success(safe.take(4000))
        } finally {
            runCatching {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    companion object {
        private suspend fun captureViaAccessibility(): Result<Bitmap> {
            val service = AMAccessibilityService.current()
                ?: return Result.failure(
                    IllegalStateException("AM AI Accessibility Service is not active. Enable it to capture screen OCR.")
                )
            return suspendCancellableCoroutine { cont ->
                service.captureScreenshotBitmap { result ->
                    if (cont.isActive) {
                        cont.resume(result)
                    } else {
                        result.getOrNull()?.let { bmp ->
                            runCatching { if (!bmp.isRecycled) bmp.recycle() }
                        }
                    }
                }
            }
        }

        private suspend fun recognizeWithMlKit(bitmap: Bitmap): Result<String> {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = InputImage.fromBitmap(bitmap, 0)
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation {
                    runCatching { recognizer.close() }
                }
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        runCatching { recognizer.close() }
                        if (cont.isActive) {
                            val lines = visionText.textBlocks
                                .flatMap { it.lines }
                                .map { it.text.trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                            cont.resume(Result.success(lines.joinToString("\n")))
                        }
                    }
                    .addOnFailureListener { exc ->
                        runCatching { recognizer.close() }
                        if (cont.isActive) {
                            cont.resume(Result.failure(exc))
                        }
                    }
            }
        }
    }
}
