package com.movn.mcode.v1.more.mcp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yugahashimoto.andcode.core.api.McpServer
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.component.MBannerTone as BannerTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.data.settings.AppPreferences
import com.yugahashimoto.andcode.feature.settings.McpUiState
import com.yugahashimoto.andcode.feature.settings.McpViewModel
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.local.AgentMcpConfig
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun V1McpRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1McpContent(app = app, preferences = preferences, onBack = onBack)
    }
}

@Composable
private fun V1McpContent(
    app: AndCodeApplication,
    preferences: AppPreferences,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val agents = remember { listOf(LocalAgent.OPEN_CODE, LocalAgent.CODEX, LocalAgent.ANTIGRAVITY) }
    var selectedAgentId by rememberSaveable { mutableStateOf(LocalAgent.OPEN_CODE.id) }
    val agent = agents.firstOrNull { it.id == selectedAgentId } ?: LocalAgent.OPEN_CODE

    val mcpViewModel: McpViewModel =
        viewModel(
            key = "v1-mcp-${agent.id}",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        McpViewModel(
                            backendProvider = { requested -> app.runtimeRegistry.targetFor(requested) },
                            agent = agent,
                            authNotRemovedMessage = "认证未被移除",
                            authFailedTemplate = "认证失败：%1\$s",
                            invalidHeaderTemplate =
                                "每个请求头都需要名称和值，例如 Authorization: Bearer abc123。请检查：%1\$s",
                        ) as T
                },
        )
    val state by mcpViewModel.state.collectAsState()

    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedRuntime by app.runtimeRegistry.selected.collectAsState()
    val target = remember(agent, targets, selectedRuntime) { app.runtimeRegistry.targetFor(agent) }
    val fallbackTargetState = remember { MutableStateFlow<RuntimeState>(RuntimeState.Disconnected) }
    val targetStateFlow: StateFlow<RuntimeState> =
        remember(target, fallbackTargetState) { target?.state ?: fallbackTargetState }
    val targetState by targetStateFlow.collectAsState()

    var metadataRefreshTick by remember { mutableStateOf(0) }
    val metadataState by produceState(V1AgentMetadataState(), target, targetState, metadataRefreshTick) {
        val metadata =
            withContext(Dispatchers.IO) {
                runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
            }
        value = V1AgentMetadataState(loaded = true, metadata = metadata)
    }

    val targetLabel = agentLabel(agent)
    val localTarget = target?.type == RuntimeType.LOCAL
    val checkingTarget = localTarget && !metadataState.loaded
    val currentTargetState = targetState
    val unavailableReason: String? =
        when {
            target == null -> "未找到 $targetLabel 的运行时目标。"
            localTarget && metadataState.loaded && metadataState.metadata?.has(agent) != true ->
                "尚未安装 $targetLabel，请先在“环境与 Linux”中安装。"
            currentTargetState is RuntimeState.Unavailable -> currentTargetState.reason
            currentTargetState is RuntimeState.Failed -> currentTargetState.message
            currentTargetState is RuntimeState.Connecting -> "运行时目标正在连接或准备中，请稍候。"
            else -> null
        }
    val canMutateServers = unavailableReason == null && !checkingTarget
    val actionsEnabled =
        canMutateServers &&
            !state.isLoading &&
            !state.isAdding &&
            !state.isAuthenticating

    var pendingRemoval by remember(agent.id) { mutableStateOf<String?>(null) }
    var lastAuthUrl by remember(agent.id) { mutableStateOf<String?>(null) }
    var authLaunchFailed by remember(agent.id) { mutableStateOf(false) }
    val oauthServerName = state.oauthServerName
    var copiedLink by remember(agent.id, oauthServerName) { mutableStateOf(false) }

    LaunchedEffect(oauthServerName) {
        if (oauthServerName == null) {
            lastAuthUrl = null
            authLaunchFailed = false
        }
    }

    LaunchedEffect(agent.id) {
        // ViewModel init already refreshes a newly created instance; cached instances refresh on return.
        if (!mcpViewModel.state.value.isLoading) {
            mcpViewModel.refresh()
        }
    }

    val onRefresh: () -> Unit = {
        mcpViewModel.refresh()
        metadataRefreshTick++
    }
    val targetTone = runtimeStateTone(targetState)
    val dialogOpen = state.showAddDialog || state.oauthServerName != null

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
                    .imePadding(),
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
                Spacer(Modifier.width(MCode.spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text("MCP 与扩展", style = MCode.typography.title2, color = colors.textPrimary)
                    Text(
                        "按智能体管理 MCP 服务器与内置扩展",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                MFloatingIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "刷新 MCP 服务器",
                    onClick = onRefresh,
                    enabled = !state.isLoading,
                )
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(MCode.spacing.xs),
            ) {
                agents.forEach { candidate ->
                    MPillButton(
                        text = agentLabel(candidate),
                        onClick = { selectedAgentId = candidate.id },
                        selected = candidate == agent,
                    )
                }
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = MCode.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(MCode.spacing.cardGap),
            ) {
                MCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AgentBrandBadge(
                                agent = target?.agent ?: agent,
                                contentDescription = null,
                                size = 40.dp,
                            )
                            Spacer(Modifier.width(MCode.spacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(targetLabel, style = MCode.typography.title3, color = colors.textPrimary)
                                val targetKind =
                                    when (target?.type) {
                                        RuntimeType.LOCAL -> " · 本地"
                                        RuntimeType.REMOTE -> " · 远程"
                                        null -> ""
                                    }
                                val connectedVersion =
                                    (targetState as? RuntimeState.Connected)?.let { " · ${it.version}" }.orEmpty()
                                Text(
                                    "当前目标：${target?.displayName ?: "未找到"}$targetKind$connectedVersion",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                            MBadge(
                                text = targetTone.label,
                                tint = targetTone.tint,
                                container = targetTone.container,
                            )
                        }
                        if (unavailableReason != null) {
                            MInlineBanner(
                                text = unavailableReason,
                                title = "当前不可用",
                                tone = BannerTone.ERROR,
                            )
                        } else if (checkingTarget) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(MCode.spacing.xs))
                                Text(
                                    "正在检查运行环境状态…",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        } else {
                            if (state.isAuthenticating) {
                                Text(
                                    "正在处理认证请求…",
                                    style = MCode.typography.footnote,
                                    color = colors.accent,
                                )
                            }
                            val capabilityNotes =
                                buildList {
                                    if (!state.supportsConnectToggle) {
                                        add("此智能体会自动使用已配置的服务器，移除配置即删除服务器。")
                                    }
                                    if (agent == LocalAgent.OPEN_CODE && !state.supportsOAuth && !state.isLoading) {
                                        add("当前目标不支持 MCP OAuth 认证。")
                                    }
                                }
                            capabilityNotes.forEach { note ->
                                Text(
                                    "· $note",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                state.error?.let { errorText ->
                    if (!dialogOpen) {
                        MInlineBanner(
                            text = errorText,
                            title = "操作失败",
                            tone = BannerTone.ERROR,
                            actionLabel = "关闭",
                            onAction = mcpViewModel::clearError,
                        )
                    }
                }

                if (state.isLoading && state.servers.isEmpty()) {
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
                            Text(
                                "正在读取 $targetLabel 的 MCP 服务器…",
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else if (state.servers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已配置服务器",
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(MCode.spacing.xs))
                        }
                        MBadge(text = state.servers.size.toString())
                    }
                    state.servers.forEach { server ->
                        key(server.name) {
                            V1McpServerCard(
                                server = server,
                                supportsConnectToggle = state.supportsConnectToggle,
                                supportsOAuth = state.supportsOAuth,
                                isSaved = server.name in state.savedServers,
                                actionsEnabled = actionsEnabled,
                                onConnect = { mcpViewModel.connect(server.name) },
                                onDisconnect = { mcpViewModel.disconnect(server.name) },
                                onAuthenticate = {
                                    lastAuthUrl = null
                                    authLaunchFailed = false
                                    mcpViewModel.startAuth(server.name) { url ->
                                        lastAuthUrl = url
                                        val opened = UrlLauncher.openUrl(context, url)
                                        authLaunchFailed = !opened
                                    }
                                },
                                onRemoveAuth = { mcpViewModel.removeAuth(server.name) },
                                onEdit = { mcpViewModel.startEdit(server.name) },
                                onRemove = { pendingRemoval = server.name },
                            )
                        }
                    }
                } else if (state.error == null && unavailableReason == null && !checkingTarget) {
                    MEmptyState(
                        icon = Icons.Rounded.Extension,
                        title = "未配置 MCP 服务器",
                        body = "为 $targetLabel 添加本地命令或远程 URL 服务器。",
                        actionLabel = "添加服务器",
                        onAction = mcpViewModel::showAddDialog,
                        actionIcon = Icons.Rounded.Add,
                    )
                }

                if (unavailableReason == null && !checkingTarget && !state.isLoading && state.error == null) {
                    V1BuiltInExtensionsCard(
                        state = state,
                        preferences = preferences,
                    )
                }

                Spacer(Modifier.height(MCode.spacing.lg))
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.divider),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = MCode.spacing.sm),
            ) {
                MPrimaryButton(
                    text = "添加 MCP 服务器",
                    leadingIcon = Icons.Rounded.Add,
                    onClick = mcpViewModel::showAddDialog,
                    enabled =
                        canMutateServers &&
                            !state.isLoading &&
                            !state.isAdding &&
                            !state.isAuthenticating &&
                            !state.showAddDialog,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        pendingRemoval?.let { name ->
            val saved = name in state.savedServers
            val builtIn = name in AgentMcpConfig.BUILT_IN
            V1Dialog(onDismiss = { pendingRemoval = null }) {
                Text(
                    if (saved) "移除已保存的 MCP 服务器？" else "移除 MCP 服务器？",
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                )
                Text(
                    "将从 $targetLabel 中删除“$name”的配置。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                if (builtIn) {
                    MInlineBanner(
                        text = "这是 MCode 内置服务器，重新安装或重建运行环境时可能会再次写入。",
                        title = "内置服务",
                        tone = BannerTone.WARNING,
                    )
                }
                if (saved) {
                    Text(
                        "MCode 会一并删除保存的服务器定义，之后重启也不会恢复。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = { pendingRemoval = null },
                        modifier = Modifier.weight(1f),
                    )
                    V1DangerSolidButton(
                        text = "移除",
                        onClick = {
                            pendingRemoval = null
                            if (saved) {
                                mcpViewModel.remove(name)
                            } else {
                                mcpViewModel.disconnect(name)
                            }
                        },
                        enabled = canMutateServers,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (state.showAddDialog) {
            val editing = state.editingName != null
            V1Dialog(
                onDismiss = {
                    if (!state.isAdding) mcpViewModel.dismissAddDialog()
                },
            ) {
                Text(
                    if (editing) "编辑 MCP 服务器" else "添加 MCP 服务器",
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                )
                state.error?.let { errorText ->
                    MInlineBanner(
                        text = errorText,
                        title = "操作失败",
                        tone = BannerTone.ERROR,
                        actionLabel = "关闭",
                        onAction = mcpViewModel::clearError,
                    )
                }
                V1TextField(
                    value = state.addName,
                    onValueChange = mcpViewModel::updateAddName,
                    label = "名称",
                    placeholder = "例如 github",
                    enabled = !editing && !state.isAdding,
                )
                V1TextField(
                    value = state.addCommand,
                    onValueChange = mcpViewModel::updateAddCommand,
                    label = "命令（本地服务器）",
                    placeholder = "例如 npx -y @modelcontextprotocol/server-github",
                    enabled = !state.isAdding,
                )
                V1TextField(
                    value = state.addUrl,
                    onValueChange = mcpViewModel::updateAddUrl,
                    label = "URL（远程服务器）",
                    placeholder = "例如 https://example.com/mcp",
                    enabled = !state.isAdding,
                )
                if (editing && state.editingEnvironment.isNotEmpty()) {
                    Text(
                        "保存时会保留原有的 ${state.editingEnvironment.size} 个环境变量配置。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                if (state.supportsHeaders && state.addUrl.isNotBlank()) {
                    V1TextField(
                        value = state.addHeaders,
                        onValueChange = mcpViewModel::updateAddHeaders,
                        label = "请求头（每行一个“名称: 值”）",
                        placeholder = "Authorization: Bearer …",
                        enabled = !state.isAdding,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 5,
                    )
                }
                Text(
                    "命令用于本地服务器，URL 用于远程服务器；同时填写时按远程服务器处理。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
                MInlineBanner(
                    text = "MCP 服务器可能在你的设备或远程主机上执行命令并访问数据，请只添加可信来源。",
                    tone = BannerTone.WARNING,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = mcpViewModel::dismissAddDialog,
                        enabled = !state.isAdding,
                        modifier = Modifier.weight(1f),
                    )
                    MPrimaryButton(
                        text = if (editing) "保存" else "添加",
                        onClick = mcpViewModel::addServer,
                        enabled =
                            canMutateServers &&
                                !state.isAdding &&
                                state.addName.isNotBlank() &&
                                (state.addCommand.isNotBlank() || state.addUrl.isNotBlank()),
                        loading = state.isAdding,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (oauthServerName != null) {
            V1Dialog(
                onDismiss = {
                    if (!state.isAuthenticating) mcpViewModel.dismissAuth()
                },
            ) {
                Text(
                    "认证 $oauthServerName",
                    style = MCode.typography.title2,
                    color = colors.textPrimary,
                )
                Text(
                    "认证页面已在浏览器中打开。完成授权后，将授权码粘贴到下方。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                state.error?.let { errorText ->
                    MInlineBanner(
                        text = errorText,
                        title = "操作失败",
                        tone = BannerTone.ERROR,
                        actionLabel = "关闭",
                        onAction = mcpViewModel::clearError,
                    )
                }
                if (authLaunchFailed) {
                    MInlineBanner(
                        text = "未能自动打开浏览器。请手动打开认证页面或复制链接。",
                        title = "无法打开浏览器",
                        tone = BannerTone.WARNING,
                    )
                }
                val authUrl = lastAuthUrl
                if (authUrl != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MCode.spacing.xs),
                    ) {
                        MPillButton(
                            text = "重新打开认证页面",
                            leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = { authLaunchFailed = !UrlLauncher.openUrl(context, authUrl) },
                            enabled = !state.isAuthenticating,
                            modifier = Modifier.weight(1f),
                        )
                        MPillButton(
                            text = if (copiedLink) "已复制链接" else "复制认证链接",
                            leadingIcon = Icons.Filled.ContentCopy,
                            onClick = {
                                clipboard.setText(AnnotatedString(authUrl))
                                copiedLink = true
                            },
                            enabled = !state.isAuthenticating,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                V1TextField(
                    value = state.oauthCode,
                    onValueChange = mcpViewModel::updateOAuthCode,
                    label = "授权码",
                    placeholder = "粘贴授权码",
                    enabled = !state.isAuthenticating,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.sm),
                ) {
                    MPillButton(
                        text = "取消",
                        onClick = mcpViewModel::dismissAuth,
                        enabled = !state.isAuthenticating,
                        modifier = Modifier.weight(1f),
                    )
                    MPrimaryButton(
                        text = "完成认证",
                        onClick = mcpViewModel::completeAuth,
                        enabled =
                            canMutateServers &&
                                state.oauthCode.isNotBlank() &&
                                !state.isAuthenticating,
                        loading = state.isAuthenticating,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun V1McpServerCard(
    server: McpServer,
    supportsConnectToggle: Boolean,
    supportsOAuth: Boolean,
    isSaved: Boolean,
    actionsEnabled: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onAuthenticate: () -> Unit,
    onRemoveAuth: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    val statusTone = mcpStatusTone(server.status, supportsConnectToggle)
    val normalizedStatus = server.status?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val isConnected = normalizedStatus == "connected" || normalizedStatus == "running"
    val isBuiltIn = server.name in AgentMcpConfig.BUILT_IN
    val typeLabel =
        when {
            server.type.equals("remote", ignoreCase = true) || server.url != null -> "远程"
            server.type.equals("local", ignoreCase = true) || server.command != null -> "本地"
            else -> null
        }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.xs)) {
            Row(verticalAlignment = Alignment.Top) {
                MIconTile(
                    icon = Icons.Rounded.Extension,
                    tint = if (isBuiltIn) colors.categoryMcp else colors.accent,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
                Spacer(Modifier.width(MCode.spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.name,
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (typeLabel != null) {
                            MBadge(text = typeLabel)
                        }
                        if (isBuiltIn) {
                            MBadge(
                                text = "内置",
                                tint = colors.categoryMcp,
                                container = colors.surfaceStrong,
                            )
                        }
                        if (isSaved) {
                            MBadge(text = "已保存")
                        }
                    }
                }
                Spacer(Modifier.width(MCode.spacing.xs))
                MBadge(text = statusTone.label, tint = statusTone.tint, container = statusTone.container)
            }
            server.url?.takeIf(String::isNotBlank)?.let { url ->
                Text(url, style = MCode.typography.footnote, color = colors.textSecondary)
            }
            server.command?.takeIf(String::isNotBlank)?.let { command ->
                Text(
                    text = command,
                    style = MCode.typography.mono,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (server.tools.isNotEmpty()) {
                Text(
                    "提供 ${server.tools.size} 个工具",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            if (isBuiltIn) {
                Text(
                    "MCode 内置服务，随运行环境提供。",
                    style = MCode.typography.caption,
                    color = colors.categoryMcp,
                )
            }
            server.error?.takeIf(String::isNotBlank)?.let { errorText ->
                MInlineBanner(text = errorText, tone = BannerTone.ERROR)
            }
            when {
                supportsOAuth && normalizedStatus == "needs_auth" -> {
                    MPrimaryButton(
                        text = "开始认证",
                        leadingIcon = Icons.Filled.Key,
                        onClick = onAuthenticate,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                !supportsConnectToggle -> {
                    V1DangerPillButton(
                        text = "移除服务器",
                        leadingIcon = Icons.Rounded.Delete,
                        onClick = onRemove,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                isConnected -> {
                    MPillButton(
                        text = "断开连接",
                        leadingIcon = Icons.Filled.LinkOff,
                        onClick = onDisconnect,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    MPillButton(
                        text = "连接",
                        leadingIcon = Icons.Filled.Link,
                        onClick = onConnect,
                        enabled = actionsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (supportsOAuth) {
                V1DangerPillButton(
                    text = "移除认证",
                    leadingIcon = Icons.Filled.Lock,
                    onClick = onRemoveAuth,
                    enabled = actionsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (isSaved) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MCode.spacing.xs),
                ) {
                    MPillButton(
                        text = "编辑",
                        leadingIcon = Icons.Rounded.Edit,
                        onClick = onEdit,
                        enabled = actionsEnabled,
                        modifier = Modifier.weight(1f),
                    )
                    V1DangerPillButton(
                        text = "移除",
                        leadingIcon = Icons.Rounded.Delete,
                        onClick = onRemove,
                        enabled = actionsEnabled,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun V1BuiltInExtensionsCard(
    state: McpUiState,
    preferences: AppPreferences,
) {
    val colors = MCode.colors
    val builtIns =
        AgentMcpConfig.BUILT_IN.map { id ->
            BUILT_IN_EXTENSION_INFO.firstOrNull { it.id == id }
                ?: V1BuiltInExtension(id, id, "MCode 内置 MCP 扩展。")
        }
    MCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        Column {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("内置扩展", style = MCode.typography.title3, color = colors.textPrimary)
                Text(
                    "由 MCode 随运行环境提供，实际可用状态以当前智能体列出的服务器为准。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            builtIns.forEachIndexed { index, info ->
                if (index > 0) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(1.dp)
                                .background(colors.divider),
                    )
                }
                val server = state.servers.firstOrNull { it.name == info.id }
                val description =
                    buildString {
                        append(info.description)
                        if (info.id == "and-code-android") {
                            append(
                                if (preferences.androidDeviceControlEnabled) {
                                    " 设置中的 Android 设备控制已开启。"
                                } else {
                                    " 设置中的 Android 设备控制未开启。"
                                },
                            )
                        }
                        if (server != null) {
                            append(
                                " 当前智能体已列出该服务器" +
                                    "（${mcpStatusLabel(server.status, state.supportsConnectToggle)}）。",
                            )
                        }
                    }
                MListRow(
                    title = info.title,
                    subtitle = description,
                    leading = {
                        MIconTile(
                            icon = Icons.Rounded.Extension,
                            tint = colors.categoryMcp,
                            size = 36.dp,
                            iconSize = 20.dp,
                        )
                    },
                    trailing = {
                        MBadge(
                            text = if (server != null) "已列出" else "未列出",
                            tint = if (server != null) colors.accent else colors.textTertiary,
                            container = if (server != null) colors.accentSoft else colors.surfaceStrong,
                        )
                    },
                )
            }
        }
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
private fun V1TextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
) {
    val colors = MCode.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MCode.typography.caption,
            color = if (enabled) colors.textSecondary else colors.textTertiary,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(MCode.radii.sm),
            color = colors.surfaceMuted,
            border = BorderStroke(1.dp, colors.cardBorder),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = MCode.typography.body,
                        color = colors.textTertiary,
                        maxLines = if (singleLine) 1 else maxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else minLines,
                    maxLines = maxLines,
                    textStyle =
                        MCode.typography.body.copy(
                            color = if (enabled) colors.textPrimary else colors.textTertiary,
                        ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
                )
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
private fun runtimeStateTone(state: RuntimeState): V1Tone {
    val colors = MCode.colors
    return when (state) {
        RuntimeState.Disconnected -> V1Tone("未连接", colors.textSecondary, colors.surfaceStrong)
        RuntimeState.Connecting -> V1Tone("连接中", colors.accent, colors.accentSoft)
        is RuntimeState.Connected -> V1Tone("已连接", colors.success, colors.successSoft)
        is RuntimeState.Unavailable -> V1Tone("不可用", colors.warning, colors.warningSoft)
        is RuntimeState.Failed -> V1Tone("失败", colors.error, colors.errorSoft)
    }
}

@Composable
private fun mcpStatusTone(
    status: String?,
    supportsConnectToggle: Boolean,
): V1Tone {
    val colors = MCode.colors
    val normalized = status?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when (normalized) {
        "connected", "running" -> V1Tone("已连接", colors.success, colors.successSoft)
        "needs_auth" -> V1Tone("需要认证", colors.warning, colors.warningSoft)
        "needs_client_registration" -> V1Tone("需要客户端注册", colors.warning, colors.warningSoft)
        "disabled" -> V1Tone("已断开", colors.textSecondary, colors.surfaceStrong)
        "disconnected" -> V1Tone("已断开", colors.textSecondary, colors.surfaceStrong)
        "failed", "error" -> V1Tone("连接失败", colors.error, colors.errorSoft)
        "connecting" -> V1Tone("连接中", colors.accent, colors.accentSoft)
        "" ->
            if (supportsConnectToggle) {
                V1Tone("状态未知", colors.textTertiary, colors.surfaceStrong)
            } else {
                V1Tone("已配置", colors.textSecondary, colors.surfaceStrong)
            }
        else -> V1Tone("状态：$status", colors.textSecondary, colors.surfaceStrong)
    }
}

private fun mcpStatusLabel(
    status: String?,
    supportsConnectToggle: Boolean,
): String {
    val normalized = status?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when (normalized) {
        "connected", "running" -> "已连接"
        "needs_auth" -> "需要认证"
        "needs_client_registration" -> "需要客户端注册"
        "disabled" -> "已断开"
        "disconnected" -> "已断开"
        "failed", "error" -> "连接失败"
        "connecting" -> "连接中"
        "" -> if (supportsConnectToggle) "状态未知" else "已配置"
        else -> "状态：$status"
    }
}

private fun agentLabel(agent: LocalAgent): String =
    when (agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.CODEX -> "Codex"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
    }

private val BUILT_IN_EXTENSION_INFO =
    listOf(
        V1BuiltInExtension(
            id = "and-code-android",
            title = "Android 设备控制",
            description = "让智能体通过 ADB 查看设备信息并操作 Android 设备，部分能力需要额外授权。",
        ),
        V1BuiltInExtension(
            id = "and-code-browser",
            title = "内置浏览器",
            description = "让智能体打开并操作应用内的访客浏览器。",
        ),
        V1BuiltInExtension(
            id = "and-code-schedule",
            title = "定时任务",
            description = "让智能体创建和管理应用内的定时任务。",
        ),
        V1BuiltInExtension(
            id = "and-code-settings",
            title = "应用设置",
            description = "让智能体读取和修改 MCode 设置及 MCP 配置。",
        ),
        V1BuiltInExtension(
            id = "and-code-present",
            title = "交付物呈现",
            description = "把生成的文件与图片交付并展示给用户。",
        ),
    )

private data class V1Tone(
    val label: String,
    val tint: Color,
    val container: Color,
)

private data class V1BuiltInExtension(
    val id: String,
    val title: String,
    val description: String,
)

private data class V1AgentMetadataState(
    val loaded: Boolean = false,
    val metadata: LocalRuntimeMetadata? = null,
)
