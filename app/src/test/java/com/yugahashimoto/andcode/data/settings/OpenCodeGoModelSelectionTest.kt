package com.yugahashimoto.andcode.data.settings

import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.runtime.local.OPENCODE_GO_PROVIDER_ID
import com.yugahashimoto.andcode.runtime.local.LEGACY_OPENCODE_PROVIDER_ID
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenCodeGoModelSelectionTest {
    private val catalog =
        ProviderCatalog(
            all =
                listOf(
                    OpenCodeProvider(
                        id = OPENCODE_GO_PROVIDER_ID,
                        name = "OpenCode Go",
                        models =
                            mapOf(
                                "deepseek-v4.1-flash" to OpenCodeModel("deepseek-v4.1-flash", OPENCODE_GO_PROVIDER_ID),
                                "glm-5.3" to OpenCodeModel("glm-5.3", OPENCODE_GO_PROVIDER_ID),
                            ),
                    ),
                ),
            default = mapOf(OPENCODE_GO_PROVIDER_ID to "glm-5.3"),
            connected = listOf(OPENCODE_GO_PROVIDER_ID),
        )

    @Test
    fun `legacy pay-as-you-go model carries over to the same OpenCode Go model`() {
        val reconciled =
            reconcileModelSelection(
                currentProviderId = LEGACY_OPENCODE_PROVIDER_ID,
                currentModelId = "deepseek-v4.1-flash",
                catalog = catalog,
            )
        assertEquals(OPENCODE_GO_PROVIDER_ID, reconciled?.providerId)
        assertEquals("deepseek-v4.1-flash", reconciled?.modelId)
    }

    @Test
    fun `a legacy model missing from Go falls back to the Go default`() {
        val reconciled =
            reconcileModelSelection(
                currentProviderId = LEGACY_OPENCODE_PROVIDER_ID,
                currentModelId = "removed-model",
                catalog = catalog,
            )
        assertEquals(OPENCODE_GO_PROVIDER_ID, reconciled?.providerId)
        assertEquals("glm-5.3", reconciled?.modelId)
    }

    @Test
    fun `no saved selection defaults to OpenCode Go instead of the legacy provider`() {
        val reconciled = reconcileModelSelection(null, null, catalog)
        assertEquals(OPENCODE_GO_PROVIDER_ID, reconciled?.providerId)
        assertEquals("glm-5.3", reconciled?.modelId)
    }
}
