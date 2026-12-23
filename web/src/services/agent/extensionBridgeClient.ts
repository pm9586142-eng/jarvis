import { DomObservation, isValidBridgeEnvelope, WebAgentStep } from './sharedAgentContract.js';

export interface ExtensionBridgeStatus {
  connected: boolean;
  version: string;
  authorizedDomains: string[];
  activeDomain: string;
  activeTabUrl: string;
  agentStatus: string;
  error?: string;
}

export interface ExtensionActionResponse {
  ok: boolean;
  tabId?: number;
  domain?: string;
  url?: string;
  cancelled?: boolean;
  blocked?: boolean;
  needsAuthorization?: boolean;
  needsHostPermission?: boolean;
  verifiedByObservation?: boolean;
  detail?: string;
  error?: string;
  observation?: DomObservation;
  links?: Array<{ label: string; href: string }>;
}

const PAGE_SOURCE = 'AM_AI_WEB_APP';

function generateNonce(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID().replace(/-/g, '');
  }
  return `${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 12)}`;
}

class ExtensionBridgeClient {
  private readonly sessionNonce = generateNonce();
  private requestCounter = 0;

  private send<T>(type: string, payload: Record<string, unknown> = {}, timeoutMs = 4500): Promise<T> {
    if (typeof window === 'undefined') {
      return Promise.reject(new Error('Browser window unavailable.'));
    }
    const requestId = `req_${++this.requestCounter}_${Date.now().toString(36)}`;
    const origin = window.location.origin;

    return new Promise<T>((resolve, reject) => {
      let settled = false;
      const timer = window.setTimeout(() => {
        if (settled) return;
        settled = true;
        window.removeEventListener('message', onMessage);
        reject(new Error('EXTENSION_TIMEOUT'));
      }, timeoutMs);

      const onMessage = (event: MessageEvent) => {
        if (event.source !== window || event.origin !== origin) return;
        if (!isValidBridgeEnvelope(event.data, this.sessionNonce)) return;
        const msg = event.data as {
          requestId: string;
          type?: string;
          response?: T;
        };
        if (msg.requestId !== requestId) return;
        if (settled) return;
        settled = true;
        window.clearTimeout(timer);
        window.removeEventListener('message', onMessage);
        resolve(msg.response as T);
      };

      window.addEventListener('message', onMessage);
      window.postMessage(
        {
          source: PAGE_SOURCE,
          type,
          requestId,
          nonce: this.sessionNonce,
          payload,
        },
        origin
      );
    });
  }

  async getStatus(): Promise<ExtensionBridgeStatus> {
    try {
      const res = await this.send<{
        ok: boolean;
        version?: string;
        authorizedDomains?: string[];
        activeDomain?: string;
        activeTabUrl?: string;
        agentState?: { status?: string };
        error?: string;
      }>('GET_STATUS', {}, 1200);
      if (!res?.ok) {
        return {
          connected: false,
          version: '',
          authorizedDomains: [],
          activeDomain: '',
          activeTabUrl: '',
          agentStatus: 'DISCONNECTED',
          error: res?.error || 'Extension returned an error.',
        };
      }
      return {
        connected: true,
        version: res.version || '1.0.0',
        authorizedDomains: Array.isArray(res.authorizedDomains) ? res.authorizedDomains : [],
        activeDomain: res.activeDomain || '',
        activeTabUrl: res.activeTabUrl || '',
        agentStatus: res.agentState?.status || 'IDLE',
      };
    } catch {
      return {
        connected: false,
        version: '',
        authorizedDomains: [],
        activeDomain: '',
        activeTabUrl: '',
        agentStatus: 'DISCONNECTED',
        error: 'MV3 extension not detected. Load web/extension unpacked in chrome://extensions.',
      };
    }
  }

  async authorizeDomain(domain: string): Promise<{ ok: boolean; authorizedDomains?: string[]; note?: string; error?: string }> {
    try {
      return await this.send('AUTHORIZE_DOMAIN', { domain }, 8000);
    } catch {
      return { ok: false, error: 'Extension bridge disconnected.' };
    }
  }

  async revokeDomain(domain: string): Promise<{ ok: boolean; authorizedDomains?: string[]; error?: string }> {
    try {
      return await this.send('REVOKE_DOMAIN', { domain }, 4000);
    } catch {
      return { ok: false, error: 'Extension bridge disconnected.' };
    }
  }

  async observeDom(tabId?: number): Promise<ExtensionActionResponse> {
    try {
      return await this.send<ExtensionActionResponse>('OBSERVE_DOM', tabId ? { tabId } : {}, 5000);
    } catch {
      return { ok: false, error: 'Extension bridge disconnected. Install/reload web/extension to observe tabs.' };
    }
  }

  async executeAction(taskId: string, action: Partial<WebAgentStep>, tabId?: number): Promise<ExtensionActionResponse> {
    try {
      return await this.send<ExtensionActionResponse>(
        'EXECUTE_ACTION',
        { taskId, action, ...(tabId ? { tabId } : {}) },
        10000
      );
    } catch {
      return { ok: false, error: 'Extension bridge disconnected during execution.' };
    }
  }

  async cancelTask(taskId?: string): Promise<void> {
    try {
      await this.send('CANCEL_TASK', taskId ? { taskId } : {}, 2000);
    } catch {
      // ignore if disconnected
    }
  }

  async emergencyStop(): Promise<void> {
    try {
      await this.send('EMERGENCY_STOP', {}, 2000);
    } catch {
      // ignore if disconnected
    }
  }
}

export const extensionBridgeClient = new ExtensionBridgeClient();
