# VAULTX Permissions, GitHub Actions & F-Droid Guide

## GitHub Actions APK Download
The workflow `.github/workflows/android-build.yml` runs on every push to `main`/`master`, pull request, and manual `workflow_dispatch`:
1. Runs `gradle :app:testDebugUnitTest` (unit, crypto, security, and Robolectric Compose UI tests).
2. Builds `app-debug.apk` (and `app-release.apk` if `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` GitHub Secrets are configured).
3. Uploads the APK under **Actions -> Latest Run -> Artifacts -> `VAULTX-debug-apk`**.

## Manifest Permissions
1. `android.permission.USE_BIOMETRIC` — Optional hardware-backed fingerprint unlock via Android `BiometricPrompt`.
2. `android.permission.INTERNET` — Unused unless the user explicitly enables Optional Zero-Knowledge Sync to a user-provided HTTPS endpoint.
3. `android.permission.ACCESS_NETWORK_STATE` — Used by WorkManager to schedule optional background sync only when network connectivity is available.

## F-Droid Inclusion Checklist (Status)
- [x] Zero proprietary Firebase / Google Play Services runtime dependencies (commented out).
- [x] `dependenciesInfo { includeInApk = false }` enabled.
- [x] No binary `gradle-wrapper.jar` blob; `gradle/wrapper/gradle-wrapper.properties` specifies Gradle 9.3.1 with `validateDistributionUrl=true`.
- [x] Fastlane metadata (`fastlane/metadata/android/en-US/`) and `PRIVACY_POLICY.md` / `SECURITY.md` included.
- [ ] **Action required before F-Droid MR:** Replace `LICENSE` with the full verbatim Apache-2.0 (or GPL-3.0) license text.
- [ ] **Action required before F-Droid MR:** Remove `alias(libs.plugins.google.services)` and `alias(libs.plugins.secrets)` (plus `googleServices { ... }` and `secrets { ... }`) from `app/build.gradle.kts` and `build.gradle.kts` so no non-FOSS Google Gradle build plugins remain.
- [ ] **Action required before F-Droid MR:** Set your final public reverse-domain `applicationId` (e.g., `io.github.<username>.vaultx`) and configure `release` signing to allow unsigned F-Droid builds when keystore env vars are absent.
