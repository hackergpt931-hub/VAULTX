package com.example.vaultx.data.sync

import android.content.Context
import com.example.vaultx.crypto.AesGcmCipher
import com.example.vaultx.data.backup.RestoreMode
import com.example.vaultx.data.backup.SyncEnvelope
import com.example.vaultx.data.backup.VaultBackupCategoryDto
import com.example.vaultx.data.backup.VaultBackupEntryDto
import com.example.vaultx.data.backup.VaultBackupFolderDto
import com.example.vaultx.data.backup.VaultSnapshotPayload
import com.example.vaultx.data.local.SyncMetadataEntity
import com.example.vaultx.data.local.VaultDatabase
import com.example.vaultx.data.local.VaultPreferencesDataStore
import com.example.vaultx.data.repository.VaultRepository
import com.example.vaultx.domain.model.SyncStatusInfo
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Arrays
import java.util.UUID
import java.util.concurrent.TimeUnit

class ZeroKnowledgeSyncManager(
    private val context: Context,
    private val database: VaultDatabase,
    private val repository: VaultRepository,
    private val preferences: VaultPreferencesDataStore,
    private val moshi: Moshi = Moshi.Builder().build(),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val envelopeAdapter = moshi.adapter(SyncEnvelope::class.java)
    private val snapshotAdapter = moshi.adapter(VaultSnapshotPayload::class.java)

    private val _syncStatus = MutableStateFlow(SyncStatusInfo())
    val syncStatus: StateFlow<SyncStatusInfo> = _syncStatus.asStateFlow()

    suspend fun refreshStatus() {
        val settings = preferences.settingsFlow.first()
        val meta = ensureDeviceMetadata()
        _syncStatus.value = _syncStatus.value.copy(
            syncEnabled = settings.syncEnabled,
            endpointUrl = settings.syncEndpointUrl,
            deviceId = meta.deviceId,
            lastSyncTimestamp = meta.lastSyncAt,
            lastServerVersion = meta.lastServerVersion,
            lastError = meta.lastError,
            lastResultMessage = meta.lastResultMessage,
        )
    }

    /**
     * Prepares an encrypted outbox envelope while the vault is unlocked so background WorkManager
     * can push already-encrypted ciphertext without holding plaintext keys or Master Password.
     */
    suspend fun stageEncryptedOutboxEnvelope(): Boolean = withContext(Dispatchers.IO) {
        val syncKey = repository.deriveSyncKey() ?: return@withContext false
        return@withContext try {
            val meta = ensureDeviceMetadata()
            val vaultId = repository.activeVaultId.value
            val now = System.currentTimeMillis()
            val nextVersion = meta.lastServerVersion + 1L
            val snapshot = buildSnapshot(vaultId, now)
            val snapshotBytes = snapshotAdapter.toJson(snapshot).toByteArray(StandardCharsets.UTF_8)
            val sha256 = AesGcmCipher.sha256Hex(snapshotBytes)
            val aad = "zk_sync:$vaultId:$nextVersion"
            val encrypted = AesGcmCipher.encryptBytes(snapshotBytes, syncKey, 1, aad)

            val envelope = SyncEnvelope(
                envelopeVersion = 1,
                vaultId = vaultId,
                deviceId = meta.deviceId,
                syncVersion = nextVersion,
                updatedAt = now,
                encryptedSnapshot = encrypted,
                payloadSha256Hex = sha256,
            )
            outboxFile().writeText(envelopeAdapter.toJson(envelope))
            true
        } finally {
            Arrays.fill(syncKey, 0.toByte())
        }
    }

    suspend fun syncNow(): Result<String> = withContext(Dispatchers.IO) {
        val settings = preferences.settingsFlow.first()
        if (!settings.syncEnabled) {
            return@withContext Result.failure(IllegalStateException("Cloud sync is disabled."))
        }
        val endpoint = settings.syncEndpointUrl.trim()
        if (!endpoint.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Sync endpoint must use HTTPS."))
        }

        val syncKey = repository.deriveSyncKey()
            ?: return@withContext Result.failure(IllegalStateException("Unlock the vault before running full sync."))

        _syncStatus.value = _syncStatus.value.copy(isSyncing = true, lastError = null)
        val meta = ensureDeviceMetadata()
        val vaultId = repository.activeVaultId.value

        return@withContext try {
            val remoteEnvelope = fetchRemoteEnvelope(endpoint, settings.syncAuthHeader)
            var mergedMessage = "Uploaded encrypted vault snapshot"
            var nextVersion = (remoteEnvelope?.syncVersion ?: meta.lastServerVersion) + 1L

            if (remoteEnvelope != null && remoteEnvelope.vaultId == vaultId &&
                remoteEnvelope.syncVersion > meta.lastServerVersion
            ) {
                val decryptedRemote = decryptEnvelope(remoteEnvelope, syncKey)
                val summary = repository.applyRestoredSnapshot(decryptedRemote, RestoreMode.MERGE)
                mergedMessage =
                    "Merged remote v${remoteEnvelope.syncVersion} (+${summary.addedCount} added, ${summary.updatedCount} updated)"
                nextVersion = remoteEnvelope.syncVersion + 1L
            }

            val now = System.currentTimeMillis()
            val localSnapshot = buildSnapshot(vaultId, now)
            val snapshotBytes = snapshotAdapter.toJson(localSnapshot).toByteArray(StandardCharsets.UTF_8)
            val sha256 = AesGcmCipher.sha256Hex(snapshotBytes)
            val aad = "zk_sync:$vaultId:$nextVersion"
            val encryptedPayload = AesGcmCipher.encryptBytes(snapshotBytes, syncKey, 1, aad)

            val uploadEnvelope = SyncEnvelope(
                envelopeVersion = 1,
                vaultId = vaultId,
                deviceId = meta.deviceId,
                syncVersion = nextVersion,
                updatedAt = now,
                encryptedSnapshot = encryptedPayload,
                payloadSha256Hex = sha256,
            )

            uploadEnvelope(endpoint, settings.syncAuthHeader, uploadEnvelope)
            outboxFile().delete()

            val updatedMeta = meta.copy(
                lastSyncAt = now,
                lastServerVersion = nextVersion,
                lastError = null,
                lastResultMessage = "$mergedMessage -> v$nextVersion",
            )
            database.syncMetadataDao().upsertSyncMetadata(updatedMeta)
            _syncStatus.value = SyncStatusInfo(
                isSyncing = false,
                syncEnabled = settings.syncEnabled,
                endpointUrl = endpoint,
                deviceId = meta.deviceId,
                lastSyncTimestamp = now,
                lastServerVersion = nextVersion,
                lastError = null,
                lastResultMessage = updatedMeta.lastResultMessage,
            )
            Result.success(updatedMeta.lastResultMessage ?: "Synced")
        } catch (e: Exception) {
            val msg = e.message ?: "Sync failed"
            val failedMeta = meta.copy(lastError = msg)
            database.syncMetadataDao().upsertSyncMetadata(failedMeta)
            _syncStatus.value = _syncStatus.value.copy(isSyncing = false, lastError = msg)
            Result.failure(e)
        } finally {
            Arrays.fill(syncKey, 0.toByte())
        }
    }

    /**
     * Used by background WorkManager when the vault may be locked: uploads only already-encrypted
     * outbox ciphertext staged while unlocked, never touching plaintext or keys.
     */
    suspend fun pushStagedOutboxIfAvailable(): Result<String> = withContext(Dispatchers.IO) {
        val settings = preferences.settingsFlow.first()
        if (!settings.syncEnabled || !settings.syncEndpointUrl.startsWith("https://")) {
            return@withContext Result.success("Sync skipped (disabled or unconfigured)")
        }
        if (repository.isUnlocked()) {
            return@withContext syncNow()
        }
        val outbox = outboxFile()
        if (!outbox.exists()) {
            return@withContext Result.success("No pending encrypted outbox")
        }
        val rawJson = outbox.readText()
        val envelope = envelopeAdapter.fromJson(rawJson)
            ?: return@withContext Result.failure(IllegalStateException("Invalid staged outbox envelope"))
        return@withContext try {
            uploadEnvelope(settings.syncEndpointUrl, settings.syncAuthHeader, envelope)
            outbox.delete()
            val meta = ensureDeviceMetadata()
            database.syncMetadataDao().upsertSyncMetadata(
                meta.copy(
                    lastSyncAt = System.currentTimeMillis(),
                    lastServerVersion = envelope.syncVersion,
                    lastError = null,
                    lastResultMessage = "Background uploaded encrypted v${envelope.syncVersion}",
                ),
            )
            Result.success("Uploaded staged encrypted envelope")
        } catch (e: Exception) {
            val meta = ensureDeviceMetadata()
            database.syncMetadataDao().upsertSyncMetadata(meta.copy(lastError = e.message))
            Result.failure(e)
        }
    }

    private fun decryptEnvelope(envelope: SyncEnvelope, syncKey: ByteArray): VaultSnapshotPayload {
        val aad = "zk_sync:${envelope.vaultId}:${envelope.syncVersion}"
        val (_, decryptedBytes) = AesGcmCipher.decryptBytes(
            payload = envelope.encryptedSnapshot,
            keyBytes = syncKey,
            expectedAad = aad,
        )
        val sha = AesGcmCipher.sha256Hex(decryptedBytes)
        require(sha.equals(envelope.payloadSha256Hex, ignoreCase = true)) {
            "Remote sync payload integrity check failed."
        }
        val json = String(decryptedBytes, StandardCharsets.UTF_8)
        return snapshotAdapter.fromJson(json)
            ?: error("Malformed decrypted remote sync payload.")
    }

    private fun fetchRemoteEnvelope(endpoint: String, authHeader: String): SyncEnvelope? {
        val reqBuilder = Request.Builder().url(endpoint).get()
        if (authHeader.isNotBlank()) reqBuilder.header("Authorization", authHeader)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) error("Remote fetch failed with HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return envelopeAdapter.fromJson(body)
        }
    }

    private fun uploadEnvelope(endpoint: String, authHeader: String, envelope: SyncEnvelope) {
        val json = envelopeAdapter.toJson(envelope)
        val reqBody = json.toRequestBody("application/json; charset=utf-8".toMediaType())
        val reqBuilder = Request.Builder().url(endpoint).put(reqBody)
        if (authHeader.isNotBlank()) reqBuilder.header("Authorization", authHeader)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Remote upload failed with HTTP ${resp.code}")
            }
        }
    }

    private fun buildSnapshot(vaultId: String, now: Long): VaultSnapshotPayload {
        return VaultSnapshotPayload(
            snapshotVersion = 1,
            vaultId = vaultId,
            exportedAt = now,
            entries = repository.entries.value.map {
                VaultBackupEntryDto(
                    id = it.id,
                    categoryId = it.categoryId,
                    folderId = it.folderId,
                    isFavorite = it.isFavorite,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    lastAccessedAt = it.lastAccessedAt,
                    syncVersion = it.syncVersion,
                    payload = it.payload,
                )
            },
            folders = repository.folders.value.map {
                VaultBackupFolderDto(it.id, it.name, it.createdAt, it.updatedAt)
            },
            customCategories = repository.customCategories.value.map {
                VaultBackupCategoryDto(it.id, it.name, it.createdAt)
            },
        )
    }

    private suspend fun ensureDeviceMetadata(): SyncMetadataEntity {
        val existing = database.syncMetadataDao().getSyncMetadata()
        if (existing != null) return existing
        val created = SyncMetadataEntity(id = 1, deviceId = UUID.randomUUID().toString())
        database.syncMetadataDao().upsertSyncMetadata(created)
        return created
    }

    private fun outboxFile(): File {
        return File(context.applicationContext.filesDir, "zk_sync_outbox.json")
    }
}
