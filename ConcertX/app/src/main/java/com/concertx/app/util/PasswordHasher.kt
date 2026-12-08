package com.concertx.app.util

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Salted SHA-256 password hashing utility storing hashes in `"saltHex:hashHex"` format.
 */
object PasswordHasher {

    private const val SALT_BYTES = 16
    private const val HASH_BYTES = 32
    private const val HASH_ALGORITHM = "SHA-256"
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val secureRandom = SecureRandom()

    /**
     * Generates a random 16-byte salt and returns `"saltHex:hashHex"` for [password].
     */
    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val digest = computeDigest(salt, password)
        return "${toHex(salt)}:${toHex(digest)}"
    }

    /**
     * Verifies [password] against a [stored] `"saltHex:hashHex"` string in constant time.
     * Returns `false` if [stored] is malformed.
     */
    fun verify(password: String, stored: String): Boolean {
        val parts = stored.split(':')
        if (parts.size != 2) return false

        val salt = hexToBytes(parts[0]) ?: return false
        val expectedHash = hexToBytes(parts[1]) ?: return false
        if (salt.size != SALT_BYTES || expectedHash.size != HASH_BYTES) return false

        val actualHash = computeDigest(salt, password)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun computeDigest(salt: ByteArray, password: String): ByteArray {
        val md = MessageDigest.getInstance(HASH_ALGORITHM)
        md.update(salt)
        return md.digest(password.toByteArray(Charsets.UTF_8))
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val high = hex[i * 2].digitToIntOrNull(16) ?: return null
            val low = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            result[i] = ((high shl 4) or low).toByte()
        }
        return result
    }
}
