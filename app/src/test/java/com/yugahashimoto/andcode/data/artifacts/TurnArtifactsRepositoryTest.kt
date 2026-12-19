package com.yugahashimoto.andcode.data.artifacts

import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TurnArtifactsRepositoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `records round trip through disk and survive a new repository instance`() {
        val repository = TurnArtifactsRepository(temp.root)
        val first = changeRecord("turn-1", "a1", completedAt = 100L, changed = listOf(change("src/Main.kt")))
        val second =
            deliveryRecord(
                "turn-2",
                "a2",
                completedAt = 200L,
                delivered = listOf(delivered("snap_1", "docs/report.docx")),
            )
        repository.save("local", "s1", listOf(second, first))

        val reloaded = TurnArtifactsRepository(temp.root).load("local", "s1")

        assertEquals(listOf("turn-1", "turn-2"), reloaded.map { it.turnKey })
        assertEquals(first, reloaded.first())
        assertEquals(second, reloaded.last())
        assertEquals("a1", reloaded.first().groupMessageId)
        assertEquals(1, reloaded.first().userTurnIndex)
    }

    @Test
    fun `empty records and records for other runtime or session are never stored or loaded`() {
        val repository = TurnArtifactsRepository(temp.root)
        val empty = changeRecord("empty", "a0", completedAt = 50L, changed = emptyList())
        val mine = changeRecord("mine", "a1", completedAt = 100L, changed = listOf(change("A.kt")))
        val otherSession = changeRecord("other-session", "a2", completedAt = 110L, changed = listOf(change("B.kt")), sessionId = "s2")
        val otherRuntime = changeRecord("other-runtime", "a3", completedAt = 120L, changed = listOf(change("C.kt")), runtimeId = "codex")
        val otherStored = changeRecord("stored-mine", "a4", completedAt = 130L, changed = listOf(change("D.kt")), sessionId = "s2")

        // Write a valid record under the other session so load() has something to filter.
        repository.save("local", "s2", listOf(otherStored))

        repository.save("local", "s1", listOf(mine, empty, otherSession, otherRuntime))

        assertEquals(listOf("mine"), repository.load("local", "s1").map { it.turnKey })
        assertEquals(listOf("stored-mine"), repository.load("local", "s2").map { it.turnKey })
        assertTrue(repository.load("codex", "s1").isEmpty())
    }

    @Test
    fun `runtime ids with the same session id stay isolated`() {
        val repository = TurnArtifactsRepository(temp.root)
        repository.save("local", "s1", listOf(changeRecord("local-turn", "a1", 100L, listOf(change("A.kt")))))
        repository.save("remote", "s1", listOf(changeRecord("remote-turn", "a2", 100L, listOf(change("A.kt")), runtimeId = "remote")))

        assertEquals(listOf("local-turn"), repository.load("local", "s1").map { it.turnKey })
        assertEquals(listOf("remote-turn"), repository.load("remote", "s1").map { it.turnKey })
    }

    @Test
    fun `saving an empty list removes previously stored records`() {
        val repository = TurnArtifactsRepository(temp.root)
        repository.save("local", "s1", listOf(changeRecord("turn-1", "a1", 100L, listOf(change("A.kt")))))
        assertEquals(1, repository.load("local", "s1").size)

        repository.save("local", "s1", emptyList())

        assertTrue(repository.load("local", "s1").isEmpty())
    }

    @Test
    fun `delete returns the removed records and clears the session`() {
        val repository = TurnArtifactsRepository(temp.root)
        val record =
            deliveryRecord(
                "turn-1",
                "a1",
                completedAt = 100L,
                delivered = listOf(delivered("snap_1", "docs/report.docx")),
            )
        repository.save("local", "s1", listOf(record))
        repository.save("local", "s2", listOf(changeRecord("turn-2", "a2", 100L, listOf(change("A.kt")), sessionId = "s2")))

        val removed = repository.delete("local", "s1")

        assertEquals(listOf(record), removed)
        assertTrue(repository.load("local", "s1").isEmpty())
        assertEquals(1, repository.load("local", "s2").size)
        assertTrue(repository.delete("local", "missing").isEmpty())
    }

    @Test
    fun `hasContent is true when either changes or deliveries exist`() {
        assertTrue(changeRecord("t1", "a1", 1L, listOf(change("A.kt"))).hasContent)
        assertTrue(deliveryRecord("t2", "a2", 1L, listOf(delivered("snap_1", "a.docx"))).hasContent)
        assertTrue(changeRecord("t3", "a3", 1L, emptyList()).hasContent.not())
    }

    private fun change(path: String): TurnFileChange =
        TurnFileChange(path = path, displayPath = path, kind = FileChangeKind.MODIFIED, additions = 2, deletions = 1)

    private fun delivered(
        snapshotId: String,
        path: String,
    ): DeliveredFile =
        DeliveredFile(
            path = path,
            displayPath = path,
            name = path.substringAfterLast('/'),
            description = "desc",
            snapshotId = snapshotId,
            sha256 = "abc123",
            sizeBytes = 42L,
            mime = "application/octet-stream",
        )

    private fun changeRecord(
        turnKey: String,
        messageId: String,
        completedAt: Long,
        changed: List<TurnFileChange>,
        runtimeId: String = "local",
        sessionId: String = "s1",
    ): TurnArtifactsRecord =
        TurnArtifactsRecord(
            runtimeId = runtimeId,
            sessionId = sessionId,
            turnKey = turnKey,
            groupMessageId = messageId,
            userTurnIndex = 1,
            startedAt = completedAt - 10,
            completedAt = completedAt,
            changedFiles = changed,
        )

    private fun deliveryRecord(
        turnKey: String,
        messageId: String,
        completedAt: Long,
        delivered: List<DeliveredFile>,
        runtimeId: String = "local",
        sessionId: String = "s1",
    ): TurnArtifactsRecord =
        TurnArtifactsRecord(
            runtimeId = runtimeId,
            sessionId = sessionId,
            turnKey = turnKey,
            groupMessageId = messageId,
            userTurnIndex = 1,
            startedAt = completedAt - 10,
            completedAt = completedAt,
            deliveredFiles = delivered,
        )
}
