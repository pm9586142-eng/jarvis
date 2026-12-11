import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  endBefore,
  getDoc,
  getDocs,
  limit,
  limitToLast,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from 'firebase/firestore';
import { getDownloadURL, ref as storageRef, uploadBytesResumable } from 'firebase/storage';
import {
  BlockedUserEntry,
  CallHistoryEntry,
  CallStatus,
  CallType,
  MessagingChatMessage,
  MessagingConversation,
  MessagingMessageType,
  MessagingPublicProfile,
  MessagingThemePreference,
  ParticipantSummary,
  PhoneLookupResult,
  PrivateMessagingConfig,
  TypingState,
  UserDirectoryEntry,
} from '../types/messages';
import { getWebFirebaseServices } from './firebaseClient';
import {
  buildDirectConversationId,
  isValidE164PhoneNumber,
  maskEmailAddress,
  maskPhoneNumber,
  normalizePhoneToE164,
  sha256Hex,
} from './phoneUtils.js';

export const MAX_ATTACHMENT_BYTES = 25 * 1024 * 1024;
const ALLOWED_MIME_REGEX =
  /^(image\/(jpeg|jpg|png|webp|gif)|video\/(mp4|webm|quicktime|3gpp)|audio\/(mpeg|mp4|aac|ogg|wav|webm|x-m4a)|application\/pdf|text\/plain|application\/msword|application\/vnd\.openxmlformats-officedocument\.wordprocessingml\.document|application\/vnd\.ms-excel|application\/vnd\.openxmlformats-officedocument\.spreadsheetml\.sheet|application\/vnd\.ms-powerpoint|application\/vnd\.openxmlformats-officedocument\.presentationml\.presentation|application\/zip|application\/x-zip-compressed)$/i;

function resolveApiUrl(path: string): string {
  const base =
    typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL
      ? String(import.meta.env.VITE_API_BASE_URL).trim().replace(/\/+$/, '')
      : '';
  return `${base}${path}`;
}

function toMillis(ts: unknown, fallback = Date.now()): number {
  if (typeof ts === 'number' && Number.isFinite(ts)) return ts;
  if (ts && typeof (ts as Timestamp).toMillis === 'function') {
    return (ts as Timestamp).toMillis();
  }
  return fallback;
}

function makeClientId(prefix: string): string {
  const rand = Math.random().toString(36).slice(2, 9);
  return `${prefix}_${Date.now()}_${rand}`.replace(/[^a-zA-Z0-9_-]/g, '');
}

function mapDocToMessage(
  id: string,
  conversationId: string,
  data: Record<string, unknown>,
  pendingLocal = false
): MessagingChatMessage {
  return {
    id,
    conversationId: String(data.conversationId || conversationId),
    senderUid: String(data.senderUid || ''),
    senderName: String(data.senderName || 'AM AI User'),
    recipientUid: String(data.recipientUid || ''),
    type: (data.type || 'TEXT') as MessagingMessageType,
    text: String(data.text || ''),
    mediaUrl: data.mediaUrl ? String(data.mediaUrl) : undefined,
    mediaStoragePath: data.mediaStoragePath ? String(data.mediaStoragePath) : undefined,
    mediaMimeType: data.mediaMimeType ? String(data.mediaMimeType) : undefined,
    mediaFileName: data.mediaFileName ? String(data.mediaFileName) : undefined,
    mediaSizeBytes: typeof data.mediaSizeBytes === 'number' ? data.mediaSizeBytes : undefined,
    mediaDurationMs: typeof data.mediaDurationMs === 'number' ? data.mediaDurationMs : undefined,
    callId: data.callId ? String(data.callId) : undefined,
    callType: data.callType ? (String(data.callType) as CallType) : undefined,
    callStatus: data.callStatus ? (String(data.callStatus) as CallStatus) : undefined,
    callDurationSec: typeof data.callDurationSec === 'number' ? data.callDurationSec : undefined,
    replyToMessageId: data.replyToMessageId ? String(data.replyToMessageId) : undefined,
    replyToSenderName: data.replyToSenderName ? String(data.replyToSenderName) : undefined,
    replyToPreview: data.replyToPreview ? String(data.replyToPreview) : undefined,
    forwardedFromUid: data.forwardedFromUid ? String(data.forwardedFromUid) : undefined,
    reactions: (data.reactions || {}) as Record<string, string[]>,
    deliveredToUids: Array.isArray(data.deliveredToUids) ? (data.deliveredToUids as string[]) : [],
    readByUids: Array.isArray(data.readByUids) ? (data.readByUids as string[]) : [],
    deletedForUids: Array.isArray(data.deletedForUids) ? (data.deletedForUids as string[]) : [],
    deletedForEveryone: Boolean(data.deletedForEveryone),
    editedAtMillis: typeof data.editedAtMillis === 'number' ? data.editedAtMillis : null,
    clientCreatedAtMillis: Number(
      data.clientCreatedAtMillis || toMillis(data.createdAt, Date.now())
    ),
    pendingLocal,
  };
}

export async function ensureUserMessagingProfile(params: {
  displayName?: string;
  email?: string;
  avatarUrl?: string;
  countryCode?: string;
}): Promise<{
  publicProfile: MessagingPublicProfile;
  privateConfig: PrivateMessagingConfig;
} | null> {
  const svc = getWebFirebaseServices();
  const user = svc?.auth.currentUser;
  if (!svc || !user) return null;

  const uid = user.uid;
  const pubRef = doc(svc.db, 'messagingUsers', uid);
  const privRef = doc(svc.db, 'users', uid, 'private', 'messaging');
  const dirRef = doc(svc.db, 'userDirectory', uid);

  const [pubSnap, privSnap] = await Promise.all([
    getDoc(pubRef).catch(() => null),
    getDoc(privRef).catch(() => null),
  ]);

  const nowMs = Date.now();
  const authPhone = String(user.phoneNumber || '').trim();
  const phoneVerified = Boolean(authPhone && isValidE164PhoneNumber(authPhone));
  const phoneHash = phoneVerified ? await sha256Hex(authPhone) : '';
  const phoneLast4 = phoneVerified ? authPhone.slice(-4) : '';

  const existingPriv = privSnap?.exists() ? privSnap.data() : null;
  const existingPub = pubSnap?.exists() ? pubSnap.data() : null;

  const showPreviews =
    typeof existingPriv?.showPreviews === 'boolean' ? existingPriv.showPreviews : true;
  const showOnlineStatus =
    typeof existingPriv?.showOnlineStatus === 'boolean' ? existingPriv.showOnlineStatus : true;
  const sendReadReceipts =
    typeof existingPriv?.sendReadReceipts === 'boolean' ? existingPriv.sendReadReceipts : true;
  const themePreference: MessagingThemePreference =
    existingPriv?.themePreference === 'LIGHT' ||
    existingPriv?.themePreference === 'DARK' ||
    existingPriv?.themePreference === 'SYSTEM'
      ? (existingPriv.themePreference as MessagingThemePreference)
      : 'DARK';

  const cleanName = String(
    params.displayName || user.displayName || existingPub?.displayName || 'AM AI User'
  )
    .trim()
    .slice(0, 100);
  const cleanEmail = String(params.email || user.email || existingPub?.email || '')
    .trim()
    .toLowerCase()
    .slice(0, 200);
  const cleanAvatar = String(params.avatarUrl || user.photoURL || existingPub?.avatarUrl || '')
    .trim()
    .slice(0, 1024);
  const cleanBio = String(existingPub?.bio || 'Available on AM AI Messages').slice(0, 160);
  const emailHash = cleanEmail ? await sha256Hex(cleanEmail) : '';
  const emailMasked = maskEmailAddress(cleanEmail);

  const pubPayload = {
    uid,
    displayName: cleanName,
    displayNameLower: cleanName.toLowerCase(),
    email: cleanEmail,
    emailLower: cleanEmail,
    avatarUrl: cleanAvatar,
    phoneLast4,
    phoneHash,
    phoneVerified,
    bio: cleanBio,
    online: true,
    lastHeartbeatAtMillis: nowMs,
    lastSeenAtMillis: nowMs,
    showOnlineStatus,
    sendReadReceipts,
    showPreviews,
    themePreference,
    updatedAt: serverTimestamp(),
  };

  if (!pubSnap?.exists()) {
    await setDoc(pubRef, {
      ...pubPayload,
      createdAt: serverTimestamp(),
    });
  } else {
    await updateDoc(pubRef, pubPayload);
  }

  await setDoc(privRef, {
    userId: uid,
    phoneNumberE164: authPhone,
    countryCode: String(params.countryCode || existingPriv?.countryCode || '+91'),
    phoneHash,
    phoneVerified,
    showPreviews,
    showOnlineStatus,
    sendReadReceipts,
    themePreference,
    updatedAt: serverTimestamp(),
  });

  await setDoc(dirRef, {
    uid,
    displayName: cleanName,
    displayNameLower: cleanName.toLowerCase(),
    emailMasked,
    emailHash,
    avatarUrl: cleanAvatar,
    bio: cleanBio,
    online: true,
    lastHeartbeatAtMillis: nowMs,
    showOnlineStatus,
    updatedAt: serverTimestamp(),
  });

  if (phoneVerified && phoneHash) {
    await setDoc(doc(svc.db, 'phoneDirectory', phoneHash), {
      uid,
      displayName: cleanName,
      avatarUrl: cleanAvatar,
      phoneLast4,
      updatedAt: serverTimestamp(),
    });
  }

  // Register on Express server directory cache (non-blocking)
  void user
    .getIdToken()
    .then((token) =>
      fetch(resolveApiUrl('/api/messages/users/register'), {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
          'X-Firebase-Id-Token': token,
        },
        body: JSON.stringify({
          displayName: cleanName,
          email: cleanEmail,
          avatarUrl: cleanAvatar,
          bio: cleanBio,
          online: true,
          showOnlineStatus,
        }),
      })
    )
    .catch(() => {});

  return {
    publicProfile: {
      uid,
      displayName: cleanName,
      displayNameLower: cleanName.toLowerCase(),
      email: cleanEmail,
      emailLower: cleanEmail,
      avatarUrl: cleanAvatar,
      phoneLast4,
      phoneHash,
      phoneVerified,
      bio: cleanBio,
      online: true,
      lastHeartbeatAtMillis: nowMs,
      lastSeenAtMillis: nowMs,
      showOnlineStatus,
      sendReadReceipts,
      showPreviews,
      themePreference,
    },
    privateConfig: {
      userId: uid,
      phoneNumberE164: authPhone,
      countryCode: String(params.countryCode || existingPriv?.countryCode || '+91'),
      phoneHash,
      phoneVerified,
      showPreviews,
      showOnlineStatus,
      sendReadReceipts,
      themePreference,
    },
  };
}

export async function saveWebFcmToken(token: string): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid || !token) return;
  const tokenHash = (await sha256Hex(`web_${token}`)).slice(0, 32);
  await setDoc(doc(svc.db, 'users', uid, 'fcmTokens', `web_${tokenHash}`), {
    userId: uid,
    token,
    platform: 'WEB',
    deviceLabel: typeof navigator !== 'undefined' ? navigator.platform || 'Web' : 'Web',
    updatedAt: serverTimestamp(),
  });
}

export async function updatePresenceHeartbeat(online: boolean): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) return;
  const nowMs = Date.now();
  try {
    await Promise.all([
      updateDoc(doc(svc.db, 'messagingUsers', uid), {
        online,
        lastHeartbeatAtMillis: online ? nowMs : 0,
        lastSeenAtMillis: nowMs,
        updatedAt: serverTimestamp(),
      }),
      updateDoc(doc(svc.db, 'userDirectory', uid), {
        online,
        lastHeartbeatAtMillis: online ? nowMs : 0,
        updatedAt: serverTimestamp(),
      }).catch(() => {}),
    ]);
  } catch {
    // ignore offline/teardown transient errors
  }
}

export async function updatePrivacySettings(patch: {
  showPreviews: boolean;
  showOnlineStatus: boolean;
  sendReadReceipts: boolean;
  themePreference?: MessagingThemePreference;
}): Promise<void> {
  const svc = getWebFirebaseServices();
  const user = svc?.auth.currentUser;
  if (!svc || !user) return;
  const uid = user.uid;
  const privPatch: Record<string, unknown> = {
    showPreviews: patch.showPreviews,
    showOnlineStatus: patch.showOnlineStatus,
    sendReadReceipts: patch.sendReadReceipts,
    updatedAt: serverTimestamp(),
  };
  const pubPatch: Record<string, unknown> = {
    showPreviews: patch.showPreviews,
    showOnlineStatus: patch.showOnlineStatus,
    sendReadReceipts: patch.sendReadReceipts,
    updatedAt: serverTimestamp(),
  };
  if (patch.themePreference) {
    privPatch.themePreference = patch.themePreference;
    pubPatch.themePreference = patch.themePreference;
  }
  await Promise.all([
    updateDoc(doc(svc.db, 'users', uid, 'private', 'messaging'), privPatch),
    updateDoc(doc(svc.db, 'messagingUsers', uid), pubPatch),
    updateDoc(doc(svc.db, 'userDirectory', uid), {
      showOnlineStatus: patch.showOnlineStatus,
      updatedAt: serverTimestamp(),
    }).catch(() => {}),
  ]);
}

export async function updateMessagingBio(bio: string): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) return;
  const cleanBio = bio.trim().slice(0, 160) || 'Available on AM AI Messages';
  await Promise.all([
    updateDoc(doc(svc.db, 'messagingUsers', uid), {
      bio: cleanBio,
      updatedAt: serverTimestamp(),
    }),
    updateDoc(doc(svc.db, 'userDirectory', uid), {
      bio: cleanBio,
      updatedAt: serverTimestamp(),
    }).catch(() => {}),
  ]);
}

export async function searchRegisteredAmAiUsers(
  rawQuery: string
): Promise<UserDirectoryEntry[]> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) {
    throw new Error('Sign in with your AM AI account to search registered users.');
  }

  const clean = rawQuery.trim();
  if (clean.length < 2) return [];
  const qLower = clean.toLowerCase();

  // 1) Try Express authenticated search endpoint first
  try {
    const idToken = await me.getIdToken();
    const res = await fetch(
      resolveApiUrl(`/api/messages/users/search?q=${encodeURIComponent(clean)}`),
      {
        headers: {
          Authorization: `Bearer ${idToken}`,
          'X-Firebase-Id-Token': idToken,
        },
      }
    );
    if (res.ok) {
      const json = (await res.json()) as { ok?: boolean; users?: UserDirectoryEntry[] };
      if (json.ok && Array.isArray(json.users) && json.users.length > 0) {
        return json.users.filter((u) => u.uid !== me.uid);
      }
    }
  } catch {
    // Fallback to Firestore userDirectory query directly below
  }

  // 2) Fallback: Direct Firestore capped query on userDirectory
  const results = new Map<string, UserDirectoryEntry>();
  if (qLower.includes('@')) {
    const emailHash = await sha256Hex(qLower);
    const emailSnap = await getDocs(
      query(collection(svc.db, 'userDirectory'), where('emailHash', '==', emailHash), limit(15))
    ).catch(() => null);
    emailSnap?.forEach((d) => {
      if (d.id === me.uid) return;
      const data = d.data();
      results.set(d.id, {
        uid: d.id,
        displayName: String(data.displayName || 'AM AI User'),
        emailMasked: String(data.emailMasked || ''),
        avatarUrl: String(data.avatarUrl || ''),
        bio: String(data.bio || 'Available on AM AI Messages'),
        online: Boolean(data.online),
        lastHeartbeatAtMillis: Number(data.lastHeartbeatAtMillis || 0),
        showOnlineStatus: data.showOnlineStatus !== false,
      });
    });
  }

  const batchSnap = await getDocs(
    query(collection(svc.db, 'userDirectory'), orderBy('displayNameLower'), limit(25))
  ).catch(() => null);
  batchSnap?.forEach((d) => {
    if (d.id === me.uid) return;
    const data = d.data();
    const nameLower = String(data.displayNameLower || data.displayName || '').toLowerCase();
    const maskedEmail = String(data.emailMasked || '').toLowerCase();
    if (nameLower.includes(qLower) || (maskedEmail && maskedEmail.includes(qLower))) {
      results.set(d.id, {
        uid: d.id,
        displayName: String(data.displayName || 'AM AI User'),
        emailMasked: String(data.emailMasked || ''),
        avatarUrl: String(data.avatarUrl || ''),
        bio: String(data.bio || 'Available on AM AI Messages'),
        online: Boolean(data.online),
        lastHeartbeatAtMillis: Number(data.lastHeartbeatAtMillis || 0),
        showOnlineStatus: data.showOnlineStatus !== false,
      });
    }
  });

  return Array.from(results.values()).sort((a, b) =>
    a.displayName.localeCompare(b.displayName)
  );
}

export async function lookupUserByPhone(
  rawInput: string,
  defaultDialCode = '+91'
): Promise<PhoneLookupResult> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) {
    throw new Error('Sign in with Google and link your Firebase session before looking up numbers.');
  }
  const phoneE164 = normalizePhoneToE164(rawInput, defaultDialCode);
  if (!isValidE164PhoneNumber(phoneE164)) {
    throw new Error('Enter a valid international mobile number with country code.');
  }
  const phoneHash = await sha256Hex(phoneE164);
  const snap = await getDoc(doc(svc.db, 'phoneDirectory', phoneHash));
  if (!snap.exists()) {
    return {
      registered: false,
      phoneE164,
      phoneHash,
    };
  }
  const data = snap.data();
  return {
    registered: true,
    uid: String(data.uid || ''),
    displayName: String(data.displayName || 'AM AI User'),
    avatarUrl: String(data.avatarUrl || ''),
    phoneLast4: String(data.phoneLast4 || maskPhoneNumber(phoneE164).slice(-4)),
    phoneE164,
    phoneHash,
  };
}

export async function createOrOpenDirectConversation(target: {
  uid: string;
  displayName: string;
  avatarUrl?: string;
  emailMasked?: string;
  phoneLast4?: string;
  currentDisplayName: string;
  currentAvatarUrl?: string;
}): Promise<string> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) throw new Error('Authentication required.');

  const convId = buildDirectConversationId(me.uid, target.uid);
  const convRef = doc(svc.db, 'conversations', convId);
  const snap = await getDoc(convRef);
  if (snap.exists()) {
    return convId;
  }

  const participants = [me.uid, target.uid].sort();
  await setDoc(convRef, {
    type: 'DIRECT',
    title: '',
    photoUrl: '',
    participantUids: participants,
    adminUids: [me.uid],
    createdByUid: me.uid,
    participantProfiles: {
      [me.uid]: {
        displayName: target.currentDisplayName || me.displayName || 'AM AI User',
        avatarUrl: target.currentAvatarUrl || me.photoURL || '',
        ...(me.email ? { emailMasked: maskEmailAddress(me.email) } : {}),
      },
      [target.uid]: {
        displayName: target.displayName || 'AM AI User',
        avatarUrl: target.avatarUrl || '',
        ...(target.emailMasked ? { emailMasked: target.emailMasked } : {}),
        ...(target.phoneLast4 ? { phoneLast4: target.phoneLast4 } : {}),
      },
    },
    unreadCounts: {
      [me.uid]: 0,
      [target.uid]: 0,
    },
    lastMessageId: '',
    lastMessageText: '',
    lastMessageType: 'TEXT',
    lastMessageSenderUid: me.uid,
    lastMessageAtMillis: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return convId;
}

export function subscribeConversations(
  uid: string,
  onChange: (items: MessagingConversation[]) => void,
  onError?: (err: Error) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !uid) {
    onChange([]);
    return () => {};
  }
  const q = query(
    collection(svc.db, 'conversations'),
    where('participantUids', 'array-contains', uid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const list: MessagingConversation[] = snap.docs
        .map((d) => {
          const data = d.data();
          if (data.type && data.type !== 'DIRECT') return null;
          return {
            id: d.id,
            type: 'DIRECT' as const,
            title: String(data.title || ''),
            photoUrl: String(data.photoUrl || ''),
            participantUids: Array.isArray(data.participantUids) ? data.participantUids : [],
            adminUids: Array.isArray(data.adminUids) ? data.adminUids : [],
            createdByUid: String(data.createdByUid || ''),
            participantProfiles: (data.participantProfiles || {}) as Record<
              string,
              ParticipantSummary
            >,
            unreadCounts: (data.unreadCounts || {}) as Record<string, number>,
            lastMessageId: String(data.lastMessageId || ''),
            lastMessageText: String(data.lastMessageText || ''),
            lastMessageType: String(data.lastMessageType || 'TEXT'),
            lastMessageSenderUid: String(data.lastMessageSenderUid || ''),
            lastMessageAtMillis: Number(data.lastMessageAtMillis || 0),
          };
        })
        .filter((c): c is MessagingConversation => Boolean(c));
      list.sort((a, b) => b.lastMessageAtMillis - a.lastMessageAtMillis);
      onChange(list);
    },
    (err) => {
      onError?.(err);
    }
  );
}

export function subscribePeerProfile(
  peerUid: string,
  onChange: (profile: MessagingPublicProfile | null) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !peerUid) {
    onChange(null);
    return () => {};
  }
  return onSnapshot(
    doc(svc.db, 'messagingUsers', peerUid),
    (snap) => {
      if (!snap.exists()) {
        onChange(null);
        return;
      }
      const d = snap.data();
      onChange({
        uid: String(d.uid || peerUid),
        displayName: String(d.displayName || 'AM AI User'),
        displayNameLower: d.displayNameLower ? String(d.displayNameLower) : undefined,
        email: d.email ? String(d.email) : undefined,
        emailLower: d.emailLower ? String(d.emailLower) : undefined,
        avatarUrl: String(d.avatarUrl || ''),
        phoneLast4: String(d.phoneLast4 || ''),
        phoneHash: String(d.phoneHash || ''),
        phoneVerified: Boolean(d.phoneVerified),
        bio: String(d.bio || ''),
        online: Boolean(d.online),
        lastHeartbeatAtMillis: Number(d.lastHeartbeatAtMillis || 0),
        lastSeenAtMillis: Number(d.lastSeenAtMillis || 0),
        showOnlineStatus: d.showOnlineStatus !== false,
        sendReadReceipts: d.sendReadReceipts !== false,
        showPreviews: d.showPreviews !== false,
        themePreference: d.themePreference as MessagingThemePreference | undefined,
      });
    },
    () => onChange(null)
  );
}

export function subscribeConversationMessages(
  conversationId: string,
  onChange: (items: MessagingChatMessage[], hasMore: boolean) => void,
  onError?: (err: Error) => void,
  messageLimit = 50
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !conversationId) {
    onChange([], false);
    return () => {};
  }
  const q = query(
    collection(svc.db, 'conversations', conversationId, 'messages'),
    orderBy('clientCreatedAtMillis', 'asc'),
    limitToLast(messageLimit)
  );
  return onSnapshot(
    q,
    { includeMetadataChanges: true },
    (snap) => {
      const items = snap.docs.map((d) =>
        mapDocToMessage(
          d.id,
          conversationId,
          d.data({ serverTimestamps: 'estimate' }) as Record<string, unknown>,
          d.metadata.hasPendingWrites
        )
      );
      items.sort((a, b) => a.clientCreatedAtMillis - b.clientCreatedAtMillis);
      onChange(items, snap.docs.length >= messageLimit);
    },
    (err) => onError?.(err)
  );
}

export async function loadOlderConversationMessages(
  conversationId: string,
  beforeClientCreatedAtMillis: number,
  pageSize = 30
): Promise<{ items: MessagingChatMessage[]; hasMore: boolean }> {
  const svc = getWebFirebaseServices();
  if (!svc || !conversationId) return { items: [], hasMore: false };
  const q = query(
    collection(svc.db, 'conversations', conversationId, 'messages'),
    orderBy('clientCreatedAtMillis', 'asc'),
    endBefore(beforeClientCreatedAtMillis),
    limitToLast(pageSize)
  );
  const snap = await getDocs(q);
  const items = snap.docs.map((d) =>
    mapDocToMessage(
      d.id,
      conversationId,
      d.data({ serverTimestamps: 'estimate' }) as Record<string, unknown>,
      false
    )
  );
  items.sort((a, b) => a.clientCreatedAtMillis - b.clientCreatedAtMillis);
  return { items, hasMore: snap.docs.length >= pageSize };
}

export function subscribeCallHistory(
  myUid: string,
  conversations: MessagingConversation[],
  onChange: (entries: CallHistoryEntry[]) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !myUid || conversations.length === 0) {
    onChange([]);
    return () => {};
  }

  const byConv = new Map<string, CallHistoryEntry[]>();
  const emitMerged = () => {
    const merged: CallHistoryEntry[] = [];
    for (const arr of byConv.values()) {
      merged.push(...arr);
    }
    merged.sort((a, b) => b.startedAtMillis - a.startedAtMillis);
    onChange(merged.slice(0, 60));
  };

  const unsubs = conversations.slice(0, 15).map((conv) => {
    const peerUid = conv.participantUids.find((u) => u !== myUid) || '';
    const peerSummary = peerUid ? conv.participantProfiles[peerUid] : undefined;
    const callsQuery = query(
      collection(svc.db, 'conversations', conv.id, 'calls'),
      orderBy('startedAtMillis', 'desc'),
      limit(10)
    );
    return onSnapshot(
      callsQuery,
      (snap) => {
        const list: CallHistoryEntry[] = snap.docs.map((d) => {
          const data = d.data();
          const callerUid = String(data.callerUid || '');
          const direction = callerUid === myUid ? 'OUTGOING' : 'INCOMING';
          const startedAtMillis = Number(data.startedAtMillis || 0);
          const endedAtMillis = data.endedAtMillis ? Number(data.endedAtMillis) : undefined;
          const status = (data.status || 'ENDED') as CallStatus;
          const durationSec =
            status === 'ENDED' && endedAtMillis && startedAtMillis
              ? Math.max(0, Math.round((endedAtMillis - startedAtMillis) / 1000))
              : 0;
          return {
            id: d.id,
            conversationId: conv.id,
            peerUid,
            peerName:
              direction === 'OUTGOING'
                ? String(data.calleeName || peerSummary?.displayName || 'AM AI Contact')
                : String(data.callerName || peerSummary?.displayName || 'AM AI Contact'),
            peerAvatarUrl: peerSummary?.avatarUrl || '',
            callType: (data.callType || 'AUDIO') as CallType,
            status,
            direction,
            startedAtMillis,
            endedAtMillis,
            durationSec,
          };
        });
        byConv.set(conv.id, list);
        emitMerged();
      },
      () => {
        byConv.delete(conv.id);
        emitMerged();
      }
    );
  });

  return () => {
    unsubs.forEach((u) => u());
  };
}

export function subscribeTypingStates(
  conversationId: string,
  myUid: string,
  onChange: (typers: TypingState[]) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !conversationId) {
    onChange([]);
    return () => {};
  }
  return onSnapshot(
    collection(svc.db, 'conversations', conversationId, 'typing'),
    (snap) => {
      const now = Date.now();
      const active: TypingState[] = [];
      for (const d of snap.docs) {
        const data = d.data();
        if (
          data.uid &&
          data.uid !== myUid &&
          data.typing === true &&
          now - Number(data.updatedAtMillis || 0) <= 8000
        ) {
          active.push({
            uid: String(data.uid),
            displayName: String(data.displayName || 'Someone'),
            typing: true,
            updatedAtMillis: Number(data.updatedAtMillis || now),
          });
        }
      }
      onChange(active);
    },
    () => onChange([])
  );
}

export async function setTypingStatus(
  conversationId: string,
  displayName: string,
  typing: boolean
): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid || !conversationId) return;
  try {
    await setDoc(doc(svc.db, 'conversations', conversationId, 'typing', uid), {
      uid,
      displayName: displayName.slice(0, 100),
      typing,
      updatedAtMillis: Date.now(),
      updatedAt: serverTimestamp(),
    });
  } catch {
    // ignore transient typing errors
  }
}

export function subscribeBlockedUsers(
  uid: string,
  onChange: (items: BlockedUserEntry[]) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !uid) {
    onChange([]);
    return () => {};
  }
  return onSnapshot(
    collection(svc.db, 'users', uid, 'blockedUsers'),
    (snap) => {
      onChange(
        snap.docs.map((d) => {
          const data = d.data();
          return {
            userId: String(data.userId || uid),
            blockedUid: String(data.blockedUid || d.id),
            blockedDisplayName: String(data.blockedDisplayName || 'Blocked User'),
            reason: String(data.reason || ''),
            createdAtMillis: toMillis(data.createdAt, Date.now()),
          };
        })
      );
    },
    () => onChange([])
  );
}

export async function blockAmAiUser(
  blockedUid: string,
  blockedDisplayName: string,
  reason = 'Blocked by user'
): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid || !blockedUid || blockedUid === uid) return;
  await setDoc(doc(svc.db, 'users', uid, 'blockedUsers', blockedUid), {
    userId: uid,
    blockedUid,
    blockedDisplayName: blockedDisplayName.slice(0, 100),
    reason: reason.slice(0, 300),
    createdAt: serverTimestamp(),
  });
}

export async function unblockAmAiUser(blockedUid: string): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid || !blockedUid) return;
  await deleteDoc(doc(svc.db, 'users', uid, 'blockedUsers', blockedUid));
}

export async function reportAbuse(params: {
  reportedUid: string;
  conversationId?: string;
  messageId?: string;
  reason: string;
  details?: string;
}): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) throw new Error('Authentication required.');
  const reportId = makeClientId('rep');
  await setDoc(doc(svc.db, 'reports', reportId), {
    reporterUid: uid,
    reportedUid: params.reportedUid,
    ...(params.conversationId ? { conversationId: params.conversationId } : {}),
    ...(params.messageId ? { messageId: params.messageId } : {}),
    reason: params.reason.trim().slice(0, 120) || 'Spam or abuse',
    ...(params.details ? { details: params.details.trim().slice(0, 1000) } : {}),
    createdAt: serverTimestamp(),
  });
}

async function triggerPushNotification(params: {
  conversationId: string;
  recipientUids: string[];
  senderName: string;
  messagePreview: string;
  messageType: MessagingMessageType;
  callType?: CallType;
  callId?: string;
}): Promise<void> {
  const svc = getWebFirebaseServices();
  const user = svc?.auth.currentUser;
  if (!user || params.recipientUids.length === 0) return;
  try {
    const idToken = await user.getIdToken();
    await fetch(resolveApiUrl('/api/messages/notify'), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${idToken}`,
        'X-Firebase-Id-Token': idToken,
      },
      body: JSON.stringify(params),
    });
  } catch {
    // non-blocking notification dispatch
  }
}

export async function sendChatMessage(params: {
  conversation: MessagingConversation;
  senderName: string;
  type: MessagingMessageType;
  text: string;
  replyTo?: MessagingChatMessage | null;
  forwardedFromUid?: string;
  callMeta?: {
    callId: string;
    callType: CallType;
    callStatus: CallStatus;
    callDurationSec?: number;
  };
  media?: {
    url: string;
    storagePath: string;
    mimeType: string;
    fileName: string;
    sizeBytes: number;
    durationMs?: number;
  };
}): Promise<string> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) throw new Error('Sign in required to send messages.');

  const msgId = makeClientId('msg');
  const nowMs = Date.now();
  const cleanText = params.text.trim().slice(0, 8000);
  const recipientUid = params.conversation.participantUids.find((u) => u !== me.uid) || '';

  const payload: Record<string, unknown> = {
    conversationId: params.conversation.id,
    senderUid: me.uid,
    senderName: (params.senderName || me.displayName || 'AM AI User').slice(0, 100),
    recipientUid,
    type: params.type,
    text: cleanText,
    reactions: {},
    deliveredToUids: [me.uid],
    readByUids: [me.uid],
    deletedForUids: [],
    deletedForEveryone: false,
    clientCreatedAtMillis: nowMs,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  if (params.replyTo) {
    payload.replyToMessageId = params.replyTo.id;
    payload.replyToSenderName = params.replyTo.senderName.slice(0, 100);
    payload.replyToPreview = (params.replyTo.text || `[${params.replyTo.type}]`).slice(0, 300);
  }
  if (params.forwardedFromUid) {
    payload.forwardedFromUid = params.forwardedFromUid;
  }
  if (params.callMeta) {
    payload.callId = params.callMeta.callId;
    payload.callType = params.callMeta.callType;
    payload.callStatus = params.callMeta.callStatus;
    if (typeof params.callMeta.callDurationSec === 'number') {
      payload.callDurationSec = params.callMeta.callDurationSec;
    }
  }
  if (params.media) {
    payload.mediaUrl = params.media.url;
    payload.mediaStoragePath = params.media.storagePath;
    payload.mediaMimeType = params.media.mimeType;
    payload.mediaFileName = params.media.fileName.slice(0, 255);
    payload.mediaSizeBytes = params.media.sizeBytes;
    if (typeof params.media.durationMs === 'number') {
      payload.mediaDurationMs = params.media.durationMs;
    }
  }

  await setDoc(doc(svc.db, 'conversations', params.conversation.id, 'messages', msgId), payload);

  const summaryText =
    cleanText ||
    (params.type === 'VOICE'
      ? 'Voice message'
      : params.type === 'IMAGE'
        ? 'Photo'
        : params.type === 'VIDEO'
          ? 'Video'
          : params.type === 'DOCUMENT'
            ? params.media?.fileName || 'Document'
            : params.type === 'CALL_LOG'
              ? 'Call event'
              : 'Audio message');

  const nextUnread: Record<string, number> = { ...params.conversation.unreadCounts };
  const recipients: string[] = [];
  for (const pUid of params.conversation.participantUids) {
    if (pUid === me.uid) {
      nextUnread[pUid] = 0;
    } else {
      nextUnread[pUid] = Number(nextUnread[pUid] || 0) + 1;
      recipients.push(pUid);
    }
  }

  await updateDoc(doc(svc.db, 'conversations', params.conversation.id), {
    lastMessageId: msgId,
    lastMessageText: summaryText.slice(0, 500),
    lastMessageType: params.type,
    lastMessageSenderUid: me.uid,
    lastMessageAtMillis: nowMs,
    unreadCounts: nextUnread,
    updatedAt: serverTimestamp(),
  });

  if (params.type !== 'CALL_LOG') {
    void triggerPushNotification({
      conversationId: params.conversation.id,
      recipientUids: recipients,
      senderName: params.senderName || me.displayName || 'AM AI User',
      messagePreview: summaryText.slice(0, 140),
      messageType: params.type,
    });
  }

  return msgId;
}

export async function uploadAndSendMediaMessage(params: {
  conversation: MessagingConversation;
  senderName: string;
  file: Blob;
  fileName: string;
  mimeType: string;
  type: MessagingMessageType;
  caption?: string;
  durationMs?: number;
  replyTo?: MessagingChatMessage | null;
  onProgress?: (percent: number) => void;
}): Promise<string> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) throw new Error('Sign in required to send attachments.');

  const cleanMime = (params.mimeType || 'application/octet-stream').split(';')[0].trim().toLowerCase();
  if (!ALLOWED_MIME_REGEX.test(cleanMime)) {
    throw new Error('This file type is not supported for sharing.');
  }
  if (params.file.size <= 0 || params.file.size > MAX_ATTACHMENT_BYTES) {
    throw new Error('Attachment must be between 1 byte and 25 MB.');
  }

  const sortedParticipants = [...params.conversation.participantUids].sort();
  if (sortedParticipants.length !== 2) {
    throw new Error('Attachments are allowed only inside 1-to-1 conversations.');
  }

  const safeName = params.fileName.replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 120) || 'attachment';
  let path = `messaging_media/${params.conversation.id}/${me.uid}/${Date.now()}_${safeName}`;
  let customMetadata: Record<string, string> = {
    conversationId: params.conversation.id,
    senderUid: me.uid,
    participantA: sortedParticipants[0],
    participantB: sortedParticipants[1],
  };

  try {
    const token = await me.getIdToken();
    const authRes = await fetch(resolveApiUrl('/api/messages/attachments/authorize'), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
        'X-Firebase-Id-Token': token,
      },
      body: JSON.stringify({
        conversationId: params.conversation.id,
        fileName: safeName,
        mimeType: cleanMime,
        sizeBytes: params.file.size,
      }),
    });
    if (authRes.status === 403 || authRes.status === 400) {
      const errBody = (await authRes.json().catch(() => ({}))) as { error?: string };
      throw new Error(errBody.error || 'Attachment upload rejected by server policy.');
    }
    if (authRes.ok) {
      const authJson = (await authRes.json()) as {
        storagePath?: string;
        customMetadata?: Record<string, string>;
      };
      if (authJson.storagePath) path = authJson.storagePath;
      if (authJson.customMetadata) customMetadata = authJson.customMetadata;
    }
  } catch (err) {
    if (err instanceof Error && /rejected|participant|unsupported|25 MB/i.test(err.message)) {
      throw err;
    }
    // Proceed with validated participant metadata if Express endpoint is offline
  }

  const sRef = storageRef(svc.storage, path);
  const task = uploadBytesResumable(sRef, params.file, {
    contentType: cleanMime,
    customMetadata,
  });

  const downloadUrl = await new Promise<string>((resolve, reject) => {
    task.on(
      'state_changed',
      (snap) => {
        if (snap.totalBytes > 0) {
          params.onProgress?.(Math.round((snap.bytesTransferred / snap.totalBytes) * 100));
        }
      },
      (err) => reject(err),
      async () => {
        try {
          resolve(await getDownloadURL(task.snapshot.ref));
        } catch (err) {
          reject(err);
        }
      }
    );
  });

  return sendChatMessage({
    conversation: params.conversation,
    senderName: params.senderName,
    type: params.type,
    text: params.caption || '',
    replyTo: params.replyTo,
    media: {
      url: downloadUrl,
      storagePath: path,
      mimeType: cleanMime,
      fileName: safeName,
      sizeBytes: params.file.size,
      durationMs: params.durationMs,
    },
  });
}

export async function verifyAttachmentDownloadAccess(
  conversationId: string,
  storagePath?: string
): Promise<boolean> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!me) return false;
  if (!storagePath) return true;
  try {
    const token = await me.getIdToken();
    const res = await fetch(
      resolveApiUrl(
        `/api/messages/attachments/download?conversationId=${encodeURIComponent(
          conversationId
        )}&storagePath=${encodeURIComponent(storagePath)}`
      ),
      {
        headers: {
          Authorization: `Bearer ${token}`,
          'X-Firebase-Id-Token': token,
        },
      }
    );
    if (res.status === 403 || res.status === 401) return false;
    return true;
  } catch {
    return true;
  }
}

export async function editChatMessage(
  conversationId: string,
  messageId: string,
  newText: string
): Promise<void> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) return;
  await updateDoc(doc(svc.db, 'conversations', conversationId, 'messages', messageId), {
    text: newText.trim().slice(0, 8000),
    editedAtMillis: Date.now(),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteChatMessage(
  conversationId: string,
  message: MessagingChatMessage,
  mode: 'me' | 'everyone'
): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) return;
  const msgRef = doc(svc.db, 'conversations', conversationId, 'messages', message.id);
  if (mode === 'everyone' && message.senderUid === uid) {
    await updateDoc(msgRef, {
      deletedForEveryone: true,
      text: 'This message was deleted',
      mediaUrl: '',
      mediaStoragePath: '',
      mediaMimeType: '',
      mediaFileName: '',
      updatedAt: serverTimestamp(),
    });
  } else {
    const nextDeleted = Array.from(new Set([...message.deletedForUids, uid]));
    await updateDoc(msgRef, {
      deletedForUids: nextDeleted,
      updatedAt: serverTimestamp(),
    });
  }
}

export async function toggleMessageReaction(
  conversationId: string,
  message: MessagingChatMessage,
  emoji: string
): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) return;
  const current = { ...message.reactions };
  const users = new Set(current[emoji] || []);
  if (users.has(uid)) users.delete(uid);
  else users.add(uid);
  if (users.size === 0) delete current[emoji];
  else current[emoji] = Array.from(users);
  await updateDoc(doc(svc.db, 'conversations', conversationId, 'messages', message.id), {
    reactions: current,
    updatedAt: serverTimestamp(),
  });
}

export async function markConversationMessagesRead(
  conversation: MessagingConversation,
  messages: MessagingChatMessage[],
  sendReadReceipts = true
): Promise<void> {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) return;

  if ((conversation.unreadCounts[uid] || 0) > 0) {
    await updateDoc(doc(svc.db, 'conversations', conversation.id), {
      unreadCounts: { ...conversation.unreadCounts, [uid]: 0 },
      updatedAt: serverTimestamp(),
    }).catch(() => {});
  }

  const incoming = messages.filter((m) => m.senderUid !== uid);
  for (const msg of incoming.slice(-30)) {
    const needsDelivered = !msg.deliveredToUids.includes(uid);
    const needsRead = sendReadReceipts && !msg.readByUids.includes(uid);
    if (!needsDelivered && !needsRead) continue;
    const patch: Record<string, unknown> = { updatedAt: serverTimestamp() };
    if (needsDelivered) {
      patch.deliveredToUids = Array.from(new Set([...msg.deliveredToUids, uid]));
    }
    if (needsRead) {
      patch.readByUids = Array.from(new Set([...msg.readByUids, uid]));
    }
    await updateDoc(
      doc(svc.db, 'conversations', conversation.id, 'messages', msg.id),
      patch
    ).catch(() => {});
  }
}
