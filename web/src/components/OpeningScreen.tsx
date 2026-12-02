import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Check,
  LayoutDashboard,
  Mic,
  MicOff,
  MonitorSmartphone,
  Smartphone,
  Volume2,
  X,
} from 'lucide-react';
import {
  buildPersonalizedGreeting,
} from '../services/authClient';
import {
  parseDashboardPermissionReply,
} from '../services/jarvisCommandRegistry.js';
import { AmAiUserProfile, BrowserTelemetry, ConnectionState, LanguageCode } from '../types/jarvis';
import { OrangeGoldenReactor, OrangeReactorState } from './OrangeGoldenReactor';
import { PhoneBridgeSessionSummary } from '../services/phoneBridgeClient';

export const STARTUP_DASHBOARD_GREETING =
  'Hello Sir, welcome back. Shall I open your AM AI Dashboard?';

type StartupPromptPhase = 'booting' | 'speaking_greeting' | 'awaiting_single_reply' | 'idle';

interface OpeningScreenProps {
  telemetry?: BrowserTelemetry;
  connectionState?: ConnectionState;
  startupAnimationMode?: 'full' | 'short' | 'off';
  language: LanguageCode;
  reducedMotion: boolean;
  isListening: boolean;
  isSpeaking: boolean;
  isThinking: boolean;
  audioLevel: number;
  transcript: string;
  lastCommandFeedback: string | null;
  phoneSession: PhoneBridgeSessionSummary | null;
  phoneConnectionStatus: 'disconnected' | 'waiting_pair' | 'connected' | 'reconnecting';
  onSpeakStartupGreeting: (text: string, onDone: (spoken: boolean) => void) => void;
  onStartSingleReplyListen: (options: {
    onDecision: (decision: 'YES' | 'NO' | 'SILENCE') => void;
  }) => void;
  onActivateVoiceCommand: () => void;
  onStopVoiceCommand: () => void;
  onOpenPhonePanel: () => void;
  onInitialize: (unlockAudio?: boolean) => void;
  onStayIdle?: () => void;
  currentUser?: AmAiUserProfile | null;
  personalizedGreeting?: string | null;
  onOpenAuthModal?: () => void;
}

export const OpeningScreen: React.FC<OpeningScreenProps> = ({
  startupAnimationMode = 'full',
  reducedMotion,
  isListening,
  isSpeaking,
  isThinking,
  audioLevel,
  transcript,
  lastCommandFeedback,
  phoneSession,
  phoneConnectionStatus,
  onSpeakStartupGreeting,
  onStartSingleReplyListen,
  onActivateVoiceCommand,
  onStopVoiceCommand,
  onOpenPhonePanel,
  onInitialize,
  onStayIdle,
  currentUser = null,
  personalizedGreeting = null,
  onOpenAuthModal,
}) => {
  const effectiveGreeting =
    personalizedGreeting ||
    (currentUser ? buildPersonalizedGreeting(currentUser, false) : STARTUP_DASHBOARD_GREETING);
  const skipBoot = reducedMotion || startupAnimationMode === 'off';
  const [phase, setPhase] = useState<StartupPromptPhase>(() =>
    skipBoot ? 'speaking_greeting' : 'booting'
  );
  const [showPermissionPrompt, setShowPermissionPrompt] = useState(true);
  const [needsAudioTapHint, setNeedsAudioTapHint] = useState(false);
  const [wakeWordActive, setWakeWordActive] = useState(false);
  const hasAttemptedStartupRef = useRef(false);
  const userDecidedRef = useRef(false);

  const settleCalmIdle = useCallback(
    (hidePrompt = false) => {
      if (hidePrompt) {
        setShowPermissionPrompt(false);
      }
      setPhase('idle');
      onStayIdle?.();
    },
    [onStayIdle]
  );

  const handleYesOpenDashboard = useCallback(() => {
    userDecidedRef.current = true;
    setPhase('idle');
    onInitialize(true);
  }, [onInitialize]);

  const handleNoStayHere = useCallback(() => {
    userDecidedRef.current = true;
    settleCalmIdle(true);
  }, [settleCalmIdle]);

  // Trigger startup sequence ONCE: Boot glow -> Speak Greeting -> Single Reply Window -> Calm Idle on Silence
  useEffect(() => {
    if (hasAttemptedStartupRef.current) return;
    const bootDelayMs = skipBoot ? 80 : startupAnimationMode === 'short' ? 350 : 750;

    const timer = window.setTimeout(() => {
      if (hasAttemptedStartupRef.current || userDecidedRef.current) return;
      hasAttemptedStartupRef.current = true;
      setPhase('speaking_greeting');

      onSpeakStartupGreeting(effectiveGreeting, (spokenOk) => {
        if (userDecidedRef.current) return;
        if (!spokenOk) {
          setNeedsAudioTapHint(true);
        }
        // Single reply listening window (English, Hindi, Hinglish)
        setPhase('awaiting_single_reply');
        onStartSingleReplyListen({
          onDecision: (decision) => {
            if (userDecidedRef.current) return;
            if (decision === 'YES') {
              handleYesOpenDashboard();
            } else if (decision === 'NO') {
              handleNoStayHere();
            } else {
              // Silence / timeout: DO NOT open dashboard, DO NOT repeat, enter calm idle
              settleCalmIdle(false);
            }
          },
        });
      });
    }, bootDelayMs);

    return () => window.clearTimeout(timer);
  }, [
    skipBoot,
    startupAnimationMode,
    effectiveGreeting,
    onSpeakStartupGreeting,
    onStartSingleReplyListen,
    handleYesOpenDashboard,
    handleNoStayHere,
    settleCalmIdle,
  ]);

  // Evaluate live transcript during permission prompt if typed/spoken externally
  useEffect(() => {
    if (phase !== 'awaiting_single_reply' || !transcript.trim() || userDecidedRef.current) return;
    const decision = parseDashboardPermissionReply(transcript);
    if (decision === 'YES') {
      handleYesOpenDashboard();
    } else if (decision === 'NO') {
      handleNoStayHere();
    }
  }, [phase, transcript, handleYesOpenDashboard, handleNoStayHere]);

  const reactorState: OrangeReactorState =
    phase === 'booting'
      ? 'BOOT'
      : isSpeaking
        ? 'SPEAKING'
        : isListening
          ? 'LISTENING'
          : isThinking
            ? 'THINKING'
            : 'IDLE';

  const statusLabel =
    phase === 'booting'
      ? 'IGNITING AM AI CORE'
      : isSpeaking
        ? 'AM AI SPEAKING'
        : isListening
          ? phase === 'awaiting_single_reply'
            ? 'LISTENING FOR YES / NO'
            : 'LISTENING — SPEAK COMMAND'
          : isThinking
            ? 'PROCESSING COMMAND'
            : wakeWordActive
              ? 'CALM IDLE • SAY "HEY AM AI"'
              : 'CALM IDLE • READY';

  const handleReactorTap = () => {
    if (needsAudioTapHint) {
      setNeedsAudioTapHint(false);
      onSpeakStartupGreeting(effectiveGreeting, () => {
        if (!userDecidedRef.current) {
          setPhase('idle');
        }
      });
      return;
    }
    if (isListening || isSpeaking) {
      onStopVoiceCommand();
    } else {
      setWakeWordActive(true);
      onActivateVoiceCommand();
    }
  };

  return (
    <div
      data-testid="jarvis-startup-screen"
      className="relative min-h-screen w-full bg-black text-amber-50 flex flex-col justify-between overflow-hidden select-none"
    >
      {/* Subtle Ambient Golden Backdrop Glow */}
      <div className="pointer-events-none fixed inset-0 flex items-center justify-center">
        <div
          className={`w-[540px] h-[540px] rounded-full bg-amber-500/10 blur-[140px] transition-opacity duration-1000 ${
            phase === 'booting' ? 'opacity-20' : 'opacity-80'
          }`}
        />
      </div>

      {/* Minimal Top Bar — Zero Clutter */}
      <header className="relative z-10 flex items-center justify-between px-4 sm:px-8 pt-4 sm:pt-5">
        <div className="flex items-center gap-2.5">
          <span
            className={`w-2 h-2 rounded-full ${
              phoneConnectionStatus === 'connected' ? 'bg-emerald-400 shadow-[0_0_8px_#34d399]' : 'bg-amber-400'
            }`}
          />
          <span className="font-mono-hud text-[11px] tracking-[0.24em] text-amber-200/85 uppercase">
            AM AI • JARVIS
          </span>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onOpenPhonePanel}
            data-testid="startup-connect-phone-btn"
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full border font-mono-hud text-[11px] transition-colors cursor-pointer min-h-[38px] ${
              phoneConnectionStatus === 'connected'
                ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-200'
                : 'bg-amber-500/10 border-amber-400/35 text-amber-200 hover:bg-amber-500/20'
            }`}
          >
            {phoneSession?.mirroringActive ? (
              <MonitorSmartphone className="w-3.5 h-3.5" />
            ) : (
              <Smartphone className="w-3.5 h-3.5" />
            )}
            <span>
              {phoneConnectionStatus === 'connected'
                ? phoneSession?.deviceName || 'Phone Connected'
                : 'Connect Phone'}
            </span>
          </button>

          {onOpenAuthModal && (
            <button
              type="button"
              onClick={onOpenAuthModal}
              data-testid="startup-auth-btn"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full border border-amber-400/35 bg-black/70 text-amber-200 hover:bg-amber-500/15 font-mono-hud text-[11px] cursor-pointer min-h-[38px]"
            >
              <span>{currentUser ? currentUser.displayName.split(' ')[0] : 'Sign In'}</span>
            </button>
          )}

          <button
            type="button"
            onClick={handleYesOpenDashboard}
            data-testid="startup-skip-btn"
            aria-label="Open Dashboard"
            title="Open AM AI Dashboard"
            className="inline-flex items-center justify-center p-2 rounded-full border border-amber-400/30 bg-black/70 text-amber-300 hover:bg-amber-500/15 cursor-pointer min-w-[38px] min-h-[38px]"
          >
            <LayoutDashboard className="w-4 h-4" />
          </button>
        </div>
      </header>

      {/* Centerpiece: Large Animated Orange-Golden Holographic Reactor */}
      <main className="relative z-10 flex-1 flex flex-col items-center justify-center px-4 py-4 gap-6">
        <OrangeGoldenReactor
          state={reactorState}
          audioLevel={audioLevel}
          size={360}
          reducedMotion={reducedMotion}
          statusLabel={statusLabel}
          onClick={handleReactorTap}
        />

        {/* Audio Autoplay Unlock Hint if Browser Prevented Unmuted Playback */}
        {needsAudioTapHint && (
          <button
            type="button"
            onClick={handleReactorTap}
            className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-amber-500/15 border border-amber-400/45 text-amber-200 font-mono-hud text-xs cursor-pointer"
          >
            <Volume2 className="w-3.5 h-3.5" />
            <span>Tap reactor to enable voice audio</span>
          </button>
        )}

        {/* Spoken Greeting Prompt + YES / NO Permission Buttons */}
        {showPermissionPrompt && (
          <div
            data-testid="dashboard-permission-prompt"
            className="w-full max-w-xl flex flex-col items-center text-center gap-4 px-4"
          >
            <p className="font-hud text-sm sm:text-base text-amber-100/95 tracking-wide">
              &ldquo;{effectiveGreeting}&rdquo;
            </p>

            <div className="flex flex-wrap items-center justify-center gap-3">
              <button
                type="button"
                data-testid="startup-yes-dashboard-btn"
                onClick={handleYesOpenDashboard}
                className="min-h-[48px] px-5 py-3 rounded-xl bg-gradient-to-r from-[#FF8C00] to-[#FFB020] hover:brightness-110 text-black font-display text-xs font-black tracking-[0.16em] inline-flex items-center gap-2 shadow-[0_0_24px_rgba(255,149,0,0.45)] cursor-pointer transition-all"
              >
                <Check className="w-4 h-4" />
                <span>YES — OPEN DASHBOARD</span>
              </button>

              <button
                type="button"
                data-testid="startup-no-stay-btn"
                onClick={handleNoStayHere}
                className="min-h-[48px] px-5 py-3 rounded-xl border border-amber-400/45 bg-black/80 hover:bg-amber-500/15 text-amber-200 font-display text-xs font-semibold tracking-[0.16em] inline-flex items-center gap-2 cursor-pointer transition-all"
              >
                <X className="w-4 h-4" />
                <span>NO — STAY HERE</span>
              </button>
            </div>
          </div>
        )}

        {/* Persistent Mic Control + Live Transcript / Feedback */}
        <div className="flex flex-col items-center gap-2.5 max-w-lg text-center">
          <button
            type="button"
            data-testid="reactor-mic-btn"
            onClick={() => {
              if (isListening || isSpeaking) {
                onStopVoiceCommand();
              } else {
                setWakeWordActive(true);
                onActivateVoiceCommand();
              }
            }}
            aria-label={isListening ? 'Stop listening' : 'Activate voice command'}
            className={`min-h-[52px] px-6 py-3 rounded-full border inline-flex items-center gap-2.5 font-display text-xs font-bold tracking-[0.18em] transition-all cursor-pointer ${
              isListening
                ? 'bg-amber-500/25 border-amber-300 text-amber-100 shadow-[0_0_26px_rgba(255,176,32,0.55)] animate-pulse'
                : 'bg-black/85 border-amber-400/45 text-amber-200 hover:bg-amber-500/15 hover:border-amber-300'
            }`}
          >
            {isListening ? (
              <>
                <MicOff className="w-4 h-4 text-amber-300" />
                <span>LISTENING — TAP TO STOP</span>
              </>
            ) : (
              <>
                <Mic className="w-4 h-4 text-amber-300" />
                <span>SPEAK OR SAY &ldquo;HEY AM AI&rdquo;</span>
              </>
            )}
          </button>

          {(transcript || lastCommandFeedback) && (
            <p
              data-testid="startup-voice-feedback"
              className="font-mono-hud text-xs text-amber-200/90 px-4 py-1.5 rounded-full bg-amber-500/10 border border-amber-400/25 max-w-md truncate"
            >
              {transcript ? `“${transcript}”` : lastCommandFeedback}
            </p>
          )}
        </div>
      </main>

      {/* Subtle Bottom Prompt */}
      <footer className="relative z-10 px-6 pb-4 text-center">
        <p className="font-mono-hud text-[10px] tracking-[0.18em] text-amber-200/50 uppercase">
          English • Hindi • Hinglish Voice Control • Press Mic or Say &ldquo;Hey AM AI&rdquo;
        </p>
      </footer>
    </div>
  );
};
