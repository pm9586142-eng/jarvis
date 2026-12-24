# Freedive selective integration audit

Date: 2026-12-24

## Repositories and inspected revisions

- AM AI: https://github.com/pm9586142-eng/jarvis (default branch `main`; audited tree commit `3983db8e2de9cb5ff7509fd64ec9c6142cbc98f7`).
- Freedive: https://github.com/LarryWg/freedive (default branch `main`; audited tree commit `cb670de257fc8ce84e62dd7118159d6c2af85426`; README identifies release `0.7.0-beta.1`).

## Key findings

AM AI already has a substantial independent Android agent stack: `AMAgentOrchestrator`, `AgentTaskPlanner`, `AndroidActionExecutor`, `AMAccessibilityService`, `ScreenUnderstandingEngine`, `TaskVerifier`, `AgentRecoveryManager`, `LiveFrameStreamer`, safety guards, memory and tests. Replacing it with Freedive would duplicate orchestration, accessibility ownership, task lifecycle, permissions, screen capture and UI layers.

Freedive has useful engineering patterns in:
- Fresh, window-bound visual references and normalized coordinates (`AgentGeometry.kt`, `AgentVision.kt`).
- Accessibility tree/window inspection and stale-read rejection (`ControlTree.kt`).
- Gesture surface and target safety (`AgentGesture.kt`, `ControlTarget.kt`).
- Separating dispatched actions from verified outcomes (`PendingOutcome.kt`, `AgentJournal.kt`).
- Explicit stop/cancel lifecycle and bounded execution (`AgentRun.kt`, `ControlService.kt`).

## Compatibility constraints

- Freedive is a separate single-application project using namespace `dev.freedive`, AGP 8.10.1, Kotlin 2.1.20, Java 17, minSdk 26 and multiple interaction product flavors.
- AM AI uses namespace `com.example`, AGP 9.1.1, Kotlin 2.2.10, Java 11 source/target, minSdk 24 and an existing Gradle version catalog / plugin setup.
- Freedive's control implementation is tightly coupled to many internal types, resources, manifests, services and product-flavor source sets. Copying its `src/control` tree or adding its build as a module is not a safe drop-in integration.
- AM AI already has screen frame deduplication, adaptive sampling, sensitive-package pause, task verification and loop prevention; those should be extended rather than duplicated.

## Implemented selective adaptation

Added `FreediveScreenGeometry`, adapted from the normalized coordinate safety approach in Freedive's `AgentGeometry.kt`:
- Converts pixel bounds to a resolution-independent 0..1000 coordinate space.
- Rejects invalid and partially off-screen rectangles rather than clipping them.
- Excludes password, OTP and Android permission screens from coordinate guidance.
- Emits only interactive elements.

Added JVM unit tests covering normalization, invalid bounds, interactive filtering and sensitive-screen exclusion.

No existing agent orchestrator, accessibility service, UI, Gradle dependency, manifest or backend is replaced or rewritten.

## Licensing

Freedive is MIT licensed. The upstream license is retained at `third_party/freedive/LICENSE`. The adapted source file includes attribution.

## Verification limitations

The GitHub connector can read and write repository content and create branches/PRs, but it does not provide a local Android/Gradle execution environment. Build and test verification must be obtained from the repository's GitHub Actions workflow after the integration branch is pushed. A successful source commit alone is not evidence of a passing APK build.
