// Live Browser Screen Vision controller using standard getDisplayMedia() with
// unconditional privacy gating BEFORE any canvas draw, JPEG encoding, or transmission.
// Pure ESM module with zero runtime dependencies so `node --test` can test gating logic directly.

import { evaluateWebScreenPrivacy } from './sharedAgentContract.js';

export function computeQuickFrameSignature(input) {
  const bytes = typeof input === 'string' ? input : '';
  if (!bytes) return 'empty';
  let hash = 2166136261;
  const step = Math.max(1, Math.floor(bytes.length / 64));
  for (let i = 0; i < bytes.length; i += step) {
    hash ^= bytes.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return `${(hash >>> 0).toString(16)}_${bytes.length}`;
}

export function createScreenCaptureGate({ minIntervalMs = 1200 } = {}) {
  let paused = false;
  let stopped = false;
  let lastCaptureMs = 0;
  let lastSignature = '';
  let lastStructureHash = '';
  const metrics = {
    streaming: false,
    paused: false,
    pausedSensitive: false,
    lastPauseReason: null,
    framesAccepted: 0,
    framesDeduplicated: 0,
    framesSkippedSensitive: 0,
    lastFrameAtMs: 0,
  };

  return {
    start() {
      stopped = false;
      paused = false;
      metrics.streaming = true;
      metrics.paused = false;
      metrics.pausedSensitive = false;
      metrics.lastPauseReason = null;
    },
    pause() {
      paused = true;
      metrics.paused = true;
    },
    resume() {
      if (stopped) return;
      paused = false;
      metrics.paused = false;
      metrics.pausedSensitive = false;
      metrics.lastPauseReason = null;
    },
    stop() {
      stopped = true;
      paused = false;
      metrics.streaming = false;
      metrics.paused = false;
      metrics.pausedSensitive = false;
      lastSignature = '';
      lastStructureHash = '';
    },
    canCapture(meta = {}, nowMs = Date.now()) {
      if (stopped || !metrics.streaming) {
        return { allowed: false, reason: 'stopped', sensitive: false };
      }
      if (paused) {
        return { allowed: false, reason: 'paused_by_user', sensitive: false };
      }
      const privacy = evaluateWebScreenPrivacy(meta);
      if (!privacy.allowed) {
        metrics.framesSkippedSensitive += 1;
        metrics.pausedSensitive = true;
        metrics.lastPauseReason = privacy.reason || 'sensitive screen';
        return { allowed: false, reason: metrics.lastPauseReason, sensitive: true };
      }
      metrics.pausedSensitive = false;
      metrics.lastPauseReason = null;
      if (nowMs - lastCaptureMs < minIntervalMs) {
        return { allowed: false, reason: 'throttled', sensitive: false };
      }
      if (meta.skipIfUnchangedStructure && meta.structureHash && meta.structureHash === lastStructureHash) {
        metrics.framesDeduplicated += 1;
        return { allowed: false, reason: 'dom_unchanged', sensitive: false };
      }
      if (meta.structureHash) {
        lastStructureHash = String(meta.structureHash);
      }
      return { allowed: true, reason: null, sensitive: false };
    },
    recordEncodedFrame(dataUrlOrPayload, nowMs = Date.now()) {
      const sig = computeQuickFrameSignature(dataUrlOrPayload);
      if (sig === lastSignature && lastSignature !== '') {
        metrics.framesDeduplicated += 1;
        metrics.lastFrameAtMs = nowMs;
        return { accepted: false, duplicate: true, signature: sig };
      }
      lastSignature = sig;
      lastCaptureMs = nowMs;
      metrics.framesAccepted += 1;
      metrics.lastFrameAtMs = nowMs;
      return { accepted: true, duplicate: false, signature: sig };
    },
    getMetrics() {
      return { ...metrics };
    },
  };
}

export async function startLiveScreenShare({
  onFrame,
  onPrivacyPause,
  onStopped,
  onMetrics,
  getContextMeta,
  maxWidth = 960,
  jpegQuality = 0.62,
  minIntervalMs = 1200,
} = {}) {
  if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getDisplayMedia) {
    throw new Error('Screen sharing (getDisplayMedia) is not supported in this browser.');
  }

  const stream = await navigator.mediaDevices.getDisplayMedia({
    video: { frameRate: { ideal: 2, max: 5 } },
    audio: false,
  });

  const videoTrack = stream.getVideoTracks()[0];
  if (!videoTrack) {
    stream.getTracks().forEach((t) => t.stop());
    throw new Error('No video track granted for screen sharing.');
  }

  const video = document.createElement('video');
  video.srcObject = stream;
  video.muted = true;
  video.playsInline = true;
  await video.play();

  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  const gate = createScreenCaptureGate({ minIntervalMs });
  gate.start();

  let timerId = null;
  let stopped = false;

  const stop = () => {
    if (stopped) return;
    stopped = true;
    if (timerId !== null) {
      window.clearInterval(timerId);
      timerId = null;
    }
    gate.stop();
    stream.getTracks().forEach((track) => {
      try {
        track.stop();
      } catch {
        // ignore stop errors
      }
    });
    video.srcObject = null;
    onMetrics?.(gate.getMetrics());
    onStopped?.();
  };

  videoTrack.addEventListener('ended', stop, { once: true });

  const tick = () => {
    if (stopped || video.readyState < 2 || video.videoWidth <= 0 || video.videoHeight <= 0 || !ctx) {
      return;
    }
    // CRITICAL: Check privacy BEFORE drawing pixels to canvas or encoding JPEG/Base64.
    const meta = typeof getContextMeta === 'function' ? getContextMeta() : {};
    const decision = gate.canCapture(meta, Date.now());
    if (!decision.allowed) {
      if (decision.sensitive) {
        onPrivacyPause?.(decision.reason || 'sensitive screen');
      }
      onMetrics?.(gate.getMetrics());
      return;
    }
    const targetW = Math.min(maxWidth, video.videoWidth);
    const targetH = Math.max(1, Math.round((video.videoHeight * targetW) / video.videoWidth));
    canvas.width = targetW;
    canvas.height = targetH;
    ctx.drawImage(video, 0, 0, targetW, targetH);
    const dataUrl = canvas.toDataURL('image/jpeg', jpegQuality);
    const recorded = gate.recordEncodedFrame(dataUrl, Date.now());
    if (recorded.accepted) {
      onFrame?.({
        dataUrl,
        width: targetW,
        height: targetH,
        signature: recorded.signature,
        capturedAtMs: Date.now(),
      });
    }
    onMetrics?.(gate.getMetrics());
  };

  timerId = window.setInterval(tick, Math.max(300, Math.floor(minIntervalMs / 2)));
  onMetrics?.(gate.getMetrics());

  return {
    pause: () => {
      gate.pause();
      onMetrics?.(gate.getMetrics());
    },
    resume: () => {
      gate.resume();
      onMetrics?.(gate.getMetrics());
    },
    stop,
    getMetrics: () => gate.getMetrics(),
  };
}
