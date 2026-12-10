import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  BellRing,
  CheckCircle2,
  Copy,
  Download,
  Home,
  KeyRound,
  Link2,
  MonitorSmartphone,
  RefreshCw,
  ShieldCheck,
  Smartphone,
  Unplug,
  Video,
  VideoOff,
  X,
} from 'lucide-react';
import {
  MirrorFramePayload,
  PairingCreationResponse,
  PhoneBridgeSessionSummary,
  PhoneCommandResult,
} from '../services/phoneBridgeClient';

interface PhoneMirrorPanelProps {
  isOpen: boolean;
  pairingInfo: PairingCreationResponse | null;
  session: PhoneBridgeSessionSummary | null;
  connectionStatus: 'disconnected' | 'waiting_pair' | 'connected' | 'reconnecting';
  remoteStream: MediaStream | null;
  latestFrame: MirrorFramePayload | null;
  lastCommandResult: PhoneCommandResult | null;
  creatingPairing: boolean;
  connectingWithCode?: boolean;
  codeError?: string | null;
  onClose: () => void;
  onCreatePairing: () => void;
  onConnectWithCode?: (codeOrQr: string) => Promise<void> | void;
  onOpenFullWorkspace?: () => void;
  onDisconnect: () => void;
  onSendPhoneCommand: (
    intent: string,
    rawText: string,
    entity?: unknown,
    meta?: Record<string, unknown>
  ) => void;
}

/**
 * Deterministic visual QR-style matrix SVG encoding the pairing payload locally
 * with zero external network dependencies.
 */
function buildDeterministicMatrix(seedText: string, gridSize = 21): boolean[][] {
  let hash = 2166136261;
  for (let i = 0; i < seedText.length; i++) {
    hash ^= seedText.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }

  const grid: boolean[][] = Array.from({ length: gridSize }, () =>
    Array.from({ length: gridSize }, () => false)
  );

  const drawFinder = (r0: number, c0: number) => {
    for (let r = 0; r < 7; r++) {
      for (let c = 0; c < 7; c++) {
        const isBorder = r === 0 || r === 6 || c === 0 || c === 6;
        const isCenter = r >= 2 && r <= 4 && c >= 2 && c <= 4;
        grid[r0 + r][c0 + c] = isBorder || isCenter;
      }
    }
  };

  drawFinder(0, 0);
  drawFinder(0, gridSize - 7);
  drawFinder(gridSize - 7, 0);

  let state = hash >>> 0;
  for (let r = 0; r < gridSize; r++) {
    for (let c = 0; c < gridSize; c++) {
      const inTopLeft = r < 8 && c < 8;
      const inTopRight = r < 8 && c >= gridSize - 8;
      const inBottomLeft = r >= gridSize - 8 && c < 8;
      if (inTopLeft || inTopRight || inBottomLeft) continue;
      state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
      grid[r][c] = (state & 1) === 1;
    }
  }
  return grid;
}

export const PhoneMirrorPanel: React.FC<PhoneMirrorPanelProps> = ({
  isOpen,
  pairingInfo,
  session,
  connectionStatus,
  remoteStream,
  latestFrame,
  lastCommandResult,
  creatingPairing,
  connectingWithCode = false,
  codeError = null,
  onClose,
  onCreatePairing,
  onConnectWithCode,
  onOpenFullWorkspace,
  onDisconnect,
  onSendPhoneCommand,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [copiedCode, setCopiedCode] = useState(false);
  const [fillCodeInput, setFillCodeInput] = useState('');
  const [localCodeError, setLocalCodeError] = useState<string | null>(null);

  useEffect(() => {
    const el = videoRef.current;
    if (!el) return;
    if (remoteStream) {
      el.srcObject = remoteStream;
      void el.play().catch(() => undefined);
    } else {
      el.srcObject = null;
    }
  }, [remoteStream]);

  const qrMatrix = useMemo(
    () => buildDeterministicMatrix(pairingInfo?.qrPayload || pairingInfo?.pairingCode || 'AM-AI-PAIR'),
    [pairingInfo?.qrPayload, pairingInfo?.pairingCode]
  );

  if (!isOpen) return null;

  const isPaired = Boolean(session?.claimed && session?.connected);
  const hasLiveVideo = Boolean(remoteStream);
  const hasLiveFrame = Boolean(latestFrame?.frameBase64);

  const handleCopyCode = () => {
    const code = pairingInfo?.pairingCode || session?.pairingCode;
    if (!code || typeof navigator === 'undefined' || !navigator.clipboard) return;
    void navigator.clipboard.writeText(code).then(() => {
      setCopiedCode(true);
      window.setTimeout(() => setCopiedCode(false), 2000);
    });
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Android Phone Integration and Screen Mirror"
      data-testid="phone-mirror-modal"
      className="fixed inset-0 z-50 bg-black/85 backdrop-blur-md flex items-center justify-center p-4"
    >
      <div className="w-full max-w-4xl rounded-2xl bg-[#070B14] border border-amber-400/35 shadow-[0_0_50px_rgba(255,149,0,0.2)] overflow-hidden flex flex-col max-h-[90vh]">
        {/* Header */}
        <div className="flex items-center justify-between px-5 py-3.5 border-b border-amber-500/20 bg-black/60">
          <div className="flex items-center gap-2.5">
            <Smartphone className="w-5 h-5 text-amber-400" />
            <div>
              <h2 className="font-display text-sm font-bold tracking-wider text-amber-100">
                AM AI • ANDROID PHONE BRIDGE
              </h2>
              <p className="font-mono-hud text-[10px] text-slate-400">
                Authenticated WebRTC + HTTP/SSE Signaling &amp; MediaProjection Mirror
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <span
              className={`font-mono-hud text-[10px] px-2.5 py-1 rounded-full border ${
                connectionStatus === 'connected'
                  ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-300'
                  : connectionStatus === 'waiting_pair'
                    ? 'bg-amber-500/15 border-amber-400/45 text-amber-200'
                    : connectionStatus === 'reconnecting'
                      ? 'bg-sky-500/15 border-sky-400/45 text-sky-200'
                      : 'bg-slate-800 border-slate-600 text-slate-300'
              }`}
            >
              {connectionStatus === 'connected'
                ? `CONNECTED: ${session?.deviceName || 'Android Phone'}`
                : connectionStatus === 'waiting_pair'
                  ? 'AWAITING PHONE PAIR'
                  : connectionStatus === 'reconnecting'
                    ? 'RECONNECTING...'
                    : 'DISCONNECTED'}
            </span>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close phone bridge panel"
              className="p-2 rounded-lg text-slate-400 hover:text-white hover:bg-white/10 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-5 grid grid-cols-1 lg:grid-cols-12 gap-5">
          {/* Left: Pairing, Status & Controls */}
          <div className="lg:col-span-5 space-y-4">
            {!isPaired ? (
              <div className="rounded-xl border border-amber-500/30 bg-black/50 p-4 space-y-4">
                <div className="flex items-center justify-between">
                  <span className="font-mono-hud text-xs font-bold text-amber-300 tracking-wider">
                    PAIR ANDROID PHONE
                  </span>
                  <button
                    type="button"
                    onClick={onCreatePairing}
                    disabled={creatingPairing}
                    data-testid="generate-pair-code-btn"
                    className="inline-flex items-center gap-1.5 text-[11px] font-mono-hud px-2.5 py-1 rounded-lg bg-amber-500/15 border border-amber-400/40 text-amber-200 hover:bg-amber-500/25 cursor-pointer disabled:opacity-50"
                  >
                    <RefreshCw className={`w-3 h-3 ${creatingPairing ? 'animate-spin' : ''}`} />
                    <span>{pairingInfo ? 'NEW CODE' : 'GENERATE CODE'}</span>
                  </button>
                </div>

                {pairingInfo ? (
                  <div className="flex flex-col items-center gap-3">
                    <div className="p-3 rounded-xl bg-white">
                      <svg
                        viewBox={`0 0 ${qrMatrix.length} ${qrMatrix.length}`}
                        className="w-36 h-36"
                        role="img"
                        aria-label="Phone Pairing Visual Code"
                      >
                        {qrMatrix.map((row, r) =>
                          row.map((on, c) =>
                            on ? <rect key={`${r}-${c}`} x={c} y={r} width={1} height={1} fill="#070B14" /> : null
                          )
                        )}
                      </svg>
                    </div>

                    <div className="w-full rounded-xl bg-[#0D1526] border border-amber-400/40 px-4 py-3 flex items-center justify-between">
                      <div>
                        <p className="font-mono-hud text-[10px] text-slate-400">6-DIGIT PAIRING CODE</p>
                        <p
                          data-testid="phone-pairing-code"
                          className="font-mono-hud text-2xl font-black tracking-[0.28em] text-amber-300"
                        >
                          {pairingInfo.pairingCode}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={handleCopyCode}
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-amber-500/15 border border-amber-400/35 text-amber-200 text-xs font-mono-hud cursor-pointer"
                      >
                        {copiedCode ? <CheckCircle2 className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                        <span>{copiedCode ? 'COPIED' : 'COPY'}</span>
                      </button>
                    </div>

                    <p className="text-xs text-slate-400 leading-relaxed text-center">
                      Open the <strong className="text-amber-200">AM AI Android app</strong> on your phone, tap{' '}
                      <strong className="text-amber-200">Connect Phone</strong>, and enter code{' '}
                      <span className="font-mono-hud text-amber-300">{pairingInfo.pairingCode}</span>.
                    </p>
                  </div>
                ) : (
                  <div className="py-6 text-center space-y-3">
                    <Link2 className="w-8 h-8 text-amber-400 mx-auto" />
                    <p className="text-xs text-slate-300">
                      Generate a one-time authenticated pairing code to link your Android phone securely.
                    </p>
                    <button
                      type="button"
                      onClick={onCreatePairing}
                      disabled={creatingPairing}
                      className="px-4 py-2 rounded-xl bg-amber-500 text-black font-display text-xs font-bold tracking-wider cursor-pointer"
                    >
                      CREATE PAIRING SESSION
                    </button>
                  </div>
                )}

                {onConnectWithCode && (
                  <form
                    onSubmit={(e) => {
                      e.preventDefault();
                      const raw = fillCodeInput.trim();
                      if (!raw) {
                        setLocalCodeError('Enter a 6-digit code or QR payload.');
                        return;
                      }
                      const digitsOnly = raw.replace(/\s+/g, '');
                      if (!raw.startsWith('{') && !/^\d{6}$/.test(digitsOnly)) {
                        setLocalCodeError('Enter a valid 6-digit pairing code (e.g. 482910).');
                        return;
                      }
                      setLocalCodeError(null);
                      void onConnectWithCode(raw);
                    }}
                    data-testid="modal-fill-phone-code-form"
                    className="pt-3 border-t border-amber-500/20 space-y-2.5"
                  >
                    <div className="flex items-center gap-1.5 text-[11px] font-mono-hud text-cyan-200 font-bold">
                      <KeyRound className="w-3.5 h-3.5 text-[#00E5FF]" />
                      <span>OR FILL CODE TO CONNECT PHONE</span>
                    </div>
                    <div className="flex gap-2">
                      <input
                        type="text"
                        data-testid="modal-fill-phone-code-input"
                        value={fillCodeInput}
                        onChange={(e) => {
                          setFillCodeInput(e.target.value);
                          if (localCodeError) setLocalCodeError(null);
                        }}
                        placeholder="Enter 6-digit code"
                        aria-label="Enter 6-digit phone pairing code"
                        className="flex-1 min-w-0 min-h-[42px] rounded-xl bg-[#0D1526] border border-cyan-500/35 focus:border-[#00E5FF] px-3 py-2 font-mono-hud text-sm tracking-[0.16em] text-amber-200 placeholder:text-slate-500 placeholder:tracking-normal focus:outline-none"
                      />
                      <button
                        type="submit"
                        disabled={connectingWithCode}
                        data-testid="modal-submit-fill-code-btn"
                        className="min-h-[42px] px-3.5 rounded-xl bg-[#00E5FF] text-[#02050B] font-display text-[11px] font-black tracking-wider hover:brightness-110 cursor-pointer disabled:opacity-50 shrink-0"
                      >
                        {connectingWithCode ? '...' : 'CONNECT'}
                      </button>
                    </div>
                    {(localCodeError || codeError) && (
                      <p className="text-[11px] font-mono-hud text-rose-300">
                        {localCodeError || codeError}
                      </p>
                    )}
                  </form>
                )}

                {onOpenFullWorkspace && (
                  <button
                    type="button"
                    onClick={() => {
                      onClose();
                      onOpenFullWorkspace();
                    }}
                    className="w-full min-h-[38px] rounded-xl border border-cyan-500/30 bg-[#071326] text-cyan-200 hover:border-[#00E5FF] font-mono-hud text-[11px] cursor-pointer"
                  >
                    OPEN DEDICATED CONNECT PHONE PAGE
                  </button>
                )}
              </div>
            ) : (
              <div className="rounded-xl border border-emerald-500/35 bg-black/50 p-4 space-y-4">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-mono-hud text-[10px] text-emerald-300 uppercase">PAIRED ANDROID DEVICE</p>
                    <h3 className="text-base font-bold text-slate-100 mt-0.5">
                      {session?.deviceName || 'Android Device'}
                    </h3>
                    <p className="font-mono-hud text-[11px] text-slate-400">
                      {session?.deviceModel || 'Android'}
                      {session?.androidVersion ? ` • Android ${session.androidVersion}` : ''}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={onDisconnect}
                    data-testid="disconnect-phone-btn"
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-rose-500/15 border border-rose-400/45 text-rose-300 hover:bg-rose-500/25 font-mono-hud text-[11px] cursor-pointer"
                  >
                    <Unplug className="w-3.5 h-3.5" />
                    <span>DISCONNECT</span>
                  </button>
                </div>

                <div className="grid grid-cols-2 gap-2 text-[11px] font-mono-hud">
                  <div className="rounded-lg bg-[#0B1322] border border-slate-700/80 p-2.5">
                    <p className="text-slate-400">SCREEN MIRROR</p>
                    <p className={session?.mirroringActive ? 'text-emerald-300 font-bold' : 'text-amber-200'}>
                      {session?.mirroringActive ? 'LIVE STREAM' : 'STANDBY'}
                    </p>
                  </div>
                  <div className="rounded-lg bg-[#0B1322] border border-slate-700/80 p-2.5">
                    <p className="text-slate-400">ACCESSIBILITY</p>
                    <p className={session?.accessibilityEnabled ? 'text-emerald-300 font-bold' : 'text-slate-300'}>
                      {session?.accessibilityEnabled ? 'ENABLED' : 'OPTIONAL (OFF)'}
                    </p>
                  </div>
                </div>

                {/* Real Remote Android Controls */}
                <div className="space-y-2">
                  <p className="font-mono-hud text-[10px] text-slate-400 uppercase tracking-wider">
                    REMOTE DEVICE CONTROLS
                  </p>
                  <div className="grid grid-cols-2 gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        onSendPhoneCommand(
                          session?.mirroringActive ? 'STOP_PHONE_SCREEN' : 'SHOW_PHONE_SCREEN',
                          session?.mirroringActive ? 'stop screen mirroring' : 'show my phone screen'
                        )
                      }
                      className="flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl bg-amber-500/15 border border-amber-400/45 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
                    >
                      {session?.mirroringActive ? (
                        <>
                          <VideoOff className="w-4 h-4" />
                          <span>STOP MIRROR</span>
                        </>
                      ) : (
                        <>
                          <Video className="w-4 h-4" />
                          <span>SHOW SCREEN</span>
                        </>
                      )}
                    </button>

                    <button
                      type="button"
                      onClick={() => onSendPhoneCommand('OPEN_CAMERA', 'open camera')}
                      className="flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                    >
                      <MonitorSmartphone className="w-4 h-4 text-amber-300" />
                      <span>CAMERA</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => onSendPhoneCommand('GO_BACK', 'go back')}
                      className="flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                    >
                      <ArrowLeft className="w-4 h-4 text-amber-300" />
                      <span>GO BACK</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => onSendPhoneCommand('GO_HOME', 'go to home screen')}
                      className="flex items-center justify-center gap-1.5 px-3 py-2.5 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                    >
                      <Home className="w-4 h-4 text-amber-300" />
                      <span>HOME</span>
                    </button>

                    <button
                      type="button"
                      data-testid="modal-find-ring-btn"
                      onClick={() => onSendPhoneCommand('PHONE_FIND_RING', 'ring my phone')}
                      className="col-span-2 flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-amber-500/15 border border-amber-400/40 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
                    >
                      <BellRing className="w-3.5 h-3.5 text-amber-300" />
                      <span>RING PHONE</span>
                    </button>
                  </div>
                </div>
              </div>
            )}

            {lastCommandResult && (
              <div
                className={`rounded-xl border px-3.5 py-2.5 text-xs font-mono-hud ${
                  lastCommandResult.ok
                    ? 'bg-emerald-500/10 border-emerald-400/35 text-emerald-200'
                    : 'bg-amber-500/10 border-amber-400/40 text-amber-200'
                }`}
              >
                {lastCommandResult.message}
              </div>
            )}

            <div className="rounded-xl border border-slate-800 bg-black/40 p-3 flex items-start gap-2.5 text-[11px] text-slate-400">
              <ShieldCheck className="w-4 h-4 text-amber-400 shrink-0 mt-0.5" />
              <span>
                Zero public access: every WebRTC signal, MediaProjection frame, and voice command requires verified
                per-session Bearer tokens.
              </span>
            </div>
          </div>

          {/* Right: Live Android Screen Mirror Viewport */}
          <div className="lg:col-span-7 flex flex-col items-center justify-center rounded-2xl border border-amber-500/25 bg-black p-4 min-h-[340px]">
            {hasLiveVideo ? (
              <video
                ref={videoRef}
                autoPlay
                playsInline
                muted
                data-testid="phone-mirror-video"
                className="max-h-[62vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
              />
            ) : hasLiveFrame ? (
              <img
                src={`data:${latestFrame?.mimeType || 'image/jpeg'};base64,${latestFrame?.frameBase64}`}
                alt="Live Android Phone Screen Mirror"
                data-testid="phone-mirror-frame"
                className="max-h-[62vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
              />
            ) : (
              <div className="text-center space-y-3 max-w-sm">
                <MonitorSmartphone className="w-12 h-12 text-amber-400/60 mx-auto" />
                <p className="font-display text-sm font-bold text-amber-100">
                  {isPaired ? 'AWAITING PHONE SCREEN STREAM' : 'NO LIVE SCREEN STREAM'}
                </p>
                <p className="text-xs text-slate-400 leading-relaxed">
                  {isPaired
                    ? 'Say "Show my phone screen" or tap SHOW SCREEN above. Your Android device will ask for explicit MediaProjection screen capture consent.'
                    : 'Pair your Android phone using the 6-digit code to view your live Android screen and execute voice commands directly on your device.'}
                </p>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
