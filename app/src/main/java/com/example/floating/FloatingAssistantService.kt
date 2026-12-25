package com.example.floating

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Dedicated foreground service for AM AI's floating holographic orb and tap-to-talk
 * voice card. Reuses the existing JarvisVoiceManager and AMAgentOrchestrator via
 * [FloatingAssistantBridge] and never runs a continuous background wake-word loop.
 *
 * Android 14–16 compliance:
 * - Declares `foregroundServiceType="microphone"`.
 * - Starts microphone foreground mode only when `RECORD_AUDIO` is already granted.
 * - Stops active listening immediately on `ACTION_SCREEN_OFF`.
 * - Catches `ForegroundServiceStartNotAllowedException` and `SecurityException` safely.
 */
class FloatingAssistantService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayManager: FloatingOrbOverlayManager? = null
    private var lastNotifMicActive: Boolean? = null
    private var lastNotifHidden: Boolean? = null
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                // Never hold microphone capture or expanded overlay card open with screen off
                FloatingAssistantBridge.requestStopVoice()
                FloatingAssistantBridge.setExpanded(false)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        overlayManager = FloatingOrbOverlayManager(
            context = this,
            onTapOrb = ::handleOrbTap,
            onOpenVoiceHud = { openApp(openVoiceHud = true) },
            onOpenSettings = { openApp(openSettings = true) },
            onOpenChat = { openApp(openChat = true) },
            onOpenSkydive = { openApp(openSkydive = true) },
            onHideOrb = { FloatingAssistantBridge.setHidden(true) },
            onCloseService = ::stopAssistantAndDisable,
            onToggleSpeakStop = ::handleCardPrimaryToggle
        )
        registerScreenOffReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAssistantAndDisable()
                return START_NOT_STICKY
            }
            ACTION_SHOW_ORB -> {
                FloatingAssistantBridge.setHidden(false)
            }
            ACTION_HIDE_ORB -> {
                FloatingAssistantBridge.setHidden(true)
            }
            ACTION_OPEN_APP -> {
                openApp(openVoiceHud = true, startVoice = false, openSettings = false)
            }
        }

        if (!FloatingAssistantBridge.hasOverlayPermission(this) ||
            !FloatingAssistantBridge.hasMicPermission(this)
        ) {
            FloatingAssistantBridge.setError(
                getString(R.string.floating_orb_missing_permissions_error)
            )
            FloatingAssistantBridge.notifyEnabledChanged(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = FloatingAssistantBridge.snapshot.value
        val promoted = promoteToForegroundSafely(initial.isMicActive, initial.isHidden)
        if (!promoted) {
            FloatingAssistantBridge.setError(
                getString(R.string.floating_orb_fgs_restricted_error)
            )
            FloatingAssistantBridge.notifyEnabledChanged(false)
            stopSelf()
            return START_NOT_STICKY
        }

        FloatingAssistantBridge.setServiceRunning(true)
        observeBridgeState()
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayManager?.onConfigurationChanged()
    }

    override fun onDestroy() {
        unregisterScreenOffReceiver()
        FloatingAssistantBridge.requestStopVoice()
        FloatingAssistantBridge.setServiceRunning(false)
        overlayManager?.removeAllViews()
        overlayManager = null
        scope.cancel()
        super.onDestroy()
    }

    private fun observeBridgeState() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.let { job ->
            if (job.children.any()) return
        }
        scope.launch {
            FloatingAssistantBridge.snapshot.collectLatest { snap ->
                if (!FloatingAssistantBridge.hasOverlayPermission(this@FloatingAssistantService)) {
                    FloatingAssistantBridge.setError(
                        getString(R.string.floating_orb_overlay_revoked_error)
                    )
                    FloatingAssistantBridge.notifyEnabledChanged(false)
                    stopSelf()
                    return@collectLatest
                }
                overlayManager?.applySnapshot(snap)
                if (lastNotifMicActive != snap.isMicActive || lastNotifHidden != snap.isHidden) {
                    updateNotification(snap.isMicActive, snap.isHidden)
                }
            }
        }
    }

    private fun handleOrbTap() {
        val current = FloatingAssistantBridge.snapshot.value
        if (current.isExpanded) {
            FloatingAssistantBridge.setExpanded(false)
            return
        }
        FloatingAssistantBridge.setExpanded(true)
        val started = FloatingAssistantBridge.requestStartListening()
        if (!started) {
            // Host ViewModel not attached (e.g., process relaunched) — open Voice HUD seamlessly
            FloatingAssistantBridge.setExpanded(false)
            openApp(openVoiceHud = true, startVoice = true, openSettings = false)
        }
    }

    private fun handleCardPrimaryToggle() {
        val current = FloatingAssistantBridge.snapshot.value
        when (current.orbState) {
            FloatingOrbState.LISTENING, FloatingOrbState.SPEAKING -> {
                FloatingAssistantBridge.requestStopVoice()
            }
            FloatingOrbState.DISABLED -> {
                openApp(openVoiceHud = false, startVoice = false, openSettings = true)
            }
            else -> {
                val started = FloatingAssistantBridge.requestStartListening()
                if (!started) {
                    FloatingAssistantBridge.setExpanded(false)
                    openApp(openVoiceHud = true, startVoice = true, openSettings = false)
                }
            }
        }
    }

    private fun stopAssistantAndDisable() {
        FloatingAssistantBridge.requestStopVoice()
        FloatingAssistantBridge.setExpanded(false)
        FloatingAssistantBridge.notifyEnabledChanged(false)
        FloatingAssistantBridge.setServiceRunning(false)
        overlayManager?.removeAllViews()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun openApp(
        openVoiceHud: Boolean = false,
        startVoice: Boolean = false,
        openSettings: Boolean = false,
        openChat: Boolean = false,
        openSkydive: Boolean = false
    ) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_VOICE_HUD, openVoiceHud)
            putExtra(FloatingAssistantBridge.EXTRA_START_VOICE_ON_OPEN, startVoice)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_ORB_SETTINGS, openSettings)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_CHAT, openChat)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_SKYDIVE, openSkydive)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun promoteToForegroundSafely(micActive: Boolean, isHidden: Boolean): Boolean {
        val notification = buildNotification(micActive, isHidden)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            lastNotifMicActive = micActive
            lastNotifHidden = isHidden
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Foreground microphone service blocked by permission", e)
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.w(TAG, "Android 14–16 blocked background FGS start", e)
            } else {
                Log.w(TAG, "Unable to promote FloatingAssistantService to foreground", e)
            }
            false
        }
    }

    private fun updateNotification(micActive: Boolean, isHidden: Boolean) {
        lastNotifMicActive = micActive
        lastNotifHidden = isHidden
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(micActive, isHidden)) }
    }

    private fun buildNotification(micActive: Boolean, isHidden: Boolean): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            301,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(FloatingAssistantBridge.EXTRA_OPEN_VOICE_HUD, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleOrbAction = if (isHidden) ACTION_SHOW_ORB else ACTION_HIDE_ORB
        val toggleOrbLabel = if (isHidden) {
            getString(R.string.floating_orb_notif_show)
        } else {
            getString(R.string.floating_orb_notif_hide)
        }
        val togglePending = PendingIntent.getService(
            this,
            302,
            Intent(this, FloatingAssistantService::class.java).apply { action = toggleOrbAction },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this,
            303,
            Intent(this, FloatingAssistantService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val bodyText = if (micActive) {
            getString(R.string.floating_orb_notif_mic_active)
        } else {
            getString(R.string.floating_orb_notif_mic_idle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.floating_orb_notif_title))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.floating_orb_open_app), openPending)
            .addAction(0, toggleOrbLabel, togglePending)
            .addAction(0, getString(R.string.floating_orb_stop), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_orb_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.floating_orb_notif_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun registerScreenOffReceiver() {
        if (screenOffReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenOffReceiver, filter)
            }
            screenOffReceiverRegistered = true
        }
    }

    private fun unregisterScreenOffReceiver() {
        if (!screenOffReceiverRegistered) return
        runCatching { unregisterReceiver(screenOffReceiver) }
        screenOffReceiverRegistered = false
    }

    companion object {
        private const val TAG = "FloatingAssistantSvc"
        const val CHANNEL_ID = "am_ai_floating_orb_channel"
        const val NOTIFICATION_ID = 7412

        const val ACTION_START = "com.example.floating.ACTION_START"
        const val ACTION_STOP = "com.example.floating.ACTION_STOP"
        const val ACTION_SHOW_ORB = "com.example.floating.ACTION_SHOW_ORB"
        const val ACTION_HIDE_ORB = "com.example.floating.ACTION_HIDE_ORB"
        const val ACTION_OPEN_APP = "com.example.floating.ACTION_OPEN_APP"

        fun start(context: Context): Boolean {
            val intent = Intent(context, FloatingAssistantService::class.java).apply {
                action = ACTION_START
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start FloatingAssistantService", e)
                FloatingAssistantBridge.setError(
                    context.getString(R.string.floating_orb_fgs_restricted_error)
                )
                false
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingAssistantService::class.java))
            }
            FloatingAssistantBridge.setServiceRunning(false)
        }
    }
}
