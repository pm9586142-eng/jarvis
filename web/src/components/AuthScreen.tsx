import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Mail,
  ShieldCheck,
  Sparkles,
  Upload,
  UserCheck,
  UserPlus,
  X,
} from 'lucide-react';
import { AmAiUserProfile, AuthPublicConfig } from '../types/jarvis';
import {
  fetchAuthConfig,
  forgotPassword,
  loadGoogleIdentityScript,
  loginWithEmail,
  registerWithEmail,
  resendVerification,
  resetPassword,
  resizeAvatarImageFile,
  signInWithGoogleIdToken,
  verifyEmailCode,
} from '../services/authClient';
import { AMReactor } from './AMReactor';

type AuthMode = 'welcome' | 'login' | 'signup' | 'verify_email' | 'forgot_password';

interface AuthScreenProps {
  initialMode?: 'welcome' | 'login' | 'signup';
  allowDismiss?: boolean;
  onClose?: () => void;
  onAuthenticated: (result: {
    user: AmAiUserProfile;
    isNewUser: boolean;
    googleIdToken?: string;
  }) => void;
}

export const AuthScreen: React.FC<AuthScreenProps> = ({
  initialMode = 'welcome',
  allowDismiss = true,
  onClose,
  onAuthenticated,
}) => {
  const [mode, setMode] = useState<AuthMode>(initialMode);
  const [authConfig, setAuthConfig] = useState<AuthPublicConfig | null>(null);
  const [busy, setBusy] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);

  // Email Login state
  const [loginEmail, setLoginEmail] = useState('');
  const [loginPassword, setLoginPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(true);
  const [showLoginPw, setShowLoginPw] = useState(false);

  // Email Sign-Up state
  const [fullName, setFullName] = useState('');
  const [signupEmail, setSignupEmail] = useState('');
  const [age, setAge] = useState('');
  const [signupPassword, setSignupPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showSignupPw, setShowSignupPw] = useState(false);
  const [showOptionalFields, setShowOptionalFields] = useState(false);
  const [avatarUrl, setAvatarUrl] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [gender, setGender] = useState('');

  // Verification / Reset state
  const [verifyEmail, setVerifyEmail] = useState('');
  const [verifyCode, setVerifyCode] = useState('');
  const [previewCodeHint, setPreviewCodeHint] = useState<string | null>(null);

  const [resetEmail, setResetEmail] = useState('');
  const [resetCode, setResetCode] = useState('');
  const [resetNewPw, setResetNewPw] = useState('');
  const [resetConfirmPw, setResetConfirmPw] = useState('');
  const [resetStage, setResetStage] = useState<'request' | 'confirm'>('request');

  const gsiButtonRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    let active = true;
    void fetchAuthConfig().then((cfg) => {
      if (active) setAuthConfig(cfg);
    });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (mode !== 'welcome' || !authConfig?.googleConfigured || !authConfig.googleClientId) {
      return;
    }
    let cancelled = false;
    void loadGoogleIdentityScript().then((loaded) => {
      if (cancelled || !loaded || !window.google?.accounts?.id || !gsiButtonRef.current) return;
      gsiButtonRef.current.innerHTML = '';
      window.google.accounts.id.initialize({
        client_id: authConfig.googleClientId,
        callback: async (response) => {
          if (!response?.credential) return;
          setBusy(true);
          setErrorMsg(null);
          try {
            const authRes = await signInWithGoogleIdToken(response.credential, rememberMe);
            if (authRes.ok && authRes.user) {
              onAuthenticated({
                user: authRes.user,
                isNewUser: Boolean(authRes.isNewUser),
                googleIdToken: response.credential,
              });
            } else {
              setErrorMsg(authRes.error || 'Google Sign-In verification failed.');
            }
          } catch (err) {
            setErrorMsg(err instanceof Error ? err.message : 'Google Sign-In failed.');
          } finally {
            setBusy(false);
          }
        },
      });
      window.google.accounts.id.renderButton(gsiButtonRef.current, {
        theme: 'filled_black',
        size: 'large',
        width: 320,
        text: 'continue_with',
        shape: 'pill',
      });
    });
    return () => {
      cancelled = true;
    };
  }, [mode, authConfig, rememberMe, onAuthenticated]);

  const handleFallbackGoogleClick = async () => {
    setErrorMsg(null);
    setInfoMsg(null);
    if (!authConfig?.googleConfigured || !authConfig.googleClientId) {
      setErrorMsg(
        'Google Sign-In on Web requires GOOGLE_OAUTH_CLIENT_ID / VITE_GOOGLE_CLIENT_ID configured on the server. Use Continue with Email below or sign in on Android.'
      );
      return;
    }
    const loaded = await loadGoogleIdentityScript();
    if (!loaded || !window.google?.accounts?.id) {
      setErrorMsg('Google Identity script could not be loaded right now.');
      return;
    }
    window.google.accounts.id.prompt((notification) => {
      if (notification.isNotDisplayed() || notification.isSkippedMoment()) {
        setInfoMsg('Use the Google Sign-In button rendered above or enable third-party sign-in prompts.');
      }
    });
  };

  const handleAvatarFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const dataUrl = await resizeAvatarImageFile(file);
      setAvatarUrl(dataUrl);
      setErrorMsg(null);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Failed to process profile picture.');
    }
  };

  const handleSignupSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);

    if (fullName.trim().length < 2) {
      setErrorMsg('Full Name must be at least 2 characters.');
      return;
    }
    const parsedAge = Number(age);
    if (!Number.isInteger(parsedAge) || parsedAge < 13 || parsedAge > 120) {
      setErrorMsg('Age must be a whole number between 13 and 120.');
      return;
    }
    if (signupPassword !== confirmPassword) {
      setErrorMsg('Password and Confirm Password do not match.');
      return;
    }

    setBusy(true);
    try {
      const res = await registerWithEmail({
        fullName: fullName.trim(),
        email: signupEmail.trim(),
        age: parsedAge,
        password: signupPassword,
        confirmPassword,
        avatarUrl: avatarUrl.trim() || undefined,
        phoneNumber: phoneNumber.trim() || undefined,
        dateOfBirth: dateOfBirth.trim() || undefined,
        gender: gender.trim() || undefined,
      });

      if (!res.ok) {
        setErrorMsg(res.error || 'Registration failed.');
        return;
      }

      setVerifyEmail(res.email || signupEmail.trim().toLowerCase());
      setPreviewCodeHint(res.previewCode || null);
      setVerifyCode(res.previewCode || '');
      setInfoMsg(res.message || 'Enter your 6-digit verification code to continue.');
      setMode('verify_email');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Registration request failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyEmailSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setBusy(true);
    try {
      const res = await verifyEmailCode({
        email: verifyEmail.trim(),
        code: verifyCode.trim(),
        rememberMe,
      });
      if (!res.ok || !res.user) {
        setErrorMsg(res.error || 'Verification failed.');
        return;
      }
      onAuthenticated({ user: res.user, isNewUser: Boolean(res.isNewUser ?? true) });
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Email verification error.');
    } finally {
      setBusy(false);
    }
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);
    setBusy(true);
    try {
      const res = await loginWithEmail({
        email: loginEmail.trim(),
        password: loginPassword,
        rememberMe,
      });
      if (!res.ok) {
        if (res.code === 'EMAIL_NOT_VERIFIED') {
          setVerifyEmail(res.email || loginEmail.trim());
          setInfoMsg(res.error || 'Please verify your email first.');
          setMode('verify_email');
          return;
        }
        setErrorMsg(res.error || 'Sign-in failed.');
        return;
      }
      if (res.user) {
        onAuthenticated({ user: res.user, isNewUser: false });
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Sign-in request failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleForgotSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);
    setBusy(true);
    try {
      if (resetStage === 'request') {
        const res = await forgotPassword(resetEmail.trim());
        if (!res.ok) {
          setErrorMsg(res.error || 'Could not initiate password reset.');
          return;
        }
        setPreviewCodeHint(res.previewCode || null);
        if (res.previewCode) setResetCode(res.previewCode);
        setInfoMsg(res.message || 'Enter the 6-digit code to reset your password.');
        setResetStage('confirm');
      } else {
        if (resetNewPw !== resetConfirmPw) {
          setErrorMsg('New password and confirmation do not match.');
          return;
        }
        const res = await resetPassword({
          email: resetEmail.trim(),
          code: resetCode.trim(),
          newPassword: resetNewPw,
          confirmPassword: resetConfirmPw,
        });
        if (!res.ok) {
          setErrorMsg(res.error || 'Password reset failed.');
          return;
        }
        setInfoMsg(res.message || 'Password updated! Sign in with your new password.');
        setLoginEmail(resetEmail.trim());
        setResetStage('request');
        setMode('login');
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Password reset failed.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      data-testid="am-auth-screen"
      className="fixed inset-0 z-50 bg-[#02050B]/95 backdrop-blur-md flex items-center justify-center p-4 overflow-y-auto"
    >
      <div className="relative w-full max-w-md rounded-2xl bg-[#071022] border border-cyan-400/40 shadow-[0_0_50px_rgba(0,229,255,0.16)] p-6 space-y-5 my-auto">
        {allowDismiss && onClose && (
          <button
            type="button"
            onClick={onClose}
            aria-label="Close sign in"
            className="absolute top-4 right-4 p-2 rounded-lg text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        )}

        {/* AM AI Branding Header */}
        <div className="flex flex-col items-center text-center space-y-2 pt-1">
          <AMReactor size="sm" reducedMotion={false} interactive={false} />
          <p className="font-mono-hud text-[10px] tracking-[0.26em] text-cyan-300 uppercase">
            AM AI • PERSONAL INTELLIGENCE
          </p>
          <h2 className="font-display text-xl font-bold text-white tracking-wide">
            {mode === 'welcome' && 'Welcome to AM AI'}
            {mode === 'login' && 'Sign In to AM AI'}
            {mode === 'signup' && 'Create AM AI Account'}
            {mode === 'verify_email' && 'Verify Your Email'}
            {mode === 'forgot_password' && 'Reset Your Password'}
          </h2>
        </div>

        {errorMsg && (
          <div
            role="alert"
            className="rounded-xl bg-rose-500/12 border border-rose-400/45 px-3.5 py-2.5 text-xs text-rose-200"
          >
            {errorMsg}
          </div>
        )}

        {infoMsg && (
          <div
            role="status"
            className="rounded-xl bg-emerald-500/12 border border-emerald-400/45 px-3.5 py-2.5 text-xs text-emerald-200 flex items-start gap-2"
          >
            <CheckCircle2 className="w-4 h-4 text-emerald-300 shrink-0 mt-0.5" />
            <span>{infoMsg}</span>
          </div>
        )}

        {/* Primary Welcome Screen Layout */}
        {mode === 'welcome' && (
          <div className="space-y-4">
            <div className="space-y-2.5">
              {authConfig?.googleConfigured ? (
                <div className="flex justify-center">
                  <div ref={gsiButtonRef} data-testid="google-gsi-btn" />
                </div>
              ) : null}

              <button
                type="button"
                data-testid="auth-continue-google-btn"
                onClick={() => void handleFallbackGoogleClick()}
                disabled={busy}
                className="w-full min-h-[46px] rounded-xl bg-white hover:bg-slate-100 text-slate-900 font-semibold text-sm flex items-center justify-center gap-2.5 shadow-md transition-colors cursor-pointer disabled:opacity-60"
              >
                <ShieldCheck className="w-4 h-4 text-[#0284C7]" />
                <span>Continue with Google</span>
              </button>

              <div className="flex items-center gap-3 py-1">
                <div className="h-px flex-1 bg-slate-800" />
                <span className="font-mono-hud text-[10px] tracking-widest text-slate-400">OR</span>
                <div className="h-px flex-1 bg-slate-800" />
              </div>

              <button
                type="button"
                data-testid="auth-continue-email-btn"
                onClick={() => {
                  setErrorMsg(null);
                  setInfoMsg(null);
                  setMode('login');
                }}
                className="w-full min-h-[46px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-bold text-sm flex items-center justify-center gap-2 shadow-[0_0_24px_rgba(0,229,255,0.22)] cursor-pointer"
              >
                <Mail className="w-4 h-4" />
                <span>Continue with Email</span>
              </button>
            </div>

            <div className="pt-2 border-t border-slate-800/80 flex flex-col items-center gap-2 text-xs">
              <button
                type="button"
                data-testid="auth-existing-signin-link"
                onClick={() => setMode('login')}
                className="text-cyan-300 hover:text-cyan-200 font-medium cursor-pointer"
              >
                Existing Account? <span className="underline">Sign In.</span>
              </button>
              <button
                type="button"
                data-testid="auth-new-signup-link"
                onClick={() => setMode('signup')}
                className="text-slate-300 hover:text-white font-medium cursor-pointer"
              >
                New User? <span className="text-[#00E5FF] underline">Create Account.</span>
              </button>
            </div>
          </div>
        )}

        {/* Email Sign-In View */}
        {mode === 'login' && (
          <form onSubmit={handleLoginSubmit} className="space-y-3.5">
            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Email Address
              </label>
              <input
                type="email"
                required
                data-testid="auth-login-email"
                value={loginEmail}
                onChange={(e) => setLoginEmail(e.target.value)}
                placeholder="you@example.com"
                className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2.5 text-sm text-white focus:outline-none"
              />
            </div>

            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Password
              </label>
              <div className="relative">
                <input
                  type={showLoginPw ? 'text' : 'password'}
                  required
                  data-testid="auth-login-password"
                  value={loginPassword}
                  onChange={(e) => setLoginPassword(e.target.value)}
                  placeholder="Enter password"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2.5 pr-10 text-sm text-white focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowLoginPw((v) => !v)}
                  aria-label="Toggle password visibility"
                  className="absolute right-2.5 top-2.5 p-1 text-slate-400 hover:text-white cursor-pointer"
                >
                  {showLoginPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            <div className="flex items-center justify-between text-xs">
              <label className="flex items-center gap-2 text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={rememberMe}
                  onChange={(e) => setRememberMe(e.target.checked)}
                  className="rounded border-slate-600 bg-[#040B17] text-[#00E5FF]"
                />
                <span>Remember Me</span>
              </label>

              <button
                type="button"
                onClick={() => {
                  setResetEmail(loginEmail);
                  setResetStage('request');
                  setErrorMsg(null);
                  setInfoMsg(null);
                  setMode('forgot_password');
                }}
                className="text-cyan-300 hover:text-cyan-200 underline cursor-pointer"
              >
                Forgot Password?
              </button>
            </div>

            <button
              type="submit"
              data-testid="auth-login-submit"
              disabled={busy}
              className="w-full min-h-[46px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-bold text-sm flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
            >
              <UserCheck className="w-4 h-4" />
              <span>{busy ? 'Signing In...' : 'Sign In'}</span>
            </button>

            <div className="flex items-center justify-between pt-2 text-xs">
              <button
                type="button"
                onClick={() => setMode('welcome')}
                className="text-slate-400 hover:text-white flex items-center gap-1 cursor-pointer"
              >
                <ArrowLeft className="w-3.5 h-3.5" />
                <span>All Options</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setErrorMsg(null);
                  setMode('signup');
                }}
                className="text-cyan-300 hover:text-cyan-200 underline cursor-pointer"
              >
                New User? Create Account
              </button>
            </div>
          </form>
        )}

        {/* Email Sign-Up View */}
        {mode === 'signup' && (
          <form onSubmit={handleSignupSubmit} className="space-y-3">
            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Full Name *
              </label>
              <input
                type="text"
                required
                data-testid="auth-signup-fullname"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Alex Mercer"
                className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 text-sm text-white focus:outline-none"
              />
            </div>

            <div className="grid grid-cols-3 gap-2.5">
              <div className="col-span-2">
                <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                  Email Address *
                </label>
                <input
                  type="email"
                  required
                  data-testid="auth-signup-email"
                  value={signupEmail}
                  onChange={(e) => setSignupEmail(e.target.value)}
                  placeholder="you@example.com"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 text-sm text-white focus:outline-none"
                />
              </div>
              <div>
                <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                  Age *
                </label>
                <input
                  type="number"
                  required
                  min={13}
                  max={120}
                  data-testid="auth-signup-age"
                  value={age}
                  onChange={(e) => setAge(e.target.value)}
                  placeholder="24"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3 py-2 text-sm text-white focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Password * (min 8 chars, upper/lower/number)
              </label>
              <div className="relative">
                <input
                  type={showSignupPw ? 'text' : 'password'}
                  required
                  data-testid="auth-signup-password"
                  value={signupPassword}
                  onChange={(e) => setSignupPassword(e.target.value)}
                  placeholder="Strong password"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 pr-10 text-sm text-white focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowSignupPw((v) => !v)}
                  aria-label="Toggle password visibility"
                  className="absolute right-2.5 top-2 p-1 text-slate-400 hover:text-white cursor-pointer"
                >
                  {showSignupPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Confirm Password *
              </label>
              <input
                type={showSignupPw ? 'text' : 'password'}
                required
                data-testid="auth-signup-confirm-password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Re-enter password"
                className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 text-sm text-white focus:outline-none"
              />
            </div>

            <button
              type="button"
              onClick={() => setShowOptionalFields((v) => !v)}
              className="text-xs font-mono-hud text-cyan-300 hover:text-cyan-200 underline cursor-pointer"
            >
              {showOptionalFields ? 'Hide Optional Details' : '+ Add Optional Profile Details'}
            </button>

            {showOptionalFields && (
              <div className="space-y-2.5 rounded-xl bg-[#040B17]/80 border border-slate-800 p-3">
                <div className="flex items-center gap-2.5">
                  <label className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#071326] border border-cyan-500/35 text-xs text-cyan-200 cursor-pointer">
                    <Upload className="w-3.5 h-3.5" />
                    <span>Upload Photo</span>
                    <input
                      type="file"
                      accept="image/*"
                      onChange={handleAvatarFile}
                      className="hidden"
                    />
                  </label>
                  <input
                    type="url"
                    value={avatarUrl.startsWith('data:') ? '' : avatarUrl}
                    onChange={(e) => setAvatarUrl(e.target.value)}
                    placeholder="Or https:// avatar URL"
                    className="flex-1 rounded-lg bg-[#071326] border border-slate-700 px-2.5 py-1.5 text-xs text-white focus:outline-none"
                  />
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <input
                    type="tel"
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                    placeholder="Phone (optional)"
                    className="rounded-lg bg-[#071326] border border-slate-700 px-2.5 py-1.5 text-xs text-white focus:outline-none"
                  />
                  <input
                    type="date"
                    value={dateOfBirth}
                    onChange={(e) => setDateOfBirth(e.target.value)}
                    aria-label="Date of Birth"
                    className="rounded-lg bg-[#071326] border border-slate-700 px-2.5 py-1.5 text-xs text-white focus:outline-none"
                  />
                </div>
                <select
                  value={gender}
                  onChange={(e) => setGender(e.target.value)}
                  className="w-full rounded-lg bg-[#071326] border border-slate-700 px-2.5 py-1.5 text-xs text-white focus:outline-none"
                >
                  <option value="">Gender (optional)</option>
                  <option value="Male">Male</option>
                  <option value="Female">Female</option>
                  <option value="Non-binary">Non-binary</option>
                  <option value="Prefer not to say">Prefer not to say</option>
                </select>
              </div>
            )}

            <button
              type="submit"
              data-testid="auth-signup-submit"
              disabled={busy}
              className="w-full min-h-[46px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-bold text-sm flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
            >
              <UserPlus className="w-4 h-4" />
              <span>{busy ? 'Creating Account...' : 'Create AM AI Account'}</span>
            </button>

            <div className="flex items-center justify-between pt-1 text-xs">
              <button
                type="button"
                onClick={() => setMode('welcome')}
                className="text-slate-400 hover:text-white flex items-center gap-1 cursor-pointer"
              >
                <ArrowLeft className="w-3.5 h-3.5" />
                <span>Back</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setErrorMsg(null);
                  setMode('login');
                }}
                className="text-cyan-300 hover:text-cyan-200 underline cursor-pointer"
              >
                Existing Account? Sign In
              </button>
            </div>
          </form>
        )}

        {/* Email Verification Step */}
        {mode === 'verify_email' && (
          <form onSubmit={handleVerifyEmailSubmit} className="space-y-3.5">
            <p className="text-xs text-slate-300">
              Enter the 6-digit verification code for{' '}
              <span className="text-cyan-200 font-semibold">{verifyEmail}</span>.
            </p>
            {previewCodeHint && (
              <div className="rounded-xl bg-cyan-500/10 border border-cyan-400/35 px-3 py-2 font-mono-hud text-xs text-cyan-200 flex items-center justify-between">
                <span className="flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5" />
                  Verification Code:
                </span>
                <strong data-testid="auth-preview-code" className="tracking-widest text-white">
                  {previewCodeHint}
                </strong>
              </div>
            )}

            <input
              type="text"
              required
              maxLength={6}
              data-testid="auth-verify-code-input"
              value={verifyCode}
              onChange={(e) => setVerifyCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
              placeholder="6-digit verification code"
              className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2.5 text-center font-mono-hud tracking-[0.35em] text-base text-white focus:outline-none"
            />

            <button
              type="submit"
              data-testid="auth-verify-submit"
              disabled={busy}
              className="w-full min-h-[46px] rounded-xl bg-gradient-to-r from-emerald-400 to-cyan-400 text-[#02050B] font-bold text-sm cursor-pointer disabled:opacity-60"
            >
              {busy ? 'Verifying...' : 'Verify & Open AM AI'}
            </button>

            <div className="flex items-center justify-between text-xs">
              <button
                type="button"
                onClick={async () => {
                  const res = await resendVerification(verifyEmail);
                  if (res.ok) {
                    setPreviewCodeHint(res.previewCode || null);
                    setInfoMsg(res.message || 'Verification code resent.');
                  } else {
                    setErrorMsg(res.error || 'Could not resend code.');
                  }
                }}
                className="text-cyan-300 hover:text-cyan-200 underline cursor-pointer"
              >
                Resend Verification Code
              </button>
              <button
                type="button"
                onClick={() => setMode('login')}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                Back to Sign In
              </button>
            </div>
          </form>
        )}

        {/* Forgot & Reset Password Flow */}
        {mode === 'forgot_password' && (
          <form onSubmit={handleForgotSubmit} className="space-y-3.5">
            <div>
              <label className="block font-mono-hud text-[11px] text-slate-300 mb-1">
                Registered Email Address
              </label>
              <input
                type="email"
                required
                value={resetEmail}
                onChange={(e) => setResetEmail(e.target.value)}
                placeholder="you@example.com"
                className="w-full rounded-xl bg-[#040B17] border border-slate-700 focus:border-[#00E5FF] px-3.5 py-2 text-sm text-white focus:outline-none"
              />
            </div>

            {resetStage === 'confirm' && (
              <>
                {previewCodeHint && (
                  <div className="rounded-xl bg-cyan-500/10 border border-cyan-400/35 px-3 py-2 font-mono-hud text-xs text-cyan-200 flex items-center justify-between">
                    <span>Reset Code:</span>
                    <strong className="tracking-widest text-white">{previewCodeHint}</strong>
                  </div>
                )}
                <input
                  type="text"
                  required
                  value={resetCode}
                  onChange={(e) => setResetCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  placeholder="6-digit reset code"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm font-mono-hud text-white focus:outline-none"
                />
                <input
                  type="password"
                  required
                  value={resetNewPw}
                  onChange={(e) => setResetNewPw(e.target.value)}
                  placeholder="New password (8+ chars, upper/lower/digit)"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none"
                />
                <input
                  type="password"
                  required
                  value={resetConfirmPw}
                  onChange={(e) => setResetConfirmPw(e.target.value)}
                  placeholder="Confirm new password"
                  className="w-full rounded-xl bg-[#040B17] border border-slate-700 px-3.5 py-2 text-sm text-white focus:outline-none"
                />
              </>
            )}

            <button
              type="submit"
              disabled={busy}
              className="w-full min-h-[46px] rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-bold text-sm flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
            >
              {resetStage === 'request' ? (
                <>
                  <KeyRound className="w-4 h-4" />
                  <span>{busy ? 'Sending Code...' : 'Send Password Reset Code'}</span>
                </>
              ) : (
                <>
                  <Lock className="w-4 h-4" />
                  <span>{busy ? 'Resetting...' : 'Update Password'}</span>
                </>
              )}
            </button>

            <button
              type="button"
              onClick={() => setMode('login')}
              className="text-xs text-slate-400 hover:text-white flex items-center gap-1 cursor-pointer"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>Back to Sign In</span>
            </button>
          </form>
        )}
      </div>
    </div>
  );
};
