package com.movn.mcode.v1.more.projects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.v1.bots.group.BotGroupService
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.connection.ConnectionProfile
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel
import com.yugahashimoto.andcode.runtime.WorkspaceRef

private data class ProjectDeletionTarget(
    val workspace: WorkspaceRef,
    val deleteFiles: Boolean,
)

private fun deletionSuccessMessage(
    base: String,
    summary: ProjectDeletionSummary?,
): String {
    if (summary == null) return base
    val deleted =
        buildList {
            if (summary.sessionsDeleted > 0) add("${summary.sessionsDeleted} 个对话")
            if (summary.botsDeleted > 0) add("${summary.botsDeleted} 个 Bot")
        }
    val groups =
        if (summary.groupsAffected > 0) {
            "，已从 ${summary.groupsAffected} 个群聊中移除相关 Bot"
        } else {
            ""
        }
    return if (deleted.isEmpty()) base + groups else "$base，同时删除 ${deleted.joinToString("、")}$groups"
}

@Composable
fun V1ProjectsRoute(
    app: AndCodeApplication,
    workspaceViewModel: WorkspaceViewModel,
    botGroupService: BotGroupService? = null,
    addImmediately: Boolean = false,
    onBack: () -> Unit,
    onOpenChat: (workspacePath: String?) -> Unit = {},
    onOpenFiles: (workspacePath: String) -> Unit = {},
    onOpenTerminal: (workspacePath: String) -> Unit = {},
    onOpenGit: (workspacePath: String) -> Unit = {},
    onProjectSessionsDeleted: (Set<String>) -> Unit = {},
    onProjectBotsDeleted: (Set<String>) -> Unit = {},
) {
    val workspaceState by workspaceViewModel.state.collectAsState()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val requestDeviceStorage = rememberDeviceStorageRequester {
        workspaceViewModel.onDeviceStorageAccessChanged()
    }

    var feedback by remember { mutableStateOf<ProjectFeedback?>(null) }
    var deletionTarget by remember { mutableStateOf<ProjectDeletionTarget?>(null) }
    var deletionSummary by remember { mutableStateOf<ProjectDeletionSummary?>(null) }
    var deleteConnectionTarget by remember { mutableStateOf<ConnectionProfile?>(null) }

    LaunchedEffect(deletionTarget, workspaceState.workspaces, workspaceState.folders) {
        val pending = deletionTarget ?: return@LaunchedEffect
        val target = pending.workspace
        val deleting = target.path in workspaceState.folders.deleting
        val failed = target.path in workspaceState.folders.failed
        if (!deleting && !failed && workspaceState.workspaces.none { it.path == target.path }) {
            val summary = deletionSummary
            val base =
                if (pending.deleteFiles) {
                    "已删除文件夹「${target.name}」"
                } else {
                    "已删除项目「${target.name}」"
                }
            feedback =
                if (summary != null && summary.sessionsFailed > 0) {
                    ProjectFeedback(
                        MBannerTone.ERROR,
                        "$base，但有 ${summary.sessionsFailed} 个对话未能从运行时删除，请稍后重试",
                    )
                } else {
                    ProjectFeedback(MBannerTone.SUCCESS, deletionSuccessMessage(base, summary))
                }
            deletionTarget = null
            deletionSummary = null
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
            onRequestRemoveProject = {
                deletionSummary = null
                deletionTarget = ProjectDeletionTarget(it, deleteFiles = false)
            },
            onRequestDeleteFiles = {
                deletionSummary = null
                deletionTarget = ProjectDeletionTarget(it, deleteFiles = true)
            },
            onSelectConnection = { profile ->
                workspaceViewModel.selectRuntime(profile.id)
                feedback = ProjectFeedback(MBannerTone.INFO, "正在切换到远程连接「${connectionProfileTitle(profile)}」")
            },
            onRequestDeleteConnection = { deleteConnectionTarget = it },
        )

        deletionTarget?.let { pending ->
            val workspace = pending.workspace
            val isDeleting = workspace.path in workspaceState.folders.deleting
            val deleteFailed = workspace.path in workspaceState.folders.failed
            V1ConfirmDialog(
                title =
                    when {
                        deleteFailed -> "删除失败"
                        pending.deleteFiles -> "删除工作区文件"
                        else -> "删除项目"
                    },
                body =
                    when {
                        deleteFailed ->
                            "无法删除工作区文件夹「${workspace.name}」（${workspace.path}）。请检查存储空间或权限后重试。"
                        pending.deleteFiles ->
                            "将永久删除工作区文件夹「${workspace.name}」及其全部内容：\n${workspace.path}\n\n" +
                                "删除项目会同时永久删除其中涉及的全部对话和 Bot，这些 Bot 也会从所有群聊中自动移除。" +
                                "此操作无法撤销，请再次确认。"
                        else ->
                            "将从项目列表中删除「${workspace.name}」：\n${workspace.path}\n\n" +
                                "删除项目会同时永久删除其中涉及的全部对话和 Bot，这些 Bot 也会从所有群聊中自动移除。" +
                                "设备上的文件夹文件不会被删除。此操作无法撤销，请再次确认。"
                    },
                confirmLabel =
                    when {
                        deleteFailed -> "重试"
                        pending.deleteFiles -> "确认永久删除"
                        else -> "确认删除"
                    },
                onConfirm = {
                    if (!isDeleting) {
                        val knownProjects = workspaceState.workspaces
                        val nestedProjects =
                            if (pending.deleteFiles) {
                                knownProjects.filter { project ->
                                    project.path != workspace.path &&
                                        ProjectDeletionRules.isSameOrDescendant(project.path, workspace.path)
                                }
                            } else {
                                emptyList()
                            }
                        deletionSummary = null
                        workspaceViewModel.deleteProject(
                            serverPath = workspace.path,
                            deleteFiles = pending.deleteFiles,
                            cleanup = {
                                nestedProjects.forEach { nested ->
                                    workspaceViewModel.removeProject(nested.path)
                                }
                                deletionSummary =
                                    deleteProjectContent(
                                        app = app,
                                        botGroupService = botGroupService,
                                        target = workspace,
                                        knownProjects = knownProjects,
                                        includeNestedProjects = pending.deleteFiles,
                                        onSessionsDeleted = onProjectSessionsDeleted,
                                        onBotsDeleted = onProjectBotsDeleted,
                                    )
                            },
                        )
                    }
                },
                onDismiss = {
                    if (!isDeleting) {
                        workspaceViewModel.dismissDeleteFailure(workspace.path)
                        deletionTarget = null
                        deletionSummary = null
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
