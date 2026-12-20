package com.movn.mcode.v1.onboarding

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AntigravityControllerState
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexUiState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeMetadata

internal val v1AgentDisplayOrder: List<LocalAgent> =
    listOf(LocalAgent.OPEN_CODE, LocalAgent.CODEX, LocalAgent.ANTIGRAVITY)

@Composable
internal fun V1WelcomeStep() {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            eyebrow = stringResource(R.string.v1_onboarding_welcome_eyebrow),
            title = stringResource(R.string.v1_onboarding_welcome_title),
            body = stringResource(R.string.v1_onboarding_welcome_body),
        )
        V1OnboardingPanel {
            WelcomeFeatureRow(
                icon = Icons.Rounded.Terminal,
                tint = colors.categoryTerminal,
                title = stringResource(R.string.v1_onboarding_welcome_feature_agents_title),
                body = stringResource(R.string.v1_onboarding_welcome_feature_agents_body),
            )
            WelcomeFeatureRow(
                icon = Icons.Rounded.Shield,
                tint = colors.categoryMcp,
                title = stringResource(R.string.v1_onboarding_welcome_feature_linux_title),
                body = stringResource(R.string.v1_onboarding_welcome_feature_linux_body),
            )
            WelcomeFeatureRow(
                icon = Icons.Rounded.Lock,
                tint = colors.categorySubscription,
                title = stringResource(R.string.v1_onboarding_welcome_feature_accounts_title),
                body = stringResource(R.string.v1_onboarding_welcome_feature_accounts_body),
            )
        }
        Text(
            text = stringResource(R.string.v1_onboarding_welcome_note),
            style = MCode.typography.footnote,
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    body: String,
) {
    val colors = MCode.colors
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MIconTile(icon = icon, tint = tint, size = 36.dp, iconSize = 20.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MCode.typography.bodyStrong, color = colors.textPrimary)
            Text(body, style = MCode.typography.footnote, color = colors.textSecondary)
        }
    }
}

@Composable
internal fun V1EnvironmentStep(
    runtimeStatus: LocalRuntimeStatus,
    metadata: LocalRuntimeMetadata?,
    installedAgents: Set<LocalAgent>,
    remoteConnections: Int,
    abiSupported: Boolean,
    refreshing: Boolean,
) {
    val colors = MCode.colors
    val abis = remember { Build.SUPPORTED_ABIS.toList() }
    val deviceLabel = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android" }
    val androidLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val componentLabels =
        v1AgentDisplayOrder
            .filter { it in installedAgents }
            .map { agent -> stringResource(agent.displayNameRes) }
    val components =
        if (componentLabels.isEmpty()) {
            stringResource(R.string.v1_onboarding_env_none)
        } else {
            componentLabels.joinToString(" · ")
        }
    val unsupported = !abiSupported || runtimeStatus is LocalRuntimeStatus.UnsupportedAbi

    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_env_title),
            body = stringResource(R.string.v1_onboarding_env_body),
        )
        if (unsupported) {
            MInlineBanner(
                title = stringResource(R.string.v1_onboarding_env_unsupported_title),
                text = stringResource(R.string.v1_onboarding_env_unsupported_body),
                tone = MBannerTone.ERROR,
                modifier = Modifier.fillMaxWidth(),
            )
            if (runtimeStatus is LocalRuntimeStatus.UnsupportedAbi) {
                Text(
                    text =
                        stringResource(
                            R.string.v1_onboarding_env_unsupported_abi_status,
                            runtimeStatus.abi,
                        ),
                    style = MCode.typography.footnote,
                    color = colors.error,
                )
            }
        }
        if (installedAgents.isNotEmpty() || remoteConnections > 0 || metadata?.components?.isNotEmpty() == true) {
            MInlineBanner(
                title = stringResource(R.string.v1_onboarding_env_existing_title),
                text = stringResource(R.string.v1_onboarding_env_existing_body),
                tone = MBannerTone.INFO,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        V1OnboardingPanel {
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_device),
                value = deviceLabel,
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_android),
                value = androidLabel,
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_abis),
                value = abis.joinToString(", ").ifBlank { stringResource(R.string.v1_onboarding_env_none) },
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_primary_abi),
                value = abis.firstOrNull().orEmpty().ifBlank { stringResource(R.string.v1_onboarding_env_none) },
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_compatibility),
                value =
                    stringResource(
                        if (unsupported) {
                            R.string.v1_onboarding_env_unsupported
                        } else {
                            R.string.v1_onboarding_env_supported
                        },
                    ),
                valueColor = if (unsupported) colors.error else colors.success,
            )
        }
        V1OnboardingPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.v1_onboarding_env_runtime_status),
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                RuntimeStatusBadge(runtimeStatus)
            }
            Text(
                text = runtimeStatusDescription(runtimeStatus),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_installed_components),
                value = components,
            )
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_remote_connections),
                value = remoteConnections.toString(),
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
                        text = stringResource(R.string.v1_onboarding_env_rechecking),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun V1PermissionsStep(
    permissionRequired: Boolean,
    granted: Boolean,
    outcome: String?,
    permissionRequested: Boolean,
    onOpenSettings: () -> Unit,
) {
    val colors = MCode.colors
    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_permissions_title),
            body = stringResource(R.string.v1_onboarding_permissions_body),
        )
        V1OnboardingPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MIconTile(
                    icon = Icons.Rounded.Notifications,
                    tint = colors.categorySubscription,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.v1_onboarding_permissions_card_title),
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.v1_onboarding_permissions_card_body),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
            when {
                !permissionRequired ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_permissions_not_required_title),
                        text = stringResource(R.string.v1_onboarding_permissions_not_required_body),
                        tone = MBannerTone.INFO,
                        modifier = Modifier.fillMaxWidth(),
                    )
                granted ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_permissions_granted_title),
                        text = stringResource(R.string.v1_onboarding_permissions_granted_body),
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                outcome == "skipped" ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_permissions_skipped_banner),
                        text = stringResource(R.string.v1_onboarding_permissions_denied_body),
                        tone = MBannerTone.INFO,
                        modifier = Modifier.fillMaxWidth(),
                    )
                permissionRequested ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_permissions_denied_title),
                        text = stringResource(R.string.v1_onboarding_permissions_denied_body),
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                else -> Unit
            }
            if (permissionRequired && !granted && permissionRequested) {
                MPillButton(
                    text = stringResource(R.string.v1_onboarding_permissions_open_settings),
                    onClick = onOpenSettings,
                    leadingIcon = Icons.Rounded.Notifications,
                )
            }
        }
    }
}

private data class AgentProgressLine(
    val step: String,
    val progress: Float?,
)

@Composable
internal fun V1RuntimeStep(
    runtimeStatus: LocalRuntimeStatus,
    metadata: LocalRuntimeMetadata?,
    installedAgents: Set<LocalAgent>,
    installInterrupted: Boolean,
    refreshing: Boolean,
) {
    val colors = MCode.colors
    val componentLabels =
        v1AgentDisplayOrder
            .filter { it in installedAgents }
            .map { agent -> stringResource(agent.displayNameRes) }
    val components =
        if (componentLabels.isEmpty()) {
            stringResource(R.string.v1_onboarding_env_none)
        } else {
            componentLabels.joinToString(" · ")
        }
    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_runtime_title),
            body = stringResource(R.string.v1_onboarding_runtime_body),
        )
        if (installInterrupted) {
            MInlineBanner(
                title = stringResource(R.string.v1_onboarding_runtime_interrupted_title),
                text = stringResource(R.string.v1_onboarding_runtime_interrupted_body),
                tone = MBannerTone.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        V1OnboardingPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MIconTile(
                    icon = Icons.Rounded.Terminal,
                    tint = colors.categoryTerminal,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.v1_onboarding_runtime_status_title),
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = runtimeStatusDescription(runtimeStatus),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
                RuntimeStatusBadge(runtimeStatus)
            }
            when (val status = runtimeStatus) {
                is LocalRuntimeStatus.Installing ->
                    V1InstallStepProgress(
                        step = status.step,
                        overallProgress = status.progress,
                        modifier = Modifier.fillMaxWidth(),
                    )
                is LocalRuntimeStatus.Updating ->
                    V1InstallStepProgress(
                        step = status.step,
                        overallProgress = status.progress,
                        modifier = Modifier.fillMaxWidth(),
                    )
                is LocalRuntimeStatus.Ready ->
                    V1OnboardingDataRow(
                        label = stringResource(R.string.v1_onboarding_summary_environment),
                        value = status.version,
                    )
                is LocalRuntimeStatus.Broken ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_runtime_status_broken),
                        text = status.reason,
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                is LocalRuntimeStatus.UnsupportedAbi ->
                    MInlineBanner(
                        title = stringResource(R.string.v1_onboarding_env_unsupported_title),
                        text =
                            stringResource(
                                R.string.v1_onboarding_env_unsupported_abi_status,
                                status.abi,
                            ) + "\n" + stringResource(R.string.v1_onboarding_env_unsupported_body),
                        tone = MBannerTone.ERROR,
                        modifier = Modifier.fillMaxWidth(),
                    )
                LocalRuntimeStatus.NotInstalled -> Unit
            }
            V1OnboardingDataRow(
                label = stringResource(R.string.v1_onboarding_env_installed_components),
                value = components,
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
                        text = stringResource(R.string.v1_onboarding_env_rechecking),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.v1_onboarding_runtime_notice),
            style = MCode.typography.footnote,
            color = colors.textTertiary,
        )
    }
}

@Composable
internal fun V1AgentsStep(
    selectedAgents: Set<LocalAgent>,
    onToggleAgent: (LocalAgent) -> Unit,
    installedAgents: Set<LocalAgent>,
    runtimeStatus: LocalRuntimeStatus,
    metadata: LocalRuntimeMetadata?,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
    progress: V1OnboardingProgress,
    installStarting: Boolean,
    abiSupported: Boolean,
) {
    val colors = MCode.colors
    val runtimeInstalling =
        runtimeStatus is LocalRuntimeStatus.Installing || runtimeStatus is LocalRuntimeStatus.Updating
    val codexInstalling = codexUi.install is CodexInstallStatus.Installing
    val antigravityInstalling = antigravityUi.install is AntigravityInstallStatus.Installing
    val anyInstallRunning = runtimeInstalling || codexInstalling || antigravityInstalling
    val locked = anyInstallRunning || installStarting
    val sharedProgress =
        (runtimeStatus as? LocalRuntimeStatus.Installing)?.takeIf { status ->
            val owner = status.agent
            owner == null && LocalAgent.OPEN_CODE !in selectedAgents && selectedAgents.isNotEmpty() ||
                (owner != null && owner !in selectedAgents)
        }

    Column(verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg)) {
        V1OnboardingStepHeader(
            title = stringResource(R.string.v1_onboarding_agents_title),
            body = stringResource(R.string.v1_onboarding_agents_body),
        )
        if (!abiSupported || runtimeStatus is LocalRuntimeStatus.UnsupportedAbi) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_agents_unsupported),
                tone = MBannerTone.ERROR,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (progress.installInterrupted) {
            MInlineBanner(
                title = stringResource(R.string.v1_onboarding_agents_install_interrupted_title),
                text = stringResource(R.string.v1_onboarding_agents_install_interrupted_body),
                tone = MBannerTone.WARNING,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (installStarting) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = stringResource(R.string.v1_onboarding_install_starting),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        }
        if (sharedProgress != null) {
            V1OnboardingPanel {
                Text(
                    text = stringResource(R.string.v1_onboarding_runtime_shared_environment),
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                )
                V1InstallStepProgress(
                    step = sharedProgress.step,
                    overallProgress = sharedProgress.progress,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (locked) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.v1_onboarding_agents_locked),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
        }
        if (selectedAgents.size >= 2) {
            Text(
                text = stringResource(R.string.v1_onboarding_agents_shared_note),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        v1AgentDisplayOrder.forEach { agent ->
            val selected = agent in selectedAgents
            val installed = agent in installedAgents
            val failed = progress.isInstalledFailure(agent) && !installed
            val progressLine = progressForAgent(agent, runtimeStatus, codexUi, antigravityUi)
            val version = agentInstalledVersion(agent, runtimeStatus, codexUi, antigravityUi)
            V1OnboardingSelectableCard(
                selected = selected,
                onClick = { onToggleAgent(agent) },
                enabled = !locked,
                role = Role.Checkbox,
            ) {
                SelectionIndicator(selected)
                MIconTile(
                    icon = agentIcon(agent),
                    tint = agentTint(agent, colors),
                    size = 38.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(agent.displayNameRes),
                            style = MCode.typography.title3,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (agent == LocalAgent.OPEN_CODE) {
                            MBadge(
                                text = stringResource(R.string.v1_onboarding_agents_default_badge),
                                tint = colors.accent,
                                container = colors.accentSoft,
                            )
                        }
                    }
                    Text(
                        text =
                            when (agent) {
                                LocalAgent.OPEN_CODE -> stringResource(R.string.v1_onboarding_agents_opencode_desc)
                                LocalAgent.CODEX -> stringResource(R.string.v1_onboarding_agents_codex_desc)
                                LocalAgent.ANTIGRAVITY -> stringResource(R.string.v1_onboarding_agents_antigravity_desc)
                            },
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        when {
                            installed ->
                                MBadge(
                                    text = stringResource(R.string.v1_onboarding_agents_installed_badge),
                                    tint = colors.success,
                                    container = colors.successSoft,
                                )
                            failed && progress.installInterrupted ->
                                MBadge(
                                    text = stringResource(R.string.v1_onboarding_agents_interrupted_badge),
                                    tint = colors.warning,
                                    container = colors.warningSoft,
                                )
                            failed ->
                                MBadge(
                                    text = stringResource(R.string.v1_onboarding_agents_failed_badge),
                                    tint = colors.error,
                                    container = colors.errorSoft,
                                )
                            progressLine != null ->
                                MBadge(
                                    text = stringResource(R.string.v1_onboarding_agents_installing_badge),
                                    tint = colors.accent,
                                    container = colors.accentSoft,
                                )
                            anyInstallRunning && selected ->
                                MBadge(
                                    text = stringResource(R.string.v1_onboarding_agents_queued_badge),
                                    tint = colors.warning,
                                    container = colors.warningSoft,
                                )
                        }
                        if (installed && !version.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.v1_onboarding_agents_version, version),
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                            )
                        }
                    }
                    if (progressLine != null) {
                        V1InstallStepProgress(
                            step =
                                progressLine.step.ifBlank {
                                    stringResource(R.string.v1_onboarding_install_preparing)
                                },
                            overallProgress = progressLine.progress,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    }
                    if (failed && !installed) {
                        val message =
                            progress.errorFor(agent)
                                ?: if (progress.installInterrupted) {
                                    stringResource(R.string.v1_onboarding_agents_install_interrupted_body)
                                } else {
                                    stringResource(R.string.v1_onboarding_agents_install_error_title)
                                }
                        MInlineBanner(
                            title =
                                if (progress.installInterrupted) {
                                    stringResource(R.string.v1_onboarding_agents_install_interrupted_title)
                                } else {
                                    stringResource(R.string.v1_onboarding_agents_install_error_title)
                                },
                            text = message,
                            tone =
                                if (progress.installInterrupted) {
                                    MBannerTone.WARNING
                                } else {
                                    MBannerTone.ERROR
                                },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (selectedAgents.isEmpty()) {
            MInlineBanner(
                text = stringResource(R.string.v1_onboarding_agents_required),
                tone = MBannerTone.ERROR,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SelectionIndicator(selected: Boolean) {
    val colors = MCode.colors
    Box(
        modifier =
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) colors.accent else colors.surfaceStrong)
                .border(1.dp, if (selected) colors.accent else colors.cardBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun RuntimeStatusBadge(status: LocalRuntimeStatus) {
    val colors = MCode.colors
    val (labelRes, tint, container) =
        when (status) {
            LocalRuntimeStatus.NotInstalled ->
                Triple(R.string.v1_onboarding_runtime_status_not_installed, colors.textSecondary, colors.surfaceStrong)
            is LocalRuntimeStatus.Installing ->
                Triple(R.string.v1_onboarding_runtime_status_installing, colors.accent, colors.accentSoft)
            is LocalRuntimeStatus.Updating ->
                Triple(R.string.v1_onboarding_runtime_status_updating, colors.accent, colors.accentSoft)
            is LocalRuntimeStatus.Ready ->
                Triple(R.string.v1_onboarding_runtime_status_ready, colors.success, colors.successSoft)
            is LocalRuntimeStatus.Broken ->
                Triple(R.string.v1_onboarding_runtime_status_broken, colors.error, colors.errorSoft)
            is LocalRuntimeStatus.UnsupportedAbi ->
                Triple(R.string.v1_onboarding_runtime_status_unsupported, colors.error, colors.errorSoft)
        }
    MBadge(text = stringResource(labelRes), tint = tint, container = container)
}

@Composable
private fun runtimeStatusDescription(status: LocalRuntimeStatus): String =
    when (status) {
        LocalRuntimeStatus.NotInstalled -> stringResource(R.string.v1_onboarding_runtime_not_installed_body)
        is LocalRuntimeStatus.Installing -> stringResource(R.string.v1_onboarding_runtime_installing_body)
        is LocalRuntimeStatus.Updating -> stringResource(R.string.v1_onboarding_runtime_installing_body)
        is LocalRuntimeStatus.Ready -> stringResource(R.string.v1_onboarding_runtime_ready_body)
        is LocalRuntimeStatus.Broken -> stringResource(R.string.v1_onboarding_runtime_broken_body)
        is LocalRuntimeStatus.UnsupportedAbi -> stringResource(R.string.v1_onboarding_env_unsupported_body)
    }

private fun progressForAgent(
    agent: LocalAgent,
    runtimeStatus: LocalRuntimeStatus,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): AgentProgressLine? {
    if (runtimeStatus is LocalRuntimeStatus.Installing) {
        val belongs = runtimeStatus.agent == agent || (runtimeStatus.agent == null && agent == LocalAgent.OPEN_CODE)
        if (belongs) {
            return AgentProgressLine(runtimeStatus.step, runtimeStatus.progress)
        }
    }
    when (agent) {
        LocalAgent.CODEX -> {
            val installing = codexUi.install as? CodexInstallStatus.Installing
            if (installing != null) {
                return AgentProgressLine(installing.step.orEmpty(), installing.progress)
            }
        }
        LocalAgent.ANTIGRAVITY -> {
            val installing = antigravityUi.install as? AntigravityInstallStatus.Installing
            if (installing != null) {
                return AgentProgressLine(installing.step, installing.progress)
            }
        }
        LocalAgent.OPEN_CODE -> Unit
    }
    return null
}

private fun agentInstalledVersion(
    agent: LocalAgent,
    runtimeStatus: LocalRuntimeStatus,
    codexUi: CodexUiState,
    antigravityUi: AntigravityControllerState,
): String? =
    when (agent) {
        LocalAgent.OPEN_CODE -> (runtimeStatus as? LocalRuntimeStatus.Ready)?.version
        LocalAgent.CODEX -> codexUi.version
        LocalAgent.ANTIGRAVITY ->
            antigravityUi.version
                ?: (antigravityUi.install as? AntigravityInstallStatus.Ready)?.version
    }?.takeIf(String::isNotBlank)

private fun agentIcon(agent: LocalAgent) =
    when (agent) {
        LocalAgent.OPEN_CODE -> Icons.Rounded.Terminal
        LocalAgent.CODEX -> Icons.Rounded.SmartToy
        LocalAgent.ANTIGRAVITY -> Icons.Rounded.Shield
    }

private fun agentTint(
    agent: LocalAgent,
    colors: com.movn.mcode.core.designsystem.theme.MCodeColors,
): Color =
    when (agent) {
        LocalAgent.OPEN_CODE -> colors.categoryTerminal
        LocalAgent.CODEX -> colors.categorySubscription
        LocalAgent.ANTIGRAVITY -> colors.categoryGit
    }
