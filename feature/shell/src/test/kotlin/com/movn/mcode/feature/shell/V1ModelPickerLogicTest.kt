package com.movn.mcode.feature.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ModelPickerLogicTest {
    private fun model(
        providerId: String,
        modelId: String,
        label: String = modelId,
    ) = V1ModelPickerModel(
        providerId = providerId,
        modelId = modelId,
        label = label,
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

    private val providers =
        listOf(
            provider("openai", listOf(model("openai", "gpt-5", "GPT-5"), model("openai", "gpt-5-mini", "GPT-5 mini"))),
            provider("anthropic", listOf(model("anthropic", "sonnet", "Claude Sonnet"))),
            provider("disconnected", listOf(model("disconnected", "ghost")), connected = false),
            provider("empty", emptyList()),
        )

    @Test
    fun `provider grouping keeps only connected providers with models`() {
        val selectable = v1SelectablePickerProviders(providers)
        assertEquals(listOf("openai", "anthropic"), selectable.map { it.providerId })
        assertEquals(listOf("gpt-5", "gpt-5-mini"), selectable.first().models.map { it.modelId })
    }

    @Test
    fun `provider switch keeps a valid request and falls back to selection or first provider`() {
        assertEquals(
            "anthropic",
            v1ResolvePickerProviderId(providers, selectedProviderId = "openai", requestedProviderId = "anthropic"),
        )
        assertEquals(
            "openai",
            v1ResolvePickerProviderId(providers, selectedProviderId = "openai", requestedProviderId = "empty"),
        )
        assertEquals(
            "anthropic",
            v1ResolvePickerProviderId(providers, selectedProviderId = "anthropic", requestedProviderId = "disconnected"),
        )
        assertEquals(
            "openai",
            v1ResolvePickerProviderId(providers, selectedProviderId = null, requestedProviderId = null),
        )
        assertNull(v1ResolvePickerProviderId(emptyList(), selectedProviderId = null, requestedProviderId = null))
    }

    @Test
    fun `selected model label follows the resolved provider and model`() {
        val state =
            V1ModelPickerState(
                providers = providers,
                selectedProviderId = "anthropic",
                selectedModelId = "sonnet",
            )
        assertEquals("Claude Sonnet", v1PickerSelectedModelLabel(state))
        assertNull(v1PickerSelectedModelLabel(state.copy(selectedModelId = null)))
        assertEquals("missing", v1PickerSelectedModelLabel(state.copy(selectedProviderId = "openai", selectedModelId = "missing")))
    }

    @Test
    fun `chip metadata drops blanks and duplicates`() {
        assertNull(v1PickerChipMeta(listOf(null, "", "  ")))
        assertEquals("High", v1PickerChipMeta(listOf("High", null, "High")))
        assertEquals("High · Fast", v1PickerChipMeta(listOf("High", "Fast")))
    }

    @Test
    fun `sections are capability gated by state and wired callbacks`() {
        val baseActions =
            V1ModelPickerActions(
                onSelectRuntime = {},
                onSelectModel = { _, _ -> },
                onSelectPreset = {},
                onSelectVariant = { _, _, _ -> },
                onToggleFastMode = {},
                onToggleAutoAccept = {},
            )
        val rich =
            V1ModelPickerState(
                runtimeLabel = "OpenCode",
                runtimes = listOf(V1ModelPickerRuntime("local", "OpenCode", selected = true)),
                providers = providers,
                presets = listOf(V1ModelPickerPreset("build", "build", selected = true)),
                variants = listOf("low", "high"),
                selectedVariant = "high",
                fastModeAvailable = true,
                fastModeEnabled = true,
                permissionsSupported = true,
            )
        val richSections = v1ModelPickerSections(rich, baseActions)
        assertTrue(richSections.showRuntimes)
        assertTrue(richSections.showProviders)
        assertTrue(richSections.showProviderSwitch)
        assertTrue(richSections.showPresets)
        assertTrue(richSections.showVariants)
        assertTrue(richSections.showFastMode)
        assertTrue(richSections.showPermissions)

        val gated =
            v1ModelPickerSections(
                rich.copy(
                    runtimeLabel = null,
                    runtimes = emptyList(),
                    presets = emptyList(),
                    fastModeAvailable = false,
                    permissionsSupported = false,
                    variants = emptyList(),
                ),
                V1ModelPickerActions(onSelectModel = { _, _ -> }),
            )
        assertFalse(gated.showVariants)
        assertFalse(gated.showFastMode)
        assertFalse(gated.showPermissions)
        assertFalse(gated.showRuntimes)
        assertFalse(gated.showPresets)
    }

    @Test
    fun `single provider hides provider switch but keeps model list reachable`() {
        val state =
            V1ModelPickerState(
                providers = listOf(providers.first()),
                selectedProviderId = "openai",
                selectedModelId = "gpt-5",
            )
        val sections = v1ModelPickerSections(state, V1ModelPickerActions(onSelectModel = { _, _ -> }))
        assertTrue(sections.showProviders)
        assertFalse(sections.showProviderSwitch)
        assertEquals(listOf("gpt-5", "gpt-5-mini"), v1PickerModelsForProvider(state.providers, "openai").map { it.modelId })
    }

    @Test
    fun `fallback home state mirrors legacy options without inventing capabilities`() {
        val home =
            V1HomeState(
                agentLabel = "OpenCode",
                modelLabel = "GPT-5",
                projectLabel = null,
                agentOptions =
                    listOf(
                        V1AgentOption("local", "OpenCode", "Connected", selected = true, enabled = true),
                        V1AgentOption("codex", "Codex", "Unavailable", selected = false, enabled = false),
                    ),
                modelOptions =
                    listOf(
                        V1ModelOption(
                            providerId = "openai",
                            modelId = "gpt-5",
                            label = "GPT-5",
                            subtitle = "openai",
                            selected = true,
                        ),
                    ),
            )
        val fallback = v1FallbackHomePickerState(home)
        assertEquals("OpenCode", fallback.runtimeLabel)
        assertEquals(listOf("local", "codex"), fallback.runtimes.map { it.runtimeId })
        assertFalse(fallback.runtimes.last().enabled)
        assertEquals("openai", fallback.selectedProviderId)
        assertEquals("gpt-5", fallback.selectedModelId)
        assertEquals("GPT-5", v1PickerSelectedModelLabel(fallback))
        assertTrue(fallback.presets.isEmpty())
        assertTrue(fallback.variants.isEmpty())
        assertFalse(fallback.fastModeAvailable)
        assertFalse(fallback.permissionsSupported)
    }
}
