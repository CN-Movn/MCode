package com.movn.mcode.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactorTest {
    @Test
    fun `query tokens in urls are redacted while keeping the rest readable`() {
        val raw = """{"url":"https://example.test/pair?code=eyJ2IjoyLCJkZXZpY2VUb2tlbiI6ImFiYyJ9"}"""
        val redacted = SecretRedactor.redact(raw)
        assertEquals("""{"url":"https://example.test/pair?code=<redacted>"}""", redacted)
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
    fun `basic authorization is redacted and detected`() {
        val raw = "Authorization: Basic dXNlcjpwYXNzd29yZA=="
        val redacted = SecretRedactor.redact(raw)
        assertEquals("Authorization: <redacted>", redacted)
        assertFalse(redacted.contains("dXNlcjpwYXNzd29yZA=="))
        assertTrue(SecretRedactor.containsLikelySecret(raw))
    }

    @Test
    fun `key value secret assignments are redacted and detected`() {
        val raw = "api_key=super-secret-value\npassword: hunter2"
        val redacted = SecretRedactor.redact(raw)
        assertEquals("api_key=<redacted>\npassword: <redacted>", redacted)
        assertFalse(redacted.contains("super-secret-value"))
        assertFalse(redacted.contains("hunter2"))
        assertTrue(SecretRedactor.containsLikelySecret(raw))
    }

    @Test
    fun `ordinary log lines remain unchanged`() {
        val raw = "runtime host is bound to 127.0.0.1 (local only). nodeVersion=24.22.3"
        assertEquals(raw, SecretRedactor.redact(raw))
        assertFalse(SecretRedactor.containsLikelySecret(raw))
    }

    @Test
    fun `detects likely secret leaks`() {
        assertTrue(SecretRedactor.containsLikelySecret("see https://example.test/pair?code=abc"))
        assertTrue(SecretRedactor.containsLikelySecret("Authorization: Bearer abcdefghijklmnop"))
        assertFalse(SecretRedactor.containsLikelySecret("status.get ok runtimeId=abc"))
    }
}
