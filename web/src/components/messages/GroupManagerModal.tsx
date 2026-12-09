import React, { useState } from 'react';
import {
  Camera,
  Crown,
  LogOut,
  Plus,
  Search,
  Shield,
  Trash2,
  Users,
  X,
} from 'lucide-react';
import {
  addGroupMembers,
  createGroupConversation,
  lookupUserByPhone,
  promoteGroupAdmin,
  removeGroupMember,
  updateGroupInfo,
} from '../../services/messagingService';
import { MessagingConversation } from '../../types/messages';

interface GroupManagerModalProps {
  isOpen: boolean;
  mode: 'create' | 'manage';
  myUid: string;
  myDisplayName: string;
  myAvatarUrl?: string;
  conversation?: MessagingConversation | null;
  onClose: () => void;
  onCreated?: (conversationId: string) => void;
}

export const GroupManagerModal: React.FC<GroupManagerModalProps> = ({
  isOpen,
  mode,
  myUid,
  myDisplayName,
  myAvatarUrl,
  conversation,
  onClose,
  onCreated,
}) => {
  const [groupName, setGroupName] = useState(
    mode === 'manage' && conversation ? conversation.title : ''
  );
  const [photoFile, setPhotoFile] = useState<File | null>(null);
  const [phoneInput, setPhoneInput] = useState('');
  const [pendingMembers, setPendingMembers] = useState<
    Array<{ uid: string; displayName: string; avatarUrl?: string }>
  >([]);
  const [busy, setBusy] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  if (!isOpen) return null;

  const isAdmin =
    mode === 'create' ||
    Boolean(conversation && conversation.adminUids.includes(myUid));

  const handleAddMemberByPhone = async () => {
    setErrorMsg(null);
    if (!phoneInput.trim()) return;
    setBusy(true);
    try {
      const res = await lookupUserByPhone(phoneInput);
      if (!res.registered || !res.uid) {
        setErrorMsg('This number is not registered with AM AI.');
        return;
      }
      if (res.uid === myUid) {
        setErrorMsg('You are already included in the group.');
        return;
      }
      if (mode === 'manage' && conversation) {
        if (conversation.participantUids.includes(res.uid)) {
          setErrorMsg('User is already a group member.');
          return;
        }
        await addGroupMembers(conversation, [
          {
            uid: res.uid,
            displayName: res.displayName || 'AM AI User',
            avatarUrl: res.avatarUrl,
          },
        ]);
      } else {
        setPendingMembers((prev) =>
          prev.some((m) => m.uid === res.uid)
            ? prev
            : [
                ...prev,
                {
                  uid: res.uid!,
                  displayName: res.displayName || 'AM AI User',
                  avatarUrl: res.avatarUrl,
                },
              ]
        );
      }
      setPhoneInput('');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Unable to find member.');
    } finally {
      setBusy(false);
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setBusy(true);
    try {
      if (mode === 'create') {
        const groupId = await createGroupConversation({
          title: groupName,
          members: pendingMembers,
          photoFile,
          currentDisplayName: myDisplayName,
          currentAvatarUrl: myAvatarUrl,
        });
        onCreated?.(groupId);
        onClose();
      } else if (conversation && isAdmin) {
        await updateGroupInfo(conversation.id, groupName || conversation.title, photoFile);
        onClose();
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Unable to save group changes.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      data-testid="group-manager-modal"
      className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4 overflow-y-auto"
    >
      <div className="w-full max-w-md rounded-2xl bg-[#071022] border border-purple-400/45 shadow-[0_0_40px_rgba(124,58,237,0.2)] p-5 space-y-4 my-auto">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Users className="w-5 h-5 text-purple-300" />
            <h2 className="font-display text-base font-bold tracking-wider text-white">
              {mode === 'create' ? 'CREATE GROUP CHAT' : 'GROUP INFO & MEMBERS'}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close group dialog"
            className="p-2 rounded-lg text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {errorMsg && (
          <div className="rounded-xl bg-rose-500/12 border border-rose-400/40 p-2.5 text-xs text-rose-200">
            {errorMsg}
          </div>
        )}

        <form onSubmit={handleSave} className="space-y-3">
          <div>
            <label className="block font-mono-hud text-[10px] text-cyan-300 mb-1">
              GROUP NAME
            </label>
            <input
              type="text"
              required
              disabled={!isAdmin}
              data-testid="group-name-input"
              value={groupName}
              onChange={(e) => setGroupName(e.target.value)}
              placeholder="e.g. Stark Operations"
              className="w-full rounded-xl bg-[#040B17] border border-cyan-500/30 px-3 py-2 text-sm text-white focus:border-[#00E5FF] focus:outline-none disabled:opacity-60"
            />
          </div>

          {isAdmin && (
            <div className="flex items-center gap-2.5">
              <label className="inline-flex items-center gap-2 px-3 py-2 rounded-xl bg-[#040B17] border border-purple-400/40 text-xs text-purple-200 cursor-pointer">
                <Camera className="w-4 h-4" />
                <span>{photoFile ? photoFile.name : 'Choose Group Photo'}</span>
                <input
                  type="file"
                  accept="image/*"
                  onChange={(e) => setPhotoFile(e.target.files?.[0] || null)}
                  className="hidden"
                />
              </label>
            </div>
          )}

          {isAdmin && (
            <div className="space-y-1.5">
              <label className="block font-mono-hud text-[10px] text-cyan-300">
                ADD MEMBER BY VERIFIED PHONE NUMBER
              </label>
              <div className="flex gap-2">
                <input
                  type="tel"
                  data-testid="group-add-member-phone"
                  value={phoneInput}
                  onChange={(e) => setPhoneInput(e.target.value)}
                  placeholder="+91 9876543210"
                  className="flex-1 rounded-xl bg-[#040B17] border border-cyan-500/30 px-3 py-2 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
                />
                <button
                  type="button"
                  disabled={busy || !phoneInput.trim()}
                  onClick={() => void handleAddMemberByPhone()}
                  className="px-3 py-2 rounded-xl bg-cyan-500/20 border border-cyan-400/50 text-cyan-100 text-xs font-mono-hud font-bold flex items-center gap-1 cursor-pointer disabled:opacity-50"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>Add</span>
                </button>
              </div>
            </div>
          )}

          {/* Member list */}
          <div className="rounded-xl bg-[#040B17] border border-slate-800 p-3 space-y-2 max-h-56 overflow-y-auto">
            <p className="font-mono-hud text-[10px] text-slate-400">
              {mode === 'create'
                ? `MEMBERS (${pendingMembers.length + 1})`
                : `GROUP MEMBERS (${conversation?.participantUids.length || 0})`}
            </p>

            {mode === 'create' ? (
              <>
                <div className="flex items-center justify-between text-xs text-slate-200 py-1">
                  <span>{myDisplayName} (You)</span>
                  <span className="inline-flex items-center gap-1 text-[10px] font-mono-hud text-amber-300">
                    <Crown className="w-3 h-3" /> ADMIN
                  </span>
                </div>
                {pendingMembers.map((m) => (
                  <div
                    key={m.uid}
                    className="flex items-center justify-between text-xs text-slate-200 py-1 border-t border-slate-800/70"
                  >
                    <span className="truncate">{m.displayName}</span>
                    <button
                      type="button"
                      onClick={() =>
                        setPendingMembers((prev) => prev.filter((x) => x.uid !== m.uid))
                      }
                      className="text-rose-300 hover:text-rose-200 cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </>
            ) : (
              conversation?.participantUids.map((uid) => {
                const profile = conversation.participantProfiles[uid];
                const memberAdmin = conversation.adminUids.includes(uid);
                return (
                  <div
                    key={uid}
                    className="flex items-center justify-between gap-2 text-xs text-slate-200 py-1.5 border-t border-slate-800/70 first:border-none"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-medium">
                        {profile?.displayName || uid}
                        {uid === myUid ? ' (You)' : ''}
                      </p>
                      {memberAdmin && (
                        <span className="inline-flex items-center gap-1 text-[10px] font-mono-hud text-amber-300">
                          <Crown className="w-3 h-3" /> Group Admin
                        </span>
                      )}
                    </div>

                    {isAdmin && uid !== myUid && (
                      <div className="flex items-center gap-1.5 shrink-0">
                        {!memberAdmin && (
                          <button
                            type="button"
                            title="Make Admin"
                            onClick={() => void promoteGroupAdmin(conversation, uid)}
                            className="p-1.5 rounded-lg bg-amber-500/15 border border-amber-400/40 text-amber-200 cursor-pointer"
                          >
                            <Shield className="w-3.5 h-3.5" />
                          </button>
                        )}
                        <button
                          type="button"
                          title="Remove from group"
                          onClick={() => void removeGroupMember(conversation, uid)}
                          className="p-1.5 rounded-lg bg-rose-500/15 border border-rose-400/40 text-rose-200 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    )}
                  </div>
                );
              })
            )}
          </div>

          <div className="flex items-center justify-between gap-2 pt-1">
            {mode === 'manage' && conversation && (
              <button
                type="button"
                onClick={async () => {
                  await removeGroupMember(conversation, myUid);
                  onClose();
                }}
                className="px-3 py-2 rounded-xl border border-rose-500/40 bg-rose-500/12 text-rose-200 text-xs font-mono-hud font-bold flex items-center gap-1.5 cursor-pointer"
              >
                <LogOut className="w-3.5 h-3.5" />
                <span>Leave Group</span>
              </button>
            )}

            {isAdmin && (
              <button
                type="submit"
                data-testid="group-save-submit-btn"
                disabled={busy}
                className="ml-auto px-4 min-h-[42px] rounded-xl bg-gradient-to-r from-[#2F8BFF] to-[#7C3AED] text-white font-mono-hud text-xs font-bold flex items-center gap-2 cursor-pointer disabled:opacity-50"
              >
                <Search className="hidden" />
                <span>
                  {busy
                    ? 'Saving...'
                    : mode === 'create'
                      ? 'Create Group'
                      : 'Save Group Changes'}
                </span>
              </button>
            )}
          </div>
        </form>
      </div>
    </div>
  );
};
