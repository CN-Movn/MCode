package com.movn.mcode.v1.more.environment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.components.AgentBrandIcon
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.workspace.LocalRuntimeManagementUiState
import com.yugahashimoto.andcode.feature.workspace.LocalRuntimeManagementViewModel
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnostics
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnosticsCollector
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeOperationResult
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeUpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun V1EnvironmentRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSetupGuide: (() -> Unit)? = null,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1EnvironmentContent(app = app, onBack = onBack, onOpenSetupGuide = onOpenSetupGuide)
    }
}

@Composable
private fun V1EnvironmentContent(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSetupGuide: (() -> Unit)? = null,
) {
    val managementViewModel: LocalRuntimeManagementViewModel =
        viewModel(
            key = "v1-local-runtime-management",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        LocalRuntimeManagementViewModel(
                            runtimeState = app.localRuntimeManager.state,
                            lastOperationState = app.localRuntimeManager.lastOperation,
                            diagnosticsProvider = { force, onProgress ->
                                withContext(Dispatchers.IO) {
                                    app.localRuntimeDiagnosticsCollector.collectForScreen(force, onProgress)
                                }
                            },
                            repairAction = app.localRuntimeController::reinstall,
                            installFullDevelopmentToolsAction = app.localRuntimeController::installFullDevelopmentTools,
                            runtimeEnvironmentInstalledProvider = app.localRuntimeManager::runtimeEnvironmentInstalled,
                            fullDevelopmentToolsInstalledProvider = app.localRuntimeManager::fullDevelopmentToolsInstalled,
                            deleteAction = app.localRuntimeController::delete,
                            getString = { app.getString(it) },
                        ) as T
                },
        )
    val state by managementViewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val colors = MCode.colors

    var updateCheck by remember { mutableStateOf<LocalRuntimeUpdateCheck?>(null) }
    var updateCheckError by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var rollbackVersion by remember { mutableStateOf<String?>(null) }
    var rollbackChecked by remember { mutableStateOf(false) }
    var restarting by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    var localActionError by remember { mutableStateOf<String?>(null) }
    var localActionNotice by remember { mutableStateOf<String?>(null) }
    var deleteCompletedNotice by remember { mutableStateOf(false) }
    var showUpdateConfirm by remember { mutableStateOf(false) }
    var showRollbackConfirm by remember { mutableStateOf(false) }

    val status = state.runtimeStatus
    val rollbackKey =
        when (status) {
            is LocalRuntimeStatus.Ready -> "ready:${status.version}"
            is LocalRuntimeStatus.Broken -> "broken"
            LocalRuntimeStatus.NotInstalled -> "not_installed"
            is LocalRuntimeStatus.UnsupportedAbi -> "unsupported"
            is LocalRuntimeStatus.Installing -> "installing"
            is LocalRuntimeStatus.Updating -> "updating"
        }
    val metadataState by produceState(V1InstalledMetadata(), rollbackKey, state.isDeleting) {
        val metadata =
            withContext(Dispatchers.IO) {
                runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
            }
        value = V1InstalledMetadata(loaded = true, metadata = metadata)
    }

    LaunchedEffect(rollbackKey) {
        rollbackChecked = false
        if (status !is LocalRuntimeStatus.NotInstalled) deleteCompletedNotice = false
        if (status !is LocalRuntimeStatus.Ready) {
            updateCheck = null
            updateCheckError = null
            showUpdateConfirm = false
            showRollbackConfirm = false
        }
        rollbackVersion = runCatching { app.localRuntimeManager.rollbackVersion() }.getOrNull()
        rollbackChecked = true
    }

    LaunchedEffect(state.deleteCompleted) {
        if (state.deleteCompleted) {
            managementViewModel.consumeDeleteCompleted()
            deleteCompletedNotice = true
            localActionError = null
            managementViewModel.refresh()
            rollbackVersion = runCatching { app.localRuntimeManager.rollbackVersion() }.getOrNull()
            rollbackChecked = true
        }
    }

    val busyOperation =
        status is LocalRuntimeStatus.Installing || status is LocalRuntimeStatus.Updating
    val actionsEnabled =
        !busyOperation &&
            !state.isDeleting &&
            !state.isLoading &&
            !restarting &&
            !stopping

    val onRefresh: () -> Unit = {
        localActionError = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { app.localRuntimeManager.status() } }
            managementViewModel.refresh()
            rollbackVersion = runCatching { app.localRuntimeManager.rollbackVersion() }.getOrNull()
            rollbackChecked = true
        }
    }

    val onCheckUpdate: () -> Unit = {
        if (!isCheckingUpdate) {
            isCheckingUpdate = true
            updateCheckError = null
            updateCheck = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { app.localRuntimeManager.checkForUpdate() }
                }
                    .onFailure { error ->
                        updateCheckError = error.message?.takeIf(String::isNotBlank) ?: "检查更新失败"
                    }
                    .onSuccess { result ->
                        result
                            .onSuccess { updateCheck = it }
                            .onFailure { error ->
                                updateCheckError =
                                    error.message?.takeIf(String::isNotBlank) ?: "检查更新失败"
                            }
                    }
                isCheckingUpdate = false
            }
        }
    }

    val onRequestUpdate: () -> Unit = {
        if (updateCheck is LocalRuntimeUpdateCheck.Available) {
            showUpdateConfirm = true
        }
    }

    val onRequestRollback: () -> Unit = {
        if (!rollbackVersion.isNullOrBlank()) {
            showRollbackConfirm = true
        }
    }

    val restartRuntime: () -> Unit = {
        if (!restarting && !stopping) {
            restarting = true
            localActionError = null
            localActionNotice = null
            scope.launch {
                runCatching { app.localRuntimeManager.restart() }
                    .onFailure { error ->
                        localActionError =
                            error.message?.takeIf(String::isNotBlank) ?: "重启运行环境失败"
                    }
                    .onSuccess { result ->
                        result
                            .onSuccess { localActionNotice = "运行环境已重置为就绪状态。" }
                            .onFailure { error ->
                                localActionError =
                                    error.message?.takeIf(String::isNotBlank) ?: "重启运行环境失败"
                            }
                    }
                restarting = false
                managementViewModel.refresh()
                rollbackVersion = runCatching { app.localRuntimeManager.rollbackVersion() }.getOrNull()
            }
        }
    }

    val stopRuntime: () -> Unit = {
        if (!stopping && !restarting) {
            stopping = true
            localActionError = null
            localActionNotice = null
            scope.launch {
                runCatching { app.localRuntimeManager.stop() }
                    .onFailure { error ->
                        localActionError =
                            error.message?.takeIf(String::isNotBlank) ?: "停止进程失败"
                    }
                    .onSuccess { result ->
                        result
                            .onSuccess { localActionNotice = "已停止当前 OpenCode 进程。" }
                            .onFailure { error ->
                                localActionError =
                                    error.message?.takeIf(String::isNotBlank) ?: "停止进程失败"
                            }
                    }
                stopping = false
                managementViewModel.refresh()
            }
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            V1TopBar(
                title = "环境与 Linux",
                subtitle = "本地 Linux 运行环境与 OpenCode",
                onBack = onBack,
                onRefresh = onRefresh,
                refreshing = state.isLoading || busyOperation || state.isDeleting,
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = MCode.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(MCode.spacing.cardGap),
            ) {
                if (deleteCompletedNotice) {
                    MInlineBanner(
                        text = "运行环境、缓存、日志和应用内本地工作区已清除。PC 连接配置保持不变。",
                        title = "运行环境已删除",
                        tone = MBannerTone.SUCCESS,
                        actionLabel = "知道了",
                        onAction = { deleteCompletedNotice = false },
                    )
                }
                state.error?.let { error ->
                    MInlineBanner(
                        text = error,
                        title = "操作失败",
                        tone = MBannerTone.ERROR,
                    )
                }
                localActionError?.let { error ->
                    MInlineBanner(
                        text = error,
                        title = "操作失败",
                        tone = MBannerTone.ERROR,
                        actionLabel = "关闭",
                        onAction = { localActionError = null },
                    )
                }
                localActionNotice?.let { notice ->
                    MInlineBanner(
                        text = notice,
                        title = "完成",
                        tone = MBannerTone.SUCCESS,
                        actionLabel = "关闭",
                        onAction = { localActionNotice = null },
                    )
                }
                if (state.isDeleting) {
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("正在删除运行环境", style = MCode.typography.bodyStrong, color = colors.textPrimary)
                                Text(
                                    "正在删除已安装环境、缓存、日志和本地工作区，请稍候…",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                RuntimeStatusCard(status = status)

                onOpenSetupGuide?.let { openGuide ->
                    MPillButton(
                        text = "重新运行设置引导",
                        onClick = openGuide,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.lastOperation?.let { operation ->
                    V1OperationResultCard(operation)
                }

                V1DiagnosticsCard(
                    state = state,
                    updateCheck = updateCheck,
                )

                V1ToolsCard(state = state)

                if (state.runtimeEnvironmentInstalled) {
                    val toolsInstalled =
                        state.fullDevelopmentToolsInstalled ||
                            metadataState.metadata?.hasFullDevelopmentTools() == true
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(MCode.spacing.xs),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("完整开发工具", style = MCode.typography.title3, color = colors.textPrimary)
                                    Text(
                                        "可选的语言运行时、编译器、构建工具和实用程序，需要额外下载并占用更多存储空间。",
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                    )
                                }
                                if (toolsInstalled) {
                                    MBadge(
                                        text = "已安装",
                                        tint = colors.success,
                                        container = colors.successSoft,
                                    )
                                }
                            }
                            if (toolsInstalled) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.success,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(MCode.spacing.xs))
                                    Text(
                                        "完整开发工具已安装。",
                                        style = MCode.typography.footnote,
                                        color = colors.textPrimary,
                                    )
                                }
                            } else {
                                MPrimaryButton(
                                    text = "安装完整开发工具",
                                    leadingIcon = Icons.Rounded.Download,
                                    onClick = managementViewModel::installFullDevelopmentTools,
                                    enabled = actionsEnabled,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                if (status is LocalRuntimeStatus.Ready) {
                    V1UpdateCard(
                        currentVersion = status.version,
                        diagnostics = state.diagnostics,
                        updateCheck = updateCheck,
                        updateCheckError = updateCheckError,
                        isCheckingUpdate = isCheckingUpdate,
                        rollbackVersion = rollbackVersion,
                        rollbackChecked = rollbackChecked,
                        actionsEnabled = actionsEnabled,
                        onCheckUpdate = onCheckUpdate,
                        onRequestUpdate = onRequestUpdate,
                        onRequestRollback = onRequestRollback,
                    )
                }

                V1MetadataCard(app = app, metadataState = metadataState, status = status)

                V1ManagementCard(
                    state = state,
                    status = status,
                    actionsEnabled = actionsEnabled,
                    restarting = restarting,
                    stopping = stopping,
                    onRestart = restartRuntime,
                    onStop = stopRuntime,
                    onRepair = managementViewModel::repair,
                    onRequestDelete = managementViewModel::requestDelete,
                    onInstallLocalRuntime = {
                        localActionError = null
                        runCatching {
                            app.localRuntimeController.installAndStart(agents = setOf(LocalAgent.OPEN_CODE))
                        }.onFailure { error ->
                            localActionError =
                                error.message?.takeIf(String::isNotBlank) ?: "无法启动安装"
                        }
                    },
                )

                Spacer(Modifier.height(MCode.spacing.xl))
            }
        }

        if (state.showDeleteConfirmation) {
            V1Dialog(onDismiss = managementViewModel::dismissDelete) {
                Text("删除运行环境？", style = MCode.typography.title2, color = colors.textPrimary)
                MInlineBanner(
                    text = "已安装的智能体、Linux 环境、缓存、日志和应用内本地工作区都将被删除。PC 连接配置会保留。",
                    title = "此操作不可撤销",
                    tone = MBannerTone.WARNING,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = managementViewModel::dismissDelete,
                        modifier = Modifier.weight(1f),
                    )
                    V1DangerSolidButton(
                        text = "彻底删除",
                        onClick = managementViewModel::confirmDelete,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val availableUpdate = updateCheck as? LocalRuntimeUpdateCheck.Available
        if (showUpdateConfirm && availableUpdate != null) {
            V1Dialog(onDismiss = { showUpdateConfirm = false }) {
                Text("更新运行环境？", style = MCode.typography.title2, color = colors.textPrimary)
                Text(
                    "将停止当前 OpenCode 进程，并从 ${availableUpdate.currentVersion} 更新到 ${availableUpdate.release.version}。若更新失败，运行环境会自动回滚。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                Text(
                    "下载大小约 ${formatBytes(availableUpdate.release.asset.sizeBytes)}，至少需要 ${formatBytes(availableUpdate.release.asset.requiredFreeBytes)} 可用空间。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = { showUpdateConfirm = false },
                        modifier = Modifier.weight(1f),
                    )
                    MPrimaryButton(
                        text = "立即更新",
                        onClick = {
                            showUpdateConfirm = false
                            updateCheck = null
                            updateCheckError = null
                            runCatching { app.localRuntimeController.update() }
                                .onFailure { error ->
                                    localActionError =
                                        error.message?.takeIf(String::isNotBlank) ?: "无法启动更新"
                                }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val rollbackTarget = rollbackVersion
        if (showRollbackConfirm && !rollbackTarget.isNullOrBlank()) {
            val currentVersion = (status as? LocalRuntimeStatus.Ready)?.version ?: "当前版本"
            V1Dialog(onDismiss = { showRollbackConfirm = false }) {
                Text("回滚运行环境？", style = MCode.typography.title2, color = colors.textPrimary)
                Text(
                    "将停止当前 OpenCode 进程，并从 $currentVersion 回滚到 $rollbackTarget。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = { showRollbackConfirm = false },
                        modifier = Modifier.weight(1f),
                    )
                    MPrimaryButton(
                        text = "立即回滚",
                        onClick = {
                            showRollbackConfirm = false
                            runCatching { app.localRuntimeController.rollback() }
                                .onFailure { error ->
                                    localActionError =
                                        error.message?.takeIf(String::isNotBlank) ?: "无法启动回滚"
                                }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun V1TopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    refreshing: Boolean,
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
        Spacer(Modifier.width(MCode.spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MCode.typography.title2, color = colors.textPrimary)
            Text(subtitle, style = MCode.typography.footnote, color = colors.textSecondary)
        }
        MFloatingIconButton(
            icon = Icons.Rounded.Refresh,
            contentDescription = "刷新状态与诊断",
            onClick = onRefresh,
            enabled = !refreshing,
        )
    }
}

@Composable
private fun RuntimeStatusCard(status: LocalRuntimeStatus) {
    val colors = MCode.colors
    val style = runtimeStatusStyle(status)
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("运行状态", style = MCode.typography.title3, color = colors.textPrimary)
                    Text(
                        "Android 本地 Linux 环境",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                MBadge(text = style.label, tint = style.tint, container = style.container)
            }
            when (status) {
                LocalRuntimeStatus.NotInstalled -> {
                    Text(
                        "尚未安装运行环境。安装后可在此查看版本、更新、修复并管理存储占用。",
                        style = MCode.typography.body,
                        color = colors.textPrimary,
                    )
                }
                is LocalRuntimeStatus.Installing -> {
                    val agentLabel = status.agent?.let(::localAgentLabel)
                    Text(
                        if (agentLabel != null) {
                            "正在安装 $agentLabel：${status.step}"
                        } else {
                            "正在准备 Linux 环境：${status.step}"
                        },
                        style = MCode.typography.body,
                        color = colors.textPrimary,
                    )
                    V1ProgressDetail(progress = status.progress)
                }
                is LocalRuntimeStatus.Updating -> {
                    Text(
                        "正在更新 OpenCode：${status.currentVersion} → ${status.targetVersion}",
                        style = MCode.typography.body,
                        color = colors.textPrimary,
                    )
                    Text(status.step, style = MCode.typography.footnote, color = colors.textSecondary)
                    V1ProgressDetail(progress = status.progress)
                }
                is LocalRuntimeStatus.Ready -> {
                    Text(
                        "OpenCode ${status.version} 已就绪，对话时会按需启动运行进程。",
                        style = MCode.typography.body,
                        color = colors.textPrimary,
                    )
                }
                is LocalRuntimeStatus.Broken -> {
                    MInlineBanner(
                        text = status.reason,
                        title = "运行环境异常",
                        tone = MBannerTone.WARNING,
                    )
                    Text(
                        "可尝试“修复并重新安装”，或删除运行环境后重新安装。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                is LocalRuntimeStatus.UnsupportedAbi -> {
                    MInlineBanner(
                        text = "当前设备 ABI 为 ${status.abi}，无法安装或运行此 Linux 环境。",
                        title = "设备不受支持",
                        tone = MBannerTone.ERROR,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1ProgressDetail(progress: Float?) {
    val colors = MCode.colors
    if (progress != null) {
        val clamped = progress.coerceIn(0f, 1f)
        val percent = (clamped * 100).toInt()
        MProgressBar(
            fraction = clamped,
            tone = MProgressTone.ACCENT,
            contentDescription = "进度 $percent%",
        )
        Text(
            text = "$percent%",
            style = MCode.typography.caption,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = colors.accent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(MCode.spacing.xs))
            Text(
                "进度暂不可用，正在处理…",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun V1OperationResultCard(result: LocalRuntimeOperationResult) {
    val colors = MCode.colors
    val presentation = operationPresentation(result)
    MCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
        ) {
            MIconTile(
                icon = presentation.icon,
                tint = presentation.tint,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("最近操作", style = MCode.typography.caption, color = colors.textTertiary)
                Text(presentation.title, style = MCode.typography.subhead, color = colors.textPrimary)
                Text(presentation.detail, style = MCode.typography.footnote, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun V1DiagnosticsCard(
    state: LocalRuntimeManagementUiState,
    updateCheck: LocalRuntimeUpdateCheck?,
) {
    val colors = MCode.colors
    val diagnostics = state.diagnostics
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("运行环境诊断", style = MCode.typography.title3, color = colors.textPrimary)
                    Text(
                        "来自本机实测结果与存储空间信息",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                }
            }
            if (diagnostics == null) {
                Text(
                    if (state.isLoading) {
                        "正在读取运行环境诊断…"
                    } else {
                        "暂无诊断信息，请点击右上角刷新重试。"
                    },
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            } else {
                V1MetricRow("OpenCode 版本", diagnostics.version ?: "不可用")
                V1MetricRow("设备 ABI", diagnostics.abi)
                if (diagnostics.storageScanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "运行环境占用",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(MCode.spacing.xs))
                        Text(
                            "扫描中…",
                            style = MCode.typography.footnote,
                            color = colors.textPrimary,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    V1MetricRow("运行环境占用", formatBytes(diagnostics.runtimeBytes))
                }
                V1MetricRow("设备可用空间", formatBytes(diagnostics.freeBytes))
                val process = diagnostics.process
                if (process != null) {
                    process.pid?.let { V1MetricRow("进程 PID", it.toString()) }
                    process.rssBytes?.let { V1MetricRow("内存占用", formatBytes(it)) }
                    V1MetricRow("运行时长", formatDuration(process.uptimeMillis))
                } else {
                    Text(
                        "当前没有运行中的 OpenCode ACP 进程（按需启动）。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                if (diagnostics.restartCount > 0) {
                    V1MetricRow("进程重启次数", diagnostics.restartCount.toString())
                }
                diagnostics.lastExitCode?.let { V1MetricRow("最近退出码", it.toString()) }
                diagnostics.lastExitAtMillis?.let { V1MetricRow("最近退出时间", formatDateTime(it)) }
                V1MetricRow("诊断采集时间", formatDateTime(diagnostics.collectedAtMillis))

                val availableUpdate = updateCheck as? LocalRuntimeUpdateCheck.Available
                if (availableUpdate != null && !diagnostics.storageScanning) {
                    val required = availableUpdate.release.asset.requiredFreeBytes
                    if (diagnostics.freeBytes < required) {
                        MInlineBanner(
                            text =
                                "当前可用空间 ${formatBytes(diagnostics.freeBytes)}，" +
                                    "低于更新到 ${availableUpdate.release.version} 所需的 ${formatBytes(required)}。",
                            title = "存储空间不足",
                            tone = MBannerTone.WARNING,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1ToolsCard(state: LocalRuntimeManagementUiState) {
    val colors = MCode.colors
    val diagnostics = state.diagnostics
    val definitions = LocalRuntimeDiagnosticsCollector.toolDefinitions(state.fullDevelopmentToolsInstalled)
    val results = diagnostics?.tools.orEmpty().associateBy { it.id }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("运行环境工具", style = MCode.typography.title3, color = colors.textPrimary)
            Text(
                if (state.fullDevelopmentToolsInstalled) {
                    "包含基础工具与完整开发工具检查项"
                } else {
                    "基础工具检查项"
                },
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(MCode.spacing.xxs))
            definitions.forEach { definition ->
                val tool = results[definition.id]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    when {
                        tool != null -> {
                            Icon(
                                imageVector =
                                    if (tool.available) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.ErrorOutline
                                    },
                                contentDescription = if (tool.available) "可用" else "不可用",
                                tint = if (tool.available) colors.success else colors.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        state.isLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(MCode.spacing.xs))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (definition.id == "ca-certificates") "CA 证书" else definition.label,
                            style = MCode.typography.subhead,
                            color = colors.textPrimary,
                        )
                        val detail =
                            when {
                                tool != null -> tool.detail
                                state.isLoading && diagnostics != null -> "检查中…"
                                state.isLoading -> "等待检查…"
                                else -> "未检查"
                            }
                        Text(
                            text = detail,
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1UpdateCard(
    currentVersion: String,
    diagnostics: LocalRuntimeDiagnostics?,
    updateCheck: LocalRuntimeUpdateCheck?,
    updateCheckError: String?,
    isCheckingUpdate: Boolean,
    rollbackVersion: String?,
    rollbackChecked: Boolean,
    actionsEnabled: Boolean,
    onCheckUpdate: () -> Unit,
    onRequestUpdate: () -> Unit,
    onRequestRollback: () -> Unit,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Text("版本更新", style = MCode.typography.title3, color = colors.textPrimary)
            Text(
                "当前 OpenCode 版本：$currentVersion",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
            MPillButton(
                text = if (isCheckingUpdate) "正在检查更新…" else "检查更新",
                onClick = onCheckUpdate,
                enabled = actionsEnabled && !isCheckingUpdate,
                leadingIcon = Icons.Rounded.SystemUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
            if (updateCheckError != null) {
                MInlineBanner(
                    text = updateCheckError,
                    title = "检查更新失败",
                    tone = MBannerTone.ERROR,
                )
            }
            when (updateCheck) {
                is LocalRuntimeUpdateCheck.UpToDate -> {
                    MInlineBanner(
                        text =
                            "当前版本 ${updateCheck.currentVersion}，最新版本 ${updateCheck.latestVersion}。",
                        title = "已是最新版本",
                        tone = MBannerTone.SUCCESS,
                    )
                }
                is LocalRuntimeUpdateCheck.Available -> {
                    val release = updateCheck.release
                    val asset = release.asset
                    val freeBytes = diagnostics?.freeBytes
                    val scanning = diagnostics?.storageScanning == true
                    val insufficient =
                        freeBytes != null && !scanning && freeBytes < asset.requiredFreeBytes
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MCode.radii.md))
                                .background(colors.surfaceMuted)
                                .padding(MCode.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(MCode.spacing.xxs),
                    ) {
                        Text(
                            "发现新版本 ${release.version}",
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                        )
                        Text(
                            "当前版本 ${updateCheck.currentVersion}；下载大小约 ${formatBytes(asset.sizeBytes)}；" +
                                "更新至少需要 ${formatBytes(asset.requiredFreeBytes)} 可用空间。",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                        if (release.releaseNotes.isNotBlank()) {
                            Spacer(Modifier.height(MCode.spacing.xxs))
                            Text("更新说明", style = MCode.typography.caption, color = colors.textSecondary)
                            Text(
                                text = release.releaseNotes.trim().take(800),
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (insufficient) {
                        MInlineBanner(
                            text =
                                "当前可用空间 ${formatBytes(freeBytes ?: 0L)}，" +
                                    "低于更新所需的 ${formatBytes(asset.requiredFreeBytes)}。请先清理设备存储空间。",
                            title = "存储空间不足",
                            tone = MBannerTone.WARNING,
                        )
                    }
                    MPrimaryButton(
                        text = "更新到 ${release.version}",
                        leadingIcon = Icons.Rounded.SystemUpdate,
                        onClick = onRequestUpdate,
                        enabled = actionsEnabled && !insufficient,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                null -> Unit
            }
            if (rollbackChecked) {
                if (!rollbackVersion.isNullOrBlank()) {
                    V1MetricRow("可回滚版本", rollbackVersion)
                    MPillButton(
                        text = "回滚到 $rollbackVersion",
                        onClick = onRequestRollback,
                        enabled = actionsEnabled,
                        leadingIcon = Icons.Rounded.History,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "没有可回滚的历史版本。",
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            } else {
                Text(
                    "正在检查可回滚版本…",
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun V1MetadataCard(
    app: AndCodeApplication,
    metadataState: V1InstalledMetadata,
    status: LocalRuntimeStatus,
) {
    val colors = MCode.colors
    val metadata = metadataState.metadata
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Text("安装信息与路径", style = MCode.typography.title3, color = colors.textPrimary)
            if (metadata == null) {
                Text(
                    text =
                        when {
                            !metadataState.loaded -> "正在读取安装元数据…"
                            status is LocalRuntimeStatus.UnsupportedAbi -> "设备不受支持，未安装运行环境。"
                            else -> "尚未安装运行环境，未找到安装元数据。"
                        },
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            } else {
                V1MetricRow("元数据版本", metadata.version.ifBlank { "未包含 OpenCode" })
                V1MetricRow("运行时版本", metadata.runtimeVersion)
                V1MetricRow(
                    "安装时间",
                    if (metadata.installedAt > 0L) formatDateTime(metadata.installedAt) else "不可用",
                )
                V1MetricRow("元数据 ABI", metadata.abi)
                V1MetricRow(
                    "完整开发工具",
                    if (metadata.hasFullDevelopmentTools()) "已安装" else "未安装",
                )
                if (metadata.has(LocalAgent.ANTIGRAVITY)) {
                    V1MetricRow(
                        "Antigravity 开发工具",
                        if (metadata.fullDebianDevelopmentToolsInstalled) "已安装" else "未安装",
                    )
                }
                Spacer(Modifier.height(MCode.spacing.xxs))
                Text("已安装组件", style = MCode.typography.caption, color = colors.textSecondary)
                LocalAgent.entries.forEach { agent ->
                    val installed = metadata.has(agent)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AgentBrandIcon(
                            agent = agent,
                            contentDescription = null,
                            size = 18.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            localAgentLabel(agent),
                            style = MCode.typography.footnote,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        MBadge(
                            text = if (installed) "已安装" else "未安装",
                            tint = if (installed) colors.success else colors.textTertiary,
                            container = if (installed) colors.successSoft else colors.surfaceStrong,
                        )
                    }
                }
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = MCode.spacing.xs)
                        .height(1.dp)
                        .background(colors.divider),
            )
            Text("存储路径", style = MCode.typography.caption, color = colors.textSecondary)
            V1PathRow("运行环境目录", File(app.filesDir, "runtime").absolutePath)
            V1PathRow("工作区目录", File(app.filesDir, "runtime/workspace").absolutePath)
        }
    }
}

@Composable
private fun V1ManagementCard(
    state: LocalRuntimeManagementUiState,
    status: LocalRuntimeStatus,
    actionsEnabled: Boolean,
    restarting: Boolean,
    stopping: Boolean,
    onRestart: () -> Unit,
    onStop: () -> Unit,
    onRepair: () -> Unit,
    onRequestDelete: () -> Unit,
    onInstallLocalRuntime: () -> Unit,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Text("运行环境管理", style = MCode.typography.title3, color = colors.textPrimary)
            when (status) {
                is LocalRuntimeStatus.UnsupportedAbi -> {
                    Text(
                        "当前设备不受支持，无法安装或管理本地 Linux 环境。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                LocalRuntimeStatus.NotInstalled -> {
                    Text(
                        if (state.runtimeEnvironmentInstalled) {
                            "Linux 环境已存在，但尚未安装 OpenCode 智能体。安装时会保留已有的智能体配置。"
                        } else {
                            "尚未安装 Linux 运行环境与 OpenCode。安装过程需要网络连接。"
                        },
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    MPrimaryButton(
                        text =
                            if (state.runtimeEnvironmentInstalled) {
                                "安装 OpenCode"
                            } else {
                                "安装并启动 OpenCode"
                            },
                        leadingIcon = Icons.Rounded.Download,
                        onClick = onInstallLocalRuntime,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is LocalRuntimeStatus.Installing, is LocalRuntimeStatus.Updating -> {
                    Text(
                        "操作进行中，完成后可继续管理运行环境。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                is LocalRuntimeStatus.Broken -> {
                    Text(
                        "运行环境已损坏，可尝试修复并重新安装。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    MPrimaryButton(
                        text = "修复并重新安装",
                        leadingIcon = Icons.Rounded.Build,
                        onClick = onRepair,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    V1DangerPillButton(
                        text = "删除运行环境…",
                        leadingIcon = Icons.Rounded.DeleteForever,
                        onClick = onRequestDelete,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "删除会移除 Linux 环境、缓存、日志和应用内本地工作区；PC 连接配置会保留。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                is LocalRuntimeStatus.Ready -> {
                    MPillButton(
                        text = if (restarting) "正在重启…" else "重启运行环境",
                        onClick = onRestart,
                        enabled = actionsEnabled && !restarting,
                        leadingIcon = Icons.Rounded.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "停止当前 OpenCode 进程并回到就绪状态，下次对话时按需启动。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    if (state.diagnostics?.process != null) {
                        MPillButton(
                            text = if (stopping) "正在停止…" else "停止当前进程",
                            onClick = onStop,
                            enabled = actionsEnabled && !stopping,
                            leadingIcon = Icons.Rounded.Stop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "仅停止当前运行的 OpenCode ACP 进程，不删除运行环境。",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                    MPillButton(
                        text = "修复并重新安装",
                        onClick = onRepair,
                        enabled = actionsEnabled,
                        leadingIcon = Icons.Rounded.Build,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "重新下载并安装 Linux 环境与已安装的智能体组件。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(MCode.spacing.xxs))
                    V1DangerPillButton(
                        text = "删除运行环境…",
                        leadingIcon = Icons.Rounded.DeleteForever,
                        onClick = onRequestDelete,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "删除会移除 Linux 环境、缓存、日志和应用内本地工作区；PC 连接配置会保留。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun V1MetricRow(
    label: String,
    value: String,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MCode.typography.footnote,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun V1PathRow(
    label: String,
    path: String,
) {
    val colors = MCode.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MCode.typography.footnote, color = colors.textSecondary)
        Text(
            text = path,
            style = MCode.typography.mono,
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun V1Dialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MCode.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(MCode.spacing.lg).imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                shape = RoundedCornerShape(MCode.radii.lg),
                color = colors.surfaceRaised,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier =
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(MCode.spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun V1DangerPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier =
            modifier
                .height(MCode.sizes.chipHeight)
                .alpha(if (enabled) 1f else 0.45f)
                .clip(RoundedCornerShape(MCode.radii.full))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.errorSoft,
        contentColor = colors.error,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MCode.typography.subhead,
                color = colors.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun V1DangerSolidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier =
            modifier
                .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(RoundedCornerShape(MCode.radii.full))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.error,
        contentColor = colors.onAccent,
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 18.dp)
                    .defaultMinSize(minHeight = MCode.sizes.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                style = MCode.typography.bodyStrong,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun runtimeStatusStyle(status: LocalRuntimeStatus): V1StatusStyle {
    val colors = MCode.colors
    return when (status) {
        LocalRuntimeStatus.NotInstalled ->
            V1StatusStyle("未安装", colors.textSecondary, colors.surfaceStrong)
        is LocalRuntimeStatus.Installing ->
            V1StatusStyle("正在安装", colors.accent, colors.accentSoft)
        is LocalRuntimeStatus.Updating ->
            V1StatusStyle("正在更新", colors.accent, colors.accentSoft)
        is LocalRuntimeStatus.Ready ->
            V1StatusStyle("已就绪", colors.success, colors.successSoft)
        is LocalRuntimeStatus.Broken ->
            V1StatusStyle("已损坏", colors.error, colors.errorSoft)
        is LocalRuntimeStatus.UnsupportedAbi ->
            V1StatusStyle("设备不受支持", colors.warning, colors.warningSoft)
    }
}

@Composable
private fun operationPresentation(result: LocalRuntimeOperationResult): V1OperationPresentation {
    val colors = MCode.colors
    return when (result) {
        is LocalRuntimeOperationResult.UpdateSkipped ->
            V1OperationPresentation(
                icon = Icons.Rounded.CheckCircle,
                tint = colors.success,
                container = colors.successSoft,
                title = "已是最新版本",
                detail = "检查更新完成：当前版本 ${result.version}。",
            )
        is LocalRuntimeOperationResult.Updated ->
            V1OperationPresentation(
                icon = Icons.Rounded.CheckCircle,
                tint = colors.success,
                container = colors.successSoft,
                title = "更新完成",
                detail = "OpenCode 已从 ${result.fromVersion} 更新到 ${result.toVersion}。",
            )
        is LocalRuntimeOperationResult.AutomaticRollback ->
            V1OperationPresentation(
                icon = Icons.Rounded.WarningAmber,
                tint = colors.warning,
                container = colors.warningSoft,
                title = "已自动回滚",
                detail =
                    "更新 ${result.failedVersion} 失败，已恢复到 ${result.restoredVersion}。" +
                        "原因：${result.reason}",
            )
        is LocalRuntimeOperationResult.RolledBack ->
            V1OperationPresentation(
                icon = Icons.Rounded.History,
                tint = colors.success,
                container = colors.successSoft,
                title = "回滚完成",
                detail = "OpenCode 已从 ${result.fromVersion} 回滚到 ${result.toVersion}。",
            )
        is LocalRuntimeOperationResult.RollbackFailedRestored ->
            V1OperationPresentation(
                icon = Icons.Rounded.WarningAmber,
                tint = colors.warning,
                container = colors.warningSoft,
                title = "回滚失败，已恢复原版本",
                detail =
                    "回滚到 ${result.attemptedVersion} 失败，当前恢复到 ${result.restoredVersion}。" +
                        "原因：${result.reason}",
            )
        is LocalRuntimeOperationResult.Failed ->
            V1OperationPresentation(
                icon = Icons.Rounded.ErrorOutline,
                tint = colors.error,
                container = colors.errorSoft,
                title = "操作失败（${operationLabel(result.operation)}）",
                detail = result.message,
            )
    }
}

private fun operationLabel(operation: String): String =
    when (operation) {
        "update-check" -> "检查更新"
        "update-prepare" -> "准备更新"
        "update-recovery" -> "更新恢复"
        "rollback-check" -> "检查回滚版本"
        "rollback-recovery" -> "回滚恢复"
        "development-tools-install" -> "安装开发工具"
        else -> operation
    }

private fun localAgentLabel(agent: LocalAgent): String =
    when (agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.CODEX -> "Codex"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
    }

private fun formatBytes(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    if (value < 1024L) return "$value B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var scaled = value.toDouble()
    var unit = -1
    while (scaled >= 1024.0 && unit < units.lastIndex) {
        scaled /= 1024.0
        unit++
    }
    return String.format(Locale.US, "%.1f %s", scaled, units[unit])
}

private fun formatDateTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> "${hours} 小时 ${minutes} 分"
        minutes > 0L -> "${minutes} 分 ${seconds} 秒"
        else -> "${seconds} 秒"
    }
}

private data class V1StatusStyle(
    val label: String,
    val tint: Color,
    val container: Color,
)

private data class V1OperationPresentation(
    val icon: ImageVector,
    val tint: Color,
    val container: Color,
    val title: String,
    val detail: String,
)

private data class V1InstalledMetadata(
    val loaded: Boolean = false,
    val metadata: LocalRuntimeMetadata? = null,
)
