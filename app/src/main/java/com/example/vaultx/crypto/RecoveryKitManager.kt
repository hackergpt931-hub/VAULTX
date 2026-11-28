package com.example.vaultx.crypto

import java.security.SecureRandom

object RecoveryKitManager {

    // Crockford-inspired unambiguous uppercase alphabet (no 0/O, 1/I/L)
    private const val RECOVERY_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private val secureRandom = SecureRandom()

    /**
     * Generates a 32-character grouped recovery key (~160 bits of entropy) formatted as VX-XXXX-...
     */
    fun generateRecoveryKey(): String {
        val chars = CharArray(32) {
            RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)]
        }
        val grouped = String(chars).chunked(4).joinToString("-")
        return "VX-$grouped"
    }

    fun normalizeRecoveryKey(input: String): CharArray {
        val cleaned = input.trim()
            .uppercase()
            .replace("-", "")
            .replace(" ", "")
            .removePrefix("VX")
        return cleaned.toCharArray()
    }

    fun formatRecoveryKitDocument(
        vaultId: String,
        recoveryKey: String,
        createdDateFormatted: String,
    ): String {
        return buildString {
            appendLine("====================================================")
            appendLine("           VAULTX EMERGENCY RECOVERY KIT            ")
            appendLine("====================================================")
            appendLine()
            appendLine("Vault ID    : $vaultId")
            appendLine("Created On  : $createdDateFormatted")
            appendLine("KDF         : Argon2id + AES-256-GCM")
            appendLine()
            appendLine("RECOVERY KEY:")
            appendLine("  $recoveryKey")
            appendLine()
            appendLine("IMPORTANT SECURITY GUIDANCE:")
            appendLine("1. This key can unlock your VAULTX data if you forget")
            appendLine("   your Master Password.")
            appendLine("2. Anyone with access to BOTH your vault file/device")
            appendLine("   and this Recovery Key can decrypt your vault.")
            appendLine("3. Store this printed or offline document in a physical")
            appendLine("   safe, separate from your device.")
            appendLine("4. If you lose BOTH your Master Password and this")
            appendLine("   Recovery Key (and have no encrypted backup), your")
            appendLine("   vault data cannot be recovered by anyone.")
            appendLine("====================================================")
        }
    }
}
