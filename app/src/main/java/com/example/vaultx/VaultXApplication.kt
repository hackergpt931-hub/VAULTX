package com.example.vaultx

import android.app.Application
import com.example.vaultx.crypto.AndroidKeystoreKeyManager
import com.example.vaultx.data.backup.VaultBackupManager
import com.example.vaultx.data.local.VaultDatabase
import com.example.vaultx.data.local.VaultPreferencesDataStore
import com.example.vaultx.data.repository.VaultRepository
import com.example.vaultx.data.sync.ZeroKnowledgeSyncManager
import com.example.vaultx.security.ClipboardSecurityManager
import com.example.vaultx.security.SessionSecurityManager
import com.squareup.moshi.Moshi

class VaultXContainer(application: Application) {
    val moshi: Moshi = Moshi.Builder().build()
    val database: VaultDatabase = VaultDatabase.getInstance(application)
    val preferences: VaultPreferencesDataStore = VaultPreferencesDataStore(application)
    val keyProtector = AndroidKeystoreKeyManager()
    val vaultRepository = VaultRepository(database, keyProtector, moshi)
    val backupManager = VaultBackupManager(moshi)
    val clipboardManager = ClipboardSecurityManager(application)
    val sessionManager = SessionSecurityManager(
        context = application,
        onLockTriggered = { vaultRepository.lockVault() },
    )
    val syncManager = ZeroKnowledgeSyncManager(
        context = application,
        database = database,
        repository = vaultRepository,
        preferences = preferences,
        moshi = moshi,
    )
}

class VaultXApplication : Application() {
    lateinit var container: VaultXContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = VaultXContainer(this)
        container.sessionManager.startMonitoring()
    }
}
