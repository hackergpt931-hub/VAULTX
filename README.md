# VAULTX

VAULTX is a privacy-first, 100% offline native Android password and secret vault built with Kotlin, Jetpack Compose, Material 3, and Room.

## Key Features

- **Local Authenticated Encryption:** Uses Argon2id key derivation (RFC 9106 via BouncyCastle) with unique 16-byte salts and AES-256-GCM authenticated encryption with unique 12-byte IVs and explicit Associated Authenticated Data (AAD).
- **2-Tier Key Hierarchy (DEK / KEK Separation):** Vault items and folder names are encrypted with a random 256-bit Data Encryption Key (DEK), wrapped independently by the Master Password KEK, a printable Recovery Key (`VX-XXXX-...`), and an optional Android Keystore biometric key.
- **Structured Secret Categories:** Supports 12 built-in categories (Logins, Emails, API Keys, 2FA Secret Storage, Backup Codes, Secure Notes, Wi-Fi, SSH Keys, Software Licenses, Payment, Identity, Custom) plus user-defined categories and encrypted folders.
- **CSPRNG Password Generator:** Generates passwords using `java.security.SecureRandom` with configurable character classes, ambiguous-character exclusion, custom character sets, and live entropy scoring.
- **On-Device Security Center:** Audits weak passwords, empty credentials, reused passwords, and duplicate entries strictly on-device with zero network access.
- **Encrypted Backup & CSV Portability:** Exports and imports password-protected `.vaultx` backup archives (Argon2id + AES-256-GCM + SHA-256 integrity verification) via Android Storage Access Framework or Share Sheet, plus user-initiated CSV import/export.
- **Hardened App Behavior:** Enforces `FLAG_SECURE` by default (configurable in Settings), sensitive clipboard tagging with auto-clear timer, auto-lock timeout and lock-on-background, and disabled Android cloud auto-backup (`android:allowBackup="false"`).

## Privacy & Permissions

- **Zero Network Access:** Declares no `INTERNET` or network state permissions.
- **Zero Trackers or Ads:** Contains no proprietary Google Play Services, Firebase, advertising, crash reporting, or telemetry SDKs.
- **Single Declared Manifest Permission:** `android.permission.USE_BIOMETRIC` for optional local biometric unlock (with `USE_FINGERPRINT` and `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` merged by AndroidX libraries).

See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) and [SECURITY.md](SECURITY.md) for details.

## Building & Testing

VAULTX uses Gradle `9.3.1` (JDK 21, Android compileSdk 36.1 / targetSdk 36 / minSdk 24).

```bash
# Run unit, cryptography, security, and Robolectric Compose UI tests
gradle :app:testDebugUnitTest --no-daemon

# Build debug APK
gradle :app:assembleDebug --no-daemon

# Verify release Kotlin compilation and manifest merging (no signing secrets needed)
gradle :app:compileReleaseKotlin :app:processReleaseMainManifest --no-daemon
```

See [BUILD.md](BUILD.md) for GitHub Actions CI and F-Droid build notes.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
