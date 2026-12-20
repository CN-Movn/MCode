package com.movn.mcode.feature.shell

import androidx.annotation.StringRes
import com.movn.mcode.core.designsystem.component.MBannerTone

enum class V1MoreDestination(@StringRes val titleRes: Int) {
    PROJECTS(R.string.v1_card_projects),
    FILES(R.string.v1_card_files),
    SUBSCRIPTIONS(R.string.v1_card_subscriptions),
    AGENTS(R.string.v1_card_agents),
    TERMINAL(R.string.v1_card_terminal),
    GIT(R.string.v1_card_git),
    SCHEDULES(R.string.v1_card_schedules),
    MCP(R.string.v1_card_mcp),
    ENVIRONMENT(R.string.v1_card_environment),
    SETTINGS(R.string.v1_card_settings),
}

data class V1PreviewNotice(
    val title: String,
    val text: String,
    val tone: MBannerTone = MBannerTone.INFO,
)

data class V1ProjectOption(
    val path: String,
    val label: String,
)

data class V1HomeState(
    val greetingName: String? = null,
    val agentLabel: String,
    val modelLabel: String,
    val projectLabel: String?,
    val agentAvailable: Boolean = true,
    /** Non-null when the active runtime/agent needs the user's attention (not installed, auth, etc.). */
    val runtimeNotice: String? = null,
    val projectOptions: List<V1ProjectOption> = emptyList(),
    val selectedProjectPath: String? = null,
)

data class V1RecentChat(
    val id: String,
    val title: String,
    val subtitle: String?,
    val timeLabel: String,
    val runtimeId: String?,
    val directory: String?,
    val pinned: Boolean = false,
    val statusLabel: String? = null,
)

data class V1BotSummary(
    val id: String,
    val name: String,
    val subtitle: String,
    val avatarIconKey: String = "code",
    val avatarColorKey: String = "blue",
    val pinned: Boolean = false,
    val statusLabel: String? = null,
)

data class V1MoreCardState(
    val destination: V1MoreDestination,
    val summary: String? = null,
    val pinned: Boolean = false,
    val enabled: Boolean = true,
)

data class V1ShellState(
    val home: V1HomeState,
    val recentChats: List<V1RecentChat> = emptyList(),
    val bots: List<V1BotSummary> = emptyList(),
    val moreCards: List<V1MoreCardState> = V1MoreDestination.entries.map { V1MoreCardState(it) },
    val previewNotice: V1PreviewNotice? = null,
)

data class V1ShellActions(
    val onNewChat: () -> Unit,
    val onSendPrompt: (String) -> Unit,
    val onOpenRecentChat: (V1RecentChat) -> Unit,
    val onSelectProject: (V1ProjectOption) -> Unit,
    val onOpenMoreDestination: (V1MoreDestination) -> Unit,
    val onToggleMoreCardPinned: (V1MoreDestination) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenBot: (String) -> Unit = {},
    val onOpenBotSettings: (String) -> Unit = {},
    val onCreateBot: (() -> Unit)? = null,
    val onOpenVoiceInput: (() -> Unit)? = null,
)
