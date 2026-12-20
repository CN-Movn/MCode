package com.movn.mcode.v1

import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import com.yugahashimoto.andcode.data.repository.RuntimeSessionRef
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1RecentSessionsTest {
    private fun session(
        id: String,
        title: String = id,
        directory: String? = "/workspace/demo",
        parentId: String? = null,
        updated: Long = 100L,
    ) = RuntimeSessionRef(
        runtimeId = "local-android",
        agent = LocalAgent.OPEN_CODE,
        session =
            OpenCodeSession(
                id = id,
                title = title,
                directory = directory,
                parentId = parentId,
                projectId = "demo",
                time = OpenCodeTime(created = 50L, updated = updated),
            ),
    )

    @Test
    fun buildsRealRowsFilteringSubagentsExcludedAndSupersededAndSortsPinnedFirst() {
        val rows =
            buildV1RecentSessions(
                allSessions =
                    listOf(
                        session("a", title = " 普通会话 ", updated = 100L),
                        session("b", title = "置顶会话", updated = 90L),
                        session("child", parentId = "a"),
                        session("deleted"),
                        session("superseded"),
                    ),
                activeSessionIds = setOf("a"),
                completedSessionIds = setOf("b"),
                pinnedSessionIds = setOf("b"),
                excludedSessionIds = setOf("deleted"),
                supersededIds = setOf("superseded"),
                projectWorkspaces = listOf(WorkspaceRef(id = "demo", name = "演示项目", path = "/workspace/demo", projectId = "demo")),
                timeLabel = { "t$it" },
            )
        assertEquals(listOf("b", "a"), rows.map { it.id })
        assertEquals("置顶会话", rows[0].title)
        assertTrue(rows[0].isPinned)
        assertTrue(rows[0].hasUnread)
        assertFalse(rows[0].isActive)
        assertEquals("演示项目", rows[0].projectName)
        assertTrue(rows[1].isActive)
        assertEquals("普通会话", rows[1].title)
        assertEquals("t100", rows[1].relativeTime)
    }

    @Test
    fun `bot conversations and group member sessions are excluded from home recent chats`() {
        val botOwned =
            buildV1BotOwnedSessionIds(
                botConversationIds = listOf("bot-chat", "  ", "shared"),
                groupMemberSessionIds = listOf("group-member-1", "shared"),
            )
        assertEquals(setOf("bot-chat", "group-member-1", "shared"), botOwned)
        val rows =
            buildV1RecentSessions(
                allSessions =
                    listOf(
                        session("normal", title = "Normal", updated = 200L),
                        session("bot-chat", title = "New session - 2026", updated = 300L),
                        session("group-member-1", title = "Group member turn", updated = 400L),
                    ),
                activeSessionIds = emptySet(),
                completedSessionIds = emptySet(),
                pinnedSessionIds = emptySet(),
                excludedSessionIds = botOwned,
                supersededIds = emptySet(),
                projectWorkspaces = emptyList(),
                timeLabel = { "t$it" },
            )
        assertEquals(listOf("normal"), rows.map { it.id })
    }
}
