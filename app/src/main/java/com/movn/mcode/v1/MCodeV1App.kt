package com.movn.mcode.v1

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.core.model.Bot
import com.movn.mcode.feature.shell.V1AgentOption
import com.movn.mcode.feature.shell.V1BotSummary
import com.movn.mcode.feature.shell.V1HomeState
import com.movn.mcode.feature.shell.V1MessageSearchHit
import com.movn.mcode.feature.shell.V1MessageSearchState
import com.movn.mcode.feature.shell.V1ModelOption
import com.movn.mcode.feature.shell.V1MoreCardState
import com.movn.mcode.feature.shell.V1MoreDestination
import com.movn.mcode.feature.shell.V1ProjectOption
import com.movn.mcode.feature.shell.V1RecentChat
import com.movn.mcode.feature.shell.V1ShellActions
import com.movn.mcode.feature.shell.V1ShellScreen
import com.movn.mcode.feature.shell.V1ShellState
import com.movn.mcode.feature.shell.V1ShellTab
import com.movn.mcode.feature.shell.V1SidebarSortMode
import com.movn.mcode.v1.bots.BotPromptBuilder
import com.movn.mcode.v1.bots.ui.V1BotEditorRoute
import com.movn.mcode.v1.chat.V1ChatRoute
import com.movn.mcode.v1.chat.buildV1HomeModelPickerState
import com.movn.mcode.v1.chat.importV1Attachments
import com.movn.mcode.v1.more.accounts.V1SubscriptionsRoute
import com.movn.mcode.v1.more.agents.V1AgentsRoute
import com.movn.mcode.v1.more.archive.V1ArchiveRoute
import com.movn.mcode.v1.more.archive.V1InboxRoute
import com.movn.mcode.v1.more.archive.V1MessageSearchRoute
import com.movn.mcode.v1.more.environment.V1EnvironmentRoute
import com.movn.mcode.v1.more.files.V1FilesRoute
import com.movn.mcode.v1.more.git.V1GitRoute
import com.movn.mcode.v1.more.mcp.V1McpRoute
import com.movn.mcode.v1.more.projects.V1ProjectsRoute
import com.movn.mcode.v1.more.schedules.V1SchedulesRoute
import com.movn.mcode.v1.more.settings.V1SettingsRoute
import com.movn.mcode.v1.more.terminal.V1TerminalRoute
import com.movn.mcode.v1.onboarding.V1OnboardingRoute
import com.movn.mcode.v1.onboarding.shouldShowV1Onboarding
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.settings.DraftRepository
import com.yugahashimoto.andcode.data.settings.DrawerSortMode
import com.yugahashimoto.andcode.data.settings.SessionContinuityRepository
import com.yugahashimoto.andcode.data.settings.SessionEffortRepository
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.feature.chat.InterruptedRunNotice
import com.yugahashimoto.andcode.feature.chat.ProcessExitReason
import com.yugahashimoto.andcode.feature.chat.runtimeModelCatalogue
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.startup.LOCAL_RUNTIME_ID
import com.yugahashimoto.andcode.ui.ChatDeepLink
import com.yugahashimoto.andcode.ui.ViewModelFactory
import java.io.File
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "v1/home"
private const val ROUTE_SETUP_GUIDE = "v1/setup-guide"
private const val ROUTE_BOT_EDIT = "v1/bots/edit?botId={botId}"
private const val ROUTE_PROJECTS = "v1/more/projects"
private const val ROUTE_FILES = "v1/more/files?workspace={workspace}"
private const val ROUTE_GIT = "v1/more/git?workspace={workspace}"
private const val ROUTE_TERMINAL = "v1/more/terminal?directory={directory}&command={command}"
private const val ROUTE_SUBSCRIPTIONS = "v1/more/subscriptions"
private const val ROUTE_AGENTS = "v1/more/agents"
private const val ROUTE_ENVIRONMENT = "v1/more/environment"
private const val ROUTE_MCP = "v1/more/mcp"
private const val ROUTE_SCHEDULES = "v1/more/schedules"
private const val ROUTE_SETTINGS = "v1/more/settings"
private const val ROUTE_ARCHIVE = "v1/more/archive"
private const val ROUTE_MESSAGE_SEARCH = "v1/more/search"
private const val ROUTE_INBOX = "v1/more/inbox"

private fun encodeArg(value: String?): String =
    if (value.isNullOrEmpty()) {
        ""
    } else {
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
    }

private fun decodeArg(value: String?): String? =
    value?.takeIf { it.isNotBlank() }?.let { encoded ->
        runCatching { String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8) }.getOrNull()
    }

private fun botEditorRoute(botId: String? = null): String =
    if (botId.isNullOrBlank()) "v1/bots/edit" else "v1/bots/edit?botId=${encodeArg(botId)}"

private fun filesRoute(workspace: String? = null): String =
    if (workspace.isNullOrBlank()) "v1/more/files" else "v1/more/files?workspace=${encodeArg(workspace)}"

private fun gitRoute(workspace: String? = null): String =
    if (workspace.isNullOrBlank()) "v1/more/git" else "v1/more/git?workspace=${encodeArg(workspace)}"

private fun terminalRoute(
    directory: String? = null,
    command: String? = null,
): String {
    val args = buildList {
        if (!directory.isNullOrBlank()) add("directory=${encodeArg(directory)}")
        if (!command.isNullOrBlank()) add("command=${encodeArg(command)}")
    }
    return if (args.isEmpty()) "v1/more/terminal" else "v1/more/terminal?${args.joinToString("&")}"
}

private data class PendingOpenSession(
    val sessionId: String,
    val title: String?,
    val directory: String?,
    val runtimeId: String?,
    val token: Long,
)

private data class PendingBotAction(
    val botId: String,
    val runtimeId: String,
    val sessionId: String? = null,
    val title: String? = null,
    val workspacePath: String? = null,
    val token: Long,
)

private data class V1ModelPickerOption(
    val providerId: String,
    val modelId: String,
    val label: String,
    val subtitle: String?,
    val model: com.yugahashimoto.andcode.core.api.OpenCodeModel,
)

/**
 * Root of the MCode v1.0 product UI.
 *
 * Replaces the legacy AndCodeApp NavHost entirely: there is no preview route or debug entry, and
 * every destination is a new MCodeTheme screen. Existing application services, ChatViewModel,
 * repositories, schedules and runtime targets are reused as the business layer.
 */
@Composable
fun MCodeV1App(
    app: AndCodeApplication,
    chatDeepLink: ChatDeepLink? = null,
    onChatDeepLinkConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    remember(context) { com.yugahashimoto.andcode.data.settings.SessionChainTracker.init(context) }

    // First-run onboarding owns the welcome, diagnostics, permissions, install/auth and model
    // setup. Existing installations inherit completion and go straight to Home.
    var onboardingVisible by remember { mutableStateOf(shouldShowV1Onboarding(app)) }

    val preferences by app.preferences.state.collectAsState()
    val runtimeTargets by app.runtimeRegistry.targets.collectAsState()
    val selectedRuntime by app.runtimeRegistry.selected.collectAsState()
    val runtimeCatalogState by app.catalogRepository.state.collectAsState()
    val activityState by app.activityRepository.state.collectAsState()
    val localRuntimeStatus by app.localRuntimeManager.state.collectAsState()
    val bots by app.bots.bots.collectAsState()
    val schedules by app.scheduleRepository.schedules.collectAsState()
    val interruptedNotice by app.interruptedRuns.notice.collectAsState()

    val effortStore = remember { SessionEffortRepository(context.applicationContext) }
    val continuityStore = remember { SessionContinuityRepository(context.applicationContext) }
    val draftRepository = remember { DraftRepository(context.applicationContext) }
    val deletedSessionIds = remember { MutableStateFlow<Set<String>>(emptySet()) }
    val archivedSessionIds = remember { MutableStateFlow<Set<String>>(emptySet()) }
    val visibleChatSessionId = remember { MutableStateFlow<String?>(null) }
    var messageSearchState by remember { mutableStateOf(V1MessageSearchState()) }
    var messageSearchJob by remember { mutableStateOf<Job?>(null) }

    val workspaceViewModel: WorkspaceViewModel =
        viewModel(
            key = "v1-workspaces",
            factory =
                ViewModelFactory {
                    WorkspaceViewModel(
                        app.runtimeRegistry,
                        app.catalogRepository,
                        app.localRuntimeManager,
                        app.localRuntimeController,
                        app.settings,
                        File(context.filesDir, "runtime/workspace"),
                        incompleteConnectionMessage = context.getString(R.string.connection_info_incomplete),
                    )
                },
        )
    val workspaceState by workspaceViewModel.state.collectAsState()

    val settingsViewModel: SettingsViewModel =
        viewModel(
            key = "v1-settings",
            factory =
                ViewModelFactory {
                    SettingsViewModel(
                        catalog = app.catalogRepository,
                        preferences = app.preferences,
                        credentials = app.providerCredentials,
                        customProviders = app.customProviders,
                        settings = app.settings,
                        registry = app.runtimeRegistry,
                        voskModels = app.voskModels,
                        providerDisconnectRejectedMessage = context.getString(R.string.provider_disconnect_rejected),
                        customProviderInvalidMessage = context.getString(R.string.provider_custom_invalid),
                        customProviderFetchNeedsBaseUrlMessage = context.getString(R.string.provider_custom_fetch_needs_base_url),
                        customProviderFetchEmptyMessage = context.getString(R.string.provider_custom_fetch_empty),
                        customProviderFetchFailedMessage = context.getString(R.string.provider_custom_fetch_failed),
                        providerApiKeyTimeoutMessage = context.getString(R.string.provider_api_key_save_timeout),
                        providerApiKeyRuntimeUnavailableMessage = context.getString(R.string.provider_api_key_runtime_unavailable),
                    )
                },
        )
    val settingsState by settingsViewModel.state.collectAsState()
    settingsViewModel.onLocalRuntimeRestartNeeded = workspaceViewModel::restartLocalRuntime

    // --- Persistent shell tab + two independent chat contexts -----------------------------------
    // Home chats and Bot chats each own a ChatViewModel keyed by context ("home" / "bots") and
    // runtime. Both live in the Activity ViewModelStore, outside the composed tab content, so
    // hiding a chat slot on tab switch never clears messages, attachments, drafts, running tasks or
    // the agent/model configuration. Home chats never carry a Bot context provider; the Bot
    // context binds its provider to the active Bot chat only.
    //
    // INTEGRATION HOOKS for parallel feature work:
    //  * Session continuity / Composer: ChatViewModel is built in ONE place (`chatViewModelFactory`)
    //    and instantiated for `home` and `bots` contexts only. New constructor params/effects go
    //    there; keep both contexts sharing the app-level activity repo/notification/catalog flows.
    //  * Transactional Model Picker: Home overview picker actions below operate on
    //    `homeChatViewModel`; Bot chat picker calls land on `botsChatViewModel` through V1ChatRoute.
    //    Do not collapse the two back onto one VM or Home state will be overwritten by Bot chats.
    //  * Bots group chat: the shell only knows `botsChatContent`; root chooses which composable to
    //    place in the Bots slot. A group chat can replace the V1ChatRoute call there and should keep
    //    receiving `bottomInset`; give it its own VM/context key so it cannot share the Home VM.
    var selectedTabKey by rememberSaveable { mutableStateOf(V1ShellTab.HOME.key) }
    val selectedTab = V1ShellTab.fromKey(selectedTabKey)
    var homeChatRuntimeId by rememberSaveable { mutableStateOf(selectedRuntime?.id) }
    var homeChatActive by rememberSaveable { mutableStateOf(false) }
    var homeChatViewKey by rememberSaveable { mutableIntStateOf(0) }
    var activeBotBotId by rememberSaveable { mutableStateOf<String?>(null) }
    var botsChatRuntimeId by rememberSaveable { mutableStateOf<String?>(null) }
    var botsChatViewKey by rememberSaveable { mutableIntStateOf(0) }

    val homeRuntime: RuntimeTarget? =
        homeChatRuntimeId?.let { id -> runtimeTargets.firstOrNull { it.id == id } } ?: selectedRuntime
    val botsRuntime: RuntimeTarget? =
        botsChatRuntimeId?.let { id -> runtimeTargets.firstOrNull { it.id == id } } ?: selectedRuntime

    fun chatViewModelFactory(runtime: RuntimeTarget?): ViewModelProvider.Factory {
        val runtimeId = runtime?.id
        return ViewModelFactory {
            ChatViewModel(
                backend = runtime,
                continuityStore = continuityStore,
                removedSessionIds = deletedSessionIds,
                supersededSessionIds = com.yugahashimoto.andcode.data.settings.SessionChainTracker.supersededIds,
                archivedSessionIds = archivedSessionIds,
                turnArtifactsRepository = app.turnArtifactsRepository,
                eventFlow = app.activityRepository.events.forRuntime(runtimeId),
                shouldAutoAccept = { app.preferences.state.value.autoAcceptPermissions },
                pendingPermissions = { id -> app.activityRepository.state.value.permissionsFor(runtimeId, id) },
                effortStore = effortStore,
                onPermissionResolved = app.activityRepository::resolvePermission,
                onQuestionResolved = app.notifications::cancelQuestion,
                onSessionCreated = app.catalogRepository::refreshSessionsOnly,
                onCodexFastModeChanged = app.preferences::setCodexFastMode,
                initialCodexFastMode = app.settings.codexFastMode,
                initialSendBehavior = preferences.sendBehavior,
                runtimeCatalogue = {
                    runtimeModelCatalogue(
                        catalog = app.catalogRepository.state.value,
                        selectedRuntimeId = runtimeId,
                        preferences = app.preferences.state.value,
                    )?.let { catalogue ->
                        catalogue.copy(
                            providers = settingsViewModel.chatProviders(catalogue.runtimeId, catalogue.providers),
                            disconnectedProviderIds = settingsViewModel.disconnectedProviderIds(catalogue.runtimeId),
                        )
                    }
                },
                isSessionRunning = { id -> id in app.activityRepository.state.value.activeSessionIds },
                onSessionAborted = { sessionId ->
                    app.activityRepository.markSessionAborted(sessionId)
                    app.notifications.cancelStalled(sessionId)
                },
                onRunStateChanged = { sessionId, running ->
                    if (running) {
                        app.activityRepository.markSessionRunning(sessionId, runtimeId)
                    } else {
                        app.activityRepository.markSessionFinished(
                            sessionId = sessionId,
                            unread = visibleChatSessionId.value != sessionId,
                        )
                    }
                },
                draftRepo = draftRepository,
                monitorConnectionQuality = true,
                resolvedPermissionFlow = app.activityRepository.resolvedPermissions,
                pullRequestStatuses = app.pullRequestStatusRepository,
                monitorStalls = true,
                streamErrorFlow =
                    app.activityRepository.state
                        .map { it.streamError }
                        .distinctUntilChanged(),
                awaitForeground = { app.appForeground.foreground.first { visible -> visible } },
                publishFloatingTodoOverlay = true,
                onFloatingTodoSnapshot = app.floatingTodoOverlay::publish,
                onFloatingTodoClear = app.floatingTodoOverlay::clear,
                floatingTodoOverlayEnabledFlow =
                    app.preferences.state.map { it.floatingTodoOverlayEnabled }.distinctUntilChanged(),
                floatingTodoDismissals = app.floatingTodoOverlay.dismissals,
                isMeteredNetwork = { com.yugahashimoto.andcode.core.util.isActiveNetworkMetered(app) },
                videoNotSupportedMessage = context.getString(R.string.error_video_not_supported),
                historyLoadTimeoutMessage = context.getString(R.string.chat_history_load_timeout),
                subagentDefaultTitle = context.getString(R.string.subagent_default_type),
                workspaceAttachmentNoteTemplate = context.getString(R.string.chat_workspace_attachment_note),
            )
        }
    }

    val homeChatViewModel: ChatViewModel =
        viewModel(
            key = "v1-chat-home-${homeRuntime?.id ?: "none"}",
            factory = chatViewModelFactory(homeRuntime),
        )
    // The Bots chat ViewModel is only instantiated once a Bot conversation is opened, so the
    // common Home-only flow keeps exactly one chat runtime attachment.
    val botsChatViewModel: ChatViewModel? =
        if (activeBotBotId != null) {
            viewModel(
                key = "v1-chat-bots-${botsRuntime?.id ?: "none"}",
                factory = chatViewModelFactory(botsRuntime),
            )
        } else {
            null
        }
    val homeChatState by homeChatViewModel.uiState.collectAsState()
    val botsChatState: ChatUiState? =
        if (botsChatViewModel != null) {
            botsChatViewModel.uiState.collectAsState().value
        } else {
            null
        }

    // Home context never carries a Bot context provider, whatever the Bots context is doing.
    LaunchedEffect(homeChatViewModel) { homeChatViewModel.setBotContextProvider(null) }

    // Keep each context attached to the runtime the user selected for it: a Home runtime change
    // while Home or More is active belongs to the Home context; a runtime change while a Bot chat
    // is visible belongs to the Bots context. Switching tabs restores the tab's runtime so the
    // global catalog always matches the visible chat. Opening a Bot on another runtime therefore
    // never re-keys (and drops) the Home conversation.
    //
    // NOTE (cross-runtime background streaming): when Home and a Bot chat use the same runtime
    // (the common case) no selection change happens on tab switch and both ViewModels share the
    // live stream. The local OpenCode stream also stays subscribed across selections. Only when a
    // non-local runtime is deselected does RuntimeActivityRepository stop streaming it; truly
    // cross-runtime background runs need that repository to stream deselected targets too.
    LaunchedEffect(selectedRuntime?.id) {
        val runtimeId = selectedRuntime?.id ?: return@LaunchedEffect
        if (selectedTab == V1ShellTab.BOTS) {
            if (activeBotBotId != null) {
                botsChatRuntimeId = runtimeId
            } else {
                homeChatRuntimeId = runtimeId
            }
        } else {
            homeChatRuntimeId = runtimeId
        }
    }

    var pendingSession by remember { mutableStateOf<PendingOpenSession?>(null) }
    var pendingBotAction by remember { mutableStateOf<PendingBotAction?>(null) }
    var pendingToken by remember { mutableLongStateOf(0L) }

    val allSessions by app.catalogRepository.allSessions.collectAsState()
    val sessionPullRequests by app.pullRequestStatusRepository.sessionStatuses.collectAsState()
    val supersededSessionIds by com.yugahashimoto.andcode.data.settings.SessionChainTracker.supersededIds.collectAsState()
    val deletedSessionIdSet by deletedSessionIds.collectAsState()
    val archivedSessionIdSet by archivedSessionIds.collectAsState()
    val visibleChatSession by visibleChatSessionId.collectAsState()
    val recentSessions =
        remember(
            allSessions,
            activityState.activeSessionIds,
            activityState.completedSessionIds,
            preferences.pinnedSessionIds,
            supersededSessionIds,
            deletedSessionIdSet,
            archivedSessionIdSet,
            sessionPullRequests,
            workspaceState.workspaces,
        ) {
            buildV1RecentSessions(
                allSessions = allSessions,
                activeSessionIds = activityState.activeSessionIds,
                completedSessionIds = activityState.completedSessionIds,
                pinnedSessionIds = preferences.pinnedSessionIds,
                excludedSessionIds = deletedSessionIdSet + archivedSessionIdSet,
                supersededIds = supersededSessionIds,
                projectWorkspaces = workspaceState.workspaces,
                maxItems = Int.MAX_VALUE,
                timeLabel = { relativeTimeLabel(context, it) },
            )
        }

    val currentRoute =
        navController.currentBackStackEntryAsState().value?.destination?.route

    // Which chat is actually visible on screen: the active shell tab only, and only while the
    // shell destination is on top (detail routes hide the shell and release "visible" state).
    val visibleHomeSessionId =
        if (currentRoute == ROUTE_HOME && selectedTab == V1ShellTab.HOME && homeChatActive) {
            homeChatState.sessionId
        } else {
            null
        }
    val visibleBotSessionId =
        if (currentRoute == ROUTE_HOME && selectedTab == V1ShellTab.BOTS && activeBotBotId != null) {
            botsChatState?.sessionId
        } else {
            null
        }
    val visibleSessionNow = visibleHomeSessionId ?: visibleBotSessionId
    LaunchedEffect(visibleSessionNow) {
        visibleChatSessionId.value = visibleSessionNow
    }
    LaunchedEffect(visibleHomeSessionId, homeChatState.isRunning) {
        val sessionId = visibleHomeSessionId
        if (sessionId != null && !homeChatState.isRunning) {
            app.activityRepository.markSessionRead(sessionId)
        }
    }
    LaunchedEffect(visibleBotSessionId, botsChatState?.isRunning) {
        val sessionId = visibleBotSessionId
        if (sessionId != null && botsChatState?.isRunning == false) {
            app.activityRepository.markSessionRead(sessionId)
        }
    }

    // Keep the Home runtime's catalogue attached to the Home chat ViewModel.
    val rememberedChatSelection = homeRuntime?.id?.let { effortStore.loadRuntime(it) }
    val botsRememberedChatSelection = botsRuntime?.id?.let { effortStore.loadRuntime(it) }
    val preferredProviderId = rememberedChatSelection?.providerId ?: preferences.providerId
    val preferredModelId = rememberedChatSelection?.modelId ?: preferences.modelId
    val activeProvider = settingsState.providers.firstOrNull { it.id == preferredProviderId }
    val fallbackProviderId =
        preferredProviderId?.takeIf { activeProvider != null }
            ?: settingsState.providers.firstOrNull()?.id
    val fallbackModelId =
        preferredModelId?.takeIf { activeProvider?.models?.containsKey(it) == true }
            ?: settingsState.providers.firstOrNull { it.id == fallbackProviderId }?.models?.keys?.firstOrNull()

    fun configureChatModel(
        viewModel: ChatViewModel,
        providerId: String?,
        modelId: String?,
        fromPreferences: Boolean,
    ) {
        val model =
            settingsState.providers
                .firstOrNull { it.id == providerId }
                ?.models?.get(modelId)
        viewModel.selectConfiguration(
            providerId?.takeIf { model != null },
            modelId?.takeIf { model != null },
            preferences.agentId?.takeIf { id -> settingsState.agents.any { it.name == id } },
            model?.limit?.context ?: 0L,
            fastServiceTier = model?.codexFastServiceTier,
            fastByDefault = model?.codexFastByDefault == true,
            fastDescription = model?.codexFastDescription,
            fromPreferences = fromPreferences,
        )
    }

    // A Home ViewModel is configured from preferences/runtime memory once, when it is created for
    // a runtime and the matching catalogue arrives. Afterwards the Home conversation owns its
    // Agent/model selection (picker actions call the Home VM directly), so Bot pickers or runtime
    // switches that mutate shared preferences/remembered runtime selections never overwrite it.
    // Onboarding completion requests one fresh sync because onboarding edits global preferences.
    var homeContextConfigured by remember(homeChatViewModel) { mutableStateOf(false) }
    var homeContextSyncPending by remember(homeChatViewModel) { mutableStateOf(false) }
    LaunchedEffect(
        homeChatViewModel,
        homeRuntime?.id,
        selectedTab,
        activeBotBotId,
        onboardingVisible,
        homeContextSyncPending,
        runtimeCatalogState.runtime?.id,
        preferences.providerId,
        preferences.modelId,
        preferences.agentId,
        settingsState.providers,
        settingsState.agents,
    ) {
        if (runtimeCatalogState.runtime?.id != homeRuntime?.id) return@LaunchedEffect
        if (homeContextSyncPending) {
            homeContextSyncPending = false
            homeContextConfigured = true
            configureChatModel(
                homeChatViewModel,
                rememberedChatSelection?.providerId ?: preferences.providerId,
                rememberedChatSelection?.modelId ?: preferences.modelId,
                fromPreferences = true,
            )
            return@LaunchedEffect
        }
        if (homeContextConfigured) return@LaunchedEffect
        // While a Bot chat is visible its picker can mutate the shared app preferences and
        // runtime selection memory (base V1ChatRoute writes app.preferences.selectModel/Agent and
        // ChatViewModel stores per-runtime memory). Those belong to the Bot context and must not be
        // replayed into the Home conversation.
        if (selectedTab == V1ShellTab.BOTS && activeBotBotId != null) return@LaunchedEffect
        val state = homeChatState
        if (state.selectedProviderId != null || state.selectedModelId != null || state.sessionId != null) {
            homeContextConfigured = true
            return@LaunchedEffect
        }
        configureChatModel(
            homeChatViewModel,
            rememberedChatSelection?.providerId ?: preferences.providerId,
            rememberedChatSelection?.modelId ?: preferences.modelId,
            fromPreferences = true,
        )
        val configured = homeChatViewModel.uiState.value
        if (configured.selectedProviderId != null || configured.selectedModelId != null || configured.sessionId != null) {
            homeContextConfigured = true
        }
    }

    LaunchedEffect(
        homeChatViewModel,
        runtimeCatalogState.runtime?.id,
        runtimeCatalogState.isRefreshing,
        runtimeCatalogState.providers,
        settingsState.providers,
        homeChatState.selectedProviderId,
        homeChatState.selectedModelId,
    ) {
        homeChatViewModel.revalidateModelSelection()
    }

    LaunchedEffect(homeChatViewModel, preferences.sendBehavior) {
        homeChatViewModel.setSendBehavior(preferences.sendBehavior)
    }

    LaunchedEffect(homeRuntime?.id, workspaceState.workspaces, homeChatState.sessionId, homeChatState.selectedWorkspacePath) {
        if (homeChatState.sessionId != null) return@LaunchedEffect
        val currentPath = homeChatState.selectedWorkspacePath
        val available = workspaceState.workspaces
        if (currentPath == null && available.isNotEmpty()) {
            homeChatViewModel.selectWorkspace(available.first().path)
        }
    }

    // Bots chat ViewModel effects: same plumbing, but never the preference-driven Home
    // reconfiguration (a Bot keeps the model/agent chosen for its own conversation).
    LaunchedEffect(botsChatViewModel, botsRuntime?.id, preferences.sendBehavior) {
        botsChatViewModel?.setSendBehavior(preferences.sendBehavior)
    }
    LaunchedEffect(
        botsChatViewModel,
        botsRuntime?.id,
        runtimeCatalogState.runtime?.id,
        runtimeCatalogState.isRefreshing,
        runtimeCatalogState.providers,
        settingsState.providers,
        botsChatState?.selectedProviderId,
        botsChatState?.selectedModelId,
    ) {
        val vm = botsChatViewModel ?: return@LaunchedEffect
        if (runtimeCatalogState.runtime?.id != botsRuntime?.id) return@LaunchedEffect
        vm.revalidateModelSelection()
    }

    // Runtime target states are observed so unavailable agents are never offered as working options.
    val targetStates by
        remember(runtimeTargets) {
            if (runtimeTargets.isEmpty()) {
                MutableStateFlow(emptyMap<String, RuntimeState>())
            } else {
                combine(runtimeTargets.map { target -> target.state.map { state -> target.id to state } }) { pairs ->
                    pairs.toMap()
                }
            }
        }.collectAsState(initial = runtimeTargets.associate { it.id to it.state.value })

    fun stateOf(target: RuntimeTarget): RuntimeState = targetStates[target.id] ?: target.state.value

    fun runtimeStateLabel(state: RuntimeState): String =
        when (state) {
            RuntimeState.Disconnected -> "未连接"
            RuntimeState.Connecting -> "连接中"
            is RuntimeState.Connected -> "已连接"
            is RuntimeState.Unavailable -> state.reason.ifBlank { "不可用" }
            is RuntimeState.Failed -> state.message.ifBlank { "连接失败" }
        }

    fun targetLabel(target: RuntimeTarget): String =
        target.agent?.let { context.getString(it.displayNameRes) } ?: target.displayName

    // Home overview reflects the Home context's own runtime (even while another tab temporarily
    // shows a Bot conversation on a different runtime).
    val homeRuntimeState: RuntimeState? = homeRuntime?.let(::stateOf)
    val runtimeNotice =
        when {
            homeRuntime == null -> "未选择 Agent 运行时"
            else ->
                when (val state = homeRuntimeState ?: RuntimeState.Disconnected) {
                    RuntimeState.Disconnected -> "运行时尚未连接，请前往 Agent 页面检查状态"
                    RuntimeState.Connecting -> "运行时正在启动…"
                    is RuntimeState.Connected -> null
                    is RuntimeState.Unavailable -> state.reason
                    is RuntimeState.Failed -> state.message
                }
        }
    val agentAvailable = homeRuntime != null && homeRuntimeState is RuntimeState.Connected
    val agentLabel = homeRuntime?.let(::targetLabel) ?: "未选择 Agent"
    val effectiveProviderId = homeChatState.selectedProviderId ?: fallbackProviderId
    val effectiveModelId = homeChatState.selectedModelId ?: fallbackModelId
    val modelLabel =
        effectiveModelId?.let { id ->
            settingsState.providers
                .firstOrNull { it.id == effectiveProviderId }
                ?.models
                ?.get(id)
                ?.name
                ?.takeIf { it.isNotBlank() }
                ?: id
        } ?: "默认模型"
    val selectedProjectPath = homeChatState.selectedWorkspacePath
    val projectLabel =
        workspaceState.workspaces.firstOrNull { it.path == selectedProjectPath }?.name
            ?: selectedProjectPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val projectOptions = workspaceState.workspaces.map { V1ProjectOption(path = it.path, label = it.name) }

    val agentOptions =
        runtimeTargets
            .filter { stateOf(it) !is RuntimeState.Unavailable || it.id == homeRuntime?.id }
            .map { target ->
                V1AgentOption(
                    runtimeId = target.id,
                    label = targetLabel(target),
                    subtitle = runtimeStateLabel(stateOf(target)),
                    selected = target.id == homeRuntime?.id,
                    enabled = stateOf(target) !is RuntimeState.Unavailable,
                )
            }
    val modelPickerOptions =
        remember(settingsState.providers) {
            settingsState.providers.flatMap { provider ->
                provider.models.entries.map { (id, model) ->
                    V1ModelPickerOption(
                        providerId = provider.id,
                        modelId = id,
                        label = model.name.ifBlank { id },
                        subtitle = listOf(provider.name, id).filter { it.isNotBlank() && it != model.name }.distinct().joinToString(" · ").ifBlank { null },
                        model = model,
                    )
                }
            }
        }
    val modelOptions =
        remember(modelPickerOptions, effectiveProviderId, effectiveModelId) {
            modelPickerOptions.map { option ->
                V1ModelOption(
                    providerId = option.providerId,
                    modelId = option.modelId,
                    label = option.label,
                    subtitle = option.subtitle,
                    selected = option.providerId == effectiveProviderId && option.modelId == effectiveModelId,
                )
            }
        }

    fun applyBotModelSelection(
        viewModel: ChatViewModel,
        bot: Bot,
        fallbackProviderId: String?,
        fallbackModelId: String?,
    ) {
        val selection = bot.modelSelection
        if (selection == null) {
            configureChatModel(
                viewModel,
                fallbackProviderId?.takeIf { id -> settingsState.providers.any { it.id == id } }
                    ?: settingsState.providers.firstOrNull()?.id,
                fallbackModelId?.takeIf { id ->
                    settingsState.providers.firstOrNull { it.id == fallbackProviderId }?.models?.containsKey(id) == true
                } ?: settingsState.providers.firstOrNull { it.id == fallbackProviderId }?.models?.keys?.firstOrNull(),
                fromPreferences = true,
            )
            return
        }
        val providerId = selection.providerId
        val modelId = selection.modelId
        if (providerId != null && modelId != null) {
            val model = settingsState.providers.firstOrNull { it.id == providerId }?.models?.get(modelId)
            viewModel.selectConfiguration(
                providerId.takeIf { model != null },
                modelId.takeIf { model != null },
                selection.agentId,
                model?.limit?.context ?: 0L,
                fastServiceTier = model?.codexFastServiceTier,
                fastByDefault = model?.codexFastByDefault == true,
                fastDescription = model?.codexFastDescription,
                fromPreferences = false,
            )
            if (!selection.reasoningEffortId.isNullOrBlank()) {
                viewModel.selectVariant(selection.reasoningEffortId, providerId, modelId)
            }
            selection.fastMode?.let { viewModel.setFastMode(it) }
        } else {
            val defaultProvider =
                fallbackProviderId?.takeIf { id -> settingsState.providers.any { it.id == id } }
                    ?: settingsState.providers.firstOrNull()?.id
            val defaultModel =
                fallbackModelId?.takeIf { id ->
                    settingsState.providers.firstOrNull { it.id == defaultProvider }?.models?.containsKey(id) == true
                } ?: settingsState.providers.firstOrNull { it.id == defaultProvider }?.models?.keys?.firstOrNull()
            viewModel.selectConfiguration(
                defaultProvider,
                defaultModel,
                selection.agentId,
                fromPreferences = false,
            )
        }
    }

    fun runtimeTargetForBot(bot: Bot): RuntimeTarget? {
        val candidates = app.runtimeRegistry.targets.value.filter { it.agent?.id == bot.agent.id }
        return candidates.firstOrNull { stateOf(it) is RuntimeState.Connected }
            ?: candidates.firstOrNull { stateOf(it) !is RuntimeState.Unavailable }
            ?: candidates.firstOrNull()
    }

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun runtimeCandidatesForSession(sessionId: String, runtimeId: String?): List<RuntimeTarget> {
        val targets = app.runtimeRegistry.targets.value
        val resolvedRuntimeId =
            runtimeId?.takeIf(String::isNotBlank)
                ?: recentSessions.firstOrNull { it.id == sessionId }?.runtimeId
                ?: app.catalogRepository.allSessions.value.firstOrNull { it.session.id == sessionId }?.runtimeId
        return if (resolvedRuntimeId != null) targets.filter { it.id == resolvedRuntimeId } else targets
    }

    fun renameSession(sessionId: String, runtimeId: String?, rawTitle: String) {
        val title = rawTitle.trim()
        if (title.isEmpty()) return
        scope.launch {
            val candidates = runtimeCandidatesForSession(sessionId, runtimeId)
            val renamed =
                candidates.any { target ->
                    try {
                        target.renameSession(sessionId, title)
                        true
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        false
                    }
                }
            if (renamed) {
                homeChatViewModel.onSessionRenamed(sessionId, title)
                botsChatViewModel?.onSessionRenamed(sessionId, title)
                app.catalogRepository.refreshSessionsOnly()
            } else {
                notify("重命名失败，请检查运行时连接状态")
            }
        }
    }

    fun deleteSessions(ids: Set<String>) {
        if (ids.isEmpty()) return
        deletedSessionIds.update { it + ids }
        scope.launch {
            val failed = mutableSetOf<String>()
            ids.forEach { id ->
                val candidates = runtimeCandidatesForSession(id, null)
                val deleted =
                    runCatching { candidates.any { target -> target.deleteSession(id) } }.getOrDefault(false)
                if (!deleted) failed += id
                app.messageSearch.forget(id)
            }
            if (failed.isNotEmpty()) {
                deletedSessionIds.update { it - failed }
                notify("有 ${failed.size} 个会话删除失败，已恢复显示")
            }
            app.catalogRepository.refreshSessionsOnly()
        }
    }

    fun archiveSessions(ids: Set<String>) {
        if (ids.isEmpty()) return
        archivedSessionIds.update { it + ids }
        app.preferences.setSessionsPinned(ids, false)
        scope.launch {
            val failed = mutableSetOf<String>()
            ids.forEach { id ->
                val candidates = runtimeCandidatesForSession(id, null)
                val archived =
                    runCatching {
                        candidates.any { target ->
                            target.archiveSession(id)
                            true
                        }
                    }.getOrDefault(false)
                if (!archived) failed += id
                app.messageSearch.forget(id)
            }
            if (failed.isNotEmpty()) {
                archivedSessionIds.update { it - failed }
                notify("有 ${failed.size} 个会话归档失败，已恢复显示")
            } else {
                app.preferences.forgetRestoredSessions(ids)
            }
            app.catalogRepository.refreshSessionsOnly()
        }
    }

    fun searchMessages(query: String) {
        messageSearchJob?.cancel()
        if (query.isBlank()) {
            messageSearchState = V1MessageSearchState()
            return
        }
        messageSearchState = V1MessageSearchState(query = query, searching = true)
        messageSearchJob =
            scope.launch {
                runCatching {
                    app.messageSearch.search(query, app.catalogRepository.allSessions.value).collect { progress ->
                        messageSearchState =
                            V1MessageSearchState(
                                query = query,
                                hits =
                                    progress.hits.map { hit ->
                                        val session = hit.ref.session
                                        V1MessageSearchHit(
                                            sessionId = session.id,
                                            title =
                                                session.title.takeIf { it.isNotBlank() }
                                                    ?: session.slug?.takeIf { it.isNotBlank() }
                                                    ?: "新对话",
                                            snippet = hit.snippet.takeIf { it.isNotBlank() },
                                            matchCount = hit.messageMatches,
                                            titleMatch = hit.titleMatch,
                                            runtimeId = hit.ref.runtimeId,
                                        )
                                    },
                                searched = progress.searched,
                                total = progress.total,
                                searching = !progress.done,
                            )
                    }
                }
            }
    }

    // --- Shell navigation helpers ---------------------------------------------------------------
    // Saveable so it stays in sync with the shell's remembered consumed-request token across
    // configuration changes and process recreation.
    var homeDrawerRequest by rememberSaveable { mutableIntStateOf(0) }

    // Close any detail destination above the shell (Settings, Bot editor, Archive, ...) so a chat
    // opened from there lands inside the persistent shell tabs instead of stacking on top.
    fun returnToShell() {
        if (navController.currentBackStackEntry?.destination?.route != ROUTE_HOME) {
            if (!navController.popBackStack(ROUTE_HOME, inclusive = false)) {
                navController.navigate(ROUTE_HOME) { launchSingleTop = true }
            }
        }
    }

    fun exitHomeChat() {
        homeChatActive = false
        pendingSession = null
    }

    fun exitBotChat() {
        botsChatViewModel?.setBotContextProvider(null)
        activeBotBotId = null
        pendingBotAction = null
    }

    // Shell tab selection: switching tabs restores that tab's own runtime (so the active catalog
    // matches the visible chat) without touching the other tab's ViewModel/session. Re-selecting
    // the active tab returns to its root (Home overview / Bots list), the standard tab-bar gesture.
    fun selectShellTab(tab: V1ShellTab) {
        if (tab == selectedTab) {
            when (tab) {
                V1ShellTab.HOME -> if (homeChatActive) exitHomeChat()
                V1ShellTab.BOTS -> if (activeBotBotId != null) exitBotChat()
                V1ShellTab.MORE -> Unit
            }
            return
        }
        selectedTabKey = tab.key
        when (tab) {
            V1ShellTab.HOME -> {
                val targetRuntimeId = homeChatRuntimeId
                if (targetRuntimeId != null && selectedRuntime?.id != targetRuntimeId) {
                    app.selectRuntime(targetRuntimeId)
                }
            }
            V1ShellTab.BOTS -> {
                val targetRuntimeId = botsChatRuntimeId
                if (activeBotBotId != null && targetRuntimeId != null && selectedRuntime?.id != targetRuntimeId) {
                    app.selectRuntime(targetRuntimeId)
                }
            }
            V1ShellTab.MORE -> Unit
        }
    }

    fun startFreshChat(workspacePath: String?, prompt: String?) {
        homeChatViewModel.setBotContextProvider(null)
        pendingSession = null
        val runtime = homeRuntime
        if (runtime == null) {
            notify("请先在 Agent 页面选择或安装运行时")
            navController.navigate(ROUTE_AGENTS) { launchSingleTop = true }
            return
        }
        if (!agentAvailable) {
            notify("当前运行时尚未连接，请先在 Agent 页面检查状态")
            return
        }
        homeChatRuntimeId = runtime.id
        if (selectedRuntime?.id != runtime.id) app.selectRuntime(runtime.id)
        val targetPath =
            workspacePath?.takeIf { it.isNotBlank() }
                ?: homeChatState.selectedWorkspacePath?.takeIf { it.isNotBlank() }
                ?: workspaceState.defaultWorkspacePath.takeIf { it.isNotBlank() }
        homeChatViewModel.newSession()
        targetPath?.let(homeChatViewModel::selectWorkspace)
        if (!prompt.isNullOrBlank()) homeChatViewModel.sendMessage(prompt)
        homeChatActive = true
        homeChatViewKey += 1
        selectedTabKey = V1ShellTab.HOME.key
        returnToShell()
    }

    val homeAttachmentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                val runtime = homeRuntime
                if (runtime == null || !agentAvailable) {
                    notify("请先配置可用的 Agent 运行时")
                } else {
                    startFreshChat(null, null)
                    scope.launch {
                        val outcome =
                            runCatching {
                                importV1Attachments(
                                    context = context,
                                    uris = uris,
                                    isLocalRuntime = runtime.kind == BackendKind.LOCAL,
                                    agent = runtime.agent,
                                    sessionDirectory = homeChatState.sessionDirectory,
                                    selectedWorkspacePath = homeChatState.selectedWorkspacePath,
                                )
                            }.getOrNull()
                        if (outcome == null) {
                            notify("无法读取所选附件")
                        } else {
                            outcome.ready.forEach { prepared ->
                                val preview = prepared.preview
                                if (preview != null) {
                                    homeChatViewModel.addImageAttachment(prepared.attachment, preview)
                                } else {
                                    homeChatViewModel.addAttachment(prepared.attachment)
                                }
                            }
                            if (outcome.failedCount > 0) notify("部分附件读取失败")
                            if (outcome.droppedFilenames.isNotEmpty()) {
                                notify("远程运行环境无法读取：${outcome.droppedFilenames.joinToString("、")}")
                            }
                        }
                    }
                }
            }
        }

    fun openRecentChat(chat: V1RecentChat) {
        homeChatViewModel.setBotContextProvider(null)
        val session = recentSessions.firstOrNull { it.id == chat.id && (chat.runtimeId == null || it.runtimeId == chat.runtimeId) }
        val runtimeId = chat.runtimeId ?: session?.runtimeId ?: homeRuntime?.id ?: selectedRuntime?.id
        if (runtimeId == null) {
            notify("该会话没有可用的运行时，请先在 Agent 页面配置")
            return
        }
        if (homeChatActive && homeChatState.sessionId == chat.id && homeChatRuntimeId == runtimeId) {
            // Already the active Home conversation: just bring the Home tab to front (no reload).
            selectedTabKey = V1ShellTab.HOME.key
            if (selectedRuntime?.id != runtimeId) app.selectRuntime(runtimeId)
            returnToShell()
            return
        }
        homeChatRuntimeId = runtimeId
        if (selectedRuntime?.id != runtimeId || runtimeId == LOCAL_RUNTIME_ID) {
            app.selectRuntime(runtimeId)
        }
        app.activityRepository.markSessionRead(chat.id)
        pendingSession =
            PendingOpenSession(
                sessionId = chat.id,
                title = chat.title,
                directory = session?.directory,
                runtimeId = runtimeId,
                token = ++pendingToken,
            )
        homeChatActive = true
        homeChatViewKey += 1
        selectedTabKey = V1ShellTab.HOME.key
        returnToShell()
    }

    fun openSessionByDeepLink(sessionId: String, runtimeId: String?, title: String?, directory: String?) {
        homeChatViewModel.setBotContextProvider(null)
        val resolvedRuntime = runtimeId?.takeIf { it.isNotBlank() } ?: homeRuntime?.id ?: selectedRuntime?.id
        if (resolvedRuntime == null) {
            notify("该会话没有可用的运行时")
            return
        }
        if (homeChatActive && homeChatState.sessionId == sessionId && homeChatRuntimeId == resolvedRuntime) {
            selectedTabKey = V1ShellTab.HOME.key
            if (selectedRuntime?.id != resolvedRuntime) app.selectRuntime(resolvedRuntime)
            returnToShell()
            return
        }
        homeChatRuntimeId = resolvedRuntime
        if (resolvedRuntime != selectedRuntime?.id || resolvedRuntime == LOCAL_RUNTIME_ID) {
            app.selectRuntime(resolvedRuntime)
        }
        app.activityRepository.markSessionRead(sessionId)
        pendingSession =
            PendingOpenSession(
                sessionId = sessionId,
                title = title,
                directory = directory,
                runtimeId = resolvedRuntime,
                token = ++pendingToken,
            )
        homeChatActive = true
        homeChatViewKey += 1
        selectedTabKey = V1ShellTab.HOME.key
        returnToShell()
    }

    fun launchBot(bot: Bot, sessionId: String? = null, title: String? = null, workspacePath: String? = null) {
        val target =
            if (!sessionId.isNullOrBlank()) {
                null
            } else {
                runtimeTargetForBot(bot)
            }
        if (target == null && sessionId.isNullOrBlank()) {
            notify("未找到支持 ${bot.agent.displayName} 的运行时，请先在 Agent 页面安装或连接")
            return
        }
        val resolvedTarget = target ?: runtimeTargetForBot(bot)
        if (resolvedTarget == null) {
            notify("未找到支持 ${bot.agent.displayName} 的运行时")
            return
        }
        if (selectedRuntime?.id != resolvedTarget.id) {
            app.selectRuntime(resolvedTarget.id)
        }
        // Bot chats live in the Bots tab with their own ViewModel context; the Home conversation
        // (its ViewModel, runtime and tab slot) is left untouched in the background.
        botsChatRuntimeId = resolvedTarget.id
        activeBotBotId = bot.id
        botsChatViewKey += 1
        pendingBotAction =
            PendingBotAction(
                botId = bot.id,
                runtimeId = resolvedTarget.id,
                sessionId = sessionId,
                title = title,
                workspacePath = workspacePath,
                token = ++pendingToken,
            )
        selectedTabKey = V1ShellTab.BOTS.key
        returnToShell()
    }

    fun openBotConversation(
        botId: String,
        conversationId: String,
        runtimeId: String,
        title: String,
        workspacePath: String,
    ) {
        val bot = app.bots.blob(botId)
        if (bot == null) {
            notify("Bot 不存在或已删除")
            return
        }
        val preferred = app.runtimeRegistry.target(runtimeId)
        val target = preferred ?: runtimeTargetForBot(bot)
        if (target == null) {
            notify("未找到支持 ${bot.agent.displayName} 的运行时")
            return
        }
        if (selectedRuntime?.id != target.id) app.selectRuntime(target.id)
        botsChatRuntimeId = target.id
        activeBotBotId = botId
        botsChatViewKey += 1
        pendingBotAction =
            PendingBotAction(
                botId = botId,
                runtimeId = target.id,
                sessionId = conversationId,
                title = title,
                workspacePath = workspacePath,
                token = ++pendingToken,
            )
        selectedTabKey = V1ShellTab.BOTS.key
        returnToShell()
    }

    // Open an existing Home session once the Home ViewModel that owns its runtime is active.
    LaunchedEffect(pendingSession, homeRuntime?.id, homeChatViewModel) {
        val pending = pendingSession ?: return@LaunchedEffect
        if (pending.runtimeId != null && homeRuntime?.id != pending.runtimeId) return@LaunchedEffect
        if (homeRuntime == null) return@LaunchedEffect
        homeChatViewModel.openSession(pending.sessionId, pending.title.orEmpty(), directory = pending.directory)
        pendingSession = null
    }

    // The Bot context provider is bound to the active Bot chat only; the Home ViewModel never
    // carries one (startFreshChat/openRecentChat/openSessionByDeepLink explicitly clear it).
    LaunchedEffect(botsChatViewModel, activeBotBotId, botsRuntime?.id) {
        val vm = botsChatViewModel ?: return@LaunchedEffect
        val botId = activeBotBotId
        if (botId == null) {
            vm.setBotContextProvider(null)
            return@LaunchedEffect
        }
        vm.setBotContextProvider {
            val currentBot = app.bots.blob(botId) ?: return@setBotContextProvider null
            BotPromptBuilder.buildContext(currentBot, app.bots.memory(botId))
        }
    }

    // Prepare a Bot conversation (resume latest history or start fresh) before showing the chat.
    LaunchedEffect(pendingBotAction, botsRuntime?.id, botsChatViewModel) {
        val action = pendingBotAction ?: return@LaunchedEffect
        val vm = botsChatViewModel ?: return@LaunchedEffect
        if (botsRuntime?.id != action.runtimeId) return@LaunchedEffect
        val bot = app.bots.blob(action.botId)
        if (bot == null) {
            pendingBotAction = null
            if (activeBotBotId == action.botId) activeBotBotId = null
            notify("Bot 不存在或已删除")
            return@LaunchedEffect
        }
        pendingBotAction = null
        if (activeBotBotId != action.botId) return@LaunchedEffect
        vm.setBotContextProvider {
            val currentBot = app.bots.blob(action.botId) ?: return@setBotContextProvider null
            BotPromptBuilder.buildContext(currentBot, app.bots.memory(action.botId))
        }
        if (!action.sessionId.isNullOrBlank()) {
            vm.openSession(
                action.sessionId,
                action.title.orEmpty(),
                directory = action.workspacePath?.takeIf { it.isNotBlank() } ?: bot.workingDirectory,
            )
        } else {
            val lastConversation =
                bot.lastConversationId?.value?.let { id ->
                    app.bots
                        .conversationsFor(bot.id)
                        .firstOrNull { it.conversationId.value == id && it.runtimeId == action.runtimeId }
                }
            if (lastConversation != null) {
                vm.openSession(
                    lastConversation.conversationId.value,
                    lastConversation.title.ifBlank { bot.lastConversationTitle ?: bot.name },
                    directory = lastConversation.workspacePath.ifBlank { bot.workingDirectory },
                )
            } else {
                vm.newSession()
                vm.selectWorkspace(bot.workingDirectory)
                applyBotModelSelection(
                    vm,
                    bot,
                    fallbackProviderId = botsRememberedChatSelection?.providerId ?: preferences.providerId,
                    fallbackModelId = botsRememberedChatSelection?.modelId ?: preferences.modelId,
                )
            }
        }
    }

    // Notification tap: switch to the owning runtime and open the new chat screen.
    LaunchedEffect(chatDeepLink) {
        val link = chatDeepLink ?: return@LaunchedEffect
        onChatDeepLinkConsumed()
        val knownSession = app.catalogRepository.allSessions.value.firstOrNull { it.session.id == link.sessionId }
        val runtimeId = link.runtimeId ?: knownSession?.runtimeId
        val title = knownSession?.session?.title?.takeIf { it.isNotBlank() } ?: link.sessionId
        val directory = knownSession?.session?.directory
        val botId =
            link.botId?.takeIf(String::isNotBlank)
                ?: runCatching { app.bots.botIdForConversation(link.sessionId, runtimeId) }.getOrNull()
        if (botId != null && app.bots.blob(botId) != null) {
            openBotConversation(
                botId = botId,
                conversationId = link.sessionId,
                runtimeId = runtimeId.orEmpty(),
                title = title,
                workspacePath = directory.orEmpty(),
            )
        } else {
            openSessionByDeepLink(link.sessionId, runtimeId, title, directory)
        }
    }

    val recentChats =
        remember(recentSessions, context) {
            recentSessions.take(30).map { session ->
                val agentName = session.agent?.let { context.getString(it.displayNameRes) }
                V1RecentChat(
                    id = session.id,
                    title = session.title,
                    subtitle = listOfNotNull(session.projectName, agentName).distinct().joinToString(" · ").ifBlank { null },
                    timeLabel = session.relativeTime,
                    runtimeId = session.runtimeId,
                    directory = session.directory,
                    pinned = session.isPinned,
                    statusLabel =
                        when {
                            session.isActive -> "运行中"
                            session.hasUnread -> "已完成"
                            else -> null
                        },
                )
            }
        }

    val botSummaries =
        remember(bots, activityState.activeSessionIds, activityState.completedSessionIds, context) {
            bots.map { bot ->
                val lastId = bot.lastConversationId?.value
                V1BotSummary(
                    id = bot.id,
                    name = bot.name,
                    subtitle =
                        listOfNotNull(
                            bot.role.takeIf { it.isNotBlank() },
                            bot.tagline?.takeIf { it.isNotBlank() },
                            bot.agent.displayName,
                        ).distinct().joinToString(" · "),
                    avatarIconKey = bot.avatar.iconId,
                    avatarColorKey = bot.avatar.colorId,
                    pinned = bot.pinned,
                    statusLabel =
                        when {
                            lastId != null && lastId in activityState.activeSessionIds -> "运行中"
                            lastId != null && lastId in activityState.completedSessionIds -> "有新进展"
                            else -> null
                        },
                )
            }
        }

    val morePrefs = remember(context) { context.getSharedPreferences("mcode_v1_shell", android.content.Context.MODE_PRIVATE) }
    var pinnedDestinations by remember {
        mutableStateOf<Set<V1MoreDestination>>(
            morePrefs
                .getStringSet("more_pinned", emptySet<String>())
                .orEmpty()
                .mapNotNull { stored -> V1MoreDestination.entries.firstOrNull { it.name == stored } }
                .toSet(),
        )
    }
    val environmentSummary =
        when (val status = localRuntimeStatus) {
            LocalRuntimeStatus.NotInstalled -> "Linux 环境未安装"
            is LocalRuntimeStatus.Ready -> "Linux 环境就绪 ${status.version}".trim()
            is LocalRuntimeStatus.Installing -> "正在安装环境"
            is LocalRuntimeStatus.Updating -> "正在更新环境"
            is LocalRuntimeStatus.Broken -> "环境异常"
            is LocalRuntimeStatus.UnsupportedAbi -> "不支持当前架构"
        }
    val availableTargetCount = runtimeTargets.count { stateOf(it) !is RuntimeState.Unavailable }
    val moreSummaries =
        mapOf(
            V1MoreDestination.PROJECTS to "${workspaceState.workspaces.size} 个项目",
            V1MoreDestination.AGENTS to "$availableTargetCount 个可用",
            V1MoreDestination.SCHEDULES to "${schedules.size} 个已安排",
            V1MoreDestination.ENVIRONMENT to environmentSummary,
        )
    val moreCards =
        V1MoreDestination.entries.map { destination ->
            V1MoreCardState(
                destination = destination,
                summary = moreSummaries[destination],
                pinned = destination in pinnedDestinations,
                enabled = true,
            )
        }

    val homeModelPicker =
        buildV1HomeModelPickerState(
            context = context,
            selectedRuntime = homeRuntime,
            runtimeTargets = runtimeTargets,
            runtimeTargetStates = targetStates,
            catalog = runtimeCatalogState,
            providers = settingsState.providers,
            agents = settingsState.agents,
            selectedProviderId = homeChatState.selectedProviderId,
            selectedModelId = homeChatState.selectedModelId,
            selectedAgentId = homeChatState.selectedAgentId,
            preferredProviderId = preferences.providerId,
            preferredModelId = preferences.modelId,
            preferredAgentId = preferences.agentId,
            selectedVariant = homeChatState.selectedVariant,
            fastModeAvailable = homeChatState.fastModeAvailable,
            fastModeEnabled = homeChatState.fastModeEnabled,
            fastModeDescription = homeChatState.fastModeDescription,
            supportsPermissions = homeRuntime?.capabilities?.permissions != false,
            autoAcceptPermissions = preferences.autoAcceptPermissions,
            hiddenModelKeys = preferences.hiddenModelKeys,
        )

    val shellState =
        V1ShellState(
            home =
                V1HomeState(
                    agentLabel = agentLabel,
                    modelLabel = modelLabel,
                    projectLabel = projectLabel,
                    agentAvailable = agentAvailable,
                    runtimeNotice = runtimeNotice,
                    projectOptions = projectOptions,
                    selectedProjectPath = selectedProjectPath,
                    agentOptions = agentOptions,
                    modelOptions = modelOptions,
                    modelPicker = homeModelPicker,
                ),
            recentChats = recentChats,
            bots = botSummaries,
            moreCards = moreCards,
            sidebarSortMode = V1SidebarSortMode.fromKey(preferences.drawerSortMode.key),
            sidebarManualOrder = preferences.drawerManualOrder,
            messageSearch = messageSearchState,
        )

    val shellActions =
        V1ShellActions(
            onNewChat = { startFreshChat(null, null) },
            onSendPrompt = { prompt -> startFreshChat(null, prompt) },
            onOpenRecentChat = ::openRecentChat,
            onSelectProject = { option -> homeChatViewModel.selectWorkspace(option.path.ifBlank { null }) },
            onSetSessionPinned = { ids, pin -> app.preferences.setSessionsPinned(ids, pin) },
            onRenameSession = ::renameSession,
            onDeleteSessions = ::deleteSessions,
            onArchiveSessions = ::archiveSessions,
            onSelectSidebarSortMode = { mode ->
                app.preferences.setDrawerSortMode(
                    if (mode == V1SidebarSortMode.MANUAL) DrawerSortMode.MANUAL else DrawerSortMode.RECENT,
                )
            },
            onChangeSidebarManualOrder = { order -> app.preferences.setDrawerManualOrder(order) },
            onNewChatInProject = { option -> startFreshChat(option.path, null) },
            onSearchMessages = ::searchMessages,
            onOpenMessageSearchHit = { hit ->
                val recent = recentChats.firstOrNull { it.id == hit.sessionId }
                if (recent != null) {
                    openRecentChat(recent)
                } else {
                    val known = app.catalogRepository.allSessions.value.firstOrNull { it.session.id == hit.sessionId }
                    if (known == null) {
                        notify("会话已不存在或已被删除")
                    } else {
                        openSessionByDeepLink(
                            sessionId = hit.sessionId,
                            runtimeId = hit.runtimeId ?: known.runtimeId,
                            title = known.session.title.takeIf { it.isNotBlank() } ?: hit.title,
                            directory = known.session.directory,
                        )
                    }
                }
            },
            onAttachFiles = { homeAttachmentPicker.launch("*/*") },
            onSelectAgentPreset = { agentId ->
                if (settingsState.agents.any { it.name == agentId }) {
                    val model =
                        settingsState.providers
                            .firstOrNull { it.id == effectiveProviderId }
                            ?.models
                            ?.get(effectiveModelId)
                    app.preferences.selectAgent(agentId)
                    homeChatViewModel.selectConfiguration(
                        providerId = effectiveProviderId?.takeIf { model != null },
                        modelId = effectiveModelId?.takeIf { model != null },
                        agentId = agentId,
                        contextLimit = model?.limit?.context ?: 0L,
                        fastServiceTier = model?.codexFastServiceTier,
                        fastByDefault = model?.codexFastByDefault == true,
                        fastDescription = model?.codexFastDescription,
                        fromPreferences = false,
                    )
                }
            },
            onSelectVariant = { providerId, modelId, variant ->
                homeChatViewModel.selectVariant(variant, providerId, modelId)
            },
            onToggleFastMode = { enabled -> homeChatViewModel.setFastMode(enabled) },
            onToggleAutoAccept = { enabled -> app.preferences.setAutoAcceptPermissions(enabled) },
            onRefreshProviders = { app.catalogRepository.refreshProvidersOnly() },
            onRefreshAgents = { app.catalogRepository.refreshAgents() },
            onOpenArchive = { navController.navigate(ROUTE_ARCHIVE) { launchSingleTop = true } },
            onOpenInbox = { navController.navigate(ROUTE_INBOX) { launchSingleTop = true } },
            onOpenMoreDestination = { destination ->
                val route =
                    when (destination) {
                        V1MoreDestination.PROJECTS -> ROUTE_PROJECTS
                        V1MoreDestination.FILES -> filesRoute(selectedProjectPath)
                        V1MoreDestination.SUBSCRIPTIONS -> ROUTE_SUBSCRIPTIONS
                        V1MoreDestination.AGENTS -> ROUTE_AGENTS
                        V1MoreDestination.TERMINAL -> terminalRoute(selectedProjectPath)
                        V1MoreDestination.GIT -> gitRoute(selectedProjectPath)
                        V1MoreDestination.SCHEDULES -> ROUTE_SCHEDULES
                        V1MoreDestination.MCP -> ROUTE_MCP
                        V1MoreDestination.ENVIRONMENT -> ROUTE_ENVIRONMENT
                        V1MoreDestination.SETTINGS -> ROUTE_SETTINGS
                    }
                navController.navigate(route) { launchSingleTop = true }
            },
            onToggleMoreCardPinned = { destination ->
                val next =
                    if (destination in pinnedDestinations) pinnedDestinations - destination else pinnedDestinations + destination
                pinnedDestinations = next
                morePrefs.edit().putStringSet("more_pinned", next.mapTo(mutableSetOf()) { it.name }).apply()
            },
            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
            onOpenBot = { botId ->
                val bot = app.bots.blob(botId)
                if (bot == null) notify("Bot 不存在或已删除") else launchBot(bot)
            },
            onOpenBotSettings = { botId -> navController.navigate(botEditorRoute(botId)) { launchSingleTop = true } },
            onCreateBot = { navController.navigate(botEditorRoute(null)) { launchSingleTop = true } },
            onOpenVoiceInput = null,
            onSelectAgent = { option ->
                if (option.runtimeId != homeRuntime?.id) {
                    pendingSession = null
                    homeChatRuntimeId = option.runtimeId
                    app.selectRuntime(option.runtimeId)
                }
            },
            onSelectModel = { option ->
                val picker = modelPickerOptions.firstOrNull { it.providerId == option.providerId && it.modelId == option.modelId }
                if (picker != null) {
                    configureChatModel(homeChatViewModel, picker.providerId, picker.modelId, fromPreferences = false)
                    app.preferences.selectModel(picker.providerId, picker.modelId)
                } else {
                    notify("该模型已不在当前运行时的模型目录中，请刷新后重试")
                }
            },
            onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
        )

    val popBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navController.navigate(ROUTE_HOME) { launchSingleTop = true }
        }
    }

    // Chat slots injected into the persistent shell. Each slot reserves the bottom clearance the
    // shell hands it so the composer sits above the floating navigation capsule; while the IME is
    // open the shell hides the capsule, lifts the content and passes the smaller IME inset instead.
    // `key(homeChatViewKey, homeRuntime?.id)` resets a chat slot's local composer/scroll state when
    // the root starts/switches conversations (or the context runtime changes), while tab switches
    // keep the same key so the shell's SaveableStateProvider restores the slot untouched.
    //
    // INTEGRATION HOOK (Composer/V1ChatRoute): V1ChatRoute still applies its own
    // statusBars/navigationBars/IME padding and full-screen top bar. The shell already consumes
    // nav-bar/IME insets around the slot (so V1ChatRoute's windowInsetsPadding resolves to zero)
    // and the wrapper below shrinks the slot by `bottomInset` to clear the floating nav capsule.
    // When V1ChatRoute gains an `embedded`/`bottomInset` parameter, pass `bottomInset` there and
    // drop/keep this wrapper padding accordingly (never both).
    //
    // INTEGRATION HOOK (session continuity / scroll restore): V1ChatRoute's LazyListState is
    // saveable and restored here across tab switches, but V1ChatRoute's own auto-scroll effect
    // currently initializes `lastTotalItems`/`scrollSession` to fresh values on remount, which
    // scrolls to the bottom after restore. That lives in V1ChatRoute (owned by the continuity
    // stream); fix there by seeding from the restored layout / saving those two values.
    val homeChatContent: @Composable (Dp) -> Unit = { bottomInset ->
        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottomInset)) {
            key(homeChatViewKey, homeRuntime?.id) {
                V1ChatRoute(
                    app = app,
                    chatViewModel = homeChatViewModel,
                    selectedRuntime = homeRuntime,
                    workspaces = workspaceState.workspaces,
                    botId = null,
                    onBack = { exitHomeChat() },
                    onOpenDrawer = { homeDrawerRequest += 1 },
                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                    onOpenProjects = { navController.navigate(ROUTE_PROJECTS) { launchSingleTop = true } },
                    onOpenBotSettings = { id -> navController.navigate(botEditorRoute(id)) { launchSingleTop = true } },
                    onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
                    onOpenSubscriptions = { navController.navigate(ROUTE_SUBSCRIPTIONS) { launchSingleTop = true } },
                )
            }
        }
    }
    // Bot chat slot: keep the exact same slot contract (`(bottomInset: Dp) -> Unit`) when the
    // Bots group-chat composable replaces V1ChatRoute here. Only the Bots tab uses this slot;
    // Home and More never see Bot state.
    val botsChatContent: (@Composable (Dp) -> Unit)? =
        botsChatViewModel?.let { botsVm ->
            val botIdForChat = activeBotBotId
            val content: @Composable (Dp) -> Unit = { bottomInset ->
                Box(modifier = Modifier.fillMaxSize().padding(bottom = bottomInset)) {
                    key(botsChatViewKey, botsRuntime?.id) {
                        V1ChatRoute(
                            app = app,
                            chatViewModel = botsVm,
                            selectedRuntime = botsRuntime,
                            workspaces = workspaceState.workspaces,
                            botId = botIdForChat,
                            onBack = { exitBotChat() },
                            onOpenDrawer = { homeDrawerRequest += 1 },
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                            onOpenProjects = { navController.navigate(ROUTE_PROJECTS) { launchSingleTop = true } },
                            onOpenBotSettings = { id -> navController.navigate(botEditorRoute(id)) { launchSingleTop = true } },
                            onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
                            onOpenSubscriptions = { navController.navigate(ROUTE_SUBSCRIPTIONS) { launchSingleTop = true } },
                        )
                    }
                }
            }
            content
        }

    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        if (onboardingVisible) {
            V1OnboardingRoute(
                app = app,
                onFinished = {
                    onboardingVisible = false
                    // Re-sync the Home context once with whatever model/agent onboarding saved.
                    homeContextSyncPending = true
                },
                modifier = Modifier.fillMaxSize(),
            )
            return@MCodeTheme
        }
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(ROUTE_SETUP_GUIDE) {
                    V1OnboardingRoute(
                        app = app,
                        onFinished = popBack,
                        modifier = Modifier.fillMaxSize(),
                        startInSetupMode = true,
                        onBack = popBack,
                    )
                }
                composable(ROUTE_HOME) {
                    V1ShellScreen(
                        state = shellState,
                        actions = shellActions,
                        selectedTab = selectedTab,
                        onSelectTab = ::selectShellTab,
                        openDrawerRequest = homeDrawerRequest,
                        homeChatContent = if (homeChatActive) homeChatContent else null,
                        botsChatContent = if (activeBotBotId != null) botsChatContent else null,
                    )
                }

                composable(
                    route = ROUTE_BOT_EDIT,
                    arguments =
                        listOf(
                            navArgument("botId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    val botId =
                        decodeArg(backStackEntry.arguments?.getString("botId"))?.takeIf { it.isNotBlank() }
                    V1BotEditorRoute(
                        app = app,
                        botId = botId,
                        onBack = popBack,
                        onStartChat = { bot -> launchBot(bot) },
                        onOpenSession = { id, conversationId, runtimeId, title, workspacePath ->
                            openBotConversation(id, conversationId, runtimeId, title, workspacePath)
                        },
                    )
                }

                composable(ROUTE_PROJECTS) {
                    V1ProjectsRoute(
                        app = app,
                        onBack = popBack,
                        onOpenChat = { workspacePath -> startFreshChat(workspacePath, null) },
                        onOpenFiles = { path -> navController.navigate(filesRoute(path)) { launchSingleTop = true } },
                        onOpenTerminal = { path -> navController.navigate(terminalRoute(directory = path)) { launchSingleTop = true } },
                        onOpenGit = { path -> navController.navigate(gitRoute(path)) { launchSingleTop = true } },
                    )
                }

                composable(
                    route = ROUTE_FILES,
                    arguments =
                        listOf(
                            navArgument("workspace") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    V1FilesRoute(
                        app = app,
                        initialWorkspacePath = decodeArg(backStackEntry.arguments?.getString("workspace")),
                        onBack = popBack,
                        onOpenTerminal = { path -> navController.navigate(terminalRoute(directory = path)) { launchSingleTop = true } },
                    )
                }

                composable(
                    route = ROUTE_GIT,
                    arguments =
                        listOf(
                            navArgument("workspace") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    V1GitRoute(
                        app = app,
                        initialWorkspacePath = decodeArg(backStackEntry.arguments?.getString("workspace")),
                        onBack = popBack,
                        onOpenTerminal = { path -> navController.navigate(terminalRoute(directory = path)) { launchSingleTop = true } },
                    )
                }

                composable(
                    route = ROUTE_TERMINAL,
                    arguments =
                        listOf(
                            navArgument("directory") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("command") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    V1TerminalRoute(
                        app = app,
                        initialDirectory = decodeArg(backStackEntry.arguments?.getString("directory")),
                        initialCommand = decodeArg(backStackEntry.arguments?.getString("command")),
                        onBack = popBack,
                    )
                }

                composable(ROUTE_SUBSCRIPTIONS) { V1SubscriptionsRoute(app = app, onBack = popBack) }
                composable(ROUTE_AGENTS) { V1AgentsRoute(app = app, onBack = popBack) }
                composable(ROUTE_ENVIRONMENT) {
                    V1EnvironmentRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSetupGuide = {
                            navController.navigate(ROUTE_SETUP_GUIDE) { launchSingleTop = true }
                        },
                    )
                }
                composable(ROUTE_MCP) { V1McpRoute(app = app, onBack = popBack) }
                composable(ROUTE_SCHEDULES) {
                    V1SchedulesRoute(
                        app = app,
                        onBack = popBack,
                        onOpenChat = { sessionId, runtimeId ->
                            val known = app.catalogRepository.allSessions.value.firstOrNull { it.session.id == sessionId }
                            openSessionByDeepLink(
                                sessionId = sessionId,
                                runtimeId = runtimeId.takeIf { it.isNotBlank() } ?: known?.runtimeId,
                                title = known?.session?.title?.takeIf { it.isNotBlank() } ?: sessionId,
                                directory = known?.session?.directory,
                            )
                        },
                    )
                }
                composable(ROUTE_SETTINGS) {
                    V1SettingsRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSession = { runtimeId, sessionId, title, directory ->
                            openSessionByDeepLink(sessionId, runtimeId, title, directory)
                        },
                        archivedSessionIds = archivedSessionIdSet,
                        deletedSessionIds = deletedSessionIdSet + supersededSessionIds,
                        inboxVisibleSessionId = visibleChatSession,
                        onArchiveRestored = { ids ->
                            archivedSessionIds.update { it - ids }
                            deletedSessionIds.update { it - ids }
                            app.preferences.markSessionsRestored(ids)
                        },
                        onArchiveDeleted = { ids ->
                            archivedSessionIds.update { it - ids }
                            deletedSessionIds.update { it + ids }
                            app.preferences.forgetRestoredSessions(ids)
                        },
                    )
                }
                composable(ROUTE_ARCHIVE) {
                    V1ArchiveRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSession = { chat ->
                            openSessionByDeepLink(
                                chat.session.id,
                                chat.runtimeId,
                                chat.session.title,
                                chat.session.directory,
                            )
                        },
                        onSessionsRestored = { ids ->
                            archivedSessionIds.update { it - ids }
                            deletedSessionIds.update { it - ids }
                            app.preferences.markSessionsRestored(ids)
                        },
                        onSessionsDeleted = { ids ->
                            archivedSessionIds.update { it - ids }
                            deletedSessionIds.update { it + ids }
                            app.preferences.forgetRestoredSessions(ids)
                        },
                        onOpenAutoArchiveSettings = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        },
                    )
                }
                composable(ROUTE_MESSAGE_SEARCH) {
                    V1MessageSearchRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSession = { runtimeId, sessionId, title, directory ->
                            openSessionByDeepLink(sessionId, runtimeId, title, directory)
                        },
                        hiddenSessionIds = deletedSessionIdSet + supersededSessionIds,
                        archivedSessionIds = archivedSessionIdSet,
                    )
                }
                composable(ROUTE_INBOX) {
                    V1InboxRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSession = { sessionId, title, runtimeId ->
                            openSessionByDeepLink(sessionId, runtimeId, title, null)
                        },
                        visibleSessionId = visibleChatSession,
                        hiddenSessionIds = deletedSessionIdSet + supersededSessionIds + archivedSessionIdSet,
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp),
            )
        }

        interruptedNotice?.let { notice ->
            V1InterruptedRunDialog(
                notice = notice,
                onDismiss = app.interruptedRuns::dismiss,
            )
        }
    }
}

private fun relativeTimeLabel(
    context: android.content.Context,
    epochMillis: Long,
): String {
    val minutes = ((System.currentTimeMillis() - epochMillis).coerceAtLeast(0L)) / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "刚刚"
        hours < 1L -> "${minutes} 分钟前"
        days < 1L -> "${hours} 小时前"
        else -> "${days} 天前"
    }
}

@Composable
private fun V1InterruptedRunDialog(
    notice: InterruptedRunNotice,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val reason =
        when (notice.reason) {
            ProcessExitReason.LOW_MEMORY -> "系统内存不足，结束了上一个运行中的任务。"
            ProcessExitReason.KILLED_BY_SYSTEM -> "系统结束了应用进程。"
            ProcessExitReason.CRASH -> "应用上次运行时发生崩溃。"
            ProcessExitReason.NOT_RESPONDING -> "应用上次运行时无响应。"
            ProcessExitReason.USER_STOPPED, ProcessExitReason.OTHER, null -> null
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text("上一次运行被中断", style = MCode.typography.title2) },
        text = {
            Text(
                buildString {
                    append("有 ${notice.sessionIds.size} 个正在执行的会话被系统中断。")
                    if (reason != null) append("\n").append(reason)
                    append("\n请打开对应会话查看已保留的内容并决定是否重新发送。")
                },
                style = MCode.typography.callout,
            )
        },
        confirmButton = {
            com.movn.mcode.core.designsystem.component.MPrimaryButton(
                text = "知道了",
                onClick = onDismiss,
            )
        },
    )
}
