package com.movn.mcode.v1.more.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.fileTypeVisual
import com.yugahashimoto.andcode.core.api.OpenCodeFileNode
import com.yugahashimoto.andcode.feature.workspace.WorkspaceExplorerUiState
import com.yugahashimoto.andcode.feature.workspace.WorkspaceExplorerViewModel
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.delay

@Composable
internal fun V1WorkspaceFilesTab(
    runtime: RuntimeTarget,
    workspace: WorkspaceRef,
    onOpenFile: (WorkspaceFilePreviewRequest) -> Unit,
) {
    val factory =
        remember(runtime, workspace) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WorkspaceExplorerViewModel(
                        backend = runtime,
                        workspace = workspace,
                        fileActions = runtime.capabilities.fileEditing,
                    ) as T
            }
        }
    val explorerViewModel: WorkspaceExplorerViewModel =
        viewModel(
            key = "v1-workspace-explorer-${runtime.id}-${workspace.id}",
            factory = factory,
        )
    val explorerState by explorerViewModel.state.collectAsState()
    var searchQuery by rememberSaveable(runtime.id, workspace.id) { mutableStateOf("") }

    LaunchedEffect(searchQuery, explorerViewModel) {
        if (searchQuery.trim().isNotEmpty()) delay(300L)
        explorerViewModel.search(searchQuery)
    }

    val normalizedQuery = searchQuery.trim()
    val pendingSearch =
        normalizedQuery.isNotEmpty() &&
            (explorerState.isSearching || explorerState.searchQuery.trim() != normalizedQuery)
    val searching = normalizedQuery.isNotEmpty()

    fun clearSearch() {
        if (searchQuery.isNotEmpty()) searchQuery = ""
        explorerViewModel.search("")
    }

    fun navigateTo(path: String) {
        val normalized = WorkspaceFolders.normalize(path)
        if (normalized == explorerState.currentPath) return
        explorerViewModel.open(
            OpenCodeFileNode(
                name = normalized.substringAfterLast('/').ifBlank { "根目录" },
                path = ".",
                absolute = normalized,
                type = "directory",
            ),
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        V1FileSearchField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            onSearch = { explorerViewModel.search(searchQuery) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MFloatingIconButton(
                icon = Icons.Rounded.ArrowUpward,
                contentDescription = "上一级",
                onClick = {
                    clearSearch()
                    explorerViewModel.navigateUp()
                },
                enabled = explorerState.currentPath != WorkspaceFolders.GUEST_ROOT && !explorerState.isLoadingFiles,
            )
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新文件",
                onClick = { explorerViewModel.refresh() },
                enabled = !explorerState.isLoadingFiles && !explorerState.isLoadingChanges,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "当前位置",
                    style = MCode.typography.caption,
                    color = MCode.colors.textSecondary,
                )
                Text(
                    text = explorerState.currentPath,
                    style = MCode.typography.mono,
                    color = MCode.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        V1PathBreadcrumb(
            currentPath = explorerState.currentPath,
            onNavigate = { path ->
                clearSearch()
                navigateTo(path)
            },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (searching) {
                SearchResultsList(
                    state = explorerState,
                    query = normalizedQuery,
                    pending = pendingSearch,
                    onRetry = { explorerViewModel.search(searchQuery) },
                    onOpenFile = { path, title ->
                        onOpenFile(
                            WorkspaceFilePreviewRequest(
                                runtime = runtime,
                                directory = explorerState.workspace.path,
                                path = path,
                                title = title,
                                subtitle = explorerState.workspace.name,
                            ),
                        )
                    },
                )
            } else {
                DirectoryList(
                    state = explorerState,
                    onOpenNode = { node ->
                        if (node.type == "directory") {
                            explorerViewModel.open(node)
                        } else {
                            onOpenFile(
                                WorkspaceFilePreviewRequest(
                                    runtime = runtime,
                                    directory = explorerState.currentPath,
                                    path = node.path,
                                    title = node.name,
                                    subtitle = explorerState.currentPath,
                                ),
                            )
                        }
                    },
                    onRetry = { explorerViewModel.refresh() },
                )
            }
        }
    }
}

@Composable
private fun V1FileSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, if (focused) colors.accent else colors.cardBorder),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                if (value.isEmpty()) {
                    Text(
                        text = "搜索文件名或内容",
                        style = MCode.typography.callout,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MCode.typography.callout.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    interactionSource = interaction,
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "清除搜索") { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清除搜索",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun V1PathBreadcrumb(
    currentPath: String,
    onNavigate: (String) -> Unit,
) {
    val colors = MCode.colors
    val segments =
        remember(currentPath) {
            val normalized = WorkspaceFolders.normalize(currentPath)
            if (normalized == WorkspaceFolders.GUEST_ROOT) {
                listOf("根目录" to WorkspaceFolders.GUEST_ROOT)
            } else {
                buildList {
                    add("根目录" to WorkspaceFolders.GUEST_ROOT)
                    var accumulated = ""
                    normalized.split('/').filter { it.isNotEmpty() }.forEach { segment ->
                        accumulated += "/$segment"
                        add(segment to accumulated)
                    }
                }
            }
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, (label, path) ->
            if (index > 0) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
            val isLast = index == segments.lastIndex
            Text(
                text = label,
                style = MCode.typography.caption,
                color = if (isLast) colors.textPrimary else colors.accent,
                maxLines = 1,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isLast, role = Role.Button) { onNavigate(path) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun DirectoryList(
    state: WorkspaceExplorerUiState,
    onOpenNode: (OpenCodeFileNode) -> Unit,
    onRetry: () -> Unit,
) {
    val colors = MCode.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isLoadingFiles) {
            item(key = "files-loading") {
                V1FilesLoadingRow(
                    text = "正在读取文件列表…",
                    modifier = Modifier.padding(vertical = 28.dp),
                )
            }
        }
        val error = state.error
        if (!state.isLoadingFiles && state.files.isEmpty() && error.isNullOrBlank()) {
            item(key = "files-empty") {
                MEmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "文件夹为空",
                    body = "这个文件夹里还没有文件。",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(
            items = state.files,
            key = { node -> node.absolute.ifBlank { node.path } },
        ) { node ->
            ExplorerNodeCard(
                node = node,
                onClick = { onOpenNode(node) },
            )
        }
        if (!error.isNullOrBlank()) {
            item(key = "files-error") {
                MInlineBanner(
                    title = "文件操作失败",
                    text = error,
                    tone = MBannerTone.ERROR,
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ExplorerNodeCard(
    node: OpenCodeFileNode,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val isDirectory = node.type == "directory"
    val visual = remember(node.name) { fileTypeVisual(node.name) }
    MCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
    ) {
        MListRow(
            title = node.name,
            subtitle = if (node.ignored) "已忽略" else null,
            leading = {
                MIconTile(
                    icon = if (isDirectory) Icons.Rounded.Folder else visual.icon,
                    tint = if (isDirectory) colors.categoryFiles else visual.color,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
            },
            trailing = {
                if (isDirectory) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "打开文件夹",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                } else if (node.ignored) {
                    MBadge(text = "已忽略")
                }
            },
        )
    }
}

@Composable
private fun SearchResultsList(
    state: WorkspaceExplorerUiState,
    query: String,
    pending: Boolean,
    onRetry: () -> Unit,
    onOpenFile: (path: String, title: String) -> Unit,
) {
    val colors = MCode.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (pending || state.isSearching) {
            item(key = "search-loading") {
                V1FilesLoadingRow(
                    text = "正在搜索…",
                    modifier = Modifier.padding(vertical = 28.dp),
                )
            }
        }
        val error = state.error
        if (!pending && !state.isSearching && state.fileMatches.isEmpty() && state.textMatches.isEmpty() && error.isNullOrBlank()) {
            item(key = "search-empty") {
                MEmptyState(
                    icon = Icons.Rounded.Search,
                    title = "没有搜索结果",
                    body = "没有找到与「$query」匹配的文件名或内容。",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (!pending && state.fileMatches.isNotEmpty()) {
            item(key = "search-files-header") {
                Text(
                    text = "文件名匹配（${state.fileMatches.size}）",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(state.fileMatches, key = { "file-match-$it" }) { path ->
                SearchFileRow(
                    path = path,
                    onClick = {
                        onOpenFile(path, path.substringAfterLast('/').ifBlank { path })
                    },
                )
            }
        }
        if (!pending && state.textMatches.isNotEmpty()) {
            item(key = "search-text-header") {
                Text(
                    text = "内容匹配（${state.textMatches.size}）",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            itemsIndexed(
                items = state.textMatches,
                key = { index, match ->
                    "text-match-$index-${match.path.text}-${match.lineNumber}-${match.absoluteOffset}"
                },
            ) { _, match ->
                SearchMatchRow(
                    path = match.path.text,
                    lineNumber = match.lineNumber,
                    snippet = match.lines.text,
                    onClick = {
                        onOpenFile(
                            match.path.text,
                            match.path.text.substringAfterLast('/').ifBlank { match.path.text },
                        )
                    },
                )
            }
        }
        if (!error.isNullOrBlank() && !pending) {
            item(key = "search-error") {
                MInlineBanner(
                    title = "搜索失败",
                    text = error,
                    tone = MBannerTone.ERROR,
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SearchFileRow(
    path: String,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val visual = remember(path) { fileTypeVisual(path.substringAfterLast('/')) }
    MCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MIconTile(
                icon = visual.icon,
                tint = visual.color,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Text(
                text = path,
                style = MCode.typography.mono,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "打开文件",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SearchMatchRow(
    path: String,
    lineNumber: Int,
    snippet: String,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val visual = remember(path) { fileTypeVisual(path.substringAfterLast('/')) }
    MCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MIconTile(
                icon = visual.icon,
                tint = visual.color,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "$path:$lineNumber",
                    style = MCode.typography.mono,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = snippet.trimEnd().ifBlank { "（空行）" },
                    style = MCode.typography.mono,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "打开文件",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

