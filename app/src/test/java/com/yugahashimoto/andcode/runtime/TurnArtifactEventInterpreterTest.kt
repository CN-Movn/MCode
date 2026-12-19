package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import com.yugahashimoto.andcode.core.api.OpenCodePart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers the structured-only tool-part normalization for turn artifact cards. */
class TurnArtifactEventInterpreterTest {
    private val interpreter = TurnArtifactEventInterpreter(now = { 1_000L })

    @Test
    fun `opencode write and edit parts become file change events with captured diffs`() {
        val write =
            changes(
                toolPart(
                    tool = "write",
                    callId = "w1",
                    input = json("""{"filePath":"src/New.kt","content":"a\nb\nc\n"}"""),
                    output = JsonPrimitive("Wrote file successfully."),
                    extra = mapOf("metadata" to json("""{"filepath":"src/New.kt","exists":false}""")),
                ),
            )
        val writeChange = write.changes.single()
        assertEquals("src/New.kt", writeChange.path)
        assertEquals(FileChangeKind.CREATED, writeChange.kind)
        assertEquals(3, writeChange.additions)
        assertEquals(0, writeChange.deletions)
        val writePatch = requireNotNull(writeChange.patch)
        assertTrue(writePatch.contains("--- /dev/null"))
        assertTrue(writePatch.contains("+a"))
        assertTrue(writePatch.contains("+b"))
        assertTrue(writePatch.contains("+c"))

        val edit =
            changes(
                toolPart(
                    tool = "edit",
                    callId = "e1",
                    input = json("""{"filePath":"src/New.kt","oldString":"a\nb","newString":"a\nB\nc"}"""),
                ),
            )
        val editChange = edit.changes.single()
        assertEquals("src/New.kt", editChange.path)
        assertEquals(FileChangeKind.MODIFIED, editChange.kind)
        assertEquals(3, editChange.additions)
        assertEquals(2, editChange.deletions)
        val editPatch = requireNotNull(editChange.patch)
        assertTrue(editPatch.contains("-b"))
        assertTrue(editPatch.contains("+B"))
    }

    @Test
    fun `edit metadata diff is preferred as the captured patch`() {
        val diff =
            "Index: /workspace/src/A.kt\n===================================================================\n" +
                "--- /workspace/src/A.kt\n+++ /workspace/src/A.kt\n@@ -1 +1 @@\n-old\n+new\n"
        val edit =
            changes(
                toolPart(
                    tool = "edit",
                    input = json("""{"filePath":"/workspace/src/A.kt","oldString":"old","newString":"new"}"""),
                    extra = mapOf("metadata" to json("""{"diff":${JsonPrimitive(diff)}}""")),
                ),
            ).changes.single()
        assertEquals(diff.trimEnd('\n'), edit.patch)
    }

    @Test
    fun `created write captures a new file patch while overwriting write has none`() {
        val created =
            changes(
                toolPart(
                    tool = "write",
                    input = json("""{"filePath":"/workspace/plan.md","content":"one\ntwo\n"}"""),
                    extra = mapOf("metadata" to json("""{"filepath":"/workspace/plan.md","exists":false}""")),
                ),
            ).changes.single()
        val patch = requireNotNull(created.patch)
        assertTrue(patch.contains("+++ b/workspace/plan.md"))
        assertTrue(patch.contains("@@ -0,0 +1,2 @@"))
        assertTrue(patch.contains("+one"))
        assertTrue(patch.contains("+two"))

        val overwritten =
            changes(
                toolPart(
                    tool = "write",
                    input = json("""{"filePath":"/workspace/plan.md","content":"one\ntwo\n"}"""),
                    extra = mapOf("metadata" to json("""{"filepath":"/workspace/plan.md","exists":true}""")),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.MODIFIED, overwritten.kind)
        assertEquals(null, overwritten.patch)
    }

    @Test
    fun `overwriting an existing file through write is a modification`() {
        val event =
            changes(
                toolPart(
                    tool = "write",
                    input = json("""{"filePath":"README.md","content":"x\ny\n"}"""),
                    extra = mapOf("metadata" to json("""{"filepath":"README.md","exists":true}""")),
                ),
            )
        val change = event.changes.single()
        assertEquals(FileChangeKind.MODIFIED, change.kind)
        assertEquals(2, change.additions)
    }

    @Test
    fun `tool diffs are captured from edit metadata and synthesized for new writes`() {
        val diff = "--- a/src/A.kt\n+++ b/src/A.kt\n@@ -1 +1 @@\n-old\n+new"
        val escaped = diff.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        val edit =
            changes(
                toolPart(
                    tool = "edit",
                    callId = "e-diff",
                    input = json("""{"filePath":"src/A.kt","oldString":"old","newString":"new"}"""),
                    output = JsonPrimitive("Edit applied successfully."),
                    extra = mapOf("metadata" to json("""{"diff":"$escaped"}""")),
                ),
            ).changes.single()
        assertEquals(diff, edit.patch)

        val write =
            changes(
                toolPart(
                    tool = "write",
                    callId = "w-diff",
                    input = json("""{"filePath":"src/New.kt","content":"one\ntwo\n"}"""),
                    extra = mapOf("metadata" to json("""{"exists":false}""")),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.CREATED, write.kind)
        assertEquals(
            "--- /dev/null\n+++ b/src/New.kt\n@@ -0,0 +1,2 @@\n+one\n+two",
            write.patch,
        )
    }

    @Test
    fun `acp edit output wrapper keeps the edit path counts and metadata diff as patch`() {
        val diff =
            "Index: /workspace/notes.md\n===================================================================\n" +
                "--- /workspace/notes.md\n+++ /workspace/notes.md\n@@ -3,4 +3,5 @@\n keep\n+added\n keep2\n keep3"
        val output =
            json(
                """
                {"output":"Edit applied successfully.","metadata":{"diagnostics":{},"diff":${JsonPrimitive(diff)}}}
                """.trimIndent(),
            )
        val event =
            changes(
                toolPart(
                    tool = "notes.md",
                    callId = "edit-acp",
                    input =
                        json(
                            """{"filePath":"/workspace/notes.md","oldString":"keep\nkeep2\nkeep3","newString":"keep\nadded\nkeep2\nkeep3"}""",
                        ),
                    output = output,
                ),
            ).changes.single()
        assertEquals("/workspace/notes.md", event.path)
        assertEquals(FileChangeKind.MODIFIED, event.kind)
        assertEquals(1, event.additions)
        assertEquals(0, event.deletions)
        assertEquals(diff, event.patch)
    }

    @Test
    fun `opencode apply_patch patchText is parsed into per-file changes`() {
        val patch =
            """
            *** Begin Patch
            *** Add File: docs/new.md
            +hello
            +world
            *** Update File: src/App.kt
            @@
            -old
            +new
            +extra
            *** Delete File: tmp/old.txt
            *** End Patch
            """.trimIndent()
        val record =
            changes(
                toolPart(
                    tool = "apply_patch",
                    input = json("""{"patchText":${JsonPrimitive(patch)}}"""),
                ),
            )
        val byPath = record.changes.associateBy { it.path }
        assertEquals(setOf("docs/new.md", "src/App.kt", "tmp/old.txt"), byPath.keys)
        assertEquals(FileChangeKind.CREATED, byPath.getValue("docs/new.md").kind)
        assertEquals(2, byPath.getValue("docs/new.md").additions)
        assertEquals(FileChangeKind.MODIFIED, byPath.getValue("src/App.kt").kind)
        assertEquals(2, byPath.getValue("src/App.kt").additions)
        assertEquals(1, byPath.getValue("src/App.kt").deletions)
        assertEquals(FileChangeKind.DELETED, byPath.getValue("tmp/old.txt").kind)
    }

    @Test
    fun `codex fileChange patch item handles string and tagged kinds`() {
        val input =
            json(
                """
                [
                  {"path":"src/Main.kt","kind":"update","diff":"@@ -1,2 +1,2 @@\n keep\n-old\n+new"},
                  {"path":"src/Added.kt","kind":{"type":"add"},"diff":"@@ -0,0 +1,2 @@\n+one\n+two"},
                  {"path":"src/Gone.kt","kind":{"type":"delete"},"diff":"@@ -1 +0,0 @@\n-bye"}
                ]
                """.trimIndent(),
            )
        val byPath =
            changes(toolPart(tool = "patch", input = json("""{"changes":$input}""")))
                .changes
                .associateBy { it.path }
        assertEquals(FileChangeKind.MODIFIED, byPath.getValue("src/Main.kt").kind)
        assertEquals(1, byPath.getValue("src/Main.kt").additions)
        assertEquals(1, byPath.getValue("src/Main.kt").deletions)
        assertEquals(FileChangeKind.CREATED, byPath.getValue("src/Added.kt").kind)
        assertEquals(2, byPath.getValue("src/Added.kt").additions)
        assertEquals(FileChangeKind.DELETED, byPath.getValue("src/Gone.kt").kind)
        assertEquals(1, byPath.getValue("src/Gone.kt").deletions)
    }

    @Test
    fun `codex fileChange as a path keyed map is supported`() {
        val input =
            json(
                """
                {
                  "docs/report.md": {"kind": "update", "diff": "@@ -1 +1 @@\n-old\n+new"},
                  "docs/fresh.md": {"kind": "add", "diff": "@@ -0,0 +1 @@\n+hi"}
                }
                """.trimIndent(),
            )
        val byPath =
            changes(toolPart(tool = "patch", input = json("""{"fileChanges":$input}""")))
                .changes
                .associateBy { it.path }
        assertEquals(FileChangeKind.MODIFIED, byPath.getValue("docs/report.md").kind)
        assertEquals(1, byPath.getValue("docs/report.md").additions)
        assertEquals(FileChangeKind.CREATED, byPath.getValue("docs/fresh.md").kind)
    }

    @Test
    fun `read-only and search tools never record file changes`() {
        val parts =
            listOf(
                toolPart(tool = "read", input = json("""{"filePath":"README.md"}""")),
                toolPart(tool = "Read README.md", callId = "c2", input = json("""{"filePath":"README.md"}""")),
                toolPart(tool = "grep", callId = "c3", input = json("""{"pattern":"foo","path":"src"}""")),
                toolPart(
                    tool = "view_file",
                    callId = "c4",
                    input = json("""{"AbsolutePath":"/workspace/a.kt"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("read")),
                ),
                toolPart(
                    tool = "list_dir",
                    callId = "c5",
                    input = json("""{"DirectoryPath":"/workspace"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("search")),
                ),
                toolPart(
                    tool = "bash",
                    callId = "c6",
                    input = json("""{"command":"ls -la"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("execute")),
                ),
            )
        parts.forEach { part ->
            assertTrue("expected no events for ${part.tool}", interpret(part).isEmpty())
        }
    }

    @Test
    fun `failed and running tool parts produce nothing`() {
        val failed =
            toolPart(
                tool = "write",
                status = "error",
                input = json("""{"filePath":"a.txt","content":"x"}"""),
            )
        val running =
            toolPart(
                tool = "write",
                status = "running",
                input = json("""{"filePath":"a.txt","content":"x"}"""),
            )
        assertTrue(interpret(failed).isEmpty())
        assertTrue(interpret(running).isEmpty())
    }

    @Test
    fun `assistant text mentioning a file path is never parsed`() {
        val part =
            OpenCodePart(
                id = "m1:text",
                sessionId = "s1",
                messageId = "m1",
                type = "text",
                text = "I changed src/Main.kt and delivered docs/report.docx",
            )
        assertTrue(interpreter.interpret(OpenCodeEvent.MessagePartUpdated(part)).isEmpty())
    }

    @Test
    fun `acp tool kinds classify edit delete and create correctly`() {
        val created =
            changes(
                toolPart(
                    tool = "Write file",
                    callId = "a1",
                    input = json("""{"filePath":"docs/plan.md","content":"line one\nline two"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("edit")),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.CREATED, created.kind)
        assertEquals(2, created.additions)

        val modified =
            changes(
                toolPart(
                    tool = "Edit file",
                    callId = "a2",
                    input = json("""{"filePath":"docs/plan.md","oldString":"line one","newString":"line 1"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("edit")),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.MODIFIED, modified.kind)
        assertEquals(1, modified.additions)
        assertEquals(1, modified.deletions)

        val deleted =
            changes(
                toolPart(
                    tool = "Delete file",
                    callId = "a3",
                    input = json("""{"filePath":"docs/old.md"}"""),
                    extra = mapOf("toolKind" to JsonPrimitive("delete")),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.DELETED, deleted.kind)
    }

    @Test
    fun `antigravity write and replace tool payloads are recorded`() {
        val created =
            changes(
                toolPart(
                    tool = "write_to_file",
                    callId = "g1",
                    input =
                        json(
                            """{"TargetFile":"src/New.kt","CodeContent":"a\nb","Overwrite":false}""",
                        ),
                ),
            ).changes.single()
        assertEquals("src/New.kt", created.path)
        assertEquals(FileChangeKind.CREATED, created.kind)
        assertEquals(2, created.additions)

        val overwritten =
            changes(
                toolPart(
                    tool = "write_to_file",
                    callId = "g2",
                    input = json("""{"TargetFile":"src/New.kt","CodeContent":"a\nb","Overwrite":true}"""),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.MODIFIED, overwritten.kind)

        val replaced =
            changes(
                toolPart(
                    tool = "replace_file_content",
                    callId = "g3",
                    input =
                        json(
                            """{"TargetFile":"src/New.kt","TargetContent":"a\nb","ReplacementContent":"a\nB\nc"}""",
                        ),
                ),
            ).changes.single()
        assertEquals(FileChangeKind.MODIFIED, replaced.kind)
        assertEquals(3, replaced.additions)
        assertEquals(2, replaced.deletions)
    }

    @Test
    fun `present output wrapped in codex mcp content text yields delivered files only`() {
        val snapshotJson =
            """
            {"ok":true,"files":[{"path":"docs/report.docx","displayPath":"docs/report.docx",
            "name":"report.docx","description":"季度报告","snapshotId":"snap_abc123","sha256":"deadbeef",
            "sizeBytes":1234,"mime":"application/vnd.openxmlformats-officedocument.wordprocessingml.document"}]}
            """.trimIndent()
        val output =
            json(
                """
                {"content":[{"type":"text","text":${JsonPrimitive(snapshotJson)}}],"isError":false}
                """.trimIndent(),
            )
        val events =
            interpret(
                toolPart(
                    tool = "present",
                    callId = "p1",
                    input = json("""{"files":[{"path":"docs/report.docx","description":"ignored"}]}"""),
                    output = output,
                ),
            )
        assertEquals(1, events.size)
        val presented = events.single() as OpenCodeEvent.DeliverablesPresented
        assertEquals("s1", presented.sessionId)
        assertEquals("p1", presented.callId)
        val file = presented.files.single()
        assertEquals("docs/report.docx", file.path)
        assertEquals("report.docx", file.name)
        assertEquals("季度报告", file.description)
        assertEquals("snap_abc123", file.snapshotId)
        assertEquals("deadbeef", file.sha256)
        assertEquals(1234L, file.sizeBytes)
    }

    @Test
    fun `present output as a plain json string from opencode mcp works and description falls back to input`() {
        val snapshotJson =
            """
            {"ok":true,"files":[{"path":"report.docx","displayPath":"report.docx","name":"report.docx",
            "snapshotId":"snap_xyz","sha256":"cafe","sizeBytes":99,"mime":"application/octet-stream"}]}
            """.trimIndent()
        val events =
            interpret(
                toolPart(
                    tool = "and-code-present_present",
                    callId = "p2",
                    input = json("""{"files":[{"path":"report.docx","description":"最终稿"}]}"""),
                    output = JsonPrimitive(snapshotJson),
                ),
            )
        val presented = events.single() as OpenCodeEvent.DeliverablesPresented
        assertEquals("最终稿", presented.files.single().description)
        assertEquals("snap_xyz", presented.files.single().snapshotId)
    }

    @Test
    fun `present with an error text is ignored and does not become a delivered file`() {
        val events =
            interpret(
                toolPart(
                    tool = "present",
                    input = json("""{"files":[{"path":"missing.docx"}]}"""),
                    output =
                        JsonPrimitive(
                            """{"content":[{"type":"text","text":"File not found: missing.docx"}],"isError":true}""",
                        ),
                ),
            )
        assertTrue(events.isEmpty())
    }

    @Test
    fun `primitive tool outputs never recurse and still yield events`() {
        val primitiveOutputs = listOf("42", "true", "null", "\"plain text\"", "{}", "[]", "[1,2,3]")
        primitiveOutputs.forEachIndexed { index, outputText ->
            val events =
                interpret(
                    toolPart(
                        tool = "write",
                        callId = "primitive-$index",
                        input = json("""{"filePath":"src/A.kt","content":"x"}"""),
                        output = JsonPrimitive(outputText),
                    ),
                )
            val change = events.single() as OpenCodeEvent.TurnFileChangesRecorded
            assertEquals("src/A.kt", change.changes.single().path)
        }
        val presentEvents =
            interpret(
                toolPart(
                    tool = "present",
                    callId = "present-primitive",
                    input = json("""{"files":[{"path":"docs/report.docx"}]}"""),
                    output = JsonPrimitive("42"),
                ),
            )
        assertTrue(presentEvents.isEmpty())
    }

    @Test
    fun `double encoded present output still yields delivered files`() {
        val snapshotJson =
            """{"ok":true,"files":[{"path":"docs/report.docx","name":"report.docx","snapshotId":"snap_double","sha256":"feed","sizeBytes":42}]}"""
        val doubleEncoded = JsonPrimitive(snapshotJson).toString()
        val events =
            interpret(
                toolPart(
                    tool = "present",
                    callId = "present-double",
                    input = json("""{"files":[{"path":"docs/report.docx"}]}"""),
                    output = JsonPrimitive(doubleEncoded),
                ),
            )
        val presented = events.single() as OpenCodeEvent.DeliverablesPresented
        val file = presented.files.single()
        assertEquals("docs/report.docx", file.path)
        assertEquals("snap_double", file.snapshotId)
        assertEquals("feed", file.sha256)
        assertEquals(42L, file.sizeBytes)
    }

    @Test
    fun `deeply nested json strings stop at the depth limit`() {
        var nested: JsonElement = json("""{"files":[{"path":"a.txt","snapshotId":"snap_nested","sha256":"aa"}]}""")
        repeat(20) {
            nested = JsonPrimitive(nested.toString())
        }
        val events =
            interpret(
                toolPart(
                    tool = "present",
                    input = json("""{"files":[{"path":"a.txt"}]}"""),
                    output = nested,
                ),
            )
        // Beyond MAX_JSON_DEPTH the payload is intentionally ignored instead of recursing.
        assertTrue(events.isEmpty())
    }

    @Test
    fun `present events carry the part session message and timestamp`() {
        val snapshotJson = """{"ok":true,"files":[{"path":"a.txt","name":"a.txt","snapshotId":"snap_1","sha256":"aa"}]}"""
        val part =
            toolPart(
                tool = "present",
                callId = "call-9",
                sessionId = "session-7",
                messageId = "msg-3",
                input = json("""{"files":[{"path":"a.txt"}]}"""),
                output = JsonPrimitive(snapshotJson),
            )
        val event =
            interpreter.interpret(OpenCodeEvent.MessagePartUpdated(part)).single()
                as OpenCodeEvent.DeliverablesPresented
        assertEquals("session-7", event.sessionId)
        assertEquals("msg-3", event.messageId)
        assertEquals("call-9", event.callId)
        assertEquals(1_000L, event.timestamp)
        assertFalse(event.files.single().snapshotId.isBlank())
    }

    private fun interpret(part: OpenCodePart): List<OpenCodeEvent> =
        interpreter.interpret(OpenCodeEvent.MessagePartUpdated(part))

    private fun changes(part: OpenCodePart): OpenCodeEvent.TurnFileChangesRecorded =
        interpret(part).filterIsInstance<OpenCodeEvent.TurnFileChangesRecorded>().single()

    private fun toolPart(
        tool: String,
        input: JsonElement? = null,
        output: JsonElement? = null,
        status: String = "completed",
        extra: Map<String, JsonElement> = emptyMap(),
        sessionId: String = "s1",
        callId: String = "call-1",
        messageId: String = "m1",
    ): OpenCodePart =
        OpenCodePart(
            id = "$messageId:tool:$callId",
            sessionId = sessionId,
            messageId = messageId,
            type = "tool",
            tool = tool,
            callID = callId,
            state =
                buildMap {
                    put("status", JsonPrimitive(status))
                    input?.let { put("input", it) }
                    output?.let { put("output", it) }
                    putAll(extra)
                },
        )

    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)
}
