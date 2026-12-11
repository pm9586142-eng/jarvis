import React, { useEffect, useRef, useState } from 'react';
import {
  Maximize2,
  Mic,
  MicOff,
  Minimize2,
  Phone,
  PhoneOff,
  Video,
  VideoOff,
  Wifi,
} from 'lucide-react';
import {
  ActiveCallMediaStreams,
  WebRtcConnectionHealth,
} from '../../services/webrtcCallService';
import { CallSignalingSession } from '../../types/messages';

interface CallOverlayModalProps {
  activeCall: CallSignalingSession | null;
  incomingCall: CallSignalingSession | null;
  streams: ActiveCallMediaStreams;
  connectionHealth?: WebRtcConnectionHealth;
  myUid: string;
  onAcceptIncoming: (call: CallSignalingSession) => void;
  onDeclineIncoming: (call: CallSignalingSession) => void;
  onEndCall: (call: CallSignalingSession) => void;
  onToggleMute: (muted: boolean) => void;
  onToggleCamera: (enabled: boolean) => void;
}

export const CallOverlayModal: React.FC<CallOverlayModalProps> = ({
  activeCall,
  incomingCall,
  streams,
  connectionHealth = 'connecting',
  myUid,
  onAcceptIncoming,
  onDeclineIncoming,
  onEndCall,
  onToggleMute,
  onToggleCamera,
}) => {
  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteAudioRef = useRef<HTMLAudioElement | null>(null);

  const [muted, setMuted] = useState(false);
  const [cameraOn, setCameraOn] = useState(true);
  const [elapsedSec, setElapsedSec] = useState(0);
  const [expanded, setExpanded] = useState(false);

  useEffect(() => {
    if (localVideoRef.current && streams.localStream) {
      localVideoRef.current.srcObject = streams.localStream;
    }
  }, [streams.localStream, expanded]);

  useEffect(() => {
    if (remoteVideoRef.current && streams.remoteStream) {
      remoteVideoRef.current.srcObject = streams.remoteStream;
    }
    if (remoteAudioRef.current && streams.remoteStream) {
      remoteAudioRef.current.srcObject = streams.remoteStream;
    }
  }, [streams.remoteStream, expanded]);

  useEffect(() => {
    if (!activeCall || activeCall.status !== 'ACCEPTED') {
      setElapsedSec(0);
      return;
    }
    const timer = window.setInterval(() => {
      setElapsedSec((prev) => prev + 1);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [activeCall]);

  useEffect(() => {
    if (!activeCall) {
      setMuted(false);
      setCameraOn(true);
      setExpanded(false);
    }
  }, [activeCall]);

  // Incoming call notification banner
  if (!activeCall && incomingCall) {
    return (
      <div
        data-testid="incoming-call-banner"
        className="fixed top-4 right-4 z-[70] w-[calc(100%-2rem)] max-w-sm rounded-2xl bg-[#0B1E22]/95 border border-[#00A884]/60 shadow-[0_10px_40px_rgba(0,168,132,0.3)] p-4 flex items-center justify-between gap-3 backdrop-blur-xl"
      >
        <div className="min-w-0">
          <p className="text-[10px] font-bold uppercase tracking-widest text-[#00E676]">
            Incoming AM AI {incomingCall.callType === 'VIDEO' ? 'Video' : 'Voice'} Call
          </p>
          <p className="text-sm font-bold text-white truncate mt-0.5">
            {incomingCall.callerName}
          </p>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            data-testid="decline-call-btn"
            onClick={() => onDeclineIncoming(incomingCall)}
            className="w-11 h-11 rounded-full bg-rose-500 hover:bg-rose-400 text-white flex items-center justify-center cursor-pointer"
            aria-label="Decline call"
          >
            <PhoneOff className="w-5 h-5" />
          </button>
          <button
            type="button"
            data-testid="accept-call-btn"
            onClick={() => onAcceptIncoming(incomingCall)}
            className="w-11 h-11 rounded-full bg-[#00A884] hover:bg-[#029877] text-white flex items-center justify-center cursor-pointer animate-pulse"
            aria-label="Accept call"
          >
            {incomingCall.callType === 'VIDEO' ? (
              <Video className="w-5 h-5" />
            ) : (
              <Phone className="w-5 h-5" />
            )}
          </button>
        </div>
      </div>
    );
  }

  if (!activeCall) return null;

  const peerName =
    activeCall.callerUid === myUid ? activeCall.calleeName : activeCall.callerName;
  const mins = String(Math.floor(elapsedSec / 60)).padStart(2, '0');
  const secs = String(elapsedSec % 60).padStart(2, '0');
  const statusBadge =
    activeCall.status === 'RINGING'
      ? 'Ringing...'
      : connectionHealth === 'reconnecting'
        ? 'Reconnecting...'
        : `${mins}:${secs}`;

  // Expanded fullscreen video/audio overlay
  if (expanded) {
    return (
      <div
        data-testid="active-call-overlay"
        className="fixed inset-0 z-[70] bg-[#041114]/95 backdrop-blur-xl flex flex-col items-center justify-between p-6"
      >
        <audio ref={remoteAudioRef} autoPlay playsInline className="hidden" />

        <div className="w-full max-w-4xl flex items-center justify-between">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-widest text-[#00A884]">
              AM AI {activeCall.callType === 'VIDEO' ? 'Video Call' : 'Voice Call'}
            </p>
            <h2 className="text-xl font-bold text-white">{peerName}</h2>
            <p className="text-xs text-slate-300 flex items-center gap-1.5 mt-0.5">
              <span className="w-2 h-2 rounded-full bg-[#00E676] animate-pulse" />
              <span>{statusBadge}</span>
            </p>
          </div>
          <button
            type="button"
            onClick={() => setExpanded(false)}
            aria-label="Dock video call window"
            className="w-10 h-10 rounded-xl bg-white/10 hover:bg-white/20 text-white flex items-center justify-center cursor-pointer"
          >
            <Minimize2 className="w-4 h-4" />
          </button>
        </div>

        {activeCall.callType === 'VIDEO' ? (
          <div className="relative w-full max-w-4xl flex-1 my-4 rounded-2xl overflow-hidden bg-[#08171A] border border-emerald-500/35">
            <video
              ref={remoteVideoRef}
              autoPlay
              playsInline
              className="w-full h-full object-cover"
            />
            <video
              ref={localVideoRef}
              autoPlay
              muted
              playsInline
              className="absolute bottom-4 right-4 w-40 aspect-video rounded-xl object-cover border-2 border-[#00A884] shadow-2xl bg-black"
            />
          </div>
        ) : (
          <div className="w-36 h-36 rounded-full bg-[#00A884]/20 border-2 border-[#00A884] shadow-[0_0_50px_rgba(0,168,132,0.3)] flex items-center justify-center">
            <span className="text-3xl font-black text-white">
              {peerName.slice(0, 2).toUpperCase()}
            </span>
          </div>
        )}

        <div className="flex items-center gap-4 pb-2">
          <button
            type="button"
            onClick={() => {
              const next = !muted;
              setMuted(next);
              onToggleMute(next);
            }}
            className={`w-12 h-12 rounded-full flex items-center justify-center border cursor-pointer ${
              muted
                ? 'bg-amber-500/25 border-amber-400 text-amber-200'
                : 'bg-white/10 border-white/20 text-white'
            }`}
            aria-label={muted ? 'Unmute microphone' : 'Mute microphone'}
          >
            {muted ? <MicOff className="w-5 h-5" /> : <Mic className="w-5 h-5" />}
          </button>

          {activeCall.callType === 'VIDEO' && (
            <button
              type="button"
              onClick={() => {
                const next = !cameraOn;
                setCameraOn(next);
                onToggleCamera(next);
              }}
              className={`w-12 h-12 rounded-full flex items-center justify-center border cursor-pointer ${
                !cameraOn
                  ? 'bg-amber-500/25 border-amber-400 text-amber-200'
                  : 'bg-white/10 border-white/20 text-white'
              }`}
              aria-label={cameraOn ? 'Turn off camera' : 'Turn on camera'}
            >
              {cameraOn ? <Video className="w-5 h-5" /> : <VideoOff className="w-5 h-5" />}
            </button>
          )}

          <button
            type="button"
            data-testid="hangup-call-btn"
            onClick={() => onEndCall(activeCall)}
            className="w-14 h-14 rounded-full bg-rose-500 hover:bg-rose-400 text-white flex items-center justify-center shadow-lg cursor-pointer"
            aria-label="Hang up call"
          >
            <PhoneOff className="w-6 h-6" />
          </button>
        </div>
      </div>
    );
  }

  // Docked floating PiP card matching AM AI Neon Video Chat design
  return (
    <div
      data-testid="active-call-overlay"
      className="fixed top-20 right-5 z-[65] w-[290px] sm:w-[320px] rounded-2xl overflow-hidden bg-[#08171A] border border-emerald-500/45 shadow-[0_16px_50px_rgba(0,0,0,0.65)]"
    >
      <audio ref={remoteAudioRef} autoPlay playsInline className="hidden" />

      <div className="relative aspect-[4/4.2] bg-[#041013] flex items-center justify-center">
        {activeCall.callType === 'VIDEO' ? (
          <video
            ref={remoteVideoRef}
            autoPlay
            playsInline
            className="w-full h-full object-cover"
          />
        ) : (
          <div className="flex flex-col items-center gap-2">
            <div className="w-20 h-20 rounded-full bg-[#00A884]/25 border-2 border-[#00A884] flex items-center justify-center text-xl font-bold text-white">
              {peerName.slice(0, 2).toUpperCase()}
            </div>
            <p className="text-sm font-semibold text-white">{peerName}</p>
          </div>
        )}

        {activeCall.callType === 'VIDEO' && (
          <video
            ref={localVideoRef}
            autoPlay
            muted
            playsInline
            className="absolute bottom-16 right-3 w-20 aspect-video rounded-lg object-cover border border-white/40 bg-black shadow-lg"
          />
        )}

        {/* Top Bar inside docked window */}
        <div className="absolute top-3 inset-x-3 flex items-center justify-between">
          <div className="px-2.5 py-1 rounded-full bg-black/55 backdrop-blur-md flex items-center gap-1.5 text-[11px] font-semibold text-white">
            <span
              className={`w-2 h-2 rounded-full ${
                connectionHealth === 'reconnecting'
                  ? 'bg-amber-400 animate-ping'
                  : 'bg-[#00E676]'
              }`}
            />
            <span>{statusBadge}</span>
          </div>
          <button
            type="button"
            onClick={() => setExpanded(true)}
            aria-label="Expand call fullscreen"
            className="w-8 h-8 rounded-lg bg-black/55 hover:bg-black/75 text-white flex items-center justify-center cursor-pointer"
          >
            <Maximize2 className="w-3.5 h-3.5" />
          </button>
        </div>

        {connectionHealth === 'reconnecting' && (
          <div className="absolute top-12 left-1/2 -translate-x-1/2 px-2.5 py-1 rounded-full bg-amber-500/90 text-black text-[10px] font-bold flex items-center gap-1">
            <Wifi className="w-3 h-3" /> Reconnecting
          </div>
        )}

        {/* Bottom Controls */}
        <div className="absolute bottom-3 inset-x-3 flex items-center justify-center gap-3">
          <button
            type="button"
            onClick={() => {
              const next = !muted;
              setMuted(next);
              onToggleMute(next);
            }}
            className={`w-10 h-10 rounded-full flex items-center justify-center backdrop-blur-md cursor-pointer ${
              muted ? 'bg-amber-500 text-black' : 'bg-black/60 text-white hover:bg-black/80'
            }`}
            aria-label={muted ? 'Unmute microphone' : 'Mute microphone'}
          >
            {muted ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
          </button>

          {activeCall.callType === 'VIDEO' && (
            <button
              type="button"
              onClick={() => {
                const next = !cameraOn;
                setCameraOn(next);
                onToggleCamera(next);
              }}
              className={`w-10 h-10 rounded-full flex items-center justify-center backdrop-blur-md cursor-pointer ${
                !cameraOn ? 'bg-amber-500 text-black' : 'bg-black/60 text-white hover:bg-black/80'
              }`}
              aria-label={cameraOn ? 'Turn off camera' : 'Turn on camera'}
            >
              {cameraOn ? <Video className="w-4 h-4" /> : <VideoOff className="w-4 h-4" />}
            </button>
          )}

          <button
            type="button"
            data-testid="hangup-call-btn"
            onClick={() => onEndCall(activeCall)}
            className="w-11 h-11 rounded-full bg-rose-500 hover:bg-rose-400 text-white flex items-center justify-center shadow-lg cursor-pointer"
            aria-label="Hang up call"
          >
            <PhoneOff className="w-4 h-4" />
          </button>
        </div>
      </div>
    </div>
  );
};
