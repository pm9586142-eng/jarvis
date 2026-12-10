import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Battery,
  BatteryCharging,
  Bell,
  BellOff,
  BellRing,
  Bluetooth,
  BluetoothConnected,
  Calculator as CalcIcon,
  Camera,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clipboard,
  Copy,
  Download,
  Flashlight,
  Hand,
  Home,
  Instagram,
  KeyRound,
  Link2,
  MessageCircle,
  MonitorSmartphone,
  MousePointerClick,
  Radar,
  RefreshCw,
  RotateCcw,
  Send,
  Settings,
  ShieldCheck,
  ShoppingBag,
  Smartphone,
  Unplug,
  Video,
  VideoOff,
  Volume2,
  VolumeX,
  Wifi,
  Youtube,
} from 'lucide-react';
import {
  MirrorFramePayload,
  PairingCreationResponse,
  PhoneBridgeSessionSummary,
  PhoneCommandResult,
  PhoneNetworkInfoResponse,
} from '../services/phoneBridgeClient';
import { WebBluetoothBridgeState } from '../services/webBluetoothBridge';

interface ReleaseApkInfo {
  ok: boolean;
  configured: boolean;
  available: boolean;
  mode: string;
  packageId: string;
  version: string;
  filename: string;
  mimeType: string;
  sha256: string | null;
  certSha256: string | null;
  sizeBytes: number | null;
  debuggable: boolean;
  downloadPath?: string;
  error?: string;
}

interface PhoneConnectViewProps {
  pairingInfo: PairingCreationResponse | null;
  session: PhoneBridgeSessionSummary | null;
  connectionStatus: 'disconnected' | 'waiting_pair' | 'connected' | 'reconnecting';
  remoteStream: MediaStream | null;
  latestFrame: MirrorFramePayload | null;
  lastCommandResult: PhoneCommandResult | null;
  creatingPairing: boolean;
  connectingWithCode: boolean;
  codeError: string | null;
  networkInfo?: PhoneNetworkInfoResponse | null;
  selectedBaseUrl?: string;
  onSelectBaseUrl?: (url: string) => void;
  onRefreshNetworkInfo?: () => void;
  bluetoothState?: WebBluetoothBridgeState;
  onConnectBluetooth?: () => Promise<void> | void;
  onDisconnectBluetooth?: () => void;
  onCreatePairing: () => void;
  onResetPairing?: (preserveConnected?: boolean) => Promise<void> | void;
  onConnectWithCode: (codeOrQr: string, deviceNickname?: string) => Promise<void> | void;
  onDisconnect: () => void;
  onSendPhoneCommand: (
    intent: string,
    rawText: string,
    entity?: unknown,
    meta?: Record<string, unknown>
  ) => void;
  onBackToDashboard: () => void;
}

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

export const PhoneConnectView: React.FC<PhoneConnectViewProps> = ({
  pairingInfo,
  session,
  connectionStatus,
  remoteStream,
  latestFrame,
  lastCommandResult,
  creatingPairing,
  connectingWithCode,
  codeError,
  networkInfo = null,
  selectedBaseUrl = '',
  onSelectBaseUrl,
  onRefreshNetworkInfo,
  bluetoothState,
  onConnectBluetooth,
  onDisconnectBluetooth,
  onCreatePairing,
  onResetPairing,
  onConnectWithCode,
  onDisconnect,
  onSendPhoneCommand,
  onBackToDashboard,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const frameImgRef = useRef<HTMLImageElement | null>(null);
  const pointerDownRef = useRef<{ xRatio: number; yRatio: number; clientX: number; clientY: number } | null>(null);
  const [fillCodeInput, setFillCodeInput] = useState('');
  const [phoneNickname, setPhoneNickname] = useState('');
  const [localError, setLocalError] = useState<string | null>(null);
  const [copiedCode, setCopiedCode] = useState(false);
  const [tapTextInput, setTapTextInput] = useState('');
  const [typeTextInput, setTypeTextInput] = useState('');
  const [clipboardPushInput, setClipboardPushInput] = useState('');
  const [pulledClipboardText, setPulledClipboardText] = useState<string | null>(null);
  const [copiedPulledClip, setCopiedPulledClip] = useState(false);
  const [touchControlEnabled, setTouchControlEnabled] = useState(true);
  const [touchRipple, setTouchRipple] = useState<{ xPct: number; yPct: number; kind: 'tap' | 'swipe'; key: number } | null>(null);
  const [snapshotStatus, setSnapshotStatus] = useState<string | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [apkInfo, setApkInfo] = useState<ReleaseApkInfo | null>(null);

  useEffect(() => {
    let active = true;
    fetch('/api/apk/info')
      .then((res) => (res.ok ? res.json() : null))
      .then((data: ReleaseApkInfo | null) => {
        if (active && data) setApkInfo(data);
      })
      .catch(() => undefined);
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (typeof lastCommandResult?.clipboardText === 'string') {
      setPulledClipboardText(lastCommandResult.clipboardText);
    }
  }, [lastCommandResult]);

  const expiresAtMs = pairingInfo?.expiresAt || session?.expiresAt || 0;
  useEffect(() => {
    if (!expiresAtMs || Boolean(session?.claimed && session?.connected)) return;
    setNowMs(Date.now());
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [expiresAtMs, session?.claimed, session?.connected]);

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

  const activeCode = pairingInfo?.pairingCode || session?.pairingCode || '';
  const qrMatrix = useMemo(
    () => buildDeterministicMatrix(pairingInfo?.qrPayload || activeCode || 'AM-AI-PAIR'),
    [pairingInfo?.qrPayload, activeCode]
  );

  const isPaired = Boolean(session?.claimed && session?.connected);
  const hasLiveVideo = Boolean(remoteStream);
  const hasLiveFrame = Boolean(latestFrame?.frameBase64);

  const handleCopyCode = () => {
    if (!activeCode || typeof navigator === 'undefined' || !navigator.clipboard) return;
    void navigator.clipboard.writeText(activeCode).then(() => {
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

  const handleFillCodeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const raw = fillCodeInput.trim();
    if (!raw) {
      setLocalError('Please fill in a 6-digit code or QR pairing payload.');
      return;
    }
    const digitsOnly = raw.replace(/\s+/g, '');
    if (!raw.startsWith('{') && !/^\d{6}$/.test(digitsOnly)) {
      setLocalError('Enter a valid 6-digit pairing code (e.g. 482910) or JSON QR payload.');
      return;
    }
    setLocalError(null);
    await onConnectWithCode(raw, phoneNickname.trim() || undefined);
  };

  const displayError = localError || codeError;

  return (
    <div data-testid="phone-connect-view" className="space-y-5 max-w-6xl mx-auto">
      {/* Top Banner */}
      <div className="glass-panel rounded-2xl p-4 sm:p-5 border border-amber-400/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-11 h-11 rounded-2xl bg-amber-500/15 border border-amber-400/45 flex items-center justify-center">
            <Smartphone className="w-5 h-5 text-amber-300" />
          </div>
          <div>
            <h2 className="font-display text-base sm:text-lg font-bold tracking-wider text-amber-100">
              CONNECT ANDROID PHONE
            </h2>
            <p className="font-mono-hud text-[11px] text-slate-400">
              Web-Only Phone Link Workspace • Fill Pairing Code or Scan QR for Live Screen Mirror &amp; Control
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2.5">
          <span
            data-testid="phone-connect-status-badge"
            className={`font-mono-hud text-[11px] px-3 py-1.5 rounded-full border ${
              connectionStatus === 'connected'
                ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-300'
                : connectionStatus === 'waiting_pair'
                  ? 'bg-amber-500/15 border-amber-400/45 text-amber-200'
                  : connectionStatus === 'reconnecting'
                    ? 'bg-sky-500/15 border-sky-400/45 text-sky-200'
                    : 'bg-slate-800/90 border-slate-600 text-slate-300'
            }`}
          >
            {connectionStatus === 'connected'
              ? `CONNECTED: ${session?.deviceName || 'Android Phone'}`
              : connectionStatus === 'waiting_pair'
                ? `AWAITING PHONE • CODE ${activeCode || '---'}`
                : connectionStatus === 'reconnecting'
                  ? 'RECONNECTING...'
                  : 'DISCONNECTED'}
          </span>

          <button
            type="button"
            onClick={onBackToDashboard}
            className="min-h-[40px] px-3.5 py-2 rounded-xl border border-cyan-500/35 bg-[#071326] text-cyan-200 hover:border-[#00E5FF] font-mono-hud text-xs cursor-pointer"
          >
            Dashboard
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        {/* Left Column: Fill Code + Generate Code + Connected Controls */}
        <div className="lg:col-span-5 space-y-4">
          {!isPaired ? (
            <>
              {/* Fill Code Form */}
              <form
                onSubmit={(e) => void handleFillCodeSubmit(e)}
                data-testid="fill-phone-code-form"
                className="glass-panel rounded-2xl border border-cyan-400/35 bg-[#060E1F]/90 p-5 space-y-4"
              >
                <div className="flex items-center gap-2">
                  <KeyRound className="w-4 h-4 text-[#00E5FF]" />
                  <h3 className="font-mono-hud text-xs font-bold tracking-wider text-cyan-200 uppercase">
                    FILL CODE TO CONNECT PHONE
                  </h3>
                </div>

                <p className="text-xs text-slate-300 leading-relaxed">
                  Enter any <strong className="text-cyan-200">6-digit code</strong> or paste a QR payload to connect or
                  bind this session with your phone.
                </p>

                <div className="space-y-2.5">
                  <label htmlFor="fill-phone-code-input" className="block font-mono-hud text-[10px] text-slate-400">
                    6-DIGIT PAIRING CODE OR QR PAYLOAD
                  </label>
                  <input
                    id="fill-phone-code-input"
                    type="text"
                    data-testid="fill-phone-code-input"
                    value={fillCodeInput}
                    onChange={(e) => {
                      setFillCodeInput(e.target.value);
                      if (localError) setLocalError(null);
                    }}
                    placeholder="e.g. 482910"
                    autoComplete="off"
                    className="w-full min-h-[48px] rounded-xl bg-[#030712] border border-cyan-500/40 focus:border-[#00E5FF] px-4 py-2.5 font-mono-hud text-base tracking-[0.2em] text-amber-200 placeholder:text-slate-500 placeholder:tracking-normal focus:outline-none"
                  />

                  <label htmlFor="fill-phone-nickname-input" className="block font-mono-hud text-[10px] text-slate-400 pt-1">
                    HOST / SESSION LABEL (OPTIONAL)
                  </label>
                  <input
                    id="fill-phone-nickname-input"
                    type="text"
                    data-testid="fill-phone-nickname-input"
                    value={phoneNickname}
                    onChange={(e) => setPhoneNickname(e.target.value)}
                    placeholder="e.g. My Desktop AM AI"
                    className="w-full min-h-[42px] rounded-xl bg-[#030712] border border-slate-700 focus:border-cyan-400 px-3.5 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:outline-none"
                  />
                </div>

                {displayError && (
                  <p
                    role="alert"
                    data-testid="fill-code-error"
                    className="rounded-xl bg-rose-500/10 border border-rose-400/40 px-3 py-2 text-xs font-mono-hud text-rose-200"
                  >
                    {displayError}
                  </p>
                )}

                <button
                  type="submit"
                  disabled={connectingWithCode}
                  data-testid="submit-fill-code-btn"
                  className="w-full min-h-[48px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-display text-xs font-black tracking-[0.15em] hover:brightness-110 transition-all cursor-pointer disabled:opacity-60 flex items-center justify-center gap-2"
                >
                  <Link2 className="w-4 h-4" />
                  <span>{connectingWithCode ? 'CONNECTING...' : 'CONNECT WITH CODE'}</span>
                </button>
              </form>

              {/* Generate Code & QR Section */}
              <div className="glass-panel rounded-2xl border border-amber-500/30 bg-black/60 p-5 space-y-4">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono-hud text-xs font-bold text-amber-300 tracking-wider">
                    OR GENERATE CODE &amp; QR
                  </span>
                  <div className="flex items-center gap-2">
                    {onResetPairing && (
                      <button
                        type="button"
                        onClick={() => void onResetPairing()}
                        data-testid="reset-pairing-btn"
                        className="inline-flex items-center gap-1 text-[11px] font-mono-hud px-2.5 py-1.5 rounded-lg bg-rose-500/15 border border-rose-400/40 text-rose-300 hover:bg-rose-500/25 cursor-pointer"
                        title="Reset all stale or unused pairing sessions"
                      >
                        <RotateCcw className="w-3 h-3" />
                        <span>RESET</span>
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={onCreatePairing}
                      disabled={creatingPairing}
                      data-testid="generate-pair-code-btn"
                      className="inline-flex items-center gap-1.5 text-[11px] font-mono-hud px-3 py-1.5 rounded-lg bg-amber-500/15 border border-amber-400/40 text-amber-200 hover:bg-amber-500/25 cursor-pointer disabled:opacity-50"
                    >
                      <RefreshCw className={`w-3.5 h-3.5 ${creatingPairing ? 'animate-spin' : ''}`} />
                      <span>{activeCode ? 'NEW CODE' : 'GENERATE CODE'}</span>
                    </button>
                  </div>
                </div>

                {activeCode ? (
                  <div className="flex flex-col items-center gap-3">
                    <div className="p-2.5 rounded-xl bg-white">
                      <svg
                        viewBox={`0 0 ${qrMatrix.length} ${qrMatrix.length}`}
                        className="w-32 h-32"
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
                        <p className="font-mono-hud text-[10px] text-slate-400">ACTIVE 6-DIGIT CODE</p>
                        <p
                          data-testid="phone-pairing-code"
                          className="font-mono-hud text-2xl font-black tracking-[0.28em] text-amber-300"
                        >
                          {activeCode}
                        </p>
                        {expiresAtMs > 0 && (
                          <p
                            data-testid="phone-pairing-expiry"
                            className="font-mono-hud text-[10px] text-amber-200/80 mt-0.5"
                          >
                            {expiresAtMs > nowMs
                              ? `Expires in ${Math.floor((expiresAtMs - nowMs) / 60000)}m ${String(
                                  Math.floor(((expiresAtMs - nowMs) % 60000) / 1000)
                                ).padStart(2, '0')}s`
                              : 'Pairing code expired — click NEW CODE'}
                          </p>
                        )}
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
                  </div>
                ) : (
                  <p className="text-xs text-slate-400">
                    Click <strong className="text-amber-200">GENERATE CODE</strong> for an automatic 6-digit code &amp;
                    QR, or fill in your own 6-digit code above.
                  </p>
                )}
              </div>
            </>
          ) : (
            /* Paired Device Summary + Real Remote Controls */
            <div className="glass-panel rounded-2xl border border-emerald-500/35 bg-black/60 p-5 space-y-4">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-mono-hud text-[10px] text-emerald-300 uppercase">PAIRED ANDROID DEVICE</p>
                  <h3 className="text-lg font-bold text-slate-100 mt-0.5">
                    {session?.deviceName || 'Android Device'}
                  </h3>
                  <p className="font-mono-hud text-[11px] text-slate-400">
                    {session?.deviceModel || 'Android'}
                    {session?.androidVersion ? ` • Android ${session.androidVersion}` : ''}
                    {activeCode ? ` • Code ${activeCode}` : ''}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  {onResetPairing && (
                    <button
                      type="button"
                      onClick={() => void onResetPairing(false)}
                      data-testid="paired-reset-pairing-btn"
                      className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-amber-500/15 border border-amber-400/45 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
                      title="Reset pairing and generate a new session"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      <span>RESET</span>
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={onDisconnect}
                    data-testid="disconnect-phone-btn"
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-rose-500/15 border border-rose-400/45 text-rose-300 hover:bg-rose-500/25 font-mono-hud text-xs cursor-pointer"
                  >
                    <Unplug className="w-3.5 h-3.5" />
                    <span>DISCONNECT</span>
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5 text-[11px] font-mono-hud">
                <div className="rounded-xl bg-[#0B1322] border border-slate-700/80 p-3">
                  <p className="text-slate-400">SCREEN MIRROR</p>
                  <p className={session?.mirroringActive ? 'text-emerald-300 font-bold' : 'text-amber-200'}>
                    {session?.mirroringActive ? 'LIVE STREAM' : 'STANDBY'}
                  </p>
                </div>
                <div className="rounded-xl bg-[#0B1322] border border-slate-700/80 p-3">
                  <p className="text-slate-400">ACCESSIBILITY</p>
                  <p className={session?.accessibilityEnabled ? 'text-emerald-300 font-bold' : 'text-slate-300'}>
                    {session?.accessibilityEnabled ? 'ENABLED' : 'OPTIONAL (OFF)'}
                  </p>
                </div>
                <div className="rounded-xl bg-[#0B1322] border border-slate-700/80 p-3">
                  <p className="text-slate-400">BATTERY</p>
                  <p className="text-emerald-300 font-bold">
                    {session?.batteryPercent != null ? `${session.batteryPercent}%` : 'ONLINE'}
                    {session?.batteryCharging ? ' ⚡' : ''}
                  </p>
                </div>
              </div>

              {/* Hardware & System Quick Actions */}
              <div className="space-y-2">
                <p className="font-mono-hud text-[10px] text-slate-400 uppercase tracking-wider">
                  SYSTEM &amp; HARDWARE CONTROLS
                </p>
                <div className="grid grid-cols-3 gap-2">
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_VOLUME_CONTROL', 'volume up')}
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Volume2 className="w-3.5 h-3.5 text-amber-300" />
                    <span>VOL +</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_VOLUME_CONTROL', 'volume down')}
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Volume2 className="w-3.5 h-3.5 text-amber-300" />
                    <span>VOL -</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_VOLUME_CONTROL', 'mute')}
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <VolumeX className="w-3.5 h-3.5 text-amber-300" />
                    <span>MUTE</span>
                  </button>
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_FLASHLIGHT', 'toggle flashlight')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Flashlight className="w-3.5 h-3.5 text-amber-300" />
                    <span>FLASHLIGHT</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_OPEN_NOTIFICATIONS', 'open notifications')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-cyan-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Bell className="w-3.5 h-3.5 text-cyan-300" />
                    <span>NOTIFICATIONS</span>
                  </button>
                </div>
                <div className="grid grid-cols-3 gap-2">
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_WIFI_CONTROL', 'open wifi settings')}
                    data-testid="phone-wifi-panel-btn"
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-cyan-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Wifi className="w-3.5 h-3.5 text-cyan-300" />
                    <span>WI-FI</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_BLUETOOTH_CONTROL', 'open bluetooth settings')}
                    data-testid="phone-bluetooth-panel-btn"
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-sky-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Bluetooth className="w-3.5 h-3.5 text-sky-300" />
                    <span>BLUETOOTH</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_BLUETOOTH_SCAN', 'scan nearby bluetooth devices')}
                    data-testid="phone-bluetooth-scan-btn"
                    className="flex items-center justify-center gap-1.5 px-2.5 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-sky-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Radar className="w-3.5 h-3.5 text-sky-300" />
                    <span>BT SCAN</span>
                  </button>
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_FIND_RING', 'ring my phone')}
                    data-testid="phone-find-ring-btn"
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-amber-500/15 border border-amber-400/45 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
                  >
                    <BellRing className="w-3.5 h-3.5 text-amber-300" />
                    <span>RING PHONE</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_STOP_RING', 'stop ringing')}
                    data-testid="phone-stop-ring-btn"
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-rose-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <BellOff className="w-3.5 h-3.5 text-rose-300" />
                    <span>STOP RING</span>
                  </button>
                </div>
              </div>

              {/* Cross-Device Clipboard Sync */}
              <div
                data-testid="phone-clipboard-panel"
                className="space-y-2.5 pt-2 border-t border-slate-800"
              >
                <div className="flex items-center justify-between">
                  <p className="font-mono-hud text-[10px] text-cyan-300 uppercase tracking-wider flex items-center gap-1.5">
                    <Clipboard className="w-3.5 h-3.5" />
                    <span>CROSS-DEVICE CLIPBOARD SYNC</span>
                  </p>
                  <button
                    type="button"
                    data-testid="phone-clipboard-pull-btn"
                    onClick={() => onSendPhoneCommand('PHONE_GET_CLIPBOARD', 'get phone clipboard')}
                    className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-cyan-500/15 border border-cyan-400/40 text-cyan-200 hover:bg-cyan-500/25 font-mono-hud text-[10px] cursor-pointer"
                  >
                    <Copy className="w-3 h-3" />
                    <span>PULL CLIPBOARD</span>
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
                    data-testid="phone-clipboard-input"
                    value={clipboardPushInput}
                    onChange={(e) => setClipboardPushInput(e.target.value)}
                    placeholder="Send text or link to phone clipboard"
                    aria-label="Text to copy to phone clipboard"
                    className="flex-1 min-h-[38px] rounded-xl bg-[#0B1322] border border-slate-700 px-3 font-mono-hud text-xs text-slate-200 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                  />
                  <button
                    type="submit"
                    data-testid="phone-clipboard-push-btn"
                    className="min-h-[38px] px-3 rounded-xl bg-cyan-500/20 border border-cyan-400/40 text-cyan-200 font-mono-hud text-xs hover:bg-cyan-500/30 cursor-pointer flex items-center gap-1"
                  >
                    <Send className="w-3.5 h-3.5" />
                    <span>PUSH</span>
                  </button>
                </form>
                {pulledClipboardText !== null && (
                  <div
                    data-testid="phone-clipboard-preview"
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

              {/* Navigation & Screen Mirroring */}
              <div className="space-y-2">
                <p className="font-mono-hud text-[10px] text-slate-400 uppercase tracking-wider">
                  NAVIGATION &amp; SCREEN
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
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-amber-500/15 border border-amber-400/45 text-amber-200 hover:bg-amber-500/25 font-mono-hud text-xs cursor-pointer"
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
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Camera className="w-4 h-4 text-amber-300" />
                    <span>CAMERA</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('GO_BACK', 'go back')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <ArrowLeft className="w-4 h-4 text-amber-300" />
                    <span>GO BACK</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('GO_HOME', 'go to home screen')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Home className="w-4 h-4 text-amber-300" />
                    <span>HOME</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('OPEN_RECENTS', 'open recents')}
                    className="col-span-2 flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-amber-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <MonitorSmartphone className="w-4 h-4 text-amber-300" />
                    <span>RECENTS APPS SWITCHER</span>
                  </button>
                </div>
              </div>

              {/* App Launcher */}
              <div className="space-y-2">
                <p className="font-mono-hud text-[10px] text-slate-400 uppercase tracking-wider">
                  QUICK LAUNCH APPS
                </p>
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'open YouTube on my phone', {
                        appKey: 'youtube',
                        displayName: 'YouTube',
                        androidPackages: ['com.google.android.youtube'],
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-rose-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Youtube className="w-4 h-4 text-rose-400" />
                    <span>YOUTUBE</span>
                  </button>

                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'open WhatsApp on my phone', {
                        appKey: 'whatsapp',
                        displayName: 'WhatsApp',
                        androidPackages: ['com.whatsapp'],
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-emerald-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <MessageCircle className="w-4 h-4 text-emerald-400" />
                    <span>WHATSAPP</span>
                  </button>

                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'Instagram kholo', {
                        appKey: 'instagram',
                        displayName: 'Instagram',
                        androidPackages: ['com.instagram.android'],
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-fuchsia-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Instagram className="w-4 h-4 text-fuchsia-400" />
                    <span>INSTAGRAM</span>
                  </button>

                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'open Flipkart on my phone', {
                        appKey: 'flipkart',
                        displayName: 'Flipkart',
                        androidPackages: ['com.flipkart.android'],
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-yellow-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <ShoppingBag className="w-4 h-4 text-yellow-400" />
                    <span>FLIPKART</span>
                  </button>

                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'open Calculator on my phone', {
                        appKey: 'calculator',
                        displayName: 'Calculator',
                        androidPackages: ['com.google.android.calculator', 'com.android.calculator2'],
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-blue-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <CalcIcon className="w-4 h-4 text-blue-400" />
                    <span>CALCULATOR</span>
                  </button>

                  <button
                    type="button"
                    onClick={() =>
                      onSendPhoneCommand('OPEN_PHONE_APP', 'Open Jio settings', {
                        appKey: 'jio_settings',
                        displayName: 'Jio Settings',
                        androidPackages: ['com.jio.myjio', 'com.android.settings'],
                        intentAction: 'android.settings.NETWORK_OPERATOR_SETTINGS',
                      })
                    }
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-slate-800/80 border border-slate-600/80 text-slate-200 hover:border-cyan-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <Settings className="w-4 h-4 text-cyan-300" />
                    <span>JIO SETTINGS</span>
                  </button>
                </div>
              </div>

              {/* Accessibility Screen Automation Form */}
              <div className="space-y-2.5 pt-2 border-t border-slate-800">
                <p className="font-mono-hud text-[10px] text-cyan-400 uppercase tracking-wider flex items-center gap-1.5">
                  <MousePointerClick className="w-3.5 h-3.5" />
                  <span>ACCESSIBILITY SCREEN AUTOMATION</span>
                </p>

                {/* Tap Element by text */}
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!tapTextInput.trim()) return;
                    onSendPhoneCommand('PHONE_TAP_ELEMENT', `click ${tapTextInput.trim()}`);
                    setTapTextInput('');
                  }}
                  className="flex gap-2"
                >
                  <input
                    type="text"
                    value={tapTextInput}
                    onChange={(e) => setTapTextInput(e.target.value)}
                    placeholder="Tap screen element (e.g. Skip, Allow, Next)"
                    aria-label="Tap button or text on screen"
                    className="flex-1 min-h-[38px] rounded-xl bg-[#0B1322] border border-slate-700 px-3 font-mono-hud text-xs text-slate-200 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                  />
                  <button
                    type="submit"
                    className="min-h-[38px] px-3.5 rounded-xl bg-cyan-500/20 border border-cyan-400/40 text-cyan-200 font-mono-hud text-xs hover:bg-cyan-500/30 cursor-pointer"
                  >
                    TAP
                  </button>
                </form>

                {/* Scroll controls */}
                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_SCROLL', 'scroll up')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-[#0B1322] border border-slate-700 text-slate-300 hover:border-cyan-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <ChevronUp className="w-3.5 h-3.5 text-cyan-300" />
                    <span>SCROLL UP</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendPhoneCommand('PHONE_SCROLL', 'scroll down')}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl bg-[#0B1322] border border-slate-700 text-slate-300 hover:border-cyan-400/50 font-mono-hud text-xs cursor-pointer"
                  >
                    <ChevronDown className="w-3.5 h-3.5 text-cyan-300" />
                    <span>SCROLL DOWN</span>
                  </button>
                </div>

                {/* Type text into focused field */}
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    if (!typeTextInput.trim()) return;
                    onSendPhoneCommand('PHONE_TYPE_TEXT', `type ${typeTextInput.trim()}`);
                    setTypeTextInput('');
                  }}
                  className="flex gap-2"
                >
                  <input
                    type="text"
                    value={typeTextInput}
                    onChange={(e) => setTypeTextInput(e.target.value)}
                    placeholder="Type text into focused field"
                    aria-label="Type text into active input field"
                    className="flex-1 min-h-[38px] rounded-xl bg-[#0B1322] border border-slate-700 px-3 font-mono-hud text-xs text-slate-200 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                  />
                  <button
                    type="submit"
                    className="min-h-[38px] px-3.5 rounded-xl bg-amber-500/20 border border-amber-400/40 text-amber-200 font-mono-hud text-xs hover:bg-amber-500/30 cursor-pointer"
                  >
                    TYPE
                  </button>
                </form>
              </div>
            </div>
          )}

          {lastCommandResult && (
            <div
              className={`rounded-xl border px-4 py-3 text-xs font-mono-hud space-y-2.5 ${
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
                    data-testid="phone-confirm-yes-btn"
                    onClick={() => onSendPhoneCommand('CONFIRM_ACTION', 'yes', { confirmed: true })}
                    className="flex-1 min-h-[38px] px-3 py-1.5 rounded-lg bg-emerald-500/20 border border-emerald-400/50 text-emerald-200 hover:bg-emerald-500/30 font-mono-hud text-xs cursor-pointer"
                  >
                    YES — CONFIRM
                  </button>
                  <button
                    type="button"
                    data-testid="phone-confirm-no-btn"
                    onClick={() => onSendPhoneCommand('CONFIRM_ACTION', 'no', { confirmed: false })}
                    className="flex-1 min-h-[38px] px-3 py-1.5 rounded-lg bg-rose-500/20 border border-rose-400/50 text-rose-200 hover:bg-rose-500/30 font-mono-hud text-xs cursor-pointer"
                  >
                    NO — CANCEL
                  </button>
                </div>
              )}
            </div>
          )}

          {/* Same-Wi-Fi Local Server Discovery Card */}
          <div
            data-testid="wifi-lan-discovery-card"
            className="glass-panel rounded-2xl border border-cyan-500/30 bg-[#060E1F]/90 p-4 space-y-3"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Wifi className="w-4 h-4 text-[#00E5FF]" />
                <h3 className="font-mono-hud text-xs font-bold tracking-wider text-cyan-200 uppercase">
                  SAME-WI-FI LOCAL SERVER
                </h3>
              </div>
              <div className="flex items-center gap-2">
                <span
                  className={`font-mono-hud text-[10px] px-2 py-0.5 rounded-full border ${
                    networkInfo?.mdnsActive
                      ? 'bg-emerald-500/15 border-emerald-400/40 text-emerald-300'
                      : 'bg-slate-800/80 border-slate-600 text-slate-300'
                  }`}
                >
                  {networkInfo?.mdnsActive ? 'mDNS ACTIVE' : 'LAN HOST'}
                </span>
                {onRefreshNetworkInfo && (
                  <button
                    type="button"
                    onClick={onRefreshNetworkInfo}
                    data-testid="refresh-wifi-info-btn"
                    className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-cyan-500/10 border border-cyan-400/35 text-cyan-200 font-mono-hud text-[10px] hover:bg-cyan-500/20 cursor-pointer"
                  >
                    <RefreshCw className="w-3 h-3" />
                    <span>REFRESH</span>
                  </button>
                )}
              </div>
            </div>

            <p className="text-xs text-slate-300 leading-relaxed">
              Your Android phone auto-discovers AM AI on the same Wi-Fi (<code className="text-cyan-200">_amai._tcp.local</code>). Select a LAN URL below to embed it in generated pairing codes:
            </p>

            {networkInfo?.addresses && networkInfo.addresses.length > 0 ? (
              <div className="flex flex-wrap gap-2">
                {networkInfo.addresses.map((addr) => {
                  const isActiveUrl = (selectedBaseUrl || networkInfo.primaryUrl) === addr.url;
                  return (
                    <button
                      key={`${addr.interfaceName}-${addr.address}`}
                      type="button"
                      data-testid="wifi-lan-address-btn"
                      onClick={() => onSelectBaseUrl?.(addr.url)}
                      className={`text-left px-3 py-2 rounded-xl border font-mono-hud text-[11px] transition-colors cursor-pointer ${
                        isActiveUrl
                          ? 'bg-cyan-500/20 border-[#00E5FF] text-cyan-100'
                          : 'bg-[#030712] border-slate-700 text-slate-300 hover:border-cyan-400/50'
                      }`}
                    >
                      <span className="block text-[9px] text-slate-400 uppercase">{addr.interfaceName}</span>
                      <span className="font-bold">{addr.url}</span>
                    </button>
                  );
                })}
              </div>
            ) : (
              <p className="font-mono-hud text-[11px] text-slate-400">
                Using current host URL ({typeof window !== 'undefined' ? window.location.origin : 'server'}). Local LAN IP detection available when running on Wi-Fi host.
              </p>
            )}
          </div>

          {/* Web Bluetooth Desktop Link Card */}
          <div
            data-testid="web-bluetooth-bridge-card"
            className="glass-panel rounded-2xl border border-sky-500/35 bg-[#060E1F]/90 p-4 space-y-3"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                {bluetoothState?.status === 'connected' ? (
                  <BluetoothConnected className="w-4 h-4 text-emerald-300" />
                ) : (
                  <Bluetooth className="w-4 h-4 text-sky-300" />
                )}
                <h3 className="font-mono-hud text-xs font-bold tracking-wider text-sky-200 uppercase">
                  WEB BLUETOOTH DESKTOP LINK
                </h3>
              </div>
              <span
                data-testid="web-bluetooth-status-badge"
                className={`font-mono-hud text-[10px] px-2.5 py-0.5 rounded-full border ${
                  bluetoothState?.status === 'connected'
                    ? 'bg-emerald-500/15 border-emerald-400/45 text-emerald-300'
                    : bluetoothState?.status === 'scanning'
                      ? 'bg-amber-500/15 border-amber-400/45 text-amber-200'
                      : bluetoothState?.status === 'error'
                        ? 'bg-rose-500/15 border-rose-400/45 text-rose-300'
                        : 'bg-slate-800/90 border-slate-600 text-slate-300'
                }`}
              >
                {bluetoothState?.status === 'connected'
                  ? 'BLE LINKED'
                  : bluetoothState?.status === 'scanning'
                    ? 'SCANNING...'
                    : bluetoothState?.supported === false
                      ? 'BROWSER UNSUPPORTED'
                      : bluetoothState?.status === 'error'
                        ? 'BLE ERROR'
                        : 'READY'}
              </span>
            </div>

            {bluetoothState?.status === 'connected' && bluetoothState.device ? (
              <div className="space-y-2.5">
                <div className="rounded-xl bg-[#030712] border border-emerald-500/35 p-3 font-mono-hud text-xs">
                  <p className="text-emerald-300 font-bold">{bluetoothState.device.name}</p>
                  <p className="text-[11px] text-slate-400">
                    {bluetoothState.device.deviceModel || 'Android BLE Peripheral'}
                    {bluetoothState.device.androidVersion ? ` • Android ${bluetoothState.device.androidVersion}` : ''}
                  </p>
                  {bluetoothState.device.lastMessage && (
                    <p className="text-[11px] text-cyan-200 mt-1">{bluetoothState.device.lastMessage}</p>
                  )}
                </div>
                {onDisconnectBluetooth && (
                  <button
                    type="button"
                    onClick={onDisconnectBluetooth}
                    data-testid="disconnect-bluetooth-btn"
                    className="w-full min-h-[44px] rounded-xl bg-rose-500/15 border border-rose-400/45 text-rose-200 hover:bg-rose-500/25 font-mono-hud text-xs font-bold flex items-center justify-center gap-2 cursor-pointer"
                  >
                    <Unplug className="w-4 h-4" />
                    <span>DISCONNECT BLUETOOTH</span>
                  </button>
                )}
              </div>
            ) : (
              <div className="space-y-2.5">
                <p className="text-xs text-slate-300 leading-relaxed">
                  Enable <strong className="text-sky-200">BLE Discoverable</strong> inside AM AI Android (&ldquo;Phone Link → Bluetooth&rdquo;), then click below to auto-pair over Bluetooth Low Energy or send commands offline.
                </p>
                {bluetoothState?.error && (
                  <p className="rounded-xl bg-rose-500/10 border border-rose-400/40 px-3 py-2 text-[11px] font-mono-hud text-rose-200">
                    {bluetoothState.error}
                  </p>
                )}
                {bluetoothState?.supported === false ? (
                  <p className="font-mono-hud text-[11px] text-amber-200">
                    Web Bluetooth requires Chrome/Edge over HTTPS or localhost. Use Wi-Fi LAN or 6-digit code pairing above.
                  </p>
                ) : (
                  <button
                    type="button"
                    disabled={bluetoothState?.status === 'scanning' || !onConnectBluetooth}
                    onClick={() => void onConnectBluetooth?.()}
                    data-testid="connect-via-bluetooth-btn"
                    className="w-full min-h-[48px] rounded-xl bg-sky-500/20 border border-sky-400/50 text-sky-100 hover:bg-sky-500/30 font-display text-xs font-bold tracking-[0.12em] flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
                  >
                    <Bluetooth className="w-4 h-4" />
                    <span>
                      {bluetoothState?.status === 'scanning' ? 'SEARCHING PHONE BLE...' : 'CONNECT VIA BLUETOOTH'}
                    </span>
                  </button>
                )}
              </div>
            )}
          </div>

          {/* Verified Signed Release APK Card */}
          <div
            data-testid="android-release-apk-card"
            className="glass-panel rounded-2xl border border-emerald-500/35 bg-[#060E1F]/90 p-4 space-y-2.5"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Download className="w-4 h-4 text-emerald-300" />
                <h3 className="font-mono-hud text-xs font-bold tracking-wider text-emerald-200 uppercase">
                  AM AI ANDROID RELEASE APK
                </h3>
              </div>
              <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded-full border bg-emerald-500/15 border-emerald-400/40 text-emerald-300">
                {apkInfo?.available ? `v${apkInfo.version} SIGNED` : 'RELEASE CHANNEL'}
              </span>
            </div>

            {apkInfo?.available && apkInfo.downloadPath ? (
              <div className="space-y-2">
                <p className="text-xs text-slate-300 leading-relaxed">
                  Package <code className="text-emerald-200">{apkInfo.packageId}</code> • Non-debuggable release build.
                  {apkInfo.sizeBytes ? ` (${(apkInfo.sizeBytes / (1024 * 1024)).toFixed(1)} MB)` : ''}
                </p>
                {apkInfo.sha256 && (
                  <p className="font-mono-hud text-[10px] text-slate-400 break-all">
                    SHA-256: <span className="text-slate-200">{apkInfo.sha256}</span>
                  </p>
                )}
                {apkInfo.certSha256 && (
                  <p className="font-mono-hud text-[10px] text-slate-400 break-all">
                    CERT FINGERPRINT: <span className="text-slate-200">{apkInfo.certSha256}</span>
                  </p>
                )}
                <a
                  href={apkInfo.downloadPath}
                  download={apkInfo.filename}
                  data-testid="download-release-apk-btn"
                  className="w-full min-h-[44px] rounded-xl bg-emerald-500/20 border border-emerald-400/50 text-emerald-100 hover:bg-emerald-500/30 font-display text-xs font-bold tracking-[0.12em] flex items-center justify-center gap-2"
                >
                  <Download className="w-4 h-4" />
                  <span>DOWNLOAD SIGNED APK</span>
                </a>
              </div>
            ) : (
              <p className="font-mono-hud text-[11px] text-slate-400">
                {apkInfo?.error ||
                  'Release APK hosting not configured yet (set AM_AI_APK_URL to a verified HTTPS signed release asset).'}
              </p>
            )}
          </div>

          <div className="rounded-xl border border-slate-800 bg-black/50 p-3.5 flex items-start gap-2.5 text-[11px] text-slate-400">
            <ShieldCheck className="w-4 h-4 text-amber-400 shrink-0 mt-0.5" />
            <span>
              Authenticated session tokens protect WebRTC signaling, MediaProjection live frames, and voice actions.
            </span>
          </div>
        </div>

        {/* Right Column: Interactive Live Android Screen Mirror Viewport */}
        <div className="lg:col-span-7 flex flex-col rounded-2xl border border-amber-500/25 bg-black/95 p-4 sm:p-5 min-h-[420px] gap-3">
          {/* Mirror Viewport Controls */}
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
                data-testid="phone-touch-control-toggle"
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
                data-testid="phone-mirror-snapshot-btn"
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
                data-testid="phone-mirror-touch-surface"
                className={`relative inline-block select-none ${touchControlEnabled ? 'cursor-crosshair' : 'cursor-default'}`}
              >
                <video
                  ref={videoRef}
                  autoPlay
                  playsInline
                  muted
                  data-testid="phone-mirror-video"
                  className="max-h-[64vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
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
                data-testid="phone-mirror-touch-surface"
                className={`relative inline-block select-none ${touchControlEnabled ? 'cursor-crosshair' : 'cursor-default'}`}
              >
                <img
                  ref={frameImgRef}
                  src={`data:${latestFrame?.mimeType || 'image/jpeg'};base64,${latestFrame?.frameBase64}`}
                  alt="Live Android Phone Screen Mirror"
                  draggable={false}
                  data-testid="phone-mirror-frame"
                  className="max-h-[64vh] w-auto rounded-xl border border-amber-400/40 shadow-[0_0_30px_rgba(255,149,0,0.2)]"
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
                <MonitorSmartphone className="w-12 h-12 text-amber-400/65 mx-auto" />
                <p className="font-display text-sm font-bold text-amber-100">
                  {isPaired ? 'AWAITING LIVE PHONE SCREEN' : 'LIVE PHONE MIRROR STAGE'}
                </p>
                <p className="text-xs text-slate-400 leading-relaxed">
                  {isPaired
                    ? 'Tap SHOW SCREEN or say "Show my phone screen". Once active, click or drag directly on the screen to control your phone.'
                    : 'Fill in a 6-digit code or generate a pairing code to connect your Android phone and mirror its live display here.'}
                </p>
              </div>
            )}
          </div>
          {isPaired && touchControlEnabled && !session?.accessibilityEnabled && (hasLiveVideo || hasLiveFrame) && (
            <p className="text-center font-mono-hud text-[10px] text-amber-300/85">
              Enable AM AI Accessibility Service in Android Phone Link to allow direct touch &amp; swipe gestures on the mirror.
            </p>
          )}
        </div>
      </div>
    </div>
  );
};
