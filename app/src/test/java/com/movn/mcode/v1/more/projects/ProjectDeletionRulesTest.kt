package com.movn.mcode.v1.more.projects

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.data.repository.RuntimeSessionRef
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectDeletionRulesTest {
    private val download = workspace("/sdcard/Download")
    private val mcode = workspace("/sdcard/Download/MCode")

    private fun workspace(
        path: String,
        projectId: String? = null,
    ) = WorkspaceRef(id = path, name = path.substringAfterLast('/'), path = path, projectId = projectId)

    private fun session(
        id: String,
        directory: String?,
        projectId: String? = null,
        runtimeId: String = "local-android",
    ) = RuntimeSessionRef(
        runtimeId = runtimeId,
        agent = LocalAgent.OPEN_CODE,
        session =
            OpenCodeSession(
                id = id,
                directory = directory,
                projectId = projectId,
                time = OpenCodeTime(created = 1L, updated = 2L),
            ),
    )

    private fun bot(
        id: String,
        directory: String,
    ) = Bot(
        id = id,
        name = id,
        agent = AgentKind.OPENCODE,
        workingDirectory = directory,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
    )

    @Test
    fun `removing parent project keeps nested project chats and bots`() {
        val sessions =
            listOf(
                session("download-chat", "/sdcard/Download"),
                session("download-alias-chat", "/storage/emulated/0/Download/notes"),
                session("nested-chat", "/sdcard/Download/MCode"),
                session("nested-worktree-chat", "/sdcard/Download/MCode/.worktree/feature"),
            )
        val bots =
            listOf(
                bot("download-bot", "/sdcard/Download"),
                bot("download-alias-bot", "/storage/emulated/0/Download"),
                bot("nested-bot", "/sdcard/Download/MCode"),
            )

        val plan =
            ProjectDeletionRules.plan(
                target = download,
                knownProjects = listOf(download, mcode),
                sessions = sessions,
                bots = bots,
            )

        assertEquals(
            listOf("download-chat", "download-alias-chat"),
            plan.sessions.map { it.sessionId },
        )
        assertEquals(listOf("download-bot", "download-alias-bot"), plan.botIds)
    }

    @Test
    fun `deleting nested project removes only its own chats and bots`() {
        val sessions =
            listOf(
                session("download-chat", "/sdcard/Download"),
                session("nested-chat", "/sdcard/Download/MCode"),
                session("nested-worktree-chat", "/sdcard/Download/MCode/.worktree/feature"),
            )
        val bots =
            listOf(
                bot("download-bot", "/sdcard/Download"),
                bot("nested-bot", "/sdcard/Download/MCode"),
            )

        val plan =
            ProjectDeletionRules.plan(
                target = mcode,
                knownProjects = listOf(download, mcode),
                sessions = sessions,
                bots = bots,
            )

        assertEquals(
            listOf("nested-chat", "nested-worktree-chat"),
            plan.sessions.map { it.sessionId },
        )
        assertEquals(listOf("nested-bot"), plan.botIds)
    }

    @Test
    fun `session with matching project id is owned even when its worktree lives elsewhere`() {
        val repo = workspace("/workspace/repo", projectId = "project-repo")
        val other = workspace("/workspace/other", projectId = "project-other")
        val sessions =
            listOf(
                session("moved-worktree", "/tmp/feature-worktree", projectId = "project-repo"),
                session("other-project", "/tmp/other-worktree", projectId = "project-other"),
            )

        val plan =
            ProjectDeletionRules.plan(
                target = repo,
                knownProjects = listOf(repo, other),
                sessions = sessions,
                bots = emptyList(),
            )

        assertEquals(listOf("moved-worktree"), plan.sessions.map { it.sessionId })
    }

    @Test
    fun `nested project folders are detected canonically`() {
        assertTrue(ProjectDeletionRules.isSameOrDescendant("/sdcard/Download/MCode", "/storage/emulated/0/Download"))
        assertTrue(ProjectDeletionRules.isSameOrDescendant("/sdcard/Download", "/sdcard/Download"))
        assertFalse(ProjectDeletionRules.isSameOrDescendant("/sdcard/Downloader", "/sdcard/Download"))
        assertFalse(ProjectDeletionRules.isSameOrDescendant("/sdcard/Download", "/sdcard/Download/MCode"))
    }

    @Test
    fun `projects without a usable path are ignored`() {
        val root = workspace("/")
        val sessions = listOf(session("root-chat", "/"))
        val bots = listOf(bot("root-bot", "/"))

        val plan =
            ProjectDeletionRules.plan(
                target = root,
                knownProjects = listOf(root),
                sessions = sessions,
                bots = bots,
            )

        assertTrue(plan.sessions.isEmpty())
        assertTrue(plan.botIds.isEmpty())
    }
}
