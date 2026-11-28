package com.example.vaultx.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SealedBiometricBlob(
    val ivBase64: String,
    val ciphertextBase64: String,
)

interface DeviceKeyProtector {
    fun isKeystoreSupported(): Boolean
    fun getOrCreateBiometricEncryptCipher(requireBiometricAuth: Boolean): Cipher
    fun getBiometricDecryptCipher(ivBase64: String): Cipher
    fun sealDekWithCipher(dekBytes: ByteArray, cipher: Cipher): SealedBiometricBlob
    fun unsealDekWithCipher(ciphertextBase64: String, cipher: Cipher): ByteArray
    fun deleteBiometricKey()
}

class AndroidKeystoreKeyManager : DeviceKeyProtector {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "vaultx_biometric_kek_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }

    override fun isKeystoreSupported(): Boolean {
        return try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun getOrCreateBiometricEncryptCipher(requireBiometricAuth: Boolean): Cipher {
        val key = getOrCreateSecretKey(requireBiometricAuth)
        return try {
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, key)
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteBiometricKey()
            throw KeystoreProtectionException(
                "Device biometric enrollment changed. Please unlock with Master Password and re-enable biometrics.",
                e,
            )
        } catch (e: Exception) {
            throw KeystoreProtectionException("Failed to initialize Keystore encryption cipher.", e)
        }
    }

    override fun getBiometricDecryptCipher(ivBase64: String): Cipher {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw KeystoreProtectionException("Biometric key not found in Android Keystore.")

        val iv = AesGcmCipher.decodeBase64(ivBase64)
        return try {
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteBiometricKey()
            throw KeystoreProtectionException(
                "Biometric credentials changed on this device. Unlock with Master Password to re-enroll.",
                e,
            )
        } catch (e: Exception) {
            throw KeystoreProtectionException("Failed to initialize Keystore decryption cipher.", e)
        }
    }

    override fun sealDekWithCipher(dekBytes: ByteArray, cipher: Cipher): SealedBiometricBlob {
        val iv = cipher.iv ?: throw KeystoreProtectionException("Missing IV from Keystore cipher.")
        val sealed = cipher.doFinal(dekBytes)
        return SealedBiometricBlob(
            ivBase64 = AesGcmCipher.encodeBase64(iv),
            ciphertextBase64 = AesGcmCipher.encodeBase64(sealed),
        )
    }

    override fun unsealDekWithCipher(ciphertextBase64: String, cipher: Cipher): ByteArray {
        return try {
            val encrypted = AesGcmCipher.decodeBase64(ciphertextBase64)
            cipher.doFinal(encrypted)
        } catch (e: Exception) {
            throw KeystoreProtectionException("Failed to unwrap DEK with Android Keystore.", e)
        }
    }

    override fun deleteBiometricKey() {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        } catch (_: Exception) {
            // Safe cleanup ignore
        }
    }

    private fun getOrCreateSecretKey(requireBiometricAuth: Boolean): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setInvalidatedByBiometricEnrollment(true)

        if (requireBiometricAuth) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(-1)
            }
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }
}
