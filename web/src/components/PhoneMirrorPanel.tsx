import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  BellOff,
  BellRing,
  CheckCircle2,
  Clipboard,
  Copy,
  Download,
  Hand,
  Home,
  KeyRound,
  Link2,
  MonitorSmartphone,
  RefreshCw,
  Send,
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
import { buildDeterministicQrMatrix } from '../utils/qrMatrix';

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
  const pointerDownRef = useRef<{ xRatio: number; yRatio: number; clientX: number; clientY: number } | null>(null);
  const [copiedCode, setCopiedCode] = useState(false);
  const [fillCodeInput, setFillCodeInput] = useState('');
  const [localCodeError, setLocalCodeError] = useState<string | null>(null);
  const [touchControlEnabled, setTouchControlEnabled] = useState(true);
  const [touchRipple, setTouchRipple] = useState<{ xPct: number; yPct: number; kind: 'tap' | 'swipe'; key: number } | null>(null);
  const [snapshotStatus, setSnapshotStatus] = useState<string | null>(null);
  const [clipboardPushInput, setClipboardPushInput] = useState('');
  const [pulledClipboardText, setPulledClipboardText] = useState<string | null>(null);
  const [copiedPulledClip, setCopiedPulledClip] = useState(false);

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

  useEffect(() => {
    if (typeof lastCommandResult?.clipboardText === 'string') {
      setPulledClipboardText(lastCommandResult.clipboardText);
    }
  }, [lastCommandResult]);

  const qrMatrix = useMemo(
    () => buildDeterministicQrMatrix(pairingInfo?.qrPayload || pairingInfo?.pairingCode || 'AM-AI-PAIR'),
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

  const handleMirrorPointerDown = (e: React.PointerEvent<HTMLElement>) => {
    if (!touchControlEnabled || !isPaired) return;
    const rect = e.currentTarget.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return;
    const xRatio = Math.max(0.02, Math.min(0.98, (e.clientX - rect.left) / rect.width));
    const yRatio = Math.max(0.02, Math.min(0.98, (e.clientY - rect.top) / rect.height));
    pointerDownRef.current = { xRatio, yRatio, clientX: e.clientX, clientY: e.clientY };
  };

  const handleMirrorPointerUp = (e: React.PointerEvent<HTMLElement>) => {
    const start = pointerDownRef.current;
    pointerDownRef.current = null;
    if (!start || !touchControlEnabled || !isPaired) return;
    const rect = e.currentTarget.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return;
    const endXRatio = Math.max(0.02, Math.min(0.98, (e.clientX - rect.left) / rect.width));
    const endYRatio = Math.max(0.02, Math.min(0.98, (e.clientY - rect.top) / rect.height));
    const distPx = Math.hypot(e.clientX - start.clientX, e.clientY - start.clientY);

    if (distPx >= 24) {
      setTouchRipple({ xPct: endXRatio * 100, yPct: endYRatio * 100, kind: 'swipe', key: Date.now() });
      onSendPhoneCommand(
        'PHONE_SWIPE_GESTURE',
        `swipe ${start.xRatio.toFixed(3)} ${start.yRatio.toFixed(3)} ${endXRatio.toFixed(3)} ${endYRatio.toFixed(3)}`,
        undefined,
        {
          x1: Number(start.xRatio.toFixed(3)),
          y1: Number(start.yRatio.toFixed(3)),
          x2: Number(endXRatio.toFixed(3)),
          y2: Number(endYRatio.toFixed(3)),
        }
      );
    } else {
      setTouchRipple({ xPct: start.xRatio * 100, yPct: start.yRatio * 100, kind: 'tap', key: Date.now() });
      onSendPhoneCommand(
        'PHONE_TAP_AT',
        `tap ${start.xRatio.toFixed(3)} ${start.yRatio.toFixed(3)}`,
        undefined,
        {
          x: Number(start.xRatio.toFixed(3)),
          y: Number(start.yRatio.toFixed(3)),
        }
      );
    }
    window.setTimeout(() => {
      setTouchRipple((prev) => (prev && Date.now() - prev.key >= 650 ? null : prev));
    }, 700);
  };

  const handleCaptureSnapshot = () => {
    try {
      let dataUrl = '';
      if (hasLiveVideo && videoRef.current && videoRef.current.videoWidth > 0) {
        const vid = videoRef.current;
        const canvas = document.createElement('canvas');
        canvas.width = vid.videoWidth;
        canvas.height = vid.videoHeight;
        const ctx = canvas.getContext('2d');
        ctx?.drawImage(vid, 0, 0, canvas.width, canvas.height);
        dataUrl = canvas.toDataURL('image/jpeg', 0.92);
      } else if (hasLiveFrame && latestFrame?.frameBase64) {
        dataUrl = `data:${latestFrame.mimeType || 'image/jpeg'};base64,${latestFrame.frameBase64}`;
      }
      if (!dataUrl) return;
      const a = document.createElement('a');
      a.href = dataUrl;
      a.download = `am-ai-phone-snapshot-${Date.now()}.jpg`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setSnapshotStatus('Snapshot downloaded');
      window.setTimeout(() => setSnapshotStatus(null), 2500);
    } catch {
      setSnapshotStatus('Snapshot unavailable');
    }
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
                      className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-amber-500/15 border border-amber-400/40 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
                    >
                      <BellRing className="w-3.5 h-3.5 text-amber-300" />
                      <span>RING PHONE</span>
                    </button>

                    <button
                      type="button"
                      data-testid="modal-stop-ring-btn"
                      onClick={() => onSendPhoneCommand('PHONE_STOP_RING', 'stop ringing')}
                      className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                    >
                      <BellOff className="w-3.5 h-3.5 text-amber-300" />
                      <span>STOP RING</span>
                    </button>
                  </div>
                </div>

                {/* Cross-Device Clipboard Sync */}
                <div className="space-y-2 pt-2 border-t border-slate-800">
                  <div className="flex items-center justify-between gap-2">
                    <p className="font-mono-hud text-[10px] text-cyan-300 uppercase tracking-wider flex items-center gap-1.5">
                      <Clipboard className="w-3.5 h-3.5" />
                      <span>CLIPBOARD SYNC</span>
                    </p>
                    <button
                      type="button"
                      data-testid="modal-clipboard-pull-btn"
                      onClick={() => onSendPhoneCommand('PHONE_GET_CLIPBOARD', 'get phone clipboard')}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-cyan-500/15 border border-cyan-400/40 text-cyan-200 hover:bg-cyan-500/25 font-mono-hud text-[10px] cursor-pointer"
                    >
                      <Copy className="w-3 h-3" />
                      <span>PULL</span>
                    </button>
                  </div>
                  <form
                    onSubmit={(e) => {
                      e.preventDefault();
                      const text = clipboardPushInput.trim();
                      if (!text) return;
                      onSendPhoneCommand('PHONE_SET_CLIPBOARD', `copy to phone clipboard ${text}`, undefined, {
                        clipboardText: text,
                      });
                      setClipboardPushInput('');
                    }}
                    className="flex gap-2"
                  >
                    <input
                      type="text"
                      data-testid="modal-clipboard-input"
                      value={clipboardPushInput}
                      onChange={(e) => setClipboardPushInput(e.target.value)}
                      placeholder="Send text to phone clipboard"
                      aria-label="Text to copy to phone clipboard"
                      className="flex-1 min-w-0 min-h-[38px] rounded-xl bg-[#0B1322] border border-slate-700 px-3 font-mono-hud text-xs text-slate-200 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                    />
                    <button
                      type="submit"
                      data-testid="modal-clipboard-push-btn"
                      className="min-h-[38px] px-3 rounded-xl bg-cyan-500/20 border border-cyan-400/40 text-cyan-200 font-mono-hud text-xs hover:bg-cyan-500/30 cursor-pointer flex items-center gap-1 shrink-0"
                    >
                      <Send className="w-3.5 h-3.5" />
                      <span>PUSH</span>
                    </button>
                  </form>
                  {pulledClipboardText !== null && (
                    <div
                      data-testid="modal-clipboard-preview"
                      className="rounded-xl bg-[#030712] border border-cyan-500/35 px-3 py-2 flex items-center justify-between gap-2 text-xs font-mono-hud"
                    >
                      <span className="truncate text-cyan-100">
                        {pulledClipboardText ? pulledClipboardText : '(Phone clipboard is empty)'}
                      </span>
                      {pulledClipboardText && (
                        <button
                          type="button"
                          onClick={() => {
                            if (typeof navigator !== 'undefined' && navigator.clipboard) {
                              void navigator.clipboard.writeText(pulledClipboardText).then(() => {
                                setCopiedPulledClip(true);
                                window.setTimeout(() => setCopiedPulledClip(false), 1800);
                              });
                            }
                          }}
                          className="shrink-0 px-2 py-1 rounded bg-cyan-500/20 text-cyan-200 text-[10px] hover:bg-cyan-500/30 cursor-pointer"
                        >
                          {copiedPulledClip ? 'COPIED' : 'COPY PC'}
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
            )}

            {lastCommandResult && (
              <div
                className={`rounded-xl border px-3.5 py-2.5 text-xs font-mono-hud space-y-2 ${
                  lastCommandResult.requiresConfirmation
                    ? 'bg-amber-500/15 border-amber-400/50 text-amber-100'
                    : lastCommandResult.ok
                      ? 'bg-emerald-500/10 border-emerald-400/35 text-emerald-200'
                      : 'bg-amber-500/10 border-amber-400/40 text-amber-200'
                }`}
              >
                <p>{lastCommandResult.confirmationPrompt || lastCommandResult.message}</p>
                {lastCommandResult.requiresConfirmation && (
                  <div className="flex items-center gap-2 pt-1">
                    <button
                      type="button"
                      data-testid="modal-confirm-yes-btn"
                      onClick={() => onSendPhoneCommand('CONFIRM_ACTION', 'yes', { confirmed: true })}
                      className="flex-1 min-h-[34px] px-2.5 py-1 rounded-lg bg-emerald-500/20 border border-emerald-400/50 text-emerald-200 hover:bg-emerald-500/30 font-mono-hud text-xs cursor-pointer"
                    >
                      YES — CONFIRM
                    </button>
                    <button
                      type="button"
                      data-testid="modal-confirm-no-btn"
                      onClick={() => onSendPhoneCommand('CONFIRM_ACTION', 'no', { confirmed: false })}
                      className="flex-1 min-h-[34px] px-2.5 py-1 rounded-lg bg-rose-500/20 border border-rose-400/50 text-rose-200 hover:bg-rose-500/30 font-mono-hud text-xs cursor-pointer"
                    >
                      NO — CANCEL
                    </button>
                  </div>
                )}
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
          <div className="lg:col-span-7 flex flex-col rounded-2xl border border-amber-500/25 bg-black p-4 min-h-[340px] gap-3">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800/80 pb-2.5">
              <div className="flex items-center gap-2 font-mono-hud text-[11px]">
                <span
                  className={`px-2.5 py-1 rounded-full border ${
                    hasLiveVideo || hasLiveFrame
                      ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-300'
                      : 'bg-slate-900 border-slate-700 text-slate-400'
                  }`}
                >
                  {hasLiveVideo ? 'WEBRTC LIVE' : hasLiveFrame ? 'STREAMING FRAMES' : 'MIRROR STANDBY'}
                </span>
                {snapshotStatus && <span className="text-cyan-300 text-[10px]">{snapshotStatus}</span>}
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  data-testid="modal-touch-control-toggle"
                  onClick={() => setTouchControlEnabled((v) => !v)}
                  className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg border font-mono-hud text-[11px] cursor-pointer transition-colors ${
                    touchControlEnabled
                      ? 'bg-cyan-500/20 border-cyan-400/50 text-cyan-200'
                      : 'bg-slate-900 border-slate-700 text-slate-400'
                  }`}
                  title="Click or drag directly on the live phone display to tap or swipe remotely"
                >
                  <Hand className="w-3.5 h-3.5" />
                  <span>{touchControlEnabled ? 'TOUCH ON' : 'VIEW ONLY'}</span>
                </button>
                <button
                  type="button"
                  data-testid="modal-mirror-snapshot-btn"
                  disabled={!hasLiveVideo && !hasLiveFrame}
                  onClick={handleCaptureSnapshot}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg border border-amber-400/45 bg-amber-500/15 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-[11px] cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>SNAPSHOT</span>
                </button>
              </div>
            </div>

            <div className="flex-1 flex flex-col items-center justify-center">
              {hasLiveVideo ? (
                <div
                  onPointerDown={handleMirrorPointerDown}
                  onPointerUp={handleMirrorPointerUp}
                  data-testid="modal-mirror-touch-surface"
                  className={`relative inline-block select-none ${touchControlEnabled ? 'cursor-crosshair' : 'cursor-default'}`}
                >
                  <video
                    ref={videoRef}
                    autoPlay
                    playsInline
                    muted
                    data-testid="phone-mirror-video"
                    className="max-h-[58vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
                  />
                  {touchRipple && (
                    <span
                      key={touchRipple.key}
                      style={{ left: `${touchRipple.xPct}%`, top: `${touchRipple.yPct}%` }}
                      className="pointer-events-none absolute -translate-x-1/2 -translate-y-1/2 w-8 h-8 rounded-full border-2 border-[#00E5FF] bg-[#00E5FF]/25 animate-ping"
                    />
                  )}
                </div>
              ) : hasLiveFrame ? (
                <div
                  onPointerDown={handleMirrorPointerDown}
                  onPointerUp={handleMirrorPointerUp}
                  data-testid="modal-mirror-touch-surface"
                  className={`relative inline-block select-none ${touchControlEnabled ? 'cursor-crosshair' : 'cursor-default'}`}
                >
                  <img
                    src={`data:${latestFrame?.mimeType || 'image/jpeg'};base64,${latestFrame?.frameBase64}`}
                    alt="Live Android Phone Screen Mirror"
                    draggable={false}
                    data-testid="phone-mirror-frame"
                    className="max-h-[58vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
                  />
                  {touchRipple && (
                    <span
                      key={touchRipple.key}
                      style={{ left: `${touchRipple.xPct}%`, top: `${touchRipple.yPct}%` }}
                      className="pointer-events-none absolute -translate-x-1/2 -translate-y-1/2 w-8 h-8 rounded-full border-2 border-[#00E5FF] bg-[#00E5FF]/25 animate-ping"
                    />
                  )}
                </div>
              ) : (
                <div className="text-center space-y-3 max-w-sm">
                  <MonitorSmartphone className="w-12 h-12 text-amber-400/60 mx-auto" />
                  <p className="font-display text-sm font-bold text-amber-100">
                    {isPaired ? 'AWAITING PHONE SCREEN STREAM' : 'NO LIVE SCREEN STREAM'}
                  </p>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    {isPaired
                      ? 'Say "Show my phone screen" or tap SHOW SCREEN above. Once streaming, click or drag on the display to tap or swipe remotely.'
                      : 'Pair your Android phone using the 6-digit code to view your live Android screen and execute voice commands directly on your device.'}
                  </p>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
