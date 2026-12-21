package com.movn.mcode.v1.chat

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MBotAvatar
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MProgressiveComposer
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.Bot
import com.movn.mcode.feature.shell.V1ModelPickerActions
import com.movn.mcode.feature.shell.V1ModelPickerSheet
import com.movn.mcode.feature.shell.v1ModelPickerChipMeta
import com.movn.mcode.feature.shell.v1PickerSelectedModelLabel
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.ProvideSafeUriHandler
import com.yugahashimoto.andcode.core.api.PromptAttachment
import com.yugahashimoto.andcode.core.api.selectablePrimaryAgents
import com.yugahashimoto.andcode.core.diagnostics.StallReason
import com.yugahashimoto.andcode.feature.chat.ChatErrorKind
import com.yugahashimoto.andcode.feature.chat.ChatPart
import com.yugahashimoto.andcode.feature.chat.ChatUiState
import com.yugahashimoto.andcode.feature.chat.ChatViewModel
import com.yugahashimoto.andcode.feature.chat.TimelineEntry
import com.yugahashimoto.andcode.feature.chat.V1ChatModelConfig
import com.yugahashimoto.andcode.feature.chat.classifyChatError
import com.yugahashimoto.andcode.feature.chat.groupConversationTimeline
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.movn.mcode.v1.components.AgentBrandIcon
import com.movn.mcode.v1.more.files.DeliverableEntry
import com.movn.mcode.v1.more.files.DeliverablePayload
import com.movn.mcode.v1.more.files.V1ArtifactPreviewScreen
import com.yugahashimoto.andcode.runtime.BackendKind
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class V1ChatSheet { NONE, MODEL, WORKSPACE }

@Composable
fun V1ChatRoute(
    app: AndCodeApplication,
    chatViewModel: ChatViewModel,
    sessionController: V1ChatSessionController,
    selectedRuntime: RuntimeTarget?,
    workspaces: List<WorkspaceRef>,
    botId: String? = null,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onSlashMcp: () -> Unit,
    onSlashNew: (() -> Unit)? = null,
    onOpenEnvironment: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenBotSettings: (String) -> Unit = {},
    onOpenAgents: (() -> Unit)? = null,
    onOpenSubscriptions: (() -> Unit)? = null,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    // Start the active agent process as soon as the chat screen is visible, before the first send.
    LaunchedEffect(chatViewModel) { chatViewModel.warmUp() }

    val chatState by chatViewModel.uiState.collectAsState()
    val preferences by app.preferences.state.collectAsState()
    val catalog by app.catalogRepository.state.collectAsState()
    val runtimeTargets by app.runtimeRegistry.targets.collectAsState()
    val bots by app.bots.bots.collectAsState()

    val bot = remember(botId, bots) { botId?.let { id -> app.bots.blob(id) } }

    val runtimeStateFlow =
        remember(selectedRuntime?.id) {
            selectedRuntime?.state ?: MutableStateFlow<RuntimeState>(RuntimeState.Disconnected)
        }
    val runtimeState by runtimeStateFlow.collectAsState()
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
    val repositoryPreviewCatalogs by app.catalogRepository.previewCatalogs.collectAsState()
    val sessionState by sessionController.state.collectAsState()
    val previewCatalogMap =
        remember(repositoryPreviewCatalogs, sessionState.previews) {
            sessionState.previews + repositoryPreviewCatalogs
        }

    var input by rememberSaveable { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf(V1ChatSheet.NONE) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var modelApplyInFlight by remember { mutableStateOf(false) }
    var modelApplyError by remember { mutableStateOf<String?>(null) }
    var modelPreviewRuntimeId by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    var deliverablePreview by remember { mutableStateOf<DeliverableEntry?>(null) }
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val imeVisible by remember(ime, density) {
        derivedStateOf { ime.getBottom(density) > 0 }
    }

    // Persist Bot conversation links whenever a real session exists for this Bot chat.
    LaunchedEffect(
        botId,
        chatState.sessionId,
        selectedRuntime?.id,
        chatState.sessionDirectory,
        chatState.selectedWorkspacePath,
        chatState.sessionTitle,
        bot?.name,
    ) {
        val targetBotId = botId ?: return@LaunchedEffect
        val sessionId = chatState.sessionId ?: return@LaunchedEffect
        val runtimeId = selectedRuntime?.id.orEmpty()
        val workspacePath = chatState.sessionDirectory ?: chatState.selectedWorkspacePath.orEmpty()
        val title = chatState.sessionTitle.takeIf { it.isNotBlank() } ?: bot?.name ?: "Bot 会话"
        withContext(Dispatchers.IO) {
            runCatching {
                app.bots.linkConversation(
                    botId = targetBotId,
                    conversationId = sessionId,
                    runtimeId = runtimeId,
                    workspacePath = workspacePath,
                    title = title,
                )
            }
        }
    }

    // Draft persistence follows the same rules as the legacy composer: restore only into an empty
    // field when switching chats, never overwrite what has already been typed.
    val draftSessionId = chatState.sessionId
    var lastDraftSessionId by remember { mutableStateOf(draftSessionId) }
    LaunchedEffect(draftSessionId) {
        val switched =
            lastDraftSessionId != null &&
                draftSessionId != null &&
                lastDraftSessionId != draftSessionId
        lastDraftSessionId = draftSessionId
        if (draftSessionId != null && (switched || input.isEmpty())) {
            val draft = chatViewModel.loadDraft(draftSessionId)?.text.orEmpty()
            if (switched || draft.isNotEmpty()) {
                input = draft
            }
        }
    }
    LaunchedEffect(draftSessionId, input) {
        if (draftSessionId != null) {
            delay(450)
            chatViewModel.saveDraft(draftSessionId, input)
        }
    }
    LaunchedEffect(chatState.editDraft) {
        chatState.editDraft?.let { draft ->
            input = draft
            chatViewModel.consumeEditDraft()
        }
    }
    LaunchedEffect(chatState.restoredDraft) {
        val restored = chatState.restoredDraft ?: return@LaunchedEffect
        if (restored.isNotBlank()) input = restored
        chatViewModel.consumeRestoredDraft()
    }
    LaunchedEffect(preferences.sendBehavior) {
        chatViewModel.setSendBehavior(preferences.sendBehavior)
    }

    val providers =
        remember(catalog.providers) {
            catalog.providers.all.filter { it.id in catalog.providers.connected }
        }
    val agents = remember(catalog.agents) { catalog.agents.selectablePrimaryAgents() }
    val selection =
        remember(
            providers,
            agents,
            chatState.selectedProviderId,
            chatState.selectedModelId,
            chatState.selectedAgentId,
            preferences.providerId,
            preferences.modelId,
            preferences.agentId,
        ) {
            resolveV1Selection(
                providers = providers,
                agents = agents,
                selectedProviderId = chatState.selectedProviderId,
                selectedModelId = chatState.selectedModelId,
                selectedAgentId = chatState.selectedAgentId,
                preferredProviderId = preferences.providerId,
                preferredModelId = preferences.modelId,
                preferredAgentId = preferences.agentId,
            )
        }

    val runtimeLabel =
        selectedRuntime?.let(::v1RuntimeLabel) ?: stringResource(R.string.v1_runtime_no_selection)
    // Bots run with full access by default; ordinary Home chats keep the user's permission preference.
    val supportsPermissions = botId == null && selectedRuntime?.capabilities?.permissions != false

    val currentRuntime = runtimeState
    val connectionBlockReason: String? =
        when {
            selectedRuntime == null -> "未选择运行环境"
            currentRuntime is RuntimeState.Unavailable -> "运行环境不可用：${currentRuntime.reason}"
            currentRuntime is RuntimeState.Failed -> "运行环境启动失败：${currentRuntime.message}"
            chatState.isConnected -> null
            currentRuntime is RuntimeState.Connecting -> "正在连接运行环境…"
            currentRuntime is RuntimeState.Disconnected -> "运行环境未连接"
            else -> "正在连接会话服务…"
        }
    val connectionTone =
        if (currentRuntime is RuntimeState.Connecting ||
            (currentRuntime is RuntimeState.Connected && !chatState.isConnected)
        ) {
            MBannerTone.INFO
        } else {
            MBannerTone.WARNING
        }

    val pickerState =
        remember(
            selectedRuntime?.id,
            runtimeTargets,
            targetStates,
            catalog.runtime?.id,
            catalog.providers,
            catalog.agents,
            catalog.isRefreshing,
            catalog.agentsLoading,
            catalog.error,
            catalog.agentsError,
            providers,
            agents,
            selection,
            chatState.selectedVariant,
            chatState.fastModeAvailable,
            chatState.fastModeEnabled,
            chatState.fastModeDescription,
            preferences.autoAcceptPermissions,
            preferences.hiddenModelKeys,
            supportsPermissions,
            context,
        ) {
            buildV1ModelPickerState(
                context = context,
                selectedRuntime = selectedRuntime,
                runtimeTargets = runtimeTargets,
                runtimeTargetStates = targetStates,
                catalog = catalog,
                selection = selection,
                providers = providers,
                agents = agents,
                selectedVariant = chatState.selectedVariant,
                fastModeAvailable = chatState.fastModeAvailable,
                fastModeEnabled = chatState.fastModeEnabled,
                fastModeDescription = chatState.fastModeDescription,
                supportsPermissions = supportsPermissions,
                autoAcceptPermissions = preferences.autoAcceptPermissions,
                hiddenModelKeys = preferences.hiddenModelKeys,
            )
        }
    val modelChipLabel =
        v1PickerSelectedModelLabel(pickerState)
            ?: selection.model?.let(::v1ModelDisplayName)
            ?: selection.modelId
            ?: stringResource(R.string.v1_model_picker_choose_model)
    val modelChipMeta =
        v1ModelPickerChipMeta(
            selectedVariant = pickerState.selectedVariant,
            fastModeAvailable = pickerState.fastModeAvailable,
            fastModeEnabled = pickerState.fastModeEnabled,
        )
    val currentPath = chatState.sessionDirectory ?: chatState.selectedWorkspacePath

    val composerEnabled = connectionBlockReason == null && !chatState.isReadOnly
    val canSend =
        composerEnabled && (input.isNotBlank() || chatState.attachments.isNotEmpty())
    val composerPlaceholder =
        when {
            chatState.isReadOnly -> "只读会话，无法发送消息"
            selectedRuntime == null -> "请先选择运行环境"
            currentRuntime is RuntimeState.Unavailable -> "运行环境不可用，暂时无法发送"
            currentRuntime is RuntimeState.Failed -> "运行环境启动失败，暂时无法发送"
            currentRuntime is RuntimeState.Disconnected -> "运行环境未连接，暂时无法发送"
            !chatState.isConnected -> "正在连接会话服务…"
            else -> "输入消息…"
        }

    val timelineEntriesForCount =
        remember(chatState.messages, chatState.turnArtifacts) {
            groupConversationTimeline(chatState.messages, chatState.turnArtifacts)
        }
    val visibleTimelineCount =
        remember(timelineEntriesForCount, chatState.dismissedTodoBarId) {
            timelineEntriesForCount.count { entry ->
                !(entry is TimelineEntry.Todo && entry.id == chatState.dismissedTodoBarId)
            }
        }
    val hasProcessingRow = chatState.isRunning || chatState.retry != null
    val totalListItems =
        visibleTimelineCount +
            (if (hasProcessingRow) 1 else 0) +
            1
    val loadingHistory =
        chatState.isLoadingHistory &&
            chatState.messages.isEmpty() &&
            chatState.permissions.isEmpty() &&
            chatState.pendingQuestions.isEmpty()
    val showEmptyState =
        !loadingHistory &&
            chatState.messages.isEmpty() &&
            chatState.permissions.isEmpty() &&
            chatState.pendingQuestions.isEmpty() &&
            !chatState.isRunning &&
            chatState.retry == null
    val hasBanners =
        chatState.parentSession != null ||
            chatState.historyLoadFailed ||
            (connectionBlockReason != null && chatState.error == null) ||
            chatState.error != null ||
            chatState.stall != null

    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.totalItemsCount == 0) {
                true
            } else {
                val last = info.visibleItemsInfo.lastOrNull()
                last != null &&
                    last.index >= info.totalItemsCount - 1 &&
                    (last.offset + last.size) <= info.viewportEndOffset + 96
            }
        }
    }

    val lastMessage = chatState.messages.lastOrNull()
    val streamingTick =
        lastMessage?.parts?.sumOf { part ->
            when (part) {
                is ChatPart.Text -> part.text.length
                is ChatPart.Reasoning -> part.text.length
                is ChatPart.Tool -> (part.output?.length ?: 0) + (part.input?.length ?: 0)
                else -> 0
            }
        } ?: 0
    var lastTotalItems by rememberSaveable { mutableIntStateOf(0) }
    var scrollSession by rememberSaveable { mutableStateOf(chatState.sessionId) }
    LaunchedEffect(
        totalListItems,
        streamingTick,
        chatState.isRunning,
        chatState.retry != null,
        showEmptyState,
        loadingHistory,
    ) {
        if (showEmptyState || loadingHistory || totalListItems <= 0) {
            lastTotalItems = totalListItems
            scrollSession = chatState.sessionId
            return@LaunchedEffect
        }
        val sessionChanged = scrollSession != chatState.sessionId
        scrollSession = chatState.sessionId
        val grew = totalListItems > lastTotalItems
        lastTotalItems = totalListItems
        if (sessionChanged || grew || atBottom) {
            listState.animateScrollToItem((totalListItems - 1).coerceAtLeast(0))
        }
    }

    // Keep the latest messages visible while the IME opens/closes or the focused composer grows.
    // The chat viewport shrinks from the bottom, so without re-anchoring the list stays at its old
    // offset and the composer appears in the middle of the conversation, covering the newest reply.
    LaunchedEffect(listState, showEmptyState, loadingHistory) {
        if (showEmptyState || loadingHistory) return@LaunchedEffect
        snapshotFlow {
            Triple(
                imeVisible,
                listState.layoutInfo.viewportSize.height,
                listState.layoutInfo.totalItemsCount,
            )
        }
            .distinctUntilChanged()
            .collect { (imeOpen, _, itemCount) ->
                if (imeOpen && itemCount > 0) {
                    listState.scrollToItem((itemCount - 1).coerceAtLeast(0))
                }
            }
    }

    val previewRuntimeCatalogs =
        remember(
            selectedRuntime?.id,
            runtimeTargets,
            targetStates,
            previewCatalogMap,
            preferences.autoAcceptPermissions,
            preferences.codexFastMode,
            preferences.hiddenModelKeys,
            supportsPermissions,
            context,
        ) {
            buildV1PreviewRuntimeCatalogs(
                context = context,
                runtimeTargets = runtimeTargets,
                runtimeTargetStates = targetStates,
                previewCatalogs = previewCatalogMap,
                committedRuntimeId = selectedRuntime?.id,
                autoAcceptPermissions = preferences.autoAcceptPermissions,
                fastModeEnabledFor = { preferences.codexFastMode == true },
                hiddenModelKeys = preferences.hiddenModelKeys,
                permissionsEnabled = supportsPermissions,
            )
        }
    val transactionalPickerState =
        pickerState.copy(
            runtimeCatalogs = previewRuntimeCatalogs,
            applying = modelApplyInFlight,
            applyError = modelApplyError,
        )

    val openModelSheet: () -> Unit = {
        focusManager.clearFocus()
        modelApplyError = null
        modelPreviewRuntimeId = null
        sessionController.syncCommitted(
            selectedRuntime?.id,
            V1ChatModelConfig.fromState(
                chatState,
                if (botId != null) null else preferences.autoAcceptPermissions,
            ),
        )
        sessionController.beginPicker()
        app.catalogRepository.refreshProvidersOnly()
        if (catalog.agents.isEmpty() && !catalog.agentsLoading) {
            app.catalogRepository.refreshAgents()
        }
        sheet = V1ChatSheet.MODEL
    }
    val openWorkspaceSheet: () -> Unit = {
        focusManager.clearFocus()
        sheet = V1ChatSheet.WORKSPACE
    }
    val retryConnection: () -> Unit = {
        app.catalogRepository.refresh()
        chatViewModel.retryReconnect()
    }

    val applyModelSelection: (String, String) -> Unit = { providerId, modelId ->
        val provider = providers.firstOrNull { it.id == providerId }
        val model = provider?.models?.get(modelId)
        if (provider != null && model != null) {
            app.preferences.selectModel(providerId, modelId)
            chatViewModel.selectConfiguration(
                providerId = providerId,
                modelId = modelId,
                agentId = selection.agentId?.takeIf { id -> agents.any { it.name == id } },
                contextLimit = model.limit?.context ?: 0L,
                fastServiceTier = model.codexFastServiceTier,
                fastByDefault = model.codexFastByDefault,
                fastDescription = model.codexFastDescription,
                fromPreferences = false,
            )
        }
    }
    val applyAgentSelection: (String) -> Unit = { agentId ->
        if (agents.any { it.name == agentId }) {
            val model = selection.model
            app.preferences.selectAgent(agentId)
            chatViewModel.selectConfiguration(
                providerId = selection.providerId?.takeIf { model != null },
                modelId = selection.modelId?.takeIf { model != null },
                agentId = agentId,
                contextLimit = model?.limit?.context ?: 0L,
                fastServiceTier = model?.codexFastServiceTier,
                fastByDefault = model?.codexFastByDefault == true,
                fastDescription = model?.codexFastDescription,
                fromPreferences = false,
            )
        }
    }
    val applyVariantSelection: (String?) -> Unit = { variant ->
        val providerId = selection.providerId
        val modelId = selection.modelId
        if (providerId != null && modelId != null) {
            chatViewModel.selectVariant(variant, providerId, modelId)
        }
    }
    val pickerActions =
        V1ModelPickerActions(
            onSelectRuntime = { runtimeId ->
                if (runtimeId != selectedRuntime?.id) {
                    app.selectRuntime(runtimeId)
                }
            },
            onSelectModel = applyModelSelection,
            onSelectPreset = applyAgentSelection,
            onSelectVariant = { _, _, variant -> applyVariantSelection(variant) },
            onToggleFastMode = { enabled -> chatViewModel.setFastMode(enabled) },
            onToggleAutoAccept = { enabled -> app.preferences.setAutoAcceptPermissions(enabled) },
            onRefreshProviders = {
                val previewId = modelPreviewRuntimeId
                if (previewId != null && previewId != selectedRuntime?.id) {
                    coroutineScope.launch { sessionController.refreshPreview(previewId) }
                } else {
                    app.catalogRepository.refreshProvidersOnly()
                }
            },
            onRefreshAgents = {
                val previewId = modelPreviewRuntimeId
                if (previewId != null && previewId != selectedRuntime?.id) {
                    coroutineScope.launch { sessionController.refreshPreview(previewId) }
                } else {
                    app.catalogRepository.refreshAgents()
                }
            },
            onManageAgents =
                onOpenAgents?.let { open ->
                    {
                        sheet = V1ChatSheet.NONE
                        open()
                    }
                },
            onManageProviders =
                onOpenSubscriptions?.let { open ->
                    {
                        sheet = V1ChatSheet.NONE
                        open()
                    }
                },
            onPreviewRuntime = { runtimeId ->
                if (!modelApplyInFlight) {
                    modelPreviewRuntimeId = runtimeId
                    modelApplyError = null
                    coroutineScope.launch {
                        if (runtimeId == selectedRuntime?.id) {
                            app.catalogRepository.refreshProvidersOnly()
                            if (agents.isEmpty() && !catalog.agentsLoading) {
                                app.catalogRepository.refreshAgents()
                            }
                        } else {
                            sessionController.refreshPreview(runtimeId)
                        }
                    }
                }
            },
            onConfirm = { draft ->
                if (!modelApplyInFlight) {
                    modelApplyError = null
                    modelPreviewRuntimeId = draft.runtimeId
                    val model =
                        findV1ModelForDraft(
                            draft = draft,
                            previewCatalogs = previewCatalogMap,
                            currentProviders = providers,
                            committedRuntimeId = selectedRuntime?.id,
                        )
                    val config = v1ModelPickerDraftToChatConfig(draft, model)
                    modelApplyInFlight = true
                    sessionController.beginPicker(draft.runtimeId, config)
                    coroutineScope.launch {
                        try {
                            val result =
                                sessionController.confirm(
                                    chatViewModel = chatViewModel,
                                    switchRuntime = { targetRuntimeId ->
                                        app.selectRuntime(targetRuntimeId)
                                        true
                                    },
                                    draftText = input,
                                )
                            when (result) {
                                is V1ChatConfirmationResult.Applied -> {
                                    applyV1ModelConfigToPreferences(
                                        app,
                                        if (botId != null) result.config.copy(autoAcceptPermissions = null) else result.config,
                                    )
                                    modelApplyInFlight = false
                                    modelApplyError = null
                                    sheet = V1ChatSheet.NONE
                                }
                                is V1ChatConfirmationResult.Switched -> {
                                    applyV1ModelConfigToPreferences(
                                        app,
                                        (result.pendingContinuation.config ?: config).let {
                                            if (botId != null) it.copy(autoAcceptPermissions = null) else it
                                        },
                                    )
                                    modelApplyInFlight = false
                                    modelApplyError = null
                                    sheet = V1ChatSheet.NONE
                                }
                                is V1ChatConfirmationResult.Failed -> {
                                    modelApplyInFlight = false
                                    modelApplyError = result.message
                                }
                            }
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (error: Exception) {
                            modelApplyInFlight = false
                            modelApplyError =
                                error.message?.takeIf { it.isNotBlank() } ?: "切换模型失败"
                        }
                    }
                }
            },
        )

    val attachmentPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                coroutineScope.launch {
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
                        Toast.makeText(context, "无法读取所选附件", Toast.LENGTH_SHORT).show()
                    } else {
                        outcome.ready.forEach { prepared ->
                            val preview = prepared.preview
                            if (preview != null) {
                                chatViewModel.addImageAttachment(prepared.attachment, preview)
                            } else {
                                chatViewModel.addAttachment(prepared.attachment)
                            }
                        }
                        if (outcome.failedCount > 0) {
                            Toast.makeText(context, "部分附件读取失败", Toast.LENGTH_SHORT).show()
                        }
                        if (outcome.droppedFilenames.isNotEmpty()) {
                            Toast.makeText(
                                context,
                                "远程运行环境无法读取：${outcome.droppedFilenames.joinToString("、")}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }
            }
        }

    var showStorageAccessDialog by remember { mutableStateOf(false) }
    val openStorageAccessSettings: () -> Unit = {
        runCatching { context.startActivity(app.deviceStorageAccess.settingsIntent()) }
            .onFailure {
                runCatching { context.startActivity(app.deviceStorageAccess.settingsFallbackIntent()) }
            }
    }
    var stoppedTurn by remember(chatState.sessionId) { mutableStateOf<Long?>(null) }
    val slashAgent = selectedRuntime?.agent
    val entries = com.movn.mcode.feature.shell.slashItems(slashAgent, chatState.slashCommands, chatState.slashSkills, true, true)
        .filterNot { (it.name == "new" && onSlashNew == null) || (it.name == "permissions" && !supportsPermissions) }
    var showStatus by remember(chatState.sessionId) { mutableStateOf(false) }
    if (showStatus) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showStatus = false },
            title = { Text(runtimeLabel) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("模型  " + chatState.selectedModelId.orEmpty().ifBlank { "默认" })
                    Text("工作区  " + currentPath.orEmpty().ifBlank { "默认" })
                    Text("上下文  " + chatState.contextTokensUsed.takeIf { it > 0 }?.let { "$it tokens" }.orEmpty().ifBlank { "暂无用量" })
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showStatus = false }) { Text("关闭") }
            },
        )
    }
    fun shortcut(name: String): Boolean {
        when (name) {
            "model", "models", "effort", "permissions" -> openModelSheet()
            "mcp" -> onSlashMcp()
            "new" -> onSlashNew?.invoke() ?: return false
            "context", "status" -> showStatus = true
            "diff" -> {
                val record = chatState.turnArtifacts.lastOrNull { it.changedFiles.isNotEmpty() }
                if (record != null) chatViewModel.openTurnArtifactsDiff(record, null)
                else Toast.makeText(context, "当前会话暂无文件改动", Toast.LENGTH_SHORT).show()
            }
            "sessions", "resume" -> onOpenDrawer()
            "workspace" -> openWorkspaceSheet()
            "attach" -> attachmentPicker.launch("*/*")
            "skills" -> {
                input = "/skills "
                return true
            }
            else -> return false
        }
        input = ""
        return true
    }
    val sendCurrentInput: () -> Unit = {
        if (canSend) {
            val requiresStorageAccess =
                selectedRuntime?.type == RuntimeType.LOCAL &&
                    currentPath != null &&
                    WorkspaceFolders.isPhoneStoragePath(currentPath) &&
                    !app.deviceStorageAccess.isGranted()
            if (requiresStorageAccess) {
                // Sending from an existing/reopened phone-storage chat must not spawn the sandbox
                // without /sdcard mounted: OpenCode's shell and its MCP delivery bridge would fail
                // while the prompt still appears sent.
                showStorageAccessDialog = true
            } else {
                val text = input.trim()
                val sessionIdBefore = chatState.sessionId
                if (!text.startsWith("/") || !shortcut(text.drop(1))) {
                    val name = text.substringBefore(' ').removePrefix("/")
                    if (text.startsWith("/") && entries.any { it.name == name } && name in setOf("compact", "review", "init")) {
                        chatViewModel.sendSlashCommand(name, text.substringAfter(' ', ""))
                    } else {
                        chatViewModel.sendMessage(text)
                    }
                    input = ""
                }
                sessionIdBefore?.let(chatViewModel::clearDraft)
            }
        }
    }
    BackHandler(
        enabled = sheet == V1ChatSheet.NONE && chatState.patchDiff == null,
    ) {
        if (chatState.parentSession != null) {
            chatViewModel.openParentSession()
        } else {
            onBack()
        }
    }

    ProvideSafeUriHandler {
        Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                V1ChatTopBar(
                    title = if (bot != null) bot.name else chatState.sessionTitle.ifBlank { "新对话" },
                    bot = bot,
                    botMode = botId != null,
                    showBotSettings = botId != null,
                    moreMenuOpen = moreMenuOpen,
                    onMoreMenuOpenChange = { moreMenuOpen = it },
                    onBack = onBack,
                    onOpenDrawer = onOpenDrawer,
                    onOpenWorkspace = openWorkspaceSheet,
                    onOpenBotSettings = { botId?.let(onOpenBotSettings) },
                    onOpenProjects = onOpenProjects,
                )

                if (hasBanners) {
                    val connectionAction: Pair<String, () -> Unit>? =
                        when {
                            selectedRuntime == null -> "选择运行环境" to openModelSheet
                            currentRuntime is RuntimeState.Unavailable -> "环境管理" to onOpenEnvironment
                            currentRuntime is RuntimeState.Failed ||
                                currentRuntime is RuntimeState.Disconnected -> "重试" to retryConnection
                            else -> null
                        }
                    V1ChatBanners(
                        state = chatState,
                        connectionBlockReason = connectionBlockReason,
                        connectionTone = connectionTone,
                        connectionAction = connectionAction,
                        onOpenModelSheet = openModelSheet,
                        onOpenEnvironment = onOpenEnvironment,
                        onManageAccounts = onOpenSubscriptions ?: openModelSheet,
                        onRetryHistory = chatViewModel::retryHistoryLoad,
                        onRetryReconnect = chatViewModel::retryReconnect,
                        onRecheckStall = chatViewModel::checkForStall,
                        onOpenParent = chatViewModel::openParentSession,
                    )
                    Spacer(Modifier.height(4.dp))
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        loadingHistory -> V1ChatLoadingView()
                        showEmptyState ->
                            V1ChatEmptyState(
                                bot = bot,
                                connectionBlockReason = connectionBlockReason,
                                onOpenModelSheet = openModelSheet,
                            )
                        else ->
                            V1ChatTimeline(
                                stoppedTurn = stoppedTurn,
                                state = chatState,
                                listState = listState,
                                autoExpandReasoning = preferences.autoExpandReasoning,
                                onOpenPatchDiff = chatViewModel::openPatchDiff,
                                onOpenTurnArtifactsDiff = chatViewModel::openTurnArtifactsDiff,
                                onOpenDeliveredFile = { record, file ->
                                    deliverablePreview =
                                        DeliverableEntry(
                                            id = "chat:${record.turnKey}:${file.snapshotId}",
                                            timestamp = record.completedAt,
                                            runtimeId = record.runtimeId,
                                            sessionId = record.sessionId,
                                            sessionTitle = chatState.sessionTitle.takeIf { it.isNotBlank() },
                                            sessionDirectory = chatState.sessionDirectory,
                                            fileName = file.name.ifBlank { file.displayPath.substringAfterLast('/') },
                                            displayPath = file.displayPath.ifBlank { file.path },
                                            payload = DeliverablePayload.Delivered(file),
                                        )
                                },
                                onOpenSubagent = chatViewModel::openSubagent,
                                onDismissTodo = chatViewModel::dismissTodoBar,
                            )
                    }
                    V1BackToBottomButton(
                        visible = !loadingHistory && !showEmptyState && !atBottom,
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem((totalListItems - 1).coerceAtLeast(0))
                            }
                        },
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 12.dp),
                    )
                }

                com.movn.mcode.feature.shell.SlashMenu(
                    input, slashAgent, entries, chatViewModel::refreshSlashCatalog,
                    modifier = Modifier.padding(horizontal = 10.dp),
                ) { if (!shortcut(it.name)) input = "/${it.name} " }
                val pendingCount = chatState.pendingQuestions.size + chatState.permissions.size
                if (pendingCount > 0) {
                    val requestIds = chatState.permissions.map { it.id } + chatState.pendingQuestions.map { it.request.id }
                    var showPending by remember(chatState.sessionId, requestIds) { mutableStateOf(true) }
                    Surface(
                        modifier = Modifier.padding(start = 10.dp, bottom = 6.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MCode.colors.surfaceRaised,
                        border = BorderStroke(1.dp, MCode.colors.cardBorder),
                    ) {
                        Text(
                            stringResource(R.string.v1_pending_count, pendingCount) + "  ›",
                            modifier = Modifier.clickable { showPending = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    if (showPending) {
                        androidx.compose.ui.window.Dialog(onDismissRequest = { showPending = false }) {
                            Surface(shape = RoundedCornerShape(24.dp), color = MCode.colors.surfaceRaised) {
                                androidx.compose.foundation.lazy.LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    item { Text(stringResource(R.string.v1_pending_count, pendingCount), modifier = Modifier.padding(6.dp)) }
                                    chatState.permissions.forEach { permission ->
                                        item(key = "permission-${permission.id}") {
                                            V1PermissionCard(permission, onRespond = chatViewModel::respondToPermission)
                                        }
                                    }
                                    chatState.pendingQuestions.forEach { question ->
                                        item(key = "question-${question.request.id}") {
                                            V1QuestionCard(
                                                question = question,
                                                onAnswerSelected = chatViewModel::selectQuestionAnswer,
                                                onSubmit = chatViewModel::submitQuestion,
                                                onDismiss = chatViewModel::dismissQuestion,
                                                onCancel = chatViewModel::cancelQuestion,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                V1ChatComposerArea(
                    state = chatState,
                    input = input,
                    onInputChange = { input = it },
                    onSend = sendCurrentInput,
                    onStop = {
                        stoppedTurn = chatState.messages.lastOrNull { it.isUser }?.timestamp
                        chatViewModel.abort()
                    },
                    onAttach = { attachmentPicker.launch("*/*") },
                    onRemoveAttachment = chatViewModel::removeAttachment,
                    onCancelQueued = chatViewModel::cancelQueuedMessage,
                    onResolveSteer = chatViewModel::resolveUnconfirmedSteer,
                    canSend = canSend,
                    enabled = composerEnabled,
                    placeholder = composerPlaceholder,
                    modelChipLabel = modelChipLabel,
                    modelChipMeta = modelChipMeta,
                    modelChipContentDescription = stringResource(R.string.v1_model_chip_desc),
                    onOpenModelChip = openModelSheet,
                )
            }

            when (sheet) {
                V1ChatSheet.MODEL ->
                    V1ModelPickerSheet(
                        state = transactionalPickerState,
                        actions = pickerActions,
                        onDismiss = {
                            if (!modelApplyInFlight) {
                                sheet = V1ChatSheet.NONE
                                modelApplyError = null
                                modelPreviewRuntimeId = null
                                sessionController.cancelPicker()
                            }
                        },
                    )
                V1ChatSheet.WORKSPACE ->
                    V1WorkspaceSheet(
                        workspaces = workspaces,
                        currentDirectory = currentPath,
                        sessionActive = chatState.sessionId != null,
                        isRefreshing = catalog.isRefreshing,
                        onSelect = { path ->
                            if (chatState.sessionId == null) {
                                chatViewModel.selectWorkspace(path)
                                sheet = V1ChatSheet.NONE
                            }
                        },
                        onRefresh = { app.catalogRepository.refresh() },
                        onOpenProjects = {
                            sheet = V1ChatSheet.NONE
                            onOpenProjects()
                        },
                        onDismiss = { sheet = V1ChatSheet.NONE },
                    )
                V1ChatSheet.NONE -> Unit
            }

            chatState.patchDiff?.let { diff ->
                V1PatchDiffDialog(
                    diff = diff,
                    onDismiss = chatViewModel::dismissPatchDiff,
                )
            }

            deliverablePreview?.let { entry ->
                Box(Modifier.fillMaxSize().zIndex(10f)) {
                    V1ArtifactPreviewScreen(
                        app = app,
                        entry = entry,
                        workspaces = workspaces,
                        onBack = { deliverablePreview = null },
                    )
                }
            }
        }
    }
    if (showStorageAccessDialog) {
        AlertDialog(
            onDismissRequest = { showStorageAccessDialog = false },
            containerColor = colors.surfaceRaised,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.v1_shell_storage_title), style = MCode.typography.title2) },
            text = { Text(stringResource(R.string.v1_chat_storage_desc), style = MCode.typography.callout) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStorageAccessDialog = false
                        openStorageAccessSettings()
                    },
                ) { Text(stringResource(R.string.v1_shell_grant), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showStorageAccessDialog = false }) {
                    Text(stringResource(R.string.v1_shell_cancel), color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun V1BackToBottomButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(tween(MCode.motion.fastMillis)) +
                slideInVertically(tween(MCode.motion.standardMillis)) { height -> height / 2 },
        exit =
            fadeOut(tween(MCode.motion.fastMillis)) +
                slideOutVertically(tween(MCode.motion.fastMillis)) { height -> height / 2 },
        modifier = modifier,
    ) {
        MFloatingIconButton(
            icon = Icons.Rounded.ArrowDownward,
            contentDescription = "回到底部",
            onClick = onClick,
        )
    }
}

@Composable
private fun V1ChatTopBar(
    title: String,
    bot: Bot?,
    botMode: Boolean,
    showBotSettings: Boolean,
    moreMenuOpen: Boolean,
    onMoreMenuOpenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onOpenBotSettings: () -> Unit,
    onOpenProjects: () -> Unit,
) {
    val colors = MCode.colors
    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (botMode) {
                MFloatingIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                )
            } else {
                MFloatingIconButton(
                    icon = Icons.Rounded.Menu,
                    contentDescription = "打开会话栏",
                    onClick = onOpenDrawer,
                )
            }
            Spacer(Modifier.width(6.dp))
            if (bot != null) {
                MBotAvatar(
                    icon = v1BotAvatarIcon(bot.avatar.iconId),
                    contentDescription = "Bot 头像",
                    size = 30.dp,
                    containerColor = v1BotAvatarColor(bot.avatar.colorId),
                    contentColor = v1BotAvatarTint(bot.avatar.colorId),
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (bot.role.isNotBlank()) {
                        Text(
                            text = bot.role,
                            style = MCode.typography.caption,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Text(
                    text = title,
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.width(4.dp))
            if (!showBotSettings) {
                MFloatingIconButton(
                    icon = Icons.Rounded.Folder,
                    contentDescription = stringResource(R.string.v1_chat_workspace_action),
                    onClick = onOpenWorkspace,
                )
            }
            if (showBotSettings) {
                Spacer(Modifier.width(2.dp))
                MFloatingIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Bot 设置",
                    onClick = onOpenBotSettings,
                )
            }
            if (!showBotSettings) {
                Box {
                    MFloatingIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "更多操作",
                        onClick = { onMoreMenuOpenChange(true) },
                    )
                    DropdownMenu(
                        expanded = moreMenuOpen,
                        onDismissRequest = { onMoreMenuOpenChange(false) },
                        containerColor = colors.surfaceRaised,
                    ) {
                        if (botMode) {
                            V1MenuItem("打开会话栏", Icons.Rounded.Menu) {
                                onMoreMenuOpenChange(false)
                                onOpenDrawer()
                            }
                        } else {
                            V1MenuItem("返回上一页", Icons.AutoMirrored.Rounded.ArrowBack) {
                                onMoreMenuOpenChange(false)
                                onBack()
                            }
                        }
                        V1MenuItem("项目与工作区", Icons.Rounded.Folder) {
                            onMoreMenuOpenChange(false)
                            onOpenProjects()
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun V1MenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    DropdownMenuItem(
        text = { Text(text, style = MCode.typography.callout, color = colors.textPrimary) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun V1ChatBanners(
    state: ChatUiState,
    connectionBlockReason: String?,
    connectionTone: MBannerTone,
    connectionAction: Pair<String, () -> Unit>?,
    onOpenModelSheet: () -> Unit,
    onOpenEnvironment: () -> Unit,
    onManageAccounts: () -> Unit,
    onRetryHistory: () -> Unit,
    onRetryReconnect: () -> Unit,
    onRecheckStall: () -> Unit,
    onOpenParent: () -> Unit,
) {
    val errorKind = classifyChatError(state.error)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.parentSession?.let { parent ->
            MInlineBanner(
                title = "子会话",
                text = "正在查看子会话：${parent.title.ifBlank { parent.id }}",
                tone = MBannerTone.INFO,
                actionLabel = "返回主会话",
                onAction = onOpenParent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.historyLoadFailed) {
            MInlineBanner(
                title = "历史加载失败",
                text = "无法读取该会话的历史消息，请检查连接后重试。",
                tone = MBannerTone.ERROR,
                actionLabel = "重试",
                onAction = onRetryHistory,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (connectionBlockReason != null && state.error == null) {
            MInlineBanner(
                title = "无法发送消息",
                text = connectionBlockReason,
                tone = connectionTone,
                actionLabel = connectionAction?.first,
                onAction = connectionAction?.second,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        state.error?.let { error ->
            when (errorKind) {
                ChatErrorKind.TRANSIENT_CONNECTION -> {
                    val stalled = state.reconnectStalled
                    MInlineBanner(
                        title = if (stalled) "连接已中断" else "连接中断，正在自动重连",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = if (stalled) "重新连接" else null,
                        onAction = if (stalled) onRetryReconnect else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ChatErrorKind.AUTH_ERROR ->
                    MInlineBanner(
                        title = "认证失败",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = "管理账号",
                        onAction = onManageAccounts,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ChatErrorKind.RATE_LIMITED ->
                    MInlineBanner(
                        title = "请求受限",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = "切换模型",
                        onAction = onOpenModelSheet,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ChatErrorKind.MODEL_REGION_LOCKED ->
                    MInlineBanner(
                        title = "当前地区无法使用该模型",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = "切换模型",
                        onAction = onOpenModelSheet,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ChatErrorKind.RUNTIME_NOT_READY ->
                    MInlineBanner(
                        title = "运行环境未就绪",
                        text = error,
                        tone = MBannerTone.WARNING,
                        actionLabel = "环境管理",
                        onAction = onOpenEnvironment,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ChatErrorKind.SERVER_ERROR,
                ChatErrorKind.NOT_FOUND,
                ChatErrorKind.ZEN_FREE_TIER,
                ChatErrorKind.GENERIC,
                null,
                ->
                    MInlineBanner(
                        title = "出错了",
                        text = error,
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
            }
        }
        state.stall?.let { stall ->
            MInlineBanner(
                title = v1StallTitle(stall.reason),
                text =
                    stall.detail?.takeIf { it.isNotBlank() }
                        ?: "已静默 ${stall.silentForMillis / 1000} 秒，可重新检查运行状态。",
                tone = if (stall.isStopped) MBannerTone.ERROR else MBannerTone.WARNING,
                actionLabel = "重新检查",
                onAction = onRecheckStall,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun v1StallTitle(reason: StallReason): String =
    when (reason) {
        StallReason.RUNTIME_UNREACHABLE -> "无法连接运行环境"
        StallReason.PROVIDER_ERROR -> "模型服务返回错误"
        StallReason.COMPLETION_MISSED -> "未收到完成通知"
        StallReason.AWAITING_PERMISSION -> "等待权限确认"
        StallReason.AWAITING_QUESTION -> "等待回答问题"
        StallReason.STREAM_DISCONNECTED -> "事件流已断开"
        StallReason.PROVIDER_RETRYING -> "模型服务正在重试"
        StallReason.TOOL_RUNNING -> "工具仍在执行"
        StallReason.NO_OUTPUT -> "运行暂无新输出"
    }

@Composable
private fun V1ChatLoadingView() {
    val colors = MCode.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            color = colors.accent,
            strokeWidth = 3.dp,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "正在加载会话历史…",
            style = MCode.typography.callout,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun V1ChatEmptyState(
    bot: Bot?,
    connectionBlockReason: String?,
    onOpenModelSheet: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(24.dp))
        if (bot != null) {
            MBotAvatar(
                icon = v1BotAvatarIcon(bot.avatar.iconId),
                contentDescription = "Bot 头像",
                size = 60.dp,
                containerColor = v1BotAvatarColor(bot.avatar.colorId),
                contentColor = v1BotAvatarTint(bot.avatar.colorId),
            )
        } else {
            Box(
                modifier = Modifier.size(60.dp).clip(CircleShape).background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SmartToy,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (bot != null) "和 ${bot.name} 开始对话" else "开始新的对话",
            style = MCode.typography.title2,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text =
                if (bot != null) {
                    bot.role.takeIf { it.isNotBlank() }
                        ?.let { "$it。描述任务，${bot.name} 会按设定协助你完成。" }
                        ?: "描述任务，${bot.name} 会按设定协助你完成。"
                } else {
                    "在下方输入消息，智能体会在当前工作区中协助你完成任务。"
                },
            style = MCode.typography.callout,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (connectionBlockReason != null) {
            Spacer(Modifier.height(12.dp))
            MInlineBanner(
                title = "无法发送消息",
                text = connectionBlockReason,
                tone = MBannerTone.WARNING,
                actionLabel = "选择模型",
                onAction = onOpenModelSheet,
                modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun V1ChatComposerArea(
    state: ChatUiState,
    input: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onCancelQueued: (String) -> Unit,
    onResolveSteer: (String, Boolean) -> Unit,
    canSend: Boolean,
    enabled: Boolean,
    placeholder: String,
    modelChipLabel: String,
    modelChipMeta: String?,
    modelChipContentDescription: String,
    onOpenModelChip: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(top = 2.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (state.isOfflineQueued && state.offlineQueue.isNotEmpty()) {
            MInlineBanner(
                text = "当前离线，${state.offlineQueue.size} 条消息将在连接恢复后发送",
                tone = MBannerTone.INFO,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        state.unconfirmedSteer?.let { steer ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.md),
                color = colors.surfaceRaised,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "消息已发送但尚未确认",
                        style = MCode.typography.caption,
                        color = colors.warning,
                    )
                    Text(
                        text =
                            steer.text.ifBlank {
                                steer.attachments.firstOrNull()?.filename.orEmpty()
                            },
                        style = MCode.typography.footnote,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "取消",
                            style = MCode.typography.subhead,
                            color = colors.textSecondary,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onResolveSteer(steer.id, false) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        val canEdit = input.isEmpty() && state.attachments.isEmpty()
                        Text(
                            text = "改为编辑",
                            style = MCode.typography.subhead,
                            color = if (canEdit) colors.accent else colors.textTertiary,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = canEdit, role = Role.Button) {
                                        onResolveSteer(steer.id, true)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        if (state.queuedMessages.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.md),
                color = colors.surfaceRaised,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "排队中（${state.queuedMessages.size}）",
                        style = MCode.typography.caption,
                        color = colors.accent,
                    )
                    state.queuedMessages.take(3).forEach { queued ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = queued.text.ifBlank { "附件" },
                                style = MCode.typography.footnote,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onCancelQueued(queued.id) }
                                        .semantics { contentDescription = "取消排队消息" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    if (state.queuedMessages.size > 3) {
                        Text(
                            text = "还有 ${state.queuedMessages.size - 3} 条",
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                    }
                }
            }
        }
        if (state.attachments.isNotEmpty()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.attachments.forEachIndexed { index, attachment ->
                    V1AttachmentChip(
                        attachment = attachment,
                        preview = v1AttachmentPreview(state, index),
                        onRemove = { onRemoveAttachment(index) },
                    )
                }
            }
        }
        if (state.isReadOnly) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.lg),
                color = colors.surfaceRaised,
                border = BorderStroke(1.dp, colors.cardBorder),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "当前为只读会话，无法继续发送消息",
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
            }
        } else {
            MProgressiveComposer(
                value = input,
                onValueChange = onInputChange,
                placeholder = placeholder,
                onSend = onSend,
                modifier = Modifier.fillMaxWidth(),
                onAttach = onAttach,
                onStop = onStop,
                isRunning = state.isRunning,
                canSend = canSend,
                enabled = enabled,
                hasAttachments = state.attachments.isNotEmpty(),
                sendContentDescription = stringResource(R.string.send_description),
                attachmentContentDescription = stringResource(R.string.v1_chat_composer_attach),
                stopContentDescription = stringResource(R.string.stop_run),
                modelChipLabel = modelChipLabel,
                modelChipMeta = modelChipMeta,
                onModelChipClick = onOpenModelChip,
                modelChipContentDescription = modelChipContentDescription,
            )
        }
    }
}

private fun v1AttachmentPreview(
    state: ChatUiState,
    attachmentIndex: Int,
): Bitmap? {
    val attachment = state.attachments.getOrNull(attachmentIndex) ?: return null
    if (!attachment.mime.startsWith("image/")) return null
    val previewIndex = state.attachments.take(attachmentIndex).count { it.mime.startsWith("image/") }
    return state.imagePreviews.getOrNull(previewIndex)
}

@Composable
private fun V1AttachmentChip(
    attachment: PromptAttachment,
    preview: Bitmap?,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    Surface(
        shape = RoundedCornerShape(MCode.radii.md),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = attachment.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(MCode.radii.sm)),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(MCode.radii.sm))
                            .background(colors.surfaceStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = attachment.filename,
                style = MCode.typography.footnote,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp),
            )
            Spacer(Modifier.width(2.dp))
            Box(
                modifier =
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onRemove)
                        .semantics { contentDescription = "移除 ${attachment.filename}" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun v1BotAvatarIcon(key: String): ImageVector =
    when (key.lowercase()) {
        "shield", "review" -> Icons.Rounded.Shield
        "book", "research" -> Icons.Rounded.Book
        "layers", "ops" -> Icons.Rounded.Layers
        "terminal" -> Icons.Rounded.Terminal
        "search" -> Icons.Rounded.Search
        "edit" -> Icons.Rounded.Edit
        else -> Icons.Rounded.Code
    }

@Composable
private fun v1BotAvatarColor(key: String): Color {
    val colors = MCode.colors
    val alpha = if (colors.isDark) 0.20f else 0.14f
    return when (key.lowercase()) {
        "green" -> colors.success.copy(alpha = alpha)
        "amber" -> colors.warning.copy(alpha = alpha)
        "purple" -> colors.categorySubscription.copy(alpha = alpha)
        "teal" -> colors.categoryMcp.copy(alpha = alpha)
        "orange" -> colors.categoryGit.copy(alpha = alpha)
        else -> colors.accent.copy(alpha = alpha)
    }
}

@Composable
private fun v1BotAvatarTint(key: String): Color {
    val colors = MCode.colors
    return when (key.lowercase()) {
        "green" -> colors.success
        "amber" -> colors.warning
        "purple" -> colors.categorySubscription
        "teal" -> colors.categoryMcp
        "orange" -> colors.categoryGit
        else -> colors.accent
    }
}
