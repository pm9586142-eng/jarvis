import React from 'react';
import {
  Ban,
  Check,
  Shield,
  Unlock,
  X,
} from 'lucide-react';
import { BlockedUserEntry, PrivateMessagingConfig } from '../../types/messages';

interface MessagesPrivacyModalProps {
  isOpen: boolean;
  config: PrivateMessagingConfig | null;
  blockedUsers: BlockedUserEntry[];
  onClose: () => void;
  onUpdatePrivacy: (patch: {
    showPreviews: boolean;
    showOnlineStatus: boolean;
    sendReadReceipts: boolean;
    allowGroupInvites: boolean;
  }) => Promise<void>;
  onUnblockUser: (blockedUid: string) => Promise<void>;
}

export const MessagesPrivacyModal: React.FC<MessagesPrivacyModalProps> = ({
  isOpen,
  config,
  blockedUsers,
  onClose,
  onUpdatePrivacy,
  onUnblockUser,
}) => {
  if (!isOpen) return null;

  const showPreviews = config?.showPreviews !== false;
  const showOnlineStatus = config?.showOnlineStatus !== false;
  const sendReadReceipts = config?.sendReadReceipts !== false;
  const allowGroupInvites = config?.allowGroupInvites !== false;

  const toggle = (key: 'showPreviews' | 'showOnlineStatus' | 'sendReadReceipts' | 'allowGroupInvites') => {
    void onUpdatePrivacy({
      showPreviews: key === 'showPreviews' ? !showPreviews : showPreviews,
      showOnlineStatus: key === 'showOnlineStatus' ? !showOnlineStatus : showOnlineStatus,
      sendReadReceipts: key === 'sendReadReceipts' ? !sendReadReceipts : sendReadReceipts,
      allowGroupInvites: key === 'allowGroupInvites' ? !allowGroupInvites : allowGroupInvites,
    });
  };

  return (
    <div
      data-testid="messages-privacy-modal"
      className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div className="w-full max-w-md rounded-2xl bg-[#071022] border border-cyan-400/45 shadow-[0_0_40px_rgba(0,229,255,0.18)] p-5 space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Shield className="w-5 h-5 text-[#00E5FF]" />
            <h2 className="font-display text-base font-bold tracking-wider text-white">
              MESSAGING PRIVACY &amp; SAFETY
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close privacy settings"
            className="p-2 rounded-lg text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="space-y-2.5">
          {[
            {
              key: 'showPreviews' as const,
              title: 'Notification Message Previews',
              desc: 'Show sender and message preview in push alerts',
              value: showPreviews,
            },
            {
              key: 'showOnlineStatus' as const,
              title: 'Online Status & Last Seen',
              desc: 'Allow contacts to see your active presence & last seen',
              value: showOnlineStatus,
            },
            {
              key: 'sendReadReceipts' as const,
              title: 'Read Receipts (Blue Checks)',
              desc: 'Send read confirmation when viewing a conversation',
              value: sendReadReceipts,
            },
            {
              key: 'allowGroupInvites' as const,
              title: 'Allow Group Invitations',
              desc: 'Let AM AI contacts add you to group chats',
              value: allowGroupInvites,
            },
          ].map((item) => (
            <button
              key={item.key}
              type="button"
              data-testid={`privacy-toggle-${item.key}`}
              onClick={() => toggle(item.key)}
              className="w-full p-3 rounded-xl bg-[#040B17] border border-slate-800 hover:border-cyan-400/45 flex items-center justify-between gap-3 text-left cursor-pointer"
            >
              <div className="min-w-0">
                <p className="text-xs font-semibold text-white">{item.title}</p>
                <p className="text-[11px] text-slate-400 mt-0.5">{item.desc}</p>
              </div>
              <span
                className={`w-11 h-6 rounded-full p-0.5 transition-colors flex items-center shrink-0 ${
                  item.value ? 'bg-[#00E5FF] justify-end' : 'bg-slate-700 justify-start'
                }`}
              >
                <span className="w-5 h-5 rounded-full bg-[#02050B] flex items-center justify-center">
                  {item.value && <Check className="w-3 h-3 text-[#00E5FF]" />}
                </span>
              </span>
            </button>
          ))}
        </div>

        <div className="space-y-2 pt-2 border-t border-slate-800">
          <div className="flex items-center gap-1.5 font-mono-hud text-[10px] text-slate-400">
            <Ban className="w-3.5 h-3.5 text-rose-400" />
            <span>BLOCKED CONTACTS ({blockedUsers.length})</span>
          </div>

          {blockedUsers.length === 0 ? (
            <p className="text-xs text-slate-500">No blocked AM AI users.</p>
          ) : (
            <div className="space-y-1.5 max-h-36 overflow-y-auto">
              {blockedUsers.map((entry) => (
                <div
                  key={entry.blockedUid}
                  className="flex items-center justify-between px-3 py-2 rounded-xl bg-[#040B17] border border-slate-800"
                >
                  <span className="text-xs text-slate-200 truncate">
                    {entry.blockedDisplayName}
                  </span>
                  <button
                    type="button"
                    onClick={() => void onUnblockUser(entry.blockedUid)}
                    className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-cyan-500/15 border border-cyan-400/40 text-[10px] font-mono-hud text-cyan-200 cursor-pointer"
                  >
                    <Unlock className="w-3 h-3" />
                    Unblock
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
