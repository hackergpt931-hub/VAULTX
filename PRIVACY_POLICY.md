# VAULTX Privacy Policy

VAULTX is an offline-first, open-source password and secret vault licensed under Apache-2.0.

- **No Data Collection:** VAULTX collects zero analytics, crash telemetry, advertising identifiers, or usage metrics.
- **100% Offline Operation:** VAULTX declares zero internet or network permissions (`INTERNET` and `ACCESS_NETWORK_STATE` are not used). All vault storage, password generation, strength auditing, and backup/restore operations run exclusively on your device.
- **No Accounts or Cloud Sync:** No account registration, login server, or cloud synchronization service is used.
- **Local Data & Exports:** Vault entries are stored locally in an encrypted Room database protected by Argon2id and AES-256-GCM. Encrypted `.vaultx` backups and optional unencrypted CSV exports are created only when explicitly triggered by the user via Android's Storage Access Framework or Share Sheet.
- **System Backup Exclusion:** Android system Auto Backup is disabled (`android:allowBackup="false"`), and database/DataStore directories are explicitly excluded in `backup_rules.xml` and `data_extraction_rules.xml`.
- **Plaintext & Clipboard Protection:** Master passwords and decrypted secrets are never written to logs or unencrypted database columns. Copied secrets are marked sensitive on supported Android versions and automatically cleared after the configured clipboard timeout.
