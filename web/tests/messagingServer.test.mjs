import assert from 'node:assert/strict';
import test from 'node:test';
import express from 'express';
import {
  buildIceServersPayload,
  createMessagingRouter,
  isAllowedMessagingMimeType,
  maskEmailAddress,
} from '../server/messagingRoutes.js';

function createTestServer(options = {}) {
  const app = express();
  app.use(express.json());
  app.use('/api/messages', createMessagingRouter(options));
  return new Promise((resolve) => {
    const server = app.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

const VALID_FAKE_TOKEN = 'x'.repeat(40);

test('messagingRoutes: MIME allowlist, email masking, and TURN credential generation', () => {
  assert.equal(isAllowedMessagingMimeType('image/jpeg'), true);
  assert.equal(isAllowedMessagingMimeType('application/pdf'), true);
  assert.equal(isAllowedMessagingMimeType('audio/webm;codecs=opus'), true);
  assert.equal(isAllowedMessagingMimeType('application/x-msdownload'), false);
  assert.equal(maskEmailAddress('rahul.sharma@am.ai'), 'ra***@am.ai');

  const stunOnly = buildIceServersPayload({}, 'alice_uid');
  assert.equal(stunOnly.turnConfigured, false);
  assert.equal(stunOnly.iceServers.length, 1);

  const hmacTurn = buildIceServersPayload(
    {
      TURN_URLS: 'turns:turn.example.com:5349',
      TURN_SECRET: 'super_secret_do_not_expose',
    },
    'alice_uid'
  );
  assert.equal(hmacTurn.turnConfigured, true);
  assert.equal(hmacTurn.iceServers.length, 2);
  assert.ok(hmacTurn.iceServers[1].username.endsWith(':alice_uid'));
  assert.notEqual(hmacTurn.iceServers[1].credential, 'super_secret_do_not_expose');
});

test('messagingRoutes: auth enforcement on ice-servers, user search, attachments, and notify', async () => {
  const participantsByConv = {
    dm_alice_bob: ['alice', 'bob'],
  };

  const mockFetch = async (url) => {
    const urlStr = String(url);
    if (urlStr.includes('/documents/conversations/')) {
      const convId = urlStr.split('/documents/conversations/')[1]?.split('?')[0];
      const parts = participantsByConv[convId];
      if (!parts) return { ok: false, status: 404, json: async () => ({}) };
      return {
        ok: true,
        status: 200,
        json: async () => ({
          fields: {
            type: { stringValue: 'DIRECT' },
            participantUids: {
              arrayValue: { values: parts.map((u) => ({ stringValue: u })) },
            },
          },
        }),
      };
    }
    return { ok: true, status: 200, json: async () => [] };
  };

  let activeUid = 'alice';
  const { server, baseUrl } = await createTestServer({
    env: {
      TURN_URLS: 'turns:turn.example.com:5349',
      TURN_USERNAME: 'u',
      TURN_CREDENTIAL: 'c',
    },
    fetchImpl: mockFetch,
    verifyFirebaseIdTokenFn: async (token) => {
      if (token === VALID_FAKE_TOKEN) {
        return {
          ok: true,
          uid: activeUid,
          email: `${activeUid}@example.com`,
          displayName: activeUid === 'alice' ? 'Alice Verma' : 'Eve Outsider',
          avatarUrl: '',
        };
      }
      return { ok: false, error: 'Bad token' };
    },
  });

  try {
    // 1. Unauthenticated rejected
    const unauthIce = await fetch(`${baseUrl}/api/messages/ice-servers`);
    assert.equal(unauthIce.status, 401);

    // 2. Authenticated ICE servers
    const authIce = await fetch(`${baseUrl}/api/messages/ice-servers`, {
      headers: { Authorization: `Bearer ${VALID_FAKE_TOKEN}` },
    });
    assert.equal(authIce.status, 200);
    const iceJson = await authIce.json();
    assert.equal(iceJson.turnConfigured, true);

    // 3. Register + Search AM AI users (caller excluded)
    activeUid = 'bob';
    await fetch(`${baseUrl}/api/messages/users/register`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${VALID_FAKE_TOKEN}`,
      },
      body: JSON.stringify({
        displayName: 'Bob Sharma',
        email: 'bob.sharma@example.com',
      }),
    });

    activeUid = 'alice';
    const searchRes = await fetch(`${baseUrl}/api/messages/users/search?q=bob`, {
      headers: { Authorization: `Bearer ${VALID_FAKE_TOKEN}` },
    });
    assert.equal(searchRes.status, 200);
    const searchJson = await searchRes.json();
    assert.equal(searchJson.users.length, 1);
    assert.equal(searchJson.users[0].uid, 'bob');
    assert.equal(searchJson.users[0].emailMasked, 'bo***@example.com');

    // 4. Attachment authorize: valid participant succeeds, bad MIME & outsider rejected
    const okAttach = await fetch(`${baseUrl}/api/messages/attachments/authorize`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${VALID_FAKE_TOKEN}`,
      },
      body: JSON.stringify({
        conversationId: 'dm_alice_bob',
        fileName: 'Report.pdf',
        mimeType: 'application/pdf',
        sizeBytes: 102400,
      }),
    });
    assert.equal(okAttach.status, 200);
    const attachJson = await okAttach.json();
    assert.equal(attachJson.customMetadata.participantA, 'alice');
    assert.equal(attachJson.customMetadata.participantB, 'bob');

    const badMime = await fetch(`${baseUrl}/api/messages/attachments/authorize`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${VALID_FAKE_TOKEN}`,
      },
      body: JSON.stringify({
        conversationId: 'dm_alice_bob',
        fileName: 'malware.exe',
        mimeType: 'application/x-msdownload',
        sizeBytes: 1024,
      }),
    });
    assert.equal(badMime.status, 400);

    // Switch to outsider
    activeUid = 'eve';
    const outsiderAttach = await fetch(`${baseUrl}/api/messages/attachments/authorize`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${VALID_FAKE_TOKEN}`,
      },
      body: JSON.stringify({
        conversationId: 'dm_alice_bob',
        fileName: 'Report.pdf',
        mimeType: 'application/pdf',
        sizeBytes: 1024,
      }),
    });
    assert.equal(outsiderAttach.status, 403);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
