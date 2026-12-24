package com.example.phone

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.agent.observation.FreediveScreenGeometry
import com.example.voice.AppLaunchEntity
import com.example.voice.JarvisDeviceCommand
import com.example.voice.JarvisDeviceIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class PhoneExecutionResult(
    val ok: Boolean,
    val message: String,
    val missingPermission: String? = null,
    val code: String? = null,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String? = null,
    val clipboardText: String? = null
)

data class PendingPhoneConfirmation(
    val type: String, // "CALL" or "SMS"
    val targetName: String,
    val targetNumber: String,
    val messageBody: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Executes real Android OS actions via official Android Intents, PackageManager,
 * AudioManager, CameraManager (Torch), BatteryManager, ContactsContract,
 * and AMAccessibilityService.
 * Never fakes success when an app is missing, permission is denied, or Accessibility is disabled.
 */
class PhoneActionExecutor(private val context: Context) {

    private var isTorchOn: Boolean = false
    private var pendingConfirmation: PendingPhoneConfirmation? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeRingtone: Ringtone? = null
    private var stopRingRunnable: Runnable? = null
    private val _isFindRingActive = MutableStateFlow(false)
    val isFindRingActive: StateFlow<Boolean> = _isFindRingActive.asStateFlow()

    fun getPendingConfirmation(): PendingPhoneConfirmation? = pendingConfirmation

    fun confirmPendingAction(decision: Boolean): PhoneExecutionResult {
        val pending = pendingConfirmation
        if (pending == null) {
            return PhoneExecutionResult(false, "No pending action awaiting confirmation.", code = "NO_PENDING_ACTION")
        }
        pendingConfirmation = null
        if (!decision) {
            return PhoneExecutionResult(true, "Action cancelled, Sir.", code = "ACTION_CANCELLED")
        }

        return when (pending.type) {
            "CALL" -> handleCall(pending.targetNumber, confirmed = true)
            "SMS" -> handleSms(pending.targetNumber, pending.messageBody, confirmed = true)
            else -> PhoneExecutionResult(false, "Unknown confirmation type: ${pending.type}", code = "UNKNOWN_TYPE")
        }
    }

    fun execute(command: JarvisDeviceCommand): PhoneExecutionResult {
        return when (command.intent) {
            JarvisDeviceIntent.OPEN_CAMERA -> openCamera()
            JarvisDeviceIntent.GO_HOME -> goHome()
            JarvisDeviceIntent.GO_BACK -> goBack()
            JarvisDeviceIntent.OPEN_RECENTS -> openRecents()
            JarvisDeviceIntent.CONTROL_MEDIA -> controlMedia(command.mediaAction ?: "play")
            JarvisDeviceIntent.PHONE_VOLUME_CONTROL -> controlVolume(command.actionTarget ?: "up")
            JarvisDeviceIntent.PHONE_FLASHLIGHT -> toggleFlashlight(command.actionTarget ?: "toggle")
            JarvisDeviceIntent.PHONE_BATTERY_STATUS -> queryBatteryStatus()
            JarvisDeviceIntent.PHONE_OPEN_NOTIFICATIONS -> openNotificationPanel()
            JarvisDeviceIntent.PHONE_OPEN_QUICK_SETTINGS -> openQuickSettings()
            JarvisDeviceIntent.PHONE_TAP_ELEMENT -> tapElement(command.actionTarget ?: command.rawText)
            JarvisDeviceIntent.PHONE_SCROLL -> scroll(command.actionTarget ?: "down")
            JarvisDeviceIntent.PHONE_SWIPE -> swipe(command.actionTarget ?: "up")
            JarvisDeviceIntent.PHONE_TYPE_TEXT -> inputText(command.actionTarget ?: command.rawText)
            JarvisDeviceIntent.PHONE_SETTINGS_CONTROL -> openSettingsScreen(command.actionTarget ?: "")
            JarvisDeviceIntent.PHONE_WIFI_CONTROL -> {
                val opened = PhonePermissionManager.openWifiPanel(context)
                if (opened) PhoneExecutionResult(true, "Opened Android Wi-Fi panel.")
                else PhoneExecutionResult(false, "Unable to open Android Wi-Fi settings.", code = "WIFI_SETTINGS_FAILED")
            }
            JarvisDeviceIntent.PHONE_BLUETOOTH_CONTROL -> {
                val opened = PhonePermissionManager.openBluetoothSettings(context)
                if (opened) PhoneExecutionResult(true, "Opened Android Bluetooth settings.")
                else PhoneExecutionResult(false, "Unable to open Android Bluetooth settings.", code = "BLUETOOTH_SETTINGS_FAILED")
            }
            JarvisDeviceIntent.PHONE_CALL -> handleCall(command.actionTarget ?: command.rawText, confirmed = false)
            JarvisDeviceIntent.PHONE_SMS -> handleSms(command.actionTarget ?: command.rawText, command.messageBody, confirmed = false)
            JarvisDeviceIntent.PHONE_FIND_RING -> startFindPhoneRing()
            JarvisDeviceIntent.PHONE_STOP_RING -> stopFindPhoneRing()
            JarvisDeviceIntent.PHONE_SET_CLIPBOARD -> setClipboardText(command.actionTarget ?: command.rawText)
            JarvisDeviceIntent.PHONE_GET_CLIPBOARD -> getClipboardText()
            JarvisDeviceIntent.PHONE_TAP_AT -> {
                val coords = parseNormalizedCoords(command.actionTarget ?: command.rawText, null)
                if (coords == null) {
                    PhoneExecutionResult(false, "Invalid screen tap coordinates.", code = "INVALID_COORDS")
                } else {
                    tapAtNormalized(coords.first, coords.second)
                }
            }
            JarvisDeviceIntent.PHONE_SWIPE_GESTURE -> {
                val pts = parseNormalizedSwipe(command.actionTarget ?: command.rawText, null)
                if (pts == null) {
                    PhoneExecutionResult(false, "Invalid screen swipe coordinates.", code = "INVALID_COORDS")
                } else {
                    swipeNormalized(pts[0], pts[1], pts[2], pts[3])
                }
            }
            JarvisDeviceIntent.OPEN_PHONE_APP -> {
                val entity = command.entity
                if (entity == null) {
                    PhoneExecutionResult(false, "Could not identify which app to open.", code = "APP_UNKNOWN")
                } else {
                    launchEntity(entity)
                }
            }
            else -> PhoneExecutionResult(
                ok = false,
                message = "Action ${command.intent.name} requires foreground UI handling.",
                code = "UNSUPPORTED_DIRECT_EXEC"
            )
        }
    }

    fun executeByRawIntent(
        intentName: String,
        entity: AppLaunchEntity?,
        rawText: String,
        meta: JSONObject? = null
    ): PhoneExecutionResult {
        val upper = intentName.uppercase().trim()
        val trimmedRaw = rawText.trim()
        val cleanHintText = trimmedRaw
            .replace(Regex("(?i)\\b(?:confirmed|confirm)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val parsedHint = if (cleanHintText.isNotBlank()) {
            com.example.voice.JarvisDeviceCommandRegistry.parseJarvisDeviceCommand(cleanHintText)
        } else {
            null
        }
        val parsed = when (upper) {
            "OPEN_CAMERA" -> return openCamera()
            "GO_HOME" -> return goHome()
            "GO_BACK" -> return goBack()
            "OPEN_RECENTS" -> return openRecents()
            "CONTROL_MEDIA" -> return controlMedia(parsedHint?.mediaAction ?: extractMediaAction(trimmedRaw))
            "PHONE_VOLUME_CONTROL", "VOLUME" -> return controlVolume(parsedHint?.actionTarget ?: trimmedRaw)
            "PHONE_FLASHLIGHT", "FLASHLIGHT", "TORCH" -> return toggleFlashlight(
                if (parsedHint?.intent == JarvisDeviceIntent.PHONE_FLASHLIGHT && !parsedHint.actionTarget.isNullOrBlank()) {
                    parsedHint.actionTarget
                } else {
                    extractFlashlightAction(trimmedRaw)
                }
            )
            "PHONE_BATTERY_STATUS", "BATTERY" -> return queryBatteryStatus()
            "PHONE_OPEN_NOTIFICATIONS", "NOTIFICATIONS" -> return openNotificationPanel()
            "PHONE_OPEN_QUICK_SETTINGS", "QUICK_SETTINGS" -> return openQuickSettings()
            "PHONE_TAP_ELEMENT", "TAP", "CLICK" -> return tapElement(extractTapTarget(trimmedRaw))
            "PHONE_SCROLL", "SCROLL" -> return scroll(parsedHint?.actionTarget ?: trimmedRaw)
            "PHONE_SWIPE", "SWIPE" -> return swipe(parsedHint?.actionTarget ?: extractSwipeDirection(trimmedRaw))
            "PHONE_TYPE_TEXT", "TYPE" -> return inputText(extractTypeText(trimmedRaw))
            "PHONE_SETTINGS_CONTROL", "SETTINGS" -> return openSettingsScreen(
                if (parsedHint?.intent == JarvisDeviceIntent.PHONE_SETTINGS_CONTROL && !parsedHint.actionTarget.isNullOrBlank()) {
                    parsedHint.actionTarget
                } else {
                    extractSettingsTarget(trimmedRaw)
                }
            )
            "PHONE_WIFI_CONTROL", "WIFI" -> {
                return if (PhonePermissionManager.openWifiPanel(context)) {
                    PhoneExecutionResult(true, "Opened Android Wi-Fi controls.")
                } else {
                    PhoneExecutionResult(false, "Unable to open Android Wi-Fi settings.", code = "WIFI_SETTINGS_FAILED")
                }
            }
            "PHONE_BLUETOOTH_CONTROL", "BLUETOOTH" -> {
                return if (PhonePermissionManager.openBluetoothSettings(context)) {
                    PhoneExecutionResult(true, "Opened Android Bluetooth controls.")
                } else {
                    PhoneExecutionResult(false, "Unable to open Android Bluetooth settings.", code = "BLUETOOTH_SETTINGS_FAILED")
                }
            }
            "PHONE_CALL", "CALL" -> {
                val target = if (parsedHint?.intent == JarvisDeviceIntent.PHONE_CALL && !parsedHint.actionTarget.isNullOrBlank()) {
                    parsedHint.actionTarget
                } else {
                    extractCallTarget(cleanHintText)
                }
                return handleCall(target, confirmed = trimmedRaw.contains("confirm", ignoreCase = true))
            }
            "PHONE_SMS", "SMS" -> {
                val target = if (parsedHint?.intent == JarvisDeviceIntent.PHONE_SMS && !parsedHint.actionTarget.isNullOrBlank()) {
                    parsedHint.actionTarget
                } else {
                    extractSmsTarget(cleanHintText)
                }
                val body = if (parsedHint?.intent == JarvisDeviceIntent.PHONE_SMS) parsedHint.messageBody else null
                return handleSms(target, body, confirmed = trimmedRaw.contains("confirm", ignoreCase = true))
            }
            "PHONE_FIND_RING", "FIND_PHONE", "RING_PHONE" -> return startFindPhoneRing()
            "PHONE_STOP_RING", "STOP_FIND_RING" -> return stopFindPhoneRing()
            "PHONE_SET_CLIPBOARD", "SET_CLIPBOARD" -> {
                val clipValue = meta?.optString("clipboardText", "")?.takeIf { it.isNotEmpty() }
                    ?: extractClipboardPayload(trimmedRaw)
                return setClipboardText(clipValue)
            }
            "PHONE_GET_CLIPBOARD", "GET_CLIPBOARD" -> return getClipboardText()
            "PHONE_TAP_AT", "TAP_AT" -> {
                val coords = parseNormalizedCoords(trimmedRaw, meta)
                    ?: return PhoneExecutionResult(false, "Invalid screen tap coordinates.", code = "INVALID_COORDS")
                return tapAtNormalized(coords.first, coords.second)
            }
            "PHONE_SWIPE_GESTURE", "SWIPE_GESTURE" -> {
                val pts = parseNormalizedSwipe(trimmedRaw, meta)
                    ?: return PhoneExecutionResult(false, "Invalid screen swipe coordinates.", code = "INVALID_COORDS")
                return swipeNormalized(pts[0], pts[1], pts[2], pts[3])
            }
            "OPEN_PHONE_APP" -> {
                if (entity != null) return launchEntity(entity)
                parsedHint
            }
            else -> parsedHint
        }
        return if (parsed != null) {
            execute(parsed)
        } else {
            PhoneExecutionResult(
                ok = false,
                message = "Unsupported or unrecognized phone command: \"$rawText\"",
                code = "UNSUPPORTED_COMMAND"
            )
        }
    }

    internal fun extractTapTarget(rawText: String): String {
        return rawText.trim()
            .replace(Regex("(?i)^(?:please\\s+)?(?:tap\\s+on|click\\s+on|press\\s+on|tap|click|press)\\s+"), "")
            .trim()
    }

    internal fun extractTypeText(rawText: String): String {
        return rawText.trim()
            .replace(Regex("(?i)^(?:please\\s+)?(?:type|enter|write|input|likho)\\s+"), "")
            .trim()
    }

    internal fun extractSwipeDirection(rawText: String): String {
        val lower = rawText.lowercase()
        return when {
            lower.contains("left") -> "left"
            lower.contains("right") -> "right"
            lower.contains("down") -> "down"
            lower.contains("up") -> "up"
            else -> rawText.trim()
                .replace(Regex("(?i)^(?:please\\s+)?swipe\\s+"), "")
                .trim()
                .ifBlank { "up" }
        }
    }

    internal fun extractFlashlightAction(rawText: String): String {
        val lower = rawText.lowercase()
        return when {
            Regex("\\b(on|enable|chalao|jalao)\\b").containsMatchIn(lower) -> "on"
            Regex("\\b(off|disable|band)\\b").containsMatchIn(lower) -> "off"
            else -> "toggle"
        }
    }

    internal fun extractMediaAction(rawText: String): String {
        val lower = rawText.lowercase()
        return when {
            lower.contains("pause") -> "pause"
            lower.contains("next") || lower.contains("skip") -> "next"
            lower.contains("prev") -> "previous"
            else -> rawText.trim()
        }
    }

    internal fun extractSettingsTarget(rawText: String): String {
        val lower = rawText.lowercase()
        return when {
            lower.contains("wifi") || lower.contains("wi-fi") -> "wifi"
            lower.contains("bluetooth") -> "bluetooth"
            lower.contains("display") || lower.contains("brightness") -> "display"
            lower.contains("sound") || lower.contains("volume") -> "sound"
            lower.contains("airplane") || lower.contains("flight") -> "airplane"
            lower.contains("battery") -> "battery"
            else -> rawText.trim()
        }
    }

    internal fun extractCallTarget(rawText: String): String {
        return rawText.trim()
            .replace(Regex("(?i)^(?:please\\s+)?(?:call|dial|phone|ring)\\s+"), "")
            .replace(Regex("(?i)\\s+(?:on\\s+phone|confirmed|confirm)$"), "")
            .trim()
    }

    internal fun extractSmsTarget(rawText: String): String {
        return rawText.trim()
            .replace(Regex("(?i)^(?:please\\s+)?(?:send\\s+)?(?:sms|message|text)(?:\\s+to)?\\s+"), "")
            .replace(Regex("(?i)\\s+(?:confirmed|confirm)$"), "")
            .trim()
    }

    internal fun extractClipboardPayload(rawText: String): String {
        return rawText.trim()
            .replace(Regex("(?i)^(?:please\\s+)?(?:copy|send|set)\\s+(?:to\\s+)?(?:phone\\s+)?clipboard\\s*:?\\s*"), "")
            .trim()
    }

    internal fun parseNormalizedCoords(rawText: String, meta: JSONObject?): Pair<Double, Double>? {
        if (meta != null && meta.has("x") && meta.has("y")) {
            val x = meta.optDouble("x", Double.NaN)
            val y = meta.optDouble("y", Double.NaN)
            if (x.isFinite() && y.isFinite()) {
                return Pair(x.coerceIn(0.02, 0.98), y.coerceIn(0.02, 0.98))
            }
        }
        val nums = Regex("([01](?:\\.\\d+)?)").findAll(rawText).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        if (nums.size >= 2) {
            return Pair(nums[0].coerceIn(0.02, 0.98), nums[1].coerceIn(0.02, 0.98))
        }
        return null
    }

    internal fun parseNormalizedSwipe(rawText: String, meta: JSONObject?): List<Double>? {
        if (meta != null && meta.has("x1") && meta.has("y1") && meta.has("x2") && meta.has("y2")) {
            val vals = listOf(
                meta.optDouble("x1", Double.NaN),
                meta.optDouble("y1", Double.NaN),
                meta.optDouble("x2", Double.NaN),
                meta.optDouble("y2", Double.NaN)
            )
            if (vals.all { it.isFinite() }) {
                return vals.map { it.coerceIn(0.02, 0.98) }
            }
        }
        val nums = Regex("([01](?:\\.\\d+)?)").findAll(rawText).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        if (nums.size >= 4) {
            return nums.take(4).map { it.coerceIn(0.02, 0.98) }
        }
        return null
    }

    fun openCamera(): PhoneExecutionResult {
        val candidates = listOf(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return PhoneExecutionResult(true, "Opened Android camera.")
            } catch (_: Exception) {
                // try next
            }
        }
        return PhoneExecutionResult(false, "No camera app available on this Android device.", code = "CAMERA_UNAVAILABLE")
    }

    fun goHome(): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
        if (service != null && service.performHomeAction()) {
            return PhoneExecutionResult(true, "Returned to Android home screen.")
        }
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)
            PhoneExecutionResult(true, "Returned to Android home screen.")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Unable to open home screen: ${e.message}", code = "HOME_FAILED")
        }
    }

    fun goBack(): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Global Back requires enabling the optional AM AI Accessibility Service in Android Settings.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        return if (service.performBackAction()) {
            PhoneExecutionResult(true, "Executed global Back action.")
        } else {
            PhoneExecutionResult(false, "Android did not accept global Back action on this screen.", code = "BACK_FAILED")
        }
    }

    fun openRecents(): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Recent Apps requires enabling the optional AM AI Accessibility Service in Android Settings.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        return if (service.performRecentsAction()) {
            PhoneExecutionResult(true, "Opened Recent Apps switcher.")
        } else {
            PhoneExecutionResult(false, "Unable to open Recent Apps.", code = "RECENTS_FAILED")
        }
    }

    fun openAccessibilitySettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun controlMedia(actionHint: String): PhoneExecutionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return PhoneExecutionResult(false, "Audio service unavailable.", code = "AUDIO_UNAVAILABLE")

        val keyCode = when (actionHint.lowercase().trim()) {
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }

        return try {
            val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
            val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
            PhoneExecutionResult(true, "Dispatched media control ($actionHint).")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Failed to control media playback: ${e.message}", code = "MEDIA_KEY_FAILED")
        }
    }

    fun controlVolume(action: String): PhoneExecutionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return PhoneExecutionResult(false, "Audio service unavailable.", code = "AUDIO_UNAVAILABLE")

        val clean = action.lowercase().trim()
        return try {
            when {
                clean.endsWith("%") -> {
                    val pct = clean.removeSuffix("%").trim().toIntOrNull() ?: 50
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val target = (pct * maxVol / 100).coerceIn(0, maxVol)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                    PhoneExecutionResult(true, "Set volume to $pct%.")
                }
                clean == "up" || clean.contains("increase") || clean.contains("badhao") -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    PhoneExecutionResult(true, "Increased volume.")
                }
                clean == "down" || clean.contains("decrease") || clean.contains("kam") -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    PhoneExecutionResult(true, "Decreased volume.")
                }
                clean == "mute" || clean.contains("silent") -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                    val notifMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    val canSetRinger = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || notifMgr?.isNotificationPolicyAccessGranted == true
                    if (canSetRinger) {
                        runCatching { audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT }
                    }
                    PhoneExecutionResult(true, "Muted media audio.")
                }
                clean == "unmute" || clean.contains("normal") -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                    val notifMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    val canSetRinger = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || notifMgr?.isNotificationPolicyAccessGranted == true
                    if (canSetRinger) {
                        runCatching { audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL }
                    }
                    PhoneExecutionResult(true, "Unmuted volume.")
                }
                else -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    PhoneExecutionResult(true, "Adjusted volume.")
                }
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Volume adjustment failed: ${e.message}", code = "VOLUME_FAILED")
        }
    }

    fun toggleFlashlight(action: String): PhoneExecutionResult {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return PhoneExecutionResult(false, "Camera hardware unavailable.", code = "CAMERA_UNAVAILABLE")

        return try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return PhoneExecutionResult(false, "No flashlight hardware available on this device.", code = "NO_FLASH")

            val clean = action.lowercase().trim()
            val enable = when {
                clean == "on" || clean.contains("enable") || clean.contains("chalao") || clean.contains("jalao") -> true
                clean == "off" || clean.contains("disable") || clean.contains("band") -> false
                else -> !isTorchOn
            }

            cameraManager.setTorchMode(cameraId, enable)
            isTorchOn = enable
            val label = if (enable) "turned on" else "turned off"
            PhoneExecutionResult(true, "Flashlight $label.")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Flashlight error: ${e.message}", code = "TORCH_FAILED")
        }
    }

    fun queryBatteryStatus(): PhoneExecutionResult {
        return try {
            val ifilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = context.registerReceiver(null, ifilter)
            val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val chargingText = if (isCharging) "charging" else "not charging"

            if (pct >= 0) {
                PhoneExecutionResult(true, "Battery is at $pct% and $chargingText.")
            } else {
                PhoneExecutionResult(true, "Battery status unavailable.")
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Battery status query failed: ${e.message}", code = "BATTERY_FAILED")
        }
    }

    fun openNotificationPanel(): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Opening notifications requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        return if (service.openNotificationPanel()) {
            PhoneExecutionResult(true, "Opened notification panel.")
        } else {
            PhoneExecutionResult(false, "Could not open notification panel.", code = "NOTIFICATIONS_FAILED")
        }
    }

    fun openQuickSettings(): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Opening quick settings requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        return if (service.openQuickSettings()) {
            PhoneExecutionResult(true, "Opened quick settings.")
        } else {
            PhoneExecutionResult(false, "Could not open quick settings.", code = "QUICK_SETTINGS_FAILED")
        }
    }

    fun tapElement(targetText: String): PhoneExecutionResult {
        val clean = targetText.trim()
        if (clean.isBlank()) {
            return PhoneExecutionResult(false, "Element target text cannot be empty.", code = "EMPTY_TARGET")
        }
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Tapping screen elements requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        // Fail closed unless the current snapshot confirms this is a safe,
        // visible interactive target. This wires the Freedive-derived geometry
        // guard into AM AI's real TAP_ELEMENT execution path.
        val snapshot = service.captureScreenSnapshot()
            ?: return PhoneExecutionResult(
                false,
                "Tap blocked: current screen could not be safely inspected.",
                code = "SCREEN_SAFETY_CHECK_FAILED"
            )
        val safeTargetExists = FreediveScreenGeometry.interactiveElements(snapshot).any { element ->
            element.label.isNotBlank() &&
                element.label.contains(clean, ignoreCase = true)
        }
        if (!safeTargetExists) {
            return PhoneExecutionResult(
                false,
                "Tap blocked: target is missing, off-screen, non-interactive, or on a protected screen.",
                code = "UNSAFE_SCREEN_TARGET"
            )
        }
        val res = service.clickElementByTextOrLabel(clean)
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "ELEMENT_NOT_FOUND")
        }
    }

    fun scroll(direction: String): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Scrolling requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        val clean = if (direction.contains("up", ignoreCase = true)) "up" else "down"
        val res = service.scroll(clean)
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "SCROLL_FAILED")
        }
    }

    fun swipe(direction: String): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Swiping requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        val clean = direction.lowercase().trim()
        val res = service.swipe(clean)
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "SWIPE_FAILED")
        }
    }

    fun inputText(text: String): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Typing requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        val res = service.inputText(text)
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "TYPE_FAILED")
        }
    }

    fun tapAtNormalized(xRatio: Double, yRatio: Double): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Remote screen touch requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        val res = service.tapAtNormalized(xRatio.toFloat(), yRatio.toFloat())
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "TAP_COORDS_FAILED")
        }
    }

    fun swipeNormalized(x1: Double, y1: Double, x2: Double, y2: Double): PhoneExecutionResult {
        val service = AMAccessibilityService.current()
            ?: return PhoneExecutionResult(
                ok = false,
                message = "Remote screen swipe requires enabling the AM AI Accessibility Service.",
                missingPermission = "ACCESSIBILITY_SERVICE",
                code = "ACCESSIBILITY_REQUIRED"
            )
        val res = service.swipeNormalized(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat())
        return if (res.ok) {
            PhoneExecutionResult(true, res.message)
        } else {
            PhoneExecutionResult(false, res.message, code = "SWIPE_COORDS_FAILED")
        }
    }

    private fun runOnMainThreadSync(
        timeoutMessage: String = "Timed out waiting for Android UI thread.",
        block: () -> PhoneExecutionResult
    ): PhoneExecutionResult {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return block()
        }
        var result: PhoneExecutionResult? = null
        var err: Throwable? = null
        val latch = CountDownLatch(1)
        mainHandler.post {
            try {
                result = block()
            } catch (t: Throwable) {
                err = t
            } finally {
                latch.countDown()
            }
        }
        val completed = latch.await(1500, TimeUnit.MILLISECONDS)
        err?.let { throw it }
        if (!completed) {
            return PhoneExecutionResult(false, timeoutMessage, code = "MAIN_THREAD_TIMEOUT")
        }
        return result ?: PhoneExecutionResult(false, timeoutMessage, code = "EMPTY_RESULT")
    }

    fun setClipboardText(text: String): PhoneExecutionResult {
        val clean = text.take(16_384)
        if (clean.isBlank()) {
            return PhoneExecutionResult(false, "Clipboard text cannot be empty.", code = "EMPTY_CLIPBOARD")
        }
        return try {
            runOnMainThreadSync {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@runOnMainThreadSync PhoneExecutionResult(
                        false,
                        "Clipboard service unavailable.",
                        code = "CLIPBOARD_UNAVAILABLE"
                    )
                cm.setPrimaryClip(ClipData.newPlainText("AM AI Clipboard", clean))
                PhoneExecutionResult(
                    ok = true,
                    message = "Copied ${clean.length} characters to Android clipboard.",
                    clipboardText = clean
                )
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Failed to update clipboard: ${e.message}", code = "CLIPBOARD_FAILED")
        }
    }

    fun getClipboardText(): PhoneExecutionResult {
        return try {
            runOnMainThreadSync {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@runOnMainThreadSync PhoneExecutionResult(
                        false,
                        "Clipboard service unavailable.",
                        code = "CLIPBOARD_UNAVAILABLE"
                    )
                val clip = cm.primaryClip
                val text = if (clip != null && clip.itemCount > 0) {
                    clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                } else {
                    ""
                }
                if (text.isBlank()) {
                    PhoneExecutionResult(
                        ok = true,
                        message = "Phone clipboard is currently empty.",
                        clipboardText = ""
                    )
                } else {
                    val clipped = text.take(16_384)
                    PhoneExecutionResult(
                        ok = true,
                        message = "Fetched clipboard from Android (${clipped.take(48)}${if (clipped.length > 48) "..." else ""}).",
                        clipboardText = clipped
                    )
                }
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Unable to read Android clipboard: ${e.message}", code = "CLIPBOARD_READ_FAILED")
        }
    }

    fun startFindPhoneRing(): PhoneExecutionResult {
        return try {
            stopRingRunnable?.let { mainHandler.removeCallbacks(it) }
            runCatching { activeRingtone?.stop() }

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            val ringtone = if (uri != null) RingtoneManager.getRingtone(context, uri) else null
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = true
                }
                ringtone.play()
                activeRingtone = ringtone
            }

            triggerFindVibrationPulse()
            _isFindRingActive.value = true

            val autoStop = Runnable { stopFindPhoneRing() }
            stopRingRunnable = autoStop
            mainHandler.postDelayed(autoStop, 12_000L)

            PhoneExecutionResult(true, "Ringing Android phone for 12 seconds.")
        } catch (e: Exception) {
            _isFindRingActive.value = false
            PhoneExecutionResult(false, "Unable to ring phone: ${e.message}", code = "FIND_RING_FAILED")
        }
    }

    fun stopFindPhoneRing(): PhoneExecutionResult {
        stopRingRunnable?.let { mainHandler.removeCallbacks(it) }
        stopRingRunnable = null
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        cancelFindVibration()
        _isFindRingActive.value = false
        return PhoneExecutionResult(true, "Stopped phone find ringtone.")
    }

    private fun triggerFindVibrationPulse() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                val pattern = longArrayOf(0, 450, 250, 450, 250, 450)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
    }

    private fun cancelFindVibration() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        }
    }

    fun openSettingsScreen(settingType: String): PhoneExecutionResult {
        val action = when (settingType.lowercase().trim()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            PhoneExecutionResult(true, "Opened Android ${settingType.ifBlank { "system" }} settings.")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Unable to open settings: ${e.message}", code = "SETTINGS_FAILED")
        }
    }

    fun handleCall(target: String, confirmed: Boolean = false): PhoneExecutionResult {
        val cleanTarget = target.trim()
        if (cleanTarget.isBlank()) {
            return PhoneExecutionResult(false, "Please specify a contact or phone number to call.", code = "EMPTY_TARGET")
        }

        val resolved = resolveContact(cleanTarget)
        val displayName = resolved.first
        val phoneNumber = resolved.second

        if (!confirmed) {
            pendingConfirmation = PendingPhoneConfirmation(
                type = "CALL",
                targetName = displayName,
                targetNumber = phoneNumber
            )
            val prompt = "Do you want me to call $displayName at $phoneNumber? Please reply YES or NO."
            return PhoneExecutionResult(
                ok = true,
                message = prompt,
                requiresConfirmation = true,
                confirmationPrompt = prompt,
                code = "CONFIRMATION_REQUIRED"
            )
        }

        pendingConfirmation = null
        return try {
            val hasCallPermission = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            if (hasCallPermission) {
                val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(callIntent)
                PhoneExecutionResult(true, "Placing direct call to $displayName ($phoneNumber).")
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(dialIntent)
                PhoneExecutionResult(true, "Opened dialer for $displayName ($phoneNumber).")
            }
        } catch (e: Exception) {
            PhoneExecutionResult(false, "Call initiation failed: ${e.message}", code = "CALL_FAILED")
        }
    }

    fun handleSms(target: String, messageBody: String?, confirmed: Boolean = false): PhoneExecutionResult {
        val cleanTarget = target.trim()
        if (cleanTarget.isBlank()) {
            return PhoneExecutionResult(false, "Please specify a recipient for the SMS.", code = "EMPTY_TARGET")
        }

        val resolved = resolveContact(cleanTarget)
        val displayName = resolved.first
        val phoneNumber = resolved.second
        val bodyText = messageBody?.trim()

        if (!confirmed) {
            pendingConfirmation = PendingPhoneConfirmation(
                type = "SMS",
                targetName = displayName,
                targetNumber = phoneNumber,
                messageBody = bodyText
            )
            val prompt = if (!bodyText.isNullOrBlank()) {
                "Do you want me to send SMS to $displayName ($phoneNumber) saying '$bodyText'? Please reply YES or NO."
            } else {
                "Do you want me to send SMS to $displayName ($phoneNumber)? Please reply YES or NO."
            }
            return PhoneExecutionResult(
                ok = true,
                message = prompt,
                requiresConfirmation = true,
                confirmationPrompt = prompt,
                code = "CONFIRMATION_REQUIRED"
            )
        }

        pendingConfirmation = null
        return try {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
                if (!bodyText.isNullOrBlank()) {
                    putExtra("sms_body", bodyText)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(smsIntent)
            PhoneExecutionResult(true, "Prepared SMS to $displayName ($phoneNumber).")
        } catch (e: Exception) {
            PhoneExecutionResult(false, "SMS creation failed: ${e.message}", code = "SMS_FAILED")
        }
    }

    private fun resolveContact(query: String): Pair<String, String> {
        val clean = query.trim()
        if (clean.matches(Regex("^[+0-9\\s()-]{3,}$"))) {
            return Pair(clean, clean.replace(Regex("[^0-9+]"), ""))
        }

        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
                val selectionArgs = arrayOf("%$clean%")
                context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        if (nameIdx >= 0 && numIdx >= 0) {
                            val name = cursor.getString(nameIdx)
                            val num = cursor.getString(numIdx)
                            if (!name.isNullOrBlank() && !num.isNullOrBlank()) {
                                return Pair(name, num)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // fall through to query as fallback
            }
        }

        return Pair(clean, clean)
    }

    fun launchEntity(entity: AppLaunchEntity): PhoneExecutionResult {
        val pm = context.packageManager

        // 1. Try known packages first (prioritize dedicated app over Settings fallback)
        val nonSettingsPackages = entity.androidPackages.filterNot { it == "com.android.settings" }
        for (pkg in nonSettingsPackages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(launchIntent)
                    return PhoneExecutionResult(true, "Launched ${entity.displayName}.")
                } catch (_: Exception) {
                    // try next fallback
                }
            }
        }

        // 2. Try matching any installed launcher activity label dynamically
        val matchedPackage = findInstalledAppByLabel(pm, entity.displayName, entity.appKey)
        if (matchedPackage != null) {
            val launchIntent = pm.getLaunchIntentForPackage(matchedPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(launchIntent)
                    return PhoneExecutionResult(true, "Launched ${entity.displayName}.")
                } catch (_: Exception) {
                    // continue to intentAction fallback
                }
            }
        }

        // 3. Try explicit Settings / Camera / Dialer Android Intent action
        if (!entity.intentAction.isNullOrBlank()) {
            val actionIntent = Intent(entity.intentAction).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(actionIntent)
                return PhoneExecutionResult(true, "Opened ${entity.displayName}.")
            } catch (_: Exception) {
                // For operator/Jio settings on devices where OEM hides direct operator screen, open Wireless/Settings cleanly
                if (entity.appKey == "jio_settings") {
                    for (fallbackAction in listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)) {
                        try {
                            context.startActivity(Intent(fallbackAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            return PhoneExecutionResult(true, "MyJio app is not installed; opened Android Network Settings.")
                        } catch (_: Exception) {}
                    }
                }
            }
        }

        // 4. Try URL scheme fallback for YouTube if installed browser available
        if (entity.appKey == "youtube") {
            try {
                val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(ytIntent)
                return PhoneExecutionResult(true, "YouTube app unavailable; opened YouTube in browser.")
            } catch (_: Exception) {}
        }

        return PhoneExecutionResult(
            ok = false,
            message = "${entity.displayName} is not installed on this Android phone.",
            code = "APP_NOT_INSTALLED"
        )
    }

    private fun findInstalledAppByLabel(
        pm: PackageManager,
        displayName: String,
        appKey: String
    ): String? {
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val targetClean = displayName.lowercase().replace(Regex("\\s+"), " ").trim()
        val keyClean = appKey.lowercase().replace("_", " ").trim()

        // Exact match first
        for (info in apps) {
            val label = info.loadLabel(pm).toString().lowercase().trim()
            if (label == targetClean || label == keyClean) {
                return info.activityInfo.packageName
            }
        }
        // Contains match fallback
        for (info in apps) {
            val label = info.loadLabel(pm).toString().lowercase().trim()
            if (label.contains(targetClean) || (keyClean.length >= 3 && label.contains(keyClean))) {
                return info.activityInfo.packageName
            }
        }
        return null
    }
}
