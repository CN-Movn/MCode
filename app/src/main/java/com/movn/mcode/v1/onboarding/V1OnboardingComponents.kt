package com.movn.mcode.v1.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.feature.settings.ProviderAuthDialogState
import com.yugahashimoto.andcode.runtime.local.InstallDetailsTracker
import com.yugahashimoto.andcode.runtime.local.InstallLogTail
import com.yugahashimoto.andcode.runtime.local.PackageProgress
import com.yugahashimoto.andcode.runtime.local.PackageProgressParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun V1OnboardingStepHeader(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
) {
    val colors = MCode.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!eyebrow.isNullOrBlank()) {
            Text(
                text = eyebrow,
                style = MCode.typography.caption,
                color = colors.accent,
            )
        }
        Text(
            text = title,
            style = MCode.typography.title1,
            color = colors.textPrimary,
        )
        Text(
            text = body,
            style = MCode.typography.callout,
            color = colors.textSecondary,
        )
    }
}

@Composable
fun V1OnboardingPanel(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(MCode.spacing.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    MCard(modifier = modifier.fillMaxWidth(), contentPadding = contentPadding) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun V1OnboardingDataRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
) {
    val colors = MCode.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
            modifier = Modifier.width(112.dp),
        )
        Text(
            text = value,
            style = MCode.typography.footnote,
            color = valueColor ?: colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun V1OnboardingSelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.Checkbox,
    containerColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MCode.colors
    val borderColor by
        animateColorAsState(
            targetValue = if (selected) colors.accent else colors.cardBorder,
            animationSpec = tween(MCode.motion.standardMillis),
            label = "v1OnboardingCardBorder",
        )
    val resolvedContainer by
        animateColorAsState(
            targetValue =
                containerColor
                    ?: if (selected) colors.accentSoft.copy(alpha = if (colors.isDark) 0.55f else 0.65f) else colors.surfaceRaised,
            animationSpec = tween(MCode.motion.standardMillis),
            label = "v1OnboardingCardContainer",
        )
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = role,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(MCode.radii.lg),
        color = resolvedContainer,
        contentColor = colors.textPrimary,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(MCode.spacing.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun V1OnboardingTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    placeholder: String? = null,
) {
    val colors = MCode.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let { text -> { Text(text, color = colors.textTertiary) } },
        singleLine = singleLine,
        shape = RoundedCornerShape(MCode.radii.md),
        visualTransformation =
            if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions =
            if (isPassword) {
                KeyboardOptions(keyboardType = KeyboardType.Password)
            } else {
                KeyboardOptions.Default
            },
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                disabledTextColor = colors.textTertiary,
                cursorColor = colors.accent,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.cardBorder,
                disabledBorderColor = colors.divider,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.textSecondary,
                disabledLabelColor = colors.textTertiary,
                focusedContainerColor = colors.surfaceRaised,
                unfocusedContainerColor = colors.surfaceRaised,
                disabledContainerColor = colors.surfaceMuted,
            ),
    )
}

@Composable
fun V1OnboardingActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    MPrimaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        loading = loading,
    )
}

@Composable
fun V1OnboardingSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MCode.colors
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        modifier =
            modifier
                .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                .clip(RoundedCornerShape(MCode.radii.full))
                .clickable(
                    interactionSource = interaction,
                    indication = androidx.compose.material3.ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.surfaceRaised,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 18.dp).defaultMinSize(minHeight = MCode.sizes.touchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MCode.typography.subhead,
                color = if (enabled) colors.textPrimary else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class InstallLogSnapshot(
    val text: String,
    val packages: PackageProgress?,
)

/**
 * Real installer progress: overall phase from the runtime/controller, measured download/package
 * progress from [InstallDetailsTracker], and the expandable live log tail.
 */
@Composable
fun V1InstallStepProgress(
    step: String,
    overallProgress: Float?,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val details by InstallDetailsTracker.state.collectAsState()
    val logFile = details.logFile
    val snapshot by
        produceState(InstallLogSnapshot("", null), logFile) {
            if (logFile == null) return@produceState
            while (isActive) {
                value =
                    withContext(Dispatchers.IO) {
                        InstallLogSnapshot(
                            text = InstallLogTail.read(logFile, 240),
                            packages = PackageProgressParser.parse(InstallLogTail.readRaw(logFile)),
                        )
                    }
                delay(1_000L)
            }
        }
    val packages = snapshot.packages.takeIf { logFile != null }
    val download = details.download
    val stepFraction = packages?.fraction ?: download?.fraction
    val packageCaption =
        packages?.let { progress ->
            val name = progress.name.orEmpty()
            if (progress.total != null) {
                androidx.compose.ui.res.stringResource(
                    R.string.v1_onboarding_install_package_progress,
                    progress.index,
                    progress.total,
                    name,
                )
            } else {
                androidx.compose.ui.res.stringResource(
                    R.string.v1_onboarding_install_package_progress_unknown,
                    progress.index,
                    name,
                )
            }
        }
    val downloadCaption =
        download?.format(
            androidx.compose.ui.res.stringResource(R.string.v1_onboarding_install_download_progress),
            androidx.compose.ui.res.stringResource(R.string.v1_onboarding_install_download_unknown_total),
        )
    val caption = packageCaption ?: downloadCaption
    var logExpanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (step.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stepFraction == null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                }
                Text(
                    text = step,
                    style = MCode.typography.callout,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (overallProgress != null) {
            MProgressBar(
                fraction = overallProgress,
                tone = MProgressTone.ACCENT,
                contentDescription =
                    androidx.compose.ui.res.stringResource(R.string.v1_onboarding_install_overall_progress_cd),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (stepFraction != null) {
            MProgressBar(
                fraction = stepFraction,
                tone = MProgressTone.NEUTRAL,
                contentDescription =
                    androidx.compose.ui.res.stringResource(R.string.v1_onboarding_install_step_progress_cd),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        if (logFile != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MCode.radii.xs))
                        .clickable(role = Role.Button) { logExpanded = !logExpanded }
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (logExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text =
                        androidx.compose.ui.res.stringResource(
                            if (logExpanded) {
                                R.string.v1_onboarding_install_hide_log
                            } else {
                                R.string.v1_onboarding_install_show_log
                            },
                        ),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            if (logExpanded) {
                SelectionContainer {
                    Text(
                        text =
                            snapshot.text.ifEmpty {
                                androidx.compose.ui.res.stringResource(R.string.v1_onboarding_install_no_log)
                            },
                        style = MCode.typography.mono,
                        color = colors.textSecondary,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 168.dp)
                                .clip(RoundedCornerShape(MCode.radii.sm))
                                .background(colors.codeSurface)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun V1ProviderAuthDialog(
    state: ProviderAuthDialogState,
    onSelectMethod: (Int) -> Unit,
    onInputChange: (String, String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCompleteCode: (String) -> Unit,
    onDismiss: () -> Unit,
    titleOverride: String? = null,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val authorization = state.authorization
    var code by rememberSaveable(authorization?.url) { mutableStateOf("") }
    var browserFailed by remember(authorization?.url) { mutableStateOf(false) }
    val cancellable = !state.isSubmitting || authorization?.method == "auto"

    LaunchedEffect(authorization?.url) {
        val url = authorization?.url?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        browserFailed = !UrlLauncher.openUrl(context, url)
    }

    Dialog(
        onDismissRequest = { if (cancellable) onDismiss() },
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
                    modifier =
                        Modifier
                            .padding(MCode.spacing.xl)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text =
                            titleOverride
                                ?: androidx.compose.ui.res.stringResource(
                                    R.string.v1_onboarding_auth_dialog_title,
                                    state.providerName,
                                ),
                        style = MCode.typography.title2,
                        color = colors.textPrimary,
                    )
                    when {
                        authorization != null -> {
                            if (authorization.instructions.isNotBlank()) {
                                SelectionContainer {
                                    Text(
                                        text = authorization.instructions,
                                        style = MCode.typography.callout,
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
                            extractedConfirmationCode(authorization.instructions)?.let { confirmation ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text =
                                            androidx.compose.ui.res.stringResource(
                                                R.string.v1_onboarding_auth_dialog_confirm_code,
                                            ),
                                        style = MCode.typography.caption,
                                        color = colors.textTertiary,
                                    )
                                    SelectionContainer {
                                        Text(
                                            text = confirmation,
                                            style = MCode.typography.title3,
                                            color = colors.textPrimary,
                                        )
                                    }
                                }
                            }
                            if (authorization.method == "code") {
                                V1OnboardingTextField(
                                    value = code,
                                    onValueChange = { code = it },
                                    label =
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_auth_code,
                                        ),
                                    enabled = !state.isSubmitting,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text =
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_waiting_browser,
                                        ),
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                                if (browserFailed) {
                                    MInlineBanner(
                                        text =
                                            androidx.compose.ui.res.stringResource(
                                                R.string.v1_onboarding_auth_dialog_browser_failed,
                                            ),
                                        tone = MBannerTone.WARNING,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (authorization.url.isNotBlank()) {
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
                                        text =
                                            androidx.compose.ui.res.stringResource(
                                                R.string.v1_onboarding_auth_dialog_open_browser,
                                            ),
                                        onClick = {
                                            browserFailed = !UrlLauncher.openUrl(context, authorization.url)
                                        },
                                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        state.methodIndex == null -> {
                            Text(
                                text =
                                    androidx.compose.ui.res.stringResource(
                                        R.string.v1_onboarding_auth_dialog_choose_method,
                                    ),
                                style = MCode.typography.callout,
                                color = colors.textSecondary,
                            )
                            if (state.methods.isEmpty()) {
                                MInlineBanner(
                                    text =
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_failed,
                                        ),
                                    tone = MBannerTone.ERROR,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                state.methods.forEachIndexed { index, method ->
                                    MPillButton(
                                        text = method.label,
                                        onClick = { onSelectMethod(index) },
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        else -> {
                            val method = state.selectedMethod
                            state.visiblePrompts.forEach { prompt ->
                                if (prompt.type == "select") {
                                    Text(
                                        text = prompt.message,
                                        style = MCode.typography.subhead,
                                        color = colors.textPrimary,
                                    )
                                    prompt.options.forEach { option ->
                                        MPillButton(
                                            text =
                                                if (state.inputs[prompt.key] == option.value) {
                                                    "✓ ${option.label}"
                                                } else {
                                                    option.label
                                                },
                                            onClick = { onInputChange(prompt.key, option.value) },
                                            selected = state.inputs[prompt.key] == option.value,
                                            enabled = !state.isSubmitting,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                } else {
                                    V1OnboardingTextField(
                                        value = state.inputs[prompt.key].orEmpty(),
                                        onValueChange = { onInputChange(prompt.key, it) },
                                        label = prompt.message,
                                        placeholder = prompt.placeholder,
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            if (method?.type == "api") {
                                V1OnboardingTextField(
                                    value = state.apiKey,
                                    onValueChange = onApiKeyChange,
                                    label =
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_api_key,
                                        ),
                                    enabled = !state.isSubmitting,
                                    isPassword = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text =
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_api_key_note,
                                        ),
                                    style = MCode.typography.caption,
                                    color = colors.textTertiary,
                                )
                            }
                        }
                    }
                    if (state.failed) {
                        MInlineBanner(
                            text =
                                state.error?.takeIf(String::isNotBlank)
                                    ?: androidx.compose.ui.res.stringResource(
                                        R.string.v1_onboarding_auth_dialog_failed,
                                    ),
                            tone = MBannerTone.ERROR,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.isSubmitting) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text =
                                    if (authorization?.method == "auto") {
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_waiting_auto,
                                        )
                                    } else {
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_connecting,
                                        )
                                    },
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val primaryLabel: String
                        val primaryEnabled: Boolean
                        val primaryAction: (() -> Unit)?
                        when {
                            authorization?.method == "code" -> {
                                primaryLabel =
                                    androidx.compose.ui.res.stringResource(
                                        R.string.v1_onboarding_auth_dialog_continue,
                                    )
                                primaryEnabled = code.isNotBlank() && !state.isSubmitting
                                primaryAction = { onCompleteCode(code) }
                            }
                            authorization != null -> {
                                primaryLabel = ""
                                primaryEnabled = false
                                primaryAction = null
                            }
                            state.methodIndex != null -> {
                                primaryLabel =
                                    androidx.compose.ui.res.stringResource(
                                        R.string.v1_onboarding_auth_dialog_continue,
                                    )
                                primaryEnabled =
                                    state.promptsComplete &&
                                        (state.selectedMethod?.type != "api" || state.apiKey.isNotBlank()) &&
                                        !state.isSubmitting
                                primaryAction = onSubmit
                            }
                            else -> {
                                primaryLabel = ""
                                primaryEnabled = false
                                primaryAction = null
                            }
                        }
                        if (primaryAction != null) {
                            V1OnboardingActionButton(
                                text = primaryLabel,
                                onClick = primaryAction,
                                enabled = primaryEnabled,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (cancellable) {
                            V1OnboardingSecondaryButton(
                                text =
                                    if (authorization == null && state.methodIndex == null && state.methods.isEmpty()) {
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_close,
                                        )
                                    } else {
                                        androidx.compose.ui.res.stringResource(
                                            R.string.v1_onboarding_auth_dialog_cancel,
                                        )
                                    },
                                onClick = onDismiss,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun V1AntigravityConsentDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.antigravity_pre_auth_dialog_title),
                style = MCode.typography.title2,
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = androidx.compose.ui.res.stringResource(R.string.antigravity_pre_auth_dialog_body),
                    style = MCode.typography.callout,
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            V1OnboardingActionButton(
                text = androidx.compose.ui.res.stringResource(R.string.pre_auth_dialog_continue),
                onClick = onConfirm,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = androidx.compose.ui.res.stringResource(R.string.v1_onboarding_auth_dialog_cancel),
                    color = colors.textSecondary,
                )
            }
        },
    )
}

private fun extractedConfirmationCode(instructions: String): String? {
    val marker = instructions.substringAfterLast(':', missingDelimiterValue = "").trim()
    return marker.takeIf { candidate ->
        candidate.isNotBlank() && candidate.length <= 32 && candidate.none(Char::isWhitespace)
    }
}
