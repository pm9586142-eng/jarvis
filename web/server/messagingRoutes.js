import crypto from 'crypto';
import express from 'express';
import rateLimit from 'express-rate-limit';

const DEFAULT_PROJECT_ID = 'gen-lang-client-0096234482';
const DEFAULT_SENDER_ID = '481561285774';
const DEFAULT_STORAGE_BUCKET = 'gen-lang-client-0096234482.firebasestorage.app';
const DEFAULT_DATABASE_ID = 'ai-studio-android-jarvisai-eb61a1ce-6e36-4fef-a0ca-a25e7ed801ae';
export const MAX_MESSAGING_UPLOAD_BYTES = 25 * 1024 * 1024;

const ALLOWED_MIME_REGEX =
  /^(image\/(jpeg|jpg|png|webp|gif)|video\/(mp4|webm|quicktime|3gpp)|audio\/(mpeg|mp4|aac|ogg|wav|webm|x-m4a)|application\/pdf|text\/plain|application\/msword|application\/vnd\.openxmlformats-officedocument\.wordprocessingml\.document|application\/vnd\.ms-excel|application\/vnd\.openxmlformats-officedocument\.spreadsheetml\.sheet|application\/vnd\.ms-powerpoint|application\/vnd\.openxmlformats-officedocument\.presentationml\.presentation|application\/zip|application\/x-zip-compressed)$/i;

export function isAllowedMessagingMimeType(mimeType) {
  const clean = String(mimeType || '').split(';')[0].trim().toLowerCase();
  return Boolean(clean && ALLOWED_MIME_REGEX.test(clean));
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

export function hashEmailSha256(email) {
  const clean = String(email || '').trim().toLowerCase();
  if (!clean) return '';
  return crypto.createHash('sha256').update(clean, 'utf8').digest('hex');
}

function readEnvStr(env, ...keys) {
  for (const key of keys) {
    const val = String(env?.[key] || '').trim();
    if (val && val !== 'UNSET' && val !== 'your_api_key_here') return val;
  }
  return '';
}

function parseServiceAccount(env) {
  const raw = readEnvStr(env, 'FIREBASE_SERVICE_ACCOUNT_JSON');
  if (!raw) return null;
  try {
    const decoded = raw.startsWith('{') ? raw : Buffer.from(raw, 'base64').toString('utf8');
    const parsed = JSON.parse(decoded);
    if (parsed?.client_email && parsed?.private_key && parsed?.project_id) {
      return parsed;
    }
  } catch {
    // ignore malformed service account JSON
  }
  return null;
}

function base64UrlEncode(input) {
  return Buffer.from(input)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

async function getGoogleAccessToken(serviceAccount, scopes, fetchImpl) {
  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64UrlEncode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const payload = base64UrlEncode(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: scopes.join(' '),
      aud: serviceAccount.token_uri || 'https://oauth2.googleapis.com/token',
      exp: nowSec + 3600,
      iat: nowSec,
    })
  );
  const signingInput = `${header}.${payload}`;
  const signer = crypto.createSign('RSA-SHA256');
  signer.update(signingInput);
  signer.end();
  const signature = base64UrlEncode(signer.sign(serviceAccount.private_key));
  const assertion = `${signingInput}.${signature}`;

  const tokenUri = serviceAccount.token_uri || 'https://oauth2.googleapis.com/token';
  const res = await fetchImpl(tokenUri, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  });
  if (!res.ok) {
    throw new Error(`Google OAuth token exchange failed (${res.status}).`);
  }
  const json = await res.json();
  return json.access_token;
}

function extractFirebaseBearerToken(req) {
  const headerToken = String(req.headers['x-firebase-id-token'] || '').trim();
  const authHeader = String(req.headers.authorization || '').trim();
  const bearer = authHeader.match(/^Bearer\s+(.+)$/i)?.[1]?.trim() || '';
  return headerToken || bearer;
}

async function verifyFirebaseIdToken(
  idToken,
  { expectedProjectId, env = process.env, fetchImpl, verifyTokenFn }
) {
  const clean = String(idToken || '').trim();
  if (!clean || clean.length < 32) {
    return { ok: false, error: 'Missing or invalid Firebase ID token.' };
  }
  if (typeof verifyTokenFn === 'function') {
    return verifyTokenFn(clean);
  }
  const webApiKey = readEnvStr(env, 'FIREBASE_WEB_API_KEY', 'VITE_FIREBASE_API_KEY');
  if (webApiKey) {
    try {
      const res = await fetchImpl(
        `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(
          webApiKey
        )}`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ idToken: clean }),
        }
      );
      if (res.ok) {
        const data = await res.json();
        const user = Array.isArray(data?.users) ? data.users[0] : null;
        if (user?.localId) {
          return {
            ok: true,
            uid: user.localId,
            email: String(user.email || '').trim().toLowerCase(),
            displayName: String(user.displayName || '').trim(),
            avatarUrl: String(user.photoUrl || '').trim(),
            phoneNumber: user.phoneNumber || '',
          };
        }
      }
    } catch {
      // fallback to oauth2 tokeninfo
    }
  }
  try {
    const res = await fetchImpl(
      `https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(clean)}`
    );
    if (!res.ok) {
      return { ok: false, error: 'Firebase ID token could not be verified.' };
    }
    const claims = await res.json();
    const uid = String(claims?.user_id || claims?.sub || '').trim();
    const aud = String(claims?.aud || '').trim();
    if (!uid || (expectedProjectId && aud && aud !== expectedProjectId)) {
      return { ok: false, error: 'Token audience mismatch.' };
    }
    return {
      ok: true,
      uid,
      email: String(claims?.email || '').trim().toLowerCase(),
      displayName: String(claims?.name || '').trim(),
      avatarUrl: String(claims?.picture || '').trim(),
      phoneNumber: claims?.phone_number || '',
    };
  } catch {
    return { ok: false, error: 'Token verification request failed.' };
  }
}

function readFirestoreField(doc, fieldName) {
  const f = doc?.fields?.[fieldName];
  if (!f) return undefined;
  if ('booleanValue' in f) return f.booleanValue;
  if ('stringValue' in f) return f.stringValue;
  if ('integerValue' in f) return Number(f.integerValue);
  if ('doubleValue' in f) return Number(f.doubleValue);
  if ('arrayValue' in f) {
    return Array.isArray(f.arrayValue?.values)
      ? f.arrayValue.values.map((v) => v.stringValue ?? v.integerValue ?? v.booleanValue)
      : [];
  }
  return undefined;
}

function mapFirestoreDirectoryDoc(doc) {
  if (!doc?.fields) return null;
  const uid = String(readFirestoreField(doc, 'uid') || doc.name?.split('/').pop() || '').trim();
  if (!uid) return null;
  const email = String(readFirestoreField(doc, 'email') || '').trim().toLowerCase();
  const emailMasked =
    String(readFirestoreField(doc, 'emailMasked') || '').trim() || maskEmailAddress(email);
  return {
    uid,
    displayName: String(readFirestoreField(doc, 'displayName') || 'AM AI User').trim(),
    displayNameLower: String(readFirestoreField(doc, 'displayNameLower') || '').trim(),
    emailMasked,
    emailHash: String(readFirestoreField(doc, 'emailHash') || hashEmailSha256(email)).trim(),
    avatarUrl: String(readFirestoreField(doc, 'avatarUrl') || '').trim(),
    bio: String(readFirestoreField(doc, 'bio') || 'Available on AM AI Messages').trim(),
    online: Boolean(readFirestoreField(doc, 'online')),
    lastHeartbeatAtMillis: Number(readFirestoreField(doc, 'lastHeartbeatAtMillis') || 0),
    showOnlineStatus: readFirestoreField(doc, 'showOnlineStatus') !== false,
  };
}

export function buildIceServersPayload(env, uid = 'user') {
  const iceServers = [
    { urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'] },
  ];
  const rawTurnUrls = readEnvStr(env, 'TURN_URLS');
  const turnUsername = readEnvStr(env, 'TURN_USERNAME');
  const turnCredential = readEnvStr(env, 'TURN_CREDENTIAL');
  const turnSecret = readEnvStr(env, 'TURN_SECRET');
  const ttlSeconds = 3600;
  let turnConfigured = false;

  if (rawTurnUrls) {
    const urls = rawTurnUrls
      .split(',')
      .map((u) => u.trim())
      .filter(Boolean);
    if (urls.length > 0 && turnSecret) {
      const expiry = Math.floor(Date.now() / 1000) + ttlSeconds;
      const username = `${expiry}:${String(uid).replace(/[^a-zA-Z0-9_-]/g, '') || 'user'}`;
      const credential = crypto.createHmac('sha1', turnSecret).update(username).digest('base64');
      iceServers.push({ urls, username, credential });
      turnConfigured = true;
    } else if (urls.length > 0 && turnUsername && turnCredential) {
      iceServers.push({ urls, username: turnUsername, credential: turnCredential });
      turnConfigured = true;
    }
  }

  return {
    iceServers,
    turnConfigured,
    ttlSeconds,
  };
}

export function createMessagingRouter(options = {}) {
  const router = express.Router();
  const env = options.env || process.env;
  const fetchImpl = options.fetchImpl || globalThis.fetch;

  // Bounded in-memory registered user cache synced via /users/register & Firestore queries
  const registeredDirectoryCache = new Map();

  const notifyLimiter = rateLimit({
    windowMs: 60 * 1000,
    max: Number(options.notifyRateLimitMax) || 40,
    standardHeaders: true,
    legacyHeaders: false,
    handler: (_req, res) => {
      res.status(429).json({
        ok: false,
        code: 'MESSAGING_RATE_LIMITED',
        error: 'Too many messaging notification requests. Slow down briefly.',
      });
    },
  });

  const apiLimiter = rateLimit({
    windowMs: 60 * 1000,
    max: Number(options.searchRateLimitMax) || 60,
    standardHeaders: true,
    legacyHeaders: false,
    handler: (_req, res) => {
      res.status(429).json({
        ok: false,
        code: 'MESSAGING_RATE_LIMITED',
        error: 'Too many messaging API requests. Slow down briefly.',
      });
    },
  });

  function resolveFirebaseContext() {
    const projectId =
      readEnvStr(env, 'FIREBASE_PROJECT_ID', 'VITE_FIREBASE_PROJECT_ID') || DEFAULT_PROJECT_ID;
    const databaseId =
      readEnvStr(env, 'FIREBASE_FIRESTORE_DATABASE_ID', 'VITE_FIREBASE_DATABASE_ID') ||
      DEFAULT_DATABASE_ID;
    const storageBucket =
      readEnvStr(env, 'FIREBASE_STORAGE_BUCKET', 'VITE_FIREBASE_STORAGE_BUCKET') ||
      DEFAULT_STORAGE_BUCKET;
    const maxUploadBytes =
      Number(readEnvStr(env, 'MESSAGING_MAX_UPLOAD_BYTES')) || MAX_MESSAGING_UPLOAD_BYTES;
    const serviceAccount = options.serviceAccount || parseServiceAccount(env);
    return { projectId, databaseId, storageBucket, maxUploadBytes, serviceAccount };
  }

  async function resolveFirestoreAuthToken(serviceAccount, callerFirebaseToken) {
    if (serviceAccount) {
      return await getGoogleAccessToken(
        serviceAccount,
        [
          'https://www.googleapis.com/auth/firebase.messaging',
          'https://www.googleapis.com/auth/datastore',
        ],
        fetchImpl
      );
    }
    return callerFirebaseToken;
  }

  async function fetchConversationParticipants({
    projectId,
    databaseId,
    conversationId,
    authToken,
  }) {
    if (!authToken || !/^dm_[a-zA-Z0-9_-]+$/.test(conversationId)) return null;
    const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
      projectId
    )}/databases/${encodeURIComponent(databaseId)}/documents/conversations/${encodeURIComponent(
      conversationId
    )}`;
    const res = await fetchImpl(url, {
      headers: { Authorization: `Bearer ${authToken}` },
    });
    if (!res.ok) return null;
    const doc = await res.json();
    const participants = readFirestoreField(doc, 'participantUids');
    const type = String(readFirestoreField(doc, 'type') || 'DIRECT');
    if (!Array.isArray(participants) || type !== 'DIRECT' || participants.length !== 2) {
      return null;
    }
    return participants.map((u) => String(u));
  }

  router.get('/config', (_req, res) => {
    const { projectId, databaseId, storageBucket, maxUploadBytes, serviceAccount } =
      resolveFirebaseContext();
    const apiKey = readEnvStr(env, 'FIREBASE_WEB_API_KEY', 'VITE_FIREBASE_API_KEY');
    const authDomain =
      readEnvStr(env, 'FIREBASE_AUTH_DOMAIN', 'VITE_FIREBASE_AUTH_DOMAIN') ||
      `${projectId}.firebaseapp.com`;
    const messagingSenderId =
      readEnvStr(env, 'FIREBASE_MESSAGING_SENDER_ID', 'VITE_FIREBASE_MESSAGING_SENDER_ID') ||
      DEFAULT_SENDER_ID;
    const appId = readEnvStr(env, 'FIREBASE_WEB_APP_ID', 'VITE_FIREBASE_APP_ID');
    const vapidKey = readEnvStr(env, 'FIREBASE_VAPID_KEY', 'VITE_FIREBASE_VAPID_KEY');

    res.setHeader('Cache-Control', 'no-store');
    res.status(200).json({
      ok: true,
      firebaseConfigured: Boolean(apiKey && projectId),
      fcmServerConfigured: Boolean(serviceAccount),
      maxUploadBytes,
      config: {
        apiKey,
        authDomain,
        projectId,
        storageBucket,
        messagingSenderId,
        appId,
        databaseId,
        vapidKey,
      },
    });
  });

  router.get('/ice-servers', apiLimiter, async (req, res) => {
    const { projectId } = resolveFirebaseContext();
    const firebaseToken = extractFirebaseBearerToken(req);
    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const payload = buildIceServersPayload(env, verified.uid);
    res.setHeader('Cache-Control', 'no-store');
    return res.status(200).json({
      ok: true,
      ...payload,
    });
  });

  router.post('/users/register', apiLimiter, async (req, res) => {
    const { projectId } = resolveFirebaseContext();
    const firebaseToken = extractFirebaseBearerToken(req);
    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const body = req.body || {};
    const displayName = String(body.displayName || verified.displayName || 'AM AI User')
      .trim()
      .slice(0, 100);
    const email = String(body.email || verified.email || '')
      .trim()
      .toLowerCase();
    const avatarUrl = String(body.avatarUrl || verified.avatarUrl || '')
      .trim()
      .slice(0, 1024);
    const bio = String(body.bio || 'Available on AM AI Messages')
      .trim()
      .slice(0, 160);

    const entry = {
      uid: verified.uid,
      displayName,
      displayNameLower: displayName.toLowerCase(),
      emailMasked: maskEmailAddress(email),
      emailHash: hashEmailSha256(email),
      avatarUrl,
      bio,
      online: body.online !== false,
      lastHeartbeatAtMillis: Date.now(),
      showOnlineStatus: body.showOnlineStatus !== false,
    };

    if (registeredDirectoryCache.size > 500 && !registeredDirectoryCache.has(verified.uid)) {
      const oldestKey = registeredDirectoryCache.keys().next().value;
      if (oldestKey) registeredDirectoryCache.delete(oldestKey);
    }
    registeredDirectoryCache.set(verified.uid, entry);

    return res.status(200).json({
      ok: true,
      user: {
        uid: entry.uid,
        displayName: entry.displayName,
        emailMasked: entry.emailMasked,
        avatarUrl: entry.avatarUrl,
        bio: entry.bio,
        online: entry.online,
        lastHeartbeatAtMillis: entry.lastHeartbeatAtMillis,
        showOnlineStatus: entry.showOnlineStatus,
      },
    });
  });

  router.get('/users/search', apiLimiter, async (req, res) => {
    const { projectId, databaseId, serviceAccount } = resolveFirebaseContext();
    const firebaseToken = extractFirebaseBearerToken(req);
    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const rawQ = String(req.query?.q || '').trim();
    if (rawQ.length < 2) {
      return res.status(400).json({
        ok: false,
        code: 'INVALID_QUERY',
        error: 'Enter at least 2 characters of a name or email address to search AM AI users.',
      });
    }

    const qLower = rawQ.toLowerCase().slice(0, 100);
    const isEmailLookup = qLower.includes('@');
    const qEmailHash = isEmailLookup ? hashEmailSha256(qLower) : '';
    const mergedByUid = new Map();

    // 1) Check recent registered directory cache
    for (const entry of registeredDirectoryCache.values()) {
      if (entry.uid === verified.uid) continue;
      const matchesName = entry.displayNameLower.includes(qLower);
      const matchesEmail = isEmailLookup && entry.emailHash === qEmailHash;
      if (matchesName || matchesEmail) {
        mergedByUid.set(entry.uid, entry);
      }
    }

    // 2) Query Firestore /userDirectory (works with Service Account OR caller Firebase ID Token)
    try {
      const authToken = await resolveFirestoreAuthToken(serviceAccount, firebaseToken);
      const runQueryUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
        projectId
      )}/databases/${encodeURIComponent(databaseId)}/documents:runQuery`;

      const queries = [];
      if (isEmailLookup && qEmailHash) {
        queries.push({
          structuredQuery: {
            from: [{ collectionId: 'userDirectory' }],
            where: {
              fieldFilter: {
                field: { fieldPath: 'emailHash' },
                op: 'EQUAL',
                value: { stringValue: qEmailHash },
              },
            },
            limit: 15,
          },
        });
      }
      queries.push({
        structuredQuery: {
          from: [{ collectionId: 'userDirectory' }],
          where: {
            compositeFilter: {
              op: 'AND',
              filters: [
                {
                  fieldFilter: {
                    field: { fieldPath: 'displayNameLower' },
                    op: 'GREATER_THAN_OR_EQUAL',
                    value: { stringValue: qLower },
                  },
                },
                {
                  fieldFilter: {
                    field: { fieldPath: 'displayNameLower' },
                    op: 'LESS_THAN_OR_EQUAL',
                    value: { stringValue: `${qLower}\uf8ff` },
                  },
                },
              ],
            },
          },
          limit: 20,
        },
      });

      // Fallback recent batch scan (capped at 25) to support substring matches (e.g. searching last name)
      queries.push({
        structuredQuery: {
          from: [{ collectionId: 'userDirectory' }],
          limit: 25,
        },
      });

      for (const structuredBody of queries) {
        const qRes = await fetchImpl(runQueryUrl, {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${authToken}`,
            'Content-Type': 'application/json',
          },
          body: JSON.stringify(structuredBody),
        });
        if (!qRes.ok) continue;
        const rows = await qRes.json();
        if (!Array.isArray(rows)) continue;
        for (const row of rows) {
          const mapped = mapFirestoreDirectoryDoc(row?.document);
          if (!mapped || mapped.uid === verified.uid) continue;
          const matchesName = mapped.displayNameLower.includes(qLower) || mapped.displayName.toLowerCase().includes(qLower);
          const matchesEmail = isEmailLookup && mapped.emailHash === qEmailHash;
          if (matchesName || matchesEmail) {
            mergedByUid.set(mapped.uid, mapped);
          }
        }
      }
    } catch {
      // Non-fatal if caller is offline from Firestore REST; cached entries still return cleanly
    }

    const users = Array.from(mergedByUid.values())
      .map((u) => ({
        uid: u.uid,
        displayName: u.displayName,
        emailMasked: u.emailMasked,
        avatarUrl: u.avatarUrl,
        bio: u.bio,
        online: u.online,
        lastHeartbeatAtMillis: u.lastHeartbeatAtMillis,
        showOnlineStatus: u.showOnlineStatus,
      }))
      .sort((a, b) => a.displayName.localeCompare(b.displayName))
      .slice(0, 25);

    res.setHeader('Cache-Control', 'no-store');
    return res.status(200).json({ ok: true, users });
  });

  router.post('/attachments/authorize', apiLimiter, async (req, res) => {
    const { projectId, databaseId, maxUploadBytes, serviceAccount } = resolveFirebaseContext();
    const firebaseToken = extractFirebaseBearerToken(req);
    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const conversationId = String(req.body?.conversationId || '').trim();
    const fileName = String(req.body?.fileName || 'attachment').trim();
    const mimeType = String(req.body?.mimeType || '').trim().toLowerCase();
    const sizeBytes = Number(req.body?.sizeBytes || 0);

    if (!/^dm_[a-zA-Z0-9_-]+$/.test(conversationId)) {
      return res.status(400).json({
        ok: false,
        code: 'INVALID_CONVERSATION',
        error: 'Attachments are allowed only inside 1-to-1 AM AI conversations.',
      });
    }
    if (!isAllowedMessagingMimeType(mimeType)) {
      return res.status(400).json({
        ok: false,
        code: 'UNSUPPORTED_MEDIA_TYPE',
        error: 'Unsupported attachment MIME type.',
      });
    }
    if (!Number.isFinite(sizeBytes) || sizeBytes <= 0 || sizeBytes > maxUploadBytes) {
      return res.status(400).json({
        ok: false,
        code: 'ATTACHMENT_TOO_LARGE',
        error: `Attachment must be between 1 byte and ${Math.round(maxUploadBytes / (1024 * 1024))} MB.`,
      });
    }

    const authToken = await resolveFirestoreAuthToken(serviceAccount, firebaseToken);
    const participants = await fetchConversationParticipants({
      projectId,
      databaseId,
      conversationId,
      authToken,
    });
    if (!participants || !participants.includes(verified.uid)) {
      return res.status(403).json({
        ok: false,
        code: 'FORBIDDEN',
        error: 'You are not a participant of this conversation.',
      });
    }

    const sortedParticipants = [...participants].sort();
    const safeName = fileName.replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 120) || 'file';
    const storagePath = `messaging_media/${conversationId}/${verified.uid}/${Date.now()}_${safeName}`;

    return res.status(200).json({
      ok: true,
      storagePath,
      maxBytes: maxUploadBytes,
      customMetadata: {
        conversationId,
        senderUid: verified.uid,
        participantA: sortedParticipants[0],
        participantB: sortedParticipants[1],
      },
    });
  });

  router.get('/attachments/download', apiLimiter, async (req, res) => {
    const { projectId, databaseId, serviceAccount } = resolveFirebaseContext();
    const firebaseToken = extractFirebaseBearerToken(req);
    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const conversationId = String(req.query?.conversationId || '').trim();
    const storagePath = String(req.query?.storagePath || '').trim();
    if (!conversationId || !storagePath || !storagePath.startsWith(`messaging_media/${conversationId}/`)) {
      return res.status(400).json({
        ok: false,
        code: 'INVALID_ATTACHMENT_PATH',
        error: 'Valid conversationId and storagePath are required.',
      });
    }

    const authToken = await resolveFirestoreAuthToken(serviceAccount, firebaseToken);
    const participants = await fetchConversationParticipants({
      projectId,
      databaseId,
      conversationId,
      authToken,
    });
    if (!participants || !participants.includes(verified.uid)) {
      return res.status(403).json({
        ok: false,
        code: 'FORBIDDEN',
        error: 'Only conversation participants can access this attachment.',
      });
    }

    return res.status(200).json({
      ok: true,
      authorized: true,
      conversationId,
      storagePath,
    });
  });

  router.post('/invite-info', (req, res) => {
    const inviterName = String(req.body?.inviterName || 'An AM AI user').trim().slice(0, 80);
    const baseUrl = String(req.body?.origin || '').trim() || 'https://am-ai.app';
    const inviteText = `${inviterName} invited you to chat on AM AI Messages. Open ${baseUrl} or the AM AI Android app and sign in with your AM AI account.`;
    res.status(200).json({
      ok: true,
      autoSent: false,
      inviteText,
      inviteUrl: baseUrl,
    });
  });

  router.post('/notify', notifyLimiter, async (req, res) => {
    const firebaseToken = extractFirebaseBearerToken(req);
    const { projectId, databaseId, serviceAccount } = resolveFirebaseContext();

    const verified = await verifyFirebaseIdToken(firebaseToken, {
      expectedProjectId: projectId,
      env,
      fetchImpl,
      verifyTokenFn: options.verifyFirebaseIdTokenFn,
    });
    if (!verified.ok) {
      return res.status(401).json({ ok: false, code: 'UNAUTHORIZED', error: verified.error });
    }

    const {
      conversationId = '',
      recipientUids = [],
      senderName = 'AM AI User',
      messagePreview = '',
      messageType = 'TEXT',
      callType = '',
      callId = '',
    } = req.body || {};

    if (!/^dm_[a-zA-Z0-9_-]+$/.test(String(conversationId))) {
      return res.status(400).json({
        ok: false,
        code: 'INVALID_REQUEST',
        error: 'Valid 1-to-1 conversationId is required.',
      });
    }

    if (!serviceAccount) {
      return res.status(200).json({
        ok: true,
        delivered: 0,
        skipped: true,
        reason: 'FCM_SERVICE_ACCOUNT_UNCONFIGURED',
      });
    }

    try {
      const accessToken = await getGoogleAccessToken(
        serviceAccount,
        [
          'https://www.googleapis.com/auth/firebase.messaging',
          'https://www.googleapis.com/auth/datastore',
        ],
        fetchImpl
      );

      // Verify caller belongs to this conversation and restrict recipients to conversation peers
      const participants = await fetchConversationParticipants({
        projectId: serviceAccount.project_id || projectId,
        databaseId,
        conversationId: String(conversationId),
        authToken: accessToken,
      });
      if (!participants || !participants.includes(verified.uid)) {
        return res.status(403).json({
          ok: false,
          code: 'FORBIDDEN',
          error: 'Caller is not an authorized participant in this conversation.',
        });
      }

      const peerSet = new Set(participants.filter((u) => u !== verified.uid));
      const requestedList = Array.isArray(recipientUids)
        ? recipientUids.map((u) => String(u || '').trim()).filter(Boolean)
        : [];
      const cleanRecipients = (
        requestedList.length > 0 ? requestedList.filter((u) => peerSet.has(u)) : Array.from(peerSet)
      ).slice(0, 1);

      if (cleanRecipients.length === 0) {
        return res.status(400).json({
          ok: false,
          code: 'INVALID_REQUEST',
          error: 'At least one authorized recipientUid is required.',
        });
      }

      let sentCount = 0;
      const fsBase = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
        serviceAccount.project_id
      )}/databases/${encodeURIComponent(databaseId)}/documents`;

      for (const recipientUid of cleanRecipients) {
        const blockRes = await fetchImpl(
          `${fsBase}/users/${encodeURIComponent(recipientUid)}/blockedUsers/${encodeURIComponent(
            verified.uid
          )}`,
          { headers: { Authorization: `Bearer ${accessToken}` } }
        );
        if (blockRes.ok) {
          continue;
        }

        let showPreviews = true;
        const privRes = await fetchImpl(
          `${fsBase}/users/${encodeURIComponent(recipientUid)}/private/messaging`,
          { headers: { Authorization: `Bearer ${accessToken}` } }
        );
        if (privRes.ok) {
          const privDoc = await privRes.json();
          const pref = readFirestoreField(privDoc, 'showPreviews');
          if (typeof pref === 'boolean') showPreviews = pref;
        }

        const tokensRes = await fetchImpl(
          `${fsBase}/users/${encodeURIComponent(recipientUid)}/fcmTokens?pageSize=20`,
          { headers: { Authorization: `Bearer ${accessToken}` } }
        );
        if (!tokensRes.ok) continue;
        const tokensJson = await tokensRes.json();
        const docs = Array.isArray(tokensJson?.documents) ? tokensJson.documents : [];
        const tokens = docs
          .map((d) => String(readFirestoreField(d, 'token') || '').trim())
          .filter(Boolean);

        const title = callType
          ? `${senderName} — Incoming ${callType === 'VIDEO' ? 'Video' : 'Voice'} Call`
          : `${senderName}`;
        const body = callType
          ? 'Tap to open AM AI Messages call'
          : showPreviews
            ? String(messagePreview || `Sent a ${messageType.toLowerCase()} message`).slice(0, 140)
            : 'New message on AM AI Messages';

        for (const token of tokens) {
          const fcmRes = await fetchImpl(
            `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(
              serviceAccount.project_id
            )}/messages:send`,
            {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${accessToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({
                message: {
                  token,
                  notification: { title, body },
                  data: {
                    conversationId: String(conversationId),
                    senderUid: String(verified.uid),
                    senderName: String(senderName).slice(0, 80),
                    messageType: String(messageType),
                    callType: String(callType || ''),
                    callId: String(callId || ''),
                  },
                  android: {
                    priority: 'high',
                    notification: {
                      channel_id: 'am_ai_messages',
                    },
                  },
                },
              }),
            }
          );
          if (fcmRes.ok) sentCount += 1;
        }
      }

      return res.status(200).json({ ok: true, delivered: sentCount });
    } catch (err) {
      return res.status(502).json({
        ok: false,
        code: 'FCM_DISPATCH_FAILED',
        error: err?.message || 'Unable to dispatch push notifications.',
      });
    }
  });

  return router;
}
