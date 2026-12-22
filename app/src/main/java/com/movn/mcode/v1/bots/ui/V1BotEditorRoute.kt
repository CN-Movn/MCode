package com.movn.mcode.v1.bots.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.core.api.selectablePrimaryAgents
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotAvatarColorOption
import com.movn.mcode.core.model.BotAvatarColorOptions
import com.movn.mcode.core.model.BotAvatarColors
import com.movn.mcode.core.model.BotAvatarOutfits
import com.movn.mcode.core.model.PickableBotMascotIds
import com.movn.mcode.core.model.canonicalBotAvatarColor
import com.movn.mcode.core.model.canonicalBotMascotId
import com.movn.mcode.core.model.randomBotAvatar
import com.movn.mcode.core.model.wornBotOutfitId
import com.movn.mcode.v1.bots.BotRepository
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Create/edit screen for a persistent MCode Bot.
 *
 * @param botId null creates a new Bot; non-null edits the stored Bot with that id.
 */
@Composable
fun V1BotEditorRoute(
    app: AndCodeApplication,
    botId: String?,
    onBack: () -> Unit,
    onStartChat: (Bot) -> Unit,
    onOpenSession: (botId: String, conversationId: String, runtimeId: String, title: String, workspacePath: String) -> Unit = { _, _, _, _, _ -> },
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        BotEditorScreen(
            app = app,
            botId = botId,
            onBack = onBack,
            onStartChat = onStartChat,
            onOpenSession = onOpenSession,
        )
    }
}

private data class TargetCatalog(
    val providers: ProviderCatalog = ProviderCatalog(),
    val agents: List<OpenCodeAgent> = emptyList(),
    val workspaces: List<WorkspaceRef> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

private fun connectedModelProviders(catalog: ProviderCatalog): List<OpenCodeProvider> {
    val connected = catalog.connected.toSet()
    if (connected.isEmpty()) return emptyList()
    return catalog.all
        .filter { it.id in connected }
        .filter { provider -> provider.models.values.any { it.status != "deprecated" } }
}

private suspend fun <T> runSuspendCatching(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancellation: kotlinx.coroutines.CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Result.failure(error)
    }

@Composable
private fun BotEditorScreen(
    app: AndCodeApplication,
    botId: String?,
    onBack: () -> Unit,
    onStartChat: (Bot) -> Unit,
    onOpenSession: (botId: String, conversationId: String, runtimeId: String, title: String, workspacePath: String) -> Unit,
) {
    val colors = MCode.colors
    val bots by app.bots.bots.collectAsState()
    val allSchedules by app.scheduleRepository.schedules.collectAsState()
    val initialBot = remember(botId) { botId?.let { id -> app.bots.blob(id) } }
    val liveBot = botId?.let { id -> bots.firstOrNull { it.id == id } }
    val form =
        remember(botId) {
            BotEditorFormState.create(app, initialBot)
        }
    var validationAttempted by remember(botId) { mutableStateOf(false) }
    val errors = form.validate()
    val nameError = if (validationAttempted) errors.name else null
    val directoryError = if (validationAttempted) errors.workingDirectory else null
    var showModelPicker by remember(botId) { mutableStateOf(false) }
    var showWorkspacePicker by remember(botId) { mutableStateOf(false) }
    var showDeleteDialog by remember(botId) { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    val runtimeTargets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget = runtimeTargets.firstOrNull { it.id == form.selectedTargetId }
    val selectedTargetState = rememberRuntimeState(selectedTarget)
    val catalogState by app.catalogRepository.state.collectAsState()
    val catalogRuntimeId = catalogState.runtime?.id
    var targetCatalog by remember { mutableStateOf(TargetCatalog()) }

    LaunchedEffect(selectedTarget?.id, catalogRuntimeId, selectedTargetState) {
        val target = selectedTarget
        if (target == null || target.id == catalogRuntimeId) {
            targetCatalog = TargetCatalog()
            return@LaunchedEffect
        }
        if (selectedTargetState is RuntimeState.Unavailable) {
            targetCatalog = TargetCatalog()
            return@LaunchedEffect
        }
        targetCatalog = TargetCatalog(loading = true)
        targetCatalog =
            try {
                val connected = runSuspendCatching { target.connect() }.getOrNull()?.isSuccess == true
                if (!connected) {
                    TargetCatalog(error = "无法连接运行时 ${target.displayName}")
                } else {
                    val providers =
                        runSuspendCatching { target.listProviders() }.getOrElse {
                            error("读取模型目录失败：${it.message ?: it.javaClass.simpleName}")
                        }
                    val agents = runSuspendCatching { target.listAgents() }.getOrDefault(emptyList())
                    val workspaces = runSuspendCatching { target.listWorkspaces() }.getOrDefault(emptyList())
                    TargetCatalog(providers = providers, agents = agents, workspaces = workspaces)
                }
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                TargetCatalog(error = error.message ?: "读取运行时目录失败")
            }
    }

    val usingSelectedCatalog = selectedTarget != null && catalogRuntimeId == selectedTarget.id
    val activeProviders = if (usingSelectedCatalog) catalogState.providers else targetCatalog.providers
    val activeAgents = if (usingSelectedCatalog) catalogState.agents else targetCatalog.agents
    val activeWorkspaces = if (usingSelectedCatalog) catalogState.workspaces else targetCatalog.workspaces
    val catalogLoading = if (usingSelectedCatalog) catalogState.isRefreshing else targetCatalog.loading
    val catalogError = if (usingSelectedCatalog) catalogState.error else targetCatalog.error
    val agentsLoading = if (usingSelectedCatalog) catalogState.agentsLoading else targetCatalog.loading
    val connectedProviders = remember(activeProviders) { connectedModelProviders(activeProviders) }
    val selectedProvider = connectedProviders.firstOrNull { it.id == form.providerId }
    val selectedModel = selectedProvider?.models?.get(form.modelId)

    val projectPaths = remember { runCatching { app.settings.projectPaths }.getOrDefault(emptyList()) }
    val defaultWorkspacePath =
        remember {
            WorkspaceFolders.sanitizedDefaultWorkspacePath(
                runCatching { app.settings.defaultWorkspacePath }.getOrNull(),
            )
        }
    val hiddenWorkspacePaths =
        remember { runCatching { app.settings.hiddenWorkspacePaths }.getOrDefault(emptyList()).toSet() }
    val fallbackCatalogWorkspaces =
        if (
            catalogState.runtime?.agent != null ||
            (selectedTarget != null && catalogRuntimeId == selectedTarget.id)
        ) {
            catalogState.workspaces
        } else {
            emptyList()
        }
    val workspaceOptions =
        remember(
            activeWorkspaces,
            fallbackCatalogWorkspaces,
            form.workingDirectory,
            projectPaths,
            defaultWorkspacePath,
            hiddenWorkspacePaths,
        ) {
            val runtimeWorkspaces = activeWorkspaces.ifEmpty { fallbackCatalogWorkspaces }
            val registered =
                (listOf(defaultWorkspacePath) + projectPaths).map { WorkspaceFolders.defaultWorkspaceRef(it) }
            val phoneStorageOnly = selectedTarget?.type != RuntimeType.REMOTE
            val visible =
                WorkspaceFolders.visibleWorkspaces(
                    runtimeWorkspaces = runtimeWorkspaces,
                    registered = registered,
                    hidden = hiddenWorkspacePaths,
                    phoneStorageOnly = phoneStorageOnly,
                )
            val current =
                form.workingDirectory.trim().takeIf { it.isNotEmpty() }?.let { WorkspaceFolders.defaultWorkspaceRef(it) }
            val combined =
                (listOfNotNull(current) + visible).distinctBy { WorkspaceFolders.canonicalGuestPath(it.path) }
            combined.ifEmpty { listOf(WorkspaceFolders.defaultWorkspaceRef(defaultWorkspacePath)) }
        }

    fun saveCurrent(): Bot? {
        validationAttempted = true
        val currentErrors = form.validate()
        if (currentErrors.hasErrors) {
            notify(currentErrors.firstMessage ?: "请检查表单")
            return null
        }
        val normalizedDirectory = normalizedWorkingDirectory(form.workingDirectory)
        if (!WorkspaceFolders.isValidWorkspacePath(normalizedDirectory)) {
            notify("工作目录无效")
            return null
        }
        val avatar = form.toAvatar()
        return try {
            if (botId == null) {
                val created =
                    app.bots.create(
                        name = form.name,
                        role = form.role,
                        tagline = form.tagline,
                        avatar = avatar,
                        agent = form.agent,
                        modelSelection = form.toModelSelection(),
                        systemPrompt = form.systemPrompt,
                        workingDirectory = normalizedDirectory,
                        memoryEnabled = form.memoryEnabled,
                    )
                form.applySaved(created)
                created
            } else {
                val base = liveBot?.let { current -> app.bots.blob(current.id) ?: current }
                if (base == null) {
                    notify("Bot 不存在或已被删除")
                    return null
                }
                val saved = app.bots.update(form.buildUpdatedBot(base, normalizedDirectory))
                if (saved == null) {
                    notify("Bot 不存在或已被删除")
                    null
                } else {
                    form.applySaved(saved)
                    saved
                }
            }
        } catch (error: Exception) {
            notify("保存失败：${error.message ?: error.javaClass.simpleName}")
            null
        }
    }

    val saveFromTopBar: () -> Unit = {
        if (saveCurrent() != null) {
            onBack()
        }
    }

    BackHandler(onBack = onBack)

    val botMissing = botId != null && (initialBot == null || liveBot == null)

    Box(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            BotEditorTopBar(
                title = if (botId == null) "创建 Bot" else "编辑 Bot",
                onBack = onBack,
                onSave = saveFromTopBar,
                saveEnabled = !botMissing,
            )
            if (botMissing) {
                MissingBotBody(onBack = onBack)
            } else {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = MCode.spacing.screenHorizontal)
                            .padding(top = 4.dp, bottom = MCode.spacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg),
                ) {
                    if (botId == null) {
                        MInlineBanner(
                            title = "创建新 Bot",
                            text = "保存 Bot 后，可以继续配置长期记忆、定时任务，并在这里查看关联会话记录。",
                            tone = MBannerTone.INFO,
                        )
                    }

                    if (liveBot != null) {
                        BotActionsSection(
                            bot = liveBot,
                            onStartChat = {
                                val saved = saveCurrent()
                                if (saved != null) onStartChat(saved)
                            },
                            onTogglePinned = {
                                val wasPinned = liveBot.pinned
                                val ok = app.bots.setPinned(liveBot.id, !wasPinned)
                                notify(
                                    when {
                                        !ok -> "操作失败：Bot 不存在"
                                        !wasPinned -> "已置顶"
                                        else -> "已取消置顶"
                                    },
                                )
                            },
                            onToggleArchived = {
                                val wasArchived = liveBot.archived
                                val ok = app.bots.setArchived(liveBot.id, !wasArchived)
                                notify(
                                    when {
                                        !ok -> "操作失败：Bot 不存在"
                                        !wasArchived -> "已归档"
                                        else -> "已取消归档"
                                    },
                                )
                            },
                            onDelete = { showDeleteDialog = true },
                        )
                    }

                    BotIdentitySection(
                        form = form,
                        nameError = nameError,
                        notify = ::notify,
                    )

                    BotRuntimeModelSection(
                        form = form,
                        runtimeTargets = runtimeTargets,
                        selectedTarget = selectedTarget,
                        selectedTargetState = selectedTargetState,
                        connectedProviders = connectedProviders,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        agents = activeAgents,
                        agentsLoading = agentsLoading,
                        catalogLoading = catalogLoading,
                        catalogError = catalogError,
                        onSelectTarget = { target ->
                            if (target.id != form.selectedTargetId) {
                                val newKind = target.agent?.toAgentKind()
                                if (newKind != null) {
                                    if (newKind != form.agent) form.clearModelSelection()
                                    form.agent = newKind
                                }
                                form.selectedTargetId = target.id
                            }
                        },
                        onOpenModelPicker = { showModelPicker = true },
                    )

                    BotSectionCard(
                        title = "工作目录",
                        subtitle = "Bot 的对话和定时任务都会在这个目录下运行",
                        icon = Icons.Rounded.Folder,
                    ) {
                        BotTextField(
                            value = form.workingDirectory,
                            onValueChange = { form.workingDirectory = it },
                            label = "工作目录路径",
                            placeholder = "/sdcard/Download",
                            isError = directoryError != null,
                            supportingText =
                                directoryError
                                    ?: "手机存储中的工作区文件夹，例如 /sdcard/Download",
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MPillButton(
                                text = "从工作区选择",
                                onClick = { showWorkspacePicker = true },
                                leadingIcon = Icons.Rounded.Folder,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${workspaceOptions.size} 个可选工作区",
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                            )
                        }
                        if (workspaceOptions.isEmpty()) {
                            BotEmptyHint("暂无可选工作区，可直接在上方输入路径。")
                        }
                    }

                    BotSectionCard(
                        title = "系统提示词与记忆",
                        subtitle = "定义 Bot 的角色、行为方式和长期记忆开关",
                        icon = Icons.Rounded.Edit,
                    ) {
                        BotTextField(
                            value = form.systemPrompt,
                            onValueChange = { form.systemPrompt = it.take(BotRepository.MAX_SYSTEM_PROMPT_CHARS) },
                            label = "系统提示词",
                            placeholder = "描述 Bot 的角色、工作方式、输出格式和注意事项…",
                            singleLine = false,
                            minLines = 6,
                            maxLines = 12,
                            supportingText = "${form.systemPrompt.length} / ${BotRepository.MAX_SYSTEM_PROMPT_CHARS} 字",
                        )
                        BotSwitchRow(
                            title = "启用长期记忆",
                            subtitle = "开启后，长期记忆会随每轮对话注入 Bot 上下文；关闭后不会注入。",
                            checked = form.memoryEnabled,
                            onCheckedChange = { form.memoryEnabled = it },
                        )
                    }

                    if (liveBot != null) {
                        BotMemorySection(
                            app = app,
                            botId = liveBot.id,
                            memoryEnabled = form.memoryEnabled,
                            onMessage = { message -> notify(message) },
                        )
                        BotSchedulesSection(
                            app = app,
                            bot = liveBot,
                            onMessage = { message -> notify(message) },
                        )
                        BotConversationsSection(
                            app = app,
                            bot = liveBot,
                            onOpenSession = onOpenSession,
                            onMessage = { message -> notify(message) },
                        )
                    }

                    if (botId == null) {
                        MPrimaryButton(
                            text = "创建并开始对话",
                            onClick = {
                                val saved = saveCurrent()
                                if (saved != null) {
                                    onBack()
                                    onStartChat(saved)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = Icons.Rounded.PlayArrow,
                        )
                        Text(
                            text = "点击右上角「保存」可仅创建 Bot 并返回列表。",
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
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

        if (showModelPicker) {
            BotModelPickerDialog(
                providers = connectedProviders,
                selectedProviderId = form.providerId,
                selectedModelId = form.modelId,
                preserveProviderOrder = form.agent == AgentKind.CODEX,
                onSelectDefault = { form.selectModel(null, null) },
                onSelectModel = { providerId, modelId -> form.selectModel(providerId, modelId) },
                onDismiss = { showModelPicker = false },
            )
        }

        if (showWorkspacePicker) {
            BotWorkspacePickerDialog(
                options = workspaceOptions,
                currentPath = form.workingDirectory,
                onSelect = { form.workingDirectory = it },
                onDismiss = { showWorkspacePicker = false },
            )
        }

        if (showDeleteDialog && liveBot != null) {
            val scheduleCount = allSchedules.count { it.botId?.trim() == liveBot.id }
            val warningText =
                buildString {
                    append("确定删除 Bot「${liveBot.name}」吗？将同时删除其长期记忆、会话关联记录")
                    if (scheduleCount > 0) append("和 $scheduleCount 个定时任务")
                    append("，且不可恢复。运行时中的原始会话不会被删除。")
                }
            MCodeConfirmDialog(
                title = "删除 Bot",
                text = warningText,
                confirmLabel = "删除",
                confirmColor = colors.error,
                onConfirm = {
                    val removedSchedules = app.scheduleRepository.deleteForBot(liveBot.id)
                    removedSchedules.forEach { schedule -> app.scheduleManager.cancel(schedule.id) }
                    if (removedSchedules.isNotEmpty()) {
                        app.scheduleManager.rescheduleAll()
                    }
                    val deleted = app.bots.delete(liveBot.id)
                    showDeleteDialog = false
                    if (deleted) {
                        onBack()
                    } else {
                        notify("删除失败：Bot 不存在")
                    }
                },
                onDismiss = { showDeleteDialog = false },
            )
        }
    }
}

@Composable
private fun BotEditorTopBar(
    title: String,
    onBack: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MFloatingIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MCode.typography.title2,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        MPrimaryButton(
            text = "保存",
            onClick = onSave,
            enabled = saveEnabled,
            leadingIcon = Icons.Rounded.Check,
        )
    }
}

@Composable
private fun MissingBotBody(onBack: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = MCode.spacing.screenHorizontal),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MEmptyState(
            icon = Icons.Rounded.SmartToy,
            title = "Bot 不存在",
            body = "该 Bot 可能已被删除，无法继续编辑。",
            actionLabel = "返回",
            onAction = onBack,
            actionIcon = Icons.AutoMirrored.Rounded.ArrowBack,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotActionsSection(
    bot: Bot,
    onStartChat: () -> Unit,
    onTogglePinned: () -> Unit,
    onToggleArchived: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MCode.colors
    BotSectionCard(
        title = "Bot 操作",
        subtitle = "开始对话，或管理这个 Bot 的置顶、归档与删除",
        icon = Icons.Rounded.Settings,
    ) {
        MPrimaryButton(
            text = "开始对话",
            onClick = onStartChat,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = Icons.Rounded.PlayArrow,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MPillButton(
                text = if (bot.pinned) "取消置顶" else "置顶",
                onClick = onTogglePinned,
                selected = bot.pinned,
                leadingIcon = Icons.Rounded.PushPin,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                horizontalPadding = 4.dp,
                borderColor = if (bot.pinned) colors.accent else colors.cardBorder,
            )
            MPillButton(
                text = if (bot.archived) "取消归档" else "归档",
                onClick = onToggleArchived,
                selected = bot.archived,
                leadingIcon = Icons.Rounded.Archive,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                horizontalPadding = 4.dp,
                borderColor = if (bot.archived) colors.accent else colors.cardBorder,
            )
            MPillButton(
                text = "删除 Bot",
                onClick = onDelete,
                leadingIcon = Icons.Rounded.Delete,
                modifier = Modifier.weight(1f),
                height = 44.dp,
                horizontalPadding = 4.dp,
                containerColor = colors.error,
                contentColor = colors.onAccent,
                borderColor = colors.error,
            )
        }
        Text(
            text = "置顶会显示在 Bot 列表顶部；归档后仍保留数据，但会排在未归档 Bot 之后。",
            style = MCode.typography.caption,
            color = colors.textTertiary,
        )
        Text(
            text = "创建于 ${formatDateTime(bot.createdAtMillis)} · 更新于 ${formatDateTime(bot.updatedAtMillis)}",
            style = MCode.typography.caption,
            color = colors.textTertiary,
        )
    }
}

private enum class BotAvatarPickerTab(val label: String) {
    MASCOT("吉祥物"),
    COLOR("颜色"),
    OUTFIT("装扮"),
}

@Composable
private fun BotIdentitySection(
    form: BotEditorFormState,
    nameError: String?,
    notify: (String) -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickerTab by remember { mutableStateOf(BotAvatarPickerTab.MASCOT) }
    var importingImage by remember { mutableStateOf(false) }
    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    importingImage = true
                    val result =
                        withContext(Dispatchers.IO) {
                            BotAvatarImageStore.importSquareAvatar(context, uri)
                        }
                    importingImage = false
                    when (result) {
                        is BotAvatarImageStore.ImportResult.Success -> {
                            form.avatarCustomImagePath = result.relativePath
                        }
                        is BotAvatarImageStore.ImportResult.Failure -> notify(result.message)
                    }
                }
            }
        }
    val currentMascot = canonicalBotMascotId(form.avatarIconId)
    val currentColor = canonicalBotAvatarColor(form.avatarColorId)
    val currentOutfit = wornBotOutfitId(form.avatarOutfitId)
    val avatarFile =
        remember(form.avatarCustomImagePath) {
            form.avatarCustomImagePath?.let { File(context.filesDir, it) }
        }
    val mascots = remember(currentMascot) {
        if (currentMascot in PickableBotMascotIds) {
            PickableBotMascotIds
        } else {
            listOf(currentMascot) + PickableBotMascotIds
        }
    }
    val colorOptions = remember(currentColor) {
        if (currentColor in BotAvatarColors) {
            BotAvatarColorOptions
        } else {
            BotAvatarColorOptions + BotAvatarColorOption(currentColor, "自定义颜色")
        }
    }
    val outfitChoices = remember { listOf<String?>(null) + BotAvatarOutfits.map { it.id } }

    BotSectionCard(
        title = "身份与头像",
        subtitle = "Bot 的名称、职责和头像会显示在列表中",
        icon = Icons.Rounded.SmartToy,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                BotAvatarPreview(
                    avatar = form.toAvatar(),
                    size = 72.dp,
                    contentDescription = "Bot 头像预览",
                )
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 4.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceRaised)
                            .border(1.dp, colors.cardBorder, CircleShape)
                            .clickable(role = Role.Button) {
                                val (mascotId, colorId) =
                                    randomBotAvatar(form.avatarIconId, form.avatarColorId)
                                form.avatarIconId = mascotId
                                form.avatarColorId = colorId
                                form.avatarCustomImagePath = null
                            }
                            .semantics { contentDescription = "随机生成头像" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = form.name.trim().ifEmpty { "未命名 Bot" },
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val previewLine =
                    listOf(form.role.trim(), form.tagline.trim())
                        .filter { it.isNotEmpty() }
                        .joinToString(" · ")
                Text(
                    text = previewLine.ifEmpty { "填写名称和简介，打造你的专属搭档" },
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (form.avatarCustomImagePath != null) {
            val fileExists = avatarFile?.isFile == true
            Text(
                text =
                    if (fileExists) {
                        "当前使用相册图片；自定义图片不会叠加装扮"
                    } else {
                        "自定义头像文件不存在，将显示预设吉祥物"
                    },
                style = MCode.typography.caption,
                color = if (fileExists) colors.textTertiary else colors.warning,
            )
        }
        BotTextField(
            value = form.name,
            onValueChange = { form.name = it.take(BotRepository.MAX_NAME_CHARS) },
            label = "名称",
            placeholder = "例如：代码审查搭档",
            isError = nameError != null,
            supportingText = nameError ?: "${form.name.length} / ${BotRepository.MAX_NAME_CHARS}",
        )
        BotTextField(
            value = form.role,
            onValueChange = { form.role = it.take(BotRepository.MAX_ROLE_CHARS) },
            label = "职责/角色",
            placeholder = "例如：代码审查搭档",
            supportingText = "${form.role.length} / ${BotRepository.MAX_ROLE_CHARS}",
        )
        BotTextField(
            value = form.tagline,
            onValueChange = { form.tagline = it.take(BotRepository.MAX_TAGLINE_CHARS) },
            label = "简介",
            placeholder = "一句话说明这个 Bot 擅长什么",
            supportingText = "${form.tagline.length} / ${BotRepository.MAX_TAGLINE_CHARS}",
        )
        Text(
            text = "选择头像",
            style = MCode.typography.subhead,
            color = colors.textSecondary,
        )
        if (form.avatarCustomImagePath == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BotAvatarPickerTab.entries.forEach { tab ->
                    MPillButton(
                        text = tab.label,
                        onClick = { pickerTab = tab },
                        selected = pickerTab == tab,
                        modifier = Modifier.weight(1f),
                        height = 38.dp,
                    )
                }
            }
        }
        val customSelected = form.avatarCustomImagePath != null
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = 5
            val gap = 8.dp
            val tileSize = (maxWidth - gap * (columns - 1)) / columns
            when {
                customSelected || pickerTab == BotAvatarPickerTab.MASCOT -> {
                    BotAvatarGrid(
                        count = mascots.size,
                        columns = columns,
                        gap = gap,
                    ) { index ->
                        val mascotId = mascots[index]
                        val selected = !customSelected && currentMascot == mascotId
                        BotAvatarPickerTile(
                            selected = selected,
                            size = tileSize,
                            contentDescription = "吉祥物：$mascotId",
                            onClick = {
                                form.avatarIconId = mascotId
                                form.avatarCustomImagePath = null
                            },
                        ) {
                            BotAvatarPreview(
                                avatar =
                                    BotAvatar(
                                        iconId = mascotId,
                                        colorId = currentColor,
                                        outfitId = form.avatarOutfitId,
                                    ),
                                size = tileSize - 8.dp,
                                contentDescription = null,
                            )
                        }
                    }
                }
                pickerTab == BotAvatarPickerTab.COLOR -> {
                    BotAvatarGrid(
                        count = colorOptions.size,
                        columns = columns,
                        gap = gap,
                    ) { index ->
                        val option = colorOptions[index]
                        BotAvatarPickerTile(
                            selected = currentColor == option.hex,
                            size = tileSize,
                            contentDescription = "颜色：${option.label}",
                            onClick = { form.avatarColorId = option.hex },
                        ) {
                            BotAvatarPreview(
                                avatar =
                                    BotAvatar(
                                        iconId = currentMascot,
                                        colorId = option.hex,
                                        outfitId = form.avatarOutfitId,
                                    ),
                                size = tileSize - 8.dp,
                                contentDescription = null,
                            )
                        }
                    }
                }
                else -> {
                    BotAvatarGrid(
                        count = outfitChoices.size,
                        columns = columns,
                        gap = gap,
                    ) { index ->
                        val outfitId = outfitChoices[index]
                        val label =
                            outfitId?.let { id ->
                                BotAvatarOutfits.firstOrNull { it.id == id }?.label ?: id
                            } ?: "无装扮"
                        BotAvatarPickerTile(
                            selected = outfitId == currentOutfit,
                            size = tileSize,
                            contentDescription = "装扮：$label",
                            onClick = { form.avatarOutfitId = outfitId },
                        ) {
                            BotAvatarPreview(
                                avatar =
                                    BotAvatar(
                                        iconId = currentMascot,
                                        colorId = currentColor,
                                        outfitId = outfitId,
                                    ),
                                size = tileSize - 8.dp,
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MPillButton(
                text =
                    when {
                        importingImage -> "正在处理图片…"
                        form.avatarCustomImagePath != null -> "更换相册图片"
                        else -> "从相册选择图片"
                    },
                onClick = {
                    if (!importingImage) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }
                },
                enabled = !importingImage,
                leadingIcon = Icons.Rounded.PhotoLibrary,
                selected = form.avatarCustomImagePath != null,
            )
            if (form.avatarCustomImagePath != null) {
                MPillButton(
                    text = "改用吉祥物",
                    onClick = {
                        form.avatarCustomImagePath = null
                        pickerTab = BotAvatarPickerTab.MASCOT
                    },
                    leadingIcon = Icons.Rounded.SmartToy,
                )
            }
        }
        Text(
            text =
                when {
                    form.avatarCustomImagePath != null -> "点击吉祥物可切回预设头像；相册图片会自动裁剪为方形"
                    pickerTab == BotAvatarPickerTab.MASCOT -> "点击吉祥物更换形象；点击预览右下角按钮可随机生成"
                    pickerTab == BotAvatarPickerTab.COLOR -> "深色背景会自动为吉祥物加上浅色描边"
                    else -> "装扮会叠加在吉祥物上，选择“无装扮”可移除"
                },
            style = MCode.typography.caption,
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun BotAvatarGrid(
    count: Int,
    columns: Int,
    gap: Dp,
    content: @Composable (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        (0 until count).toList().chunked(columns).forEach { rowIndices ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                rowIndices.forEach { index -> content(index) }
            }
        }
    }
}

@Composable
private fun BotAvatarPickerTile(
    selected: Boolean,
    size: Dp,
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MCode.colors
    val shape = RoundedCornerShape(MCode.radii.md)
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(shape)
                .border(
                    width = if (selected) 2.dp else 0.dp,
                    color = if (selected) colors.accent else Color.Transparent,
                    shape = shape,
                )
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { this.contentDescription = contentDescription }
                .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotRuntimeModelSection(
    form: BotEditorFormState,
    runtimeTargets: List<RuntimeTarget>,
    selectedTarget: RuntimeTarget?,
    selectedTargetState: RuntimeState?,
    connectedProviders: List<OpenCodeProvider>,
    selectedProvider: OpenCodeProvider?,
    selectedModel: OpenCodeModel?,
    agents: List<OpenCodeAgent>,
    agentsLoading: Boolean,
    catalogLoading: Boolean,
    catalogError: String?,
    onSelectTarget: (RuntimeTarget) -> Unit,
    onOpenModelPicker: () -> Unit,
) {
    val colors = MCode.colors
    BotSectionCard(
        title = "运行时与模型",
        subtitle = "选择执行 Bot 的运行时、模型、推理强度和 Agent 模式",
        icon = Icons.Rounded.Settings,
    ) {
        Text(
            text = "运行时与 Agent",
            style = MCode.typography.subhead,
            color = colors.textSecondary,
        )
        val localTargets = runtimeTargets.filter { it.agent != null }
        if (localTargets.isEmpty()) {
            MInlineBanner(
                title = "未检测到本地运行时",
                text = "将使用 OpenCode 作为默认配置。安装并连接运行时后即可开始对话或创建定时任务。",
                tone = MBannerTone.WARNING,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                localTargets.forEach { target ->
                    RuntimeTargetRow(
                        target = target,
                        selected = target.id == form.selectedTargetId,
                        onClick = { onSelectTarget(target) },
                    )
                }
            }
        }
        if (selectedTarget == null) {
            MInlineBanner(
                title = "未找到当前 Agent 对应的运行时目标",
                text = "可以保存 Bot 配置，但对话和定时任务需要安装并连接对应运行时后才能使用。",
                tone = MBannerTone.WARNING,
            )
        } else if (selectedTargetState is RuntimeState.Unavailable || selectedTargetState is RuntimeState.Failed) {
            val reason = selectedTargetState?.let { runtimeStateLabel(it) }.orEmpty()
            MInlineBanner(
                title = "当前运行时不可用",
                text = "$reason。可先保存配置，或选择其他可用运行时。",
                tone = MBannerTone.WARNING,
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .background(colors.surfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "默认权限",
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
            Text(
                text = "完全访问",
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            Text(
                text = "Bot 对话、群聊与定时任务默认自动允许工具权限，无需逐次确认。",
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
        }

        if (!catalogError.isNullOrBlank()) {
            MInlineBanner(
                title = "运行时目录提示",
                text = catalogError,
                tone = MBannerTone.WARNING,
            )
        } else if (catalogLoading && connectedProviders.isEmpty()) {
            Text(
                text = "正在加载运行时目录…",
                style = MCode.typography.footnote,
                color = colors.textTertiary,
            )
        }

        Text(
            text = "模型",
            style = MCode.typography.subhead,
            color = colors.textSecondary,
        )
        val modelSummary =
            when {
                form.providerId == null || form.modelId == null -> "跟随默认"
                selectedProvider != null && selectedModel != null -> "${selectedProvider.name} · ${selectedModel.name}"
                else -> "${form.providerId}/${form.modelId}"
            }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .background(colors.surfaceMuted)
                    .clickable(role = Role.Button, onClick = onOpenModelPicker)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "模型选择",
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                )
                Text(
                    text = modelSummary,
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "选择",
                style = MCode.typography.subhead,
                color = colors.accent,
            )
        }
        if (form.modelId != null && selectedModel == null && !catalogLoading && selectedTargetState !is RuntimeState.Unavailable) {
            Text(
                text = "已保存的模型不在当前运行时的可用模型列表中，请重新选择或改为跟随默认。",
                style = MCode.typography.caption,
                color = colors.warning,
            )
        }
        if (
            connectedProviders.isEmpty() &&
            !catalogLoading &&
            catalogError.isNullOrBlank() &&
            selectedTarget != null &&
            selectedTargetState !is RuntimeState.Unavailable
        ) {
            Text(
                text = "当前运行时没有已连接的模型提供商；可先保存为「跟随默认」，连接模型后再选择。",
                style = MCode.typography.caption,
                color = colors.textSecondary,
            )
        }

        val variants = selectedModel?.variants?.keys?.toList().orEmpty()
        val currentEffort = form.reasoningEffortId
        if (variants.isNotEmpty() || currentEffort != null) {
            Text(
                text = "推理强度",
                style = MCode.typography.subhead,
                color = colors.textSecondary,
            )
            val options =
                (variants + listOfNotNull(currentEffort?.takeIf { it !in variants })).distinct()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MPillButton(
                    text = "默认",
                    onClick = { form.reasoningEffortId = null },
                    selected = currentEffort == null,
                )
                options.forEach { variant ->
                    MPillButton(
                        text = thinkingLevelLabel(variant),
                        onClick = { form.reasoningEffortId = variant },
                        selected = currentEffort == variant,
                    )
                }
            }
            if (selectedModel == null) {
                Text(
                    text = "选择具体模型后可按模型支持的选项调整推理强度。",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            } else if (currentEffort != null && currentEffort !in variants) {
                Text(
                    text = "已保存的推理强度不在当前模型列出的选项中。",
                    style = MCode.typography.caption,
                    color = colors.warning,
                )
            }
        }

        if (form.agent == AgentKind.CODEX) {
            val fastTier = selectedModel?.codexFastServiceTier
            if (fastTier != null) {
                Text(
                    text = "快速模式",
                    style = MCode.typography.subhead,
                    color = colors.textSecondary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = "跟随默认",
                        onClick = { form.fastMode = null },
                        selected = form.fastMode == null,
                    )
                    MPillButton(
                        text = "开启",
                        onClick = { form.fastMode = true },
                        selected = form.fastMode == true,
                    )
                    MPillButton(
                        text = "关闭",
                        onClick = { form.fastMode = false },
                        selected = form.fastMode == false,
                    )
                }
                val description =
                    selectedModel?.codexFastDescription?.takeIf { it.isNotBlank() }
                        ?: if (selectedModel?.codexFastByDefault == true) {
                            "该模型默认启用快速模式，可在此覆盖。"
                        } else {
                            "该模型支持快速模式，可在此覆盖。"
                        }
                Text(
                    text = description,
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            } else if (selectedModel != null) {
                Text(
                    text = "当前模型不支持快速模式。",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
                if (form.fastMode != null) {
                    Text(
                        text = "已保存的快速模式设置不适用于当前模型。",
                        style = MCode.typography.caption,
                        color = colors.warning,
                    )
                }
            } else {
                Text(
                    text = "选择模型后可配置 Codex 快速模式。",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        }

        if (form.agent == AgentKind.OPENCODE) {
            val selectableAgents = agents.selectablePrimaryAgents()
            Text(
                text = "Agent 模式",
                style = MCode.typography.subhead,
                color = colors.textSecondary,
            )
            when {
                agentsLoading && selectableAgents.isEmpty() -> {
                    Text(
                        text = "正在加载 Agent 列表…",
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
                selectableAgents.isEmpty() -> {
                    Text(
                        text = "当前运行时未提供可选 Agent，将使用默认 Agent。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                else -> {
                    val names =
                        selectableAgents.map { it.name } +
                            listOfNotNull(
                                form.subAgentId?.takeIf { id -> selectableAgents.none { it.name == id } },
                            )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MPillButton(
                            text = "跟随默认",
                            onClick = { form.subAgentId = null },
                            selected = form.subAgentId == null,
                        )
                        names.forEach { name ->
                            MPillButton(
                                text = name,
                                onClick = { form.subAgentId = name },
                                selected = form.subAgentId == name,
                            )
                        }
                    }
                    val description =
                        selectableAgents.firstOrNull { it.name == form.subAgentId }?.description?.takeIf { it.isNotBlank() }
                    if (description != null) {
                        Text(
                            text = description,
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (form.subAgentId != null && selectableAgents.none { it.name == form.subAgentId }) {
                        Text(
                            text = "已保存的 Agent 模式不在当前运行时的可选列表中。",
                            style = MCode.typography.caption,
                            color = colors.warning,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeTargetRow(
    target: RuntimeTarget,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val state = rememberRuntimeState(target)
    val selectable = state != null && runtimeTargetSelectable(state)
    val shape = RoundedCornerShape(MCode.radii.md)
    val stateColor =
        when (state) {
            is RuntimeState.Connected -> colors.success
            RuntimeState.Connecting -> colors.accent
            RuntimeState.Disconnected -> colors.textSecondary
            is RuntimeState.Unavailable -> colors.warning
            is RuntimeState.Failed -> colors.error
            null -> colors.textTertiary
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (selected) colors.accentSoft else colors.surfaceMuted)
                .border(1.dp, if (selected) colors.accent else colors.cardBorder, shape)
                .selectable(
                    selected = selected,
                    enabled = selectable,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, if (selected) colors.accent else colors.cardBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier =
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        target.agent?.let { agent ->
            AgentBrandBadge(
                agent = agent,
                contentDescription = null,
                size = 34.dp,
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = runtimeTargetDisplayName(target),
                    style = MCode.typography.bodyStrong,
                    color = if (selectable || selected) colors.textPrimary else colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selected) {
                    Spacer(Modifier.width(6.dp))
                    MBadge(
                        text = "当前",
                        tint = colors.accent,
                        container = colors.surfaceRaised,
                    )
                }
            }
            Text(
                text = state?.let { runtimeStateLabel(it) } ?: "状态未知",
                style = MCode.typography.footnote,
                color = stateColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (!selectable && !selected) {
            Spacer(Modifier.width(8.dp))
            MBadge(
                text = "不可用",
                tint = colors.textTertiary,
                container = colors.surfaceStrong,
            )
        }
    }
}
