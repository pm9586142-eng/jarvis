import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  Edit3,
  KeyRound,
  LogOut,
  Mail,
  ShieldCheck,
  Trash2,
  Upload,
  User,
  UserCheck,
} from 'lucide-react';
import { AmAiUserProfile } from '../types/jarvis';
import {
  deleteUserAccount,
  formatJoinedDate,
  linkEmailPassword,
  resizeAvatarImageFile,
  updateUserProfile,
} from '../services/authClient';

interface ProfileViewProps {
  user: AmAiUserProfile | null;
  onUserUpdated: (user: AmAiUserProfile) => void;
  onOpenAuthModal: (mode?: 'welcome' | 'login' | 'signup') => void;
  onLogout: () => Promise<void> | void;
  onBackToDashboard: () => void;
}

export const ProfileView: React.FC<ProfileViewProps> = ({
  user,
  onUserUpdated,
  onOpenAuthModal,
  onLogout,
  onBackToDashboard,
}) => {
  const [editingName, setEditingName] = useState(false);
  const [nameDraft, setNameDraft] = useState(user?.displayName || user?.fullName || '');
  const [editingDetails, setEditingDetails] = useState(false);
  const [avatarDraft, setAvatarDraft] = useState(user?.avatarUrl || '');
  const [ageDraft, setAgeDraft] = useState(user?.age != null ? String(user.age) : '');
  const [phoneDraft, setPhoneDraft] = useState(user?.phoneNumber || '');
  const [dobDraft, setDobDraft] = useState(user?.dateOfBirth || '');
  const [genderDraft, setGenderDraft] = useState(user?.gender || '');

  const [showAddPassword, setShowAddPassword] = useState(false);
  const [linkPw, setLinkPw] = useState('');
  const [linkConfirmPw, setLinkConfirmPw] = useState('');

  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [deletePassword, setDeletePassword] = useState('');

  const [busy, setBusy] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    setNameDraft(user?.displayName || user?.fullName || '');
    setAvatarDraft(user?.avatarUrl || '');
    setAgeDraft(user?.age != null ? String(user.age) : '');
    setPhoneDraft(user?.phoneNumber || '');
    setDobDraft(user?.dateOfBirth || '');
    setGenderDraft(user?.gender || '');
  }, [user]);

  const handleSaveProfileName = async (e: React.FormEvent) => {
    e.preventDefault();
    const clean = nameDraft.trim();
    if (clean.length < 2) {
      setErrorMessage('Display name must be at least 2 characters.');
      return;
    }
    setBusy(true);
    setErrorMessage(null);
    setStatusMessage(null);
    try {
      const res = await updateUserProfile({ fullName: clean, displayName: clean });
      if (!res.ok || !res.user) {
        setErrorMessage(res.error || 'Could not update profile name.');
        return;
      }
      onUserUpdated(res.user);
      setEditingName(false);
      setStatusMessage('Profile name updated.');
    } catch (err) {
      setErrorMessage(err instanceof Error ? err.message : 'Update failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleSaveFullProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setErrorMessage(null);
    setStatusMessage(null);
    try {
      const parsedAge = ageDraft.trim() ? Number(ageDraft.trim()) : null;
      const res = await updateUserProfile({
        fullName: nameDraft.trim(),
        displayName: nameDraft.trim(),
        age: parsedAge,
        avatarUrl: avatarDraft.trim(),
        phoneNumber: phoneDraft.trim(),
        dateOfBirth: dobDraft.trim(),
        gender: genderDraft.trim(),
      });
      if (!res.ok || !res.user) {
        setErrorMessage(res.error || 'Could not save profile changes.');
        return;
      }
      onUserUpdated(res.user);
      setEditingDetails(false);
      setStatusMessage('User Info updated and saved.');
    } catch (err) {
      setErrorMessage(err instanceof Error ? err.message : 'Profile update failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleAvatarUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const resized = await resizeAvatarImageFile(file);
      setAvatarDraft(resized);
      setErrorMessage(null);
    } catch (err) {
      setErrorMessage(err instanceof Error ? err.message : 'Image upload failed.');
    }
  };

  const handleLinkPasswordSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (linkPw !== linkConfirmPw) {
      setErrorMessage('Passwords do not match.');
      return;
    }
    setBusy(true);
    setErrorMessage(null);
    try {
      const res = await linkEmailPassword({ password: linkPw, confirmPassword: linkConfirmPw });
      if (!res.ok || !res.user) {
        setErrorMessage(res.error || 'Could not enable email password login.');
        return;
      }
      onUserUpdated(res.user);
      setShowAddPassword(false);
      setLinkPw('');
      setLinkConfirmPw('');
      setStatusMessage('Email password login added to your AM AI account.');
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteAccountConfirm = async () => {
    setBusy(true);
    setErrorMessage(null);
    try {
      const res = await deleteUserAccount(deletePassword);
      if (!res.ok) {
        setErrorMessage(res.error || 'Failed to delete account.');
        return;
      }
      setShowDeleteConfirm(false);
      await onLogout();
    } finally {
      setBusy(false);
    }
  };

  return (
    <div data-testid="profile-view" className="max-w-3xl mx-auto space-y-5 pb-16">
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onBackToDashboard}
            className="min-h-[42px] px-3 rounded-xl bg-[#071326] border border-cyan-500/30 hover:border-[#00E5FF] text-cyan-200 flex items-center gap-1.5 text-xs font-medium cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Dashboard</span>
          </button>
          <div>
            <h1 className="font-display text-lg sm:text-xl font-bold text-white tracking-wider">
              USER INFO • PROFILE
            </h1>
            <p className="font-mono-hud text-[11px] text-cyan-300/80">
              AM AI Account & Personal Identity
            </p>
          </div>
        </div>
      </div>

      {statusMessage && (
        <div
          role="status"
          className="rounded-xl bg-emerald-500/12 border border-emerald-400/45 px-4 py-3 text-xs text-emerald-200 flex items-center gap-2"
        >
          <CheckCircle2 className="w-4 h-4 text-emerald-300 shrink-0" />
          <span>{statusMessage}</span>
        </div>
      )}

      {errorMessage && (
        <div
          role="alert"
          className="rounded-xl bg-rose-500/12 border border-rose-400/45 px-4 py-3 text-xs text-rose-200"
        >
          {errorMessage}
        </div>
      )}

      {!user ? (
        <div className="rounded-2xl bg-[#071022]/90 border border-cyan-400/35 p-6 text-center space-y-4">
          <div className="w-16 h-16 mx-auto rounded-full bg-[#00E5FF]/12 border border-[#00E5FF]/45 flex items-center justify-center">
            <User className="w-8 h-8 text-[#00E5FF]" />
          </div>
          <div className="space-y-1.5">
            <h2 className="font-display text-lg font-bold text-white">Sign in to AM AI</h2>
            <p className="text-sm text-slate-300 max-w-md mx-auto">
              Connect your Google account or sign up with Email to personalize AM AI greetings, view
              your profile details, and sync your account securely.
            </p>
          </div>
          <div className="flex flex-wrap items-center justify-center gap-3 pt-2">
            <button
              type="button"
              data-testid="profile-signin-btn"
              onClick={() => onOpenAuthModal('welcome')}
              className="min-h-[46px] px-5 rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-bold text-sm cursor-pointer"
            >
              Sign In / Create Account
            </button>
          </div>
        </div>
      ) : (
        <div className="space-y-5">
          {/* Primary Profile Identity Card */}
          <div className="rounded-2xl bg-[#071022]/90 border border-cyan-400/35 p-6 space-y-5 shadow-[0_0_32px_rgba(0,229,255,0.08)]">
            <div className="flex flex-col sm:flex-row sm:items-center gap-4 justify-between">
              <div className="flex items-center gap-4 min-w-0">
                {user.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={`${user.displayName} avatar`}
                    className="w-16 h-16 rounded-full object-cover border-2 border-[#00E5FF]/60 shrink-0"
                  />
                ) : (
                  <div className="w-16 h-16 rounded-full bg-gradient-to-br from-[#00E5FF]/25 to-[#2F8BFF]/25 border border-[#00E5FF]/55 flex items-center justify-center shrink-0">
                    <span className="font-display text-xl font-bold text-[#7DEEFF]">
                      {(user.displayName || 'AM').slice(0, 2).toUpperCase()}
                    </span>
                  </div>
                )}

                <div className="min-w-0 space-y-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h2
                      data-testid="profile-display-name"
                      className="font-display text-xl font-bold text-white truncate"
                    >
                      {user.displayName}
                    </h2>
                    <span className="px-2 py-0.5 rounded-full bg-emerald-500/15 border border-emerald-400/40 font-mono-hud text-[10px] text-emerald-300">
                      {user.emailVerified ? 'VERIFIED' : 'PENDING'}
                    </span>
                  </div>
                  <p
                    data-testid="profile-email"
                    className="font-mono-hud text-xs text-cyan-200 flex items-center gap-1.5 truncate"
                  >
                    <Mail className="w-3.5 h-3.5 text-[#00E5FF] shrink-0" />
                    <span className="truncate">{user.email}</span>
                  </p>
                  <p
                    data-testid="profile-joined-date"
                    className="font-mono-hud text-[11px] text-slate-400 flex items-center gap-1.5"
                  >
                    <Calendar className="w-3.5 h-3.5 text-cyan-300/70 shrink-0" />
                    <span>Joined {formatJoinedDate(user.joinedAt || user.createdAt)}</span>
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  data-testid="profile-rename-toggle"
                  onClick={() => {
                    setEditingName((v) => !v);
                    setErrorMessage(null);
                  }}
                  className="min-h-[42px] px-3.5 rounded-xl bg-[#040B17] border border-cyan-500/40 hover:border-[#00E5FF] text-xs font-medium text-cyan-200 flex items-center gap-1.5 cursor-pointer"
                >
                  <Edit3 className="w-3.5 h-3.5" />
                  <span>Update Profile Name</span>
                </button>
                <button
                  type="button"
                  data-testid="profile-edit-toggle"
                  onClick={() => setEditingDetails((v) => !v)}
                  className="min-h-[42px] px-3.5 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs flex items-center gap-1.5 cursor-pointer"
                >
                  <UserCheck className="w-3.5 h-3.5" />
                  <span>Edit Profile</span>
                </button>
              </div>
            </div>

            {/* Quick Inline Profile Name Updater */}
            {editingName && (
              <form
                onSubmit={handleSaveProfileName}
                className="rounded-xl bg-[#040B17] border border-cyan-400/40 p-4 flex flex-col sm:flex-row gap-2.5 items-stretch sm:items-end"
              >
                <div className="flex-1">
                  <label
                    htmlFor="profile-name-input"
                    className="block font-mono-hud text-[11px] text-cyan-200 mb-1"
                  >
                    Display Name
                  </label>
                  <input
                    id="profile-name-input"
                    type="text"
                    required
                    data-testid="profile-name-input"
                    value={nameDraft}
                    onChange={(e) => setNameDraft(e.target.value)}
                    placeholder="Enter new profile name"
                    className="w-full rounded-xl bg-[#071326] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 text-sm text-white focus:outline-none"
                  />
                </div>
                <div className="flex gap-2">
                  <button
                    type="submit"
                    data-testid="profile-name-save-btn"
                    disabled={busy}
                    className="min-h-[40px] px-4 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs flex items-center gap-1.5 cursor-pointer disabled:opacity-60"
                  >
                    <Check className="w-3.5 h-3.5" />
                    <span>{busy ? 'Saving...' : 'Save Name'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setNameDraft(user.displayName);
                      setEditingName(false);
                    }}
                    className="min-h-[40px] px-3 rounded-xl border border-slate-700 text-xs text-slate-300 cursor-pointer"
                  >
                    Cancel
                  </button>
                </div>
              </form>
            )}

            {/* Structured User Info Grid */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 font-mono-hud text-xs">
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between">
                <span className="text-slate-400">Display Name</span>
                <span className="text-white font-semibold">{user.displayName}</span>
              </div>
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between gap-2">
                <span className="text-slate-400">Email</span>
                <span className="text-cyan-200 font-semibold truncate">{user.email}</span>
              </div>
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between">
                <span className="text-slate-400">Joined Date</span>
                <span className="text-cyan-200 font-semibold">
                  {formatJoinedDate(user.joinedAt || user.createdAt)}
                </span>
              </div>
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between">
                <span className="text-slate-400">Sign-In Methods</span>
                <span className="text-emerald-300 font-semibold uppercase">
                  {user.authProviders.join(' + ')}
                </span>
              </div>
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between">
                <span className="text-slate-400">Age</span>
                <span className="text-slate-200">{user.age ?? 'Not set'}</span>
              </div>
              <div className="rounded-xl bg-[#040B17] border border-slate-800 px-3.5 py-2.5 flex items-center justify-between">
                <span className="text-slate-400">Phone Number</span>
                <span className="text-slate-200">{user.phoneNumber || 'Not set'}</span>
              </div>
            </div>
          </div>

          {/* Full Edit Profile Form */}
          {editingDetails && (
            <form
              onSubmit={handleSaveFullProfile}
              className="rounded-2xl bg-[#071022]/90 border border-cyan-400/35 p-6 space-y-4"
            >
              <h3 className="font-display text-sm font-bold text-white tracking-wider">
                EDIT PROFILE
              </h3>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                    Full Name
                  </label>
                  <input
                    type="text"
                    required
                    value={nameDraft}
                    onChange={(e) => setNameDraft(e.target.value)}
                    className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none focus:border-[#00E5FF]"
                  />
                </div>
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                    Email {user.primaryProvider === 'google' ? '(Read-Only Google Account)' : ''}
                  </label>
                  <input
                    type="email"
                    readOnly
                    value={user.email}
                    className="w-full rounded-xl bg-[#040B17]/60 border border-slate-800 px-3.5 py-2 text-sm text-slate-400 cursor-not-allowed"
                  />
                </div>
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">Age</label>
                  <input
                    type="number"
                    min={13}
                    max={120}
                    value={ageDraft}
                    onChange={(e) => setAgeDraft(e.target.value)}
                    placeholder="Age"
                    className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none focus:border-[#00E5FF]"
                  />
                </div>
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                    Phone Number
                  </label>
                  <input
                    type="tel"
                    value={phoneDraft}
                    onChange={(e) => setPhoneDraft(e.target.value)}
                    placeholder="+1 555 010 2020"
                    className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none focus:border-[#00E5FF]"
                  />
                </div>
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                    Date of Birth
                  </label>
                  <input
                    type="date"
                    value={dobDraft}
                    onChange={(e) => setDobDraft(e.target.value)}
                    className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none focus:border-[#00E5FF]"
                  />
                </div>
                <div>
                  <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                    Gender
                  </label>
                  <select
                    value={genderDraft}
                    onChange={(e) => setGenderDraft(e.target.value)}
                    className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none focus:border-[#00E5FF]"
                  >
                    <option value="">Not specified</option>
                    <option value="Male">Male</option>
                    <option value="Female">Female</option>
                    <option value="Non-binary">Non-binary</option>
                    <option value="Prefer not to say">Prefer not to say</option>
                  </select>
                </div>
              </div>

              <div className="space-y-1.5">
                <label className="block font-mono-hud text-[11px] text-slate-300">
                  Profile Picture
                </label>
                <div className="flex flex-wrap items-center gap-2.5">
                  <label className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#040B17] border border-cyan-500/35 text-xs text-cyan-200 cursor-pointer">
                    <Upload className="w-3.5 h-3.5" />
                    <span>Choose Photo</span>
                    <input
                      type="file"
                      accept="image/*"
                      onChange={handleAvatarUpload}
                      className="hidden"
                    />
                  </label>
                  <input
                    type="url"
                    value={avatarDraft.startsWith('data:') ? '' : avatarDraft}
                    onChange={(e) => setAvatarDraft(e.target.value)}
                    placeholder="Or paste HTTPS avatar URL"
                    className="flex-1 min-w-[200px] rounded-xl bg-[#040B17] border border-slate-700 px-3 py-2 text-xs text-white focus:outline-none focus:border-[#00E5FF]"
                  />
                </div>
              </div>

              <div className="flex justify-end gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => setEditingDetails(false)}
                  className="min-h-[42px] px-4 rounded-xl border border-slate-700 text-xs text-slate-300 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={busy}
                  className="min-h-[42px] px-5 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs cursor-pointer disabled:opacity-60"
                >
                  {busy ? 'Saving...' : 'Save Profile Changes'}
                </button>
              </div>
            </form>
          )}

          {/* Account Security, Linking, Logout & Delete */}
          <div className="rounded-2xl bg-[#071022]/90 border border-slate-800 p-5 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2 text-xs text-slate-300">
                <ShieldCheck className="w-4 h-4 text-emerald-300" />
                <span>Account ID:</span>
                <code className="text-cyan-300 font-mono-hud">{user.id}</code>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                {!user.hasPassword && (
                  <button
                    type="button"
                    onClick={() => setShowAddPassword((v) => !v)}
                    className="min-h-[40px] px-3.5 rounded-xl bg-[#040B17] border border-cyan-500/35 text-xs text-cyan-200 flex items-center gap-1.5 cursor-pointer"
                  >
                    <KeyRound className="w-3.5 h-3.5" />
                    <span>Add Email Password</span>
                  </button>
                )}

                <button
                  type="button"
                  data-testid="profile-logout-btn"
                  onClick={() => void onLogout()}
                  className="min-h-[40px] px-3.5 rounded-xl bg-[#040B17] border border-amber-400/40 hover:border-amber-300 text-xs text-amber-200 flex items-center gap-1.5 cursor-pointer"
                >
                  <LogOut className="w-3.5 h-3.5" />
                  <span>Log Out</span>
                </button>

                <button
                  type="button"
                  data-testid="profile-delete-btn"
                  onClick={() => setShowDeleteConfirm((v) => !v)}
                  className="min-h-[40px] px-3.5 rounded-xl bg-rose-500/12 border border-rose-500/40 hover:border-rose-400 text-xs text-rose-200 flex items-center gap-1.5 cursor-pointer"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  <span>Delete Account</span>
                </button>
              </div>
            </div>

            {showAddPassword && (
              <form
                onSubmit={handleLinkPasswordSubmit}
                className="rounded-xl bg-[#040B17] border border-slate-700 p-3.5 space-y-2.5"
              >
                <p className="text-xs text-slate-300">
                  Add a password so you can also sign in via Email + Password.
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  <input
                    type="password"
                    required
                    value={linkPw}
                    onChange={(e) => setLinkPw(e.target.value)}
                    placeholder="New password"
                    className="rounded-xl bg-[#071326] border border-slate-700 px-3 py-2 text-xs text-white focus:outline-none"
                  />
                  <input
                    type="password"
                    required
                    value={linkConfirmPw}
                    onChange={(e) => setLinkConfirmPw(e.target.value)}
                    placeholder="Confirm password"
                    className="rounded-xl bg-[#071326] border border-slate-700 px-3 py-2 text-xs text-white focus:outline-none"
                  />
                </div>
                <button
                  type="submit"
                  disabled={busy}
                  className="min-h-[38px] px-4 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs cursor-pointer"
                >
                  Save Password Login
                </button>
              </form>
            )}

            {showDeleteConfirm && (
              <div className="rounded-xl bg-rose-950/35 border border-rose-500/45 p-4 space-y-3">
                <p className="text-xs text-rose-100">
                  Permanently delete your AM AI profile and revoke active sessions? This cannot be
                  undone.
                </p>
                {user.primaryProvider === 'email' && user.hasPassword && (
                  <input
                    type="password"
                    value={deletePassword}
                    onChange={(e) => setDeletePassword(e.target.value)}
                    placeholder="Enter current password to confirm"
                    className="w-full rounded-xl bg-[#040B17] border border-rose-500/40 px-3 py-2 text-xs text-white focus:outline-none"
                  />
                )}
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setShowDeleteConfirm(false)}
                    className="px-3 py-1.5 rounded-lg border border-slate-700 text-xs text-slate-300 cursor-pointer"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void handleDeleteAccountConfirm()}
                    className="px-4 py-1.5 rounded-lg bg-rose-500 text-white font-bold text-xs cursor-pointer disabled:opacity-60"
                  >
                    Confirm Delete
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
