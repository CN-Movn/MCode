package com.yugahashimoto.andcode.data.artifacts

import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArtifactCorruptionHandlingTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `corrupt or incomplete snapshot metadata is ignored while the blob stays readable`() {
        val store = ArtifactSnapshotStore(temp.root)
        val bytes = "snapshot body".toByteArray()
        val delivered =
            store.save(
                originalPath = "docs/report.txt",
                displayPath = "docs/report.txt",
                name = "report.txt",
                description = null,
                bytes = bytes,
                mime = "text/plain",
            )
        val metaFile = File(store.directory, "${delivered.snapshotId}.json")

        metaFile.writeText("{not-json")
        assertNull(store.metaFor(delivered.snapshotId))
        assertNotNull(store.fileFor(delivered.snapshotId))

        metaFile.writeText("""{"snapshotId":"${delivered.snapshotId}"}""")
        assertNull(store.metaFor(delivered.snapshotId))

        store.deleteSnapshots(listOf(delivered.snapshotId))
        assertNull(store.fileFor(delivered.snapshotId))
        assertNull(store.metaFor(delivered.snapshotId))
    }

    @Test
    fun `deleteSnapshots ignores ids that cannot name a stored snapshot`() {
        val store = ArtifactSnapshotStore(temp.root)
        val outside = temp.newFile("outside.bin").apply { writeText("keep") }
        val delivered =
            store.save("a.txt", "a.txt", "a.txt", null, "a".toByteArray(), "text/plain")

        store.deleteSnapshots(listOf("../outside", outside.absolutePath, "missing-id", delivered.snapshotId))

        assertEquals("keep", outside.readText())
        assertNull(store.fileFor(delivered.snapshotId))
    }

    @Test
    fun `corrupt turn artifact file loads as empty and delete removes it`() {
        val repository = TurnArtifactsRepository(temp.root)
        repository.save("local", "s1", listOf(record("turn-1")))
        val stored = turnArtifactFiles().single()
        stored.writeText("<<<corrupt>>>")

        assertTrue(repository.load("local", "s1").isEmpty())
        assertTrue(repository.delete("local", "s1").isEmpty())
        assertTrue(turnArtifactFiles().isEmpty())
        assertTrue(repository.load("local", "s1").isEmpty())
    }

    @Test
    fun `saving after corruption replaces the unreadable file with valid records`() {
        val repository = TurnArtifactsRepository(temp.root)
        repository.save("local", "s1", listOf(record("turn-1")))
        turnArtifactFiles().single().writeText("{not a list")

        repository.save("local", "s1", listOf(record("turn-2", completedAt = 200L)))

        val reloaded = TurnArtifactsRepository(temp.root).load("local", "s1")
        assertEquals(listOf("turn-2"), reloaded.map { it.turnKey })
    }

    private fun turnArtifactFiles(): List<File> =
        File(temp.root, "artifacts/turns").listFiles().orEmpty().filter { it.extension == "json" }

    private fun record(
        turnKey: String,
        completedAt: Long = 100L,
    ): TurnArtifactsRecord =
        TurnArtifactsRecord(
            runtimeId = "local",
            sessionId = "s1",
            turnKey = turnKey,
            groupMessageId = "a1",
            userTurnIndex = 1,
            startedAt = completedAt - 10,
            completedAt = completedAt,
            changedFiles =
                listOf(
                    TurnFileChange(
                        path = "src/Main.kt",
                        displayPath = "src/Main.kt",
                        kind = FileChangeKind.MODIFIED,
                        additions = 1,
                        deletions = 1,
                    ),
                ),
        )
}
