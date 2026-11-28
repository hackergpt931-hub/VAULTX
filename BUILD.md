# VAULTX Build, GitHub Actions & F-Droid Guide

## Requirements

- **JDK:** 21
- **Gradle:** `9.3.1` (`gradle/wrapper/gradle-wrapper.properties` specifies `gradle-9.3.1-bin.zip` with `validateDistributionUrl=true`; no binary `gradle-wrapper.jar` is committed in the repository)
- **Android SDK:** `compileSdk = 36` (minor 1), `targetSdk = 36`, `minSdk = 24`

## Local Build & Verification Commands

```bash
# Unit, cryptography, security, and Robolectric Compose UI tests
gradle :app:testDebugUnitTest --no-daemon

# Build debug APK (uses debug.keystore / debugConfig)
gradle :app:assembleDebug --no-daemon

# Verify release Kotlin compilation and manifest merging without signing keys
gradle :app:compileReleaseKotlin :app:processReleaseMainManifest --no-daemon
```

### Signed Release APK

`app/build.gradle.kts` reads release signing inputs from environment variables:

```bash
export KEYSTORE_PATH=/path/to/release-upload-key.jks
export STORE_PASSWORD=...
export KEY_PASSWORD=...
gradle :app:assembleRelease --no-daemon
```

Note: In `app/build.gradle.kts`, `buildTypes.release` binds `signingConfig = signingConfigs.getByName("release")`. Running `:app:assembleRelease` directly without providing a keystore will fail at `:app:validateSigningRelease`. For F-Droid source builds (where F-Droid signs the APK with its own key), see the F-Droid section below.

## GitHub Actions CI & Releases

`.github/workflows/android-build.yml` runs on pushes to `main`/`master`, version tags (`v*`), pull requests, and `workflow_dispatch`:
1. Runs `gradle :app:testDebugUnitTest --no-daemon`.
2. Builds `app-debug.apk` and uploads it as artifact `VAULTX-debug-apk`.
3. Runs `gradle :app:compileReleaseKotlin :app:processReleaseMainManifest --no-daemon` with zero private secrets.
4. Builds and uploads `VAULTX-release-apk` **only** if `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets are configured.
5. On `v*` tag pushes (when release keystore secrets are configured), automatically creates a public GitHub Release with `VAULTX-<tag>.apk` for one-click download.

## Manifest Permissions Audit

- **Declared in `app/src/main/AndroidManifest.xml`:** `android.permission.USE_BIOMETRIC`
- **Merged via AndroidX libraries:** `android.permission.USE_FINGERPRINT` (`androidx.biometric`) and `io.github.hackergpt931hub.vaultx.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (`androidx.core`)
- **Network / Tracking / Storage:** None (`INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` are absent).

## F-Droid Readiness Notes

- **License:** Full official Apache-2.0 text is present in `LICENSE`.
- **Dependencies:** `releaseRuntimeClasspath` uses 100% open-source Maven dependencies (zero Firebase, Play Services, Ads, or proprietary tracking SDKs; unused catalog declarations removed).
- **Metadata & Deterministic Flags:** `dependenciesInfo { includeInApk = false; includeInBundle = false }`, `vcsInfo { include = false }`, and `isCrunchPngs = false` are enabled on `release`.
- **Fastlane:** `fastlane/metadata/android/en-US/` contains `title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/1.txt`, and `images/icon.png` (`512x512`). Phone/tablet screenshots (`images/phoneScreenshots/*.png`) should be captured on a real device/emulator before submitting the merge request.
- **Release Signing for F-Droid:** Either make `signingConfig` conditional on keystore existence in your standalone upstream repository before tagging `v1.0`, or strip the `signingConfig = signingConfigs.getByName("release")` line in the `fdroiddata` recipe's `prebuild` hook.
- **Application ID & Namespace:** `applicationId` is finalized as `io.github.hackergpt931hub.vaultx` (`namespace = "com.example"`). Do not change `applicationId` after the first F-Droid release.
- **Reproducible Builds:** Deterministic Gradle flags (`isCrunchPngs = false`, `dependenciesInfo` disabled, `vcsInfo` disabled) are configured, but byte-for-byte reproducibility has not yet been verified via `fdroid build` / `diffoscope` across independent environments.
