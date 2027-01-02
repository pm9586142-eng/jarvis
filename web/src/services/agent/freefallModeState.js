// Pure-ESM Freefall operating mode state & sanitized local export bundle builder.
// Defaults to GUIDE mode (visual highlights only) per user preference.

import { redactSensitiveSecrets } from './sharedAgentContract.js';

export const FREEFALL_MODES = Object.freeze(['GUIDE', 'CONFIRM', 'DRY_RUN']);

export const FREEFALL_MODE_META = Object.freeze({
  GUIDE: {
    id: 'GUIDE',
    label: 'Guide',
    shortHint: 'Visual highlights only — never clicks or types automatically.',
  },
  CONFIRM: {
    id: 'CONFIRM',
    label: 'Confirm',
    shortHint: 'Acts with approval gate before risky or external actions.',
  },
  DRY_RUN: {
    id: 'DRY_RUN',
    label: 'Dry-Run',
    shortHint: 'Previews planned steps without acting or modifying tabs.',
  },
});

const MODE_STORAGE_KEY = 'am_ai_freefall_mode_v1';

export function loadFreefallMode() {
  if (typeof localStorage === 'undefined') return 'GUIDE';
  try {
    const raw = String(localStorage.getItem(MODE_STORAGE_KEY) || '').toUpperCase();
    return FREEFALL_MODES.includes(raw) ? raw : 'GUIDE';
  } catch {
    return 'GUIDE';
  }
}

export function saveFreefallMode(mode) {
  const clean = FREEFALL_MODES.includes(String(mode || '').toUpperCase())
    ? String(mode).toUpperCase()
    : 'GUIDE';
  if (typeof localStorage !== 'undefined') {
    try {
      localStorage.setItem(MODE_STORAGE_KEY, clean);
    } catch {
      // ignore storage quota errors
    }
  }
  return clean;
}

export function shouldAutoDispatchInMode(mode) {
  return String(mode || '').toUpperCase() === 'CONFIRM';
}

export function buildFreefallExportBundle({
  mode = 'GUIDE',
  status = 'IDLE',
  readiness = null,
  scopedNotes = {},
  timeline = [],
  traces = [],
} = {}) {
  const safeNotes = {};
  for (const [host, note] of Object.entries(scopedNotes || {})) {
    safeNotes[String(host)] = redactSensitiveSecrets(String(note || '')).slice(0, 400);
  }
  const safeTimeline = (Array.isArray(timeline) ? timeline : []).slice(0, 120).map((item) => ({
    id: String(item.id || ''),
    kind: String(item.kind || 'INFO'),
    summary: redactSensitiveSecrets(String(item.summary || '')).slice(0, 260),
    mode: String(item.mode || mode),
    timestampMs: Number(item.timestampMs) || Date.now(),
  }));
  return {
    schema: 'am_ai_freefall_local_export_v1',
    platform: 'WEB',
    exportedAtMs: Date.now(),
    operatingMode: FREEFALL_MODES.includes(String(mode).toUpperCase()) ? String(mode).toUpperCase() : 'GUIDE',
    status: String(status || 'IDLE'),
    readiness: readiness || null,
    scopedNotes: safeNotes,
    timeline: safeTimeline,
    traces: Array.isArray(traces) ? traces : [],
  };
}
