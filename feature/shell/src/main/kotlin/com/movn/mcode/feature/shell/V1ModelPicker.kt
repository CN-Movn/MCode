package com.movn.mcode.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.theme.MCode

data class V1ModelPickerRuntime(
    val runtimeId: String,
    val label: String,
    val statusLabel: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
)

data class V1ModelPickerModel(
    val providerId: String,
    val modelId: String,
    val label: String,
    val subtitle: String? = null,
)

data class V1ModelPickerProvider(
    val providerId: String,
    val label: String,
    val models: List<V1ModelPickerModel> = emptyList(),
    val connected: Boolean = true,
)

data class V1ModelPickerPreset(
    val id: String,
    val label: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
)

/**
 * Normalized state for the unified model/agent picker. The app layer maps its runtime catalog,
 * chat selection and preferences into this single structure; Home and Chat/Bots render the exact
 * same sheet from it.
 */
data class V1ModelPickerState(
    val runtimeId: String? = null,
    val runtimeLabel: String? = null,
    val runtimeStatusLabel: String? = null,
    val runtimes: List<V1ModelPickerRuntime> = emptyList(),
    val providers: List<V1ModelPickerProvider> = emptyList(),
    val selectedProviderId: String? = null,
    val selectedModelId: String? = null,
    val presets: List<V1ModelPickerPreset> = emptyList(),
    val presetsLoading: Boolean = false,
    val presetsError: String? = null,
    val providersLoading: Boolean = false,
    val providersError: String? = null,
    val variants: List<String> = emptyList(),
    val selectedVariant: String? = null,
    val fastModeAvailable: Boolean = false,
    val fastModeEnabled: Boolean = false,
    val fastModeDescription: String? = null,
    val permissionsSupported: Boolean = false,
    val autoAcceptPermissions: Boolean = false,
)

/** Callbacks are nullable so the picker never presents a capability that is not wired. */
data class V1ModelPickerActions(
    val onSelectRuntime: ((String) -> Unit)? = null,
    val onSelectModel: ((String, String) -> Unit)? = null,
    val onSelectPreset: ((String) -> Unit)? = null,
    val onSelectVariant: ((providerId: String, modelId: String, variant: String?) -> Unit)? = null,
    val onToggleFastMode: ((Boolean) -> Unit)? = null,
    val onToggleAutoAccept: ((Boolean) -> Unit)? = null,
    val onRefreshProviders: (() -> Unit)? = null,
    val onRefreshAgents: (() -> Unit)? = null,
    val onManageAgents: (() -> Unit)? = null,
    val onOpenSettings: (() -> Unit)? = null,
    val onManageProviders: (() -> Unit)? = null,
)

data class V1ModelPickerSections(
    val showRuntimes: Boolean,
    val showProviders: Boolean,
    val showProviderSwitch: Boolean,
    val showPresets: Boolean,
    val showVariants: Boolean,
    val showFastMode: Boolean,
    val showPermissions: Boolean,
)

fun v1SelectablePickerProviders(providers: List<V1ModelPickerProvider>): List<V1ModelPickerProvider> =
    providers.filter { it.connected && it.models.isNotEmpty() }

fun v1ResolvePickerProviderId(
    providers: List<V1ModelPickerProvider>,
    selectedProviderId: String?,
    requestedProviderId: String?,
): String? {
    val selectable = v1SelectablePickerProviders(providers)
    return requestedProviderId?.takeIf { id -> selectable.any { it.providerId == id } }
        ?: selectedProviderId?.takeIf { id -> selectable.any { it.providerId == id } }
        ?: selectable.firstOrNull()?.providerId
}

fun v1PickerModelsForProvider(
    providers: List<V1ModelPickerProvider>,
    providerId: String?,
): List<V1ModelPickerModel> =
    v1SelectablePickerProviders(providers)
        .firstOrNull { it.providerId == providerId }
        ?.models
        .orEmpty()

fun v1PickerSelectedModelLabel(state: V1ModelPickerState): String? {
    val modelId = state.selectedModelId?.takeIf { it.isNotBlank() } ?: return null
    val provider =
        state.providers.firstOrNull { it.providerId == state.selectedProviderId }
            ?: state.providers.firstOrNull { provider -> provider.models.any { it.modelId == modelId } }
    val model = provider?.models?.firstOrNull { it.modelId == modelId }
    return model?.label?.takeIf { it.isNotBlank() } ?: modelId
}

fun v1PickerChipMeta(parts: List<String?>): String? =
    parts
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .distinct()
        .joinToString(" · ")
        .takeIf { it.isNotEmpty() }

fun v1ModelPickerSections(
    state: V1ModelPickerState,
    actions: V1ModelPickerActions,
): V1ModelPickerSections {
    val selectableProviders = v1SelectablePickerProviders(state.providers)
    val showRuntimes =
        state.runtimes.isNotEmpty() ||
            !state.runtimeLabel.isNullOrBlank() ||
            actions.onManageAgents != null ||
            actions.onOpenSettings != null
    val showPresets =
        state.presets.isNotEmpty() ||
            state.presetsLoading ||
            !state.presetsError.isNullOrBlank()
    return V1ModelPickerSections(
        showRuntimes = showRuntimes,
        showProviders = actions.onSelectModel != null || state.providersLoading || selectableProviders.isNotEmpty(),
        showProviderSwitch = selectableProviders.size > 1,
        showPresets = showPresets,
        showVariants = state.variants.isNotEmpty() && actions.onSelectVariant != null,
        showFastMode = state.fastModeAvailable && actions.onToggleFastMode != null,
        showPermissions = state.permissionsSupported && actions.onToggleAutoAccept != null,
    )
}

/** Conservative Home picker state for roots that have not wired [V1HomeState.modelPicker] yet. */
internal fun v1FallbackHomePickerState(home: V1HomeState): V1ModelPickerState {
    val runtimes =
        home.agentOptions.map { option ->
            V1ModelPickerRuntime(
                runtimeId = option.runtimeId,
                label = option.label,
                statusLabel = option.subtitle,
                selected = option.selected,
                enabled = option.enabled,
            )
        }
    val providers =
        home.modelOptions
            .groupBy { it.providerId }
            .map { (providerId, options) ->
                val providerLabel =
                    options.firstNotNullOfOrNull { it.providerName?.takeIf(String::isNotBlank) }
                        ?: options.firstOrNull()
                            ?.subtitle
                            ?.substringBefore(" · ")
                            ?.takeIf { it.isNotBlank() }
                        ?: providerId
                V1ModelPickerProvider(
                    providerId = providerId,
                    label = providerLabel,
                    models =
                        options.map { option ->
                            V1ModelPickerModel(
                                providerId = option.providerId,
                                modelId = option.modelId,
                                label = option.label,
                                subtitle = option.subtitle,
                            )
                        },
                    connected = true,
                )
            }
    val selectedModel = home.modelOptions.firstOrNull { it.selected }
    return V1ModelPickerState(
        runtimeLabel = home.agentLabel,
        runtimes = runtimes,
        providers = providers,
        selectedProviderId = selectedModel?.providerId ?: home.modelOptions.firstOrNull()?.providerId,
        selectedModelId = selectedModel?.modelId,
    )
}

@Composable
fun v1ReasoningEffortLabel(level: String): String =
    when (level.lowercase()) {
        "none" -> stringResource(R.string.v1_model_picker_reasoning_none)
        "minimal" -> stringResource(R.string.v1_model_picker_reasoning_minimal)
        "low" -> stringResource(R.string.v1_model_picker_reasoning_low)
        "medium" -> stringResource(R.string.v1_model_picker_reasoning_medium)
        "high" -> stringResource(R.string.v1_model_picker_reasoning_high)
        "xhigh" -> stringResource(R.string.v1_model_picker_reasoning_xhigh)
        "max" -> stringResource(R.string.v1_model_picker_reasoning_max)
        "ultra" -> stringResource(R.string.v1_model_picker_reasoning_ultra)
        else -> level.replaceFirstChar { it.uppercase() }
    }

/** Chip metadata for the current composer chip: effort and Fast only when meaningful. */
@Composable
fun v1ModelPickerChipMeta(
    selectedVariant: String?,
    fastModeAvailable: Boolean,
    fastModeEnabled: Boolean,
): String? {
    val variantLabel = selectedVariant?.takeIf { it.isNotBlank() }?.let { v1ReasoningEffortLabel(it) }
    val fastBadge =
        if (fastModeAvailable && fastModeEnabled) {
            stringResource(R.string.v1_model_picker_fast_badge)
        } else {
            null
        }
    return v1PickerChipMeta(listOf(variantLabel, fastBadge))
}

/**
 * The single unified model/agent picker sheet used by Home, Chat and Bot chats.
 *
 * It groups Agent/runtime availability, connected provider/model selection, agent presets,
 * reasoning effort, Fast mode and runtime permission support. Every option is gated by real
 * availability and by whether the caller supplied its callback; unsupported capabilities stay
 * hidden and unavailable agents are shown disabled with their real status.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V1ModelPickerSheet(
    state: V1ModelPickerState,
    actions: V1ModelPickerActions,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sections = v1ModelPickerSections(state, actions)
    val selectableProviders = v1SelectablePickerProviders(state.providers)
    var requestedProviderId by rememberSaveable(state.runtimeId) { mutableStateOf(state.selectedProviderId) }

    LaunchedEffect(state.selectedProviderId) {
        if (state.selectedProviderId != null) {
            requestedProviderId = state.selectedProviderId
        }
    }
    LaunchedEffect(selectableProviders) {
        if (selectableProviders.isEmpty()) {
            requestedProviderId = null
        } else if (selectableProviders.none { it.providerId == requestedProviderId }) {
            requestedProviderId = v1ResolvePickerProviderId(state.providers, state.selectedProviderId, null)
        }
    }
    val activeProviderId =
        v1ResolvePickerProviderId(
            providers = state.providers,
            selectedProviderId = state.selectedProviderId,
            requestedProviderId = requestedProviderId,
        )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceRaised,
        contentColor = colors.textPrimary,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.v1_model_picker_title),
                style = MCode.typography.title2,
                color = colors.textPrimary,
            )
            val summary =
                buildList {
                    state.runtimeLabel?.takeIf { it.isNotBlank() }?.let(::add)
                    state.runtimeStatusLabel?.takeIf { it.isNotBlank() }?.let(::add)
                }.joinToString(" · ")
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))

            if (sections.showRuntimes) {
                V1PickerSectionLabel(stringResource(R.string.v1_model_picker_section_agent))
                if (state.runtimes.isEmpty()) {
                    Text(
                        text = stringResource(R.string.v1_model_picker_runtimes_empty),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    state.runtimes.forEach { runtime ->
                        val selectable = runtime.enabled && actions.onSelectRuntime != null
                        MListRow(
                            title = runtime.label,
                            subtitle = runtime.statusLabel?.takeIf { it.isNotBlank() },
                            onClick =
                                if (selectable) {
                                    { actions.onSelectRuntime?.invoke(runtime.runtimeId) }
                                } else {
                                    null
                                },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (runtime.selected) colors.surfaceMuted else Color.Transparent,
                                    )
                                    .alpha(if (runtime.enabled) 1f else 0.55f),
                            leading = {
                                MIconTile(
                                    icon = Icons.Rounded.SmartToy,
                                    tint = if (runtime.selected) colors.textPrimary else colors.textSecondary,
                                    size = 36.dp,
                                    iconSize = 20.dp,
                                )
                            },
                            trailing =
                                if (runtime.selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.v1_model_picker_selected),
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                }
                val manageAgents = actions.onManageAgents ?: actions.onOpenSettings
                if (manageAgents != null) {
                    V1PickerTextAction(
                        text =
                            if (actions.onManageAgents != null) {
                                stringResource(R.string.v1_model_picker_manage_agents)
                            } else {
                                stringResource(R.string.v1_model_picker_open_settings)
                            },
                        onClick = manageAgents,
                    )
                }
                V1PickerDivider()
            }

            if (sections.showProviders) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    V1PickerSectionLabel(
                        text = stringResource(R.string.v1_model_picker_section_model),
                        modifier = Modifier.weight(1f),
                    )
                    if (actions.onRefreshProviders != null) {
                        V1PickerRefreshAction(
                            text = stringResource(R.string.v1_model_picker_refresh_models),
                            loading = state.providersLoading,
                            onClick = { actions.onRefreshProviders?.invoke() },
                        )
                    }
                }
                if (!state.providersError.isNullOrBlank()) {
                    Text(
                        text = state.providersError,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                if (selectableProviders.isEmpty()) {
                    if (state.providersLoading) {
                        V1PickerLoadingRow(stringResource(R.string.v1_model_picker_loading_models))
                    } else {
                        Text(
                            text = stringResource(R.string.v1_model_picker_providers_empty),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (actions.onRefreshProviders != null) {
                                V1PickerPrimaryButton(
                                    text = stringResource(R.string.v1_model_picker_refresh),
                                    onClick = { actions.onRefreshProviders?.invoke() },
                                )
                            }
                            if (actions.onManageProviders != null) {
                                V1PickerTextAction(
                                    text = stringResource(R.string.v1_model_picker_manage_providers),
                                    onClick = { actions.onManageProviders?.invoke() },
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        selectableProviders.forEach { provider ->
                            V1PickerChip(
                                text = provider.label,
                                selected = provider.providerId == activeProviderId,
                                contentDescription =
                                    stringResource(
                                        R.string.v1_model_picker_provider_models_desc,
                                        provider.label,
                                    ),
                                onClick = { requestedProviderId = provider.providerId },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val models = v1PickerModelsForProvider(state.providers, activeProviderId)
                    if (models.isEmpty()) {
                        Text(
                            text = stringResource(R.string.v1_model_picker_provider_empty),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        models.forEach { model ->
                            val isSelected =
                                model.providerId == state.selectedProviderId &&
                                    model.modelId == state.selectedModelId
                            val selectable = actions.onSelectModel != null
                            MListRow(
                                title = model.label,
                                subtitle = model.subtitle?.takeIf { it.isNotBlank() },
                                onClick =
                                    if (selectable) {
                                        { actions.onSelectModel?.invoke(model.providerId, model.modelId) }
                                    } else {
                                        null
                                    },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isSelected) colors.surfaceMuted else Color.Transparent,
                                        )
                                        .alpha(if (selectable) 1f else 0.55f),
                                trailing =
                                    if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = stringResource(R.string.v1_model_picker_selected),
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                            )
                        }
                    }
                }
                V1PickerDivider()
            }

            if (sections.showPresets) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    V1PickerSectionLabel(
                        text = stringResource(R.string.v1_model_picker_section_preset),
                        modifier = Modifier.weight(1f),
                    )
                    if (actions.onRefreshAgents != null) {
                        V1PickerRefreshAction(
                            text = stringResource(R.string.v1_model_picker_refresh),
                            loading = state.presetsLoading,
                            onClick = { actions.onRefreshAgents?.invoke() },
                        )
                    }
                }
                if (state.presets.isEmpty()) {
                    if (state.presetsLoading) {
                        V1PickerLoadingRow(stringResource(R.string.v1_model_picker_loading_agents))
                    } else {
                        Text(
                            text =
                                state.presetsError?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.v1_model_picker_presets_empty),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                } else {
                    state.presets.forEach { preset ->
                        val selectable = actions.onSelectPreset != null
                        MListRow(
                            title = preset.label,
                            subtitle = preset.subtitle?.takeIf { it.isNotBlank() },
                            onClick =
                                if (selectable) {
                                    { actions.onSelectPreset?.invoke(preset.id) }
                                } else {
                                    null
                                },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (preset.selected) colors.surfaceMuted else Color.Transparent,
                                    )
                                    .alpha(if (selectable) 1f else 0.55f),
                            trailing =
                                if (preset.selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.v1_model_picker_selected),
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                    if (!state.presetsError.isNullOrBlank()) {
                        Text(
                            text = state.presetsError,
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                V1PickerDivider()
            }

            if (sections.showVariants) {
                V1PickerSectionLabel(stringResource(R.string.v1_model_picker_section_reasoning))
                val providerId = state.selectedProviderId
                val modelId = state.selectedModelId
                val canPick = actions.onSelectVariant != null && providerId != null && modelId != null
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    V1PickerChip(
                        text = stringResource(R.string.v1_model_picker_model_default),
                        selected = state.selectedVariant == null,
                        enabled = canPick,
                        onClick = {
                            if (providerId != null && modelId != null) {
                                actions.onSelectVariant?.invoke(providerId, modelId, null)
                            }
                        },
                    )
                    state.variants.forEach { variant ->
                        V1PickerChip(
                            text = v1ReasoningEffortLabel(variant),
                            selected = state.selectedVariant == variant,
                            enabled = canPick,
                            onClick = {
                                if (providerId != null && modelId != null) {
                                    actions.onSelectVariant?.invoke(providerId, modelId, variant)
                                }
                            },
                        )
                    }
                }
                V1PickerDivider()
            }

            if (sections.showFastMode) {
                V1PickerToggleRow(
                    title = stringResource(R.string.v1_model_picker_fast_title),
                    description =
                        state.fastModeDescription?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.v1_model_picker_fast_description),
                    checked = state.fastModeEnabled,
                    onCheckedChange = { actions.onToggleFastMode?.invoke(it) },
                )
                V1PickerDivider()
            }

            if (sections.showPermissions) {
                V1PickerToggleRow(
                    title = stringResource(R.string.v1_model_picker_permissions_title),
                    description = stringResource(R.string.v1_model_picker_permissions_description),
                    checked = state.autoAcceptPermissions,
                    onCheckedChange = { actions.onToggleAutoAccept?.invoke(it) },
                )
                V1PickerDivider()
            }

            if (actions.onManageProviders != null && selectableProviders.isNotEmpty()) {
                V1PickerTextAction(
                    text = stringResource(R.string.v1_model_picker_manage_providers),
                    onClick = { actions.onManageProviders?.invoke() },
                )
            }
        }
    }
}

@Composable
private fun V1PickerSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MCode.typography.caption.copy(letterSpacing = 0.4.sp),
        color = MCode.colors.textTertiary,
        modifier = modifier.padding(top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun V1PickerDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .height(1.dp)
            .background(MCode.colors.divider),
    )
}

@Composable
private fun V1PickerRefreshAction(
    text: String,
    loading: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    enabled = enabled && !loading,
                    role = Role.Button,
                    onClick = onClick,
                )
                .defaultMinSize(minHeight = 36.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = colors.textSecondary,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = if (enabled) colors.textSecondary else colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = if (enabled) colors.textSecondary else colors.textTertiary,
        )
    }
}

@Composable
private fun V1PickerLoadingRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = MCode.colors.textSecondary,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = MCode.colors.textSecondary,
        )
    }
}

@Composable
private fun V1PickerChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(MCode.radii.full)
    Surface(
        modifier =
            modifier
                .clip(shape)
                .semantics {
                    this.selected = selected
                    contentDescription?.let { this.contentDescription = it }
                    role = Role.Button
                }
                .alpha(if (enabled) 1f else 0.45f)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = shape,
        color = if (selected) colors.textPrimary else colors.surfaceMuted,
        contentColor = if (selected) colors.canvas else colors.textSecondary,
        border = if (selected) null else BorderStroke(1.dp, colors.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 36.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MCode.typography.subhead,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )
        }
    }
}

@Composable
private fun V1PickerPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(MCode.radii.full)
    Surface(
        modifier =
            modifier
                .defaultMinSize(minHeight = 44.dp)
                .clip(shape)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = shape,
        color = colors.textPrimary,
        contentColor = colors.canvas,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MCode.typography.subhead,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun V1PickerTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false),
                    role = Role.Button,
                    onClick = onClick,
                )
                .defaultMinSize(minHeight = 36.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = MCode.colors.textPrimary,
        )
    }
}

@Composable
private fun V1PickerToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.canvas,
                    checkedTrackColor = colors.textPrimary,
                    checkedBorderColor = colors.textPrimary,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceStrong,
                    uncheckedBorderColor = colors.cardBorder,
                ),
        )
    }
}
