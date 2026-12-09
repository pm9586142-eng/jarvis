import React from 'react';
import { Check, MessageSquare, X } from 'lucide-react';
import { PendingVoiceMessageConfirmation } from '../../types/messages';

interface VoiceConfirmationBannerProps {
  pending: PendingVoiceMessageConfirmation | null;
  sending?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export const VoiceConfirmationBanner: React.FC<VoiceConfirmationBannerProps> = ({
  pending,
  sending = false,
  onConfirm,
  onCancel,
}) => {
  if (!pending) return null;

  return (
    <div
      role="dialog"
      aria-label="Confirm voice message"
      data-testid="voice-message-confirmation-banner"
      className="fixed bottom-4 left-1/2 -translate-x-1/2 z-[65] w-[calc(100%-2rem)] max-w-lg rounded-2xl bg-[#071022]/95 border border-cyan-400/60 shadow-[0_0_40px_rgba(0,229,255,0.24)] p-4 backdrop-blur-xl space-y-3"
    >
      <div className="flex items-start justify-between gap-2">
        <div className="flex items-center gap-2 text-[#00E5FF]">
          <MessageSquare className="w-4 h-4 shrink-0" />
          <p className="font-mono-hud text-xs font-bold tracking-wider">
            CONFIRM AM AI MESSAGE TO {pending.recipientName.toUpperCase()}
          </p>
        </div>
        <button
          type="button"
          onClick={onCancel}
          aria-label="Cancel voice message"
          className="text-slate-400 hover:text-white cursor-pointer"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <p className="rounded-xl bg-[#040B17] border border-cyan-500/30 px-3 py-2 text-sm text-white">
        &ldquo;{pending.messageText}&rdquo;
      </p>

      <div className="flex items-center justify-end gap-2">
        <button
          type="button"
          data-testid="voice-msg-cancel-btn"
          onClick={onCancel}
          className="px-3.5 py-2 rounded-xl border border-slate-700 text-xs font-mono-hud text-slate-300 hover:text-white cursor-pointer"
        >
          Cancel
        </button>
        <button
          type="button"
          data-testid="voice-msg-confirm-btn"
          disabled={sending}
          onClick={onConfirm}
          className="px-4 py-2 rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-mono-hud text-xs font-bold flex items-center gap-1.5 cursor-pointer disabled:opacity-50"
        >
          <Check className="w-4 h-4" />
          <span>{sending ? 'Sending...' : 'Confirm & Send'}</span>
        </button>
      </div>
    </div>
  );
};
