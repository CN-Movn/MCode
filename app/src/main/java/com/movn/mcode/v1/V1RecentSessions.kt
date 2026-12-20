package com.movn.mcode.v1

import com.yugahashimoto.andcode.data.repository.RuntimeSessionRef
import com.yugahashimoto.andcode.feature.chat.cleanSessionTitle
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import com.yugahashimoto.andcode.runtime.isSystemWorkspacePath

/** One real runtime session mapped for the v1 sidebar/search surfaces. */
internal data class V1RecentSessionItem(
    val id: String,
    val title: String,
    val relativeTime: String,
    val directory: String?,
    val runtimeId: String?,
    val agent: LocalAgent?,
    val isPinned: Boolean,
    val isActive: Boolean,
    val hasUnread: Boolean,
    val projectName: String?,
)

/**
 * Session ids owned by Bot conversations or multi-Bot group member turns. These live behind the
 * Bots tab (and the group store) and must never leak into the ordinary Home chat sidebar/search.
 */
internal fun buildV1BotOwnedSessionIds(
    botConversationIds: Collection<String>,
    groupMemberSessionIds: Collection<String>,
): Set<String> {
    val ids = LinkedHashSet<String>()
    (botConversationIds + groupMemberSessionIds).forEach { raw ->
        raw.trim().takeIf { it.isNotEmpty() }?.let(ids::add)
    }
    return ids
}

/**
 * Builds recent sidebar chats from the real runtime catalog. Mirrors the legacy ordering rules
 * (pinned first, top-level sessions only, archived/superseded/excluded hidden) without importing the
 * deleted legacy drawer UI.
 */
internal fun buildV1RecentSessions(
    allSessions: List<RuntimeSessionRef>,
    activeSessionIds: Set<String>,
    completedSessionIds: Set<String>,
    pinnedSessionIds: Set<String>,
    excludedSessionIds: Set<String>,
    supersededIds: Set<String>,
    projectWorkspaces: List<WorkspaceRef>,
    maxItems: Int = Int.MAX_VALUE,
    timeLabel: (Long) -> String,
): List<V1RecentSessionItem> {
    val projectById =
        projectWorkspaces.mapNotNull { workspace ->
            workspace.projectId?.takeIf { it.isNotBlank() && it != "global" }?.let { it to workspace }
        }.toMap()
    var unpinned = 0
    return allSessions.mapNotNull { ref ->
        val session = ref.session
        if (session.parentId != null || session.id in excludedSessionIds || session.id in supersededIds) {
            return@mapNotNull null
        }
        val pinned = session.id in pinnedSessionIds
        if (!pinned) {
            if (unpinned >= maxItems) return@mapNotNull null
            unpinned++
        }
        val projectId = session.projectId?.takeIf { it.isNotBlank() && it != "global" }
        val projectName =
            projectId?.let { id -> projectById[id]?.name }
                ?: session.directory?.takeIf { directory ->
                    directory.isNotBlank() && directory !in setOf("/", "/root", "/workspace") && !isSystemWorkspacePath(directory)
                }?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val title =
            cleanSessionTitle(session.title)
                .takeIf { it.isNotBlank() }
                ?.let { raw -> if (raw.startsWith("New session - ")) "新对话" else raw }
                ?: session.slug?.takeIf { it.isNotBlank() }
                ?: "新对话"
        V1RecentSessionItem(
            id = session.id,
            title = title,
            relativeTime = timeLabel(session.time.updated ?: session.time.created),
            directory = session.directory,
            runtimeId = ref.runtimeId,
            agent = ref.agent,
            isPinned = pinned,
            isActive = session.id in activeSessionIds,
            hasUnread = session.id in completedSessionIds,
            projectName = projectName,
        )
    }.sortedWith(compareByDescending<V1RecentSessionItem> { it.isPinned })
}
