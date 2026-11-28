# VAULTX Security Architecture

## Cryptographic Design
- **Key Derivation (KDF):** Argon2id (RFC 9106 via BouncyCastle `Argon2BytesGenerator`) with unique 16-byte `SecureRandom` salts.
  - Standard profile: 16 MiB memory, 2 iterations, 1 lane.
  - High-security profile: 32 MiB memory, 3 iterations, 1 lane.
- **Authenticated Encryption:** AES-256-GCM (`AES/GCM/NoPadding`) with unique 96-bit (12-byte) `SecureRandom` IVs, 128-bit authentication tags, and explicit Associated Authenticated Data (AAD) binding each ciphertext to its record ID and key version.
- **2-Tier Key Hierarchy (KEK / DEK Separation):**
  1. A random 256-bit Data Encryption Key (DEK) encrypts all vault entries and folder names.
  2. The Master Password derives a Key Encryption Key (KEK) via Argon2id to wrap the DEK.
  3. An independent high-entropy Recovery Key (`VX-XXXX-...`) wraps a separate copy of the DEK.
  4. Optional biometric unlock wraps a copy of the DEK with an Android Keystore `AES/GCM` key (`setInvalidatedByBiometricEnrollment(true)`).
- **Key Rotation:** Changing the Master Password generates a fresh 256-bit DEK, increments `keyVersion`, re-encrypts all vault entries and folders atomically in a Room database transaction, and issues a fresh Recovery Key.
- **Device Migration & Portability:** Encrypted `.vaultx` backups derive an independent backup key from a user-chosen backup password via Argon2id + AES-256-GCM + SHA-256 verification. Backups do not depend on non-exportable device Keystore keys and can be restored on any Android device.

## Memory, Clipboard, and Screen Protections
- Master password character arrays and derived KEK bytes are zeroized immediately after key operations.
- On lock, `ActiveVaultKey.zeroize()` overwrites the in-memory DEK bytes with zeros and clears decrypted StateFlows.
- Sensitive screens enforce `WindowManager.LayoutParams.FLAG_SECURE` by default (configurable only after explicit user warning).
- Clipboard copies are user-initiated only, tagged with `ClipDescription.EXTRA_IS_SENSITIVE` on Android 13+, and auto-cleared via countdown timer.
- Android system Auto Backup is disabled (`android:allowBackup="false"`) and Room/DataStore files are excluded in `backup_rules.xml` and `data_extraction_rules.xml`.

## Honest Limitations
- No client-side software can guarantee complete security on a rooted device, compromised OS, or with active accessibility/overlay malware.
- Forgetting both the Master Password and the Recovery Key (with no encrypted backup) permanently prevents decryption.
