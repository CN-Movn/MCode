package com.yugahashimoto.andcode.runtime.local

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRuntimeInstallerMcpTest {
    @Test
    fun `OpenCode built-in MCP servers run from the always-mounted workspace`() {
        val entry = LocalRuntimeInstaller.builtInMcpEntry("opencode", "/usr/local/bin/x.py", 120_000)

        assertEquals("local", entry.getString("type"))
        assertEquals("/workspace", entry.getString("cwd"))
        assertEquals("/usr/local/bin/x.py", entry.getJSONArray("command").getString(0))
        assertTrue(entry.getBoolean("enabled"))
        assertEquals(120_000, entry.getInt("timeout"))
    }

    @Test
    fun `Antigravity built-in MCP entry keeps its shell command shape`() {
        val entry = LocalRuntimeInstaller.builtInMcpEntry("antigravity", "/usr/local/bin/x.py", 120_000)

        assertEquals("/usr/local/bin/x.py", entry.getString("command"))
        assertEquals(1, entry.length())
    }

    @Test
    fun `delivery inherits the session directory after upgrade`() {
        val root = JSONObject()
        val mcp = JSONObject()
        mcp.put(
            "and-code-present",
            JSONObject()
                .put("type", "local")
                .put("command", org.json.JSONArray(listOf("/usr/local/bin/andcode-present-mcp.py")))
                .put("cwd", "/workspace")
                .put("enabled", true)
                .put("timeout", 120_000),
        )
        root.put("mcp", mcp)
        val file =
            java.io.File.createTempFile("opencode-", ".json").apply {
                writeText(root.toString())
                deleteOnExit()
            }
        val updated = mergeGuestJsonConfig(file) { value ->
            val section = value.optJSONObject("mcp") ?: JSONObject()
            section.put("and-code-present", LocalRuntimeInstaller.builtInMcpEntry("opencode", "/usr/local/bin/andcode-present-mcp.py", 120_000))
            value.put("mcp", section)
        }

        assertTrue(updated)
        val present = JSONObject(file.readText()).getJSONObject("mcp").getJSONObject("and-code-present")
        assertTrue(!present.has("cwd"))
    }
}
