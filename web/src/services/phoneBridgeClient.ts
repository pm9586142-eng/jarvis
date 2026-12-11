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
  requiresConfirmation?: boolean;
  confirmationPrompt?: string | null;
  clipboardText?: string | null;
  ts: number;
}

export interface PhoneNetworkAddress {
  interfaceName: string;
  address: string;
  url: string;
}

export interface PhoneNetworkInfoResponse {
  ok: boolean;
  hostname: string;
  mdnsHost: string;
  serviceType: string;
  port: number;
  addresses: PhoneNetworkAddress[];
  primaryUrl: string | null;
  mdnsActive: boolean;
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
  private pendingIceCandidates: RTCIceCandidateInit[] = [];
  private reconnectTimer: number | null = null;
  private statusPollTimer: number | null = null;
  private reconnectAttempt = 0;
  private destroyed = false;
  private pendingCommandResolvers = new Map<string, (res: PhoneCommandResult) => void>();
  private broadcastChannel: BroadcastChannel | null = null;
  private storageListener: ((ev: StorageEvent) => void) | null = null;

  constructor(private callbacks: PhoneBridgeCallbacks = {}) {
    this.restoreFromSessionStorage();
    this.setupCrossTabSync();
  }

  private getApiBase(): string {
    return '';
  }

  private setupCrossTabSync(): void {
    if (typeof window === 'undefined') return;
    try {
      if (typeof BroadcastChannel !== 'undefined') {
        this.broadcastChannel = new BroadcastChannel('am_ai_phone_bridge_sync_v1');
        this.broadcastChannel.onmessage = (ev: MessageEvent) => {
          const data = ev.data as { type?: string; sessionId?: string | null; hostToken?: string | null } | null;
          if (!data || this.destroyed) return;
          if (data.type === 'session_updated' && data.sessionId && data.hostToken) {
            if (this.sessionId !== data.sessionId || this.hostToken !== data.hostToken) {
              this.sessionId = data.sessionId;
              this.hostToken = data.hostToken;
              void this.resumeIfAvailable();
            }
          } else if (data.type === 'session_cleared') {
            if (this.sessionId || this.hostToken) {
              this.closeStreams();
              this.sessionId = null;
              this.hostToken = null;
              this.callbacks.onSessionUpdate?.(null);
              this.callbacks.onConnectionStatusChange?.('disconnected');
            }
          }
        };
      }
      this.storageListener = (ev: StorageEvent) => {
        if (ev.key !== STORAGE_KEY || this.destroyed) return;
        if (!ev.newValue) {
          this.closeStreams();
          this.sessionId = null;
          this.hostToken = null;
          this.callbacks.onSessionUpdate?.(null);
          this.callbacks.onConnectionStatusChange?.('disconnected');
        } else {
          try {
            const parsed = JSON.parse(ev.newValue) as { sessionId?: string; hostToken?: string };
            if (parsed.sessionId && parsed.hostToken && parsed.sessionId !== this.sessionId) {
              this.sessionId = parsed.sessionId;
              this.hostToken = parsed.hostToken;
              void this.resumeIfAvailable();
            }
          } catch {
            // ignore
          }
        }
      };
      window.addEventListener('storage', this.storageListener);
    } catch {
      // Ignore cross-tab setup errors
    }
  }

  private restoreFromSessionStorage(): void {
    if (typeof window === 'undefined') return;
    try {
      const raw =
        window.localStorage.getItem(STORAGE_KEY) || window.sessionStorage.getItem(STORAGE_KEY);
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
        const serialized = JSON.stringify({ sessionId, hostToken });
        window.localStorage.setItem(STORAGE_KEY, serialized);
        window.sessionStorage.setItem(STORAGE_KEY, serialized);
        this.broadcastChannel?.postMessage({ type: 'session_updated', sessionId, hostToken });
      } else {
        window.localStorage.removeItem(STORAGE_KEY);
        window.sessionStorage.removeItem(STORAGE_KEY);
        this.broadcastChannel?.postMessage({ type: 'session_cleared' });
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

  public async fetchNetworkInfo(): Promise<PhoneNetworkInfoResponse | null> {
    try {
      const res = await fetch(`${this.getApiBase()}/api/phone/network-info`);
      if (!res.ok) return null;
      const json = (await res.json()) as PhoneNetworkInfoResponse;
      return json.ok ? json : null;
    } catch {
      return null;
    }
  }

  public async createPairing(
    hostLabel = 'AM AI Desktop',
    overrideBaseUrl?: string
  ): Promise<PairingCreationResponse> {
    const baseUrl =
      overrideBaseUrl?.trim() || (typeof window !== 'undefined' ? window.location.origin : '');

    const res = await fetch(`${this.getApiBase()}/api/phone/pair/create`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ hostLabel, baseUrl }),
    });

    const json = (await res.json()) as PairingCreationResponse & { ok?: boolean; error?: string };
    if (!res.ok || !json.sessionId || !json.hostToken) {
      throw new Error(json.error || 'Failed to create Android phone pairing code.');
    }

    this.closeStreams();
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
    hostLabel = 'AM AI Web Command Center',
    overrideBaseUrl?: string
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

    const baseUrl =
      overrideBaseUrl?.trim() || (typeof window !== 'undefined' ? window.location.origin : '');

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

    this.closeStreams();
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
    this.startStatusPoll();

    const handleSessionEvent = (ev: MessageEvent) => {
      try {
        const session = JSON.parse(ev.data) as PhoneBridgeSessionSummary;
        this.reconnectAttempt = 0;
        if (session.connected) {
          this.stopStatusPoll();
        } else {
          this.startStatusPoll();
        }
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
      const failedSessionId = this.sessionId;
      const failedHostToken = this.hostToken;
      es.close();
      this.eventSource = null;

      void (async () => {
        if (failedSessionId && failedHostToken) {
          try {
            const checkRes = await fetch(
              `${this.getApiBase()}/api/phone/session/${encodeURIComponent(failedSessionId)}`,
              { headers: { Authorization: `Bearer ${failedHostToken}` } }
            );
            if (checkRes.status === 401 || checkRes.status === 404) {
              if (this.sessionId === failedSessionId && !this.destroyed) {
                this.clearLocalSession();
                this.callbacks.onSessionUpdate?.(null);
                this.callbacks.onConnectionStatusChange?.('disconnected');
                this.callbacks.onError?.('Phone pairing session expired or was closed.');
              }
              return;
            }
          } catch {
            // Transient network error — continue with exponential backoff reconnect
          }
        }
        if (this.destroyed || this.sessionId !== failedSessionId) return;
        this.callbacks.onConnectionStatusChange?.('reconnecting');
        const backoff = Math.min(12_000, 1200 * Math.pow(1.6, this.reconnectAttempt));
        this.reconnectAttempt += 1;
        if (this.reconnectTimer !== null) window.clearTimeout(this.reconnectTimer);
        this.reconnectTimer = window.setTimeout(() => {
          this.reconnectTimer = null;
          this.openEventStream();
        }, backoff);
      })();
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
        await this.flushPendingIceCandidates(pc);
        const answer = await pc.createAnswer();
        await pc.setLocalDescription(answer);
        await this.sendSignal({ type: 'answer', sdp: answer });
      } else if (signal.type === 'answer' && signal.sdp) {
        await pc.setRemoteDescription(new RTCSessionDescription(signal.sdp));
        await this.flushPendingIceCandidates(pc);
      } else if (signal.type === 'ice-candidate' && signal.candidate) {
        if (!pc.remoteDescription) {
          this.pendingIceCandidates.push(signal.candidate);
        } else {
          await pc.addIceCandidate(new RTCIceCandidate(signal.candidate));
        }
      }
    } catch (err) {
      this.callbacks.onError?.(
        err instanceof Error ? err.message : 'WebRTC signaling negotiation failed.'
      );
    }
  }

  private async flushPendingIceCandidates(pc: RTCPeerConnection): Promise<void> {
    if (!this.pendingIceCandidates.length) return;
    const queued = this.pendingIceCandidates.splice(0, this.pendingIceCandidates.length);
    for (const candidate of queued) {
      await pc.addIceCandidate(new RTCIceCandidate(candidate)).catch(() => undefined);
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
    confirmed?: boolean;
    meta?: Record<string, unknown>;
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
            ...(typeof params.confirmed === 'boolean' ? { confirmed: params.confirmed } : {}),
            ...(params.meta ? { meta: params.meta } : {}),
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

  private startStatusPoll(): void {
    if (typeof window === 'undefined' || this.destroyed || !this.sessionId || !this.hostToken) return;
    if (this.statusPollTimer !== null) return;
    this.statusPollTimer = window.setInterval(() => {
      if (this.destroyed || !this.sessionId || !this.hostToken) {
        this.stopStatusPoll();
        return;
      }
      const sid = this.sessionId;
      const tok = this.hostToken;
      void fetch(`${this.getApiBase()}/api/phone/session/${encodeURIComponent(sid)}`, {
        headers: { Authorization: `Bearer ${tok}` },
      })
        .then(async (res) => {
          if (res.status === 401 || res.status === 404) {
            if (this.sessionId === sid && !this.destroyed) {
              this.clearLocalSession();
              this.callbacks.onSessionUpdate?.(null);
              this.callbacks.onConnectionStatusChange?.('disconnected');
            }
            return;
          }
          if (!res.ok) return;
          const json = (await res.json()) as { ok?: boolean; session?: PhoneBridgeSessionSummary };
          if (json.ok && json.session && this.sessionId === sid && !this.destroyed) {
            this.callbacks.onSessionUpdate?.(json.session);
            this.callbacks.onConnectionStatusChange?.(
              json.session.connected ? 'connected' : 'waiting_pair'
            );
            if (json.session.connected) {
              this.stopStatusPoll();
            }
          }
        })
        .catch(() => undefined);
    }, 3500);
  }

  private stopStatusPoll(): void {
    if (this.statusPollTimer !== null) {
      window.clearInterval(this.statusPollTimer);
      this.statusPollTimer = null;
    }
  }

  private closeStreams(): void {
    this.stopStatusPoll();
    if (this.reconnectTimer !== null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    this.reconnectAttempt = 0;
    if (this.eventSource) {
      this.eventSource.close();
      this.eventSource = null;
    }
    if (this.peerConnection) {
      this.peerConnection.close();
      this.peerConnection = null;
    }
    this.pendingIceCandidates = [];
    if (this.pendingCommandResolvers.size > 0) {
      const resolvers = Array.from(this.pendingCommandResolvers.values());
      this.pendingCommandResolvers.clear();
      for (const resolve of resolvers) {
        resolve({
          requestId: '',
          ok: false,
          code: 'DISCONNECTED',
          message: 'Phone bridge connection closed before command completed.',
          ts: Date.now(),
        });
      }
    }
    this.callbacks.onRemoteStream?.(null);
  }

  public destroy(): void {
    this.destroyed = true;
    if (typeof window !== 'undefined' && this.storageListener) {
      window.removeEventListener('storage', this.storageListener);
      this.storageListener = null;
    }
    this.broadcastChannel?.close();
    this.broadcastChannel = null;
    this.closeStreams();
  }
}
