package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.core.api.TurnFileChange
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Turns completed tool parts from any runtime into structured turn-artifact events.
 *
 * Only structured tool arguments/results are inspected — never assistant reply text. File writes
 * and edits become [OpenCodeEvent.TurnFileChangesRecorded]; successful `present` calls whose result
 * carries host snapshot metadata become [OpenCodeEvent.DeliverablesPresented].
 *
 * The interpreter is intentionally idempotent-friendly: the same completed tool part may repeat
 * across ACP/Codex/Antigravity updates, so downstream aggregation keys by session + callId.
 */
class TurnArtifactEventInterpreter(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun interpret(event: OpenCodeEvent): List<OpenCodeEvent> {
        if (event !is OpenCodeEvent.MessagePartUpdated) return emptyList()
        return interpretPart(event.part)
    }

    fun interpretPart(part: OpenCodePart): List<OpenCodeEvent> {
        if (part.type != "tool") return emptyList()
        val sessionId = part.sessionId ?: return emptyList()
        val state = part.state ?: return emptyList()
        val status = state["status"].stringOrNull()?.lowercase()
        if (status != null && status !in COMPLETED_STATUSES) return emptyList()
        val callId = part.callID ?: part.id ?: return emptyList()
        val messageId = part.messageId
        val toolName = part.tool.orEmpty()
        val input = state["input"]
        val output = state["output"]
        val out = mutableListOf<OpenCodeEvent>()

        val present = extractPresentedFiles(toolName, input, output, state)
        if (present.isNotEmpty()) {
            out +=
                OpenCodeEvent.DeliverablesPresented(
                    sessionId = sessionId,
                    messageId = messageId,
                    callId = callId,
                    files = present,
                    timestamp = now(),
                )
        }

        val changes = extractFileChanges(toolName, input, output, state)
        if (changes.isNotEmpty()) {
            out +=
                OpenCodeEvent.TurnFileChangesRecorded(
                    sessionId = sessionId,
                    messageId = messageId,
                    callId = callId,
                    toolName = toolName,
                    changes = changes,
                    timestamp = now(),
                )
        }
        return out
    }

    // ---------------------------------------------------------------------------------------------
    // present / deliverables

    private fun extractPresentedFiles(
        toolName: String,
        input: JsonElement?,
        output: JsonElement?,
        state: Map<String, JsonElement>,
    ): List<DeliveredFile> {
        val snapshotEntries = findSnapshotEntries(output ?: state["output"])
        if (snapshotEntries.isEmpty()) return emptyList()
        val inputFiles = presentInputFiles(input).associate { it.first to it.second }
        return snapshotEntries.mapNotNull { entry ->
            val snapshotId = entry.string("snapshotId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val sha = entry.string("sha256")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val path = entry.string("path")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = entry.string("name")?.takeIf { it.isNotBlank() } ?: path.substringAfterLast('/')
            val description: String? =
                entry.string("description")?.takeIf { it.isNotBlank() }
                    ?: inputFiles[path]
                    ?: inputFiles[name]
            val displayPath = entry.string("displayPath")?.takeIf { it.isNotBlank() } ?: path
            DeliveredFile(
                path = path,
                displayPath = displayPath,
                name = name,
                description = description,
                snapshotId = snapshotId,
                sha256 = sha,
                sizeBytes = entry.long("sizeBytes") ?: entry.long("size") ?: 0L,
                mime = entry.string("mime")?.takeIf { it.isNotBlank() },
            )
        }
    }

    private fun presentInputFiles(input: JsonElement?): List<Pair<String, String?>> {
        val obj = input as? JsonObject ?: return emptyList()
        val files = obj["files"] as? JsonArray ?: return emptyList()
        return files.mapNotNull { element ->
            val file = element as? JsonObject ?: return@mapNotNull null
            val path = file.string("path")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            path to file.string("description")?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    /**
     * Snapshot metadata may arrive as a JSON object/array or embedded in a text block
     * (`CallToolResult.content[].text`). Walk the structured tree and parse nested JSON strings.
     */
    private fun findSnapshotEntries(root: JsonElement?): List<JsonObject> {
        if (root == null || root is JsonNull) return emptyList()
        val found = mutableListOf<JsonObject>()
        var parsedStrings = 0
        fun visit(element: JsonElement, depth: Int) {
            if (depth > MAX_JSON_DEPTH || found.isNotEmpty()) return
            when (element) {
                is JsonArray -> {
                    val objects = element.mapNotNull { it as? JsonObject }
                    if (objects.isNotEmpty() && objects.all { it.containsKey("snapshotId") && it.containsKey("sha256") }) {
                        found += objects
                        return
                    }
                    element.forEach { visit(it, depth + 1) }
                }
                is JsonObject -> {
                    for (key in listOf("files", "snapshots", "data", "result", "output", "content")) {
                        element[key]?.let { visit(it, depth + 1) }
                        if (found.isNotEmpty()) return
                    }
                    // The result may itself be the single snapshot object.
                    if (element.containsKey("snapshotId") && element.containsKey("sha256")) {
                        found += element
                        return
                    }
                    // Look through arbitrary wrapper keys.
                    element.values.forEach { visit(it, depth + 1) }
                }
                is JsonPrimitive -> {
                    if (!element.isString) return
                    val text = element.contentOrNull?.trim().orEmpty()
                    if (text.length < 2) return
                    // MCP results may be JSON text, or a JSON string literal wrapping JSON text.
                    // Only re-enter for structured payloads and always consume depth so primitive
                    // values like "42" or "true" can never recurse forever.
                    if (!text.startsWith("{") && !text.startsWith("[") && !text.startsWith("\"")) return
                    if (parsedStrings >= MAX_JSON_STRING_PARSES) return
                    parsedStrings++
                    val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return
                    when (parsed) {
                        is JsonObject, is JsonArray -> visit(parsed, depth + 1)
                        is JsonPrimitive -> {
                            if (!parsed.isString) return
                            val decoded = parsed.contentOrNull?.trim().orEmpty()
                            if (decoded.length < 2 || decoded == text) return
                            if (decoded.startsWith("{") || decoded.startsWith("[") || decoded.startsWith("\"")) {
                                visit(parsed, depth + 1)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
        visit(root, 0)
        return found
    }

    // ---------------------------------------------------------------------------------------------
    // file changes

    private fun extractFileChanges(
        toolName: String,
        input: JsonElement?,
        output: JsonElement?,
        state: Map<String, JsonElement>,
    ): List<TurnFileChange> {
        val name = normalizedToolName(toolName)
        if (name.contains("present") && findSnapshotEntries(output ?: state["output"]).isNotEmpty()) {
            return emptyList()
        }
        val metadata = collectMetadata(input, output, state)
        val toolKind = state["toolKind"].stringOrNull()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        // 1. Codex-style change lists / generic "changes" argument.
        parseChangesArgument(input)?.let { return it }

        // 2. Patch text (apply_patch / unified diff), in an argument or as the raw input itself.
        // An edit/write tool's own output metadata carries a `diff` for display; it must go through
        // the standard branch below so the file keeps its tool name/kind and captured patch.
        val patchTool = name.contains("patch") || name.contains("apply") || name.contains("diff")
        val patchText =
            findString(input, PATCH_TEXT_KEYS)
                ?: (input as? JsonPrimitive)
                    ?.takeIf { it.isString && patchTool }
                    ?.contentOrNull
                ?: if (patchTool) findString(output, PATCH_TEXT_KEYS) else null
        if (patchText != null && looksLikePatch(patchText)) {
            val parsed = parsePatchText(patchText)
            if (parsed.isNotEmpty()) return parsed
        }

        // 3. Standard write/edit file tool arguments.
        val inputObj = input as? JsonObject ?: return emptyList()
        val path = pathOf(inputObj) ?: return emptyList()
        if (isReadOnlyTool(name, inputObj, metadata, toolKind)) return emptyList()
        if (toolKind in NON_MUTATING_TOOL_KINDS && !hasMutationInput(inputObj)) return emptyList()

        val action = detectAction(name, inputObj, metadata, toolKind)
        val kind =
            when (action) {
                FileToolAction.DELETE -> FileChangeKind.DELETED
                FileToolAction.CREATE -> FileChangeKind.CREATED
                FileToolAction.EDIT -> FileChangeKind.MODIFIED
                FileToolAction.WRITE -> inferWriteKind(name, inputObj, output, metadata)
                FileToolAction.UNKNOWN -> return emptyList()
            }

        val stats = statsFromText(inputObj, action, metadata)
        val normalizedPath = normalizePath(path)
        val change =
            TurnFileChange(
                path = normalizedPath,
                displayPath = normalizedPath,
                kind = kind,
                additions = stats.first.coerceAtLeast(0),
                deletions = stats.second.coerceAtLeast(0),
                patch = extractToolPatch(inputObj, action, kind, metadata, normalizedPath)?.let(::limitPatch),
            )
        return listOf(change)
    }

    /**
     * Unified diff for one standard file tool call: the runtime's own `metadata.diff` when it
     * provides one (OpenCode's edit does), else a new-file diff synthesized from the written
     * content when the tool created the file.
     */
    private fun extractToolPatch(
        input: JsonObject,
        action: FileToolAction,
        kind: FileChangeKind,
        metadata: Map<String, JsonElement>,
        path: String,
    ): String? {
        metadata["diff"]?.stringOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        val content =
            when (action) {
                FileToolAction.CREATE, FileToolAction.WRITE, FileToolAction.EDIT -> writtenContent(input)
                else -> null
            }
        if (kind == FileChangeKind.CREATED && content != null) {
            return newFileDiff(path, content)
        }
        if (action == FileToolAction.EDIT) {
            val oldText =
                input.string("oldString") ?: input.string("old_string") ?: input.string("oldText")
                    ?: input.string("TargetContent") ?: input.string("target_content")
            if (oldText != null && content != null) {
                return replacementDiff(path, oldText, content)
            }
        }
        return null
    }

    private fun writtenContent(input: JsonObject): String? =
        input.string("content")
            ?: input.string("contents")
            ?: input.string("CodeContent")
            ?: input.string("Content")
            ?: input.string("file_text")
            ?: input.string("newString")
            ?: input.string("new_string")
            ?: input.string("newText")
            ?: input.string("ReplacementContent")
            ?: input.string("replacement_content")

    private fun newFileDiff(path: String, content: String): String {
        val lines = content.trimEnd('\n').split('\n')
        return buildString {
            append("--- /dev/null\n")
            append("+++ b/").append(path.trimStart('/')).append('\n')
            append("@@ -0,0 +1,").append(lines.size).append(" @@\n")
            for (line in lines) {
                append('+').append(line).append('\n')
            }
        }
    }

    private fun replacementDiff(path: String, oldText: String, newText: String): String {
        val oldLines = oldText.trimEnd('\n').split('\n')
        val newLines = newText.trimEnd('\n').split('\n')
        return buildString {
            append("--- a/").append(path.trimStart('/')).append('\n')
            append("+++ b/").append(path.trimStart('/')).append('\n')
            append("@@ -1,").append(oldLines.size).append(" +1,").append(newLines.size).append(" @@\n")
            for (line in oldLines) {
                append('-').append(line).append('\n')
            }
            for (line in newLines) {
                append('+').append(line).append('\n')
            }
        }
    }

    private fun limitPatch(patch: String): String {
        val trimmed = patch.trimEnd('\n')
        return if (trimmed.length <= MAX_PATCH_CHARS) trimmed else trimmed.take(MAX_PATCH_CHARS) + "\n… (diff truncated)"
    }

    private fun parseChangesArgument(input: JsonElement?): List<TurnFileChange>? {
        val obj = input as? JsonObject
        val source: JsonElement? =
            when {
                obj != null && (obj.containsKey("changes") || obj.containsKey("fileChanges")) ->
                    obj["changes"] ?: obj["fileChanges"]
                obj != null && isPathKeyedChangeMap(obj) -> obj
                input is JsonArray -> input
                else -> null
            } ?: return null
        val entries = mutableListOf<Pair<String, JsonElement>>()
        when (source) {
            is JsonArray ->
                source.forEach { item ->
                    val itemObj = item as? JsonObject ?: return@forEach
                    val path = pathOf(itemObj) ?: return@forEach
                    entries += path to itemObj
                }
            is JsonObject -> {
                val directPath = pathOf(source)
                if (directPath != null) {
                    entries += directPath to source
                } else {
                    source.forEach { (key, value) ->
                        val item =
                            when {
                                value is JsonObject -> value
                                value is JsonPrimitive && value.isString -> JsonObject(mapOf("diff" to value))
                                else -> JsonObject(emptyMap())
                            }
                        entries += key to item
                    }
                }
            }
            else -> return null
        }
        if (entries.isEmpty()) return null
        val out = entries.mapNotNull { (path, entry) ->
            val entryObj = entry as? JsonObject
            val diff = entryObj?.let { findString(it, listOf("diff", "patch"))?.takeIf { patch -> patch.isNotBlank() } }
            val diffStats = diff?.let(::countUnifiedDiff)
            val kind =
                when (entryObj?.let { changeKindFromMetadata(it) }) {
                    FileChangeKind.CREATED -> FileChangeKind.CREATED
                    FileChangeKind.DELETED -> FileChangeKind.DELETED
                    FileChangeKind.MODIFIED -> FileChangeKind.MODIFIED
                    null -> inferKindFromDiff(diff) ?: FileChangeKind.MODIFIED
                }
            val added =
                entryObj?.let { findInt(it, listOf("additions", "added", "insertions")) }
                    ?: diffStats?.first
                    ?: entryObj?.let { findInt(it, listOf("lineCount", "size")) }
                    ?: 0
            val removed =
                entryObj?.let { findInt(it, listOf("deletions", "removed", "deletedLines")) }
                    ?: diffStats?.second
                    ?: 0
            TurnFileChange(
                path = normalizePath(path),
                displayPath = normalizePath(path),
                kind = kind,
                additions = added.coerceAtLeast(0),
                deletions = removed.coerceAtLeast(0),
                patch = diff?.takeIf { it.isNotBlank() }?.let(::limitPatch),
            )
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun parsePatchText(text: String): List<TurnFileChange> {
        val lines = text.lines()
        // OpenAI apply_patch format uses "*** Add File: path" / "*** Update File: path" / "*** Delete File: path".
        if (lines.any { it.trimStart().startsWith("*** ") }) {
            val out = mutableListOf<TurnFileChange>()
            var currentPath: String? = null
            var currentKind: FileChangeKind? = null
            var added = 0
            var removed = 0
            fun flush() {
                val path = currentPath ?: return
                out += TurnFileChange(normalizePath(path), normalizePath(path), currentKind ?: FileChangeKind.MODIFIED, added, removed)
                currentPath = null
                currentKind = null
                added = 0
                removed = 0
            }
            for (line in lines) {
                val trimmed = line.trimStart()
                when {
                    trimmed.startsWith("*** Add File:") -> {
                        flush()
                        currentPath = trimmed.substringAfter(':').trim()
                        currentKind = FileChangeKind.CREATED
                    }
                    trimmed.startsWith("*** Update File:") -> {
                        flush()
                        currentPath = trimmed.substringAfter(':').trim()
                        currentKind = FileChangeKind.MODIFIED
                    }
                    trimmed.startsWith("*** Delete File:") -> {
                        flush()
                        currentPath = trimmed.substringAfter(':').trim()
                        currentKind = FileChangeKind.DELETED
                    }
                    trimmed.startsWith("*** Move to:") && currentPath != null -> {
                        // Rename is shown as a modification of the new path.
                        currentPath = trimmed.substringAfter(':').trim()
                        currentKind = FileChangeKind.MODIFIED
                    }
                    trimmed.startsWith("*** ") || trimmed == "*** End Patch" || trimmed == "*** End of File" -> Unit
                    currentPath != null -> {
                        if (line.startsWith("+") && !line.startsWith("+++")) added++
                        if (line.startsWith("-") && !line.startsWith("---")) removed++
                    }
                }
            }
            flush()
            return out
        }

        // Unified diff, possibly multiple files.
        val out = mutableListOf<TurnFileChange>()
        var oldPath: String? = null
        var newPath: String? = null
        var added = 0
        var removed = 0
        var oldIsNull = false
        var newIsNull = false
        fun flush() {
            val path = (newPath ?: oldPath)?.takeIf { it.isNotBlank() && it != "/dev/null" } ?: return
            val kind =
                when {
                    oldIsNull -> FileChangeKind.CREATED
                    newIsNull -> FileChangeKind.DELETED
                    else -> FileChangeKind.MODIFIED
                }
            out += TurnFileChange(normalizeDiffPath(path), normalizeDiffPath(path), kind, added, removed)
            oldPath = null
            newPath = null
            added = 0
            removed = 0
            oldIsNull = false
            newIsNull = false
        }
        for (line in lines) {
            when {
                line.startsWith("diff --git ") -> {
                    flush()
                    val rest = line.removePrefix("diff --git ").split(" ")
                    if (rest.size >= 2) {
                        oldPath = rest[0].removePrefix("a/")
                        newPath = rest[1].removePrefix("b/")
                    }
                }
                line.startsWith("--- ") -> {
                    val path = line.removePrefix("--- ").substringBefore('\t').trim()
                    oldIsNull = path == "/dev/null"
                    if (!oldIsNull) oldPath = path.removePrefix("a/")
                }
                line.startsWith("+++ ") -> {
                    val path = line.removePrefix("+++ ").substringBefore('\t').trim()
                    newIsNull = path == "/dev/null"
                    if (!newIsNull) newPath = path.removePrefix("b/")
                }
                line.startsWith("@@") -> Unit
                line.startsWith("+") && !line.startsWith("+++") -> added++
                line.startsWith("-") && !line.startsWith("---") -> removed++
            }
        }
        flush()
        return out
    }

    private fun isReadOnlyTool(
        name: String,
        input: JsonObject,
        metadata: Map<String, JsonElement>,
        toolKind: String?,
    ): Boolean {
        if (toolKind in READ_ACTION_KINDS && !hasMutationInput(input)) return true
        // ACP and other runtimes often put a human sentence in `tool` ("Read README.md",
        // "Search files"), so match the leading verb token rather than the whole name.
        if (!hasMutationInput(input) && READ_ONLY_VERBS.any { verb -> name == verb || name.startsWith("${verb}_") || name.startsWith("$verb ") }) {
            return true
        }
        val action = metadata["action"]?.stringOrNull()?.lowercase().orEmpty()
        if (action in READ_ACTIONS) return true
        return false
    }

    /**
     * True for a map whose keys are file paths and whose values are change entries (Codex-style
     * change maps or plain path -> diff maps). Standard tool arguments always carry a path key and
     * are therefore excluded.
     */
    private fun isPathKeyedChangeMap(obj: JsonObject): Boolean {
        if (obj.isEmpty() || pathOf(obj) != null) return false
        if (obj.keys.any { it in STANDARD_ARGUMENT_KEYS }) return false
        var sawEntry = false
        for ((_, value) in obj) {
            when (value) {
                is JsonObject -> {
                    val known =
                        value.containsKey("diff") ||
                            value.containsKey("patch") ||
                            value.containsKey("content") ||
                            changeKindFromMetadata(value) != null
                    if (!known) return false
                    sawEntry = true
                }
                is JsonPrimitive -> {
                    if (!value.isString || !looksLikePatch(value.contentOrNull.orEmpty())) return false
                    sawEntry = true
                }
                else -> return false
            }
        }
        return sawEntry
    }

    private fun hasMutationInput(input: JsonObject): Boolean =
        input.containsKey("content") ||
            input.containsKey("CodeContent") ||
            input.containsKey("newString") ||
            input.containsKey("new_string") ||
            input.containsKey("ReplacementContent") ||
            input.containsKey("ReplacementChunks") ||
            input.containsKey("patchText") ||
            input.containsKey("edits")

    private fun detectAction(
        name: String,
        input: JsonObject,
        metadata: Map<String, JsonElement>,
        toolKind: String?,
    ): FileToolAction {
        if (toolKind == "delete") return FileToolAction.DELETE
        changeKindFromMetadata(metadata)?.let { kind ->
            // ACP classifies both writes and edits as "edit"; its explicit kind must not hide a
            // brand-new file when the tool name or input says it is a create.
            if (!(toolKind == "edit" && kind == FileChangeKind.MODIFIED)) {
                return when (kind) {
                    FileChangeKind.CREATED -> FileToolAction.CREATE
                    FileChangeKind.DELETED -> FileToolAction.DELETE
                    FileChangeKind.MODIFIED -> FileToolAction.EDIT
                }
            }
        }
        if (name.contains("delete") || name.contains("remove") || name.contains("unlink") || name.contains("erase")) {
            return FileToolAction.DELETE
        }
        val command = input["command"].stringOrNull()?.lowercase()
        if (command != null && input.containsKey("file_path") || command != null && input.containsKey("path")) {
            when (command) {
                "create" -> return FileToolAction.CREATE
                "str_replace", "insert", "edit", "replace" -> return FileToolAction.EDIT
            }
        }
        if (input.containsKey("newString") ||
            input.containsKey("new_string") ||
            input.containsKey("oldString") ||
            input.containsKey("old_string") ||
            input.containsKey("ReplacementContent") ||
            input.containsKey("edits") ||
            input.containsKey("TargetContent")
        ) {
            return FileToolAction.EDIT
        }
        if (name.contains("edit") || name.contains("replace") || name.contains("modify") || name.contains("insert")) {
            return FileToolAction.EDIT
        }
        if (input.containsKey("Overwrite") && (input["Overwrite"] as? JsonPrimitive)?.booleanOrNull == false) return FileToolAction.CREATE
        if (name.contains("create") || name.contains("new")) return FileToolAction.CREATE
        if (name.contains("write") || input.containsKey("content") || input.containsKey("contents") || input.containsKey("CodeContent") || input.containsKey("Content") || input.containsKey("file_text")) {
            return FileToolAction.WRITE
        }
        if (name.contains("patch") || name.contains("apply")) return FileToolAction.EDIT
        return FileToolAction.UNKNOWN
    }

    private fun inferWriteKind(
        name: String,
        input: JsonObject,
        output: JsonElement?,
        metadata: Map<String, JsonElement>,
    ): FileChangeKind {
        changeKindFromMetadata(metadata)?.let { return it }
        // OpenCode's write tool reports whether the file existed before the write.
        (metadata["exists"] as? JsonPrimitive)?.let { exists ->
            if (!exists.isString) exists.booleanOrNull?.let { return if (it) FileChangeKind.MODIFIED else FileChangeKind.CREATED }
        }
        // Antigravity's write_to_file spells the same fact as an Overwrite flag.
        (input["Overwrite"] as? JsonPrimitive)?.let { overwrite ->
            if (!overwrite.isString) overwrite.booleanOrNull?.let { return if (it) FileChangeKind.MODIFIED else FileChangeKind.CREATED }
        }
        val outputText = flattenStrings(output).joinToString(" ").lowercase()
        if (outputText.contains("created") || outputText.contains("\"operation\":\"create\"") || outputText.contains("operation=create")) {
            return FileChangeKind.CREATED
        }
        if (outputText.contains("overwrote") || outputText.contains("updated") || outputText.contains("modified")) {
            return FileChangeKind.MODIFIED
        }
        if (name.contains("create") || name.contains("new")) return FileChangeKind.CREATED
        if (name == "write" || name == "write_file" || name == "write_to_file" || name.endsWith("_write_file")) {
            return FileChangeKind.CREATED
        }
        return FileChangeKind.MODIFIED
    }

    private fun statsFromText(
        input: JsonObject,
        action: FileToolAction,
        metadata: Map<String, JsonElement>,
    ): Pair<Int, Int> {
        findInt(metadataObject(metadata), listOf("additions", "added", "insertions"))?.let { added ->
            val removed = findInt(metadataObject(metadata), listOf("deletions", "removed")) ?: 0
            return added to removed
        }
        metadata["diff"]?.stringOrNull()?.takeIf { it.isNotBlank() }?.let { diff ->
            countUnifiedDiff(diff)?.let { return it }
        }
        val diffText = findString(input, PATCH_TEXT_KEYS)
        if (diffText != null) {
            countUnifiedDiff(diffText)?.let { return it }
        }
        val editPairs = mutableListOf<Pair<Int, Int>>()
        val edits = (input["edits"] ?: input["ReplacementChunks"] ?: input["replacementChunks"]) as? JsonArray
        if (edits != null) {
            edits.forEach { edit ->
                val obj = edit as? JsonObject ?: return@forEach
                val oldText =
                    obj.string("oldString") ?: obj.string("old_string") ?: obj.string("oldText")
                        ?: obj.string("TargetContent") ?: obj.string("target_content")
                val newText =
                    obj.string("newString") ?: obj.string("new_string") ?: obj.string("newText")
                        ?: obj.string("ReplacementContent") ?: obj.string("replacement_content")
                editPairs += lineCount(newText) to lineCount(oldText)
            }
            if (editPairs.isNotEmpty()) {
                return editPairs.sumOf { it.first } to editPairs.sumOf { it.second }
            }
        }
        val oldText =
            input.string("oldString") ?: input.string("old_string") ?: input.string("oldText")
                ?: input.string("TargetContent") ?: input.string("target_content")
        val newText =
            input.string("newString") ?: input.string("new_string") ?: input.string("newText")
                ?: input.string("ReplacementContent") ?: input.string("replacement_content")
                ?: input.string("CodeContent") ?: input.string("content") ?: input.string("contents")
                ?: input.string("Content") ?: input.string("file_text")
        if (oldText != null || newText != null) {
            val added = lineCount(newText)
            val removed = if (action == FileToolAction.EDIT || oldText != null) lineCount(oldText) else 0
            return added to removed
        }
        if (action == FileToolAction.DELETE) {
            val removed = input["oldText"]?.let { lineCount(it.stringOrNull()) } ?: 0
            return 0 to removed
        }
        return 0 to 0
    }

    private fun metadataObject(metadata: Map<String, JsonElement>): JsonElement? =
        metadata["metadata"] ?: metadata["meta"]
            ?: metadata.values.firstOrNull {
                it is JsonObject &&
                    (changeKindFromMetadata(it) != null || findInt(it, listOf("additions", "added", "deletions", "removed")) != null)
            }

    private fun collectMetadata(
        input: JsonElement?,
        output: JsonElement?,
        state: Map<String, JsonElement>,
    ): Map<String, JsonElement> {
        val result = linkedMapOf<String, JsonElement>()
        fun merge(element: JsonElement?, depth: Int) {
            if (element == null || depth > 4) return
            when (element) {
                is JsonObject -> {
                    for (key in listOf("metadata", "meta", "data", "result", "output")) {
                        val child = element[key]
                        if (child is JsonObject) merge(child, depth + 1)
                    }
                    for (key in METADATA_KEYS) {
                        element[key]?.let { if (it !is JsonNull) result.putIfAbsent(key, it) }
                    }
                }
                is JsonPrimitive -> {
                    if (element.isString) {
                        val text = element.contentOrNull?.trim().orEmpty()
                        if (text.startsWith("{") || text.startsWith("[")) {
                            val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull()
                            if (parsed != null) merge(parsed, depth + 1)
                        }
                    }
                }
                else -> Unit
            }
        }
        merge(output, 0)
        merge(input, 0)
        state["metadata"]?.let { merge(it, 0) }
        state["meta"]?.let { merge(it, 0) }
        return result
    }

    private fun changeKindFromMetadata(metadata: Map<String, JsonElement>): FileChangeKind? {
        for (key in listOf("operation", "kind", "type", "action", "changeType", "fileOperation")) {
            val value = metadata[key].metadataKeyword() ?: continue
            when {
                value in CREATE_VALUES || value.contains("create") || value == "add" || value == "added" || value == "new" ->
                    return FileChangeKind.CREATED
                value in DELETE_VALUES || value.contains("delete") || value.contains("remove") || value == "unlinked" ->
                    return FileChangeKind.DELETED
                value in EDIT_VALUES || value.contains("update") || value.contains("edit") || value.contains("modify") || value == "replace" || value == "patch" ->
                    return FileChangeKind.MODIFIED
            }
        }
        return null
    }

    private fun inferKindFromDiff(diff: String?): FileChangeKind? {
        val text = diff ?: return null
        if (text.contains("--- /dev/null") || text.contains("new file mode") || text.contains("*** Add File:")) {
            return FileChangeKind.CREATED
        }
        if (text.contains("+++ /dev/null") || text.contains("deleted file mode") || text.contains("*** Delete File:")) {
            return FileChangeKind.DELETED
        }
        return null
    }

    private fun countUnifiedDiff(diff: String): Pair<Int, Int>? {
        var added = 0
        var removed = 0
        var seenHeader = false
        for (line in diff.lines()) {
            when {
                line.startsWith("+++") || line.startsWith("---") || line.startsWith("@@") || line.startsWith("diff --git") -> {
                    if (line.startsWith("+++") || line.startsWith("---")) seenHeader = true
                }
                line.startsWith("+") -> {
                    added++
                    seenHeader = true
                }
                line.startsWith("-") -> {
                    removed++
                    seenHeader = true
                }
            }
        }
        return if (seenHeader) added to removed else null
    }

    private fun pathOf(obj: JsonObject): String? {
        for (key in PATH_KEYS) {
            obj[key]?.stringOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        // Antigravity replace tools sometimes nest the target under an object.
        for (key in listOf("target", "file")) {
            (obj[key] as? JsonObject)?.let { nested -> pathOf(nested)?.let { return it } }
        }
        return null
    }

    private fun findString(element: JsonElement?, keys: List<String>, depth: Int = 0): String? {
        if (element == null || depth > 4) return null
        when (element) {
            is JsonObject -> {
                for (key in keys) {
                    element[key]?.stringOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
                }
                for (value in element.values) {
                    findString(value, keys, depth + 1)?.let { return it }
                }
            }
            is JsonArray -> element.forEach { findString(it, keys, depth + 1)?.let { found -> return found } }
            is JsonPrimitive -> {
                if (element.isString) {
                    val text = element.contentOrNull?.trim().orEmpty()
                    if (text.startsWith("{") || text.startsWith("[")) {
                        val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull()
                        if (parsed != null) return findString(parsed, keys, depth + 1)
                    }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun findInt(element: JsonElement?, keys: List<String>, depth: Int = 0): Int? {
        if (element == null || depth > 4) return null
        when (element) {
            is JsonObject -> {
                for (key in keys) {
                    val primitive = element[key] as? JsonPrimitive ?: continue
                    if (!primitive.isString) {
                        primitive.intOrNull?.let { return it }
                        primitive.doubleOrNull?.let { return it.toInt() }
                    }
                }
                element.values.forEach { findInt(it, keys, depth + 1)?.let { found -> return found } }
            }
            is JsonArray -> element.forEach { findInt(it, keys, depth + 1)?.let { found -> return found } }
            is JsonPrimitive -> {
                if (element.isString) {
                    val text = element.contentOrNull?.trim().orEmpty()
                    if (text.startsWith("{") || text.startsWith("[")) {
                        val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull()
                        if (parsed != null) return findInt(parsed, keys, depth + 1)
                    }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun flattenStrings(element: JsonElement?, depth: Int = 0): List<String> {
        if (element == null || depth > 4) return emptyList()
        return when (element) {
            is JsonPrimitive -> listOfNotNull(element.contentOrNull)
            is JsonArray -> element.flatMap { flattenStrings(it, depth + 1) }
            is JsonObject -> element.values.flatMap { flattenStrings(it, depth + 1) }
        }
    }

    private fun looksLikePatch(text: String): Boolean =
        text.contains("@@") || text.contains("+++ ") || text.contains("--- ") ||
            text.contains("*** Begin Patch") || text.contains("*** Add File:") ||
            text.contains("*** Update File:") || text.contains("*** Delete File:") ||
            text.contains("diff --git ")

    private fun normalizedToolName(tool: String): String =
        tool.trim().lowercase().substringAfterLast('/').substringAfterLast('\\').replace('-', '_').replace(' ', '_')

    private fun normalizePath(path: String): String =
        path.trim().replace('\\', '/').replace(Regex("/+"), "/").let { if (it.length > 1) it.trimEnd('/') else it }

    private fun normalizeDiffPath(path: String): String =
        normalizePath(path.removePrefix("a/").removePrefix("b/"))

    private fun lineCount(text: String?): Int {
        if (text.isNullOrEmpty()) return 0
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val trimmed = normalized.removeSuffix("\n")
        if (trimmed.isEmpty()) return if (normalized.isEmpty()) 0 else 1
        return trimmed.split('\n').size
    }

    private fun JsonElement?.stringOrNull(): String? =
        when (this) {
            is JsonPrimitive -> contentOrNull
            else -> null
        }

    /**
     * A change-kind keyword, either a plain string (`"update"`) or a tagged object (`{"type":"update"}`),
     * which is how Codex's fileChange item serializes its kind.
     */
    private fun JsonElement?.metadataKeyword(): String? =
        when (this) {
            is JsonPrimitive -> contentOrNull?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            is JsonObject -> {
                for (key in listOf("type", "kind", "operation", "action", "name", "value")) {
                    this[key].metadataKeyword()?.let { return it }
                }
                null
            }
            else -> null
        }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }

    private enum class FileToolAction { CREATE, WRITE, EDIT, DELETE, UNKNOWN }

    private companion object {
        const val MAX_JSON_DEPTH = 8
        const val MAX_JSON_STRING_PARSES = 32
        const val MAX_PATCH_CHARS = 32_000
        val COMPLETED_STATUSES = setOf("completed", "complete", "done", "success", "succeeded")
        val PATH_KEYS =
            listOf(
                "filePath", "file_path", "filepath", "path", "target_file", "targetFile",
                "TargetFile", "AbsolutePath", "absolute_path", "filename", "file",
            )
        val READ_ONLY_VERBS = listOf("read", "view", "grep", "glob", "list", "ls", "search", "find", "cat")
        val READ_ACTION_KINDS = setOf("read", "search", "think", "fetch")
        val NON_MUTATING_TOOL_KINDS = setOf("read", "search", "execute", "think", "fetch", "switch_mode")
        val READ_ACTIONS = setOf("read", "view", "list", "search", "grep", "glob")
        val PATCH_TEXT_KEYS = listOf("patchText", "patch_text", "patch", "diff")
        val STANDARD_ARGUMENT_KEYS =
            setOf(
                "filePath", "file_path", "filepath", "path", "target_file", "targetFile", "TargetFile",
                "AbsolutePath", "absolute_path", "filename", "file", "content", "contents", "CodeContent",
                "Content", "oldString", "newString", "old_string", "new_string", "command", "prompt",
                "patchText", "patch_text", "patch", "diff", "edits", "ReplacementChunks", "replacementChunks",
                "TargetContent", "ReplacementContent", "changes", "fileChanges", "files",
            )
        val METADATA_KEYS =
            listOf(
                "operation", "kind", "type", "action", "changeType", "fileOperation",
                "additions", "added", "insertions", "deletions", "removed", "diff", "patch", "exists",
            )
        val CREATE_VALUES = setOf("create", "created", "add", "added", "new")
        val DELETE_VALUES = setOf("delete", "deleted", "remove", "removed", "unlink")
        val EDIT_VALUES = setOf("update", "updated", "edit", "edited", "modify", "modified", "replace", "patch")
    }
}
