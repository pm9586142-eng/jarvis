package com.example.features

import android.content.Context
import android.util.Base64
import com.example.BuildConfig
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class VideoAspectRatio(
    val wireValue: String,
    val label: String,
    val ratioFloat: Float
) {
    LANDSCAPE("16:9", "16:9 Landscape", 16f / 9f),
    PORTRAIT("9:16", "9:16 Portrait", 9f / 16f);

    companion object {
        fun fromWireOrNull(raw: String?): VideoAspectRatio? {
            return when (VideoGenerationRepository.normalizeAspectRatio(raw)) {
                "16:9" -> LANDSCAPE
                "9:16" -> PORTRAIT
                else -> null
            }
        }
    }
}

data class GeneratedVideoClip(
    val id: String = UUID.randomUUID().toString(),
    val interactionId: String = "",
    val title: String,
    val prompt: String,
    val aspectRatio: VideoAspectRatio,
    val durationLabel: String = "5s",
    val model: String = VideoGenerationRepository.OMNI_VIDEO_MODEL,
    val mimeType: String = "video/mp4",
    val localFilePath: String = "",
    val notes: String = "",
    val sourceLabel: String = "Gemini Interactions API",
    val previousInteractionId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class ParsedVideoInteraction(
    val interactionId: String,
    val status: String,
    val isPending: Boolean,
    val isFailed: Boolean,
    val errorMessage: String?,
    val videoBase64: String,
    val videoUri: String,
    val mimeType: String,
    val textNotes: String
)

class VideoGenerationRepository(
    private val context: Context,
    private val backendUrlProvider: () -> String,
    private val geminiApiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY.trim() },
    private val accessTokenProvider: () -> String = { BuildConfig.APP_ACCESS_TOKEN.trim() }
) {
    private val http = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun generateVideo(
        prompt: String,
        aspectRatio: VideoAspectRatio,
        duration: String = "5s",
        previousInteractionId: String? = null,
        onStatusUpdate: ((String) -> Unit)? = null
    ): Result<GeneratedVideoClip> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a descriptive video prompt before generating.")
            )
        }

        val normalizedRatio = VideoAspectRatio.fromWireOrNull(aspectRatio.wireValue)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Only 16:9 (landscape) and 9:16 (portrait) aspect ratios are supported.")
            )
        val normalizedDuration = normalizeDuration(duration)

        val base = backendUrlProvider().trim().trimEnd('/')
        var backendResult: Result<GeneratedVideoClip>? = null
        var shouldFallbackDirect = true

        if (base.isNotBlank()) {
            val attempt = tryGenerateViaBackend(
                backendBaseUrl = base,
                prompt = cleanPrompt,
                aspectRatio = normalizedRatio,
                duration = normalizedDuration,
                previousInteractionId = previousInteractionId,
                onStatusUpdate = onStatusUpdate
            )
            when (attempt) {
                is BackendAttempt.Success -> return@withContext Result.success(attempt.clip)
                is BackendAttempt.TerminalError -> {
                    backendResult = Result.failure(attempt.error)
                    shouldFallbackDirect = false
                }
                is BackendAttempt.FallbackAllowed -> {
                    backendResult = Result.failure(attempt.error)
                    shouldFallbackDirect = true
                }
            }
        }

        val apiKey = geminiApiKeyProvider().trim()
        val hasDirectKey = isConfiguredKey(apiKey)
        if (!hasDirectKey) {
            return@withContext backendResult ?: Result.failure(
                IllegalStateException(
                    "GEMINI_API_KEY is missing. Add GEMINI_API_KEY in AI Studio Secrets or connect a configured backend to generate videos with $OMNI_VIDEO_MODEL."
                )
            )
        }

        if (!shouldFallbackDirect && backendResult != null) {
            return@withContext backendResult
        }

        generateViaDirectInteractionsApi(
            apiKey = apiKey,
            prompt = cleanPrompt,
            aspectRatio = normalizedRatio,
            duration = normalizedDuration,
            previousInteractionId = previousInteractionId,
            onStatusUpdate = onStatusUpdate
        )
    }

    fun deleteClipFile(clip: GeneratedVideoClip) {
        if (clip.localFilePath.isNotBlank()) {
            runCatching { File(clip.localFilePath).delete() }
        }
    }

    private sealed class BackendAttempt {
        data class Success(val clip: GeneratedVideoClip) : BackendAttempt()
        data class TerminalError(val error: Throwable) : BackendAttempt()
        data class FallbackAllowed(val error: Throwable) : BackendAttempt()
    }

    private suspend fun tryGenerateViaBackend(
        backendBaseUrl: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        duration: String,
        previousInteractionId: String?,
        onStatusUpdate: ((String) -> Unit)?
    ): BackendAttempt {
        return try {
            onStatusUpdate?.invoke("Sending prompt to $OMNI_VIDEO_MODEL via backend...")
            val payload = JSONObject().apply {
                put("prompt", prompt)
                put("aspectRatio", aspectRatio.wireValue)
                put("duration", duration)
                put("resolution", "720p")
                if (!previousInteractionId.isNullOrBlank()) {
                    put("previousInteractionId", previousInteractionId.trim())
                }
            }
            val req = Request.Builder()
                .url("$backendBaseUrl/api/video/generate")
                .addHeader("Accept", "application/json")
                .applyAuth()
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
                val code = resp.code

                if (code == 404 || code >= 502) {
                    return BackendAttempt.FallbackAllowed(
                        IllegalStateException(obj.optString("error").ifBlank { "Backend video endpoint unavailable ($code)." })
                    )
                }

                if (code == 424 || obj.optString("code") == "MISSING_API_KEY") {
                    return BackendAttempt.FallbackAllowed(
                        IllegalStateException(obj.optString("error").ifBlank { "Backend GEMINI_API_KEY not configured." })
                    )
                }

                if (code == 202 || obj.optBoolean("pending", false)) {
                    val interactionId = obj.optString("interactionId").trim()
                    if (interactionId.isBlank()) {
                        return BackendAttempt.FallbackAllowed(
                            IllegalStateException("Backend returned pending status without an interaction ID.")
                        )
                    }
                    return pollBackendInteraction(
                        backendBaseUrl = backendBaseUrl,
                        interactionId = interactionId,
                        prompt = prompt,
                        aspectRatio = aspectRatio,
                        duration = duration,
                        previousInteractionId = previousInteractionId,
                        onStatusUpdate = onStatusUpdate
                    )
                }

                if (!resp.isSuccessful) {
                    val msg = obj.optString("error").ifBlank { "Video generation failed (HTTP $code)." }
                    return BackendAttempt.TerminalError(IllegalStateException(msg))
                }

                val clip = buildClipFromBackendPayload(
                    obj = obj,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    duration = duration,
                    previousInteractionId = previousInteractionId
                )
                BackendAttempt.Success(clip)
            }
        } catch (e: Exception) {
            BackendAttempt.FallbackAllowed(e)
        }
    }

    private suspend fun pollBackendInteraction(
        backendBaseUrl: String,
        interactionId: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        duration: String,
        previousInteractionId: String?,
        onStatusUpdate: ((String) -> Unit)?
    ): BackendAttempt {
        val maxPolls = 45
        for (attempt in 1..maxPolls) {
            delay(2500L)
            onStatusUpdate?.invoke("Rendering video (${aspectRatio.wireValue})... poll $attempt/$maxPolls")
            val pollReq = Request.Builder()
                .url("$backendBaseUrl/api/video/interactions/$interactionId")
                .addHeader("Accept", "application/json")
                .applyAuth()
                .get()
                .build()
            http.newCall(pollReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
                if (resp.code == 202 || obj.optBoolean("pending", false)) {
                    return@use
                }
                if (!resp.isSuccessful) {
                    val msg = obj.optString("error").ifBlank { "Video polling failed (HTTP ${resp.code})." }
                    return BackendAttempt.TerminalError(IllegalStateException(msg))
                }
                val clip = buildClipFromBackendPayload(
                    obj = obj,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    duration = duration,
                    previousInteractionId = previousInteractionId
                )
                return BackendAttempt.Success(clip)
            }
        }
        return BackendAttempt.TerminalError(
            IllegalStateException("Video rendering timed out after polling interaction $interactionId.")
        )
    }

    private fun buildClipFromBackendPayload(
        obj: JSONObject,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        duration: String,
        previousInteractionId: String?
    ): GeneratedVideoClip {
        val videoB64 = obj.optString("videoBase64").trim()
        if (videoB64.isBlank()) {
            throw IllegalStateException("Server completed without returning video bytes.")
        }
        val mime = obj.optString("mimeType", "video/mp4").ifBlank { "video/mp4" }
        val interactionId = obj.optString("interactionId").trim()
        val notes = obj.optString("notes").trim()
        val clipId = UUID.randomUUID().toString()
        val bytes = Base64.decode(videoB64, Base64.DEFAULT)
        val savedFile = writeVideoFile(clipId, bytes, mime)

        return GeneratedVideoClip(
            id = clipId,
            interactionId = interactionId,
            title = prompt.take(48) + if (prompt.length > 48) "..." else "",
            prompt = prompt,
            aspectRatio = aspectRatio,
            durationLabel = obj.optString("duration", duration).ifBlank { duration },
            model = obj.optString("model", OMNI_VIDEO_MODEL).ifBlank { OMNI_VIDEO_MODEL },
            mimeType = mime,
            localFilePath = savedFile.absolutePath,
            notes = notes,
            sourceLabel = "Gemini Interactions API",
            previousInteractionId = previousInteractionId
        )
    }

    private suspend fun generateViaDirectInteractionsApi(
        apiKey: String,
        prompt: String,
        aspectRatio: VideoAspectRatio,
        duration: String,
        previousInteractionId: String?,
        onStatusUpdate: ((String) -> Unit)?
    ): Result<GeneratedVideoClip> {
        return runCatching {
            onStatusUpdate?.invoke("Creating $OMNI_VIDEO_MODEL interaction (${aspectRatio.wireValue})...")
            val bodyJson = buildInteractionRequestJson(
                prompt = prompt,
                aspectRatio = aspectRatio.wireValue,
                duration = duration,
                previousInteractionId = previousInteractionId
            )

            val createReq = Request.Builder()
                .url(INTERACTIONS_BASE_URL)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .addHeader("x-goog-api-key", apiKey)
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            var parsed: ParsedVideoInteraction
            http.newCall(createReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(extractDirectApiError(resp.code, raw))
                }
                parsed = parseInteractionPayload(JSONObject(raw))
            }

            if (parsed.isFailed) {
                throw IllegalStateException(parsed.errorMessage ?: "Video generation failed.")
            }

            var pollCount = 0
            while (parsed.isPending && parsed.interactionId.isNotBlank() && pollCount < 45) {
                pollCount++
                delay(2500L)
                onStatusUpdate?.invoke("Synthesizing video (${aspectRatio.wireValue})... step $pollCount")
                val pollReq = Request.Builder()
                    .url("$INTERACTIONS_BASE_URL/${parsed.interactionId}")
                    .addHeader("Accept", "application/json")
                    .addHeader("x-goog-api-key", apiKey)
                    .get()
                    .build()

                http.newCall(pollReq).execute().use { pollResp ->
                    val raw = pollResp.body?.string().orEmpty()
                    if (!pollResp.isSuccessful) {
                        throw IllegalStateException(extractDirectApiError(pollResp.code, raw))
                    }
                    parsed = parseInteractionPayload(JSONObject(raw))
                }

                if (parsed.isFailed) {
                    throw IllegalStateException(parsed.errorMessage ?: "Video generation failed during rendering.")
                }
            }

            if (parsed.isPending) {
                throw IllegalStateException("Video generation is still processing (ID: ${parsed.interactionId}). Please try again shortly.")
            }

            val (videoBytes, resolvedMime) = resolveVideoBytes(parsed, apiKey, onStatusUpdate)
            val clipId = UUID.randomUUID().toString()
            val savedFile = writeVideoFile(clipId, videoBytes, resolvedMime)

            GeneratedVideoClip(
                id = clipId,
                interactionId = parsed.interactionId,
                title = prompt.take(48) + if (prompt.length > 48) "..." else "",
                prompt = prompt,
                aspectRatio = aspectRatio,
                durationLabel = duration,
                model = OMNI_VIDEO_MODEL,
                mimeType = resolvedMime,
                localFilePath = savedFile.absolutePath,
                notes = parsed.textNotes,
                sourceLabel = "Gemini Interactions API",
                previousInteractionId = previousInteractionId
            )
        }
    }

    private fun resolveVideoBytes(
        parsed: ParsedVideoInteraction,
        apiKey: String,
        onStatusUpdate: ((String) -> Unit)?
    ): Pair<ByteArray, String> {
        if (parsed.videoBase64.isNotBlank()) {
            val bytes = Base64.decode(parsed.videoBase64, Base64.DEFAULT)
            return bytes to parsed.mimeType.ifBlank { "video/mp4" }
        }
        if (parsed.videoUri.isNotBlank()) {
            onStatusUpdate?.invoke("Downloading rendered MP4 stream...")
            val uri = parsed.videoUri.toHttpUrlOrNull()
                ?: throw IllegalStateException("Invalid remote video URI returned by Gemini Interactions API.")
            val reqBuilder = Request.Builder().url(uri).get()
            if (uri.host.endsWith("googleapis.com", ignoreCase = true)) {
                reqBuilder.addHeader("x-goog-api-key", apiKey)
            }
            http.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Failed to download generated video (HTTP ${resp.code}).")
                }
                val bytes = resp.body?.bytes()
                    ?: throw IllegalStateException("Empty video download body.")
                val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()
                val mime = if (!contentType.isNullOrBlank() && contentType.startsWith("video/")) {
                    contentType
                } else {
                    parsed.mimeType.ifBlank { "video/mp4" }
                }
                return bytes to mime
            }
        }
        throw IllegalStateException("Gemini Interactions API completed without returning video data or URI.")
    }

    private fun writeVideoFile(clipId: String, bytes: ByteArray, mimeType: String): File {
        val dir = File(context.filesDir, "generated_videos").apply { mkdirs() }
        val ext = when {
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("quicktime", ignoreCase = true) -> "mov"
            else -> "mp4"
        }
        val outFile = File(dir, "omni_${clipId}.$ext")
        outFile.writeBytes(bytes)
        return outFile
    }

    private fun extractDirectApiError(statusCode: Int, rawBody: String): String {
        val parsedMsg = runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")
                ?.ifBlank { obj.optString("message") }
                ?: obj.optString("message")
        }.getOrNull().orEmpty().trim()

        return if (parsedMsg.isNotBlank()) {
            "Gemini Interactions API error ($statusCode): $parsedMsg"
        } else {
            "Gemini Interactions API error (HTTP $statusCode)."
        }
    }

    private fun Request.Builder.applyAuth(): Request.Builder {
        val token = accessTokenProvider().trim()
        if (token.isNotBlank() && !token.equals("UNSET", ignoreCase = true)) {
            addHeader("Authorization", "Bearer $token")
        }
        return this
    }

    companion object {
        const val OMNI_VIDEO_MODEL = "gemini-omni-1.2-flash"
        const val INTERACTIONS_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
        val ALLOWED_ASPECT_RATIOS = setOf("16:9", "9:16")
        val ALLOWED_DURATIONS = listOf("5s", "8s", "10s")

        fun normalizeAspectRatio(raw: String?): String? {
            return when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "16:9", "landscape", "widescreen", "horizontal" -> "16:9"
                "9:16", "portrait", "vertical", "reels", "shorts" -> "9:16"
                else -> null
            }
        }

        fun normalizeDuration(raw: String?): String {
            return when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "8s", "8" -> "8s"
                "10s", "10" -> "10s"
                else -> "5s"
            }
        }

        fun buildInteractionRequestJson(
            prompt: String,
            aspectRatio: String,
            duration: String = "5s",
            previousInteractionId: String? = null
        ): JSONObject {
            val ratio = normalizeAspectRatio(aspectRatio)
                ?: throw IllegalArgumentException("Unsupported aspect ratio '$aspectRatio'. Must be 16:9 or 9:16.")
            val cleanPrompt = prompt.trim()
            if (cleanPrompt.isBlank()) {
                throw IllegalArgumentException("Video prompt must not be blank.")
            }
            return JSONObject().apply {
                put("model", OMNI_VIDEO_MODEL)
                put("input", cleanPrompt)
                put("response_format", JSONObject().apply {
                    put("type", "video")
                    put("aspect_ratio", ratio)
                    put("duration", normalizeDuration(duration))
                    put("resolution", "720p")
                })
                if (!previousInteractionId.isNullOrBlank()) {
                    put("previous_interaction_id", previousInteractionId.trim())
                }
            }
        }

        fun parseInteractionPayload(root: JSONObject): ParsedVideoInteraction {
            val id = root.optString("id").trim()
            val status = root.optString("status", "completed").trim().lowercase(Locale.ROOT)
            val isPending = status in setOf(
                "in_progress",
                "pending",
                "processing",
                "queued",
                "running",
                "requires_continuation"
            )
            val isFailed = status in setOf("failed", "cancelled", "error", "budget_exceeded")

            val errObj = root.optJSONObject("error")
            val errorsArr = root.optJSONArray("errors")
            val firstArrayErr = buildString {
                if (errorsArr != null) {
                    for (i in 0 until errorsArr.length()) {
                        val msg = errorsArr.optJSONObject(i)?.optString("message")?.trim().orEmpty()
                        if (msg.isNotBlank()) {
                            append(msg)
                            break
                        }
                    }
                }
            }
            val errorMsg = errObj?.optString("message")?.trim()?.takeIf { it.isNotBlank() }
                ?: root.optString("error").trim().takeIf { it.isNotBlank() && !it.startsWith("{") }
                ?: firstArrayErr.takeIf { it.isNotBlank() }

            var videoBase64 = ""
            var videoUri = ""
            var mimeType = "video/mp4"
            val notes = mutableListOf<String>()

            fun collectBlock(block: JSONObject?) {
                if (block == null) return
                when (block.optString("type").trim().lowercase(Locale.ROOT)) {
                    "video" -> {
                        val bMime = block.optString("mime_type").ifBlank { block.optString("mimeType") }.trim()
                        if (bMime.isNotBlank()) mimeType = bMime
                        val bData = block.optString("data").trim()
                        val bUri = block.optString("uri").ifBlank { block.optString("url") }.trim()
                        if (bData.isNotBlank() && videoBase64.isBlank()) {
                            videoBase64 = bData
                        }
                        if (bUri.isNotBlank() && videoUri.isBlank()) {
                            videoUri = bUri
                        }
                    }
                    "text" -> {
                        val txt = block.optString("text").trim()
                        if (txt.isNotBlank() && !notes.contains(txt)) notes.add(txt)
                    }
                }
            }

            val outputs: JSONArray = root.optJSONArray("outputs") ?: JSONArray()
            for (i in 0 until outputs.length()) {
                collectBlock(outputs.optJSONObject(i))
            }

            val steps: JSONArray = root.optJSONArray("steps") ?: JSONArray()
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                val stepType = step.optString("type").trim().lowercase(Locale.ROOT)
                if (stepType == "model_output" || stepType.isBlank()) {
                    val content = step.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        collectBlock(content.optJSONObject(j))
                    }
                }
            }

            if (videoBase64.isBlank() && videoUri.isBlank()) {
                val topVideo = root.optJSONObject("output_video") ?: root.optJSONObject("outputVideo")
                if (topVideo != null) {
                    val tMime = topVideo.optString("mime_type").ifBlank { topVideo.optString("mimeType") }.trim()
                    if (tMime.isNotBlank()) mimeType = tMime
                    videoBase64 = topVideo.optString("data").trim()
                    videoUri = topVideo.optString("uri").ifBlank { topVideo.optString("url") }.trim()
                }
            }

            val topText = root.optString("output_text").trim()
            if (topText.isNotBlank() && !notes.contains(topText)) {
                notes.add(topText)
            }

            return ParsedVideoInteraction(
                interactionId = id,
                status = status,
                isPending = isPending,
                isFailed = isFailed,
                errorMessage = errorMsg,
                videoBase64 = videoBase64,
                videoUri = videoUri,
                mimeType = mimeType,
                textNotes = notes.joinToString("\n\n")
            )
        }

        private fun isConfiguredKey(key: String): Boolean {
            val trimmed = key.trim()
            return trimmed.isNotBlank() &&
                !trimmed.equals("MY_GEMINI_API_KEY", ignoreCase = true) &&
                !trimmed.equals("UNSET", ignoreCase = true) &&
                !trimmed.equals("NONE", ignoreCase = true) &&
                !trimmed.equals("your_api_key_here", ignoreCase = true)
        }
    }
}
