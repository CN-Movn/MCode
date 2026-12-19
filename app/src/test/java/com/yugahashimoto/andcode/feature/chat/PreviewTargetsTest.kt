package com.yugahashimoto.andcode.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewTargetsTest {
    @Test
    fun `collects newest loopback urls from messages`() {
        val messages =
            listOf(
                ChatMessage(isUser = false, parts = listOf(ChatPart.Text("1", "start http://127.0.0.1:5173/"))),
                ChatMessage(
                    isUser = false,
                    parts = listOf(ChatPart.Text("2", "then http://localhost:3000 and https://example.com")),
                ),
            )

        assertEquals(
            listOf("http://localhost:3000", "http://127.0.0.1:5173/"),
            loopbackPreviewTargets(messages).map { target -> target.url },
        )
    }

    @Test
    fun `deduplicates repeated urls`() {
        val messages =
            listOf(
                ChatMessage(isUser = false, parts = listOf(ChatPart.Text("1", "http://localhost:3000"))),
                ChatMessage(isUser = false, parts = listOf(ChatPart.Text("2", "http://localhost:3000"))),
            )

        assertEquals(1, loopbackPreviewTargets(messages).size)
    }

    @Test
    fun `incremental cache updates changed and removed messages while keeping order`() {
        val cache = LoopbackPreviewTargetCache()
        val first = ChatMessage(isUser = false, id = "m1", parts = listOf(ChatPart.Text("1", "http://127.0.0.1:5173/")))
        val streaming = ChatMessage(isUser = false, id = "m2", parts = listOf(ChatPart.Text("2", "no link yet")))

        assertEquals(listOf("http://127.0.0.1:5173/"), cache.targets(listOf(first, streaming)).map { it.url })

        val updated = streaming.copy(parts = listOf(ChatPart.Text("2", "now http://localhost:3000")))
        assertEquals(
            listOf("http://localhost:3000", "http://127.0.0.1:5173/"),
            cache.targets(listOf(first, updated)).map { it.url },
        )
        assertEquals(
            listOf("http://localhost:3000"),
            cache.targets(listOf(updated)).map { it.url },
        )
        assertEquals(
            listOf("http://127.0.0.1:5173/"),
            cache.targets(listOf(first)).map { it.url },
        )
    }
}
