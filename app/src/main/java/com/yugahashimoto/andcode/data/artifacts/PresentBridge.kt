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
        val normalized = rawPath.trim().replace('\\', '/')
        if (normalized.isEmpty()) return null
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
            val relative = normalized.removePrefix("./")
            val direct = File(workspaceDir, relative).absoluteFile
            if (direct.isFile && MCodeFiles.resolveLocalFile(appContext, direct.absolutePath) != null) return direct
        }
        // The shared MCP server usually runs with cwd /workspace while the chat's session
        // directory may be a project subfolder (for example /workspace/Download/Project).
        // Resolve relative and stale /workspace/... paths against files actually in the mounted
        // workspace, preferring the most recently modified match.
        val relativeToWorkspace =
            when {
                normalized.startsWith("/workspace/") -> normalized.removePrefix("/workspace/")
                normalized.startsWith("/") -> null
                else -> normalized.removePrefix("./")
            }?.trimStart('/')?.takeIf { it.isNotEmpty() }
        if (relativeToWorkspace != null && ".." !in relativeToWorkspace.split('/')) {
            findWorkspaceFileBySuffix(workspaceDir, relativeToWorkspace)?.let { candidate ->
                if (runCatching { MCodeFiles.resolveLocalFile(appContext, candidate.absolutePath) }.getOrNull() != null) {
                    return candidate
                }
            }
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

/**
 * Finds a file under [workspaceDir] whose workspace-relative path ends with [relativePath].
 * Used when the agent passes a path relative to its session subdirectory while the shared MCP
 * process runs from `/workspace`. Bounded and symlink-safe; when several files share the suffix,
 * the most recently modified one wins (the file just created for delivery).
 */
internal fun findWorkspaceFileBySuffix(
    workspaceDir: File,
    relativePath: String,
    maxEntries: Int = 5_000,
    maxDepth: Int = 10,
): File? {
    val target = relativePath.trim().replace('\\', '/').trimStart('/')
    if (target.isEmpty() || ".." in target.split('/')) return null
    val targetName = target.substringAfterLast('/')
    val root = runCatching { workspaceDir.canonicalFile }.getOrNull() ?: return null
    if (!root.isDirectory) return null
    val rootPath = root.toPath()
    val pending = ArrayDeque<Pair<File, Int>>()
    pending.add(root to 0)
    var inspected = 0
    val matches = mutableListOf<File>()
    while (pending.isNotEmpty() && inspected < maxEntries) {
        val (dir, depth) = pending.removeFirst()
        val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
        for (child in children) {
            if (inspected >= maxEntries) break
            inspected++
            val canonical = runCatching { child.canonicalFile }.getOrNull() ?: continue
            if (!canonical.toPath().startsWith(rootPath)) continue
            if (canonical.isDirectory) {
                if (depth < maxDepth && child.name !in SKIPPED_WORKSPACE_DIRS) {
                    pending.add(canonical to depth + 1)
                }
            } else if (canonical.isFile && child.name == targetName) {
                val rel = canonical.relativeTo(root).path.replace(File.separatorChar, '/')
                if (rel == target || rel.endsWith("/$target")) matches += canonical
            }
        }
    }
    return matches.maxWithOrNull(
        compareBy<File> { it.lastModified() }.thenBy { -it.path.length },
    )
}

private val SKIPPED_WORKSPACE_DIRS =
    setOf(".git", ".and-code", ".gradle", ".idea", "node_modules", "__pycache__", ".venv", "venv", "build", "target")
