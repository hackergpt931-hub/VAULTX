package com.example.vaultx.crypto

import java.util.Arrays

data class KdfParams(
    val memoryKiB: Int = STANDARD_MEMORY_KIB,
    val iterations: Int = STANDARD_ITERATIONS,
    val parallelism: Int = STANDARD_PARALLELISM,
    val hashLengthBytes: Int = KEY_LENGTH_BYTES,
) {
    companion object {
        const val KEY_LENGTH_BYTES = 32
        const val STANDARD_MEMORY_KIB = 16384 // 16 MiB calibrated for mobile responsiveness
        const val STANDARD_ITERATIONS = 2
        const val STANDARD_PARALLELISM = 1

        const val HIGH_MEMORY_KIB = 32768 // 32 MiB high-security preset
        const val HIGH_ITERATIONS = 3
        const val HIGH_PARALLELISM = 1

        val STANDARD = KdfParams(STANDARD_MEMORY_KIB, STANDARD_ITERATIONS, STANDARD_PARALLELISM, KEY_LENGTH_BYTES)
        val HIGH_SECURITY = KdfParams(HIGH_MEMORY_KIB, HIGH_ITERATIONS, HIGH_PARALLELISM, KEY_LENGTH_BYTES)
    }
}

sealed class VaultCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

class InvalidMasterPasswordException(message: String = "Master password verification failed.") :
    VaultCryptoException(message)

class InvalidRecoveryKeyException(message: String = "Recovery key verification failed.") :
    VaultCryptoException(message)

class CorruptedVaultDataException(message: String = "Vault data failed authentication or integrity verification.", cause: Throwable? = null) :
    VaultCryptoException(message, cause)

class BackupIntegrityException(message: String = "Backup file is corrupted, tampered, or incompatible.", cause: Throwable? = null) :
    VaultCryptoException(message, cause)

class KeystoreProtectionException(message: String, cause: Throwable? = null) :
    VaultCryptoException(message, cause)

/**
 * Holds the active 256-bit Data Encryption Key (DEK) in memory only while the vault is unlocked.
 * Call [zeroize] immediately on vault lock.
 */
class ActiveVaultKey(
    dekBytes: ByteArray,
    val keyVersion: Int,
) {
    private val keyMaterial: ByteArray = dekBytes.copyOf()
    @Volatile
    private var wiped = false

    fun unsafeBytes(): ByteArray {
        check(!wiped) { "Vault key has already been zeroized." }
        return keyMaterial
    }

    fun isActive(): Boolean = !wiped

    fun zeroize() {
        wiped = true
        Arrays.fill(keyMaterial, 0.toByte())
    }
}
