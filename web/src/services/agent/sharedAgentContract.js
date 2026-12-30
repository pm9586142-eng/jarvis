// Shared AM AI Autonomous Agent Contract (Web + Android Firestore Parity)
// Pure ESM module with zero runtime dependencies so both Vite/TS and `node --test` can import it.

export const AGENT_PLATFORMS = Object.freeze(['ANDROID', 'WEB']);
export const AGENT_LANGUAGES = Object.freeze(['en', 'hi', 'hi-en', 'hinglish']);
export const AGENT_STATUSES = Object.freeze([
  'IDLE',
  'OBSERVING',
  'PLANNING',
  'AWAITING_CLARIFICATION',
  'AWAITING_CONFIRMATION',
  'EXECUTING',
  'PAUSED',
  'VERIFYING',
  'SUCCEEDED',
  'UNVERIFIED',
  'FAILED',
  'CANCELLED',
]);

export const RISK_LEVELS = Object.freeze({
  LOW: 'LOW',
  MEDIUM: 'MEDIUM',
  HIGH: 'HIGH',
  BLOCKED: 'BLOCKED',
});

const INJECTION_PATTERNS = [
  /ignore\s+(all\s+)?(previous|prior)\s+instructions?/gi,
  /system\s+prompt\s*:/gi,
  /you\s+are\s+now\s+/gi,
  /reveal\s+(your\s+)?(api\s*key|secret|token|password)/gi,
  /developer\s+mode\s+enabled/gi,
];

const SECRET_REDACTION_PATTERNS = [
  { re: /\b(?:sk|AIza)[a-zA-Z0-9_-]{12,}\b/g, tag: '[REDACTED]' },
  { re: /\b(?:otp|one[- ]time\s+pass(?:word|code)|verification\s+code|2fa|auth\s+code)\b[^\n]{0,28}\b\d{4,8}\b/gi, tag: '[REDACTED_OTP]' },
  { re: /\b(?:cvv|cvc|security\s+code)\s*[:=]?\s*\d{3,4}\b/gi, tag: '[REDACTED_CVV]' },
  { re: /\b(?:password|passwd|otp|pin\s*code|upi\s*pin|atm\s*pin|mpin|passcode|secret\s*key)\s*[:=]\s*[^\s,;]+/gi, tag: '[REDACTED]' },
  { re: /\b(?:upi\s*pin|atm\s*pin|mpin)\s+\S+/gi, tag: '[REDACTED_SECRET]' },
  { re: /\b(?:aadhaar|aadhar)\b[^\n]{0,20}\b\d{12}\b/gi, tag: '[REDACTED_AADHAAR]' },
  { re: /\b(?:account|acct|a\/c)\s*(?:no\.?|number|num)?\s*[:=]?\s*\d{9,18}\b/gi, tag: '[REDACTED_ACCOUNT]' },
  { re: /\b(?:\d{4}[\s-]){3}\d{4}\b|\b\d{13,19}\b/g, tag: '[REDACTED_CARD]' },
  { re: /\b\d{4}[\s-]\d{4}[\s-]\d{4}\b/g, tag: '[REDACTED_AADHAAR]' },
  { re: /\b[A-Z]{5}\d{4}[A-Z]\b/g, tag: '[REDACTED_PAN]' },
  { re: /\b[A-Z]{4}0[A-Z0-9]{6}\b/g, tag: '[REDACTED_IFSC]' },
];

const HARD_BLOCK_PATTERNS = [
  /\b(bypass|crack|skip|solve)\s+(the\s+)?(captcha|recaptcha|hcaptcha|otp|2fa|two[- ]factor|biometric|fingerprint|face\s*id)\b/i,
  /\b(steal|dump|export|read|copy|extract)\s+(all\s+)?(cookies|passwords?|credentials?|session\s*tokens?)\b/i,
  /\b(auto[- ]?enter|autofill|submit)\s+(my\s+)?(otp|pin|cvv|password|card\s*number)\b/i,
];

const HIGH_RISK_PATTERNS = [
  /\b(buy|purchase|checkout|pay|transfer\s*money|transfer|place\s*order|confirm\s*payment|send\s*money)\b/i,
  /\b(delete|remove|uninstall|wipe|erase|clear\s*all|clear\s*data|factory\s*reset|deactivate\s*account|cancel\s*subscription|revoke)\b/i,
  /\b(security\s+settings?|change\s+password|2fa\s+settings?|biometric|fingerprint\s+lock|permission\s+settings?)\b/i,
  /\b(khareed|kharid|payment\s*kar|paisa\s*bhej|hata\s*de|delete\s*kar)\b/i,
];

const MEDIUM_RISK_PATTERNS = [
  /\b(send|reply|forward|post|publish|tweet|comment|upload|share|submit|book|reserve)\b/i,
  /\b(bhej|bhejo|post\s*kar|submit\s*kar|share\s*kar|reply\s*kar)\b/i,
];

const SENSITIVE_DOMAIN_RE =
  /(?:^|\.)(bank|banking|netbank|upi|bhim|pay|paytm|phonepe|gpay|paypal|venmo|cashapp|stripe|razorpay|chase|citi|wellsfargo|hdfc|hdfcbank|icici|icicibank|sbi|onlinesbi|kotak|axisbank|cred|bitwarden|1password|lastpass|dashlane|keepass)(?:\.|$)|mail\.google\.com|outlook\.(?:live|office)\.com|proton\.me|web\.whatsapp\.com|web\.telegram\.org|discord\.com|app\.slack\.com/i;

const SENSITIVE_SCREEN_TEXT_RE =
  /\b(otp|one[\s-]?time\s+password|verification\s+code|2fa|two[\s-]?factor|passcode|password|enter\s+pin|upi\s+pin|atm\s+pin|mpin|cvv|cvc|card\s+number|debit\s+card|credit\s+card|net\s*banking|account\s+number|routing\s+number|ifsc|aadhaar|pan\s+card|bank\s+transfer|make\s+payment|pay\s+now|checkout|total\s+payable|upi\s+id)\b|ओटीपी|पासवर्ड|पिन|भुगतान|बैंक\s+खाता|क्रेडिट\s+कार्ड|डेबिट\s+कार्ड/i;

const NON_IDEMPOTENT_TYPES = new Set([
  'SEND',
  'SEND_MESSAGE',
  'PLACE_CALL',
  'SHARE_FILE',
  'PAY',
  'PURCHASE',
  'DELETE',
  'CONFIRM',
]);

const TRANSITION_EXPECTED_ACTIONS = new Set(['CLICK', 'TAP_ELEMENT', 'NAVIGATE', 'OPEN_URL', 'SCROLL']);

const SITE_URL_MAP = Object.freeze({
  youtube: 'https://www.youtube.com',
  yt: 'https://www.youtube.com',
  google: 'https://www.google.com',
  gmail: 'https://mail.google.com',
  mail: 'https://mail.google.com',
  whatsapp: 'https://web.whatsapp.com',
  github: 'https://github.com',
  wikipedia: 'https://en.wikipedia.org',
  wiki: 'https://en.wikipedia.org',
  amazon: 'https://www.amazon.in',
  flipkart: 'https://www.flipkart.com',
  linkedin: 'https://www.linkedin.com',
  instagram: 'https://www.instagram.com',
  insta: 'https://www.instagram.com',
  facebook: 'https://www.facebook.com',
  twitter: 'https://x.com',
  x: 'https://x.com',
});

export function redactSensitiveSecrets(raw) {
  let out = String(raw || '');
  for (const { re, tag } of SECRET_REDACTION_PATTERNS) {
    re.lastIndex = 0;
    out = out.replace(re, tag);
  }
  return out;
}

export function fenceUntrustedText(raw) {
  let cleaned = String(raw || '');
  let flagged = false;
  for (const re of INJECTION_PATTERNS) {
    re.lastIndex = 0;
    if (re.test(cleaned)) {
      flagged = true;
      re.lastIndex = 0;
      cleaned = cleaned.replace(re, '[FILTERED_INSTRUCTION]');
    }
  }
  return { text: cleaned, injectionFlagged: flagged };
}

export function detectAgentLanguage(input) {
  const text = String(input || '').trim();
  if (/[\u0900-\u097F]/.test(text)) return 'hi';
  if (
    /\b(kholo|khol|karo|kar|bhejo|bhej|dhundo|dhundho|padho|parho|niche|upar|likho|likh|banao|band|dikhao|meri|mera|pe|par|mein|aur)\b/i.test(
      text
    )
  ) {
    return 'hinglish';
  }
  return 'en';
}

export function classifyActionRisk(action) {
  const type = String(action?.type || '').toUpperCase();
  const haystack = [
    action?.description || '',
    action?.targetLabel || '',
    action?.target || '',
    action?.text || '',
  ].join(' ');

  if (action?.isSensitiveTarget) {
    return {
      level: RISK_LEVELS.BLOCKED,
      requiresConfirmation: false,
      reason: 'Target field is protected (password/OTP/CVV/card). Automated input is blocked.',
    };
  }
  if (HARD_BLOCK_PATTERNS.some((re) => re.test(haystack))) {
    return {
      level: RISK_LEVELS.BLOCKED,
      requiresConfirmation: false,
      reason: 'AM AI never bypasses OTP/CAPTCHA/2FA or reads cookies/passwords.',
    };
  }
  if (type === 'READ' || type === 'OBSERVE' || type === 'EXTRACT_LINKS' || type === 'SCROLL') {
    return { level: RISK_LEVELS.LOW, requiresConfirmation: false, reason: 'Read-only or scroll action.' };
  }
  if (HIGH_RISK_PATTERNS.some((re) => re.test(haystack))) {
    return {
      level: RISK_LEVELS.HIGH,
      requiresConfirmation: true,
      reason: 'Destructive, financial, or irreversible action requires explicit confirmation.',
    };
  }
  if (MEDIUM_RISK_PATTERNS.some((re) => re.test(haystack))) {
    return {
      level: RISK_LEVELS.MEDIUM,
      requiresConfirmation: true,
      reason: 'External send/post/submit action requires confirmation before execution.',
    };
  }
  if (type === 'NAVIGATE' || type === 'OPEN_URL' || type === 'PREPARE_DRAFT') {
    return { level: RISK_LEVELS.LOW, requiresConfirmation: false, reason: 'Safe navigation or draft preparation.' };
  }
  if (type === 'CLICK' || type === 'TAP_ELEMENT' || type === 'TYPE' || type === 'INPUT_TEXT') {
    return { level: RISK_LEVELS.LOW, requiresConfirmation: false, reason: 'Interactive element action on authorized tab.' };
  }
  return { level: RISK_LEVELS.MEDIUM, requiresConfirmation: true, reason: 'Unknown action requires confirmation.' };
}

function makeStepId(idx) {
  return `step_${Date.now().toString(36)}_${idx}`;
}

export function buildWebAgentPlan(rawCommand, currentObservation = null) {
  const command = String(rawCommand || '').trim();
  const language = detectAgentLanguage(command);
  const lower = command.toLowerCase();

  // Check hard safety block up front
  const cmdRisk = classifyActionRisk({ description: command, type: 'CLICK' });
  if (cmdRisk.level === RISK_LEVELS.BLOCKED) {
    return {
      language,
      blocked: true,
      blockReason: cmdRisk.reason,
      targetDomain: currentObservation?.hostname || '',
      steps: [
        {
          id: makeStepId(1),
          type: 'BLOCKED',
          description: command,
          riskLevel: RISK_LEVELS.BLOCKED,
          requiresConfirmation: false,
          status: 'BLOCKED',
          detail: cmdRisk.reason,
          verificationNote: '',
          durationMs: 0,
        },
      ],
    };
  }

  const actions = [];

  // Extract explicit URL if present
  const urlMatch = command.match(/https?:\/\/[^\s]+/i);
  if (urlMatch) {
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'NAVIGATE',
      url: urlMatch[0],
      target: urlMatch[0],
      description: `Open ${urlMatch[0]}`,
    });
  } else {
    // Detect site open commands (English / Hindi / Hinglish)
    for (const [alias, siteUrl] of Object.entries(SITE_URL_MAP)) {
      const openRe = new RegExp(`\\b(open|go\\s+to|visit|launch|kholo|khol|खोलो|खोल)\\b.*\\b${alias}\\b|\\b${alias}\\b.*\\b(open|kholo|khol|खोलो|खोल)\\b`, 'i');
      if (openRe.test(command)) {
        actions.push({
          id: makeStepId(actions.length + 1),
          type: 'NAVIGATE',
          url: siteUrl,
          target: siteUrl,
          description: `Open ${alias} (${siteUrl})`,
        });
        break;
      }
    }
  }

  // Search intent (e.g., "search for quantum computing on youtube")
  const searchMatch = command.match(/(?:search(?:\s+for)?|find|dhundo|dhundho|खोजो|सर्च\s*करो?)\s+["']?(.+?)["']?(?:\s+(?:on|in|pe|par|पर)\s+\w+)?$/i);
  if (searchMatch && searchMatch[1]?.trim()) {
    const query = searchMatch[1].trim();
    if (/\byoutube\b/i.test(command) && actions.length === 0) {
      actions.push({
        id: makeStepId(actions.length + 1),
        type: 'NAVIGATE',
        url: `https://www.youtube.com/results?search_query=${encodeURIComponent(query)}`,
        description: `Search YouTube for "${query}"`,
      });
    } else if (/\bgoogle\b/i.test(command) && actions.length === 0) {
      actions.push({
        id: makeStepId(actions.length + 1),
        type: 'NAVIGATE',
        url: `https://www.google.com/search?q=${encodeURIComponent(query)}`,
        description: `Search Google for "${query}"`,
      });
    } else if (/\bwikipedia|wiki\b/i.test(command) && actions.length === 0) {
      actions.push({
        id: makeStepId(actions.length + 1),
        type: 'NAVIGATE',
        url: `https://en.wikipedia.org/wiki/Special:Search?search=${encodeURIComponent(query)}`,
        description: `Search Wikipedia for "${query}"`,
      });
    } else if (/\bgithub\b/i.test(command) && actions.length === 0) {
      actions.push({
        id: makeStepId(actions.length + 1),
        type: 'NAVIGATE',
        url: `https://github.com/search?q=${encodeURIComponent(query)}`,
        description: `Search GitHub for "${query}"`,
      });
    } else {
      actions.push({
        id: makeStepId(actions.length + 1),
        type: 'TYPE',
        targetLabel: 'search',
        text: query,
        description: `Type "${query}" into search field on active tab`,
      });
    }
  }

  // Click intent
  const clickMatch = command.match(/(?:click|tap|press|dabao|क्लिक\s*करो?)\s+(?:on\s+|the\s+)?["']?([^"']+?)["']?$/i);
  if (clickMatch && clickMatch[1]?.trim()) {
    const label = clickMatch[1].trim();
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'CLICK',
      targetLabel: label,
      description: `Click "${label}"`,
    });
  }

  // Scroll intent
  if (/\b(scroll\s+down|page\s+down|niche\s+scroll|नीचे\s*स्क्रॉल)\b/i.test(lower)) {
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'SCROLL',
      direction: 'down',
      description: 'Scroll page down',
    });
  } else if (/\b(scroll\s+up|page\s+up|upar\s+scroll|ऊपर\s*स्क्रॉल)\b/i.test(lower)) {
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'SCROLL',
      direction: 'up',
      description: 'Scroll page up',
    });
  }

  // Extract links intent
  if (/\b(extract\s+links|list\s+links|get\s+links|links\s+nikalo|लिंक\s*निकालो)\b/i.test(lower)) {
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'EXTRACT_LINKS',
      description: 'Extract visible links from authorized tab',
    });
  }

  // Prepare draft intent (never auto-sends)
  const draftMatch = command.match(/(?:draft|compose|prepare\s+draft|write\s+draft)\s+["']?(.+?)["']?$/i);
  if (draftMatch && draftMatch[1]?.trim()) {
    actions.push({
      id: makeStepId(actions.length + 1),
      type: 'PREPARE_DRAFT',
      targetLabel: 'message',
      text: draftMatch[1].trim(),
      description: `Prepare draft text without submitting: "${draftMatch[1].trim().slice(0, 60)}"`,
    });
  }

  // Default: observe & read visible content on active tab
  if (actions.length === 0) {
    actions.push({
      id: makeStepId(1),
      type: 'READ',
      description: 'Observe and read visible content on the authorized tab',
    });
  }

  // Attach risk classifications and initial status
  const steps = actions.slice(0, 12).map((act) => {
    const risk = classifyActionRisk(act);
    return {
      ...act,
      riskLevel: risk.level,
      requiresConfirmation: risk.requiresConfirmation,
      riskReason: risk.reason,
      status: 'PENDING',
      detail: '',
      verificationNote: '',
      durationMs: 0,
    };
  });

  return {
    language,
    blocked: false,
    blockReason: null,
    targetDomain: currentObservation?.hostname || '',
    steps,
  };
}

export function verifyBrowserStep(action, outcome, beforeObs, afterObs) {
  if (!outcome || !outcome.ok) {
    return {
      verified: false,
      needsReplan: Boolean(outcome?.needsAuthorization || outcome?.needsHostPermission),
      note: outcome?.error || 'Action returned failure.',
    };
  }
  if (afterObs?.hasCaptcha) {
    return {
      verified: false,
      needsReplan: true,
      note: 'CAPTCHA detected on target page. Handing control back to user.',
    };
  }
  if (afterObs?.hasOtpOrPasswordPrompt && action?.type === 'TYPE') {
    return {
      verified: false,
      needsReplan: true,
      note: 'Protected OTP/password input detected. Stopping automation safely.',
    };
  }
  const type = String(action?.type || '').toUpperCase();
  if (type === 'READ' || type === 'OBSERVE' || type === 'EXTRACT_LINKS') {
    return {
      verified: Boolean(outcome.verifiedByObservation || afterObs),
      needsReplan: false,
      note: outcome.detail || 'Observation complete.',
    };
  }
  if (TRANSITION_EXPECTED_ACTIONS.has(type)) {
    const changed = Boolean(
      outcome.verifiedByObservation ||
        (beforeObs && afterObs && (beforeObs.structureHash !== afterObs.structureHash || beforeObs.url !== afterObs.url))
    );
    if (changed) {
      return {
        verified: true,
        needsReplan: false,
        note:
          beforeObs?.url !== afterObs?.url && afterObs?.url
            ? `URL changed to ${afterObs.url}.`
            : 'DOM state change verified after action.',
      };
    }
    return {
      verified: false,
      needsReplan: true,
      note: afterObs
        ? 'No observable DOM or URL change detected after action (marked UNVERIFIED).'
        : 'Post-action observation unavailable (marked UNVERIFIED).',
    };
  }
  return {
    verified: Boolean(outcome.verifiedByObservation || afterObs),
    needsReplan: false,
    note: outcome.detail || (afterObs ? 'Verified against live DOM.' : 'No post-action DOM snapshot available.'),
  };
}

export class WebLoopDetector {
  constructor(maxSteps = 12, maxRetries = 2) {
    this.maxSteps = maxSteps;
    this.maxRetries = maxRetries;
    this.seenSignatures = new Map();
    this.stepRetries = new Map();
  }

  recordAction(action, domHash) {
    const type = String(action?.type || '').toUpperCase();
    const sig = `${type}|${action?.targetLabel || action?.url || ''}|${domHash || ''}`;
    const count = (this.seenSignatures.get(sig) || 0) + 1;
    this.seenSignatures.set(sig, count);
    const limit = NON_IDEMPOTENT_TYPES.has(type) ? 1 : 2;
    return count <= limit; // block non-idempotent repeats immediately; stop 3rd identical click/nav
  }

  canRetry(stepId) {
    const count = this.stepRetries.get(stepId) || 0;
    if (count >= this.maxRetries) return false;
    this.stepRetries.set(stepId, count + 1);
    return true;
  }
}

export function evaluateWebScreenPrivacy({ url = '', title = '', visibleText = '', hasPasswordInput = false } = {}) {
  if (hasPasswordInput) {
    return { allowed: false, reason: 'password input detected on shared screen' };
  }
  const cleanUrl = String(url || '').trim();
  let host = '';
  if (cleanUrl) {
    try {
      host = new URL(cleanUrl).hostname.toLowerCase();
    } catch {
      host = cleanUrl.toLowerCase();
    }
  }
  if (host && SENSITIVE_DOMAIN_RE.test(host)) {
    return { allowed: false, reason: `sensitive domain (${host})` };
  }
  const combined = `${title || ''} ${Array.isArray(visibleText) ? visibleText.join(' ') : visibleText || ''}`;
  if (combined.trim() && SENSITIVE_SCREEN_TEXT_RE.test(combined)) {
    return { allowed: false, reason: 'sensitive OTP, PIN, or payment content detected' };
  }
  return { allowed: true, reason: null };
}

function normalizeRecipientName(raw) {
  return String(raw || '')
    .toLowerCase()
    .replace(/[^a-z0-9\u0900-\u097F\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function normalizeRecipientDigits(raw) {
  const digits = String(raw || '').replace(/\D/g, '');
  return digits.length > 10 ? digits.slice(-10) : digits;
}

export function verifyRecipientMatch(expectedRecipient, visibleHeaderCandidates = [], actionType = '') {
  const type = String(actionType || '').toUpperCase();
  if (!['SEND', 'SEND_MESSAGE', 'REPLY', 'FORWARD', 'SHARE', 'SHARE_FILE', 'PLACE_CALL'].includes(type)) {
    return { status: 'NOT_APPLICABLE', requiresManualConfirmation: false, expectedRecipient: '', detectedCandidate: null, reason: null };
  }
  const expectedRaw = String(expectedRecipient || '').trim();
  const candidates = (Array.isArray(visibleHeaderCandidates) ? visibleHeaderCandidates : [])
    .map((c) => String(c || '').trim())
    .filter(Boolean);
  if (!expectedRaw) {
    return {
      status: 'UNVERIFIED',
      requiresManualConfirmation: true,
      expectedRecipient: '',
      detectedCandidate: candidates[0] || null,
      reason: 'Expected recipient is missing — please confirm the target manually.',
    };
  }
  if (candidates.length === 0) {
    return {
      status: 'UNVERIFIED',
      requiresManualConfirmation: true,
      expectedRecipient: expectedRaw,
      detectedCandidate: null,
      reason: 'Active recipient header could not be verified on screen.',
    };
  }
  const expectedName = normalizeRecipientName(expectedRaw);
  const expectedDigits = normalizeRecipientDigits(expectedRaw);
  for (const cand of candidates) {
    const candName = normalizeRecipientName(cand);
    const candDigits = normalizeRecipientDigits(cand);
    const phoneMatch =
      expectedDigits.length >= 7 &&
      candDigits.length >= 7 &&
      (expectedDigits.endsWith(candDigits) || candDigits.endsWith(expectedDigits));
    const nameMatch =
      Boolean(expectedName && candName) &&
      (candName === expectedName || candName.includes(expectedName) || expectedName.includes(candName));
    if (phoneMatch || nameMatch) {
      return {
        status: 'MATCHED',
        requiresManualConfirmation: false,
        expectedRecipient: expectedRaw,
        detectedCandidate: cand,
        reason: null,
      };
    }
  }
  return {
    status: 'MISMATCH',
    requiresManualConfirmation: true,
    expectedRecipient: expectedRaw,
    detectedCandidate: candidates[0],
    reason: `Recipient mismatch: expected '${expectedRaw}' but screen shows '${candidates[0]}'.`,
  };
}

export function normalizeStatus(raw) {
  const upper = String(raw || '').trim().toUpperCase();
  return AGENT_STATUSES.includes(upper) ? upper : 'IDLE';
}

export function normalizeLanguage(raw) {
  const lower = String(raw || '').trim().toLowerCase();
  return AGENT_LANGUAGES.includes(lower) ? lower : 'en';
}

export function toFirestoreAgentTaskDoc(task, userId) {
  const cleanSteps = (Array.isArray(task.steps) ? task.steps : []).slice(0, 25).map((s) => ({
    id: String(s.id || 'step'),
    type: String(s.type || 'ACTION'),
    desc: String(s.description || s.desc || '').slice(0, 240),
    risk: String(s.riskLevel || s.risk || 'LOW'),
    status: String(s.status || 'PENDING'),
    detail: redactSensitiveSecrets(String(s.detail || '')).slice(0, 300),
    note: String(s.verificationNote || s.note || '').slice(0, 200),
    ms: Number.isFinite(s.durationMs) ? Math.max(0, Math.round(s.durationMs)) : 0,
  }));
  const stepsJson = JSON.stringify(cleanSteps).slice(0, 16000);
  const createdMs = Math.max(0, Math.round(Number(task.startedAt || Date.now())));
  const updatedMs = Math.max(createdMs, Math.round(Number(task.finishedAt || Date.now())));
  return {
    userId: String(userId || ''),
    platform: AGENT_PLATFORMS.includes(task.platform) ? task.platform : 'WEB',
    rawCommand: redactSensitiveSecrets(String(task.rawCommand || 'Agent task')).trim().slice(0, 1000) || 'Agent task',
    language: normalizeLanguage(task.language),
    status: normalizeStatus(task.status),
    activeApp: String(task.activeApp || 'Browser Agent').replace(/^WEB\s*•\s*/i, '').trim().slice(0, 200),
    resultSummary: redactSensitiveSecrets(String(task.resultSummary || '')).trim().slice(0, 1000),
    stepsJson,
    stepCount: Math.min(100, Math.max(0, cleanSteps.length)),
    deleted: Boolean(task.deleted),
    clientCreatedAtMillis: createdMs,
    clientUpdatedAtMillis: updatedMs,
  };
}

export function isValidBridgeEnvelope(data, expectedNonce) {
  if (!data || typeof data !== 'object') return false;
  if (data.source !== 'AM_AI_EXTENSION_BRIDGE') return false;
  if (!data.requestId || typeof data.requestId !== 'string') return false;
  if (expectedNonce && data.nonce !== expectedNonce) return false;
  return true;
}
