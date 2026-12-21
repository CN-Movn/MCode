package com.movn.mcode.v1.more.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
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
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.core.api.ProviderAuthMethod
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogState
import com.yugahashimoto.andcode.feature.settings.CodexSignInViewModel
import com.yugahashimoto.andcode.feature.settings.ProviderAuthDialogState
import com.yugahashimoto.andcode.feature.settings.SettingsUiState
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.R as AppR
import com.yugahashimoto.andcode.feature.usage.ChatUsageRow
import com.yugahashimoto.andcode.feature.usage.DayUsage
import com.yugahashimoto.andcode.feature.usage.UsageRange
import com.yugahashimoto.andcode.feature.usage.UsageReport
import com.yugahashimoto.andcode.feature.usage.UsageShare
import com.yugahashimoto.andcode.feature.usage.UsageUiState
import com.yugahashimoto.andcode.feature.usage.UsageViewModel
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RateLimitGroup
import com.yugahashimoto.andcode.runtime.RateLimitWindow
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.local.AntigravityAuthCoordinator
import com.yugahashimoto.andcode.runtime.local.AntigravityControllerState
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexUiState
import com.yugahashimoto.andcode.runtime.local.OPENCODE_GO_PROVIDER_ID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun V1SubscriptionsRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1SubscriptionsScreen(app = app, onBack = onBack)
    }
}

private sealed interface TargetRefreshFeedback {
    data class Refreshed(val atMs: Long) : TargetRefreshFeedback

    data class Failed(val message: String?) : TargetRefreshFeedback
}

private data class QuotaWindowSpec(
    val label: String,
    val window: RateLimitWindow,
)

private data class ProviderRowModel(
    val id: String,
    val name: String,
    val modelCount: Int?,
    val connected: Boolean,
    val hasLocalCredential: Boolean,
)

private data class UsageSlice(
    val label: String,
    val value: Long,
    val color: Color,
)

@Composable
private fun V1SubscriptionsScreen(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val scope = rememberCoroutineScope()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val catalogState by app.catalogRepository.state.collectAsState()
    val unusableProfiles by app.runtimeRegistry.unusableProfileIds.collectAsState()
    val codexUi by app.codexController.state.collectAsState()
    val antigravityUi by app.antigravityController.state.collectAsState()
    val allSessions by app.catalogRepository.allSessions.collectAsState()

    val usageViewModel: UsageViewModel =
        viewModel(
            key = "v1-subscriptions-usage",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        UsageViewModel(
                            repository = app.usage,
                            activeChats = { app.catalogRepository.allSessions.value },
                        ) as T
                },
        )
    val usageState by usageViewModel.state.collectAsState()

    val settingsViewModel: SettingsViewModel =
        viewModel(
            key = "v1-subscriptions-settings",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        SettingsViewModel(
                            catalog = app.catalogRepository,
                            preferences = app.preferences,
                            credentials = app.providerCredentials,
                            settings = app.settings,
                            registry = app.runtimeRegistry,
                            voskModels = app.voskModels,
                            providerDisconnectRejectedMessage = app.getString(AppR.string.provider_disconnect_rejected),
                            providerApiKeyTimeoutMessage = app.getString(AppR.string.provider_api_key_save_timeout),
                            providerApiKeyRuntimeUnavailableMessage = app.getString(AppR.string.provider_api_key_runtime_unavailable),
                        ) as T
                },
        )

    val codexSignInViewModel: CodexSignInViewModel =
        viewModel(
            key = "v1-subscriptions-codex-sign-in",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        CodexSignInViewModel(
                            target = app.codexTarget,
                            onSignedIn = { app.codexController.refresh() },
                        ) as T
                },
        )
    val codexSignInDialog by codexSignInViewModel.dialog.collectAsState()
    val settingsState by settingsViewModel.state.collectAsState()

    var refreshingAll by remember { mutableStateOf(false) }
    var refreshingIds by remember { mutableStateOf(emptySet<String>()) }
    var refreshToken by remember { mutableStateOf(0) }
    val refreshFeedback = remember { mutableStateMapOf<String, TargetRefreshFeedback>() }

    settingsViewModel.onProviderAuthCompleted = {
        refreshToken++
        app.catalogRepository.refreshProvidersOnly()
        scope.launch {
            app.runtimeRegistry.targetFor(LocalAgent.OPEN_CODE)?.refreshRateLimits()
        }
    }
    settingsViewModel.onLocalRuntimeRestartNeeded = {
        scope.launch {
            app.localRuntimeManager.restart()
            app.catalogRepository.refreshProvidersOnly()
        }
    }

    val storedCredentialIds by
        produceState<Set<String>>(
            initialValue = emptySet(),
            catalogState,
            refreshToken,
        ) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching { app.providerCredentials.credentials().keys }.getOrDefault(emptySet())
                }
        }

    LaunchedEffect(Unit) {
        app.codexController.refresh()
        app.antigravityController.refresh()
        settingsViewModel.refreshProviderAuth()
    }
    val sessionCount = allSessions.size
    LaunchedEffect(sessionCount) {
        if (sessionCount > 0) usageViewModel.reload()
    }

    fun refreshTarget(target: RuntimeTarget) {
        if (!target.canRefreshRateLimits || target.id in refreshingIds) return
        refreshingIds = refreshingIds + target.id
        refreshFeedback.remove(target.id)
        scope.launch {
            val result = runCatching { target.refreshRateLimits() }
            val error = result.exceptionOrNull()
            refreshFeedback[target.id] =
                if (error != null) {
                    TargetRefreshFeedback.Failed(error.message)
                } else {
                    TargetRefreshFeedback.Refreshed(System.currentTimeMillis())
                }
            refreshingIds = refreshingIds - target.id
        }
    }

    fun refreshAll() {
        if (refreshingAll) return
        refreshingAll = true
        refreshToken++
        app.codexController.refresh()
        app.antigravityController.refresh()
        app.catalogRepository.refreshProvidersOnly()
        settingsViewModel.refreshProviderAuth()
        usageViewModel.reload()
        val frames =
            app.runtimeRegistry.targets.value.filter {
                it.canRefreshRateLimits && it.id !in refreshingIds
            }
        refreshingIds = refreshingIds + frames.map { it.id }
        scope.launch {
            try {
                coroutineScope {
                    frames.forEach { target ->
                        launch {
                            refreshFeedback.remove(target.id)
                            val result = runCatching { target.refreshRateLimits() }
                            val error = result.exceptionOrNull()
                            refreshFeedback[target.id] =
                                if (error != null) {
                                    TargetRefreshFeedback.Failed(error.message)
                                } else {
                                    TargetRefreshFeedback.Refreshed(System.currentTimeMillis())
                                }
                            refreshingIds = refreshingIds - target.id
                        }
                    }
                }
            } finally {
                refreshingAll = false
            }
        }
    }

    BackHandler(onBack = onBack)

    val quotaTargets = targets.filter { it.supportsRateLimits || it.rateLimits.value != null }
    val providerTargets = targets.filter { it.agent == LocalAgent.OPEN_CODE || it.type == RuntimeType.REMOTE }
    val busy = refreshingAll || refreshingIds.isNotEmpty()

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
                text = "订阅与用量",
                style = MCode.typography.title2,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新全部",
                onClick = { refreshAll() },
                enabled = !busy,
            )
        }
        if (busy || usageState.loading) {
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
                    text = if (busy) "正在刷新额度与账号状态…" else "正在读取 Token 用量…",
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
            item(key = "quota-section") {
                SectionHeader(
                    title = "运行时额度",
                    subtitle = "额度数据直接来自各运行时与账号提供方；未返回的字段不会显示或估算。",
                )
            }
            if (quotaTargets.isEmpty()) {
                item(key = "quota-empty") {
                    InfoCard("当前没有支持额度查询的运行时。")
                }
            } else {
                items(quotaTargets, key = { "quota-${it.id}" }) { target ->
                    QuotaCard(
                        target = target,
                        codexUi = codexUi,
                        antigravityUi = antigravityUi,
                        refreshing = target.id in refreshingIds,
                        feedback = refreshFeedback[target.id],
                        onRefresh = { refreshTarget(target) },
                    )
                }
            }

            item(key = "accounts-section") {
                SectionHeader(
                    title = "账号连接",
                    subtitle = "登录状态来自本机 Agent 控制器；OpenCode 提供商目录来自运行时或本地缓存。",
                )
            }
            item(key = "codex-account") {
                CodexAccountCard(
                    codex = codexUi,
                    onRefresh = { app.codexController.refresh() },
                    onSignIn = { codexSignInViewModel.open() },
                    onSignOut = { app.codexController.signOut() },
                )
            }
            item(key = "antigravity-account") {
                AntigravityAccountCard(
                    antigravity = antigravityUi,
                    onRefresh = { app.antigravityController.refresh() },
                    onBeginAuth = { app.antigravityController.beginAuth() },
                    onSubmitCode = { code -> app.antigravityController.submitAuthCode(code) },
                    onCancelAuth = { app.antigravityController.cancelAuth() },
                    onLogout = { app.antigravityController.logout() },
                )
            }
            if (providerTargets.isEmpty()) {
                item(key = "providers-empty") {
                    InfoCard("未发现 OpenCode 或远程运行时目标。")
                }
            } else {
                items(providerTargets, key = { "provider-${it.id}" }) { target ->
                    ProviderAccountCard(
                        app = app,
                        target = target,
                        catalogState = catalogState,
                        settingsState = settingsState,
                        isSelected = selectedTarget?.id == target.id,
                        storedCredentialIds = storedCredentialIds,
                        refreshToken = refreshToken,
                        onOpenLogin = { settingsViewModel.openProviderAuth(OPENCODE_GO_PROVIDER_ID) },
                        onDisconnect = { settingsViewModel.disconnectProvider(OPENCODE_GO_PROVIDER_ID) },
                        onRefreshAuth = settingsViewModel::refreshProviderAuth,
                    )
                }
            }
            if (unusableProfiles.isNotEmpty()) {
                item(key = "unusable-profiles") {
                    MInlineBanner(
                        text = "有 ${unusableProfiles.size} 个已保存的远程连接配置不可用（端点格式无效或已失效）。",
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "usage-section") {
                SectionHeader(
                    title = "Token 用量",
                    subtitle = "根据本机运行时记录的每轮对话用量统计；无法读取或不支持统计的对话不会计入。",
                )
            }
            item(key = "usage-range") {
                UsageRangeSelector(
                    selected = usageState.range,
                    onRangeChange = usageViewModel::setRange,
                )
            }
            if (usageState.loading) {
                item(key = "usage-loading") {
                    UsageLoadingCard(state = usageState)
                }
            }
            val report = usageState.report
            if (report == null) {
                if (!usageState.loading) {
                    item(key = "usage-initial") {
                        LoadingCard("正在读取对话用量…")
                    }
                }
            } else {
                if (report.totals.turns == 0) {
                    item(key = "usage-empty") {
                        MEmptyState(
                            icon = Icons.Rounded.BarChart,
                            title = "暂无用量记录",
                            body = "所选时间范围内没有可统计的对话 Token 用量。",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    item(key = "usage-summary") {
                        UsageSummaryCard(report = report)
                    }
                    item(key = "usage-daily") {
                        UsageDailyCard(report = report)
                    }
                    if (report.totals.tokens > 0) {
                        item(key = "usage-mix") {
                            UsageTokenMixCard(report = report)
                        }
                    }
                    if (report.models.isNotEmpty()) {
                        item(key = "usage-models") {
                            UsageBreakdownCard(
                                title = "按模型",
                                shares = report.models,
                                totalTokens = report.totals.tokens,
                            ) { key -> modelShareLabel(key) }
                        }
                    }
                    if (report.agents.size > 1 || report.agents.any { it.key.isEmpty() }) {
                        item(key = "usage-agents") {
                            UsageBreakdownCard(
                                title = "按 Agent",
                                shares = report.agents,
                                totalTokens = report.totals.tokens,
                            ) { key -> agentDisplayName(key) }
                        }
                    }
                    if (report.topChats.isNotEmpty()) {
                        item(key = "usage-top-header") {
                            Text(
                                text = "用量最多的对话",
                                style = MCode.typography.title3,
                                color = colors.textPrimary,
                            )
                        }
                        items(report.topChats, key = { "usage-chat-${it.ref.runtimeId}/${it.ref.session.id}" }) { row ->
                            TopChatCard(row = row, totalTokens = report.totals.tokens)
                        }
                    }
                }
                val notes = usageNotes(report)
                if (notes.isNotEmpty()) {
                    item(key = "usage-notes") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            notes.forEach { (tone, text) ->
                                MInlineBanner(
                                    text = text,
                                    tone = tone,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    codexSignInDialog?.let { dialog ->
        CodexAuthDialog(
            state = dialog,
            onSelectMethod = codexSignInViewModel::selectMethod,
            onApiKeyChange = codexSignInViewModel::updateApiKey,
            onSubmit = codexSignInViewModel::submit,
            onDismiss = codexSignInViewModel::dismiss,
        )
    }

    settingsState.providerAuthDialog?.let { dialog ->
        V1ProviderAuthDialog(
            state = dialog,
            onSelectMethod = settingsViewModel::selectProviderAuthMethod,
            onInputChange = settingsViewModel::updateProviderAuthInput,
            onApiKeyChange = settingsViewModel::updateProviderApiKey,
            onSubmit = settingsViewModel::submitProviderAuth,
            onCompleteCode = settingsViewModel::completeProviderOAuth,
            onDismiss = settingsViewModel::dismissProviderAuth,
        )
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

@Composable
private fun InfoCard(text: String) {
    MCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MCode.typography.callout,
            color = MCode.colors.textSecondary,
        )
    }
}

@Composable
private fun LoadingCard(text: String) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colors.accent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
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

@Composable
private fun QuotaCard(
    target: RuntimeTarget,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
    refreshing: Boolean,
    feedback: TargetRefreshFeedback?,
    onRefresh: () -> Unit,
) {
    val colors = MCode.colors
    val stateFlow = remember(target) { target.state }
    val rateLimitsFlow = remember(target) { target.rateLimits }
    val state by stateFlow.collectAsState()
    val rateLimits by rateLimitsFlow.collectAsState()
    val snapshot = rateLimits

    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val agent = target.agent
                if (agent != null) {
                    AgentBrandBadge(
                        agent = agent,
                        contentDescription = agentDisplayName(agent.id),
                        size = 40.dp,
                    )
                } else {
                    MIconTile(
                        icon = Icons.Rounded.BarChart,
                        tint = colors.categorySubscription,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = target.displayName,
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        MBadge(
                            text = agentDisplayName(target.agent?.id.orEmpty()),
                            tint = colors.textSecondary,
                        )
                    }
                    Text(
                        text = "${quotaSourceLabel(target)} · ${runtimeStateLabel(state)}",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            if (snapshot == null) {
                Text(
                    text = quotaEmptyHint(target, state, codexUi, antigravityUi),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            } else if (snapshot.groups.isEmpty()) {
                Text(
                    text = "运行时返回了额度快照，但其中没有可显示的窗口数据。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                Text(
                    text = "更新于 ${formatDateTime(snapshot.updatedAtMs)}",
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
            } else {
                Text(
                    text = "来源：${quotaSourceLabel(target)} · 更新于 ${formatDateTime(snapshot.updatedAtMs)}",
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
                snapshot.groups.forEachIndexed { index, group ->
                    if (index > 0) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.divider),
                        )
                    }
                    QuotaGroupBlock(group = group)
                }
            }

            when (feedback) {
                is TargetRefreshFeedback.Failed -> {
                    MInlineBanner(
                        text = "刷新失败：${feedback.message?.takeIf(String::isNotBlank) ?: "未知错误"}",
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is TargetRefreshFeedback.Refreshed -> {
                    if (snapshot == null) {
                        Text(
                            text = "已于 ${formatDateTime(feedback.atMs)} 尝试刷新，仍未返回额度数据。",
                            style = MCode.typography.footnote,
                            color = colors.textTertiary,
                        )
                    }
                }
                null -> Unit
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (target.canRefreshRateLimits) {
                    MPrimaryButton(
                        text = "刷新额度",
                        onClick = onRefresh,
                        enabled = !refreshing,
                        loading = refreshing,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    )
                } else {
                    Text(
                        text = "此运行时无法主动刷新额度。",
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotaGroupBlock(group: RateLimitGroup) {
    val colors = MCode.colors
    val groupTitle = group.label?.takeIf { it.isNotBlank() } ?: group.id.ifBlank { "额度分组" }
    val windows =
        buildList {
            group.fiveHour?.let { add(QuotaWindowSpec("5 小时额度", it)) }
            group.weekly?.let { add(QuotaWindowSpec("每周额度", it)) }
            group.monthly?.let { add(QuotaWindowSpec("每月额度", it)) }
        }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = groupTitle,
            style = MCode.typography.bodyStrong,
            color = colors.textPrimary,
        )
        if (windows.isEmpty()) {
            Text(
                text = "该分组未提供窗口数据。",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        windows.forEach { spec ->
            val used = spec.window.usedPercent.coerceIn(0f, 100f)
            val remaining = 100f - used
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = spec.label,
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "已用 ${formatPercent(used)} · 剩余 ${formatPercent(remaining)}",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                MProgressBar(
                    fraction = used / 100f,
                    tone =
                        when {
                            used >= 90f -> MProgressTone.ERROR
                            used >= 70f -> MProgressTone.WARNING
                            else -> MProgressTone.ACCENT
                        },
                    contentDescription = "${spec.label}已用 ${formatPercent(used)}",
                )
                spec.window.resetsAtEpochSeconds?.let { resetsAt ->
                    Text(
                        text = "重置时间：${formatDateTime(resetsAt * 1000L)}",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

private data class AccountStatusBadge(
    val text: String,
    val tint: Color,
    val container: Color,
)

private data class AccountPrimaryAction(
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val loading: Boolean = false,
)

@Composable
private fun AccountCardShell(
    agent: LocalAgent?,
    fallbackIcon: ImageVector,
    title: String,
    subtitle: String,
    badge: AccountStatusBadge,
    primaryAction: AccountPrimaryAction,
    refreshEnabled: Boolean,
    onRefresh: () -> Unit,
    footer: String,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (agent != null) {
                    AgentBrandBadge(
                        agent = agent,
                        contentDescription = title,
                        size = 40.dp,
                    )
                } else {
                    MIconTile(icon = fallbackIcon, tint = colors.categoryMcp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                MBadge(
                    text = badge.text,
                    tint = badge.tint,
                    container = badge.container,
                )
            }
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MPrimaryButton(
                    text = primaryAction.text,
                    onClick = primaryAction.onClick,
                    enabled = primaryAction.enabled && !primaryAction.loading,
                    loading = primaryAction.loading,
                    modifier = Modifier.weight(1f),
                )
                MPillButton(
                    text = "刷新状态",
                    onClick = onRefresh,
                    enabled = refreshEnabled,
                    leadingIcon = Icons.Rounded.Refresh,
                    horizontalPadding = 10.dp,
                    height = MCode.sizes.touchTarget,
                    modifier = Modifier.weight(1f),
                )
            }
            extraContent?.invoke(this)
            Text(
                text = footer,
                style = MCode.typography.footnote,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun CodexAccountCard(
    codex: CodexUiState,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = MCode.colors
    val install = codex.install
    val installing = install as? CodexInstallStatus.Installing
    val failed = install as? CodexInstallStatus.Failed
    val badge =
        when {
            installing != null -> AccountStatusBadge("安装中", colors.warning, colors.warningSoft)
            failed != null -> AccountStatusBadge("安装失败", colors.error, colors.errorSoft)
            !codex.installed -> AccountStatusBadge("未安装", colors.textSecondary, colors.surfaceStrong)
            codex.signedIn -> AccountStatusBadge("已登录", colors.success, colors.successSoft)
            else -> AccountStatusBadge("未登录", colors.warning, colors.warningSoft)
        }
    val primaryAction =
        if (codex.signedIn) {
            AccountPrimaryAction(
                text = "退出登录",
                onClick = onSignOut,
                enabled = installing == null,
            )
        } else {
            AccountPrimaryAction(
                text = "登录",
                onClick = onSignIn,
                enabled = codex.installed && installing == null,
            )
        }

    AccountCardShell(
        agent = LocalAgent.CODEX,
        fallbackIcon = Icons.Rounded.Refresh,
        title = "Codex",
        subtitle = "OpenAI Codex 本地 Agent",
        badge = badge,
        primaryAction = primaryAction,
        refreshEnabled = installing == null,
        onRefresh = onRefresh,
        footer = "登录通过 Codex 官方登录方式完成；应用仅转交浏览器链接或保存本机 API 密钥。",
    ) {
        when {
            installing != null -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (installing.progress == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = "正在安装 Codex…",
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                    installing.progress?.let { progress ->
                        MProgressBar(
                            fraction = progress,
                            tone = MProgressTone.ACCENT,
                            contentDescription = "Codex 安装进度",
                        )
                    }
                    installing.step?.takeIf { it.isNotBlank() }?.let { step ->
                        Text(
                            text = step,
                            style = MCode.typography.footnote,
                            color = colors.textTertiary,
                        )
                    }
                }
            }
            failed != null -> {
                MInlineBanner(
                    text = "安装失败：${failed.message?.takeIf(String::isNotBlank) ?: "未知原因"}",
                    tone = MBannerTone.ERROR,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            !codex.installed -> {
                Text(
                    text = "Codex 尚未安装，无法登录。请先在环境或 Agent 设置中安装。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            }
            else -> {
                codex.version?.takeIf { it.isNotBlank() }?.let { version ->
                    KeyValueRow(label = "版本", value = version)
                }
                Text(
                    text = if (codex.signedIn) "已登录 OpenAI Codex 账号。" else "尚未登录 Codex，登录后可获取额度与模型。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun AntigravityAccountCard(
    antigravity: AntigravityControllerState,
    onRefresh: () -> Unit,
    onBeginAuth: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onCancelAuth: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = MCode.colors
    val installing = antigravity.install as? AntigravityInstallStatus.Installing
    val installFailed = antigravity.install as? AntigravityInstallStatus.Failed
    val installReady = antigravity.install as? AntigravityInstallStatus.Ready
    val installed = antigravity.installed || installReady != null
    val version = antigravity.version ?: installReady?.version
    val auth = antigravity.auth
    val authInProgress =
        auth is AntigravityAuthCoordinator.State.Starting ||
            auth is AntigravityAuthCoordinator.State.AwaitingBrowser ||
            auth is AntigravityAuthCoordinator.State.Verifying
    val badge =
        when {
            installing != null -> AccountStatusBadge("安装中", colors.warning, colors.warningSoft)
            installFailed != null -> AccountStatusBadge("安装失败", colors.error, colors.errorSoft)
            !installed -> AccountStatusBadge("未安装", colors.textSecondary, colors.surfaceStrong)
            auth is AntigravityAuthCoordinator.State.SignedIn -> AccountStatusBadge("已登录", colors.success, colors.successSoft)
            authInProgress -> AccountStatusBadge("登录中", colors.accent, colors.accentSoft)
            auth is AntigravityAuthCoordinator.State.Failed -> AccountStatusBadge("登录失败", colors.error, colors.errorSoft)
            else -> AccountStatusBadge("未登录", colors.warning, colors.warningSoft)
        }
    val primaryAction =
        when {
            auth is AntigravityAuthCoordinator.State.SignedIn ->
                AccountPrimaryAction(
                    text = "退出登录",
                    onClick = onLogout,
                    enabled = installing == null,
                )
            authInProgress ->
                AccountPrimaryAction(
                    text = "登录中…",
                    onClick = {},
                    enabled = false,
                    loading = true,
                )
            else ->
                AccountPrimaryAction(
                    text = "登录",
                    onClick = onBeginAuth,
                    enabled = installed && installing == null,
                )
        }

    AccountCardShell(
        agent = LocalAgent.ANTIGRAVITY,
        fallbackIcon = Icons.Rounded.Refresh,
        title = "Antigravity",
        subtitle = "Antigravity 本地 Agent",
        badge = badge,
        primaryAction = primaryAction,
        refreshEnabled = installing == null,
        onRefresh = onRefresh,
        footer = "登录通过 Antigravity 官方 CLI 完成；应用仅转交浏览器链接与授权码，不代理账号凭据。",
    ) {
        when {
            installing != null -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (installing.progress == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = "正在安装 Antigravity…",
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                    installing.progress?.let { progress ->
                        MProgressBar(
                            fraction = progress,
                            tone = MProgressTone.ACCENT,
                            contentDescription = "Antigravity 安装进度",
                        )
                    }
                    if (installing.step.isNotBlank()) {
                        Text(
                            text = installing.step,
                            style = MCode.typography.footnote,
                            color = colors.textTertiary,
                        )
                    }
                }
            }
            installFailed != null -> {
                MInlineBanner(
                    text = "安装失败：${installFailed.message}",
                    tone = MBannerTone.ERROR,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (installing == null) {
            if (!installed) {
                if (installFailed == null) {
                    Text(
                        text = "Antigravity 尚未安装，无法登录。请先在环境设置中安装。",
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
            } else {
                version?.takeIf { it.isNotBlank() }?.let { value ->
                    KeyValueRow(label = "版本", value = value)
                }
                when (auth) {
                    AntigravityAuthCoordinator.State.Idle -> {
                        Text(
                            text = "尚未登录 Antigravity，登录后可获取额度与模型。",
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                        )
                    }
                    AntigravityAuthCoordinator.State.Starting -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "正在启动 Antigravity 登录…",
                                    style = MCode.typography.callout,
                                    color = colors.textPrimary,
                                )
                            }
                            MPillButton(text = "取消登录", onClick = onCancelAuth)
                        }
                    }
                    is AntigravityAuthCoordinator.State.AwaitingBrowser -> {
                        AntigravityBrowserStep(
                            auth = auth,
                            onSubmitCode = onSubmitCode,
                            onCancelAuth = onCancelAuth,
                        )
                    }
                    AntigravityAuthCoordinator.State.Verifying -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "正在验证授权码…",
                                    style = MCode.typography.callout,
                                    color = colors.textPrimary,
                                )
                            }
                            MPillButton(text = "取消登录", onClick = onCancelAuth)
                        }
                    }
                    is AntigravityAuthCoordinator.State.Failed -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MInlineBanner(
                                text = "登录失败：${auth.message}",
                                tone = MBannerTone.ERROR,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (auth.transcript.isNotBlank()) {
                                Text(
                                    text = "CLI 输出（已脱敏）",
                                    style = MCode.typography.caption,
                                    color = colors.textTertiary,
                                )
                                SelectionContainer {
                                    Text(
                                        text = auth.transcript,
                                        style = MCode.typography.mono,
                                        color = colors.textSecondary,
                                        maxLines = 8,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(MCode.radii.sm))
                                                .background(colors.surfaceMuted)
                                                .padding(10.dp),
                                    )
                                }
                            }
                        }
                    }
                    is AntigravityAuthCoordinator.State.SignedIn -> {
                        Text(
                            text = "已登录（${auth.detail}）",
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AntigravityBrowserStep(
    auth: AntigravityAuthCoordinator.State.AwaitingBrowser,
    onSubmitCode: (String) -> Unit,
    onCancelAuth: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    var code by rememberSaveable(auth.url) { mutableStateOf("") }
    var openFailed by remember(auth.url) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "请打开浏览器完成 Google 登录，然后将页面显示的授权码粘贴到下方。",
            style = MCode.typography.callout,
            color = colors.textSecondary,
        )
        MPillButton(
            text = "在浏览器中打开",
            onClick = { openFailed = !UrlLauncher.openUrl(context, auth.url) },
            leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
        )
        if (openFailed) {
            MInlineBanner(
                text = "无法打开浏览器，请手动复制以下链接。",
                tone = MBannerTone.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SelectionContainer {
            Text(
                text = auth.url,
                style = MCode.typography.mono,
                color = colors.accent,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MCode.radii.sm))
                        .background(colors.surfaceMuted)
                        .padding(10.dp),
            )
        }
        MTextField(
            value = code,
            onValueChange = { code = it },
            label = "授权码",
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MPrimaryButton(
                text = "提交授权码",
                onClick = { onSubmitCode(code.trim()) },
                enabled = code.isNotBlank(),
                modifier = Modifier.weight(1f),
            )
            MPillButton(text = "取消登录", onClick = onCancelAuth)
        }
    }
}

@Composable
private fun ProviderAccountCard(
    app: AndCodeApplication,
    target: RuntimeTarget,
    catalogState: RuntimeCatalogState,
    settingsState: SettingsUiState,
    isSelected: Boolean,
    storedCredentialIds: Set<String>,
    refreshToken: Int,
    onOpenLogin: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshAuth: () -> Unit,
) {
    val colors = MCode.colors
    val scope = rememberCoroutineScope()
    val stateFlow = remember(target) { target.state }
    val state by stateFlow.collectAsState()
    var manualCatalog by remember(target) { mutableStateOf<ProviderCatalog?>(null) }
    var manualUpdatedAt by remember(target) { mutableStateOf<Long?>(null) }
    var manualError by remember(target) { mutableStateOf<String?>(null) }
    var refreshing by remember(target) { mutableStateOf(false) }

    LaunchedEffect(refreshToken) {
        manualCatalog = null
        manualUpdatedAt = null
        manualError = null
    }

    val cachedCatalog by
        produceState<ProviderCatalog?>(
            initialValue = null,
            target.id,
            catalogState.isRefreshing,
            refreshToken,
        ) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching { app.catalogRepository.cachedProviders(target.id) }.getOrNull()
                }
        }

    val liveCatalog = catalogState.providers.takeIf { catalogState.runtime?.id == target.id }
    val hasLiveCatalog = liveCatalog != null && (liveCatalog.all.isNotEmpty() || liveCatalog.connected.isNotEmpty())
    val effectiveCatalog = manualCatalog ?: if (hasLiveCatalog) liveCatalog else cachedCatalog
    val sourceNote =
        when {
            manualCatalog != null -> manualUpdatedAt?.let { "来源：刚刚刷新（${formatDateTime(it)}）" } ?: "来源：刚刚刷新"
            hasLiveCatalog -> "来源：运行时目录"
            cachedCatalog != null -> "来源：上次缓存的目录"
            else -> null
        }

    fun refreshProviders() {
        if (refreshing) return
        refreshing = true
        manualError = null
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { target.listProviders() } }
            result
                .onSuccess { catalog ->
                    manualCatalog = catalog
                    manualUpdatedAt = System.currentTimeMillis()
                }.onFailure { error ->
                    manualError = error.message?.takeIf(String::isNotBlank) ?: "未知错误"
                }
            refreshing = false
        }
    }

    val allById = effectiveCatalog?.all.orEmpty().associateBy { it.id }
    val connectedIds = effectiveCatalog?.connected.orEmpty().toSet()
    val localKeys = if (target.type == RuntimeType.LOCAL) storedCredentialIds else emptySet()
    val providerIds =
        buildList {
            effectiveCatalog?.all?.forEach { add(it.id) }
            connectedIds.forEach { add(it) }
            localKeys.forEach { add(it) }
        }.distinct()
    val providerRows =
        providerIds.map { id ->
            val provider = allById[id]
            ProviderRowModel(
                id = id,
                name = provider?.name?.takeIf { it.isNotBlank() } ?: id,
                modelCount = provider?.models?.size,
                connected = id in connectedIds,
                hasLocalCredential = id in localKeys,
            )
        }
    val openCodeGoConnected =
        OPENCODE_GO_PROVIDER_ID in connectedIds ||
            OPENCODE_GO_PROVIDER_ID in localKeys ||
            OPENCODE_GO_PROVIDER_ID in settingsState.connectedProviderIds
    val version =
        catalogState.health
            ?.takeIf { catalogState.runtime?.id == target.id }
            ?.version
            ?.takeIf { it.isNotBlank() }
            ?: settingsState.openCodeVersion?.takeIf { it.isNotBlank() }
    val badge =
        when {
            state is RuntimeState.Unavailable -> AccountStatusBadge("不可用", colors.error, colors.errorSoft)
            state is RuntimeState.Failed -> AccountStatusBadge("连接失败", colors.error, colors.errorSoft)
            state !is RuntimeState.Connected -> AccountStatusBadge(runtimeStateLabel(state), colors.warning, colors.warningSoft)
            openCodeGoConnected -> AccountStatusBadge("已登录", colors.success, colors.successSoft)
            else -> AccountStatusBadge("未登录", colors.warning, colors.warningSoft)
        }
    val primaryAction =
        if (openCodeGoConnected) {
            AccountPrimaryAction(
                text = "退出登录",
                onClick = onDisconnect,
                enabled = state !is RuntimeState.Unavailable && !refreshing,
            )
        } else {
            AccountPrimaryAction(
                text = "登录",
                onClick = onOpenLogin,
                enabled = state !is RuntimeState.Unavailable && !refreshing,
            )
        }
    val subtitle =
        listOfNotNull(
            agentDisplayName(target.agent?.id.orEmpty()).takeIf { it.isNotBlank() },
            if (target.type == RuntimeType.LOCAL) "本地" else "远程",
            runtimeStateLabel(state),
            if (isSelected) "当前默认" else null,
        ).joinToString(" · ")

    AccountCardShell(
        agent = target.agent,
        fallbackIcon = Icons.Rounded.Dns,
        title = target.displayName,
        subtitle = subtitle,
        badge = badge,
        primaryAction = primaryAction,
        refreshEnabled = !refreshing,
        onRefresh = {
            refreshProviders()
            onRefreshAuth()
        },
        footer = "OpenCode Go 使用 API Key 连接；密钥仅保存在本机并同步到运行环境。登录后会自动刷新套餐额度与模型目录。",
        content = {
            when (val current = state) {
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
                else -> Unit
            }
            version?.let { value ->
                KeyValueRow(label = "版本", value = value)
            }
            Text(
                text =
                    if (openCodeGoConnected) {
                        "已连接 OpenCode Go，可获取套餐额度与模型。"
                    } else {
                        "尚未登录 OpenCode Go，登录后可获取套餐额度与模型。"
                    },
                style = MCode.typography.callout,
                color = colors.textSecondary,
            )
            if (refreshing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "正在读取提供商目录…",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
            manualError?.let { error ->
                MInlineBanner(
                    text = "刷新提供商失败：$error",
                    tone = MBannerTone.ERROR,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            settingsState.oauthMessage?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    text = message,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        },
        extraContent = {
            Text(
                text = "提供商目录",
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            sourceNote?.let { note ->
                Text(
                    text = note,
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
            }
            if (providerRows.isEmpty()) {
                Text(
                    text = "尚未获取到提供商目录。",
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                if (state !is RuntimeState.Connected) {
                    Text(
                        text = "运行时尚未连接；连接后目录会自动更新。",
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            } else {
                providerRows.forEachIndexed { index, row ->
                    if (index > 0) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.divider),
                        )
                    }
                    ProviderRow(row = row)
                }
            }
        },
    )
}

@Composable
private fun ProviderRow(row: ProviderRowModel) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle =
                listOfNotNull(
                    row.id.takeIf { it != row.name },
                    row.modelCount?.let { "$it 个模型" },
                ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (row.connected) {
                MBadge(
                    text = "已连接",
                    tint = colors.success,
                    container = colors.successSoft,
                )
            }
            if (row.hasLocalCredential) {
                MBadge(
                    text = "已保存密钥",
                    tint = colors.accent,
                    container = colors.accentSoft,
                )
            }
            if (!row.connected && !row.hasLocalCredential) {
                MBadge(
                    text = "未连接",
                    tint = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun MTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
) {
    val colors = MCode.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MCode.typography.body.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.accent),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions =
                if (isPassword) {
                    KeyboardOptions(keyboardType = KeyboardType.Password)
                } else {
                    KeyboardOptions.Default
                },
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                            .clip(RoundedCornerShape(MCode.radii.sm))
                            .background(if (enabled) colors.surfaceMuted else colors.surfaceStrong)
                            .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.sm))
                            .padding(horizontal = MCode.spacing.sm, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun CodexAuthDialog(
    state: ProviderAuthDialogState,
    onSelectMethod: (Int) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val authorization = state.authorization
    val cancellable = !state.isSubmitting || authorization?.method == "auto"

    Dialog(
        onDismissRequest = { if (cancellable) onDismiss() },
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
            ) {
                Column(
                    modifier =
                        Modifier
                            .padding(MCode.spacing.lg)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "登录 ${state.providerName}",
                        style = MCode.typography.title2,
                        color = colors.textPrimary,
                    )
                    when {
                        authorization != null -> {
                            if (state.failed) {
                                MInlineBanner(
                                    text = state.error?.takeIf(String::isNotBlank) ?: "登录失败，请重试。",
                                    tone = MBannerTone.ERROR,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                MPrimaryButton(
                                    text = "关闭并重试",
                                    onClick = onDismiss,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text = "请在浏览器中完成登录；完成后本页面会自动继续。",
                                    style = MCode.typography.callout,
                                    color = colors.textSecondary,
                                )
                                if (authorization.instructions.isNotBlank()) {
                                    SelectionContainer {
                                        Text(
                                            text = authorization.instructions,
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(MCode.radii.sm))
                                                    .background(colors.surfaceMuted)
                                                    .padding(10.dp),
                                        )
                                    }
                                }
                                extractConfirmationCode(authorization.instructions)?.let { codeText ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "确认码",
                                            style = MCode.typography.caption,
                                            color = colors.textTertiary,
                                        )
                                        SelectionContainer {
                                            Text(
                                                text = codeText,
                                                style = MCode.typography.title3,
                                                color = colors.textPrimary,
                                            )
                                        }
                                    }
                                }
                                var browserFailed by remember(authorization.url) { mutableStateOf(false) }
                                LaunchedEffect(authorization.url) {
                                    browserFailed = !UrlLauncher.openUrl(context, authorization.url)
                                }
                                if (browserFailed) {
                                    MInlineBanner(
                                        text = "无法自动打开浏览器，请手动复制以下链接到浏览器打开。",
                                        tone = MBannerTone.WARNING,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                SelectionContainer {
                                    Text(
                                        text = authorization.url,
                                        style = MCode.typography.mono,
                                        color = colors.accent,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(MCode.radii.sm))
                                                .background(colors.surfaceMuted)
                                                .padding(10.dp),
                                    )
                                }
                                MPillButton(
                                    text = "重新打开浏览器",
                                    onClick = { browserFailed = !UrlLauncher.openUrl(context, authorization.url) },
                                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                                )
                                if (authorization.method == "auto") {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (state.isSubmitting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = colors.accent,
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(
                                            text = if (state.isSubmitting) "正在等待浏览器完成登录…" else "等待登录结果…",
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                                MPillButton(
                                    text = "取消登录",
                                    onClick = onDismiss,
                                    enabled = cancellable,
                                )
                            }
                        }
                        state.methodIndex == null -> {
                            Text(
                                text = "请选择登录方式：",
                                style = MCode.typography.callout,
                                color = colors.textSecondary,
                            )
                            if (state.methods.isEmpty()) {
                                MInlineBanner(
                                    text = "未获取到可用的登录方式，请关闭后重试。",
                                    tone = MBannerTone.ERROR,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                MPillButton(text = "关闭", onClick = onDismiss)
                            } else {
                                state.methods.forEachIndexed { index, method ->
                                    MPrimaryButton(
                                        text = codexMethodLabel(method),
                                        onClick = { onSelectMethod(index) },
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                MPillButton(text = "取消", onClick = onDismiss)
                            }
                        }
                        else -> {
                            val method = state.selectedMethod
                            if (method == null) {
                                Text(
                                    text = "未选择登录方式。",
                                    style = MCode.typography.callout,
                                    color = colors.textSecondary,
                                )
                                MPillButton(text = "取消", onClick = onDismiss)
                            } else if (method.type == "api") {
                                MTextField(
                                    value = state.apiKey,
                                    onValueChange = onApiKeyChange,
                                    label = "API 密钥",
                                    isPassword = true,
                                    enabled = !state.isSubmitting,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = "API 密钥仅保存在本机，用于登录 Codex。",
                                    style = MCode.typography.footnote,
                                    color = colors.textTertiary,
                                )
                                if (state.failed) {
                                    MInlineBanner(
                                        text = state.error?.takeIf(String::isNotBlank) ?: "登录失败，请重试。",
                                        tone = MBannerTone.ERROR,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MPrimaryButton(
                                        text = "登录",
                                        onClick = onSubmit,
                                        enabled = state.apiKey.isNotBlank() && !state.isSubmitting,
                                        loading = state.isSubmitting,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MPillButton(
                                        text = "取消",
                                        onClick = onDismiss,
                                        enabled = cancellable,
                                    )
                                }
                            } else {
                                Text(
                                    text = "正在通过浏览器发起登录…",
                                    style = MCode.typography.callout,
                                    color = colors.textSecondary,
                                )
                                if (state.isSubmitting) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = colors.accent,
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "正在等待浏览器登录…",
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                                if (state.failed) {
                                    MInlineBanner(
                                        text = state.error?.takeIf(String::isNotBlank) ?: "登录失败，请重试。",
                                        tone = MBannerTone.ERROR,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    MPrimaryButton(
                                        text = "重试登录",
                                        onClick = onSubmit,
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                MPillButton(
                                    text = "取消",
                                    onClick = onDismiss,
                                    enabled = cancellable,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageRangeSelector(
    selected: UsageRange,
    onRangeChange: (UsageRange) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UsageRange.entries.forEach { range ->
            MPillButton(
                text = rangeLabel(range),
                selected = selected == range,
                onClick = { onRangeChange(range) },
            )
        }
    }
}

@Composable
private fun UsageLoadingCard(state: UsageUiState) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text =
                        if (state.total > 0) {
                            "正在读取对话用量：${state.read} / ${state.total}"
                        } else {
                            "正在读取对话用量…"
                        },
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            if (state.total > 0) {
                MProgressBar(
                    fraction = state.read.toFloat() / state.total,
                    tone = MProgressTone.ACCENT,
                    contentDescription = "读取进度 ${state.read} / ${state.total}",
                )
            }
        }
    }
}

@Composable
private fun UsageSummaryCard(report: UsageReport) {
    val colors = MCode.colors
    val totals = report.totals
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "总 Token 数",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = formatTokens(totals.tokens),
                        style = MCode.typography.title1,
                        color = colors.textPrimary,
                        modifier =
                            Modifier.semantics {
                                contentDescription = "共 ${String.format(Locale.getDefault(), "%,d", totals.tokens)} 个 Token"
                            },
                    )
                }
                totals.cost?.let { cost ->
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "费用",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = formatUsd(cost),
                            style = MCode.typography.title2,
                            color = colors.accent,
                        )
                    }
                }
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.divider),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryStat(
                    label = "对话",
                    value = report.activeChats.toString(),
                    modifier = Modifier.weight(1f),
                )
                SummaryStat(
                    label = "轮次",
                    value = totals.turns.toString(),
                    modifier = Modifier.weight(1f),
                )
                SummaryStat(
                    label = "日均",
                    value = formatTokens(report.dailyAverage),
                    modifier = Modifier.weight(1f),
                )
                SummaryStat(
                    label = "缓存命中",
                    value = totals.cacheHitRate?.let { "${(it * 100).roundToInt()}%" } ?: "—",
                    modifier = Modifier.weight(1f),
                    valueDescription = if (totals.cacheHitRate == null) "无数据" else null,
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueDescription: String? = null,
) {
    val colors = MCode.colors
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = value,
            style = MCode.typography.title3,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                if (valueDescription != null) {
                    Modifier.semantics { contentDescription = valueDescription }
                } else {
                    Modifier
                },
        )
        Text(
            text = label,
            style = MCode.typography.caption,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UsageDailyCard(report: UsageReport) {
    val colors = MCode.colors
    val days = report.days
    val busiest = report.busiestDay
    val dateFormat =
        remember {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
        }
    val shortDateFormat =
        remember {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(Locale.getDefault())
        }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "每日用量",
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            if (busiest != null) {
                Column {
                    Text(
                        text = "用量最高：${busiest.date.format(dateFormat)}",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    Text(
                        text =
                            listOfNotNull(
                                "${formatTokens(busiest.totals.tokens)} Token",
                                "${busiest.totals.turns} 轮",
                                busiest.totals.cost?.let { formatUsd(it) },
                            ).joinToString(" · "),
                        style = MCode.typography.subhead,
                        color = colors.textPrimary,
                    )
                }
            } else {
                Text(
                    text = "所选时间范围内没有 Token 用量记录。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            DailyBarChart(days = days, maxTokens = days.maxOfOrNull { it.totals.tokens }?.coerceAtLeast(1L) ?: 1L, busiest = busiest)
            if (days.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = days.first().date.format(shortDateFormat),
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "日均 ${formatTokens(report.dailyAverage)}",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = days.last().date.format(shortDateFormat),
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyBarChart(
    days: List<DayUsage>,
    maxTokens: Long,
    busiest: DayUsage?,
) {
    val barColor = MCode.colors.accent
    val emptyColor = MCode.colors.surfaceStrong
    val dateFormat =
        remember {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
        }
    val description =
        if (busiest != null) {
            "每日 Token 用量图表，最高为 ${busiest.date.format(dateFormat)}，${busiest.totals.tokens} Token"
        } else {
            "每日 Token 用量图表，暂无用量"
        }
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(128.dp)
                .semantics { contentDescription = description },
    ) {
        if (days.isEmpty()) return@Canvas
        val slot = size.width / days.size
        val barWidth = (slot * 0.65f).coerceAtLeast(1f)
        val radius = CornerRadius(minOf(barWidth / 2f, 3.dp.toPx()))
        val minHeight = 2.dp.toPx()
        days.forEachIndexed { index, day ->
            val height =
                if (day.totals.tokens <= 0L) {
                    minHeight
                } else {
                    (day.totals.tokens.toFloat() / maxTokens.toFloat() * size.height).coerceAtLeast(minHeight)
                }
            val left = index * slot + (slot - barWidth) / 2f
            drawRoundRect(
                color = if (day.totals.tokens <= 0L) emptyColor else barColor,
                topLeft = Offset(left, size.height - height),
                size = Size(barWidth, height),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun UsageTokenMixCard(report: UsageReport) {
    val colors = MCode.colors
    val totals = report.totals
    val slices =
        listOf(
            UsageSlice("输入", totals.input, colors.accent),
            UsageSlice("输出", totals.output, colors.success),
            UsageSlice("思考", totals.reasoning, colors.warning),
            UsageSlice("缓存读取", totals.cacheRead, colors.categoryMcp),
            UsageSlice("缓存写入", totals.cacheWrite, colors.categorySubscription),
        ).filter { it.value > 0 }
    if (slices.isEmpty() || totals.tokens <= 0) return
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Token 构成",
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(MCode.radii.full)),
            ) {
                slices.forEach { slice ->
                    Box(
                        modifier =
                            Modifier
                                .weight(slice.value.toFloat())
                                .fillMaxHeight()
                                .background(slice.color),
                    )
                }
            }
            slices.forEach { slice ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(MCode.radii.full))
                                .background(slice.color),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MCode.typography.footnote,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatTokens(slice.value),
                        style = MCode.typography.footnote,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${(slice.value * 100.0 / totals.tokens).roundToInt()}%",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(44.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageBreakdownCard(
    title: String,
    shares: List<UsageShare>,
    totalTokens: Long,
    label: (String) -> String,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            shares.forEach { share ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label(share.key),
                            style = MCode.typography.subhead,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        share.totals.cost?.let { cost ->
                            Text(
                                text = formatUsd(cost),
                                style = MCode.typography.footnote,
                                color = colors.accent,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = formatTokens(share.totals.tokens),
                            style = MCode.typography.footnote,
                            color = colors.textPrimary,
                        )
                    }
                    MProgressBar(
                        fraction = if (totalTokens <= 0L) 0f else share.totals.tokens.toFloat() / totalTokens.toFloat(),
                        tone = MProgressTone.ACCENT,
                    )
                    Text(
                        text = "${share.chats} 个对话 · ${share.totals.turns} 轮",
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopChatCard(
    row: ChatUsageRow,
    totalTokens: Long,
) {
    val colors = MCode.colors
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.ref.session.title.ifBlank { "未命名对话" },
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatTokens(row.totals.tokens),
                    style = MCode.typography.subhead,
                    color = colors.textPrimary,
                )
            }
            Text(
                text =
                    listOfNotNull(
                        agentDisplayName(row.ref.agent?.id.orEmpty()),
                        "${row.totals.turns} 轮",
                        row.totals.cost?.let { formatUsd(it) },
                    ).joinToString(" · "),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MProgressBar(
                fraction = if (totalTokens <= 0L) 0f else row.totals.tokens.toFloat() / totalTokens.toFloat(),
                tone = MProgressTone.NEUTRAL,
            )
        }
    }
}

private fun usageNotes(report: UsageReport): List<Pair<MBannerTone, String>> =
    buildList {
        if (report.includesCodex) {
            add(MBannerTone.INFO to "说明：Codex 对话的费用未记录，Token 用量来自本机记录。")
        }
        if (report.untrackedChats > 0) {
            add(MBannerTone.INFO to "有 ${report.untrackedChats} 个对话来自暂不支持用量统计的 Agent，未计入统计。")
        }
        if (report.unreadableChats > 0) {
            add(MBannerTone.WARNING to "有 ${report.unreadableChats} 个对话无法读取，未计入统计。")
        }
    }

private fun rangeLabel(range: UsageRange): String =
    when (range) {
        UsageRange.WEEK -> "近 7 天"
        UsageRange.MONTH -> "近 30 天"
        UsageRange.QUARTER -> "近 90 天"
        UsageRange.ALL -> "全部"
    }

private fun modelShareLabel(key: String): String = if (key.isBlank()) "未知模型" else key

private fun agentDisplayName(key: String): String =
    when (key) {
        LocalAgent.OPEN_CODE.id -> "OpenCode"
        LocalAgent.CODEX.id -> "Codex"
        LocalAgent.ANTIGRAVITY.id -> "Antigravity"
        "" -> "OpenCode 服务器"
        else -> key
    }

private fun quotaSourceLabel(target: RuntimeTarget): String =
    when {
        target.agent == LocalAgent.OPEN_CODE && target.type == RuntimeType.REMOTE -> "远程 OpenCode 运行时"
        target.agent == LocalAgent.OPEN_CODE -> "OpenCode Go"
        target.agent == LocalAgent.CODEX -> "Codex 账号"
        target.agent == LocalAgent.ANTIGRAVITY -> "Antigravity 账号"
        else -> "运行时"
    }

private fun runtimeStateLabel(state: RuntimeState): String =
    when (state) {
        RuntimeState.Disconnected -> "未连接"
        RuntimeState.Connecting -> "连接中"
        is RuntimeState.Connected -> "已连接"
        is RuntimeState.Unavailable -> "不可用"
        is RuntimeState.Failed -> "连接失败"
    }

private fun quotaEmptyHint(
    target: RuntimeTarget,
    state: RuntimeState,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): String {
    if (!target.supportsRateLimits) return "当前运行时不提供额度数据。"
    if (!target.canRefreshRateLimits) return "当前运行时/账号不提供额度数据。"
    return when (target.agent) {
        LocalAgent.CODEX -> {
            val install = codexUi.install
            val installed = codexUi.installed || state is RuntimeState.Connected
            when {
                install is CodexInstallStatus.Installing -> "Codex 正在安装，完成安装后可刷新额度。"
                !installed -> "Codex 尚未安装，无法获取额度数据。"
                !codexUi.signedIn -> "Codex 尚未登录，登录后可获取额度数据。"
                state is RuntimeState.Connected -> "尚未获取到 Codex 额度数据，点击刷新重试。"
                else -> "Codex 当前${runtimeStateLabel(state)}，无法获取额度数据。"
            }
        }
        LocalAgent.ANTIGRAVITY -> {
            val install = antigravityUi.install
            val auth = antigravityUi.auth
            val installed =
                antigravityUi.installed ||
                    install is AntigravityInstallStatus.Ready ||
                    state is RuntimeState.Connected
            when {
                install is AntigravityInstallStatus.Installing -> "Antigravity 正在安装，完成安装后可刷新额度。"
                !installed -> "Antigravity 尚未安装，无法获取额度数据。"
                auth is AntigravityAuthCoordinator.State.SignedIn && state is RuntimeState.Connected ->
                    "尚未获取到 Antigravity 额度数据，点击刷新重试。"
                auth is AntigravityAuthCoordinator.State.SignedIn ->
                    "Antigravity 当前${runtimeStateLabel(state)}，无法获取额度数据。"
                auth is AntigravityAuthCoordinator.State.Failed -> "Antigravity 登录失败，无法获取额度数据。"
                auth is AntigravityAuthCoordinator.State.Starting ||
                    auth is AntigravityAuthCoordinator.State.AwaitingBrowser ||
                    auth is AntigravityAuthCoordinator.State.Verifying -> "Antigravity 正在登录，完成登录后可刷新额度。"
                else -> "Antigravity 尚未登录，登录后可获取额度数据。"
            }
        }
        LocalAgent.OPEN_CODE -> {
            if (state is RuntimeState.Connected) {
                "尚未获取到 OpenCode Go 额度数据，可能尚未配置对应的 API 密钥。点击刷新重试。"
            } else {
                "本地 OpenCode 运行时当前${runtimeStateLabel(state)}，无法获取额度数据。"
            }
        }
        null -> "尚未获取额度数据，点击刷新重试。"
    }
}

private fun codexMethodLabel(method: ProviderAuthMethod): String {
    if (method.type == "oauth") return "浏览器登录 ChatGPT"
    if (method.type == "api") return "使用 API 密钥"
    return method.label.takeIf { it.isNotBlank() } ?: "其他登录方式"
}

private fun extractConfirmationCode(instructions: String): String? {
    val marker = instructions.substringAfterLast(':', missingDelimiterValue = "").trim()
    return marker.takeIf { candidate ->
        candidate.isNotBlank() && candidate.length <= 32 && candidate.none(Char::isWhitespace)
    }
}

private fun formatPercent(value: Float): String {
    val clamped = value.coerceIn(0f, 100f)
    val rounded = clamped.roundToInt()
    return if (abs(clamped - rounded) < 0.05f) {
        "$rounded%"
    } else {
        String.format(Locale.US, "%.1f%%", clamped)
    }
}

private fun formatTokens(count: Long): String =
    when {
        count < 1_000L -> count.toString()
        count < 1_000_000L -> String.format(Locale.US, "%.1fk", count / 1_000.0)
        else -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    }

private fun formatUsd(amount: Double): String =
    if (amount >= 0.01 || amount == 0.0) {
        String.format(Locale.US, "$%.2f", amount)
    } else {
        String.format(Locale.US, "$%.4f", amount)
    }

private fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
