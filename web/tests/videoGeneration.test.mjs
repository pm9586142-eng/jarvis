import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {
  ALLOWED_VIDEO_ASPECT_RATIOS,
  buildVideoInteractionRequestBody,
  createApp,
  extractVideoOutputFromInteraction,
  GEMINI_INTERACTIONS_API_URL,
  normalizeVideoAspectRatio,
  VIDEO_GENERATION_MODEL,
} from '../server/index.js';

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

test('video Interactions helpers enforce gemini-omni-1.2-flash and strict 16:9 / 9:16 aspect ratios', () => {
  assert.equal(VIDEO_GENERATION_MODEL, 'gemini-omni-1.2-flash');
  assert.deepEqual(ALLOWED_VIDEO_ASPECT_RATIOS, ['16:9', '9:16']);

  assert.equal(normalizeVideoAspectRatio('16:9'), '16:9');
  assert.equal(normalizeVideoAspectRatio('landscape'), '16:9');
  assert.equal(normalizeVideoAspectRatio('9:16'), '9:16');
  assert.equal(normalizeVideoAspectRatio('portrait'), '9:16');
  assert.equal(normalizeVideoAspectRatio('4:3'), null);
  assert.equal(normalizeVideoAspectRatio('1:1'), null);

  const req16x9 = buildVideoInteractionRequestBody({
    prompt: 'Ocean waves crashing over dark volcanic rock',
    aspectRatio: '16:9',
    duration: '8s',
  });
  assert.equal(req16x9.model, 'gemini-omni-1.2-flash');
  assert.equal(req16x9.response_format.type, 'video');
  assert.equal(req16x9.response_format.aspect_ratio, '16:9');
  assert.equal(req16x9.response_format.duration, '8s');
  assert.equal(req16x9.previous_interaction_id, undefined);

  const editReq = buildVideoInteractionRequestBody({
    prompt: 'Make the sky golden twilight',
    aspectRatio: '9:16',
    previousInteractionId: 'inter_xyz789',
  });
  assert.equal(editReq.response_format.aspect_ratio, '9:16');
  assert.equal(editReq.previous_interaction_id, 'inter_xyz789');

  assert.throws(
    () => buildVideoInteractionRequestBody({ prompt: 'Test', aspectRatio: '1:1' }),
    /Unsupported aspect ratio/i
  );

  const parsed = extractVideoOutputFromInteraction({
    id: 'inter_1',
    status: 'completed',
    outputs: [
      { type: 'text', text: 'Scene generated cleanly.' },
      { type: 'video', mime_type: 'video/mp4', data: 'QUJDRA==' },
    ],
  });
  assert.equal(parsed.interactionId, 'inter_1');
  assert.equal(parsed.isPending, false);
  assert.equal(parsed.videoBase64, 'QUJDRA==');
  assert.equal(parsed.mimeType, 'video/mp4');
  assert.equal(parsed.notes, 'Scene generated cleanly.');
});

test('POST /api/video/generate validates aspect ratio & key, calls Gemini Interactions API, and polls in_progress responses', async () => {
  const recordedCalls = [];
  const fakeBase64 = Buffer.from('fake-mp4-stream').toString('base64');

  const mockFetch = async (url, init = {}) => {
    recordedCalls.push({ url: String(url), method: init.method || 'GET', body: init.body, headers: init.headers });
    if (String(url) === GEMINI_INTERACTIONS_API_URL && init.method === 'POST') {
      return new Response(
        JSON.stringify({ id: 'inter_video_42', status: 'in_progress' }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    }
    if (String(url) === `${GEMINI_INTERACTIONS_API_URL}/inter_video_42`) {
      return new Response(
        JSON.stringify({
          id: 'inter_video_42',
          status: 'completed',
          outputs: [{ type: 'video', mime_type: 'video/mp4', data: fakeBase64 }],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      );
    }
    return new Response(JSON.stringify({ error: 'unexpected url' }), { status: 500 });
  };

  const app = createApp({
    accessToken: '',
    rateLimitMax: 100,
    geminiApiKey: 'AIzaTestFakeVideoKey12345',
    fetchImpl: mockFetch,
    videoPollDelayMs: 0,
    videoMaxInitialPolls: 3,
  });

  const { server, baseUrl } = await startEphemeralServer(app);
  try {
    // Unsupported aspect ratio -> 400
    const badRatioRes = await fetch(`${baseUrl}/api/video/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ prompt: 'Test shot', aspectRatio: '4:3' }),
    });
    assert.equal(badRatioRes.status, 400);
    const badRatioJson = await badRatioRes.json();
    assert.equal(badRatioJson.code, 'INVALID_ASPECT_RATIO');

    // Valid 9:16 portrait request with previousInteractionId -> 200 after polling
    const okRes = await fetch(`${baseUrl}/api/video/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        prompt: 'Vertical rocket launch in twilight',
        aspectRatio: '9:16',
        duration: '5s',
        previousInteractionId: 'inter_prev_1',
      }),
    });
    assert.equal(okRes.status, 200);
    const okJson = await okRes.json();
    assert.equal(okJson.pending, false);
    assert.equal(okJson.model, 'gemini-omni-1.2-flash');
    assert.equal(okJson.aspectRatio, '9:16');
    assert.equal(okJson.interactionId, 'inter_video_42');
    assert.equal(okJson.videoBase64, fakeBase64);
    assert.equal(okJson.mimeType, 'video/mp4');

    const postCall = JSON.parse(recordedCalls[0].body);
    assert.equal(postCall.model, 'gemini-omni-1.2-flash');
    assert.equal(postCall.response_format.aspect_ratio, '9:16');
    assert.equal(postCall.previous_interaction_id, 'inter_prev_1');
    assert.equal(recordedCalls[0].headers['x-goog-api-key'], 'AIzaTestFakeVideoKey12345');
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('POST /api/video/generate returns 424 when GEMINI_API_KEY is missing', async () => {
  const prevKey = process.env.GEMINI_API_KEY;
  delete process.env.GEMINI_API_KEY;
  const app = createApp({ accessToken: '', rateLimitMax: 100, geminiApiKey: '' });
  const { server, baseUrl } = await startEphemeralServer(app);
  try {
    const res = await fetch(`${baseUrl}/api/video/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ prompt: 'Drone flight', aspectRatio: '16:9' }),
    });
    assert.equal(res.status, 424);
    const body = await res.json();
    assert.equal(body.code, 'MISSING_API_KEY');
  } finally {
    if (prevKey !== undefined) process.env.GEMINI_API_KEY = prevKey;
    await new Promise((r) => server.close(r));
  }
});
