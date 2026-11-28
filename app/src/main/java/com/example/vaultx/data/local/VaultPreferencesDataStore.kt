package com.example.vaultx.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "vaultx_settings")

data class VaultSettings(
    val autoLockTimeoutSeconds: Int = 120,
    val lockOnScreenOff: Boolean = true,
    val clipboardClearSeconds: Int = 30,
    val flagSecureEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicColorEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val lastBackupTimestamp: Long? = null,
    val onboardingCompleted: Boolean = false,
    val syncEnabled: Boolean = false,
    val syncEndpointUrl: String = "",
    val syncAuthHeader: String = "",
    val syncIntervalHours: Int = 6,
)

class VaultPreferencesDataStore(context: Context) {

    private val dataStore = context.applicationContext.vaultPrefsDataStore

    private object Keys {
        val AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        val LOCK_ON_SCREEN_OFF = booleanPreferencesKey("lock_on_screen_off")
        val CLIPBOARD_CLEAR_SECONDS = intPreferencesKey("clipboard_clear_seconds")
        val FLAG_SECURE_ENABLED = booleanPreferencesKey("flag_secure_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val LAST_BACKUP_TIMESTAMP = longPreferencesKey("last_backup_timestamp")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val SYNC_ENDPOINT_URL = stringPreferencesKey("sync_endpoint_url")
        val SYNC_AUTH_HEADER = stringPreferencesKey("sync_auth_header")
        val SYNC_INTERVAL_HOURS = intPreferencesKey("sync_interval_hours")
    }

    val settingsFlow: Flow<VaultSettings> = dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name
        val themeMode = runCatching { AppThemeMode.valueOf(themeStr) }.getOrDefault(AppThemeMode.DARK)
        VaultSettings(
            autoLockTimeoutSeconds = prefs[Keys.AUTO_LOCK_SECONDS] ?: 120,
            lockOnScreenOff = prefs[Keys.LOCK_ON_SCREEN_OFF] ?: true,
            clipboardClearSeconds = prefs[Keys.CLIPBOARD_CLEAR_SECONDS] ?: 30,
            flagSecureEnabled = prefs[Keys.FLAG_SECURE_ENABLED] ?: true,
            themeMode = themeMode,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TIMESTAMP],
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            syncEnabled = prefs[Keys.SYNC_ENABLED] ?: false,
            syncEndpointUrl = prefs[Keys.SYNC_ENDPOINT_URL] ?: "",
            syncAuthHeader = prefs[Keys.SYNC_AUTH_HEADER] ?: "",
            syncIntervalHours = prefs[Keys.SYNC_INTERVAL_HOURS] ?: 6,
        )
    }

    suspend fun setAutoLockTimeout(seconds: Int) {
        dataStore.edit { it[Keys.AUTO_LOCK_SECONDS] = seconds }
    }

    suspend fun setLockOnScreenOff(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCK_ON_SCREEN_OFF] = enabled }
    }

    suspend fun setClipboardClearSeconds(seconds: Int) {
        dataStore.edit { it[Keys.CLIPBOARD_CLEAR_SECONDS] = seconds }
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.FLAG_SECURE_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setLastBackupTimestamp(timestamp: Long) {
        dataStore.edit { it[Keys.LAST_BACKUP_TIMESTAMP] = timestamp }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun updateSyncConfig(
        enabled: Boolean,
        endpointUrl: String,
        authHeader: String,
        intervalHours: Int,
    ) {
        dataStore.edit {
            it[Keys.SYNC_ENABLED] = enabled
            it[Keys.SYNC_ENDPOINT_URL] = endpointUrl.trim()
            it[Keys.SYNC_AUTH_HEADER] = authHeader.trim()
            it[Keys.SYNC_INTERVAL_HOURS] = intervalHours.coerceIn(1, 24)
        }
    }
}
