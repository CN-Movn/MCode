package com.yugahashimoto.andcode.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.feature.shell.V1HomeState
import com.movn.mcode.feature.shell.V1MoreCardState
import com.movn.mcode.feature.shell.V1MoreDestination
import com.movn.mcode.feature.shell.V1PreviewNotice
import com.movn.mcode.feature.shell.V1ProjectOption
import com.movn.mcode.feature.shell.V1RecentChat
import com.movn.mcode.feature.shell.V1ShellActions
import com.movn.mcode.feature.shell.V1ShellScreen
import com.movn.mcode.feature.shell.V1ShellState
import com.movn.mcode.feature.shell.R as ShellR
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.settings.AppPreferences
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import com.yugahashimoto.andcode.ui.navigation.LOCAL_RUNTIME_MANAGEMENT_ROUTE
import com.yugahashimoto.andcode.ui.navigation.ROUTE_CHAT
import com.yugahashimoto.andcode.ui.navigation.ROUTE_SCHEDULES
import com.yugahashimoto.andcode.ui.navigation.ROUTE_SETTINGS
import com.yugahashimoto.andcode.ui.navigation.ROUTE_SETTINGS_AGENTS
import com.yugahashimoto.andcode.ui.navigation.ROUTE_SETTINGS_MCP
import com.yugahashimoto.andcode.ui.navigation.ROUTE_WORKSPACES
import com.yugahashimoto.andcode.ui.navigation.terminalRoute
import kotlinx.coroutines.flow.MutableStateFlow

private val ENABLED_MORE_DESTINATIONS =
    setOf(
        V1MoreDestination.PROJECTS,
        V1MoreDestination.AGENTS,
        V1MoreDestination.TERMINAL,
        V1MoreDestination.SCHEDULES,
        V1MoreDestination.MCP,
        V1MoreDestination.ENVIRONMENT,
        V1MoreDestination.SETTINGS,
    )

private const val PREVIEW_PREFS = "mcode_v1_shell_preview"
private const val KEY_MORE_PINNED = "more_pinned"

/**
 * Hosts the v1.0 shell inside the existing Activity/NavHost so the preview can reuse real runtime
 * state and navigate into legacy screens that have not been migrated yet.
 */
@Composable
internal fun V1PreviewRoute(
    navController: NavHostController,
    chatViewModel: ChatViewModel,
    chatState: ChatUiState,
    selectedRuntime: RuntimeTarget?,
    recentSessions: List<DrawerRecentSession>,
    workspaces: List<WorkspaceRef>,
    fallbackModelId: String?,
    preferences: AppPreferences,
    onOpenRecentChat: (DrawerRecentSession) -> Unit,
) {
    val context = LocalContext.current
    val runtimeStateFlow =
        remember(selectedRuntime?.id) {
            selectedRuntime?.state ?: MutableStateFlow<RuntimeState>(RuntimeState.Disconnected)
        }
    val runtimeState by runtimeStateFlow.collectAsState()

    val noRuntime = stringResource(ShellR.string.v1_no_runtime)
    val noModel = stringResource(ShellR.string.v1_no_model)
    val noProject = stringResource(ShellR.string.v1_no_project)
    val runtimeNotice =
        when (val state = runtimeState) {
            RuntimeState.Disconnected -> if (selectedRuntime == null) noRuntime else null
            RuntimeState.Connecting -> stringResource(R.string.runtime_status_starting)
            is RuntimeState.Connected -> null
            is RuntimeState.Unavailable -> state.reason
            is RuntimeState.Failed -> state.message
        }

    val agentLabel =
        selectedRuntime?.let { target ->
            target.agent?.let { agent -> context.getString(agent.displayNameRes) } ?: target.displayName
        } ?: noRuntime
    val modelLabel = chatState.selectedModelId ?: fallbackModelId ?: noModel
    val selectedProjectPath = chatState.selectedWorkspacePath
    val projectLabel =
        workspaces.firstOrNull { it.path == selectedProjectPath }?.name
            ?: selectedProjectPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val projectOptions = workspaces.map { V1ProjectOption(path = it.path, label = it.name) }

    val previewPrefs = remember(context) { context.getSharedPreferences(PREVIEW_PREFS, Context.MODE_PRIVATE) }
    var pinnedDestinations by remember {
        mutableStateOf<Set<V1MoreDestination>>(
            previewPrefs
                .getStringSet(KEY_MORE_PINNED, emptySet<String>())
                .orEmpty()
                .mapNotNull { stored -> V1MoreDestination.entries.firstOrNull { it.name == stored } }
                .toSet(),
        )
    }
    val moreCards =
        remember(pinnedDestinations) {
            V1MoreDestination.entries.map { destination ->
                V1MoreCardState(
                    destination = destination,
                    enabled = destination in ENABLED_MORE_DESTINATIONS,
                    pinned = destination in pinnedDestinations,
                )
            }
        }

    val recentChats =
        remember(recentSessions, context) {
            recentSessions.take(20).map { session ->
                val agentName = session.agent?.let { context.getString(it.displayNameRes) }
                V1RecentChat(
                    id = session.id,
                    title = session.title,
                    subtitle = listOfNotNull(session.projectName, agentName).distinct().joinToString(" · ").ifBlank { null },
                    timeLabel = session.relativeTime,
                    runtimeId = session.runtimeId,
                    directory = session.directory,
                    pinned = session.isPinned,
                )
            }
        }

    fun startNewChatAndNavigate(prompt: String?) {
        val targetPath = chatState.selectedWorkspacePath
        chatViewModel.newSession()
        chatViewModel.selectWorkspace(targetPath)
        if (prompt != null) chatViewModel.sendMessage(prompt)
        navController.navigate(ROUTE_CHAT) { launchSingleTop = true }
    }

    val previewNotice =
        V1PreviewNotice(
            title = stringResource(ShellR.string.v1_preview_title),
            text = stringResource(ShellR.string.v1_preview_notice_body),
            tone = MBannerTone.INFO,
        )

    val shellState =
        V1ShellState(
            home =
                V1HomeState(
                    agentLabel = agentLabel,
                    modelLabel = modelLabel,
                    projectLabel = projectLabel,
                    agentAvailable = runtimeState is RuntimeState.Connected || runtimeState == RuntimeState.Connecting,
                    runtimeNotice = runtimeNotice,
                    projectOptions = projectOptions,
                    selectedProjectPath = selectedProjectPath,
                ),
            recentChats = recentChats,
            bots = emptyList(),
            moreCards = moreCards,
            previewNotice = previewNotice,
        )

    val actions =
        V1ShellActions(
            onNewChat = { startNewChatAndNavigate(null) },
            onSendPrompt = { prompt -> startNewChatAndNavigate(prompt) },
            onOpenRecentChat = { chat ->
                recentSessions.firstOrNull { it.id == chat.id && it.runtimeId == chat.runtimeId }?.let(onOpenRecentChat)
            },
            onSelectProject = { option -> chatViewModel.selectWorkspace(option.path.ifBlank { null }) },
            onOpenMoreDestination = { destination ->
                val route =
                    when (destination) {
                        V1MoreDestination.PROJECTS -> ROUTE_WORKSPACES
                        V1MoreDestination.AGENTS -> ROUTE_SETTINGS_AGENTS
                        V1MoreDestination.TERMINAL -> terminalRoute(chatState.sessionDirectory ?: chatState.selectedWorkspacePath)
                        V1MoreDestination.SCHEDULES -> ROUTE_SCHEDULES
                        V1MoreDestination.MCP -> ROUTE_SETTINGS_MCP
                        V1MoreDestination.ENVIRONMENT -> LOCAL_RUNTIME_MANAGEMENT_ROUTE
                        V1MoreDestination.SETTINGS -> ROUTE_SETTINGS
                        else -> null
                    }
                if (route != null) navController.navigate(route) { launchSingleTop = true }
            },
            onToggleMoreCardPinned = { destination ->
                val next =
                    if (destination in pinnedDestinations) {
                        pinnedDestinations - destination
                    } else {
                        pinnedDestinations + destination
                    }
                pinnedDestinations = next
                previewPrefs.edit().putStringSet(KEY_MORE_PINNED, next.mapTo(mutableSetOf()) { it.name }).apply()
            },
            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
            onCreateBot = null,
            onOpenVoiceInput = null,
        )

    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1ShellScreen(state = shellState, actions = actions)
    }
}
