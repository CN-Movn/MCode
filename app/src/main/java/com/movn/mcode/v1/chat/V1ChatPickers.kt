package com.movn.mcode.v1.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogState
import com.yugahashimoto.andcode.data.settings.AppPreferences
import com.yugahashimoto.andcode.feature.chat.ChatUiState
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V1ModelSettingsSheet(
    selectedRuntime: RuntimeTarget?,
    runtimeTargets: List<RuntimeTarget>,
    catalog: RuntimeCatalogState,
    runtimeStatusLabel: String,
    selection: V1Selection,
    state: ChatUiState,
    preferences: AppPreferences,
    providers: List<OpenCodeProvider>,
    agents: List<OpenCodeAgent>,
    supportsPermissions: Boolean,
    onDismiss: () -> Unit,
    onSelectRuntime: (String) -> Unit,
    onSelectModel: (String, String) -> Unit,
    onSelectAgent: (String) -> Unit,
    onSelectVariant: (String?) -> Unit,
    onToggleFastMode: (Boolean) -> Unit,
    onRefreshProviders: () -> Unit,
    onRefreshAgents: () -> Unit,
    onToggleAutoAccept: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MCode.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabProviderId by rememberSaveable(selectedRuntime?.id) {
        mutableStateOf(selection.providerId ?: providers.firstOrNull()?.id)
    }
    LaunchedEffect(providers, selection.providerId) {
        if (providers.none { it.id == tabProviderId }) {
            tabProviderId = selection.providerId ?: providers.firstOrNull()?.id
        }
    }
    val activeProvider = providers.firstOrNull { it.id == tabProviderId } ?: providers.firstOrNull()
    val preserveServerOrder = selectedRuntime?.agent == LocalAgent.CODEX
    val hiddenKeys =
        preferences.hiddenModelKeys
            .takeIf { selectedRuntime?.capabilities?.providerModelList == true }
            .orEmpty()
    val variants = selection.model?.variants?.keys?.toList().orEmpty()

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
                text = "模型与运行设置",
                style = MCode.typography.title2,
                color = colors.textPrimary,
            )
            Text(
                text = "当前运行环境：${v1RuntimeLabel(selectedRuntime)} · $runtimeStatusLabel",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            if (!catalog.error.isNullOrBlank()) {
                Text(
                    text = catalog.error,
                    style = MCode.typography.footnote,
                    color = colors.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            V1SheetSectionTitle("运行环境")
            if (runtimeTargets.isEmpty()) {
                Text(
                    text = "未发现可用的运行环境。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                MPrimaryButton(
                    text = "打开设置",
                    onClick = onOpenSettings,
                    leadingIcon = Icons.Rounded.Settings,
                )
            } else {
                runtimeTargets.forEach { target ->
                    V1RuntimeOptionRow(
                        target = target,
                        selected = target.id == selectedRuntime?.id,
                        onClick = { onSelectRuntime(target.id) },
                    )
                }
            }

            V1SheetDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                V1SheetSectionTitle("智能体", modifier = Modifier.weight(1f))
                V1SheetRefreshAction(
                    text = "刷新",
                    loading = catalog.agentsLoading,
                    onClick = onRefreshAgents,
                )
            }
            if (agents.isEmpty()) {
                if (catalog.agentsLoading || catalog.isRefreshing) {
                    V1SheetLoadingRow("正在读取智能体列表…")
                } else {
                    Text(
                        text = catalog.agentsError?.takeIf { it.isNotBlank() } ?: "当前运行环境没有返回可选智能体。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            } else {
                agents.forEach { agent ->
                    val selected = agent.name == selection.agentId
                    MListRow(
                        title = agent.name,
                        subtitle = agent.description?.takeIf { it.isNotBlank() },
                        onClick = { onSelectAgent(agent.name) },
                        trailing =
                            if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "当前智能体",
                                        tint = colors.accent,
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

            Row(verticalAlignment = Alignment.CenterVertically) {
                V1SheetSectionTitle("模型", modifier = Modifier.weight(1f))
                V1SheetRefreshAction(
                    text = "刷新模型",
                    loading = catalog.isRefreshing,
                    onClick = onRefreshProviders,
                )
            }
            if (providers.isEmpty()) {
                if (catalog.isRefreshing) {
                    V1SheetLoadingRow("正在加载模型列表…")
                } else {
                    Text(
                        text = "当前运行环境未返回可用模型。请确认提供方已连接并已配置凭据。",
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    MPrimaryButton(
                        text = "刷新模型列表",
                        onClick = onRefreshProviders,
                        loading = catalog.isRefreshing,
                        leadingIcon = Icons.Rounded.Refresh,
                    )
                }
            } else {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    providers.forEach { provider ->
                        MPillButton(
                            text = provider.name.ifBlank { provider.id },
                            selected = provider.id == activeProvider?.id,
                            onClick = { tabProviderId = provider.id },
                            contentDescription = "查看 ${provider.name} 的模型",
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                activeProvider?.let { provider ->
                    val models =
                        v1ModelsForPicker(
                            provider = provider,
                            hiddenKeys = hiddenKeys,
                            selectedModelId = selection.modelId.takeIf { selection.providerId == provider.id },
                            preserveServerOrder = preserveServerOrder,
                        )
                    if (models.isEmpty()) {
                        Text(
                            text = "该提供方没有可用模型。",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        models.forEach { model ->
                            val selected = provider.id == selection.providerId && model.id == selection.modelId
                            MListRow(
                                title = v1ModelDisplayName(model),
                                subtitle = v1ModelSubtitle(model).takeIf { it.isNotBlank() },
                                onClick = { onSelectModel(provider.id, model.id) },
                                trailing =
                                    if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "当前模型",
                                                tint = colors.accent,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                            )
                        }
                    }
                }
            }

            if (variants.isNotEmpty()) {
                V1SheetDivider()
                V1SheetSectionTitle("思考强度")
                val selectedVariant = state.selectedVariant
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = "模型默认",
                        selected = selectedVariant == null,
                        onClick = { onSelectVariant(null) },
                    )
                    variants.forEach { variant ->
                        MPillButton(
                            text = v1ThinkingLevelLabel(variant),
                            selected = selectedVariant == variant,
                            onClick = { onSelectVariant(variant) },
                        )
                    }
                }
            }

            if (state.fastModeAvailable) {
                V1SheetDivider()
                V1ToggleRow(
                    title = "快速模式",
                    description = state.fastModeDescription?.takeIf { it.isNotBlank() } ?: "使用模型提供的更快速度层级。",
                    checked = state.fastModeEnabled,
                    onCheckedChange = onToggleFastMode,
                )
            }

            if (supportsPermissions) {
                V1SheetDivider()
                V1ToggleRow(
                    title = "自动允许权限请求",
                    description = "开启后智能体执行敏感操作时将跳过确认。",
                    checked = preferences.autoAcceptPermissions,
                    onCheckedChange = onToggleAutoAccept,
                )
            }
        }
    }
}

@Composable
private fun V1RuntimeOptionRow(
    target: RuntimeTarget,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val runtimeState by target.state.collectAsState()
    val status =
        when (val current = runtimeState) {
            RuntimeState.Disconnected -> "未连接"
            RuntimeState.Connecting -> "正在连接…"
            is RuntimeState.Connected -> "已连接 · ${current.version}"
            is RuntimeState.Unavailable -> current.reason
            is RuntimeState.Failed -> current.message
        }
    MListRow(
        title = v1RuntimeLabel(target),
        subtitle = status,
        onClick = onClick,
        leading = {
            MIconTile(
                icon = Icons.Rounded.Terminal,
                tint = if (selected) colors.accent else colors.textSecondary,
                size = 36.dp,
                iconSize = 20.dp,
            )
        },
        trailing =
            if (selected) {
                {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "当前运行环境",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                null
            },
    )
}

@Composable
private fun V1SheetSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MCode.typography.title3,
        color = MCode.colors.textPrimary,
        modifier = modifier.padding(top = 10.dp, bottom = 6.dp),
    )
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
                color = colors.accent,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = if (enabled) colors.accent else colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = if (enabled) colors.accent else colors.textTertiary,
        )
    }
}

@Composable
private fun V1SheetLoadingRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = MCode.colors.accent,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = MCode.colors.textSecondary,
        )
    }
}

@Composable
private fun V1ToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.onAccent,
                    checkedTrackColor = colors.accent,
                    checkedBorderColor = colors.accent,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceStrong,
                    uncheckedBorderColor = colors.cardBorder,
                ),
        )
    }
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
                                tint = colors.accent,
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
                                tint = if (selected) colors.accent else colors.textSecondary,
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
                                        tint = colors.accent,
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
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "管理项目与工作区",
                        style = MCode.typography.footnote,
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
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
