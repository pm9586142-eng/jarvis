import React, { useEffect, useMemo, useState } from 'react';
import {
  Ban,
  Check,
  CheckCheck,
  Edit3,
  Mail,
  MessageSquarePlus,
  Moon,
  Paperclip,
  Phone,
  PhoneIncoming,
  PhoneMissed,
  PhoneOutgoing,
  Search,
  Shield,
  SquarePen,
  Sun,
  Unlock,
  Video,
} from 'lucide-react';
import {
  formatCallDuration,
  isProfileEffectivelyOnline,
} from '../../services/phoneUtils.js';
import {
  searchRegisteredAmAiUsers,
  unblockAmAiUser,
  updateMessagingBio,
} from '../../services/messagingService';
import {
  BlockedUserEntry,
  CallHistoryEntry,
  CallType,
  MessagesWorkspaceTab,
  MessagingConversation,
  MessagingPublicProfile,
  MessagingThemePreference,
  PrivateMessagingConfig,
  UserDirectoryEntry,
} from '../../types/messages';

interface ConversationListPaneProps {
  activeTab: MessagesWorkspaceTab;
  themeMode: 'dark' | 'light';
  conversations: MessagingConversation[];
  callHistory: CallHistoryEntry[];
  selectedConversationId: string | null;
  myUid: string;
  myDisplayName: string;
  myAvatarUrl?: string;
  myBio?: string;
  peerProfiles: Record<string, MessagingPublicProfile | null>;
  blockedUsers: BlockedUserEntry[];
  privateConfig: PrivateMessagingConfig | null;
  onSelectConversation: (conversationId: string) => void;
  onStartDirectChatWithUser: (user: UserDirectoryEntry) => Promise<void>;
  onStartCallFromHistory: (
    conversationId: string,
    callType: CallType,
    peerUid: string,
    peerName: string
  ) => void;
  onOpenNewChat: () => void;
  onOpenPrivacy: () => void;
  onUpdatePrivacy: (patch: {
    showPreviews: boolean;
    showOnlineStatus: boolean;
    sendReadReceipts: boolean;
    themePreference?: MessagingThemePreference;
  }) => Promise<void>;
}

function formatShortTime(millis: number): string {
  if (!millis) return '';
  const d = new Date(millis);
  const now = new Date();
  if (d.toDateString() === now.toDateString()) {
    return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  }
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  if (d.toDateString() === yesterday.toDateString()) {
    return 'Yesterday';
  }
  return d.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

export const ConversationListPane: React.FC<ConversationListPaneProps> = ({
  activeTab,
  themeMode,
  conversations,
  callHistory,
  selectedConversationId,
  myUid,
  myDisplayName,
  myAvatarUrl,
  myBio,
  peerProfiles,
  blockedUsers,
  privateConfig,
  onSelectConversation,
  onStartDirectChatWithUser,
  onStartCallFromHistory,
  onOpenNewChat,
  onOpenPrivacy,
  onUpdatePrivacy,
}) => {
  const isDark = themeMode === 'dark';
  const [search, setSearch] = useState('');
  const [directoryUsers, setDirectoryUsers] = useState<UserDirectoryEntry[]>([]);
  const [searchingDirectory, setSearchingDirectory] = useState(false);
  const [bioDraft, setBioDraft] = useState(myBio || 'Available on AM AI Messages');
  const [editingBio, setEditingBio] = useState(false);

  const blockedUids = useMemo(
    () => new Set(blockedUsers.map((b) => b.blockedUid)),
    [blockedUsers]
  );

  useEffect(() => {
    if (myBio) setBioDraft(myBio);
  }, [myBio]);

  useEffect(() => {
    if (activeTab !== 'CONTACTS') return;
    const clean = search.trim();
    if (clean.length < 2) {
      setDirectoryUsers([]);
      return;
    }
    const timer = window.setTimeout(async () => {
      setSearchingDirectory(true);
      try {
        const res = await searchRegisteredAmAiUsers(clean);
        setDirectoryUsers(res);
      } catch {
        setDirectoryUsers([]);
      } finally {
        setSearchingDirectory(false);
      }
    }, 260);
    return () => window.clearTimeout(timer);
  }, [activeTab, search]);

  const filteredConversations = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return conversations;
    return conversations.filter((conv) => {
      const peerUid = conv.participantUids.find((u) => u !== myUid) || '';
      const title =
        peerProfiles[peerUid]?.displayName ||
        conv.participantProfiles[peerUid]?.displayName ||
        'AM AI Contact';
      return (
        title.toLowerCase().includes(q) ||
        conv.lastMessageText.toLowerCase().includes(q)
      );
    });
  }, [conversations, search, myUid, peerProfiles]);

  const filteredCalls = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return callHistory;
    return callHistory.filter((c) => c.peerName.toLowerCase().includes(q));
  }, [callHistory, search]);

  const knownContacts = useMemo<UserDirectoryEntry[]>(() => {
    const seen = new Map<string, UserDirectoryEntry>();
    for (const conv of conversations) {
      const peerUid = conv.participantUids.find((u) => u !== myUid) || '';
      if (!peerUid) continue;
      const p = peerProfiles[peerUid];
      const summary = conv.participantProfiles[peerUid];
      seen.set(peerUid, {
        uid: peerUid,
        displayName: p?.displayName || summary?.displayName || 'AM AI Contact',
        emailMasked: summary?.emailMasked || '',
        avatarUrl: p?.avatarUrl || summary?.avatarUrl || '',
        bio: p?.bio || 'Available on AM AI Messages',
        online: Boolean(p?.online),
        lastHeartbeatAtMillis: Number(p?.lastHeartbeatAtMillis || 0),
        showOnlineStatus: p?.showOnlineStatus !== false,
      });
    }
    const q = search.trim().toLowerCase();
    const list = Array.from(seen.values());
    if (!q) return list;
    return list.filter(
      (u) =>
        u.displayName.toLowerCase().includes(q) ||
        u.emailMasked.toLowerCase().includes(q)
    );
  }, [conversations, myUid, peerProfiles, search]);

  return (
    <div
      data-testid="conversation-list-pane"
      className={`h-full flex flex-col border-r ${
        isDark
          ? 'bg-[#071518] border-emerald-500/20 text-white'
          : 'bg-white border-slate-200 text-slate-900'
      }`}
    >
      {/* Top Header + Search Bar */}
      <div
        className={`p-3.5 border-b space-y-3 ${
          isDark ? 'border-emerald-500/20' : 'border-slate-200'
        }`}
      >
        <div className="flex items-center gap-2">
          <div
            className={`flex-1 flex items-center gap-2 px-3 py-2 rounded-xl border ${
              isDark
                ? 'bg-[#041013] border-emerald-500/25 focus-within:border-[#00A884]'
                : 'bg-slate-100 border-slate-200 focus-within:border-[#00896B]'
            }`}
          >
            <Search className="w-3.5 h-3.5 text-[#00A884] shrink-0" />
            <input
              type="text"
              data-testid="conversations-search-input"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={
                activeTab === 'CONTACTS'
                  ? 'Search AM AI users by name or email...'
                  : activeTab === 'CALLS'
                    ? 'Search recent calls...'
                    : 'Search contacts or chats...'
              }
              className="w-full bg-transparent text-xs placeholder:text-slate-500 focus:outline-none"
            />
          </div>

          <button
            type="button"
            data-testid="new-chat-btn"
            onClick={onOpenNewChat}
            title="Start New Chat"
            aria-label="Start New Chat"
            className={`w-10 h-10 rounded-xl border flex items-center justify-center shrink-0 cursor-pointer transition-colors ${
              isDark
                ? 'bg-[#0D2126] border-emerald-500/30 hover:border-[#00A884] text-[#00A884]'
                : 'bg-emerald-50 border-emerald-200 hover:border-[#00896B] text-[#00896B]'
            }`}
          >
            <SquarePen className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Tab Body */}
      <div className="flex-1 overflow-y-auto p-2 space-y-1">
        {activeTab === 'CHATS' && (
          <>
            {filteredConversations.length === 0 ? (
              <div className="text-center py-12 px-4 space-y-2.5">
                <p className="text-xs font-semibold">
                  {conversations.length === 0
                    ? 'No 1-to-1 conversations yet.'
                    : 'No conversations matched your search.'}
                </p>
                <p className={`text-[11px] ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                  Find any signed-in AM AI user by name or email to start messaging.
                </p>
                <button
                  type="button"
                  onClick={onOpenNewChat}
                  className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-xs font-semibold cursor-pointer"
                >
                  <MessageSquarePlus className="w-3.5 h-3.5" />
                  <span>New Chat</span>
                </button>
              </div>
            ) : (
              filteredConversations.map((conv) => {
                const peerUid = conv.participantUids.find((u) => u !== myUid) || '';
                const peer = peerUid ? peerProfiles[peerUid] : null;
                const summary = peerUid ? conv.participantProfiles[peerUid] : null;
                const title =
                  peer?.displayName || summary?.displayName || 'AM AI Contact';
                const avatarUrl = peer?.avatarUrl || summary?.avatarUrl || '';
                const isOnline = isProfileEffectivelyOnline(peer);
                const unread = conv.unreadCounts[myUid] || 0;
                const isSelected = conv.id === selectedConversationId;
                const isBlocked = Boolean(peerUid && blockedUids.has(peerUid));
                const iSentLast = conv.lastMessageSenderUid === myUid;
                const isAttachmentPreview = ['DOCUMENT', 'IMAGE', 'VIDEO', 'AUDIO', 'VOICE'].includes(
                  conv.lastMessageType
                );

                return (
                  <button
                    key={conv.id}
                    type="button"
                    data-testid={`conversation-item-${conv.id}`}
                    onClick={() => onSelectConversation(conv.id)}
                    className={`w-full p-2.5 rounded-2xl flex items-center gap-3 text-left transition-all cursor-pointer border ${
                      isSelected
                        ? isDark
                          ? 'bg-gradient-to-r from-[#075E4B] to-[#083B32] border-[#00A884]/70 text-white shadow-[0_6px_20px_rgba(0,168,132,0.2)]'
                          : 'bg-[#E7F8EE] border-[#00896B]/45 text-slate-900'
                        : isDark
                          ? 'bg-transparent hover:bg-[#0D2126]/80 border-transparent text-slate-100'
                          : 'bg-transparent hover:bg-slate-100 border-transparent text-slate-900'
                    }`}
                  >
                    <div className="relative shrink-0">
                      {avatarUrl ? (
                        <img
                          src={avatarUrl}
                          alt={title}
                          className="w-11 h-11 rounded-full object-cover border border-[#00A884]/40"
                        />
                      ) : (
                        <div className="w-11 h-11 rounded-full bg-[#00A884]/25 border border-[#00A884]/45 flex items-center justify-center text-xs font-bold text-[#00A884]">
                          {title.slice(0, 2).toUpperCase()}
                        </div>
                      )}
                      {isOnline && (
                        <span
                          title="Online"
                          className={`absolute bottom-0 right-0 w-3 h-3 rounded-full bg-[#00E676] border-2 ${
                            isDark ? 'border-[#071518]' : 'border-white'
                          }`}
                        />
                      )}
                    </div>

                    <div className="flex-1 min-w-0">
                      <div className="flex items-center justify-between gap-2">
                        <p className="text-xs font-bold truncate">
                          {title}
                          {isBlocked && (
                            <span className="ml-1.5 text-[9px] text-rose-400">[BLOCKED]</span>
                          )}
                        </p>
                        <span
                          className={`text-[10px] shrink-0 ${
                            unread > 0
                              ? 'text-[#00A884] font-semibold'
                              : isSelected && isDark
                                ? 'text-emerald-100/80'
                                : 'text-slate-400'
                          }`}
                        >
                          {formatShortTime(conv.lastMessageAtMillis)}
                        </span>
                      </div>

                      <div className="flex items-center justify-between gap-2 mt-0.5">
                        <p
                          className={`text-[11px] truncate flex items-center gap-1 ${
                            isSelected && isDark
                              ? 'text-emerald-50/90'
                              : isDark
                                ? 'text-slate-300/85'
                                : 'text-slate-600'
                          }`}
                        >
                          {iSentLast &&
                            (conv.lastMessageId ? (
                              <CheckCheck className="w-3.5 h-3.5 text-[#2DD4BF] shrink-0" />
                            ) : (
                              <Check className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                            ))}
                          {isAttachmentPreview && (
                            <Paperclip className="w-3 h-3 shrink-0 opacity-75" />
                          )}
                          <span className="truncate">
                            {conv.lastMessageText || 'Start chatting on AM AI'}
                          </span>
                        </p>

                        {unread > 0 && (
                          <span className="min-w-[20px] h-5 px-1.5 rounded-full bg-[#00A884] text-white text-[10px] font-bold flex items-center justify-center shrink-0">
                            {unread > 99 ? '99+' : unread}
                          </span>
                        )}
                      </div>
                    </div>
                  </button>
                );
              })
            )}
          </>
        )}

        {activeTab === 'CALLS' && (
          <div data-testid="recent-calls-pane" className="space-y-1.5 p-1">
            <div className="flex items-center justify-between px-2 py-1">
              <p className="text-[11px] font-bold uppercase tracking-wider text-[#00A884]">
                Recent Calls
              </p>
              <button
                type="button"
                onClick={onOpenNewChat}
                className="text-[11px] font-semibold text-[#00A884] hover:underline cursor-pointer"
              >
                New Call
              </button>
            </div>
            {filteredCalls.length === 0 ? (
              <div className="text-center py-10 px-4 space-y-2">
                <p className="text-xs font-semibold">No recent calls yet</p>
                <p className={`text-[11px] ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                  Start a 1-to-1 voice or video call from any AM AI conversation.
                </p>
              </div>
            ) : (
              filteredCalls.map((entry) => {
                const isMissed = entry.status === 'MISSED' || entry.status === 'DECLINED';
                return (
                  <div
                    key={entry.id}
                    className={`p-2.5 rounded-2xl flex items-center justify-between gap-2.5 border ${
                      isDark
                        ? 'bg-[#0B1E22]/70 border-emerald-500/15'
                        : 'bg-slate-50 border-slate-200'
                    }`}
                  >
                    <div className="flex items-center gap-2.5 min-w-0">
                      {entry.peerAvatarUrl ? (
                        <img
                          src={entry.peerAvatarUrl}
                          alt={entry.peerName}
                          className="w-10 h-10 rounded-full object-cover border border-[#00A884]/35"
                        />
                      ) : (
                        <div className="w-10 h-10 rounded-full bg-[#00A884]/20 flex items-center justify-center text-xs font-bold text-[#00A884]">
                          {entry.peerName.slice(0, 2).toUpperCase()}
                        </div>
                      )}
                      <div className="min-w-0">
                        <p className="text-xs font-bold truncate">{entry.peerName}</p>
                        <p className="text-[11px] flex items-center gap-1 mt-0.5">
                          {isMissed ? (
                            <PhoneMissed className="w-3 h-3 text-rose-400 shrink-0" />
                          ) : entry.direction === 'OUTGOING' ? (
                            <PhoneOutgoing className="w-3 h-3 text-[#00A884] shrink-0" />
                          ) : (
                            <PhoneIncoming className="w-3 h-3 text-[#00A884] shrink-0" />
                          )}
                          <span className={isMissed ? 'text-rose-400' : 'text-slate-400'}>
                            {isMissed
                              ? 'Missed'
                              : entry.direction === 'OUTGOING'
                                ? 'Outgoing'
                                : 'Incoming'}
                            {' • '}
                            {formatShortTime(entry.startedAtMillis)}
                            {entry.durationSec > 0 ? ` (${formatCallDuration(entry.durationSec)})` : ''}
                          </span>
                        </p>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() =>
                        onStartCallFromHistory(
                          entry.conversationId,
                          entry.callType,
                          entry.peerUid,
                          entry.peerName
                        )
                      }
                      aria-label={`Call ${entry.peerName}`}
                      className="w-9 h-9 rounded-full bg-[#00A884]/15 hover:bg-[#00A884]/30 text-[#00A884] flex items-center justify-center shrink-0 cursor-pointer"
                    >
                      {entry.callType === 'VIDEO' ? (
                        <Video className="w-4 h-4" />
                      ) : (
                        <Phone className="w-4 h-4" />
                      )}
                    </button>
                  </div>
                );
              })
            )}
          </div>
        )}

        {activeTab === 'CONTACTS' && (
          <div data-testid="contacts-directory-pane" className="space-y-2 p-1">
            {search.trim().length >= 2 && (
              <div className="space-y-1.5">
                <p className="px-2 text-[10px] font-bold uppercase tracking-wider text-[#00A884]">
                  {searchingDirectory ? 'Searching AM AI Directory...' : 'AM AI Directory Results'}
                </p>
                {directoryUsers.map((u) => (
                  <button
                    key={u.uid}
                    type="button"
                    onClick={() => void onStartDirectChatWithUser(u)}
                    className={`w-full p-2.5 rounded-2xl flex items-center gap-2.5 text-left border cursor-pointer ${
                      isDark
                        ? 'bg-[#0D2126]/85 border-emerald-500/20 hover:border-[#00A884]'
                        : 'bg-slate-50 border-slate-200 hover:border-[#00896B]'
                    }`}
                  >
                    <div className="w-10 h-10 rounded-full bg-[#00A884]/25 flex items-center justify-center text-xs font-bold text-[#00A884] shrink-0">
                      {u.displayName.slice(0, 2).toUpperCase()}
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-bold truncate">{u.displayName}</p>
                      <p className="text-[11px] text-slate-400 truncate flex items-center gap-1">
                        {u.emailMasked && <Mail className="w-3 h-3 shrink-0" />}
                        <span>{u.emailMasked || u.bio}</span>
                      </p>
                    </div>
                    <span className="text-[11px] font-semibold text-[#00A884]">Chat</span>
                  </button>
                ))}
              </div>
            )}

            <p className="px-2 text-[10px] font-bold uppercase tracking-wider text-slate-400">
              Your AM AI Contacts
            </p>
            {knownContacts.length === 0 ? (
              <div className="text-center py-8 px-3 space-y-2">
                <p className="text-xs text-slate-400">
                  Type at least 2 characters above to find any registered AM AI user by name or email.
                </p>
              </div>
            ) : (
              knownContacts.map((u) => (
                <button
                  key={u.uid}
                  type="button"
                  onClick={() => void onStartDirectChatWithUser(u)}
                  className={`w-full p-2.5 rounded-2xl flex items-center gap-2.5 text-left border cursor-pointer ${
                    isDark
                      ? 'bg-transparent border-transparent hover:bg-[#0D2126]'
                      : 'bg-transparent border-transparent hover:bg-slate-100'
                  }`}
                >
                  {u.avatarUrl ? (
                    <img
                      src={u.avatarUrl}
                      alt={u.displayName}
                      className="w-10 h-10 rounded-full object-cover border border-[#00A884]/35 shrink-0"
                    />
                  ) : (
                    <div className="w-10 h-10 rounded-full bg-[#00A884]/20 flex items-center justify-center text-xs font-bold text-[#00A884] shrink-0">
                      {u.displayName.slice(0, 2).toUpperCase()}
                    </div>
                  )}
                  <div className="min-w-0 flex-1">
                    <p className="text-xs font-bold truncate">{u.displayName}</p>
                    <p className="text-[11px] text-slate-400 truncate">
                      {isProfileEffectivelyOnline(u) ? 'Online' : u.bio}
                    </p>
                  </div>
                </button>
              ))
            )}
          </div>
        )}

        {activeTab === 'SETTINGS' && (
          <div data-testid="messages-settings-pane" className="space-y-3 p-1.5">
            {/* User Profile Card */}
            <div
              className={`p-3 rounded-2xl border space-y-2.5 ${
                isDark
                  ? 'bg-[#0B1E22] border-emerald-500/20'
                  : 'bg-slate-50 border-slate-200'
              }`}
            >
              <div className="flex items-center gap-3">
                {myAvatarUrl ? (
                  <img
                    src={myAvatarUrl}
                    alt={myDisplayName}
                    className="w-12 h-12 rounded-full object-cover border-2 border-[#00A884]"
                  />
                ) : (
                  <div className="w-12 h-12 rounded-full bg-[#00A884]/25 flex items-center justify-center text-sm font-bold text-[#00A884]">
                    {myDisplayName.slice(0, 2).toUpperCase()}
                  </div>
                )}
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-bold truncate">{myDisplayName}</p>
                  <p className="text-[11px] text-[#00A884]">Registered AM AI Account</p>
                </div>
                <button
                  type="button"
                  onClick={() => setEditingBio((v) => !v)}
                  aria-label="Edit status bio"
                  className="p-2 rounded-lg text-slate-400 hover:text-[#00A884] cursor-pointer"
                >
                  <Edit3 className="w-4 h-4" />
                </button>
              </div>
              {editingBio ? (
                <div className="flex gap-1.5">
                  <input
                    type="text"
                    value={bioDraft}
                    onChange={(e) => setBioDraft(e.target.value)}
                    className={`flex-1 rounded-lg border px-2.5 py-1.5 text-xs focus:outline-none ${
                      isDark
                        ? 'bg-[#041013] border-emerald-500/30 text-white'
                        : 'bg-white border-slate-300 text-slate-900'
                    }`}
                  />
                  <button
                    type="button"
                    onClick={async () => {
                      await updateMessagingBio(bioDraft);
                      setEditingBio(false);
                    }}
                    className="px-3 py-1.5 rounded-lg bg-[#00A884] text-white text-xs font-bold cursor-pointer"
                  >
                    Save
                  </button>
                </div>
              ) : (
                <p className="text-xs text-slate-400 truncate">{bioDraft}</p>
              )}
            </div>

            {/* Theme Quick Toggle */}
            <button
              type="button"
              onClick={() => {
                const nextTheme: MessagingThemePreference = isDark ? 'LIGHT' : 'DARK';
                void onUpdatePrivacy({
                  showPreviews: privateConfig?.showPreviews !== false,
                  showOnlineStatus: privateConfig?.showOnlineStatus !== false,
                  sendReadReceipts: privateConfig?.sendReadReceipts !== false,
                  themePreference: nextTheme,
                });
              }}
              className={`w-full p-3 rounded-2xl border flex items-center justify-between text-left cursor-pointer ${
                isDark
                  ? 'bg-[#0B1E22] border-emerald-500/20 hover:border-[#00A884]'
                  : 'bg-slate-50 border-slate-200 hover:border-[#00896B]'
              }`}
            >
              <div className="flex items-center gap-2.5">
                {isDark ? (
                  <Moon className="w-4 h-4 text-[#00A884]" />
                ) : (
                  <Sun className="w-4 h-4 text-[#00896B]" />
                )}
                <div>
                  <p className="text-xs font-bold">Messages Theme</p>
                  <p className="text-[11px] text-slate-400">
                    Currently: {isDark ? 'Dark Emerald' : 'Light Emerald'}
                  </p>
                </div>
              </div>
              <span className="text-xs font-semibold text-[#00A884]">Switch</span>
            </button>

            <button
              type="button"
              data-testid="messages-privacy-btn"
              onClick={onOpenPrivacy}
              className={`w-full p-3 rounded-2xl border flex items-center justify-between text-left cursor-pointer ${
                isDark
                  ? 'bg-[#0B1E22] border-emerald-500/20 hover:border-[#00A884]'
                  : 'bg-slate-50 border-slate-200 hover:border-[#00896B]'
              }`}
            >
              <div className="flex items-center gap-2.5">
                <Shield className="w-4 h-4 text-[#00A884]" />
                <div>
                  <p className="text-xs font-bold">Privacy & Read Receipts</p>
                  <p className="text-[11px] text-slate-400">Online visibility & notifications</p>
                </div>
              </div>
              <span className="text-xs font-semibold text-[#00A884]">Manage</span>
            </button>

            {/* Blocked Users */}
            <div
              className={`p-3 rounded-2xl border space-y-2 ${
                isDark
                  ? 'bg-[#0B1E22] border-emerald-500/20'
                  : 'bg-slate-50 border-slate-200'
              }`}
            >
              <div className="flex items-center gap-1.5 text-[11px] font-bold text-slate-400">
                <Ban className="w-3.5 h-3.5 text-rose-400" />
                <span>Blocked Contacts ({blockedUsers.length})</span>
              </div>
              {blockedUsers.length === 0 ? (
                <p className="text-xs text-slate-500">No blocked users.</p>
              ) : (
                blockedUsers.map((entry) => (
                  <div
                    key={entry.blockedUid}
                    className="flex items-center justify-between text-xs py-1"
                  >
                    <span className="truncate">{entry.blockedDisplayName}</span>
                    <button
                      type="button"
                      onClick={() => void unblockAmAiUser(entry.blockedUid)}
                      className="inline-flex items-center gap-1 text-[11px] font-semibold text-[#00A884] cursor-pointer"
                    >
                      <Unlock className="w-3 h-3" /> Unblock
                    </button>
                  </div>
                ))
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
