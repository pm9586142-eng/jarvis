package com.example.phone

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.example.voice.AppLaunchEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import com.example.security.NetworkPolicyGuard
import com.example.security.NetworkPolicyGuard.withNetworkPolicyGuard
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class PhoneBridgeConnectionStatus {
    DISCONNECTED,
    PAIRING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class PhoneBridgeUiState(
    val status: PhoneBridgeConnectionStatus = PhoneBridgeConnectionStatus.DISCONNECTED,
    val serverUrl: String = "",
    val sessionId: String? = null,
    val pairingCode: String? = null,
    val hostLabel: String = "AM AI Desktop",
    val mirroringActive: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val lastCommandFeedback: String? = null,
    val lastError: String? = null
)

/**
 * Manages authenticated pairing, SSE command/signaling stream, auto-reconnect,
 * and live screen frame streaming between this Android phone and AM AI Web Desktop.
 */
class PhoneBridgeManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val backendUrlProvider: () -> String,
    private val onRequestMediaProjection: () -> Unit,
    private val onOpenDashboardRequested: () -> Unit,
    private val onRemoteBluetoothScan: () -> PhoneExecutionResult = {
        PhoneExecutionResult(false, "Bluetooth scanner unavailable.", code = "BLUETOOTH_UNAVAILABLE")
    },
    private val onRemoteWifiScan: () -> PhoneExecutionResult = {
        PhoneExecutionResult(false, "Wi-Fi LAN scanner unavailable.", code = "WIFI_SCAN_UNAVAILABLE")
    },
    private val onRemoteBleDiscoverable: () -> PhoneExecutionResult = {
        PhoneExecutionResult(false, "BLE Desktop Link unavailable.", code = "BLE_UNAVAILABLE")
    }
) {
    private val actionExecutor = PhoneActionExecutor(context)

    private val restClient = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val sseClient = OkHttpClient.Builder()
        .withNetworkPolicyGuard()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _state = MutableStateFlow(
        PhoneBridgeUiState(
            serverUrl = backendUrlProvider(),
            accessibilityEnabled = AMAccessibilityService.isEnabled(context)
        )
    )
    val state: StateFlow<PhoneBridgeUiState> = _state.asStateFlow()
    val isFindRingActive: StateFlow<Boolean> = actionExecutor.isFindRingActive

    private var activeDeviceToken: String? = null
    private var sseJob: Job? = null
    private var mirrorObserveJob: Job? = null
    private val sendingFrame = AtomicBoolean(false)

    init {
        ScreenMirrorService.frameSink = { base64Jpeg, width, height ->
            pushScreenFrame(base64Jpeg, width, height)
        }
        ScreenMirrorService.errorSink = { err ->
            _state.value = _state.value.copy(mirroringActive = false, lastError = err)
            syncDeviceState(mirroringActive = false, lastError = err)
        }
        mirrorObserveJob = scope.launch {
            ScreenMirrorService.isMirroring
                .drop(1)
                .collect { active ->
                    if (_state.value.mirroringActive != active) {
                        _state.value = _state.value.copy(mirroringActive = active)
                        if (_state.value.sessionId != null && activeDeviceToken != null) {
                            syncDeviceState(mirroringActive = active)
                        }
                    }
                }
        }
    }

    fun release() {
        sseJob?.cancel()
        sseJob = null
        mirrorObserveJob?.cancel()
        mirrorObserveJob = null
        actionExecutor.stopFindPhoneRing()
        ScreenMirrorService.frameSink = null
        ScreenMirrorService.errorSink = null
        if (_state.value.mirroringActive || ScreenMirrorService.isMirroring.value) {
            ScreenMirrorService.stop(context)
        }
    }

    fun stopFindRing() {
        val res = actionExecutor.stopFindPhoneRing()
        _state.value = _state.value.copy(lastCommandFeedback = res.message)
    }

    fun refreshAccessibilityStatus() {
        val enabled = AMAccessibilityService.isEnabled(context)
        _state.value = _state.value.copy(accessibilityEnabled = enabled)
        syncDeviceState()
    }

    fun openAccessibilitySettings() {
        actionExecutor.openAccessibilitySettings()
    }

    /**
     * Pairs using either a 6-digit pairing code or pasted/scanned AM_AI_PHONE_PAIR JSON payload.
     */
    fun pairWithCodeOrQr(
        input: String,
        overrideServerUrl: String = "",
        overrideSessionId: String? = null
    ) {
        val raw = input.trim()
        if (raw.isBlank()) {
            _state.value = _state.value.copy(
                status = PhoneBridgeConnectionStatus.ERROR,
                lastError = "Enter a 6-digit pairing code or paste QR pairing payload."
            )
            return
        }

        sseJob?.cancel()
        sseJob = null

        var pairingCode = raw.replace(Regex("[\\s-]+"), "")
        var sessionId: String? = overrideSessionId?.trim()?.ifBlank { null }
        var resolvedBaseUrl = overrideServerUrl.trim().trimEnd('/').ifBlank {
            backendUrlProvider().trim().trimEnd('/')
        }

        if (raw.startsWith("{")) {
            try {
                val json = JSONObject(raw)
                if (json.optString("type") == "AM_AI_PHONE_PAIR") {
                    pairingCode = json.optString("pairingCode", "").replace(Regex("[\\s-]+"), "").trim()
                    sessionId = json.optString("sessionId", "").trim().ifBlank { sessionId }
                    val qrBase = json.optString("baseUrl", "").trim().trimEnd('/')
                    if (qrBase.startsWith("http://") || qrBase.startsWith("https://")) {
                        resolvedBaseUrl = qrBase
                    }
                } else {
                    _state.value = _state.value.copy(
                        status = PhoneBridgeConnectionStatus.ERROR,
                        lastError = "Unsupported QR pairing payload."
                    )
                    return
                }
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    status = PhoneBridgeConnectionStatus.ERROR,
                    lastError = "Invalid QR pairing payload format."
                )
                return
            }
        }

        if (!Regex("^\\d{6}$").matches(pairingCode)) {
            _state.value = _state.value.copy(
                status = PhoneBridgeConnectionStatus.ERROR,
                lastError = "Enter a valid 6-digit pairing code from AM AI Web."
            )
            return
        }

        resolvedBaseUrl = normalizeBridgeServerUrl(resolvedBaseUrl)
        if (resolvedBaseUrl.isBlank()) {
            _state.value = _state.value.copy(
                status = PhoneBridgeConnectionStatus.ERROR,
                lastError = "Set the AM AI Server URL (e.g. https://... or http://<PC-IP>:8787) before pairing."
            )
            return
        }

        val (urlValid, urlReason) = NetworkPolicyGuard.validateRawUrl(resolvedBaseUrl)
        if (!urlValid) {
            _state.value = _state.value.copy(
                status = PhoneBridgeConnectionStatus.ERROR,
                lastError = urlReason.ifBlank { "Invalid AM AI Server URL." }
            )
            return
        }

        _state.value = _state.value.copy(
            status = PhoneBridgeConnectionStatus.PAIRING,
            serverUrl = resolvedBaseUrl,
            lastError = null
        )

        scope.launch(Dispatchers.IO) {
            try {
                val accessibilityEnabled = AMAccessibilityService.isEnabled(context)
                val bFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                val bStatus = context.registerReceiver(null, bFilter)
                val bLvl = bStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val bScl = bStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val bPct = if (bLvl >= 0 && bScl > 0) (bLvl * 100 / bScl) else null
                val bSt = bStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val bChg = bSt == BatteryManager.BATTERY_STATUS_CHARGING || bSt == BatteryManager.BATTERY_STATUS_FULL

                val bodyJson = JSONObject().apply {
                    put("pairingCode", pairingCode)
                    if (!sessionId.isNullOrBlank()) put("sessionId", sessionId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                    put("deviceModel", Build.MODEL ?: "Android")
                    put("androidVersion", Build.VERSION.RELEASE ?: "")
                    put("accessibilityEnabled", accessibilityEnabled)
                    if (bPct != null) put("batteryPercent", bPct)
                    put("batteryCharging", bChg)
                    put("capabilities", JSONObject().apply {
                        put("mediaProjection", true)
                        put("accessibility", accessibilityEnabled)
                        put("appLauncher", true)
                    })
                    if (!activeDeviceToken.isNullOrBlank()) {
                        put("reconnectDeviceToken", activeDeviceToken)
                    }
                }

                val req = Request.Builder()
                    .url("$resolvedBaseUrl/api/phone/pair/claim")
                    .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
                    .build()

                restClient.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    if (!resp.isSuccessful || json == null || !json.optBoolean("ok", false)) {
                        val errMsg = json?.optString("error")
                            ?.ifBlank { null }
                            ?: "Pairing failed (HTTP ${resp.code}). Verify pairing code and server URL."
                        _state.value = _state.value.copy(
                            status = PhoneBridgeConnectionStatus.ERROR,
                            lastError = errMsg
                        )
                        return@launch
                    }

                    val claimedSessionId = json.optString("sessionId")
                    val deviceToken = json.optString("deviceToken")
                    activeDeviceToken = deviceToken

                    _state.value = _state.value.copy(
                        status = PhoneBridgeConnectionStatus.CONNECTED,
                        serverUrl = resolvedBaseUrl,
                        sessionId = claimedSessionId,
                        pairingCode = pairingCode,
                        accessibilityEnabled = accessibilityEnabled,
                        lastCommandFeedback = "Paired with AM AI Desktop",
                        lastError = null
                    )

                    startSseEventLoop(resolvedBaseUrl, claimedSessionId, deviceToken)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    status = PhoneBridgeConnectionStatus.ERROR,
                    lastError = "Network error while pairing: ${e.message ?: "unreachable"}"
                )
            }
        }
    }

    fun onMediaProjectionResult(resultCode: Int, data: Intent?) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            _state.value = _state.value.copy(
                mirroringActive = false,
                lastError = "Screen sharing permission was declined by user."
            )
            syncDeviceState(lastError = "Screen sharing permission was declined.")
            return
        }
        ScreenMirrorService.start(context, resultCode, data)
        _state.value = _state.value.copy(mirroringActive = true, lastError = null)
        syncDeviceState(mirroringActive = true, lastError = null)
    }

    fun stopMirroring() {
        ScreenMirrorService.stop(context)
        _state.value = _state.value.copy(mirroringActive = false)
        syncDeviceState(mirroringActive = false)
    }

    fun disconnect() {
        val currentSessionId = _state.value.sessionId
        val token = activeDeviceToken
        val base = _state.value.serverUrl

        sseJob?.cancel()
        sseJob = null
        activeDeviceToken = null
        actionExecutor.stopFindPhoneRing()
        ScreenMirrorService.stop(context)

        _state.value = _state.value.copy(
            status = PhoneBridgeConnectionStatus.DISCONNECTED,
            sessionId = null,
            pairingCode = null,
            mirroringActive = false,
            lastCommandFeedback = "Disconnected from AM AI Desktop",
            lastError = null
        )

        if (!currentSessionId.isNullOrBlank() && !token.isNullOrBlank() && base.startsWith("http")) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url("$base/api/phone/disconnect/$currentSessionId")
                        .addHeader("x-phone-token", token)
                        .post("{}".toRequestBody(JSON_MEDIA))
                        .build()
                    restClient.newCall(req).execute().close()
                }
            }
        }
    }

    private fun startSseEventLoop(baseUrl: String, sessionId: String, token: String) {
        sseJob?.cancel()
        sseJob = scope.launch(Dispatchers.IO) {
            var attempt = 0
            while (isActive && activeDeviceToken == token && _state.value.sessionId == sessionId) {
                try {
                    val req = Request.Builder()
                        .url("$baseUrl/api/phone/events/$sessionId")
                        .addHeader("Accept", "text/event-stream")
                        .addHeader("x-phone-token", token)
                        .build()

                    sseClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            if (resp.code == 401 || resp.code == 404) {
                                activeDeviceToken = null
                                ScreenMirrorService.stop(context)
                                _state.value = _state.value.copy(
                                    status = PhoneBridgeConnectionStatus.DISCONNECTED,
                                    sessionId = null,
                                    pairingCode = null,
                                    mirroringActive = false,
                                    lastError = "Session closed by AM AI Desktop."
                                )
                                return@launch
                            }
                            throw IllegalStateException("SSE HTTP ${resp.code}")
                        }

                        attempt = 0
                        _state.value = _state.value.copy(
                            status = PhoneBridgeConnectionStatus.CONNECTED,
                            lastError = null
                        )

                        val bodyStream = resp.body?.byteStream() ?: break
                        val reader = BufferedReader(InputStreamReader(bodyStream))
                        var currentEvent = "message"
                        val dataBuilder = StringBuilder()

                        while (isActive) {
                            val line = reader.readLine() ?: break
                            when {
                                line.startsWith("event:") -> {
                                    currentEvent = line.removePrefix("event:").trim()
                                }
                                line.startsWith("data:") -> {
                                    if (dataBuilder.isNotEmpty()) dataBuilder.append('\n')
                                    dataBuilder.append(line.removePrefix("data:").trim())
                                }
                                line.isBlank() -> {
                                    if (dataBuilder.isNotEmpty()) {
                                        val payloadStr = dataBuilder.toString()
                                        dataBuilder.setLength(0)
                                        handleSseEvent(baseUrl, sessionId, token, currentEvent, payloadStr)
                                    }
                                    currentEvent = "message"
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    if (!isActive || activeDeviceToken != token) break
                    attempt++
                    val backoffMs = (1500L * attempt).coerceAtMost(15_000L)
                    _state.value = _state.value.copy(
                        status = PhoneBridgeConnectionStatus.RECONNECTING,
                        lastError = "Reconnecting to AM AI Desktop..."
                    )
                    delay(backoffMs)
                }
            }
        }
    }

    private fun handleSseEvent(
        baseUrl: String,
        sessionId: String,
        token: String,
        eventName: String,
        payloadStr: String
    ) {
        val payload = runCatching { JSONObject(payloadStr) }.getOrNull() ?: return
        when (eventName) {
            "session-disconnected" -> {
                activeDeviceToken = null
                ScreenMirrorService.stop(context)
                _state.value = _state.value.copy(
                    status = PhoneBridgeConnectionStatus.DISCONNECTED,
                    sessionId = null,
                    pairingCode = null,
                    mirroringActive = false,
                    lastCommandFeedback = "Session disconnected by host."
                )
            }
            "phone-command" -> {
                val requestId = payload.optString("requestId", "")
                val intentName = payload.optString("intent", "")
                val rawText = payload.optString("rawText", "")
                val entityObj = payload.optJSONObject("entity")
                val entity = if (entityObj != null) {
                    val pkgArr: JSONArray? = entityObj.optJSONArray("androidPackages")
                    val pkgs = buildList {
                        if (pkgArr != null) {
                            for (i in 0 until pkgArr.length()) {
                                pkgArr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    AppLaunchEntity(
                        appKey = entityObj.optString("appKey", ""),
                        displayName = entityObj.optString("displayName", ""),
                        androidPackages = pkgs,
                        intentAction = entityObj.optString("intentAction", "").ifBlank { null }
                    )
                } else null

                val result = when (intentName.uppercase()) {
                    "SHOW_PHONE_SCREEN" -> {
                        scope.launch(Dispatchers.Main) { onRequestMediaProjection() }
                        PhoneExecutionResult(true, "Requesting MediaProjection consent on Android phone.")
                    }
                    "STOP_PHONE_SCREEN" -> {
                        stopMirroring()
                        PhoneExecutionResult(true, "Stopped live phone screen sharing.")
                    }
                    "OPEN_DASHBOARD" -> {
                        scope.launch(Dispatchers.Main) { onOpenDashboardRequested() }
                        PhoneExecutionResult(true, "Opened AM AI Dashboard on phone.")
                    }
                    "CONNECT_PHONE_BLUETOOTH" -> onRemoteBleDiscoverable()
                    "SCAN_WIFI_SERVERS" -> onRemoteWifiScan()
                    "PHONE_BLUETOOTH_SCAN" -> onRemoteBluetoothScan()
                    "CONFIRM_ACTION", "CONFIRM_PHONE_ACTION" -> {
                        val confirmed = when {
                            payload.has("confirmed") -> payload.optBoolean("confirmed", false)
                            entityObj?.has("confirmed") == true -> entityObj.optBoolean("confirmed", false)
                            else -> !rawText.equals("no", ignoreCase = true) && !rawText.equals("nahi", ignoreCase = true)
                        }
                        actionExecutor.confirmPendingAction(confirmed)
                    }
                    else -> {
                        val pending = actionExecutor.getPendingConfirmation()
                        if (pending != null && (intentName.equals("YES", ignoreCase = true) || rawText.equals("yes", ignoreCase = true) || rawText.equals("haan", ignoreCase = true))) {
                            actionExecutor.confirmPendingAction(true)
                        } else if (pending != null && (intentName.equals("NO", ignoreCase = true) || rawText.equals("no", ignoreCase = true) || rawText.equals("nahi", ignoreCase = true))) {
                            actionExecutor.confirmPendingAction(false)
                        } else {
                            val metaObj = payload.optJSONObject("meta")
                            actionExecutor.executeByRawIntent(intentName, entity, rawText, metaObj)
                        }
                    }
                }

                _state.value = _state.value.copy(lastCommandFeedback = result.message)
                reportCommandResult(baseUrl, sessionId, token, requestId, result)
            }
        }
    }

    private fun reportCommandResult(
        baseUrl: String,
        sessionId: String,
        token: String,
        requestId: String,
        result: PhoneExecutionResult
    ) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val json = JSONObject().apply {
                    put("requestId", requestId)
                    put("ok", result.ok)
                    put("message", result.message)
                    if (result.requiresConfirmation) {
                        put("requiresConfirmation", true)
                        if (!result.confirmationPrompt.isNullOrBlank()) {
                            put("confirmationPrompt", result.confirmationPrompt)
                        }
                    }
                    if (!result.missingPermission.isNullOrBlank()) {
                        put("missingPermission", result.missingPermission)
                    }
                    if (!result.code.isNullOrBlank()) {
                        put("code", result.code)
                    }
                    if (result.clipboardText != null) {
                        put("clipboardText", result.clipboardText)
                    }
                }
                val req = Request.Builder()
                    .url("$baseUrl/api/phone/command-result/$sessionId")
                    .addHeader("x-phone-token", token)
                    .post(json.toString().toRequestBody(JSON_MEDIA))
                    .build()
                restClient.newCall(req).execute().close()
            }
        }
    }

    private fun syncDeviceState(
        mirroringActive: Boolean? = null,
        lastError: String? = null
    ) {
        val base = _state.value.serverUrl
        val sid = _state.value.sessionId ?: return
        val token = activeDeviceToken ?: return
        if (!base.startsWith("http")) return

        scope.launch(Dispatchers.IO) {
            runCatching {
                val bFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                val bStatus = context.registerReceiver(null, bFilter)
                val bLvl = bStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val bScl = bStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                val bPct = if (bLvl >= 0 && bScl > 0) (bLvl * 100 / bScl) else null
                val bSt = bStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val bChg = bSt == BatteryManager.BATTERY_STATUS_CHARGING || bSt == BatteryManager.BATTERY_STATUS_FULL

                val json = JSONObject().apply {
                    if (mirroringActive != null) put("mirroringActive", mirroringActive)
                    put("accessibilityEnabled", AMAccessibilityService.isEnabled(context))
                    if (bPct != null) put("batteryPercent", bPct)
                    put("batteryCharging", bChg)
                    put("lastError", lastError ?: JSONObject.NULL)
                }
                val req = Request.Builder()
                    .url("$base/api/phone/state/$sid")
                    .addHeader("x-phone-token", token)
                    .post(json.toString().toRequestBody(JSON_MEDIA))
                    .build()
                restClient.newCall(req).execute().close()
            }
        }
    }

    private fun pushScreenFrame(base64Jpeg: String, width: Int, height: Int) {
        val base = _state.value.serverUrl
        val sid = _state.value.sessionId ?: return
        val token = activeDeviceToken ?: return
        if (!base.startsWith("http")) return
        if (!sendingFrame.compareAndSet(false, true)) return

        scope.launch(Dispatchers.IO) {
            try {
                val json = JSONObject().apply {
                    put("frameBase64", base64Jpeg)
                    put("width", width)
                    put("height", height)
                    put("mimeType", "image/jpeg")
                }
                val req = Request.Builder()
                    .url("$base/api/phone/frame/$sid")
                    .addHeader("x-phone-token", token)
                    .post(json.toString().toRequestBody(JSON_MEDIA))
                    .build()
                restClient.newCall(req).execute().close()
            } catch (_: Exception) {
                // Skip single dropped frame safely
            } finally {
                sendingFrame.set(false)
            }
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun normalizeBridgeServerUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                return trimmed
            }
            val hostOnly = trimmed.substringBefore('/').substringBefore(':')
            val scheme = if (NetworkPolicyGuard.isPrivateLanOrLocalHost(hostOnly)) "http" else "https"
            return "$scheme://$trimmed"
        }
    }
}
