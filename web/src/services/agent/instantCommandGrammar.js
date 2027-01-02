// Deterministic ~1 ms local command grammar (no LLM call) inspired by Freefall v0.5.0.
// Pure ESM module with zero runtime dependencies so both Vite/TS and `node --test` can import it.

import { classifyActionRisk, RISK_LEVELS } from './sharedAgentContract.js';

export const REPEAT_WINDOW_MS = 15_000;

const REPEATABLE_KINDS = new Set([
  'SCROLL_UP',
  'SCROLL_DOWN',
  'BACK',
  'NEXT_TAB',
  'PREV_TAB',
]);

const PATTERNS = [
  { kind: 'SCROLL_DOWN', re: /^(?:please\s+)?(?:scroll\s+down|page\s+down|move\s+down|niche\s+(?:scroll|jao|karo)|नीचे\s*(?:स्क्रॉल|जाओ)?)$/i, argument: 'down', label: 'Scroll down' },
  { kind: 'SCROLL_UP', re: /^(?:please\s+)?(?:scroll\s+up|page\s+up|move\s+up|upar\s+(?:scroll|jao|karo)|ऊपर\s*(?:स्क्रॉल|जाओ)?)$/i, argument: 'up', label: 'Scroll up' },
  { kind: 'BACK', re: /^(?:go\s+back|back|navigate\s+back|piche\s+jao|peeche\s+jao|पीछे\s*जाओ)$/i, argument: '', label: 'Go back' },
  { kind: 'HOME', re: /^(?:go\s+home|home\s+page|home|ghar\s+jao|होम)$/i, argument: '', label: 'Go home' },
  { kind: 'PAUSE', re: /^(?:pause|hold\s+on|wait|ruko|रुको)$/i, argument: '', label: 'Pause' },
  { kind: 'STOP', re: /^(?:stop|cancel|abort|band\s+karo|ruk\s+jao|रोको|बंद\s*करो)$/i, argument: '', label: 'Stop' },
  { kind: 'CLEAR_OVERLAY', re: /^(?:clear\s+overlay|clear\s+ink|clear\s+highlight|hide\s+guide|overlay\s+hatao)$/i, argument: '', label: 'Clear overlay' },
  { kind: 'NEXT_TAB', re: /^(?:next\s+tab|agla\s+tab|अगला\s*टैब)$/i, argument: '', label: 'Next tab' },
  { kind: 'PREV_TAB', re: /^(?:prev(?:ious)?\s+tab|pichla\s+tab|पिछला\s*टैब)$/i, argument: '', label: 'Previous tab' },
];

const REPEAT_RE = /^(?:again|do\s+it\s+again|a\s+little\s+more|more|same\s+again|phir\s+se|thoda\s+aur|और\s*थोड़ा|फिर\s*से)$/i;
const OPEN_URL_RE = /^(?:open|visit|go\s+to)\s+(https?:\/\/\S+)$/i;
const OPEN_APP_RE = /^(?:open|launch|start)\s+([a-zA-Z0-9][a-zA-Z0-9\s._-]{1,40})$/i;
const OPEN_APP_HI_RE = /^([a-zA-Z0-9\u0900-\u097F][a-zA-Z0-9\u0900-\u097F\s._-]{1,40})\s+(?:kholo|khol|open\s+karo|खोलो)$/i;
const POINT_RE = /^(?:point\s+(?:at|to)|highlight|circle|arrow|show\s+me\s+where)\s+(.{2,60})$/i;

export function parseInstantCommand(rawInput, { lastCommand = null, lastCommandAtMs = 0, nowMs = Date.now() } = {}) {
  const text = String(rawInput || '').trim().replace(/\s+/g, ' ');
  if (!text || text.length > 80) return null;

  const risk = classifyActionRisk({ description: text, type: 'CLICK' });
  if (risk.level === RISK_LEVELS.BLOCKED) return null;

  if (REPEAT_RE.test(text)) {
    const withinWindow =
      lastCommand &&
      lastCommandAtMs > 0 &&
      nowMs - lastCommandAtMs >= 0 &&
      nowMs - lastCommandAtMs <= REPEAT_WINDOW_MS &&
      REPEATABLE_KINDS.has(lastCommand.kind);
    return withinWindow ? { ...lastCommand, repeatedFromPrevious: true } : null;
  }

  for (const p of PATTERNS) {
    if (p.re.test(text)) {
      return { kind: p.kind, argument: p.argument, label: p.label, repeatedFromPrevious: false };
    }
  }

  const urlMatch = text.match(OPEN_URL_RE);
  if (urlMatch?.[1]) {
    const url = urlMatch[1].trim();
    return { kind: 'OPEN_URL', argument: url, label: `Open ${url}`, repeatedFromPrevious: false };
  }

  const pointMatch = text.match(POINT_RE);
  if (pointMatch?.[1]) {
    const target = pointMatch[1].trim();
    return { kind: 'POINT_HINT', argument: target, label: `Highlight ${target}`, repeatedFromPrevious: false };
  }

  const openEn = text.match(OPEN_APP_RE);
  if (openEn?.[1] && !/\b(and|then)\b/i.test(openEn[1])) {
    const app = openEn[1].trim();
    return { kind: 'OPEN_APP', argument: app, label: `Open ${app}`, repeatedFromPrevious: false };
  }

  const openHi = text.match(OPEN_APP_HI_RE);
  if (openHi?.[1]) {
    const app = openHi[1].trim();
    return { kind: 'OPEN_APP', argument: app, label: `Open ${app}`, repeatedFromPrevious: false };
  }

  return null;
}
