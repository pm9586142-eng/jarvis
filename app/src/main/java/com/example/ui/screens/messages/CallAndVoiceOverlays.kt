package com.example.ui.screens.messages

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.messaging.CallConnectionHealth
import com.example.messaging.CallSignalingSession
import com.example.messaging.CallStatus
import com.example.messaging.CallType
import com.example.messaging.MessagingWebRtcManager
import com.example.messaging.PendingVoiceMessageDraft
import com.example.messaging.PhoneNumberUtils
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.LocalJarvisTokens
import com.example.ui.theme.SentinelEmerald
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallOverlayDialog(
    incomingCall: CallSignalingSession?,
    activeCall: CallSignalingSession?,
    myUid: String,
    webRtcManager: MessagingWebRtcManager,
    isMuted: Boolean,
    isVideoEnabled: Boolean,
    isSpeakerOn: Boolean,
    callError: String?,
    onAcceptIncoming: () -> Unit,
    onDeclineIncoming: () -> Unit,
    onEndActiveCall: () -> Unit
) {
    val session = activeCall ?: incomingCall ?: return
    val isIncomingRinging = activeCall == null && incomingCall != null
    val context = LocalContext.current
    val connectionHealth by webRtcManager.connectionHealth.collectAsState()

    var elapsedSeconds by remember(session.id) { mutableLongStateOf(0L) }
    var permissionDeniedNote by remember(session.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(session.id, session.status) {
        if (session.status == CallStatus.ACCEPTED) {
            val start = System.currentTimeMillis()
            while (true) {
                elapsedSeconds = (System.currentTimeMillis() - start) / 1000L
                delay(1000L)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true
        val camOk = session.callType != CallType.VIDEO || grants[Manifest.permission.CAMERA] == true
        if (micOk && camOk && isIncomingRinging) {
            permissionDeniedNote = null
            onAcceptIncoming()
        } else if (!micOk || !camOk) {
            permissionDeniedNote = "Microphone / Camera permission is required to answer this call."
        }
    }

    val peerName = if (session.callerUid == myUid) session.calleeName else session.callerName
    val statusLabel = when {
        isIncomingRinging -> if (session.callType == CallType.VIDEO) "Incoming AM AI Video Call" else "Incoming AM AI Voice Call"
        session.status == CallStatus.RINGING -> "Ringing..."
        session.status == CallStatus.ACCEPTED && connectionHealth == CallConnectionHealth.RECONNECTING ->
            "Reconnecting... • ${PhoneNumberUtils.formatCallDuration(elapsedSeconds)}"
        session.status == CallStatus.ACCEPTED -> PhoneNumberUtils.formatCallDuration(elapsedSeconds)
        else -> session.status.name
    }

    val emeraldPrimary = Color(0xFF00A884)
    val darkCallBg = Color(0xFF061317)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(darkCallBg)
                .testTag("call_overlay_dialog"),
            color = darkCallBg
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!isIncomingRinging && session.callType == CallType.VIDEO) {
                    val eglContext = remember { webRtcManager.ensureInitialized() }
                    var remoteView by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
                    var localView by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                eglContext?.let { init(it, null) }
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setEnableHardwareScaler(true)
                                remoteView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                eglContext?.let { init(it, null) }
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                localView = this
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .size(width = 112.dp, height = 158.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, emeraldPrimary.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                    )

                    LaunchedEffect(localView, remoteView) {
                        if (localView != null || remoteView != null) {
                            webRtcManager.attachVideoSinks(localView, remoteView)
                        }
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            webRtcManager.attachVideoSinks(null, null)
                            runCatching { localView?.release() }
                            runCatching { remoteView?.release() }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 36.dp)
                    ) {
                        if (isIncomingRinging || session.callType != CallType.VIDEO || !isVideoEnabled) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(CircleShape)
                                    .background(emeraldPrimary.copy(alpha = 0.24f))
                                    .border(2.dp, emeraldPrimary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = peerName.take(2).uppercase().ifBlank { "AM" },
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Text(
                            text = peerName.ifBlank { "AM AI User" },
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (connectionHealth) {
                                            CallConnectionHealth.CONNECTED -> Color(0xFF22C55E)
                                            CallConnectionHealth.RECONNECTING -> Color(0xFFF59E0B)
                                            CallConnectionHealth.FAILED -> AlertCrimson
                                            else -> emeraldPrimary
                                        }
                                    )
                            )
                            Text(
                                text = statusLabel,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        val displayedErr = permissionDeniedNote ?: callError
                        if (!displayedErr.isNullOrBlank()) {
                            Text(text = displayedErr, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                        }
                    }

                    if (isIncomingRinging) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 32.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Button(
                                onClick = onDeclineIncoming,
                                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("decline_call_btn")
                            ) {
                                Icon(Icons.Default.CallEnd, contentDescription = "Decline Call", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Button(
                                onClick = {
                                    val needsMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                                    val needsCam = session.callType == CallType.VIDEO && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                                    if (needsMic || needsCam) {
                                        val reqs = buildList {
                                            if (needsMic) add(Manifest.permission.RECORD_AUDIO)
                                            if (needsCam) add(Manifest.permission.CAMERA)
                                        }.toTypedArray()
                                        permissionLauncher.launch(reqs)
                                    } else {
                                        onAcceptIncoming()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = emeraldPrimary),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("accept_call_btn")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Accept Call", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 28.dp)
                                .clip(RoundedCornerShape(32.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { webRtcManager.toggleMute() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(if (isMuted) AlertCrimson.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = "Toggle Microphone",
                                    tint = Color.White
                                )
                            }

                            IconButton(
                                onClick = { webRtcManager.toggleSpeakerphone() },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(if (isSpeakerOn) emeraldPrimary.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Toggle Speakerphone",
                                    tint = Color.White
                                )
                            }

                            if (session.callType == CallType.VIDEO) {
                                IconButton(
                                    onClick = { webRtcManager.toggleVideoEnabled() },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(if (!isVideoEnabled) AlertCrimson.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f))
                                ) {
                                    Icon(
                                        imageVector = if (isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                        contentDescription = "Toggle Camera",
                                        tint = Color.White
                                    )
                                }

                                IconButton(
                                    onClick = { webRtcManager.switchCamera() },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .testTag("switch_camera_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cameraswitch,
                                        contentDescription = "Switch Camera",
                                        tint = Color.White
                                    )
                                }
                            }

                            Button(
                                onClick = onEndActiveCall,
                                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(60.dp)
                                    .testTag("end_call_btn")
                            ) {
                                Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceConfirmMessageBanner(
    draft: PendingVoiceMessageDraft,
    onConfirmSend: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalJarvisTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surfaceBg.copy(alpha = 0.97f))
            .border(1.5.dp, tokens.accentBright.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("voice_confirm_message_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.RecordVoiceOver,
                contentDescription = null,
                tint = tokens.accentBright,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.messages_voice_confirm_title),
                color = tokens.accentBright,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Recipient: ${draft.recipientName}",
            color = tokens.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "\"${draft.messageText}\"",
            color = tokens.textPrimary,
            fontSize = 12.5.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("voice_confirm_cancel_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.messages_voice_confirm_cancel))
            }
            Button(
                onClick = onConfirmSend,
                colors = ButtonDefaults.buttonColors(containerColor = SentinelEmerald),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("voice_confirm_send_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.messages_voice_confirm_send), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
