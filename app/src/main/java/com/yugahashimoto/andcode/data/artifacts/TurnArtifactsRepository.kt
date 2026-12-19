package com.yugahashimoto.andcode.data.artifacts

import android.content.Context
import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.TurnFileChange
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * One finished assistant turn's visible artifacts. Stored app-side so cards survive reloading and
 * reopening a session even when the runtime transcript does not carry custom events.
 */
@Serializable
data class TurnArtifactsRecord(
    val runtimeId: String,
    val sessionId: String,
    val turnKey: String,
    /** Assistant message after which this group renders (the turn's last message). */
    val groupMessageId: String? = null,
    /**
     * How many user messages preceded this turn when it finished. Used as a fallback anchor when a
     * runtime's reloaded transcript uses different message ids than the live stream (ACP replay).
     */
    val userTurnIndex: Int? = null,
    val startedAt: Long,
    val completedAt: Long,
    val changedFiles: List<TurnFileChange> = emptyList(),
    val deliveredFiles: List<DeliveredFile> = emptyList(),
) {
    val hasContent: Boolean
        get() = changedFiles.isNotEmpty() || deliveredFiles.isNotEmpty()
}

class TurnArtifactsRepository(
    private val filesDir: File,
) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val directory: File
        get() = File(filesDir, DIRECTORY).apply { mkdirs() }

    @Synchronized
    fun load(
        runtimeId: String,
        sessionId: String,
    ): List<TurnArtifactsRecord> {
        val file = fileFor(runtimeId, sessionId)
        if (!file.isFile) return emptyList()
        return runCatching {
            json.decodeFromString<List<TurnArtifactsRecord>>(file.readText())
        }.getOrDefault(emptyList())
            .filter { it.runtimeId == runtimeId && it.sessionId == sessionId && it.hasContent }
            .sortedBy { it.completedAt }
    }

    /**
     * Inserts or replaces one finished turn and writes the merged list atomically. Used by turns
     * that finish while their chat is off screen, where no UI state list is available.
     */
    @Synchronized
    fun upsert(
        runtimeId: String,
        sessionId: String,
        record: TurnArtifactsRecord,
    ): List<TurnArtifactsRecord> {
        if (record.runtimeId != runtimeId || record.sessionId != sessionId) return load(runtimeId, sessionId)
        val merged =
            (load(runtimeId, sessionId).filterNot { it.turnKey == record.turnKey } + record)
                .filter { it.hasContent }
                .sortedBy { it.completedAt }
        save(runtimeId, sessionId, merged)
        return merged
    }

    @Synchronized
    fun save(
        runtimeId: String,
        sessionId: String,
        records: List<TurnArtifactsRecord>,
    ) {
        val kept = records.filter { it.runtimeId == runtimeId && it.sessionId == sessionId && it.hasContent }
        val file = fileFor(runtimeId, sessionId)
        if (kept.isEmpty()) {
            runCatching { file.delete() }
            return
        }
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(kept))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    /** Deletes a session's stored records and returns them so callers can purge their snapshots. */
    @Synchronized
    fun delete(runtimeId: String, sessionId: String): List<TurnArtifactsRecord> {
        val file = fileFor(runtimeId, sessionId)
        val records = if (file.isFile) load(runtimeId, sessionId) else emptyList()
        runCatching { file.delete() }
        return records
    }

    private fun fileFor(runtimeId: String, sessionId: String): File {
        val key = sha256("$runtimeId\u0000$sessionId")
        return File(directory, "$key.json")
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private companion object {
        const val DIRECTORY = "artifacts/turns"
    }
}
