package com.example.agent.observation

import android.content.Context
import com.example.agent.live.SkydivePrivacyGuard
import com.example.phone.ScreenMirrorService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

enum class FrameSamplingMode(val label: String, val minIntervalMs: Long) {
    IDLE("Idle (1 fps)", 1_000L),
    NORMAL("Normal (~3 fps)", 320L),
    BURST_VERIFY("Burst Verify (~7 fps)", 140L)
}

data class LiveFrameSnapshot(
    val width: Int,
    val height: Int,
    val byteSize: Int,
    val fingerprint: String,
    val capturedAtMs: Long,
    val isDuplicate: Boolean,
    val base64Jpeg: String? = null
)

data class LiveFrameMetrics(
    val streaming: Boolean = false,
    val pausedSensitive: Boolean = false,
    val samplingMode: FrameSamplingMode = FrameSamplingMode.IDLE,
    val framesAccepted: Long = 0L,
    val framesDeduplicated: Long = 0L,
    val framesSkippedSensitive: Long = 0L,
    val lastFrameAtMs: Long = 0L,
    val lastFingerprint: String = ""
)

/**
 * Multi-consumer live frame observation hub layered over the existing ScreenMirrorService.
 * Adds perceptual byte-hash deduplication, adaptive sampling rates, sensitive-screen pausing,
 * and coordinated emergency stop without introducing a second MediaProjection service.
 */
object LiveFrameStreamer {

    private val _latestFrame = MutableStateFlow<LiveFrameSnapshot?>(null)
    val latestFrame: StateFlow<LiveFrameSnapshot?> = _latestFrame.asStateFlow()

    private val _metrics = MutableStateFlow(LiveFrameMetrics())
    val metrics: StateFlow<LiveFrameMetrics> = _metrics.asStateFlow()

    @Volatile
    private var lastEmitAttemptAtMs: Long = 0L

    @Volatile
    private var lastAcceptedFingerprint: String = ""

    @Volatile
    private var activeSensitivePackage: Boolean = false

    @Volatile
    private var lastAccessibilityFingerprint: String = ""

    fun updateAccessibilityFingerprint(axFingerprint: String): Boolean {
        val clean = axFingerprint.trim()
        val unchanged = clean.isNotEmpty() && clean == lastAccessibilityFingerprint
        lastAccessibilityFingerprint = clean
        return !unchanged
    }

    fun isScreenRegionUnchanged(axFingerprint: String): Boolean {
        val clean = axFingerprint.trim()
        return clean.isNotEmpty() && clean == lastAccessibilityFingerprint
    }

    fun setSamplingMode(mode: FrameSamplingMode) {
        _metrics.value = _metrics.value.copy(samplingMode = mode)
    }

    fun updateActivePackageSensitivity(
        packageName: String,
        hasPasswordField: Boolean = false,
        visibleText: String = ""
    ) {
        val sensitive = hasPasswordField ||
            SkydivePrivacyGuard.isSensitivePackage(packageName) ||
            SkydivePrivacyGuard.isSensitiveText(visibleText)
        activeSensitivePackage = sensitive
        _metrics.value = _metrics.value.copy(pausedSensitive = sensitive)
    }

    fun isPausedSensitive(): Boolean = activeSensitivePackage

    fun recordSensitiveFrameSkipped() {
        _metrics.value = _metrics.value.copy(
            framesSkippedSensitive = _metrics.value.framesSkippedSensitive + 1L,
            pausedSensitive = true
        )
    }

    fun shouldCaptureNow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (activeSensitivePackage) {
            recordSensitiveFrameSkipped()
            return false
        }
        val minInterval = _metrics.value.samplingMode.minIntervalMs
        if (nowMs - lastEmitAttemptAtMs < minInterval) return false
        lastEmitAttemptAtMs = nowMs
        return true
    }

    fun onFrameCaptured(
        jpegBytes: ByteArray,
        width: Int,
        height: Int,
        base64Jpeg: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): LiveFrameSnapshot? {
        if (activeSensitivePackage) {
            _metrics.value = _metrics.value.copy(
                framesSkippedSensitive = _metrics.value.framesSkippedSensitive + 1L,
                pausedSensitive = true
            )
            return null
        }
        val fingerprint = computeFingerprint(jpegBytes)
        val duplicate = fingerprint == lastAcceptedFingerprint
        if (duplicate) {
            _metrics.value = _metrics.value.copy(
                streaming = true,
                framesDeduplicated = _metrics.value.framesDeduplicated + 1L,
                lastFrameAtMs = nowMs
            )
            return LiveFrameSnapshot(
                width = width,
                height = height,
                byteSize = jpegBytes.size,
                fingerprint = fingerprint,
                capturedAtMs = nowMs,
                isDuplicate = true,
                base64Jpeg = null
            )
        }
        lastAcceptedFingerprint = fingerprint
        val snap = LiveFrameSnapshot(
            width = width,
            height = height,
            byteSize = jpegBytes.size,
            fingerprint = fingerprint,
            capturedAtMs = nowMs,
            isDuplicate = false,
            base64Jpeg = base64Jpeg
        )
        _latestFrame.value = snap
        _metrics.value = _metrics.value.copy(
            streaming = true,
            framesAccepted = _metrics.value.framesAccepted + 1L,
            lastFrameAtMs = nowMs,
            lastFingerprint = fingerprint,
            pausedSensitive = false
        )
        return snap
    }

    fun onStreamingStopped() {
        _metrics.value = _metrics.value.copy(
            streaming = false,
            pausedSensitive = false
        )
    }

    fun stopStreaming(context: Context) {
        onStreamingStopped()
        ScreenMirrorService.stop(context)
    }

    fun resetForTest() {
        lastEmitAttemptAtMs = 0L
        lastAcceptedFingerprint = ""
        activeSensitivePackage = false
        lastAccessibilityFingerprint = ""
        _latestFrame.value = null
        _metrics.value = LiveFrameMetrics()
    }

    /**
     * Computes a compact sampled SHA-256 fingerprint across the JPEG payload
     * for cheap frame change detection without decoding pixels.
     */
    internal fun computeFingerprint(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (bytes.size <= 1024) {
            digest.update(bytes)
        } else {
            val step = (bytes.size / 64).coerceAtLeast(1)
            var idx = 0
            while (idx < bytes.size) {
                digest.update(bytes[idx])
                idx += step
            }
            // Also mix payload length for extra discrimination
            digest.update((bytes.size shr 8).toByte())
            digest.update((bytes.size and 0xFF).toByte())
        }
        return digest.digest().take(8).joinToString("") { "%02x".format(it) }
    }
}
