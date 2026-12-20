package com.movn.mcode.v1.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeModelLimit
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.data.repository.PreviewCatalog
import com.movn.mcode.feature.shell.V1ModelPickerDraft
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ChatPickerMappingTest {

    private fun model(
        id: String,
        name: String = id,
        variants: List<String> = emptyList(),
        fastTier: String? = null,
    ): OpenCodeModel =
        OpenCodeModel(
            id = id,
            name = name,
            limit = OpenCodeModelLimit(context = 128_000L, output = 8_000L),
            variants = variants.associateWith { JsonPrimitive(it) },
            codexFastServiceTier = fastTier,
            codexFastDescription = fastTier?.let { "Fast tier" },
        )

    private fun provider(
        id: String,
        models: List<OpenCodeModel>,
    ): OpenCodeProvider =
        OpenCodeProvider(
            id = id,
            name = id.replaceFirstChar { it.uppercase() },
            models = models.associateBy { it.id },
        )

    private fun preview(runtimeId: String): PreviewCatalog =
        PreviewCatalog(
            runtimeId = runtimeId,
            providers =
                ProviderCatalog(
                    all =
                        listOf(
                            provider("openai", listOf(model("gpt", variants = listOf("low", "high")), model("mini", fastTier = "priority"))),
                            provider("local-only", listOf(model("tiny"))),
                        ),
                    connected = listOf("openai"),
                ),
            agents =
                listOf(
                    OpenCodeAgent("build", description = "Build things", mode = "primary"),
                    OpenCodeAgent("explore", mode = "subagent"),
                    OpenCodeAgent("hidden", mode = "primary", hidden = true),
                ),
            providersLoaded = true,
            agentsLoaded = true,
        )

    @Test
    fun `preview catalogs map providers models variants presets and capabilities`() {
        val catalogs =
            buildV1PreviewRuntimeCatalogs(
                context = null,
                runtimeTargets = emptyList(),
                runtimeTargetStates = emptyMap(),
                previewCatalogs = mapOf("codex" to preview("codex")),
                committedRuntimeId = "local",
                autoAcceptPermissions = true,
                fastModeEnabledFor = { true },
            )

        assertEquals(setOf("codex"), catalogs.keys)
        val catalog = requireNotNull(catalogs["codex"])
        assertEquals("codex", catalog.runtimeId)
        assertEquals("codex", catalog.runtimeLabel)
        assertEquals(2, catalog.providers.size)
        val openai = catalog.providers.single { it.providerId == "openai" }
        assertTrue(openai.connected)
        assertEquals("Openai", openai.label)
        assertEquals(listOf("gpt", "mini"), openai.models.map { it.modelId })
        assertEquals(listOf("low", "high"), openai.models.first { it.modelId == "gpt" }.variants)
        val disconnected = catalog.providers.single { it.providerId == "local-only" }
        assertFalse(disconnected.connected)
        assertEquals(listOf("build"), catalog.presets.map { it.id })
        assertEquals("Build things", catalog.presets.single().subtitle)
        assertTrue(catalog.presetsLoading.not())
        assertTrue(catalog.fastModeAvailable)
        assertTrue(catalog.fastModeEnabled)
        assertTrue(catalog.permissionsSupported)
        assertTrue(catalog.autoAcceptPermissions)
        assertNull(catalog.providersError)
    }

    @Test
    fun `preview catalogs exclude the committed runtime and expose loading and errors`() {
        val loading = PreviewCatalog(runtimeId = "local", providersLoading = true, agentsLoading = true)
        val failed =
            PreviewCatalog(
                runtimeId = "codex",
                providersError = "offline providers",
                agentsError = "offline agents",
            )
        val catalogs =
            buildV1PreviewRuntimeCatalogs(
                context = null,
                runtimeTargets = emptyList(),
                runtimeTargetStates = emptyMap(),
                previewCatalogs = mapOf("local" to loading, "codex" to failed),
                committedRuntimeId = "local",
            )

        assertEquals(setOf("codex"), catalogs.keys)
        val codex = requireNotNull(catalogs["codex"])
        assertEquals("offline providers", codex.providersError)
        assertEquals("offline agents", codex.presetsError)
        assertFalse(codex.fastModeAvailable)
    }

    @Test
    fun `draft converts to chat config with model metadata and normalized fields`() {
        val model = model("mini", fastTier = "priority")
        val draft =
            V1ModelPickerDraft(
                runtimeId = "codex",
                providerId = " openai ",
                modelId = " mini ",
                presetId = " plan ",
                variant = " high ",
                fastModeEnabled = true,
                autoAcceptPermissions = false,
            )

        val config = v1ModelPickerDraftToChatConfig(draft, model)

        assertEquals("openai", config.providerId)
        assertEquals("mini", config.modelId)
        assertEquals("plan", config.agentId)
        assertEquals("high", config.variant)
        assertEquals(128_000L, config.contextLimit)
        assertEquals("priority", config.fastServiceTier)
        assertEquals("Fast tier", config.fastDescription)
        assertEquals(true, config.fastMode)
        assertEquals(false, config.autoAcceptPermissions)
    }

    @Test
    fun `draft without a model keeps runtime-only semantics`() {
        val draft = V1ModelPickerDraft(runtimeId = "codex", providerId = " ", modelId = "", presetId = "")
        val config = v1ModelPickerDraftToChatConfig(draft, model = null)
        assertNull(config.providerId)
        assertNull(config.modelId)
        assertNull(config.agentId)
        assertEquals(0L, config.contextLimit)
        assertNull(config.fastServiceTier)
        assertNull(config.fastMode)
        assertNull(config.autoAcceptPermissions)
    }

    @Test
    fun `model lookup prefers the target preview and falls back to committed providers`() {
        val preview = preview("codex")
        val currentProvider = provider("legacy", listOf(model("current")))
        val draftTarget = V1ModelPickerDraft(runtimeId = "codex", providerId = "openai", modelId = "mini")
        val previewModel =
            findV1ModelForDraft(
                draft = draftTarget,
                previewCatalogs = mapOf("codex" to preview),
                currentProviders = listOf(currentProvider),
                committedRuntimeId = "local",
            )
        assertEquals("mini", previewModel?.id)

        val draftCommitted = V1ModelPickerDraft(runtimeId = "local", providerId = "legacy", modelId = "current")
        val fallbackModel =
            findV1ModelForDraft(
                draft = draftCommitted,
                previewCatalogs = mapOf("codex" to preview),
                currentProviders = listOf(currentProvider),
                committedRuntimeId = "local",
            )
        assertEquals("current", fallbackModel?.id)

        assertNull(
            findV1ModelForDraft(
                draft = V1ModelPickerDraft(runtimeId = "codex", providerId = "ghost", modelId = "none"),
                previewCatalogs = mapOf("codex" to preview),
                currentProviders = listOf(currentProvider),
                committedRuntimeId = "local",
            ),
        )
    }
}
