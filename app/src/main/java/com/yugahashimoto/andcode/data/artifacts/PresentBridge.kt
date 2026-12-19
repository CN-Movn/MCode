package com.yugahashimoto.andcode.data.artifacts

import android.content.Context
import com.yugahashimoto.andcode.core.storage.MCodeFiles
import com.yugahashimoto.andcode.core.util.pollWhileActive
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Request/response file bridge between the guest `and-code-present` MCP server and the app.
 *
 * The guest writes `pending/<id>.json` with `files: [{path, description?}]`; the host resolves each
 * path, reads its bytes, stores an immutable snapshot in [ArtifactSnapshotStore] and writes
 * `responses/<id>.json` with the snapshot metadata. The runtime event interpreter later turns the
 * completed tool call into a structured `DeliverablesPresented` event.
 */
class PresentBridge(
    private val context: Context,
    private val workspaceDir: File,
    private val snapshots: ArtifactSnapshotStore,
    private val pollIntervalMillis: Long = POLL_INTERVAL_MILLIS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    val bridgeDir: File = File(workspaceDir, BRIDGE_RELATIVE_PATH)

    suspend fun run(active: Flow<Boolean>) {
        active.pollWhileActive(pollIntervalMillis) { runCatching { pollOnce() } }
    }

    fun pollOnce() {
        if (!bridgeDir.isDirectory) return
        val pendingDir = File(bridgeDir, "pending")
        val responsesDir = File(bridgeDir, "responses")
        for (file in pendingDir.listFiles().orEmpty().filter { it.extension == "json" }.sortedBy { it.name }) {
            handlePending(file, responsesDir)
        }
        pruneStale(pendingDir)
        pruneStale(responsesDir)
    }

    private fun handlePending(file: File, responsesDir: File) {
        val requestId = file.nameWithoutExtension
        val request = runCatching { JSONObject(file.readText()) }.getOrNull()
        if (request == null) {
            file.delete()
            writeResponse(responsesDir, requestId, errorResponse("Malformed request"))
            return
        }
        val createdAtMs = request.optLong("createdAtMs", 0L)
        if (createdAtMs > 0L && now() - createdAtMs > REQUEST_EXPIRES_AFTER_MILLIS) {
            file.delete()
            writeResponse(responsesDir, requestId, errorResponse("Request expired before the app could handle it"))
            return
        }
        val response =
            try {
                execute(request)
            } catch (error: Throwable) {
                errorResponse(error.message ?: error::class.simpleName.orEmpty())
            }
        file.delete()
        writeResponse(responsesDir, requestId, response)
    }

    private fun execute(request: JSONObject): JSONObject {
        val args = request.optJSONObject("args") ?: JSONObject()
        val rawFiles = args.optJSONArray("files") ?: throw IllegalArgumentException("files must be a non-empty array")
        if (rawFiles.length() == 0) throw IllegalArgumentException("files must contain at least one path")
        val cwd = request.optString("cwd", "").takeIf { it.startsWith("/") }
        data class Pending(
            val original: JSONObject,
            val rawPath: String,
            val resolved: File,
            val description: String?,
        )

        val pending = mutableListOf<Pending>()
        for (index in 0 until rawFiles.length()) {
            val item = rawFiles.optJSONObject(index) ?: throw IllegalArgumentException("files[$index] must be an object")
            val rawPath = item.optString("path", "").trim()
            if (rawPath.isEmpty()) throw IllegalArgumentException("files[$index].path is required")
            val description = item.optString("description", "").trim().takeIf { it.isNotEmpty() }
            val resolved = resolveFile(rawPath, cwd) ?: throw IllegalArgumentException("File not found: $rawPath")
            val size = resolved.length()
            if (size > ArtifactSnapshotStore.MAX_SNAPSHOT_BYTES) {
                throw IllegalArgumentException("File is too large to present: $rawPath")
            }
            pending += Pending(item, rawPath, resolved, description)
        }

        // Read and snapshot only after every path validated, so a bad path creates no partial card.
        val saved = JSONArray()
        val createdSnapshots = mutableListOf<String>()
        try {
            for (entry in pending) {
                val bytes = entry.resolved.readBytes()
                val name = entry.resolved.name.ifBlank { entry.rawPath.substringAfterLast('/') }
                val mime = MCodeFiles.guessMimeType(name, null)
                val displayPath = displayPath(entry.rawPath, cwd)
                val delivered =
                    snapshots.save(
                        originalPath = entry.rawPath,
                        displayPath = displayPath,
                        name = name,
                        description = entry.description,
                        bytes = bytes,
                        mime = mime,
                    )
                createdSnapshots += delivered.snapshotId
                saved.put(
                    JSONObject()
                        .put("path", delivered.path)
                        .put("displayPath", delivered.displayPath)
                        .put("name", delivered.name)
                        .put("description", delivered.description ?: JSONObject.NULL)
                        .put("snapshotId", delivered.snapshotId)
                        .put("sha256", delivered.sha256)
                        .put("sizeBytes", delivered.sizeBytes)
                        .put("mime", delivered.mime ?: JSONObject.NULL),
                )
            }
        } catch (error: Throwable) {
            snapshots.deleteSnapshots(createdSnapshots)
            throw error
        }
        return JSONObject()
            .put("ok", true)
            .put(
                "data",
                JSONObject()
                    .put("ok", true)
                    .put("files", saved),
            )
    }

    private fun resolveFile(rawPath: String, cwd: String?): File? {
        val normalized = rawPath.replace('\\', '/')
        val candidates = mutableListOf<String>()
        if (normalized.startsWith("/")) {
            candidates += normalized
        } else {
            val relative = normalized.removePrefix("./")
            val base = cwd?.trimEnd('/').orEmpty()
            if (base.startsWith("/")) candidates += "$base/$relative"
            candidates += "/workspace/$relative"
            candidates += "/sdcard/Download/$relative"
        }
        for (candidate in candidates.distinct()) {
            val resolved = runCatching { MCodeFiles.resolveLocalFile(appContext, candidate) }.getOrNull()
            if (resolved != null && resolved.isFile) return resolved
        }
        if (!normalized.startsWith("/")) {
            val direct = File(workspaceDir, normalized).absoluteFile
            if (direct.isFile && MCodeFiles.resolveLocalFile(appContext, direct.absolutePath) != null) return direct
        }
        return null
    }

    private fun displayPath(rawPath: String, cwd: String?): String {
        val normalized = rawPath.replace('\\', '/')
        if (normalized.startsWith("/")) {
            val base = cwd?.trimEnd('/').orEmpty()
            if (base.isNotEmpty() && normalized.startsWith("$base/")) return normalized.removePrefix("$base/")
            return normalized
        }
        return normalized.removePrefix("./")
    }

    private fun writeResponse(
        responsesDir: File,
        requestId: String,
        response: JSONObject,
    ) {
        responsesDir.mkdirs()
        val target = File(responsesDir, "$requestId.json")
        val tmp = File(responsesDir, "$requestId.json.tmp")
        tmp.writeText(response.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
    }

    private fun pruneStale(dir: File) {
        val cutoff = now() - STALE_AFTER_MILLIS
        for (file in dir.listFiles().orEmpty()) {
            if (file.name.endsWith(".json") || file.name.endsWith(".json.tmp")) {
                if (file.lastModified() < cutoff) runCatching { file.delete() }
            }
        }
    }

    private fun errorResponse(message: String): JSONObject =
        JSONObject().put("ok", false).put("error", message)

    companion object {
        const val BRIDGE_RELATIVE_PATH = ".and-code/present-bridge"
        const val POLL_INTERVAL_MILLIS = 300L
        const val REQUEST_EXPIRES_AFTER_MILLIS = 95_000L
        private const val STALE_AFTER_MILLIS = 10 * 60_000L
    }
}
