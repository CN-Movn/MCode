package com.movn.mcode.v1.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.onboarding.V1OnboardingStep
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.repository.RuntimeCatalogState
import com.yugahashimoto.andcode.feature.settings.ProviderAuthNotice
import com.yugahashimoto.andcode.feature.settings.SettingsUiState
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AntigravityAuthCoordinator
import com.yugahashimoto.andcode.runtime.local.AntigravityControllerState
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexUiState

@Composable
internal fun V1AuthStep(
    selectedAgents: Set<LocalAgent>,
    installedAgents: Set<LocalAgent>,
    progress: V1OnboardingProgress,
    settingsState: SettingsUiState,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
    onSkipAuth: (LocalAgent) -> Unit,
    onClearAuthSkip: (LocalAgent) -> Unit,
    onOpenCodeOpenProviderAuth: (String) -> Unit,
    onOpenCodeDisconnectProvider: (String) -> Unit,
    onOpenCodeRefresh: () -> Unit,
    onCodexSignIn: () -> Unit,
    onCodexSignOut: () -> Unit,
    onAntigravitySignIn: () -> Unit,
    onAntigravitySubmitCode: (String) -> Unit,
    onAntigravityCancel: () -> Unit,
    onAntigravitySignOut: () -> Unit,
    onRefreshAgentStates: () -> Unit,
) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_auth_title),
            body = stringResource(R.string.v1_onboarding_auth_body),
        )
        if (selectedAgents.isEmpty()) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_agents_required),
                tone = MBannerTone.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val ordered = v1AgentDisplayOrder.filter { it in selectedAgents }
        ordered.forEach { agent ->
            when (agent) {
                LocalAgent.OPEN_CODE ->
                    OpenCodeAuthCard(
                        installed = agent in installedAgents,
                        skipped = progress.isAuthSkipped(agent),
                        state = settingsState,
                        onSkip = { onSkipAuth(agent) },
                        onClearSkip = { onClearAuthSkip(agent) },
                        onOpenProviderAuth = onOpenCodeOpenProviderAuth,
                        onDisconnectProvider = onOpenCodeDisconnectProvider,
                        onRefresh = onOpenCodeRefresh,
                    )
                LocalAgent.CODEX ->
                    CodexAuthCard(
                        installed = agent in installedAgents,
                        skipped = progress.isAuthSkipped(agent),
                        codex = codexUi,
                        onSignIn = onCodexSignIn,
                        onSignOut = onCodexSignOut,
                        onSkip = { onSkipAuth(agent) },
                        onClearSkip = { onClearAuthSkip(agent) },
                    )
                LocalAgent.ANTIGRAVITY ->
                    AntigravityAuthCard(
                        installed = agent in installedAgents,
                        skipped = progress.isAuthSkipped(agent),
                        state = antigravityUi,
                        onBeginAuth = onAntigravitySignIn,
                        onSubmitCode = onAntigravitySubmitCode,
                        onCancelAuth = onAntigravityCancel,
                        onSignOut = onAntigravitySignOut,
                        onSkip = { onSkipAuth(agent) },
                        onClearSkip = { onClearAuthSkip(agent) },
                    )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.v1_onboarding_auth_privacy_note),
                style = MCode.typography.footnote,
                color = colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
        }
        MPillButton(
            text = stringResource(R.string.v1_onboarding_auth_refresh_status),
            onClick = onRefreshAgentStates,
            leadingIcon = Icons.Rounded.Refresh,
        )
    }
}

@Composable
private fun AuthCardHeader(
    agent: LocalAgent,
    description: String,
    badgeText: String?,
    badgeTint: Color?,
    badgeContainer: Color?,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MIconTile(
            icon =
                when (agent) {
                    LocalAgent.OPEN_CODE -> Icons.Rounded.Terminal
                    LocalAgent.CODEX -> Icons.Rounded.SmartToy
                    LocalAgent.ANTIGRAVITY -> Icons.Rounded.Shield
                },
            tint =
                when (agent) {
                    LocalAgent.OPEN_CODE -> colors.categoryTerminal
                    LocalAgent.CODEX -> colors.categorySubscription
                    LocalAgent.ANTIGRAVITY -> colors.categoryGit
                },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(agent.displayNameRes),
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!badgeText.isNullOrBlank()) {
                    MBadge(
                        text = badgeText,
                        tint = badgeTint ?: colors.textSecondary,
                        container = badgeContainer ?: colors.surfaceStrong,
                    )
                }
            }
            Text(
                text = description,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenCodeAuthCard(
    installed: Boolean,
    skipped: Boolean,
    state: SettingsUiState,
    onSkip: () -> Unit,
    onClearSkip: () -> Unit,
    onOpenProviderAuth: (String) -> Unit,
    onDisconnectProvider: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = MCode.colors
    val providers = remember(state.availableProviders) { state.availableProviders.sortedBy { it.name.lowercase() } }
    val connectedIds = state.connectedProviderIds
    val connected = connectedIds.isNotEmpty()
    val providerNames =
        remember(providers, connectedIds) {
            connectedIds.sorted().joinToString(", ") { id ->
                providers.firstOrNull { it.id == id }?.name?.takeIf(String::isNotBlank) ?: id
            }
        }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val (badgeText, badgeTint, badgeContainer) =
        when {
            !installed ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.textSecondary,
                    colors.surfaceStrong,
                )
            connected ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_connected_badge),
                    colors.success,
                    colors.successSoft,
                )
            skipped ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_skipped_badge),
                    colors.warning,
                    colors.warningSoft,
                )
            else ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.warning,
                    colors.warningSoft,
                )
        }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AuthCardHeader(
                agent = LocalAgent.OPEN_CODE,
                description = stringResource(R.string.v1_onboarding_auth_opencode_desc),
                badgeText = badgeText,
                badgeTint = badgeTint,
                badgeContainer = badgeContainer,
            )
            if (!installed) {
                Text(
                    text = stringResource(R.string.v1_onboarding_auth_not_installed),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                return@Column
            }
            when (state.providerAuthNotice) {
                ProviderAuthNotice.CONNECTED ->
                    MInlineBanner(
                        text = stringResource(R.string.v1_onboarding_auth_provider_connected_banner),
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ProviderAuthNotice.DISCONNECTED ->
                    MInlineBanner(
                        text = stringResource(R.string.v1_onboarding_auth_provider_disconnected_banner),
                        tone = MBannerTone.INFO,
                        modifier = Modifier.fillMaxWidth(),
                    )
                null -> Unit
            }
            state.oauthMessage?.takeIf(String::isNotBlank)?.let { message ->
                MInlineBanner(
                    text = message,
                    tone = MBannerTone.WARNING,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (skipped && !connected) {
                Text(
                    text = stringResource(R.string.v1_onboarding_auth_skipped_body),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                V1OnboardingSecondaryButton(
                    text = stringResource(R.string.v1_onboarding_auth_unskip_agent),
                    onClick = onClearSkip,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                if (connected) {
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_auth_opencode_connected_title),
                        text = stringResource(R.string.v1_onboarding_auth_opencode_connected_body, providerNames),
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    connectedIds.sorted().forEach { id ->
                        val name = providers.firstOrNull { it.id == id }?.name?.takeIf(String::isNotBlank) ?: id
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MCode.typography.bodyStrong,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = id,
                                    style = MCode.typography.caption,
                                    color = colors.textTertiary,
                                )
                            }
                            MPillButton(
                                text = stringResource(R.string.v1_onboarding_auth_change_provider),
                                onClick = { onOpenProviderAuth(id) },
                            )
                            MPillButton(
                                text = stringResource(R.string.v1_onboarding_auth_disconnect),
                                onClick = { onDisconnectProvider(id) },
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.v1_onboarding_auth_opencode_none_connected),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MPillButton(
                        text = stringResource(R.string.v1_onboarding_auth_select_provider),
                        onClick = { pickerOpen = true },
                        leadingIcon = Icons.Rounded.Search,
                        selected = !connected,
                    )
                    MPillButton(
                        text = stringResource(R.string.v1_onboarding_auth_refresh_providers),
                        onClick = onRefresh,
                        leadingIcon = Icons.Rounded.Refresh,
                    )
                    if (!connected) {
                        MPillButton(
                            text = stringResource(R.string.v1_onboarding_auth_skip_agent),
                            onClick = onSkip,
                        )
                    }
                }
                if (providers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.v1_onboarding_auth_no_providers),
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            }
        }
    }
    if (pickerOpen) {
        V1ProviderPickerDialog(
            providers = providers,
            connectedIds = connectedIds,
            onSelect = { providerId ->
                pickerOpen = false
                onOpenProviderAuth(providerId)
            },
            onRefresh = onRefresh,
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
private fun V1ProviderPickerDialog(
    providers: List<OpenCodeProvider>,
    connectedIds: Set<String>,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    var query by rememberSaveable { mutableStateOf("") }
    val filtered =
        remember(providers, query) {
            val needle = query.trim().lowercase()
            if (needle.isEmpty()) {
                providers
            } else {
                providers.filter {
                    it.name.lowercase().contains(needle) || it.id.lowercase().contains(needle)
                }
            }
        }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().imePadding().padding(16.dp),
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
                    modifier = Modifier.padding(MCode.spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.v1_onboarding_auth_select_provider),
                            style = MCode.typography.title2,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        MPillButton(
                            text = stringResource(R.string.v1_onboarding_auth_refresh_providers),
                            onClick = onRefresh,
                            leadingIcon = Icons.Rounded.Refresh,
                        )
                    }
                    V1OnboardingTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = stringResource(R.string.v1_onboarding_auth_search_provider),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (filtered.isEmpty()) {
                        Text(
                            text =
                                stringResource(
                                    if (providers.isEmpty()) {
                                        R.string.v1_onboarding_auth_no_providers
                                    } else {
                                        R.string.v1_onboarding_auth_no_results
                                    },
                                ),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                        )
                    } else {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState()),
                        ) {
                            filtered.forEach { provider ->
                                val connected = provider.id in connectedIds
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(MCode.radii.sm))
                                            .clickable(role = Role.Button) { onSelect(provider.id) }
                                            .padding(horizontal = 8.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = provider.name.ifBlank { provider.id },
                                            style = MCode.typography.bodyStrong,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text =
                                                if (connected) {
                                                    "${provider.id} · ${stringResource(R.string.v1_onboarding_auth_connected_badge)}"
                                                } else {
                                                    provider.id
                                                },
                                            style = MCode.typography.caption,
                                            color = if (connected) colors.success else colors.textTertiary,
                                        )
                                    }
                                    if (connected) {
                                        MBadge(
                                            text = stringResource(R.string.v1_onboarding_auth_connected_badge),
                                            tint = colors.success,
                                            container = colors.successSoft,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        V1OnboardingSecondaryButton(
                            text = stringResource(R.string.v1_onboarding_auth_dialog_close),
                            onClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexAuthCard(
    installed: Boolean,
    skipped: Boolean,
    codex: CodexUiState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSkip: () -> Unit,
    onClearSkip: () -> Unit,
) {
    val colors = MCode.colors
    val signedIn = codex.signedIn
    val (badgeText, badgeTint, badgeContainer) =
        when {
            !installed ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.textSecondary,
                    colors.surfaceStrong,
                )
            signedIn ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_signed_in_badge),
                    colors.success,
                    colors.successSoft,
                )
            skipped ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_skipped_badge),
                    colors.warning,
                    colors.warningSoft,
                )
            else ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.warning,
                    colors.warningSoft,
                )
        }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AuthCardHeader(
                agent = LocalAgent.CODEX,
                description = stringResource(R.string.v1_onboarding_auth_codex_desc),
                badgeText = badgeText,
                badgeTint = badgeTint,
                badgeContainer = badgeContainer,
            )
            if (!installed) {
                Text(
                    text = stringResource(R.string.v1_onboarding_auth_not_installed),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                return@Column
            }
            codex.version?.takeIf(String::isNotBlank)?.let { version ->
                Text(
                    text = stringResource(R.string.v1_onboarding_agents_version, version),
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            when {
                signedIn -> {
                    MInlineBanner(
                        text = stringResource(R.string.v1_onboarding_auth_codex_signed_in),
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_auth_sign_out),
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                skipped -> {
                    Text(
                        text = stringResource(R.string.v1_onboarding_auth_skipped_body),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_auth_unskip_agent),
                        onClick = onClearSkip,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    Text(
                        text = stringResource(R.string.v1_onboarding_auth_codex_signed_out),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                    V1OnboardingActionButton(
                        text = stringResource(R.string.v1_onboarding_auth_sign_in_codex),
                        onClick = onSignIn,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_auth_skip_agent),
                        onClick = onSkip,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AntigravityAuthCard(
    installed: Boolean,
    skipped: Boolean,
    state: AntigravityControllerState,
    onBeginAuth: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onCancelAuth: () -> Unit,
    onSignOut: () -> Unit,
    onSkip: () -> Unit,
    onClearSkip: () -> Unit,
) {
    val colors = MCode.colors
    val auth = state.auth
    val (badgeText, badgeTint, badgeContainer) =
        when {
            !installed ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.textSecondary,
                    colors.surfaceStrong,
                )
            auth is AntigravityAuthCoordinator.State.SignedIn ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_signed_in_badge),
                    colors.success,
                    colors.successSoft,
                )
            auth is AntigravityAuthCoordinator.State.Starting ||
                auth is AntigravityAuthCoordinator.State.AwaitingBrowser ||
                auth is AntigravityAuthCoordinator.State.Verifying ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_signing_in_badge),
                    colors.accent,
                    colors.accentSoft,
                )
            auth is AntigravityAuthCoordinator.State.Failed ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_failed_badge),
                    colors.error,
                    colors.errorSoft,
                )
            skipped ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_skipped_badge),
                    colors.warning,
                    colors.warningSoft,
                )
            else ->
                Triple(
                    stringResource(R.string.v1_onboarding_auth_not_connected_badge),
                    colors.warning,
                    colors.warningSoft,
                )
        }
    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AuthCardHeader(
                agent = LocalAgent.ANTIGRAVITY,
                description = stringResource(R.string.v1_onboarding_auth_antigravity_desc),
                badgeText = badgeText,
                badgeTint = badgeTint,
                badgeContainer = badgeContainer,
            )
            if (!installed) {
                Text(
                    text = stringResource(R.string.v1_onboarding_auth_not_installed),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
                return@Column
            }
            state.version?.takeIf(String::isNotBlank)?.let { version ->
                Text(
                    text = stringResource(R.string.v1_onboarding_agents_version, version),
                    style = MCode.typography.caption,
                    color = colors.textTertiary,
                )
            }
            when (auth) {
                is AntigravityAuthCoordinator.State.SignedIn -> {
                    MInlineBanner(
                        text =
                            stringResource(
                                R.string.v1_onboarding_auth_antigravity_signed_in,
                                auth.detail,
                            ),
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_auth_sign_out),
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AntigravityAuthCoordinator.State.Starting -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.v1_onboarding_antigravity_starting),
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_antigravity_cancel),
                        onClick = onCancelAuth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is AntigravityAuthCoordinator.State.AwaitingBrowser -> {
                    AntigravityBrowserContent(
                        auth = auth,
                        onSubmitCode = onSubmitCode,
                        onCancelAuth = onCancelAuth,
                    )
                }
                AntigravityAuthCoordinator.State.Verifying -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.v1_onboarding_antigravity_verifying),
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                    V1OnboardingSecondaryButton(
                        text = stringResource(R.string.v1_onboarding_antigravity_cancel),
                        onClick = onCancelAuth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is AntigravityAuthCoordinator.State.Failed -> {
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_auth_failed_badge),
                        text = auth.message,
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (auth.transcript.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.v1_onboarding_antigravity_cli_output),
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
                    V1OnboardingActionButton(
                        text = stringResource(R.string.v1_onboarding_antigravity_retry),
                        onClick = onBeginAuth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!skipped) {
                        V1OnboardingSecondaryButton(
                            text = stringResource(R.string.v1_onboarding_auth_skip_agent),
                            onClick = onSkip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        V1OnboardingSecondaryButton(
                            text = stringResource(R.string.v1_onboarding_auth_unskip_agent),
                            onClick = onClearSkip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                AntigravityAuthCoordinator.State.Idle -> {
                    if (skipped) {
                        Text(
                            text = stringResource(R.string.v1_onboarding_auth_skipped_body),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                        )
                        V1OnboardingSecondaryButton(
                            text = stringResource(R.string.v1_onboarding_auth_unskip_agent),
                            onClick = onClearSkip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.v1_onboarding_auth_antigravity_signed_out),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                        )
                        V1OnboardingActionButton(
                            text = stringResource(R.string.v1_onboarding_auth_sign_in_antigravity),
                            onClick = onBeginAuth,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        V1OnboardingSecondaryButton(
                            text = stringResource(R.string.v1_onboarding_auth_skip_agent),
                            onClick = onSkip,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AntigravityBrowserContent(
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
            text = stringResource(R.string.v1_onboarding_antigravity_browser_hint),
            style = MCode.typography.callout,
            color = colors.textSecondary,
        )
        MPillButton(
            text = stringResource(R.string.v1_onboarding_antigravity_open_browser),
            onClick = { openFailed = !UrlLauncher.openUrl(context, auth.url) },
            leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
        )
        if (openFailed) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_antigravity_browser_failed),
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
        V1OnboardingTextField(
            value = code,
            onValueChange = { code = it },
            label = stringResource(R.string.v1_onboarding_antigravity_auth_code),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            V1OnboardingActionButton(
                text = stringResource(R.string.v1_onboarding_antigravity_submit_code),
                onClick = { onSubmitCode(code.trim()) },
                enabled = code.isNotBlank(),
                modifier = Modifier.weight(1f),
            )
            V1OnboardingSecondaryButton(
                text = stringResource(R.string.v1_onboarding_antigravity_cancel),
                onClick = onCancelAuth,
            )
        }
    }
}

@Composable
internal fun V1ModelStep(
    runtimeChoices: List<Pair<String, String>>,
    selectedRuntimeId: String?,
    onSelectRuntime: (String) -> Unit,
    catalogState: RuntimeCatalogState,
    catalog: ProviderCatalog,
    selectedChoice: Pair<String, String>?,
    onSelectChoice: (String, String) -> Unit,
    preferencesProviderId: String?,
    preferencesModelId: String?,
    onRefresh: () -> Unit,
) {
    val colors = MCode.colors
    val connectedProviders =
        remember(catalog) {
            val connected = catalog.connected.toSet()
            catalog.all
                .filter { it.id in connected && it.models.isNotEmpty() }
                .sortedBy { it.name.lowercase() }
        }
    var activeProviderId by remember { mutableStateOf<String?>(null) }
    val resolvedActiveProviderId =
        activeProviderId?.takeIf { id -> connectedProviders.any { it.id == id } }
            ?: selectedChoice?.first?.takeIf { id -> connectedProviders.any { it.id == id } }
            ?: connectedProviders.firstOrNull()?.id
    val activeProvider = connectedProviders.firstOrNull { it.id == resolvedActiveProviderId }

    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_model_title),
            body = stringResource(R.string.v1_onboarding_model_body),
        )
        if (runtimeChoices.isNotEmpty()) {
            V1OnboardingPanel {
                Text(
                    text = stringResource(R.string.v1_onboarding_model_runtime_label),
                    style = MCode.typography.subhead,
                    color = colors.textSecondary,
                )
                if (runtimeChoices.size == 1) {
                    Text(
                        text = runtimeChoices.first().second,
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        runtimeChoices.forEach { (id, label) ->
                            MPillButton(
                                text = label,
                                onClick = { onSelectRuntime(id) },
                                selected = id == selectedRuntimeId,
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                text = stringResource(R.string.v1_onboarding_model_no_runtime),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MPillButton(
                text = stringResource(R.string.v1_onboarding_model_refresh),
                onClick = onRefresh,
                leadingIcon = Icons.Rounded.Refresh,
                enabled = !catalogState.isRefreshing,
            )
        }
        if (catalogState.isRefreshing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = stringResource(R.string.v1_onboarding_model_refreshing),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        }
        catalogState.error?.takeIf(String::isNotBlank)?.let { error ->
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_model_catalog_error, error),
                tone = MBannerTone.ERROR,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (connectedProviders.isEmpty()) {
            V1OnboardingPanel {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MIconTile(
                        icon = Icons.Rounded.CloudOff,
                        tint = colors.textSecondary,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.v1_onboarding_model_no_models_title),
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.v1_onboarding_model_no_models_body),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (catalog.all.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.v1_onboarding_model_no_connected_providers),
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                connectedProviders.forEach { provider ->
                    MPillButton(
                        text = provider.name.ifBlank { provider.id },
                        onClick = { activeProviderId = provider.id },
                        selected = provider.id == resolvedActiveProviderId,
                    )
                }
            }
            if (activeProvider != null) {
                V1OnboardingPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = activeProvider.name.ifBlank { activeProvider.id },
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        MBadge(
                            text = stringResource(R.string.v1_onboarding_auth_connected_badge),
                            tint = colors.success,
                            container = colors.successSoft,
                        )
                        Text(
                            text = stringResource(R.string.v1_onboarding_model_models_count, activeProvider.models.size),
                            style = MCode.typography.caption,
                            color = colors.textTertiary,
                        )
                    }
                    activeProvider.models.entries.forEach { (modelId, model) ->
                        val isSelected = selectedChoice == (activeProvider.id to modelId)
                        val isCurrentPreference =
                            preferencesProviderId == activeProvider.id && preferencesModelId == modelId
                        V1ModelChoiceRow(
                            title = model.name.ifBlank { modelId },
                            subtitle = modelId.takeIf { it != model.name },
                            selected = isSelected,
                            currentDefault = isCurrentPreference,
                            onClick = { onSelectChoice(activeProvider.id, modelId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V1ModelChoiceRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    currentDefault: Boolean,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val container = if (selected) colors.accentSoft.copy(alpha = if (colors.isDark) 0.55f else 0.65f) else colors.surfaceMuted
    val border = if (selected) colors.accent else colors.cardBorder
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .clickable(role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(MCode.radii.md),
        color = container,
        contentColor = colors.textPrimary,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = title,
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (currentDefault) {
                        MBadge(
                            text = stringResource(R.string.v1_onboarding_model_current_default),
                            tint = colors.accent,
                            container = colors.accentSoft,
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MCode.typography.footnote,
                        color = colors.textTertiary,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun V1SummaryStep(
    startInSetupMode: Boolean,
    selectedAgents: Set<LocalAgent>,
    installedAgents: Set<LocalAgent>,
    runtimeStatus: LocalRuntimeStatus,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
    openCodeConnected: Boolean,
    openCodeConnectedNames: String,
    authSkippedAgents: Set<LocalAgent>,
    permissionRequired: Boolean,
    notificationGranted: Boolean,
    permissionOutcome: String?,
    selectedRuntimeLabel: String?,
    modelLabel: String?,
) {
    val colors = MCode.colors
    val environmentReady =
        runtimeStatus is LocalRuntimeStatus.Ready || runtimeStatus is LocalRuntimeStatus.Updating
    val selectedInstalled = selectedAgents.isNotEmpty() && selectedAgents.all { it in installedAgents }
    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_summary_title),
            body = stringResource(R.string.v1_onboarding_summary_body),
        )
        if (startInSetupMode) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_summary_setup_banner),
                tone = MBannerTone.INFO,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!startInSetupMode && !selectedInstalled) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_summary_no_agents),
                tone = MBannerTone.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        V1OnboardingPanel {
            SummaryRow(
                label = stringResource(R.string.v1_onboarding_summary_environment),
                value =
                    when (val status = runtimeStatus) {
                        is LocalRuntimeStatus.Ready ->
                            "${stringResource(R.string.v1_onboarding_summary_ready)} · ${status.version}"
                        is LocalRuntimeStatus.Updating ->
                            "${stringResource(R.string.v1_onboarding_summary_ready)} · ${status.targetVersion}"
                        else -> runtimeStatusSummary(status)
                    },
                tint = if (environmentReady) colors.success else colors.warning,
                container = if (environmentReady) colors.successSoft else colors.warningSoft,
            )
            SummaryRow(
                label = stringResource(R.string.v1_onboarding_summary_permissions),
                value =
                    when {
                        !permissionRequired ->
                            stringResource(R.string.v1_onboarding_summary_permission_not_required)
                        notificationGranted ->
                            stringResource(R.string.v1_onboarding_summary_permission_granted)
                        permissionOutcome == "skipped" ->
                            stringResource(R.string.v1_onboarding_summary_permission_skipped)
                        else ->
                            stringResource(R.string.v1_onboarding_summary_permission_not_answered)
                    },
                tint =
                    if (permissionRequired && !notificationGranted) {
                        colors.textSecondary
                    } else {
                        colors.success
                    },
                container =
                    if (permissionRequired && !notificationGranted) {
                        colors.surfaceStrong
                    } else {
                        colors.successSoft
                    },
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_summary_model),
                value = modelLabel ?: stringResource(R.string.v1_onboarding_summary_model_not_selected),
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_model_runtime_label),
                value =
                    selectedRuntimeLabel
                        ?: stringResource(R.string.v1_onboarding_summary_no_runtime_selected),
            )
        }
        V1OnboardingPanel {
            Text(
                text = stringResource(R.string.v1_onboarding_summary_agents),
                style = MCode.typography.title3,
                color = colors.textPrimary,
            )
            if (selectedAgents.isEmpty()) {
                Text(
                    text = stringResource(R.string.v1_onboarding_env_none),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            } else {
                v1AgentDisplayOrder.filter { it in selectedAgents }.forEach { agent ->
                    val installed = agent in installedAgents
                    val version =
                        when (agent) {
                            LocalAgent.OPEN_CODE -> (runtimeStatus as? LocalRuntimeStatus.Ready)?.version
                            LocalAgent.CODEX -> codexUi.version
                            LocalAgent.ANTIGRAVITY ->
                                antigravityUi.version
                                    ?: (antigravityUi.install as? AntigravityInstallStatus.Ready)?.version
                        }?.takeIf(String::isNotBlank)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(agent.displayNameRes),
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (!version.isNullOrBlank()) {
                            Text(
                                text = version,
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                            )
                        }
                        MBadge(
                            text =
                                stringResource(
                                    if (installed) {
                                        R.string.v1_onboarding_agents_installed_badge
                                    } else {
                                        R.string.v1_onboarding_agents_failed_badge
                                    },
                                ),
                            tint = if (installed) colors.success else colors.error,
                            container = if (installed) colors.successSoft else colors.errorSoft,
                        )
                    }
                }
            }
        }
        V1OnboardingPanel {
            Text(
                text = stringResource(R.string.v1_onboarding_summary_accounts),
                style = MCode.typography.title3,
                color = colors.textPrimary,
            )
            if (selectedAgents.isEmpty()) {
                Text(
                    text = stringResource(R.string.v1_onboarding_env_none),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            } else {
                v1AgentDisplayOrder.filter { it in selectedAgents }.forEach { agent ->
                    val (labelRes, tint, container) =
                        when (agent) {
                            LocalAgent.OPEN_CODE ->
                                when {
                                    openCodeConnected ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_connected,
                                            colors.success,
                                            colors.successSoft,
                                        )
                                    agent in authSkippedAgents ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_skipped,
                                            colors.warning,
                                            colors.warningSoft,
                                        )
                                    else ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_not_connected,
                                            colors.textSecondary,
                                            colors.surfaceStrong,
                                        )
                                }
                            LocalAgent.CODEX ->
                                when {
                                    codexUi.signedIn ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_signed_in,
                                            colors.success,
                                            colors.successSoft,
                                        )
                                    agent in authSkippedAgents ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_skipped,
                                            colors.warning,
                                            colors.warningSoft,
                                        )
                                    else ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_not_connected,
                                            colors.textSecondary,
                                            colors.surfaceStrong,
                                        )
                                }
                            LocalAgent.ANTIGRAVITY ->
                                when {
                                    antigravityUi.auth is AntigravityAuthCoordinator.State.SignedIn ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_signed_in,
                                            colors.success,
                                            colors.successSoft,
                                        )
                                    agent in authSkippedAgents ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_skipped,
                                            colors.warning,
                                            colors.warningSoft,
                                        )
                                    else ->
                                        Triple(
                                            R.string.v1_onboarding_summary_account_not_connected,
                                            colors.textSecondary,
                                            colors.surfaceStrong,
                                        )
                                }
                        }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(agent.displayNameRes),
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (agent == LocalAgent.OPEN_CODE && openCodeConnected && openCodeConnectedNames.isNotBlank()) {
                            Text(
                                text = openCodeConnectedNames,
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp),
                            )
                        }
                        MBadge(text = stringResource(labelRes), tint = tint, container = container)
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.v1_onboarding_summary_note),
            style = MCode.typography.footnote,
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    tint: Color,
    container: Color,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MCode.typography.callout,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        MBadge(text = value, tint = tint, container = container)
    }
}

@Composable
private fun runtimeStatusSummary(status: LocalRuntimeStatus): String =
    when (status) {
        LocalRuntimeStatus.NotInstalled -> stringResource(R.string.v1_onboarding_runtime_status_not_installed)
        is LocalRuntimeStatus.Installing -> stringResource(R.string.v1_onboarding_runtime_status_installing)
        is LocalRuntimeStatus.Updating -> stringResource(R.string.v1_onboarding_runtime_status_updating)
        is LocalRuntimeStatus.Ready -> stringResource(R.string.v1_onboarding_runtime_status_ready)
        is LocalRuntimeStatus.Broken -> stringResource(R.string.v1_onboarding_runtime_status_broken)
        is LocalRuntimeStatus.UnsupportedAbi -> stringResource(R.string.v1_onboarding_runtime_status_unsupported)
    }
