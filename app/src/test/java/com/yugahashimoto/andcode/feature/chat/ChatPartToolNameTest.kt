package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.core.api.OpenCodePart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPartToolNameTest {
    @Test
    fun `todowrite keeps its tool name when ACP reports a human title on completion`() {
        val input =
            buildJsonObject {
                put(
                    "todos",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("content", "Write report")
                                put("status", "in_progress")
                                put("priority", "high")
                            },
                        )
                        add(
                            buildJsonObject {
                                put("content", "Run tests")
                                put("status", "pending")
                                put("priority", "medium")
                            },
                        )
                    },
                )
            }
        val tool =
            OpenCodePart(
                id = "m1:tool:call-1",
                sessionId = "s1",
                messageId = "m1",
                type = "tool",
                tool = "2 todos",
                callID = "call-1",
                state =
                    mapOf(
                        "status" to JsonPrimitive("completed"),
                        "toolKind" to JsonPrimitive("other"),
                        "input" to input,
                    ),
            ).toChatPart("m1") as ChatPart.Tool

        assertEquals("todowrite", tool.name)
        assertEquals(listOf("Write report", "Run tests"), tool.todos.map { it.content })
        assertEquals("in_progress", tool.todos.first().status)
    }

    @Test
    fun `todowrite is still recognized when an ACP replay omits the tool kind`() {
        val input =
            buildJsonObject {
                put(
                    "todos",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("content", "Ship")
                                put("status", "pending")
                                put("priority", "high")
                            },
                        )
                    },
                )
            }
        val tool =
            OpenCodePart(
                id = "m1:tool:call-2",
                sessionId = "s1",
                messageId = "m1",
                type = "tool",
                tool = "1 todos",
                callID = "call-2",
                state =
                    mapOf(
                        "status" to JsonPrimitive("completed"),
                        "input" to input,
                    ),
            ).toChatPart("m1") as ChatPart.Tool

        assertEquals("todowrite", tool.name)
        assertEquals(listOf("Ship"), tool.todos.map { it.content })
    }

    @Test
    fun `ACP file and shell tools recover canonical names from kind and input`() {
        fun part(
            name: String,
            kind: String,
            input: JsonObject,
        ) = OpenCodePart(
            id = "p-$name",
            sessionId = "s1",
            messageId = "m1",
            type = "tool",
            tool = name,
            callID = "p-$name",
            state =
                mapOf(
                    "status" to JsonPrimitive("completed"),
                    "toolKind" to JsonPrimitive(kind),
                    "input" to input,
                ),
        ).toChatPart("m1") as ChatPart.Tool

        assertEquals(
            "bash",
            part(
                name = "python3 make_doc.py",
                kind = "execute",
                input = buildJsonObject { put("command", JsonPrimitive("python3 make_doc.py")) },
            ).name,
        )
        assertEquals(
            "write",
            part(
                name = "make_doc.py",
                kind = "edit",
                input =
                    buildJsonObject {
                        put("filePath", JsonPrimitive("/workspace/make_doc.py"))
                        put("content", JsonPrimitive("print('ok')"))
                    },
            ).name,
        )
        assertEquals(
            "edit",
            part(
                name = "notes.md",
                kind = "edit",
                input =
                    buildJsonObject {
                        put("filePath", JsonPrimitive("notes.md"))
                        put("oldString", JsonPrimitive("a"))
                        put("newString", JsonPrimitive("b"))
                    },
            ).name,
        )
        assertTrue(
            part(
                name = "read",
                kind = "read",
                input = buildJsonObject { put("filePath", JsonPrimitive("notes.md")) },
            ).name == "read",
        )
    }
}
