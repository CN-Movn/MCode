package com.movn.mcode.v1.more.projects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import java.io.File

@Composable
fun V1ProjectsRoute(
    app: AndCodeApplication,
    addImmediately: Boolean = false,
    onBack: () -> Unit,
    onOpenChat: (workspacePath: String?) -> Unit = {},
    onOpenFiles: (workspacePath: String) -> Unit = {},
    onOpenTerminal: (workspacePath: String) -> Unit = {},
    onOpenGit: (workspacePath: String) -> Unit = {},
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
                        settings = app.settings,
                        workspaceHostDir = File(app.filesDir, "runtime/workspace"),
                    ) as T
            }
        }
    val workspaceViewModel: WorkspaceViewModel =
        viewModel(
            key = "v1-workspace-projects-files",
            factory = factory,
        )
    val workspaceState by workspaceViewModel.state.collectAsState()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val requestDeviceStorage = rememberDeviceStorageRequester {
        workspaceViewModel.onDeviceStorageAccessChanged()
    }

    var feedback by remember { mutableStateOf<ProjectFeedback?>(null) }
    var removeTarget by remember { mutableStateOf<WorkspaceRef?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkspaceRef?>(null) }
    var deleteConnectionTarget by remember { mutableStateOf<ConnectionProfile?>(null) }

    LaunchedEffect(deleteTarget, workspaceState.workspaces, workspaceState.folders) {
        val target = deleteTarget ?: return@LaunchedEffect
        val deleting = target.path in workspaceState.folders.deleting
        val failed = target.path in workspaceState.folders.failed
        if (!deleting && !failed && workspaceState.workspaces.none { it.path == target.path }) {
            feedback = ProjectFeedback(MBannerTone.SUCCESS, "已删除文件夹「${target.name}」")
            deleteTarget = null
        }
    }

    LaunchedEffect(addImmediately) {
        if (addImmediately && !workspaceState.folderPicker.visible) workspaceViewModel.openFolderPicker()
    }
    var lastPicker by remember { mutableStateOf(workspaceState.folderPicker) }
    val current = workspaceState.folderPicker
    if (current.visible) androidx.compose.runtime.SideEffect { lastPicker = current }
    val picker = if (addImmediately && !current.visible) lastPicker else current
    if (picker.visible || addImmediately) {
        V1FolderPickerScreen(
            picker = picker,
            onOpenChild = workspaceViewModel::browseFolderInto,
            onUp = workspaceViewModel::browseFolderUp,
            onRefresh = { workspaceViewModel.browseFolder(picker.path) },
            onConfirm = {
                val confirmed = workspaceViewModel.confirmFolderPicker()
                feedback =
                    if (confirmed != null) {
                        if (addImmediately) onBack()
                        val name = formatWorkspaceName(confirmed)
                        ProjectFeedback(
                            tone = MBannerTone.SUCCESS,
                            message =
                                if (picker.setAsDefault) {
                                    "已将「$name」设为默认工作区"
                                } else {
                                    "已添加工作区「$name」"
                                },
                        )
                    } else {
                        ProjectFeedback(MBannerTone.ERROR, "无法选择该文件夹")
                    }
            },
            onDismiss = {
                workspaceViewModel.dismissFolderPicker()
                // The add-project destination opened directly from the sidebar only hosts the
                // folder picker; cancelling it returns to the previous screen instead of leaving
                // the user on the workspace management page.
                if (addImmediately) onBack()
            },
            onOpenDeviceStorage = { workspaceViewModel.browseFolder(WorkspaceFolders.DEVICE_STORAGE_PATH) },
            onDeviceStorageAccessChanged = workspaceViewModel::onDeviceStorageAccessChanged,
        )
    } else {
        V1ProjectsScreen(
            state = workspaceState,
            targets = targets,
            selectedTarget = selectedTarget,
            feedback = feedback,
            onDismissFeedback = { feedback = null },
            onBack = onBack,
            onRefresh = {
                feedback = null
                workspaceViewModel.refresh()
            },
            onSelectRuntime = workspaceViewModel::selectRuntime,
            onOpenChat = onOpenChat,
            onOpenFiles = onOpenFiles,
            onOpenTerminal = onOpenTerminal,
            onOpenGit = onOpenGit,
            onSetDefault = { workspace ->
                val result = workspaceViewModel.setDefaultWorkspace(workspace.path)
                feedback =
                    if (result != null) {
                        ProjectFeedback(MBannerTone.SUCCESS, "已将「${workspace.name}」设为默认工作区")
                    } else {
                        ProjectFeedback(MBannerTone.ERROR, "无法将「${workspace.name}」设为默认工作区")
                    }
            },
            onAddProject = {
                feedback = null
                workspaceViewModel.openFolderPicker()
            },
            onChangeDefaultWorkspace = {
                feedback = null
                workspaceViewModel.openDefaultWorkspacePicker()
            },
            onRequestStorageAccess = {
                feedback = null
                requestDeviceStorage()
            },
            onRequestRemoveProject = { removeTarget = it },
            onRequestDeleteFiles = { deleteTarget = it },
            onSelectConnection = { profile ->
                workspaceViewModel.selectRuntime(profile.id)
                feedback = ProjectFeedback(MBannerTone.INFO, "正在切换到远程连接「${connectionProfileTitle(profile)}」")
            },
            onRequestDeleteConnection = { deleteConnectionTarget = it },
        )

        removeTarget?.let { workspace ->
            V1ConfirmDialog(
                title = "移除工作区",
                body = "从工作区列表移除「${workspace.name}」？不会删除设备上的任何文件。",
                confirmLabel = "移除",
                onConfirm = {
                    removeTarget = null
                    workspaceViewModel.removeProject(workspace.path)
                    feedback = ProjectFeedback(MBannerTone.SUCCESS, "已从工作区列表移除「${workspace.name}」")
                },
                onDismiss = { removeTarget = null },
            )
        }

        deleteTarget?.let { workspace ->
            val isDeleting = workspace.path in workspaceState.folders.deleting
            val deleteFailed = workspace.path in workspaceState.folders.failed
            V1ConfirmDialog(
                title = if (deleteFailed) "删除失败" else "删除工作区文件",
                body =
                    if (deleteFailed) {
                        "无法删除工作区文件夹「${workspace.name}」（${workspace.path}）。请检查存储空间或权限后重试。"
                    } else {
                        "将永久删除设备上的工作区文件夹及其全部内容：\n${workspace.path}\n此操作无法撤销。"
                    },
                confirmLabel = if (deleteFailed) "重试" else "永久删除",
                onConfirm = { workspaceViewModel.deleteProjectFiles(workspace.path) },
                onDismiss = {
                    if (!isDeleting) {
                        workspaceViewModel.dismissDeleteFailure(workspace.path)
                        deleteTarget = null
                    }
                },
                dismissLabel = if (isDeleting) null else "取消",
                confirmEnabled = !isDeleting,
                destructive = true,
                busy = isDeleting,
            )
        }

        deleteConnectionTarget?.let { profile ->
            V1ConfirmDialog(
                title = "删除远程连接",
                body = "删除远程连接「${connectionProfileTitle(profile)}」（${profile.baseUrl}）？不会删除远程设备上的文件，但会从本机移除该连接配置。",
                confirmLabel = "删除",
                onConfirm = {
                    deleteConnectionTarget = null
                    workspaceViewModel.deleteConnection(profile.id)
                    feedback = ProjectFeedback(MBannerTone.SUCCESS, "已删除远程连接「${connectionProfileTitle(profile)}」")
                },
                onDismiss = { deleteConnectionTarget = null },
                destructive = true,
            )
        }
    }
}
