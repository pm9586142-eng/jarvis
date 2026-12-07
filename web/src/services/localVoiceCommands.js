/**
 * Deterministic local voice command parser shared by TypeScript app code and
 * pure Node `.test.mjs` unit tests.
 */

export function normalizeVoiceText(rawText) {
  return String(rawText || '')
    .toLowerCase()
    .trim()
    .replace(/[^\w\s'-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function stripWakeWordPrefixes(normalized) {
  let text = String(normalized || '').trim();
  const wakePrefixRegex =
    /^(?:(?:hey|hi|ok|okay)\s+)?(?:am\s+ai|am|jarvis|ultron)(?:\s+please)?\s+/i;
  for (let i = 0; i < 2; i++) {
    const stripped = text.replace(wakePrefixRegex, '').trim();
    if (!stripped || stripped === text) break;
    text = stripped;
  }
  return text;
}

const QUESTION_LEAD_REGEX =
  /^(?:what|why|how|when|where|who|explain|describe|define|tell me about)\b/i;

const POWER_SAVING_PHRASE_REGEX =
  /\b(?:power\s+saving(?:\s+mode)?|power\s+save(?:\s+mode)?|power\s+saver(?:\s+mode)?|battery\s+saver(?:\s+mode)?|low\s+power(?:\s+mode)?)\b/i;

const REDUCED_MOTION_PHRASE_REGEX =
  /\b(?:reduced\s+motion(?:\s+mode)?|reduce\s+motion(?:\s+mode)?|motion\s+reduction(?:\s+mode)?|minimal\s+(?:motion|animations?))\b/i;

const DISABLE_ACTION_REGEX =
  /\b(?:turn\s+off|switch\s+off|disable|deactivate|stop|exit|end|cancel|off)\b/i;

const ENABLE_ACTION_REGEX =
  /\b(?:turn\s+on|switch\s+on|enable|activate|start|on)\b/i;

const TOGGLE_ACTION_REGEX = /\b(?:toggle|flip)\b/i;

const BARE_POWER_SAVING_REGEX =
  /^(?:(?:please|can you|could you|just|switch)\s+)?(?:the\s+)?(?:power\s+saving(?:\s+mode)?|power\s+save(?:\s+mode)?|power\s+saver(?:\s+mode)?|battery\s+saver(?:\s+mode)?|low\s+power(?:\s+mode)?)(?:\s+(?:please|now))?$/i;

const BARE_REDUCED_MOTION_REGEX =
  /^(?:(?:please|can you|could you|just|switch)\s+)?(?:the\s+)?(?:reduced\s+motion(?:\s+mode)?|reduce\s+motion(?:\s+mode)?|motion\s+reduction(?:\s+mode)?|minimal\s+(?:motion|animations?))(?:\s+(?:please|now))?$/i;

const IMPERATIVE_REDUCE_MOTION_REGEX = /\breduce\s+motion(?:\s+mode)?\b/i;

function parsePowerSavingOrMotionCommand(cleaned) {
  if (!cleaned || QUESTION_LEAD_REGEX.test(cleaned)) {
    return null;
  }

  if (POWER_SAVING_PHRASE_REGEX.test(cleaned)) {
    if (DISABLE_ACTION_REGEX.test(cleaned)) {
      return 'DISABLE_POWER_SAVING';
    }
    if (ENABLE_ACTION_REGEX.test(cleaned)) {
      return 'ENABLE_POWER_SAVING';
    }
    if (TOGGLE_ACTION_REGEX.test(cleaned) || BARE_POWER_SAVING_REGEX.test(cleaned)) {
      return 'TOGGLE_POWER_SAVING';
    }
  }

  if (REDUCED_MOTION_PHRASE_REGEX.test(cleaned)) {
    if (DISABLE_ACTION_REGEX.test(cleaned)) {
      return 'DISABLE_REDUCED_MOTION';
    }
    if (ENABLE_ACTION_REGEX.test(cleaned)) {
      return 'ENABLE_REDUCED_MOTION';
    }
    if (TOGGLE_ACTION_REGEX.test(cleaned)) {
      return 'TOGGLE_REDUCED_MOTION';
    }
    if (IMPERATIVE_REDUCE_MOTION_REGEX.test(cleaned) && BARE_REDUCED_MOTION_REGEX.test(cleaned)) {
      return 'ENABLE_REDUCED_MOTION';
    }
    if (BARE_REDUCED_MOTION_REGEX.test(cleaned)) {
      return 'TOGGLE_REDUCED_MOTION';
    }
  }

  return null;
}

export function parseLocalVoiceCommand(rawText) {
  const rawNormalized = normalizeVoiceText(rawText);
  if (!rawNormalized) return null;

  const normalized = stripWakeWordPrefixes(rawNormalized);
  if (!normalized) return null;

  if (
    normalized === 'stop' ||
    normalized === 'stop listening' ||
    normalized === 'stop speaking' ||
    normalized === 'stop voice' ||
    normalized === 'exit voice' ||
    normalized === 'exit hands free' ||
    normalized === 'exit hands-free'
  ) {
    return 'STOP';
  }

  const modeCommand = parsePowerSavingOrMotionCommand(normalized);
  if (modeCommand) {
    return modeCommand;
  }

  if (
    normalized.includes('open security') ||
    normalized.includes('show security') ||
    normalized.includes('go to security')
  ) {
    return 'OPEN_SECURITY';
  }

  if (
    normalized.includes('toggle lockdown') ||
    normalized.includes('emergency lockdown') ||
    normalized === 'lockdown'
  ) {
    return 'TOGGLE_LOCKDOWN';
  }

  if (
    normalized.includes("what's my battery") ||
    normalized.includes('whats my battery') ||
    normalized.includes('what is my battery') ||
    normalized.includes('battery status') ||
    normalized.includes('battery level')
  ) {
    return 'CHECK_BATTERY';
  }

  if (
    normalized === 'new chat' ||
    normalized.includes('start a new chat') ||
    normalized.includes('start new chat') ||
    normalized.includes('create new chat')
  ) {
    return 'NEW_CHAT';
  }

  if (
    normalized.includes('open brain center') ||
    normalized.includes('open multi ai') ||
    normalized.includes('open control center') ||
    normalized.includes('show brain center')
  ) {
    return 'OPEN_BRAIN_CENTER';
  }

  if (
    normalized.includes('open media control') ||
    normalized.includes('open media player') ||
    normalized.includes('open media hud') ||
    normalized.includes('show media control')
  ) {
    return 'OPEN_MEDIA_CONTROL';
  }

  if (
    normalized.includes('check provider health') ||
    normalized.includes('check ai health') ||
    normalized.includes('system health status') ||
    normalized.includes('provider health')
  ) {
    return 'CHECK_PROVIDER_HEALTH';
  }

  if (
    normalized.includes('replay welcome') ||
    normalized.includes('play welcome') ||
    normalized.includes('welcome greeting')
  ) {
    return 'REPLAY_WELCOME';
  }

  return null;
}
