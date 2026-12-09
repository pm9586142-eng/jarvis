import React, { useEffect, useRef, useState } from 'react';
import {
  Mic,
  MicOff,
  Phone,
  PhoneOff,
  Video,
  VideoOff,
} from 'lucide-react';
import { ActiveCallMediaStreams } from '../../services/webrtcCallService';
import { CallSignalingSession } from '../../types/messages';

interface CallOverlayModalProps {
  activeCall: CallSignalingSession | null;
  incomingCall: CallSignalingSession | null;
  streams: ActiveCallMediaStreams;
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

  useEffect(() => {
    if (localVideoRef.current && streams.localStream) {
      localVideoRef.current.srcObject = streams.localStream;
    }
  }, [streams.localStream]);

  useEffect(() => {
    if (remoteVideoRef.current && streams.remoteStream) {
      remoteVideoRef.current.srcObject = streams.remoteStream;
    }
    if (remoteAudioRef.current && streams.remoteStream) {
      remoteAudioRef.current.srcObject = streams.remoteStream;
    }
  }, [streams.remoteStream]);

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

  // Incoming ringing banner if not yet in an active call
  if (!activeCall && incomingCall) {
    return (
      <div
        data-testid="incoming-call-banner"
        className="fixed top-4 left-1/2 -translate-x-1/2 z-[70] w-[calc(100%-2rem)] max-w-md rounded-2xl bg-[#071022]/95 border border-cyan-400/60 shadow-[0_0_40px_rgba(0,229,255,0.3)] p-4 flex items-center justify-between gap-3 backdrop-blur-xl"
      >
        <div className="min-w-0">
          <p className="font-mono-hud text-[10px] font-bold text-[#00E5FF] tracking-widest">
            INCOMING AM AI {incomingCall.callType === 'VIDEO' ? 'VIDEO' : 'VOICE'} CALL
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
            className="w-11 h-11 rounded-full bg-emerald-500 hover:bg-emerald-400 text-white flex items-center justify-center cursor-pointer animate-pulse"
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

  return (
    <div
      data-testid="active-call-overlay"
      className="fixed inset-0 z-[70] bg-[#02050B]/95 backdrop-blur-xl flex flex-col items-center justify-between p-6"
    >
      <audio ref={remoteAudioRef} autoPlay playsInline className="hidden" />

      <div className="text-center space-y-1 pt-4">
        <p className="font-mono-hud text-xs text-[#00E5FF] tracking-[0.2em]">
          AM AI {activeCall.callType === 'VIDEO' ? 'VIDEO CALL' : 'VOICE CALL'}
        </p>
        <h2 className="font-display text-2xl font-bold text-white">{peerName}</h2>
        <p className="font-mono-hud text-xs text-slate-300">
          {activeCall.status === 'RINGING' ? 'Ringing...' : `${mins}:${secs} • Connected`}
        </p>
      </div>

      {activeCall.callType === 'VIDEO' ? (
        <div className="relative w-full max-w-3xl flex-1 my-4 rounded-2xl overflow-hidden bg-[#071326] border border-cyan-500/35">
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
            className="absolute bottom-4 right-4 w-36 sm:w-44 aspect-video rounded-xl object-cover border-2 border-[#00E5FF]/60 shadow-2xl bg-black"
          />
        </div>
      ) : (
        <div className="w-36 h-36 rounded-full bg-gradient-to-br from-[#00E5FF]/25 via-[#2F8BFF]/20 to-[#7C3AED]/30 border-2 border-[#00E5FF]/60 shadow-[0_0_50px_rgba(0,229,255,0.28)] flex items-center justify-center">
          <span className="font-display text-3xl font-black text-white">
            {peerName.slice(0, 2).toUpperCase()}
          </span>
        </div>
      )}

      <div className="flex items-center gap-4 pb-4">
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
              : 'bg-[#071326] border-cyan-500/40 text-white'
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
                : 'bg-[#071326] border-cyan-500/40 text-white'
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
          className="w-14 h-14 rounded-full bg-rose-500 hover:bg-rose-400 text-white flex items-center justify-center shadow-[0_0_24px_rgba(244,63,94,0.45)] cursor-pointer"
          aria-label="Hang up call"
        >
          <PhoneOff className="w-6 h-6" />
        </button>
      </div>
    </div>
  );
};
