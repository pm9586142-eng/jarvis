import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import http from 'node:http';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { createApp } from '../server/index.js';
import { DEFAULT_CONFIG } from '../server/configManager.js';

const WEB_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

function readWebFile(relPath) {
  return fs.readFileSync(path.resolve(WEB_ROOT, relPath), 'utf8');
}

function startEphemeralServer(appInstance) {
  return new Promise((resolve, reject) => {
    const server = http.createServer(appInstance);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({
        server,
        baseUrl: `http://127.0.0.1:${addr.port}`,
      });
    });
    server.on('error', reject);
  });
}

test('nativeBridge.ts defines window.AMNativeBridge contract with safe browser fallbacks', () => {
  const bridgeSrc = readWebFile('src/services/nativeBridge.ts');
  assert.match(bridgeSrc, /export function isRunningInAndroidApk/);
  assert.match(bridgeSrc, /export function getAndroidNativeTelemetry/);
  assert.match(bridgeSrc, /export function speakViaNativeAndroid/);
  assert.match(bridgeSrc, /export function startNativeAndroidListening/);
  assert.match(bridgeSrc, /export function switchToNativeOfflineUi/);
  assert.match(bridgeSrc, /export function syncLatestCloudBuild/);
  assert.match(bridgeSrc, /__onAMNativeSpeechResult/);
  assert.match(bridgeSrc, /__onAMNativeSpeechError/);
  assert.match(bridgeSrc, /__onAMNativeSpeechState/);
});

test('Web telemetry, voice, and settings integrate seamlessly with Android APK native bridge', () => {
  const telemetrySrc = readWebFile('src/services/telemetry.ts');
  const voiceSrc = readWebFile('src/services/voice.ts');
  const settingsSrc = readWebFile('src/views/SettingsView.tsx');

  assert.match(telemetrySrc, /getAndroidNativeTelemetry/);
  assert.match(telemetrySrc, /batteryPercent/);
  assert.match(telemetrySrc, /ramUsedMb/);

  assert.match(voiceSrc, /startNativeAndroidListening/);
  assert.match(voiceSrc, /speakViaNativeAndroid/);
  assert.match(voiceSrc, /stopNativeAndroidListening/);
  assert.match(voiceSrc, /isRunningInAndroidApk/);

  assert.match(settingsSrc, /android-apk-live-sync-card/);
  assert.match(settingsSrc, /syncLatestCloudBuild/);
  assert.match(settingsSrc, /switchToNativeOfflineUi/);
  assert.match(settingsSrc, /requestOpenNativeScreen\('SETTINGS'\)/);
});

test('Server configManager exposes liveWebUrl in DEFAULT_CONFIG and /api/config', async () => {
  assert.equal(typeof DEFAULT_CONFIG.liveWebUrl, 'string');

  const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'am-ai-liveurl-'));
  const prevDir = process.env.AM_AI_DATA_DIR;
  const prevToken = process.env.APP_ACCESS_TOKEN;
  process.env.AM_AI_DATA_DIR = tempDir;
  process.env.APP_ACCESS_TOKEN = 'test-live-token';

  const app = createApp({ accessToken: 'test-live-token', rateLimitMax: 50 });
  const { server, baseUrl } = await startEphemeralServer(app);

  try {
    const headers = {
      Authorization: 'Bearer test-live-token',
      'Content-Type': 'application/json',
    };
    const res = await fetch(`${baseUrl}/api/config`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ liveWebUrl: 'https://am-ai-studio-preview.vercel.app' }),
    });
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.config.liveWebUrl, 'https://am-ai-studio-preview.vercel.app');
  } finally {
    await new Promise((resolve) => server.close(resolve));
    if (prevDir === undefined) delete process.env.AM_AI_DATA_DIR;
    else process.env.AM_AI_DATA_DIR = prevDir;
    if (prevToken === undefined) delete process.env.APP_ACCESS_TOKEN;
    else process.env.APP_ACCESS_TOKEN = prevToken;
    fs.rmSync(tempDir, { recursive: true, force: true });
  }
});
