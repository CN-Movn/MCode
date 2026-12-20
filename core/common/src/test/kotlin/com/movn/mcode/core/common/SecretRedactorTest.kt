package com.movn.mcode.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactorTest {
    @Test
    fun `pairing urls are redacted while keeping the scheme readable`() {
        val raw = """{"url":"orca://pair?code=eyJ2IjoyLCJkZXZpY2VUb2tlbiI6ImFiYyJ9"}"""
        val redacted = SecretRedactor.redact(raw)
        assertEquals("""{"url":"orca://pair?code=<redacted>"}""", redacted)
    }

    @Test
    fun `json token fields are redacted`() {
        val raw = """{"deviceToken":"abc123","name":"iPhone"}"""
        assertEquals("""{"deviceToken":"<redacted>","name":"iPhone"}""", SecretRedactor.redact(raw))
    }

    @Test
    fun `authorization headers and query tokens are redacted`() {
        val raw = "Authorization: Bearer supersecrettoken123\nhttps://example.test/cb?code=123456&state=ok"
        val redacted = SecretRedactor.redact(raw)
        assertFalse(redacted.contains("supersecrettoken123"))
        assertFalse(redacted.contains("123456"))
        assertTrue(redacted.contains("state=ok"))
    }

    @Test
    fun `ordinary log lines remain unchanged`() {
        val raw = "orcad is bound to 127.0.0.1 (local only). nodeVersion=24.22.3"
        assertEquals(raw, SecretRedactor.redact(raw))
        assertFalse(SecretRedactor.containsLikelySecret(raw))
    }

    @Test
    fun `detects likely secret leaks`() {
        assertTrue(SecretRedactor.containsLikelySecret("see orca://pair?code=abc"))
        assertTrue(SecretRedactor.containsLikelySecret("Authorization: Bearer abcdefghijklmnop"))
        assertFalse(SecretRedactor.containsLikelySecret("status.get ok runtimeId=abc"))
    }
}
