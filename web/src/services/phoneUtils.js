export const COUNTRY_DIAL_CODES = [
  { iso: 'IN', name: 'India', dial: '+91', flag: 'IN' },
  { iso: 'US', name: 'United States', dial: '+1', flag: 'US' },
  { iso: 'GB', name: 'United Kingdom', dial: '+44', flag: 'GB' },
  { iso: 'AE', name: 'United Arab Emirates', dial: '+971', flag: 'AE' },
  { iso: 'SG', name: 'Singapore', dial: '+65', flag: 'SG' },
  { iso: 'AU', name: 'Australia', dial: '+61', flag: 'AU' },
  { iso: 'CA', name: 'Canada', dial: '+1', flag: 'CA' },
  { iso: 'DE', name: 'Germany', dial: '+49', flag: 'DE' },
  { iso: 'FR', name: 'France', dial: '+33', flag: 'FR' },
  { iso: 'JP', name: 'Japan', dial: '+81', flag: 'JP' },
  { iso: 'SA', name: 'Saudi Arabia', dial: '+966', flag: 'SA' },
  { iso: 'BR', name: 'Brazil', dial: '+55', flag: 'BR' },
];

export const PRESENCE_STALE_THRESHOLD_MS = 65_000;
export const TYPING_STALE_THRESHOLD_MS = 8_000;

export function normalizePhoneToE164(rawInput, defaultDialCode = '+91') {
  const cleaned = String(rawInput || '').trim();
  if (!cleaned) return '';
  if (cleaned.startsWith('+')) {
    const digits = cleaned.slice(1).replace(/\D/g, '');
    return digits ? `+${digits}` : '';
  }
  const dialDigits = String(defaultDialCode || '+91').replace(/\D/g, '');
  let localDigits = cleaned.replace(/\D/g, '');
  if (!localDigits) return '';
  if (localDigits.startsWith('00')) {
    return `+${localDigits.slice(2)}`;
  }
  if (localDigits.startsWith('0') && localDigits.length >= 10) {
    localDigits = localDigits.replace(/^0+/, '');
  }
  return `+${dialDigits}${localDigits}`;
}

export function isValidE164PhoneNumber(e164) {
  return /^\+[1-9]\d{6,14}$/.test(String(e164 || '').trim());
}

export function maskPhoneNumber(e164) {
  const clean = String(e164 || '').trim();
  if (clean.length <= 4) return clean;
  return `${clean.slice(0, 3)}••••${clean.slice(-4)}`;
}

export function maskEmailAddress(email) {
  const clean = String(email || '').trim().toLowerCase();
  const atIdx = clean.indexOf('@');
  if (atIdx <= 0) return '';
  const local = clean.slice(0, atIdx);
  const domain = clean.slice(atIdx + 1);
  if (!domain) return '';
  const visible = local.length <= 2 ? local[0] : local.slice(0, 2);
  return `${visible}***@${domain}`;
}

export function formatFileSize(bytes) {
  const n = Number(bytes || 0);
  if (!Number.isFinite(n) || n <= 0) return '0 KB';
  if (n >= 1024 * 1024) return `${(n / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(n / 1024))} KB`;
}

export function formatCallDuration(seconds) {
  const total = Math.max(0, Math.floor(Number(seconds || 0)));
  const mins = String(Math.floor(total / 60)).padStart(2, '0');
  const secs = String(total % 60).padStart(2, '0');
  return `${mins}:${secs}`;
}

export function buildDirectConversationId(uidA, uidB) {
  const cleanA = String(uidA || '').trim().replace(/[^a-zA-Z0-9_-]/g, '');
  const cleanB = String(uidB || '').trim().replace(/[^a-zA-Z0-9_-]/g, '');
  if (!cleanA || !cleanB || cleanA === cleanB) {
    throw new Error('Two distinct authenticated UIDs are required for a direct conversation.');
  }
  const [first, second] = [cleanA, cleanB].sort();
  return `dm_${first}_${second}`;
}

export function isProfileEffectivelyOnline(profile, nowMs = Date.now()) {
  if (!profile) return false;
  if (profile.showOnlineStatus === false) return false;
  if (!profile.online) return false;
  const hb = Number(profile.lastHeartbeatAtMillis || 0);
  if (!Number.isFinite(hb) || hb <= 0) return false;
  return nowMs - hb <= PRESENCE_STALE_THRESHOLD_MS;
}

export function formatLastSeenLabel(profile, nowMs = Date.now()) {
  if (!profile || profile.showOnlineStatus === false) return 'Last seen private';
  if (isProfileEffectivelyOnline(profile, nowMs)) return 'Online';
  const ts = Number(profile.lastSeenAtMillis || profile.lastHeartbeatAtMillis || 0);
  if (!ts) return 'Offline';
  const diffSec = Math.max(0, Math.floor((nowMs - ts) / 1000));
  if (diffSec < 60) return 'Last seen just now';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `Last seen ${diffMin}m ago`;
  const diffHours = Math.floor(diffMin / 60);
  if (diffHours < 24) return `Last seen ${diffHours}h ago`;
  return `Last seen ${new Date(ts).toLocaleDateString()}`;
}

export async function sha256Hex(input) {
  const text = String(input || '').trim();
  if (typeof globalThis !== 'undefined' && globalThis.crypto?.subtle) {
    const encoded = new TextEncoder().encode(text);
    const digest = await globalThis.crypto.subtle.digest('SHA-256', encoded);
    return Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
  }
  const { createHash } = await import('node:crypto');
  return createHash('sha256').update(text, 'utf8').digest('hex');
}

export function parseMessagingVoiceIntent(rawText) {
  const raw = String(rawText || '').trim();
  if (!raw) return null;
  const normalized = raw
    .toLowerCase()
    .replace(/[^\w\s+'-]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();

  if (
    /\b(?:open|show|go to)\s+(?:my\s+)?(?:am\s+ai\s+)?messages\b/i.test(normalized) ||
    normalized === 'messages'
  ) {
    return { type: 'OPEN_MESSAGES' };
  }

  if (
    /\b(?:read|check|summarize)\s+(?:my\s+)?unread\s+messages\b/i.test(normalized) ||
    /\bany\s+unread\s+messages\b/i.test(normalized)
  ) {
    return { type: 'READ_UNREAD_MESSAGES' };
  }

  const startChatMatch = raw.match(
    /^(?:please\s+)?(?:start\s+(?:a\s+)?chat|chat|message)\s+with\s+(?:this\s+(?:phone\s+)?number\s+)?(\+?[\d\s()-]{7,20})$/i
  );
  if (startChatMatch?.[1]) {
    return { type: 'START_CHAT_WITH_PHONE', rawPhone: startChatMatch[1].trim() };
  }

  const sendMsgMatch = raw.match(
    /^(?:please\s+)?send\s+(?:a\s+)?message\s+to\s+([^:]+?)(?:\s+(?:saying|that|:)\s+|\s*,\s*)(.+)$/i
  );
  if (sendMsgMatch?.[1] && sendMsgMatch?.[2]) {
    return {
      type: 'SEND_MESSAGE_TO_USER',
      recipientQuery: sendMsgMatch[1].trim(),
      messageText: sendMsgMatch[2].trim(),
    };
  }

  const openRecipientSendMatch = raw.match(
    /^(?:please\s+)?send\s+(?:a\s+)?message\s+to\s+(.+)$/i
  );
  if (openRecipientSendMatch?.[1] && /\b(?:am\s+ai\s+user|messages)\b/i.test(raw) === false) {
    return {
      type: 'OPEN_MESSAGES_TARGET',
      recipientQuery: openRecipientSendMatch[1].trim(),
    };
  }

  if (/\bsend\s+(?:a\s+)?message\s+to\s+(?:this\s+)?am\s+ai\s+user\b/i.test(normalized)) {
    return { type: 'OPEN_MESSAGES' };
  }

  return null;
}
