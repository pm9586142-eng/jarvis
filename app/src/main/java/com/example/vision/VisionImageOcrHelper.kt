package com.example.vision

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.agent.core.PromptInjectionFence
import com.example.agent.live.SkydivePrivacyGuard
import com.example.agent.observation.OcrActionParser
import com.example.agent.observation.OcrEntity
import com.example.agent.observation.OcrEntityType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/**
 * Processed result from on-device ML Kit OCR in VisionScanner.
 * Images stay on-device; extracted text is sanitized and evaluated against
 * [SkydivePrivacyGuard] before Translate or Ask AI can send anything to cloud AI.
 */
data class VisionOcrResult(
    val safeText: String,
    val lineCount: Int,
    val entities: List<OcrEntity>,
    val isSensitive: Boolean,
    val privacyReason: String?
)

enum class VisionEntityActionType {
    OPEN_URL,
    SEND_EMAIL,
    DIAL_PHONE,
    COPY_ONLY
}

data class VisionEntityAction(
    val type: VisionEntityActionType,
    val uriString: String?
)

object VisionImageOcrHelper {

    private const val CAPTURE_DIR_NAME = "vision_captures"
    private const val MAX_EXTRACTED_CHARS = 4000

    /**
     * Pure Kotlin post-processor for OCR text: sanitizes prompt-injection markers,
     * redacts sensitive secrets, extracts actionable entities, and checks privacy rules.
     */
    fun evaluateAndPrepare(rawText: String): VisionOcrResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return VisionOcrResult(
                safeText = "",
                lineCount = 0,
                entities = emptyList(),
                isSensitive = false,
                privacyReason = null
            )
        }
        val policy = SkydivePrivacyGuard.evaluateScreenshotPolicy(
            packageName = "",
            screenText = trimmed,
            hasPasswordNode = false
        )
        val fenced = PromptInjectionFence.scanAndFence(trimmed)
        val safe = PromptInjectionFence.redactSensitiveSecrets(fenced.sanitizedText)
            .trim()
            .take(MAX_EXTRACTED_CHARS)
        val lines = safe.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        val entities = if (policy.allowed) {
            OcrActionParser.extractEntities(safe)
        } else {
            emptyList()
        }
        return VisionOcrResult(
            safeText = safe,
            lineCount = lines.size,
            entities = entities,
            isSensitive = !policy.allowed,
            privacyReason = policy.reason
        )
    }

    fun buildTranslatePrompt(safeText: String, targetLanguage: String): String {
        val lang = targetLanguage.trim().ifBlank { "English" }
        return "Translate the following scanned image text into clear $lang, preserving key names, numbers, and formatting:\n\n${safeText.take(2400)}"
    }

    fun buildAskAiPrompt(safeText: String): String {
        return "Analyze and explain the following text scanned from an image, highlighting key facts, answers, or next actions:\n\n${safeText.take(2400)}"
    }

    fun resolveEntityAction(entity: OcrEntity): VisionEntityAction {
        val raw = entity.value.trim()
        return when (entity.type) {
            OcrEntityType.URL -> {
                val safe = raw.startsWith("https://", ignoreCase = true) ||
                    raw.startsWith("http://", ignoreCase = true)
                if (safe) VisionEntityAction(VisionEntityActionType.OPEN_URL, raw)
                else VisionEntityAction(VisionEntityActionType.COPY_ONLY, null)
            }
            OcrEntityType.EMAIL -> {
                if (raw.contains("@") && !raw.contains(":")) {
                    VisionEntityAction(VisionEntityActionType.SEND_EMAIL, "mailto:$raw")
                } else {
                    VisionEntityAction(VisionEntityActionType.COPY_ONLY, null)
                }
            }
            OcrEntityType.PHONE -> {
                val digits = raw.filter { it.isDigit() || it == '+' }
                if (digits.length >= 6) {
                    VisionEntityAction(VisionEntityActionType.DIAL_PHONE, "tel:$digits")
                } else {
                    VisionEntityAction(VisionEntityActionType.COPY_ONLY, null)
                }
            }
            OcrEntityType.DATE_TIME -> VisionEntityAction(VisionEntityActionType.COPY_ONLY, null)
        }
    }

    fun createTempCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAPTURE_DIR_NAME).apply { mkdirs() }
        // Keep only the most recent temp captures to avoid cache buildup
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { old ->
            runCatching { old.delete() }
        }
        val file = File(dir, "vision_scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun recognizeFromUri(context: Context, uri: Uri): Result<VisionOcrResult> {
        val image = runCatching { InputImage.fromFilePath(context, uri) }
            .getOrElse { return Result.failure(it) }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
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
                        cont.resume(Result.success(evaluateAndPrepare(lines.joinToString("\n"))))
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
