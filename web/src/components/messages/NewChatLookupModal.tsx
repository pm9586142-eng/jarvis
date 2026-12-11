import React, { useEffect, useState } from 'react';
import {
  Mail,
  MessageSquarePlus,
  Search,
  Share2,
  UserPlus,
  X,
} from 'lucide-react';
import { searchRegisteredAmAiUsers } from '../../services/messagingService';
import { isProfileEffectivelyOnline } from '../../services/phoneUtils.js';
import { UserDirectoryEntry } from '../../types/messages';

interface NewChatLookupModalProps {
  isOpen: boolean;
  themeMode?: 'dark' | 'light';
  onClose: () => void;
  onStartChat: (user: UserDirectoryEntry) => Promise<void>;
}

export const NewChatLookupModal: React.FC<NewChatLookupModalProps> = ({
  isOpen,
  themeMode = 'dark',
  onClose,
  onStartChat,
}) => {
  const [queryText, setQueryText] = useState('');
  const [searching, setSearching] = useState(false);
  const [openingUid, setOpeningUid] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [results, setResults] = useState<UserDirectoryEntry[]>([]);
  const [hasSearched, setHasSearched] = useState(false);
  const [inviteStatus, setInviteStatus] = useState<string | null>(null);

  const isDark = themeMode === 'dark';

  useEffect(() => {
    if (!isOpen) return;
    const clean = queryText.trim();
    if (clean.length < 2) {
      setResults([]);
      setHasSearched(false);
      return;
    }
    const timer = window.setTimeout(() => {
      void runSearch(clean);
    }, 280);
    return () => window.clearTimeout(timer);
  }, [isOpen, queryText]);

  const runSearch = async (term: string) => {
    setErrorMsg(null);
    setInviteStatus(null);
    setSearching(true);
    try {
      const users = await searchRegisteredAmAiUsers(term);
      setResults(users);
      setHasSearched(true);
    } catch (err) {
      setErrorMsg(
        err instanceof Error ? err.message : 'Unable to search AM AI directory right now.'
      );
    } finally {
      setSearching(false);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (queryText.trim().length < 2) {
      setErrorMsg('Enter at least 2 characters of a name or email address.');
      return;
    }
    void runSearch(queryText.trim());
  };

  const handleManualInvite = async () => {
    setInviteStatus(null);
    try {
      const res = await fetch('/api/messages/invite-info', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ origin: window.location.origin }),
      });
      const data = (await res.json().catch(() => ({}))) as {
        inviteText?: string;
        inviteUrl?: string;
      };
      const shareText =
        data.inviteText ||
        `Join me on AM AI Messages! Open ${window.location.origin} and sign in with your AM AI account.`;
      if (navigator.share) {
        await navigator.share({
          title: 'Join AM AI Messages',
          text: shareText,
          url: data.inviteUrl || window.location.origin,
        });
        setInviteStatus('Invitation share sheet opened.');
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(shareText);
        setInviteStatus('Invitation link copied to clipboard.');
      } else {
        setInviteStatus(shareText);
      }
    } catch {
      setInviteStatus('Share your AM AI link manually whenever ready.');
    }
  };

  if (!isOpen) return null;

  return (
    <div
      data-testid="new-chat-lookup-modal"
      className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div
        className={`w-full max-w-md rounded-2xl border p-5 space-y-4 shadow-2xl ${
          isDark
            ? 'bg-[#08171A] border-emerald-500/35 text-white'
            : 'bg-white border-emerald-200 text-slate-900'
        }`}
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-[#00A884]/20 border border-[#00A884]/40 flex items-center justify-center">
              <UserPlus className="w-4 h-4 text-[#00A884]" />
            </div>
            <div>
              <h2 className="text-base font-bold">New AM AI Chat</h2>
              <p className={`text-[11px] ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                Search registered AM AI users by name or email
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close new chat dialog"
            className={`p-2 rounded-lg cursor-pointer ${
              isDark ? 'text-slate-400 hover:text-white' : 'text-slate-500 hover:text-slate-900'
            }`}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-2.5">
          <div
            className={`flex items-center gap-2 rounded-xl border px-3 py-2.5 ${
              isDark
                ? 'bg-[#041013] border-emerald-500/30 focus-within:border-[#00A884]'
                : 'bg-slate-50 border-slate-200 focus-within:border-[#00896B]'
            }`}
          >
            <Search className="w-4 h-4 text-[#00A884] shrink-0" />
            <input
              type="text"
              data-testid="lookup-user-input"
              value={queryText}
              onChange={(e) => setQueryText(e.target.value)}
              placeholder="Search name or email (e.g. Priya or priya@...)"
              className="flex-1 bg-transparent text-sm focus:outline-none placeholder:text-slate-500"
            />
          </div>

          <button
            type="submit"
            data-testid="lookup-user-submit"
            disabled={searching}
            className="w-full min-h-[42px] rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-xs font-bold flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
          >
            <Search className="w-4 h-4" />
            <span>{searching ? 'Searching AM AI Directory...' : 'Search AM AI Users'}</span>
          </button>
        </form>

        {errorMsg && (
          <div className="rounded-xl bg-rose-500/12 border border-rose-400/40 p-3 text-xs text-rose-300">
            {errorMsg}
          </div>
        )}

        <div className="space-y-2 max-h-64 overflow-y-auto">
          {results.map((user) => {
            const isOnline = isProfileEffectivelyOnline(user);
            return (
              <div
                key={user.uid}
                data-testid={`directory-user-item-${user.uid}`}
                className={`rounded-xl border p-3 flex items-center justify-between gap-3 ${
                  isDark
                    ? 'bg-[#0D2126] border-emerald-500/20'
                    : 'bg-slate-50 border-slate-200'
                }`}
              >
                <div className="flex items-center gap-3 min-w-0">
                  <div className="relative shrink-0">
                    {user.avatarUrl ? (
                      <img
                        src={user.avatarUrl}
                        alt={user.displayName}
                        className="w-10 h-10 rounded-full object-cover border border-[#00A884]/40"
                      />
                    ) : (
                      <div className="w-10 h-10 rounded-full bg-[#00A884]/25 border border-[#00A884]/45 flex items-center justify-center text-xs font-bold text-[#00A884]">
                        {user.displayName.slice(0, 2).toUpperCase()}
                      </div>
                    )}
                    {isOnline && (
                      <span className="absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-[#00E676] border-2 border-[#08171A]" />
                    )}
                  </div>
                  <div className="min-w-0">
                    <p className="text-sm font-semibold truncate">{user.displayName}</p>
                    <p
                      className={`text-[11px] truncate flex items-center gap-1 ${
                        isDark ? 'text-slate-400' : 'text-slate-500'
                      }`}
                    >
                      {user.emailMasked ? (
                        <>
                          <Mail className="w-3 h-3 shrink-0" />
                          <span>{user.emailMasked}</span>
                        </>
                      ) : (
                        <span>{user.bio || 'AM AI User'}</span>
                      )}
                    </p>
                  </div>
                </div>

                <button
                  type="button"
                  data-testid={`start-chat-user-${user.uid}`}
                  disabled={openingUid === user.uid}
                  onClick={async () => {
                    setOpeningUid(user.uid);
                    try {
                      await onStartChat(user);
                      onClose();
                    } finally {
                      setOpeningUid(null);
                    }
                  }}
                  className="px-3 py-2 rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-xs font-semibold flex items-center gap-1.5 shrink-0 cursor-pointer disabled:opacity-50"
                >
                  <MessageSquarePlus className="w-3.5 h-3.5" />
                  <span>{openingUid === user.uid ? 'Opening...' : 'Chat'}</span>
                </button>
              </div>
            );
          })}

          {hasSearched && !searching && results.length === 0 && !errorMsg && (
            <div
              className={`rounded-xl border p-4 text-center space-y-2.5 ${
                isDark
                  ? 'bg-[#041013] border-emerald-500/25'
                  : 'bg-slate-50 border-slate-200'
              }`}
            >
              <p className="text-xs font-semibold">
                No registered AM AI users matched "{queryText.trim()}".
              </p>
              <p className={`text-[11px] ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                Ask them to sign in to AM AI Messages, or share an invitation link manually.
              </p>
              <button
                type="button"
                data-testid="manual-invite-btn"
                onClick={() => void handleManualInvite()}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-[#00A884]/45 text-[#00A884] text-xs font-semibold cursor-pointer"
              >
                <Share2 className="w-3.5 h-3.5" />
                <span>Share Invite Link</span>
              </button>
              {inviteStatus && (
                <p className="text-[11px] text-[#00A884]">{inviteStatus}</p>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
