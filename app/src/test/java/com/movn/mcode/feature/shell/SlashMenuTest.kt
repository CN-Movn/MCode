package com.movn.mcode.feature.shell

import com.yugahashimoto.andcode.core.api.OpenCodeCommand
import com.yugahashimoto.andcode.core.api.OpenCodeSkill
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.local.codexCommandParams
import org.junit.Assert.*
import org.junit.Test

class SlashMenuTest {
    private fun names(agent: LocalAgent, chat: Boolean = true) =
        slashItems(agent, emptyList(), emptyList(), chat, false).map { it.name }

    @Test fun agentCommands() {
        assertTrue(names(LocalAgent.CODEX).containsAll(listOf("compact", "review", "model", "resume")))
        assertTrue(names(LocalAgent.OPEN_CODE).containsAll(listOf("models", "sessions", "compact")))
        assertFalse("review" in names(LocalAgent.OPEN_CODE))
        assertFalse("compact" in names(LocalAgent.CODEX, false))
        assertFalse("compact" in names(LocalAgent.ANTIGRAVITY))
        assertTrue("context" in names(LocalAgent.ANTIGRAVITY))
    }

    @Test fun catalogDeduplicatesAndKeepsSkills() {
        val entries = slashItems(LocalAgent.ANTIGRAVITY,
            listOf(OpenCodeCommand("compact"), OpenCodeCommand("plan")),
            listOf(OpenCodeSkill("plan")), true, false)
        assertTrue(entries.single { it.name == "plan" }.skill)
        assertTrue(entries.any { it.name == "compact" })
        assertFalse(entries.any { it.name == "attach" })
    }

    @Test fun queryStopsAtArgumentsAndPaths() {
        assertEquals("", slashQuery("/"))
        assertEquals("rev", slashQuery("/rev"))
        assertNull(slashQuery("/review files"))
        assertNull(slashQuery("/sdcard/Download"))
        assertNull(slashQuery("a/b"))
    }

    @Test fun codexNativeTargets() {
        assertEquals(setOf("threadId"), codexCommandParams("a", "compact", "").keys)
        assertTrue(codexCommandParams("a", "review", "").toString().contains("uncommittedChanges"))
        assertTrue(codexCommandParams("a", "review", "check tests").toString().contains("check tests"))
    }
}
