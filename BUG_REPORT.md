# AM AI (JARVIS OS) — Bug Report & Verified Phase 1 Fixes

This document records reproducible defects identified across the Android (`/app`), Web (`/web`), and Express Backend (`/web/server`) stacks during Phase 1 auditing and confirms the verified fixes.

---

## BUG-12: Stale TypeScript Declaration File Broke Web Typechecking (`tsc --noEmit`)
- **Location**: `/web/src/services/jarvisCommandRegistry.d.ts`, `/web/src/App.tsx`
- **Root Cause**: `jarvisCommandRegistry.js` returned 15 device control, ring, clipboard, gesture, and call/SMS intents plus optional metadata fields (`actionTarget`, `messageBody`, `requiresConfirmation`, `confirmationPrompt`) that were missing from `jarvisCommandRegistry.d.ts`, causing `npm --prefix web run typecheck` to fail with exit code 2.
- **Fix**: Synchronized `jarvisCommandRegistry.d.ts` with every intent and field emitted by `jarvisCommandRegistry.js`.
- **Status**: Fixed and verified (`npm --prefix web run typecheck` passes with 0 errors).

## BUG-13: Modal Mirror Panel Lacked Interactive Controls Present in PhoneConnectView
- **Location**: `/web/src/components/PhoneMirrorPanel.tsx`
- **Root Cause**: The dedicated `PhoneConnectView` supported touch/swipe remote input, screen snapshots, Stop Ring, two-way clipboard sync, and inline YES/NO confirmations, while the header modal `PhoneMirrorPanel` rendered a basic view-only screen without those controls.
- **Fix**: Added touch-control toggle, normalized tap and drag/swipe pointer gesture dispatch with visual ripple feedback, snapshot export, Stop Ring control, clipboard pull/push controls, and YES/NO confirmation prompts to `PhoneMirrorPanel.tsx`.
- **Status**: Fixed and verified by Web typecheck, build, and automated tests.

## BUG-14: Duplicate Deterministic QR Matrix Helpers Across Web Components
- **Location**: `/web/src/views/PhoneConnectView.tsx`, `/web/src/components/PhoneMirrorPanel.tsx`
- **Root Cause**: Identical `buildDeterministicMatrix` / `buildDeterministicQrMatrix` algorithms were duplicated in two component files.
- **Fix**: Extracted `buildDeterministicQrMatrix` into shared `/web/src/utils/qrMatrix.ts` and updated both views to import it.
- **Status**: Fixed and verified cleanly.

## BUG-15: Main-Thread Dispatch Defect & Unhandled Null Cast Timeout in `PhoneActionExecutor`
- **Location**: `/app/src/main/java/com/example/phone/PhoneActionExecutor.kt`
- **Root Cause**:
  1. `runOnMainThreadSync` checked `Looper.myLooper() != null` instead of `Looper.myLooper() == Looper.getMainLooper()`, allowing background handler threads with their own Looper to touch UI/Clipboard services off the Android main thread.
  2. If the 1500ms `CountDownLatch.await` timed out, `result as T` threw an unhandled `NullPointerException` instead of returning a structured failure result.
  3. Normalized coordinate checks relied on `.isNaN()` instead of `.isFinite()`.
- **Fix**: Corrected main-thread equality check, returned a structured `MAIN_THREAD_TIMEOUT` `PhoneExecutionResult` on latch timeout, and switched coordinate validation to `.isFinite()`.
- **Status**: Fixed and verified by Android Robolectric tests (`JarvisDeviceCommandAndBridgeTest`).

## BUG-16: Phone Bridge Serverless SSE Polling Resilience & Production Admin Token Fail-Closed Guard
- **Location**: `/web/src/services/phoneBridgeClient.ts`, `/web/server/configManager.js`
- **Root Cause**:
  1. `PhoneBridgeClient` relied solely on `EventSource` SSE updates, risking stale connection status on buffered serverless hosts.
  2. `verifyAdminToken` in `configManager.js` allowed admin config endpoints through if `APP_ACCESS_TOKEN` was empty even in production serverless environments.
- **Fix**: Added periodic `/api/phone/session/:id` polling while pairing/reconnecting in `phoneBridgeClient.ts` (cleaning up immediately on connect/disconnect/destroy), and hardened `verifyAdminToken` to fail closed with HTTP `403 ADMIN_TOKEN_NOT_CONFIGURED` when running in Vercel production without `APP_ACCESS_TOKEN`.
- **Status**: Fixed and verified against Express security and Phone Bridge integration tests.

## BUG-17: 24 Android Kotlin Deprecation Diagnostics
- **Location**: `MainActivity.kt`, `JarvisAgent.kt`, `CommandCenterAndroidPanels.kt`, `CosmicCoreVisuals.kt`, `PhoneBridgeDialog.kt`, `MainDashboardScreen.kt`, `MemoryVaultScreen.kt`, `ResearchStudioScreen.kt`, `CallAndVoiceOverlays.kt`, `ChatThreadPane.kt`, `ConversationListPane.kt`, `MessagesScreen.kt`, `CloudWebWorkspaceScreen.kt`, `AmAiFirebaseMessagingService.kt`, `MessagingRepository.kt`, `VoiceAssistantTest.kt`
- **Root Cause**: Deprecated non-AutoMirrored Material icons, old `androidx.compose.ui.platform.LocalLifecycleOwner`, two-argument `Locale(lang, country)` constructor, deprecated `WebSettings.databaseEnabled`, and Firebase BOM 34.17.0 Java token callback deprecation warnings.
- **Fix**: Migrated all 16 files cleanly to `Icons.AutoMirrored.Filled.*`, `androidx.lifecycle.compose.LocalLifecycleOwner`, `Locale.forLanguageTag(...)`, removed `databaseEnabled`, and added targeted suppression on the active Firebase Messaging token callbacks.
- **Status**: Fixed and verified (`./gradlew :app:testDebugUnitTest :app:assembleDebug` passes with 0 project Kotlin compiler warnings).

---

## Previously Verified Baseline Fixes (Retained)
- **BUG-01 through BUG-11** (Cloud Run `src/services` packaging, SPA routing & 404 guards, memory deduplication slicing, Express rate limiting & Bearer auth, Robolectric `stageRobolectricRuntime` artifact staging, bounded Gemini exponential backoff, ESM speech formatter migration) remain intact and continuously verified.
