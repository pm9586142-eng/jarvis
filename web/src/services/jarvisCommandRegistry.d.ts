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
  | 'OPEN_PHONE_APP';

export interface ParsedJarvisDeviceCommand {
  intent: JarvisDeviceIntent;
  rawText: string;
  normalizedText: string;
  entity: ResolvedAppEntity | string | null;
  displayName: string;
  confidence: number;
  explicitPhoneTarget?: boolean;
  requiresPhoneBridge: boolean;
  requiresAccessibility?: boolean;
  requiresMediaProjection?: boolean;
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
