import test from 'node:test';
import assert from 'node:assert/strict';
import {
  classifyActionRisk,
  evaluateWebScreenPrivacy,
  redactSensitiveSecrets,
  RISK_LEVELS,
  verifyRecipientMatch,
  WebLoopDetector,
} from '../src/services/agent/sharedAgentContract.js';
import { createScreenCaptureGate } from '../src/services/agent/webScreenVision.js';
import { createWebToolRegistry } from '../src/services/agent/webToolRegistry.js';

test('redacts financial and identity PII with accurate tags', () => {
  const raw = [
    'Card 4111 2222 3333 4444 CVV 842',
    'UPI PIN 123456',
    'IFSC HDFC0001234 PAN ABCDE1234F',
    'Aadhaar 1234 5678 9012',
    'Account No: 12345678901234',
    'OTP is 654321',
    'sk-abcdefghijklmnop',
  ].join('\n');

  const out = redactSensitiveSecrets(raw);
  assert.ok(!out.includes('4111 2222 3333 4444'));
  assert.ok(!out.includes('842'));
  assert.ok(!out.includes('123456'));
  assert.ok(!out.includes('HDFC0001234'));
  assert.ok(!out.includes('ABCDE1234F'));
  assert.ok(!out.includes('1234 5678 9012'));
  assert.ok(!out.includes('12345678901234'));
  assert.ok(!out.includes('654321'));
  assert.ok(!out.includes('sk-abcdefghijklmnop'));
  assert.ok(out.includes('[REDACTED_CARD]'));
  assert.ok(out.includes('[REDACTED_CVV]'));
  assert.ok(out.includes('[REDACTED_IFSC]'));
  assert.ok(out.includes('[REDACTED_PAN]'));
  assert.ok(out.includes('[REDACTED_AADHAAR]'));
  assert.ok(out.includes('[REDACTED_ACCOUNT]'));
  assert.ok(out.includes('[REDACTED_OTP]'));
});

test('expanded HIGH risk classifications catch destructive and security actions', () => {
  for (const label of ['Factory reset device', 'Erase data', 'Security settings', 'Biometric lock', 'Transfer funds']) {
    const res = classifyActionRisk({ type: 'CLICK', description: label, targetLabel: label });
    assert.equal(res.level, RISK_LEVELS.HIGH, `Expected HIGH for '${label}'`);
    assert.equal(res.requiresConfirmation, true);
  }
});

test('WebLoopDetector blocks duplicate non-idempotent actions immediately', () => {
  const loop = new WebLoopDetector(12, 2);
  const send = { type: 'SEND_MESSAGE', targetLabel: 'Rahul' };
  assert.equal(loop.recordAction(send, 'dom1'), true);
  assert.equal(loop.recordAction(send, 'dom1'), false);

  const click = { type: 'CLICK', targetLabel: 'Next' };
  assert.equal(loop.recordAction(click, 'dom2'), true);
  assert.equal(loop.recordAction(click, 'dom2'), true);
  assert.equal(loop.recordAction(click, 'dom2'), false);
});

test('verifyRecipientMatch handles match, phone match, mismatch, unverified, and non-applicable', () => {
  assert.equal(verifyRecipientMatch('Rahul Sharma', ['Rahul Sharma'], 'SEND').status, 'MATCHED');
  assert.equal(verifyRecipientMatch('+91 98765-43210', ['9876543210'], 'PLACE_CALL').status, 'MATCHED');
  const mismatch = verifyRecipientMatch('Rahul Sharma', ['Rohit Verma'], 'SEND_MESSAGE');
  assert.equal(mismatch.status, 'MISMATCH');
  assert.equal(mismatch.requiresManualConfirmation, true);
  assert.equal(verifyRecipientMatch('Rahul', [], 'SHARE').status, 'UNVERIFIED');
  assert.equal(verifyRecipientMatch('Rahul', ['Settings'], 'NAVIGATE').status, 'NOT_APPLICABLE');
});

test('evaluateWebScreenPrivacy blocks sensitive domains, passwords, and OTP content', () => {
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://mail.google.com/mail/u/0/' }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://web.whatsapp.com' }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://netbanking.hdfcbank.com' }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://example.com', hasPasswordInput: true }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://example.com', visibleText: 'Enter your OTP now' }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://example.com', visibleText: 'ओटीपी दर्ज करें' }).allowed, false);
  assert.equal(evaluateWebScreenPrivacy({ url: 'https://en.wikipedia.org/wiki/AI', visibleText: 'Artificial intelligence' }).allowed, true);
});

test('createScreenCaptureGate blocks sensitive screens before encoding and deduplicates frames', () => {
  const gate = createScreenCaptureGate({ minIntervalMs: 500 });
  gate.start();

  const blocked = gate.canCapture({ url: 'https://web.whatsapp.com' }, 1000);
  assert.equal(blocked.allowed, false);
  assert.equal(blocked.sensitive, true);
  assert.equal(gate.getMetrics().framesSkippedSensitive, 1);

  const ok = gate.canCapture({ url: 'https://en.wikipedia.org', visibleText: 'Hello world' }, 1100);
  assert.equal(ok.allowed, true);
  assert.equal(ok.sensitive, false);

  const f1 = gate.recordEncodedFrame('data:image/jpeg;base64,AAAA1111', 1100);
  assert.equal(f1.accepted, true);
  const f1Dup = gate.recordEncodedFrame('data:image/jpeg;base64,AAAA1111', 1700);
  assert.equal(f1Dup.accepted, false);
  assert.equal(f1Dup.duplicate, true);
  assert.equal(gate.getMetrics().framesDeduplicated, 1);

  // Throttling check right after accepted frame
  const throttled = gate.canCapture({ url: 'https://en.wikipedia.org' }, 1200);
  assert.equal(throttled.allowed, false);
  assert.equal(throttled.reason, 'throttled');

  gate.pause();
  assert.equal(gate.canCapture({ url: 'https://en.wikipedia.org' }, 5000).reason, 'paused_by_user');
  gate.resume();
  assert.equal(gate.canCapture({ url: 'https://en.wikipedia.org' }, 5000).allowed, true);
  gate.stop();
  assert.equal(gate.canCapture({ url: 'https://en.wikipedia.org' }, 9000).reason, 'stopped');
});

test('createWebToolRegistry enforces validation, MCP confirmation, timeout, and secret redaction', async () => {
  const reg = createWebToolRegistry({ maxLogs: 20 });
  assert.ok(reg.listTools().length >= 9);

  const badNav = await reg.executeTool({
    toolName: 'browser.navigate',
    params: { url: 'javascript:alert(1)' },
    handler: () => ({ ok: true }),
  });
  assert.equal(badNav.ok, false);
  assert.equal(badNav.code, 'VALIDATION_FAILED');

  reg.registerMcpTools('docs', [{ name: 'delete_note', description: 'Delete note' }]);
  const mcpNeedConfirm = await reg.executeTool({
    toolName: 'mcp:docs:delete_note',
    params: {},
    confirmed: false,
    handler: () => ({ ok: true }),
  });
  assert.equal(mcpNeedConfirm.ok, false);
  assert.equal(mcpNeedConfirm.requiresConfirmation, true);

  const timedOut = await reg.executeTool({
    toolName: 'browser.read',
    params: {},
    timeoutMs: 500,
    handler: () => new Promise(() => {}),
  });
  assert.equal(timedOut.ok, false);
  assert.equal(timedOut.code, 'EXECUTION_ERROR');
  assert.ok(String(timedOut.error).includes('timed out'));

  const okWithSecret = await reg.executeTool({
    toolName: 'browser.read',
    params: {},
    handler: () => ({ ok: true, detail: 'Saw password=superSecretValue123' }),
  });
  assert.equal(okWithSecret.ok, true);
  const logs = reg.getLogs();
  assert.ok(!logs[0].summary.includes('superSecretValue123'));
  assert.ok(logs[0].summary.includes('[REDACTED]'));
});
