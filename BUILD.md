# VAULTX Permissions & Build Instructions

## Manifest Permissions
1. `android.permission.USE_BIOMETRIC` — Optional hardware-backed fingerprint unlock via Android `BiometricPrompt`.
2. `android.permission.INTERNET` — Unused unless the user explicitly enables Optional Zero-Knowledge Sync to a user-provided HTTPS endpoint.
3. `android.permission.ACCESS_NETWORK_STATE` — Used by WorkManager to schedule optional background sync only when network connectivity is available.

No storage, location, camera, contacts, or phone permissions are requested. Encrypted backups and CSV import/export use the zero-permission Android Storage Access Framework (SAF) and Share Sheet (`FileProvider`).

## Build & Test Instructions
- Compile debug APK: `gradle :app:assembleDebug`
- Run unit, security, and Robolectric UI tests: `gradle :app:testDebugUnitTest`
- F-Droid Notes: Proprietary Firebase and Google Play Services runtime dependencies are commented out in `app/build.gradle.kts`. Before submitting to F-Droid, also remove the `com.google.gms.google-services` and `secrets` Gradle plugins if building strictly without Google build plugins in a pure FOSS environment.
