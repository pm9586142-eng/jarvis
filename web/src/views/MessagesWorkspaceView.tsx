import React, { useEffect, useMemo, useState } from 'react';
import { User } from 'firebase/auth';
import { MessageSquare } from 'lucide-react';
import {
  createOrOpenDirectConversation,
  ensureUserMessagingProfile,
  markConversationMessagesRead,
  subscribeConversationMessages,
  subscribePeerProfile,
  subscribeTypingStates,
  updatePrivacySettings,
} from '../services/messagingService';
import { signInWebFirebaseWithGooglePopup } from '../services/firebaseClient';
import {
  BlockedUserEntry,
  CallType,
  FirebaseWebConfig,
  MessagingChatMessage,
  MessagingConversation,
  MessagingPublicProfile,
  PhoneLookupResult,
  PrivateMessagingConfig,
  TypingState,
} from '../types/messages';
import { ChatThreadPane } from '../components/messages/ChatThreadPane';
import { ConversationListPane } from '../components/messages/ConversationListPane';
import { GroupManagerModal } from '../components/messages/GroupManagerModal';
import { MessagesPrivacyModal } from '../components/messages/MessagesPrivacyModal';
import { NewChatLookupModal } from '../components/messages/NewChatLookupModal';
import { PhoneVerificationCard } from '../components/messages/PhoneVerificationCard';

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
  firebaseConfig,
  firebaseInitError,
  amDisplayName,
  amAvatarUrl,
  conversations,
  blockedUsers,
  privateConfig,
  selectedConversationId,
  onSelectConversation,
  onRetryFirebaseInit,
  onStartCall,
  onPrivacyUpdated,
  openNewChatSignal = 0,
}) => {
  const [peerProfiles, setPeerProfiles] = useState<
    Record<string, MessagingPublicProfile | null>
  >({});
  const [messages, setMessages] = useState<MessagingChatMessage[]>([]);
  const [typingStates, setTypingStates] = useState<TypingState[]>([]);
  const [showNewChatModal, setShowNewChatModal] = useState(false);
  const [groupModalMode, setGroupModalMode] = useState<'create' | 'manage' | null>(null);
  const [showPrivacyModal, setShowPrivacyModal] = useState(false);

  const myUid = firebaseUser?.uid || '';
  const blockedUidSet = useMemo(
    () => new Set(blockedUsers.map((b) => b.blockedUid)),
    [blockedUsers]
  );

  useEffect(() => {
    if (openNewChatSignal > 0) {
      setShowNewChatModal(true);
    }
  }, [openNewChatSignal]);

  // Subscribe to peer presence profiles for visible direct conversations
  const directPeerUids = useMemo(() => {
    if (!myUid) return [];
    const uids = new Set<string>();
    for (const c of conversations.slice(0, 30)) {
      if (c.type === 'DIRECT') {
        const peer = c.participantUids.find((u) => u !== myUid);
        if (peer) uids.add(peer);
      }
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

  const activeConversation = useMemo(
    () => conversations.find((c) => c.id === selectedConversationId) || null,
    [conversations, selectedConversationId]
  );

  // Subscribe to messages + typing in active conversation
  useEffect(() => {
    if (!firebaseUser || !activeConversation) {
      setMessages([]);
      setTypingStates([]);
      return undefined;
    }
    const unsubMsgs = subscribeConversationMessages(activeConversation.id, (items) => {
      setMessages(items);
    });
    const unsubTyping = subscribeTypingStates(activeConversation.id, myUid, setTypingStates);
    return () => {
      unsubMsgs();
      unsubTyping();
    };
  }, [firebaseUser, activeConversation, myUid]);

  // Mark incoming messages as delivered & read automatically while thread is open
  useEffect(() => {
    if (!firebaseUser || !activeConversation || messages.length === 0) return;
    const sendReceipts = privateConfig?.sendReadReceipts !== false;
    void markConversationMessagesRead(activeConversation, messages, sendReceipts);
  }, [firebaseUser, activeConversation, messages, privateConfig?.sendReadReceipts]);

  const handleStartDirectChat = async (lookup: PhoneLookupResult) => {
    if (!lookup.registered || !lookup.uid) return;
    const convId = await createOrOpenDirectConversation({
      uid: lookup.uid,
      displayName: lookup.displayName || 'AM AI User',
      avatarUrl: lookup.avatarUrl,
      phoneLast4: lookup.phoneLast4,
      currentDisplayName: amDisplayName,
      currentAvatarUrl: amAvatarUrl,
    });
    onSelectConversation(convId);
  };

  const activePeerUid =
    activeConversation?.type === 'DIRECT'
      ? activeConversation.participantUids.find((u) => u !== myUid) || ''
      : '';

  return (
    <div
      data-testid="am-ai-messages-workspace"
      className="h-[calc(100vh-140px)] min-h-[560px] rounded-2xl overflow-hidden border border-cyan-500/30 bg-[#02050B]/95 shadow-[0_0_45px_rgba(0,229,255,0.12)] flex flex-col"
    >
      {!firebaseUser || !firebaseUser.phoneNumber ? (
        <div className="p-3 sm:p-4 border-b border-cyan-500/20 bg-[#040B17]">
          <PhoneVerificationCard
            isFirebaseAuthenticated={Boolean(firebaseUser)}
            verifiedPhoneNumber={firebaseUser?.phoneNumber || privateConfig?.phoneNumberE164}
            firebaseInitError={firebaseInitError}
            currentConfig={firebaseConfig}
            onGoogleSignInFirebase={async () => {
              await signInWebFirebaseWithGooglePopup();
              await ensureUserMessagingProfile({
                displayName: amDisplayName,
                avatarUrl: amAvatarUrl,
              });
            }}
            onPhoneLinked={async (_phoneE164, countryCode) => {
              await ensureUserMessagingProfile({
                displayName: amDisplayName,
                avatarUrl: amAvatarUrl,
                countryCode,
              });
            }}
            onFirebaseConfigSaved={onRetryFirebaseInit}
          />
        </div>
      ) : null}

      <div className="flex-1 min-h-0 flex">
        {/* Left List Pane (visible on desktop, or mobile when no conversation open) */}
        <div
          className={`w-full md:w-[340px] lg:w-[370px] shrink-0 h-full ${
            activeConversation ? 'hidden md:block' : 'block'
          }`}
        >
          <ConversationListPane
            conversations={conversations}
            selectedConversationId={selectedConversationId}
            myUid={myUid}
            peerProfiles={peerProfiles}
            blockedUids={blockedUidSet}
            onSelectConversation={(id) => onSelectConversation(id)}
            onOpenNewChat={() => setShowNewChatModal(true)}
            onOpenNewGroup={() => setGroupModalMode('create')}
            onOpenPrivacy={() => setShowPrivacyModal(true)}
          />
        </div>

        {/* Right Thread Pane */}
        <div
          className={`flex-1 min-w-0 h-full ${
            activeConversation ? 'block' : 'hidden md:flex md:items-center md:justify-center'
          }`}
        >
          {activeConversation ? (
            <ChatThreadPane
              conversation={activeConversation}
              conversations={conversations}
              messages={messages}
              myUid={myUid}
              myDisplayName={amDisplayName}
              peerProfile={activePeerUid ? peerProfiles[activePeerUid] || null : null}
              typingStates={typingStates}
              isBlockedPeer={Boolean(activePeerUid && blockedUidSet.has(activePeerUid))}
              onBackMobile={() => onSelectConversation(null)}
              onOpenGroupManage={() => setGroupModalMode('manage')}
              onStartCall={(type, calleeUid, calleeName) =>
                onStartCall(activeConversation, type, calleeUid, calleeName)
              }
            />
          ) : (
            <div className="text-center max-w-sm px-6 space-y-3">
              <div className="w-16 h-16 mx-auto rounded-2xl bg-gradient-to-br from-[#00E5FF]/20 to-[#7C3AED]/30 border border-cyan-400/40 flex items-center justify-center shadow-[0_0_30px_rgba(0,229,255,0.2)]">
                <MessageSquare className="w-8 h-8 text-[#00E5FF]" />
              </div>
              <h3 className="font-display text-lg font-bold text-white">
                AM AI <span className="text-[#00E5FF]">MESSAGES</span>
              </h3>
              <p className="text-xs text-slate-400 leading-relaxed">
                Select a conversation or start a new chat by verified mobile number. Messages, voice notes, media, and calls synchronize live between Android and Web.
              </p>
              {firebaseUser && (
                <button
                  type="button"
                  onClick={() => setShowNewChatModal(true)}
                  className="px-5 py-2.5 rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#7C3AED] text-white font-display text-xs font-bold cursor-pointer"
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
        onClose={() => setShowNewChatModal(false)}
        onStartChat={handleStartDirectChat}
      />

      {groupModalMode && (
        <GroupManagerModal
          isOpen={true}
          mode={groupModalMode}
          myUid={myUid}
          myDisplayName={amDisplayName}
          myAvatarUrl={amAvatarUrl}
          conversation={groupModalMode === 'manage' ? activeConversation : null}
          onClose={() => setGroupModalMode(null)}
          onCreated={(convId) => onSelectConversation(convId)}
        />
      )}

      <MessagesPrivacyModal
        isOpen={showPrivacyModal}
        config={privateConfig}
        blockedUsers={blockedUsers}
        onClose={() => setShowPrivacyModal(false)}
        onUpdatePrivacy={async (patch) => {
          await updatePrivacySettings(patch);
          if (privateConfig) {
            onPrivacyUpdated({ ...privateConfig, ...patch });
          }
        }}
        onUnblockUser={async (uid) => {
          const { unblockAmAiUser } = await import('../services/messagingService');
          await unblockAmAiUser(uid);
        }}
      />
    </div>
  );
};
