package com.movn.mcode.v1.more.git

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yugahashimoto.andcode.core.api.OpenCodeFileChange
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MDivider
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeColors
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeType

data class GitDiffViewer(
    val title: String,
    val text: String,
)

private data class GitActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onToggleWorkspaceMenu: () -> Unit,
    val onSelectWorkspace: (String) -> Unit,
    val onOpenTerminal: (String) -> Unit,
    val onOpenDiff: (GitDiffViewer) -> Unit,
    val onOpenCreateForm: () -> Unit,
    val onCloseCreateForm: () -> Unit,
    val onBranchChange: (String) -> Unit,
    val onPathChange: (String) -> Unit,
    val onSubmitCreate: () -> Unit,
    val onRemoveWorktree: (String) -> Unit,
    val onDismissOutcome: () -> Unit,
)

@Composable
fun V1GitRoute(
    app: AndCodeApplication,
    initialWorkspacePath: String? = null,
    onBack: () -> Unit,
    onOpenTerminal: (workspacePath: String) -> Unit = {},
) {
    val preferences by app.preferences.state.collectAsState()
    val factory =
        remember(app, initialWorkspacePath) {
            V1GitViewModelFactory(app = app, initialWorkspacePath = initialWorkspacePath)
        }
    val viewModel: V1GitViewModel =
        viewModel(
            key = "v1-git-${initialWorkspacePath.orEmpty()}",
            factory = factory,
        )
    val state by viewModel.state.collectAsState()
    var diffViewer by remember { mutableStateOf<GitDiffViewer?>(null) }
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        val viewer = diffViewer
        if (viewer != null) {
            GitDiffViewerScreen(viewer = viewer, onBack = { diffViewer = null })
        } else {
            GitMainScreen(
                state = state,
                actions =
                    GitActions(
                        onBack = onBack,
                        onRefresh = viewModel::refresh,
                        onToggleWorkspaceMenu = viewModel::toggleWorkspaceMenu,
                        onSelectWorkspace = viewModel::selectWorkspace,
                        onOpenTerminal = { path -> onOpenTerminal(path) },
                        onOpenDiff = { target -> diffViewer = target },
                        onOpenCreateForm = viewModel::openCreateForm,
                        onCloseCreateForm = viewModel::closeCreateForm,
                        onBranchChange = viewModel::updateBranchInput,
                        onPathChange = viewModel::updatePathInput,
                        onSubmitCreate = viewModel::submitCreateWorktree,
                        onRemoveWorktree = viewModel::removeWorktree,
                        onDismissOutcome = viewModel::dismissOutcome,
                    ),
            )
        }
    }
}

@Composable
private fun GitMainScreen(
    state: V1GitUiState,
    actions: GitActions,
) {
    val colors = MCode.colors
    var pendingRemoval by remember { mutableStateOf<GitWorktreeEntry?>(null) }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        GitTopBar(state = state, onBack = actions.onBack, onRefresh = actions.onRefresh)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MCode.spacing.screenHorizontal)
                    .padding(bottom = MCode.spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(MCode.spacing.cardGap),
        ) {
            when {
                state.targetId == null -> {
                    Spacer(Modifier.height(MCode.spacing.lg))
                    MEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "未选择运行时",
                        body = "请先在“工作区”中选择或连接一个运行时，再查看 Git 与 Worktree。",
                    )
                }
                state.runtimeState !is RuntimeState.Connected -> {
                    Spacer(Modifier.height(MCode.spacing.lg))
                    RuntimeStateEmpty(runtimeState = state.runtimeState, onRetry = actions.onRefresh)
                }
                state.selectedWorkspacePath == null -> {
                    WorkspaceSelectorCard(state = state, actions = actions)
                    Spacer(Modifier.height(MCode.spacing.sm))
                    MEmptyState(
                        icon = Icons.Rounded.Folder,
                        title = "没有可用工作区",
                        body = state.workspacesError ?: "当前运行时没有返回任何工作区。请先在“工作区”中导入或克隆一个项目，然后刷新。",
                        actionLabel = "刷新",
                        onAction = actions.onRefresh,
                        actionIcon = Icons.Rounded.Refresh,
                    )
                }
                else -> {
                    WorkspaceSelectorCard(state = state, actions = actions)
                    RepoSection(state = state, actions = actions)
                    if (state.repoError == null) {
                        ChangesSection(state = state, actions = actions, onOpenDiff = actions.onOpenDiff)
                    }
                    WorktreeSection(
                        state = state,
                        actions = actions,
                        onRequestRemove = { entry -> pendingRemoval = entry },
                    )
                }
            }
        }
    }
    val removal = pendingRemoval
    if (removal != null) {
        RemoveWorktreeDialog(
            entry = removal,
            onDismiss = { pendingRemoval = null },
            onConfirm = {
                pendingRemoval = null
                actions.onRemoveWorktree(removal.path)
            },
        )
    }
}

@Composable
private fun GitTopBar(
    state: V1GitUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MCode.spacing.md, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MFloatingIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Git 与 Worktree",
                style = MCode.typography.title2,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle =
                if (state.targetName != null) {
                    "${state.targetName} · ${if (state.targetType == RuntimeType.LOCAL) "本地运行时" else "远程运行时"}"
                } else {
                    "未选择运行时"
                }
            Text(
                text = subtitle,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state.isRefreshing || state.isRefreshingRepo || state.isLoadingWorkspaces) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = colors.accent, strokeWidth = 2.dp)
            Spacer(Modifier.width(4.dp))
        }
        MFloatingIconButton(
            icon = Icons.Rounded.Refresh,
            contentDescription = "刷新",
            onClick = onRefresh,
            enabled = !state.isRefreshing && !state.isRefreshingRepo && !state.isMutatingWorktree,
        )
    }
}

@Composable
private fun RuntimeStateEmpty(
    runtimeState: RuntimeState,
    onRetry: () -> Unit,
) {
    val (title, body, actionLabel) =
        when (runtimeState) {
            RuntimeState.Disconnected -> Triple("运行时未连接", "当前运行时尚未连接，请连接后重试。", "连接并刷新")
            RuntimeState.Connecting -> Triple("运行时正在连接", "正在启动或连接运行时，请稍候。", "刷新状态")
            is RuntimeState.Unavailable -> Triple("运行时不可用", runtimeState.reason, "重试")
            is RuntimeState.Failed -> Triple("运行时连接失败", runtimeState.message, "重试")
            is RuntimeState.Connected -> Triple("运行时已连接", "正在读取工作区。", "刷新")
        }
    MEmptyState(
        icon = Icons.Rounded.CloudOff,
        title = title,
        body = body,
        actionLabel = actionLabel,
        onAction = onRetry,
        actionIcon = Icons.Rounded.Refresh,
    )
}

@Composable
private fun WorkspaceSelectorCard(
    state: V1GitUiState,
    actions: GitActions,
) {
    val colors = MCode.colors
    val selected = state.workspaces.firstOrNull { it.path == state.selectedWorkspacePath }
    MCard(modifier = Modifier.fillMaxWidth().padding(top = MCode.spacing.xs)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(icon = Icons.Rounded.Folder, tint = colors.categoryProject)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("工作区", style = MCode.typography.footnote, color = colors.textSecondary)
                    Text(
                        text = selected?.name ?: state.selectedWorkspacePath ?: "未选择工作区",
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.selectedWorkspacePath != null) {
                        Text(
                            text = state.selectedWorkspacePath,
                            style = MCode.typography.footnote,
                            color = colors.textTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                MPillButton(
                    text = if (state.workspaceMenuOpen) "收起" else "切换",
                    onClick = actions.onToggleWorkspaceMenu,
                    enabled = !state.isMutatingWorktree && state.workspaces.isNotEmpty(),
                    trailingIcon = if (state.workspaceMenuOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                )
            }
            if (state.targetType == RuntimeType.LOCAL && state.selectedWorkspacePath != null) {
                Spacer(Modifier.height(MCode.spacing.sm))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MPillButton(
                        text = "在终端中打开",
                        onClick = { actions.onOpenTerminal(state.selectedWorkspacePath) },
                        leadingIcon = Icons.Rounded.Terminal,
                        enabled = !state.isMutatingWorktree,
                    )
                    if (state.isLoadingWorkspaces) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                    }
                }
            }
            val workspacesError = state.workspacesError
            if (workspacesError != null) {
                Spacer(Modifier.height(MCode.spacing.sm))
                MInlineBanner(
                    text = workspacesError,
                    tone = MBannerTone.WARNING,
                    actionLabel = "重试",
                    onAction = actions.onRefresh,
                )
            }
            if (state.workspaceMenuOpen) {
                Spacer(Modifier.height(MCode.spacing.xs))
                MDivider()
                if (state.workspaces.isEmpty()) {
                    Text(
                        text = "暂无可用工作区",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(MCode.spacing.md),
                    )
                } else {
                    state.workspaces.forEach { option ->
                        MListRow(
                            title = option.name,
                            subtitle = option.path,
                            onClick =
                                if (state.isMutatingWorktree) {
                                    null
                                } else {
                                    { actions.onSelectWorkspace(option.path) }
                                },
                            trailing =
                                if (option.path == state.selectedWorkspacePath) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已选择",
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
    }
}

@Composable
private fun RepoSection(
    state: V1GitUiState,
    actions: GitActions,
) {
    val colors = MCode.colors
    if (state.isRefreshingRepo && state.vcsInfo == null && state.repoError == null) {
        MCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = colors.accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("正在读取 Git 状态…", style = MCode.typography.footnote, color = colors.textSecondary)
            }
        }
        return
    }
    val error = state.repoError
    if (error != null) {
        MCard(modifier = Modifier.fillMaxWidth()) {
            MEmptyState(
                icon = Icons.Rounded.ErrorOutline,
                title = "无法读取 Git 状态",
                body = error,
                actionLabel = "重试",
                onAction = actions.onRefresh,
                actionIcon = Icons.Rounded.Refresh,
            )
        }
        return
    }
    val info = state.vcsInfo ?: return
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(icon = Icons.AutoMirrored.Rounded.CallSplit, tint = colors.categoryGit)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("当前分支", style = MCode.typography.footnote, color = colors.textSecondary)
                    Text(
                        text = info.branch ?: if (state.repoExtras?.head != null) "分离 HEAD" else "未知分支",
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.isRefreshingRepo) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                }
            }
            val extras = state.repoExtras
            RepoInfoRow(label = "默认分支", value = info.defaultBranch ?: "未设置")
            RepoInfoRow(label = "工作区", value = state.selectedWorkspacePath.orEmpty())
            extras?.root?.let { RepoInfoRow(label = "仓库根目录", value = it) }
            extras?.head?.let { RepoInfoRow(label = "HEAD", value = it) }
            extras?.originUrl?.let { RepoInfoRow(label = "远程 origin", value = it) }
            if (state.targetType == RuntimeType.REMOTE) {
                Text(
                    text = "以上信息由远程运行时提供。",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun RepoInfoRow(
    label: String,
    value: String,
) {
    val colors = MCode.colors
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textTertiary,
            modifier = Modifier.width(82.dp),
        )
        Text(
            text = value,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ChangesSection(
    state: V1GitUiState,
    actions: GitActions,
    onOpenDiff: (GitDiffViewer) -> Unit,
) {
    val colors = MCode.colors
    val diffPatches = state.diff.filter { !it.patch.isNullOrBlank() }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "变更文件",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                MBadge(text = state.changes.size.toString(), tint = colors.textSecondary)
                if (diffPatches.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    MPillButton(
                        text = "查看全部差异",
                        onClick = {
                            val combined =
                                diffPatches.joinToString("\n") { change ->
                                    val path = change.displayPath.ifBlank { "变更" }
                                    "=== $path ===\n${change.patch.orEmpty().trimEnd()}"
                                }
                            onOpenDiff(GitDiffViewer(title = "全部差异", text = combined))
                        },
                    )
                }
            }
            Spacer(Modifier.height(MCode.spacing.xs))
            val changesError = state.changesError
            if (changesError != null) {
                MInlineBanner(
                    text = changesError,
                    tone = MBannerTone.ERROR,
                    actionLabel = "重试",
                    onAction = actions.onRefresh,
                )
            }
            if (state.isRefreshingRepo && state.changes.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在读取变更…", style = MCode.typography.footnote, color = colors.textSecondary)
                }
            } else if (state.changes.isEmpty() && changesError == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("工作区没有未提交的变更", style = MCode.typography.footnote, color = colors.textSecondary)
                }
            } else if (state.changes.isNotEmpty()) {
                state.changes.forEachIndexed { index, change ->
                    if (index > 0) MDivider()
                    val patch =
                        state.diff
                            .firstOrNull { it.displayPath == change.displayPath }
                            ?.patch
                            ?.takeIf { it.isNotBlank() }
                    val rowClick: (() -> Unit)? =
                        if (patch != null) {
                            {
                                onOpenDiff(
                                    GitDiffViewer(
                                        title = change.displayPath.ifBlank { "文件差异" },
                                        text = patch,
                                    ),
                                )
                            }
                        } else {
                            null
                        }
                    ChangeRow(change = change, onClick = rowClick)
                }
            }
            val diffError = state.diffError
            if (diffError != null) {
                Spacer(Modifier.height(MCode.spacing.xs))
                MInlineBanner(text = diffError, tone = MBannerTone.WARNING)
            }
        }
    }
}

@Composable
private fun ChangeRow(
    change: OpenCodeFileChange,
    onClick: (() -> Unit)?,
) {
    val colors = MCode.colors
    val (code, label, tint) = changeStatusVisual(change.status)
    val added = if (change.added > 0) change.added else change.additions.toInt()
    val removed = if (change.removed > 0) change.removed else change.deletions.toInt()
    val rowModifier =
        if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Row(
        modifier = Modifier.fillMaxWidth().then(rowModifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MBadge(
            text = code,
            tint = tint,
            container = tint.copy(alpha = if (colors.isDark) 0.22f else 0.12f),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = change.displayPath.ifBlank { "（未知文件）" },
                style = MCode.typography.subhead,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MCode.typography.caption, color = tint)
                Spacer(Modifier.width(8.dp))
                Text("+$added", style = MCode.typography.caption, color = colors.success)
                Spacer(Modifier.width(4.dp))
                Text("-$removed", style = MCode.typography.caption, color = colors.error)
                if (onClick != null) {
                    Spacer(Modifier.width(8.dp))
                    Text("点击查看差异", style = MCode.typography.caption, color = colors.accent)
                }
            }
        }
    }
}

@Composable
private fun changeStatusVisual(status: String?): Triple<String, String, Color> {
    val colors = MCode.colors
    val normalized = status?.lowercase().orEmpty()
    return when {
        normalized.contains("added") || normalized.contains("untracked") || normalized == "new" || normalized == "a" ->
            Triple("A", "新增", colors.success)
        normalized.contains("deleted") || normalized == "d" -> Triple("D", "删除", colors.error)
        normalized.contains("renamed") || normalized == "r" -> Triple("R", "重命名", colors.accent)
        normalized.contains("modified") || normalized == "m" -> Triple("M", "修改", colors.warning)
        normalized.contains("conflict") || normalized == "u" -> Triple("U", "冲突", colors.error)
        status.isNullOrBlank() -> Triple("M", "变更", colors.textSecondary)
        else -> Triple(status.take(1).uppercase(), status, colors.textSecondary)
    }
}

@Composable
private fun WorktreeSection(
    state: V1GitUiState,
    actions: GitActions,
    onRequestRemove: (GitWorktreeEntry) -> Unit,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Worktree",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (state.worktreeLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                MBadge(
                    text = if (state.targetType == RuntimeType.LOCAL) "本地" else "远程",
                    tint = if (state.targetType == RuntimeType.LOCAL) colors.categoryGit else colors.textSecondary,
                )
            }
            if (state.targetType != RuntimeType.LOCAL) {
                MInlineBanner(
                    text = "Worktree 管理仅在本地运行时可用；当前连接的是远程运行时，无法在此设备上执行 Git Worktree 命令。",
                    tone = MBannerTone.INFO,
                )
            } else {
                val outcome = state.lastOutcome
                if (outcome != null) {
                    CommandOutcomeCard(outcome = outcome, onDismiss = actions.onDismissOutcome)
                }
                val worktreeError = state.worktreeError
                if (worktreeError != null) {
                    MInlineBanner(
                        text = worktreeError,
                        tone = MBannerTone.ERROR,
                        actionLabel = "重试",
                        onAction = actions.onRefresh,
                    )
                }
                if (state.worktreeLoading && !state.worktreeListed && state.worktrees.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在读取 Worktree 列表…", style = MCode.typography.footnote, color = colors.textSecondary)
                    }
                }
                if (state.worktreeListed) {
                    if (state.worktrees.isEmpty()) {
                        Text("未发现 Worktree 记录", style = MCode.typography.footnote, color = colors.textSecondary)
                    } else {
                        state.worktrees.forEachIndexed { index, entry ->
                            if (index > 0) MDivider()
                            WorktreeRow(
                                entry = entry,
                                canMutate = !state.isMutatingWorktree && !state.isRefreshingRepo,
                                onRequestRemove = { onRequestRemove(entry) },
                            )
                        }
                    }
                    Spacer(Modifier.height(MCode.spacing.xs))
                    if (!state.showCreateForm) {
                        MPrimaryButton(
                            text = "创建 Worktree",
                            onClick = actions.onOpenCreateForm,
                            enabled = !state.isMutatingWorktree && !state.isRefreshingRepo,
                            leadingIcon = Icons.Rounded.Add,
                        )
                    } else {
                        CreateWorktreeForm(state = state, actions = actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorktreeRow(
    entry: GitWorktreeEntry,
    canMutate: Boolean,
    onRequestRemove: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = entry.path,
                style = MCode.typography.subhead,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val branchLabel =
                when {
                    entry.bare -> "裸仓库"
                    entry.branch != null -> "分支 ${entry.branch}"
                    entry.detached -> "分离 HEAD"
                    else -> "未知分支"
                }
            val headLabel = entry.head?.takeIf { it.isNotBlank() }?.let { " · HEAD ${it.take(7)}" }.orEmpty()
            Text(
                text = "$branchLabel$headLabel",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry.isCurrent) {
                    MBadge(text = "当前", tint = colors.accent, container = colors.accentSoft)
                }
                if (entry.isMain) {
                    MBadge(text = "主工作树")
                }
            }
        }
        if (!entry.isMain) {
            Spacer(Modifier.width(8.dp))
            MPillButton(
                text = "移除",
                onClick = onRequestRemove,
                enabled = canMutate,
                leadingIcon = Icons.Rounded.DeleteOutline,
            )
        }
    }
}

@Composable
private fun CreateWorktreeForm(
    state: V1GitUiState,
    actions: GitActions,
) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("创建 Worktree", style = MCode.typography.subhead, color = colors.textPrimary)
        GitTextField(
            label = "分支名称",
            value = state.branchInput,
            onValueChange = actions.onBranchChange,
            placeholder = "例如 feature/login",
            enabled = !state.isMutatingWorktree,
        )
        GitTextField(
            label = "路径（相对仓库根目录或绝对路径）",
            value = state.pathInput,
            onValueChange = actions.onPathChange,
            placeholder = "留空默认 ../<分支名>",
            enabled = !state.isMutatingWorktree,
        )
        val formError = state.formError
        if (formError != null) {
            MInlineBanner(text = formError, tone = MBannerTone.ERROR)
        }
        Text(
            text = "将在仓库根目录执行 git worktree add -b <分支> -- <路径>，不会覆盖已有分支。",
            style = MCode.typography.caption,
            color = colors.textTertiary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MPrimaryButton(
                text = "创建",
                onClick = actions.onSubmitCreate,
                loading = state.isMutatingWorktree,
                enabled = !state.isMutatingWorktree,
                leadingIcon = Icons.Rounded.Add,
            )
            MPillButton(
                text = "取消",
                onClick = actions.onCloseCreateForm,
                enabled = !state.isMutatingWorktree,
            )
        }
    }
}

@Composable
private fun GitTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Column(
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MCode.typography.footnote, color = colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MCode.typography.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(MCode.radii.sm))
                            .background(colors.surfaceMuted)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.sm))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MCode.typography.body,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun CommandOutcomeCard(
    outcome: GitCommandOutcome,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val success = outcome.success
    val tint = if (success) colors.success else colors.error
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.md),
        color = if (success) colors.successSoft else colors.errorSoft,
        contentColor = tint,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (success) "${outcome.title}成功（退出码 ${outcome.exitCode}）" else "${outcome.title}失败（退出码 ${outcome.exitCode}）",
                    style = MCode.typography.subhead,
                    color = tint,
                    modifier = Modifier.weight(1f),
                )
                MPillButton(text = "关闭", onClick = onDismiss)
            }
            Text(
                text = outcome.command,
                style = MCode.typography.mono.copy(color = colors.textSecondary),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(MCode.radii.sm))
                        .background(colors.codeSurface)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
            ) {
                Text(
                    text = outcome.output.ifBlank { "（无输出）" },
                    style = MCode.typography.mono.copy(color = colors.textPrimary),
                )
            }
        }
    }
}

@Composable
private fun RemoveWorktreeDialog(
    entry: GitWorktreeEntry,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MCode.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(MCode.radii.lg),
        title = {
            Text("移除 Worktree", style = MCode.typography.title3, color = colors.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "将执行 git worktree remove 移除以下 Worktree：",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
                Text(
                    text = entry.path,
                    style = MCode.typography.mono.copy(color = colors.textPrimary),
                )
                if (!entry.branch.isNullOrBlank()) {
                    Text(
                        text = "分支：${entry.branch}",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                Text(
                    text = "不会使用 --force；如果目录中有未提交的修改或未跟踪文件，Git 会拒绝移除并显示原因。",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
        },
        confirmButton = {
            MPrimaryButton(text = "确认移除", onClick = onConfirm)
        },
        dismissButton = {
            MPillButton(text = "取消", onClick = onDismiss)
        },
    )
}

@Composable
private fun GitDiffViewerScreen(
    viewer: GitDiffViewer,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MCode.spacing.md, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("差异", style = MCode.typography.title2, color = colors.textPrimary, maxLines = 1)
                Text(
                    text = viewer.title,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MFloatingIconButton(
                icon = Icons.Rounded.ContentCopy,
                contentDescription = "复制差异",
                onClick = {
                    if (viewer.text.isNotEmpty()) {
                        clipboard.setText(AnnotatedString(viewer.text))
                        Toast.makeText(context, "已复制差异", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "没有可复制的内容", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = MCode.spacing.screenHorizontal)
                    .padding(bottom = MCode.spacing.md)
                    .clip(RoundedCornerShape(MCode.radii.md))
                    .background(colors.codeSurface)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.md)),
        ) {
            if (viewer.text.isBlank()) {
                Text(
                    text = "没有可显示的差异",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                val lines = remember(viewer.text) { viewer.text.lines() }
                val vertical = rememberScrollState()
                val horizontal = rememberScrollState()
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(vertical)
                            .horizontalScroll(horizontal),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        lines.forEach { line ->
                            val (foreground, background) = diffLineColors(line, colors)
                            Text(
                                text = line.ifEmpty { " " },
                                style = MCode.typography.mono,
                                color = foreground,
                                softWrap = false,
                                maxLines = 1,
                                modifier =
                                    if (background != null) {
                                        Modifier.background(background, RoundedCornerShape(3.dp))
                                    } else {
                                        Modifier
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun diffLineColors(
    line: String,
    colors: MCodeColors,
): Pair<Color, Color?> =
    when {
        line.startsWith("+++") ||
            line.startsWith("---") ||
            line.startsWith("diff --git") ||
            line.startsWith("index ") ||
            line.startsWith("new file") ||
            line.startsWith("deleted file") ||
            line.startsWith("similarity") ||
            line.startsWith("rename ") ->
            colors.textSecondary to null
        line.startsWith("@@") -> colors.accent to colors.accentSoft.copy(alpha = 0.6f)
        line.startsWith("+") -> colors.success to colors.successSoft
        line.startsWith("-") -> colors.error to colors.errorSoft
        else -> colors.textPrimary to null
    }

private class V1GitViewModelFactory(
    private val app: AndCodeApplication,
    private val initialWorkspacePath: String?,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = V1GitViewModel(app, initialWorkspacePath) as T
}
