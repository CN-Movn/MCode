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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.movn.mcode.core.designsystem.theme.MTransitions
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.core.model.Bot
import com.movn.mcode.feature.shell.V1AgentOption
import com.movn.mcode.feature.shell.V1BotGroupSummary
import com.movn.mcode.feature.shell.V1BotSummary
import com.movn.mcode.feature.shell.V1HomeState
import com.movn.mcode.feature.shell.V1MessageSearchHit
import com.movn.mcode.feature.shell.V1MessageSearchState
import com.movn.mcode.feature.shell.V1ModelOption
import com.movn.mcode.feature.shell.V1MoreCardState
import com.movn.mcode.feature.shell.V1MoreDestination
import com.movn.mcode.feature.shell.V1ProjectOption
import com.movn.mcode.feature.shell.ChatIndicator
import com.movn.mcode.feature.shell.V1RecentChat
import com.movn.mcode.feature.shell.V1SearchEntry
import com.movn.mcode.feature.shell.V1ShellActions
import com.movn.mcode.feature.shell.V1ShellScreen
import com.movn.mcode.feature.shell.V1ShellState
import com.movn.mcode.feature.shell.V1ShellTab
import com.movn.mcode.feature.shell.V1SidebarSortMode
import com.movn.mcode.v1.bots.BotPromptBuilder
import com.movn.mcode.v1.bots.group.BotGroupRunStatus
import com.movn.mcode.v1.bots.group.ui.V1BotGroupChatContent
import com.movn.mcode.v1.bots.group.ui.V1BotGroupEditorRoute
import com.movn.mcode.v1.bots.group.ui.rememberBotGroupService
import com.movn.mcode.v1.bots.ui.V1BotEditorRoute
import com.movn.mcode.v1.more.projects.ProjectDeletionRules
import com.movn.mcode.v1.more.projects.deleteProjectContent
import com.movn.mcode.v1.chat.V1ChatConfirmationResult
import com.movn.mcode.v1.chat.V1ChatRoute
import com.movn.mcode.v1.chat.V1ChatSessionController
import com.movn.mcode.v1.chat.applyV1ModelConfigToPreferences
import com.movn.mcode.v1.chat.buildV1HomeModelPickerState
import com.movn.mcode.v1.chat.buildV1PreviewRuntimeCatalogs
import com.movn.mcode.v1.chat.findV1ModelForDraft
import com.movn.mcode.v1.chat.importV1Attachments
import com.movn.mcode.v1.chat.v1ModelPickerDraftToChatConfig
import com.movn.mcode.v1.chat.v1RuntimeLabel
import com.movn.mcode.v1.more.accounts.V1SubscriptionsRoute
import com.movn.mcode.v1.more.agents.V1AgentsRoute
import com.movn.mcode.v1.more.archive.V1ArchiveRoute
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
import com.yugahashimoto.andcode.data.settings.SessionChainTracker
import com.yugahashimoto.andcode.data.settings.SessionContinuityRepository
import com.yugahashimoto.andcode.data.settings.SessionEffortRepository
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.feature.chat.V1ChatModelConfig
import com.yugahashimoto.andcode.feature.chat.InterruptedRunNotice
import com.yugahashimoto.andcode.feature.chat.ProcessExitReason
import com.yugahashimoto.andcode.feature.chat.runtimeModelCatalogue
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import com.yugahashimoto.andcode.startup.LOCAL_RUNTIME_ID
import com.yugahashimoto.andcode.ui.ChatDeepLink
import com.yugahashimoto.andcode.ui.ViewModelFactory
import java.io.File
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
private const val ROUTE_BOT_GROUP_EDIT = "v1/bots/group/edit?groupId={groupId}"
private const val ROUTE_PROJECTS = "v1/more/projects"
private const val ROUTE_FILES = "v1/more/files?workspace={workspace}"
private const val ROUTE_GIT = "v1/more/git?workspace={workspace}"
private const val ROUTE_TERMINAL = "v1/more/terminal?directory={directory}&command={command}"
private const val ROUTE_SUBSCRIPTIONS = "v1/more/subscriptions"
private const val ROUTE_AGENTS = "v1/more/agents"
// Keep the existing saved navigation ID for the environment page, now under Settings.
private const val ROUTE_ENVIRONMENT = "v1/more/environment"
private const val ROUTE_MCP = "v1/more/mcp"
private const val ROUTE_SCHEDULES = "v1/more/schedules"
private const val ROUTE_SETTINGS = "v1/more/settings"
private const val ROUTE_ARCHIVE = "v1/more/archive"
private const val ROUTE_MESSAGE_SEARCH = "v1/more/search"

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

private fun botGroupEditorRoute(groupId: String? = null): String =
    if (groupId.isNullOrBlank()) "v1/bots/group/edit" else "v1/bots/group/edit?groupId=${encodeArg(groupId)}"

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

private sealed interface PendingStorageAction {
    data class FreshChat(
        val workspacePath: String?,
        val prompt: String?,
        val enterChat: Boolean = true,
    ) : PendingStorageAction

    data class OpenBot(val botId: String) : PendingStorageAction
}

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
    val repositoryPreviewCatalogs by app.catalogRepository.previewCatalogs.collectAsState()
    val activityState by app.activityRepository.state.collectAsState()
    val localRuntimeStatus by app.localRuntimeManager.state.collectAsState()
    val bots by app.bots.bots.collectAsState()
    val schedules by app.scheduleRepository.schedules.collectAsState()
    val interruptedNotice by app.interruptedRuns.notice.collectAsState()
    val botGroupService = rememberBotGroupService(app)

    val effortStore = remember { SessionEffortRepository(context.applicationContext) }
    val continuityStore = remember { SessionContinuityRepository(context.applicationContext) }
    val draftRepository = remember { DraftRepository(context.applicationContext) }
    val deletedSessionIds = remember { MutableStateFlow<Set<String>>(emptySet()) }
    val archivedSessionIds = remember { MutableStateFlow<Set<String>>(emptySet()) }
    val visibleChatSessionId = remember { MutableStateFlow<String?>(null) }
    var messageSearchState by remember { mutableStateOf(V1MessageSearchState()) }
    var messageSearchJob by remember { mutableStateOf<Job?>(null) }
    var settingsInitialPageKey by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsInitialDialogKey by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsInitialSectionKey by rememberSaveable { mutableStateOf<String?>(null) }

    // Physical cleanup for sessions replaced by a cross-agent handoff: remove the backend
    // session, its per-session effort/continuity/draft records and message-search cache, then let
    // the catalog drop it. The tracker keeps a tombstone until this hook has run.
    DisposableEffect(app) {
        val hook: suspend (String?, String) -> Unit = { oldRuntimeId, oldSessionId ->
            val targets = app.runtimeRegistry.targets.value
            val candidates =
                if (!oldRuntimeId.isNullOrBlank()) {
                    targets.filter { it.id == oldRuntimeId }
                } else {
                    targets
                }
            runCatching { candidates.any { target -> target.deleteSession(oldSessionId) } }
            if (!oldRuntimeId.isNullOrBlank()) {
                runCatching { effortStore.clear(oldRuntimeId, oldSessionId) }
                runCatching { continuityStore.clear(oldRuntimeId, oldSessionId) }
            }
            runCatching { draftRepository.clear(oldSessionId) }
            runCatching { app.messageSearch.forget(oldSessionId) }
            app.catalogRepository.refreshSessionsOnly()
        }
        val previous = SessionChainTracker.onDeleteSuperseded
        SessionChainTracker.onDeleteSuperseded = hook
        onDispose {
            if (SessionChainTracker.onDeleteSuperseded === hook) {
                SessionChainTracker.onDeleteSuperseded = previous
            }
        }
    }

    val workspaceViewModel: WorkspaceViewModel =
        viewModel(
            key = "v1-workspaces",
            factory =
                ViewModelFactory {
                    WorkspaceViewModel(
                        app.runtimeRegistry,
                        app.catalogRepository,
                        app.localRuntimeManager,
                        app.settings,
                        File(context.filesDir, "runtime/workspace"),
                    )
                },
        )
    val workspaceState by workspaceViewModel.state.collectAsState()

    // Local chats default to the phone's Download folder, which the sandbox can only mount after
    // the all-files access grant. Never silently fall back to the internal /workspace mount for a
    // new chat: promote the permission up front and continue the pending action once granted.
    var storageAccessGranted by remember { mutableStateOf(app.deviceStorageAccess.isGranted()) }
    var showStorageAccessDialog by remember { mutableStateOf(false) }
    var pendingStorageAction by remember { mutableStateOf<PendingStorageAction?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    fun phoneStorageGrantedNow(): Boolean {
        val granted = app.deviceStorageAccess.isGranted()
        if (granted != storageAccessGranted) storageAccessGranted = granted
        return granted
    }
    val requestStorageAccess: () -> Unit = {
        val launched =
            runCatching { context.startActivity(app.deviceStorageAccess.settingsIntent()) }.isSuccess
        if (!launched) {
            runCatching { context.startActivity(app.deviceStorageAccess.settingsFallbackIntent()) }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val granted = app.deviceStorageAccess.isGranted()
                    if (granted != storageAccessGranted) {
                        storageAccessGranted = granted
                        workspaceViewModel.onDeviceStorageAccessChanged()
                    }
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val settingsViewModel: SettingsViewModel =
        viewModel(
            key = "v1-settings",
            factory =
                ViewModelFactory {
                    SettingsViewModel(
                        catalog = app.catalogRepository,
                        preferences = app.preferences,
                        credentials = app.providerCredentials,
                        settings = app.settings,
                        registry = app.runtimeRegistry,
                        voskModels = app.voskModels,
                        providerDisconnectRejectedMessage = context.getString(R.string.provider_disconnect_rejected),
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
    // hiding the Home chat slot on tab switch keeps its draft and runtime work alive. Bot/group
    // chats are scoped to the Bots tab: entering Bots from another tab closes any active chat and
    // lands on the Bots home list. Home chats never carry a Bot context provider; the Bot context
    // binds its provider to the active Bot chat only.
    //
    // Design notes:
    //  * ChatViewModel is built in one place (`chatViewModelFactory`) and instantiated for the
    //    `home` and `bots` contexts only, sharing the app-level activity, notification and catalog
    //    repositories.
    //  * The Home overview model picker operates on `homeChatViewModel`; Bot chat picker actions
    //    operate on `botsChatViewModel` through V1ChatRoute, keeping the two contexts independent.
    //  * The shell only hosts `botsChatContent`; a group chat replaces the V1ChatRoute slot and
    //    receives the same bottom inset while keeping its own ViewModel/context key.
    var selectedTabKey by rememberSaveable { mutableStateOf(V1ShellTab.HOME.key) }
    val selectedTab = V1ShellTab.fromKey(selectedTabKey)
    var homeChatRuntimeId by rememberSaveable { mutableStateOf(selectedRuntime?.id) }
    var homeChatActive by rememberSaveable { mutableStateOf(false) }
    var homeChatViewKey by rememberSaveable { mutableIntStateOf(0) }
    var activeBotBotId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeBotGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var botsChatRuntimeId by rememberSaveable { mutableStateOf<String?>(null) }
    var botsChatViewKey by rememberSaveable { mutableIntStateOf(0) }
    var homeOverviewPreviewRuntimeId by remember { mutableStateOf<String?>(null) }
    var homeOverviewApplyInFlight by remember { mutableStateOf(false) }
    var homeOverviewApplyError by remember { mutableStateOf<String?>(null) }
    var homeOverviewCommitToken by remember { mutableIntStateOf(0) }
    var pendingHomeOverviewConfig by remember { mutableStateOf<V1ChatModelConfig?>(null) }
    var pendingHomeOverviewRuntimeId by remember { mutableStateOf<String?>(null) }
    var homeOverviewReturnRuntimeId by remember { mutableStateOf<String?>(null) }

    val homeRuntime: RuntimeTarget? =
        homeChatRuntimeId?.let { id -> runtimeTargets.firstOrNull { it.id == id } } ?: selectedRuntime
    val botsRuntime: RuntimeTarget? =
        botsChatRuntimeId?.let { id -> runtimeTargets.firstOrNull { it.id == id } } ?: selectedRuntime

    fun chatViewModelFactory(runtime: RuntimeTarget?, botMode: Boolean = false): ViewModelProvider.Factory {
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
                // Bot conversations default to full access; Home chats follow the user's preference.
                shouldAutoAccept = { botMode || app.preferences.state.value.autoAcceptPermissions },
                pendingPermissions = { id -> app.activityRepository.state.value.permissionsFor(runtimeId, id) },
                effortStore = effortStore,
                onPermissionResolved = app.activityRepository::resolvePermission,
                onQuestionResolved = app.notifications::cancelQuestion,
                onSessionCreated = app.catalogRepository::refreshSessionsOnly,
                onCodexFastModeChanged = app.preferences::setCodexFastMode,
                onAutoAcceptPermissionsChanged = app.preferences::setAutoAcceptPermissions,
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
                factory = chatViewModelFactory(botsRuntime, botMode = true),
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

    // Stable transaction coordinators for the two independent chat contexts. They survive runtime
    // switches so a pending handoff queued for the target runtime is still delivered when the root
    // instantiates that runtime's new ChatViewModel.
    val homeSessionController =
        remember(app) {
            V1ChatSessionController(
                previewRepository = app.catalogRepository,
                draftStore = draftRepository,
                runtimeLabel = { runtimeId ->
                    app.runtimeRegistry.targets.value.firstOrNull { it.id == runtimeId }?.let(::v1RuntimeLabel)
                        ?: runtimeId
                },
            )
        }
    val botsSessionController =
        remember(app) {
            V1ChatSessionController(
                previewRepository = app.catalogRepository,
                draftStore = draftRepository,
                runtimeLabel = { runtimeId ->
                    app.runtimeRegistry.targets.value.firstOrNull { it.id == runtimeId }?.let(::v1RuntimeLabel)
                        ?: runtimeId
                },
            )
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
            when {
                activeBotBotId != null -> botsChatRuntimeId = runtimeId
                activeBotGroupId != null -> Unit
                else -> homeChatRuntimeId = runtimeId
            }
        } else {
            homeChatRuntimeId = runtimeId
        }
    }

    var pendingSession by remember { mutableStateOf<PendingOpenSession?>(null) }
    var pendingBotAction by remember { mutableStateOf<PendingBotAction?>(null) }
    var pendingToken by remember { mutableLongStateOf(0L) }

    val allSessions by app.catalogRepository.allSessions.collectAsState()
    val botConversations by app.bots.conversations.collectAsState()
    val botKnownConversationIds by app.bots.ownedConversationIds.collectAsState()
    val botGroupOwnedSessionIds by botGroupService.ownedSessionIds.collectAsState()
    val sessionPullRequests by app.pullRequestStatusRepository.sessionStatuses.collectAsState()
    val supersededSessionIds by com.yugahashimoto.andcode.data.settings.SessionChainTracker.supersededIds.collectAsState()
    val deletedSessionIdSet by deletedSessionIds.collectAsState()
    val archivedSessionIdSet by archivedSessionIds.collectAsState()
    val visibleChatSession by visibleChatSessionId.collectAsState()
    val activeBotSessionId = if (activeBotBotId != null) botsChatState?.sessionId else null
    val botOwnedSessionIds =
        remember(
            botConversations,
            botKnownConversationIds,
            bots,
            botGroupOwnedSessionIds,
            activeBotSessionId,
        ) {
            buildV1BotOwnedSessionIds(
                botConversationIds =
                    botConversations.map { it.conversationId.value } +
                        botKnownConversationIds +
                        bots.mapNotNull { it.lastConversationId?.value },
                groupMemberSessionIds = botGroupOwnedSessionIds,
            ).let { owned -> if (activeBotSessionId != null) owned + activeBotSessionId else owned }
        }
    val recentSessions =
        remember(
            allSessions,
            activityState.activeSessionIds,
            activityState.completedSessionIds,
            preferences.pinnedSessionIds,
            supersededSessionIds,
            deletedSessionIdSet,
            archivedSessionIdSet,
            botOwnedSessionIds,
            sessionPullRequests,
            workspaceState.workspaces,
        ) {
            buildV1RecentSessions(
                allSessions = allSessions,
                activeSessionIds = activityState.activeSessionIds,
                completedSessionIds = activityState.completedSessionIds,
                pinnedSessionIds = preferences.pinnedSessionIds,
                excludedSessionIds = deletedSessionIdSet + archivedSessionIdSet + botOwnedSessionIds,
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

    LaunchedEffect(
        homeRuntime?.id,
        homeRuntime?.type,
        workspaceState.workspaces,
        workspaceState.defaultWorkspacePath,
        homeChatState.sessionId,
        homeChatState.selectedWorkspacePath,
    ) {
        if (homeChatState.sessionId != null) return@LaunchedEffect
        val currentPath = homeChatState.selectedWorkspacePath
        val localRuntime = homeRuntime?.type == RuntimeType.LOCAL
        val validCurrent =
            currentPath?.takeIf { path ->
                path.isNotBlank() &&
                    (
                        !localRuntime ||
                            (
                                WorkspaceFolders.isPhoneStoragePath(path) &&
                                    workspaceState.workspaces.any { workspace ->
                                        WorkspaceFolders.canonicalGuestPath(workspace.path) ==
                                            WorkspaceFolders.canonicalGuestPath(path)
                                    }
                                )
                        )
            }
        if (validCurrent == null) {
            val fallback =
                if (localRuntime) {
                    WorkspaceFolders.sanitizedDefaultWorkspacePath(workspaceState.defaultWorkspacePath)
                } else {
                    workspaceState.workspaces.firstOrNull()?.path
                }
            if (fallback != null && fallback != currentPath) {
                homeChatViewModel.selectWorkspace(fallback)
            }
        }
    }

    // Deliver a cross-runtime Home chat handoff (with its staged model config) as soon as the new
    // runtime's ViewModel is active. Applying here also marks the context configured so the
    // preference replay effect never overwrites the carried conversation's selection.
    LaunchedEffect(homeChatViewModel, homeRuntime?.id, homeSessionController) {
        val runtimeId = homeRuntime?.id ?: return@LaunchedEffect
        val result = homeSessionController.consumeAndApply(runtimeId, homeChatViewModel)
        if (result is V1ChatConfirmationResult.Applied) {
            applyV1ModelConfigToPreferences(app, result.config)
            homeContextConfigured = true
            homeContextSyncPending = false
        }
    }

    // Home overview picker confirmation: same-runtime applies immediately to the Home ViewModel;
    // cross-runtime switches first and applies once the target runtime's ViewModel exists. Nothing
    // is committed and no continuation is manufactured from any hidden conversation.
    LaunchedEffect(homeChatViewModel, homeRuntime?.id, pendingHomeOverviewConfig) {
        val pending = pendingHomeOverviewConfig ?: return@LaunchedEffect
        val targetRuntimeId = pendingHomeOverviewRuntimeId
        if (targetRuntimeId != null && homeRuntime?.id != targetRuntimeId) return@LaunchedEffect
        if (targetRuntimeId != null && homeSessionController.pendingContinuation(targetRuntimeId) != null) {
            return@LaunchedEffect
        }
        if (homeChatViewModel.uiState.value.isRunning) {
            pendingHomeOverviewConfig = null
            pendingHomeOverviewRuntimeId = null
            homeOverviewApplyInFlight = false
            homeOverviewApplyError = context.getString(R.string.v1_shell_switch_busy)
            val returnRuntimeId = homeOverviewReturnRuntimeId
            homeOverviewReturnRuntimeId = null
            if (returnRuntimeId != null && returnRuntimeId != homeRuntime?.id) {
                app.selectRuntime(returnRuntimeId)
            }
            return@LaunchedEffect
        }
        val result = homeChatViewModel.applyModelConfiguration(pending)
        if (result.isSuccess) {
            applyV1ModelConfigToPreferences(app, pending)
            homeContextConfigured = true
            homeContextSyncPending = false
            pendingHomeOverviewConfig = null
            pendingHomeOverviewRuntimeId = null
            homeOverviewReturnRuntimeId = null
            homeOverviewPreviewRuntimeId = null
            homeOverviewApplyInFlight = false
            homeOverviewApplyError = null
            homeOverviewCommitToken += 1
        } else {
            val message =
                result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: context.getString(R.string.v1_shell_switch_failed)
            pendingHomeOverviewConfig = null
            pendingHomeOverviewRuntimeId = null
            homeOverviewApplyInFlight = false
            homeOverviewApplyError = message
            val returnRuntimeId = homeOverviewReturnRuntimeId
            homeOverviewReturnRuntimeId = null
            if (returnRuntimeId != null && returnRuntimeId != homeRuntime?.id) {
                app.selectRuntime(returnRuntimeId)
            }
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

    // Deliver a cross-runtime Bot chat handoff into the target runtime's active ViewModel.
    LaunchedEffect(botsChatViewModel, botsRuntime?.id, botsSessionController) {
        val vm = botsChatViewModel ?: return@LaunchedEffect
        val runtimeId = botsRuntime?.id ?: return@LaunchedEffect
        val result = botsSessionController.consumeAndApply(runtimeId, vm)
        if (result is V1ChatConfirmationResult.Applied) {
            applyV1ModelConfigToPreferences(app, result.config)
        }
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
            RuntimeState.Disconnected -> context.getString(R.string.v1_shell_offline)
            RuntimeState.Connecting -> context.getString(R.string.v1_shell_connecting)
            is RuntimeState.Connected -> context.getString(R.string.v1_shell_online)
            is RuntimeState.Unavailable -> state.reason.ifBlank { context.getString(R.string.v1_shell_unavailable) }
            is RuntimeState.Failed -> state.message.ifBlank { context.getString(R.string.v1_shell_failed) }
        }

    fun targetLabel(target: RuntimeTarget): String =
        target.agent?.let { context.getString(it.displayNameRes) } ?: target.displayName

    // Home overview reflects the Home context's own runtime (even while another tab temporarily
    // shows a Bot conversation on a different runtime).
    val homeRuntimeState: RuntimeState? = homeRuntime?.let(::stateOf)
    val runtimeNotice =
        when {
            homeRuntime == null -> context.getString(R.string.v1_shell_choose_runtime)
            else ->
                when (val state = homeRuntimeState ?: RuntimeState.Disconnected) {
                    RuntimeState.Disconnected -> context.getString(R.string.v1_shell_check_connection)
                    RuntimeState.Connecting -> context.getString(R.string.v1_shell_starting)
                    is RuntimeState.Connected -> null
                    is RuntimeState.Unavailable -> state.reason
                    is RuntimeState.Failed -> state.message
                }
        }
    val agentAvailable = homeRuntime != null && homeRuntimeState is RuntimeState.Connected
    val agentLabel = homeRuntime?.let(::targetLabel) ?: context.getString(R.string.v1_shell_no_agent)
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
        } ?: context.getString(R.string.v1_shell_default_model)
    val selectedProjectPath = homeChatState.selectedWorkspacePath
    val projectLabel =
        workspaceState.workspaces.firstOrNull { it.path == selectedProjectPath }?.name
            ?: selectedProjectPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val projectOptions = workspaceState.workspaces.map { V1ProjectOption(path = it.path, label = it.name) }
    val needsPhoneStorageAccess =
        homeRuntime?.type == RuntimeType.LOCAL &&
            !storageAccessGranted &&
            (
                selectedProjectPath?.let(WorkspaceFolders::isPhoneStoragePath) == true ||
                    WorkspaceFolders.isPhoneStoragePath(workspaceState.defaultWorkspacePath)
            )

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
                notify(context.getString(R.string.v1_shell_rename_failed))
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
                notify(context.getString(R.string.v1_shell_delete_failed, failed.size))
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
                notify(context.getString(R.string.v1_shell_archive_failed, failed.size))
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
                                    progress.hits
                                        .filterNot { hit -> hit.ref.session.id in botOwnedSessionIds }
                                        .map { hit ->
                                            val session = hit.ref.session
                                            V1MessageSearchHit(
                                                sessionId = session.id,
                                                title =
                                                    session.title.takeIf { it.isNotBlank() }
                                                        ?: session.slug?.takeIf { it.isNotBlank() }
                                                        ?: context.getString(R.string.v1_shell_new_chat),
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
    var homeOverviewResetToken by rememberSaveable { mutableIntStateOf(0) }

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

    fun exitBotGroupChat() {
        activeBotGroupId = null
    }

    // Opens a group chat inside the Bots tab's persistent shell slot (not as a full-screen detail
    // route) so the bottom navigation stays visible inside the Bots tab. The active Bot
    // conversation and group conversation are mutually exclusive; entering Bots through the
    // bottom navigation later resets both back to the Bots home list.
    fun openBotGroupChat(groupId: String) {
        if (botGroupService.group(groupId) == null) {
            notify(context.getString(R.string.v1_shell_group_removed))
            return
        }
        botsChatViewModel?.setBotContextProvider(null)
        activeBotBotId = null
        pendingBotAction = null
        activeBotGroupId = groupId
        selectedTabKey = V1ShellTab.BOTS.key
        returnToShell()
    }

    // Shell tab selection: switching tabs restores that tab's own runtime (so the active catalog
    // matches the visible chat) without touching the Home ViewModel/session. Re-selecting the
    // active tab returns to its root (Home overview / Bots list), and entering Bots from any other
    // tab also closes an active Bot/group chat so Bots always starts at its list.
    fun selectShellTab(tab: V1ShellTab) {
        // Read the live state object rather than a captured composition value: the callback is
        // handed to the shell's bottom navigation and must evaluate the current tab on every tap
        // (a stale captured HOME turned every Home tap into the re-select/exit gesture).
        val currentTab = V1ShellTab.fromKey(selectedTabKey)
        if (tab == currentTab) {
            when (tab) {
                V1ShellTab.HOME -> if (homeChatActive) exitHomeChat()
                V1ShellTab.BOTS ->
                    when {
                        activeBotBotId != null -> exitBotChat()
                        activeBotGroupId != null -> exitBotGroupChat()
                    }
                V1ShellTab.MORE -> Unit
            }
            return
        }
        if (shouldResetActiveBotChatOnTabSelect(currentTab, tab)) {
            exitBotChat()
            exitBotGroupChat()
        }
        selectedTabKey = tab.key
        val currentRuntimeId = app.runtimeRegistry.selected.value?.id
        when (tab) {
            V1ShellTab.HOME -> {
                val targetRuntimeId = homeChatRuntimeId
                if (targetRuntimeId != null && currentRuntimeId != targetRuntimeId) {
                    app.selectRuntime(targetRuntimeId)
                }
            }
            V1ShellTab.BOTS, V1ShellTab.MORE -> Unit
        }
    }

    fun startFreshChat(
        workspacePath: String?,
        prompt: String?,
        enterChat: Boolean = true,
    ) {
        homeChatViewModel.setBotContextProvider(null)
        pendingSession = null
        val runtime = homeRuntime
        if (runtime == null) {
            notify(context.getString(R.string.v1_shell_install))
            navController.navigate(ROUTE_AGENTS) { launchSingleTop = true }
            return
        }
        if (runtime.state.value !is RuntimeState.Connected) {
            notify(context.getString(R.string.v1_shell_check_connection))
            return
        }
        val localRuntime = runtime.type == RuntimeType.LOCAL
        val fallbackDefault = WorkspaceFolders.sanitizedDefaultWorkspacePath(workspaceState.defaultWorkspacePath)
        val requestedPath =
            workspacePath?.trim()?.takeIf { it.isNotEmpty() }
                ?: homeChatState.selectedWorkspacePath
                    ?.trim()
                    ?.takeIf { path ->
                        path.isNotEmpty() &&
                            (
                                !localRuntime ||
                                    (
                                        WorkspaceFolders.isPhoneStoragePath(path) &&
                                            workspaceState.workspaces.any { workspace ->
                                                WorkspaceFolders.canonicalGuestPath(workspace.path) ==
                                                    WorkspaceFolders.canonicalGuestPath(path)
                                            }
                                        )
                                )
                    }
                ?: fallbackDefault
        val targetPath =
            if (localRuntime) {
                requestedPath.takeIf { WorkspaceFolders.isPhoneStoragePath(it) }
                    ?.let(WorkspaceFolders::canonicalGuestPath)
                    ?: fallbackDefault
            } else {
                requestedPath
            }
        if (localRuntime && WorkspaceFolders.isPhoneStoragePath(targetPath) && !phoneStorageGrantedNow()) {
            pendingStorageAction = PendingStorageAction.FreshChat(targetPath, prompt, enterChat)
            showStorageAccessDialog = true
            return
        }
        homeChatRuntimeId = runtime.id
        if (selectedRuntime?.id != runtime.id) app.selectRuntime(runtime.id)
        homeChatViewModel.newSession()
        targetPath.takeIf { it.isNotBlank() }?.let(homeChatViewModel::selectWorkspace)
        if (!prompt.isNullOrBlank()) homeChatViewModel.sendMessage(prompt)
        val shouldOpenChat = v1FreshHomeChatEntersChat(enterChat, prompt)
        if (shouldOpenChat) {
            homeChatActive = true
            homeChatViewKey += 1
        } else {
            // "New chat" is not a separate empty-chat page: reset and show a fresh Home overview.
            homeChatActive = false
            pendingSession = null
            homeOverviewResetToken += 1
        }
        selectedTabKey = V1ShellTab.HOME.key
        returnToShell()
    }

    val homeAttachmentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                val runtime = homeRuntime
                if (runtime == null || !agentAvailable) {
                    notify(context.getString(R.string.v1_shell_configure))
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
                            notify(context.getString(R.string.v1_shell_read_failed))
                        } else {
                            outcome.ready.forEach { prepared ->
                                val preview = prepared.preview
                                if (preview != null) {
                                    homeChatViewModel.addImageAttachment(prepared.attachment, preview)
                                } else {
                                    homeChatViewModel.addAttachment(prepared.attachment)
                                }
                            }
                            if (outcome.failedCount > 0) notify(context.getString(R.string.v1_shell_read_partial))
                            if (outcome.droppedFilenames.isNotEmpty()) {
                                notify(context.getString(R.string.v1_shell_remote_files, outcome.droppedFilenames.joinToString()))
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
            notify(context.getString(R.string.v1_shell_session_setup))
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
            notify(context.getString(R.string.v1_shell_no_runtime))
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
            notify(context.getString(R.string.v1_shell_install_agent, bot.agent.displayName))
            return
        }
        val resolvedTarget = target ?: runtimeTargetForBot(bot)
        if (resolvedTarget == null) {
            notify(context.getString(R.string.v1_shell_agent_missing, bot.agent.displayName))
            return
        }
        val localTarget = resolvedTarget.type == RuntimeType.LOCAL
        val botWorkspace =
            if (localTarget) {
                WorkspaceFolders.sanitizedDefaultWorkspacePath(bot.workingDirectory)
            } else {
                bot.workingDirectory.trim()
            }
        if (localTarget && WorkspaceFolders.isPhoneStoragePath(botWorkspace) && !phoneStorageGrantedNow()) {
            pendingStorageAction = PendingStorageAction.OpenBot(bot.id)
            showStorageAccessDialog = true
            return
        }
        if (selectedRuntime?.id != resolvedTarget.id) {
            app.selectRuntime(resolvedTarget.id)
        }
        // Bot chats live in the Bots tab with their own ViewModel context; the Home conversation
        // (its ViewModel, runtime and tab slot) is left untouched in the background.
        botsChatRuntimeId = resolvedTarget.id
        activeBotGroupId = null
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

    // Continue a blocked local chat/bot once the shared-storage grant returns. Wait briefly for
    // the runtime to finish restarting so the next session is created with /sdcard mounted.
    LaunchedEffect(storageAccessGranted) {
        if (!storageAccessGranted) return@LaunchedEffect
        val pending = pendingStorageAction ?: return@LaunchedEffect
        showStorageAccessDialog = false
        val pendingBot = (pending as? PendingStorageAction.OpenBot)?.let { app.bots.blob(it.botId) }
        val target =
            when (pending) {
                is PendingStorageAction.FreshChat -> homeRuntime
                is PendingStorageAction.OpenBot -> pendingBot?.let(::runtimeTargetForBot)
            }
        if (target != null) {
            delay(700)
            val deadline = System.currentTimeMillis() + 20_000L
            while (System.currentTimeMillis() < deadline && target.state.value !is RuntimeState.Connected) {
                delay(250)
            }
            if (target.state.value !is RuntimeState.Connected) {
                pendingStorageAction = null
                notify(context.getString(R.string.v1_shell_reconnecting))
                return@LaunchedEffect
            }
        }
        pendingStorageAction = null
        when (pending) {
            is PendingStorageAction.FreshChat ->
                startFreshChat(pending.workspacePath, pending.prompt, enterChat = pending.enterChat)
            is PendingStorageAction.OpenBot -> pendingBot?.let { launchBot(it) }
        }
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
            notify(context.getString(R.string.v1_shell_bot_removed))
            return
        }
        val preferred = app.runtimeRegistry.target(runtimeId)
        val target = preferred ?: runtimeTargetForBot(bot)
        if (target == null) {
            notify(context.getString(R.string.v1_shell_agent_missing, bot.agent.displayName))
            return
        }
        if (selectedRuntime?.id != target.id) app.selectRuntime(target.id)
        botsChatRuntimeId = target.id
        activeBotGroupId = null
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
            notify(context.getString(R.string.v1_shell_bot_removed))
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
                vm.selectWorkspace(
                    if (botsRuntime?.type == RuntimeType.LOCAL) {
                        WorkspaceFolders.sanitizedDefaultWorkspacePath(bot.workingDirectory)
                    } else {
                        bot.workingDirectory
                    },
                )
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
        remember(recentSessions, context, activityState, homeChatState.pendingQuestions, homeChatState.permissions) {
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
                    indicator = when {
                        activityState.permissions.any { it.sessionId == session.id } ||
                            session.id in activityState.questionSessions.values ||
                            homeChatState.permissions.any { it.sessionId == session.id } ||
                            homeChatState.pendingQuestions.any { it.request.sessionId == session.id } -> ChatIndicator.PENDING
                        session.isActive -> ChatIndicator.RUNNING
                        session.id in activityState.failedSessionIds -> ChatIndicator.FAILED
                        session.hasUnread -> ChatIndicator.REPLIED
                        else -> null
                    },
                    statusLabel =
                        when {
                            session.isActive -> context.getString(R.string.v1_shell_running)
                            session.hasUnread -> context.getString(R.string.v1_shell_done)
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
                            lastId != null && lastId in activityState.activeSessionIds -> context.getString(R.string.v1_shell_running)
                            lastId != null && lastId in activityState.completedSessionIds -> context.getString(R.string.v1_shell_update)
                            else -> null
                        },
                )
            }
        }

    val botGroups by botGroupService.groups.collectAsState()
    val botGroupRunStates by botGroupService.runStates.collectAsState()
    val botGroupSummaries =
        remember(botGroups, botGroupRunStates, bots) {
            botGroups.map { group ->
                val memberNames =
                    group.memberBotIds.mapNotNull { id -> bots.firstOrNull { it.id == id }?.name }
                V1BotGroupSummary(
                    id = group.id,
                    name = group.name,
                    subtitle = memberNames.joinToString(" · "),
                    memberCount = group.memberBotIds.size,
                    statusLabel =
                        if (botGroupRunStates[group.id]?.status == BotGroupRunStatus.RUNNING) {
                            context.getString(R.string.v1_shell_running)
                        } else {
                            null
                        },
                )
            }
        }

    val morePrefs = remember(context) { context.getSharedPreferences("mcode_v1_shell", android.content.Context.MODE_PRIVATE) }
    val storedPins = remember(morePrefs) { morePrefs.getStringSet("more_pinned", emptySet()).orEmpty().toSet() }
    var pinnedDestinations by remember(storedPins) {
        mutableStateOf(V1MoreDestination.restorePins(storedPins))
    }
    LaunchedEffect(morePrefs, storedPins) {
        val valid = pinnedDestinations.mapTo(mutableSetOf()) { it.name }
        if (storedPins != valid) morePrefs.edit().putStringSet("more_pinned", valid).apply()
    }
    val environmentSummary =
        when (val status = localRuntimeStatus) {
            LocalRuntimeStatus.NotInstalled -> context.getString(R.string.v1_shell_not_installed)
            is LocalRuntimeStatus.Ready -> context.getString(R.string.v1_shell_ready, status.version).trim()
            is LocalRuntimeStatus.Installing -> context.getString(R.string.v1_shell_installing)
            is LocalRuntimeStatus.Updating -> context.getString(R.string.v1_shell_updating)
            is LocalRuntimeStatus.Broken -> context.getString(R.string.v1_shell_broken)
            is LocalRuntimeStatus.UnsupportedAbi -> context.getString(R.string.v1_shell_unsupported)
        }
    val availableTargetCount = runtimeTargets.count { stateOf(it) !is RuntimeState.Unavailable }
    val moreSummaries =
        mapOf(
            V1MoreDestination.PROJECTS to context.resources.getQuantityString(
                R.plurals.v1_shell_projects, workspaceState.workspaces.size, workspaceState.workspaces.size,
            ),
            V1MoreDestination.AGENTS to context.getString(R.string.v1_shell_agents, availableTargetCount),
            V1MoreDestination.SCHEDULES to context.resources.getQuantityString(
                R.plurals.v1_shell_schedules, schedules.size, schedules.size,
            ),
        )
    val moreCards =
        V1MoreDestination.entries.map { destination ->
            V1MoreCardState(
                destination = destination,
                summary = moreSummaries[destination],
                pinned = destination in pinnedDestinations,
                enabled = true,
                searchKeywords = moreCardSearchKeywords(destination),
            )
        }

    val homePreviewRuntimeCatalogs =
        remember(
            homeRuntime?.id,
            runtimeTargets,
            targetStates,
            repositoryPreviewCatalogs,
            preferences.autoAcceptPermissions,
            preferences.codexFastMode,
            preferences.hiddenModelKeys,
            context,
        ) {
            buildV1PreviewRuntimeCatalogs(
                context = context,
                runtimeTargets = runtimeTargets,
                runtimeTargetStates = targetStates,
                previewCatalogs = repositoryPreviewCatalogs,
                committedRuntimeId = homeRuntime?.id,
                autoAcceptPermissions = preferences.autoAcceptPermissions,
                fastModeEnabledFor = { preferences.codexFastMode == true },
                hiddenModelKeys = preferences.hiddenModelKeys,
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
        ).copy(
            runtimeCatalogs = homePreviewRuntimeCatalogs,
            applying = homeOverviewApplyInFlight,
            applyError = homeOverviewApplyError,
        )

    val searchEntries = remember(context) { buildV1SearchEntries(context) }

    fun openSettingsTarget(
        pageKey: String? = null,
        dialogKey: String? = null,
        sectionKey: String? = null,
    ) {
        settingsInitialPageKey = pageKey
        settingsInitialDialogKey = dialogKey
        settingsInitialSectionKey = sectionKey
        navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
    }

    fun openSearchEntry(entry: V1SearchEntry) {
        val id = entry.id
        when {
            id == "more:environment" -> navController.navigate(ROUTE_ENVIRONMENT) { launchSingleTop = true }
            id == "more:archive" -> navController.navigate(ROUTE_ARCHIVE) { launchSingleTop = true }
            id == "more:message-search" -> navController.navigate(ROUTE_MESSAGE_SEARCH) { launchSingleTop = true }
            id == "more:create-bot" -> navController.navigate(botEditorRoute(null)) { launchSingleTop = true }
            id == "more:create-bot-group" -> navController.navigate(botGroupEditorRoute(null)) { launchSingleTop = true }
            id.startsWith("settings:page:") -> openSettingsTarget(pageKey = id.removePrefix("settings:page:"))
            id.startsWith("settings:dialog:") -> {
                val dialogKey = id.removePrefix("settings:dialog:")
                val sectionKey =
                    when (dialogKey) {
                        "theme", "language", "syntaxTheme" -> "appearance"
                        "sendBehavior", "toolCallDetail", "rateLimitDisplay" -> "chat"
                        "archiveDays", "maxSessions" -> "sessions"
                        else -> null
                    }
                openSettingsTarget(dialogKey = dialogKey, sectionKey = sectionKey)
            }
            id.startsWith("settings:section:") ->
                openSettingsTarget(
                    sectionKey = id.removePrefix("settings:section:").substringBefore(':'),
                )
        }
    }

    val shellState =
        V1ShellState(
            home =
                V1HomeState(
                    agentLabel = agentLabel,
                    slashAgent = homeRuntime?.agent,
                    slashCommands = homeChatState.slashCommands,
                    slashSkills = homeChatState.slashSkills,
                    modelLabel = modelLabel,
                    projectLabel = projectLabel,
                    agentAvailable = agentAvailable,
                    runtimeNotice = runtimeNotice,
                    workspaceAccessRequired = needsPhoneStorageAccess,
                    projectOptions = projectOptions,
                    selectedProjectPath = selectedProjectPath,
                    agentOptions = agentOptions,
                    modelOptions = modelOptions,
                    modelPicker = homeModelPicker,
                    modelPickerCommitToken = homeOverviewCommitToken,
                ),
            recentChats = recentChats,
            bots = botSummaries,
            botGroups = botGroupSummaries,
            moreCards = moreCards,
            sidebarSortMode = V1SidebarSortMode.fromKey(preferences.drawerSortMode.key),
            sidebarManualOrder = preferences.drawerManualOrder,
            messageSearch = messageSearchState,
            searchEntries = searchEntries,
        )

    val shellActions =
        V1ShellActions(
            onNewChat = { startFreshChat(null, null, enterChat = false) },
            onSendPrompt = { prompt -> startFreshChat(null, prompt) },
            onOpenRecentChat = { chat -> openRecentChat(chat) },
            onAddProject = { navController.navigate("$ROUTE_PROJECTS/add") },
            onSelectProject = { option ->
                // The Home overview can be shown while the previous chat is still loaded (exitHomeChat
                // keeps its sessionId), and selectWorkspace ignores updates until that session is
                // cleared. Start a fresh chat before switching so the choice is actually applied.
                if (homeChatViewModel.uiState.value.sessionId != null) {
                    homeChatViewModel.newSession()
                }
                homeChatViewModel.selectWorkspace(option.path.ifBlank { null })
            },
            onSetSessionPinned = { ids, pin -> app.preferences.setSessionsPinned(ids, pin) },
            onRenameSession = { id, runtimeId, title -> renameSession(id, runtimeId, title) },
            onDeleteSessions = { ids -> deleteSessions(ids) },
            onArchiveSessions = { ids -> archiveSessions(ids) },
            onSelectSidebarSortMode = { mode ->
                app.preferences.setDrawerSortMode(
                    if (mode == V1SidebarSortMode.MANUAL) DrawerSortMode.MANUAL else DrawerSortMode.RECENT,
                )
            },
            onChangeSidebarManualOrder = { order -> app.preferences.setDrawerManualOrder(order) },
            onNewChatInProject = { option -> startFreshChat(option.path, null, enterChat = false) },
            onSearchMessages = { query -> searchMessages(query) },
            onOpenSearchEntry = { entry -> openSearchEntry(entry) },
            onOpenMessageSearchHit = { hit ->
                val recent = recentChats.firstOrNull { it.id == hit.sessionId }
                if (recent != null) {
                    openRecentChat(recent)
                } else {
                    val known = app.catalogRepository.allSessions.value.firstOrNull { it.session.id == hit.sessionId }
                    if (known == null) {
                        notify(context.getString(R.string.v1_shell_removed))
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
            onRefreshProviders = {
                val previewId = homeOverviewPreviewRuntimeId
                if (previewId != null && previewId != homeRuntime?.id) {
                    scope.launch { app.catalogRepository.previewCatalog(previewId) }
                } else {
                    app.catalogRepository.refreshProvidersOnly()
                }
            },
            onRefreshAgents = {
                val previewId = homeOverviewPreviewRuntimeId
                if (previewId != null && previewId != homeRuntime?.id) {
                    scope.launch { app.catalogRepository.previewCatalog(previewId) }
                } else {
                    app.catalogRepository.refreshAgents()
                }
            },
            onPreviewModelRuntime = { runtimeId ->
                if (!homeOverviewApplyInFlight) {
                    homeOverviewPreviewRuntimeId = runtimeId
                    homeOverviewApplyError = null
                    scope.launch {
                        if (runtimeId == homeRuntime?.id) {
                            app.catalogRepository.refreshProvidersOnly()
                            if (settingsState.agents.isEmpty() && !runtimeCatalogState.agentsLoading) {
                                app.catalogRepository.refreshAgents()
                            }
                        } else {
                            app.catalogRepository.previewCatalog(runtimeId)
                        }
                    }
                }
            },
            onConfirmModelPicker = { draft ->
                if (!homeOverviewApplyInFlight) {
                    val targetRuntimeId = draft.runtimeId
                    if (targetRuntimeId.isNullOrBlank()) {
                        homeOverviewApplyError = context.getString(R.string.v1_shell_no_environment)
                    } else {
                        homeOverviewApplyError = null
                        homeOverviewApplyInFlight = true
                        homeOverviewPreviewRuntimeId = targetRuntimeId
                        val model =
                            findV1ModelForDraft(
                                draft = draft,
                                previewCatalogs = repositoryPreviewCatalogs,
                                currentProviders = settingsState.providers,
                                committedRuntimeId = homeRuntime?.id,
                            )
                        val config = v1ModelPickerDraftToChatConfig(draft, model)
                        val currentRuntimeId = homeRuntime?.id
                        pendingHomeOverviewRuntimeId = targetRuntimeId
                        pendingHomeOverviewConfig = config
                        if (targetRuntimeId != currentRuntimeId) {
                            homeOverviewReturnRuntimeId = currentRuntimeId
                            app.selectRuntime(targetRuntimeId)
                        }
                    }
                }
            },
            onCancelModelPicker = {
                if (!homeOverviewApplyInFlight) {
                    homeOverviewPreviewRuntimeId = null
                    homeOverviewApplyError = null
                }
            },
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
            onOpenBotGroup = { groupId -> openBotGroupChat(groupId) },
            onCreateBotGroup = { navController.navigate(botGroupEditorRoute(null)) { launchSingleTop = true } },
            onCreateBot = { navController.navigate(botEditorRoute(null)) { launchSingleTop = true } },
            onOpenVoiceInput = null,
            onRequestWorkspaceAccess = { requestStorageAccess() },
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
                    notify(context.getString(R.string.v1_shell_refresh))
                }
            },
            onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
            onSlashMcp = { navController.navigate(ROUTE_MCP) { launchSingleTop = true } },
            onSlashRefresh = homeChatViewModel::refreshSlashCatalog,
            onResumeChat = { homeDrawerRequest += 1 },
            onHomePromptActivity = homeChatViewModel::warmUp,
        )

    fun onProjectSessionsDeleted(ids: Set<String>) {
        if (ids.isEmpty()) return
        deletedSessionIds.update { it + ids }
        archivedSessionIds.update { it - ids }
        ids.forEach { id ->
            runCatching { app.messageSearch.forget(id) }
            runCatching { draftRepository.clear(id) }
            app.runtimeRegistry.targets.value.forEach { target ->
                runCatching { effortStore.clear(target.id, id) }
                runCatching { continuityStore.clear(target.id, id) }
            }
            runCatching { SessionChainTracker.forget(id) }
        }
        app.preferences.setSessionsPinned(ids, false)
        app.preferences.forgetRestoredSessions(ids)
        val manualOrder = app.preferences.state.value.drawerManualOrder
        val remainingManualOrder = manualOrder.filterNot { it in ids }
        if (remainingManualOrder.size != manualOrder.size) {
            app.preferences.setDrawerManualOrder(remainingManualOrder)
        }
        app.catalogRepository.forgetSessions(ids)
        if (homeChatState.sessionId in ids) {
            homeChatViewModel.newSession()
            homeChatActive = false
        }
        if (pendingSession?.sessionId?.takeIf { it in ids } != null) pendingSession = null
        if (botsChatState?.sessionId?.takeIf { it in ids } != null && activeBotBotId != null) exitBotChat()
    }

    fun onProjectBotsDeleted(ids: Set<String>) {
        if (ids.isEmpty()) return
        if (pendingBotAction?.botId?.takeIf { it in ids } != null) pendingBotAction = null
        if (activeBotBotId?.takeIf { it in ids } != null) exitBotChat()
        val groupId = activeBotGroupId
        if (groupId != null && botGroupService.group(groupId) == null) exitBotGroupChat()
    }

    // Finish cleaning up projects removed before deletion cascaded to chats and Bots: an older
    // build only hid the workspace entry, leaving its conversations and Bots visible in the shell.
    val reconciledRemovedProjects = remember(app) { mutableSetOf<String>() }
    LaunchedEffect(
        workspaceState.removedProjectPaths,
        workspaceState.workspaces,
        allSessions,
        bots,
        onboardingVisible,
    ) {
        if (onboardingVisible) return@LaunchedEffect
        val visiblePaths =
            workspaceState.workspaces
                .mapNotNull { ProjectDeletionRules.canonicalProjectPath(it.path) }
                .toSet()
        val hiddenPaths =
            workspaceState.removedProjectPaths
                .mapNotNull(ProjectDeletionRules::canonicalProjectPath)
                .distinct()
                .filter { path -> path !in visiblePaths && path !in reconciledRemovedProjects }
        hiddenPaths.forEach { path ->
            val target = WorkspaceRef(id = path, name = WorkspaceFolders.displayName(path), path = path)
            val hasSessions =
                allSessions.any { session ->
                    ProjectDeletionRules.sessionBelongsToProject(session, target, workspaceState.workspaces)
                }
            val hasBots =
                bots.any { bot ->
                    ProjectDeletionRules.botBelongsToProject(bot, target, workspaceState.workspaces)
                }
            if (hasSessions || hasBots) {
                reconciledRemovedProjects += path
                deleteProjectContent(
                    app = app,
                    botGroupService = botGroupService,
                    target = target,
                    knownProjects = workspaceState.workspaces,
                    onSessionsDeleted = { ids -> onProjectSessionsDeleted(ids) },
                    onBotsDeleted = { ids -> onProjectBotsDeleted(ids) },
                )
            }
        }
    }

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
    // The shell consumes navigation-bar/IME insets around the slot (so child insets resolve to
    // zero); the wrapper below reserves `bottomInset` for the floating navigation capsule. The same
    // contract hosts the Bot chat or the persistent multi-Bot group chat inside the Bots slot.
    val homeChatContent: @Composable (Dp) -> Unit = { bottomInset ->
        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottomInset)) {
            key(homeChatViewKey, homeRuntime?.id) {
                V1ChatRoute(
                    app = app,
                    chatViewModel = homeChatViewModel,
                    sessionController = homeSessionController,
                    selectedRuntime = homeRuntime,
                    workspaces = workspaceState.workspaces,
                    botId = null,
                    onBack = { exitHomeChat() },
                    onOpenDrawer = { homeDrawerRequest += 1 },
                    onSlashMcp = { navController.navigate(ROUTE_MCP) { launchSingleTop = true } },
                    onSlashNew = { startFreshChat(null, null, enterChat = false) },
                    onOpenEnvironment = { navController.navigate(ROUTE_ENVIRONMENT) { launchSingleTop = true } },
                    onOpenProjects = { navController.navigate(ROUTE_PROJECTS) { launchSingleTop = true } },
                    onOpenBotSettings = { id -> navController.navigate(botEditorRoute(id)) { launchSingleTop = true } },
                    onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
                    onOpenSubscriptions = { navController.navigate(ROUTE_SUBSCRIPTIONS) { launchSingleTop = true } },
                )
            }
        }
    }
    val botsChatContent: (@Composable (Dp) -> Unit)? =
        run {
            val botsVm = botsChatViewModel
            val botIdForChat = activeBotBotId
            val groupIdForChat = activeBotGroupId
            when {
                botsVm != null && botIdForChat != null -> {
                    val content: @Composable (Dp) -> Unit = { bottomInset ->
                        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottomInset)) {
                            key(botsChatViewKey, botsRuntime?.id) {
                                V1ChatRoute(
                                    app = app,
                                    chatViewModel = botsVm,
                                    sessionController = botsSessionController,
                                    selectedRuntime = botsRuntime,
                                    workspaces = workspaceState.workspaces,
                                    botId = botIdForChat,
                                    onBack = { exitBotChat() },
                                    onOpenDrawer = { homeDrawerRequest += 1 },
                                    onSlashMcp = { navController.navigate(ROUTE_MCP) { launchSingleTop = true } },
                                    onOpenEnvironment = { navController.navigate(ROUTE_ENVIRONMENT) { launchSingleTop = true } },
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
                groupIdForChat != null -> {
                    val content: @Composable (Dp) -> Unit = { bottomInset ->
                        Box(modifier = Modifier.fillMaxSize().padding(bottom = bottomInset)) {
                            key("bot-group:$groupIdForChat") {
                                V1BotGroupChatContent(
                                    app = app,
                                    service = botGroupService,
                                    groupId = groupIdForChat,
                                    onBack = { exitBotGroupChat() },
                                    onEditGroup = { id ->
                                        navController.navigate(botGroupEditorRoute(id)) { launchSingleTop = true }
                                    },
                                )
                            }
                        }
                    }
                    content
                }
                else -> null
            }
        }

    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        val lightBars = !com.movn.mcode.core.designsystem.theme.MCode.colors.isDark
        val window = (context as? android.app.Activity)?.window
        LaunchedEffect(window, lightBars) {
            if (window != null) {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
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
            val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
            NavHost(
                enterTransition = { MTransitions.pageEnter(forward) },
                exitTransition = { MTransitions.pageExit(forward) },
                popEnterTransition = { MTransitions.pageEnter(-forward) },
                popExitTransition = { MTransitions.pageExit(-forward) },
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
                        onSelectTab = { tab -> selectShellTab(tab) },
                        openDrawerRequest = homeDrawerRequest,
                        homeOverviewResetRequest = homeOverviewResetToken,
                        homeChatContent = if (homeChatActive) homeChatContent else null,
                        botsChatContent =
                            if (activeBotBotId != null || activeBotGroupId != null) {
                                botsChatContent
                            } else {
                                null
                            },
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

                composable(
                    route = ROUTE_BOT_GROUP_EDIT,
                    arguments =
                        listOf(
                            navArgument("groupId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                ) { backStackEntry ->
                    val groupId =
                        decodeArg(backStackEntry.arguments?.getString("groupId"))?.takeIf { it.isNotBlank() }
                    V1BotGroupEditorRoute(
                        app = app,
                        service = botGroupService,
                        groupId = groupId,
                        onBack = popBack,
                        onOpenCreatedChat = { createdId -> openBotGroupChat(createdId) },
                    )
                }

                composable("$ROUTE_PROJECTS/add") {
                    V1ProjectsRoute(
                        app = app,
                        workspaceViewModel = workspaceViewModel,
                        botGroupService = botGroupService,
                        onBack = popBack,
                        addImmediately = true,
                    )
                }
                composable(ROUTE_PROJECTS) {
                    V1ProjectsRoute(
                        app = app,
                        workspaceViewModel = workspaceViewModel,
                        botGroupService = botGroupService,
                        onBack = popBack,
                        onOpenChat = { workspacePath -> startFreshChat(workspacePath, null, enterChat = false) },
                        onOpenFiles = { path -> navController.navigate(filesRoute(path)) { launchSingleTop = true } },
                        onOpenTerminal = { path -> navController.navigate(terminalRoute(directory = path)) { launchSingleTop = true } },
                        onOpenGit = { path -> navController.navigate(gitRoute(path)) { launchSingleTop = true } },
                        onProjectSessionsDeleted = { ids -> onProjectSessionsDeleted(ids) },
                        onProjectBotsDeleted = { ids -> onProjectBotsDeleted(ids) },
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
                        environmentSummary = environmentSummary,
                        onOpenEnvironment = { navController.navigate(ROUTE_ENVIRONMENT) { launchSingleTop = true } },
                        app = app,
                        onBack = popBack,
                        onOpenSession = { runtimeId, sessionId, title, directory ->
                            openSessionByDeepLink(sessionId, runtimeId, title, directory)
                        },
                        archivedSessionIds = archivedSessionIdSet,
                        deletedSessionIds = deletedSessionIdSet + supersededSessionIds,
                        onArchiveRestored = { ids ->
                            archivedSessionIds.update { it - ids }
                            deletedSessionIds.update { it - ids }
                            app.preferences.markSessionsRestored(ids)
                        },
                        initialPageKey = settingsInitialPageKey,
                        initialDialogKey = settingsInitialDialogKey,
                        initialSectionKey = settingsInitialSectionKey,
                        onInitialTargetConsumed = {
                            settingsInitialPageKey = null
                            settingsInitialDialogKey = null
                            settingsInitialSectionKey = null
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
                    )
                }
                composable(ROUTE_MESSAGE_SEARCH) {
                    V1MessageSearchRoute(
                        app = app,
                        onBack = popBack,
                        onOpenSession = { runtimeId, sessionId, title, directory ->
                            openSessionByDeepLink(sessionId, runtimeId, title, directory)
                        },
                        hiddenSessionIds = deletedSessionIdSet + supersededSessionIds + botOwnedSessionIds,
                        archivedSessionIds = archivedSessionIdSet,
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

        if (showStorageAccessDialog) {
            val colors = MCode.colors
            AlertDialog(
                onDismissRequest = {
                    showStorageAccessDialog = false
                    pendingStorageAction = null
                },
                containerColor = colors.surfaceRaised,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                title = { Text(context.getString(R.string.v1_shell_storage_title), style = MCode.typography.title2) },
                text = {
                    Text(
                        context.getString(R.string.v1_shell_storage_desc),
                        style = MCode.typography.callout,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { requestStorageAccess() },
                    ) {
                        Text(context.getString(R.string.v1_shell_grant), color = colors.accent)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showStorageAccessDialog = false
                            pendingStorageAction = null
                        },
                    ) {
                        Text(context.getString(R.string.v1_shell_cancel), color = colors.textSecondary)
                    }
                },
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
        minutes < 1L -> context.getString(R.string.v1_shell_just_now)
        hours < 1L -> context.getString(R.string.v1_shell_minutes, minutes)
        days < 1L -> context.getString(R.string.v1_shell_hours, hours)
        else -> context.getString(R.string.v1_shell_days, days)
    }
}

@Composable
private fun V1InterruptedRunDialog(
    notice: InterruptedRunNotice,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MCode.colors
    val reason =
        when (notice.reason) {
            ProcessExitReason.LOW_MEMORY -> context.getString(R.string.v1_shell_memory)
            ProcessExitReason.KILLED_BY_SYSTEM -> context.getString(R.string.v1_shell_killed)
            ProcessExitReason.CRASH -> context.getString(R.string.v1_shell_crash)
            ProcessExitReason.NOT_RESPONDING -> context.getString(R.string.v1_shell_anr)
            ProcessExitReason.USER_STOPPED, ProcessExitReason.OTHER, null -> null
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(context.getString(R.string.v1_shell_interrupted), style = MCode.typography.title2) },
        text = {
            Text(
                buildString {
                    append(context.getString(R.string.v1_shell_interrupted_count, notice.sessionIds.size))
                    if (reason != null) append("\n").append(reason)
                    append(context.getString(R.string.v1_shell_review))
                },
                style = MCode.typography.callout,
            )
        },
        confirmButton = {
            com.movn.mcode.core.designsystem.component.MPrimaryButton(
                text = context.getString(R.string.v1_shell_ok),
                onClick = onDismiss,
            )
        },
    )
}
