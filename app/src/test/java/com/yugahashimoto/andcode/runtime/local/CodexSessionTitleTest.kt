package com.yugahashimoto.andcode.runtime.local

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Codex threads show their explicit name, never the generated first-prompt preview. */
class CodexSessionTitleTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun runtime() = CodexRuntime(temp.root, installedRuntimeProvider = { null })

    private fun thread(
        name: String? = null,
        preview: String? = null,
    ) = buildJsonObject {
        put("id", "thread-1")
        put("cwd", "/workspace/app")
        put("createdAt", 100)
        put("updatedAt", 200)
        if (name != null) put("name", name)
        if (preview != null) put("preview", preview)
    }

    @Test
    fun `a manually named thread keeps its name instead of the handoff preview`() {
        val session =
            runtime().threadToSession(
                thread(
                    name = "我的手动标题",
                    preview = "[MCode handoff context · OpenCode]\n...\n[/MCode handoff context]\n\n你随便画个图给我",
                ),
            )

        assertEquals("我的手动标题", session.title)
    }

    @Test
    fun `a host-side title survives a cold restart and wins over server and preview text`() {
        File(temp.root, "codex-session-titles.json").writeText("""{"thread-1":"手动标题"}""")

        val session =
            runtime().threadToSession(
                thread(
                    name = "server title",
                    preview = "你随便画个图给我",
                ),
            )

        assertEquals("手动标题", session.title)
    }

    @Test
    fun `an unnamed thread falls back to its preview and then the runtime name`() {
        assertEquals("你随便画个图给我", runtime().threadToSession(thread(preview = "你随便画个图给我")).title)
        assertEquals("Codex", runtime().threadToSession(thread()).title)
    }

    @Test
    fun `deleting a thread drops its host-side title`() {
        val runtime = runtime()
        runtime.threadToSession(thread(name = "server title", preview = "preview"))
        File(temp.root, "codex-session-titles.json").writeText("""{"thread-1":"手动标题"}""")

        runtime.forgetDeletedSession("thread-1")

        assertEquals("server title", runtime.threadToSession(thread(name = "server title", preview = "preview")).title)
    }
}
