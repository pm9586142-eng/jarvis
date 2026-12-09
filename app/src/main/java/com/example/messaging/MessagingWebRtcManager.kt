package com.example.messaging

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MessagingWebRtcManager(
    context: Context,
    private val repository: MessagingRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var callListener: ListenerRegistration? = null
    private var candidatesListener: ListenerRegistration? = null

    private val _activeCall = MutableStateFlow<CallSignalingSession?>(null)
    val activeCall: StateFlow<CallSignalingSession?> = _activeCall.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isVideoEnabled = MutableStateFlow(true)
    val isVideoEnabled: StateFlow<Boolean> = _isVideoEnabled.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private var localRenderer: VideoSink? = null
    private var remoteRenderer: VideoSink? = null
    private var remoteVideoTrack: VideoTrack? = null

    fun ensureInitialized(): EglBase.Context? {
        return try {
            if (eglBase == null) {
                eglBase = EglBase.create()
            }
            if (factory == null) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions()
                )
                val ctx = eglBase!!.eglBaseContext
                factory = PeerConnectionFactory.builder()
                    .setVideoEncoderFactory(DefaultVideoEncoderFactory(ctx, true, true))
                    .setVideoDecoderFactory(DefaultVideoDecoderFactory(ctx))
                    .createPeerConnectionFactory()
            }
            eglBase?.eglBaseContext
        } catch (e: Throwable) {
            Log.e(TAG, "WebRTC init error: ${e.message}")
            null
        }
    }

    fun attachVideoSinks(localSink: VideoSink?, remoteSink: VideoSink?) {
        localRenderer = localSink
        remoteRenderer = remoteSink
        localSink?.let { videoTrack?.addSink(it) }
        remoteSink?.let { remoteVideoTrack?.addSink(it) }
    }

    fun startOutgoingCall(
        conversation: MessagingConversation,
        callerName: String,
        calleeUid: String,
        calleeName: String,
        callType: CallType
    ) {
        val db = repository.firestore ?: return
        val myUid = repository.currentUid()
        if (myUid.isBlank()) return

        cleanupCallResources()
        _isMuted.value = false
        _isVideoEnabled.value = callType == CallType.VIDEO
        _isSpeakerOn.value = callType == CallType.VIDEO
        _callError.value = null
        configureAudioRouting(speaker = callType == CallType.VIDEO)

        scope.launch {
            try {
                ensureInitialized()
                val pc = createPeerConnection(conversation.id, callId = "", isCaller = true, myUid = myUid)
                    ?: throw IllegalStateException("Unable to initialize WebRTC peer connection.")
                peerConnection = pc

                setupLocalMedia(callType == CallType.VIDEO, pc)

                val callId = "call_${System.currentTimeMillis()}_${(1000..9999).random()}"
                val callRef = db.collection("conversations").document(conversation.id)
                    .collection("calls").document(callId)

                // Re-bind ICE callback to actual callId
                peerConnection?.close()
                cleanupMediaTracksOnly()
                val realPc = createPeerConnection(conversation.id, callId, isCaller = true, myUid = myUid)
                    ?: throw IllegalStateException("Unable to create WebRTC peer connection.")
                peerConnection = realPc
                setupLocalMedia(callType == CallType.VIDEO, realPc)

                val offer = createOfferSuspend(realPc)
                setLocalDescriptionSuspend(realPc, offer)

                val startedAt = System.currentTimeMillis()
                val session = CallSignalingSession(
                    id = callId,
                    conversationId = conversation.id,
                    callerUid = myUid,
                    callerName = callerName,
                    calleeUid = calleeUid,
                    calleeName = calleeName,
                    callType = callType,
                    status = CallStatus.RINGING,
                    offerSdp = offer.description,
                    startedAtMillis = startedAt
                )
                _activeCall.value = session

                callRef.set(
                    mapOf(
                        "conversationId" to conversation.id,
                        "callerUid" to myUid,
                        "callerName" to callerName.take(100),
                        "calleeUid" to calleeUid,
                        "calleeName" to calleeName.take(100),
                        "callType" to callType.name,
                        "status" to "RINGING",
                        "offerSdp" to offer.description.take(32000),
                        "startedAtMillis" to startedAt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                callListener = callRef.addSnapshotListener { snap, _ ->
                    if (snap == null || !snap.exists()) return@addSnapshotListener
                    val status = CallStatus.fromString(snap.getString("status"))
                    val answerSdp = snap.getString("answerSdp")
                    val endedAt = snap.getLong("endedAtMillis")
                    _activeCall.value = _activeCall.value?.copy(
                        status = status,
                        answerSdp = answerSdp,
                        endedAtMillis = endedAt
                    )
                    if (!answerSdp.isNullOrBlank() && realPc.remoteDescription == null) {
                        scope.launch {
                            runCatching {
                                setRemoteDescriptionSuspend(
                                    realPc,
                                    SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
                                )
                            }
                        }
                    }
                    if (status == CallStatus.DECLINED || status == CallStatus.ENDED || status == CallStatus.MISSED) {
                        cleanupCallResources()
                    }
                }

                candidatesListener = callRef.collection("answerCandidates")
                    .addSnapshotListener { snap, _ ->
                        snap?.documentChanges?.forEach { change ->
                            if (change.type == DocumentChange.Type.ADDED) {
                                val cand = change.document.getString("candidate").orEmpty()
                                val mid = change.document.getString("sdpMid") ?: "0"
                                val idx = (change.document.get("sdpMLineIndex") as? Number)?.toInt() ?: 0
                                if (cand.isNotBlank()) {
                                    realPc.addIceCandidate(IceCandidate(mid, idx, cand))
                                }
                            }
                        }
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Outgoing call failed: ${e.message}")
                _callError.value = e.message ?: "Unable to start call."
                cleanupCallResources()
            }
        }
    }

    fun acceptIncomingCall(call: CallSignalingSession) {
        val db = repository.firestore ?: return
        val myUid = repository.currentUid()
        if (myUid.isBlank()) return

        cleanupCallResources()
        _isMuted.value = false
        _isVideoEnabled.value = call.callType == CallType.VIDEO
        _isSpeakerOn.value = call.callType == CallType.VIDEO
        _callError.value = null
        configureAudioRouting(speaker = call.callType == CallType.VIDEO)

        scope.launch {
            try {
                ensureInitialized()
                val pc = createPeerConnection(call.conversationId, call.id, isCaller = false, myUid = myUid)
                    ?: throw IllegalStateException("Unable to initialize WebRTC peer connection.")
                peerConnection = pc
                setupLocalMedia(call.callType == CallType.VIDEO, pc)

                val offerSdp = call.offerSdp
                if (!offerSdp.isNullOrBlank()) {
                    setRemoteDescriptionSuspend(
                        pc,
                        SessionDescription(SessionDescription.Type.OFFER, offerSdp)
                    )
                }
                val answer = createAnswerSuspend(pc)
                setLocalDescriptionSuspend(pc, answer)

                val callRef = db.collection("conversations").document(call.conversationId)
                    .collection("calls").document(call.id)

                callRef.update(
                    mapOf(
                        "status" to "ACCEPTED",
                        "answerSdp" to answer.description.take(32000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                _activeCall.value = call.copy(status = CallStatus.ACCEPTED, answerSdp = answer.description)

                candidatesListener = callRef.collection("offerCandidates")
                    .addSnapshotListener { snap, _ ->
                        snap?.documentChanges?.forEach { change ->
                            if (change.type == DocumentChange.Type.ADDED) {
                                val cand = change.document.getString("candidate").orEmpty()
                                val mid = change.document.getString("sdpMid") ?: "0"
                                val idx = (change.document.get("sdpMLineIndex") as? Number)?.toInt() ?: 0
                                if (cand.isNotBlank()) {
                                    pc.addIceCandidate(IceCandidate(mid, idx, cand))
                                }
                            }
                        }
                    }

                callListener = callRef.addSnapshotListener { snap, _ ->
                    if (snap == null || !snap.exists()) return@addSnapshotListener
                    val status = CallStatus.fromString(snap.getString("status"))
                    _activeCall.value = _activeCall.value?.copy(status = status)
                    if (status == CallStatus.DECLINED || status == CallStatus.ENDED || status == CallStatus.MISSED) {
                        cleanupCallResources()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Accept incoming call failed: ${e.message}")
                _callError.value = e.message ?: "Unable to answer call."
                cleanupCallResources()
            }
        }
    }

    fun endOrDeclineCall(
        conversation: MessagingConversation?,
        call: CallSignalingSession,
        status: CallStatus,
        actorName: String
    ) {
        val db = repository.firestore
        cleanupCallResources()
        if (db == null || conversation == null) return

        scope.launch {
            runCatching {
                db.collection("conversations").document(conversation.id)
                    .collection("calls").document(call.id)
                    .update(
                        mapOf(
                            "status" to status.name,
                            "endedAtMillis" to System.currentTimeMillis(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()

                val durationSec = ((System.currentTimeMillis() - call.startedAtMillis) / 1000L).coerceAtLeast(0L)
                val label = when (status) {
                    CallStatus.DECLINED -> if (call.callType == CallType.VIDEO) "Video call declined" else "Voice call declined"
                    CallStatus.MISSED -> if (call.callType == CallType.VIDEO) "Missed video call" else "Missed voice call"
                    else -> "${if (call.callType == CallType.VIDEO) "Video" else "Voice"} call (${durationSec}s)"
                }
                repository.sendChatMessage(
                    conversation = conversation,
                    senderName = actorName,
                    type = MessagingMessageType.CALL_LOG,
                    text = label
                )
            }
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        audioTrack?.setEnabled(!next)
    }

    fun toggleVideoEnabled() {
        val next = !_isVideoEnabled.value
        _isVideoEnabled.value = next
        videoTrack?.setEnabled(next)
    }

    fun toggleSpeakerphone() {
        val next = !_isSpeakerOn.value
        _isSpeakerOn.value = next
        configureAudioRouting(next)
    }

    private fun configureAudioRouting(speaker: Boolean) {
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speaker
        }
    }

    private fun setupLocalMedia(includeVideo: Boolean, pc: PeerConnection) {
        val f = factory ?: return
        val audioSrc = f.createAudioSource(MediaConstraints())
        audioSource = audioSrc
        val aTrack = f.createAudioTrack("ARDAMSa0", audioSrc)
        aTrack.setEnabled(!_isMuted.value)
        audioTrack = aTrack
        pc.addTrack(aTrack, listOf("AM_AI_STREAM"))

        if (includeVideo) {
            val ctx = eglBase?.eglBaseContext ?: return
            val enumerator = Camera2Enumerator(appContext)
            val deviceNames = enumerator.deviceNames
            val front = deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: deviceNames.firstOrNull()
            if (front != null) {
                val capturer = enumerator.createCapturer(front, null)
                if (capturer != null) {
                    videoCapturer = capturer
                    val sth = SurfaceTextureHelper.create("AmAiCaptureThread", ctx)
                    surfaceTextureHelper = sth
                    val vSource = f.createVideoSource(capturer.isScreencast)
                    videoSource = vSource
                    capturer.initialize(sth, appContext, vSource.capturerObserver)
                    runCatching { capturer.startCapture(640, 480, 24) }
                    val vTrack = f.createVideoTrack("ARDAMSv0", vSource)
                    vTrack.setEnabled(_isVideoEnabled.value)
                    videoTrack = vTrack
                    localRenderer?.let { vTrack.addSink(it) }
                    pc.addTrack(vTrack, listOf("AM_AI_STREAM"))
                }
            }
        }
    }

    private fun createPeerConnection(
        conversationId: String,
        callId: String,
        isCaller: Boolean,
        myUid: String
    ): PeerConnection? {
        val f = factory ?: return null
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers)
        return f.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || callId.isBlank()) return
                val db = repository.firestore ?: return
                val subcol = if (isCaller) "offerCandidates" else "answerCandidates"
                scope.launch {
                    runCatching {
                        db.collection("conversations").document(conversationId)
                            .collection("calls").document(callId)
                            .collection(subcol)
                            .add(
                                mapOf(
                                    "senderUid" to myUid,
                                    "sdpMid" to (candidate.sdpMid ?: "0"),
                                    "sdpMLineIndex" to candidate.sdpMLineIndex,
                                    "candidate" to candidate.sdp,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    }
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? VideoTrack ?: return
                remoteVideoTrack = track
                remoteRenderer?.let { sink ->
                    scope.launch { track.addSink(sink) }
                }
            }

            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        })
    }

    private fun cleanupMediaTracksOnly() {
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        localRenderer?.let { runCatching { videoTrack?.removeSink(it) } }
        remoteRenderer?.let { runCatching { remoteVideoTrack?.removeSink(it) } }
        remoteVideoTrack = null
        runCatching { videoTrack?.dispose() }
        videoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { audioTrack?.dispose() }
        audioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
    }

    fun cleanupCallResources() {
        callListener?.remove()
        callListener = null
        candidatesListener?.remove()
        candidatesListener = null
        cleanupMediaTracksOnly()
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        _activeCall.value = null
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) am.mode = AudioManager.MODE_NORMAL
        }
    }

    fun release() {
        cleanupCallResources()
        runCatching { factory?.dispose() }
        factory = null
        runCatching { eglBase?.release() }
        eglBase = null
    }

    private suspend fun createOfferSuspend(pc: PeerConnection): SessionDescription =
        suspendCancellableCoroutine { cont ->
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp != null) cont.resume(sdp)
                    else cont.resumeWithException(IllegalStateException("Empty SDP offer"))
                }
                override fun onCreateFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Create offer failed"))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, MediaConstraints())
        }

    private suspend fun createAnswerSuspend(pc: PeerConnection): SessionDescription =
        suspendCancellableCoroutine { cont ->
            pc.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp != null) cont.resume(sdp)
                    else cont.resumeWithException(IllegalStateException("Empty SDP answer"))
                }
                override fun onCreateFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Create answer failed"))
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(err: String?) {}
            }, MediaConstraints())
        }

    private suspend fun setLocalDescriptionSuspend(pc: PeerConnection, sdp: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onSetFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Set local SDP failed"))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, sdp)
        }

    private suspend fun setRemoteDescriptionSuspend(pc: PeerConnection, sdp: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() { cont.resume(Unit) }
                override fun onSetFailure(err: String?) {
                    cont.resumeWithException(IllegalStateException(err ?: "Set remote SDP failed"))
                }
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
            }, sdp)
        }

    companion object {
        private const val TAG = "MessagingWebRtc"
    }
}
