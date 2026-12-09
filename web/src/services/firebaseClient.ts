import { FirebaseApp, getApps, initializeApp } from 'firebase/app';
import {
  Auth,
  ConfirmationResult,
  GoogleAuthProvider,
  PhoneAuthProvider,
  RecaptchaVerifier,
  User,
  getAuth,
  linkWithCredential,
  linkWithPhoneNumber,
  onAuthStateChanged,
  signInWithCredential,
  signInWithPhoneNumber,
  signInWithPopup,
  signOut,
} from 'firebase/auth';
import {
  Firestore,
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
} from 'firebase/firestore';
import { FirebaseStorage, getStorage } from 'firebase/storage';
import { Messaging, getMessaging, getToken, isSupported, onMessage } from 'firebase/messaging';
import { FirebaseWebConfig } from '../types/messages';

const RUNTIME_CONFIG_KEY = 'am_ai_firebase_web_config_v1';

const DEFAULT_PROJECT_ID = 'gen-lang-client-0096234482';
const DEFAULT_STORAGE_BUCKET = 'gen-lang-client-0096234482.firebasestorage.app';
const DEFAULT_SENDER_ID = '481561285774';
const DEFAULT_DATABASE_ID = 'ai-studio-android-jarvisai-eb61a1ce-6e36-4fef-a0ca-a25e7ed801ae';

let cachedConfig: FirebaseWebConfig | null = null;
let firebaseApp: FirebaseApp | null = null;
let firebaseAuth: Auth | null = null;
let firestoreDb: Firestore | null = null;
let firebaseStorage: FirebaseStorage | null = null;
let firebaseMessaging: Messaging | null = null;
let initPromise: Promise<{ ok: boolean; config: FirebaseWebConfig | null; error?: string }> | null =
  null;

function resolveApiUrl(path: string): string {
  const base =
    typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL
      ? String(import.meta.env.VITE_API_BASE_URL).trim().replace(/\/+$/, '')
      : '';
  return `${base}${path}`;
}

function readEnvWebConfig(): FirebaseWebConfig {
  const env = (typeof import.meta !== 'undefined' ? import.meta.env : {}) as Record<
    string,
    string | undefined
  >;
  let runtimeOverride: Partial<FirebaseWebConfig> = {};
  if (typeof window !== 'undefined') {
    try {
      const raw = window.localStorage.getItem(RUNTIME_CONFIG_KEY);
      if (raw) runtimeOverride = JSON.parse(raw) as Partial<FirebaseWebConfig>;
    } catch {
      // ignore invalid stored config
    }
  }
  const projectId =
    String(env.VITE_FIREBASE_PROJECT_ID || runtimeOverride.projectId || DEFAULT_PROJECT_ID).trim();
  return {
    apiKey: String(env.VITE_FIREBASE_API_KEY || runtimeOverride.apiKey || '').trim(),
    authDomain: String(
      env.VITE_FIREBASE_AUTH_DOMAIN || runtimeOverride.authDomain || `${projectId}.firebaseapp.com`
    ).trim(),
    projectId,
    storageBucket: String(
      env.VITE_FIREBASE_STORAGE_BUCKET || runtimeOverride.storageBucket || DEFAULT_STORAGE_BUCKET
    ).trim(),
    messagingSenderId: String(
      env.VITE_FIREBASE_MESSAGING_SENDER_ID ||
        runtimeOverride.messagingSenderId ||
        DEFAULT_SENDER_ID
    ).trim(),
    appId: String(env.VITE_FIREBASE_APP_ID || runtimeOverride.appId || '').trim(),
    databaseId: String(
      env.VITE_FIREBASE_DATABASE_ID || runtimeOverride.databaseId || DEFAULT_DATABASE_ID
    ).trim(),
    vapidKey: String(env.VITE_FIREBASE_VAPID_KEY || runtimeOverride.vapidKey || '').trim(),
  };
}

export function saveRuntimeFirebaseWebConfig(partial: Partial<FirebaseWebConfig>): void {
  if (typeof window === 'undefined') return;
  try {
    const merged = { ...readEnvWebConfig(), ...partial };
    window.localStorage.setItem(RUNTIME_CONFIG_KEY, JSON.stringify(merged));
    cachedConfig = null;
    initPromise = null;
  } catch {
    // ignore storage errors
  }
}

export async function initializeWebFirebase(): Promise<{
  ok: boolean;
  config: FirebaseWebConfig | null;
  error?: string;
}> {
  if (firebaseApp && firestoreDb && firebaseAuth && firebaseStorage) {
    return { ok: true, config: cachedConfig };
  }
  if (initPromise) return initPromise;

  initPromise = (async () => {
    let config = readEnvWebConfig();
    if (!config.apiKey || !config.appId) {
      try {
        const res = await fetch(resolveApiUrl('/api/messages/config'));
        if (res.ok) {
          const data = (await res.json()) as {
            ok?: boolean;
            config?: Partial<FirebaseWebConfig>;
          };
          if (data?.config) {
            config = {
              apiKey: String(data.config.apiKey || config.apiKey || '').trim(),
              authDomain: String(data.config.authDomain || config.authDomain).trim(),
              projectId: String(data.config.projectId || config.projectId).trim(),
              storageBucket: String(data.config.storageBucket || config.storageBucket).trim(),
              messagingSenderId: String(
                data.config.messagingSenderId || config.messagingSenderId
              ).trim(),
              appId: String(data.config.appId || config.appId || '').trim(),
              databaseId: String(data.config.databaseId || config.databaseId).trim(),
              vapidKey: String(data.config.vapidKey || config.vapidKey || '').trim(),
            };
          }
        }
      } catch {
        // use env/local config fallback
      }
    }

    if (!config.apiKey || !config.projectId) {
      cachedConfig = config;
      return {
        ok: false,
        config,
        error:
          'Firebase Web SDK API Key is not configured yet. Add VITE_FIREBASE_API_KEY & VITE_FIREBASE_APP_ID in your Web environment variables or configure Firebase Web settings below.',
      };
    }

    const app =
      getApps().length > 0
        ? getApps()[0]
        : initializeApp({
            apiKey: config.apiKey,
            authDomain: config.authDomain,
            projectId: config.projectId,
            storageBucket: config.storageBucket,
            messagingSenderId: config.messagingSenderId,
            appId: config.appId || undefined,
          });

    firebaseApp = app;
    firebaseAuth = getAuth(app);
    firestoreDb = initializeFirestore(
      app,
      {
        localCache: persistentLocalCache({
          tabManager: persistentMultipleTabManager(),
        }),
      },
      config.databaseId || DEFAULT_DATABASE_ID
    );
    firebaseStorage = getStorage(app);
    cachedConfig = config;

    return { ok: true, config };
  })();

  const result = await initPromise;
  if (!result.ok) {
    initPromise = null;
  }
  return result;
}

export function getWebFirebaseServices(): {
  app: FirebaseApp;
  auth: Auth;
  db: Firestore;
  storage: FirebaseStorage;
  config: FirebaseWebConfig;
} | null {
  if (!firebaseApp || !firebaseAuth || !firestoreDb || !firebaseStorage || !cachedConfig) {
    return null;
  }
  return {
    app: firebaseApp,
    auth: firebaseAuth,
    db: firestoreDb,
    storage: firebaseStorage,
    config: cachedConfig,
  };
}

export function subscribeFirebaseAuthState(cb: (user: User | null) => void): () => void {
  const svc = getWebFirebaseServices();
  if (!svc) {
    cb(null);
    return () => {};
  }
  return onAuthStateChanged(svc.auth, cb);
}

export async function signInWebFirebaseWithGoogleIdToken(idToken: string): Promise<User | null> {
  const init = await initializeWebFirebase();
  const svc = getWebFirebaseServices();
  if (!init.ok || !svc || !idToken) return null;
  const credential = GoogleAuthProvider.credential(idToken);
  const res = await signInWithCredential(svc.auth, credential);
  return res.user;
}

export async function signInWebFirebaseWithGooglePopup(): Promise<User> {
  const init = await initializeWebFirebase();
  const svc = getWebFirebaseServices();
  if (!init.ok || !svc) {
    throw new Error(init.error || 'Firebase Web SDK is not configured.');
  }
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  const res = await signInWithPopup(svc.auth, provider);
  return res.user;
}

export async function signOutWebFirebase(): Promise<void> {
  const svc = getWebFirebaseServices();
  if (!svc) return;
  await signOut(svc.auth);
}

let activeRecaptcha: RecaptchaVerifier | null = null;

export function clearRecaptchaVerifier(): void {
  try {
    activeRecaptcha?.clear();
  } catch {
    // ignore cleanup error
  }
  activeRecaptcha = null;
}

export async function sendPhoneOtpWeb(
  e164Phone: string,
  containerId = 'am-messages-recaptcha'
): Promise<ConfirmationResult> {
  const init = await initializeWebFirebase();
  const svc = getWebFirebaseServices();
  if (!init.ok || !svc) {
    throw new Error(init.error || 'Firebase Web SDK is not configured.');
  }
  clearRecaptchaVerifier();
  activeRecaptcha = new RecaptchaVerifier(svc.auth, containerId, {
    size: 'invisible',
  });
  await activeRecaptcha.render();

  if (svc.auth.currentUser) {
    try {
      return await linkWithPhoneNumber(svc.auth.currentUser, e164Phone, activeRecaptcha);
    } catch (err) {
      const code = (err as { code?: string })?.code || '';
      if (code === 'auth/provider-already-linked') {
        // Re-authenticate or replace phone link cleanly via signInWithPhoneNumber if already linked
        clearRecaptchaVerifier();
        activeRecaptcha = new RecaptchaVerifier(svc.auth, containerId, { size: 'invisible' });
        await activeRecaptcha.render();
        return await signInWithPhoneNumber(svc.auth, e164Phone, activeRecaptcha);
      }
      throw err;
    }
  }

  return await signInWithPhoneNumber(svc.auth, e164Phone, activeRecaptcha);
}

export async function confirmPhoneOtpWeb(
  confirmation: ConfirmationResult,
  otpCode: string
): Promise<User> {
  const cred = await confirmation.confirm(otpCode.trim());
  clearRecaptchaVerifier();
  return cred.user;
}

export async function linkPhoneCredentialOnCurrentUser(
  verificationId: string,
  otpCode: string
): Promise<User | null> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) return null;
  const phoneCred = PhoneAuthProvider.credential(verificationId, otpCode);
  const res = await linkWithCredential(svc.auth.currentUser, phoneCred);
  return res.user;
}

export async function registerWebFcmPush(
  onForegroundMessage?: (payload: { title: string; body: string; data?: Record<string, string> }) => void
): Promise<{ token: string | null; unsubscribe: () => void }> {
  const svc = getWebFirebaseServices();
  if (!svc || typeof window === 'undefined' || !('Notification' in window)) {
    return { token: null, unsubscribe: () => {} };
  }
  const supported = await isSupported().catch(() => false);
  if (!supported) {
    return { token: null, unsubscribe: () => {} };
  }

  try {
    if (!firebaseMessaging) {
      firebaseMessaging = getMessaging(svc.app);
    }
    const permission =
      Notification.permission === 'granted'
        ? 'granted'
        : await Notification.requestPermission();
    if (permission !== 'granted') {
      return { token: null, unsubscribe: () => {} };
    }

    let swReg: ServiceWorkerRegistration | undefined;
    if ('serviceWorker' in navigator) {
      try {
        swReg = await navigator.serviceWorker.register('/firebase-messaging-sw.js');
      } catch {
        swReg = undefined;
      }
    }

    const token = await getToken(firebaseMessaging, {
      vapidKey: svc.config.vapidKey || undefined,
      serviceWorkerRegistration: swReg,
    }).catch(() => null);

    const unsub = onForegroundMessage
      ? onMessage(firebaseMessaging, (payload) => {
          onForegroundMessage({
            title: payload.notification?.title || payload.data?.senderName || 'AM AI Messages',
            body: payload.notification?.body || 'New message received',
            data: (payload.data || {}) as Record<string, string>,
          });
        })
      : () => {};

    return { token: token || null, unsubscribe: unsub };
  } catch {
    return { token: null, unsubscribe: () => {} };
  }
}
