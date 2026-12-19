package com.yugahashimoto.andcode.runtime.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCodeGoUsageTest {
    @Test
    fun `parses rolling weekly and monthly meters into a single OpenCode Go group`() {
        val snapshot =
            OpenCodeGoUsage.parse(
                """
                {
                  "usage": {
                    "rolling": { "status": "ok", "percent": 30, "resetsAt": "2026-11-21T15:00:00.000Z" },
                    "weekly": { "status": "rate-limited", "percent": 100, "resetsAt": "2026-11-23T00:00:00.000Z" },
                    "monthly": { "status": "ok", "percent": 50, "resetsAt": "2026-12-01T00:00:00.000Z" }
                  }
                }
                """.trimIndent(),
                nowMs = 42L,
            )

        assertNotNull(snapshot)
        val group = snapshot!!.groups.single()
        assertEquals(OPENCODE_GO_PROVIDER_ID, group.id)
        assertEquals("OpenCode Go", group.label)
        assertEquals(30f, group.fiveHour?.usedPercent)
        assertEquals(100f, group.weekly?.usedPercent)
        assertEquals(50f, group.monthly?.usedPercent)
        assertEquals(1_795_273_200L, group.fiveHour?.resetsAtEpochSeconds ?: 0L)
        assertEquals(1_795_392_000L, group.weekly?.resetsAtEpochSeconds ?: 0L)
        assertEquals(1_796_083_200L, group.monthly?.resetsAtEpochSeconds ?: 0L)
        assertEquals(42L, snapshot.updatedAtMs)
    }

    @Test
    fun `rejects payloads without any meter`() {
        assertEquals(null, OpenCodeGoUsage.parse("""{"error":"nope"}"""))
        assertEquals(null, OpenCodeGoUsage.parse("not json"))
    }

    @Test
    fun `openCodeGoApiKey prefers a stored credential and falls back to the guest auth file`() {
        assertEquals("stored", openCodeGoApiKey(null, mapOf(OPENCODE_GO_PROVIDER_ID to "stored")))
        assertEquals("legacy", openCodeGoApiKey(null, mapOf("opencode" to "legacy")))
        val rootfs = java.nio.file.Files.createTempDirectory("auth").toFile()
        try {
            val file = java.io.File(rootfs, "root/.local/share/opencode/auth.json")
            file.parentFile.mkdirs()
            file.writeText("""{"opencode":{"type":"api","key":"from-file"}}""")
            assertEquals("from-file", openCodeGoApiKey(rootfs))
            assertTrue(openCodeGoApiKey(rootfs) == "from-file")
        } finally {
            rootfs.deleteRecursively()
        }
    }
}
