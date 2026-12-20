package com.movn.mcode.v1.chat

import com.yugahashimoto.andcode.core.api.OpenCodeAgent
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeModelLimit
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.PermissionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1ChatModelsTest {
    private val providers =
        listOf(
            OpenCodeProvider(
                id = "anthropic",
                name = "Anthropic",
                models =
                    mapOf(
                        "claude-sonnet" to OpenCodeModel(id = "claude-sonnet", name = "Claude Sonnet"),
                        "claude-opus" to OpenCodeModel(id = "claude-opus", name = "Claude Opus"),
                    ),
            ),
            OpenCodeProvider(
                id = "openai",
                name = "OpenAI",
                models = mapOf("gpt-5" to OpenCodeModel(id = "gpt-5", name = "GPT-5")),
            ),
        )
    private val agents =
        listOf(
            OpenCodeAgent(name = "build"),
            OpenCodeAgent(name = "plan"),
        )

    @Test
    fun `explicit chat selection wins over saved preferences`() {
        val selection =
            resolveV1Selection(
                providers = providers,
                agents = agents,
                selectedProviderId = "openai",
                selectedModelId = "gpt-5",
                selectedAgentId = "plan",
                preferredProviderId = "anthropic",
                preferredModelId = "claude-sonnet",
                preferredAgentId = "build",
            )

        assertEquals("openai", selection.providerId)
        assertEquals("gpt-5", selection.modelId)
        assertEquals("plan", selection.agentId)
        assertEquals("GPT-5", selection.model?.name)
    }

    @Test
    fun `missing selection falls back to saved preference then first catalogue entry`() {
        val fromPreference =
            resolveV1Selection(
                providers = providers,
                agents = agents,
                selectedProviderId = null,
                selectedModelId = null,
                selectedAgentId = null,
                preferredProviderId = "anthropic",
                preferredModelId = "claude-opus",
                preferredAgentId = "plan",
            )
        assertEquals("anthropic", fromPreference.providerId)
        assertEquals("claude-opus", fromPreference.modelId)
        assertEquals("plan", fromPreference.agentId)

        val fromFirst =
            resolveV1Selection(
                providers = providers,
                agents = agents,
                selectedProviderId = null,
                selectedModelId = null,
                selectedAgentId = "missing-agent",
                preferredProviderId = "gone",
                preferredModelId = "gone",
                preferredAgentId = null,
            )
        assertEquals("anthropic", fromFirst.providerId)
        assertEquals("claude-sonnet", fromFirst.modelId)
        assertEquals("build", fromFirst.agentId)
    }

    @Test
    fun `stale model for an explicit provider falls back inside that provider`() {
        val selection =
            resolveV1Selection(
                providers = providers,
                agents = agents,
                selectedProviderId = "openai",
                selectedModelId = "claude-opus",
                selectedAgentId = null,
                preferredProviderId = "anthropic",
                preferredModelId = "claude-opus",
                preferredAgentId = "build",
            )

        assertEquals("openai", selection.providerId)
        assertEquals("gpt-5", selection.modelId)
    }

    @Test
    fun `empty catalogue yields null selection`() {
        val selection =
            resolveV1Selection(
                providers = emptyList(),
                agents = emptyList(),
                selectedProviderId = null,
                selectedModelId = null,
                selectedAgentId = null,
                preferredProviderId = null,
                preferredModelId = null,
                preferredAgentId = null,
            )
        assertNull(selection.providerId)
        assertNull(selection.modelId)
        assertNull(selection.agentId)
        assertNull(selection.model)
    }

    @Test
    fun `picker hides hidden models but keeps the selected one`() {
        val provider = providers.first()
        val models =
            v1ModelsForPicker(
                provider = provider,
                hiddenKeys = setOf("anthropic/claude-opus"),
                selectedModelId = "claude-opus",
                preserveServerOrder = false,
            )
        assertEquals(listOf("Claude Opus", "Claude Sonnet"), models.map { it.name })

        val hiddenOther =
            v1ModelsForPicker(
                provider = provider,
                hiddenKeys = setOf("anthropic/claude-opus"),
                selectedModelId = "claude-sonnet",
                preserveServerOrder = true,
            )
        assertEquals(listOf("claude-sonnet"), hiddenOther.map { it.id })
    }

    @Test
    fun `model subtitle lists id context and fast support`() {
        val model =
            OpenCodeModel(
                id = "gpt-5",
                name = "GPT-5",
                limit = OpenCodeModelLimit(context = 128_000L),
                codexFastServiceTier = "priority",
            )
        assertEquals("gpt-5 · 上下文 128K · 支持快速模式", v1ModelSubtitle(model))
    }

    @Test
    fun `thinking level labels are localized`() {
        assertEquals("不思考", v1ThinkingLevelLabel("none"))
        assertEquals("高", v1ThinkingLevelLabel("high"))
        assertEquals("极高", v1ThinkingLevelLabel("xhigh"))
        assertEquals("Custom", v1ThinkingLevelLabel("custom"))
    }

    @Test
    fun `permission summary mirrors runtime payload shapes`() {
        val patterned =
            PermissionRequest(
                id = "p1",
                sessionId = "s1",
                permission = "bash",
                patterns = listOf("rm -rf build", "ls"),
            )
        assertEquals("bash" to listOf("rm -rf build", "ls"), v1PermissionSummary(patterned))

        val repeatedLabel =
            PermissionRequest(
                id = "p2",
                sessionId = "s1",
                permission = "read",
                patterns = listOf("read"),
            )
        assertEquals("read" to emptyList<String>(), v1PermissionSummary(repeatedLabel))

        val embedded =
            PermissionRequest(
                id = "p3",
                sessionId = "s1",
                permission = "mcp_tool: run something long",
                patterns = listOf("mcp_tool"),
            )
        assertEquals("mcp_tool" to listOf("mcp_tool: run something long"), v1PermissionSummary(embedded))
    }

    @Test
    fun `formatting helpers produce readable Chinese durations and sizes`() {
        assertEquals("5 秒", v1FormatDuration(5_200))
        assertEquals("1 分 5 秒", v1FormatDuration(65_000))
        assertEquals("01:05", v1FormatElapsedSeconds(65))
        assertEquals("2.0 KB", v1FormatBytes(2048))
        assertTrue(v1FormatBytes(-1).isEmpty())
    }
}
