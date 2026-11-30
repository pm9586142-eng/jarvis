export interface PhoneBridgeSessionSummary {
  sessionId: string;
  pairingCode: string;
  claimed: boolean;
  connected: boolean;
  deviceName: string | null;
  deviceModel: string | null;
  androidVersion: string | null;
  mirroringActive: boolean;
  accessibilityEnabled: boolean;
  batteryPercent: number | null;
  batteryCharging: boolean;
  capabilities: {
    mediaProjection: boolean;
    accessibility: boolean;
    appLauncher: boolean;
  };
  createdAt: number;
  expiresAt: number;
  lastSeenAt: number;
  lastError: string | null;
}

export interface PairingCreationResponse {
  sessionId: string;
  pairingCode: string;
  hostToken: string;
  qrPayload: string;
  expiresAt: number;
  session: PhoneBridgeSessionSummary;
}

export interface PhoneCommandResult {
  requestId: string;
  ok: boolean;
  message: string;
  missingPermission?: string | null;
  code?: string | null;
  ts: number;
}

export interface MirrorFramePayload {
  frameBase64: string;
  width: number;
  height: number;
  mimeType: string;
  ts: number;
}

export interface PhoneBridgeCallbacks {
  onSessionUpdate?: (session: PhoneBridgeSessionSummary | null) => void;
  onConnectionStatusChange?: (status: 'disconnected' | 'waiting_pair' | 'connected' | 'reconnecting') => void;
  onRemoteStream?: (stream: MediaStream | null) => void;
  onMirrorFrame?: (frame: MirrorFramePayload) => void;
  onCommandResult?: (result: PhoneCommandResult) => void;
  onError?: (message: string) => void;
}

const STORAGE_KEY = 'am_ai_phone_bridge_host_v1';

const ICE_SERVERS: RTCIceServer[] = [
  { urls: 'stun:stun.l.google.com:19302' },
  { urls: 'stun:stun1.l.google.com:19302' },
];

export class PhoneBridgeClient {
  private sessionId: string | null = null;
  private hostToken: string | null = null;
  private eventSource: EventSource | null = null;
  private peerConnection: RTCPeerConnection | null = null;
  private reconnectTimer: number | null = null;
  private reconnectAttempt = 0;
  private destroyed = false;
  private pendingCommandResolvers = new Map<string, (res: PhoneCommandResult) => void>();

  constructor(private callbacks: PhoneBridgeCallbacks = {}) {
    this.restoreFromSessionStorage();
  }

  private getApiBase(): string {
    return '';
  }

  private restoreFromSessionStorage(): void {
    if (typeof window === 'undefined') return;
    try {
      const raw = window.sessionStorage.getItem(STORAGE_KEY);
      if (!raw) return;
      const parsed = JSON.parse(raw) as { sessionId?: string; hostToken?: string };
      if (parsed.sessionId && parsed.hostToken) {
        this.sessionId = parsed.sessionId;
        this.hostToken = parsed.hostToken;
      }
    } catch {
      // Ignore storage errors
    }
  }

  private saveToSessionStorage(sessionId: string | null, hostToken: string | null): void {
    if (typeof window === 'undefined') return;
    try {
      if (sessionId && hostToken) {
        window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ sessionId, hostToken }));
      } else {
        window.sessionStorage.removeItem(STORAGE_KEY);
      }
    } catch {
      // Ignore storage errors
    }
  }

  public async resumeIfAvailable(): Promise<PhoneBridgeSessionSummary | null> {
    if (!this.sessionId || !this.hostToken) return null;
    try {
      const res = await fetch(
        `${this.getApiBase()}/api/phone/session/${encodeURIComponent(this.sessionId)}`,
        {
          headers: { Authorization: `Bearer ${this.hostToken}` },
        }
      );
      if (!res.ok) {
        this.clearLocalSession();
        return null;
      }
      const json = (await res.json()) as { ok: boolean; session: PhoneBridgeSessionSummary };
      if (!json.ok || !json.session) {
        this.clearLocalSession();
        return null;
      }
      this.callbacks.onSessionUpdate?.(json.session);
      this.callbacks.onConnectionStatusChange?.(json.session.connected ? 'connected' : 'waiting_pair');
      this.openEventStream();
      return json.session;
    } catch {
      return null;
    }
  }

  public async createPairing(hostLabel = 'AM AI Desktop'): Promise<PairingCreationResponse> {
    this.closeStreams();
    const baseUrl =
      typeof window !== 'undefined' ? window.location.origin : '';

    const res = await fetch(`${this.getApiBase()}/api/phone/pair/create`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ hostLabel, baseUrl }),
    });

    const json = (await res.json()) as PairingCreationResponse & { ok?: boolean; error?: string };
    if (!res.ok || !json.sessionId || !json.hostToken) {
      throw new Error(json.error || 'Failed to create Android phone pairing code.');
    }

    this.sessionId = json.sessionId;
    this.hostToken = json.hostToken;
    this.saveToSessionStorage(json.sessionId, json.hostToken);
    this.callbacks.onSessionUpdate?.(json.session);
    this.callbacks.onConnectionStatusChange?.('waiting_pair');
    this.openEventStream();
    return json;
  }

  public async connectWithCode(
    codeOrQr: string,
    hostLabel = 'AM AI Web Command Center'
  ): Promise<PairingCreationResponse & { mode?: string }> {
    const raw = String(codeOrQr || '').trim();
    if (!raw) {
      throw new Error('Enter a 6-digit pairing code or QR JSON payload.');
    }

    let pairingCode = raw.replace(/\s+/g, '');
    let sessionId: string | undefined;

    if (raw.startsWith('{')) {
      try {
        const parsed = JSON.parse(raw) as {
          type?: string;
          pairingCode?: string;
          sessionId?: string;
        };
        if (parsed.type === 'AM_AI_PHONE_PAIR') {
          pairingCode = String(parsed.pairingCode || '').replace(/\s+/g, '');
          sessionId = parsed.sessionId ? String(parsed.sessionId).trim() : undefined;
        }
      } catch {
        throw new Error('Invalid QR pairing payload JSON.');
      }
    }

    if (!/^\d{6}$/.test(pairingCode)) {
      throw new Error('Enter a valid 6-digit numeric pairing code (e.g. 482910).');
    }

    this.closeStreams();
    const baseUrl =
      typeof window !== 'undefined' ? window.location.origin : '';

    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
    };
    if (this.hostToken) {
      headers.Authorization = `Bearer ${this.hostToken}`;
    }

    const res = await fetch(`${this.getApiBase()}/api/phone/pair/connect-code`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        pairingCode,
        sessionId,
        hostLabel,
        baseUrl,
      }),
    });

    const json = (await res.json()) as PairingCreationResponse & {
      ok?: boolean;
      error?: string;
      mode?: string;
    };
    if (!res.ok || !json.sessionId || !json.hostToken) {
      throw new Error(json.error || 'Could not connect using that pairing code.');
    }

    this.sessionId = json.sessionId;
    this.hostToken = json.hostToken;
    this.saveToSessionStorage(json.sessionId, json.hostToken);
    this.callbacks.onSessionUpdate?.(json.session);
    this.callbacks.onConnectionStatusChange?.(
      json.session?.connected ? 'connected' : 'waiting_pair'
    );
    this.openEventStream();
    return json;
  }

  private openEventStream(): void {
    if (this.destroyed || !this.sessionId || !this.hostToken || typeof EventSource === 'undefined') {
      return;
    }

    if (this.eventSource) {
      this.eventSource.close();
      this.eventSource = null;
    }

    const url = `${this.getApiBase()}/api/phone/events/${encodeURIComponent(this.sessionId)}?token=${encodeURIComponent(this.hostToken)}`;
    const es = new EventSource(url);
    this.eventSource = es;

    const handleSessionEvent = (ev: MessageEvent) => {
      try {
        const session = JSON.parse(ev.data) as PhoneBridgeSessionSummary;
        this.reconnectAttempt = 0;
        this.callbacks.onSessionUpdate?.(session);
        this.callbacks.onConnectionStatusChange?.(session.connected ? 'connected' : 'waiting_pair');
      } catch {
        // Ignore malformed frame
      }
    };

    es.addEventListener('session-state', handleSessionEvent as EventListener);
    es.addEventListener('phone-connected', handleSessionEvent as EventListener);
    es.addEventListener('mirror-state', handleSessionEvent as EventListener);

    es.addEventListener('webrtc-signal', ((ev: MessageEvent) => {
      try {
        const payload = JSON.parse(ev.data) as {
          type: 'offer' | 'answer' | 'ice-candidate';
          sdp?: RTCSessionDescriptionInit;
          candidate?: RTCIceCandidateInit;
        };
        void this.handleIncomingWebRtcSignal(payload);
      } catch {
        // Ignore malformed signal
      }
    }) as EventListener);

    es.addEventListener('mirror-frame', ((ev: MessageEvent) => {
      try {
        const frame = JSON.parse(ev.data) as MirrorFramePayload;
        this.callbacks.onMirrorFrame?.(frame);
      } catch {
        // Ignore malformed frame
      }
    }) as EventListener);

    es.addEventListener('phone-command-result', ((ev: MessageEvent) => {
      try {
        const result = JSON.parse(ev.data) as PhoneCommandResult;
        const resolver = this.pendingCommandResolvers.get(result.requestId);
        if (resolver) {
          this.pendingCommandResolvers.delete(result.requestId);
          resolver(result);
        }
        this.callbacks.onCommandResult?.(result);
      } catch {
        // Ignore malformed result
      }
    }) as EventListener);

    es.addEventListener('session-disconnected', (() => {
      this.clearLocalSession();
      this.callbacks.onSessionUpdate?.(null);
      this.callbacks.onConnectionStatusChange?.('disconnected');
    }) as EventListener);

    es.onerror = () => {
      if (this.destroyed || !this.sessionId) return;
      es.close();
      this.eventSource = null;
      this.callbacks.onConnectionStatusChange?.('reconnecting');
      const backoff = Math.min(12_000, 1200 * Math.pow(1.6, this.reconnectAttempt));
      this.reconnectAttempt += 1;
      if (this.reconnectTimer !== null) window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = window.setTimeout(() => {
        this.reconnectTimer = null;
        this.openEventStream();
      }, backoff);
    };
  }

  private ensurePeerConnection(): RTCPeerConnection | null {
    if (typeof RTCPeerConnection === 'undefined') return null;
    if (this.peerConnection && this.peerConnection.signalingState !== 'closed') {
      return this.peerConnection;
    }

    const pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
    pc.ontrack = (event) => {
      const stream = event.streams?.[0] || new MediaStream([event.track]);
      this.callbacks.onRemoteStream?.(stream);
    };
    pc.onicecandidate = (event) => {
      if (event.candidate) {
        void this.sendSignal({
          type: 'ice-candidate',
          candidate: event.candidate.toJSON(),
        });
      }
    };
    pc.onconnectionstatechange = () => {
      if (pc.connectionState === 'disconnected' || pc.connectionState === 'failed' || pc.connectionState === 'closed') {
        this.callbacks.onRemoteStream?.(null);
      }
    };

    this.peerConnection = pc;
    return pc;
  }

  private async handleIncomingWebRtcSignal(signal: {
    type: 'offer' | 'answer' | 'ice-candidate';
    sdp?: RTCSessionDescriptionInit;
    candidate?: RTCIceCandidateInit;
  }): Promise<void> {
    const pc = this.ensurePeerConnection();
    if (!pc) return;

    try {
      if (signal.type === 'offer' && signal.sdp) {
        await pc.setRemoteDescription(new RTCSessionDescription(signal.sdp));
        const answer = await pc.createAnswer();
        await pc.setLocalDescription(answer);
        await this.sendSignal({ type: 'answer', sdp: answer });
      } else if (signal.type === 'answer' && signal.sdp) {
        await pc.setRemoteDescription(new RTCSessionDescription(signal.sdp));
      } else if (signal.type === 'ice-candidate' && signal.candidate) {
        await pc.addIceCandidate(new RTCIceCandidate(signal.candidate));
      }
    } catch (err) {
      this.callbacks.onError?.(
        err instanceof Error ? err.message : 'WebRTC signaling negotiation failed.'
      );
    }
  }

  private async sendSignal(payload: {
    type: 'offer' | 'answer' | 'ice-candidate';
    sdp?: RTCSessionDescriptionInit;
    candidate?: RTCIceCandidateInit;
  }): Promise<void> {
    if (!this.sessionId || !this.hostToken) return;
    await fetch(
      `${this.getApiBase()}/api/phone/signal/${encodeURIComponent(this.sessionId)}`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${this.hostToken}`,
        },
        body: JSON.stringify(payload),
      }
    );
  }

  public async sendCommand(params: {
    intent: string;
    entity?: unknown;
    displayName?: string;
    rawText: string;
    timeoutMs?: number;
  }): Promise<PhoneCommandResult> {
    if (!this.sessionId || !this.hostToken) {
      return {
        requestId: '',
        ok: false,
        code: 'NOT_PAIRED',
        message: 'No Android phone is connected. Pair your phone first.',
        ts: Date.now(),
      };
    }

    const requestId =
      typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
        ? crypto.randomUUID()
        : `cmd_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;

    const waitPromise = new Promise<PhoneCommandResult>((resolve) => {
      const timer = window.setTimeout(() => {
        if (this.pendingCommandResolvers.has(requestId)) {
          this.pendingCommandResolvers.delete(requestId);
          resolve({
            requestId,
            ok: false,
            code: 'PHONE_TIMEOUT',
            message: 'Paired phone did not respond in time. Ensure AM AI is active on your phone.',
            ts: Date.now(),
          });
        }
      }, params.timeoutMs ?? 8000);

      this.pendingCommandResolvers.set(requestId, (result) => {
        window.clearTimeout(timer);
        resolve(result);
      });
    });

    try {
      const res = await fetch(
        `${this.getApiBase()}/api/phone/command/${encodeURIComponent(this.sessionId)}`,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${this.hostToken}`,
          },
          body: JSON.stringify({
            requestId,
            intent: params.intent,
            entity: params.entity,
            displayName: params.displayName,
            rawText: params.rawText,
          }),
        }
      );

      if (!res.ok) {
        const errJson = (await res.json().catch(() => ({}))) as { error?: string; code?: string };
        this.pendingCommandResolvers.delete(requestId);
        return {
          requestId,
          ok: false,
          code: errJson.code || `HTTP_${res.status}`,
          message: errJson.error || 'Failed to send command to paired phone.',
          ts: Date.now(),
        };
      }

      return waitPromise;
    } catch (err) {
      this.pendingCommandResolvers.delete(requestId);
      return {
        requestId,
        ok: false,
        code: 'NETWORK_ERROR',
        message: err instanceof Error ? err.message : 'Network error contacting phone bridge.',
        ts: Date.now(),
      };
    }
  }

  public async disconnect(): Promise<void> {
    const sid = this.sessionId;
    const tok = this.hostToken;
    this.clearLocalSession();
    this.callbacks.onSessionUpdate?.(null);
    this.callbacks.onConnectionStatusChange?.('disconnected');

    if (sid && tok) {
      await fetch(`${this.getApiBase()}/api/phone/disconnect/${encodeURIComponent(sid)}`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${tok}` },
      }).catch(() => undefined);
    }
  }

  public async resetPairing(preserveConnected = true): Promise<void> {
    if (!preserveConnected) {
      this.clearLocalSession();
      this.callbacks.onSessionUpdate?.(null);
      this.callbacks.onConnectionStatusChange?.('disconnected');
    }
    await fetch(`${this.getApiBase()}/api/phone/pair/reset`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ preserveConnected }),
    }).catch(() => undefined);
  }

  private clearLocalSession(): void {
    this.closeStreams();
    this.sessionId = null;
    this.hostToken = null;
    this.saveToSessionStorage(null, null);
  }

  private closeStreams(): void {
    if (this.reconnectTimer !== null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    if (this.eventSource) {
      this.eventSource.close();
      this.eventSource = null;
    }
    if (this.peerConnection) {
      this.peerConnection.close();
      this.peerConnection = null;
    }
    this.callbacks.onRemoteStream?.(null);
  }

  public destroy(): void {
    this.destroyed = true;
    this.closeStreams();
  }
}
