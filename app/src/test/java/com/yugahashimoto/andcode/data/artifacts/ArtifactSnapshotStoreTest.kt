package com.yugahashimoto.andcode.data.artifacts

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArtifactSnapshotStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `saved snapshot keeps immutable bytes and sha256 after the original changes`() {
        val store = ArtifactSnapshotStore(temp.root)
        val original = temp.newFile("report.txt").apply { writeText("quarterly report v1") }
        val originalBytes = original.readBytes()

        val delivered =
            store.save(
                originalPath = "docs/report.txt",
                displayPath = "docs/report.txt",
                name = "report.txt",
                description = "  final draft  ",
                bytes = originalBytes,
                mime = "text/plain",
            )

        assertTrue(delivered.snapshotId.startsWith("snap_"))
        assertEquals("final draft", delivered.description)
        assertEquals(ArtifactSnapshotStore.sha256(originalBytes), delivered.sha256)
        assertEquals(originalBytes.size.toLong(), delivered.sizeBytes)
        assertEquals("text/plain", delivered.mime)

        val snapshot = store.fileFor(delivered.snapshotId)
        assertNotNull(snapshot)
        assertArrayEquals(originalBytes, snapshot!!.readBytes())

        // The user edits and then deletes the workspace file: the card's snapshot must not move.
        original.writeText("edited after delivery")
        assertArrayEquals(originalBytes, store.fileFor(delivered.snapshotId)!!.readBytes())
        original.delete()
        assertArrayEquals(originalBytes, store.fileFor(delivered.snapshotId)!!.readBytes())
        assertEquals(
            ArtifactSnapshotStore.sha256(originalBytes),
            ArtifactSnapshotStore.sha256(store.fileFor(delivered.snapshotId)!!.readBytes()),
        )

        val meta = store.metaFor(delivered.snapshotId)
        assertNotNull(meta)
        assertEquals("docs/report.txt", meta!!.originalPath)
        assertEquals("report.txt", meta.name)
        assertEquals(delivered.sha256, meta.sha256)
        assertEquals(delivered.sizeBytes, meta.sizeBytes)
    }

    @Test
    fun `each save gets a distinct id even for identical bytes`() {
        val store = ArtifactSnapshotStore(temp.root)
        val bytes = "same".toByteArray()
        val first = store.save("a.txt", "a.txt", "a.txt", null, bytes, "text/plain")
        val second = store.save("a.txt", "a.txt", "a.txt", null, bytes, "text/plain")

        assertTrue(first.snapshotId != second.snapshotId)
        assertArrayEquals(bytes, store.fileFor(first.snapshotId)!!.readBytes())
        assertArrayEquals(bytes, store.fileFor(second.snapshotId)!!.readBytes())
    }

    @Test
    fun `snapshot ids cannot escape the snapshots directory`() {
        val store = ArtifactSnapshotStore(temp.root)
        val outside = temp.newFile("outside.bin").apply { writeText("secret") }

        assertNull(store.fileFor("../outside"))
        assertNull(store.fileFor(outside.absolutePath))
        assertNull(store.fileFor(""))
        assertNull(store.metaFor("../outside"))
        assertNull(store.fileFor("missing-id"))
    }

    @Test
    fun `deleteSnapshots removes both blob and metadata`() {
        val store = ArtifactSnapshotStore(temp.root)
        val first = store.save("a.txt", "a.txt", "a.txt", null, "a".toByteArray(), "text/plain")
        val second = store.save("b.txt", "b.txt", "b.txt", null, "b".toByteArray(), "text/plain")
        val snapshotDir = store.directory

        store.deleteSnapshots(listOf(first.snapshotId))

        assertNull(store.fileFor(first.snapshotId))
        assertNull(store.metaFor(first.snapshotId))
        assertFalse(File(snapshotDir, "${first.snapshotId}.bin").exists())
        assertFalse(File(snapshotDir, "${first.snapshotId}.json").exists())
        assertNotNull(store.fileFor(second.snapshotId))
        assertNotNull(store.metaFor(second.snapshotId))
    }

    @Test
    fun `files larger than the snapshot limit are rejected`() {
        val store = ArtifactSnapshotStore(temp.root)
        val oversized = ByteArray((ArtifactSnapshotStore.MAX_SNAPSHOT_BYTES + 1L).toInt())

        assertThrows(IllegalArgumentException::class.java) {
            store.save("big.bin", "big.bin", "big.bin", null, oversized, "application/octet-stream")
        }
        assertTrue(store.directory.listFiles().orEmpty().isEmpty())
    }
}
