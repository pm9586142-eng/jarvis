# AM AI (JARVIS OS) — Project Audit (Phase 1 Stabilization Baseline)

## 1. Repository Architecture Overview

| Module | Stack | Purpose |
| --- | --- | --- |
| `/app` | Kotlin, Jetpack Compose (M3), Room (v15), DataStore, Firebase Auth / Firestore / Storage / FCM / AI, ML Kit OCR, LiteRT-LM, WebRTC (`stream-webrtc-android`), Credential Manager, Robolectric 4.16.1 | Native Android AM AI Personal AI Operating System workspace |
| `/web` | React 19, TypeScript, Vite 6, Tailwind CSS v4, Express 4, Node `--test` (ESM) | Full-stack AM AI Web HUD client, server API/proxy, Phone Bridge host & Cloud Sync workspace |
| `/openjarvis_service` | Python 3 (stdlib-first + optional `psutil`/`nvidia-smi`/`faiss-cpu`) | Local/cloud OpenJarvis hybrid retrieval & hardware telemetry companion |
| `/windows_companion` | Python 3 (stdlib-first + optional `psutil`/`pyautogui`/`pillow`) | Token-authenticated Windows PC Companion with confirmation-gated destructive actions |
| `/.github/workflows` | GitHub Actions (`android-apk.yml`, `web-verification.yml`, `am-ai-pr-verification.yml`, `deploy-pages.yml`) | Android Robolectric test + Debug/Release APK builds & Web CI verification |

---

## 2. Structural & Dependency Audit Findings

### 2.1 Android (`/app`)
- **Gradle & SDK**: AGP 9.1.1, Kotlin 2.2.10, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`. Local `stageRobolectricRuntime` task pre-stages Robolectric runtime jars deterministically across CI and local builds.
- **Persistence**: Room database `JarvisDatabase` upgraded with non-destructive migrations up to **version 15** across `MemoryEntity`, `UnifiedMemoryEntities`, `NoteEntity`, `SavedPlaceEntity`, `MediaItemEntity`, `ConversationEntity`, `ChatSessionEntity`, `TaskEntity`, `SecurityLogEntity`, `CustomAgentEntity`, `MacroEntity`, `VideoGenerationEntity`, `AiUsageLogEntity`, and `PromptTemplateEntity`. Preferences persist in Jetpack DataStore (`JarvisPreferencesRepository`).
- **Document Parsing (`/web/server/documentParser.js`)**: Zero-dependency parsing for **PDF, DOCX, XLSX (Excel), TXT, MD, CSV, and JSON**.
- **Cloud & Messaging**: Firebase Auth (Google Sign-In via `CredentialManager` + Phone OTP linking), Cloud Firestore (multi-device sync + real-time AM AI Messages), Firebase Storage, and Firebase Cloud Messaging (`AmAiFirebaseMessagingService`).
- **Voice Architecture**: Unified ElevenLabs streaming TTS (`Voice ID: ohvvU75FpBEB8fdaLOMh`, `Model: eleven_multilingual_v2`) paired with circuit breaker cooldowns and automatic built-in AM AI Android `TextToSpeech` fallback across Hindi, English, and Hinglish.
- **Phone Bridge & Execution (`PhoneActionExecutor.kt`)**: Supports Camera, Home/Back/Recents navigation, media controls, volume/mute (with DND notification policy permission check), flashlight, battery status, notification/quick-settings panels, Accessibility tap/swipe/type gestures, Find Phone alarm ring, cross-device clipboard sync, confirmation-gated Dialer/SMS intents, and Wi-Fi mDNS + BLE/Bluetooth bridge discovery.
- **Build Cleanliness**: All Kotlin source & test deprecation warnings (24 prior diagnostics across icons, `LocalLifecycleOwner`, `Locale`, `WebSettings.databaseEnabled`, and Firebase Messaging annotations) resolved to **0 compiler warnings**.

### 2.2 Web & Express Backend (`/web`)
- **Frontend**: Modular React 19 + TypeScript workspace organized around the black Cosmic HUD aesthetic (`OpeningScreen`, `OrangeGoldenReactor`, `HeaderHud`, `SidebarNav`, `PhoneConnectView`, `PhoneMirrorPanel`, `ChatView`, `MessagesWorkspaceView`, `MultiAiControlCenterView`, `MemoryVaultView`, `InsightsView`, `ResearchStudioView`, `OrbitalGameView`, `SettingsView`, `OpenJarvisWorkspaceView`, etc.).
- **Type Contract & Shared Utilities**: `jarvisCommandRegistry.d.ts` now exposes the complete set of 24 `JarvisDeviceIntent` values and optional gesture/confirmation properties (`actionTarget`, `messageBody`, `requiresConfirmation`, `confirmationPrompt`). Shared deterministic QR matrix generation lives in `web/src/utils/qrMatrix.ts`.
- **Phone Mirror Modal (`PhoneMirrorPanel.tsx`)**: Full parity with `PhoneConnectView`, including touch-control toggle, live tap & swipe gesture dispatch, frame snapshot download, Find Phone ring / stop ring controls, two-way clipboard pull/push sync, and inline YES/NO confirmation prompts.
- **Phone Bridge Client (`phoneBridgeClient.ts`)**: Combines EventSource SSE streaming with an active HTTP status polling fallback during connection setup and serverless/proxy reconnects.
- **Backend Proxy (`/web/server/index.js`)**: Express 4 app supporting standalone HTTP/LAN mode, Vercel deployment, and serverless environments. Secrets (`GEMINI_API_KEY`, `GROQ_API_KEY`, `OPENROUTER_API_KEY`, `ELEVENLABS_API_KEY`, `APP_ACCESS_TOKEN`, `AUTH_SESSION_SECRET`) remain server-side.

---

## 3. Feature Status Matrix

| Feature | Classification | Notes |
| --- | --- | --- |
| Core Multi-Provider AI Router (Gemini, Groq, OpenRouter) + Quota Diagnostics | **Fully implemented and tested** | Free-tier provider rotation, RPM/TPM/RPD/Billing detection, bounded exponential backoff |
| ElevenLabs + Built-in Bilingual Voice (Hindi / English / Hinglish) | **Fully implemented and tested** | Preserves `ohvvU75FpBEB8fdaLOMh` + `eleven_multilingual_v2` with automatic local fallback |
| Phone Connect, Screen Mirroring & Remote Touch/Clipboard/Ring Controls | **Fully implemented and tested** | HTTP + SSE bridge, WebRTC signaling, Wi-Fi LAN discovery, BLE/BT helpers, Accessibility executor |
| AM AI Messages & WebRTC Calls (Android + Web) | **Fully implemented and tested** | Phone OTP, 1-on-1 & group threads, attachments, voice notes, Firestore sync |
| Multi-Session Chat, Long-Term Memory Vault, Smart Tasks & Macro Automation | **Fully implemented and tested** | Room v15 + Cloud sync + client/server deduplication & natural-language task parsing |
| Insights Analytics, Research Studio, Music/Video/YouTube Studios & Orbital 3D | **Fully implemented and tested** | Real Web/Android rendering; AI/YouTube routes degrade cleanly when external keys are absent |
| Document Intelligence (PDF, DOCX, XLSX, TXT, MD, CSV, JSON) | **Implemented** | Zero-dependency `.docx` and `.xlsx` ZIP/XML parsers added; Gemini inline multimodal for PDF |
| Windows PC Companion (`/windows_companion`) | **Scaffolded & unit-tested (Linux)** | Token-authenticated HTTP API, telemetry, allow-listed app/file controls, confirmation-gated destructive ops; requires Windows hardware verification |
