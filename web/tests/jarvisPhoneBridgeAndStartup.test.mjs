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
import {
  AM_AI_BLE_SERVICE_UUID,
  chunkUtf8ForBle,
  isWebBluetoothSupported,
  serializeBleCommandPayload,
  serializeBlePairingPayload,
} from '../src/services/webBluetoothProtocol.js';
import { buildMdnsResponsePacket, getLocalNetworkInfo } from '../server/localDiscovery.js';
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
  assert.equal(tap?.actionTarget, 'skip');
  assert.equal(tap?.requiresAccessibility, true);

  const type = parseJarvisDeviceCommand('Type Welcome home');
  assert.equal(type?.intent, 'PHONE_TYPE_TEXT');
  assert.equal(type?.actionTarget, 'welcome home');

  const call = parseJarvisDeviceCommand('Call Rahul');
  assert.equal(call?.intent, 'PHONE_CALL');
  assert.equal(call?.actionTarget, 'rahul');
  assert.equal(call?.requiresConfirmation, true);

  const sms = parseJarvisDeviceCommand('Send SMS to Priya saying Meeting at 4pm');
  assert.equal(sms?.intent, 'PHONE_SMS');
  assert.equal(sms?.actionTarget, 'priya');
  assert.equal(sms?.messageBody, 'meeting at 4pm');
  assert.equal(sms?.requiresConfirmation, true);

  const flipkart = parseJarvisDeviceCommand('Open Flipkart on my phone');
  assert.equal(flipkart?.intent, 'OPEN_PHONE_APP');
  assert.equal(flipkart?.entity?.appKey, 'flipkart');

  const calc = parseJarvisDeviceCommand('Open Calculator');
  assert.equal(calc?.intent, 'OPEN_PHONE_APP');
  assert.equal(calc?.entity?.appKey, 'calculator');

  // Wi-Fi & Bluetooth Phone Connectivity Commands
  const btConnect = parseJarvisDeviceCommand('Connect my phone via Bluetooth');
  assert.equal(btConnect?.intent, 'CONNECT_PHONE_BLUETOOTH');

  const wifiScan = parseJarvisDeviceCommand('Scan Wi-Fi servers');
  assert.equal(wifiScan?.intent, 'SCAN_WIFI_SERVERS');

  const btScan = parseJarvisDeviceCommand('Scan nearby Bluetooth devices');
  assert.equal(btScan?.intent, 'PHONE_BLUETOOTH_SCAN');
  assert.equal(btScan?.requiresPhoneBridge, true);

  const wifiPanel = parseJarvisDeviceCommand('Open Wi-Fi settings');
  assert.equal(wifiPanel?.intent, 'PHONE_WIFI_CONTROL');
  assert.equal(wifiPanel?.requiresPhoneBridge, true);

  const btPanel = parseJarvisDeviceCommand('Bluetooth settings kholo');
  assert.equal(btPanel?.intent, 'PHONE_BLUETOOTH_CONTROL');
  assert.equal(btPanel?.requiresPhoneBridge, true);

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
    accessToken: '',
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
    accessToken: '',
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

    // 3a. Unauthorized caller with empty hostToken MUST NOT take over an active session (409)
    const unauthorizedTabRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pairingCode: '482910', hostLabel: 'Unauthorized Tab' }),
    });
    assert.equal(unauthorizedTabRes.status, 409);

    // 3b. Authorized second browser tab (sharing hostToken) seamlessly resumes the session (200 OK)
    const secondTabRes = await fetch(`${baseUrl}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${fillJson.hostToken}`,
      },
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
  assert.match(connectViewSrc, /wifi-lan-discovery-card/);
  assert.match(connectViewSrc, /web-bluetooth-bridge-card/);
  assert.match(mirrorPanelSrc, /modal-fill-phone-code-input/);
  assert.match(appSrc, /activeScreen === 'phone_bridge'/);
  assert.match(appSrc, /<PhoneConnectView/);
});

test('Same-Wi-Fi LAN discovery, mDNS packet builder, /api/phone/network-info, and Web Bluetooth GATT protocol', async () => {
  // 1. LAN interface sanitization & 192.168 prioritization
  const info = getLocalNetworkInfo({
    port: 8787,
    protocol: 'http',
    hostname: 'Test_PC',
    networkInterfaces: {
      lo: [{ family: 'IPv4', address: '127.0.0.1', internal: true }],
      linklocal: [{ family: 'IPv4', address: '169.254.12.34', internal: false }],
      eth0: [{ family: 'IPv4', address: '10.0.0.15', internal: false }],
      wlan0: [{ family: 'IPv4', address: '192.168.1.44', internal: false }],
    },
  });
  assert.equal(info.hostname, 'Test-PC');
  assert.equal(info.serviceType, '_amai._tcp.local');
  assert.equal(info.addresses.length, 2);
  assert.equal(info.primaryUrl, 'http://192.168.1.44:8787');

  // 2. mDNS response packet header & service record payload
  const packet = buildMdnsResponsePacket({
    instanceLabel: 'AM AI Desktop',
    ipAddress: '192.168.1.44',
    port: 8787,
  });
  assert.equal(packet.readUInt16BE(2), 0x8400);
  assert.equal(packet.readUInt16BE(6), 4);
  assert.ok(packet.toString('utf8').includes('_amai'));

  // 3. Web Bluetooth GATT serializer + 20-byte ATT MTU chunking
  assert.equal(AM_AI_BLE_SERVICE_UUID, '9a7c0001-4e6f-4d28-a6b0-1c8e2b5a4e00');
  assert.equal(isWebBluetoothSupported({}), false);
  assert.equal(isWebBluetoothSupported({ bluetooth: { requestDevice: async () => ({}) } }), true);

  const pairJsonLine = serializeBlePairingPayload({
    pairingCode: '482910',
    sessionId: 'sess_123',
    baseUrl: 'http://192.168.1.44:8787',
  });
  assert.ok(pairJsonLine.endsWith('\n'));
  const parsedPair = JSON.parse(pairJsonLine.trim());
  assert.equal(parsedPair.t, 'PAIR');
  assert.equal(parsedPair.c, '482910');
  assert.equal(parsedPair.u, 'http://192.168.1.44:8787');

  const cmdLine = serializeBleCommandPayload({ intent: 'PHONE_FLASHLIGHT', rawText: 'turn on flashlight' });
  const chunks = chunkUtf8ForBle(cmdLine, 20);
  assert.ok(chunks.length >= 2);
  assert.ok(chunks.every((c) => c.byteLength <= 20));
  const reassembled = Buffer.concat(chunks.map((c) => Buffer.from(c))).toString('utf8');
  assert.equal(reassembled, cmdLine);

  // 4. HTTP GET /api/phone/network-info endpoint
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'jarvis-net-info-'));
  const app = createApp({
    accessToken: '',
    memoryFile: path.join(tmpDir, 'mem.json'),
    workspaceFile: path.join(tmpDir, 'ws.json'),
    brainStateFile: path.join(tmpDir, 'brain.json'),
    openjarvisMemoryFile: path.join(tmpDir, 'oj-mem.json'),
    openjarvisLearningFile: path.join(tmpDir, 'oj-learn.json'),
  });
  const { server, baseUrl } = await listenEphemeral(app);
  try {
    const res = await fetch(`${baseUrl}/api/phone/network-info`);
    assert.equal(res.status, 200);
    const json = await res.json();
    assert.equal(json.ok, true);
    assert.equal(json.serviceType, '_amai._tcp.local');
    assert.ok(Array.isArray(json.addresses));
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('Phone Bridge exempts high-frequency mirror frames from AI rate limit, allows session token auth with APP_ACCESS_TOKEN, and flushes queued SSE commands', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'jarvis-phone-stream-'));
  const app = createApp({
    accessToken: 'master-host-secret',
    rateLimitWindowMs: 60_000,
    rateLimitMax: 6,
    memoryFile: path.join(tmpDir, 'mem.json'),
    workspaceFile: path.join(tmpDir, 'ws.json'),
    brainStateFile: path.join(tmpDir, 'brain.json'),
    openjarvisMemoryFile: path.join(tmpDir, 'oj-mem.json'),
    openjarvisLearningFile: path.join(tmpDir, 'oj-learn.json'),
  });

  const { server, baseUrl } = await listenEphemeral(app);
  try {
    // 1. Host requires APP_ACCESS_TOKEN to create pairing
    const blockedCreate = await fetch(`${baseUrl}/api/phone/pair/create`, { method: 'POST' });
    assert.equal(blockedCreate.status, 401);

    const pairRes = await fetch(`${baseUrl}/api/phone/pair/create`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer master-host-secret',
      },
      body: JSON.stringify({ hostLabel: 'Protected Host' }),
    });
    assert.equal(pairRes.status, 200);
    const pairJson = await pairRes.json();

    // 2. Android claims session without APP_ACCESS_TOKEN (uses pairing code only)
    const claimRes = await fetch(`${baseUrl}/api/phone/pair/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        pairingCode: pairJson.pairingCode,
        deviceName: 'OnePlus 13',
      }),
    });
    assert.equal(claimRes.status, 200);
    const claimJson = await claimRes.json();
    assert.ok(claimJson.deviceToken);

    // 3. Dispatch a command BEFORE device SSE opens -> should queue and flush upon SSE connect
    const queuedCmdRes = await fetch(`${baseUrl}/api/phone/command/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-token': pairJson.hostToken,
      },
      body: JSON.stringify({ intent: 'PHONE_BATTERY_STATUS', rawText: 'Battery status' }),
    });
    assert.equal(queuedCmdRes.status, 200);
    const queuedCmdJson = await queuedCmdRes.json();
    assert.equal(queuedCmdJson.deliveredSubscribers, 0);

    // Open SSE stream for device and confirm queued command is flushed immediately
    const sseController = new AbortController();
    const sseRes = await fetch(`${baseUrl}/api/phone/events/${pairJson.sessionId}`, {
      headers: {
        Accept: 'text/event-stream',
        'x-phone-token': claimJson.deviceToken,
      },
      signal: sseController.signal,
    });
    assert.equal(sseRes.status, 200);
    const reader = sseRes.body.getReader();
    const decoder = new TextDecoder();
    let sseChunk = '';
    while (!sseChunk.includes('PHONE_BATTERY_STATUS')) {
      const { value, done } = await reader.read();
      if (done) break;
      sseChunk += decoder.decode(value, { stream: true });
    }
    assert.ok(sseChunk.includes('event: phone-command'));
    assert.ok(sseChunk.includes('PHONE_BATTERY_STATUS'));
    sseController.abort();

    // 4. Push 12 screen mirror frames back-to-back (exceeds rateLimitMax=6) without hitting 429
    for (let i = 0; i < 12; i++) {
      const frameRes = await fetch(`${baseUrl}/api/phone/frame/${pairJson.sessionId}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'x-phone-token': claimJson.deviceToken,
        },
        body: JSON.stringify({ frameBase64: 'AA==', width: 360, height: 640 }),
      });
      assert.equal(frameRes.status, 200);
    }
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('Phone Bridge source guards cover DataView slice decoding, SSE 404 stop, and ICE candidate queueing', () => {
  const bleSrc = readWebFile('src/services/webBluetoothBridge.ts');
  const clientSrc = readWebFile('src/services/phoneBridgeClient.ts');

  assert.match(bleSrc, /new Uint8Array\(dv\.buffer,\s*dv\.byteOffset,\s*dv\.byteLength\)/);
  assert.match(clientSrc, /pendingIceCandidates/);
  assert.match(clientSrc, /flushPendingIceCandidates/);
  assert.match(clientSrc, /checkRes\.status === 401 \|\| checkRes\.status === 404/);
});

test('JarvisCommandRegistry parses Phone Find Ring, Stop Ring, and Clipboard Sync commands and PhoneMirrorPanel exposes parity controls', () => {
  const ring = parseJarvisDeviceCommand('Ring my phone');
  assert.equal(ring?.intent, 'PHONE_FIND_RING');
  assert.equal(ring?.requiresPhoneBridge, true);

  const stopRing = parseJarvisDeviceCommand('Stop ringing');
  assert.equal(stopRing?.intent, 'PHONE_STOP_RING');
  assert.equal(stopRing?.requiresPhoneBridge, true);

  const setClip = parseJarvisDeviceCommand('Copy to phone clipboard: OTP 948210');
  assert.equal(setClip?.intent, 'PHONE_SET_CLIPBOARD');
  assert.equal(setClip?.actionTarget, 'otp 948210');

  const getClip = parseJarvisDeviceCommand('Get phone clipboard');
  assert.equal(getClip?.intent, 'PHONE_GET_CLIPBOARD');
  assert.equal(getClip?.requiresPhoneBridge, true);

  const mirrorPanelSrc = readWebFile('src/components/PhoneMirrorPanel.tsx');
  assert.match(mirrorPanelSrc, /modal-touch-control-toggle/);
  assert.match(mirrorPanelSrc, /modal-mirror-snapshot-btn/);
  assert.match(mirrorPanelSrc, /modal-stop-ring-btn/);
  assert.match(mirrorPanelSrc, /modal-clipboard-pull-btn/);
  assert.match(mirrorPanelSrc, /modal-clipboard-push-btn/);
  assert.match(mirrorPanelSrc, /modal-confirm-yes-btn/);
  assert.match(mirrorPanelSrc, /PHONE_TAP_AT/);
  assert.match(mirrorPanelSrc, /PHONE_SWIPE_GESTURE/);
});

test('Phone Bridge preserves command meta and clipboardText round-trip across host and device SSE streams', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'jarvis-phone-clipboard-'));
  const app = createApp({
    accessToken: '',
    memoryFile: path.join(tmpDir, 'mem.json'),
    workspaceFile: path.join(tmpDir, 'ws.json'),
    brainStateFile: path.join(tmpDir, 'brain.json'),
    openjarvisMemoryFile: path.join(tmpDir, 'oj-mem.json'),
    openjarvisLearningFile: path.join(tmpDir, 'oj-learn.json'),
  });

  const { server, baseUrl } = await listenEphemeral(app);
  try {
    const pairRes = await fetch(`${baseUrl}/api/phone/pair/create`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ hostLabel: 'Clipboard Test Host' }),
    });
    assert.equal(pairRes.status, 200);
    const pairJson = await pairRes.json();

    const claimRes = await fetch(`${baseUrl}/api/phone/pair/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        pairingCode: pairJson.pairingCode,
        deviceName: 'Pixel 9 Test',
      }),
    });
    assert.equal(claimRes.status, 200);
    const claimJson = await claimRes.json();

    // Connect host SSE to verify command-result clipboardText forwarding
    const hostSseController = new AbortController();
    const hostSseRes = await fetch(`${baseUrl}/api/phone/events/${pairJson.sessionId}`, {
      headers: {
        Accept: 'text/event-stream',
        'x-phone-bridge-token': pairJson.hostToken,
      },
      signal: hostSseController.signal,
    });
    assert.equal(hostSseRes.status, 200);

    // Connect device SSE to verify meta forwarding on phone-command
    const deviceSseController = new AbortController();
    const deviceSseRes = await fetch(`${baseUrl}/api/phone/events/${pairJson.sessionId}`, {
      headers: {
        Accept: 'text/event-stream',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      signal: deviceSseController.signal,
    });
    assert.equal(deviceSseRes.status, 200);

    // Host sends PHONE_TAP_AT with meta coordinates
    const tapCmdRes = await fetch(`${baseUrl}/api/phone/command/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': pairJson.hostToken,
      },
      body: JSON.stringify({
        intent: 'PHONE_TAP_AT',
        rawText: 'Tap screen at 0.42, 0.78',
        meta: { x: 0.42, y: 0.78 },
      }),
    });
    assert.equal(tapCmdRes.status, 200);
    const tapCmdJson = await tapCmdRes.json();
    assert.ok(tapCmdJson.requestId);

    const deviceReader = deviceSseRes.body.getReader();
    const decoder = new TextDecoder();
    let deviceChunk = '';
    while (!deviceChunk.includes('PHONE_TAP_AT')) {
      const { value, done } = await deviceReader.read();
      if (done) break;
      deviceChunk += decoder.decode(value, { stream: true });
    }
    assert.ok(deviceChunk.includes('"x":0.42'));
    assert.ok(deviceChunk.includes('"y":0.78'));
    deviceSseController.abort();

    // Device reports PHONE_GET_CLIPBOARD result back to host SSE
    const clipRes = await fetch(`${baseUrl}/api/phone/command-result/${pairJson.sessionId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-phone-bridge-token': claimJson.deviceToken,
      },
      body: JSON.stringify({
        requestId: tapCmdJson.requestId,
        ok: true,
        message: 'Fetched clipboard from Android.',
        clipboardText: 'SyncPayload-2026',
      }),
    });
    assert.equal(clipRes.status, 200);

    const hostReader = hostSseRes.body.getReader();
    let hostChunk = '';
    while (!hostChunk.includes('SyncPayload-2026')) {
      const { value, done } = await hostReader.read();
      if (done) break;
      hostChunk += decoder.decode(value, { stream: true });
    }
    assert.ok(hostChunk.includes('event: phone-command-result'));
    assert.ok(hostChunk.includes('SyncPayload-2026'));
    hostSseController.abort();
  } finally {
    server.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});



