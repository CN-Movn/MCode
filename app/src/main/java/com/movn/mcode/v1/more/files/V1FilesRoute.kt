package com.movn.mcode.v1.more.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.feature.workspace.WorkspaceUiState
import com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import java.io.File

@Composable
fun V1FilesRoute(
    app: AndCodeApplication,
    initialWorkspacePath: String? = null,
    onBack: () -> Unit,
    onOpenTerminal: (workspacePath: String) -> Unit = {},
) {
    val factory =
        remember(app) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WorkspaceViewModel(
                        registry = app.runtimeRegistry,
                        catalog = app.catalogRepository,
                        localRuntimeManager = app.localRuntimeManager,
                        localRuntimeController = app.localRuntimeController,
                        settings = app.settings,
                        workspaceHostDir = File(app.filesDir, "runtime/workspace"),
                        incompleteConnectionMessage = "连接信息不完整",
                    ) as T
            }
        }
    val workspaceViewModel: WorkspaceViewModel =
        viewModel(
            key = "v1-workspace-projects-files",
            factory = factory,
        )
    val workspaceState by workspaceViewModel.state.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val runtimeState = runtimeStateOf(selectedTarget)

    var selectedWorkspacePath by rememberSaveable(initialWorkspacePath) {
        mutableStateOf(initialWorkspacePath.orEmpty())
    }
    val workspaceOptions =
        remember(workspaceState.workspaces, initialWorkspacePath) {
            val base = workspaceState.workspaces
            val normalizedInitial =
                initialWorkspacePath?.takeIf { it.isNotBlank() }?.let(WorkspaceFolders::normalize)
            if (normalizedInitial != null && base.none { it.path == normalizedInitial }) {
                listOf(
                    WorkspaceRef(
                        id = normalizedInitial,
                        name = WorkspaceFolders.displayName(normalizedInitial),
                        path = normalizedInitial,
                    ),
                ) + base
            } else {
                base
            }
        }
    val workspace =
        remember(workspaceOptions, selectedWorkspacePath, workspaceState.defaultWorkspacePath) {
            val selectedPath = selectedWorkspacePath.takeIf { it.isNotBlank() }
            workspaceOptions.firstOrNull { it.path == selectedPath }
                ?: workspaceOptions.firstOrNull { it.path == workspaceState.defaultWorkspacePath }
                ?: workspaceOptions.firstOrNull()
        }

    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var filePreview by remember { mutableStateOf<WorkspaceFilePreviewRequest?>(null) }
    var deliverablePreview by remember { mutableStateOf<DeliverableEntry?>(null) }

    val pendingFilePreview = filePreview
    val pendingDeliverablePreview = deliverablePreview
    if (pendingDeliverablePreview != null) {
        V1ArtifactPreviewScreen(
            app = app,
            entry = pendingDeliverablePreview,
            workspaces = workspaceState.workspaces,
            onBack = { deliverablePreview = null },
        )
    } else if (pendingFilePreview != null) {
        V1WorkspaceFilePreviewScreen(
            request = pendingFilePreview,
            onBack = { filePreview = null },
        )
    } else {
        V1FilesScreen(
            app = app,
            workspaceState = workspaceState,
            workspaceOptions = workspaceOptions,
            workspace = workspace,
            selectedTarget = selectedTarget,
            runtimeState = runtimeState,
            activeTab = activeTab,
            onTabChange = { activeTab = it },
            onSelectWorkspace = { option -> selectedWorkspacePath = option.path },
            onBack = onBack,
            onOpenTerminal = onOpenTerminal,
            onOpenFile = { request -> filePreview = request },
            onOpenDeliverable = { entry -> deliverablePreview = entry },
        )
    }
}

@Composable
private fun runtimeStateOf(target: RuntimeTarget?): RuntimeState? =
    if (target == null) {
        null
    } else {
        target.state.collectAsState().value
    }

@Composable
private fun V1FilesScreen(
    app: AndCodeApplication,
    workspaceState: WorkspaceUiState,
    workspaceOptions: List<WorkspaceRef>,
    workspace: WorkspaceRef?,
    selectedTarget: RuntimeTarget?,
    runtimeState: RuntimeState?,
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    onSelectWorkspace: (WorkspaceRef) -> Unit,
    onBack: () -> Unit,
    onOpenTerminal: (String) -> Unit,
    onOpenFile: (WorkspaceFilePreviewRequest) -> Unit,
    onOpenDeliverable: (DeliverableEntry) -> Unit,
) {
    val colors = MCode.colors
    BackHandler(onBack = onBack)

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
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
                    text = "文件与交付",
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                )
                Text(
                    text =
                        listOf(
                            runtimeHeaderLabel(selectedTarget, runtimeState, workspaceState.localStatus),
                            workspace?.path ?: "未选择工作区",
                        ).joinToString(" · "),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MFloatingIconButton(
                icon = Icons.Rounded.Terminal,
                contentDescription = "打开终端",
                onClick = { workspace?.let { onOpenTerminal(it.path) } },
                enabled = workspace != null,
            )
        }

        if (workspaceOptions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "工作区",
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 20.dp),
                )
                Spacer(Modifier.width(8.dp))
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(end = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(workspaceOptions, key = { it.path }) { option ->
                        MPillButton(
                            text = option.name,
                            selected = option.path == workspace?.path,
                            onClick = { onSelectWorkspace(option) },
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MPillButton(
                text = "工作区文件",
                selected = activeTab == 0,
                onClick = { onTabChange(0) },
                modifier = Modifier.weight(1f),
            )
            MPillButton(
                text = "交付记录",
                selected = activeTab == 1,
                onClick = { onTabChange(1) },
                modifier = Modifier.weight(1f),
            )
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (activeTab == 0) {
                when {
                    workspace == null ->
                        MEmptyState(
                            icon = Icons.Rounded.FolderOpen,
                            title = "没有可用的工作区",
                            body = "请先在「项目」中添加项目，或选择一个能提供工作区的运行时。",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    selectedTarget == null ->
                        MEmptyState(
                            icon = Icons.Rounded.WarningAmber,
                            title = "未连接运行时",
                            body = "请先在「项目」中选择一个可用的运行时目标。",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    else ->
                        V1WorkspaceFilesTab(
                            runtime = selectedTarget,
                            workspace = workspace,
                            onOpenFile = onOpenFile,
                        )
                }
            } else {
                V1DeliverablesTab(
                    app = app,
                    selectedRuntimeId = selectedTarget?.id,
                    workspacePath = workspace?.path,
                    workspaces = workspaceState.workspaces,
                    onOpenEntry = onOpenDeliverable,
                )
            }
        }
    }
}
