import { AmAiUserProfile, AuthPublicConfig } from '../types/jarvis';

const AUTH_SESSION_STORAGE_KEY = 'am_ai_auth_session_v1';

interface StoredAuthSession {
  token: string;
  expiresAt: string;
  rememberMe: boolean;
  user: AmAiUserProfile;
}

export interface AuthResponsePayload {
  ok: boolean;
  status?: number;
  code?: string;
  error?: string;
  message?: string;
  isNewUser?: boolean;
  requiresVerification?: boolean;
  email?: string;
  verificationDelivery?: 'mailer' | 'in_app_preview';
  previewCode?: string;
  token?: string;
  expiresAt?: string;
  user?: AmAiUserProfile;
}

function resolveApiUrl(path: string): string {
  const base =
    typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL
      ? String(import.meta.env.VITE_API_BASE_URL).trim().replace(/\/+$/, '')
      : '';
  return `${base}${path}`;
}

function getSafeStorage(kind: 'local' | 'session'): Storage | null {
  if (typeof window === 'undefined') return null;
  try {
    return kind === 'local' ? window.localStorage : window.sessionStorage;
  } catch {
    return null;
  }
}

export function loadStoredAuthSession(): StoredAuthSession | null {
  for (const kind of ['local', 'session'] as const) {
    const store = getSafeStorage(kind);
    if (!store) continue;
    try {
      const raw = store.getItem(AUTH_SESSION_STORAGE_KEY);
      if (!raw) continue;
      const parsed = JSON.parse(raw) as StoredAuthSession;
      if (parsed?.token && parsed?.user?.id) {
        if (parsed.expiresAt && Date.parse(parsed.expiresAt) <= Date.now()) {
          store.removeItem(AUTH_SESSION_STORAGE_KEY);
          continue;
        }
        return parsed;
      }
    } catch {
      // ignore corrupted storage
    }
  }
  return null;
}

export function saveStoredAuthSession(session: StoredAuthSession | null): void {
  const local = getSafeStorage('local');
  const sess = getSafeStorage('session');
  if (!session) {
    local?.removeItem(AUTH_SESSION_STORAGE_KEY);
    sess?.removeItem(AUTH_SESSION_STORAGE_KEY);
    return;
  }
  const serialized = JSON.stringify(session);
  if (session.rememberMe) {
    sess?.removeItem(AUTH_SESSION_STORAGE_KEY);
    local?.setItem(AUTH_SESSION_STORAGE_KEY, serialized);
  } else {
    local?.removeItem(AUTH_SESSION_STORAGE_KEY);
    sess?.setItem(AUTH_SESSION_STORAGE_KEY, serialized);
  }
}

export function updateCachedUserProfile(user: AmAiUserProfile): void {
  const current = loadStoredAuthSession();
  if (!current) return;
  saveStoredAuthSession({ ...current, user });
}

export function buildPersonalizedGreeting(
  user: AmAiUserProfile | null | undefined,
  isFirstRegistration = false
): string {
  const cleanName = (user?.displayName || user?.fullName || '').trim();
  if (!cleanName) {
    return 'Hello Sir, welcome back. Shall I open your AM AI Dashboard?';
  }
  if (isFirstRegistration) {
    return `Hello ${cleanName}, welcome to AM AI. Your personal AI assistant is ready.`;
  }
  return `Hello ${cleanName}, welcome back. How are you today?`;
}

export function formatJoinedDate(isoDate?: string | null): string {
  if (!isoDate) return 'Today';
  const parsed = new Date(isoDate);
  if (Number.isNaN(parsed.getTime())) return 'Today';
  return parsed.toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  });
}

async function authFetch<T>(
  path: string,
  options: {
    method?: string;
    body?: unknown;
    token?: string | null;
  } = {}
): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
  };
  const sessionToken = options.token || loadStoredAuthSession()?.token || '';
  if (sessionToken) {
    headers['X-AM-Auth-Token'] = sessionToken;
  }

  const res = await fetch(resolveApiUrl(path), {
    method: options.method || 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });

  const data = (await res.json().catch(() => ({}))) as T & { ok?: boolean; error?: string };
  if (!res.ok && (data as { ok?: boolean }).ok === undefined) {
    return { ...(data as object), ok: false } as T;
  }
  return data;
}

export async function fetchAuthConfig(): Promise<AuthPublicConfig> {
  try {
    const res = await authFetch<AuthPublicConfig>('/api/auth/config');
    return {
      ok: Boolean(res.ok),
      googleClientId:
        res.googleClientId ||
        (typeof import.meta !== 'undefined' && import.meta.env?.VITE_GOOGLE_CLIENT_ID) ||
        '',
      googleConfigured: Boolean(
        res.googleClientId ||
          (typeof import.meta !== 'undefined' && import.meta.env?.VITE_GOOGLE_CLIENT_ID)
      ),
      mailerConfigured: Boolean(res.mailerConfigured),
    };
  } catch {
    const envClientId =
      (typeof import.meta !== 'undefined' && import.meta.env?.VITE_GOOGLE_CLIENT_ID) || '';
    return {
      ok: false,
      googleClientId: String(envClientId),
      googleConfigured: Boolean(envClientId),
      mailerConfigured: false,
    };
  }
}

export async function fetchCurrentUser(): Promise<{
  ok: boolean;
  user?: AmAiUserProfile;
  error?: string;
}> {
  const session = loadStoredAuthSession();
  if (!session?.token) return { ok: false, error: 'Not signed in' };
  const res = await authFetch<{ ok: boolean; user?: AmAiUserProfile; error?: string }>(
    '/api/auth/me',
    { token: session.token }
  );
  if (res.ok && res.user) {
    saveStoredAuthSession({ ...session, user: res.user });
    return { ok: true, user: res.user };
  }
  if (!res.ok && res.error && /expired|invalid|signed out|no longer exists/i.test(res.error)) {
    saveStoredAuthSession(null);
  }
  return res;
}

export async function registerWithEmail(payload: {
  fullName: string;
  email: string;
  age: number;
  password: string;
  confirmPassword: string;
  avatarUrl?: string;
  phoneNumber?: string;
  dateOfBirth?: string;
  gender?: string;
}): Promise<AuthResponsePayload> {
  return authFetch<AuthResponsePayload>('/api/auth/register', {
    method: 'POST',
    body: payload,
  });
}

export async function resendVerification(email: string): Promise<AuthResponsePayload> {
  return authFetch<AuthResponsePayload>('/api/auth/resend-verification', {
    method: 'POST',
    body: { email },
  });
}

export async function verifyEmailCode(payload: {
  email: string;
  code: string;
  rememberMe?: boolean;
}): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/verify-email', {
    method: 'POST',
    body: payload,
  });
  if (res.ok && res.token && res.user && res.expiresAt) {
    saveStoredAuthSession({
      token: res.token,
      expiresAt: res.expiresAt,
      rememberMe: payload.rememberMe !== false,
      user: res.user,
    });
  }
  return res;
}

export async function loginWithEmail(payload: {
  email: string;
  password: string;
  rememberMe?: boolean;
}): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/login', {
    method: 'POST',
    body: payload,
  });
  if (res.ok && res.token && res.user && res.expiresAt) {
    saveStoredAuthSession({
      token: res.token,
      expiresAt: res.expiresAt,
      rememberMe: payload.rememberMe !== false,
      user: res.user,
    });
  }
  return res;
}

export async function forgotPassword(email: string): Promise<AuthResponsePayload> {
  return authFetch<AuthResponsePayload>('/api/auth/forgot-password', {
    method: 'POST',
    body: { email },
  });
}

export async function resetPassword(payload: {
  email: string;
  code: string;
  newPassword: string;
  confirmPassword: string;
}): Promise<AuthResponsePayload> {
  return authFetch<AuthResponsePayload>('/api/auth/reset-password', {
    method: 'POST',
    body: payload,
  });
}

export async function signInWithGoogleIdToken(
  idToken: string,
  rememberMe = true
): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/google', {
    method: 'POST',
    body: { idToken, rememberMe },
  });
  if (res.ok && res.token && res.user && res.expiresAt) {
    saveStoredAuthSession({
      token: res.token,
      expiresAt: res.expiresAt,
      rememberMe,
      user: res.user,
    });
  }
  return res;
}

export async function updateUserProfile(updates: {
  fullName?: string;
  displayName?: string;
  age?: number | null;
  avatarUrl?: string;
  phoneNumber?: string;
  dateOfBirth?: string;
  gender?: string;
}): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/profile', {
    method: 'PATCH',
    body: updates,
  });
  if (res.ok && res.user) {
    updateCachedUserProfile(res.user);
  }
  return res;
}

export async function linkGoogleCredential(idToken: string): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/link/google', {
    method: 'POST',
    body: { idToken },
  });
  if (res.ok && res.user) {
    updateCachedUserProfile(res.user);
  }
  return res;
}

export async function linkEmailPassword(payload: {
  password: string;
  confirmPassword: string;
}): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/link/email', {
    method: 'POST',
    body: payload,
  });
  if (res.ok && res.user) {
    updateCachedUserProfile(res.user);
  }
  return res;
}

export async function logoutUserSession(): Promise<void> {
  const session = loadStoredAuthSession();
  try {
    if (session?.token) {
      await authFetch('/api/auth/logout', { method: 'POST', token: session.token });
    }
  } finally {
    saveStoredAuthSession(null);
  }
}

export async function deleteUserAccount(password?: string): Promise<AuthResponsePayload> {
  const res = await authFetch<AuthResponsePayload>('/api/auth/account', {
    method: 'DELETE',
    body: { password },
  });
  if (res.ok) {
    saveStoredAuthSession(null);
  }
  return res;
}

interface GoogleAccountsIdApi {
  initialize: (cfg: {
    client_id: string;
    callback: (resp: { credential?: string }) => void;
    auto_select?: boolean;
  }) => void;
  prompt: (cb?: (notification: { isNotDisplayed: () => boolean; getNotDisplayedReason?: () => string; isSkippedMoment: () => boolean }) => void) => void;
  renderButton: (parent: HTMLElement, options: Record<string, unknown>) => void;
}

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: GoogleAccountsIdApi;
      };
    };
  }
}

export async function loadGoogleIdentityScript(): Promise<boolean> {
  if (typeof window === 'undefined') return false;
  if (window.google?.accounts?.id) return true;
  const existing = document.querySelector<HTMLScriptElement>('script[data-am-gsi="1"]');
  if (existing) {
    await new Promise<void>((resolve) => {
      existing.addEventListener('load', () => resolve(), { once: true });
      existing.addEventListener('error', () => resolve(), { once: true });
      window.setTimeout(() => resolve(), 2500);
    });
    return Boolean(window.google?.accounts?.id);
  }
  return new Promise<boolean>((resolve) => {
    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.defer = true;
    script.dataset.amGsi = '1';
    script.onload = () => resolve(Boolean(window.google?.accounts?.id));
    script.onerror = () => resolve(false);
    document.head.appendChild(script);
  });
}

export async function resizeAvatarImageFile(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Could not read selected image.'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('Invalid image file.'));
      img.onload = () => {
        const maxDim = 256;
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
        const width = Math.max(1, Math.round(img.width * scale));
        const height = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const ctx = canvas.getContext('2d');
        if (!ctx) {
          reject(new Error('Canvas context unavailable.'));
          return;
        }
        ctx.drawImage(img, 0, 0, width, height);
        resolve(canvas.toDataURL('image/jpeg', 0.85));
      };
      img.src = String(reader.result || '');
    };
    reader.readAsDataURL(file);
  });
}
