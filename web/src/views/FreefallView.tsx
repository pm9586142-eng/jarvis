import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  CheckCircle2,
  Download,
  Eye,
  Mic,
  MicOff,
  Monitor,
  MonitorOff,
  Play,
  ShieldAlert,
  ShieldCheck,
  Square,
  Trash2,
  Wrench,
} from 'lucide-react';
import {
  buildWebAgentPlan,
  DomObservation,
  redactSensitiveSecrets,
} from '../services/agent/sharedAgentContract.js';
import {
  InstantCommandResult,
  parseInstantCommand,
} from '../services/agent/instantCommandGrammar.js';
import {
  buildWebReadinessSnapshot,
  createSixClockTelemetry,
  evaluateTypedDecision,
  loadScopedNotes,
  saveScopedNote,
} from '../services/agent/agentDiagnostics.js';
import {
  buildFreefallExportBundle,
  FREEFALL_MODE_META,
  FREEFALL_MODES,
  FreefallOperatingMode,
  FreefallTimelineEntry,
  loadFreefallMode,
  saveFreefallMode,
} from '../services/agent/freefallModeState.js';
import {
  LiveScreenShareHandle,
  ScreenVisionFrame,
  ScreenVisionMetrics,
  startLiveScreenShare,
} from '../services/agent/webScreenVision.js';
import { WebAgentControlCenter } from '../components/WebAgentControlCenter';

const SAMPLE_PROMPTS = [
  'Point at search bar',
  'Scroll down',
  'YouTube kholo',
  'Clear overlay',
];

const INITIAL_SCREEN_METRICS: ScreenVisionMetrics = {
  streaming: false,
  paused: false,
  pausedSensitive: false,
  lastPauseReason: null,
  framesAccepted: 0,
  framesDeduplicated: 0,
  framesSkippedSensitive: 0,
  lastFrameAtMs: 0,
};

interface BrowserSpeechRecognition {
  lang: string;
  interimResults: boolean;
  continuous: boolean;
  onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: ((ev: { error?: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
  abort: () => void;
}

interface FreefallViewProps {
  onBackToDashboard: () => void;
}

function downloadFile(filename: string, mimeType: string, content: string) {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export const FreefallView: React.FC<FreefallViewProps> = ({ onBackToDashboard }) => {
  const [mode, setMode] = useState<FreefallOperatingMode>(() => loadFreefallMode());
  const [status, setStatus] = useState<string>('IDLE');
  const [statusMessage, setStatusMessage] = useState<string>(
    'Ready in Guide mode (visual highlights only).'
  );
  const [command, setCommand] = useState('');
  const [guideHint, setGuideHint] = useState<string | null>(null);
  const [timeline, setTimeline] = useState<FreefallTimelineEntry[]>([]);
  const [scopedNotes, setScopedNotes] = useState<Record<string, string>>(() => loadScopedNotes());
  const [noteHost, setNoteHost] = useState('');
  const [noteBody, setNoteBody] = useState('');
  const [showConfirmClear, setShowConfirmClear] = useState(false);
  const [showOperatorPanel, setShowOperatorPanel] = useState(false);

  // Live screen share + AI vision analysis
  const [screenMetrics, setScreenMetrics] = useState<ScreenVisionMetrics>(INITIAL_SCREEN_METRICS);
  const [lastFrame, setLastFrame] = useState<ScreenVisionFrame | null>(null);
  const [screenError, setScreenError] = useState<string | null>(null);
  const [screenAnalysis, setScreenAnalysis] = useState<string | null>(null);
  const [analyzingScreen, setAnalyzingScreen] = useState(false);
  const screenHandleRef = useRef<LiveScreenShareHandle | null>(null);
  const latestObsRef = useRef<DomObservation | null>(null);

  // Voice STT + Laila TTS feedback
  const [voiceLang, setVoiceLang] = useState<'en-IN' | 'hi-IN'>('en-IN');
  const [voiceListening, setVoiceListening] = useState(false);
  const [voiceStatus, setVoiceStatus] = useState<string | null>(null);
  const speechRecRef = useRef<BrowserSpeechRecognition | null>(null);
  const activeAudioRef = useRef<HTMLAudioElement | null>(null);

  // Instant grammar repeat & six-clock local telemetry
  const lastInstantRef = useRef<{ cmd: InstantCommandResult; atMs: number } | null>(null);
  const telemetryRef = useRef(createSixClockTelemetry(120));
  const [traceCount, setTraceCount] = useState(0);

  const appendTimeline = useCallback(
    (kind: string, summary: string, itemMode: FreefallOperatingMode = mode) => {
      const entry: FreefallTimelineEntry = {
        id: `ff_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`,
        kind: kind.toUpperCase(),
        summary: redactSensitiveSecrets(summary).slice(0, 240),
        mode: itemMode,
        timestampMs: Date.now(),
      };
      setTimeline((prev) => [entry, ...prev].slice(0, 60));
    },
    [mode]
  );

  const stopLailaAudio = useCallback(() => {
    try {
      activeAudioRef.current?.pause();
      activeAudioRef.current = null;
      window.speechSynthesis?.cancel();
    } catch {
      // ignore cancellation errors
    }
  }, []);

  const speakWithLaila = useCallback(
    async (text: string) => {
      const clean = text.trim().slice(0, 320);
      if (!clean) return;
      stopLailaAudio();
      try {
        const resp = await fetch('/api/tts/synthesize', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            text: clean,
            bcp47Lang: voiceLang,
            femaleVoiceEnabled: true,
            autoDetectLanguage: true,
            stylePreset: 'laila_soft',
            voiceName: 'Laila',
            responseFormat: 'mp3',
          }),
        });
        if (!resp.ok || !(resp.headers.get('content-type') || '').includes('audio')) return;
        const blob = await resp.blob();
        const url = URL.createObjectURL(blob);
        const audio = new Audio(url);
        activeAudioRef.current = audio;
        audio.onended = () => URL.revokeObjectURL(url);
        audio.onerror = () => URL.revokeObjectURL(url);
        await audio.play().catch(() => URL.revokeObjectURL(url));
      } catch {
        // offline fallback: silent
      }
    },
    [stopLailaAudio, voiceLang]
  );

  useEffect(() => {
    return () => {
      screenHandleRef.current?.stop();
      speechRecRef.current?.abort();
      stopLailaAudio();
    };
  }, [stopLailaAudio]);

  const handleModeChange = (next: FreefallOperatingMode) => {
    const saved = saveFreefallMode(next);
    setMode(saved);
    setStatusMessage(FREEFALL_MODE_META[saved].shortHint);
    appendTimeline('MODE', `Switched to ${FREEFALL_MODE_META[saved].label} mode.`, saved);
  };

  const handleEmergencyStop = () => {
    screenHandleRef.current?.stop();
    screenHandleRef.current = null;
    try {
      speechRecRef.current?.abort();
    } catch {
      // ignore abort errors
    }
    stopLailaAudio();
    setVoiceListening(false);
    setGuideHint(null);
    setStatus('STOPPED');
    setStatusMessage('Emergency stop triggered: live capture, voice, and guidance halted.');
    appendTimeline('STOP', 'Emergency stop halted all Freefall activity.');
  };

  const handleToggleScreenShare = async () => {
    setScreenError(null);
    if (screenHandleRef.current) {
      screenHandleRef.current.stop();
      screenHandleRef.current = null;
      return;
    }
    try {
      const handle = await startLiveScreenShare({
        getContextMeta: () => ({
          url: latestObsRef.current?.url || '',
          title: latestObsRef.current?.title || '',
          visibleText: latestObsRef.current?.visibleText || [],
          hasPasswordInput: Boolean(latestObsRef.current?.hasOtpOrPasswordPrompt),
        }),
        onFrame: (frame) => setLastFrame(frame),
        onPrivacyPause: (reason) => {
          setStatus('PRIVACY_HOLD');
          setScreenError(`Privacy hold: ${reason}`);
          appendTimeline('PRIVACY', `Capture paused (${reason})`);
        },
        onMetrics: (m) => setScreenMetrics(m),
        onStopped: () => {
          screenHandleRef.current = null;
          setScreenMetrics((prev) => ({ ...prev, streaming: false, paused: false }));
        },
      });
      screenHandleRef.current = handle;
      setStatus(mode === 'GUIDE' ? 'GUIDING' : 'OBSERVING');
      appendTimeline('SCREEN', 'Started privacy-gated screen sharing.');
    } catch (err) {
      setScreenError(err instanceof Error ? err.message : 'Screen share permission denied or unsupported.');
    }
  };

  const handleAnalyzeFrame = async () => {
    if (!lastFrame?.dataUrl || screenMetrics.pausedSensitive) return;
    setAnalyzingScreen(true);
    setScreenAnalysis(null);
    const t0 = Date.now();
    try {
      const base64 = lastFrame.dataUrl.replace(/^data:image\/[^;]+;base64,/, '');
      const resp = await fetch('/api/vision', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          imageBase64: base64,
          mimeType: 'image/jpeg',
          mode: 'diagram',
          question: 'Summarize the visible UI, key labels, and safest next guidance step.',
        }),
      });
      if (!resp.ok) {
        setScreenAnalysis(`Vision endpoint returned HTTP ${resp.status}.`);
        return;
      }
      const data = (await resp.json()) as { text?: string; analysis?: string; error?: string };
      const summary = (data.text || data.analysis || data.error || 'No analysis returned.').trim();
      setScreenAnalysis(summary);
      telemetryRef.current.record({
        actionId: `ff_vis_${Date.now().toString(36)}`,
        actionKind: 'VISION_ANALYZE',
        inferenceMs: Date.now() - t0,
      });
      setTraceCount(telemetryRef.current.snapshot().length);
      appendTimeline('VISION', summary);
    } catch {
      setScreenAnalysis('Vision backend unreachable right now.');
    } finally {
      setAnalyzingScreen(false);
    }
  };

  const handleVoiceBargeIn = () => {
    stopLailaAudio();
    if (voiceListening) {
      speechRecRef.current?.stop();
      setVoiceListening(false);
      setVoiceStatus('Listening stopped.');
      return;
    }
    const win = window as unknown as {
      SpeechRecognition?: new () => BrowserSpeechRecognition;
      webkitSpeechRecognition?: new () => BrowserSpeechRecognition;
    };
    const Ctor = win.SpeechRecognition || win.webkitSpeechRecognition;
    if (!Ctor) {
      setVoiceStatus('Browser SpeechRecognition API is not supported here.');
      return;
    }
    const rec = new Ctor();
    rec.lang = voiceLang;
    rec.interimResults = false;
    rec.continuous = false;
    rec.onresult = (ev) => {
      const heard = ev.results?.[0]?.[0]?.transcript?.trim() || '';
      if (heard) {
        setCommand(heard);
        setVoiceStatus(`Heard: "${heard}"`);
      }
    };
    rec.onerror = (ev) => {
      setVoiceListening(false);
      setVoiceStatus(`Voice error: ${ev?.error || 'permission denied'}`);
    };
    rec.onend = () => setVoiceListening(false);
    speechRecRef.current = rec;
    setVoiceListening(true);
    setVoiceStatus(`Listening (${voiceLang})...`);
    rec.start();
  };

  const handleRunCommand = (rawInput: string) => {
    const clean = rawInput.trim();
    if (!clean) return;
    const t0 = Date.now();

    const decision = evaluateTypedDecision({ userUtterance: clean });
    if (!decision.isForAgent) {
      setStatusMessage(decision.reason);
      return;
    }

    const instant = parseInstantCommand(clean, {
      lastCommand: lastInstantRef.current?.cmd || null,
      lastCommandAtMs: lastInstantRef.current?.atMs || 0,
    });
    if (instant) {
      lastInstantRef.current = { cmd: instant, atMs: Date.now() };
      if (instant.kind === 'STOP') {
        handleEmergencyStop();
        return;
      }
      if (instant.kind === 'PAUSE') {
        setStatus('PAUSED');
        setStatusMessage('Paused by instant command.');
        appendTimeline('PAUSE', 'Paused via instant command.');
        return;
      }
      if (instant.kind === 'CLEAR_OVERLAY') {
        setGuideHint(null);
        setStatusMessage('Overlay highlight cleared.');
        appendTimeline('GUIDE', 'Cleared visual overlay.');
        return;
      }
      if (instant.kind === 'POINT_HINT') {
        const hint = `Guide highlight: "${instant.argument}"`;
        setGuideHint(hint);
        setStatus('GUIDING');
        setStatusMessage(hint);
        appendTimeline('GUIDE', hint);
        telemetryRef.current.record({ actionId: `ff_inst_${Date.now()}`, actionKind: instant.kind, dispatchMs: Date.now() - t0 });
        setTraceCount(telemetryRef.current.snapshot().length);
        void speakWithLaila(hint);
        return;
      }
    }

    const plan = buildWebAgentPlan(instant?.repeatedFromPrevious ? instant.label : clean, latestObsRef.current);
    telemetryRef.current.record({
      actionId: `ff_plan_${Date.now().toString(36)}`,
      actionKind: mode,
      inferenceMs: Date.now() - t0,
    });
    setTraceCount(telemetryRef.current.snapshot().length);

    if (plan.blocked) {
      const msg = plan.blockReason || 'Blocked by safety policy.';
      setStatus('ERROR');
      setStatusMessage(msg);
      appendTimeline('BLOCKED', msg);
      return;
    }

    if (mode === 'GUIDE') {
      const first = plan.steps[0];
      const msg = `Guide preview (${plan.steps.length} step): ${first?.description || clean}`;
      setGuideHint(msg);
      setStatus('GUIDING');
      setStatusMessage(msg);
      appendTimeline('GUIDE', msg);
      void speakWithLaila(msg);
    } else if (mode === 'DRY_RUN') {
      const msg = `[DRY-RUN] Planned ${plan.steps.length} step(s): ${plan.steps.map((s) => s.description).join(' → ')}`;
      setStatus('PAUSED');
      setStatusMessage(msg);
      appendTimeline('DRY_RUN', msg);
    } else {
      setShowOperatorPanel(true);
      setStatus('CONFIRM');
      setStatusMessage('Opened Browser Operator below to execute with confirmation gates.');
      appendTimeline('CONFIRM', `Prepared for confirmation: ${clean}`);
    }
    setCommand('');
  };

  const readiness = buildWebReadinessSnapshot({
    extensionConnected: false,
    authorizedDomains: 0,
    screenShareActive: screenMetrics.streaming,
    voiceSupported:
      typeof window !== 'undefined' &&
      ('SpeechRecognition' in window || 'webkitSpeechRecognition' in window),
    mcpServersLoaded: 0,
    privacyGuardActive: true,
  });

  const handleExportJson = () => {
    const bundle = buildFreefallExportBundle({
      mode,
      status,
      readiness,
      scopedNotes,
      timeline,
      traces: telemetryRef.current.snapshot(),
    });
    downloadFile(
      `am-ai-freefall-export-${Date.now()}.json`,
      'application/json',
      JSON.stringify(bundle, null, 2)
    );
    setStatusMessage('Exported local Freefall JSON bundle.');
  };

  const handleExportJsonl = () => {
    const payload = telemetryRef.current.exportJsonl() || '{"empty":true}';
    downloadFile(`am-ai-freefall-traces-${Date.now()}.jsonl`, 'text/plain', payload);
    setStatusMessage('Exported local six-clock timing traces (JSONL).');
  };

  const handleClearLocalData = () => {
    telemetryRef.current.clear();
    setTraceCount(0);
    setTimeline([]);
    Object.keys(scopedNotes).forEach((k) => saveScopedNote(k, ''));
    setScopedNotes({});
    setGuideHint(null);
    setShowConfirmClear(false);
    setStatus('IDLE');
    setStatusMessage('Local Freefall notes, timeline, and traces cleared.');
  };

  return (
    <div className="space-y-4">
      {/* Header & Persistent Emergency Stop */}
      <div className="glass-panel-glow rounded-2xl p-4 sm:p-5 border border-cyan-400/35 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <button
            type="button"
            data-testid="freefall-back-btn"
            onClick={onBackToDashboard}
            className="min-h-[40px] min-w-[40px] rounded-xl bg-[#040812] border border-slate-700 hover:border-cyan-400/60 flex items-center justify-center text-slate-200 cursor-pointer"
            aria-label="Back to Command Center"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <div className="min-w-0">
            <div className="flex items-center gap-2 flex-wrap">
              <Eye className="w-4 h-4 text-cyan-300 shrink-0" />
              <h1 className="font-mono-hud text-sm sm:text-base font-bold text-cyan-300 tracking-wider">
                FREEFALL WORKSPACE
              </h1>
              <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded border bg-cyan-500/15 border-cyan-400/50 text-cyan-200">
                {FREEFALL_MODE_META[mode].label.toUpperCase()} • {status}
              </span>
            </div>
            <p className="text-xs text-slate-400 truncate mt-0.5">{statusMessage}</p>
          </div>
        </div>

        <button
          type="button"
          data-testid="freefall-emergency-stop"
          onClick={handleEmergencyStop}
          className="px-3.5 py-2 rounded-xl bg-rose-500/20 border border-rose-400/70 hover:bg-rose-500/30 font-mono-hud text-xs font-bold text-rose-200 flex items-center gap-1.5 cursor-pointer"
        >
          <Square className="w-3.5 h-3.5" />
          <span>Emergency Stop</span>
        </button>
      </div>

      {/* Mode Switcher & Live Command */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="space-y-4">
          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-3">
            <h2 className="font-mono-hud text-[11px] font-bold text-cyan-300 tracking-wider">
              OPERATING MODE
            </h2>
            <div className="grid grid-cols-3 gap-2">
              {FREEFALL_MODES.map((m) => {
                const selected = mode === m;
                return (
                  <button
                    key={m}
                    type="button"
                    data-testid={`freefall-mode-${m.toLowerCase()}`}
                    onClick={() => handleModeChange(m)}
                    className={`min-h-[44px] rounded-xl border font-mono-hud text-xs font-bold transition-colors cursor-pointer ${
                      selected
                        ? 'bg-cyan-400/20 border-cyan-400 text-cyan-200'
                        : 'bg-[#040812] border-slate-700 text-slate-400 hover:border-slate-500'
                    }`}
                  >
                    {FREEFALL_MODE_META[m].label}
                  </button>
                );
              })}
            </div>
            <p className="text-[11px] text-slate-400">{FREEFALL_MODE_META[mode].shortHint}</p>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              handleRunCommand(command);
            }}
            className="glass-panel-glow rounded-2xl p-4 border border-cyan-500/30 space-y-3"
          >
            <h2 className="font-mono-hud text-[11px] font-bold text-cyan-300 tracking-wider">
              LIVE COMMAND ({FREEFALL_MODE_META[mode].label.toUpperCase()})
            </h2>
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="text"
                value={command}
                data-testid="freefall-command-input"
                onChange={(e) => setCommand(e.target.value)}
                placeholder="English, Hindi, or Hinglish command..."
                className="flex-1 bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl px-3 py-2.5 text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
              />
              <button
                type="button"
                onClick={handleVoiceBargeIn}
                className={`px-3 py-2.5 rounded-xl border font-mono-hud text-[10px] flex items-center justify-center gap-1.5 cursor-pointer ${
                  voiceListening
                    ? 'bg-rose-500/20 border-rose-400 text-rose-200 animate-pulse'
                    : 'bg-[#040812] border-slate-700 text-cyan-200'
                }`}
              >
                {voiceListening ? <MicOff className="w-3.5 h-3.5" /> : <Mic className="w-3.5 h-3.5" />}
                <span>{voiceListening ? 'STOP' : voiceLang}</span>
              </button>
              <button
                type="button"
                onClick={() => setVoiceLang((p) => (p === 'en-IN' ? 'hi-IN' : 'en-IN'))}
                className="px-2.5 py-2.5 rounded-xl bg-[#040812] border border-slate-700 font-mono-hud text-[10px] text-slate-300 cursor-pointer"
              >
                {voiceLang === 'en-IN' ? 'HI' : 'EN'}
              </button>
              <button
                type="submit"
                disabled={!command.trim()}
                data-testid="freefall-run-btn"
                className="px-4 py-2.5 rounded-xl bg-cyan-400 hover:bg-cyan-300 disabled:opacity-40 text-[#02040A] font-display text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Play className="w-3.5 h-3.5" />
                <span>Run</span>
              </button>
            </div>
            {voiceStatus && <p className="text-[11px] text-cyan-200">{voiceStatus}</p>}
            {guideHint && (
              <div className="p-2.5 rounded-lg bg-emerald-500/10 border border-emerald-400/50 text-xs text-emerald-200 flex items-center gap-2">
                <CheckCircle2 className="w-4 h-4 shrink-0" />
                <span>{guideHint}</span>
              </div>
            )}
            <div className="flex flex-wrap gap-1.5">
              {SAMPLE_PROMPTS.map((sample) => (
                <button
                  key={sample}
                  type="button"
                  onClick={() => setCommand(sample)}
                  className="px-2.5 py-1 rounded-full bg-[#040812] border border-slate-700 hover:border-cyan-400/50 text-[10px] text-slate-300 cursor-pointer"
                >
                  {sample}
                </button>
              ))}
            </div>
          </form>

          {/* Privacy-Gated Live Screen Vision */}
          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <h2 className="font-mono-hud text-[11px] font-bold text-cyan-300 flex items-center gap-1.5">
                <Monitor className="w-3.5 h-3.5" />
                <span>LIVE SCREEN VISION</span>
              </h2>
              <button
                type="button"
                onClick={handleToggleScreenShare}
                className={`px-2.5 py-1.5 rounded-lg border font-mono-hud text-[10px] flex items-center gap-1 cursor-pointer ${
                  screenMetrics.streaming
                    ? 'bg-rose-500/20 border-rose-400/60 text-rose-200'
                    : 'bg-cyan-500/15 border-cyan-400/50 text-cyan-200'
                }`}
              >
                {screenMetrics.streaming ? <MonitorOff className="w-3.5 h-3.5" /> : <Monitor className="w-3.5 h-3.5" />}
                <span>{screenMetrics.streaming ? 'Stop Share' : 'Share Screen'}</span>
              </button>
            </div>
            {screenMetrics.pausedSensitive && (
              <div className="p-2 rounded-lg bg-amber-500/10 border border-amber-400/50 text-[11px] text-amber-200 flex items-center gap-2">
                <ShieldAlert className="w-4 h-4 shrink-0" />
                <span>Privacy Hold: {screenMetrics.lastPauseReason || 'sensitive content detected'}.</span>
              </div>
            )}
            {screenError && !screenMetrics.pausedSensitive && (
              <p className="text-[11px] text-rose-300">{screenError}</p>
            )}
            {lastFrame ? (
              <div className="space-y-2">
                <img
                  src={lastFrame.dataUrl}
                  alt="Privacy-gated Freefall screen capture"
                  className="w-full h-36 object-cover rounded-lg border border-slate-800"
                />
                <button
                  type="button"
                  disabled={analyzingScreen || screenMetrics.pausedSensitive}
                  onClick={handleAnalyzeFrame}
                  className="w-full py-2 rounded-lg bg-cyan-500/15 border border-cyan-400/50 font-mono-hud text-[10px] text-cyan-200 disabled:opacity-40 cursor-pointer"
                >
                  {analyzingScreen ? 'Analyzing via /api/vision...' : 'Analyze Frame (AI Vision)'}
                </button>
                {screenAnalysis && (
                  <p className="text-[11px] text-slate-300 bg-[#040812] border border-slate-800 rounded-lg p-2.5 max-h-28 overflow-y-auto">
                    {screenAnalysis}
                  </p>
                )}
              </div>
            ) : (
              <p className="text-[11px] text-slate-500">
                Uses browser <code className="text-cyan-200">getDisplayMedia()</code> with pre-encode privacy gating for passwords, OTPs, banking, and messaging sites.
              </p>
            )}
          </div>
        </div>

        {/* Right Column: Timeline, Doctor, Scoped Notes & Local Export */}
        <div className="space-y-4">
          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-2.5">
            <h2 className="font-mono-hud text-[11px] font-bold text-violet-300">
              SESSION TIMELINE ({timeline.length})
            </h2>
            {timeline.length === 0 ? (
              <p className="text-[11px] text-slate-500">
                No Freefall events yet. Run a command in Guide mode to preview visual highlights safely.
              </p>
            ) : (
              <div className="space-y-1.5 max-h-44 overflow-y-auto">
                {timeline.slice(0, 12).map((item) => (
                  <div
                    key={item.id}
                    className="p-2 rounded-lg bg-[#040812] border border-slate-800 flex items-start justify-between gap-2 text-[11px]"
                  >
                    <span className="text-slate-200">
                      <strong className="text-cyan-300">{item.kind}:</strong> {item.summary}
                    </span>
                    <span className="font-mono-hud text-[9px] text-slate-400 shrink-0">{item.mode}</span>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-2">
            <h2 className="font-mono-hud text-[11px] font-bold text-emerald-300 flex items-center gap-1.5">
              <ShieldCheck className="w-3.5 h-3.5" />
              <span>READINESS DOCTOR (NO KEYS EXPOSED)</span>
            </h2>
            <div className="space-y-1.5">
              {readiness.checks.map((c) => (
                <div key={c.id} className="text-[11px] flex items-start justify-between gap-2 border-b border-slate-900 pb-1">
                  <span className="text-slate-200 font-medium">{c.label}</span>
                  <span className={c.ok ? 'text-emerald-300 text-right' : 'text-amber-300 text-right'}>{c.detail}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-2.5">
            <h2 className="font-mono-hud text-[11px] font-bold text-sky-300">
              PER-SITE SCOPED NOTES ({Object.keys(scopedNotes).length})
            </h2>
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="text"
                value={noteHost}
                onChange={(e) => setNoteHost(e.target.value)}
                placeholder="Host (e.g. wikipedia.org)"
                className="sm:w-44 bg-[#040812] border border-slate-700 rounded-lg px-2.5 py-2 text-[11px] text-slate-100"
              />
              <input
                type="text"
                value={noteBody}
                onChange={(e) => setNoteBody(e.target.value)}
                placeholder="Preference only (secrets auto-redacted)"
                className="flex-1 bg-[#040812] border border-slate-700 rounded-lg px-2.5 py-2 text-[11px] text-slate-100"
              />
              <button
                type="button"
                data-testid="freefall-save-note"
                onClick={() => {
                  if (!noteHost.trim() || !noteBody.trim()) return;
                  setScopedNotes(saveScopedNote(noteHost, noteBody));
                  setNoteBody('');
                  setStatusMessage(`Saved local scoped note for ${noteHost.trim()}.`);
                }}
                className="px-3 py-2 rounded-lg bg-sky-500/20 border border-sky-400/50 font-mono-hud text-[10px] text-sky-200 cursor-pointer"
              >
                Save
              </button>
            </div>
            {Object.entries(scopedNotes).length > 0 && (
              <div className="space-y-1 max-h-28 overflow-y-auto">
                {Object.entries(scopedNotes).map(([host, val]) => (
                  <div key={host} className="flex items-center justify-between gap-2 bg-[#040812] border border-slate-800 rounded-lg px-2.5 py-1.5 text-[11px]">
                    <span className="truncate text-slate-300">
                      <strong className="text-sky-300">{host}:</strong> {val}
                    </span>
                    <button
                      type="button"
                      aria-label={`Delete note for ${host}`}
                      onClick={() => setScopedNotes(saveScopedNote(host, ''))}
                      className="text-slate-500 hover:text-rose-300 cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="glass-panel-glow rounded-2xl p-4 border border-slate-800 space-y-2.5">
            <h2 className="font-mono-hud text-[11px] font-bold text-cyan-300">
              LOCAL TRACES &amp; EXPORT ({traceCount})
            </h2>
            <p className="text-[11px] text-slate-400">
              Stored strictly in browser local storage. Typed inputs are logged as <code className="text-cyan-200">[typed N chars: kind]</code>.
            </p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                data-testid="freefall-export-json"
                onClick={handleExportJson}
                className="px-3 py-2 rounded-lg bg-cyan-500/15 border border-cyan-400/50 font-mono-hud text-[10px] text-cyan-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Export JSON</span>
              </button>
              <button
                type="button"
                data-testid="freefall-export-jsonl"
                onClick={handleExportJsonl}
                className="px-3 py-2 rounded-lg bg-[#040812] border border-slate-700 hover:border-cyan-400/50 font-mono-hud text-[10px] text-slate-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Export JSONL</span>
              </button>
              <button
                type="button"
                data-testid="freefall-clear-btn"
                onClick={() => setShowConfirmClear(true)}
                className="px-3 py-2 rounded-lg bg-rose-500/15 border border-rose-400/50 font-mono-hud text-[10px] text-rose-200 flex items-center gap-1.5 cursor-pointer"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Clear Local</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Expandable Full Browser Operator & MCP Tool Registry (Confirm Mode) */}
      <div className="glass-panel-glow rounded-2xl border border-slate-800 overflow-hidden">
        <button
          type="button"
          onClick={() => setShowOperatorPanel((v) => !v)}
          className="w-full px-4 py-3 flex items-center justify-between text-left bg-[#040812]/70 hover:bg-slate-900/60 cursor-pointer"
        >
          <span className="font-mono-hud text-xs font-bold text-cyan-300 flex items-center gap-2">
            <Wrench className="w-3.5 h-3.5" />
            <span>{showOperatorPanel ? 'HIDE' : 'OPEN'} BROWSER OPERATOR &amp; MCP TOOL REGISTRY</span>
          </span>
          <span className="font-mono-hud text-[10px] text-slate-400">CONFIRMATION GATED</span>
        </button>
        {showOperatorPanel && (
          <div className="p-3 sm:p-4 border-t border-slate-800">
            <WebAgentControlCenter />
          </div>
        )}
      </div>

      {showConfirmClear && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="glass-panel-glow rounded-2xl border border-rose-400/50 bg-[#050B18] p-5 max-w-sm w-full space-y-3">
            <h3 className="font-mono-hud text-sm font-bold text-rose-300">Clear local Freefall data?</h3>
            <p className="text-xs text-slate-300">
              Deletes local Freefall timeline entries, six-clock timing traces, and per-site scoped notes from this browser.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setShowConfirmClear(false)}
                className="px-3 py-1.5 rounded-lg border border-slate-600 text-xs text-slate-200 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleClearLocalData}
                className="px-3 py-1.5 rounded-lg bg-rose-500 text-white text-xs font-bold cursor-pointer"
              >
                Clear
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
