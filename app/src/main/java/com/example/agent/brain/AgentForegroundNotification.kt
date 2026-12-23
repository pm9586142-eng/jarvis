package com.example.agent.brain

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.agent.core.AgentTaskState
import com.example.agent.core.AgentTaskStatus
import java.lang.ref.WeakReference

/**
 * Manages the ongoing cross-app live control notification for AM AI's autonomous agent
 * with one-tap Pause / Resume / Approve / Emergency STOP actions.
 * Respects Android 13+ POST_NOTIFICATIONS runtime permission safely.
 */
object AgentForegroundNotification {
    const val CHANNEL_ID = "am_ai_agent_live_channel"
    const val NOTIFICATION_ID = 7408

    const val ACTION_PAUSE = "com.example.agent.ACTION_PAUSE"
    const val ACTION_RESUME = "com.example.agent.ACTION_RESUME"
    const val ACTION_APPROVE = "com.example.agent.ACTION_APPROVE"
    const val ACTION_EMERGENCY_STOP = "com.example.agent.ACTION_EMERGENCY_STOP"

    @Volatile
    private var orchestratorRef: WeakReference<AMAgentOrchestrator>? = null

    fun attach(orchestrator: AMAgentOrchestrator) {
        orchestratorRef = WeakReference(orchestrator)
    }

    internal fun currentOrchestrator(): AMAgentOrchestrator? = orchestratorRef?.get()

    fun update(context: Context, state: AgentTaskState, enabled: Boolean) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!enabled || state.status == AgentTaskStatus.IDLE || state.status.isTerminal) {
            runCatching { manager.cancel(NOTIFICATION_ID) }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.agent_live_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            context,
            200,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = when {
            state.pendingConfirmation != null -> "Approval needed: ${state.pendingConfirmation.recipientOrTarget}"
            state.status == AgentTaskStatus.PAUSED || state.status == AgentTaskStatus.PAUSED_BY_USER ->
                "Paused — tap Resume or Stop"
            else -> state.steps.firstOrNull { it.status.name == "RUNNING" }?.action?.description
                ?: state.rawCommand.take(80)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AM AI Agent • ${state.status.label}")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        when {
            state.pendingConfirmation != null -> {
                builder.addAction(0, context.getString(R.string.agent_notif_approve), actionPendingIntent(context, ACTION_APPROVE, 203))
            }
            state.status == AgentTaskStatus.PAUSED || state.status == AgentTaskStatus.PAUSED_BY_USER -> {
                builder.addAction(0, context.getString(R.string.agent_notif_resume), actionPendingIntent(context, ACTION_RESUME, 202))
            }
            else -> {
                builder.addAction(0, context.getString(R.string.agent_notif_pause), actionPendingIntent(context, ACTION_PAUSE, 201))
            }
        }
        builder.addAction(0, context.getString(R.string.agent_notif_stop), actionPendingIntent(context, ACTION_EMERGENCY_STOP, 204))

        runCatching { manager.notify(NOTIFICATION_ID, builder.build()) }
    }

    fun dismiss(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.cancel(NOTIFICATION_ID) }
    }

    private fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, AgentControlActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

class AgentControlActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val orchestrator = AgentForegroundNotification.currentOrchestrator() ?: run {
            AgentForegroundNotification.dismiss(context)
            return
        }
        when (intent?.action) {
            AgentForegroundNotification.ACTION_PAUSE -> orchestrator.pauseTask()
            AgentForegroundNotification.ACTION_RESUME -> orchestrator.resumeTask()
            AgentForegroundNotification.ACTION_APPROVE -> orchestrator.confirmPendingAction(approved = true)
            AgentForegroundNotification.ACTION_EMERGENCY_STOP -> orchestrator.emergencyStop()
        }
    }
}
