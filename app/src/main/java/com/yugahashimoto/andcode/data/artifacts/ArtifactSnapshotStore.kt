package com.yugahashimoto.andcode.data.artifacts

import android.content.Context
import com.yugahashimoto.andcode.core.api.DeliveredFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@Serializable
data class SnapshotMeta(
    val snapshotId: String,
    val originalPath: String,
    val name: String,
    val mime: String? = null,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long,
)

/**
 * Immutable, app-private copies of files the agent delivered with the `present` tool.
 *
 * The snapshot bytes live under `files/artifacts/snapshots/<id>.bin`; opening a delivered card
 * always reads that copy, so changing or deleting the original workspace file later never changes
 * what the user sees from the card.
 */
class ArtifactSnapshotStore(
    private val filesDir: File,
) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    val directory: File
        get() = File(filesDir, SNAPSHOT_DIRECTORY).apply { mkdirs() }

    fun save(
        originalPath: String,
        displayPath: String,
        name: String,
        description: String?,
        bytes: ByteArray,
        mime: String?,
    ): DeliveredFile {
        require(bytes.size <= MAX_SNAPSHOT_BYTES) { "File is too large to snapshot (${bytes.size} bytes)" }
        val snapshotId = "snap_" + UUID.randomUUID().toString().replace("-", "")
        val dir = directory
        val blob = File(dir, "$snapshotId.bin")
        val tmp = File(dir, "$snapshotId.bin.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(blob)) {
            blob.writeBytes(bytes)
            tmp.delete()
        }
        val sha = sha256(bytes)
        val meta =
            SnapshotMeta(
                snapshotId = snapshotId,
                originalPath = originalPath,
                name = name,
                mime = mime,
                sizeBytes = bytes.size.toLong(),
                sha256 = sha,
                createdAt = System.currentTimeMillis(),
            )
        runCatching { File(dir, "$snapshotId.json").writeText(json.encodeToString(meta)) }
        return DeliveredFile(
            path = originalPath,
            displayPath = displayPath,
            name = name,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            snapshotId = snapshotId,
            sha256 = sha,
            sizeBytes = bytes.size.toLong(),
            mime = mime,
        )
    }

    fun fileFor(snapshotId: String): File? {
        if (!SNAPSHOT_ID_PATTERN.matches(snapshotId)) return null
        val file = File(directory, "$snapshotId.bin")
        return file.takeIf { it.isFile }
    }

    fun metaFor(snapshotId: String): SnapshotMeta? {
        if (!SNAPSHOT_ID_PATTERN.matches(snapshotId)) return null
        val file = File(directory, "$snapshotId.json")
        if (!file.isFile) return null
        return runCatching { json.decodeFromString<SnapshotMeta>(file.readText()) }.getOrNull()
    }

    fun deleteSnapshots(snapshotIds: Collection<String>) {
        val dir = directory
        for (id in snapshotIds.distinct()) {
            if (!SNAPSHOT_ID_PATTERN.matches(id)) continue
            runCatching { File(dir, "$id.bin").delete() }
            runCatching { File(dir, "$id.json").delete() }
        }
    }

    companion object {
        const val SNAPSHOT_DIRECTORY = "artifacts/snapshots"
        const val MAX_SNAPSHOT_BYTES = 50L * 1024L * 1024L
        private val SNAPSHOT_ID_PATTERN = Regex("[A-Za-z0-9_-]{1,80}")

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
