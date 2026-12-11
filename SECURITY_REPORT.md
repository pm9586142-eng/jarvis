# AM AI (JARVIS OS) — Security Assessment & Hardening Report

## 1. Secret Management & Key Isolation
- **Server-Side Provider Keys (`/web/server/`)**: `GEMINI_API_KEY`, `GROQ_API_KEY`, `OPENROUTER_API_KEY`, `ELEVENLABS_API_KEY`, `YOUTUBE_API_KEY`, `APP_ACCESS_TOKEN`, and `AUTH_SESSION_SECRET` are loaded exclusively on the Node/Express backend. Zero server secrets or `VITE_*` API keys are bundled into `web/dist/`.
- **Access & Admin Route Protection (`APP_ACCESS_TOKEN`, `configManager.js`)**:
  - When `APP_ACCESS_TOKEN` is configured, protected `/api/*` endpoints verify `Authorization: Bearer <token>` using fixed-length `Buffer` + `crypto.timingSafeEqual`.
  - Admin configuration routes in `configManager.js` fail closed with HTTP `403 ADMIN_TOKEN_NOT_CONFIGURED` in Vercel production environments if `APP_ACCESS_TOKEN` is unset.
  - Operator-supplied Web access tokens are kept in `window.sessionStorage` rather than persistent `localStorage`.
- **Android BuildConfig & Secrets**: API credentials remain parameterized via `.env` / `.env.example` and the Gradle Secrets Plugin (`BuildConfig`) without hardcoded production keys.

## 2. API Input Validation, Rate Limiting & Bridge Authentication
- **Rate Limiting**: `express-rate-limit` governs `/api/*` at **30 requests / minute / IP** with `trust proxy = 1`, while exempting high-frequency paired phone mirror frame posts once authenticated via pairing session token.
- **Session-Scoped Phone Bridge Tokens**: Pairing generates distinct `hostToken` and `deviceToken` credentials verified per route role (`host` vs `device`); unclaimed replay claims and unauthorized custom-code takeovers return HTTP `409`.
- **Prompt & Payload Bounds**: Prompts are capped at `MAX_PROMPT_CHARS = 8000`; JSON payloads enforce body size limits, structured `413 PAYLOAD_TOO_LARGE` / `400 BAD_JSON` handlers, and strict MIME allow-listing on multimodal uploads.
- **Outbound Network Guards**: `NetworkPolicyGuard` on Android and explicit URL/target validation on Express prevent unsafe scheme redirects or unvalidated outbound connections.

## 3. Static Hosting & CORS Security
- **CORS Allow-List**: Configured via `CORS_ORIGIN` and constrained HTTP methods (`GET`, `POST`, `OPTIONS`) and headers.
- **Static Asset Integrity**: Missing `/assets/*` bundles return strict `404 text/plain` responses rather than HTML fallbacks.

## 4. Android Permissions, Play Policy & Storage Security
- **Least-Privilege Permissions & Runtime Checks**:
  - Runtime checks guard dangerous permissions (`RECORD_AUDIO`, `CAMERA`, `POST_NOTIFICATIONS`, `READ_CONTACTS`, `CALL_PHONE`, Android 12+ Bluetooth, and Android 13+ Nearby Wi-Fi).
  - Dialing gracefully falls back to `Intent.ACTION_DIAL` when `CALL_PHONE` is ungranted, SMS relies on zero-permission `Intent.ACTION_SENDTO`, media selection uses `ActivityResultContracts.PickVisualMedia` (without broad `READ_MEDIA_*` / `READ_EXTERNAL_STORAGE`), and audio/mute skips ringer mode writes unless notification policy access is explicitly granted.
  - `AMAccessibilityService` and `ScreenMirrorService` are strictly user-initiated and opt-in through explicit system prompts and disclosures.
- **Data Integrity**: Room database `JarvisDatabase` maintains explicit schema migrations (`MIGRATION_1_2` through `MIGRATION_10_11`, database v11) with no destructive migration fallbacks; preferences reside in Jetpack `DataStore`; Firebase services are protected by `firestore.rules` and `storage.rules`.
