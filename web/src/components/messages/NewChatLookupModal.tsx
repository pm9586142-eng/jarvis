import React, { useState } from 'react';
import {
  MessageSquarePlus,
  Search,
  Share2,
  UserPlus,
  X,
} from 'lucide-react';
import {
  COUNTRY_DIAL_CODES,
  maskPhoneNumber,
} from '../../services/phoneUtils.js';
import { lookupUserByPhone } from '../../services/messagingService';
import { PhoneLookupResult } from '../../types/messages';

interface NewChatLookupModalProps {
  isOpen: boolean;
  onClose: () => void;
  onStartChat: (result: PhoneLookupResult) => Promise<void>;
}

export const NewChatLookupModal: React.FC<NewChatLookupModalProps> = ({
  isOpen,
  onClose,
  onStartChat,
}) => {
  const [dialCode, setDialCode] = useState('+91');
  const [phoneInput, setPhoneInput] = useState('');
  const [searching, setSearching] = useState(false);
  const [openingChat, setOpeningChat] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [lookupResult, setLookupResult] = useState<PhoneLookupResult | null>(null);
  const [inviteStatus, setInviteStatus] = useState<string | null>(null);

  if (!isOpen) return null;

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setInviteStatus(null);
    setLookupResult(null);
    setSearching(true);
    try {
      const res = await lookupUserByPhone(phoneInput, dialCode);
      setLookupResult(res);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Unable to search number right now.');
    } finally {
      setSearching(false);
    }
  };

  const handleManualInvite = async () => {
    setInviteStatus(null);
    try {
      const res = await fetch('/api/messages/invite-info', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          phoneNumber: lookupResult?.phoneE164 || phoneInput,
        }),
      });
      const data = (await res.json().catch(() => ({}))) as {
        inviteText?: string;
        appUrl?: string;
      };
      const shareText =
        data.inviteText ||
        `Join me on AM AI Messages! Download or open AM AI and verify your mobile number to chat securely: ${window.location.origin}/messages`;

      if (navigator.share) {
        await navigator.share({
          title: 'Join AM AI Messages',
          text: shareText,
          url: data.appUrl || `${window.location.origin}/messages`,
        });
        setInviteStatus('Invitation share sheet opened.');
      } else if (navigator.clipboard) {
        await navigator.clipboard.writeText(shareText);
        setInviteStatus('Invitation link copied to clipboard. Share it manually anytime.');
      } else {
        setInviteStatus(shareText);
      }
    } catch {
      setInviteStatus('Copy or share your AM AI link manually when ready.');
    }
  };

  return (
    <div
      data-testid="new-chat-lookup-modal"
      className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div className="w-full max-w-md rounded-2xl bg-[#071022] border border-cyan-400/45 shadow-[0_0_40px_rgba(0,229,255,0.18)] p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <UserPlus className="w-5 h-5 text-[#00E5FF]" />
            <h2 className="font-display text-base font-bold tracking-wider text-white">
              NEW CHAT BY NUMBER
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close new chat dialog"
            className="p-2 rounded-lg text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <p className="text-xs text-slate-300 leading-relaxed">
          Enter a verified mobile number to start an internet-based AM AI conversation.
        </p>

        <form onSubmit={handleLookup} className="space-y-2.5">
          <div className="flex gap-2">
            <select
              aria-label="Country code"
              value={dialCode}
              onChange={(e) => setDialCode(e.target.value)}
              className="w-28 rounded-xl bg-[#040B17] border border-cyan-500/35 px-2.5 py-2.5 text-xs text-cyan-100 focus:border-[#00E5FF] focus:outline-none"
            >
              {COUNTRY_DIAL_CODES.map((c) => (
                <option key={`${c.iso}-${c.dial}`} value={c.dial} className="bg-[#040B17]">
                  {c.iso} {c.dial}
                </option>
              ))}
            </select>
            <input
              type="tel"
              required
              data-testid="lookup-phone-input"
              value={phoneInput}
              onChange={(e) => setPhoneInput(e.target.value)}
              placeholder="e.g. 9876543210"
              className="flex-1 rounded-xl bg-[#040B17] border border-cyan-500/35 px-3 py-2.5 text-sm text-white placeholder:text-slate-500 focus:border-[#00E5FF] focus:outline-none"
            />
          </div>

          <button
            type="submit"
            data-testid="lookup-phone-submit"
            disabled={searching}
            className="w-full min-h-[44px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-mono-hud text-xs font-bold flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
          >
            <Search className="w-4 h-4" />
            <span>{searching ? 'Searching AM AI Directory...' : 'Find AM AI User'}</span>
          </button>
        </form>

        {errorMsg && (
          <div className="rounded-xl bg-rose-500/12 border border-rose-400/40 p-3 text-xs text-rose-200">
            {errorMsg}
          </div>
        )}

        {lookupResult && lookupResult.registered && (
          <div
            data-testid="lookup-result-registered"
            className="rounded-xl bg-[#040B17] border border-emerald-400/45 p-3.5 space-y-3"
          >
            <div className="flex items-center gap-3">
              {lookupResult.avatarUrl ? (
                <img
                  src={lookupResult.avatarUrl}
                  alt={lookupResult.displayName}
                  className="w-11 h-11 rounded-full object-cover border border-cyan-400/50"
                />
              ) : (
                <div className="w-11 h-11 rounded-full bg-gradient-to-br from-[#00E5FF]/30 to-[#7C3AED]/40 border border-cyan-400/50 flex items-center justify-center font-display text-sm font-bold text-white">
                  {(lookupResult.displayName || 'AM').slice(0, 2).toUpperCase()}
                </div>
              )}
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-white truncate">
                  {lookupResult.displayName}
                </p>
                <p className="font-mono-hud text-[11px] text-emerald-300">
                  Registered on AM AI • {maskPhoneNumber(lookupResult.phoneE164)}
                </p>
              </div>
            </div>

            <button
              type="button"
              data-testid="lookup-open-chat-btn"
              disabled={openingChat}
              onClick={async () => {
                setOpeningChat(true);
                try {
                  await onStartChat(lookupResult);
                  onClose();
                } finally {
                  setOpeningChat(false);
                }
              }}
              className="w-full min-h-[42px] rounded-xl bg-gradient-to-r from-[#2F8BFF] to-[#7C3AED] text-white font-semibold text-xs flex items-center justify-center gap-2 cursor-pointer disabled:opacity-50"
            >
              <MessageSquarePlus className="w-4 h-4" />
              <span>{openingChat ? 'Opening Conversation...' : 'Open Private Chat'}</span>
            </button>
          </div>
        )}

        {lookupResult && !lookupResult.registered && (
          <div
            data-testid="lookup-result-unregistered"
            className="rounded-xl bg-[#040B17] border border-purple-400/40 p-3.5 space-y-3"
          >
            <div>
              <p className="text-sm font-semibold text-amber-200">
                This number is not registered with AM AI.
              </p>
              <p className="text-xs text-slate-400 mt-1">
                Checked {maskPhoneNumber(lookupResult.phoneE164)}. You can manually share an invitation link — AM AI never sends automatic SMS messages.
              </p>
            </div>

            <button
              type="button"
              data-testid="manual-invite-btn"
              onClick={() => void handleManualInvite()}
              className="w-full min-h-[40px] rounded-xl border border-purple-400/50 bg-purple-500/15 hover:bg-purple-500/25 text-purple-100 font-mono-hud text-xs font-bold flex items-center justify-center gap-2 cursor-pointer"
            >
              <Share2 className="w-4 h-4" />
              <span>Share Manual Invite Link</span>
            </button>

            {inviteStatus && (
              <p className="text-[11px] text-cyan-200 leading-relaxed">{inviteStatus}</p>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
