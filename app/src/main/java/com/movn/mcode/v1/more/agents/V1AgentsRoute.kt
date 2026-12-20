package com.movn.mcode.v1.more.agents

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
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
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogState
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeCapabilities
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.local.AntigravityAuthCoordinator
import com.yugahashimoto.andcode.runtime.local.AntigravityControllerState
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexUiState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun V1AgentsRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1AgentsScreen(app = app, onBack = onBack)
    }
}

private sealed interface MetadataState {
    data object Loading : MetadataState

    data class Loaded(val metadata: LocalRuntimeMetadata?) : MetadataState
}

private enum class ComponentTone { NORMAL, SUCCESS, WARNING, ERROR }

private data class ComponentUi(
    val badge: String,
    val detail: String,
    val tone: ComponentTone,
)

@Composable
private fun V1AgentsScreen(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val scope = rememberCoroutineScope()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val unusableProfiles by app.runtimeRegistry.unusableProfileIds.collectAsState()
    val codexUi by app.codexController.state.collectAsState()
    val antigravityUi by app.antigravityController.state.collectAsState()
    val localStatus by app.localRuntimeManager.state.collectAsState()
    val catalogState by app.catalogRepository.state.collectAsState()

    var refreshing by remember { mutableStateOf(false) }
    var metadataReloadTick by remember { mutableStateOf(0) }
    val metadataStatusKey =
        Triple(
            if (localStatus is LocalRuntimeStatus.Installing || localStatus is LocalRuntimeStatus.Updating) {
                "in-progress"
            } else {
                localStatus
            },
            codexUi.installed to (codexUi.install is CodexInstallStatus.Installing),
            antigravityUi.installed to (antigravityUi.install is AntigravityInstallStatus.Installing),
        )
    val metadataState by
        produceState<MetadataState>(
            initialValue = MetadataState.Loading,
            metadataStatusKey to metadataReloadTick,
        ) {
            value = MetadataState.Loading
            value =
                MetadataState.Loaded(
                    withContext(Dispatchers.IO) {
                        runCatching { app.localRuntimeInstaller.installedMetadataSnapshot() }.getOrNull()
                    },
                )
        }

    LaunchedEffect(Unit) {
        app.codexController.refresh()
        app.antigravityController.refresh()
    }

    fun refreshAll() {
        if (refreshing) return
        refreshing = true
        app.codexController.refresh()
        app.antigravityController.refresh()
        app.catalogRepository.refreshProvidersOnly()
        scope.launch {
            try {
                app.runtimeRegistry.refresh()
                withContext(Dispatchers.IO) {
                    runCatching { app.localRuntimeManager.status() }
                }
            } finally {
                metadataReloadTick++
                refreshing = false
            }
        }
    }

    BackHandler(onBack = onBack)

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Agent 与运行时",
                style = MCode.typography.title2,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新",
                onClick = { refreshAll() },
                enabled = !refreshing,
            )
        }
        if (refreshing || catalogState.isRefreshing) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (refreshing) "正在刷新运行时状态…" else "正在读取运行时目录…",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding =
                PaddingValues(
                    start = MCode.spacing.screenHorizontal,
                    end = MCode.spacing.screenHorizontal,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "runtime-header") {
                SectionHeader(
                    title = "运行时目标",
                    subtitle = "选择默认运行时会保存到本机设置；连接状态与不可用原因来自各运行时。",
                )
            }
            if (unusableProfiles.isNotEmpty()) {
                item(key = "unusable-profiles") {
                    MInlineBanner(
                        text = "有 ${unusableProfiles.size} 个已保存的远程连接配置不可用，请在连接设置中检查端点。",
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (targets.isEmpty()) {
                item(key = "targets-empty") {
                    MEmptyState(
                        icon = Icons.Rounded.SmartToy,
                        title = "暂无运行时目标",
                        body = "没有找到可用的运行时。请点击刷新重新检查。",
                        actionLabel = "刷新",
                        actionIcon = Icons.Rounded.Refresh,
                        onAction = { refreshAll() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                items(targets, key = { "target-${it.id}" }) { target ->
                    RuntimeTargetCard(
                        target = target,
                        isSelected = selectedTarget?.id == target.id,
                        catalogState = catalogState,
                        codexUi = codexUi,
                        antigravityUi = antigravityUi,
                        onSelect = { app.selectRuntime(target.id) },
                    )
                }
            }
            item(key = "environment-header") {
                SectionHeader(
                    title = "本地运行环境",
                    subtitle = "环境与组件信息来自本地运行时管理器和安装记录；安装、更新与卸载请在「环境」页面操作。",
                )
            }
            item(key = "environment-card") {
                LocalEnvironmentCard(
                    localStatus = localStatus,
                    metadataState = metadataState,
                    codexUi = codexUi,
                    antigravityUi = antigravityUi,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MCode.typography.title2,
            color = colors.textPrimary,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuntimeTargetCard(
    target: RuntimeTarget,
    isSelected: Boolean,
    catalogState: RuntimeCatalogState,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
    onSelect: () -> Unit,
) {
    val colors = MCode.colors
    val stateFlow = remember(target) { target.state }
    val state by stateFlow.collectAsState()
    val capabilityLabels = capabilityLabels(target.capabilities)
    val (stateTint, stateContainer) = runtimeStateTone(state)
    val accountStatus = runtimeAccountStatus(target, state, codexUi, antigravityUi)
    val modelSummary = modelSummaryFor(target, catalogState)

    MCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (isSelected) null else onSelect,
        contentPadding = PaddingValues(MCode.spacing.cardPadding),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIconTile(
                    icon = agentIcon(target.agent),
                    tint = agentTint(target.agent),
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = target.displayName,
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Spacer(Modifier.width(6.dp))
                            MBadge(
                                text = "当前默认",
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MBadge(
                            text = agentTypeLabel(target),
                            tint = colors.textSecondary,
                        )
                        MBadge(
                            text = locationLabel(target),
                            tint = colors.textSecondary,
                        )
                        MBadge(
                            text = runtimeStateLabel(state),
                            tint = stateTint,
                            container = stateContainer,
                        )
                    }
                }
            }

            when (val current = state) {
                RuntimeState.Disconnected -> Unit
                RuntimeState.Connecting -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "正在连接运行时…",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                is RuntimeState.Connected -> {
                    if (current.version.isNotBlank()) {
                        Text(
                            text = "版本：${current.version}",
                            style = MCode.typography.footnote,
                            color = colors.textTertiary,
                        )
                    }
                }
                is RuntimeState.Unavailable -> {
                    MInlineBanner(
                        text = "不可用：${current.reason}",
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is RuntimeState.Failed -> {
                    MInlineBanner(
                        text = "连接失败：${current.message}",
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            accountStatus?.let { (label, tint) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "账号状态",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MCode.typography.footnote,
                        color = tint,
                    )
                }
            }

            if (modelSummary != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (catalogState.runtime?.id == target.id && catalogState.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = modelSummary,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
            if (catalogState.runtime?.id == target.id && !catalogState.error.isNullOrBlank()) {
                MInlineBanner(
                    text = "目录读取失败：${catalogState.error}",
                    tone = MBannerTone.ERROR,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "能力",
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
                if (capabilityLabels.isEmpty()) {
                    Text(
                        text = "运行时未报告能力信息。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        capabilityLabels.forEach { label ->
                            MBadge(
                                text = label,
                                tint = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            if (!isSelected) {
                MPillButton(
                    text = "设为默认",
                    onClick = onSelect,
                    leadingIcon = Icons.Rounded.CheckCircle,
                )
            }
        }
    }
}

@Composable
private fun LocalEnvironmentCard(
    localStatus: LocalRuntimeStatus,
    metadataState: MetadataState,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
) {
    val colors = MCode.colors
    val loadedMetadata = (metadataState as? MetadataState.Loaded)?.metadata
    val controllerInstalled =
        codexUi.installed ||
            antigravityUi.installed ||
            antigravityUi.install is AntigravityInstallStatus.Ready
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (localStatus) {
                LocalRuntimeStatus.NotInstalled -> {
                    when {
                        metadataState is MetadataState.Loading -> Unit
                        loadedMetadata == null && !controllerInstalled -> {
                            MInlineBanner(
                                text = "尚未安装本地 Linux 运行环境与 Agent 组件，请前往「环境」页面进行安装。",
                                tone = MBannerTone.WARNING,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        loadedMetadata == null || !loadedMetadata.has(LocalAgent.OPEN_CODE) -> {
                            MInlineBanner(
                                text = "本地 Linux 环境已安装，但未包含 OpenCode 运行时组件。",
                                tone = MBannerTone.WARNING,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        else -> {
                            MInlineBanner(
                                text = "本地 OpenCode 运行时当前不可用（状态：未安装）。",
                                tone = MBannerTone.WARNING,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                is LocalRuntimeStatus.Installing -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text =
                                localStatus.agent?.let { "正在安装 ${agentDisplayName(it.id)}…" }
                                    ?: "正在安装本地 Linux 运行环境…",
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                        if (localStatus.progress != null) {
                            MProgressBar(
                                fraction = localStatus.progress,
                                tone = MProgressTone.ACCENT,
                                contentDescription = "本地运行环境安装进度",
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "正在安装…",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        if (localStatus.step.isNotBlank()) {
                            Text(
                                text = localStatus.step,
                                style = MCode.typography.footnote,
                                color = colors.textTertiary,
                            )
                        }
                    }
                }
                is LocalRuntimeStatus.Updating -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "正在更新本地运行时：${localStatus.currentVersion} → ${localStatus.targetVersion}",
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                        if (localStatus.progress != null) {
                            MProgressBar(
                                fraction = localStatus.progress,
                                tone = MProgressTone.ACCENT,
                                contentDescription = "本地运行时更新进度",
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "正在更新…",
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        if (localStatus.step.isNotBlank()) {
                            Text(
                                text = localStatus.step,
                                style = MCode.typography.footnote,
                                color = colors.textTertiary,
                            )
                        }
                    }
                }
                is LocalRuntimeStatus.Ready -> {
                    MInlineBanner(
                        text = "本地 Linux 运行环境已就绪（版本 ${localStatus.version}）。",
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is LocalRuntimeStatus.Broken -> {
                    MInlineBanner(
                        text = "本地运行时环境异常：${localStatus.reason}",
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is LocalRuntimeStatus.UnsupportedAbi -> {
                    MInlineBanner(
                        text = "当前设备架构（${localStatus.abi}）不受支持，无法运行本地运行环境。",
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            when (metadataState) {
                MetadataState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "正在读取本地环境安装记录…",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                is MetadataState.Loaded -> {
                    val metadata = metadataState.metadata
                    if (metadata != null) {
                        Text(
                            text = "安装记录",
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                        KeyValueRow(label = "Linux 环境架构", value = metadata.abi)
                        KeyValueRow(label = "安装时间", value = formatDateTime(metadata.installedAt))
                        KeyValueRow(
                            label = "开发工具链",
                            value = if (metadata.hasFullDevelopmentTools()) "完整" else "精简",
                        )
                    }
                    Text(
                        text = "Agent 组件",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalAgent.entries.forEachIndexed { index, agent ->
                            if (index > 0) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(colors.divider),
                                )
                            }
                            LocalAgentComponentRow(
                                agent = agent,
                                component = componentUiFor(agent, metadata, localStatus, codexUi, antigravityUi),
                            )
                        }
                    }
                    if (metadata != null) {
                        val missingAgents =
                            LocalAgent.entries.filter { agent ->
                                !isAgentInstalled(agent, metadata, localStatus, codexUi, antigravityUi)
                            }
                        if (missingAgents.isNotEmpty()) {
                            MInlineBanner(
                                text =
                                    "尚未安装：${missingAgents.joinToString("、") { agentDisplayName(it.id) }}。" +
                                        "请前往「环境」页面安装所需组件。",
                                tone = MBannerTone.WARNING,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            Text(
                text = "安装、更新、卸载与完整开发工具管理请在「环境」页面操作。",
                style = MCode.typography.footnote,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun LocalAgentComponentRow(
    agent: LocalAgent,
    component: ComponentUi,
) {
    val colors = MCode.colors
    val (tint, container) =
        when (component.tone) {
            ComponentTone.SUCCESS -> colors.success to colors.successSoft
            ComponentTone.WARNING -> colors.warning to colors.warningSoft
            ComponentTone.ERROR -> colors.error to colors.errorSoft
            ComponentTone.NORMAL -> colors.textSecondary to colors.surfaceStrong
        }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIconTile(
            icon = agentIcon(agent),
            tint = agentTint(agent),
            size = 36.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = agentDisplayName(agent.id),
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            Text(
                text = component.detail,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        MBadge(
            text = component.badge,
            tint = tint,
            container = container,
        )
    }
}

@Composable
private fun KeyValueRow(
    label: String,
    value: String,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MCode.typography.footnote,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f),
        )
    }
}

private fun componentUiFor(
    agent: LocalAgent,
    metadata: LocalRuntimeMetadata?,
    localStatus: LocalRuntimeStatus,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): ComponentUi =
    when (agent) {
        LocalAgent.OPEN_CODE -> openCodeComponentUi(localStatus, metadata)
        LocalAgent.CODEX -> codexComponentUi(codexUi, metadata?.has(LocalAgent.CODEX) == true)
        LocalAgent.ANTIGRAVITY -> antigravityComponentUi(antigravityUi, metadata?.has(LocalAgent.ANTIGRAVITY) == true)
    }

private fun openCodeComponentUi(
    localStatus: LocalRuntimeStatus,
    metadata: LocalRuntimeMetadata?,
): ComponentUi {
    val installed =
        metadata?.has(LocalAgent.OPEN_CODE) == true ||
            localStatus is LocalRuntimeStatus.Ready ||
            localStatus is LocalRuntimeStatus.Broken
    if (!installed) {
        if (localStatus is LocalRuntimeStatus.Installing) {
            return ComponentUi(
                badge = "安装中",
                detail =
                    listOfNotNull(
                        localStatus.agent?.let { "目标：${agentDisplayName(it.id)}" },
                        localStatus.step.takeIf { it.isNotBlank() },
                    ).joinToString(" · ").ifBlank { "正在安装本地运行环境" },
                tone = ComponentTone.WARNING,
            )
        }
        return ComponentUi(
            badge = "未安装",
            detail = "未安装 OpenCode 运行时组件",
            tone = ComponentTone.NORMAL,
        )
    }
    return when (localStatus) {
        is LocalRuntimeStatus.Ready -> {
            ComponentUi(
                badge = "已安装",
                detail = localStatus.version.takeIf { it.isNotBlank() }?.let { "版本 $it" } ?: "已安装",
                tone = ComponentTone.SUCCESS,
            )
        }
        is LocalRuntimeStatus.Broken -> {
            ComponentUi(
                badge = "异常",
                detail = localStatus.reason,
                tone = ComponentTone.ERROR,
            )
        }
        is LocalRuntimeStatus.Updating -> {
            ComponentUi(
                badge = "更新中",
                detail = "${localStatus.currentVersion} → ${localStatus.targetVersion}",
                tone = ComponentTone.WARNING,
            )
        }
        is LocalRuntimeStatus.Installing -> {
            ComponentUi(
                badge = "安装中",
                detail = localStatus.step.takeIf { it.isNotBlank() } ?: "正在安装",
                tone = ComponentTone.WARNING,
            )
        }
        else -> {
            ComponentUi(
                badge = "已安装",
                detail = metadata?.version?.takeIf { it.isNotBlank() }?.let { "版本 $it" } ?: "已安装",
                tone = ComponentTone.SUCCESS,
            )
        }
    }
}

private fun codexComponentUi(
    codex: CodexUiState,
    installedInMetadata: Boolean,
): ComponentUi {
    val installed = codex.installed || installedInMetadata
    return when (val install = codex.install) {
        is CodexInstallStatus.Installing -> {
            ComponentUi(
                badge = "安装中",
                detail =
                    buildString {
                        append("正在安装 Codex")
                        install.progress?.let { append(" · ${(it * 100).roundToInt()}%") }
                        install.step?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    },
                tone = ComponentTone.WARNING,
            )
        }
        is CodexInstallStatus.Failed -> {
            ComponentUi(
                badge = "安装失败",
                detail = install.message?.takeIf { it.isNotBlank() } ?: "未知原因",
                tone = ComponentTone.ERROR,
            )
        }
        CodexInstallStatus.Idle -> {
            if (!installed) {
                ComponentUi(
                    badge = "未安装",
                    detail = "尚未安装 Codex 组件",
                    tone = ComponentTone.NORMAL,
                )
            } else {
                ComponentUi(
                    badge = "已安装",
                    detail =
                        listOfNotNull(
                            codex.version?.takeIf { it.isNotBlank() }?.let { "版本 $it" },
                            if (codex.signedIn) "已登录" else "未登录",
                        ).joinToString(" · ").ifBlank { "已安装" },
                    tone = ComponentTone.SUCCESS,
                )
            }
        }
    }
}

private fun antigravityComponentUi(
    antigravity: AntigravityControllerState,
    installedInMetadata: Boolean,
): ComponentUi {
    val install = antigravity.install
    val ready = install as? AntigravityInstallStatus.Ready
    val installed = antigravity.installed || installedInMetadata || ready != null
    return when (install) {
        is AntigravityInstallStatus.Installing -> {
            ComponentUi(
                badge = "安装中",
                detail =
                    buildString {
                        append("正在安装 Antigravity")
                        install.progress?.let { append(" · ${(it * 100).roundToInt()}%") }
                        install.step.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    },
                tone = ComponentTone.WARNING,
            )
        }
        is AntigravityInstallStatus.Failed -> {
            ComponentUi(
                badge = "安装失败",
                detail = install.message,
                tone = ComponentTone.ERROR,
            )
        }
        is AntigravityInstallStatus.Ready,
        AntigravityInstallStatus.Idle,
        -> {
            if (!installed) {
                ComponentUi(
                    badge = "未安装",
                    detail = "尚未安装 Antigravity 组件",
                    tone = ComponentTone.NORMAL,
                )
            } else {
                val version = antigravity.version ?: ready?.version
                ComponentUi(
                    badge = "已安装",
                    detail =
                        listOfNotNull(
                            version?.takeIf { it.isNotBlank() }?.let { "版本 $it" },
                            antigravityAuthShort(antigravity),
                        ).joinToString(" · ").ifBlank { "已安装" },
                    tone = ComponentTone.SUCCESS,
                )
            }
        }
    }
}

private fun isAgentInstalled(
    agent: LocalAgent,
    metadata: LocalRuntimeMetadata?,
    localStatus: LocalRuntimeStatus,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): Boolean =
    when (agent) {
        LocalAgent.OPEN_CODE -> {
            metadata?.has(LocalAgent.OPEN_CODE) == true ||
                localStatus is LocalRuntimeStatus.Ready ||
                localStatus is LocalRuntimeStatus.Broken
        }
        LocalAgent.CODEX -> metadata?.has(LocalAgent.CODEX) == true || codexUi.installed
        LocalAgent.ANTIGRAVITY -> {
            metadata?.has(LocalAgent.ANTIGRAVITY) == true ||
                antigravityUi.installed ||
                antigravityUi.install is AntigravityInstallStatus.Ready
        }
    }

private fun antigravityAuthShort(ui: AntigravityControllerState): String =
    when (val auth = ui.auth) {
        is AntigravityAuthCoordinator.State.SignedIn -> "已登录"
        is AntigravityAuthCoordinator.State.Failed -> "登录失败"
        AntigravityAuthCoordinator.State.Starting,
        AntigravityAuthCoordinator.State.Verifying,
        is AntigravityAuthCoordinator.State.AwaitingBrowser,
        -> "登录中"
        AntigravityAuthCoordinator.State.Idle -> "未登录"
    }

@Composable
private fun runtimeAccountStatus(
    target: RuntimeTarget,
    state: RuntimeState,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): Pair<String, Color>? {
    val colors = MCode.colors
    return when (target.agent) {
        LocalAgent.CODEX -> {
            val install = codexUi.install
            val installed = codexUi.installed || state is RuntimeState.Connected
            when {
                install is CodexInstallStatus.Installing -> "正在安装…" to colors.warning
                !installed -> "未安装" to colors.textTertiary
                codexUi.signedIn -> "已登录" to colors.success
                else -> "未登录" to colors.warning
            }
        }
        LocalAgent.ANTIGRAVITY -> {
            val install = antigravityUi.install
            val installed =
                antigravityUi.installed ||
                    install is AntigravityInstallStatus.Ready ||
                    state is RuntimeState.Connected
            when {
                install is AntigravityInstallStatus.Installing -> "正在安装…" to colors.warning
                !installed -> "未安装" to colors.textTertiary
                antigravityUi.auth is AntigravityAuthCoordinator.State.SignedIn -> "已登录" to colors.success
                antigravityUi.auth is AntigravityAuthCoordinator.State.Starting ||
                    antigravityUi.auth is AntigravityAuthCoordinator.State.AwaitingBrowser ||
                    antigravityUi.auth is AntigravityAuthCoordinator.State.Verifying -> "登录中…" to colors.accent
                antigravityUi.auth is AntigravityAuthCoordinator.State.Failed -> "登录失败" to colors.error
                else -> "未登录" to colors.warning
            }
        }
        else -> null
    }
}

private fun modelSummaryFor(
    target: RuntimeTarget,
    catalogState: RuntimeCatalogState,
): String? {
    if (catalogState.runtime?.id != target.id) return null
    val providers = catalogState.providers
    val modelCount = providers.all.sumOf { it.models.size }
    if (catalogState.isRefreshing && modelCount == 0) return "正在读取模型目录…"
    if (modelCount <= 0) return "模型目录：未返回模型信息"
    val providersWithModels = providers.all.count { it.models.isNotEmpty() }
    val connectedCount = providers.connected.size
    return buildString {
        append("模型目录：")
        append(providersWithModels)
        append(" 个提供商 · ")
        append(modelCount)
        append(" 个模型")
        if (connectedCount > 0) {
            append(" · ")
            append(connectedCount)
            append(" 个已连接")
        }
    }
}

private fun runtimeStateLabel(state: RuntimeState): String =
    when (state) {
        RuntimeState.Disconnected -> "未连接"
        RuntimeState.Connecting -> "连接中"
        is RuntimeState.Connected -> "已连接"
        is RuntimeState.Unavailable -> "不可用"
        is RuntimeState.Failed -> "连接失败"
    }

@Composable
private fun runtimeStateTone(state: RuntimeState): Pair<Color, Color> {
    val colors = MCode.colors
    return when (state) {
        RuntimeState.Disconnected -> colors.textSecondary to colors.surfaceStrong
        RuntimeState.Connecting -> colors.accent to colors.accentSoft
        is RuntimeState.Connected -> colors.success to colors.successSoft
        is RuntimeState.Unavailable -> colors.warning to colors.warningSoft
        is RuntimeState.Failed -> colors.error to colors.errorSoft
    }
}

private fun agentTypeLabel(target: RuntimeTarget): String =
    when (target.agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.CODEX -> "Codex"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
        null -> "远程运行时"
    }

private fun locationLabel(target: RuntimeTarget): String =
    if (target.type == RuntimeType.LOCAL) "本地" else "远程"

private fun agentDisplayName(id: String): String =
    when (id) {
        LocalAgent.OPEN_CODE.id -> "OpenCode"
        LocalAgent.CODEX.id -> "Codex"
        LocalAgent.ANTIGRAVITY.id -> "Antigravity"
        else -> id.ifBlank { "未知 Agent" }
    }

private fun agentIcon(agent: LocalAgent?): ImageVector =
    when (agent) {
        LocalAgent.OPEN_CODE -> Icons.Rounded.Terminal
        LocalAgent.CODEX -> Icons.Rounded.SmartToy
        LocalAgent.ANTIGRAVITY -> Icons.Rounded.Shield
        null -> Icons.Rounded.Dns
    }

@Composable
private fun agentTint(agent: LocalAgent?): Color {
    val colors = MCode.colors
    return when (agent) {
        LocalAgent.OPEN_CODE -> colors.categoryProject
        LocalAgent.CODEX -> colors.categorySubscription
        LocalAgent.ANTIGRAVITY -> colors.categoryGit
        null -> colors.categoryMcp
    }
}

private fun capabilityLabels(capabilities: RuntimeCapabilities): List<String> =
    buildList {
        if (capabilities.permissions) add("权限审批")
        if (capabilities.questions) add("交互提问")
        if (capabilities.toolEvents) add("工具事件")
        if (capabilities.providerModelList) add("模型列表")
        if (capabilities.resume) add("会话恢复")
        if (capabilities.forcesQueue) add("强制排队")
        if (capabilities.supportsSteering) add("运行中追加")
        if (capabilities.abortsBeforeInterrupt) add("中断前中止")
        if (capabilities.editMessages) add("编辑消息")
        if (capabilities.forkSessions) add("分叉会话")
        if (capabilities.diffCapable) add("差异查看")
        if (capabilities.configEditing) add("配置编辑")
        if (capabilities.customProviders) add("自定义提供商")
        if (capabilities.mcpOAuth) add("MCP 授权")
        if (capabilities.fileEditing) add("文件编辑")
    }

private fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
