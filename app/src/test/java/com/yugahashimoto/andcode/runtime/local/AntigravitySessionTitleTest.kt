package com.yugahashimoto.andcode.runtime.local

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The chat drawer's name for an Antigravity session.
 *
 * The CLI does not name its conversations, so without this every chat sat in the drawer as
 * "Antigravity" no matter what it was about - the same gap [ClaudeCodeTarget] fills from the first
 * prompt, filled the same way here.
 */
class AntigravitySessionTitleTest {
    @get:Rule val folder = TemporaryFolder()

    private fun target(): AntigravityTarget = AntigravityTarget(AntigravityRuntime(folder.root, { null }))

    @Test
    fun `a new session falls back to the runtime name until it is named`() =
        runBlocking {
            val target = target()
            val session = target.createSession(null, "/workspace")
            assertEquals("Antigravity", session.title)
            assertEquals("Antigravity", target.listSessions(null).single().title)
        }

    @Test
    fun `an explicit title is kept`() =
        runBlocking {
            val target = target()
            val session = target.createSession("Refactor the parser", "/workspace")
            assertEquals("Refactor the parser", session.title)
            assertEquals("Refactor the parser", target.listSessions(null).single().title)
        }

    @Test
    fun `renaming is visible in the session list`() =
        runBlocking {
            val target = target()
            val session = target.createSession(null, "/workspace")
            assertEquals("Fix the login crash", target.renameSession(session.id, "Fix the login crash").title)
            assertEquals("Fix the login crash", target.listSessions(null).single().title)
        }

    /** A title survives a restart, so a reopened chat is not renamed back to the tool. */
    @Test
    fun `a title is persisted across runtime instances`() {
        runBlocking {
            val target = target()
            val session = target.createSession(null, "/workspace")
            target.renameSession(session.id, "Fix the login crash")
        }
        runBlocking {
            assertEquals("Fix the login crash", target().listSessions(null).single().title)
        }
    }

    @Test
    fun `a manual rename beats an automatic title that finishes later`() {
        val runtime = AntigravityRuntime(folder.root, { null })
        runtime.create("s1", "/workspace")
        assertTrue(runtime.setGeneratedSessionTitle("s1", "Provisional prompt title"))
        runtime.setSessionTitle("s1", "My manual title")
        assertFalse(runtime.setGeneratedSessionTitle("s1", "Auto summarized title"))
        assertEquals("My manual title", runtime.findSession("s1")?.title)
        assertEquals("My manual title", AntigravityRuntime(folder.root, { null }).findSession("s1")?.title)
    }

    @Test
    fun `an inherited explicit title is treated as manual and blocks auto naming`() {
        val runtime = AntigravityRuntime(folder.root, { null })
        runtime.create("s2", "/workspace", title = "Carried title")
        assertFalse(runtime.setGeneratedSessionTitle("s2", "Auto summarized title"))
        assertEquals("Carried title", runtime.findSession("s2")?.title)
    }

    @Test
    fun `automatic naming still fills an unnamed session`() {
        val runtime = AntigravityRuntime(folder.root, { null })
        runtime.create("s3", "/workspace")
        assertTrue(runtime.setGeneratedSessionTitle("s3", "Provisional prompt title"))
        assertTrue(runtime.setGeneratedSessionTitle("s3", "Auto summarized title"))
        assertEquals("Auto summarized title", runtime.findSession("s3")?.title)
    }
}
