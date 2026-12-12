import React, { useEffect, useMemo, useState } from 'react';
import { User } from 'firebase/auth';
import {
  MessageSquare,
  Phone,
  Settings,
  ShieldCheck,
  Users,
} from 'lucide-react';
import {
  createOrOpenDirectConversation,
  ensureUserMessagingProfile,
  loadOlderConversationMessages,
  markConversationMessagesRead,
  subscribeCallHistory,
  subscribeConversationMessages,
  subscribePeerProfile,
  subscribeTypingStates,
  unblockAmAiUser,
  updatePrivacySettings,
} from '../services/messagingService';
import { signInWebFirebaseWithGooglePopup } from '../services/firebaseClient';
import {
  BlockedUserEntry,
  CallHistoryEntry,
  CallType,
  FirebaseWebConfig,
  MessagesWorkspaceTab,
  MessagingChatMessage,
  MessagingConversation,
  MessagingPublicProfile,
  PrivateMessagingConfig,
  TypingState,
  UserDirectoryEntry,
} from '../types/messages';
import { ChatThreadPane } from '../components/messages/ChatThreadPane';
import { ConversationListPane } from '../components/messages/ConversationListPane';
import { MessagesPrivacyModal } from '../components/messages/MessagesPrivacyModal';
import { NewChatLookupModal } from '../components/messages/NewChatLookupModal';

interface MessagesWorkspaceViewProps {
  firebaseUser: User | null;
  firebaseConfig: FirebaseWebConfig | null;
  firebaseInitError: string | null;
  amDisplayName: string;
  amAvatarUrl?: string;
  conversations: MessagingConversation[];
  blockedUsers: BlockedUserEntry[];
  privateConfig: PrivateMessagingConfig | null;
  selectedConversationId: string | null;
  onSelectConversation: (conversationId: string | null) => void;
  onRetryFirebaseInit: () => Promise<void>;
  onStartCall: (
    conversation: MessagingConversation,
    callType: CallType,
    calleeUid: string,
    calleeName: string
  ) => void;
  onPrivacyUpdated: (config: PrivateMessagingConfig) => void;
  openNewChatSignal?: number;
}

export const MessagesWorkspaceView: React.FC<MessagesWorkspaceViewProps> = ({
  firebaseUser,
  firebaseInitError,
  amDisplayName,
  amAvatarUrl,
  conversations,
  blockedUsers,
  privateConfig,
  selectedConversationId,
  onSelectConversation,
  onStartCall,
  onPrivacyUpdated,
  openNewChatSignal = 0,
}) => {
  const [activeTab, setActiveTab] = useState<MessagesWorkspaceTab>('CHATS');
  const [peerProfiles, setPeerProfiles] = useState<
    Record<string, MessagingPublicProfile | null>
  >({});
  const [callHistory, setCallHistory] = useState<CallHistoryEntry[]>([]);
  const [messages, setMessages] = useState<MessagingChatMessage[]>([]);
  const [hasMoreMessages, setHasMoreMessages] = useState(false);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [typingStates, setTypingStates] = useState<TypingState[]>([]);
  const [showNewChatModal, setShowNewChatModal] = useState(false);
  const [showPrivacyModal, setShowPrivacyModal] = useState(false);
  const [signingIn, setSigningIn] = useState(false);

  const myUid = firebaseUser?.uid || '';
  const blockedUidSet = useMemo(
    () => new Set(blockedUsers.map((b) => b.blockedUid)),
    [blockedUsers]
  );

  const themeMode: 'dark' | 'light' = useMemo(() => {
    const pref = privateConfig?.themePreference || 'DARK';
    if (pref === 'LIGHT') return 'light';
    if (pref === 'DARK') return 'dark';
    if (typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: light)').matches) {
      return 'light';
    }
    return 'dark';
  }, [privateConfig?.themePreference]);

  const isDark = themeMode === 'dark';

  useEffect(() => {
    if (openNewChatSignal > 0) {
      setShowNewChatModal(true);
    }
  }, [openNewChatSignal]);

  const directPeerUids = useMemo(() => {
    if (!myUid) return [];
    const uids = new Set<string>();
    for (const c of conversations.slice(0, 30)) {
      const peer = c.participantUids.find((u) => u !== myUid);
      if (peer) uids.add(peer);
    }
    return Array.from(uids);
  }, [conversations, myUid]);

  useEffect(() => {
    if (!firebaseUser || directPeerUids.length === 0) return undefined;
    const unsubs = directPeerUids.map((peerUid) =>
      subscribePeerProfile(peerUid, (profile) => {
        setPeerProfiles((prev) => ({ ...prev, [peerUid]: profile }));
      })
    );
    return () => {
      unsubs.forEach((u) => u());
    };
  }, [firebaseUser, directPeerUids]);

  useEffect(() => {
    if (!firebaseUser || !myUid) {
      setCallHistory([]);
      return undefined;
    }
    return subscribeCallHistory(myUid, conversations, setCallHistory);
  }, [firebaseUser, myUid, conversations]);

  const activeConversation = useMemo(
    () => conversations.find((c) => c.id === selectedConversationId) || null,
    [conversations, selectedConversationId]
  );

  useEffect(() => {
    if (!firebaseUser || !activeConversation) {
      setMessages([]);
      setHasMoreMessages(false);
      setTypingStates([]);
      return undefined;
    }
    const unsubMsgs = subscribeConversationMessages(
      activeConversation.id,
      (items, more) => {
        setMessages((prev) => {
          const olderRetained = prev.filter(
            (m) =>
              items.length > 0 &&
              m.clientCreatedAtMillis < items[0].clientCreatedAtMillis
          );
          return [...olderRetained, ...items];
        });
        setHasMoreMessages(more);
      }
    );
    const unsubTyping = subscribeTypingStates(activeConversation.id, myUid, setTypingStates);
    return () => {
      unsubMsgs();
      unsubTyping();
    };
  }, [firebaseUser, activeConversation, myUid]);

  useEffect(() => {
    if (!firebaseUser || !activeConversation || messages.length === 0) return;
    const sendReceipts = privateConfig?.sendReadReceipts !== false;
    void markConversationMessagesRead(activeConversation, messages, sendReceipts);
  }, [firebaseUser, activeConversation, messages, privateConfig?.sendReadReceipts]);

  const handleLoadOlder = async () => {
    if (!activeConversation || messages.length === 0 || loadingOlder) return;
    setLoadingOlder(true);
    try {
      const oldest = messages[0].clientCreatedAtMillis;
      const { items, hasMore } = await loadOlderConversationMessages(
        activeConversation.id,
        oldest,
        30
      );
      if (items.length > 0) {
        setMessages((prev) => {
          const seen = new Set(items.map((i) => i.id));
          return [...items, ...prev.filter((p) => !seen.has(p.id))];
        });
      }
      setHasMoreMessages(hasMore);
    } finally {
      setLoadingOlder(false);
    }
  };

  const handleStartDirectChat = async (user: UserDirectoryEntry) => {
    const convId = await createOrOpenDirectConversation({
      uid: user.uid,
      displayName: user.displayName,
      avatarUrl: user.avatarUrl,
      emailMasked: user.emailMasked,
      currentDisplayName: amDisplayName,
      currentAvatarUrl: amAvatarUrl,
    });
    onSelectConversation(convId);
    setActiveTab('CHATS');
  };

  const activePeerUid = activeConversation
    ? activeConversation.participantUids.find((u) => u !== myUid) || ''
    : '';

  const railItems: Array<{
    id: MessagesWorkspaceTab;
    label: string;
    icon: React.ComponentType<{ className?: string }>;
  }> = [
    { id: 'CHATS', label: 'Chats', icon: MessageSquare },
    { id: 'CALLS', label: 'Calls', icon: Phone },
    { id: 'CONTACTS', label: 'Contacts', icon: Users },
    { id: 'SETTINGS', label: 'Settings', icon: Settings },
  ];

  return (
    <div
      data-testid="am-ai-messages-workspace"
      className={`relative h-[calc(100vh-140px)] min-h-[560px] rounded-2xl overflow-hidden border flex flex-col ${
        isDark
          ? 'bg-[#020718] border-[#1D7AFC]/50 text-white shadow-[0_0_40px_rgba(29,122,252,0.18)]'
          : 'bg-[#F3F7FF] border-[#93C5FD] text-slate-900 shadow-xl'
      }`}
    >
      {isDark && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 opacity-60"
          style={{
            background:
              'radial-gradient(circle at 12% 18%, rgba(0, 210, 255, 0.14), transparent 38%), radial-gradient(circle at 86% 82%, rgba(124, 58, 237, 0.16), transparent 42%)',
          }}
        />
      )}

      {!firebaseUser && (
        <div
          className={`relative z-10 p-3.5 border-b flex flex-wrap items-center justify-between gap-3 ${
            isDark
              ? 'bg-[#06112B]/95 border-[#1D7AFC]/35'
              : 'bg-blue-50 border-blue-200'
          }`}
        >
          <div>
            <p className="text-xs font-bold">
              {firebaseInitError ? 'Firebase Web Configuration Needed' : 'Sign in with AM AI Account'}
            </p>
            <p className="text-[11px] opacity-75">
              {firebaseInitError ||
                'Sign in with Google once to connect AM AI Messages across Android & Web.'}
            </p>
          </div>
          {!firebaseInitError && (
            <button
              type="button"
              data-testid="messages-google-signin-btn"
              disabled={signingIn}
              onClick={async () => {
                setSigningIn(true);
                try {
                  const user = await signInWebFirebaseWithGooglePopup();
                  await ensureUserMessagingProfile({
                    displayName: amDisplayName || user.displayName || 'AM AI User',
                    email: user.email || '',
                    avatarUrl: amAvatarUrl || user.photoURL || '',
                  });
                } finally {
                  setSigningIn(false);
                }
              }}
              className="px-4 py-2 rounded-xl bg-gradient-to-r from-[#0099FF] to-[#7C3AED] hover:opacity-95 text-white text-xs font-bold flex items-center gap-2 cursor-pointer disabled:opacity-50 shadow-[0_0_18px_rgba(37,99,235,0.45)]"
            >
              <ShieldCheck className="w-4 h-4" />
              <span>{signingIn ? 'Signing in...' : 'Sign in with Google'}</span>
            </button>
          )}
        </div>
      )}

      <div className="relative z-10 flex-1 min-h-0 flex">
        {/* Left Navigation Rail (desktop/tablet) */}
        <aside
          className={`hidden md:flex w-[92px] shrink-0 flex-col justify-between py-4 px-2.5 border-r ${
            isDark
              ? 'bg-[#040B20]/95 border-[#1D7AFC]/30'
              : 'bg-white/95 border-blue-100'
          }`}
        >
          <div className="space-y-2.5">
            <div className="flex flex-col items-center pb-3">
              <div className="w-12 h-12 rounded-full p-[2.5px] bg-gradient-to-tr from-[#00F0FF] via-[#1D7AFC] to-[#A855F7] shadow-[0_0_20px_rgba(0,210,255,0.45)]">
                <div
                  className={`w-full h-full rounded-full flex items-center justify-center font-black text-xs tracking-wider ${
                    isDark ? 'bg-[#030A1C] text-[#60EFFF]' : 'bg-white text-[#0066FF]'
                  }`}
                >
                  AM
                </div>
              </div>
              <span className="text-[10px] font-extrabold mt-1.5 tracking-wide bg-gradient-to-r from-[#38BDF8] to-[#C084FC] bg-clip-text text-transparent">
                AM AI
              </span>
            </div>

            {railItems.map(({ id, label, icon: Icon }) => {
              const selected = activeTab === id;
              return (
                <button
                  key={id}
                  type="button"
                  data-testid={`rail-tab-${id.toLowerCase()}`}
                  onClick={() => setActiveTab(id)}
                  className={`w-full py-2.5 rounded-xl flex flex-col items-center gap-1 transition-all cursor-pointer border ${
                    selected
                      ? 'bg-gradient-to-b from-[#0E46A3] to-[#1D4ED8]/80 border-[#38BDF8]/70 text-white shadow-[0_0_16px_rgba(0,180,255,0.3)]'
                      : isDark
                        ? 'border-transparent text-slate-400 hover:bg-[#0B193B] hover:text-white'
                        : 'border-transparent text-slate-600 hover:bg-blue-50'
                  }`}
                >
                  <Icon className="w-4 h-4" />
                  <span className="text-[10px] font-semibold">{label}</span>
                </button>
              );
            })}
          </div>

          {/* Bottom User Profile Pill */}
          <button
            type="button"
            onClick={() => setActiveTab('SETTINGS')}
            className={`p-2 rounded-xl border flex flex-col items-center gap-1 cursor-pointer transition-colors ${
              isDark
                ? 'bg-[#071330] border-[#1D7AFC]/35 hover:border-[#38BDF8]'
                : 'bg-blue-50/70 border-blue-200 hover:border-[#0066FF]'
            }`}
          >
            <div className="relative">
              {amAvatarUrl ? (
                <img
                  src={amAvatarUrl}
                  alt={amDisplayName}
                  className="w-8 h-8 rounded-full object-cover border border-[#38BDF8]/60"
                />
              ) : (
                <div className="w-8 h-8 rounded-full bg-gradient-to-br from-[#0099FF]/30 to-[#7C3AED]/30 border border-[#38BDF8]/40 flex items-center justify-center text-[10px] font-bold text-[#60EFFF]">
                  {amDisplayName.slice(0, 2).toUpperCase()}
                </div>
              )}
              <span
                className={`absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-[#10E87C] border-2 ${
                  isDark ? 'border-[#071330]' : 'border-white'
                }`}
              />
            </div>
            <span className="text-[9px] font-semibold text-[#10E87C]">Online</span>
            <span className="text-[10px] font-bold truncate max-w-full">{amDisplayName}</span>
          </button>
        </aside>

        {/* Left List Pane */}
        <div
          className={`w-full md:w-[330px] lg:w-[360px] shrink-0 h-full flex flex-col ${
            activeConversation ? 'hidden md:flex' : 'flex'
          }`}
        >
          {/* Mobile Tab Bar */}
          <div
            className={`md:hidden flex border-b ${
              isDark ? 'bg-[#040B20] border-[#1D7AFC]/30' : 'bg-white border-blue-100'
            }`}
          >
            {railItems.map(({ id, label, icon: Icon }) => {
              const selected = activeTab === id;
              return (
                <button
                  key={id}
                  type="button"
                  onClick={() => setActiveTab(id)}
                  className={`flex-1 py-2.5 flex flex-col items-center gap-0.5 text-[10px] font-semibold cursor-pointer ${
                    selected
                      ? isDark
                        ? 'text-[#38BDF8] border-b-2 border-[#38BDF8]'
                        : 'text-[#0066FF] border-b-2 border-[#0066FF]'
                      : 'text-slate-400'
                  }`}
                >
                  <Icon className="w-4 h-4" />
                  <span>{label}</span>
                </button>
              );
            })}
          </div>

          <div className="flex-1 min-h-0">
            <ConversationListPane
              activeTab={activeTab}
              themeMode={themeMode}
              conversations={conversations}
              callHistory={callHistory}
              selectedConversationId={selectedConversationId}
              myUid={myUid}
              myDisplayName={amDisplayName}
              myAvatarUrl={amAvatarUrl}
              peerProfiles={peerProfiles}
              blockedUsers={blockedUsers}
              privateConfig={privateConfig}
              onSelectConversation={(id) => onSelectConversation(id)}
              onStartDirectChatWithUser={handleStartDirectChat}
              onStartCallFromHistory={(convId, callType, peerUid, peerName) => {
                const targetConv = conversations.find((c) => c.id === convId);
                if (targetConv) {
                  onSelectConversation(convId);
                  onStartCall(targetConv, callType, peerUid, peerName);
                }
              }}
              onOpenNewChat={() => setShowNewChatModal(true)}
              onOpenPrivacy={() => setShowPrivacyModal(true)}
              onUpdatePrivacy={async (patch) => {
                await updatePrivacySettings(patch);
                if (privateConfig) {
                  onPrivacyUpdated({ ...privateConfig, ...patch });
                }
              }}
            />
          </div>
        </div>

        {/* Right Chat Thread Pane */}
        <div
          className={`flex-1 min-w-0 h-full ${
            activeConversation ? 'block' : 'hidden md:flex md:items-center md:justify-center'
          }`}
        >
          {activeConversation ? (
            <ChatThreadPane
              themeMode={themeMode}
              conversation={activeConversation}
              conversations={conversations}
              messages={messages}
              hasMoreMessages={hasMoreMessages}
              loadingOlder={loadingOlder}
              myUid={myUid}
              myDisplayName={amDisplayName}
              peerProfile={activePeerUid ? peerProfiles[activePeerUid] || null : null}
              typingStates={typingStates}
              isBlockedPeer={Boolean(activePeerUid && blockedUidSet.has(activePeerUid))}
              onBackMobile={() => onSelectConversation(null)}
              onLoadOlder={handleLoadOlder}
              onStartCall={(type, calleeUid, calleeName) =>
                onStartCall(activeConversation, type, calleeUid, calleeName)
              }
            />
          ) : (
            <div className="text-center max-w-md px-6 space-y-4">
              <div className="w-24 h-24 mx-auto rounded-full p-[3px] bg-gradient-to-tr from-[#00F0FF] via-[#1D7AFC] to-[#A855F7] shadow-[0_0_36px_rgba(0,210,255,0.4)]">
                <div
                  className={`w-full h-full rounded-full flex items-center justify-center font-black text-2xl tracking-wider ${
                    isDark ? 'bg-[#030A1C] text-[#60EFFF]' : 'bg-white text-[#0066FF]'
                  }`}
                >
                  AM
                </div>
              </div>
              <div className="space-y-1">
                <h3 className="text-2xl font-extrabold tracking-tight">
                  <span className="bg-gradient-to-r from-[#60EFFF] via-[#3B82F6] to-[#C084FC] bg-clip-text text-transparent">
                    AM AI Messages
                  </span>
                </h3>
                <p className="text-xs font-medium tracking-widest uppercase text-[#94A3B8]">
                  Connect • Chat • Share
                </p>
              </div>
              <p className={`text-xs leading-relaxed ${isDark ? 'text-slate-300' : 'text-slate-600'}`}>
                Private 1-to-1 messaging, photos, documents, voice notes, read receipts, and HD voice & video calls exclusively between registered AM AI users.
              </p>
              {firebaseUser && (
                <button
                  type="button"
                  onClick={() => setShowNewChatModal(true)}
                  className="px-6 py-2.5 rounded-full bg-gradient-to-r from-[#0099FF] via-[#2563EB] to-[#7C3AED] hover:opacity-95 text-white text-xs font-bold cursor-pointer shadow-[0_0_24px_rgba(99,102,241,0.45)]"
                >
                  New Chat
                </button>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Modals */}
      <NewChatLookupModal
        isOpen={showNewChatModal}
        themeMode={themeMode}
        onClose={() => setShowNewChatModal(false)}
        onStartChat={handleStartDirectChat}
      />

      <MessagesPrivacyModal
        isOpen={showPrivacyModal}
        themeMode={themeMode}
        config={privateConfig}
        blockedUsers={blockedUsers}
        onClose={() => setShowPrivacyModal(false)}
        onUpdatePrivacy={async (patch) => {
          await updatePrivacySettings(patch);
          if (privateConfig) {
            onPrivacyUpdated({ ...privateConfig, ...patch });
          }
        }}
        onUnblockUser={unblockAmAiUser}
      />
    </div>
  );
};
