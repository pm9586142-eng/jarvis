import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const PAIRING_TTL_MS = 5 * 60 * 1000;
const SESSION_IDLE_TTL_MS = 12 * 60 * 60 * 1000;

function constantTimeTokenEquals(expected, provided) {
  if (typeof expected !== 'string' || typeof provided !== 'string') return false;
  if (!expected || !provided) return false;
  const a = Buffer.from(expected, 'utf8');
  const b = Buffer.from(provided, 'utf8');
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

function generatePairingCode() {
  const n = crypto.randomInt(100000, 1000000);
  return String(n);
}

function generateSecureToken() {
  return crypto.randomBytes(24).toString('hex');
}

function writeSseEvent(res, eventName, payload) {
  if (!res || res.writableEnded || res.destroyed) return false;
  try {
    res.write(`event: ${eventName}\n`);
    res.write(`data: ${JSON.stringify(payload)}\n\n`);
    return true;
  } catch {
    return false;
  }
}

export function createPhoneBridgeStore({ storageFile = '' } = {}) {
  const sessions = new Map();
  const pairingCodeToSessionId = new Map();

  function saveToDisk() {
    if (!storageFile) return;
    try {
      const list = [];
      for (const s of sessions.values()) {
        list.push({
          sessionId: s.sessionId,
          pairingCode: s.pairingCode,
          hostLabel: s.hostLabel,
          hostToken: s.hostToken,
          deviceToken: s.deviceToken,
          claimed: s.claimed,
          hostClaimed: s.hostClaimed,
          connected: false,
          deviceName: s.deviceName,
          deviceModel: s.deviceModel,
          androidVersion: s.androidVersion,
          mirroringActive: false,
          accessibilityEnabled: s.accessibilityEnabled,
          batteryPercent: s.batteryPercent,
          batteryCharging: s.batteryCharging,
          capabilities: s.capabilities,
          createdAt: s.createdAt,
          expiresAt: s.expiresAt,
          lastSeenAt: s.lastSeenAt,
          lastError: s.lastError,
          qrPayload: s.qrPayload,
        });
      }
      const dir = path.dirname(storageFile);
      if (!fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
      fs.writeFileSync(storageFile, JSON.stringify(list, null, 2), 'utf8');
    } catch {}
  }

  function loadFromDisk() {
    if (!storageFile || !fs.existsSync(storageFile)) return;
    try {
      const raw = fs.readFileSync(storageFile, 'utf8');
      const parsed = JSON.parse(raw);
      if (!Array.isArray(parsed)) return;
      const now = Date.now();
      for (const item of parsed) {
        if (!item.sessionId || !item.pairingCode) continue;
        if (!item.claimed && now > item.expiresAt) continue;
        if (item.claimed && now - item.lastSeenAt > SESSION_IDLE_TTL_MS) continue;
        const s = {
          ...item,
          connected: false,
          mirroringActive: false,
          pendingCommands: new Map(),
          queuedDeviceCommands: [],
          deviceDisconnectTimer: null,
          hostSubscribers: new Set(),
          deviceSubscribers: new Set(),
        };
        sessions.set(s.sessionId, s);
        pairingCodeToSessionId.set(s.pairingCode, s.sessionId);
      }
    } catch {}
  }

  loadFromDisk();

  function clearDeviceDisconnectTimer(session) {
    if (session?.deviceDisconnectTimer) {
      clearTimeout(session.deviceDisconnectTimer);
      session.deviceDisconnectTimer = null;
    }
  }

  function cleanupExpired() {
    const now = Date.now();
    for (const [id, session] of sessions.entries()) {
      if (!session.claimed && now > session.expiresAt) {
        clearDeviceDisconnectTimer(session);
        pairingCodeToSessionId.delete(session.pairingCode);
        closeSessionSubscribers(session, 'expired');
        sessions.delete(id);
      } else if (session.claimed && now - session.lastSeenAt > SESSION_IDLE_TTL_MS) {
        clearDeviceDisconnectTimer(session);
        pairingCodeToSessionId.delete(session.pairingCode);
        closeSessionSubscribers(session, 'expired');
        sessions.delete(id);
      }
    }
  }

  function closeSessionSubscribers(session, reason = 'disconnected') {
    clearDeviceDisconnectTimer(session);
    for (const res of session.hostSubscribers) {
      writeSseEvent(res, 'session-disconnected', { sessionId: session.sessionId, reason });
      try {
        res.end();
      } catch {}
    }
    for (const res of session.deviceSubscribers) {
      writeSseEvent(res, 'session-disconnected', { sessionId: session.sessionId, reason });
      try {
        res.end();
      } catch {}
    }
    session.hostSubscribers.clear();
    session.deviceSubscribers.clear();
  }

  function broadcastToRole(session, targetRole, eventName, payload) {
    const set = targetRole === 'host' ? session.hostSubscribers : session.deviceSubscribers;
    for (const res of Array.from(set)) {
      const ok = writeSseEvent(res, eventName, payload);
      if (!ok) {
        set.delete(res);
      }
    }
  }

  function getPublicSessionSummary(session) {
    return {
      sessionId: session.sessionId,
      pairingCode: session.pairingCode,
      claimed: session.claimed,
      connected: session.connected,
      deviceName: session.deviceName,
      deviceModel: session.deviceModel,
      androidVersion: session.androidVersion,
      mirroringActive: session.mirroringActive,
      accessibilityEnabled: session.accessibilityEnabled,
      batteryPercent: session.batteryPercent !== undefined ? session.batteryPercent : null,
      batteryCharging: Boolean(session.batteryCharging),
      capabilities: session.capabilities,
      createdAt: session.createdAt,
      expiresAt: session.expiresAt,
      lastSeenAt: session.lastSeenAt,
      lastError: session.lastError,
    };
  }

  function createPairingSession({ hostLabel = 'AM AI Desktop', baseUrl = '' } = {}) {
    cleanupExpired();

    // Invalidate old unclaimed pairing sessions to prevent stale codes, without touching active phones
    for (const [id, s] of sessions.entries()) {
      if (!s.claimed) {
        pairingCodeToSessionId.delete(s.pairingCode);
        closeSessionSubscribers(s, 'replaced_by_new_pairing');
        sessions.delete(id);
      }
    }

    const sessionId = crypto.randomUUID();
    let pairingCode = generatePairingCode();
    while (pairingCodeToSessionId.has(pairingCode)) {
      pairingCode = generatePairingCode();
    }

    const hostToken = generateSecureToken();
    const deviceToken = generateSecureToken();
    const now = Date.now();
    const expiresAt = now + PAIRING_TTL_MS;

    const qrPayload = JSON.stringify({
      type: 'AM_AI_PHONE_PAIR',
      version: 1,
      sessionId,
      pairingCode,
      baseUrl: baseUrl || undefined,
      expiresAt,
    });

    const session = {
      sessionId,
      pairingCode,
      hostLabel: String(hostLabel || 'AM AI Desktop').slice(0, 80),
      hostToken,
      deviceToken,
      claimed: false,
      hostClaimed: true,
      connected: false,
      deviceName: null,
      deviceModel: null,
      androidVersion: null,
      mirroringActive: false,
      accessibilityEnabled: false,
      batteryPercent: null,
      batteryCharging: false,
      capabilities: {
        mediaProjection: true,
        accessibility: false,
        appLauncher: true,
      },
      createdAt: now,
      expiresAt,
      lastSeenAt: now,
      lastError: null,
      qrPayload,
      pendingCommands: new Map(),
      queuedDeviceCommands: [],
      deviceDisconnectTimer: null,
      hostSubscribers: new Set(),
      deviceSubscribers: new Set(),
    };

    sessions.set(sessionId, session);
    pairingCodeToSessionId.set(pairingCode, sessionId);
    saveToDisk();

    return {
      sessionId,
      pairingCode,
      hostToken,
      qrPayload,
      expiresAt,
      session: getPublicSessionSummary(session),
    };
  }

  function connectWithPairingCode({
    pairingCode,
    sessionId,
    hostLabel = 'AM AI Desktop',
    baseUrl = '',
    existingHostToken = '',
  } = {}) {
    cleanupExpired();

    const cleanCode = String(pairingCode || '').replace(/\s+/g, '').trim();
    if (!/^\d{6}$/.test(cleanCode)) {
      return {
        ok: false,
        status: 400,
        code: 'INVALID_PAIRING_CODE',
        error: 'Enter a valid 6-digit pairing code.',
      };
    }

    const resolvedId = sessionId || pairingCodeToSessionId.get(cleanCode);
    const existing = resolvedId ? sessions.get(resolvedId) : null;

    if (existing) {
      if (existing.pairingCode !== cleanCode) {
        return {
          ok: false,
          status: 403,
          code: 'PAIRING_CODE_MISMATCH',
          error: 'Pairing code does not match the target session.',
        };
      }

      const sameHost = constantTimeTokenEquals(existing.hostToken, existingHostToken);
      if (!sameHost) {
        return {
          ok: false,
          status: 409,
          code: 'HOST_OWNERSHIP_REQUIRED',
          error:
            'This pairing code is already bound to another active host session. Open your original tab or reset pairing to generate a fresh code.',
        };
      }

      existing.hostClaimed = true;
      existing.hostLabel = String(hostLabel || existing.hostLabel || 'AM AI Desktop').slice(0, 80);
      existing.lastSeenAt = Date.now();
      if (baseUrl) {
        existing.qrPayload = JSON.stringify({
          type: 'AM_AI_PHONE_PAIR',
          version: 1,
          sessionId: existing.sessionId,
          pairingCode: existing.pairingCode,
          baseUrl,
          expiresAt: existing.expiresAt,
        });
      }
      saveToDisk();
      return {
        ok: true,
        mode: existing.claimed ? 'connected_existing_phone' : 'resumed_session',
        sessionId: existing.sessionId,
        pairingCode: existing.pairingCode,
        hostToken: existing.hostToken,
        qrPayload: existing.qrPayload,
        expiresAt: existing.expiresAt,
        session: getPublicSessionSummary(existing),
      };
    }

    const newSessionId = crypto.randomUUID();
    const hostToken = generateSecureToken();
    const deviceToken = generateSecureToken();
    const now = Date.now();
    const expiresAt = now + PAIRING_TTL_MS;

    const qrPayload = JSON.stringify({
      type: 'AM_AI_PHONE_PAIR',
      version: 1,
      sessionId: newSessionId,
      pairingCode: cleanCode,
      baseUrl: baseUrl || undefined,
      expiresAt,
    });

    const session = {
      sessionId: newSessionId,
      pairingCode: cleanCode,
      hostLabel: String(hostLabel || 'AM AI Desktop').slice(0, 80),
      hostToken,
      deviceToken,
      claimed: false,
      hostClaimed: true,
      connected: false,
      deviceName: null,
      deviceModel: null,
      androidVersion: null,
      mirroringActive: false,
      accessibilityEnabled: false,
      batteryPercent: null,
      batteryCharging: false,
      capabilities: {
        mediaProjection: true,
        accessibility: false,
        appLauncher: true,
      },
      createdAt: now,
      expiresAt,
      lastSeenAt: now,
      lastError: null,
      qrPayload,
      pendingCommands: new Map(),
      queuedDeviceCommands: [],
      deviceDisconnectTimer: null,
      hostSubscribers: new Set(),
      deviceSubscribers: new Set(),
    };

    sessions.set(newSessionId, session);
    pairingCodeToSessionId.set(cleanCode, newSessionId);
    saveToDisk();

    return {
      ok: true,
      mode: 'created_with_code',
      sessionId: newSessionId,
      pairingCode: cleanCode,
      hostToken,
      qrPayload,
      expiresAt,
      session: getPublicSessionSummary(session),
    };
  }

  function claimPairingSession({
    pairingCode,
    sessionId,
    deviceName = 'Android Phone',
    deviceModel = 'Android Device',
    androidVersion = '',
    accessibilityEnabled = false,
    capabilities = {},
    reconnectDeviceToken = '',
  } = {}) {
    cleanupExpired();

    const cleanCode = String(pairingCode || '').replace(/\s+/g, '').trim();
    const resolvedId = sessionId || pairingCodeToSessionId.get(cleanCode);
    const session = resolvedId ? sessions.get(resolvedId) : null;

    if (!session) {
      return { ok: false, status: 404, code: 'PAIRING_NOT_FOUND', error: 'Invalid or expired pairing code.' };
    }

    if (cleanCode && session.pairingCode !== cleanCode) {
      return { ok: false, status: 403, code: 'PAIRING_CODE_MISMATCH', error: 'Pairing code does not match.' };
    }

    if (session.claimed) {
      const canReconnect = constantTimeTokenEquals(session.deviceToken, reconnectDeviceToken);
      if (!canReconnect) {
        return {
          ok: false,
          status: 409,
          code: 'PAIRING_ALREADY_CLAIMED',
          error: 'Pairing code was already claimed. Create a fresh pairing code.',
        };
      }
    } else if (Date.now() > session.expiresAt) {
      return { ok: false, status: 410, code: 'PAIRING_EXPIRED', error: 'Pairing code expired.' };
    }

    session.claimed = true;
    session.connected = true;
    session.deviceName = String(deviceName || 'Android Phone').slice(0, 80);
    session.deviceModel = String(deviceModel || 'Android Device').slice(0, 80);
    session.androidVersion = String(androidVersion || '').slice(0, 32);
    session.accessibilityEnabled = Boolean(accessibilityEnabled);
    session.capabilities = {
      mediaProjection: capabilities?.mediaProjection !== false,
      accessibility: Boolean(accessibilityEnabled || capabilities?.accessibility),
      appLauncher: capabilities?.appLauncher !== false,
    };
    session.lastSeenAt = Date.now();
    session.lastError = null;

    const summary = getPublicSessionSummary(session);
    broadcastToRole(session, 'host', 'phone-connected', summary);
    saveToDisk();

    return {
      ok: true,
      sessionId: session.sessionId,
      deviceToken: session.deviceToken,
      session: summary,
    };
  }

  function authenticateRequest(sessionId, token) {
    cleanupExpired();
    const session = sessions.get(sessionId);
    if (!session) return { ok: false, status: 404, error: 'Phone bridge session not found.' };

    if (constantTimeTokenEquals(session.hostToken, token)) {
      return { ok: true, role: 'host', session };
    }
    if (constantTimeTokenEquals(session.deviceToken, token)) {
      clearDeviceDisconnectTimer(session);
      session.lastSeenAt = Date.now();
      session.connected = true;
      return { ok: true, role: 'device', session };
    }
    return { ok: false, status: 401, error: 'Unauthorized phone bridge token.' };
  }

  function scheduleDeviceDisconnectCheck(session) {
    if (session.deviceSubscribers.size > 0) return;
    clearDeviceDisconnectTimer(session);
    const timer = setTimeout(() => {
      session.deviceDisconnectTimer = null;
      if (!sessions.has(session.sessionId)) return;
      if (session.deviceSubscribers.size === 0) {
        session.connected = false;
        session.mirroringActive = false;
        const summary = getPublicSessionSummary(session);
        broadcastToRole(session, 'host', 'mirror-state', summary);
        saveToDisk();
      }
    }, 6000);
    timer.unref?.();
    session.deviceDisconnectTimer = timer;
  }

  function subscribeSse(session, role, res) {
    res.status(200);
    res.setHeader('Content-Type', 'text/event-stream; charset=utf-8');
    res.setHeader('Cache-Control', 'no-cache, no-transform');
    res.setHeader('Connection', 'keep-alive');
    res.setHeader('X-Accel-Buffering', 'no');
    if (typeof res.flushHeaders === 'function') res.flushHeaders();

    const targetSet = role === 'host' ? session.hostSubscribers : session.deviceSubscribers;
    targetSet.add(res);
    session.lastSeenAt = Date.now();

    if (role === 'device') {
      clearDeviceDisconnectTimer(session);
      session.connected = true;
      broadcastToRole(session, 'host', 'phone-connected', getPublicSessionSummary(session));
    }

    writeSseEvent(res, 'session-state', getPublicSessionSummary(session));

    if (role === 'device' && Array.isArray(session.queuedDeviceCommands) && session.queuedDeviceCommands.length > 0) {
      const now = Date.now();
      const queued = session.queuedDeviceCommands.splice(0, session.queuedDeviceCommands.length);
      for (const cmd of queued) {
        if (now - (cmd.createdAt || 0) <= 15_000) {
          writeSseEvent(res, 'phone-command', cmd);
        }
      }
    }

    const heartbeat = setInterval(() => {
      const ok = writeSseEvent(res, 'heartbeat', { ts: Date.now() });
      if (!ok) {
        clearInterval(heartbeat);
        targetSet.delete(res);
        if (role === 'device' && session.deviceSubscribers.size === 0) {
          scheduleDeviceDisconnectCheck(session);
        }
      }
    }, 20_000);

    return () => {
      clearInterval(heartbeat);
      targetSet.delete(res);
      if (role === 'device' && session.deviceSubscribers.size === 0) {
        scheduleDeviceDisconnectCheck(session);
      }
    };
  }

  function relaySignal(session, fromRole, signal) {
    session.lastSeenAt = Date.now();
    const targetRole = fromRole === 'host' ? 'device' : 'host';
    const payload = {
      fromRole,
      type: signal?.type,
      sdp: signal?.sdp,
      candidate: signal?.candidate,
      ts: Date.now(),
    };
    broadcastToRole(session, targetRole, 'webrtc-signal', payload);
    return { ok: true, relayedTo: targetRole };
  }

  function dispatchCommand(session, { intent, entity, displayName, rawText, requestId, confirmed, meta } = {}) {
    session.lastSeenAt = Date.now();
    if (!session.claimed) {
      return {
        ok: false,
        status: 409,
        code: 'PHONE_NOT_PAIRED',
        error: 'No Android phone has claimed this pairing session yet.',
      };
    }

    const id = requestId || crypto.randomUUID();
    const safeMeta =
      meta && typeof meta === 'object' && !Array.isArray(meta) ? meta : undefined;
    const command = {
      requestId: id,
      intent: String(intent || ''),
      entity: entity || null,
      displayName: displayName || null,
      rawText: String(rawText || ''),
      ...(typeof confirmed === 'boolean' ? { confirmed } : {}),
      ...(safeMeta ? { meta: safeMeta } : {}),
      createdAt: Date.now(),
      status: 'dispatched',
    };
    session.pendingCommands.set(id, command);

    if (session.deviceSubscribers.size === 0) {
      session.queuedDeviceCommands = (session.queuedDeviceCommands || []).slice(-9);
      session.queuedDeviceCommands.push(command);
    } else {
      broadcastToRole(session, 'device', 'phone-command', command);
    }
    return {
      ok: true,
      requestId: id,
      deliveredSubscribers: session.deviceSubscribers.size,
    };
  }

  function reportCommandResult(
    session,
    { requestId, ok, message, missingPermission, code, requiresConfirmation, confirmationPrompt, clipboardText } = {}
  ) {
    session.lastSeenAt = Date.now();
    const hasClipboard = typeof clipboardText === 'string';
    const result = {
      requestId: requestId || '',
      ok: Boolean(ok),
      message: String(message || ''),
      missingPermission: missingPermission || null,
      code: code || null,
      requiresConfirmation: Boolean(requiresConfirmation),
      confirmationPrompt: confirmationPrompt ? String(confirmationPrompt) : null,
      ...(hasClipboard ? { clipboardText: clipboardText.slice(0, 16384) } : {}),
      ts: Date.now(),
    };
    if (requestId && session.pendingCommands.has(requestId)) {
      session.pendingCommands.set(requestId, {
        ...session.pendingCommands.get(requestId),
        status: ok ? 'completed' : 'failed',
        result,
      });
    }
    broadcastToRole(session, 'host', 'phone-command-result', result);
    return { ok: true };
  }

  function updateDeviceState(session, partial = {}) {
    session.lastSeenAt = Date.now();
    if (typeof partial.mirroringActive === 'boolean') {
      session.mirroringActive = partial.mirroringActive;
    }
    if (typeof partial.accessibilityEnabled === 'boolean') {
      session.accessibilityEnabled = partial.accessibilityEnabled;
      session.capabilities.accessibility = partial.accessibilityEnabled;
    }
    if (typeof partial.deviceName === 'string' && partial.deviceName.trim()) {
      session.deviceName = partial.deviceName.trim().slice(0, 80);
    }
    if (typeof partial.batteryPercent === 'number') {
      session.batteryPercent = Math.max(0, Math.min(100, Math.round(partial.batteryPercent)));
    }
    if (typeof partial.batteryCharging === 'boolean') {
      session.batteryCharging = partial.batteryCharging;
    }
    if (partial.lastError !== undefined) {
      session.lastError = partial.lastError ? String(partial.lastError).slice(0, 240) : null;
    }

    const summary = getPublicSessionSummary(session);
    broadcastToRole(session, 'host', 'mirror-state', summary);
    return summary;
  }

  function pushMirrorFrame(session, { frameBase64, width, height, mimeType = 'image/jpeg' } = {}) {
    session.lastSeenAt = Date.now();
    session.mirroringActive = true;
    broadcastToRole(session, 'host', 'mirror-frame', {
      frameBase64,
      width: Number(width) || 0,
      height: Number(height) || 0,
      mimeType,
      ts: Date.now(),
    });
    return { ok: true };
  }

  function disconnectSession(session, byRole = 'host') {
    session.connected = false;
    session.mirroringActive = false;
    pairingCodeToSessionId.delete(session.pairingCode);
    closeSessionSubscribers(session, `disconnected_by_${byRole}`);
    sessions.delete(session.sessionId);
    saveToDisk();
    return { ok: true };
  }

  function resetPairing({ preserveConnected = true } = {}) {
    cleanupExpired();
    let count = 0;
    for (const [id, s] of Array.from(sessions.entries())) {
      if (!preserveConnected || !s.claimed || !s.connected) {
        pairingCodeToSessionId.delete(s.pairingCode);
        closeSessionSubscribers(s, 'reset_pairing');
        sessions.delete(id);
        count++;
      }
    }
    saveToDisk();
    return { ok: true, clearedSessions: count };
  }

  return {
    createPairingSession,
    connectWithPairingCode,
    claimPairingSession,
    authenticateRequest,
    subscribeSse,
    relaySignal,
    dispatchCommand,
    reportCommandResult,
    updateDeviceState,
    pushMirrorFrame,
    disconnectSession,
    resetPairing,
    getPublicSessionSummary,
  };
}
