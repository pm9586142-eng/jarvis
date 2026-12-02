# Security Summary

## APK Security Audit & Hardening (`com.aistudio.jarvis.hqyztx`)

1. **Manifest & Permissions Audit (`app/src/main/AndroidManifest.xml`)**
   - Disabled unencrypted device/cloud backup extraction (`android:allowBackup="false"`) and enforced strict backup exclusion rules via `@xml/data_extraction_rules` and `@xml/backup_rules`.
   - Removed unnecessary `SEND_SMS` dangerous permission (SMS composes safely via the permissionless `ACTION_SENDTO` intent chooser).
   - Preserved legitimate permissions required for core AM AI features: `RECORD_AUDIO`, `CAMERA`, `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PROJECTION` (for `ScreenMirrorService`), `BIND_ACCESSIBILITY_SERVICE` (for `AMAccessibilityService`, `android:exported="true"` gated by system permission), `BLUETOOTH_SCAN` & `NEARBY_WIFI_DEVICES` (`usesPermissionFlags="neverForLocation"` on Android 12+/13+ while scoping legacy `BLUETOOTH`/`BLUETOOTH_ADMIN`/`ACCESS_FINE_LOCATION` to `maxSdkVersion="30"`).
   - Enforced network transport security via `android:networkSecurityConfig="@xml/network_security_config"`.

2. **Network Policy & WebView Hardening**
   - Wired `NetworkPolicyGuard.withNetworkPolicyGuard()` across all 12 `OkHttpClient` builders so unencrypted `http://` traffic to public hosts and SSRF targets (`169.254.169.254`, `metadata.google.internal`) is blocked while allowing local RFC1918 LAN and `.local` server auto-discovery on Wi-Fi.
   - Restricted WebViews (`CloudWebWorkspaceScreen`, `ResearchStudioScreen`, `AutomationScreen`) to disallow `file://` and universal content-access exposure where unneeded.
   - Removed the insecure default `PIN 1000` bypass from `SecurityAuditModule`, storing configured PINs via salted SHA-256 hashes.

3. **Release Build & Signing Integrity (`app/build.gradle.kts`, `.github/workflows/android-apk.yml`)**
   - Enabled R8 code shrinking, obfuscation, and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) in release builds.
   - Scoped `firebase-appcheck-debug` strictly to `debugImplementation` so debug App Check providers are excluded from release binaries.
   - Configured release signing via secure environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) without hardcoding credentials or checking release keystores into source control.

4. **Authentication, Profile & Chrome Safe Browsing / HTTPS Hosting**
   - Added Google Sign-In (Web GIS + Android Jetpack `CredentialManager` with `GetSignInWithGoogleOption` / `GetGoogleIdOption` and Firebase Auth + Cloud Firestore sync on explicit database ID) and verified Email Sign-Up / Sign-In (`crypto.scrypt`, HMAC-SHA256 sessions, 6-digit verification & password reset challenges, and conflict rejection `409` on unverified email pre-hijack).
   - Replaced all `OPERATOR PROFILE` references with `USER INFO`, linking to dedicated Profile views (`ProfileView.tsx` and `ProfileScreen.kt`) displaying Display Name (with inline name update), Email, Joined Date, and account management controls.
   - Hardened `web/server/apkDistribution.js` and `web/vercel.json` to serve `/api/apk/download` and `/downloads/am-ai-release.apk` directly over HTTPS with `Content-Type: application/vnd.android.package-archive`, `Content-Disposition: attachment`, SHA-256 verification metadata, trust-host allowlisting, and rejection of `*debug*.apk` artifacts.

## PoC Verification

### Signed Release APK Build & Signature Verification
- **Artifact**: `app/build/outputs/apk/release/app-release.apk` (51 MB)
- **APK SHA-256 Checksum**: `d9d055d01e47949433ac755c8007299cf5bebd1aee8c4bca180d7ddc3d6eb81d`
- **Signature Verification (`apksigner verify --verbose --print-certs`)**: Passed (`Verified using v2 scheme (APK Signature Scheme v2): true`)
- **Verification Keystore Certificate SHA-256 Digest**: `a0bc0b6faa9f73425e9c325835f7a1c498c856b69bc2e023a2c36848789d706a` (ephemeral verification keystore removed cleanly after check)
- **Manifest Badging (`aapt2 dump badging`)**: `package: name='com.aistudio.jarvis.hqyztx' versionCode='1' versionName='1.0' compileSdkVersion='36'`, `application-debuggable` is **absent** (`debuggable=false`), launchable activity `com.example.MainActivity`.

### Automated Verification Suites
- **Android Kotlin Compile & Unit/Robolectric Tests (`gradle :app:testDebugUnitTest`)**: **105 tests passed, 0 failures, 0 errors, 0 skipped** (including `ApkSecurityHardeningTest` and `AuthAndProfileTest`).
- **Firestore Security Rules Emulator (`firebase emulators:exec --only firestore "node firestore.test.js"`)**: **5 tests passed, 0 failures**.
- **Web TypeScript (`npm --prefix web run typecheck`)**: Passed with 0 errors.
- **Web ESLint (`npm --prefix web run lint`)**: Passed with 0 errors.
- **Web Production Build (`npm --prefix web run build`)**: Passed cleanly.
- **Web Backend & Auth Unit Tests (`npm --prefix web test`)**: **150 tests passed, 0 failures**.
- **Web Production Dependency Audit (`npm --prefix web audit --omit=dev --audit-level=moderate`)**: Passed (`found 0 vulnerabilities`).

### Chrome Safe Browsing Warning Root Cause & Review Steps
- Chrome flags APKs for reasons including: (1) previously distributed **unsigned or debug-signed** APK binaries on the same endpoint, (2) unrecognized/new signing certificates with low download reputation in Google Safe Browsing, or (3) unexpected cross-domain redirects / mismatched `Content-Type` / unverified checksums.
- Hosting fixes (`application/vnd.android.package-archive`, `Content-Disposition: attachment`, HTTPS without unverified redirects, blocking debug APKs, and consistent long-lived production upload key signing) prevent technical misclassification, but **do not instantaneously clear an existing Safe Browsing domain/binary reputation verdict**.
- **Action to clear an active Chrome warning**:
  1. Publish a release signed with your permanent production upload keystore (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` in GitHub Secrets) so all users receive a single consistent certificate reputation.
  2. Set `AM_AI_APK_DOWNLOAD_URL`, `AM_AI_APK_SHA256`, and `AM_AI_APK_CERT_SHA256` on Vercel pointing to the HTTPS release artifact.
  3. Verify domain ownership in **Google Search Console**, inspect **Security & Manual Actions -> Security issues**, request a **Review** stating that debug APKs were replaced by R8-hardened, consistently signed non-debuggable release APKs served over HTTPS, and submit a false-positive report via **Google Safe Browsing (`safebrowsing.google.com/safebrowsing/report_error/`)** with the exact HTTPS download URL (`/api/apk/download` and `/downloads/am-ai-release.apk`).

### Limitations
- Physical device / emulator `adb install` testing and manual interactive voice/pairing/mirroring UI runs could not be executed in this container because no Android emulator or ADB connection is present.
