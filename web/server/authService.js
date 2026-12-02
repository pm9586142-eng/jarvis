import crypto from 'crypto';
import fs from 'fs';
import os from 'os';
import path from 'path';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/i;
const DEFAULT_TOKEN_TTL_MS = 24 * 60 * 60 * 1000;
const REMEMBER_ME_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const VERIFICATION_CODE_TTL_MS = 15 * 60 * 1000;
const MAX_AVATAR_URL_CHARS = 700_000; // supports HTTPS URL or <= ~500KB base64 image thumbnail
const VALID_GENDERS = new Set(['', 'Male', 'Female', 'Non-binary', 'Prefer not to say']);

function createEmptyAuthDb() {
  return {
    sessionSecret: crypto.randomBytes(32).toString('hex'),
    users: [],
    verificationChallenges: [],
    resetChallenges: [],
    revokedSessionIds: {},
    updatedAt: Date.now(),
  };
}

function hashSha256(value) {
  return crypto.createHash('sha256').update(String(value || '')).digest('hex');
}

function scryptAsync(password, saltHex) {
  return new Promise((resolve, reject) => {
    crypto.scrypt(password, saltHex, 64, (err, derivedKey) => {
      if (err) reject(err);
      else resolve(derivedKey.toString('hex'));
    });
  });
}

async function hashPassword(password) {
  const saltHex = crypto.randomBytes(16).toString('hex');
  const derivedHex = await scryptAsync(password, saltHex);
  return `scrypt:${saltHex}:${derivedHex}`;
}

async function verifyPassword(password, storedHash) {
  if (typeof storedHash !== 'string' || !storedHash.startsWith('scrypt:')) return false;
  const parts = storedHash.split(':');
  if (parts.length !== 3) return false;
  const [, saltHex, expectedHex] = parts;
  if (!saltHex || !expectedHex) return false;
  try {
    const derivedHex = await scryptAsync(password, saltHex);
    const a = Buffer.from(derivedHex, 'hex');
    const b = Buffer.from(expectedHex, 'hex');
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  } catch {
    return false;
  }
}

export function validateEmailAddress(email) {
  const normalized = String(email || '').trim().toLowerCase();
  if (!normalized || normalized.length > 180 || !EMAIL_REGEX.test(normalized)) {
    return { ok: false, error: 'Please enter a valid email address.' };
  }
  return { ok: true, email: normalized };
}

export function validateFullName(name) {
  const clean = String(name || '').replace(/\s+/g, ' ').trim();
  if (clean.length < 2) {
    return { ok: false, error: 'Full name must be at least 2 characters.' };
  }
  if (clean.length > 80) {
    return { ok: false, error: 'Full name must be 80 characters or fewer.' };
  }
  return { ok: true, fullName: clean };
}

export function validateAge(rawAge, { required = true } = {}) {
  if (rawAge === undefined || rawAge === null || String(rawAge).trim() === '') {
    if (required) {
      return { ok: false, error: 'Age is required.' };
    }
    return { ok: true, age: null };
  }
  const num = Number(rawAge);
  if (!Number.isInteger(num) || num < 13 || num > 120) {
    return { ok: false, error: 'Age must be a whole number between 13 and 120.' };
  }
  return { ok: true, age: num };
}

export function validateStrongPassword(password) {
  const raw = String(password || '');
  if (raw.length < 8) {
    return { ok: false, error: 'Password must be at least 8 characters long.' };
  }
  if (raw.length > 128) {
    return { ok: false, error: 'Password must be 128 characters or fewer.' };
  }
  if (!/[A-Z]/.test(raw) || !/[a-z]/.test(raw) || !/\d/.test(raw)) {
    return {
      ok: false,
      error: 'Password must include uppercase, lowercase, and at least one number.',
    };
  }
  return { ok: true, password: raw };
}

export function sanitizeAvatarUrl(rawUrl) {
  if (rawUrl === undefined || rawUrl === null) return null;
  const trimmed = String(rawUrl).trim();
  if (!trimmed) return '';
  if (trimmed.length > MAX_AVATAR_URL_CHARS) return null;
  if (/^https:\/\//i.test(trimmed)) return trimmed;
  if (/^data:image\/(?:png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+$/i.test(trimmed)) {
    return trimmed;
  }
  return null;
}

export function sanitizeOptionalPhone(rawPhone) {
  if (rawPhone === undefined || rawPhone === null) return undefined;
  const trimmed = String(rawPhone).trim();
  if (!trimmed) return '';
  if (!/^[+\d()\s-]{6,24}$/.test(trimmed)) return null;
  return trimmed.slice(0, 24);
}

export function sanitizeOptionalDob(rawDob) {
  if (rawDob === undefined || rawDob === null) return undefined;
  const trimmed = String(rawDob).trim();
  if (!trimmed) return '';
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) return null;
  return trimmed;
}

export function sanitizeOptionalGender(rawGender) {
  if (rawGender === undefined || rawGender === null) return undefined;
  const trimmed = String(rawGender).trim();
  if (!trimmed) return '';
  if (VALID_GENDERS.has(trimmed)) return trimmed;
  return trimmed.slice(0, 32);
}

export function sanitizeUserForClient(user) {
  if (!user) return null;
  const createdAt = user.createdAt || new Date().toISOString();
  return {
    id: user.id,
    fullName: user.fullName,
    displayName: user.fullName,
    email: user.email,
    age: user.age ?? null,
    avatarUrl: user.avatarUrl || '',
    phoneNumber: user.phoneNumber || '',
    dateOfBirth: user.dateOfBirth || '',
    gender: user.gender || '',
    emailVerified: Boolean(user.emailVerified),
    googleLinked: Boolean(user.googleSub),
    hasPassword: Boolean(user.passwordHash),
    authProviders: Array.isArray(user.authProviders) ? [...user.authProviders] : ['email'],
    primaryProvider: user.primaryProvider || (user.googleSub ? 'google' : 'email'),
    createdAt,
    joinedAt: createdAt,
    updatedAt: user.updatedAt || createdAt,
    lastLoginAt: user.lastLoginAt || createdAt,
    loginCount: Number(user.loginCount) || 1,
  };
}

export function createAuthService(options = {}) {
  const defaultPath = process.env.VERCEL
    ? path.join(os.tmpdir(), 'am-ai-auth.json')
    : path.resolve(options.baseDir || process.cwd(), 'data', 'am-ai-auth.json');

  let activeFilePath = options.filePath || defaultPath;
  let cachedDb = null;
  const fetchImpl = options.fetchImpl || globalThis.fetch;
  const nowFn = options.nowFn || (() => Date.now());

  function resolveGoogleClientIds() {
    const raw = [
      options.googleClientId,
      process.env.GOOGLE_OAUTH_CLIENT_ID,
      process.env.VITE_GOOGLE_CLIENT_ID,
      // Android project client_type 3 web client ID from google-services.json
      '481561285774-v7j0u5o412djb32912env6ar180ttlsh.apps.googleusercontent.com',
      '481561285774-fgr2d5atb0sbn1pclbtaimn22eirlr8a.apps.googleusercontent.com',
    ]
      .flatMap((entry) => String(entry || '').split(','))
      .map((entry) => entry.trim())
      .filter(Boolean);
    return Array.from(new Set(raw));
  }

  function resolvePrimaryWebGoogleClientId() {
    const configured = String(
      options.googleClientId ||
        process.env.GOOGLE_OAUTH_CLIENT_ID ||
        process.env.VITE_GOOGLE_CLIENT_ID ||
        ''
    ).trim();
    return configured;
  }

  function getSessionSecret(db) {
    const envSecret = String(options.sessionSecret || process.env.AUTH_SESSION_SECRET || '').trim();
    if (envSecret.length >= 16) return envSecret;
    return db.sessionSecret;
  }

  function loadDb() {
    if (cachedDb) return cachedDb;
    try {
      if (fs.existsSync(activeFilePath)) {
        const parsed = JSON.parse(fs.readFileSync(activeFilePath, 'utf8'));
        if (parsed && typeof parsed === 'object') {
          cachedDb = {
            sessionSecret:
              typeof parsed.sessionSecret === 'string' && parsed.sessionSecret.length >= 32
                ? parsed.sessionSecret
                : crypto.randomBytes(32).toString('hex'),
            users: Array.isArray(parsed.users) ? parsed.users : [],
            verificationChallenges: Array.isArray(parsed.verificationChallenges)
              ? parsed.verificationChallenges
              : [],
            resetChallenges: Array.isArray(parsed.resetChallenges) ? parsed.resetChallenges : [],
            revokedSessionIds:
              parsed.revokedSessionIds && typeof parsed.revokedSessionIds === 'object'
                ? parsed.revokedSessionIds
                : {},
            updatedAt: Number(parsed.updatedAt) || nowFn(),
          };
          return cachedDb;
        }
      }
    } catch {
      // Recover cleanly with fresh store if unreadable
    }
    cachedDb = createEmptyAuthDb();
    return cachedDb;
  }

  function persistDb(nextDb) {
    const now = nowFn();
    const cleanedRevoked = {};
    for (const [sid, exp] of Object.entries(nextDb.revokedSessionIds || {})) {
      if (Number(exp) > now) cleanedRevoked[sid] = Number(exp);
    }
    const payload = {
      ...nextDb,
      verificationChallenges: (nextDb.verificationChallenges || []).filter((c) => c.expiresAt > now),
      resetChallenges: (nextDb.resetChallenges || []).filter((c) => c.expiresAt > now),
      revokedSessionIds: cleanedRevoked,
      updatedAt: now,
    };

    const writeTo = (targetPath) => {
      fs.mkdirSync(path.dirname(targetPath), { recursive: true });
      const tmpPath = `${targetPath}.${process.pid}.${Date.now()}.tmp`;
      fs.writeFileSync(tmpPath, JSON.stringify(payload, null, 2), 'utf8');
      fs.renameSync(tmpPath, targetPath);
    };

    try {
      writeTo(activeFilePath);
      cachedDb = payload;
      return { ok: true };
    } catch (err) {
      const tmpFallback = path.join(os.tmpdir(), 'am-ai-auth.json');
      if (tmpFallback !== activeFilePath) {
        try {
          writeTo(tmpFallback);
          activeFilePath = tmpFallback;
          cachedDb = payload;
          return { ok: true };
        } catch (fallbackErr) {
          return { ok: false, error: fallbackErr?.message || 'Auth persistence error.' };
        }
      }
      return { ok: false, error: err?.message || 'Auth persistence error.' };
    }
  }

  function issueSessionToken(db, user, { rememberMe = true } = {}) {
    const iat = nowFn();
    const ttl = rememberMe ? REMEMBER_ME_TTL_MS : DEFAULT_TOKEN_TTL_MS;
    const exp = iat + ttl;
    const sid = crypto.randomUUID();
    const headerB64 = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'AM-JWT' })).toString(
      'base64url'
    );
    const payloadB64 = Buffer.from(
      JSON.stringify({
        uid: user.id,
        sid,
        iat,
        exp,
        rememberMe: Boolean(rememberMe),
        ver: Number(user.tokenVersion) || 1,
      })
    ).toString('base64url');
    const signingInput = `${headerB64}.${payloadB64}`;
    const sigB64 = crypto
      .createHmac('sha256', getSessionSecret(db))
      .update(signingInput)
      .digest('base64url');
    return {
      token: `${signingInput}.${sigB64}`,
      expiresAt: new Date(exp).toISOString(),
      sid,
    };
  }

  function verifySessionToken(rawToken) {
    const token = String(rawToken || '').trim();
    if (!token) return { ok: false, status: 401, error: 'Authentication token required.' };
    const parts = token.split('.');
    if (parts.length !== 3) {
      return { ok: false, status: 401, error: 'Malformed session token.' };
    }
    const [headerB64, payloadB64, sigB64] = parts;
    const db = loadDb();
    const expectedSigB64 = crypto
      .createHmac('sha256', getSessionSecret(db))
      .update(`${headerB64}.${payloadB64}`)
      .digest('base64url');

    const a = Buffer.from(sigB64);
    const b = Buffer.from(expectedSigB64);
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      return { ok: false, status: 401, error: 'Invalid session signature.' };
    }

    let claims;
    try {
      claims = JSON.parse(Buffer.from(payloadB64, 'base64url').toString('utf8'));
    } catch {
      return { ok: false, status: 401, error: 'Corrupted session payload.' };
    }

    const now = nowFn();
    if (!claims?.uid || !claims?.sid || !Number.isFinite(claims?.exp) || claims.exp <= now) {
      return { ok: false, status: 401, error: 'Session expired. Please sign in again.' };
    }

    if (db.revokedSessionIds && db.revokedSessionIds[claims.sid]) {
      return { ok: false, status: 401, error: 'Session has been signed out.' };
    }

    const user = db.users.find((u) => u.id === claims.uid);
    if (!user) {
      return { ok: false, status: 401, error: 'Account no longer exists.' };
    }
    if ((Number(user.tokenVersion) || 1) !== (Number(claims.ver) || 1)) {
      return { ok: false, status: 401, error: 'Session invalidated after security update.' };
    }

    return { ok: true, user, claims, db };
  }

  async function dispatchVerificationOrResetEmail({ toEmail, fullName, code, purpose }) {
    const resendKey = String(options.resendApiKey || process.env.RESEND_API_KEY || '').trim();
    const webhookUrl = String(
      options.mailerWebhookUrl || process.env.AUTH_MAIL_WEBHOOK_URL || ''
    ).trim();
    const fromEmail =
      String(process.env.AUTH_MAIL_FROM || '').trim() || 'AM AI Security <no-reply@amai.local>';
    const subject =
      purpose === 'verify'
        ? `Verify your AM AI account (Code: ${code})`
        : `Reset your AM AI password (Code: ${code})`;
    const textBody =
      purpose === 'verify'
        ? `Hello ${fullName},\n\nUse this 6-digit verification code to activate your AM AI account: ${code}\n\nThis code expires in 15 minutes.`
        : `Hello ${fullName},\n\nUse this 6-digit password reset code in AM AI: ${code}\n\nThis code expires in 15 minutes. If you did not request this, you can safely ignore this message.`;

    if (resendKey && typeof fetchImpl === 'function') {
      try {
        const res = await fetchImpl('https://api.resend.com/emails', {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${resendKey}`,
            'Content-Type': 'application/json',
          },
          body: JSON.stringify({
            from: fromEmail,
            to: [toEmail],
            subject,
            text: textBody,
          }),
        });
        if (res.ok) {
          return { delivery: 'mailer', sent: true };
        }
      } catch {
        // fall through to webhook / local preview reporting
      }
    }

    if (webhookUrl && typeof fetchImpl === 'function') {
      try {
        const res = await fetchImpl(webhookUrl, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ to: toEmail, subject, text: textBody, purpose, code }),
        });
        if (res.ok) {
          return { delivery: 'mailer', sent: true };
        }
      } catch {
        // fall through
      }
    }

    // No external email provider configured on this host: expose in-app verification notice
    return { delivery: 'in_app_preview', sent: false };
  }

  function isMailerConfigured() {
    return Boolean(
      String(options.resendApiKey || process.env.RESEND_API_KEY || '').trim() ||
        String(options.mailerWebhookUrl || process.env.AUTH_MAIL_WEBHOOK_URL || '').trim()
    );
  }

  async function verifyGoogleIdTokenWithGoogle(idToken) {
    if (typeof options.verifyGoogleIdTokenFn === 'function') {
      return options.verifyGoogleIdTokenFn(idToken);
    }
    const cleanToken = String(idToken || '').trim();
    if (!cleanToken) {
      return { ok: false, status: 400, error: 'Google ID token is required.' };
    }
    if (typeof fetchImpl !== 'function') {
      return { ok: false, status: 500, error: 'Server fetch implementation unavailable.' };
    }

    let response;
    try {
      const url = `https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(cleanToken)}`;
      response = await fetchImpl(url, { method: 'GET' });
    } catch {
      return { ok: false, status: 502, error: 'Unable to reach Google token verification service.' };
    }

    if (!response.ok) {
      return { ok: false, status: 401, error: 'Google token verification rejected this credential.' };
    }

    let payload;
    try {
      payload = await response.json();
    } catch {
      return { ok: false, status: 502, error: 'Invalid response from Google token verification.' };
    }

    const emailVerified = payload?.email_verified === true || payload?.email_verified === 'true';
    const sub = String(payload?.sub || '').trim();
    const emailCheck = validateEmailAddress(payload?.email);
    if (!sub || !emailCheck.ok || !emailVerified) {
      return {
        ok: false,
        status: 401,
        error: 'Google account must provide a verified email address.',
      };
    }

    const allowedClientIds = resolveGoogleClientIds();
    const tokenAud = String(payload?.aud || '').trim();
    const tokenAzp = String(payload?.azp || '').trim();
    if (
      allowedClientIds.length > 0 &&
      !allowedClientIds.includes(tokenAud) &&
      !allowedClientIds.includes(tokenAzp)
    ) {
      return {
        ok: false,
        status: 401,
        error: 'Google token audience does not match this AM AI application.',
      };
    }

    return {
      ok: true,
      sub,
      email: emailCheck.email,
      fullName:
        String(payload?.name || '')
          .replace(/\s+/g, ' ')
          .trim() || emailCheck.email.split('@')[0],
      avatarUrl: sanitizeAvatarUrl(payload?.picture) || '',
    };
  }

  return {
    getPublicConfig() {
      const googleClientId = resolvePrimaryWebGoogleClientId();
      return {
        ok: true,
        googleClientId,
        googleConfigured: Boolean(googleClientId),
        mailerConfigured: isMailerConfigured(),
        allowedGoogleAudiencesCount: resolveGoogleClientIds().length,
      };
    },

    authenticateToken(token) {
      return verifySessionToken(token);
    },

    async registerWithEmail(input = {}) {
      const nameCheck = validateFullName(input.fullName || input.displayName);
      if (!nameCheck.ok) return { ok: false, status: 400, error: nameCheck.error };

      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const ageCheck = validateAge(input.age, { required: true });
      if (!ageCheck.ok) return { ok: false, status: 400, error: ageCheck.error };

      const passwordCheck = validateStrongPassword(input.password);
      if (!passwordCheck.ok) return { ok: false, status: 400, error: passwordCheck.error };

      if (String(input.confirmPassword ?? '') !== passwordCheck.password) {
        return { ok: false, status: 400, error: 'Password and confirm password do not match.' };
      }

      const avatarUrl = sanitizeAvatarUrl(input.avatarUrl);
      if (input.avatarUrl && avatarUrl === null) {
        return {
          ok: false,
          status: 400,
          error: 'Profile picture must be a valid HTTPS URL or compact image upload.',
        };
      }

      const phoneNumber = sanitizeOptionalPhone(input.phoneNumber);
      if (phoneNumber === null) {
        return { ok: false, status: 400, error: 'Invalid phone number format.' };
      }

      const dateOfBirth = sanitizeOptionalDob(input.dateOfBirth);
      if (dateOfBirth === null) {
        return { ok: false, status: 400, error: 'Date of birth must use YYYY-MM-DD format.' };
      }

      const gender = sanitizeOptionalGender(input.gender);

      const db = loadDb();
      const existing = db.users.find((u) => u.email === emailCheck.email);
      if (existing) {
        if (!existing.emailVerified && existing.primaryProvider === 'email') {
          return {
            ok: false,
            status: 409,
            code: 'ACCOUNT_PENDING_VERIFICATION',
            error:
              'An account with this email already exists and awaits verification. Verify your email or resend code.',
          };
        }
        return {
          ok: false,
          status: 409,
          code: 'EMAIL_EXISTS',
          error: 'An AM AI account with this email already exists. Please sign in instead.',
        };
      }

      const nowIso = new Date(nowFn()).toISOString();
      const passwordHash = await hashPassword(passwordCheck.password);
      const user = {
        id: `usr_${crypto.randomUUID()}`,
        fullName: nameCheck.fullName,
        email: emailCheck.email,
        age: ageCheck.age,
        avatarUrl: avatarUrl || '',
        phoneNumber: phoneNumber || '',
        dateOfBirth: dateOfBirth || '',
        gender: gender || '',
        passwordHash,
        emailVerified: false,
        googleSub: null,
        authProviders: ['email'],
        primaryProvider: 'email',
        tokenVersion: 1,
        loginCount: 0,
        createdAt: nowIso,
        updatedAt: nowIso,
        lastLoginAt: nowIso,
      };

      const verificationCode = String(crypto.randomInt(100000, 999999));
      const challenge = {
        id: `ver_${crypto.randomUUID()}`,
        email: user.email,
        userId: user.id,
        codeHash: hashSha256(verificationCode),
        expiresAt: nowFn() + VERIFICATION_CODE_TTL_MS,
      };

      const nextDb = {
        ...db,
        users: [user, ...db.users],
        verificationChallenges: [
          challenge,
          ...db.verificationChallenges.filter((c) => c.email !== user.email),
        ],
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const mail = await dispatchVerificationOrResetEmail({
        toEmail: user.email,
        fullName: user.fullName,
        code: verificationCode,
        purpose: 'verify',
      });

      return {
        ok: true,
        status: 201,
        requiresVerification: true,
        email: user.email,
        verificationDelivery: mail.delivery,
        ...(mail.delivery === 'in_app_preview' ? { previewCode: verificationCode } : {}),
        message:
          mail.delivery === 'mailer'
            ? `Verification code sent to ${user.email}. Enter it to activate your AM AI account.`
            : 'Account created! Enter the verification code below to confirm your email and launch AM AI.',
      };
    },

    async resendVerification(input = {}) {
      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const db = loadDb();
      const user = db.users.find((u) => u.email === emailCheck.email);
      if (!user) {
        return { ok: false, status: 404, error: 'No pending account found for this email.' };
      }
      if (user.emailVerified) {
        return {
          ok: false,
          status: 400,
          error: 'This email address is already verified. Please sign in.',
        };
      }

      const verificationCode = String(crypto.randomInt(100000, 999999));
      const challenge = {
        id: `ver_${crypto.randomUUID()}`,
        email: user.email,
        userId: user.id,
        codeHash: hashSha256(verificationCode),
        expiresAt: nowFn() + VERIFICATION_CODE_TTL_MS,
      };
      const saved = persistDb({
        ...db,
        verificationChallenges: [
          challenge,
          ...db.verificationChallenges.filter((c) => c.email !== user.email),
        ],
      });
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const mail = await dispatchVerificationOrResetEmail({
        toEmail: user.email,
        fullName: user.fullName,
        code: verificationCode,
        purpose: 'verify',
      });

      return {
        ok: true,
        status: 200,
        email: user.email,
        verificationDelivery: mail.delivery,
        ...(mail.delivery === 'in_app_preview' ? { previewCode: verificationCode } : {}),
        message:
          mail.delivery === 'mailer'
            ? `A new verification code has been emailed to ${user.email}.`
            : 'A fresh verification code has been generated.',
      };
    },

    verifyEmailCode(input = {}) {
      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const code = String(input.code || '').trim();
      if (!/^\d{6}$/.test(code)) {
        return { ok: false, status: 400, error: 'Enter the 6-digit verification code.' };
      }

      const db = loadDb();
      const now = nowFn();
      const challenge = db.verificationChallenges.find(
        (c) => c.email === emailCheck.email && c.expiresAt > now
      );
      if (!challenge || challenge.codeHash !== hashSha256(code)) {
        return { ok: false, status: 400, error: 'Invalid or expired verification code.' };
      }

      const userIdx = db.users.findIndex((u) => u.id === challenge.userId);
      if (userIdx === -1) {
        return { ok: false, status: 404, error: 'Account not found.' };
      }

      const nowIso = new Date(now).toISOString();
      const existingUser = db.users[userIdx];
      const isNewUser = !existingUser.emailVerified && Number(existingUser.loginCount || 0) === 0;
      const updatedUser = {
        ...existingUser,
        emailVerified: true,
        loginCount: Number(existingUser.loginCount || 0) + 1,
        lastLoginAt: nowIso,
        updatedAt: nowIso,
      };
      const users = db.users.map((u, idx) => (idx === userIdx ? updatedUser : u));
      const nextDb = {
        ...db,
        users,
        verificationChallenges: db.verificationChallenges.filter((c) => c.email !== emailCheck.email),
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const session = issueSessionToken(nextDb, updatedUser, {
        rememberMe: input.rememberMe !== false,
      });

      return {
        ok: true,
        status: 200,
        isNewUser,
        token: session.token,
        expiresAt: session.expiresAt,
        user: sanitizeUserForClient(updatedUser),
      };
    },

    async loginWithEmail(input = {}) {
      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const password = String(input.password || '');
      if (!password) return { ok: false, status: 400, error: 'Password is required.' };

      const db = loadDb();
      const user = db.users.find((u) => u.email === emailCheck.email);
      if (!user) {
        return { ok: false, status: 401, error: 'Invalid email address or password.' };
      }
      if (!user.passwordHash) {
        return {
          ok: false,
          status: 400,
          code: 'GOOGLE_ONLY_ACCOUNT',
          error:
            'This account uses Google Sign-In. Click Continue with Google, then add a password in Profile if desired.',
        };
      }

      const valid = await verifyPassword(password, user.passwordHash);
      if (!valid) {
        return { ok: false, status: 401, error: 'Invalid email address or password.' };
      }

      if (!user.emailVerified) {
        return {
          ok: false,
          status: 403,
          code: 'EMAIL_NOT_VERIFIED',
          email: user.email,
          error: 'Please verify your email address with the 6-digit code before signing in.',
        };
      }

      const nowIso = new Date(nowFn()).toISOString();
      const updatedUser = {
        ...user,
        loginCount: Number(user.loginCount || 0) + 1,
        lastLoginAt: nowIso,
        updatedAt: nowIso,
      };
      const nextDb = {
        ...db,
        users: db.users.map((u) => (u.id === user.id ? updatedUser : u)),
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const session = issueSessionToken(nextDb, updatedUser, {
        rememberMe: input.rememberMe !== false,
      });

      return {
        ok: true,
        status: 200,
        isNewUser: false,
        token: session.token,
        expiresAt: session.expiresAt,
        user: sanitizeUserForClient(updatedUser),
      };
    },

    async forgotPassword(input = {}) {
      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const db = loadDb();
      const user = db.users.find((u) => u.email === emailCheck.email);
      if (!user) {
        // Avoid account enumeration when mailer is active
        if (isMailerConfigured()) {
          return {
            ok: true,
            status: 200,
            verificationDelivery: 'mailer',
            message: 'If an AM AI account exists for that email, a password reset code has been sent.',
          };
        }
        return { ok: false, status: 404, error: 'No AM AI account found with that email address.' };
      }

      const resetCode = String(crypto.randomInt(100000, 999999));
      const challenge = {
        id: `rst_${crypto.randomUUID()}`,
        email: user.email,
        userId: user.id,
        codeHash: hashSha256(resetCode),
        expiresAt: nowFn() + VERIFICATION_CODE_TTL_MS,
      };

      const saved = persistDb({
        ...db,
        resetChallenges: [
          challenge,
          ...db.resetChallenges.filter((c) => c.email !== user.email),
        ],
      });
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const mail = await dispatchVerificationOrResetEmail({
        toEmail: user.email,
        fullName: user.fullName,
        code: resetCode,
        purpose: 'reset',
      });

      return {
        ok: true,
        status: 200,
        email: user.email,
        verificationDelivery: mail.delivery,
        ...(mail.delivery === 'in_app_preview' ? { previewCode: resetCode } : {}),
        message:
          mail.delivery === 'mailer'
            ? `Password reset code sent to ${user.email}.`
            : 'Password reset code generated. Enter it below to choose a new password.',
      };
    },

    async resetPassword(input = {}) {
      const emailCheck = validateEmailAddress(input.email);
      if (!emailCheck.ok) return { ok: false, status: 400, error: emailCheck.error };

      const code = String(input.code || '').trim();
      if (!/^\d{6}$/.test(code)) {
        return { ok: false, status: 400, error: 'Enter the 6-digit password reset code.' };
      }

      const passwordCheck = validateStrongPassword(input.newPassword);
      if (!passwordCheck.ok) return { ok: false, status: 400, error: passwordCheck.error };
      if (String(input.confirmPassword ?? '') !== passwordCheck.password) {
        return { ok: false, status: 400, error: 'New password and confirm password do not match.' };
      }

      const db = loadDb();
      const now = nowFn();
      const challenge = db.resetChallenges.find(
        (c) => c.email === emailCheck.email && c.expiresAt > now
      );
      if (!challenge || challenge.codeHash !== hashSha256(code)) {
        return { ok: false, status: 400, error: 'Invalid or expired password reset code.' };
      }

      const user = db.users.find((u) => u.id === challenge.userId);
      if (!user) return { ok: false, status: 404, error: 'Account not found.' };

      const newHash = await hashPassword(passwordCheck.password);
      const nowIso = new Date(now).toISOString();
      const providers = Array.from(new Set([...(user.authProviders || []), 'email']));
      const updatedUser = {
        ...user,
        passwordHash: newHash,
        emailVerified: true,
        authProviders: providers,
        tokenVersion: (Number(user.tokenVersion) || 1) + 1,
        updatedAt: nowIso,
      };
      const nextDb = {
        ...db,
        users: db.users.map((u) => (u.id === user.id ? updatedUser : u)),
        resetChallenges: db.resetChallenges.filter((c) => c.email !== emailCheck.email),
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      return {
        ok: true,
        status: 200,
        message: 'Password updated successfully. You can now sign in with your new password.',
      };
    },

    async signInWithGoogle(input = {}) {
      const verified = await verifyGoogleIdTokenWithGoogle(input.idToken);
      if (!verified.ok) return verified;

      const db = loadDb();
      const nowIso = new Date(nowFn()).toISOString();

      let user = db.users.find((u) => u.googleSub === verified.sub);
      let isNewUser = false;

      if (!user) {
        const sameEmailUser = db.users.find((u) => u.email === verified.email);
        if (sameEmailUser) {
          if (!sameEmailUser.emailVerified) {
            // Never auto-merge into an unverified email account (prevents account pre-hijack)
            return {
              ok: false,
              status: 409,
              code: 'EMAIL_EXISTS_UNVERIFIED',
              error:
                'An unverified email account exists with this address. Sign in and verify email ownership first.',
            };
          }
          const providers = Array.from(new Set([...(sameEmailUser.authProviders || []), 'google']));
          user = {
            ...sameEmailUser,
            googleSub: verified.sub,
            avatarUrl: sameEmailUser.avatarUrl || verified.avatarUrl || '',
            authProviders: providers,
            loginCount: Number(sameEmailUser.loginCount || 0) + 1,
            lastLoginAt: nowIso,
            updatedAt: nowIso,
          };
        } else {
          isNewUser = true;
          user = {
            id: `usr_${crypto.randomUUID()}`,
            fullName: verified.fullName,
            email: verified.email,
            age: null,
            avatarUrl: verified.avatarUrl || '',
            phoneNumber: '',
            dateOfBirth: '',
            gender: '',
            passwordHash: null,
            emailVerified: true,
            googleSub: verified.sub,
            authProviders: ['google'],
            primaryProvider: 'google',
            tokenVersion: 1,
            loginCount: 1,
            createdAt: nowIso,
            updatedAt: nowIso,
            lastLoginAt: nowIso,
          };
        }
      } else {
        user = {
          ...user,
          avatarUrl: user.avatarUrl || verified.avatarUrl || '',
          loginCount: Number(user.loginCount || 0) + 1,
          lastLoginAt: nowIso,
          updatedAt: nowIso,
        };
      }

      const existsInDb = db.users.some((u) => u.id === user.id);
      const nextUsers = existsInDb
        ? db.users.map((u) => (u.id === user.id ? user : u))
        : [user, ...db.users];

      const nextDb = { ...db, users: nextUsers };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      const session = issueSessionToken(nextDb, user, {
        rememberMe: input.rememberMe !== false,
      });

      return {
        ok: true,
        status: 200,
        isNewUser,
        token: session.token,
        expiresAt: session.expiresAt,
        user: sanitizeUserForClient(user),
      };
    },

    updateProfile(token, updates = {}) {
      const auth = verifySessionToken(token);
      if (!auth.ok) return auth;

      const { user, db } = auth;
      const next = { ...user };

      if (updates.fullName !== undefined || updates.displayName !== undefined) {
        const nameCheck = validateFullName(updates.fullName ?? updates.displayName);
        if (!nameCheck.ok) return { ok: false, status: 400, error: nameCheck.error };
        next.fullName = nameCheck.fullName;
      }

      if (updates.age !== undefined) {
        const ageCheck = validateAge(updates.age, { required: false });
        if (!ageCheck.ok) return { ok: false, status: 400, error: ageCheck.error };
        next.age = ageCheck.age;
      }

      if (updates.avatarUrl !== undefined) {
        const sanitizedAvatar = sanitizeAvatarUrl(updates.avatarUrl);
        if (sanitizedAvatar === null) {
          return {
            ok: false,
            status: 400,
            error: 'Profile picture must be an HTTPS image URL or valid image upload.',
          };
        }
        next.avatarUrl = sanitizedAvatar;
      }

      if (updates.phoneNumber !== undefined) {
        const cleanPhone = sanitizeOptionalPhone(updates.phoneNumber);
        if (cleanPhone === null) {
          return { ok: false, status: 400, error: 'Invalid phone number format.' };
        }
        next.phoneNumber = cleanPhone;
      }

      if (updates.dateOfBirth !== undefined) {
        const cleanDob = sanitizeOptionalDob(updates.dateOfBirth);
        if (cleanDob === null) {
          return { ok: false, status: 400, error: 'Date of birth must use YYYY-MM-DD format.' };
        }
        next.dateOfBirth = cleanDob;
      }

      if (updates.gender !== undefined) {
        next.gender = sanitizeOptionalGender(updates.gender) || '';
      }

      next.updatedAt = new Date(nowFn()).toISOString();
      const nextDb = {
        ...db,
        users: db.users.map((u) => (u.id === user.id ? next : u)),
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      return {
        ok: true,
        status: 200,
        user: sanitizeUserForClient(next),
      };
    },

    async linkGoogleAccount(token, input = {}) {
      const auth = verifySessionToken(token);
      if (!auth.ok) return auth;
      const verified = await verifyGoogleIdTokenWithGoogle(input.idToken);
      if (!verified.ok) return verified;

      const { user, db } = auth;
      const conflict = db.users.find((u) => u.googleSub === verified.sub && u.id !== user.id);
      if (conflict) {
        return {
          ok: false,
          status: 409,
          error: 'This Google account is already linked to another AM AI user.',
        };
      }
      if (verified.email !== user.email) {
        return {
          ok: false,
          status: 400,
          error: `Sign in with Google using ${user.email} to link your accounts securely.`,
        };
      }

      const nextUser = {
        ...user,
        googleSub: verified.sub,
        emailVerified: true,
        avatarUrl: user.avatarUrl || verified.avatarUrl || '',
        authProviders: Array.from(new Set([...(user.authProviders || []), 'google'])),
        updatedAt: new Date(nowFn()).toISOString(),
      };
      const saved = persistDb({
        ...db,
        users: db.users.map((u) => (u.id === user.id ? nextUser : u)),
      });
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };
      return { ok: true, status: 200, user: sanitizeUserForClient(nextUser) };
    },

    async linkEmailPassword(token, input = {}) {
      const auth = verifySessionToken(token);
      if (!auth.ok) return auth;
      const passwordCheck = validateStrongPassword(input.password);
      if (!passwordCheck.ok) return { ok: false, status: 400, error: passwordCheck.error };
      if (String(input.confirmPassword ?? '') !== passwordCheck.password) {
        return { ok: false, status: 400, error: 'Password and confirm password do not match.' };
      }

      const { user, db } = auth;
      const passwordHash = await hashPassword(passwordCheck.password);
      const nextUser = {
        ...user,
        passwordHash,
        authProviders: Array.from(new Set([...(user.authProviders || []), 'email'])),
        updatedAt: new Date(nowFn()).toISOString(),
      };
      const saved = persistDb({
        ...db,
        users: db.users.map((u) => (u.id === user.id ? nextUser : u)),
      });
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };
      return { ok: true, status: 200, user: sanitizeUserForClient(nextUser) };
    },

    logoutSession(token) {
      const auth = verifySessionToken(token);
      if (!auth.ok) {
        return { ok: true, status: 200, message: 'Signed out cleanly.' };
      }
      const { claims, db } = auth;
      const nextDb = {
        ...db,
        revokedSessionIds: {
          ...(db.revokedSessionIds || {}),
          [claims.sid]: claims.exp,
        },
      };
      persistDb(nextDb);
      return { ok: true, status: 200, message: 'Signed out cleanly.' };
    },

    async deleteAccount(token, input = {}) {
      const auth = verifySessionToken(token);
      if (!auth.ok) return auth;
      const { user, claims, db } = auth;

      if (user.passwordHash && user.primaryProvider === 'email') {
        const providedPassword = String(input.password || '');
        if (!providedPassword) {
          return {
            ok: false,
            status: 400,
            error: 'Enter your current password to confirm account deletion.',
          };
        }
        const matches = await verifyPassword(providedPassword, user.passwordHash);
        if (!matches) {
          return { ok: false, status: 401, error: 'Incorrect password.' };
        }
      }

      const nextDb = {
        ...db,
        users: db.users.filter((u) => u.id !== user.id),
        verificationChallenges: db.verificationChallenges.filter((c) => c.userId !== user.id),
        resetChallenges: db.resetChallenges.filter((c) => c.userId !== user.id),
        revokedSessionIds: {
          ...(db.revokedSessionIds || {}),
          [claims.sid]: claims.exp,
        },
      };
      const saved = persistDb(nextDb);
      if (!saved.ok) return { ok: false, status: 500, error: saved.error };

      return { ok: true, status: 200, deletedUserId: user.id, message: 'Account deleted cleanly.' };
    },
  };
}
