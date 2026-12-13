package com.coachingcenter.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

object Crypto {
    fun pbkdf2Hex(password: String, salt: String, iterations: Int): String {
        val spec = PBEKeySpec(password.toCharArray(), salt.toByteArray(Charsets.UTF_8), iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.toHex()
    }

    fun randomSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    fun hex(bytes: ByteArray) = bytes.toHex()
}
