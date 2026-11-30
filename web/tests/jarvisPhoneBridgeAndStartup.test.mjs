import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {
  detectWakeWord,
  normalizeHinglishCommand,
  parseDashboardPermissionReply,
  parseJarvisDeviceCommand,
} from '../src/services/jarvisCommandRegistry.js';
import { createApp } from '../server/index.js';

function listenEphemeral(app) {
  return new Promise((resolve) => {
    const server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

function readWebFile(relPath) {
  return fs.readFileSync(path.resolve(import.meta.dirname, '..', relPath), 'utf8');
}

test('JARVIS Command Registry handles English, Hindi, Hinglish replies, wake words, and device intents', () => {
  // Dashboard permission replies
  assert.equal(parseDashboardPermissionReply('Yes'), 'YES');
  assert.equal(parseDashboardPermissionReply('Haan'), 'YES');
  assert.equal(parseDashboardPermissionReply('Dashboard kholo'), 'YES');
  assert.equal(parseDashboardPermissionReply('Open my dashboard'), 'YES');
  assert.equal(parseDashboardPermissionReply('हाँजी'), 'YES');

  assert.equal(parseDashboardPermissionReply('No'), 'NO');
  assert.equal(parseDashboardPermissionReply('Nahi'), 'NO');
  assert.equal(parseDashboardPermissionReply('Abhi nahi'), 'NO');
  assert.equal(parseDashboardPermissionReply('नहीं अभी नहीं'), 'NO');

  // Unrelated / ambiguous text should NEVER auto-decide YES or NO
  assert.equal(parseDashboardPermissionReply(''), null);
  assert.equal(parseDashboardPermissionReply('what is the weather today'), null);

  // Wake-word extraction
  const wakeOnly = detectWakeWord('Hey AM AI');
  assert.equal(wakeOnly.detected, true);
  assert.equal(wakeOnly.strippedCommand, '');

  const wakeWithCmd = detectWakeWord('Hey AM AI, open YouTube.');
  assert.equal(wakeWithCmd.detected, true);
  assert.equal(wakeWithCmd.strippedCommand, 'open youtube');

  // Hindi/Hinglish normalization
  assert.equal(normalizeHinglishCommand('Instagram kholo'), 'instagram kholo');
  assert.equal(normalizeHinglishCommand('इंस्टाग्राम खोलो'), 'इंस्टाग्राम open');
  const igHi = parseJarvisDeviceCommand('इंस्टाग्राम खोलो', 'HINDI');
  assert.equal(igHi?.intent, 'OPEN_PHONE_APP');
  assert.equal(igHi?.entity?.appKey, 'instagram');

  // Device commands
  const yt = parseJarvisDeviceCommand('Hey AM AI, open YouTube.');
  assert.equal(yt?.intent, 'OPEN_PHONE_APP');
  assert.equal(yt?.entity?.appKey, 'youtube');

  const wa = parseJarvisDeviceCommand('Open WhatsApp on my phone.');
  assert.equal(wa?.intent, 'OPEN_PHONE_APP');
  assert.equal(wa?.entity?.appKey, 'whatsapp');
  assert.equal(wa?.explicitPhoneTarget, true);

  const ig = parseJarvisDeviceCommand('Instagram kholo');
  assert.equal(ig?.intent, 'OPEN_PHONE_APP');
  assert.equal(ig?.entity?.appKey, 'instagram');

  const jio = parseJarvisDeviceCommand('Open Jio settings');
  assert.equal(jio?.intent, 'OPEN_PHONE_APP');
  assert.equal(jio?.entity?.appKey, 'jio_settings');
  assert.equal(jio?.entity?.intentAction, 'android.settings.NETWORK_OPERATOR_SETTINGS');

  const cam = parseJarvisDeviceCommand('Open the camera');
  assert.equal(cam?.intent, 'OPEN_CAMERA');

  const back = parseJarvisDeviceCommand('Go back');
  assert.equal(back?.intent, 'GO_BACK');
  assert.equal(back?.requiresAccessibility, true);

  const home = parseJarvisDeviceCommand('Go to home screen');
  assert.equal(home?.intent, 'GO_HOME');

  const mirror = parseJarvisDeviceCommand('Show my phone screen');
  assert.equal(mirror?.intent, 'SHOW_PHONE_SCREEN');
  assert.equal(mirror?.requiresMediaProjection, true);

  const dash = parseJarvisDeviceCommand('Open my AM AI dashboard');
  assert.equal(dash?.intent, 'OPEN_DASHBOARD');

  const stop = parseJarvisDeviceCommand('Stop listening');
  assert.equal(stop?.intent, 'STOP_LISTENING');

  // New Phone Control Commands
  const volUp = parseJarvisDeviceCommand('Volume up');
  assert.equal(volUp?.intent, 'PHONE_VOLUME_CONTROL');
  assert.equal(volUp?.actionTarget, 'up');

  const volDown = parseJarvisDeviceCommand('Volume kam karo');
  assert.equal(volDown?.intent, 'PHONE_VOLUME_CONTROL');
  assert.equal(volDown?.actionTarget, 'down');

  const volMute = parseJarvisDeviceCommand('Mute phone');
  assert.equal(volMute?.intent, 'PHONE_VOLUME_CONTROL');
  assert.equal(volMute?.actionTarget, 'mute');

  const torch = parseJarvisDeviceCommand('Turn on flashlight');
  assert.equal(torch?.intent, 'PHONE_FLASHLIGHT');
  assert.equal(torch?.actionTarget, 'on');

  const battery = parseJarvisDeviceCommand('Battery status');
  assert.equal(battery?.intent, 'PHONE_BATTERY_STATUS');

  const notif = parseJarvisDeviceCommand('Open notifications');
  assert.equal(notif?.intent, 'PHONE_OPEN_NOTIFICATIONS');
  assert.equal(notif?.requiresAccessibility, true);

  const scroll = parseJarvisDeviceCommand('Scroll down');
  assert.equal(scroll?.intent, 'PHONE_SCROLL');
  assert.equal(scroll?.actionTarget, 'down');

  const tap = parseJarvisDeviceCommand('Tap on Skip');
  assert.equal(tap?.intent, 'PHONE_TAP_ELEMENT');
  assert.equal(tap?.actionTarget, 'Skip');
  assert.equal(tap?.requiresAccessibility, true);

  const type = parseJarvisDeviceCommand('Type Welcome home');
  assert.equal(type?.intent, 'PHONE_TYPE_TEXT');
  assert.equal(type?.actionTarget, 'Welcome home');

  const call = parseJarvisDeviceCommand('Call Rahul');
  assert.equal(call?.intent, 'PHONE_CALL');
  assert.equal(call?.actionTarget, 'Rahul');
  assert.equal(call?.requiresConfirmation, true);

  const sms = parseJarvisDeviceCommand('Send SMS to Priya saying Meeting at 4pm');
  assert.equal(sms?.intent, 'PHONE_SMS');
  assert.equal(sms?.actionTarget, 'Priya');
  assert.equal(sms?.messageBody, 'Meeting at 4pm');
  assert.equal(sms?.requiresConfirmation, true);

  const flipkart = parseJarvisDeviceCommand('Open Flipkart on my phone');
  assert.equal(flipkart?.intent, 'OPEN_PHONE_APP');
  assert.equal(flipkart?.entity?.appKey, 'flipkart');

  const calc = parseJarvisDeviceCommand('Open Calculator');
  assert.equal(calc?.intent, 'OPEN_PHONE_APP');
  assert.equal(calc?.entity?.appKey, 'calculator');

  // General conversational query falls through cleanly to Gemini AI
  assert.equal(parseJarvisDeviceCommand('Explain black hole Hawking radiation in brief'), null);
});

test('OpeningScreen enforces black orange-golden reactor startup and silence-safe idle contract', () => {
  const openingSrc = readWebFile('src/components/OpeningScreen.tsx');
  const reactorSrc = readWebFile('src/components/OrangeGoldenReactor.tsx');
  const appSrc = readWebFile('src/App.tsx');

  assert.match(openingSrc, /Hello Sir, welcome back\. Shall I open your AM AI Dashboard\?/);
  assert.match(openingSrc, /YES — OPEN DASHBOARD/);
  assert.match(openingSrc, /NO — STAY HERE/);
  assert.match(openingSrc, /bg-black/);
  assert.match(openingSrc, /Silence \/ timeout: DO NOT open dashboard/);
  assert.match(openingSrc, /startup-connect-phone-btn/);
  assert.match(reactorSrc, /#FF9500|#FFB020/);
  assert.match(appSrc, /if \(!cleanRel\) \{\s*return \{ screen: 'opening', isKnownPath: true \};\s*\}/);
});

test('Phone Bridge HTTP + SSE + WebRTC signaling enforces authentication, pairing, command dispatch, frames, and disconnect', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'jarvis-phone-bridge-'));
  const app = createApp({
    memoryFile: path.join(tmpDir, 'mem.json'),
    workspaceFile: path.join(tmpDir, 'ws.json'),
    brainStateFile: path.join(tmpDir, 'brain.json'),
    openjarvisMemoryFile: path.join(tmpDir, 'oj-mem.json'),
    openjarvisLearningFile: path.join(tmpDir, 'oj-learn.json'),
  });

  const { server, baseUrl } = await listenEphemeral(app);
  try {
    // 1. Host creates authenticated pairing session
    const pairRes = await fetch(`${baseUrl}/api/phone/pair/create`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ hostLabel: 'AM AI Test Host' }),
    });
    assert.equal(pairRes.status, 200);
    const pairJson = await pairRes.json();
    assert.ok(pairJson.sessionId);
    assert.match(pairJson.pairingCode, /^\d{6}$/);
    assert.ok(pairJson.hostToken);

    // Unauthenticated access MUST be rejected (401)
    const unauthRes = await fetch(`${baseUrl}/api/phone/session/${pairJson.sessionId}`);
    assert.equal(unauthRes.status, 401);

    // 2. Android device claims pairing using pairing code
    const claimRes = await fetch(`${baseUrl}/api/phone/pair/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        pairingCode: pairJson.pairingCode,
        deviceName: 'Pixel 9 Pro',
        deviceModel: 'Pixel 9 Pro',
        androidVersion: '15',
        accessibilityEnabled: false,
      }),
    });
    assert.equal(claimRes.status, 200);
    const claimJson = await claimRes.json();
    assert.equal(claimJson.ok, true);
    assert.ok(claimJson.deviceToken);
    assert.equal(claimJson.session.connected, true);
    assert.equal(claimJson.session.deviceName, 'Pixel 9 Pro');

    // Replay pairing claim without deviceToken MUST be rejected (409)
    const hijackRes = await fetch(`${baseUrl}/api/phone/pair/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pairingCode: pairJson.pairingCode, deviceName: 'Evil Device' }),
    });
    assert.equal(hijackRes.status, 409);

    // 3. WebRTC offer signaling from device to host
    const sigRes = await fetch(`${baseUrl}/api/phone/signal/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      body: JSON.stringify({
        type: 'offer',
        payload: { sdp: 'v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n' },
      }),
    });
    assert.equal(sigRes.status, 200);
    const sigJson = await sigRes.json();
    assert.equal(sigJson.ok, true);

    // 4. Host dispatches command -> phone reports honest result
    const cmdRes = await fetch(`${baseUrl}/api/phone/command/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': pairJson.hostToken,
      },
      body: JSON.stringify({
        intent: 'OPEN_PHONE_APP',
        rawText: 'Open WhatsApp on my phone',
        entity: { appKey: 'whatsapp', displayName: 'WhatsApp' },
      }),
    });
    assert.equal(cmdRes.status, 200);
    const cmdJson = await cmdRes.json();
    assert.equal(cmdJson.ok, true);
    assert.ok(cmdJson.requestId);

    const cmdResultRes = await fetch(`${baseUrl}/api/phone/command-result/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      body: JSON.stringify({
        requestId: cmdJson.requestId,
        ok: true,
        message: 'Opening WhatsApp on Pixel 9 Pro.',
      }),
    });
    assert.equal(cmdResultRes.status, 200);

    // 5. Device pushes mirror state + live frame
    const stateRes = await fetch(`${baseUrl}/api/phone/state/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      body: JSON.stringify({ mirroringActive: true, accessibilityEnabled: true }),
    });
    assert.equal(stateRes.status, 200);

    const frameRes = await fetch(`${baseUrl}/api/phone/frame/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      body: JSON.stringify({
        frameBase64: '/9j/4AAQSkZJRg==',
        width: 720,
        height: 1560,
        mimeType: 'image/jpeg',
      }),
    });
    assert.equal(frameRes.status, 200);

    // 6. Disconnect removes session cleanly
    const discRes = await fetch(`${baseUrl}/api/phone/disconnect/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': pairJson.hostToken,
      },
    });
    assert.equal(discRes.status, 200);

    const afterDisc = await fetch(`${baseUrl}/api/phone/session/${pairJson.sessionId}`, {
      headers: { 'x-phone-bridge-token': pairJson.hostToken },
    });
    assert.equal(afterDisc.status, 404);
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('Web-only Connect Phone supports filling a custom 6-digit code and enforces host ownership', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'jarvis-phone-fill-code-'));
  const app = createApp({
    memoryFile: path.join(tmpDir, 'mem.json'),
    workspaceFile: path.join(tmpDir, 'ws.json'),
    brainStateFile: path.join(tmpDir, 'brain.json'),
    openjarvisMemoryFile: path.join(tmpDir, 'oj-mem.json'),
    openjarvisLearningFile: path.join(tmpDir, 'oj-learn.json'),
  });

  const { server, baseUrl } = await listenEphemeral(app);
  try {
    // 1. Invalid code (< 6 digits) is rejected with 400
    const badRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pairingCode: '1234', hostLabel: 'AM AI Web' }),
    });
    assert.equal(badRes.status, 400);

    // 2. Valid user-filled 6-digit code creates/binds a live session with that exact code
    const fillRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pairingCode: '482910', hostLabel: 'AM AI Web (Pixel)' }),
    });
    assert.equal(fillRes.status, 200);
    const fillJson = await fillRes.json();
    assert.equal(fillJson.ok, true);
    assert.equal(fillJson.mode, 'created_with_code');
    assert.equal(fillJson.pairingCode, '482910');
    assert.ok(fillJson.hostToken);
    assert.ok(fillJson.sessionId);

    // 3. Another browser tab connecting with the same 6-digit code seamlessly resumes/claims the session (200 OK)
    const secondTabRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pairingCode: '482910', hostLabel: 'Second Browser Tab' }),
    });
    assert.equal(secondTabRes.status, 200);
    const secondTabJson = await secondTabRes.json();
    assert.equal(secondTabJson.ok, true);
    assert.equal(secondTabJson.pairingCode, '482910');

    // 4. Phone claims the user-filled 6-digit code cleanly
    const claimRes = await fetch(`${baseUrl}/api/phone/pair/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        pairingCode: '482910',
        deviceName: 'My Android Phone',
        deviceModel: 'Galaxy S24',
        androidVersion: '15',
      }),
    });
    assert.equal(claimRes.status, 200);
    const claimJson = await claimRes.json();
    assert.equal(claimJson.ok, true);
    assert.equal(claimJson.session.pairingCode, '482910');
    assert.equal(claimJson.session.connected, true);

    // 5. Same host reconnecting with its hostToken resumes existing connected phone
    const resumeRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${fillJson.hostToken}`,
      },
      body: JSON.stringify({ pairingCode: '482910', sessionId: fillJson.sessionId }),
    });
    assert.equal(resumeRes.status, 200);
    const resumeJson = await resumeRes.json();
    assert.equal(resumeJson.ok, true);
    assert.equal(resumeJson.mode, 'connected_existing_phone');
    // 6. Reset pairing clears unclaimed/stale sessions safely
    const resetRes = await fetch(`${baseUrl}/api/phone/pair/reset`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ preserveConnected: true }),
    });
    assert.equal(resetRes.status, 200);
    const resetJson = await resetRes.json();
    assert.equal(resetJson.ok, true);
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }

  // Verify separate Web-only Connect Phone page & Fill Code UI wiring
  const typesSrc = readWebFile('src/types/jarvis.ts');
  const sidebarSrc = readWebFile('src/components/SidebarNav.tsx');
  const connectViewSrc = readWebFile('src/views/PhoneConnectView.tsx');
  const mirrorPanelSrc = readWebFile('src/components/PhoneMirrorPanel.tsx');
  const appSrc = readWebFile('src/App.tsx');

  assert.match(typesSrc, /'phone_bridge'/);
  assert.match(sidebarSrc, /data-testid="nav-connect-phone"/);
  assert.match(connectViewSrc, /fill-phone-code-form/);
  assert.match(connectViewSrc, /fill-phone-code-input/);
  assert.match(connectViewSrc, /submit-fill-code-btn/);
  assert.match(mirrorPanelSrc, /modal-fill-phone-code-input/);
  assert.match(appSrc, /activeScreen === 'phone_bridge'/);
  assert.match(appSrc, /<PhoneConnectView/);
});

