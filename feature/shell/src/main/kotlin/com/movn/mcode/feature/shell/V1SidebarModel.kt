package com.movn.mcode.feature.shell

/**
 * Pure session-management rules for the MCode UI 2.0 sidebar: project filtering, local chat
 * search, pinned-first ordering, manual sort order and drag-reorder folding.
 *
 * The algorithms mirror the legacy drawer behaviour that was deleted with the old UI, but are
 * expressed on the new [V1RecentChat] / [V1ProjectOption] models with no Android dependencies so
 * they can be unit tested on the JVM.
 */
internal object V1SidebarModel {
    private val WHITESPACE = Regex("\\s+")
    private const val WORKTREE_MARKER = "/.worktree/"
    private val NON_PROJECT_PATHS = setOf("/", "/root", "/workspace")

    /** Internal sandbox/state directories that are never user projects (local workspace discovery). */
    private val SYSTEM_WORKSPACE_PREFIXES =
        listOf(
            "/workspace/.andcode",
            "/workspace/.and-code",
            "/workspace/.andcode-attachments",
            "/workspace/.andcode-prompts",
            "/root/.andcode",
            "/root/.and-code",
            "/root/.config",
            "/root/.cache",
            "/root/.local",
            "/root/.claude",
            "/root/.codex",
            "/root/.gemini",
            "/root/.android",
        )

    const val MAX_SEARCH_RESULTS = 50

    /** Lexically normalizes a guest path: backslashes, duplicate slashes. "." and ".." segments. */
    fun normalizePath(path: String?): String? {
        val raw = path?.trim()?.replace('\\', '/') ?: return null
        if (raw.isEmpty()) return null
        val segments = ArrayDeque<String>()
        raw.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> segments.removeLastOrNull()
                else -> segments.addLast(segment)
            }
        }
        if (segments.isEmpty()) return "/"
        return segments.joinToString("/", prefix = "/")
    }

    fun isSystemWorkspacePath(path: String?): Boolean {
        val normalized = normalizePath(path) ?: return false
        return SYSTEM_WORKSPACE_PREFIXES.any { prefix -> normalized == prefix || normalized.startsWith("$prefix/") }
    }

    /** Folds a `.worktree/<branch>` leaf back to its repository root. */
    fun withoutWorktreeLeaf(path: String): String {
        val index = path.indexOf(WORKTREE_MARKER)
        return if (index > 0) path.substring(0, index) else path
    }

    /**
     * Canonical key for an explicitly reported project path (workspace option or chat projectPath).
     * Empty for root and the sandbox mount points; nested paths such as a real dotfiles project are
     * trusted here because the workspace discovery already decided they are projects.
     */
    fun canonicalProjectKey(path: String?): String {
        val normalized = normalizePath(path) ?: return ""
        if (normalized == "/") return ""
        val folded = withoutWorktreeLeaf(normalized)
        return if (folded in NON_PROJECT_PATHS) "" else folded
    }

    /** Usable project filter options, deduplicated by canonical key (first option wins). */
    fun filterOptions(options: List<V1ProjectOption>): List<V1ProjectOption> {
        val seen = HashSet<String>()
        return options.filter { option ->
            val key = canonicalProjectKey(option.path)
            key.isNotEmpty() && seen.add(key)
        }
    }

    private fun matchingOptionKey(path: String, optionKeys: List<String>): String? =
        optionKeys
            .filter { key -> path == key || path.startsWith("$key/") }
            .maxByOrNull { it.length }

    /**
     * The project a chat belongs to, or an empty key when it has none. An explicit [V1RecentChat.projectPath]
     * wins; otherwise the chat directory is folded from a worktree leaf and matched against known
     * project paths first, then rejected when it is a root/system sandbox directory.
     */
    fun chatProjectKey(
        chat: V1RecentChat,
        optionKeys: List<String> = emptyList(),
    ): String {
        val explicit = canonicalProjectKey(chat.projectPath)
        if (explicit.isNotEmpty()) return explicit
        val normalizedDirectory = normalizePath(chat.directory) ?: return ""
        if (normalizedDirectory in NON_PROJECT_PATHS) return ""
        val folded = withoutWorktreeLeaf(normalizedDirectory)
        if (folded in NON_PROJECT_PATHS) return ""
        // A real project may live under a path that is normally a system prefix (remote dotfiles);
        // trust the workspace options when the directory is inside one of them.
        matchingOptionKey(folded, optionKeys)?.let { return it }
        matchingOptionKey(normalizedDirectory, optionKeys)?.let { return it }
        if (isSystemWorkspacePath(normalizedDirectory)) return ""
        return folded
    }

    /**
     * Keeps only chats belonging to the project at [projectPath]. Blank/null means every chat.
     * Chats in system workspaces never match a specific project filter.
     */
    fun filterChatsByProject(
        chats: List<V1RecentChat>,
        projectPath: String?,
        options: List<V1ProjectOption> = emptyList(),
    ): List<V1RecentChat> {
        val targetKey = canonicalProjectKey(projectPath)
        if (targetKey.isEmpty()) return chats
        val optionKeys = filterOptions(options).map { canonicalProjectKey(it.path) }.filter { it.isNotEmpty() }
        return chats.filter { chat -> chatProjectKey(chat, optionKeys) == targetKey }
    }

    fun queryTerms(query: String): List<String> = query.trim().split(WHITESPACE).filter { it.isNotBlank() }

    /** Every whitespace-separated term must appear in title, subtitle, directory, project or status. */
    fun matchesQuery(
        chat: V1RecentChat,
        query: String,
        options: List<V1ProjectOption> = emptyList(),
    ): Boolean {
        val terms = queryTerms(query)
        if (terms.isEmpty()) return true
        val optionKeys = filterOptions(options).map { canonicalProjectKey(it.path) }.filter { it.isNotEmpty() }
        val projectKey = chatProjectKey(chat, optionKeys)
        val projectLabel =
            options.firstOrNull { option -> canonicalProjectKey(option.path) == projectKey && projectKey.isNotEmpty() }?.label
        val haystack =
            listOfNotNull(
                chat.title,
                chat.subtitle,
                chat.directory,
                chat.statusLabel,
                chat.projectPath,
                projectLabel,
            ).joinToString(" ")
        return terms.all { term -> haystack.contains(term, ignoreCase = true) }
    }

    fun filterChatsByQuery(
        chats: List<V1RecentChat>,
        query: String,
        options: List<V1ProjectOption> = emptyList(),
    ): List<V1RecentChat> {
        if (queryTerms(query).isEmpty()) return chats
        return chats.filter { chat -> matchesQuery(chat, query, options) }
    }

    /**
     * RECENT keeps the catalog's newest-first order. MANUAL puts explicitly ordered chats in their
     * saved order and keeps unranked (new) chats first in catalog order so a fresh chat never lands
     * at the bottom. Mirrors the legacy `sortDrawerSessions`.
     */
    fun sortChats(
        chats: List<V1RecentChat>,
        sortMode: V1SidebarSortMode,
        manualOrder: List<String>,
    ): List<V1RecentChat> {
        if (sortMode != V1SidebarSortMode.MANUAL || manualOrder.isEmpty()) return chats
        val rank = HashMap<String, Int>()
        manualOrder.forEachIndexed { index, id -> rank.putIfAbsent(id, index) }
        return chats.sortedBy { rank[it.id] ?: -1 }
    }

    /** Full manual order capturing the current on-screen order (pinned first, then unpinned). */
    fun initialManualOrder(chats: List<V1RecentChat>): List<String> =
        (chats.filter { it.pinned } + chats.filterNot { it.pinned }).map { it.id }.distinct()

    data class SidebarSections(
        val pinned: List<V1RecentChat> = emptyList(),
        val unpinned: List<V1RecentChat> = emptyList(),
    ) {
        val all: List<V1RecentChat> = pinned + unpinned
    }

    /** Project filter -> local search -> sort mode -> pinned section first. */
    fun sidebarSections(
        chats: List<V1RecentChat>,
        projectFilterPath: String?,
        query: String,
        sortMode: V1SidebarSortMode,
        manualOrder: List<String>,
        options: List<V1ProjectOption> = emptyList(),
    ): SidebarSections {
        val byProject = filterChatsByProject(chats, projectFilterPath, options)
        val byQuery = filterChatsByQuery(byProject, query, options)
        val sorted = sortChats(byQuery, sortMode, manualOrder)
        val (pinned, unpinned) = sorted.partition { it.pinned }
        return SidebarSections(pinned = pinned, unpinned = unpinned)
    }

    /**
     * Moves [sessionId] by [direction] inside the visible [groupSessions] order and folds the result
     * into the persisted manual order. Other sections (e.g. pinned vs unpinned) keep their positions.
     */
    fun moveSessionInManualOrder(
        currentOrder: List<String>,
        groupSessions: List<String>,
        sessionId: String,
        direction: Int,
        visibleOrder: List<String> = currentOrder,
    ): List<String> {
        if (direction == 0) return currentOrder
        val from = groupSessions.indexOf(sessionId)
        if (from < 0) return currentOrder
        val target = from + direction
        if (target !in groupSessions.indices) return currentOrder
        return reorderSessionInManualOrder(currentOrder, groupSessions, sessionId, target, visibleOrder)
    }

    /**
     * Moves [sessionId] to [targetIndex] inside [groupSessions] and folds the result into the
     * persisted order. [visibleOrder] is the full on-screen row order (pinned + unpinned) so rows
     * outside the group keep their slots.
     */
    fun reorderSessionInManualOrder(
        currentOrder: List<String>,
        groupSessions: List<String>,
        sessionId: String,
        targetIndex: Int,
        visibleOrder: List<String> = currentOrder,
    ): List<String> {
        val from = groupSessions.indexOf(sessionId)
        if (from < 0 || targetIndex !in groupSessions.indices || targetIndex == from) return currentOrder
        val nextGroup = groupSessions.toMutableList()
        val moved = nextGroup.removeAt(from)
        nextGroup.add(targetIndex, moved)
        val groupIds = nextGroup.toSet()
        val base = (visibleOrder + currentOrder + nextGroup).distinct().toMutableList()
        val slots = base.indices.filter { base[it] in groupIds }
        if (slots.size == nextGroup.size) {
            slots.forEachIndexed { index, slot -> base[slot] = nextGroup[index] }
        }
        return base
    }

    /** Order after visually moving the row at [originIndex] to [targetIndex]; used for drag preview. */
    fun previewOrder(
        order: List<String>,
        originIndex: Int,
        targetIndex: Int,
    ): List<String> {
        if (originIndex !in order.indices) return order
        val preview = order.toMutableList()
        val moved = preview.removeAt(originIndex)
        preview.add(targetIndex.coerceIn(0, preview.size), moved)
        return preview
    }

    /** Top offsets (relative to the first row) of [order] after moving origin -> target. */
    fun previewTops(
        order: List<String>,
        heights: Map<String, Float>,
        originIndex: Int,
        targetIndex: Int,
    ): Map<String, Float> {
        var top = 0f
        val result = LinkedHashMap<String, Float>()
        previewOrder(order, originIndex, targetIndex).forEach { id ->
            result[id] = top
            top += heights[id] ?: 0f
        }
        return result
    }

    /** Selection stays only on chats that the current filter/search still shows. */
    fun retainVisibleSelection(
        selectedIds: Set<String>,
        visibleChats: List<V1RecentChat>,
    ): Set<String> {
        if (selectedIds.isEmpty()) return selectedIds
        val visibleIds = visibleChats.mapTo(HashSet()) { it.id }
        return selectedIds.intersect(visibleIds)
    }

    fun allPinned(
        selectedIds: Set<String>,
        chats: List<V1RecentChat>,
    ): Boolean {
        if (selectedIds.isEmpty()) return false
        val pinnedIds = chats.filter { it.pinned }.mapTo(HashSet()) { it.id }
        return selectedIds.all { it in pinnedIds }
    }
}
