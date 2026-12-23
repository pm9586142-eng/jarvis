import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Bot,
  CheckCircle2,
  Cloud,
  CloudOff,
  Eye,
  Pause,
  Play,
  PlugZap,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  Smartphone,
  Square,
  Globe,
} from 'lucide-react';
import {
  buildWebAgentPlan,
  DomObservation,
  SharedAgentTaskRecord,
  verifyBrowserStep,
  WebAgentStep,
  WebLoopDetector,
} from '../services/agent/sharedAgentContract.js';
import {
  extensionBridgeClient,
  ExtensionBridgeStatus,
} from '../services/agent/extensionBridgeClient';
import {
  loadLocalAgentTasks,
  mergeAgentTaskLists,
  pushAgentTaskToFirestore,
  subscribeRemoteAgentTasks,
} from '../services/agent/agentTaskSync';

const SAMPLE_PROMPTS = [
  'Open Wikipedia and search for autonomous agents',
  'Read the current page and extract links',
  'Scroll down',
  'YouTube kholo',
];

export const WebAgentControlCenter: React.FC = () => {
  const [command, setCommand] = useState('');
  const [extStatus, setExtStatus] = useState<ExtensionBridgeStatus>({
    connected: false,
    version: '',
    authorizedDomains: [],
    activeDomain: '',
    activeTabUrl: '',
    agentStatus: 'DISCONNECTED',
  });
  const [observation, setObservation] = useState<DomObservation | null>(null);
  const [activeTabId, setActiveTabId] = useState<number | undefined>(undefined);
  const [taskId, setTaskId] = useState('');
  const [taskStatus, setTaskStatus] = useState<string>('IDLE');
  const [steps, setSteps] = useState<WebAgentStep[]>([]);
  const [resultSummary, setResultSummary] = useState<string | null>(null);
  const [history, setHistory] = useState<SharedAgentTaskRecord[]>(() => loadLocalAgentTasks());
  const [cloudSynced, setCloudSynced] = useState(false);
  const [pendingConfirmStep, setPendingConfirmStep] = useState<WebAgentStep | null>(null);
  const [confirmEditText, setConfirmEditText] = useState('');

  const stopRequestedRef = useRef(false);
  const pausedRef = useRef(false);
  const confirmResolverRef = useRef<((decision: { approved: boolean; editedText?: string }) => void) | null>(null);

  const refreshBridge = useCallback(async () => {
    const status = await extensionBridgeClient.getStatus();
    setExtStatus(status);
  }, []);

  useEffect(() => {
    refreshBridge();
    const unsub = subscribeRemoteAgentTasks((remote, synced) => {
      setCloudSynced(synced);
      if (remote.length > 0) {
        setHistory((prev) => mergeAgentTaskLists(prev, remote));
      }
    });
    return () => unsub();
  }, [refreshBridge]);

  const handleObserve = useCallback(async () => {
    setResultSummary(null);
    const res = await extensionBridgeClient.observeDom(activeTabId);
    if (res.ok && res.observation) {
      setObservation(res.observation);
      if (res.tabId) setActiveTabId(res.tabId);
      setResultSummary(`Observed ${res.observation.elements.length} elements on ${res.observation.hostname}.`);
    } else {
      setResultSummary(res.error || 'Could not observe active tab.');
    }
    refreshBridge();
  }, [activeTabId, refreshBridge]);

  const handleAuthorizeActiveDomain = async () => {
    if (!extStatus.activeDomain) return;
    const res = await extensionBridgeClient.authorizeDomain(extStatus.activeDomain);
    setResultSummary(res.note || res.error || (res.ok ? `Authorized ${extStatus.activeDomain}.` : 'Authorization failed.'));
    refreshBridge();
  };

  const requestUserConfirmation = (step: WebAgentStep): Promise<{ approved: boolean; editedText?: string }> => {
    setConfirmEditText(step.text || '');
    setPendingConfirmStep(step);
    setTaskStatus('AWAITING_CONFIRMATION');
    return new Promise((resolve) => {
      confirmResolverRef.current = resolve;
    });
  };

  const resolveConfirmation = (approved: boolean) => {
    const resolver = confirmResolverRef.current;
    confirmResolverRef.current = null;
    const edited = confirmEditText;
    setPendingConfirmStep(null);
    if (resolver) resolver({ approved, editedText: edited });
  };

  const runTask = useCallback(
    async (rawCmd: string) => {
      const cleanCmd = rawCmd.trim();
      if (!cleanCmd) return;

      stopRequestedRef.current = false;
      pausedRef.current = false;

      const id = `web_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
      const startedAt = Date.now();
      setTaskId(id);
      setResultSummary(null);
      setTaskStatus('PLANNING');

      const status = await extensionBridgeClient.getStatus();
      setExtStatus(status);

      const plan = buildWebAgentPlan(cleanCmd, observation);
      setSteps(plan.steps);

      if (plan.blocked) {
        const msg = plan.blockReason || 'Blocked by AM AI safety policy.';
        setTaskStatus('FAILED');
        setResultSummary(msg);
        const saved = await pushAgentTaskToFirestore({
          id,
          rawCommand: cleanCmd,
          language: plan.language,
          status: 'FAILED',
          activeApp: observation?.hostname || 'Browser Agent',
          resultSummary: msg,
          steps: plan.steps,
          startedAt,
          finishedAt: Date.now(),
        });
        setHistory((prev) => mergeAgentTaskLists([saved.record], prev));
        return;
      }

      if (!status.connected) {
        const msg =
          'Chrome Extension Bridge is disconnected. Load web/extension unpacked in chrome://extensions to execute real browser actions. Plan generated for preview only.';
        setTaskStatus('UNVERIFIED');
        setResultSummary(msg);
        const saved = await pushAgentTaskToFirestore({
          id,
          rawCommand: cleanCmd,
          language: plan.language,
          status: 'UNVERIFIED',
          activeApp: 'Browser Agent (Disconnected)',
          resultSummary: msg,
          steps: plan.steps,
          startedAt,
          finishedAt: Date.now(),
        });
        setHistory((prev) => mergeAgentTaskLists([saved.record], prev));
        return;
      }

      const loop = new WebLoopDetector(12, 2);
      const updatedSteps = [...plan.steps];
      let curTabId = activeTabId;
      let curObs = observation;
      let anyUnverified = false;
      let finalStatus: string = 'SUCCEEDED';
      let summary = '';

      for (let i = 0; i < updatedSteps.length; i++) {
        if (stopRequestedRef.current) {
          finalStatus = 'CANCELLED';
          summary = 'Task stopped by user.';
          updatedSteps[i] = { ...updatedSteps[i], status: 'SKIPPED', detail: 'Cancelled.' };
          setSteps([...updatedSteps]);
          break;
        }
        while (pausedRef.current && !stopRequestedRef.current) {
          await new Promise((r) => window.setTimeout(r, 200));
        }

        let step = updatedSteps[i];
        if (step.requiresConfirmation) {
          updatedSteps[i] = { ...step, status: 'AWAITING_USER', detail: step.riskReason || 'Confirmation required.' };
          setSteps([...updatedSteps]);
          const decision = await requestUserConfirmation(step);
          if (!decision.approved || stopRequestedRef.current) {
            updatedSteps[i] = { ...step, status: 'SKIPPED', detail: 'Denied by user.' };
            setSteps([...updatedSteps]);
            finalStatus = 'CANCELLED';
            summary = 'Action declined at confirmation gate.';
            break;
          }
          if (typeof decision.editedText === 'string' && step.text !== undefined) {
            step = { ...step, text: decision.editedText };
          }
        }

        if (!loop.recordAction(step, curObs?.structureHash)) {
          finalStatus = 'FAILED';
          summary = 'Loop breaker stopped repeated identical action on unchanged page.';
          updatedSteps[i] = { ...step, status: 'BLOCKED', detail: summary };
          setSteps([...updatedSteps]);
          break;
        }

        const t0 = Date.now();
        setTaskStatus('EXECUTING');
        updatedSteps[i] = { ...step, status: 'RUNNING' };
        setSteps([...updatedSteps]);

        const outcome = await extensionBridgeClient.executeAction(id, step, curTabId);
        if (outcome.tabId) {
          curTabId = outcome.tabId;
          setActiveTabId(outcome.tabId);
        }

        setTaskStatus('VERIFYING');
        // Brief settle pause before re-observing DOM
        await new Promise((r) => window.setTimeout(r, step.type === 'NAVIGATE' ? 1200 : 450));
        let afterObs: DomObservation | null = outcome.observation || null;
        if (!afterObs && !outcome.needsAuthorization && outcome.ok) {
          const obsRes = await extensionBridgeClient.observeDom(curTabId);
          if (obsRes.ok && obsRes.observation) {
            afterObs = obsRes.observation;
            setObservation(afterObs);
          }
        } else if (afterObs) {
          setObservation(afterObs);
        }

        const verification = verifyBrowserStep(step, outcome as unknown as Record<string, unknown>, curObs, afterObs);
        curObs = afterObs || curObs;
        const durationMs = Date.now() - t0;

        if (!outcome.ok) {
          updatedSteps[i] = {
            ...step,
            status: outcome.blocked ? 'BLOCKED' : 'FAILED',
            detail: outcome.error || 'Execution failed.',
            verificationNote: verification.note,
            durationMs,
          };
          setSteps([...updatedSteps]);
          finalStatus = 'FAILED';
          summary = outcome.error || 'Step failed.';
          break;
        }

        if (verification.verified) {
          updatedSteps[i] = {
            ...step,
            status: 'VERIFIED',
            detail: outcome.detail || 'Executed.',
            verificationNote: verification.note,
            durationMs,
          };
        } else {
          anyUnverified = true;
          updatedSteps[i] = {
            ...step,
            status: 'UNVERIFIED',
            detail: outcome.detail || 'Action dispatched.',
            verificationNote: verification.note,
            durationMs,
          };
          if (afterObs?.hasCaptcha || afterObs?.hasOtpOrPasswordPrompt) {
            finalStatus = 'UNVERIFIED';
            summary = verification.note;
            setSteps([...updatedSteps]);
            break;
          }
        }
        setSteps([...updatedSteps]);
      }

      if (finalStatus === 'SUCCEEDED' && anyUnverified) {
        finalStatus = 'UNVERIFIED';
        summary = 'Completed with unverified step(s). Check target tab before trusting the result.';
      } else if (!summary && finalStatus === 'SUCCEEDED') {
        summary = `Completed and verified ${updatedSteps.length} step(s).`;
      }

      setTaskStatus(finalStatus);
      setResultSummary(summary);
      const saved = await pushAgentTaskToFirestore({
        id,
        rawCommand: cleanCmd,
        language: plan.language,
        status: finalStatus,
        activeApp: curObs?.hostname || status.activeDomain || 'Browser Agent',
        resultSummary: summary,
        steps: updatedSteps,
        startedAt,
        finishedAt: Date.now(),
      });
      setCloudSynced(saved.synced || cloudSynced);
      setHistory((prev) => mergeAgentTaskLists([saved.record], prev));
    },
    [activeTabId, cloudSynced, observation]
  );

  const handleEmergencyStop = async () => {
    stopRequestedRef.current = true;
    pausedRef.current = false;
    resolveConfirmation(false);
    await extensionBridgeClient.emergencyStop();
    setTaskStatus('CANCELLED');
    setResultSummary('Emergency stop triggered.');
  };

  const isRunning = ['OBSERVING', 'PLANNING', 'EXECUTING', 'VERIFYING', 'AWAITING_CONFIRMATION'].includes(taskStatus);

  return (
    <div className="glass-panel-glow rounded-2xl p-5 space-y-4 border border-cyan-400/35">
      {/* Header & Status Pills */}
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <div className="flex items-center gap-2 flex-wrap">
            <Bot className="w-4 h-4 text-cyan-300" />
            <h2 className="font-mono-hud text-xs font-bold text-cyan-300 tracking-wider">
              AUTONOMOUS BROWSER AGENT CONTROL CENTER
            </h2>
            <span
              className={`font-mono-hud text-[10px] px-2 py-0.5 rounded border ${
                extStatus.connected
                  ? 'bg-emerald-500/15 border-emerald-400/50 text-emerald-300'
                  : 'bg-amber-500/15 border-amber-400/50 text-amber-300'
              }`}
            >
              <PlugZap className="w-3 h-3 inline mr-1" />
              {extStatus.connected ? `EXT v${extStatus.version} CONNECTED` : 'EXT DISCONNECTED'}
            </span>
            <span
              className={`font-mono-hud text-[10px] px-2 py-0.5 rounded border ${
                cloudSynced
                  ? 'bg-sky-500/15 border-sky-400/50 text-sky-200'
                  : 'bg-slate-800 border-slate-700 text-slate-400'
              }`}
            >
              {cloudSynced ? <Cloud className="w-3 h-3 inline mr-1" /> : <CloudOff className="w-3 h-3 inline mr-1" />}
              {cloudSynced ? 'CLOUD SYNCED' : 'LOCAL ONLY'}
            </span>
          </div>
          <p className="text-[11px] text-slate-400">
            Executes real DOM actions on user-authorized tabs via the unpacked MV3 extension in{' '}
            <code className="text-cyan-200">web/extension</code>. Never reads cookies or passwords, never bypasses OTP/CAPTCHA.
          </p>
        </div>

        <div className="flex items-center gap-2 flex-wrap">
          <button
            type="button"
            onClick={refreshBridge}
            className="px-2.5 py-1.5 rounded-lg bg-[#040812] border border-slate-700 hover:border-cyan-400/60 font-mono-hud text-[10px] text-slate-200 flex items-center gap-1 cursor-pointer"
          >
            <RefreshCw className="w-3 h-3" />
            <span>Check Bridge</span>
          </button>
          {extStatus.connected && extStatus.activeDomain && !extStatus.authorizedDomains.includes(extStatus.activeDomain) && (
            <button
              type="button"
              onClick={handleAuthorizeActiveDomain}
              className="px-2.5 py-1.5 rounded-lg bg-amber-400/20 border border-amber-400/60 font-mono-hud text-[10px] text-amber-200 cursor-pointer"
            >
              Authorize {extStatus.activeDomain}
            </button>
          )}
          <button
            type="button"
            onClick={handleObserve}
            className="px-2.5 py-1.5 rounded-lg bg-cyan-500/15 border border-cyan-400/50 font-mono-hud text-[10px] text-cyan-200 flex items-center gap-1 cursor-pointer"
          >
            <Eye className="w-3 h-3" />
            <span>Observe Tab</span>
          </button>
        </div>
      </div>

      {/* Command Input */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          runTask(command);
        }}
        className="space-y-2.5"
      >
        <div className="flex flex-col sm:flex-row gap-2">
          <input
            type="text"
            value={command}
            onChange={(e) => setCommand(e.target.value)}
            placeholder="Command the Browser Agent in English, Hindi, or Hinglish..."
            className="flex-1 bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl px-3.5 py-2.5 text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
          />
          <button
            type="submit"
            disabled={!command.trim() || isRunning}
            className="px-4 py-2.5 rounded-xl bg-cyan-400 hover:bg-cyan-300 disabled:opacity-40 text-[#02040A] font-display text-xs font-bold flex items-center justify-center gap-1.5 cursor-pointer"
          >
            <Play className="w-3.5 h-3.5" />
            <span>RUN AGENT</span>
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {SAMPLE_PROMPTS.map((sample) => (
            <button
              key={sample}
              type="button"
              onClick={() => setCommand(sample)}
              className="px-2.5 py-1 rounded-full bg-[#040812] border border-slate-800 hover:border-cyan-400/50 text-[10px] text-slate-300 cursor-pointer"
            >
              {sample}
            </button>
          ))}
        </div>
      </form>

      {/* Live Controls & Status */}
      <div className="flex flex-wrap items-center gap-2">
        <span
          className={`font-mono-hud text-[10px] px-2.5 py-1 rounded-lg border font-bold ${
            taskStatus === 'SUCCEEDED'
              ? 'bg-emerald-500/15 border-emerald-400/50 text-emerald-300'
              : taskStatus === 'UNVERIFIED' || taskStatus === 'AWAITING_CONFIRMATION'
                ? 'bg-amber-500/15 border-amber-400/50 text-amber-300'
                : taskStatus === 'FAILED' || taskStatus === 'CANCELLED'
                  ? 'bg-rose-500/15 border-rose-400/50 text-rose-300'
                  : 'bg-cyan-500/15 border-cyan-400/40 text-cyan-200'
          }`}
        >
          STATUS: {taskStatus}
        </span>

        {isRunning && (
          <button
            type="button"
            onClick={() => {
              pausedRef.current = !pausedRef.current;
              setTaskStatus(pausedRef.current ? 'PAUSED' : 'EXECUTING');
            }}
            className="px-3 py-1 rounded-lg bg-slate-800 border border-slate-600 font-mono-hud text-[10px] text-slate-100 flex items-center gap-1 cursor-pointer"
          >
            {pausedRef.current ? <Play className="w-3 h-3" /> : <Pause className="w-3 h-3" />}
            <span>{pausedRef.current ? 'Resume' : 'Pause'}</span>
          </button>
        )}

        {(isRunning || taskStatus === 'PAUSED') && (
          <button
            type="button"
            onClick={handleEmergencyStop}
            className="px-3 py-1 rounded-lg bg-rose-500/20 border border-rose-400/60 font-mono-hud text-[10px] text-rose-200 flex items-center gap-1 cursor-pointer"
          >
            <Square className="w-3 h-3" />
            <span>Emergency Stop</span>
          </button>
        )}

        {!isRunning && command.trim() && ['FAILED', 'UNVERIFIED', 'CANCELLED'].includes(taskStatus) && (
          <button
            type="button"
            onClick={() => runTask(command)}
            className="px-3 py-1 rounded-lg bg-[#040812] border border-cyan-400/50 font-mono-hud text-[10px] text-cyan-200 flex items-center gap-1 cursor-pointer"
          >
            <RotateCcw className="w-3 h-3" />
            <span>Retry</span>
          </button>
        )}

        {resultSummary && <span className="text-[11px] text-slate-300 flex-1 min-w-[200px]">{resultSummary}</span>}
      </div>

      {/* Confirmation Gate */}
      {pendingConfirmStep && (
        <div className="p-4 rounded-xl bg-amber-500/10 border border-amber-400/60 space-y-2.5">
          <div className="flex items-center gap-2 text-amber-300">
            <ShieldAlert className="w-4 h-4 shrink-0" />
            <span className="font-mono-hud text-xs font-bold">
              CONFIRMATION REQUIRED ({pendingConfirmStep.riskLevel})
            </span>
          </div>
          <p className="text-xs text-slate-200">{pendingConfirmStep.description}</p>
          {pendingConfirmStep.text !== undefined && (
            <textarea
              rows={2}
              value={confirmEditText}
              onChange={(e) => setConfirmEditText(e.target.value)}
              className="w-full bg-[#040812] border border-amber-400/40 rounded-lg px-3 py-2 text-xs text-slate-100"
            />
          )}
          <div className="flex gap-2 justify-end">
            <button
              type="button"
              onClick={() => resolveConfirmation(false)}
              className="px-3 py-1.5 rounded-lg border border-slate-600 font-mono-hud text-xs text-slate-200 cursor-pointer"
            >
              Reject
            </button>
            <button
              type="button"
              onClick={() => resolveConfirmation(true)}
              className="px-3 py-1.5 rounded-lg bg-emerald-400 hover:bg-emerald-300 font-display text-xs font-bold text-[#02040A] cursor-pointer"
            >
              Approve & Run
            </button>
          </div>
        </div>
      )}

      {/* Steps Timeline & Live Observation */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
        <div className="p-3.5 rounded-xl bg-[#040812] border border-slate-800 space-y-2">
          <h3 className="font-mono-hud text-[11px] font-bold text-cyan-300">
            EXECUTION TIMELINE ({steps.length})
          </h3>
          {steps.length === 0 ? (
            <p className="text-[11px] text-slate-500">Submit a task above to plan and execute steps.</p>
          ) : (
            <div className="space-y-1.5 max-h-56 overflow-y-auto">
              {steps.map((s, idx) => (
                <div key={s.id} className="p-2.5 rounded-lg bg-slate-900/70 border border-slate-800 space-y-0.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold text-slate-100 truncate">
                      {idx + 1}. {s.description}
                    </span>
                    <span
                      className={`font-mono-hud text-[9px] px-1.5 py-0.5 rounded shrink-0 ${
                        s.status === 'VERIFIED'
                          ? 'bg-emerald-500/20 text-emerald-300'
                          : s.status === 'UNVERIFIED' || s.status === 'AWAITING_USER'
                            ? 'bg-amber-500/20 text-amber-300'
                            : s.status === 'FAILED' || s.status === 'BLOCKED'
                              ? 'bg-rose-500/20 text-rose-300'
                              : 'bg-cyan-500/15 text-cyan-200'
                      }`}
                    >
                      {s.status}
                    </span>
                  </div>
                  {(s.detail || s.verificationNote) && (
                    <p className="text-[10px] text-slate-400">
                      {s.detail} {s.verificationNote ? `• Check: ${s.verificationNote}` : ''}
                    </p>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="p-3.5 rounded-xl bg-[#040812] border border-slate-800 space-y-2">
          <div className="flex items-center justify-between">
            <h3 className="font-mono-hud text-[11px] font-bold text-sky-300">LIVE DOM OBSERVATION</h3>
            {observation && (
              <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-sky-500/15 text-sky-200">
                {observation.siteHint.toUpperCase()}
              </span>
            )}
          </div>
          {!observation ? (
            <p className="text-[11px] text-slate-500">
              No tab observed yet. Click &quot;Observe Tab&quot; after authorizing a domain in the Chrome extension popup.
            </p>
          ) : (
            <div className="space-y-1.5 text-[11px]">
              <p className="font-mono-hud text-[10px] text-cyan-200 truncate">{observation.title || observation.hostname}</p>
              <p className="text-[10px] text-slate-500 truncate">{observation.url}</p>
              <div className="flex flex-wrap gap-1">
                <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-slate-800 text-slate-300">
                  {observation.elements.length} elements
                </span>
                {observation.hasOtpOrPasswordPrompt && (
                  <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-rose-500/20 text-rose-300 flex items-center gap-0.5">
                    <AlertTriangle className="w-2.5 h-2.5" /> PROTECTED INPUT
                  </span>
                )}
                {observation.hasCaptcha && (
                  <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-rose-500/20 text-rose-300">
                    CAPTCHA
                  </span>
                )}
                {observation.injectionFiltered && (
                  <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300">
                    INJECTION FILTERED
                  </span>
                )}
              </div>
              {observation.visibleText.length > 0 && (
                <p className="text-[10px] text-slate-400 line-clamp-3">
                  {observation.visibleText.slice(0, 6).join(' • ')}
                </p>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Cross-Platform History (WEB + ANDROID) */}
      <div className="p-3.5 rounded-xl bg-[#040812] border border-slate-800 space-y-2">
        <div className="flex items-center justify-between">
          <h3 className="font-mono-hud text-[11px] font-bold text-violet-300">
            SHARED AGENT TASK HISTORY ({history.length})
          </h3>
          <span className="font-mono-hud text-[9px] text-slate-500">ANDROID + WEB</span>
        </div>
        {history.length === 0 ? (
          <p className="text-[11px] text-slate-500">No shared agent runs yet.</p>
        ) : (
          <div className="space-y-1.5 max-h-48 overflow-y-auto">
            {history.slice(0, 10).map((item) => (
              <div
                key={item.id}
                className="p-2.5 rounded-lg bg-slate-900/60 border border-slate-800 flex items-center justify-between gap-2"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-1.5 flex-wrap">
                    <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-slate-800 text-cyan-200 flex items-center gap-1">
                      {item.platform === 'ANDROID' ? (
                        <Smartphone className="w-2.5 h-2.5" />
                      ) : (
                        <Globe className="w-2.5 h-2.5" />
                      )}
                      {item.platform}
                    </span>
                    <span
                      className={`font-mono-hud text-[9px] font-bold ${
                        item.status === 'SUCCEEDED'
                          ? 'text-emerald-300'
                          : item.status === 'UNVERIFIED'
                            ? 'text-amber-300'
                            : 'text-rose-300'
                      }`}
                    >
                      {item.status === 'SUCCEEDED' && <CheckCircle2 className="w-2.5 h-2.5 inline mr-0.5" />}
                      {item.status}
                    </span>
                    <span className="text-[11px] text-slate-100 truncate">{item.rawCommand}</span>
                  </div>
                  {item.resultSummary && (
                    <p className="text-[10px] text-slate-400 truncate mt-0.5">{item.resultSummary}</p>
                  )}
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setCommand(item.rawCommand);
                    runTask(item.rawCommand);
                  }}
                  title="Replay command on Web Agent"
                  className="px-2 py-1 rounded-md bg-cyan-500/15 border border-cyan-400/40 font-mono-hud text-[9px] text-cyan-200 cursor-pointer shrink-0"
                >
                  Replay
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
