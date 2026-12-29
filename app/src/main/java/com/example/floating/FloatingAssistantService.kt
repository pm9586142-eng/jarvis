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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Dedicated foreground service for AM AI's floating holographic AM orb,
 * 6-action quick menu, and compact tap-to-talk voice card.
 *
 * Android 14–16 reliability:
 * - Uses `foregroundServiceType="specialUse"` so displaying the orb only requires
 *   `SYSTEM_ALERT_WINDOW` and never depends on `RECORD_AUDIO` or `POST_NOTIFICATIONS`.
 * - Requests `RECORD_AUDIO` lazily only when the user chooses Voice Assistant / Speak.
 * - Stops active listening immediately on `ACTION_SCREEN_OFF`.
 * - Handles `ForegroundServiceStartNotAllowedException` and `SecurityException` gracefully
 *   without silently overwriting the user's persisted ON/OFF preference.
 */
class FloatingAssistantService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var overlayManager: FloatingOrbOverlayManager? = null
    private var lastNotifMicActive: Boolean? = null
    private var lastNotifHidden: Boolean? = null
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                FloatingAssistantBridge.requestStopVoice()
                FloatingAssistantBridge.setExpanded(false)
                FloatingAssistantBridge.setQuickMenuOpen(false)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "FloatingAssistantService created")
        ensureNotificationChannel()
        overlayManager = FloatingOrbOverlayManager(
            context = this,
            onTapOrb = ::handleOrbTap,
            onQuickAction = ::handleQuickAction,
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
        Log.d(TAG, "onStartCommand action=${intent?.action ?: "null"} startId=$startId")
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

        // Only SYSTEM_ALERT_WINDOW is required to display the floating AM shortcut ball.
        // Microphone permission is requested lazily only when Voice Assistant is triggered.
        if (!FloatingAssistantBridge.hasOverlayPermission(this)) {
            Log.w(TAG, "Cannot start floating AM ball: SYSTEM_ALERT_WINDOW missing")
            FloatingAssistantBridge.setError(
                getString(R.string.floating_orb_missing_permissions_error)
            )
            FloatingAssistantBridge.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = FloatingAssistantBridge.snapshot.value
        val promoted = promoteToForegroundSafely(initial.isMicActive, initial.isHidden)
        if (!promoted) {
            FloatingAssistantBridge.setError(
                getString(R.string.floating_orb_fgs_restricted_error)
            )
            FloatingAssistantBridge.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        FloatingAssistantBridge.clearError()
        FloatingAssistantBridge.setServiceRunning(true)
        // Render immediately so the orb appears without waiting for the next host emission
        overlayManager?.applySnapshot(FloatingAssistantBridge.snapshot.value)
        observeBridgeState()
        // Let Android recreate the user-enabled orb after an unexpected process/service kill.
        // Explicit ACTION_STOP and permission failures above remain NOT_STICKY.
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayManager?.onConfigurationChanged()
    }

    override fun onDestroy() {
        Log.i(TAG, "FloatingAssistantService destroyed")
        unregisterScreenOffReceiver()
        observerJob?.cancel()
        observerJob = null
        FloatingAssistantBridge.requestStopVoice()
        FloatingAssistantBridge.setServiceRunning(false)
        overlayManager?.removeAllViews()
        overlayManager = null
        scope.cancel()
        super.onDestroy()
    }

    private fun observeBridgeState() {
        if (observerJob?.isActive == true) return
        observerJob = scope.launch {
            FloatingAssistantBridge.snapshot.collectLatest { snap ->
                if (!FloatingAssistantBridge.hasOverlayPermission(this@FloatingAssistantService)) {
                    Log.w(TAG, "Overlay permission revoked while running; removing orb")
                    FloatingAssistantBridge.setError(
                        getString(R.string.floating_orb_overlay_revoked_error)
                    )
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
        when {
            current.isExpanded -> FloatingAssistantBridge.setExpanded(false)
            current.isQuickMenuOpen -> FloatingAssistantBridge.setQuickMenuOpen(false)
            else -> FloatingAssistantBridge.setQuickMenuOpen(true)
        }
    }

    private fun handleQuickAction(action: FloatingOrbQuickAction) {
        Log.i(TAG, "Quick menu action selected: ${action.extraValue}")
        FloatingAssistantBridge.setQuickMenuOpen(false)
        when (action) {
            FloatingOrbQuickAction.VOICE_ASSISTANT -> {
                if (!FloatingAssistantBridge.hasMicPermission(this)) {
                    Log.i(TAG, "Mic permission missing; opening Voice HUD to request it lazily")
                    FloatingAssistantBridge.setExpanded(false)
                    openApp(
                        openVoiceHud = true,
                        startVoice = false,
                        requestMic = true,
                        floatingAction = action
                    )
                    return
                }
                FloatingAssistantBridge.setExpanded(true)
                val started = FloatingAssistantBridge.requestStartListening()
                if (!started) {
                    FloatingAssistantBridge.setExpanded(false)
                    openApp(
                        openVoiceHud = true,
                        startVoice = true,
                        floatingAction = action
                    )
                }
            }

            FloatingOrbQuickAction.ASK_AM_AI -> {
                openApp(openChat = true, floatingAction = action)
            }

            FloatingOrbQuickAction.SKYDIVE_AGENT -> {
                openApp(openSkydive = true, floatingAction = action)
            }

            FloatingOrbQuickAction.IMAGE_TRANSLATION,
            FloatingOrbQuickAction.CIRCLE_TO_SEARCH,
            FloatingOrbQuickAction.ASK_ABOUT_SCREEN -> {
                // Always launch MainActivity so the real UI / chat / scanner handles consent,
                // permissions, and process-death recovery uniformly without dead ends.
                openApp(floatingAction = action)
            }
        }
    }

    private fun handleCardPrimaryToggle() {
        val current = FloatingAssistantBridge.snapshot.value
        when (current.orbState) {
            FloatingOrbState.LISTENING, FloatingOrbState.SPEAKING -> {
                FloatingAssistantBridge.requestStopVoice()
            }
            else -> {
                if (!FloatingAssistantBridge.hasMicPermission(this)) {
                    FloatingAssistantBridge.setExpanded(false)
                    openApp(openVoiceHud = true, startVoice = false, requestMic = true)
                    return
                }
                val started = FloatingAssistantBridge.requestStartListening()
                if (!started) {
                    FloatingAssistantBridge.setExpanded(false)
                    openApp(openVoiceHud = true, startVoice = true)
                }
            }
        }
    }

    private fun stopAssistantAndDisable() {
        Log.i(TAG, "User closed floating AM ball; disabling service")
        FloatingAssistantBridge.markPendingEnableAfterOverlayGrant(false)
        FloatingAssistantBridge.requestStopVoice()
        FloatingAssistantBridge.setExpanded(false)
        FloatingAssistantBridge.setQuickMenuOpen(false)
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
        requestMic: Boolean = false,
        openSettings: Boolean = false,
        openChat: Boolean = false,
        openSkydive: Boolean = false,
        floatingAction: FloatingOrbQuickAction? = null
    ) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_VOICE_HUD, openVoiceHud)
            putExtra(FloatingAssistantBridge.EXTRA_START_VOICE_ON_OPEN, startVoice)
            putExtra(FloatingAssistantBridge.EXTRA_REQUEST_MIC_ON_OPEN, requestMic)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_ORB_SETTINGS, openSettings)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_CHAT, openChat)
            putExtra(FloatingAssistantBridge.EXTRA_OPEN_SKYDIVE, openSkydive)
            if (floatingAction != null) {
                putExtra(FloatingAssistantBridge.EXTRA_FLOATING_ACTION, floatingAction.extraValue)
            }
        }
        runCatching { startActivity(launchIntent) }
            .onFailure { Log.w(TAG, "Failed to launch MainActivity from floating orb", it) }
    }

    private fun promoteToForegroundSafely(micActive: Boolean, isHidden: Boolean): Boolean {
        val notification = buildNotification(micActive, isHidden)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            lastNotifMicActive = micActive
            lastNotifHidden = isHidden
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Foreground specialUse service rejected by SecurityException", e)
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.e(TAG, "Android 14–16 blocked background FGS start", e)
            } else {
                Log.e(TAG, "Unable to promote FloatingAssistantService to foreground", e)
            }
            false
        }
    }

    private fun updateNotification(micActive: Boolean, isHidden: Boolean) {
        lastNotifMicActive = micActive
        lastNotifHidden = isHidden
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(micActive, isHidden)) }
            .onFailure { Log.w(TAG, "Could not update floating orb notification", it) }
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

        val bodyText = when {
            micActive -> getString(R.string.floating_orb_notif_mic_active)
            isHidden -> getString(R.string.floating_orb_notif_hidden)
            else -> getString(R.string.floating_orb_notif_ready)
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
        }.onFailure { Log.w(TAG, "Could not register screen-off receiver", it) }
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
            if (!FloatingAssistantBridge.hasOverlayPermission(context)) {
                Log.w(TAG, "Refusing start(): SYSTEM_ALERT_WINDOW not granted")
                FloatingAssistantBridge.setError(
                    context.getString(R.string.floating_orb_missing_permissions_error)
                )
                return false
            }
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
                Log.e(TAG, "Unable to start FloatingAssistantService", e)
                FloatingAssistantBridge.setError(
                    context.getString(R.string.floating_orb_fgs_restricted_error)
                )
                false
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingAssistantService::class.java))
            }.onFailure { Log.w(TAG, "Error stopping FloatingAssistantService", it) }
            FloatingAssistantBridge.setServiceRunning(false)
        }
    }
}
