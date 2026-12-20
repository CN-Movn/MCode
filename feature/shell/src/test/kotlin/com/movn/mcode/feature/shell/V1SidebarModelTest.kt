package com.movn.mcode.feature.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V1SidebarModelTest {
    private fun chat(
        id: String,
        title: String = "Chat $id",
        subtitle: String? = null,
        directory: String? = null,
        projectPath: String? = null,
        pinned: Boolean = false,
        statusLabel: String? = null,
        runtimeId: String? = "local",
        timeLabel: String = "1h",
    ) = V1RecentChat(
        id = id,
        title = title,
        subtitle = subtitle,
        timeLabel = timeLabel,
        runtimeId = runtimeId,
        directory = directory,
        pinned = pinned,
        statusLabel = statusLabel,
        projectPath = projectPath,
    )

    private val projects =
        listOf(
            V1ProjectOption(path = "/workspace/alpha", label = "Alpha App"),
            V1ProjectOption(path = "/workspace/beta", label = "Beta API"),
            V1ProjectOption(path = "/root", label = "Root"),
            V1ProjectOption(path = "/workspace", label = "Workspace"),
            V1ProjectOption(path = "/workspace/alpha", label = "Duplicate Alpha"),
            V1ProjectOption(path = "/root/.config/dotfiles", label = "Dotfiles"),
        )

    @Test
    fun normalizeAndCanonicalProjectKeysHandleTraversalAndSystemPaths() {
        assertEquals("/workspace/alpha", V1SidebarModel.normalizePath("\\workspace\\alpha//"))
        assertEquals("/workspace/app", V1SidebarModel.normalizePath("/workspace/alpha/../app"))
        assertEquals("/", V1SidebarModel.normalizePath("/a/.."))
        assertEquals("", V1SidebarModel.canonicalProjectKey("/"))
        assertEquals("", V1SidebarModel.canonicalProjectKey("/workspace"))
        assertEquals("", V1SidebarModel.canonicalProjectKey("/root"))
        // A worktree leaf folds back to its repository root.
        assertEquals("/workspace/alpha", V1SidebarModel.canonicalProjectKey("/workspace/alpha/.worktree/fix-login"))
        // A nested path (remote dotfiles project) is trusted when explicitly reported as a project path.
        assertEquals("/root/.config/dotfiles", V1SidebarModel.canonicalProjectKey("/root/.config/dotfiles"))
        assertTrue(V1SidebarModel.isSystemWorkspacePath("/workspace/.andcode/terminal"))
        assertTrue(V1SidebarModel.isSystemWorkspacePath("/root/.codex/"))
        assertFalse(V1SidebarModel.isSystemWorkspacePath("/workspace/alpha"))
        assertFalse(V1SidebarModel.isSystemWorkspacePath("/root/.config-backup"))
    }

    @Test
    fun filterOptionsDropsNonProjectRootsAndDeduplicatesByCanonicalKey() {
        val options = V1SidebarModel.filterOptions(projects)
        assertEquals(listOf("/workspace/alpha", "/workspace/beta", "/root/.config/dotfiles"), options.map { it.path })
        assertEquals("Alpha App", options.first().label)
    }

    @Test
    fun projectFilterMatchesDirectoryWorktreeExplicitProjectPathAndKnownOptions() {
        val chats =
            listOf(
                chat("a1", directory = "/workspace/alpha"),
                chat("a2", directory = "/workspace/alpha/.worktree/feature-x"),
                chat("a3", directory = "/workspace/elsewhere", projectPath = "/workspace/alpha"),
                chat("b1", directory = "/workspace/beta"),
                chat("sys1", directory = "/workspace"),
                chat("sys2", directory = "/workspace/.andcode/terminal"),
                chat("dot1", directory = "/root/.config/dotfiles"),
                chat("root1", directory = "/root/.config"),
                chat("none", directory = null),
            )

        val alpha = V1SidebarModel.filterChatsByProject(chats, "/workspace/alpha", projects)
        assertEquals(listOf("a1", "a2", "a3"), alpha.map { it.id })

        val beta = V1SidebarModel.filterChatsByProject(chats, "/workspace/beta", projects)
        assertEquals(listOf("b1"), beta.map { it.id })

        // A real dotfiles project under a normally-system prefix still matches its workspace option.
        val dotfiles = V1SidebarModel.filterChatsByProject(chats, "/root/.config/dotfiles", projects)
        assertEquals(listOf("dot1"), dotfiles.map { it.id })

        // Filtering by the worktree leaf path still groups under the project root.
        assertEquals(listOf("a1", "a2", "a3"), V1SidebarModel.filterChatsByProject(chats, "/workspace/alpha/.worktree/other", projects).map { it.id })

        // Blank/null filter means all projects, including sessions in system workspaces.
        assertEquals(chats, V1SidebarModel.filterChatsByProject(chats, null, projects))
        assertEquals(chats, V1SidebarModel.filterChatsByProject(chats, "", projects))
    }

    @Test
    fun systemWorkspaceSessionsNeverMatchAProjectFilter() {
        val chats =
            listOf(
                chat("sys", directory = "/workspace/.andcode/terminal"),
                chat("root", directory = "/root/.config/opencode"),
                chat("workspace", directory = "/workspace"),
            )
        projects.forEach { option ->
            val key = V1SidebarModel.canonicalProjectKey(option.path)
            if (key.isNotEmpty() && key != "/root/.config/dotfiles") {
                assertTrue(
                    "System session should not match ${option.path}",
                    V1SidebarModel.filterChatsByProject(chats, option.path, projects).isEmpty(),
                )
            }
        }
    }

    @Test
    fun queryMatchesMultipleTermsAcrossTitleSubtitleDirectoryProjectAndStatus() {
        val chats =
            listOf(
                chat("1", title = "Fix login crash", subtitle = "Alpha App · Codex", directory = "/workspace/alpha", statusLabel = "运行中"),
                chat("2", title = "Write docs", subtitle = "Beta API", directory = "/workspace/beta", statusLabel = "已完成"),
                chat("3", title = "Refactor parser", directory = "/workspace/alpha/.worktree/parser"),
            )
        assertEquals(listOf("1"), V1SidebarModel.filterChatsByQuery(chats, "login alpha", projects).map { it.id })
        assertEquals(listOf("1"), V1SidebarModel.filterChatsByQuery(chats, "ALPHA codex", projects).map { it.id })
        assertEquals(listOf("3"), V1SidebarModel.filterChatsByQuery(chats, "parser worktree", projects).map { it.id })
        assertEquals(listOf("2"), V1SidebarModel.filterChatsByQuery(chats, "beta 已完成", projects).map { it.id })
        assertEquals(chats, V1SidebarModel.filterChatsByQuery(chats, "   ", projects))
        assertTrue(V1SidebarModel.filterChatsByQuery(chats, "missing", projects).isEmpty())
    }

    @Test
    fun recentSortKeepsCatalogOrderAndManualSortPutsUnrankedFirstThenSavedOrder() {
        val chats = listOf(chat("a"), chat("b"), chat("c"), chat("d"))
        assertEquals(chats.map { it.id }, V1SidebarModel.sortChats(chats, V1SidebarSortMode.RECENT, listOf("d", "c", "b", "a")).map { it.id })
        // Manual mode with an empty order keeps catalog order.
        assertEquals(chats.map { it.id }, V1SidebarModel.sortChats(chats, V1SidebarSortMode.MANUAL, emptyList()).map { it.id })
        // "a" was created after the saved order: unranked chats stay on top in catalog order.
        val sorted = V1SidebarModel.sortChats(chats, V1SidebarSortMode.MANUAL, listOf("d", "b", "c"))
        assertEquals(listOf("a", "d", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun sidebarSectionsKeepsPinnedFirstFiltersByProjectAndSearch() {
        val chats =
            listOf(
                chat("u1", directory = "/workspace/alpha", title = "Alpha one"),
                chat("p1", directory = "/workspace/alpha", title = "Pinned alpha", pinned = true),
                chat("u2", directory = "/workspace/beta", title = "Beta two"),
                chat("p2", directory = "/workspace/beta", title = "Pinned beta", pinned = true),
            )
        val all = V1SidebarModel.sidebarSections(chats, null, "", V1SidebarSortMode.RECENT, emptyList(), projects)
        assertEquals(listOf("p1", "p2"), all.pinned.map { it.id })
        assertEquals(listOf("u1", "u2"), all.unpinned.map { it.id })
        assertEquals(listOf("p1", "p2", "u1", "u2"), all.all.map { it.id })

        val alpha = V1SidebarModel.sidebarSections(chats, "/workspace/alpha", "", V1SidebarSortMode.RECENT, emptyList(), projects)
        assertEquals(listOf("p1"), alpha.pinned.map { it.id })
        assertEquals(listOf("u1"), alpha.unpinned.map { it.id })

        val search = V1SidebarModel.sidebarSections(chats, null, "pinned beta", V1SidebarSortMode.RECENT, emptyList(), projects)
        assertEquals(listOf("p2"), search.pinned.map { it.id })
        assertTrue(search.unpinned.isEmpty())
    }

    @Test
    fun sidebarSectionsManualOrderAppliesWithinPinnedAndUnpinnedSeparately() {
        val chats =
            listOf(
                chat("p1", pinned = true),
                chat("p2", pinned = true),
                chat("u1"),
                chat("u2"),
                chat("u3"),
            )
        val sections =
            V1SidebarModel.sidebarSections(
                chats = chats,
                projectFilterPath = null,
                query = "",
                sortMode = V1SidebarSortMode.MANUAL,
                manualOrder = listOf("u3", "p2", "u1", "p1", "u2"),
                options = emptyList(),
            )
        // Pinned section always stays above unpinned, each ordered by the manual ranking.
        assertEquals(listOf("p2", "p1"), sections.pinned.map { it.id })
        assertEquals(listOf("u3", "u1", "u2"), sections.unpinned.map { it.id })
        assertEquals(listOf("p2", "p1", "u3", "u1", "u2"), sections.all.map { it.id })
    }

    @Test
    fun initialManualOrderIsPinnedFirstThenCatalogOrder() {
        val chats = listOf(chat("u1"), chat("p1", pinned = true), chat("u2"), chat("p2", pinned = true))
        assertEquals(listOf("p1", "p2", "u1", "u2"), V1SidebarModel.initialManualOrder(chats))
    }

    @Test
    fun moveSessionUpAndDownWithinSectionPreservesOtherSectionSlots() {
        val pinned = listOf("p1", "p2")
        val unpinned = listOf("u1", "u2", "u3")
        val visible = pinned + unpinned

        // First move seeds the order from the visible order.
        val movedDown = V1SidebarModel.moveSessionInManualOrder(emptyList(), unpinned, "u1", 1, visible)
        assertEquals(listOf("p1", "p2", "u2", "u1", "u3"), movedDown)

        val currentUnpinned = listOf("u2", "u1", "u3")
        val movedUp = V1SidebarModel.moveSessionInManualOrder(movedDown, currentUnpinned, "u3", -1, movedDown)
        assertEquals(listOf("p1", "p2", "u2", "u3", "u1"), movedUp)

        // Pinned section moves never touch unpinned rows and vice versa.
        val pinnedMoved = V1SidebarModel.moveSessionInManualOrder(visible, pinned, "p2", -1, visible)
        assertEquals(listOf("p2", "p1", "u1", "u2", "u3"), pinnedMoved)

        // Edges and zero directions are no-ops.
        assertEquals(visible, V1SidebarModel.moveSessionInManualOrder(visible, pinned, "p1", -1, visible))
        assertEquals(visible, V1SidebarModel.moveSessionInManualOrder(visible, unpinned, "u3", 1, visible))
        assertEquals(visible, V1SidebarModel.moveSessionInManualOrder(visible, unpinned, "u2", 0, visible))
        assertEquals(visible, V1SidebarModel.moveSessionInManualOrder(visible, unpinned, "missing", 1, visible))
    }

    @Test
    fun reorderSessionFoldsTargetIndexAndIgnoresInvalidTargets() {
        val visible = listOf("p1", "u1", "u2", "u3")
        val group = listOf("u1", "u2", "u3")
        val reordered = V1SidebarModel.reorderSessionInManualOrder(emptyList(), group, "u1", 2, visible)
        assertEquals(listOf("p1", "u2", "u3", "u1"), reordered)

        // Invalid rows/targets leave the persisted order untouched.
        assertEquals(visible, V1SidebarModel.reorderSessionInManualOrder(visible, group, "u1", 3, visible))
        assertEquals(visible, V1SidebarModel.reorderSessionInManualOrder(visible, group, "u2", 1, visible))
        assertEquals(visible, V1SidebarModel.reorderSessionInManualOrder(visible, group, "absent", 0, visible))
    }

    @Test
    fun previewHelpersComputeDragPreviewAndTops() {
        val order = listOf("a", "b", "c")
        assertEquals(listOf("b", "c", "a"), V1SidebarModel.previewOrder(order, 0, 2))
        assertEquals(order, V1SidebarModel.previewOrder(order, 9, 0))
        val heights = mapOf("a" to 50f, "b" to 60f, "c" to 70f)
        val tops = V1SidebarModel.previewTops(order, heights, 0, 2)
        assertEquals(mapOf("b" to 0f, "c" to 60f, "a" to 130f), tops)
    }

    @Test
    fun selectionHelpersRetainVisibleAndDetectAllPinned() {
        val chats = listOf(chat("p", pinned = true), chat("u1"), chat("u2", pinned = true))
        assertEquals(setOf("p", "u1"), V1SidebarModel.retainVisibleSelection(setOf("p", "u1", "gone"), chats.take(2)))
        assertTrue(V1SidebarModel.retainVisibleSelection(emptySet(), chats).isEmpty())
        assertTrue(V1SidebarModel.allPinned(setOf("p", "u2"), chats))
        assertFalse(V1SidebarModel.allPinned(setOf("p", "u1"), chats))
        assertFalse(V1SidebarModel.allPinned(emptySet(), chats))
    }
}
