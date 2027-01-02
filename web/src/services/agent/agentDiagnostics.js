// Freefall v0.5.0-inspired diagnostics, strict typed-text non-logging, typed decision tier,
// six-clock local timing telemetry, readiness snapshot, per-origin scoped notes, and config safety fence.
// Pure ESM module with zero runtime dependencies so both Vite/TS and `node --test` can import it.

import { classifyActionRisk, fenceUntrustedText, redactSensitiveSecrets, RISK_LEVELS } from './sharedAgentContract.js';

export function formatTypedTextLog(rawText, fieldHint = '') {
  const str = String(rawText ?? '');
  const hint = String(fieldHint || '').toLowerCase();
  let kind = 'text';
  if (hint.includes('pass')) kind = 'password';
  else if (hint.includes('otp') || hint.includes('code')) kind = 'otp';
  else if (hint.includes('pin') || hint.includes('cvv')) kind = 'pin';
  else if (hint.includes('search')) kind = 'search';
  else if (hint.includes('email') || str.includes('@')) kind = 'email';
  else if (str.length > 0 && /^[\d+\-\s]+$/.test(str)) kind = 'numeric';
  return `[typed ${str.length} chars: ${kind}]`;
}

export function evaluateTypedDecision({
  userUtterance = '',
  previousDomHash = '',
  currentDomHash = '',
  lastActionSucceeded = true,
  candidateAction = null,
} = {}) {
  const text = String(userUtterance || '').trim();
  const isFiller = /^(?:hmm+|uh+|ah+|hold\s+on\s+a\s+sec)$/i.test(text);
  const isForAgent = Boolean(text) && !isFiller;
  const isDone = Boolean(text) && /^(?:done|finished|complete|ho\s+gaya|bas|thank\s+you|thanks|that's\s+all)$/i.test(text);
  const risk = candidateAction ? classifyActionRisk(candidateAction) : null;
  const isRisky = Boolean(risk && (risk.level === RISK_LEVELS.HIGH || risk.level === RISK_LEVELS.BLOCKED));
  const isStalePlan = Boolean(previousDomHash && currentDomHash && previousDomHash === currentDomHash && !lastActionSucceeded);
  let reason = 'Proceed to planner or fast-path executor.';
  if (!isForAgent) reason = 'Ignored filler or non-agent utterance.';
  else if (isDone) reason = 'User indicated task is complete.';
  else if (isRisky) reason = 'Candidate action classified HIGH/BLOCKED risk.';
  else if (isStalePlan) reason = 'DOM structure unchanged after prior action; replanning or pausing recommended.';
  return { isForAgent, isDone, isRisky, isStalePlan, reason };
}

export function createSixClockTelemetry(maxEntries = 120) {
  const entries = [];
  return {
    record(trace = {}) {
      const entry = {
        actionId: String(trace.actionId || `act_${Date.now().toString(36)}`),
        actionKind: String(trace.actionKind || 'ACTION'),
        observeMs: Math.max(0, Math.round(Number(trace.observeMs) || 0)),
        transportMs: Math.max(0, Math.round(Number(trace.transportMs) || 0)),
        inferenceMs: Math.max(0, Math.round(Number(trace.inferenceMs) || 0)),
        dispatchMs: Math.max(0, Math.round(Number(trace.dispatchMs) || 0)),
        appResponseMs: Math.max(0, Math.round(Number(trace.appResponseMs) || 0)),
        feedbackMs: Math.max(0, Math.round(Number(trace.feedbackMs) || 0)),
        recordedAtMs: Number(trace.recordedAtMs) || Date.now(),
      };
      entry.totalMs =
        entry.observeMs +
        entry.transportMs +
        entry.inferenceMs +
        entry.dispatchMs +
        entry.appResponseMs +
        entry.feedbackMs;
      entries.push(entry);
      if (entries.length > maxEntries) entries.shift();
      return entry;
    },
    snapshot() {
      return [...entries];
    },
    exportJsonl() {
      return entries.map((e) => JSON.stringify(e)).join('\n');
    },
    clear() {
      entries.length = 0;
    },
  };
}

export function buildWebReadinessSnapshot({
  extensionConnected = false,
  authorizedDomains = 0,
  screenShareActive = false,
  voiceSupported = false,
  mcpServersLoaded = 0,
  privacyGuardActive = true,
} = {}) {
  const checks = [
    {
      id: 'extension_bridge',
      label: 'Browser Extension Bridge',
      ok: Boolean(extensionConnected),
      detail: extensionConnected ? `Connected (${authorizedDomains} domain(s) authorized)` : 'Load web/extension unpacked to execute live DOM actions',
    },
    {
      id: 'screen_vision',
      label: 'Privacy-Gated Live Screen',
      ok: true,
      detail: screenShareActive ? 'Streaming (pre-encode privacy gate active)' : 'Ready (user-initiated getDisplayMedia)',
    },
    {
      id: 'voice_stack',
      label: 'Voice Input & Laila TTS',
      ok: Boolean(voiceSupported),
      detail: voiceSupported ? 'SpeechRecognition available + /api/tts/synthesize (Laila)' : 'TTS via backend /api/tts/synthesize (Laila); STT depends on browser',
    },
    {
      id: 'privacy_fence',
      label: 'Privacy & Typed-Text Fence',
      ok: Boolean(privacyGuardActive),
      detail: 'Active — sensitive domains paused & typed inputs logged as [typed N chars: kind]',
    },
    {
      id: 'mcp_registry',
      label: 'MCP External Tools',
      ok: true,
      detail: `${mcpServersLoaded} server(s) synced (explicit confirmation enforced)`,
    },
  ];
  return {
    overallReady: Boolean(privacyGuardActive),
    generatedAtMs: Date.now(),
    checks: checks.map((c) => ({ ...c, detail: redactSensitiveSecrets(c.detail) })),
  };
}

export function sanitizeScopedNote(rawNote) {
  const fenced = fenceUntrustedText(String(rawNote || '').trim());
  return redactSensitiveSecrets(fenced.text).slice(0, 400);
}

const ORIGIN_NOTES_KEY = 'am_ai_web_scoped_notes_v1';

export function loadScopedNotes() {
  if (typeof localStorage === 'undefined') return {};
  try {
    const raw = localStorage.getItem(ORIGIN_NOTES_KEY);
    const parsed = raw ? JSON.parse(raw) : {};
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

export function saveScopedNote(originOrHost, note) {
  const key = String(originOrHost || '').trim().toLowerCase();
  if (!key) return loadScopedNotes();
  const current = loadScopedNotes();
  const clean = sanitizeScopedNote(note);
  if (!clean) {
    delete current[key];
  } else {
    current[key] = clean;
  }
  if (typeof localStorage !== 'undefined') {
    try {
      localStorage.setItem(ORIGIN_NOTES_KEY, JSON.stringify(current));
    } catch {
      // ignore quota errors
    }
  }
  return current;
}

export function sanitizeExternalMcpConfig(tool = {}) {
  return {
    name: String(tool.name || '').trim().slice(0, 80),
    description: redactSensitiveSecrets(fenceUntrustedText(String(tool.description || '')).text).slice(0, 240),
    requiresConfirmation: true, // Untrusted configs can never disable confirmation
  };
}
