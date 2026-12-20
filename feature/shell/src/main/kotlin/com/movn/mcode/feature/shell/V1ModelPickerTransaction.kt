package com.movn.mcode.feature.shell

/**
 * Transactional draft for the unified model picker.
 *
 * Opening the sheet creates one of these from the committed [V1ModelPickerState]; every control in
 * the sheet mutates only this draft until the user taps Confirm. Field semantics:
 * - [runtimeId], [providerId], [modelId], [presetId], [variant]: desired selection. A null
 *   provider/model pair means "resolve the effective catalog default" (first connected provider and
 *   its first model), or "runtime only" when the target catalog has no connected models. A partial
 *   or unknown provider/model pair is invalid and blocks confirmation.
 * - [fastModeEnabled]: desired Fast mode when the effective catalog supports Fast, otherwise null
 *   (unsupported capability). A non-null value on an unsupported catalog is invalid.
 * - [autoAcceptPermissions]: desired auto-allow permissions when the effective catalog supports the
 *   permission toggle, otherwise null (unsupported capability). A non-null value on an unsupported
 *   catalog is invalid.
 */
data class V1ModelPickerDraft(
    val runtimeId: String? = null,
    val providerId: String? = null,
    val modelId: String? = null,
    val presetId: String? = null,
    val variant: String? = null,
    val fastModeEnabled: Boolean? = null,
    val autoAcceptPermissions: Boolean? = null,
)

/**
 * Parent-supplied catalog snapshot for a previewed runtime. It mirrors the catalog-bearing fields
 * of [V1ModelPickerState] so the sheet can render target models/presets and gate capabilities
 * without switching the live session runtime.
 */
data class V1ModelPickerRuntimeCatalog(
    val runtimeId: String? = null,
    val runtimeLabel: String? = null,
    val runtimeStatusLabel: String? = null,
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

enum class V1ModelPickerCatalogPhase {
    LOADING,
    ERROR,
    EMPTY,
    READY,
}

/** First blocking reason for confirmation; [NONE] means the draft is valid and applicable. */
enum class V1ModelPickerDraftIssue {
    NONE,
    RUNTIME_REQUIRED,
    RUNTIME_DISABLED,
    CATALOG_LOADING,
    CATALOG_ERROR,
    INVALID_MODEL,
    INVALID_PRESET,
    UNSUPPORTED_VARIANT,
    FAST_UNSUPPORTED,
    PERMISSIONS_UNSUPPORTED,
    APPLYING,
}

data class V1ModelPickerDraftEvaluation(
    val phase: V1ModelPickerCatalogPhase,
    val resolvedDraft: V1ModelPickerDraft? = null,
    val canConfirm: Boolean = false,
    val issue: V1ModelPickerDraftIssue = V1ModelPickerDraftIssue.NONE,
    val catalogError: String? = null,
    val availableVariants: List<String> = emptyList(),
)

/** Maps the committed state fields into the same snapshot shape used for preview runtimes. */
fun v1CommittedRuntimeCatalog(state: V1ModelPickerState): V1ModelPickerRuntimeCatalog =
    V1ModelPickerRuntimeCatalog(
        runtimeId = state.runtimeId,
        runtimeLabel = state.runtimeLabel,
        runtimeStatusLabel = state.runtimeStatusLabel,
        providers = state.providers,
        selectedProviderId = state.selectedProviderId,
        selectedModelId = state.selectedModelId,
        presets = state.presets,
        presetsLoading = state.presetsLoading,
        presetsError = state.presetsError,
        providersLoading = state.providersLoading,
        providersError = state.providersError,
        variants = state.variants,
        selectedVariant = state.selectedVariant,
        fastModeAvailable = state.fastModeAvailable,
        fastModeEnabled = state.fastModeEnabled,
        fastModeDescription = state.fastModeDescription,
        permissionsSupported = state.permissionsSupported,
        autoAcceptPermissions = state.autoAcceptPermissions,
    )

/**
 * Effective catalog for [runtimeId]: an explicit preview entry from [V1ModelPickerState.runtimeCatalogs]
 * wins, otherwise the committed state is reused when the id matches the live runtime.
 */
fun v1EffectiveRuntimeCatalog(
    state: V1ModelPickerState,
    runtimeId: String?,
): V1ModelPickerRuntimeCatalog? {
    val id = runtimeId?.takeIf { it.isNotBlank() } ?: return null
    state.runtimeCatalogs[id]?.let { return it }
    return if (id == state.runtimeId) v1CommittedRuntimeCatalog(state) else null
}

/** Builds the draft shown when the sheet opens from the committed state. */
fun v1InitialModelPickerDraft(state: V1ModelPickerState): V1ModelPickerDraft =
    V1ModelPickerDraft(
        runtimeId = state.runtimeId,
        providerId = state.selectedProviderId,
        modelId = state.selectedModelId,
        presetId = state.presets.firstOrNull { it.selected }?.id,
        variant = state.selectedVariant,
        fastModeEnabled = if (state.fastModeAvailable) state.fastModeEnabled else null,
        autoAcceptPermissions = if (state.permissionsSupported) state.autoAcceptPermissions else null,
    )

private data class V1DraftModelResolution(
    val providerId: String?,
    val modelId: String?,
    val valid: Boolean,
)

private fun v1ResolveDraftModel(
    catalog: V1ModelPickerRuntimeCatalog,
    draft: V1ModelPickerDraft,
): V1DraftModelResolution {
    val selectable = v1SelectablePickerProviders(catalog.providers)
    if (selectable.isEmpty()) {
        val hasSelection = draft.providerId != null || draft.modelId != null
        return V1DraftModelResolution(
            providerId = draft.providerId,
            modelId = draft.modelId,
            valid = !hasSelection,
        )
    }
    if (draft.providerId == null && draft.modelId == null) {
        val provider = selectable.first()
        val modelId = provider.models.firstOrNull()?.modelId
        return V1DraftModelResolution(
            providerId = provider.providerId,
            modelId = modelId,
            valid = modelId != null,
        )
    }
    if (draft.providerId == null || draft.modelId == null) {
        return V1DraftModelResolution(
            providerId = draft.providerId,
            modelId = draft.modelId,
            valid = false,
        )
    }
    val provider = selectable.firstOrNull { it.providerId == draft.providerId }
    val valid = provider?.models?.any { it.modelId == draft.modelId } == true
    return V1DraftModelResolution(
        providerId = draft.providerId,
        modelId = draft.modelId,
        valid = valid,
    )
}

/**
 * Variants supported by [modelId] within [catalog]. Per-model variants win; otherwise the catalog's
 * top-level variants apply only to the catalog's own selected model.
 */
fun v1DraftAvailableVariants(
    catalog: V1ModelPickerRuntimeCatalog,
    providerId: String?,
    modelId: String?,
): List<String> {
    if (providerId == null || modelId == null) return emptyList()
    val model =
        catalog.providers
            .firstOrNull { it.providerId == providerId }
            ?.models
            ?.firstOrNull { it.modelId == modelId }
    if (model != null && model.variants.isNotEmpty()) return model.variants
    return if (providerId == catalog.selectedProviderId && modelId == catalog.selectedModelId) {
        catalog.variants
    } else {
        emptyList()
    }
}

/**
 * Pure validation and resolution of [draft] against the effective catalog for its runtime.
 * Confirmation is blocked while preview data is absent/loading/errored, while the target runtime is
 * missing/disabled, for explicit invalid or partial model/preset/variant selections, for non-null
 * Fast/permission intent on an unsupported target, and while [V1ModelPickerState.applying] is true.
 * When the catalog has no connected models, a runtime-only draft (null provider/model) is allowed.
 */
fun v1EvaluateModelPickerDraft(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    actions: V1ModelPickerActions,
): V1ModelPickerDraftEvaluation {
    val runtimeId = draft.runtimeId?.takeIf { it.isNotBlank() }
        ?: return V1ModelPickerDraftEvaluation(
            phase = V1ModelPickerCatalogPhase.ERROR,
            issue = V1ModelPickerDraftIssue.RUNTIME_REQUIRED,
        )
    val runtime = state.runtimes.firstOrNull { it.runtimeId == runtimeId }
    val runtimeIssue =
        when {
            state.runtimes.isNotEmpty() && runtime == null -> V1ModelPickerDraftIssue.RUNTIME_REQUIRED
            runtime != null && !runtime.enabled -> V1ModelPickerDraftIssue.RUNTIME_DISABLED
            else -> V1ModelPickerDraftIssue.NONE
        }
    val catalog =
        v1EffectiveRuntimeCatalog(state, runtimeId)
            ?: return V1ModelPickerDraftEvaluation(
                phase =
                    if (runtimeIssue == V1ModelPickerDraftIssue.NONE) {
                        V1ModelPickerCatalogPhase.LOADING
                    } else {
                        V1ModelPickerCatalogPhase.ERROR
                    },
                issue =
                    if (runtimeIssue == V1ModelPickerDraftIssue.NONE) {
                        V1ModelPickerDraftIssue.CATALOG_LOADING
                    } else {
                        runtimeIssue
                    },
            )

    val errorText =
        catalog.providersError?.takeIf { it.isNotBlank() }
            ?: catalog.presetsError?.takeIf { it.isNotBlank() }
    val loading = catalog.providersLoading || catalog.presetsLoading
    val selectable = v1SelectablePickerProviders(catalog.providers)
    val modelResolution = v1ResolveDraftModel(catalog, draft)
    val availableVariants =
        v1DraftAvailableVariants(catalog, modelResolution.providerId, modelResolution.modelId)
    val phase =
        when {
            errorText != null -> V1ModelPickerCatalogPhase.ERROR
            loading -> V1ModelPickerCatalogPhase.LOADING
            selectable.isEmpty() -> V1ModelPickerCatalogPhase.EMPTY
            else -> V1ModelPickerCatalogPhase.READY
        }

    var issue = runtimeIssue
    if (issue == V1ModelPickerDraftIssue.NONE) {
        issue =
            when {
                errorText != null -> V1ModelPickerDraftIssue.CATALOG_ERROR
                loading -> V1ModelPickerDraftIssue.CATALOG_LOADING
                !modelResolution.valid -> V1ModelPickerDraftIssue.INVALID_MODEL
                draft.presetId != null && catalog.presets.none { it.id == draft.presetId } ->
                    V1ModelPickerDraftIssue.INVALID_PRESET
                draft.variant != null &&
                    (draft.variant !in availableVariants ||
                        (actions.onConfirm == null && actions.onSelectVariant == null)) ->
                    V1ModelPickerDraftIssue.UNSUPPORTED_VARIANT
                draft.fastModeEnabled != null &&
                    (!catalog.fastModeAvailable ||
                        (actions.onConfirm == null && actions.onToggleFastMode == null)) ->
                    V1ModelPickerDraftIssue.FAST_UNSUPPORTED
                draft.autoAcceptPermissions != null &&
                    (!catalog.permissionsSupported ||
                        (actions.onConfirm == null && actions.onToggleAutoAccept == null)) ->
                    V1ModelPickerDraftIssue.PERMISSIONS_UNSUPPORTED
                else -> V1ModelPickerDraftIssue.NONE
            }
    }

    val resolvedPresetId =
        draft.presetId ?: catalog.presets.firstOrNull { it.selected }?.id
    val resolvedVariant =
        draft.variant ?: catalog.selectedVariant?.takeIf { variant ->
            modelResolution.providerId == catalog.selectedProviderId &&
                modelResolution.modelId == catalog.selectedModelId &&
                variant in availableVariants
        }
    val resolvedDraft =
        V1ModelPickerDraft(
            runtimeId = runtimeId,
            providerId = modelResolution.providerId,
            modelId = modelResolution.modelId,
            presetId = resolvedPresetId,
            variant = resolvedVariant,
            fastModeEnabled =
                if (catalog.fastModeAvailable) {
                    draft.fastModeEnabled ?: catalog.fastModeEnabled
                } else {
                    null
                },
            autoAcceptPermissions =
                if (catalog.permissionsSupported) {
                    draft.autoAcceptPermissions ?: catalog.autoAcceptPermissions
                } else {
                    null
                },
        )

    val validationPassed =
        actions.onConfirm != null &&
            issue == V1ModelPickerDraftIssue.NONE &&
            phase != V1ModelPickerCatalogPhase.LOADING &&
            phase != V1ModelPickerCatalogPhase.ERROR
    if (validationPassed && state.applying) {
        issue = V1ModelPickerDraftIssue.APPLYING
    }
    return V1ModelPickerDraftEvaluation(
        phase = phase,
        resolvedDraft = resolvedDraft,
        canConfirm = validationPassed && !state.applying,
        issue = issue,
        catalogError = errorText,
        availableVariants = availableVariants,
    )
}

/**
 * Validates [draft], invokes [V1ModelPickerActions.onConfirm] once with the fully resolved draft
 * only when confirmation is allowed, and returns the emitted draft (null when blocked).
 */
fun v1ConfirmModelPickerDraft(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    actions: V1ModelPickerActions,
): V1ModelPickerDraft? {
    val evaluation = v1EvaluateModelPickerDraft(state, draft, actions)
    val resolved = evaluation.resolvedDraft
    if (!evaluation.canConfirm || resolved == null) return null
    actions.onConfirm?.invoke(resolved)
    return resolved
}

/**
 * Draft transition for switching the target runtime. Disabled/unknown runtimes are ignored here
 * (the UI also disables them and validation still guards stale drafts). Switching back to the
 * committed runtime restores committed values; another runtime resets selection to "unresolved"
 * so its catalog defaults resolve once preview data arrives.
 */
fun v1DraftSelectRuntime(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    runtimeId: String,
): V1ModelPickerDraft {
    if (runtimeId.isBlank() || runtimeId == draft.runtimeId) return draft
    if (state.runtimes.isNotEmpty()) {
        val runtime = state.runtimes.firstOrNull { it.runtimeId == runtimeId } ?: return draft
        if (!runtime.enabled) return draft
    }
    if (runtimeId == state.runtimeId) return v1InitialModelPickerDraft(state)
    val catalog = state.runtimeCatalogs[runtimeId]
    return V1ModelPickerDraft(
        runtimeId = runtimeId,
        fastModeEnabled =
            if (catalog?.fastModeAvailable == true) {
                catalog.fastModeEnabled
            } else {
                null
            },
        autoAcceptPermissions =
            if (catalog?.permissionsSupported == true) {
                catalog.autoAcceptPermissions
            } else {
                null
            },
    )
}

/** Draft transition for switching provider within the effective catalog (selects its first model). */
fun v1DraftSelectProvider(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    providerId: String,
): V1ModelPickerDraft {
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    val provider =
        v1SelectablePickerProviders(catalog.providers).firstOrNull { it.providerId == providerId }
            ?: return draft
    val modelId = provider.models.firstOrNull()?.modelId
    val variants = v1DraftAvailableVariants(catalog, providerId, modelId)
    return draft.copy(
        providerId = providerId,
        modelId = modelId,
        variant = draft.variant?.takeIf { it in variants },
    )
}

/** Draft transition for picking a model; drops a variant that the new model does not support. */
fun v1DraftSelectModel(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    providerId: String,
    modelId: String,
): V1ModelPickerDraft {
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    val provider =
        v1SelectablePickerProviders(catalog.providers).firstOrNull { it.providerId == providerId }
            ?: return draft
    if (provider.models.none { it.modelId == modelId }) return draft
    val variants = v1DraftAvailableVariants(catalog, providerId, modelId)
    return draft.copy(
        providerId = providerId,
        modelId = modelId,
        variant = draft.variant?.takeIf { it in variants },
    )
}

/** Draft transition for selecting an agent preset; unknown presets are ignored. */
fun v1DraftSelectPreset(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    presetId: String?,
): V1ModelPickerDraft {
    if (presetId == null) return draft.copy(presetId = null)
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    if (catalog.presets.none { it.id == presetId }) return draft
    return draft.copy(presetId = presetId)
}

/** Draft transition for reasoning effort; null selects the model default. */
fun v1DraftSelectVariant(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    variant: String?,
): V1ModelPickerDraft {
    if (variant == null) return draft.copy(variant = null)
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    val resolution = v1ResolveDraftModel(catalog, draft)
    val variants = v1DraftAvailableVariants(catalog, resolution.providerId, resolution.modelId)
    if (variant !in variants) return draft
    return draft.copy(variant = variant)
}

/** Draft transition for Fast mode; unsupported targets ignore the change. */
fun v1DraftToggleFastMode(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    enabled: Boolean,
): V1ModelPickerDraft {
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    if (!catalog.fastModeAvailable) return draft
    return draft.copy(fastModeEnabled = enabled)
}

/** Draft transition for auto-allow permissions; unsupported targets ignore the change. */
fun v1DraftToggleAutoAccept(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
    enabled: Boolean,
): V1ModelPickerDraft {
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId) ?: return draft
    if (!catalog.permissionsSupported) return draft
    return draft.copy(autoAcceptPermissions = enabled)
}

/** Visible picker sections for the transactional draft and its effective runtime catalog. */
fun v1ModelPickerDraftSections(
    state: V1ModelPickerState,
    actions: V1ModelPickerActions,
    draft: V1ModelPickerDraft,
): V1ModelPickerSections {
    val evaluation = v1EvaluateModelPickerDraft(state, draft, actions)
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId)
    val selectableProviders = v1SelectablePickerProviders(catalog?.providers.orEmpty())
    val showRuntimes =
        state.runtimes.isNotEmpty() ||
            !state.runtimeLabel.isNullOrBlank() ||
            actions.onManageAgents != null ||
            actions.onOpenSettings != null
    val showPresets =
        catalog != null &&
            (catalog.presets.isNotEmpty() ||
                catalog.presetsLoading ||
                !catalog.presetsError.isNullOrBlank())
    return V1ModelPickerSections(
        showRuntimes = showRuntimes,
        showProviders = true,
        showProviderSwitch = selectableProviders.size > 1,
        showPresets = showPresets,
        showVariants =
            evaluation.availableVariants.isNotEmpty() &&
                (actions.onSelectVariant != null || actions.onConfirm != null),
        showFastMode =
            catalog?.fastModeAvailable == true &&
                (actions.onToggleFastMode != null || actions.onConfirm != null),
        showPermissions =
            catalog?.permissionsSupported == true &&
                (actions.onToggleAutoAccept != null || actions.onConfirm != null),
    )
}

/** Display label for the draft's resolved model, falling back to the id for stale selections. */
fun v1DraftSelectedModelLabel(
    state: V1ModelPickerState,
    draft: V1ModelPickerDraft,
): String? {
    val catalog = v1EffectiveRuntimeCatalog(state, draft.runtimeId)
    val providerId: String?
    val modelId: String?
    if (catalog != null) {
        val resolution = v1ResolveDraftModel(catalog, draft)
        providerId = resolution.providerId
        modelId = resolution.modelId
    } else {
        providerId = draft.providerId
        modelId = draft.modelId
    }
    val id = modelId?.takeIf { it.isNotBlank() } ?: return null
    val model =
        catalog?.providers
            ?.firstOrNull { providerId == null || it.providerId == providerId }
            ?.models
            ?.firstOrNull { it.modelId == id }
            ?: catalog?.providers?.firstNotNullOfOrNull { provider ->
                provider.models.firstOrNull { it.modelId == id }
            }
    return model?.label?.takeIf { it.isNotBlank() } ?: id
}

fun v1DraftDisplayProviderId(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
): String? = evaluation.resolvedDraft?.providerId ?: draft.providerId

fun v1DraftDisplayModelId(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
): String? = evaluation.resolvedDraft?.modelId ?: draft.modelId

fun v1DraftDisplayPresetId(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation? = null,
): String? = evaluation?.resolvedDraft?.presetId ?: draft.presetId

fun v1DraftDisplayVariant(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
): String? = evaluation.resolvedDraft?.variant ?: draft.variant

fun v1DraftDisplayFastMode(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
): Boolean = evaluation.resolvedDraft?.fastModeEnabled ?: draft.fastModeEnabled ?: false

fun v1DraftDisplayAutoAccept(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
): Boolean = evaluation.resolvedDraft?.autoAcceptPermissions ?: draft.autoAcceptPermissions ?: false

fun v1DraftIsRuntimeSelected(
    draft: V1ModelPickerDraft,
    runtimeId: String,
): Boolean = draft.runtimeId == runtimeId

fun v1DraftIsProviderSelected(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
    providerId: String,
): Boolean = v1DraftDisplayProviderId(draft, evaluation) == providerId

fun v1DraftIsModelSelected(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
    providerId: String,
    modelId: String,
): Boolean =
    v1DraftDisplayProviderId(draft, evaluation) == providerId &&
        v1DraftDisplayModelId(draft, evaluation) == modelId

fun v1DraftIsPresetSelected(
    draft: V1ModelPickerDraft,
    presetId: String,
    evaluation: V1ModelPickerDraftEvaluation? = null,
): Boolean = v1DraftDisplayPresetId(draft, evaluation) == presetId

fun v1DraftIsVariantSelected(
    draft: V1ModelPickerDraft,
    evaluation: V1ModelPickerDraftEvaluation,
    variant: String?,
): Boolean = v1DraftDisplayVariant(draft, evaluation) == variant
