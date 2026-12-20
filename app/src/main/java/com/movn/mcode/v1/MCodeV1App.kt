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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
private const val ROUTE_CHAT = "v1/chat?botId={botId}"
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

private fun chatRoute(botId: String? = null): String =
    if (botId.isNullOrBlank()) "v1/chat" else "v1/chat?botId=${encodeArg(botId)}"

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

    val chatRuntimeId = selectedRuntime?.id
    val chatViewModel: ChatViewModel =
        viewModel(
            key = "v1-chat-${selectedRuntime?.id ?: "none"}",
            factory =
                ViewModelFactory {
                    ChatViewModel(
                        backend = selectedRuntime,
                        continuityStore = continuityStore,
                        removedSessionIds = deletedSessionIds,
                        supersededSessionIds = com.yugahashimoto.andcode.data.settings.SessionChainTracker.supersededIds,
                        archivedSessionIds = archivedSessionIds,
                        turnArtifactsRepository = app.turnArtifactsRepository,
                        eventFlow = app.activityRepository.events.forRuntime(chatRuntimeId),
                        shouldAutoAccept = { app.preferences.state.value.autoAcceptPermissions },
                        pendingPermissions = { id -> app.activityRepository.state.value.permissionsFor(chatRuntimeId, id) },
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
                                selectedRuntimeId = app.runtimeRegistry.selected.value?.id,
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
                                app.activityRepository.markSessionRunning(sessionId, chatRuntimeId)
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
                },
        )
    val chatState by chatViewModel.uiState.collectAsState()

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

    LaunchedEffect(currentRoute, chatState.sessionId) {
        if (currentRoute == ROUTE_CHAT) {
            visibleChatSessionId.value = chatState.sessionId
        } else {
            visibleChatSessionId.value = null
        }
    }
    LaunchedEffect(currentRoute, chatState.sessionId, chatState.isRunning) {
        val sessionId = chatState.sessionId
        if (currentRoute == ROUTE_CHAT && sessionId != null && !chatState.isRunning) {
            app.activityRepository.markSessionRead(sessionId)
        }
    }

    // Keep the selected runtime's catalogue attached to the shared chat ViewModel.
    val rememberedChatSelection = chatRuntimeId?.let { effortStore.loadRuntime(it) }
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
        providerId: String?,
        modelId: String?,
        fromPreferences: Boolean,
    ) {
        val model =
            settingsState.providers
                .firstOrNull { it.id == providerId }
                ?.models?.get(modelId)
        chatViewModel.selectConfiguration(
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

    LaunchedEffect(
        chatViewModel,
        runtimeCatalogState.runtime?.id,
        preferences.providerId,
        preferences.modelId,
        preferences.agentId,
        settingsState.providers,
        settingsState.agents,
    ) {
        if (runtimeCatalogState.runtime?.id != chatRuntimeId) return@LaunchedEffect
        configureChatModel(
            rememberedChatSelection?.providerId ?: preferences.providerId,
            rememberedChatSelection?.modelId ?: preferences.modelId,
            fromPreferences = true,
        )
    }

    LaunchedEffect(
        runtimeCatalogState.runtime?.id,
        runtimeCatalogState.isRefreshing,
        runtimeCatalogState.providers,
        settingsState.providers,
        chatState.selectedProviderId,
        chatState.selectedModelId,
    ) {
        chatViewModel.revalidateModelSelection()
    }

    LaunchedEffect(chatViewModel, preferences.sendBehavior) {
        chatViewModel.setSendBehavior(preferences.sendBehavior)
    }

    LaunchedEffect(selectedRuntime?.id, workspaceState.workspaces, chatState.sessionId, chatState.selectedWorkspacePath) {
        if (chatState.sessionId != null) return@LaunchedEffect
        val currentPath = chatState.selectedWorkspacePath
        val available = workspaceState.workspaces
        if (currentPath == null && available.isNotEmpty()) {
            chatViewModel.selectWorkspace(available.first().path)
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
            RuntimeState.Disconnected -> "未连接"
            RuntimeState.Connecting -> "连接中"
            is RuntimeState.Connected -> "已连接"
            is RuntimeState.Unavailable -> state.reason.ifBlank { "不可用" }
            is RuntimeState.Failed -> state.message.ifBlank { "连接失败" }
        }

    fun targetLabel(target: RuntimeTarget): String =
        target.agent?.let { context.getString(it.displayNameRes) } ?: target.displayName

    val selectedRuntimeStateFlow =
        remember(selectedRuntime?.id) {
            selectedRuntime?.state ?: MutableStateFlow<RuntimeState>(RuntimeState.Disconnected)
        }
    val selectedRuntimeState by selectedRuntimeStateFlow.collectAsState()
    val runtimeNotice =
        when {
            selectedRuntime == null -> "未选择 Agent 运行时"
            else ->
                when (val state = selectedRuntimeState) {
                    RuntimeState.Disconnected -> "运行时尚未连接，请前往 Agent 页面检查状态"
                    RuntimeState.Connecting -> "运行时正在启动…"
                    is RuntimeState.Connected -> null
                    is RuntimeState.Unavailable -> state.reason
                    is RuntimeState.Failed -> state.message
                }
        }
    val agentAvailable = selectedRuntime != null && selectedRuntimeState is RuntimeState.Connected
    val agentLabel = selectedRuntime?.let(::targetLabel) ?: "未选择 Agent"
    val effectiveProviderId = chatState.selectedProviderId ?: fallbackProviderId
    val effectiveModelId = chatState.selectedModelId ?: fallbackModelId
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
    val selectedProjectPath = chatState.selectedWorkspacePath
    val projectLabel =
        workspaceState.workspaces.firstOrNull { it.path == selectedProjectPath }?.name
            ?: selectedProjectPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    val projectOptions = workspaceState.workspaces.map { V1ProjectOption(path = it.path, label = it.name) }

    val agentOptions =
        runtimeTargets
            .filter { stateOf(it) !is RuntimeState.Unavailable || it.id == selectedRuntime?.id }
            .map { target ->
                V1AgentOption(
                    runtimeId = target.id,
                    label = targetLabel(target),
                    subtitle = runtimeStateLabel(stateOf(target)),
                    selected = target.id == selectedRuntime?.id,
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

    fun applyBotModelSelection(bot: Bot) {
        val selection = bot.modelSelection
        if (selection == null) {
            configureChatModel(
                preferredProviderId?.takeIf { id -> settingsState.providers.any { it.id == id } }
                    ?: settingsState.providers.firstOrNull()?.id,
                preferredModelId?.takeIf { id ->
                    settingsState.providers.firstOrNull { it.id == preferredProviderId }?.models?.containsKey(id) == true
                } ?: settingsState.providers.firstOrNull { it.id == preferredProviderId }?.models?.keys?.firstOrNull(),
                fromPreferences = true,
            )
            return
        }
        val providerId = selection.providerId
        val modelId = selection.modelId
        if (providerId != null && modelId != null) {
            val model = settingsState.providers.firstOrNull { it.id == providerId }?.models?.get(modelId)
            chatViewModel.selectConfiguration(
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
                chatViewModel.selectVariant(selection.reasoningEffortId, providerId, modelId)
            }
            selection.fastMode?.let { chatViewModel.setFastMode(it) }
        } else {
            val defaultProvider =
                preferredProviderId?.takeIf { id -> settingsState.providers.any { it.id == id } }
                    ?: settingsState.providers.firstOrNull()?.id
            val defaultModel =
                preferredModelId?.takeIf { id ->
                    settingsState.providers.firstOrNull { it.id == defaultProvider }?.models?.containsKey(id) == true
                } ?: settingsState.providers.firstOrNull { it.id == defaultProvider }?.models?.keys?.firstOrNull()
            chatViewModel.selectConfiguration(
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
                chatViewModel.onSessionRenamed(sessionId, title)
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

    fun startFreshChat(workspacePath: String?, prompt: String?) {
        chatViewModel.setBotContextProvider(null)
        pendingSession = null
        pendingBotAction = null
        if (selectedRuntime == null) {
            notify("请先在 Agent 页面选择或安装运行时")
            navController.navigate(ROUTE_AGENTS) { launchSingleTop = true }
            return
        }
        if (!agentAvailable) {
            notify("当前运行时尚未连接，请先在 Agent 页面检查状态")
            return
        }
        val targetPath =
            workspacePath?.takeIf { it.isNotBlank() }
                ?: chatState.selectedWorkspacePath?.takeIf { it.isNotBlank() }
                ?: workspaceState.defaultWorkspacePath.takeIf { it.isNotBlank() }
        chatViewModel.newSession()
        targetPath?.let(chatViewModel::selectWorkspace)
        if (!prompt.isNullOrBlank()) chatViewModel.sendMessage(prompt)
        navController.navigate(chatRoute(null)) { launchSingleTop = true }
    }

    val homeAttachmentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                if (selectedRuntime == null || !agentAvailable) {
                    notify("请先配置可用的 Agent 运行时")
                } else {
                    startFreshChat(null, null)
                    scope.launch {
                        val outcome =
                            runCatching {
                                importV1Attachments(
                                    context = context,
                                    uris = uris,
                                    isLocalRuntime = selectedRuntime?.kind == BackendKind.LOCAL,
                                    agent = selectedRuntime?.agent,
                                    sessionDirectory = chatState.sessionDirectory,
                                    selectedWorkspacePath = chatState.selectedWorkspacePath,
                                )
                            }.getOrNull()
                        if (outcome == null) {
                            notify("无法读取所选附件")
                        } else {
                            outcome.ready.forEach { prepared ->
                                val preview = prepared.preview
                                if (preview != null) {
                                    chatViewModel.addImageAttachment(prepared.attachment, preview)
                                } else {
                                    chatViewModel.addAttachment(prepared.attachment)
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
        chatViewModel.setBotContextProvider(null)
        pendingBotAction = null
        val session = recentSessions.firstOrNull { it.id == chat.id && (chat.runtimeId == null || it.runtimeId == chat.runtimeId) }
        val runtimeId = chat.runtimeId ?: session?.runtimeId ?: selectedRuntime?.id
        if (runtimeId == null) {
            notify("该会话没有可用的运行时，请先在 Agent 页面配置")
            return
        }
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
        navController.navigate(chatRoute(null)) { launchSingleTop = true }
    }

    fun openSessionByDeepLink(sessionId: String, runtimeId: String?, title: String?, directory: String?) {
        chatViewModel.setBotContextProvider(null)
        pendingBotAction = null
        val resolvedRuntime = runtimeId ?: selectedRuntime?.id
        if (resolvedRuntime == null) {
            notify("该会话没有可用的运行时")
            return
        }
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
        navController.navigate(chatRoute(null)) { launchSingleTop = true }
    }

    fun launchBot(bot: Bot, sessionId: String? = null, title: String? = null, workspacePath: String? = null) {
        chatViewModel.setBotContextProvider(null)
        pendingSession = null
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
        pendingBotAction =
            PendingBotAction(
                botId = bot.id,
                runtimeId = resolvedTarget.id,
                sessionId = sessionId,
                title = title,
                workspacePath = workspacePath,
                token = ++pendingToken,
            )
        navController.navigate(chatRoute(bot.id)) { launchSingleTop = true }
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
        pendingBotAction =
            PendingBotAction(
                botId = botId,
                runtimeId = target.id,
                sessionId = conversationId,
                title = title,
                workspacePath = workspacePath,
                token = ++pendingToken,
            )
        navController.navigate(chatRoute(botId)) { launchSingleTop = true }
    }

    // Open an existing session once the ViewModel that owns its runtime is the active one.
    LaunchedEffect(pendingSession, selectedRuntime?.id, chatViewModel) {
        val pending = pendingSession ?: return@LaunchedEffect
        if (pending.runtimeId != null && selectedRuntime?.id != pending.runtimeId) return@LaunchedEffect
        if (selectedRuntime == null) return@LaunchedEffect
        chatViewModel.openSession(pending.sessionId, pending.title.orEmpty(), directory = pending.directory)
        pendingSession = null
    }

    // Prepare a Bot conversation (resume latest history or start fresh) before showing the chat.
    LaunchedEffect(pendingBotAction, selectedRuntime?.id, chatViewModel) {
        val action = pendingBotAction ?: return@LaunchedEffect
        if (selectedRuntime?.id != action.runtimeId) return@LaunchedEffect
        val bot = app.bots.blob(action.botId)
        if (bot == null) {
            pendingBotAction = null
            notify("Bot 不存在或已删除")
            return@LaunchedEffect
        }
        pendingBotAction = null
        chatViewModel.setBotContextProvider {
            val currentBot = app.bots.blob(action.botId) ?: return@setBotContextProvider null
            BotPromptBuilder.buildContext(currentBot, app.bots.memory(action.botId))
        }
        if (!action.sessionId.isNullOrBlank()) {
            chatViewModel.openSession(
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
                chatViewModel.openSession(
                    lastConversation.conversationId.value,
                    lastConversation.title.ifBlank { bot.lastConversationTitle ?: bot.name },
                    directory = lastConversation.workspacePath.ifBlank { bot.workingDirectory },
                )
            } else {
                chatViewModel.newSession()
                chatViewModel.selectWorkspace(bot.workingDirectory)
                applyBotModelSelection(bot)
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
            V1MoreDestination.PROJECTS to "${workspaceState.workspaces.size} 个可用项目",
            V1MoreDestination.FILES to "工作区文件与交付记录",
            V1MoreDestination.SUBSCRIPTIONS to "额度与 Token 用量",
            V1MoreDestination.AGENTS to "$availableTargetCount 个可用运行时",
            V1MoreDestination.TERMINAL to "本地 Linux 终端",
            V1MoreDestination.GIT to "Git 状态与 Worktree",
            V1MoreDestination.SCHEDULES to "${schedules.size} 个已安排",
            V1MoreDestination.MCP to "MCP 服务器与工具",
            V1MoreDestination.ENVIRONMENT to environmentSummary,
            V1MoreDestination.SETTINGS to "外观、对话与偏好",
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
            selectedRuntime = selectedRuntime,
            runtimeTargets = runtimeTargets,
            runtimeTargetStates = targetStates,
            catalog = runtimeCatalogState,
            providers = settingsState.providers,
            agents = settingsState.agents,
            selectedProviderId = chatState.selectedProviderId,
            selectedModelId = chatState.selectedModelId,
            selectedAgentId = chatState.selectedAgentId,
            preferredProviderId = preferences.providerId,
            preferredModelId = preferences.modelId,
            preferredAgentId = preferences.agentId,
            selectedVariant = chatState.selectedVariant,
            fastModeAvailable = chatState.fastModeAvailable,
            fastModeEnabled = chatState.fastModeEnabled,
            fastModeDescription = chatState.fastModeDescription,
            supportsPermissions = selectedRuntime?.capabilities?.permissions != false,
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
            onSelectProject = { option -> chatViewModel.selectWorkspace(option.path.ifBlank { null }) },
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
                    chatViewModel.selectConfiguration(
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
                chatViewModel.selectVariant(variant, providerId, modelId)
            },
            onToggleFastMode = { enabled -> chatViewModel.setFastMode(enabled) },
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
                if (option.runtimeId != selectedRuntime?.id) {
                    pendingSession = null
                    pendingBotAction = null
                    chatViewModel.setBotContextProvider(null)
                    app.selectRuntime(option.runtimeId)
                }
            },
            onSelectModel = { option ->
                val picker = modelPickerOptions.firstOrNull { it.providerId == option.providerId && it.modelId == option.modelId }
                if (picker != null) {
                    configureChatModel(picker.providerId, picker.modelId, fromPreferences = false)
                    app.preferences.selectModel(picker.providerId, picker.modelId)
                } else {
                    notify("该模型已不在当前运行时的模型目录中，请刷新后重试")
                }
            },
            onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
        )

    var homeDrawerRequest by remember { mutableIntStateOf(0) }
    val goHome: () -> Unit = {
        if (!navController.popBackStack(ROUTE_HOME, inclusive = false)) {
            navController.navigate(ROUTE_HOME) { launchSingleTop = true }
        }
    }
    val goHomeWithDrawer: () -> Unit = {
        homeDrawerRequest += 1
        goHome()
    }
    val popBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navController.navigate(ROUTE_HOME) { launchSingleTop = true }
        }
    }

    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        if (onboardingVisible) {
            V1OnboardingRoute(
                app = app,
                onFinished = { onboardingVisible = false },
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
                        openDrawerRequest = homeDrawerRequest,
                    )
                }

                composable(
                    route = ROUTE_CHAT,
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
                    LaunchedEffect(chatViewModel, botId, selectedRuntime?.id) {
                        if (botId == null) {
                            chatViewModel.setBotContextProvider(null)
                        } else {
                            chatViewModel.setBotContextProvider {
                                val currentBot = app.bots.blob(botId) ?: return@setBotContextProvider null
                                val memory = app.bots.memory(botId)
                                BotPromptBuilder.buildContext(currentBot, memory)
                            }
                        }
                    }
                    DisposableEffect(chatViewModel, botId) {
                        onDispose { chatViewModel.setBotContextProvider(null) }
                    }
                    V1ChatRoute(
                        app = app,
                        chatViewModel = chatViewModel,
                        selectedRuntime = selectedRuntime,
                        workspaces = workspaceState.workspaces,
                        botId = botId,
                        onBack = popBack,
                        onOpenDrawer = goHomeWithDrawer,
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } },
                        onOpenProjects = { navController.navigate(ROUTE_PROJECTS) { launchSingleTop = true } },
                        onOpenBotSettings = { id -> navController.navigate(botEditorRoute(id)) { launchSingleTop = true } },
                        onOpenAgents = { navController.navigate(ROUTE_AGENTS) { launchSingleTop = true } },
                        onOpenSubscriptions = { navController.navigate(ROUTE_SUBSCRIPTIONS) { launchSingleTop = true } },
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
