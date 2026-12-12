import React from 'react';
import {
  Ban,
  Check,
  Monitor,
  Moon,
  Shield,
  Sun,
  Unlock,
  X,
} from 'lucide-react';
import {
  BlockedUserEntry,
  MessagingThemePreference,
  PrivateMessagingConfig,
} from '../../types/messages';

interface MessagesPrivacyModalProps {
  isOpen: boolean;
  themeMode?: 'dark' | 'light';
  config: PrivateMessagingConfig | null;
  blockedUsers: BlockedUserEntry[];
  onClose: () => void;
  onUpdatePrivacy: (patch: {
    showPreviews: boolean;
    showOnlineStatus: boolean;
    sendReadReceipts: boolean;
    themePreference?: MessagingThemePreference;
  }) => Promise<void>;
  onUnblockUser: (blockedUid: string) => Promise<void>;
}

export const MessagesPrivacyModal: React.FC<MessagesPrivacyModalProps> = ({
  isOpen,
  themeMode = 'dark',
  config,
  blockedUsers,
  onClose,
  onUpdatePrivacy,
  onUnblockUser,
}) => {
  if (!isOpen) return null;

  const isDark = themeMode === 'dark';
  const showPreviews = config?.showPreviews !== false;
  const showOnlineStatus = config?.showOnlineStatus !== false;
  const sendReadReceipts = config?.sendReadReceipts !== false;
  const currentTheme: MessagingThemePreference = config?.themePreference || 'DARK';

  const toggle = (key: 'showPreviews' | 'showOnlineStatus' | 'sendReadReceipts') => {
    void onUpdatePrivacy({
      showPreviews: key === 'showPreviews' ? !showPreviews : showPreviews,
      showOnlineStatus: key === 'showOnlineStatus' ? !showOnlineStatus : showOnlineStatus,
      sendReadReceipts: key === 'sendReadReceipts' ? !sendReadReceipts : sendReadReceipts,
      themePreference: currentTheme,
    });
  };

  const setTheme = (pref: MessagingThemePreference) => {
    void onUpdatePrivacy({
      showPreviews,
      showOnlineStatus,
      sendReadReceipts,
      themePreference: pref,
    });
  };

  return (
    <div
      data-testid="messages-privacy-modal"
      className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4"
    >
      <div
        className={`w-full max-w-md rounded-2xl border p-5 space-y-4 shadow-2xl ${
          isDark
            ? 'bg-[#06112B] border-[#1D7AFC]/50 text-white shadow-[0_0_32px_rgba(29,122,252,0.28)]'
            : 'bg-white border-blue-200 text-slate-900'
        }`}
      >
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Shield className="w-5 h-5 text-[#38BDF8]" />
            <h2 className="text-base font-bold">Messages Privacy & Theme</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close privacy settings"
            className="p-2 rounded-lg text-slate-400 hover:text-current cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Theme Selector */}
        <div className="space-y-2">
          <p className={`text-[11px] font-semibold uppercase tracking-wider ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
            Appearance Theme
          </p>
          <div className="grid grid-cols-3 gap-2">
            {(
              [
                { id: 'DARK', label: 'Dark', icon: Moon },
                { id: 'LIGHT', label: 'Light', icon: Sun },
                { id: 'SYSTEM', label: 'System', icon: Monitor },
              ] as const
            ).map(({ id, label, icon: Icon }) => {
              const selected = currentTheme === id;
              return (
                <button
                  key={id}
                  type="button"
                  data-testid={`theme-option-${id.toLowerCase()}`}
                  onClick={() => setTheme(id)}
                  className={`py-2 px-3 rounded-xl border text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer ${
                    selected
                      ? 'bg-[#1D7AFC]/25 border-[#38BDF8] text-[#38BDF8]'
                      : isDark
                        ? 'bg-[#030A1C] border-[#1D7AFC]/25 text-slate-300'
                        : 'bg-blue-50/50 border-blue-200 text-slate-700'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5" />
                  <span>{label}</span>
                </button>
              );
            })}
          </div>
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
              desc: 'Allow contacts to see your live status & last seen',
              value: showOnlineStatus,
            },
            {
              key: 'sendReadReceipts' as const,
              title: 'Read Receipts',
              desc: 'Send read confirmation checkmarks in 1-to-1 chats',
              value: sendReadReceipts,
            },
          ].map((item) => (
            <button
              key={item.key}
              type="button"
              data-testid={`privacy-toggle-${item.key}`}
              onClick={() => toggle(item.key)}
              className={`w-full p-3 rounded-xl border flex items-center justify-between gap-3 text-left cursor-pointer ${
                isDark
                  ? 'bg-[#030A1C] border-[#1D7AFC]/25 hover:border-[#38BDF8]/70'
                  : 'bg-blue-50/50 border-blue-200 hover:border-[#0066FF]'
              }`}
            >
              <div className="min-w-0">
                <p className="text-xs font-semibold">{item.title}</p>
                <p className={`text-[11px] mt-0.5 ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                  {item.desc}
                </p>
              </div>
              <span
                className={`w-11 h-6 rounded-full p-0.5 transition-colors flex items-center shrink-0 ${
                  item.value
                    ? 'bg-gradient-to-r from-[#0099FF] to-[#7C3AED] justify-end'
                    : 'bg-slate-600 justify-start'
                }`}
              >
                <span className="w-5 h-5 rounded-full bg-white flex items-center justify-center">
                  {item.value && <Check className="w-3 h-3 text-[#2563EB]" />}
                </span>
              </span>
            </button>
          ))}
        </div>

        <div className="space-y-2 pt-2 border-t border-[#1D7AFC]/25">
          <div className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            <Ban className="w-3.5 h-3.5 text-rose-400" />
            <span>Blocked Contacts ({blockedUsers.length})</span>
          </div>

          {blockedUsers.length === 0 ? (
            <p className="text-xs text-slate-500">No blocked AM AI users.</p>
          ) : (
            <div className="space-y-1.5 max-h-36 overflow-y-auto">
              {blockedUsers.map((entry) => (
                <div
                  key={entry.blockedUid}
                  className={`flex items-center justify-between px-3 py-2 rounded-xl border ${
                    isDark ? 'bg-[#030A1C] border-[#1D7AFC]/25' : 'bg-blue-50/50 border-blue-200'
                  }`}
                >
                  <span className="text-xs truncate">{entry.blockedDisplayName}</span>
                  <button
                    type="button"
                    onClick={() => void onUnblockUser(entry.blockedUid)}
                    className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-[#1D7AFC]/20 border border-[#38BDF8]/40 text-[11px] font-semibold text-[#38BDF8] cursor-pointer"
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
