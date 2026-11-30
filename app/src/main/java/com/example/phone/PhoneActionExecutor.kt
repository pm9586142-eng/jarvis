package com.example.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.voice.AppLaunchEntity
import com.example.voice.JarvisDeviceCommand
import com.example.voice.JarvisDeviceIntent

data class PhoneExecutionResult(
    val ok: Boolean,
    val message: String,
    val missingPermission: String? = null,
    val code: String? = null
)

/**
 * Executes real Android OS actions via official Android Intents, PackageManager,
 * AudioManager media keys, and optional AMAccessibilityService.
 * Never fakes success when an app is missing or Accessibility is disabled.
 */
class PhoneActionExecutor(private val context: Context) {

    fun execute(command: JarvisDeviceCommand): PhoneExecutionResult {
        return when (command.intent) {
            JarvisDeviceIntent.OPEN_CAMERA -> openCamera()
            JarvisDeviceIntent.GO_HOME -> goHome()
            JarvisDeviceIntent.GO_BACK -> goBack()
            JarvisDeviceIntent.OPEN_RECENTS -> openRecents()
            JarvisDeviceIntent.CONTROL_MEDIA -> controlMedia(command.mediaAction ?: "play")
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
        rawText: String
    ): PhoneExecutionResult {
        val parsed = when (intentName.uppercase()) {
            "OPEN_CAMERA" -> return openCamera()
            "GO_HOME" -> return goHome()
            "GO_BACK" -> return goBack()
            "OPEN_RECENTS" -> return openRecents()
            "CONTROL_MEDIA" -> return controlMedia(rawText)
            "OPEN_PHONE_APP" -> {
                if (entity != null) return launchEntity(entity)
                com.example.voice.JarvisDeviceCommandRegistry.parseJarvisDeviceCommand(rawText)
            }
            else -> com.example.voice.JarvisDeviceCommandRegistry.parseJarvisDeviceCommand(rawText)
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

        val keyCode = when (actionHint.lowercase()) {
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
