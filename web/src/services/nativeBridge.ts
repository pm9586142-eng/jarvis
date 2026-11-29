export interface AndroidNativeTelemetryPayload {
  batteryLevel?: number;
  isCharging?: boolean;
  ramUsedMb?: number;
  ramTotalMb?: number;
  ramPercent?: number;
  networkType?: string;
  isConnected?: boolean;
  uptimeMinutes?: number;
  cpuCores?: number;
  deviceModel?: string;
  androidVersion?: string;
}

export interface AMNativeBridgeApi {
  isAndroidApp?: () => boolean;
  getAppVersion?: () => string;
  getDeviceTelemetryJson?: () => string;
  speakText?: (
    text: string,
    bcp47Lang: string,
    rate: number,
    pitch: number,
    volume: number
  ) => boolean;
  stopSpeaking?: () => void;
  startNativeVoiceInput?: (bcp47Lang: string) => boolean;
  stopNativeVoiceInput?: () => void;
  vibrate?: (durationMs: number) => void;
  openNativeScreen?: (screenName: string) => void;
  switchToNativeOfflineMode?: () => void;
  syncWebUpdateNow?: () => void;
}

export interface NativeSpeechHandlers {
  onTranscript: (text: string, isFinal: boolean) => void;
  onError: (message: string, code?: string) => void;
  onEnd: () => void;
}

interface BridgeWindow extends Window {
  AMNativeBridge?: AMNativeBridgeApi;
  __onAMNativeSpeechResult?: (text: string, isFinal: boolean) => void;
  __onAMNativeSpeechError?: (message: string, code?: string) => void;
  __onAMNativeSpeechState?: (listening: boolean) => void;
}

function getBridgeWindow(): BridgeWindow | null {
  if (typeof window === 'undefined') return null;
  return window as BridgeWindow;
}

export function getAMNativeBridge(): AMNativeBridgeApi | null {
  const win = getBridgeWindow();
  if (!win || !win.AMNativeBridge) return null;
  return win.AMNativeBridge;
}

export function isRunningInAndroidApk(): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge) return false;
  try {
    if (typeof bridge.isAndroidApp === 'function') {
      return Boolean(bridge.isAndroidApp());
    }
    return true;
  } catch {
    return false;
  }
}

export function getNativeAndroidAppVersion(): string | null {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.getAppVersion !== 'function') return null;
  try {
    return bridge.getAppVersion() || null;
  } catch {
    return null;
  }
}

export function getAndroidNativeTelemetry(): AndroidNativeTelemetryPayload | null {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.getDeviceTelemetryJson !== 'function') return null;
  try {
    const raw = bridge.getDeviceTelemetryJson();
    if (!raw || typeof raw !== 'string') return null;
    const parsed = JSON.parse(raw) as AndroidNativeTelemetryPayload;
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch {
    return null;
  }
}

export function triggerNativeHaptic(durationMs = 25): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.vibrate !== 'function') return false;
  try {
    bridge.vibrate(Math.max(10, Math.min(250, Math.round(durationMs))));
    return true;
  } catch {
    return false;
  }
}

export function speakViaNativeAndroid(opts: {
  text: string;
  bcp47Lang?: string;
  rate?: number;
  pitch?: number;
  volume?: number;
}): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.speakText !== 'function') return false;
  try {
    return Boolean(
      bridge.speakText(
        opts.text,
        opts.bcp47Lang || 'en-IN',
        opts.rate ?? 0.96,
        opts.pitch ?? 1.0,
        opts.volume ?? 1.0
      )
    );
  } catch {
    return false;
  }
}

export function stopNativeAndroidSpeech(): void {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.stopSpeaking !== 'function') return;
  try {
    bridge.stopSpeaking();
  } catch {
    // Ignore native stop errors
  }
}

let activeSpeechHandlers: NativeSpeechHandlers | null = null;
let bridgeCallbacksInstalled = false;

function ensureNativeSpeechCallbacksInstalled(): void {
  const win = getBridgeWindow();
  if (!win || bridgeCallbacksInstalled) return;
  bridgeCallbacksInstalled = true;

  win.__onAMNativeSpeechResult = (text: string, isFinal: boolean) => {
    const handlers = activeSpeechHandlers;
    if (!handlers) return;
    if (text && text.trim()) {
      handlers.onTranscript(text.trim(), Boolean(isFinal));
    }
    if (isFinal) {
      activeSpeechHandlers = null;
      handlers.onEnd();
    }
  };

  win.__onAMNativeSpeechError = (message: string, code?: string) => {
    const handlers = activeSpeechHandlers;
    activeSpeechHandlers = null;
    if (!handlers) return;
    handlers.onError(message || 'Native speech recognition error.', code || 'native-error');
    handlers.onEnd();
  };

  win.__onAMNativeSpeechState = (listening: boolean) => {
    if (!listening && activeSpeechHandlers) {
      const handlers = activeSpeechHandlers;
      activeSpeechHandlers = null;
      handlers.onEnd();
    }
  };
}

export function startNativeAndroidListening(
  bcp47Lang: string,
  handlers: NativeSpeechHandlers
): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.startNativeVoiceInput !== 'function') return false;
  ensureNativeSpeechCallbacksInstalled();
  activeSpeechHandlers = handlers;
  try {
    const started = Boolean(bridge.startNativeVoiceInput(bcp47Lang || 'en-IN'));
    if (!started) {
      activeSpeechHandlers = null;
    }
    return started;
  } catch {
    activeSpeechHandlers = null;
    return false;
  }
}

export function stopNativeAndroidListening(): void {
  activeSpeechHandlers = null;
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.stopNativeVoiceInput !== 'function') return;
  try {
    bridge.stopNativeVoiceInput();
  } catch {
    // Ignore native stop listening errors
  }
}

export function requestOpenNativeScreen(screenName: string): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.openNativeScreen !== 'function') return false;
  try {
    bridge.openNativeScreen(screenName);
    return true;
  } catch {
    return false;
  }
}

export function switchToNativeOfflineUi(): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.switchToNativeOfflineMode !== 'function') return false;
  try {
    bridge.switchToNativeOfflineMode();
    return true;
  } catch {
    return false;
  }
}

export function syncLatestCloudBuild(): boolean {
  const bridge = getAMNativeBridge();
  if (!bridge || typeof bridge.syncWebUpdateNow !== 'function') return false;
  try {
    bridge.syncWebUpdateNow();
    return true;
  } catch {
    return false;
  }
}
