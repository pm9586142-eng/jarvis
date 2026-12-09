import React, { useMemo, useState } from 'react';
import {
  Check,
  CheckCheck,
  MessageSquarePlus,
  Search,
  Settings2,
  Shield,
  Users,
} from 'lucide-react';
import { MessagingConversation, MessagingPublicProfile } from '../../types/messages';
import { isProfileEffectivelyOnline } from '../../services/phoneUtils.js';

interface ConversationListPaneProps {
  conversations: MessagingConversation[];
  selectedConversationId: string | null;
  myUid: string;
  peerProfiles: Record<string, MessagingPublicProfile | null>;
  blockedUids: Set<string>;
  onSelectConversation: (conversationId: string) => void;
  onOpenNewChat: () => void;
  onOpenNewGroup: () => void;
  onOpenPrivacy: () => void;
}

function formatShortTime(millis: number): string {
  if (!millis) return '';
  const d = new Date(millis);
  const now = new Date();
  if (d.toDateString() === now.toDateString()) {
    return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  }
  return d.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

export const ConversationListPane: React.FC<ConversationListPaneProps> = ({
  conversations,
  selectedConversationId,
  myUid,
  peerProfiles,
  blockedUids,
  onSelectConversation,
  onOpenNewChat,
  onOpenNewGroup,
  onOpenPrivacy,
}) => {
  const [search, setSearch] = useState('');

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return conversations;
    return conversations.filter((conv) => {
      const peerUid =
        conv.type === 'DIRECT'
          ? conv.participantUids.find((u) => u !== myUid) || ''
          : '';
      const title =
        conv.type === 'GROUP'
          ? conv.title
          : peerProfiles[peerUid]?.displayName ||
            conv.participantProfiles[peerUid]?.displayName ||
            'AM AI Contact';
      return (
        title.toLowerCase().includes(q) ||
        conv.lastMessageText.toLowerCase().includes(q)
      );
    });
  }, [conversations, search, myUid, peerProfiles]);

  return (
    <div
      data-testid="conversation-list-pane"
      className="h-full flex flex-col bg-[#040B17]/95 border-r border-cyan-500/20"
    >
      {/* Top Toolbar */}
      <div className="p-3.5 border-b border-cyan-500/20 space-y-3 bg-gradient-to-b from-[#071326]/90 to-transparent">
        <div className="flex items-center justify-between gap-2">
          <div>
            <h2 className="font-display text-sm font-black tracking-wider text-white">
              AM AI <span className="text-[#00E5FF]">MESSAGES</span>
            </h2>
            <p className="font-mono-hud text-[9px] text-purple-300/80 tracking-widest">
              REAL-TIME SECURE MESSAGING
            </p>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              data-testid="new-group-btn"
              onClick={onOpenNewGroup}
              title="New Group Chat"
              aria-label="New Group Chat"
              className="w-9 h-9 rounded-xl bg-[#071326] border border-purple-500/35 hover:border-purple-400 text-purple-200 flex items-center justify-center cursor-pointer"
            >
              <Users className="w-4 h-4" />
            </button>
            <button
              type="button"
              data-testid="messages-privacy-btn"
              onClick={onOpenPrivacy}
              title="Privacy & Blocked Contacts"
              aria-label="Messaging Privacy Settings"
              className="w-9 h-9 rounded-xl bg-[#071326] border border-cyan-500/35 hover:border-cyan-400 text-cyan-200 flex items-center justify-center cursor-pointer"
            >
              <Shield className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Search bar */}
        <div className="flex items-center gap-2 px-3 py-2 rounded-xl bg-[#02050B] border border-cyan-500/30 focus-within:border-[#00E5FF]">
          <Search className="w-3.5 h-3.5 text-[#00E5FF] shrink-0" />
          <input
            type="text"
            data-testid="conversations-search-input"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search contacts or chats..."
            className="w-full bg-transparent text-xs text-white placeholder:text-slate-500 focus:outline-none"
          />
        </div>
      </div>

      {/* Conversation List */}
      <div className="flex-1 overflow-y-auto p-2 space-y-1.5">
        {filtered.length === 0 ? (
          <div className="text-center py-10 px-4 space-y-2">
            <p className="text-xs text-slate-300 font-medium">
              {conversations.length === 0
                ? 'No conversations yet.'
                : 'No chats match your search.'}
            </p>
            <p className="text-[11px] text-slate-500">
              Tap New Chat to find another AM AI user by phone number.
            </p>
          </div>
        ) : (
          filtered.map((conv) => {
            const peerUid =
              conv.type === 'DIRECT'
                ? conv.participantUids.find((u) => u !== myUid) || ''
                : '';
            const peer = peerUid ? peerProfiles[peerUid] : null;
            const summary = peerUid ? conv.participantProfiles[peerUid] : null;
            const title =
              conv.type === 'GROUP'
                ? conv.title || 'AM AI Group'
                : peer?.displayName || summary?.displayName || 'AM AI Contact';
            const avatarUrl =
              conv.type === 'GROUP'
                ? conv.photoUrl
                : peer?.avatarUrl || summary?.avatarUrl || '';
            const isOnline =
              conv.type === 'DIRECT' && isProfileEffectivelyOnline(peer);
            const unread = conv.unreadCounts[myUid] || 0;
            const isSelected = conv.id === selectedConversationId;
            const isBlocked = Boolean(peerUid && blockedUids.has(peerUid));
            const iSentLast = conv.lastMessageSenderUid === myUid;

            return (
              <button
                key={conv.id}
                type="button"
                data-testid={`conversation-item-${conv.id}`}
                onClick={() => onSelectConversation(conv.id)}
                className={`w-full p-2.5 rounded-2xl flex items-center gap-3 text-left transition-all cursor-pointer border ${
                  isSelected
                    ? 'bg-gradient-to-r from-[#2F8BFF]/25 via-[#7C3AED]/15 to-transparent border-[#00E5FF]/60 shadow-[0_0_20px_rgba(0,229,255,0.16)]'
                    : 'bg-[#071326]/55 hover:bg-[#071326]/95 border-transparent hover:border-cyan-500/25'
                }`}
              >
                {/* Avatar + Online indicator */}
                <div className="relative shrink-0">
                  {avatarUrl ? (
                    <img
                      src={avatarUrl}
                      alt={title}
                      className="w-11 h-11 rounded-full object-cover border border-cyan-400/40"
                    />
                  ) : (
                    <div
                      className={`w-11 h-11 rounded-full flex items-center justify-center font-display text-xs font-bold text-white border ${
                        conv.type === 'GROUP'
                          ? 'bg-gradient-to-br from-[#2F8BFF]/40 to-[#7C3AED]/50 border-purple-400/50'
                          : 'bg-gradient-to-br from-[#00E5FF]/30 to-[#2F8BFF]/40 border-cyan-400/45'
                      }`}
                    >
                      {conv.type === 'GROUP' ? (
                        <Users className="w-5 h-5 text-cyan-100" />
                      ) : (
                        title.slice(0, 2).toUpperCase()
                      )}
                    </div>
                  )}
                  {isOnline && (
                    <span
                      title="Online"
                      className="absolute bottom-0 right-0 w-3 h-3 rounded-full bg-emerald-400 border-2 border-[#040B17] shadow-[0_0_8px_#34d399]"
                    />
                  )}
                </div>

                {/* Title & Preview */}
                <div className="flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-xs font-bold text-white truncate">
                      {title}
                      {isBlocked && (
                        <span className="ml-1.5 text-[9px] font-mono-hud text-rose-300">
                          [BLOCKED]
                        </span>
                      )}
                    </p>
                    <span className="font-mono-hud text-[10px] text-slate-400 shrink-0">
                      {formatShortTime(conv.lastMessageAtMillis)}
                    </span>
                  </div>

                  <div className="flex items-center justify-between gap-2 mt-0.5">
                    <p className="text-[11px] text-slate-300/90 truncate flex items-center gap-1">
                      {iSentLast && (
                        conv.lastMessageId ? (
                          <CheckCheck className="w-3 h-3 text-[#00E5FF] shrink-0" />
                        ) : (
                          <Check className="w-3 h-3 text-slate-400 shrink-0" />
                        )
                      )}
                      <span className="truncate">
                        {conv.lastMessageText || 'Start chatting on AM AI'}
                      </span>
                    </p>

                    {unread > 0 && (
                      <span className="min-w-[20px] h-5 px-1.5 rounded-full bg-gradient-to-r from-[#00E5FF] to-[#7C3AED] text-white font-mono-hud text-[10px] font-bold flex items-center justify-center shrink-0 shadow-[0_0_12px_rgba(124,58,237,0.45)]">
                        {unread > 99 ? '99+' : unread}
                      </span>
                    )}
                  </div>
                </div>
              </button>
            );
          })
        )}
      </div>

      {/* Prominent Bottom New Chat CTA */}
      <div className="p-3 border-t border-cyan-500/20 bg-[#040B17]/95 flex items-center gap-2">
        <button
          type="button"
          data-testid="new-chat-btn"
          onClick={onOpenNewChat}
          className="flex-1 min-h-[44px] rounded-2xl bg-gradient-to-r from-[#00E5FF] via-[#2F8BFF] to-[#7C3AED] text-white font-display text-xs font-bold tracking-wider flex items-center justify-center gap-2 shadow-[0_0_24px_rgba(47,139,255,0.32)] hover:brightness-110 transition-all cursor-pointer"
        >
          <MessageSquarePlus className="w-4 h-4" />
          <span>New Chat</span>
        </button>
        <button
          type="button"
          onClick={onOpenPrivacy}
          aria-label="Messaging preferences"
          className="w-11 h-11 rounded-2xl bg-[#071326] border border-cyan-500/30 hover:border-cyan-400 text-cyan-200 flex items-center justify-center cursor-pointer"
        >
          <Settings2 className="w-4 h-4" />
        </button>
      </div>
    </div>
  );
};
