package com.example.data

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cryptographic helper for optional App Lock / Hidden Apps 4-digit PIN.
 * Stores only salted SHA-256 hashes (never plaintext PINs) using constant-time comparison.
 */
@Singleton
class SecurityHelper @Inject constructor() {

    private val secureRandom = SecureRandom()

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        // Multiple rounds for basic brute-force resistance
        var result = digest.digest(pin.toByteArray(Charsets.UTF_8))
        repeat(2048) {
            digest.reset()
            digest.update(salt)
            result = digest.digest(result)
        }
        return Base64.encodeToString(result, Base64.NO_WRAP)
    }

    fun verifyPin(inputPin: String, expectedHash: String, saltBase64: String): Boolean {
        val computed = hashPin(inputPin, saltBase64)
        return MessageDigest.isEqual(
            computed.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }
}
