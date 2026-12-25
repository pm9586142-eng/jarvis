package com.example.floating

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight process-local bridge linking [FloatingAssistantService] directly
 * to the existing JarvisViewModel / JarvisVoiceManager / AMAgentOrchestrator.
 * Zero duplicate voice managers, agent orchestrators, or AI clients are created.
 */
object FloatingAssistantBridge {
    const val EXTRA_OPEN_VOICE_HUD = "com.example.floating.EXTRA_OPEN_VOICE_HUD"
    const val EXTRA_OPEN_ORB_SETTINGS = "com.example.floating.EXTRA_OPEN_ORB_SETTINGS"
    const val EXTRA_START_VOICE_ON_OPEN = "com.example.floating.EXTRA_START_VOICE_ON_OPEN"
    const val EXTRA_OPEN_CHAT = "com.example.floating.EXTRA_OPEN_CHAT"
    const val EXTRA_OPEN_SKYDIVE = "com.example.floating.EXTRA_OPEN_SKYDIVE"

    interface AssistantHostCallbacks {
        fun onOrbStartListening()
        fun onOrbStopListening()
        fun onOrbStopSpeaking()
        fun onOrbPositionChanged(edge: FloatingOrbEdge, yRatio: Float)
        fun onOrbHiddenChanged(hidden: Boolean)
        fun onOrbEnabledChanged(enabled: Boolean)
    }

    private val _snapshot = MutableStateFlow(FloatingOrbSnapshot())
    val snapshot: StateFlow<FloatingOrbSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var hostCallbacks: AssistantHostCallbacks? = null

    fun attachHost(callbacks: AssistantHostCallbacks) {
        hostCallbacks = callbacks
        _snapshot.update { it.copy(isViewModelAttached = true) }
    }

    fun detachHost(callbacks: AssistantHostCallbacks) {
        if (hostCallbacks === callbacks) {
            hostCallbacks = null
            _snapshot.update { it.copy(isViewModelAttached = false, isMicActive = false) }
        }
    }

    fun updateFromHost(
        orbState: FloatingOrbState,
        statusText: String,
        transcript: String,
        assistantPreview: String,
        errorMessage: String?,
        audioLevel: Float,
        languageLabel: String,
        isMicActive: Boolean,
        reducedMotion: Boolean,
        orbSizeDp: Int,
        edge: FloatingOrbEdge,
        yRatio: Float,
        isHidden: Boolean
    ) {
        _snapshot.update { current ->
            current.copy(
                orbState = orbState,
                statusText = statusText,
                transcript = transcript,
                assistantPreview = assistantPreview,
                errorMessage = errorMessage,
                audioLevel = audioLevel.coerceIn(0f, 1f),
                languageLabel = languageLabel,
                isMicActive = isMicActive,
                reducedMotion = reducedMotion,
                orbSizeDp = orbSizeDp.coerceIn(
                    FloatingOrbSnapshot.MIN_ORB_SIZE_DP,
                    FloatingOrbSnapshot.MAX_ORB_SIZE_DP
                ),
                edge = edge,
                yRatio = yRatio.coerceIn(0f, 1f),
                isHidden = isHidden
            )
        }
    }

    fun setServiceRunning(running: Boolean) {
        _snapshot.update {
            it.copy(
                isServiceRunning = running,
                isExpanded = if (!running) false else it.isExpanded,
                isMicActive = if (!running) false else it.isMicActive
            )
        }
    }

    fun setExpanded(expanded: Boolean) {
        _snapshot.update { it.copy(isExpanded = expanded) }
    }

    fun setHidden(hidden: Boolean) {
        _snapshot.update {
            it.copy(
                isHidden = hidden,
                isExpanded = if (hidden) false else it.isExpanded
            )
        }
        hostCallbacks?.onOrbHiddenChanged(hidden)
    }

    fun setError(message: String) {
        _snapshot.update {
            it.copy(
                orbState = FloatingOrbState.ERROR,
                errorMessage = message,
                statusText = message,
                isMicActive = false
            )
        }
    }

    fun notifyPositionSaved(edge: FloatingOrbEdge, yRatio: Float) {
        val clamped = yRatio.coerceIn(0f, 1f)
        _snapshot.update { it.copy(edge = edge, yRatio = clamped) }
        hostCallbacks?.onOrbPositionChanged(edge, clamped)
    }

    fun notifyEnabledChanged(enabled: Boolean) {
        hostCallbacks?.onOrbEnabledChanged(enabled)
    }

    /**
     * Triggers tap-to-talk listening via the existing JarvisVoiceManager.
     * Returns false when no host ViewModel is currently attached in memory.
     */
    fun requestStartListening(): Boolean {
        val host = hostCallbacks ?: return false
        host.onOrbStartListening()
        return true
    }

    fun requestStopVoice() {
        val host = hostCallbacks
        host?.onOrbStopListening()
        host?.onOrbStopSpeaking()
        _snapshot.update { it.copy(isMicActive = false) }
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun hasMicPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else {
            true
        }
    }

    fun buildOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildBatteryOptimizationSettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    internal fun resetForTest() {
        hostCallbacks = null
        _snapshot.value = FloatingOrbSnapshot()
    }
}
