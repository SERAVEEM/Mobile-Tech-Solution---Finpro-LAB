package com.concertx.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun hash_returnsSaltedSha256HexFormat() {
        val hashed = PasswordHasher.hash("concert123")
        val parts = hashed.split(':')

        assertEquals(2, parts.size)
        assertEquals(32, parts[0].length)
        assertEquals(64, parts[1].length)
        assertTrue(parts[0].matches(Regex("^[0-9a-f]{32}$")))
        assertTrue(parts[1].matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test
    fun hash_samePasswordGeneratesDifferentSalts() {
        val first = PasswordHasher.hash("secret123")
        val second = PasswordHasher.hash("secret123")

        assertNotEquals(first, second)
    }

    @Test
    fun verify_correctAndIncorrectPasswords() {
        val stored = PasswordHasher.hash("MyP@ssw0rd")

        assertTrue(PasswordHasher.verify("MyP@ssw0rd", stored))
        assertFalse(PasswordHasher.verify("wrongPassword", stored))
        assertFalse(PasswordHasher.verify("", stored))
    }

    @Test
    fun verify_emptyPasswordRoundTrip() {
        val stored = PasswordHasher.hash("")

        assertTrue(PasswordHasher.verify("", stored))
        assertFalse(PasswordHasher.verify("nonempty", stored))
    }

    @Test
    fun verify_malformedStoredValues_returnFalseSafely() {
        val malformedInputs = listOf(
            "",
            "no_colon_here",
            "part1:part2:part3",
            ":",
            "zzzz:1234",
            "0011:2233",
            "abc:def",
            "${"a".repeat(32)}:${"g".repeat(64)}"
        )

        for (stored in malformedInputs) {
            assertFalse("Expected false for malformed hash '$stored'", PasswordHasher.verify("secret", stored))
        }
    }
}
