package com.example.bridge

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.content.ContextCompat
import com.example.agents.JarvisLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenDestination
import org.json.JSONObject

class AMNativeBridge(
    private val context: Context,
    private val viewModel: JarvisViewModel,
    private val webViewProvider: () -> WebView?,
    private val onSyncReloadRequested: () -> Unit,
    private val onRequestMicPermission: ((Boolean) -> Unit) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun isAndroidApp(): Boolean = true

    @JavascriptInterface
    fun getAppVersion(): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    @JavascriptInterface
    fun getDeviceTelemetryJson(): String {
        val t = viewModel.systemMonitor.getTelemetry()
        return JSONObject().apply {
            put("batteryLevel", t.batteryLevel)
            put("isCharging", t.isCharging)
            put("ramUsedMb", t.ramUsedMb)
            put("ramTotalMb", t.ramTotalMb)
            put("ramPercent", t.ramPercent)
            put("networkType", t.networkType)
            put("isConnected", t.isConnected)
            put("uptimeMinutes", t.uptimeMinutes)
            put("cpuCores", viewModel.cpuCoreCount)
            put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            put("androidVersion", Build.VERSION.RELEASE ?: "Android")
        }.toString()
    }

    @JavascriptInterface
    fun speakText(
        text: String,
        bcp47Lang: String,
        rate: Float,
        pitch: Float,
        volume: Float
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        mainHandler.post {
            val lang = when {
                bcp47Lang.startsWith("hi", ignoreCase = true) -> JarvisLanguage.HINDI
                bcp47Lang.startsWith("gu", ignoreCase = true) -> JarvisLanguage.GUJARATI
                else -> viewModel.selectedLanguage.value
            }
            viewModel.voiceManager.currentLanguage = lang
            viewModel.voiceManager.speechRate = rate.coerceIn(0.5f, 2.0f)
            viewModel.voiceManager.speechPitch = pitch.coerceIn(0.5f, 2.0f)
            viewModel.voiceManager.voiceVolume = volume.coerceIn(0f, 1f)
            viewModel.voiceManager.speak(clean)
        }
        return true
    }

    @JavascriptInterface
    fun stopSpeaking() {
        mainHandler.post {
            viewModel.stopSpeaking()
        }
    }

    @JavascriptInterface
    fun startNativeVoiceInput(bcp47Lang: String): Boolean {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            mainHandler.post {
                onRequestMicPermission { granted ->
                    if (granted) {
                        beginNativeListening(bcp47Lang)
                    } else {
                        dispatchJsEvent(
                            "window.__onAMNativeSpeechError && window.__onAMNativeSpeechError(${JSONObject.quote("Microphone permission denied.")}, ${JSONObject.quote("not-allowed")});"
                        )
                    }
                }
            }
            return true
        }

        mainHandler.post {
            beginNativeListening(bcp47Lang)
        }
        return true
    }

    private fun beginNativeListening(bcp47Lang: String) {
        val lang = when {
            bcp47Lang.startsWith("hi", ignoreCase = true) -> JarvisLanguage.HINDI
            bcp47Lang.startsWith("gu", ignoreCase = true) -> JarvisLanguage.GUJARATI
            bcp47Lang.contains("IN", ignoreCase = true) -> JarvisLanguage.HINGLISH
            else -> JarvisLanguage.ENGLISH
        }
        viewModel.voiceManager.currentLanguage = lang
        viewModel.voiceManager.startListening(
            onResult = { transcript ->
                val escaped = JSONObject.quote(transcript)
                dispatchJsEvent("window.__onAMNativeSpeechResult && window.__onAMNativeSpeechResult($escaped, true);")
            },
            onError = { err ->
                val msg = JSONObject.quote(err.message)
                val code = JSONObject.quote(if (err.isPermissionDenied) "not-allowed" else "native-error")
                dispatchJsEvent("window.__onAMNativeSpeechError && window.__onAMNativeSpeechError($msg, $code);")
            }
        )
    }

    @JavascriptInterface
    fun stopNativeVoiceInput() {
        mainHandler.post {
            viewModel.voiceManager.stopListening()
            dispatchJsEvent("window.__onAMNativeSpeechState && window.__onAMNativeSpeechState(false);")
        }
    }

    @JavascriptInterface
    fun vibrate(durationMs: Long) {
        val safeMs = durationMs.coerceIn(10L, 250L)
        mainHandler.post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(
                        VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v?.vibrate(VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        v?.vibrate(safeMs)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun openNativeScreen(screenName: String) {
        mainHandler.post {
            val dest = ScreenDestination.entries.find {
                it.name.equals(screenName.trim(), ignoreCase = true)
            } ?: when (screenName.trim().lowercase()) {
                "settings" -> ScreenDestination.SETTINGS
                "chat", "native" -> ScreenDestination.CHAT
                "messages", "messaging", "am_ai_messages" -> ScreenDestination.MESSAGES
                "voice", "voice_hud" -> ScreenDestination.VOICE_HUD
                "media", "am_player", "youtube" -> ScreenDestination.YOUTUBE_MEDIA
                "vision" -> ScreenDestination.VISION_SCANNER
                "dashboard", "home" -> ScreenDestination.DASHBOARD
                else -> ScreenDestination.CHAT
            }
            viewModel.navigateTo(dest)
        }
    }

    @JavascriptInterface
    fun switchToNativeOfflineMode() {
        mainHandler.post {
            viewModel.switchToNativeWorkspace()
        }
    }

    @JavascriptInterface
    fun syncWebUpdateNow() {
        mainHandler.post {
            onSyncReloadRequested()
        }
    }

    private fun dispatchJsEvent(script: String) {
        mainHandler.post {
            runCatching {
                webViewProvider()?.evaluateJavascript(script, null)
            }
        }
    }
}
