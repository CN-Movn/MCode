package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.OpenCodeMessage
import com.yugahashimoto.andcode.core.api.OpenCodeMessageInfo
import com.yugahashimoto.andcode.core.api.OpenCodePart
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.feature.chat.ChatPart
import com.yugahashimoto.andcode.feature.chat.SubagentMeta
import com.yugahashimoto.andcode.feature.chat.SubagentState
import com.yugahashimoto.andcode.feature.chat.toChatMessages
import com.yugahashimoto.andcode.feature.chat.toChatPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AntigravitySubagentTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    private fun resource(name: String): List<String> =
        javaClass.classLoader!!.getResourceAsStream("antigravity/$name")!!.bufferedReader().readLines().filter(String::isNotBlank)

    private fun transcriptRecords(): List<JsonObject> =
        resource("subagent-transcript.jsonl").map { json.parseToJsonElement(it) as JsonObject }

    private fun jsonl(vararg lines: String) = lines.joinToString("\n")

    private fun records(vararg lines: String) = lines.map { json.parseToJsonElement(it) as JsonObject }

    private fun launchedSubagent(): OpenCodePart {
        val partId = "agy-subagent-2-0"
        return OpenCodePart(
            id = partId,
            sessionId = "s1",
            messageId = "agy-message",
            type = "tool",
            tool = ANTIGRAVITY_SUBAGENT_TOOL,
            callID = partId,
            state =
                mapOf(
                    "status" to JsonPrimitive("running"),
                    "input" to
                        JsonObject(
                            mapOf(
                                "subagent_type" to JsonPrimitive("research"),
                                "description" to JsonPrimitive("Greeter"),
                                "prompt" to JsonPrimitive("Say hello in one word. Do not edit any files."),
                            ),
                        ),
                    SubagentPartState.SUBAGENT_TYPE_STATE_KEY to JsonPrimitive("research"),
                    SubagentPartState.SUBAGENT_AGENT_ID_STATE_KEY to JsonPrimitive(SUBAGENT_ID),
                    ANTIGRAVITY_SUBAGENT_LOG_URI_STATE_KEY to JsonPrimitive(SUBAGENT_LOG_URI),
                ),
        )
    }

    @Test
    fun `a launched subagent card carries the child's transcript path and maps to a chat run`() {
        val part = launchedSubagent()

        assertEquals(ANTIGRAVITY_SUBAGENT_TOOL, part.tool)
        assertEquals(SUBAGENT_LOG_URI, AntigravitySubagentTranscript.logUri(part))
        assertTrue(AntigravitySubagentTranscript.isRunning(part))

        val meta = part.toChatPart("m")!!.let { (it as ChatPart.Tool).subagent } as SubagentMeta.ClaudeRun
        assertEquals("research", meta.subagentType)
        assertEquals("Greeter", meta.description)
        assertEquals("Say hello in one word. Do not edit any files.", meta.prompt)
        assertEquals(SUBAGENT_ID, meta.agentId)
        assertEquals(SubagentState.STARTED, meta.state)
    }

    @Test
    fun `transcript fixture maps tool calls, tool output and the reply, and is finished`() {
        val snapshot = AntigravitySubagentTranscript.parse(transcriptRecords(), "p-sub", "s1")

        assertTrue(snapshot.finished)
        assertEquals(EXPECTED_REPLY, snapshot.reply)
        assertEquals(4, snapshot.recordCount)
        val tool = snapshot.parts.single { it.type == PART_TYPE_TOOL }
        assertEquals("send_message", tool.tool)
        val toolState = requireNotNull(tool.state)
        assertEquals(STATUS_COMPLETED, (toolState[KEY_STATUS] as JsonPrimitive).content)
        assertTrue((toolState["output"] as JsonPrimitive).content.contains("Message sent"))
        assertEquals(EXPECTED_REPLY, snapshot.parts.single { it.type == "text" }.text)
    }

    @Test
    fun `a child that is still calling tools is running with its last call running`() {
        val snapshot =
            AntigravitySubagentTranscript.parse(
                transcriptRecords().take(2),
                "p-sub",
                "s1",
            )

        assertFalse(snapshot.finished)
        assertNull(snapshot.reply)
        assertEquals("running", (requireNotNull(snapshot.parts.single().state)[KEY_STATUS] as JsonPrimitive).content)
    }

    @Test
    fun `a planner response with content and a tool call is not the end of the child`() {
        val snapshot =
            AntigravitySubagentTranscript.parse(
                records(
                    """{"step_index":1,"type":"PLANNER_RESPONSE","status":"DONE","content":"Looking",""" +
                        """"tool_calls":[{"name":"view_file","args":{"File":"a"}}]}""",
                    """{"step_index":2,"type":"GENERIC","status":"DONE","content":"file body"}""",
                ),
                "p",
                "s1",
            )

        assertFalse(snapshot.finished)
        assertEquals(listOf("text", PART_TYPE_TOOL), snapshot.parts.map { it.type })
        assertEquals(STATUS_COMPLETED, (requireNotNull(snapshot.parts[1].state)[KEY_STATUS] as JsonPrimitive).content)
    }

    @Test
    fun `applying a finished snapshot completes the card and the read-only view shows prompt, tool and reply`() {
        val launched = launchedSubagent()
        val snapshot = AntigravitySubagentTranscript.parse(transcriptRecords(), requireNotNull(launched.id), "s1")

        val done = AntigravitySubagentTranscript.apply(launched, snapshot, json)

        assertFalse(AntigravitySubagentTranscript.isRunning(done))
        assertTrue(requireNotNull(done.state)[SubagentPartState.SUBAGENT_PARTS_STATE_KEY] is JsonArray)
        val run = (done.toChatPart("m") as ChatPart.Tool).subagent as SubagentMeta.ClaudeRun
        assertEquals(SubagentState.FINISHED, run.state)
        assertEquals(EXPECTED_REPLY, run.resultPreview)
        assertEquals(2, run.parts.size)

        val messages = run.toChatMessages()
        assertEquals(2, messages.size)
        assertTrue(messages[0].isUser)
        assertEquals(1, messages[1].parts.filterIsInstance<ChatPart.Tool>().size)
        assertEquals(1, messages[1].parts.filterIsInstance<ChatPart.Text>().size)
    }

    @Test
    fun `reads a transcript from disk and skips a half-written last line`() {
        val file = temp.newFile("transcript.jsonl")
        file.writeText(jsonl(resource("subagent-transcript.jsonl").first(), """{"step_index":1,"type":"PLANNER_RESP"""))

        val records = AntigravitySubagentTranscript.readRecords(file, json)

        assertEquals(1, records.size)
    }

    @Test
    fun `maps a guest log uri into the rootfs and refuses to leave it`() {
        val rootfs = temp.newFolder("rootfs")
        val uri = "file:///root/.gemini/antigravity-cli/brain/c1/.system_generated/logs/transcript.jsonl"

        val mapped = AntigravitySubagentTranscript.hostFile(rootfs, uri)

        assertNotNull(mapped)
        assertEquals(File(rootfs, "root/.gemini/antigravity-cli/brain/c1/.system_generated/logs/transcript.jsonl"), mapped)
        assertEquals(File(rootfs, "root/a b.jsonl"), AntigravitySubagentTranscript.hostFile(rootfs, "file:///root/a%20b.jsonl"))
        assertNull(AntigravitySubagentTranscript.hostFile(rootfs, "file:///root/../../etc/passwd"))
        assertNull(AntigravitySubagentTranscript.hostFile(rootfs, "https://example.com/x"))
        assertNull(AntigravitySubagentTranscript.hostFile(rootfs, "file:///"))
        assertNull(AntigravitySubagentTranscript.hostFile(rootfs, "relative/path"))
    }

    @Test
    fun `message store replaces a stored part by id and reports a miss`() {
        val store = AntigravityMessageStore(File(temp.root, "messages.json"), json)
        val part = launchedSubagent()
        val message =
            OpenCodeMessage(
                info =
                    OpenCodeMessageInfo(
                        id = requireNotNull(part.messageId),
                        sessionId = "s1",
                        role = "assistant",
                        time = OpenCodeTime(1, 1, 1),
                    ),
                parts = listOf(part),
            )
        store.append("s1", message)

        val done = AntigravitySubagentTranscript.settled(part, STATUS_COMPLETED)
        assertTrue(store.replacePart("s1", done))
        val stored = store.list("s1").single().parts.single { it.id == part.id }
        assertFalse(AntigravitySubagentTranscript.isRunning(stored))
        assertFalse(store.replacePart("s1", OpenCodePart(id = "missing", type = PART_TYPE_TOOL)))
        assertFalse(store.replacePart("other", done))
    }

    private companion object {
        private const val EXPECTED_REPLY = "Hello"
        private const val STATUS_COMPLETED = "completed"
        private const val KEY_STATUS = "status"
        private const val PART_TYPE_TOOL = "tool"
        private const val SUBAGENT_ID = "71a34dec-6b3b-49ac-a265-83fb0f7b0e0f"
        private const val SUBAGENT_LOG_URI =
            "file:///root/.gemini/antigravity-cli/brain/71a34dec-6b3b-49ac-a265-83fb0f7b0e0f/.system_generated/logs/transcript.jsonl"
    }
}
