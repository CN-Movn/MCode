package com.movn.mcode.feature.shell

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ModelPickerTransactionTest {
    @Test
    fun restoredPreviewKeepsUnconfirmedChoicesOnlyForItsSourceRuntime() {
        val scope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = value is String || value is Boolean
        }
        val saver = v1PickerDraftSaver("home")
        val empty = V1ModelPickerDraft(runtimeId = "home")
        val preview = V1ModelPickerDraft("other", "provider", "model", "preset", "high", false, true)
        for (draft in listOf(empty, preview)) {
            val saved = with(saver) { requireNotNull(scope.save(draft)) }
            assertEquals(draft, saver.restore(saved))
            assertNull(v1PickerDraftSaver("other").restore(saved))
        }
    }

    private fun model(
        providerId: String,
        modelId: String,
        label: String = modelId,
        variants: List<String> = emptyList(),
    ) = V1ModelPickerModel(
        providerId = providerId,
        modelId = modelId,
        label = label,
        variants = variants,
    )

    private fun provider(
        id: String,
        models: List<V1ModelPickerModel>,
        connected: Boolean = true,
    ) = V1ModelPickerProvider(
        providerId = id,
        label = id.replaceFirstChar { it.uppercase() },
        models = models,
        connected = connected,
    )

    private val committedProviders =
        listOf(
            provider("openai", listOf(model("openai", "gpt-5", "GPT-5"), model("openai", "gpt-5-mini", "GPT-5 mini"))),
            provider("anthropic", listOf(model("anthropic", "sonnet", "Claude Sonnet"))),
            provider("disconnected", listOf(model("disconnected", "ghost")), connected = false),
            provider("empty", emptyList()),
        )

    private fun committedState() =
        V1ModelPickerState(
            runtimeId = "local",
            runtimeLabel = "OpenCode",
            runtimeStatusLabel = "Connected",
            runtimes =
                listOf(
                    V1ModelPickerRuntime("local", "OpenCode", "Connected", selected = true, enabled = true),
                    V1ModelPickerRuntime("codex", "Codex", "Connected", selected = false, enabled = true),
                    V1ModelPickerRuntime("offline", "Offline", "Unavailable", selected = false, enabled = false),
                ),
            providers = committedProviders,
            selectedProviderId = "openai",
            selectedModelId = "gpt-5",
            presets =
                listOf(
                    V1ModelPickerPreset("build", "Build", subtitle = "Default", selected = true),
                    V1ModelPickerPreset("plan", "Plan"),
                ),
            variants = listOf("low", "high"),
            selectedVariant = "high",
            fastModeAvailable = true,
            fastModeEnabled = true,
            fastModeDescription = "Faster tier",
            permissionsSupported = true,
            autoAcceptPermissions = true,
        )

    private fun codexCatalog() =
        V1ModelPickerRuntimeCatalog(
            runtimeId = "codex",
            runtimeLabel = "Codex",
            runtimeStatusLabel = "Connected",
            providers =
                listOf(
                    provider("codex", listOf(model("codex", "codex-mini", "Codex Mini"))),
                    provider("anthropic", listOf(model("anthropic", "sonnet", "Claude Sonnet"))),
                ),
            selectedProviderId = "codex",
            selectedModelId = "codex-mini",
            presets = listOf(V1ModelPickerPreset("codex-default", "Codex default")),
            variants = listOf("minimal", "high"),
            selectedVariant = null,
            fastModeAvailable = true,
            fastModeEnabled = false,
            permissionsSupported = false,
            autoAcceptPermissions = true,
        )

    private fun stateWithCodex(catalog: V1ModelPickerRuntimeCatalog = codexCatalog()) =
        committedState().copy(runtimeCatalogs = mapOf("codex" to catalog))

    private fun transactionalActions(
        onPreviewRuntime: ((String) -> Unit)? = null,
        onConfirm: ((V1ModelPickerDraft) -> Unit)? = {},
    ) = V1ModelPickerActions(onPreviewRuntime = onPreviewRuntime, onConfirm = onConfirm)

    @Test
    fun `initial draft mirrors committed selection and supported capabilities`() {
        val state = committedState()
        val draft = v1InitialModelPickerDraft(state)
        assertEquals("local", draft.runtimeId)
        assertEquals("openai", draft.providerId)
        assertEquals("gpt-5", draft.modelId)
        assertEquals("build", draft.presetId)
        assertEquals("high", draft.variant)
        assertEquals(true, draft.fastModeEnabled)
        assertEquals(true, draft.autoAcceptPermissions)

        val unsupported =
            v1InitialModelPickerDraft(
                state.copy(
                    presets = listOf(V1ModelPickerPreset("build", "Build", selected = false)),
                    fastModeAvailable = false,
                    fastModeEnabled = true,
                    permissionsSupported = false,
                    autoAcceptPermissions = true,
                ),
            )
        assertNull(unsupported.presetId)
        assertNull(unsupported.fastModeEnabled)
        assertNull(unsupported.autoAcceptPermissions)
        assertEquals("gpt-5", unsupported.modelId)
    }

    @Test
    fun `draft edits never invoke legacy immediate callbacks or mutate committed state`() {
        val state = committedState()
        val calls = mutableListOf<String>()
        val confirmed = mutableListOf<V1ModelPickerDraft>()
        val actions =
            V1ModelPickerActions(
                onSelectRuntime = { calls += "runtime:$it" },
                onSelectModel = { providerId, modelId -> calls += "model:$providerId/$modelId" },
                onSelectPreset = { calls += "preset:$it" },
                onSelectVariant = { _, _, variant -> calls += "variant:$variant" },
                onToggleFastMode = { calls += "fast:$it" },
                onToggleAutoAccept = { calls += "autoAccept:$it" },
                onPreviewRuntime = { calls += "preview:$it" },
                onConfirm = { confirmed += it },
            )

        var draft = v1InitialModelPickerDraft(state)
        draft = v1DraftSelectModel(state, draft, "anthropic", "sonnet")
        assertEquals("anthropic", draft.providerId)
        assertEquals("sonnet", draft.modelId)
        assertNull("variant unsupported by new model is dropped", draft.variant)

        draft = v1DraftSelectPreset(state, draft, "plan")
        draft = v1DraftToggleFastMode(state, draft, false)
        draft = v1DraftToggleAutoAccept(state, draft, false)
        draft = v1DraftSelectProvider(state, draft, "openai")
        draft = v1DraftSelectVariant(state, draft, "low")

        assertTrue("no immediate callback should fire while editing", calls.isEmpty())
        assertTrue(confirmed.isEmpty())
        assertEquals("local", state.runtimeId)
        assertEquals("openai", state.selectedProviderId)
        assertEquals("gpt-5", state.selectedModelId)
        assertEquals("high", state.selectedVariant)
        assertTrue(state.fastModeEnabled)
        assertTrue(state.autoAcceptPermissions)

        val emitted = v1ConfirmModelPickerDraft(state, draft, actions)
        assertNotNull(emitted)
        assertEquals(1, confirmed.size)
        assertEquals(emitted, confirmed.single())
        assertEquals("openai", emitted!!.providerId)
        assertEquals("gpt-5", emitted.modelId)
        assertEquals("plan", emitted.presetId)
        assertEquals("low", emitted.variant)
        assertEquals(false, emitted.fastModeEnabled)
        assertEquals(false, emitted.autoAcceptPermissions)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `switching runtime only changes the draft and resolves target defaults from preview catalog`() {
        val state = stateWithCodex()
        val initial = v1InitialModelPickerDraft(state)
        val previews = mutableListOf<String>()
        val actions = transactionalActions(onPreviewRuntime = { previews += it })

        val switched = v1DraftSelectRuntime(state, initial, "codex")
        assertEquals("codex", switched.runtimeId)
        assertNull(switched.providerId)
        assertNull(switched.modelId)
        assertNull(switched.presetId)
        assertNull(switched.variant)
        assertEquals(false, switched.fastModeEnabled)
        assertNull("permissions unsupported by target stays null", switched.autoAcceptPermissions)
        assertTrue("pure reducer does not invoke preview callback", previews.isEmpty())
        assertEquals("local", state.runtimeId)

        val evaluation = v1EvaluateModelPickerDraft(state, switched, actions)
        assertEquals(V1ModelPickerCatalogPhase.READY, evaluation.phase)
        assertTrue(evaluation.canConfirm)
        assertEquals(V1ModelPickerDraftIssue.NONE, evaluation.issue)
        val resolved = evaluation.resolvedDraft!!
        assertEquals("codex", resolved.runtimeId)
        assertEquals("codex", resolved.providerId)
        assertEquals("codex-mini", resolved.modelId)
        assertNull(resolved.presetId)
        assertNull(resolved.variant)
        assertEquals(false, resolved.fastModeEnabled)
        assertNull(resolved.autoAcceptPermissions)

        val back = v1DraftSelectRuntime(state, switched, "local")
        assertEquals(initial, back)
    }

    @Test
    fun `target catalog selected preset and variant become defaults when draft has no explicit choice`() {
        val catalog =
            codexCatalog().copy(
                presets = listOf(V1ModelPickerPreset("codex-default", "Codex default", selected = true)),
                selectedVariant = "high",
            )
        val state = stateWithCodex(catalog)
        val draft = v1DraftSelectRuntime(state, v1InitialModelPickerDraft(state), "codex")
        val evaluation = v1EvaluateModelPickerDraft(state, draft, transactionalActions())
        assertTrue(evaluation.canConfirm)
        assertEquals("codex-default", evaluation.resolvedDraft!!.presetId)
        assertEquals("high", evaluation.resolvedDraft!!.variant)
        assertTrue(v1DraftIsPresetSelected(draft, "codex-default", evaluation))
        assertTrue(v1DraftIsVariantSelected(draft, evaluation, "high"))

        val explicit =
            v1DraftSelectVariant(state, v1DraftSelectPreset(state, draft, "codex-default"), "minimal")
        val explicitEval = v1EvaluateModelPickerDraft(state, explicit, transactionalActions())
        assertTrue(explicitEval.canConfirm)
        assertEquals("minimal", explicitEval.resolvedDraft!!.variant)
    }

    @Test
    fun `disabled or unknown runtimes are ignored and preview maps override committed fallback`() {
        val state = stateWithCodex()
        val initial = v1InitialModelPickerDraft(state)
        assertSame(initial, v1DraftSelectRuntime(state, initial, "offline"))
        assertSame(initial, v1DraftSelectRuntime(state, initial, "missing"))
        assertSame(initial, v1DraftSelectRuntime(state, initial, "local"))

        val committedCatalog = v1EffectiveRuntimeCatalog(state, "local")
        assertNotNull(committedCatalog)
        assertEquals("openai", committedCatalog!!.selectedProviderId)
        assertEquals("gpt-5", committedCatalog.selectedModelId)
        assertEquals(listOf("low", "high"), committedCatalog.variants)
        assertNull(v1EffectiveRuntimeCatalog(state, "unknown"))
        assertNull(v1EffectiveRuntimeCatalog(state, null))

        val override = V1ModelPickerRuntimeCatalog(runtimeId = "local", providersLoading = true)
        val overridden = state.copy(runtimeCatalogs = mapOf("local" to override, "codex" to codexCatalog()))
        assertTrue(v1EffectiveRuntimeCatalog(overridden, "local")!!.providersLoading)
        val evaluation = v1EvaluateModelPickerDraft(overridden, initial, transactionalActions())
        assertFalse(evaluation.canConfirm)
        assertEquals(V1ModelPickerDraftIssue.CATALOG_LOADING, evaluation.issue)
    }

    @Test
    fun `preview loading and errors disable confirm until the target catalog arrives`() {
        val initial = v1InitialModelPickerDraft(committedState())
        val loadingState = committedState()
        val waitingDraft = v1DraftSelectRuntime(loadingState, initial, "codex")
        val waitingEval = v1EvaluateModelPickerDraft(loadingState, waitingDraft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.LOADING, waitingEval.phase)
        assertEquals(V1ModelPickerDraftIssue.CATALOG_LOADING, waitingEval.issue)
        assertFalse(waitingEval.canConfirm)
        assertNull(waitingEval.resolvedDraft)

        val loadingStateWithEntry =
            stateWithCodex(codexCatalog().copy(providersLoading = true))
        val loadingEval = v1EvaluateModelPickerDraft(loadingStateWithEntry, waitingDraft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.LOADING, loadingEval.phase)
        assertEquals(V1ModelPickerDraftIssue.CATALOG_LOADING, loadingEval.issue)
        assertFalse(loadingEval.canConfirm)

        val presetsLoading =
            stateWithCodex(codexCatalog().copy(presetsLoading = true))
        val presetsLoadingEval = v1EvaluateModelPickerDraft(presetsLoading, waitingDraft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.LOADING, presetsLoadingEval.phase)
        assertFalse(presetsLoadingEval.canConfirm)

        val errored =
            stateWithCodex(codexCatalog().copy(providersError = "Agent offline"))
        val errorEval = v1EvaluateModelPickerDraft(errored, waitingDraft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.ERROR, errorEval.phase)
        assertEquals(V1ModelPickerDraftIssue.CATALOG_ERROR, errorEval.issue)
        assertEquals("Agent offline", errorEval.catalogError)
        assertFalse(errorEval.canConfirm)

        val presetError =
            stateWithCodex(codexCatalog().copy(presetsError = "Preset load failed"))
        val presetErrorEval = v1EvaluateModelPickerDraft(presetError, waitingDraft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.ERROR, presetErrorEval.phase)
        assertEquals("Preset load failed", presetErrorEval.catalogError)
        assertFalse(presetErrorEval.canConfirm)

        val confirmed = v1ConfirmModelPickerDraft(errored, waitingDraft, transactionalActions())
        assertNull("blocked confirm must not emit", confirmed)
    }

    @Test
    fun `empty target catalog allows runtime-only confirm but rejects stale model ids`() {
        val emptyCatalog =
            codexCatalog().copy(
                providers =
                    listOf(
                        provider("disconnected", listOf(model("disconnected", "ghost")), connected = false),
                        provider("empty", emptyList()),
                    ),
            )
        val state = stateWithCodex(emptyCatalog)
        val draft = v1DraftSelectRuntime(state, v1InitialModelPickerDraft(state), "codex")
        val evaluation = v1EvaluateModelPickerDraft(state, draft, transactionalActions())
        assertEquals(V1ModelPickerCatalogPhase.EMPTY, evaluation.phase)
        assertTrue(evaluation.canConfirm)
        assertEquals(V1ModelPickerDraftIssue.NONE, evaluation.issue)
        assertEquals(null, evaluation.resolvedDraft!!.providerId)
        assertEquals(null, evaluation.resolvedDraft!!.modelId)
        assertEquals(false, evaluation.resolvedDraft!!.fastModeEnabled)
        assertNull(evaluation.resolvedDraft!!.autoAcceptPermissions)

        val confirmed = mutableListOf<V1ModelPickerDraft>()
        val actions = transactionalActions(onConfirm = { confirmed += it })
        val emitted = v1ConfirmModelPickerDraft(state, draft, actions)
        assertNotNull(emitted)
        assertEquals(1, confirmed.size)
        assertEquals("codex", confirmed.single().runtimeId)
        assertNull(confirmed.single().providerId)
        assertNull(confirmed.single().modelId)

        val stale = draft.copy(providerId = "disconnected", modelId = "ghost")
        val staleEval = v1EvaluateModelPickerDraft(state, stale, actions)
        assertEquals(V1ModelPickerDraftIssue.INVALID_MODEL, staleEval.issue)
        assertFalse(staleEval.canConfirm)
        assertNull(v1ConfirmModelPickerDraft(state, stale, actions))
        assertEquals(1, confirmed.size)
    }

    @Test
    fun `invalid model preset and variant block confirmation`() {
        val state = stateWithCodex()
        val base = v1InitialModelPickerDraft(state)
        val actions = transactionalActions()

        val badModel = v1EvaluateModelPickerDraft(state, base.copy(modelId = "missing"), actions)
        assertEquals(V1ModelPickerDraftIssue.INVALID_MODEL, badModel.issue)
        assertFalse(badModel.canConfirm)

        val partialModel = v1EvaluateModelPickerDraft(state, base.copy(modelId = null), actions)
        assertEquals(V1ModelPickerDraftIssue.INVALID_MODEL, partialModel.issue)
        assertFalse(partialModel.canConfirm)

        val badPreset = v1EvaluateModelPickerDraft(state, base.copy(presetId = "missing"), actions)
        assertEquals(V1ModelPickerDraftIssue.INVALID_PRESET, badPreset.issue)
        assertFalse(badPreset.canConfirm)

        val badVariant = v1EvaluateModelPickerDraft(state, base.copy(variant = "extreme"), actions)
        assertEquals(V1ModelPickerDraftIssue.UNSUPPORTED_VARIANT, badVariant.issue)
        assertFalse(badVariant.canConfirm)

        val switched = v1DraftSelectRuntime(state, base, "codex")
        val badPreviewModel =
            v1EvaluateModelPickerDraft(
                state,
                switched.copy(providerId = "codex", modelId = "missing"),
                actions,
            )
        assertEquals(V1ModelPickerDraftIssue.INVALID_MODEL, badPreviewModel.issue)
        assertFalse(badPreviewModel.canConfirm)

        val badPreviewPreset =
            v1EvaluateModelPickerDraft(state, switched.copy(presetId = "not-in-codex"), actions)
        assertEquals(V1ModelPickerDraftIssue.INVALID_PRESET, badPreviewPreset.issue)

        val variantNotInTarget =
            v1EvaluateModelPickerDraft(state, switched.copy(variant = "low"), actions)
        assertEquals(V1ModelPickerDraftIssue.UNSUPPORTED_VARIANT, variantNotInTarget.issue)
    }

    @Test
    fun `changing models drops variants unsupported by the new model while keeping supported ones`() {
        val state =
            committedState().copy(
                providers =
                    listOf(
                        provider(
                            "openai",
                            listOf(
                                model("openai", "gpt-5", "GPT-5", variants = listOf("low", "high")),
                                model("openai", "gpt-5-mini", "GPT-5 mini", variants = listOf("low")),
                                model("openai", "plain", "Plain"),
                            ),
                        ),
                    ),
            )
        val actions = transactionalActions()
        val draft = v1InitialModelPickerDraft(state)
        assertEquals("high", draft.variant)

        val toMini = v1DraftSelectModel(state, draft, "openai", "gpt-5-mini")
        assertEquals("gpt-5-mini", toMini.modelId)
        assertNull("high is not supported by mini", toMini.variant)
        assertSame(toMini, v1DraftSelectVariant(state, toMini, "high"))
        assertSame(toMini, v1DraftSelectVariant(state, toMini, "extreme"))

        val miniLow = v1DraftSelectVariant(state, toMini, "low")
        assertEquals("low", miniLow.variant)
        val miniEval = v1EvaluateModelPickerDraft(state, miniLow, actions)
        assertTrue(miniEval.canConfirm)
        assertEquals(listOf("low"), miniEval.availableVariants)

        val toPlain = v1DraftSelectModel(state, miniLow, "openai", "plain")
        assertNull(toPlain.variant)
        assertTrue(v1EvaluateModelPickerDraft(state, toPlain, actions).availableVariants.isEmpty())

        val invalidModel = v1DraftSelectModel(state, draft, "openai", "missing")
        assertSame(draft, invalidModel)
        val invalidProvider = v1DraftSelectProvider(state, draft, "disconnected")
        assertSame(draft, invalidProvider)
    }

    @Test
    fun `fast mode and auto-accept are capability gated per target catalog`() {
        val base = committedState()
        val noCaps = base.copy(fastModeAvailable = false, permissionsSupported = false)
        val supportedDraft = v1InitialModelPickerDraft(noCaps)
        assertNull(supportedDraft.fastModeEnabled)
        assertNull(supportedDraft.autoAcceptPermissions)
        assertSame(supportedDraft, v1DraftToggleFastMode(noCaps, supportedDraft, true))
        assertSame(supportedDraft, v1DraftToggleAutoAccept(noCaps, supportedDraft, true))
        val noCapsEval = v1EvaluateModelPickerDraft(noCaps, supportedDraft, transactionalActions())
        assertTrue(noCapsEval.canConfirm)
        assertNull(noCapsEval.resolvedDraft!!.fastModeEnabled)
        assertNull(noCapsEval.resolvedDraft!!.autoAcceptPermissions)

        val explicitFast = v1EvaluateModelPickerDraft(
            noCaps,
            supportedDraft.copy(fastModeEnabled = true),
            transactionalActions(),
        )
        assertEquals(V1ModelPickerDraftIssue.FAST_UNSUPPORTED, explicitFast.issue)
        assertFalse(explicitFast.canConfirm)
        assertNull(explicitFast.resolvedDraft!!.fastModeEnabled)

        val explicitPermissions = v1EvaluateModelPickerDraft(
            noCaps,
            supportedDraft.copy(autoAcceptPermissions = true),
            transactionalActions(),
        )
        assertEquals(V1ModelPickerDraftIssue.PERMISSIONS_UNSUPPORTED, explicitPermissions.issue)
        assertFalse(explicitPermissions.canConfirm)
        assertNull(explicitPermissions.resolvedDraft!!.autoAcceptPermissions)

        val fastOnly = base.copy(permissionsSupported = false)
        val fastOnlyDraft = v1InitialModelPickerDraft(fastOnly)
        assertEquals(true, fastOnlyDraft.fastModeEnabled)
        assertNull(fastOnlyDraft.autoAcceptPermissions)
        val toggled = v1DraftToggleFastMode(fastOnly, fastOnlyDraft, false)
        assertEquals(false, toggled.fastModeEnabled)
        assertSame(toggled, v1DraftToggleAutoAccept(fastOnly, toggled, true))
        val fastEval = v1EvaluateModelPickerDraft(fastOnly, toggled, transactionalActions())
        assertTrue(fastEval.canConfirm)
        assertEquals(false, fastEval.resolvedDraft!!.fastModeEnabled)
        assertNull(fastEval.resolvedDraft!!.autoAcceptPermissions)

        val state = stateWithCodex()
        val switched = v1DraftSelectRuntime(state, v1InitialModelPickerDraft(state), "codex")
        assertEquals(false, switched.fastModeEnabled)
        assertNull(switched.autoAcceptPermissions)
        assertEquals(true, v1DraftToggleFastMode(state, switched, true).fastModeEnabled)
        assertSame(switched, v1DraftToggleAutoAccept(state, switched, true))
        val switchedEval = v1EvaluateModelPickerDraft(
            state,
            v1DraftToggleFastMode(state, switched, true),
            transactionalActions(),
        )
        assertTrue(switchedEval.canConfirm)
        assertEquals(true, switchedEval.resolvedDraft!!.fastModeEnabled)
        assertNull(switchedEval.resolvedDraft!!.autoAcceptPermissions)
    }

    @Test
    fun `applying disables confirm while apply errors keep draft intact for retry`() {
        val state = stateWithCodex()
        val draft = v1DraftSelectRuntime(state, v1InitialModelPickerDraft(state), "codex")
        val confirmed = mutableListOf<V1ModelPickerDraft>()
        val actions = transactionalActions(onConfirm = { confirmed += it })

        val applyingEval = v1EvaluateModelPickerDraft(state.copy(applying = true), draft, actions)
        assertFalse(applyingEval.canConfirm)
        assertEquals(V1ModelPickerDraftIssue.APPLYING, applyingEval.issue)
        assertNull(v1ConfirmModelPickerDraft(state.copy(applying = true), draft, actions))
        assertTrue(confirmed.isEmpty())

        val errorState = state.copy(applyError = "Session is busy")
        val errorEval = v1EvaluateModelPickerDraft(errorState, draft, actions)
        assertTrue("failed apply keeps sheet usable for retry", errorEval.canConfirm)
        assertEquals(V1ModelPickerDraftIssue.NONE, errorEval.issue)
        assertEquals("local", errorState.runtimeId)

        val emitted = v1ConfirmModelPickerDraft(errorState, draft, actions)
        assertNotNull(emitted)
        assertEquals(1, confirmed.size)
        assertEquals("codex", confirmed.single().runtimeId)
        assertEquals("failed apply leaves committed runtime untouched", "local", errorState.runtimeId)
    }

    @Test
    fun `confirmed draft is emitted once with full resolved fields and blocked attempts are silent`() {
        val state = stateWithCodex()
        var draft = v1DraftSelectRuntime(state, v1InitialModelPickerDraft(state), "codex")
        draft = v1DraftSelectPreset(state, draft, "codex-default")
        draft = v1DraftSelectModel(state, draft, "anthropic", "sonnet")
        draft = v1DraftToggleFastMode(state, draft, true)
        val confirmed = mutableListOf<V1ModelPickerDraft>()
        val actions = transactionalActions(onConfirm = { confirmed += it })

        val emitted = v1ConfirmModelPickerDraft(state, draft, actions)
        val expected =
            V1ModelPickerDraft(
                runtimeId = "codex",
                providerId = "anthropic",
                modelId = "sonnet",
                presetId = "codex-default",
                variant = null,
                fastModeEnabled = true,
                autoAcceptPermissions = null,
            )
        assertEquals(expected, emitted)
        assertEquals(listOf(expected), confirmed)

        assertNull(v1ConfirmModelPickerDraft(state.copy(applying = true), draft, actions))
        assertNull(
            v1ConfirmModelPickerDraft(
                state,
                draft.copy(modelId = "missing"),
                actions,
            ),
        )
        assertEquals("only the valid confirm emits", 1, confirmed.size)
    }

    @Test
    fun `repeated draft transitions are deterministic and idempotent`() {
        val state = stateWithCodex()
        val initial = v1InitialModelPickerDraft(state)
        val switched = v1DraftSelectRuntime(state, initial, "codex")
        assertSame(switched, v1DraftSelectRuntime(state, switched, "codex"))

        val picked = v1DraftSelectProvider(state, switched, "anthropic")
        assertEquals(picked, v1DraftSelectProvider(state, picked, "anthropic"))
        val sonic = v1DraftSelectModel(state, picked, "anthropic", "sonnet")
        assertEquals(sonic, v1DraftSelectModel(state, sonic, "anthropic", "sonnet"))
        val preset = v1DraftSelectPreset(state, sonic, "codex-default")
        assertEquals(preset, v1DraftSelectPreset(state, preset, "codex-default"))
        val fast = v1DraftToggleFastMode(state, preset, true)
        assertEquals(fast, v1DraftToggleFastMode(state, fast, true))

        val again =
            v1DraftToggleFastMode(
                state,
                v1DraftSelectPreset(
                    state,
                    v1DraftSelectModel(
                        state,
                        v1DraftSelectProvider(
                            state,
                            v1DraftSelectRuntime(state, initial, "codex"),
                            "anthropic",
                        ),
                        "anthropic",
                        "sonnet",
                    ),
                    "codex-default",
                ),
                true,
            )
        assertEquals(fast, again)
        assertEquals(
            v1EvaluateModelPickerDraft(state, fast, transactionalActions()),
            v1EvaluateModelPickerDraft(state, again, transactionalActions()),
        )
        assertEquals("local", state.runtimeId)
    }

    @Test
    fun `draft sections follow preview capabilities and transactional wiring`() {
        val state = stateWithCodex()
        val initial = v1InitialModelPickerDraft(state)
        val actions = transactionalActions()

        val committedSections = v1ModelPickerDraftSections(state, actions, initial)
        assertTrue(committedSections.showRuntimes)
        assertTrue(committedSections.showProviders)
        assertTrue(committedSections.showProviderSwitch)
        assertTrue(committedSections.showPresets)
        assertTrue(committedSections.showVariants)
        assertTrue(committedSections.showFastMode)
        assertTrue(committedSections.showPermissions)

        val limitedCatalog =
            codexCatalog().copy(
                presets = emptyList(),
                variants = emptyList(),
                fastModeAvailable = false,
                permissionsSupported = false,
            )
        val limited = stateWithCodex(limitedCatalog)
        val switched = v1DraftSelectRuntime(limited, v1InitialModelPickerDraft(limited), "codex")
        val limitedSections = v1ModelPickerDraftSections(limited, actions, switched)
        assertTrue(limitedSections.showRuntimes)
        assertTrue(limitedSections.showProviders)
        assertTrue(limitedSections.showProviderSwitch)
        assertFalse(limitedSections.showPresets)
        assertFalse(limitedSections.showVariants)
        assertFalse(limitedSections.showFastMode)
        assertFalse(limitedSections.showPermissions)

        val emptySections =
            v1ModelPickerDraftSections(
                stateWithCodex(limitedCatalog.copy(providers = emptyList())),
                actions,
                switched,
            )
        assertTrue(emptySections.showProviders)
        assertFalse(emptySections.showProviderSwitch)
    }

    @Test
    fun `draft labels and selection checks follow resolved target selections`() {
        val state = stateWithCodex()
        val initial = v1InitialModelPickerDraft(state)
        val initialEval = v1EvaluateModelPickerDraft(state, initial, transactionalActions())
        assertEquals("GPT-5", v1DraftSelectedModelLabel(state, initial))
        assertEquals("openai", v1DraftDisplayProviderId(initial, initialEval))
        assertEquals("gpt-5", v1DraftDisplayModelId(initial, initialEval))
        assertEquals("high", v1DraftDisplayVariant(initial, initialEval))
        assertTrue(v1DraftDisplayFastMode(initial, initialEval))
        assertTrue(v1DraftDisplayAutoAccept(initial, initialEval))
        assertTrue(v1DraftIsRuntimeSelected(initial, "local"))
        assertFalse(v1DraftIsRuntimeSelected(initial, "codex"))
        assertTrue(v1DraftIsProviderSelected(initial, initialEval, "openai"))
        assertFalse(v1DraftIsProviderSelected(initial, initialEval, "anthropic"))
        assertTrue(v1DraftIsModelSelected(initial, initialEval, "openai", "gpt-5"))
        assertFalse(v1DraftIsModelSelected(initial, initialEval, "openai", "gpt-5-mini"))
        assertTrue(v1DraftIsPresetSelected(initial, "build"))
        assertFalse(v1DraftIsPresetSelected(initial, "plan"))
        assertTrue(v1DraftIsVariantSelected(initial, initialEval, "high"))
        assertFalse(v1DraftIsVariantSelected(initial, initialEval, null))

        val switched = v1DraftSelectRuntime(state, initial, "codex")
        assertEquals("Codex Mini", v1DraftSelectedModelLabel(state, switched))
        val switchedEval = v1EvaluateModelPickerDraft(state, switched, transactionalActions())
        assertTrue(v1DraftIsRuntimeSelected(switched, "codex"))
        assertTrue(v1DraftIsProviderSelected(switched, switchedEval, "codex"))
        assertTrue(v1DraftIsModelSelected(switched, switchedEval, "codex", "codex-mini"))
        assertTrue(v1DraftIsVariantSelected(switched, switchedEval, null))
        assertFalse(v1DraftDisplayFastMode(switched, switchedEval))
        assertFalse(v1DraftDisplayAutoAccept(switched, switchedEval))

        val pending = v1DraftSelectRuntime(committedState(), initial, "codex")
        assertNull(v1DraftSelectedModelLabel(committedState(), pending))
        assertEquals("GPT-5 mini", v1DraftSelectedModelLabel(state, initial.copy(modelId = "gpt-5-mini")))
    }

    @Test
    fun `legacy callers without confirm keep immediate behavior and cannot confirm drafts`() {
        val state = committedState()
        val draft = v1InitialModelPickerDraft(state)
        val legacyActions =
            V1ModelPickerActions(
                onSelectRuntime = {},
                onSelectModel = { _, _ -> },
                onSelectPreset = {},
                onSelectVariant = { _, _, _ -> },
                onToggleFastMode = {},
                onToggleAutoAccept = {},
            )
        val evaluation = v1EvaluateModelPickerDraft(state, draft, legacyActions)
        assertFalse(evaluation.canConfirm)
        assertNull(v1ConfirmModelPickerDraft(state, draft, legacyActions))
        val sections = v1ModelPickerSections(state, legacyActions)
        assertTrue(sections.showRuntimes)
        assertTrue(sections.showProviders)
        assertTrue(sections.showPresets)
    }
}
