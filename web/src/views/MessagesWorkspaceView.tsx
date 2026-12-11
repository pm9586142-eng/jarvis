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
      className={`h-[calc(100vh-140px)] min-h-[560px] rounded-2xl overflow-hidden border shadow-2xl flex flex-col ${
        isDark
          ? 'bg-[#041013] border-emerald-500/30 text-white'
          : 'bg-white border-emerald-200 text-slate-900'
      }`}
    >
      {!firebaseUser && (
        <div
          className={`p-3.5 border-b flex flex-wrap items-center justify-between gap-3 ${
            isDark
              ? 'bg-[#071518] border-emerald-500/25'
              : 'bg-emerald-50 border-emerald-200'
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
              className="px-4 py-2 rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-xs font-bold flex items-center gap-2 cursor-pointer disabled:opacity-50"
            >
              <ShieldCheck className="w-4 h-4" />
              <span>{signingIn ? 'Signing in...' : 'Sign in with Google'}</span>
            </button>
          )}
        </div>
      )}

      <div className="flex-1 min-h-0 flex">
        {/* Left Navigation Rail (desktop/tablet) */}
        <aside
          className={`hidden md:flex w-[88px] shrink-0 flex-col justify-between py-4 px-2 border-r ${
            isDark
              ? 'bg-[#061215] border-emerald-500/20'
              : 'bg-slate-50 border-slate-200'
          }`}
        >
          <div className="space-y-2">
            <div className="flex flex-col items-center pb-3">
              <div className="w-10 h-10 rounded-full bg-gradient-to-br from-[#00E676] to-[#00896B] flex items-center justify-center text-white font-black text-xs shadow-md">
                AM
              </div>
              <span className="text-[10px] font-bold mt-1 tracking-wide">AM AI</span>
            </div>

            {railItems.map(({ id, label, icon: Icon }) => {
              const selected = activeTab === id;
              return (
                <button
                  key={id}
                  type="button"
                  data-testid={`rail-tab-${id.toLowerCase()}`}
                  onClick={() => setActiveTab(id)}
                  className={`w-full py-2.5 rounded-xl flex flex-col items-center gap-1 transition-all cursor-pointer ${
                    selected
                      ? 'bg-[#00A884] text-white shadow-md'
                      : isDark
                        ? 'text-slate-400 hover:bg-[#0D2126] hover:text-white'
                        : 'text-slate-600 hover:bg-slate-200/70'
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
            className={`p-2 rounded-xl border flex flex-col items-center gap-1 cursor-pointer ${
              isDark
                ? 'bg-[#0B1E22] border-emerald-500/25 hover:border-[#00A884]'
                : 'bg-white border-slate-200 hover:border-[#00896B]'
            }`}
          >
            <div className="relative">
              {amAvatarUrl ? (
                <img
                  src={amAvatarUrl}
                  alt={amDisplayName}
                  className="w-8 h-8 rounded-full object-cover"
                />
              ) : (
                <div className="w-8 h-8 rounded-full bg-[#00A884]/25 flex items-center justify-center text-[10px] font-bold text-[#00A884]">
                  {amDisplayName.slice(0, 2).toUpperCase()}
                </div>
              )}
              <span className="absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-[#00E676] border-2 border-[#061215]" />
            </div>
            <span className="text-[9px] font-semibold text-[#00A884]">Online</span>
            <span className="text-[10px] font-bold truncate max-w-full">{amDisplayName}</span>
          </button>
        </aside>

        {/* Left List Pane */}
        <div
          className={`w-full md:w-[320px] lg:w-[350px] shrink-0 h-full flex flex-col ${
            activeConversation ? 'hidden md:flex' : 'flex'
          }`}
        >
          {/* Mobile Tab Bar */}
          <div
            className={`md:hidden flex border-b ${
              isDark ? 'bg-[#061215] border-emerald-500/20' : 'bg-slate-50 border-slate-200'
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
                    selected ? 'text-[#00A884] border-b-2 border-[#00A884]' : 'text-slate-400'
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
            <div className="text-center max-w-sm px-6 space-y-3">
              <div className="w-16 h-16 mx-auto rounded-2xl bg-[#00A884]/15 border border-[#00A884]/40 flex items-center justify-center">
                <MessageSquare className="w-8 h-8 text-[#00A884]" />
              </div>
              <h3 className="text-lg font-bold">
                AM AI <span className="text-[#00A884]">Messages</span>
              </h3>
              <p className="text-xs text-slate-400 leading-relaxed">
                Select a conversation or search any registered AM AI user by name or email. Chats, attachments, and HD voice/video calls synchronize live between Web and Android.
              </p>
              {firebaseUser && (
                <button
                  type="button"
                  onClick={() => setShowNewChatModal(true)}
                  className="px-5 py-2.5 rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-xs font-bold cursor-pointer"
                >
                  Start a New Chat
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
