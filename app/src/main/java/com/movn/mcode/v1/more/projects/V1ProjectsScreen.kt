package com.movn.mcode.v1.more.projects

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.feature.workspace.WorkspaceUiState
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef

@Composable
internal fun V1ProjectsScreen(
    state: WorkspaceUiState,
    targets: List<RuntimeTarget>,
    selectedTarget: RuntimeTarget?,
    feedback: ProjectFeedback?,
    onDismissFeedback: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectRuntime: (String) -> Unit,
    onOpenChat: (String?) -> Unit,
    onOpenFiles: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onOpenGit: (String) -> Unit,
    onSetDefault: (WorkspaceRef) -> Unit,
    onAddProject: () -> Unit,
    onChangeDefaultWorkspace: () -> Unit,
    onRequestStorageAccess: () -> Unit,
    onRequestRemoveProject: (WorkspaceRef) -> Unit,
    onRequestDeleteFiles: (WorkspaceRef) -> Unit,
    onSelectConnection: (ConnectionProfile) -> Unit,
    onRequestDeleteConnection: (ConnectionProfile) -> Unit,
) {
    val colors = MCode.colors
    BackHandler(onBack = onBack)

    val selectedRuntimeId = selectedTarget?.id
    val localRuntimeActive = selectedTarget?.type != RuntimeType.REMOTE
    val addProjectAction: (@Composable () -> Unit)? =
        if (localRuntimeActive) {
            {
                MPillButton(
                    text = "添加项目",
                    leadingIcon = Icons.Rounded.Add,
                    onClick = onAddProject,
                )
            }
        } else {
            null
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = "项目",
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                )
                Text(
                    text = "管理工作区与运行时",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
            }
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新",
                onClick = onRefresh,
                enabled = !state.isRefreshing,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding =
                PaddingValues(
                    start = MCode.spacing.screenHorizontal,
                    end = MCode.spacing.screenHorizontal,
                    top = 4.dp,
                    bottom = MCode.spacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (feedback != null) {
                item(key = "feedback") {
                    MInlineBanner(
                        text = feedback.message,
                        tone = feedback.tone,
                        actionLabel = "关闭",
                        onAction = onDismissFeedback,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val error = state.error
            if (!error.isNullOrBlank()) {
                item(key = "state-error") {
                    MInlineBanner(
                        title = "刷新失败",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = "重试",
                        onAction = onRefresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "runtime-header") {
                V1SectionHeader(
                    title = "运行时",
                    trailingText = if (targets.isEmpty()) null else "共 ${targets.size} 个",
                )
            }
            item(key = "selected-runtime") {
                if (selectedTarget != null) {
                    SelectedRuntimeCard(
                        target = selectedTarget,
                        connections = state.connections,
                        localStatus = state.localStatus,
                    )
                } else {
                    MInlineBanner(
                        title = "未选择运行时",
                        text =
                            if (targets.isEmpty()) {
                                "当前没有可用的运行时目标。请检查本机环境安装情况，或返回后配置远程连接。"
                            } else {
                                "从下方选择一个可用的运行时目标。"
                            },
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "runtime-picker") {
                RuntimePickerRow(
                    targets = targets,
                    selectedId = selectedRuntimeId,
                    localStatus = state.localStatus,
                    connections = state.connections,
                    onSelectRuntime = onSelectRuntime,
                )
            }

            item(key = "default-workspace") {
                V1SectionHeader(title = "默认工作区")
                Spacer(Modifier.height(8.dp))
                DefaultWorkspaceCard(
                    state = state,
                    localRuntimeActive = localRuntimeActive,
                    onOpenChat = onOpenChat,
                    onOpenFiles = onOpenFiles,
                    onOpenTerminal = onOpenTerminal,
                    onChange = onChangeDefaultWorkspace,
                    onRequestStorageAccess = onRequestStorageAccess,
                )
            }

            item(key = "projects-header") {
                V1SectionHeader(
                    title = "项目",
                    trailingText = "共 ${state.workspaces.size} 个",
                    action = addProjectAction,
                )
            }
            if (!localRuntimeActive) {
                item(key = "remote-projects-note") {
                    MInlineBanner(
                        text = "当前为远程运行时，项目来自远程连接报告的工作区；如需添加本机文件夹，请先切换到本机运行时。",
                        tone = MBannerTone.INFO,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (state.workspaces.isEmpty()) {
                item(key = "projects-empty") {
                    MCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(8.dp),
                    ) {
                        MEmptyState(
                            icon = Icons.Rounded.FolderOpen,
                            title = "还没有项目",
                            body =
                                if (localRuntimeActive) {
                                    "添加一个文件夹作为项目，或切换到一个已有历史会话的项目。"
                                } else {
                                    "当前远程运行时没有报告任何工作区。"
                                },
                            actionLabel = if (localRuntimeActive) "添加项目" else null,
                            onAction = if (localRuntimeActive) onAddProject else null,
                            actionIcon = Icons.Rounded.Add,
                        )
                    }
                }
            } else {
                items(state.workspaces, key = { "workspace-${it.path}" }) { workspace ->
                    ProjectCard(
                        workspace = workspace,
                        isDefault = workspace.path == state.defaultWorkspacePath,
                        isDeleting = workspace.path in state.folders.deleting,
                        canDeleteFiles = localRuntimeActive && WorkspaceFolders.isInsideWorkspaceRoot(workspace.path),
                        onOpenChat = onOpenChat,
                        onOpenFiles = onOpenFiles,
                        onOpenTerminal = onOpenTerminal,
                        onOpenGit = onOpenGit,
                        onSetDefault = onSetDefault,
                        onRemove = onRequestRemoveProject,
                        onDeleteFiles = onRequestDeleteFiles,
                    )
                }
            }

            if (state.connections.isNotEmpty()) {
                item(key = "connections-header") {
                    V1SectionHeader(
                        title = "远程连接",
                        trailingText = "共 ${state.connections.size} 个",
                    )
                }
                items(state.connections, key = { "connection-${it.id}" }) { profile ->
                    ConnectionCard(
                        profile = profile,
                        target = targets.firstOrNull { it.id == profile.id },
                        unusable = state.unusableConnections.any { it.id == profile.id },
                        selected = selectedRuntimeId == profile.id,
                        localStatus = state.localStatus,
                        onSelect = { onSelectConnection(profile) },
                        onDelete = { onRequestDeleteConnection(profile) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedRuntimeCard(
    target: RuntimeTarget,
    connections: List<ConnectionProfile>,
    localStatus: LocalRuntimeStatus,
) {
    val colors = MCode.colors
    val runtimeState by target.state.collectAsState()
    val remoteBaseUrl = connections.firstOrNull { it.id == target.id }?.baseUrl
    val presentation = runtimePresentation(target, runtimeState, localStatus, remoteBaseUrl)

    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MIconTile(
                    icon = runtimeTargetIcon(target.agent, target.type),
                    tint = colors.categoryProject,
                    contentDescription = "当前运行时",
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "当前运行时",
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = presentation.name,
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MBadge(text = presentation.typeLabel)
                MBadge(
                    text = presentation.stateLabel,
                    tint = toneTint(presentation.tone),
                    container = toneContainer(presentation.tone),
                )
            }
            if (presentation.tone != null) {
                MInlineBanner(
                    text = presentation.detail,
                    tone = presentation.tone,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = presentation.detail,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun RuntimePickerRow(
    targets: List<RuntimeTarget>,
    selectedId: String?,
    localStatus: LocalRuntimeStatus,
    connections: List<ConnectionProfile>,
    onSelectRuntime: (String) -> Unit,
) {
    val colors = MCode.colors
    if (targets.isEmpty()) {
        MCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "没有可用的运行时目标。请先安装本机环境，或在项目中配置远程连接。",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        return
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(targets, key = { it.id }) { target ->
            RuntimePickerCard(
                target = target,
                selected = target.id == selectedId,
                localStatus = localStatus,
                remoteBaseUrl = connections.firstOrNull { it.id == target.id }?.baseUrl,
                onSelect = { onSelectRuntime(target.id) },
            )
        }
    }
}

@Composable
private fun RuntimePickerCard(
    target: RuntimeTarget,
    selected: Boolean,
    localStatus: LocalRuntimeStatus,
    remoteBaseUrl: String?,
    onSelect: () -> Unit,
) {
    val colors = MCode.colors
    val runtimeState by target.state.collectAsState()
    val presentation = runtimePresentation(target, runtimeState, localStatus, remoteBaseUrl)

    MCard(
        modifier = Modifier.width(236.dp),
        onClick = if (presentation.selectable) onSelect else null,
        containerColor = if (selected) colors.accentSoft else null,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MIconTile(
                    icon = runtimeTargetIcon(target.agent, target.type),
                    tint = if (presentation.selectable) colors.categoryProject else colors.textTertiary,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = presentation.name,
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MBadge(text = presentation.typeLabel)
                        if (selected) {
                            MBadge(
                                text = "使用中",
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MBadge(
                    text = presentation.stateLabel,
                    tint = toneTint(presentation.tone),
                    container = toneContainer(presentation.tone),
                )
                if (!presentation.selectable) {
                    MBadge(text = "不可选", tint = colors.textTertiary, container = colors.surfaceStrong)
                }
            }
            Text(
                text = presentation.detail,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DefaultWorkspaceCard(
    state: WorkspaceUiState,
    localRuntimeActive: Boolean,
    onOpenChat: (String?) -> Unit,
    onOpenFiles: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onChange: () -> Unit,
    onRequestStorageAccess: () -> Unit,
) {
    val colors = MCode.colors
    val path = state.defaultWorkspacePath
    val name = formatWorkspaceName(path)

    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MIconTile(
                    icon = Icons.Rounded.Folder,
                    tint = colors.categoryProject,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = name,
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        MBadge(
                            text = "默认工作区",
                            tint = colors.accent,
                            container = colors.accentSoft,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = path,
                        style = MCode.typography.mono,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (localRuntimeActive) {
                    MPillButton(text = "更改", onClick = onChange)
                }
            }
            if (!localRuntimeActive) {
                Text(
                    text = "当前为远程运行时；默认工作区仅用于本机对话。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            if (state.defaultWorkspaceNeedsStorageAccess) {
                MInlineBanner(
                    title = "需要存储访问权限",
                    text = "默认工作区位于手机共享存储，但 MCode 尚未获得文件访问权限，读取该目录可能失败。",
                    tone = MBannerTone.WARNING,
                    actionLabel = "授予权限",
                    onAction = onRequestStorageAccess,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (localRuntimeActive) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = "对话",
                        leadingIcon = Icons.AutoMirrored.Rounded.Chat,
                        onClick = { onOpenChat(path) },
                    )
                    MPillButton(
                        text = "文件",
                        leadingIcon = Icons.Rounded.FolderOpen,
                        onClick = { onOpenFiles(path) },
                    )
                    MPillButton(
                        text = "终端",
                        leadingIcon = Icons.Rounded.Terminal,
                        onClick = { onOpenTerminal(path) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectCard(
    workspace: WorkspaceRef,
    isDefault: Boolean,
    isDeleting: Boolean,
    canDeleteFiles: Boolean,
    onOpenChat: (String?) -> Unit,
    onOpenFiles: (String) -> Unit,
    onOpenTerminal: (String) -> Unit,
    onOpenGit: (String) -> Unit,
    onSetDefault: (WorkspaceRef) -> Unit,
    onRemove: (WorkspaceRef) -> Unit,
    onDeleteFiles: (WorkspaceRef) -> Unit,
) {
    val colors = MCode.colors
    MCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isDefault) colors.accentSoft.copy(alpha = 0.45f) else null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MIconTile(
                    icon = Icons.Rounded.Folder,
                    tint = colors.categoryProject,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = workspace.name,
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isDefault) {
                            MBadge(
                                text = "默认",
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = workspace.path,
                        style = MCode.typography.mono,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isDefault) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "当前默认工作区",
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (isDeleting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = "正在删除文件夹…",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = "对话",
                        leadingIcon = Icons.AutoMirrored.Rounded.Chat,
                        onClick = { onOpenChat(workspace.path) },
                    )
                    MPillButton(
                        text = "文件",
                        leadingIcon = Icons.Rounded.FolderOpen,
                        onClick = { onOpenFiles(workspace.path) },
                    )
                    MPillButton(
                        text = "终端",
                        leadingIcon = Icons.Rounded.Terminal,
                        onClick = { onOpenTerminal(workspace.path) },
                    )
                    MPillButton(
                        text = "Git",
                        leadingIcon = Icons.AutoMirrored.Rounded.CallSplit,
                        onClick = { onOpenGit(workspace.path) },
                    )
                    if (!isDefault) {
                        MPillButton(
                            text = "设为默认",
                            leadingIcon = Icons.Rounded.Star,
                            onClick = { onSetDefault(workspace) },
                        )
                        MPillButton(
                            text = "移除",
                            onClick = { onRemove(workspace) },
                        )
                        if (canDeleteFiles) {
                            MPillButton(
                                text = "删除文件",
                                leadingIcon = Icons.Rounded.Delete,
                                onClick = { onDeleteFiles(workspace) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionCard(
    profile: ConnectionProfile,
    target: RuntimeTarget?,
    unusable: Boolean,
    selected: Boolean,
    localStatus: LocalRuntimeStatus,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MCode.colors
    val presentation =
        if (target != null) {
            val runtimeState by target.state.collectAsState()
            runtimePresentation(target, runtimeState, localStatus, profile.baseUrl)
        } else {
            null
        }
    val effectivelyUnusable = unusable || target == null

    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MIconTile(
                    icon = Icons.Rounded.Computer,
                    tint = if (effectivelyUnusable) colors.error else colors.categoryProject,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = connectionProfileTitle(profile),
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (selected) {
                            MBadge(
                                text = "使用中",
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                        if (effectivelyUnusable) {
                            MBadge(
                                text = "地址无效",
                                tint = colors.error,
                                container = colors.errorSoft,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = profile.baseUrl,
                        style = MCode.typography.mono,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (effectivelyUnusable) {
                MInlineBanner(
                    text = "该连接地址无法建立运行时，请删除后重新添加。",
                    tone = MBannerTone.ERROR,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (presentation != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MBadge(
                        text = presentation.stateLabel,
                        tint = toneTint(presentation.tone),
                        container = toneContainer(presentation.tone),
                    )
                    Text(
                        text = presentation.detail,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MPillButton(
                    text = if (selected) "使用中" else "使用",
                    selected = selected,
                    enabled = !effectivelyUnusable,
                    onClick = onSelect,
                )
                MPillButton(
                    text = "删除",
                    leadingIcon = Icons.Rounded.Delete,
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun toneTint(tone: MBannerTone?): Color {
    val colors = MCode.colors
    return when (tone) {
        MBannerTone.ERROR -> colors.error
        MBannerTone.WARNING -> colors.warning
        MBannerTone.SUCCESS -> colors.success
        MBannerTone.INFO, null -> colors.accent
    }
}

@Composable
private fun toneContainer(tone: MBannerTone?): Color {
    val colors = MCode.colors
    return when (tone) {
        MBannerTone.ERROR -> colors.errorSoft
        MBannerTone.WARNING -> colors.warningSoft
        MBannerTone.SUCCESS -> colors.successSoft
        MBannerTone.INFO, null -> colors.accentSoft
    }
}
