package com.example.phone

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Base64
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

/**
 * Foreground Service managing explicit-consent MediaProjection screen capture.
 * Captures real screen frames, handles rotation & stop triggers cleanly, and streams
 * scaled JPEG frames to PhoneBridgeManager for desktop live viewing.
 */
class ScreenMirrorService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameSentAtMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopMirroringInternal()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_MIRROR) {
            stopMirroringInternal()
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            _isMirroring.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        promoteToForeground()
        startMediaProjection(resultCode, resultData)
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (_isMirroring.value && mediaProjection != null) {
            rebuildVirtualDisplay()
        }
    }

    override fun onDestroy() {
        stopMirroringInternal()
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.phone_mirror_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, ScreenMirrorService::class.java).apply { action = ACTION_STOP_MIRROR },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.phone_mirror_notif_title))
            .setContentText(getString(R.string.phone_mirror_notif_body))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.phone_mirror_stop_action), stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startMediaProjection(resultCode: Int, data: Intent) {
        stopMirroringInternal()
        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, data) ?: run {
                _isMirroring.value = false
                errorSink?.invoke("Android MediaProjection session unavailable.")
                stopSelf()
                return
            }

            val thread = HandlerThread("AMScreenCaptureThread").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler
            mediaProjection = projection

            projection.registerCallback(projectionCallback, handler)
            rebuildVirtualDisplay()
            _isMirroring.value = true
        } catch (e: Exception) {
            stopMirroringInternal()
            _isMirroring.value = false
            errorSink?.invoke("Unable to start screen capture: ${e.message ?: "permission expired"}")
            stopSelf()
        }
    }

    @SuppressLint("WrongConstant")
    private fun rebuildVirtualDisplay() {
        val projection = mediaProjection ?: return
        val handler = captureHandler ?: return

        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null

        val metrics = resources.displayMetrics
        val srcW = metrics.widthPixels.coerceAtLeast(360)
        val srcH = metrics.heightPixels.coerceAtLeast(640)
        val scale = (MAX_CAPTURE_LONG_EDGE.toFloat() / maxOf(srcW, srcH).toFloat()).coerceAtMost(1.0f)
        val targetW = (srcW * scale).toInt().coerceAtLeast(240)
        val targetH = (srcH * scale).toInt().coerceAtLeast(320)
        val dpi = metrics.densityDpi.coerceAtLeast(160)

        val reader = ImageReader.newInstance(targetW, targetH, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            val now = System.currentTimeMillis()
            var image: android.media.Image? = null
            try {
                image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                if (com.example.agent.observation.LiveFrameStreamer.isPausedSensitive()) {
                    com.example.agent.observation.LiveFrameStreamer.recordSensitiveFrameSkipped()
                    return@setOnImageAvailableListener
                }
                val streamerAllows = com.example.agent.observation.LiveFrameStreamer.shouldCaptureNow(now)
                val sinkReady = frameSink != null && (now - lastFrameSentAtMs >= MIN_FRAME_INTERVAL_MS)
                if (!streamerAllows && !sinkReady) {
                    return@setOnImageAvailableListener
                }
                val planes = image.planes
                if (planes.isEmpty()) return@setOnImageAvailableListener
                val buffer = planes[0].buffer
                val pixelStride = planes[0].pixelStride
                val rowStride = planes[0].rowStride
                if (pixelStride <= 0 || rowStride <= 0) return@setOnImageAvailableListener
                val rowPadding = (rowStride - pixelStride * targetW).coerceAtLeast(0)
                val rawBitmap = Bitmap.createBitmap(
                    targetW + rowPadding / pixelStride,
                    targetH,
                    Bitmap.Config.ARGB_8888
                )
                rawBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (rawBitmap.width != targetW) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, targetW, targetH).also {
                        rawBitmap.recycle()
                    }
                } else {
                    rawBitmap
                }
                val stream = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, 64, stream)
                val bytes = stream.toByteArray()
                cropped.recycle()
                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                lastFrameSentAtMs = now
                val snap = com.example.agent.observation.LiveFrameStreamer.onFrameCaptured(
                    jpegBytes = bytes,
                    width = targetW,
                    height = targetH,
                    base64Jpeg = base64,
                    nowMs = now
                )
                if (snap != null) {
                    frameSink?.invoke(base64, targetW, targetH)
                }
            } catch (_: Exception) {
                // Ignore transient capture buffer / concurrent reader close error
            } finally {
                runCatching { image?.close() }
            }
        }, handler)

        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "AM_AI_ScreenMirror",
            targetW,
            targetH,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    private fun stopMirroringInternal() {
        _isMirroring.value = false
        com.example.agent.observation.LiveFrameStreamer.onStreamingStopped()
        val currentDisplay = virtualDisplay
        virtualDisplay = null
        runCatching { currentDisplay?.release() }

        val currentReader = imageReader
        imageReader = null
        runCatching { currentReader?.close() }

        val currentProjection = mediaProjection
        mediaProjection = null
        runCatching {
            currentProjection?.unregisterCallback(projectionCallback)
            currentProjection?.stop()
        }

        val currentThread = captureThread
        captureThread = null
        captureHandler = null
        runCatching { currentThread?.quitSafely() }
    }

    companion object {
        const val CHANNEL_ID = "am_ai_screen_mirror_channel"
        const val NOTIFICATION_ID = 7401
        const val ACTION_START_MIRROR = "com.example.phone.ACTION_START_MIRROR"
        const val ACTION_STOP_MIRROR = "com.example.phone.ACTION_STOP_MIRROR"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val MAX_CAPTURE_LONG_EDGE = 640
        private const val MIN_FRAME_INTERVAL_MS = 140L

        private val _isMirroring = MutableStateFlow(false)
        val isMirroring: StateFlow<Boolean> = _isMirroring.asStateFlow()

        @Volatile
        var frameSink: ((base64Jpeg: String, width: Int, height: Int) -> Unit)? = null

        @Volatile
        var errorSink: ((message: String) -> Unit)? = null

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenMirrorService::class.java).apply {
                action = ACTION_START_MIRROR
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            _isMirroring.value = false
            com.example.agent.observation.LiveFrameStreamer.onStreamingStopped()
            val stopIntent = Intent(context, ScreenMirrorService::class.java).apply {
                action = ACTION_STOP_MIRROR
            }
            val delivered = runCatching { context.startService(stopIntent) != null }.getOrDefault(false)
            if (!delivered) {
                runCatching {
                    context.stopService(Intent(context, ScreenMirrorService::class.java))
                }
            }
        }
    }
}
