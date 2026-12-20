package com.movn.mcode.v1.more.archive

import com.yugahashimoto.andcode.core.api.PermissionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ArchiveSupportTest {
    @Test
    fun `permission summary extracts a repeated single pattern`() {
        val bash =
            PermissionRequest(
                id = "p1",
                sessionId = "s1",
                permission = "bash: git status",
                patterns = listOf("bash"),
            )
        assertEquals(V1PermissionSummary("bash", listOf("bash: git status")), v1PermissionSummary(bash))

        val bare =
            PermissionRequest(
                id = "p2",
                sessionId = "s1",
                permission = "mcp_tool",
                patterns = listOf("mcp_tool"),
            )
        assertEquals(V1PermissionSummary("mcp_tool", emptyList()), v1PermissionSummary(bare))

        val multi =
            PermissionRequest(
                id = "p3",
                sessionId = "s1",
                permission = "edit",
                patterns = listOf("src/a.kt", "src/b.kt"),
            )
        assertEquals(
            V1PermissionSummary("edit", listOf("src/a.kt", "src/b.kt")),
            v1PermissionSummary(multi),
        )
    }

    @Test
    fun `highlight ranges find case-insensitive non-overlapping matches`() {
        assertEquals(listOf(0..4, 6..10, 18..22), v1HighlightRanges("Hello hello world HELLO", "hello"))
        assertEquals(emptyList<IntRange>(), v1HighlightRanges("abc", "  "))
        assertEquals(emptyList<IntRange>(), v1HighlightRanges("", "abc"))
        assertEquals(listOf(1..2), v1HighlightRanges("aaba", "ab"))
    }

    @Test
    fun `relative time buckets from elapsed time`() {
        assertEquals(V1RelativeTime.JustNow, v1RelativeTime(nowMillis = 100_000, timestampMillis = 100_000))
        assertEquals(V1RelativeTime.JustNow, v1RelativeTime(nowMillis = 100_000, timestampMillis = 200_000))
        assertEquals(V1RelativeTime.Minutes(5), v1RelativeTime(nowMillis = 5 * 60_000L + 10_000, timestampMillis = 0))
        assertEquals(V1RelativeTime.Hours(2), v1RelativeTime(nowMillis = 2 * 3_600_000L, timestampMillis = 0))
        assertEquals(V1RelativeTime.Days(3), v1RelativeTime(nowMillis = 3 * 86_400_000L, timestampMillis = 0))
        assertTrue(v1RelativeTime(86_400_000L, 0) is V1RelativeTime.Days)
    }
}
