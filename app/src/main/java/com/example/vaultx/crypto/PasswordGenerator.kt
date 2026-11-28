package com.example.vaultx.crypto

import java.security.SecureRandom
import kotlin.math.log2

data class PasswordGenOptions(
    val length: Int = 20,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false,
    val customCharset: String = "",
)

enum class PasswordStrengthLabel(val displayName: String) {
    CRITICAL("Very Weak"),
    WEAK("Weak"),
    FAIR("Fair"),
    STRONG("Strong"),
    VERY_STRONG("Very Strong"),
}

data class PasswordStrengthResult(
    val score: Int, // 0..4
    val entropyBits: Double,
    val label: PasswordStrengthLabel,
    val warnings: List<String>,
)

object PasswordGenerator {

    private const val UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWERCASE = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}|;:,.<>?/~"
    private val AMBIGUOUS_CHARS = setOf('0', 'O', 'o', '1', 'l', 'I', '|')

    private val secureRandom = SecureRandom()

    fun generate(options: PasswordGenOptions): String {
        val length = options.length.coerceIn(4, 128)
        val filterAmbiguous: (String) -> String = { source ->
            if (options.excludeAmbiguous) source.filterNot { it in AMBIGUOUS_CHARS } else source
        }

        val pools = mutableListOf<String>()
        if (options.customCharset.isNotBlank()) {
            val cleanedCustom = filterAmbiguous(options.customCharset).toCharArray().distinct().joinToString("")
            if (cleanedCustom.isNotEmpty()) {
                pools.add(cleanedCustom)
            }
        } else {
            if (options.includeUppercase) pools.add(filterAmbiguous(UPPERCASE))
            if (options.includeLowercase) pools.add(filterAmbiguous(LOWERCASE))
            if (options.includeDigits) pools.add(filterAmbiguous(DIGITS))
            if (options.includeSymbols) pools.add(filterAmbiguous(SYMBOLS))
        }

        val nonEmptyPools = pools.filter { it.isNotEmpty() }
        require(nonEmptyPools.isNotEmpty()) { "At least one character set must be enabled." }

        val combinedPool = nonEmptyPools.joinToString("").toCharArray().distinct().joinToString("")
        val result = CharArray(length)

        var idx = 0
        if (length >= nonEmptyPools.size) {
            for (pool in nonEmptyPools) {
                result[idx++] = pool[secureRandom.nextInt(pool.length)]
            }
        }

        while (idx < length) {
            result[idx++] = combinedPool[secureRandom.nextInt(combinedPool.length)]
        }

        // Fisher-Yates shuffle using SecureRandom
        for (i in result.size - 1 downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }

        return String(result)
    }

    fun analyzeStrength(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                score = 0,
                entropyBits = 0.0,
                label = PasswordStrengthLabel.CRITICAL,
                warnings = listOf("Password is empty."),
            )
        }

        val warnings = mutableListOf<String>()
        var poolSize = 0
        if (password.any { it in 'a'..'z' }) poolSize += 26
        if (password.any { it in 'A'..'Z' }) poolSize += 26
        if (password.any { it in '0'..'9' }) poolSize += 10
        if (password.any { !it.isLetterOrDigit() }) poolSize += 32

        if (poolSize == 0) poolSize = 26

        val uniqueChars = password.toSet().size
        val rawEntropy = password.length * log2(poolSize.toDouble())
        val uniquenessFactor = (uniqueChars.toDouble() / password.length.toDouble()).coerceIn(0.35, 1.0)
        var effectiveEntropy = rawEntropy * uniquenessFactor

        if (password.length < 12) {
            warnings.add("Use at least 12 characters for stronger protection.")
            effectiveEntropy *= 0.85
        }
        if (hasSequentialRun(password)) {
            warnings.add("Avoid sequential patterns such as 1234 or abcd.")
            effectiveEntropy -= 12.0
        }
        if (hasRepeatedRun(password)) {
            warnings.add("Avoid repeating the same character consecutively.")
            effectiveEntropy -= 10.0
        }
        if (password.length >= 8 && uniqueChars <= 4) {
            warnings.add("Very low character variety.")
        }

        effectiveEntropy = effectiveEntropy.coerceAtLeast(0.0)

        val (score, label) = when {
            effectiveEntropy < 35.0 || password.length < 8 -> 0 to PasswordStrengthLabel.CRITICAL
            effectiveEntropy < 52.0 -> 1 to PasswordStrengthLabel.WEAK
            effectiveEntropy < 70.0 -> 2 to PasswordStrengthLabel.FAIR
            effectiveEntropy < 95.0 -> 3 to PasswordStrengthLabel.STRONG
            else -> 4 to PasswordStrengthLabel.VERY_STRONG
        }

        return PasswordStrengthResult(
            score = score,
            entropyBits = effectiveEntropy,
            label = label,
            warnings = warnings,
        )
    }

    private fun hasRepeatedRun(password: String): Boolean {
        if (password.length < 3) return false
        for (i in 0..password.length - 3) {
            if (password[i] == password[i + 1] && password[i + 1] == password[i + 2]) {
                return true
            }
        }
        return false
    }

    private fun hasSequentialRun(password: String): Boolean {
        if (password.length < 4) return false
        val lower = password.lowercase()
        for (i in 0..lower.length - 4) {
            val c0 = lower[i].code
            val c1 = lower[i + 1].code
            val c2 = lower[i + 2].code
            val c3 = lower[i + 3].code
            if ((c1 == c0 + 1 && c2 == c1 + 1 && c3 == c2 + 1) ||
                (c1 == c0 - 1 && c2 == c1 - 1 && c3 == c2 - 1)
            ) {
                return true
            }
        }
        return false
    }
}
