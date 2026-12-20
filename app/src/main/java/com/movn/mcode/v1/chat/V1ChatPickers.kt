package com.movn.mcode.v1.chat

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.toAgentBrand
import com.movn.mcode.feature.shell.V1ModelPickerDraft
import com.movn.mcode.feature.shell.V1ModelPickerModel
import com.movn.mcode.feature.shell.V1ModelPickerPreset
import com.movn.mcode.feature.shell.V1ModelPickerProvider
import com.movn.mcode.feature.shell.V1ModelPickerRuntime
import com.movn.mcode.feature.shell.V1ModelPickerRuntimeCatalog
import com.movn.mcode.feature.shell.V1ModelPickerState
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.selectablePrimaryAgents
import com.yugahashimoto.andcode.data.repository.PreviewCatalog
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogState
import com.yugahashimoto.andcode.feature.chat.V1ChatModelConfig
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.WorkspaceRef

internal fun v1RuntimeLabel(target: RuntimeTarget?): String =
    when (target?.agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.CODEX -> "Codex"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
        null -> target?.displayName?.takeIf { it.isNotBlank() } ?: "未选择运行环境"
    }

/** Localized runtime status text shared by chat headers and the unified picker. */
fun v1RuntimeStatusText(
    context: Context,
    state: RuntimeState,
): String =
    when (state) {
        RuntimeState.Disconnected -> context.getString(R.string.v1_runtime_status_disconnected)
        RuntimeState.Connecting -> context.getString(R.string.v1_runtime_status_connecting)
        is RuntimeState.Connected -> context.getString(R.string.v1_runtime_status_connected, state.version)
        is RuntimeState.Unavailable ->
            state.reason.ifBlank { context.getString(R.string.v1_runtime_status_unavailable) }
        is RuntimeState.Failed ->
            state.message.ifBlank { context.getString(R.string.v1_runtime_status_failed) }
    }

internal fun v1ModelSubtitleForPicker(
    context: Context,
    model: OpenCodeModel,
): String =
    buildList {
        if (model.id.isNotBlank() && model.id != model.name) add(model.id)
        val contextTokens = model.limit?.context ?: 0L
        if (contextTokens > 0L) {
            add(context.getString(R.string.v1_model_subtitle_context, v1FormatTokenCount(contextTokens)))
        }
        if (!model.codexFastServiceTier.isNullOrBlank()) {
            add(context.getString(R.string.v1_model_subtitle_fast))
        }
    }.joinToString(" · ")

/**
 * Maps the app's live runtime catalogue, chat selection and preferences into the shared picker
 * state rendered by [com.movn.mcode.feature.shell.V1ModelPickerSheet].
 *
 * Model visibility honours the same hidden-model preference and Codex server ordering rules as the
 * previous picker; only connected providers are presented as selectable.
 */
internal fun buildV1ModelPickerState(
    context: Context,
    selectedRuntime: RuntimeTarget?,
    runtimeTargets: List<RuntimeTarget>,
    runtimeTargetStates: Map<String, RuntimeState>,
    catalog: RuntimeCatalogState,
    selection: V1Selection,
    providers: List<OpenCodeProvider>,
    agents: List<OpenCodeAgent>,
    selectedVariant: String?,
    fastModeAvailable: Boolean,
    fastModeEnabled: Boolean,
    fastModeDescription: String?,
    supportsPermissions: Boolean,
    autoAcceptPermissions: Boolean,
    hiddenModelKeys: Set<String>,
): V1ModelPickerState {
    val selectedRuntimeState = selectedRuntime?.let { runtimeTargetStates[it.id] ?: it.state.value }
    val preserveServerOrder = selectedRuntime?.agent == LocalAgent.CODEX
    val hiddenKeys =
        hiddenModelKeys
            .takeIf { selectedRuntime?.capabilities?.providerModelList == true }
            .orEmpty()
    val pickerProviders =
        providers.map { provider ->
            val models =
                v1ModelsForPicker(
                    provider = provider,
                    hiddenKeys = hiddenKeys,
                    selectedModelId =
                        selection.modelId.takeIf { selection.providerId == provider.id },
                    preserveServerOrder = preserveServerOrder,
                )
            V1ModelPickerProvider(
                providerId = provider.id,
                label = provider.name.ifBlank { provider.id },
                models =
                    models.map { model ->
                        V1ModelPickerModel(
                            providerId = provider.id,
                            modelId = model.id,
                            label = v1ModelDisplayName(model),
                            subtitle = v1ModelSubtitleForPicker(context, model).takeIf { it.isNotBlank() },
                            variants = model.variants.keys.toList(),
                        )
                    },
                connected = true,
            )
        }
    val pickerRuntimes =
        runtimeTargets.map { target ->
            val state = runtimeTargetStates[target.id] ?: target.state.value
            V1ModelPickerRuntime(
                runtimeId = target.id,
                label = v1RuntimeLabel(target),
                statusLabel = v1RuntimeStatusText(context, state),
                selected = target.id == selectedRuntime?.id,
                enabled = state !is RuntimeState.Unavailable,
                agentBrand = target.agent?.toAgentBrand(),
            )
        }
    return V1ModelPickerState(
        runtimeId = selectedRuntime?.id,
        runtimeLabel = selectedRuntime?.let(::v1RuntimeLabel),
        runtimeStatusLabel = selectedRuntimeState?.let { v1RuntimeStatusText(context, it) },
        runtimes = pickerRuntimes,
        providers = pickerProviders,
        selectedProviderId = selection.providerId,
        selectedModelId = selection.modelId,
        presets =
            agents.map { agent ->
                V1ModelPickerPreset(
                    id = agent.name,
                    label = agent.name,
                    subtitle = agent.description?.takeIf { it.isNotBlank() },
                    selected = agent.name == selection.agentId,
                )
            },
        presetsLoading = catalog.agentsLoading,
        presetsError = catalog.agentsError?.takeIf { it.isNotBlank() },
        providersLoading = catalog.isRefreshing,
        providersError = catalog.error?.takeIf { it.isNotBlank() },
        variants = selection.model?.variants?.keys?.toList().orEmpty(),
        selectedVariant = selectedVariant,
        fastModeAvailable = fastModeAvailable,
        fastModeEnabled = fastModeEnabled,
        fastModeDescription = fastModeDescription?.takeIf { it.isNotBlank() },
        permissionsSupported = supportsPermissions,
        autoAcceptPermissions = autoAcceptPermissions,
    )
}

/**
 * Root-callable helper for Home wiring. It resolves the effective selection exactly like the chat
 * screen and returns the same [V1ModelPickerState] the unified sheet renders in Chat/Bots.
 *
 * MCodeV1App should call this while building [com.movn.mcode.feature.shell.V1ShellState] and assign
 * the result to `V1HomeState.modelPicker`.
 */
fun buildV1HomeModelPickerState(
    context: Context,
    selectedRuntime: RuntimeTarget?,
    runtimeTargets: List<RuntimeTarget>,
    runtimeTargetStates: Map<String, RuntimeState>,
    catalog: RuntimeCatalogState,
    providers: List<OpenCodeProvider>,
    agents: List<OpenCodeAgent>,
    selectedProviderId: String?,
    selectedModelId: String?,
    selectedAgentId: String?,
    preferredProviderId: String?,
    preferredModelId: String?,
    preferredAgentId: String?,
    selectedVariant: String?,
    fastModeAvailable: Boolean,
    fastModeEnabled: Boolean,
    fastModeDescription: String?,
    supportsPermissions: Boolean,
    autoAcceptPermissions: Boolean,
    hiddenModelKeys: Set<String>,
): V1ModelPickerState {
    val selection =
        resolveV1Selection(
            providers = providers,
            agents = agents,
            selectedProviderId = selectedProviderId,
            selectedModelId = selectedModelId,
            selectedAgentId = selectedAgentId,
            preferredProviderId = preferredProviderId,
            preferredModelId = preferredModelId,
            preferredAgentId = preferredAgentId,
        )
    return buildV1ModelPickerState(
        context = context,
        selectedRuntime = selectedRuntime,
        runtimeTargets = runtimeTargets,
        runtimeTargetStates = runtimeTargetStates,
        catalog = catalog,
        selection = selection,
        providers = providers,
        agents = agents,
        selectedVariant = selectedVariant,
        fastModeAvailable = fastModeAvailable,
        fastModeEnabled = fastModeEnabled,
        fastModeDescription = fastModeDescription,
        supportsPermissions = supportsPermissions,
        autoAcceptPermissions = autoAcceptPermissions,
        hiddenModelKeys = hiddenModelKeys,
    )
}

/**
 * Maps repository preview catalogues into the shared transactional picker shape.
 *
 * Preview catalogues never replace the committed runtime's own state (its id is excluded), so
 * [com.movn.mcode.feature.shell.v1EffectiveRuntimeCatalog] keeps using the live committed state for
 * that runtime and only consults this map for runtimes the user is previewing.
 */
fun buildV1PreviewRuntimeCatalogs(
    context: Context?,
    runtimeTargets: List<RuntimeTarget>,
    runtimeTargetStates: Map<String, RuntimeState>,
    previewCatalogs: Map<String, PreviewCatalog>,
    committedRuntimeId: String? = null,
    autoAcceptPermissions: Boolean = false,
    fastModeEnabledFor: (String) -> Boolean = { false },
    hiddenModelKeys: Set<String> = emptySet(),
    permissionsEnabled: Boolean = true,
): Map<String, V1ModelPickerRuntimeCatalog> {
    if (previewCatalogs.isEmpty()) return emptyMap()
    val targetsById = runtimeTargets.associateBy { it.id }
    return buildMap {
        previewCatalogs.forEach { (runtimeId, preview) ->
            if (runtimeId == committedRuntimeId) return@forEach
            val target = targetsById[runtimeId]
            val state = target?.let { runtimeTargetStates[it.id] ?: it.state.value }
            val preserveServerOrder = target?.agent == LocalAgent.CODEX
            val hiddenKeys =
                hiddenModelKeys
                    .takeIf { target?.capabilities?.providerModelList == true }
                    .orEmpty()
            val connectedIds = preview.providers.connected.toSet()
            val providers =
                preview.providers.all.map { provider ->
                    val models =
                        v1ModelsForPicker(
                            provider = provider,
                            hiddenKeys = hiddenKeys,
                            selectedModelId = null,
                            preserveServerOrder = preserveServerOrder,
                        )
                    V1ModelPickerProvider(
                        providerId = provider.id,
                        label = provider.name.ifBlank { provider.id },
                        models =
                            models.map { model ->
                                V1ModelPickerModel(
                                    providerId = provider.id,
                                    modelId = model.id,
                                    label = v1ModelDisplayName(model),
                                    subtitle =
                                        context
                                            ?.let { ctx ->
                                                v1ModelSubtitleForPicker(ctx, model)
                                                    .takeIf { it.isNotBlank() }
                                            },
                                    variants = model.variants.keys.toList(),
                                )
                            },
                        connected = provider.id in connectedIds,
                    )
                }
            val hasFastTier =
                preview.providers.all.any { provider ->
                    provider.models.values.any { model -> !model.codexFastServiceTier.isNullOrBlank() }
                }
            val permissionsSupported = permissionsEnabled && target?.capabilities?.permissions != false
            put(
                runtimeId,
                V1ModelPickerRuntimeCatalog(
                    runtimeId = runtimeId,
                    runtimeLabel = target?.let(::v1RuntimeLabel) ?: preview.runtimeId,
                    runtimeStatusLabel = state?.let { runtimeState ->
                        context?.let { ctx -> v1RuntimeStatusText(ctx, runtimeState) }
                    },
                    providers = providers,
                    selectedProviderId = null,
                    selectedModelId = null,
                    presets =
                        preview.agents.selectablePrimaryAgents().map { agent ->
                            V1ModelPickerPreset(
                                id = agent.name,
                                label = agent.name,
                                subtitle = agent.description?.takeIf { it.isNotBlank() },
                                selected = false,
                            )
                        },
                    presetsLoading = preview.agentsLoading,
                    presetsError = preview.agentsError?.takeIf { it.isNotBlank() },
                    providersLoading = preview.providersLoading || preview.loading,
                    providersError = preview.providersError?.takeIf { it.isNotBlank() },
                    variants = emptyList(),
                    selectedVariant = null,
                    fastModeAvailable = hasFastTier,
                    fastModeEnabled = hasFastTier && fastModeEnabledFor(runtimeId),
                    fastModeDescription = null,
                    permissionsSupported = permissionsSupported,
                    autoAcceptPermissions = autoAcceptPermissions,
                ),
            )
        }
    }
}

/** Converts one validated transactional picker draft into the atomic ChatViewModel configuration. */
fun v1ModelPickerDraftToChatConfig(
    draft: V1ModelPickerDraft,
    model: OpenCodeModel? = null,
): V1ChatModelConfig =
    V1ChatModelConfig(
        providerId = draft.providerId,
        modelId = draft.modelId,
        agentId = draft.presetId,
        contextLimit = model?.limit?.context ?: 0L,
        fastServiceTier = model?.codexFastServiceTier,
        fastByDefault = model?.codexFastByDefault == true,
        fastDescription = model?.codexFastDescription,
        variant = draft.variant,
        fastMode = draft.fastModeEnabled,
        autoAcceptPermissions = draft.autoAcceptPermissions,
    ).normalized()

/**
 * Finds the model metadata a draft refers to in the target runtime's preview catalogue, falling
 * back to the currently committed runtime providers when the draft did not change runtime.
 */
internal fun findV1ModelForDraft(
    draft: V1ModelPickerDraft,
    previewCatalogs: Map<String, PreviewCatalog>,
    currentProviders: List<OpenCodeProvider>,
    committedRuntimeId: String?,
): OpenCodeModel? {
    val providerId = draft.providerId ?: return null
    val modelId = draft.modelId ?: return null
    val previewProviders = previewCatalogs[draft.runtimeId]?.providers?.all.orEmpty()
    val source =
        when {
            previewProviders.isNotEmpty() -> previewProviders
            draft.runtimeId == committedRuntimeId -> currentProviders
            else -> emptyList()
        }
    return source.firstOrNull { it.id == providerId }?.models?.get(modelId)
}

/** Persists a confirmed picker configuration to the global defaults used by new chats. */
fun applyV1ModelConfigToPreferences(
    app: AndCodeApplication,
    config: V1ChatModelConfig,
) {
    val normalized = config.normalized()
    val providerId = normalized.providerId
    val modelId = normalized.modelId
    if (providerId != null && modelId != null) {
        app.preferences.selectModel(providerId, modelId)
    }
    normalized.agentId?.let(app.preferences::selectAgent)
    normalized.autoAcceptPermissions?.let(app.preferences::setAutoAcceptPermissions)
    normalized.fastMode?.let(app.preferences::setCodexFastMode)
}

@Composable
internal fun V1WorkspaceSheet(
    workspaces: List<WorkspaceRef>,
    currentDirectory: String?,
    sessionActive: Boolean,
    isRefreshing: Boolean,
    onSelect: (String?) -> Unit,
    onRefresh: () -> Unit,
    onOpenProjects: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceRaised,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
        ) {
            Text(
                text = "选择工作区",
                style = MCode.typography.title2,
                color = colors.textPrimary,
            )
            Text(
                text = "智能体会在所选文件夹中读取与修改文件。",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            )
            if (sessionActive) {
                MInlineBanner(
                    title = "工作区已固定",
                    text = "当前会话已经开始，工作区由该会话决定；新建对话后可以重新选择。",
                    tone = MBannerTone.INFO,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                )
            }
            MListRow(
                title = "不使用工作区",
                subtitle = "由运行环境决定默认目录",
                onClick =
                    if (sessionActive) {
                        null
                    } else {
                        { onSelect(null) }
                    },
                trailing =
                    if (currentDirectory == null) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "当前选择",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        null
                    },
            )
            if (workspaces.isEmpty()) {
                Text(
                    text = "未发现可用工作区，可以刷新运行环境目录或前往项目页面管理文件夹。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            } else {
                workspaces.forEach { workspace ->
                    val selected = workspace.path == currentDirectory
                    MListRow(
                        title = workspace.name.ifBlank { workspace.path },
                        subtitle = workspace.path,
                        onClick =
                            if (sessionActive) {
                                null
                            } else {
                                { onSelect(workspace.path) }
                            },
                        leading = {
                            MIconTile(
                                icon = Icons.Rounded.Folder,
                                tint = if (selected) colors.textPrimary else colors.textSecondary,
                                size = 36.dp,
                                iconSize = 20.dp,
                            )
                        },
                        trailing =
                            if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "当前工作区",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                null
                            },
                    )
                }
            }
            V1SheetDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                V1SheetRefreshAction(
                    text = "刷新工作区",
                    loading = isRefreshing,
                    onClick = onRefresh,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onOpenProjects)
                            .defaultMinSize(minHeight = 36.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "管理项目与工作区",
                        style = MCode.typography.footnote,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1SheetDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
            .background(MCode.colors.divider),
    )
}

@Composable
private fun V1SheetRefreshAction(
    text: String,
    loading: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    enabled = enabled && !loading,
                    role = Role.Button,
                    onClick = onClick,
                )
                .defaultMinSize(minHeight = 36.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = colors.textSecondary,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = if (enabled) colors.textSecondary else colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = if (enabled) colors.textSecondary else colors.textTertiary,
        )
    }
}

/** Small shared surface wrapper for pickers, kept here so sheet styling stays consistent. */
@Composable
internal fun V1PillAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MCode.colors.accent,
    content: Color = MCode.colors.onAccent,
    border: BorderStroke? = null,
    enabled: Boolean = true,
) {
    val interactionShape = RoundedCornerShape(MCode.radii.full)
    Surface(
        modifier =
            modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(interactionShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = interactionShape,
        color = if (enabled) container else MCode.colors.surfaceStrong,
        contentColor = if (enabled) content else MCode.colors.textTertiary,
        border = border,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MCode.typography.subhead,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
