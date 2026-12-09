import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from 'firebase/firestore';
import { getDownloadURL, ref as storageRef, uploadBytesResumable } from 'firebase/storage';
import {
  BlockedUserEntry,
  MessagingChatMessage,
  MessagingConversation,
  MessagingMessageType,
  MessagingPublicProfile,
  ParticipantSummary,
  PhoneLookupResult,
  PrivateMessagingConfig,
  TypingState,
} from '../types/messages';
import { getWebFirebaseServices } from './firebaseClient';
import {
  buildDirectConversationId,
  isValidE164PhoneNumber,
  maskPhoneNumber,
  normalizePhoneToE164,
  sha256Hex,
} from './phoneUtils.js';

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

export async function ensureUserMessagingProfile(params: {
  displayName?: string;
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
  const allowGroupInvites =
    typeof existingPriv?.allowGroupInvites === 'boolean' ? existingPriv.allowGroupInvites : true;

  const cleanName = String(
    params.displayName || user.displayName || existingPub?.displayName || 'AM AI User'
  )
    .trim()
    .slice(0, 100);
  const cleanAvatar = String(params.avatarUrl || user.photoURL || existingPub?.avatarUrl || '')
    .trim()
    .slice(0, 1024);

  if (!pubSnap?.exists()) {
    await setDoc(pubRef, {
      uid,
      displayName: cleanName,
      avatarUrl: cleanAvatar,
      phoneLast4,
      phoneHash,
      phoneVerified,
      bio: String(existingPub?.bio || 'Available on AM AI Messages').slice(0, 160),
      online: true,
      lastHeartbeatAtMillis: nowMs,
      lastSeenAtMillis: nowMs,
      showOnlineStatus,
      sendReadReceipts,
      showPreviews,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } else {
    await updateDoc(pubRef, {
      displayName: cleanName,
      avatarUrl: cleanAvatar,
      phoneLast4,
      phoneHash,
      phoneVerified,
      online: true,
      lastHeartbeatAtMillis: nowMs,
      lastSeenAtMillis: nowMs,
      showOnlineStatus,
      sendReadReceipts,
      showPreviews,
      updatedAt: serverTimestamp(),
    });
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
    allowGroupInvites,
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

  return {
    publicProfile: {
      uid,
      displayName: cleanName,
      avatarUrl: cleanAvatar,
      phoneLast4,
      phoneHash,
      phoneVerified,
      bio: String(existingPub?.bio || 'Available on AM AI Messages'),
      online: true,
      lastHeartbeatAtMillis: nowMs,
      lastSeenAtMillis: nowMs,
      showOnlineStatus,
      sendReadReceipts,
      showPreviews,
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
      allowGroupInvites,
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
    await updateDoc(doc(svc.db, 'messagingUsers', uid), {
      online,
      lastHeartbeatAtMillis: online ? nowMs : 0,
      lastSeenAtMillis: nowMs,
      updatedAt: serverTimestamp(),
    });
  } catch {
    // ignore offline/teardown transient errors
  }
}

export async function updatePrivacySettings(patch: {
  showPreviews: boolean;
  showOnlineStatus: boolean;
  sendReadReceipts: boolean;
  allowGroupInvites: boolean;
}): Promise<void> {
  const svc = getWebFirebaseServices();
  const user = svc?.auth.currentUser;
  if (!svc || !user) return;
  const uid = user.uid;
  await Promise.all([
    updateDoc(doc(svc.db, 'users', uid, 'private', 'messaging'), {
      ...patch,
      updatedAt: serverTimestamp(),
    }),
    updateDoc(doc(svc.db, 'messagingUsers', uid), {
      showPreviews: patch.showPreviews,
      showOnlineStatus: patch.showOnlineStatus,
      sendReadReceipts: patch.sendReadReceipts,
      updatedAt: serverTimestamp(),
    }),
  ]);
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
      },
      [target.uid]: {
        displayName: target.displayName || 'AM AI User',
        avatarUrl: target.avatarUrl || '',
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

export async function createGroupConversation(params: {
  title: string;
  members: Array<{ uid: string; displayName: string; avatarUrl?: string }>;
  photoFile?: File | null;
  currentDisplayName: string;
  currentAvatarUrl?: string;
}): Promise<string> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) throw new Error('Authentication required.');

  const cleanTitle = params.title.trim().slice(0, 120);
  if (cleanTitle.length < 2) throw new Error('Group name must be at least 2 characters.');

  const participantSet = new Set([me.uid, ...params.members.map((m) => m.uid)]);
  if (participantSet.size < 2) {
    throw new Error('Select at least one other AM AI user for the group.');
  }

  let photoUrl = '';
  if (params.photoFile) {
    const avatarRef = storageRef(
      svc.storage,
      `messaging_avatars/${me.uid}/${Date.now()}_${params.photoFile.name.replace(/[^a-zA-Z0-9._-]/g, '_')}`
    );
    const task = await uploadBytesResumable(avatarRef, params.photoFile, {
      contentType: params.photoFile.type || 'image/jpeg',
    });
    photoUrl = await getDownloadURL(task.ref);
  }

  const groupId = makeClientId('grp');
  const participantUids = Array.from(participantSet);
  const participantProfiles: Record<string, ParticipantSummary> = {
    [me.uid]: {
      displayName: params.currentDisplayName || me.displayName || 'AM AI User',
      avatarUrl: params.currentAvatarUrl || me.photoURL || '',
    },
  };
  const unreadCounts: Record<string, number> = { [me.uid]: 0 };

  for (const m of params.members) {
    participantProfiles[m.uid] = {
      displayName: m.displayName || 'AM AI User',
      avatarUrl: m.avatarUrl || '',
    };
    unreadCounts[m.uid] = 0;
  }

  await setDoc(doc(svc.db, 'conversations', groupId), {
    type: 'GROUP',
    title: cleanTitle,
    photoUrl,
    participantUids,
    adminUids: [me.uid],
    createdByUid: me.uid,
    participantProfiles,
    unreadCounts,
    lastMessageId: '',
    lastMessageText: `Group "${cleanTitle}" created`,
    lastMessageType: 'SYSTEM',
    lastMessageSenderUid: me.uid,
    lastMessageAtMillis: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  return groupId;
}

export async function addGroupMembers(
  conversation: MessagingConversation,
  newMembers: Array<{ uid: string; displayName: string; avatarUrl?: string }>
): Promise<void> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) return;
  const mergedUids = Array.from(
    new Set([...conversation.participantUids, ...newMembers.map((m) => m.uid)])
  ).slice(0, 100);
  const updatedProfiles = { ...conversation.participantProfiles };
  const updatedUnread = { ...conversation.unreadCounts };
  for (const m of newMembers) {
    updatedProfiles[m.uid] = {
      displayName: m.displayName || 'AM AI User',
      avatarUrl: m.avatarUrl || '',
    };
    if (updatedUnread[m.uid] === undefined) updatedUnread[m.uid] = 0;
  }
  await updateDoc(doc(svc.db, 'conversations', conversation.id), {
    participantUids: mergedUids,
    participantProfiles: updatedProfiles,
    unreadCounts: updatedUnread,
    updatedAt: serverTimestamp(),
  });
}

export async function removeGroupMember(
  conversation: MessagingConversation,
  targetUid: string
): Promise<void> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) return;
  const nextParticipants = conversation.participantUids.filter((u) => u !== targetUid);
  let nextAdmins = conversation.adminUids.filter((u) => u !== targetUid);
  if (nextAdmins.length === 0 && nextParticipants.length > 0) {
    nextAdmins = [nextParticipants[0]];
  }
  await updateDoc(doc(svc.db, 'conversations', conversation.id), {
    participantUids: nextParticipants,
    adminUids: nextAdmins,
    updatedAt: serverTimestamp(),
  });
}

export async function promoteGroupAdmin(
  conversation: MessagingConversation,
  targetUid: string
): Promise<void> {
  const svc = getWebFirebaseServices();
  if (!svc?.auth.currentUser) return;
  const nextAdmins = Array.from(new Set([...conversation.adminUids, targetUid]));
  await updateDoc(doc(svc.db, 'conversations', conversation.id), {
    adminUids: nextAdmins,
    updatedAt: serverTimestamp(),
  });
}

export async function updateGroupInfo(
  conversationId: string,
  title: string,
  photoFile?: File | null
): Promise<void> {
  const svc = getWebFirebaseServices();
  const me = svc?.auth.currentUser;
  if (!svc || !me) return;
  const patch: Record<string, unknown> = {
    title: title.trim().slice(0, 120),
    updatedAt: serverTimestamp(),
  };
  if (photoFile) {
    const avatarRef = storageRef(
      svc.storage,
      `messaging_avatars/${me.uid}/${Date.now()}_${photoFile.name.replace(/[^a-zA-Z0-9._-]/g, '_')}`
    );
    const task = await uploadBytesResumable(avatarRef, photoFile, {
      contentType: photoFile.type || 'image/jpeg',
    });
    patch.photoUrl = await getDownloadURL(task.ref);
  }
  await updateDoc(doc(svc.db, 'conversations', conversationId), patch);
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
      const list: MessagingConversation[] = snap.docs.map((d) => {
        const data = d.data();
        return {
          id: d.id,
          type: data.type === 'GROUP' ? 'GROUP' : 'DIRECT',
          title: String(data.title || ''),
          photoUrl: String(data.photoUrl || ''),
          participantUids: Array.isArray(data.participantUids) ? data.participantUids : [],
          adminUids: Array.isArray(data.adminUids) ? data.adminUids : [],
          createdByUid: String(data.createdByUid || ''),
          participantProfiles: (data.participantProfiles || {}) as Record<string, ParticipantSummary>,
          unreadCounts: (data.unreadCounts || {}) as Record<string, number>,
          lastMessageId: String(data.lastMessageId || ''),
          lastMessageText: String(data.lastMessageText || ''),
          lastMessageType: String(data.lastMessageType || 'TEXT'),
          lastMessageSenderUid: String(data.lastMessageSenderUid || ''),
          lastMessageAtMillis: Number(data.lastMessageAtMillis || 0),
        };
      });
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
      });
    },
    () => onChange(null)
  );
}

export function subscribeConversationMessages(
  conversationId: string,
  onChange: (items: MessagingChatMessage[]) => void,
  onError?: (err: Error) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !conversationId) {
    onChange([]);
    return () => {};
  }
  const col = collection(svc.db, 'conversations', conversationId, 'messages');
  return onSnapshot(
    col,
    { includeMetadataChanges: true },
    (snap) => {
      const items: MessagingChatMessage[] = snap.docs.map((d) => {
        const data = d.data({ serverTimestamps: 'estimate' });
        return {
          id: d.id,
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
          replyToMessageId: data.replyToMessageId ? String(data.replyToMessageId) : undefined,
          replyToSenderName: data.replyToSenderName ? String(data.replyToSenderName) : undefined,
          replyToPreview: data.replyToPreview ? String(data.replyToPreview) : undefined,
          forwardedFromUid: data.forwardedFromUid ? String(data.forwardedFromUid) : undefined,
          reactions: (data.reactions || {}) as Record<string, string[]>,
          deliveredToUids: Array.isArray(data.deliveredToUids) ? data.deliveredToUids : [],
          readByUids: Array.isArray(data.readByUids) ? data.readByUids : [],
          deletedForUids: Array.isArray(data.deletedForUids) ? data.deletedForUids : [],
          deletedForEveryone: Boolean(data.deletedForEveryone),
          editedAtMillis: typeof data.editedAtMillis === 'number' ? data.editedAtMillis : null,
          clientCreatedAtMillis: Number(
            data.clientCreatedAtMillis || toMillis(data.createdAt, Date.now())
          ),
          pendingLocal: d.metadata.hasPendingWrites,
        };
      });
      items.sort((a, b) => a.clientCreatedAtMillis - b.clientCreatedAtMillis);
      onChange(items);
    },
    (err) => onError?.(err)
  );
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
  const recipientUid =
    params.conversation.type === 'DIRECT'
      ? params.conversation.participantUids.find((u) => u !== me.uid) || ''
      : '';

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
    payload.replyToPreview = (
      params.replyTo.text || `[${params.replyTo.type}]`
    ).slice(0, 300);
  }
  if (params.forwardedFromUid) {
    payload.forwardedFromUid = params.forwardedFromUid;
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

  void triggerPushNotification({
    conversationId: params.conversation.id,
    recipientUids: recipients,
    senderName: params.senderName || me.displayName || 'AM AI User',
    messagePreview: summaryText.slice(0, 140),
    messageType: params.type,
  });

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
  if (params.file.size > 25 * 1024 * 1024) {
    throw new Error('Attachment exceeds maximum 25 MB limit.');
  }

  const safeName = params.fileName.replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 120);
  const path = `messaging_media/${params.conversation.id}/${me.uid}/${Date.now()}_${safeName}`;
  const sRef = storageRef(svc.storage, path);

  const task = uploadBytesResumable(sRef, params.file, {
    contentType: params.mimeType || 'application/octet-stream',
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
      mimeType: params.mimeType || 'application/octet-stream',
      fileName: safeName,
      sizeBytes: params.file.size,
      durationMs: params.durationMs,
    },
  });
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
