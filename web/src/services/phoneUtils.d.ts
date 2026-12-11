import { CountryDialCode, MessagingPublicProfile } from '../types/messages';

export declare const COUNTRY_DIAL_CODES: CountryDialCode[];
export declare const PRESENCE_STALE_THRESHOLD_MS: number;
export declare const TYPING_STALE_THRESHOLD_MS: number;

export declare function normalizePhoneToE164(
  rawInput: string,
  defaultDialCode?: string
): string;

export declare function isValidE164PhoneNumber(e164: string): boolean;

export declare function maskPhoneNumber(e164: string): string;

export declare function maskEmailAddress(email: string): string;

export declare function formatFileSize(bytes: number | undefined): string;

export declare function formatCallDuration(seconds: number | undefined): string;

export declare function buildDirectConversationId(uidA: string, uidB: string): string;

export declare function isProfileEffectivelyOnline(
  profile: Pick<MessagingPublicProfile, 'online' | 'showOnlineStatus' | 'lastHeartbeatAtMillis'> | null | undefined,
  nowMs?: number
): boolean;

export declare function formatLastSeenLabel(
  profile:
    | Pick<MessagingPublicProfile, 'online' | 'showOnlineStatus' | 'lastHeartbeatAtMillis' | 'lastSeenAtMillis'>
    | null
    | undefined,
  nowMs?: number
): string;

export declare function sha256Hex(input: string): Promise<string>;

export type MessagingVoiceIntent =
  | { type: 'OPEN_MESSAGES' }
  | { type: 'READ_UNREAD_MESSAGES' }
  | { type: 'START_CHAT_WITH_PHONE'; rawPhone: string }
  | { type: 'SEND_MESSAGE_TO_USER'; recipientQuery: string; messageText: string }
  | { type: 'OPEN_MESSAGES_TARGET'; recipientQuery: string };

export declare function parseMessagingVoiceIntent(rawText: string): MessagingVoiceIntent | null;
