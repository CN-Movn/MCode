package com.movn.mcode.feature.shell

import com.yugahashimoto.andcode.R
import androidx.annotation.StringRes
import com.movn.mcode.core.model.BotAvatar

/**
 * Primary destinations owned by the persistent application shell. The shell renders the bottom
 * navigation once above the active tab, and callers hoist [V1ShellScreen]'s selected tab so deep
 * links, notifications and sidebar actions can switch tabs without leaving the shell.
 */
enum class V1ShellTab(val key: String) {
    HOME("home"),
    BOTS("bots"),
    MORE("more"),
    ;

    companion object {
        fun fromKey(key: String?): V1ShellTab = entries.firstOrNull { it.key == key } ?: HOME
    }
}

enum class V1MoreDestination(@StringRes val titleRes: Int) {
    PROJECTS(R.string.v1_card_projects),
    FILES(R.string.v1_card_files),
    SUBSCRIPTIONS(R.string.v1_card_subscriptions),
    AGENTS(R.string.v1_card_agents),
    TERMINAL(R.string.v1_card_terminal),
    GIT(R.string.v1_card_git),
    SCHEDULES(R.string.v1_card_schedules),
    MCP(R.string.v1_card_mcp),
    ;

    companion object {
        fun restorePins(names: Set<String>): Set<V1MoreDestination> =
            entries.filterTo(linkedSetOf()) { it.name in names }
    }
}

data class V1ProjectOption(
    val path: String,
    val label: String,
)

data class V1AgentOption(
    val runtimeId: String,
    val label: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
)

data class V1ModelOption(
    val providerId: String,
    val modelId: String,
    val label: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
    /** Display name of the provider, when known; falls back to [providerId] in legacy wiring. */
    val providerName: String? = null,
)

data class V1HomeState(
    val greetingName: String? = null,
    val agentLabel: String,
    val slashAgent: com.yugahashimoto.andcode.runtime.LocalAgent? = null,
    val slashCommands: List<com.yugahashimoto.andcode.core.api.OpenCodeCommand> = emptyList(),
    val slashSkills: List<com.yugahashimoto.andcode.core.api.OpenCodeSkill> = emptyList(),
    val modelLabel: String,
    val projectLabel: String?,
    val agentAvailable: Boolean = true,
    /** Non-null when the active runtime/agent needs the user's attention (not installed, auth, etc.). */
    val runtimeNotice: String? = null,
    /** True when the local runtime needs the shared-storage grant before Download can be mounted. */
    val workspaceAccessRequired: Boolean = false,
    val projectOptions: List<V1ProjectOption> = emptyList(),
    val selectedProjectPath: String? = null,
    val agentOptions: List<V1AgentOption> = emptyList(),
    val modelOptions: List<V1ModelOption> = emptyList(),
    /**
     * Optional full unified model-picker data supplied by the app root (real runtime availability,
     * providers/models, agent presets, reasoning variants, Fast mode and permission capability).
     * When null, Home derives a conservative legacy picker from [agentOptions] and [modelOptions].
     */
    val modelPicker: V1ModelPickerState? = null,
    /**
     * Incremented by the root after an overview picker confirmation has been committed atomically.
     * Home observes the token and closes its picker sheet only after success; failures keep the
     * sheet open with the staged draft and error message.
     */
    val modelPickerCommitToken: Int = 0,
)

enum class ChatIndicator { PENDING, FAILED, RUNNING, REPLIED }

data class V1RecentChat(
    val id: String,
    val title: String,
    val subtitle: String?,
    val timeLabel: String,
    val runtimeId: String?,
    val directory: String?,
    val pinned: Boolean = false,
    val statusLabel: String? = null,
    /** Canonical project folder reported by the owning runtime; used for accurate sidebar project filtering. */
    val projectPath: String? = null,
    val indicator: ChatIndicator? = null,
)

/** How the shell sidebar orders conversations inside its pinned and unpinned sections. */
enum class V1SidebarSortMode(val key: String) {
    RECENT("recent"),
    MANUAL("manual"),
    ;

    companion object {
        fun fromKey(key: String?): V1SidebarSortMode = entries.firstOrNull { it.key == key } ?: RECENT
    }
}

/** One chat that matched a message-content search, mirroring the legacy message search hit shape. */
data class V1MessageSearchHit(
    val sessionId: String,
    val title: String,
    val snippet: String? = null,
    val matchCount: Int = 0,
    val titleMatch: Boolean = false,
    val runtimeId: String? = null,
)

/** Search-in-progress state owned by the root (backed by MessageSearchRepository). */
data class V1MessageSearchState(
    val query: String = "",
    val hits: List<V1MessageSearchHit> = emptyList(),
    val searched: Int = 0,
    val total: Int = 0,
    val searching: Boolean = false,
)

data class V1BotSummary(
    val id: String,
    val name: String,
    val subtitle: String,
    val avatar: BotAvatar = BotAvatar(),
    val pinned: Boolean = false,
    val statusLabel: String? = null,
)

/**
 * One multi-Bot group chat row on the Bots tab.
 *
 * Root wiring: map `BotGroupService.groups` into this list, using `memberCount =
 * group.memberBotIds.size` and any member/running summary in [subtitle].
 */
data class V1BotGroupSummary(
    val id: String,
    val name: String,
    val subtitle: String,
    val memberCount: Int = 0,
    val memberAvatars: List<BotAvatar> = emptyList(),
    val pinned: Boolean = false,
    val statusLabel: String? = null,
)

data class V1MoreCardState(
    val destination: V1MoreDestination,
    val summary: String? = null,
    val pinned: Boolean = false,
    val enabled: Boolean = true,
    /** Extra search terms (synonyms, feature keywords) matched by the unified search overlay. */
    val searchKeywords: String = "",
)

enum class V1SearchEntryCategory { MORE, SETTINGS }

/** One navigable entry contributed by the app root for the unified search overlay. */
data class V1SearchEntry(
    val id: String,
    val category: V1SearchEntryCategory,
    val title: String,
    val subtitle: String? = null,
    val keywords: String = "",
)

internal fun v1SearchMatches(
    haystack: String,
    query: String,
): Boolean {
    val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    val lower = haystack.lowercase()
    return tokens.all { token -> lower.contains(token.lowercase()) }
}

/**
 * Presentation state for the Bots tab. Each Bot group is shown with its member count and optional
 * status label; `actions.onOpenBotGroup` / `actions.onCreateBotGroup` wire navigation from the
 * shell to the app root.
 */
data class V1ShellState(
    val home: V1HomeState,
    val recentChats: List<V1RecentChat> = emptyList(),
    val bots: List<V1BotSummary> = emptyList(),
    /** Multi-Bot group chats shown under the Bots tab; root maps `BotGroupService.groups`. */
    val botGroups: List<V1BotGroupSummary> = emptyList(),
    val moreCards: List<V1MoreCardState> = V1MoreDestination.entries.map { V1MoreCardState(it) },
    /** Initial/root-owned sidebar project filter (workspace path); null shows all projects. */
    val selectedProjectFilter: String? = null,
    /** Initial/root-owned sidebar sort mode; the shell keeps a local working copy and reports changes. */
    val sidebarSortMode: V1SidebarSortMode = V1SidebarSortMode.RECENT,
    /** Initial/root-owned manual conversation order for [V1SidebarSortMode.MANUAL]. */
    val sidebarManualOrder: List<String> = emptyList(),
    /** Message-content search results for the unified search overlay, fed by the root. */
    val messageSearch: V1MessageSearchState = V1MessageSearchState(),
    /** Extra searchable More/Shortcut and Settings destinations, supplied by the app root. */
    val searchEntries: List<V1SearchEntry> = emptyList(),
)

data class V1ShellActions(
    val onNewChat: () -> Unit,
    val onSendPrompt: (String) -> Unit,
    val onOpenRecentChat: (V1RecentChat) -> Unit,
    val onAddProject: () -> Unit = {},
    val onSelectProject: (V1ProjectOption) -> Unit,
    val onOpenMoreDestination: (V1MoreDestination) -> Unit,
    val onToggleMoreCardPinned: (V1MoreDestination) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenBot: (String) -> Unit = {},
    val onOpenBotSettings: (String) -> Unit = {},
    /** "Open group chat" row tap on the Bots tab. Root: `navController.navigate("v1/bots/group/chat/{groupId}")`. */
    val onOpenBotGroup: (String) -> Unit = {},
    /** "Create group chat" item in the single top-right "+" menu. Null hides that menu item. */
    val onCreateBotGroup: (() -> Unit)? = null,
    /** Existing "Create Bot" item in the same "+" menu. Null hides that menu item. */
    val onCreateBot: (() -> Unit)? = null,
    val onOpenVoiceInput: (() -> Unit)? = null,
    /** Opens the system grant for the local shared-storage mount (Download workspace). */
    val onRequestWorkspaceAccess: (() -> Unit)? = null,
    val onSelectAgent: (V1AgentOption) -> Unit = {},
    val onSelectModel: (V1ModelOption) -> Unit = {},
    val onOpenAgents: () -> Unit = {},
    // --- Sidebar session management (all optional/defaulted so existing roots compile unchanged) ---
    /** Pin or unpin the given session ids; root persists via AppPreferencesRepository.setSessionsPinned. */
    val onSetSessionPinned: (ids: Set<String>, pin: Boolean) -> Unit = { _, _ -> },
    /** Rename one chat; root calls the owning runtime's renameSession and refreshes the catalog. */
    val onRenameSession: (sessionId: String, runtimeId: String?, title: String) -> Unit = { _, _, _ -> },
    /** Permanently delete the given session ids (single or batch selection). */
    val onDeleteSessions: (ids: Set<String>) -> Unit = {},
    /** Archive the given session ids (single or batch selection). */
    val onArchiveSessions: (ids: Set<String>) -> Unit = {},
    /** Sidebar project filter changed; null means all projects. */
    val onSelectProjectFilter: (projectPath: String?) -> Unit = {},
    /** When provided, "New" with an active project filter starts the chat in that project. */
    val onNewChatInProject: ((V1ProjectOption) -> Unit)? = null,
    /** Sidebar sort mode changed (recent activity vs manual order). */
    val onSelectSidebarSortMode: (V1SidebarSortMode) -> Unit = {},
    /** Persisted manual conversation order changed (drag reorder or accessible move up/down). */
    val onChangeSidebarManualOrder: (List<String>) -> Unit = {},
    /** Called with the trimmed query while the search overlay is open; empty string resets results. */
    val onSearchMessages: ((String) -> Unit)? = null,
    /** Optional override for opening a message-search hit; defaults to opening the matching recent chat. */
    val onOpenMessageSearchHit: ((V1MessageSearchHit) -> Unit)? = null,
    /** Opens one of [V1ShellState.searchEntries] selected in the unified search overlay. */
    val onOpenSearchEntry: ((V1SearchEntry) -> Unit)? = null,
    /** Real Home attachment picker callback. When null the composer hides its attachment entry. */
    val onAttachFiles: (() -> Unit)? = null,
    /** Unified picker: switch the OpenCode-style agent preset (for example build/plan). */
    val onSelectAgentPreset: ((String) -> Unit)? = null,
    /** Unified picker: choose a reasoning effort variant for the current provider/model. */
    val onSelectVariant: ((providerId: String, modelId: String, variant: String?) -> Unit)? = null,
    /** Unified picker: toggle the Codex Fast service tier; only shown when available. */
    val onToggleFastMode: ((Boolean) -> Unit)? = null,
    /** Unified picker: toggle auto-accept permissions; only shown when the runtime supports it. */
    val onToggleAutoAccept: ((Boolean) -> Unit)? = null,
    /** Unified picker: refresh the connected provider/model catalog from the active runtime. */
    val onRefreshProviders: (() -> Unit)? = null,
    /** Unified picker: refresh selectable agent presets from the active runtime. */
    val onRefreshAgents: (() -> Unit)? = null,
    /**
     * Unified transactional picker: load (without switching) the requested runtime's real
     * model/preset catalogue into [V1HomeState.modelPicker]'s preview catalogues.
     */
    val onPreviewModelRuntime: ((String) -> Unit)? = null,
    /**
     * Unified transactional picker: commit one resolved [V1ModelPickerDraft] from the Home overview
     * sheet. When non-null the sheet edits only a local draft and never invokes legacy callbacks.
     */
    val onConfirmModelPicker: ((V1ModelPickerDraft) -> Unit)? = null,
    /** Dismissing the overview picker without confirming discards its staged draft/error state. */
    val onCancelModelPicker: (() -> Unit)? = null,
    /** Called once the user starts typing a Home overview prompt so the agent can warm up early. */
    val onSlashMcp: () -> Unit = {},
    val onSlashRefresh: () -> Unit = {},
    val onResumeChat: () -> Unit = {},
    val onHomePromptActivity: () -> Unit = {},
)
