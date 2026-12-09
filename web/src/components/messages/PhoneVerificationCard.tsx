import React, { useEffect, useState } from 'react';
import { ConfirmationResult } from 'firebase/auth';
import {
  CheckCircle2,
  KeyRound,
  Phone,
  Settings2,
  ShieldCheck,
  Sparkles,
} from 'lucide-react';
import {
  confirmPhoneOtpWeb,
  saveRuntimeFirebaseWebConfig,
  sendPhoneOtpWeb,
} from '../../services/firebaseClient';
import {
  COUNTRY_DIAL_CODES,
  isValidE164PhoneNumber,
  maskPhoneNumber,
  normalizePhoneToE164,
} from '../../services/phoneUtils.js';
import { FirebaseWebConfig } from '../../types/messages';

interface PhoneVerificationCardProps {
  isFirebaseAuthenticated: boolean;
  verifiedPhoneNumber?: string;
  firebaseInitError?: string | null;
  currentConfig?: FirebaseWebConfig | null;
  onGoogleSignInFirebase: () => Promise<void>;
  onPhoneLinked: (phoneE164: string, countryCode: string) => Promise<void>;
  onFirebaseConfigSaved: () => Promise<void>;
}

export const PhoneVerificationCard: React.FC<PhoneVerificationCardProps> = ({
  isFirebaseAuthenticated,
  verifiedPhoneNumber,
  firebaseInitError,
  currentConfig,
  onGoogleSignInFirebase,
  onPhoneLinked,
  onFirebaseConfigSaved,
}) => {
  const [dialCode, setDialCode] = useState('+91');
  const [phoneInput, setPhoneInput] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [confirmation, setConfirmation] = useState<ConfirmationResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);

  // Optional fallback config editor shown only when Web Firebase API key isn't set via env
  const [showSdkSetup, setShowSdkSetup] = useState(false);
  const [apiKeyInput, setApiKeyInput] = useState(currentConfig?.apiKey || '');
  const [appIdInput, setAppIdInput] = useState(currentConfig?.appId || '');
  const [vapidKeyInput, setVapidKeyInput] = useState(currentConfig?.vapidKey || '');

  useEffect(() => {
    if (currentConfig) {
      setApiKeyInput((prev) => prev || currentConfig.apiKey || '');
      setAppIdInput((prev) => prev || currentConfig.appId || '');
      setVapidKeyInput((prev) => prev || currentConfig.vapidKey || '');
    }
  }, [currentConfig]);

  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);

    const normalized = normalizePhoneToE164(phoneInput, dialCode);
    if (!isValidE164PhoneNumber(normalized)) {
      setErrorMsg('Enter a valid international mobile number (7 to 15 digits).');
      return;
    }

    setBusy(true);
    try {
      const conf = await sendPhoneOtpWeb(normalized, 'am-messages-recaptcha');
      setConfirmation(conf);
      setInfoMsg(`Verification code sent to ${maskPhoneNumber(normalized)}.`);
    } catch (err) {
      setErrorMsg(
        err instanceof Error
          ? err.message
          : 'Failed to send verification code. Ensure Firebase Phone Auth is enabled.'
      );
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!confirmation) return;
    setErrorMsg(null);
    setInfoMsg(null);

    const code = otpCode.replace(/\D/g, '').trim();
    if (code.length < 6) {
      setErrorMsg('Enter the 6-digit OTP verification code.');
      return;
    }

    setBusy(true);
    try {
      const user = await confirmPhoneOtpWeb(confirmation, code);
      const linkedPhone = user.phoneNumber || normalizePhoneToE164(phoneInput, dialCode);
      await onPhoneLinked(linkedPhone, dialCode);
      setConfirmation(null);
      setOtpCode('');
      setPhoneInput('');
      setInfoMsg(`Verified and linked ${maskPhoneNumber(linkedPhone)} to your AM AI account.`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Invalid or expired OTP code.');
    } finally {
      setBusy(false);
    }
  };

  const handleSaveConfig = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    saveRuntimeFirebaseWebConfig({
      apiKey: apiKeyInput.trim(),
      appId: appIdInput.trim(),
      vapidKey: vapidKeyInput.trim(),
    });
    await onFirebaseConfigSaved();
    setShowSdkSetup(false);
  };

  return (
    <div
      data-testid="phone-verification-card"
      className="rounded-2xl bg-[#071326]/90 border border-cyan-500/30 p-4 space-y-3 shadow-[0_0_24px_rgba(0,229,255,0.08)]"
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          <div className="w-8 h-8 rounded-xl bg-gradient-to-br from-[#00E5FF]/20 to-[#7C3AED]/25 border border-cyan-400/40 flex items-center justify-center shrink-0">
            <Phone className="w-4 h-4 text-[#00E5FF]" />
          </div>
          <div className="min-w-0">
            <h3 className="font-display text-xs font-bold tracking-wider text-white truncate">
              PHONE NUMBER IDENTITY
            </h3>
            <p className="font-mono-hud text-[10px] text-cyan-300/75 truncate">
              {verifiedPhoneNumber
                ? `Linked: ${maskPhoneNumber(verifiedPhoneNumber)}`
                : 'Link mobile number via OTP for contact discovery'}
            </p>
          </div>
        </div>

        {verifiedPhoneNumber ? (
          <span className="inline-flex items-center gap-1 px-2 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/45 font-mono-hud text-[10px] font-bold text-emerald-300 shrink-0">
            <CheckCircle2 className="w-3 h-3" />
            VERIFIED
          </span>
        ) : (
          <span className="inline-flex items-center gap-1 px-2 py-1 rounded-full bg-amber-500/15 border border-amber-400/45 font-mono-hud text-[10px] font-bold text-amber-200 shrink-0">
            UNLINKED
          </span>
        )}
      </div>

      {firebaseInitError && (
        <div className="rounded-xl bg-amber-500/12 border border-amber-400/45 p-3 space-y-2">
          <p className="text-xs text-amber-200 leading-relaxed">{firebaseInitError}</p>
          <button
            type="button"
            onClick={() => setShowSdkSetup((v) => !v)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#040B17] border border-cyan-400/40 text-[11px] font-mono-hud text-cyan-200 cursor-pointer"
          >
            <Settings2 className="w-3.5 h-3.5" />
            <span>{showSdkSetup ? 'Hide Web Firebase Setup' : 'Configure Web Firebase SDK'}</span>
          </button>
        </div>
      )}

      {showSdkSetup && (
        <form onSubmit={handleSaveConfig} className="space-y-2 rounded-xl bg-[#040B17] border border-cyan-500/30 p-3">
          <p className="font-mono-hud text-[10px] text-cyan-300">
            FIREBASE WEB APP KEYS (PUBLIC CLIENT CONFIG)
          </p>
          <input
            type="text"
            required
            value={apiKeyInput}
            onChange={(e) => setApiKeyInput(e.target.value)}
            placeholder="Firebase Web API Key (VITE_FIREBASE_API_KEY)"
            className="w-full rounded-lg bg-[#071326] border border-slate-700 px-3 py-1.5 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
          />
          <input
            type="text"
            required
            value={appIdInput}
            onChange={(e) => setAppIdInput(e.target.value)}
            placeholder="Firebase Web App ID (VITE_FIREBASE_APP_ID)"
            className="w-full rounded-lg bg-[#071326] border border-slate-700 px-3 py-1.5 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
          />
          <input
            type="text"
            value={vapidKeyInput}
            onChange={(e) => setVapidKeyInput(e.target.value)}
            placeholder="Optional FCM Web Push VAPID Key"
            className="w-full rounded-lg bg-[#071326] border border-slate-700 px-3 py-1.5 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
          />
          <button
            type="submit"
            className="w-full py-2 rounded-lg bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-mono-hud text-xs font-bold cursor-pointer"
          >
            Save & Initialize Firebase
          </button>
        </form>
      )}

      {!firebaseInitError && !isFirebaseAuthenticated && (
        <div className="rounded-xl bg-[#040B17] border border-purple-500/35 p-3 space-y-2.5">
          <p className="text-xs text-slate-300 leading-relaxed">
            Connect your Google-authenticated Firebase session so Android and Web synchronize your messages, calls, and contacts under the same AM AI identity.
          </p>
          <button
            type="button"
            data-testid="messages-google-signin-btn"
            onClick={() => void onGoogleSignInFirebase()}
            className="w-full min-h-[42px] rounded-xl bg-gradient-to-r from-[#00E5FF] via-[#2F8BFF] to-[#7C3AED] text-white font-semibold text-xs flex items-center justify-center gap-2 shadow-[0_0_20px_rgba(47,139,255,0.28)] cursor-pointer"
          >
            <ShieldCheck className="w-4 h-4" />
            <span>Sign in with Google for AM AI Messages</span>
          </button>
        </div>
      )}

      {!firebaseInitError && isFirebaseAuthenticated && (
        <>
          {errorMsg && (
            <div className="rounded-xl bg-rose-500/12 border border-rose-400/40 px-3 py-2 text-xs text-rose-200">
              {errorMsg}
            </div>
          )}
          {infoMsg && (
            <div className="rounded-xl bg-emerald-500/12 border border-emerald-400/40 px-3 py-2 text-xs text-emerald-200 flex items-center gap-2">
              <Sparkles className="w-3.5 h-3.5 shrink-0" />
              <span>{infoMsg}</span>
            </div>
          )}

          {!confirmation ? (
            <form onSubmit={handleSendOtp} className="space-y-2">
              <div className="flex gap-2">
                <select
                  aria-label="Country dial code"
                  data-testid="phone-country-code-select"
                  value={dialCode}
                  onChange={(e) => setDialCode(e.target.value)}
                  className="w-28 rounded-xl bg-[#040B17] border border-cyan-500/30 px-2 py-2 text-xs text-cyan-100 focus:border-[#00E5FF] focus:outline-none"
                >
                  {COUNTRY_DIAL_CODES.map((c) => (
                    <option key={`${c.iso}-${c.dial}`} value={c.dial} className="bg-[#040B17]">
                      {c.iso} {c.dial}
                    </option>
                  ))}
                </select>
                <input
                  type="tel"
                  data-testid="phone-number-input"
                  value={phoneInput}
                  onChange={(e) => setPhoneInput(e.target.value)}
                  placeholder={verifiedPhoneNumber ? 'Update mobile number' : 'Mobile number'}
                  className="flex-1 min-w-0 rounded-xl bg-[#040B17] border border-cyan-500/30 px-3 py-2 text-xs text-white placeholder:text-slate-500 focus:border-[#00E5FF] focus:outline-none"
                />
              </div>
              <button
                type="submit"
                data-testid="send-phone-otp-btn"
                disabled={busy || !phoneInput.trim()}
                className="w-full min-h-[40px] rounded-xl bg-gradient-to-r from-[#2F8BFF] to-[#7C3AED] hover:brightness-110 text-white font-mono-hud text-xs font-bold flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
              >
                <KeyRound className="w-3.5 h-3.5" />
                <span>{busy ? 'Sending OTP...' : verifiedPhoneNumber ? 'Update Phone via OTP' : 'Verify & Link Number'}</span>
              </button>
            </form>
          ) : (
            <form onSubmit={handleConfirmOtp} className="space-y-2">
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                data-testid="phone-otp-code-input"
                value={otpCode}
                onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                placeholder="Enter 6-digit OTP"
                className="w-full rounded-xl bg-[#040B17] border border-cyan-400/50 px-3 py-2 text-center font-mono-hud tracking-[0.35em] text-sm text-white focus:outline-none"
              />
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => {
                    setConfirmation(null);
                    setOtpCode('');
                  }}
                  className="px-3 py-2 rounded-xl border border-slate-700 text-xs text-slate-300 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  data-testid="confirm-phone-otp-btn"
                  disabled={busy}
                  className="flex-1 min-h-[40px] rounded-xl bg-gradient-to-r from-emerald-400 to-cyan-400 text-[#02050B] font-mono-hud text-xs font-bold cursor-pointer disabled:opacity-50"
                >
                  {busy ? 'Verifying...' : 'Confirm OTP'}
                </button>
              </div>
            </form>
          )}
        </>
      )}

      {/* Invisible reCAPTCHA mount target for Firebase Phone Auth */}
      <div id="am-messages-recaptcha" />
    </div>
  );
};
