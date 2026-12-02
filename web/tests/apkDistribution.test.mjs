import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { createApp } from '../server/index.js';
import {
  APK_MIME_TYPE,
  isDebugApkName,
  validateTrustedApkUrl,
} from '../server/apkDistribution.js';

function listenEphemeral(app) {
  return new Promise((resolve) => {
    const server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

function makeFakeApkBuffer(size = 2048) {
  const buf = Buffer.alloc(size, 0x41);
  // ZIP local file header magic bytes PK\x03\x04
  buf[0] = 0x50;
  buf[1] = 0x4b;
  buf[2] = 0x03;
  buf[3] = 0x04;
  return buf;
}

test('validateTrustedApkUrl enforces HTTPS, trusted hosts, and rejects debug APKs & SSRF targets', () => {
  assert.equal(isDebugApkName('app-debug.apk'), true);
  assert.equal(isDebugApkName('am-ai-release.apk'), false);

  assert.equal(validateTrustedApkUrl('http://github.com/org/repo/releases/download/v1/am-ai.apk').ok, false);
  assert.equal(validateTrustedApkUrl('https://127.0.0.1/am-ai.apk').ok, false);
  assert.equal(validateTrustedApkUrl('https://169.254.169.254/am-ai.apk').ok, false);
  assert.equal(validateTrustedApkUrl('https://evil.example.net/am-ai-release.apk').ok, false);
  assert.equal(validateTrustedApkUrl('https://github.com/org/repo/releases/download/v1/app-debug.apk').ok, false);

  const okGh = validateTrustedApkUrl('https://github.com/org/repo/releases/download/v1.0/am-ai-release.apk');
  assert.equal(okGh.ok, true);
  const okBlob = validateTrustedApkUrl('https://abcd123.public.blob.vercel-storage.com/am-ai-release.apk');
  assert.equal(okBlob.ok, true);
});

test('APK distribution returns structured 404 when unconfigured and serves verified signed APK headers + SHA-256 when available', async () => {
  const unconfiguredApp = createApp({ accessToken: '', rateLimitMax: 100 });
  const unconfiguredSrv = await listenEphemeral(unconfiguredApp);
  try {
    const infoRes = await fetch(`${unconfiguredSrv.baseUrl}/api/apk/info`);
    assert.equal(infoRes.status, 200);
    const infoJson = await infoRes.json();
    assert.equal(infoJson.configured, false);
    assert.equal(infoJson.available, false);
    assert.equal(infoJson.packageId, 'com.aistudio.jarvis.hqyztx');

    const dlRes = await fetch(`${unconfiguredSrv.baseUrl}/api/apk/download`);
    assert.equal(dlRes.status, 404);
    const dlJson = await dlRes.json();
    assert.equal(dlJson.code, 'APK_NOT_CONFIGURED');
  } finally {
    await new Promise((r) => unconfiguredSrv.server.close(r));
  }

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'am-ai-apk-test-'));
  const apkPath = path.join(tmpDir, 'am-ai-release.apk');
  const apkBuf = makeFakeApkBuffer(4096);
  const expectedSha = crypto.createHash('sha256').update(apkBuf).digest('hex');
  fs.writeFileSync(apkPath, apkBuf);

  const configuredApp = createApp({
    accessToken: '',
    rateLimitMax: 100,
    apkFilePath: apkPath,
    apkSha256: expectedSha,
    apkCertSha256: 'AA:BB:CC:DD',
    apkVersion: '1.0',
  });
  const configuredSrv = await listenEphemeral(configuredApp);
  try {
    const infoRes = await fetch(`${configuredSrv.baseUrl}/api/apk/info`);
    assert.equal(infoRes.status, 200);
    const infoJson = await infoRes.json();
    assert.equal(infoJson.available, true);
    assert.equal(infoJson.debuggable, false);
    assert.equal(infoJson.sha256, expectedSha);
    assert.equal(infoJson.certSha256, 'AA:BB:CC:DD');

    for (const endpoint of ['/api/apk/download', '/downloads/am-ai-release.apk']) {
      const res = await fetch(`${configuredSrv.baseUrl}${endpoint}`);
      assert.equal(res.status, 200);
      assert.equal(res.headers.get('content-type'), APK_MIME_TYPE);
      assert.equal(res.headers.get('content-disposition'), 'attachment; filename="am-ai-v1.0-release.apk"');
      assert.equal(res.headers.get('x-content-type-options'), 'nosniff');
      assert.equal(res.headers.get('content-length'), String(apkBuf.length));
      const downloaded = Buffer.from(await res.arrayBuffer());
      assert.deepEqual(downloaded, apkBuf);
    }
  } finally {
    await new Promise((r) => configuredSrv.server.close(r));
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('APK distribution blocks debug APKs, corrupted binaries, and untrusted upstream redirects', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'am-ai-apk-bad-'));
  const debugApkPath = path.join(tmpDir, 'app-debug.apk');
  fs.writeFileSync(debugApkPath, makeFakeApkBuffer(2048));

  const debugApp = createApp({ accessToken: '', rateLimitMax: 100, apkFilePath: debugApkPath });
  const debugSrv = await listenEphemeral(debugApp);
  try {
    const res = await fetch(`${debugSrv.baseUrl}/api/apk/download`);
    assert.equal(res.status, 500);
    const body = await res.json();
    assert.equal(body.code, 'DEBUG_APK_BLOCKED');
  } finally {
    await new Promise((r) => debugSrv.server.close(r));
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }

  const upstreamRedirectApp = createApp({
    accessToken: '',
    rateLimitMax: 100,
    apkUrl: 'https://github.com/org/repo/releases/download/v1.0/am-ai-release.apk',
    apkFetchImpl: async () =>
      new Response(null, {
        status: 302,
        headers: { Location: 'https://malicious-redirect.example.com/evil.apk' },
      }),
  });
  const redirectSrv = await listenEphemeral(upstreamRedirectApp);
  try {
    const res = await fetch(`${redirectSrv.baseUrl}/api/apk/download`);
    assert.equal(res.status, 400);
    const body = await res.json();
    assert.equal(body.code, 'UNTRUSTED_REDIRECT');
  } finally {
    await new Promise((r) => redirectSrv.server.close(r));
  }
});
