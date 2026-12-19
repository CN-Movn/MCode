package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Placement rules for per-turn change/delivery cards in the conversation timeline. */
class TurnArtifactsTimelineTest {
    @Test
    fun `cards render right after the footer of their anchored turn`() {
        val messages =
            listOf(
                user("u1", 10L),
                assistant("a1", 20L, completedAt = 30L),
                user("u2", 40L),
                assistant("a2", 50L, completedAt = 60L),
            )
        val first = record("turn-1", groupMessageId = "a1", completedAt = 30L, userTurnIndex = 1)
        val second = record("turn-2", groupMessageId = "a2", completedAt = 60L, userTurnIndex = 2)

        val timeline = groupConversationTimeline(messages, listOf(first, second))

        assertEquals(
            listOf(
                "user:u1",
                "body:a1-body",
                "footer:a1",
                "artifacts:turn-1",
                "user:u2",
                "body:a2-body",
                "footer:a2",
                "artifacts:turn-2",
            ),
            timeline.map { it.id },
        )
    }

    @Test
    fun `a turn with only changes still gets one card group and empty records never render`() {
        val messages = listOf(user("u1", 10L), assistant("a1", 20L, completedAt = 30L))
        val changesOnly =
            TurnArtifactsRecord(
                runtimeId = "local",
                sessionId = "s1",
                turnKey = "turn-1",
                groupMessageId = "a1",
                userTurnIndex = 1,
                startedAt = 10L,
                completedAt = 30L,
                changedFiles = listOf(TurnFileChange("src/A.kt", "src/A.kt", FileChangeKind.MODIFIED, 1, 0)),
            )
        val empty =
            TurnArtifactsRecord(
                runtimeId = "local",
                sessionId = "s1",
                turnKey = "turn-empty",
                groupMessageId = "a1",
                userTurnIndex = 1,
                startedAt = 10L,
                completedAt = 30L,
            )

        val timeline = groupConversationTimeline(messages, listOf(changesOnly, empty))

        val artifactEntries = timeline.filterIsInstance<TimelineEntry.TurnArtifacts>()
        assertEquals(1, artifactEntries.size)
        assertEquals("turn-1", artifactEntries.single().record.turnKey)
        assertEquals("artifacts:turn-1", timeline.last().id)
    }

    @Test
    fun `multiple records anchored to one assistant message all render after that footer`() {
        val messages = listOf(user("u1", 10L), assistant("a1", 20L, completedAt = 30L))
        val first = record("turn-1", groupMessageId = "a1", completedAt = 30L, userTurnIndex = 1)
        val second = record("turn-2", groupMessageId = "a1", completedAt = 40L, userTurnIndex = 1)

        val timeline = groupConversationTimeline(messages, listOf(first, second))

        assertEquals(
            listOf("footer:a1", "artifacts:turn-1", "artifacts:turn-2"),
            timeline.takeLast(3).map { it.id },
        )
    }

    @Test
    fun `cards stay after their own turn when assistant messages have no completion time`() {
        val messages =
            listOf(
                user("u1", 10L),
                assistant("a1", 20L, completedAt = null),
                user("u2", 40L),
                assistant("a2", 50L, completedAt = null),
            )
        val first = record("turn-1", groupMessageId = "a1", completedAt = 30L, userTurnIndex = 1)
        val second = record("turn-2", groupMessageId = "a2", completedAt = 60L, userTurnIndex = 2)

        val timeline = groupConversationTimeline(messages, listOf(first, second))

        assertEquals(
            listOf(
                "user:u1",
                "body:a1-body",
                "artifacts:turn-1",
                "user:u2",
                "body:a2-body",
                "artifacts:turn-2",
            ),
            timeline.map { it.id },
        )
    }

    @Test
    fun `card anchored to an earlier assistant message in the same turn stays in that turn`() {
        val messages =
            listOf(
                user("u1", 10L),
                assistant("a-step-1", 20L, completedAt = null),
                assistant("a-step-2", 25L, completedAt = null),
                user("u2", 40L),
                assistant("a-next", 50L, completedAt = null),
            )
        val record = record("turn-1", groupMessageId = "a-step-1", completedAt = 30L, userTurnIndex = 1)

        val timeline = groupConversationTimeline(messages, listOf(record))

        assertEquals(
            listOf(
                "user:u1",
                "body:a-step-1-body",
                "body:a-step-2-body",
                "artifacts:turn-1",
                "user:u2",
                "body:a-next-body",
            ),
            timeline.map { it.id },
        )
    }

    @Test
    fun `reloaded transcript with new message ids anchors cards by user turn index`() {
        // ACP replay mints `replay-…` ids after reload while the live record still holds the
        // streamed assistant message id.
        val messages =
            listOf(
                user("u1", 10L),
                assistant("replay-s1-1", 20L, completedAt = 30L),
                user("u2", 40L),
                assistant("replay-s1-3", 50L, completedAt = 60L),
            )
        val first = record("turn-1", groupMessageId = "live-a1", completedAt = 30L, userTurnIndex = 1)
        val second = record("turn-2", groupMessageId = "live-a2", completedAt = 60L, userTurnIndex = 2)

        val timeline = groupConversationTimeline(messages, listOf(first, second))

        assertEquals(
            listOf(
                "user:u1",
                "body:replay-s1-1-body",
                "footer:replay-s1-1",
                "artifacts:turn-1",
                "user:u2",
                "body:replay-s1-3-body",
                "footer:replay-s1-3",
                "artifacts:turn-2",
            ),
            timeline.map { it.id },
        )
    }

    @Test
    fun `records that match neither anchor still render at the end in completion order`() {
        val messages = listOf(user("u1", 10L), assistant("a1", 20L, completedAt = 30L))
        val later = record("turn-later", groupMessageId = "gone-2", completedAt = 90L, userTurnIndex = 9)
        val earlier = record("turn-earlier", groupMessageId = "gone-1", completedAt = 80L, userTurnIndex = null)

        val timeline = groupConversationTimeline(messages, listOf(later, earlier))

        assertEquals(
            listOf("artifacts:turn-earlier", "artifacts:turn-later"),
            timeline.takeLast(2).map { it.id },
        )
        assertTrue(timeline.dropLast(2).none { it is TimelineEntry.TurnArtifacts })
    }

    @Test
    fun `a delivered file card record survives timeline grouping`() {
        val messages = listOf(user("u1", 10L), assistant("a1", 20L, completedAt = 30L))
        val delivered =
            DeliveredFile(
                path = "/workspace/docs/report.docx",
                displayPath = "docs/report.docx",
                name = "report.docx",
                description = "季度报告",
                snapshotId = "snap_1",
                sha256 = "abc",
                sizeBytes = 10L,
                mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            )
        val record =
            TurnArtifactsRecord(
                runtimeId = "local",
                sessionId = "s1",
                turnKey = "turn-1",
                groupMessageId = "a1",
                userTurnIndex = 1,
                startedAt = 10L,
                completedAt = 30L,
                deliveredFiles = listOf(delivered),
            )

        val timeline = groupConversationTimeline(messages, listOf(record))

        val entry = timeline.filterIsInstance<TimelineEntry.TurnArtifacts>().single()
        assertEquals(listOf(delivered), entry.record.deliveredFiles)
    }

    private fun user(
        id: String,
        timestamp: Long,
    ): ChatMessage =
        ChatMessage(
            id = id,
            isUser = true,
            parts = listOf(ChatPart.Text("$id-body", "prompt")),
            timestamp = timestamp,
        )

    private fun assistant(
        id: String,
        timestamp: Long,
        completedAt: Long?,
    ): ChatMessage =
        ChatMessage(
            id = id,
            isUser = false,
            parts = listOf(ChatPart.Text("$id-body", "reply")),
            timestamp = timestamp,
            completedAt = completedAt,
        )

    private fun record(
        turnKey: String,
        groupMessageId: String?,
        completedAt: Long,
        userTurnIndex: Int?,
    ): TurnArtifactsRecord =
        TurnArtifactsRecord(
            runtimeId = "local",
            sessionId = "s1",
            turnKey = turnKey,
            groupMessageId = groupMessageId,
            userTurnIndex = userTurnIndex,
            startedAt = completedAt - 10,
            completedAt = completedAt,
            changedFiles = listOf(TurnFileChange("src/$turnKey.kt", "src/$turnKey.kt", FileChangeKind.MODIFIED, 1, 0)),
        )
}
