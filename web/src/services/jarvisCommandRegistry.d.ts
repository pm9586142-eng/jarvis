export interface WakeWordResult {
  detected: boolean;
  wakeWord: string | null;
  strippedCommand: string;
}

export interface ResolvedAppEntity {
  appKey: string;
  displayName: string;
  androidPackages: string[];
  intentAction: string | null;
  webFallbackUrl: string | null;
}

export type JarvisDeviceIntent =
  | 'WAKE_ACTIVATED'
  | 'STOP_LISTENING'
  | 'OPEN_DASHBOARD'
  | 'CONNECT_PHONE'
  | 'CONNECT_PHONE_BLUETOOTH'
  | 'DISCONNECT_PHONE'
  | 'SHOW_PHONE_SCREEN'
  | 'STOP_PHONE_SCREEN'
  | 'SCAN_WIFI_SERVERS'
  | 'PHONE_WIFI_CONTROL'
  | 'PHONE_BLUETOOTH_CONTROL'
  | 'PHONE_BLUETOOTH_SCAN'
  | 'GO_BACK'
  | 'GO_HOME'
  | 'OPEN_RECENTS'
  | 'OPEN_CAMERA'
  | 'PHONE_VOLUME_CONTROL'
  | 'PHONE_FLASHLIGHT'
  | 'PHONE_BATTERY_STATUS'
  | 'PHONE_OPEN_NOTIFICATIONS'
  | 'PHONE_OPEN_QUICK_SETTINGS'
  | 'PHONE_STOP_RING'
  | 'PHONE_FIND_RING'
  | 'PHONE_SET_CLIPBOARD'
  | 'PHONE_GET_CLIPBOARD'
  | 'PHONE_SCROLL'
  | 'PHONE_SWIPE'
  | 'PHONE_TAP_ELEMENT'
  | 'PHONE_TYPE_TEXT'
  | 'PHONE_CALL'
  | 'PHONE_SMS'
  | 'OPEN_PHONE_APP';

export interface ParsedJarvisDeviceCommand {
  intent: JarvisDeviceIntent;
  rawText: string;
  normalizedText: string;
  entity?: ResolvedAppEntity | string | null;
  actionTarget?: string | null;
  messageBody?: string | null;
  displayName: string;
  confidence: number;
  explicitPhoneTarget?: boolean;
  requiresPhoneBridge?: boolean;
  requiresAccessibility?: boolean;
  requiresMediaProjection?: boolean;
  requiresConfirmation?: boolean;
  confirmationPrompt?: string;
  spokenReply: string;
}

export const AM_WAKE_WORDS: string[];

export function normalizeHinglishCommand(rawText: string): string;
export function detectWakeWord(rawText: string): WakeWordResult;
export function parseDashboardPermissionReply(rawText: string): 'YES' | 'NO' | null;
export function resolveAppEntity(rawTarget: string): ResolvedAppEntity | null;
export function parseJarvisDeviceCommand(
  rawText: string,
  uiLanguage?: string
): ParsedJarvisDeviceCommand | null;
