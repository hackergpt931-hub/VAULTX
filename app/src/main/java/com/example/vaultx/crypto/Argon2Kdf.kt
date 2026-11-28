package com.example.vaultx.crypto

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.HKDFParameters
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Arrays

object Argon2Kdf {

    private val secureRandom = SecureRandom()

    fun generateSalt(lengthBytes: Int = 16): ByteArray {
        require(lengthBytes >= 16) { "Salt must be at least 16 bytes." }
        return ByteArray(lengthBytes).also { secureRandom.nextBytes(it) }
    }

    fun generateKey256(): ByteArray {
        return ByteArray(KdfParams.KEY_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
    }

    /**
     * Derives a 256-bit key using Argon2id (RFC 9106) and securely wipes intermediate UTF-8 password bytes.
     */
    fun deriveKey(
        passwordChars: CharArray,
        salt: ByteArray,
        params: KdfParams = KdfParams.STANDARD,
    ): ByteArray {
        require(salt.size >= 16) { "Argon2id salt must be at least 16 bytes." }
        require(params.memoryKiB >= 4096) { "Argon2id memory parameter too low." }
        require(params.iterations >= 1) { "Argon2id iterations must be >= 1." }

        val byteBuffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(passwordChars))
        val passwordBytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(passwordBytes)
        if (byteBuffer.hasArray()) {
            Arrays.fill(byteBuffer.array(), 0.toByte())
        }

        return try {
            val argon2Params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryAsKB(params.memoryKiB)
                .withIterations(params.iterations)
                .withParallelism(params.parallelism)
                .build()

            val generator = Argon2BytesGenerator()
            generator.init(argon2Params)
            val output = ByteArray(params.hashLengthBytes)
            generator.generateBytes(passwordBytes, output, 0, output.size)
            output
        } finally {
            Arrays.fill(passwordBytes, 0.toByte())
        }
    }

    /**
     * Derives domain-separated subkeys (e.g. zero-knowledge sync key, verification digest) via HKDF-SHA256.
     */
    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        outputLength: Int = 32,
    ): ByteArray {
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        hkdf.init(HKDFParameters(ikm, salt, info))
        val output = ByteArray(outputLength)
        hkdf.generateBytes(output, 0, outputLength)
        return output
    }
}
