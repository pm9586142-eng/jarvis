import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import {
  buildDirectConversationId,
  formatCallDuration,
  formatFileSize,
  formatLastSeenLabel,
  isProfileEffectivelyOnline,
  isValidE164PhoneNumber,
  maskEmailAddress,
  maskPhoneNumber,
  normalizePhoneToE164,
  parseMessagingVoiceIntent,
  PRESENCE_STALE_THRESHOLD_MS,
  sha256Hex,
} from '../src/services/phoneUtils.js';

test('phoneUtils: E.164 normalization and validation', () => {
  assert.equal(normalizePhoneToE164('98765 43210', '+91'), '+919876543210');
  assert.equal(normalizePhoneToE164('09876543210', '+91'), '+919876543210');
  assert.equal(normalizePhoneToE164('+1 (415) 555-2671', '+91'), '+14155552671');
  assert.equal(normalizePhoneToE164('00447700900077', '+91'), '+447700900077');

  assert.equal(isValidE164PhoneNumber('+919876543210'), true);
  assert.equal(isValidE164PhoneNumber('+14155552671'), true);
  assert.equal(isValidE164PhoneNumber('9876543210'), false);
  assert.equal(isValidE164PhoneNumber('+0123456'), false);
  assert.equal(maskPhoneNumber('+919876543210'), '+91••••3210');
});

test('phoneUtils: deterministic direct conversation IDs across Android & Web', () => {
  const idA = buildDirectConversationId('user_alpha', 'user_beta');
  const idB = buildDirectConversationId('user_beta', 'user_alpha');
  assert.equal(idA, idB);
  assert.equal(idA, 'dm_user_alpha_user_beta');
  assert.throws(() => buildDirectConversationId('same_uid', 'same_uid'));
});

test('phoneUtils: SHA-256 hex digest is deterministic for directory keys', async () => {
  const h1 = await sha256Hex('+919876543210');
  const h2 = await sha256Hex('+919876543210');
  assert.equal(h1.length, 64);
  assert.equal(h1, h2);
});

test('phoneUtils: email masking and file/call formatters work cleanly', () => {
  assert.equal(maskEmailAddress('Priya.Verma@example.com'), 'pr***@example.com');
  assert.equal(maskEmailAddress('a@b.io'), 'a***@b.io');
  assert.equal(formatFileSize(1887436), '1.8 MB');
  assert.equal(formatFileSize(2048), '2 KB');
  assert.equal(formatCallDuration(12), '00:12');
  assert.equal(formatCallDuration(185), '03:05');
});

test('phoneUtils: real-time presence staleness prevents false online status', () => {
  const now = 1_700_000_000_000;
  assert.equal(
    isProfileEffectivelyOnline(
      {
        online: true,
        showOnlineStatus: true,
        lastHeartbeatAtMillis: now - 15_000,
      },
      now
    ),
    true
  );
  assert.equal(
    isProfileEffectivelyOnline(
      {
        online: true,
        showOnlineStatus: true,
        lastHeartbeatAtMillis: now - PRESENCE_STALE_THRESHOLD_MS - 5_000,
      },
      now
    ),
    false
  );
  assert.equal(
    isProfileEffectivelyOnline(
      {
        online: true,
        showOnlineStatus: false,
        lastHeartbeatAtMillis: now - 1_000,
      },
      now
    ),
    false
  );
  assert.equal(
    formatLastSeenLabel(
      {
        online: false,
        showOnlineStatus: false,
        lastSeenAtMillis: now - 5_000,
      },
      now
    ),
    'Last seen private'
  );
});

test('phoneUtils: parseMessagingVoiceIntent recognizes all messaging commands safely', () => {
  assert.deepEqual(parseMessagingVoiceIntent('Open my messages'), { type: 'OPEN_MESSAGES' });
  assert.deepEqual(parseMessagingVoiceIntent('Read my unread messages'), {
    type: 'READ_UNREAD_MESSAGES',
  });
  assert.deepEqual(
    parseMessagingVoiceIntent('Start a chat with +91 9876543210'),
    { type: 'START_CHAT_WITH_PHONE', rawPhone: '+91 9876543210' }
  );
  assert.deepEqual(
    parseMessagingVoiceIntent('Send a message to Priya Sharma saying I am running 5 minutes late'),
    {
      type: 'SEND_MESSAGE_TO_USER',
      recipientQuery: 'Priya Sharma',
      messageText: 'I am running 5 minutes late',
    }
  );
});

test('Web ChatThreadPane configures subtle directional Framer Motion spring entry animations for sent and received bubbles', () => {
  const webRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
  const src = fs.readFileSync(path.resolve(webRoot, 'src/components/messages/ChatThreadPane.tsx'), 'utf8');

  assert.match(src, /import\s+\{\s*motion\s*\}\s+from\s+'framer-motion'/);
  assert.match(src, /seenMessageIdsRef/);
  assert.match(src, /<motion\.div/);
  assert.match(src, /type:\s*'spring'/);
  assert.match(src, /transformOrigin:\s*isMine\s*\?\s*'bottom right'\s*:\s*'bottom left'/);
  assert.match(src, /x:\s*isMine\s*\?\s*12\s*:\s*-12/);
});

test('Web CallOverlayModal and index.css define incoming WebRTC call pulse wave animations and respect reduced motion', () => {
  const webRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
  const modalSrc = fs.readFileSync(path.resolve(webRoot, 'src/components/messages/CallOverlayModal.tsx'), 'utf8');
  const cssSrc = fs.readFileSync(path.resolve(webRoot, 'src/styles/index.css'), 'utf8');

  assert.match(modalSrc, /data-testid="incoming-call-banner"/);
  assert.match(modalSrc, /data-testid="incoming-call-pulse-waves"/);
  assert.match(modalSrc, /data-testid="incoming-accept-pulse-ring"/);
  assert.match(modalSrc, /am-call-pulse-wave/);
  assert.match(modalSrc, /am-call-pulse-wave-delay-1/);
  assert.match(modalSrc, /am-call-pulse-wave-delay-2/);
  assert.match(modalSrc, /am-call-ring-glow/);

  assert.match(cssSrc, /@keyframes am-call-pulse-wave/);
  assert.match(cssSrc, /@keyframes am-call-ring-glow/);
  assert.match(cssSrc, /\.reduced-motion\s+\.am-call-pulse-wave/);
  assert.match(cssSrc, /\.power-saving\s+\.am-call-pulse-wave/);
  assert.match(cssSrc, /\[data-reduced-motion='true'\]\s+\.am-call-pulse-wave/);
  assert.match(cssSrc, /\[data-power-saving='true'\]\s+\.am-call-pulse-wave/);
});

