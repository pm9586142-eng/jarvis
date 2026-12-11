export type MessagingMessageType =
  | 'TEXT'
  | 'IMAGE'
  | 'VIDEO'
  | 'DOCUMENT'
  | 'AUDIO'
  | 'VOICE'
  | 'SYSTEM'
  | 'CALL_LOG';

export type CallType = 'AUDIO' | 'VIDEO';
export type CallStatus = 'RINGING' | 'ACCEPTED' | 'DECLINED' | 'ENDED' | 'MISSED';
export type MessagingThemePreference = 'DARK' | 'LIGHT' | 'SYSTEM';
export type MessagesWorkspaceTab = 'CHATS' | 'CALLS' | 'CONTACTS' | 'SETTINGS';

export interface CountryDialCode {
  iso: string;
  name: string;
  dial: string;
  flag: string;
}

export interface MessagingPublicProfile {
  uid: string;
  displayName: string;
  displayNameLower?: string;
  email?: string;
  emailLower?: string;
  avatarUrl: string;
  phoneLast4: string;
  phoneHash: string;
  phoneVerified: boolean;
  bio: string;
  online: boolean;
  lastHeartbeatAtMillis: number;
  lastSeenAtMillis: number;
  showOnlineStatus: boolean;
  sendReadReceipts: boolean;
  showPreviews: boolean;
  themePreference?: MessagingThemePreference;
}

export interface UserDirectoryEntry {
  uid: string;
  displayName: string;
  emailMasked: string;
  avatarUrl: string;
  bio: string;
  online: boolean;
  lastHeartbeatAtMillis: number;
  showOnlineStatus: boolean;
}

export interface PrivateMessagingConfig {
  userId: string;
  phoneNumberE164: string;
  countryCode: string;
  phoneHash: string;
  phoneVerified: boolean;
  showPreviews: boolean;
  showOnlineStatus: boolean;
  sendReadReceipts: boolean;
  themePreference: MessagingThemePreference;
}

export interface BlockedUserEntry {
  userId: string;
  blockedUid: string;
  blockedDisplayName: string;
  reason: string;
  createdAtMillis: number;
}

export interface PhoneLookupResult {
  registered: boolean;
  uid?: string;
  displayName?: string;
  avatarUrl?: string;
  phoneLast4?: string;
  phoneE164: string;
  phoneHash: string;
}

export interface ParticipantSummary {
  displayName: string;
  avatarUrl: string;
  phoneLast4?: string;
  emailMasked?: string;
}

export interface MessagingConversation {
  id: string;
  type: 'DIRECT';
  title: string;
  photoUrl: string;
  participantUids: string[];
  adminUids: string[];
  createdByUid: string;
  participantProfiles: Record<string, ParticipantSummary>;
  unreadCounts: Record<string, number>;
  lastMessageId: string;
  lastMessageText: string;
  lastMessageType: string;
  lastMessageSenderUid: string;
  lastMessageAtMillis: number;
}

export interface MessagingChatMessage {
  id: string;
  conversationId: string;
  senderUid: string;
  senderName: string;
  recipientUid: string;
  type: MessagingMessageType;
  text: string;
  mediaUrl?: string;
  mediaStoragePath?: string;
  mediaMimeType?: string;
  mediaFileName?: string;
  mediaSizeBytes?: number;
  mediaDurationMs?: number;
  callId?: string;
  callType?: CallType;
  callStatus?: CallStatus;
  callDurationSec?: number;
  replyToMessageId?: string;
  replyToSenderName?: string;
  replyToPreview?: string;
  forwardedFromUid?: string;
  reactions: Record<string, string[]>;
  deliveredToUids: string[];
  readByUids: string[];
  deletedForUids: string[];
  deletedForEveryone: boolean;
  editedAtMillis?: number | null;
  clientCreatedAtMillis: number;
  pendingLocal?: boolean;
}

export interface TypingState {
  uid: string;
  displayName: string;
  typing: boolean;
  updatedAtMillis: number;
}

export interface CallSignalingSession {
  id: string;
  conversationId: string;
  callerUid: string;
  callerName: string;
  calleeUid: string;
  calleeName: string;
  callType: CallType;
  status: CallStatus;
  offerSdp?: string;
  answerSdp?: string;
  startedAtMillis: number;
  endedAtMillis?: number;
}

export interface CallHistoryEntry {
  id: string;
  conversationId: string;
  peerUid: string;
  peerName: string;
  peerAvatarUrl: string;
  callType: CallType;
  status: CallStatus;
  direction: 'INCOMING' | 'OUTGOING';
  startedAtMillis: number;
  endedAtMillis?: number;
  durationSec: number;
}

export interface PendingVoiceMessageConfirmation {
  id: string;
  conversationId: string;
  recipientUid: string;
  recipientName: string;
  messageText: string;
  createdAt: number;
}

export interface FirebaseWebConfig {
  apiKey: string;
  authDomain: string;
  projectId: string;
  storageBucket: string;
  messagingSenderId: string;
  appId: string;
  databaseId: string;
  vapidKey?: string;
}
